"""The embedded Fava engine: in-process, loopback-only, token-gated.

Security properties (docs/dev/architecture.md 4, docs/dev/threat-model.md 3.3):
  * binds 127.0.0.1 on an ephemeral port, never 0.0.0.0 and never a LAN interface. The one
    exception is sharing on Wi-Fi, a separate server in `sharing.py` that exists only
    while the user has turned it on, and answers only a signed-in browser on a private
    network
  * a 256-bit per-process token, supplied by the Kotlin side, is required on every request
  * the Host header must match the address we actually bound
  * requests failing either check get 403, whatever they ask for

Nothing here creates or modifies ledger content: it serves a project that already exists.
"""

from __future__ import annotations

import hmac
import importlib
import sys
import threading
import time
from http.cookies import SimpleCookie
from pathlib import Path

TOKEN_COOKIE = "bca_token"

_server = None
_thread = None
_state: dict[str, object] = {}


class TokenGate:
    """WSGI middleware. No valid token, no access."""

    def __init__(self, app, token: str) -> None:
        self._app = app
        self._token = token
        self.expected_hosts: set[str] = set()
        self.allowed = 0
        self.rejected = 0

    def __call__(self, environ, start_response):
        if not self._authorised(environ):
            self.rejected += 1
            body = b"403 forbidden"
            start_response(
                "403 Forbidden",
                [
                    ("Content-Type", "text/plain; charset=utf-8"),
                    ("Content-Length", str(len(body))),
                ],
            )
            return [body]
        self.allowed += 1
        return self._app(environ, start_response)

    def _authorised(self, environ) -> bool:
        if environ.get("HTTP_HOST", "") not in self.expected_hosts:
            return False
        raw = environ.get("HTTP_COOKIE", "")
        if not raw:
            return False
        try:
            cookie = SimpleCookie()
            cookie.load(raw)
        except Exception:  # noqa: BLE001 - malformed cookie is simply unauthorised
            return False
        morsel = cookie.get(TOKEN_COOKIE)
        if morsel is None:
            return False
        # Bytes, not str: `compare_digest` raises for a str with a character outside ASCII, which a
        # cookie from anywhere can have, and that was a server error where a refusal belongs.
        return hmac.compare_digest(morsel.value.encode("utf-8"), self._token.encode("utf-8"))


def start(
    ledger_path: str,
    token: str,
    poll_watcher: bool = True,
    plugin_dirs: str = "",
) -> str:
    """Serve ``ledger_path`` on loopback.

    Returns a space-separated diagnostic string (``port=… slug=… total_ms=…``) rather
    than a structure, because it crosses the Chaquopy boundary and is also logged.

    ``poll_watcher`` defaults to True: both watchers work on Android, and polling avoids
    inotify's battery cost and per-app watch limits.
    """
    # A server already running belongs to a caller that has gone: the app's own process can be
    # ended by Android while this one lives on, and the app that comes back has a new token
    # and no way to reach the old server. Refusing ("already started") left the app unable to
    # show anything until it was restarted, so the old server is stopped and this one takes
    # its place.
    if _server is not None:
        stop()

    import extension_state

    extension_state.starting = True
    try:
        return _start(ledger_path, token, poll_watcher, plugin_dirs)
    except BaseException:
        # `starting` is what makes `ledger.inspect` wait for Fava to finish loading. Left set
        # by a start that failed, every later inspect waited out its full timeout for a load
        # that was never going to happen.
        extension_state.starting = False
        raise


def _start(ledger_path: str, token: str, poll_watcher: bool, plugin_dirs: str) -> str:
    global _server, _thread

    path = Path(ledger_path)
    if not path.is_file():
        raise FileNotFoundError(f"no such ledger file: {ledger_path}")

    started = time.monotonic()

    # Fava imports an extension by module name when it loads the ledger, so anything the user
    # installed has to be importable *before* create_app. The parse path has always done this
    # (see plugins.activated); the serving path never did, so every Fava extension installed
    # through the app failed with "No module named …" and its route 404ed
    # (a Fava extension installed through the app 404ed on every route).
    for directory in filter(None, plugin_dirs.split(",")):
        if directory not in sys.path:
            sys.path.insert(0, directory)
    # Required, not defensive: a plugin directory is created while this process is already
    # running, and Python caches each path entry's directory listing. Without invalidating
    # that cache the import fails with "No module named …" even though the directory is on
    # `sys.path` and the package is plainly in it — which is exactly what it did, and what
    # sent this looking at the path for an hour. `plugins.activated` has always done this;
    # the serving path had no reason to until now.
    importlib.invalidate_caches()

    # Fava 1.30.15 loads uncached; naming the cache still keeps any other load off another plugin set's.
    import plugins

    plugins.use_loader_cache(list(filter(None, plugin_dirs.split(","))))
    # numpy and friends link against libraries fetched beside them; this process has to load
    # those itself before Fava imports an extension that needs them.
    plugins.preload_companion_libraries(plugin_dirs)

    import source_saves

    source_saves.install()

    import ledger

    ledger.share_with_fava()
    _keep_queries_off_files()
    guard_fava()

    from fava.application import create_app

    flask_app = create_app([path], load=True, poll_watcher=poll_watcher)
    app_ready = time.monotonic()
    _record_extension_errors(flask_app)

    gate = TokenGate(flask_app, token)

    from cheroot.wsgi import Server

    server = Server(("127.0.0.1", 0), gate, numthreads=4)
    server.prepare()
    port = server.bind_addr[1]
    gate.expected_hosts = {f"127.0.0.1:{port}"}

    thread = threading.Thread(target=server.serve, name="fava-loopback", daemon=True)
    thread.start()

    _server, _thread = server, thread
    _state.update({"gate": gate, "port": port, "ledger": str(path)})

    slug = _discover_slug(flask_app, path)
    _state["slug"] = slug
    serving = time.monotonic()

    return (
        f"port={port} slug={slug} "
        f"fava_app_ms={(app_ready - started) * 1000:.0f} "
        f"total_ms={(serving - started) * 1000:.0f}"
    )


def guard_fava() -> None:
    """Fava runs no code that arrived with a ledger until it is allowed; see ``held_code``."""
    import held_code

    held_code.install()
    held_code.guard_fava()


def _keep_queries_off_files() -> None:
    """The query page answers on screen only. What writes a file, opens one or prints to the log does nothing."""
    from fava.core.query_shell import FavaBQLShell

    # `CREATE TABLE ... USING 'csv:<path>'` opens any path the engine can read.
    for command in ("do_output", "do_parse", "do_errors", "on_CreateTable", "on_Insert"):
        setattr(FavaBQLShell, command, FavaBQLShell.noop)


def _record_extension_errors(flask_app) -> None:
    """Remembers which Fava extensions failed to load, from Fava's own error list."""
    import re

    import extension_state

    found: dict = {}
    try:
        # Fava's own mapping has `items` but no `values`.
        for _slug, ledger in (flask_app.config.get("LEDGERS") or {}).items():
            for error in getattr(ledger, "errors", None) or []:
                message = str(getattr(error, "message", error))
                named = re.match(r'Importing module "([^"]+)" failed', message)
                if named:
                    reason = re.search(r'Error: "(.*?)"\s*$', message, re.S)
                    found[named.group(1)] = (reason.group(1) if reason else message).strip()[:400]
    except Exception:  # noqa: BLE001 - health is information; it must never stop Fava starting
        pass
    extension_state.errors = found
    extension_state.ready = True
    extension_state.starting = False


def _discover_slug(flask_app, path: Path) -> str:
    """Fava namespaces every route by ledger slug. Ask, never guess."""
    ledgers = flask_app.config.get("LEDGERS")
    if ledgers:
        for slug, ledger in ledgers.items():
            if Path(getattr(ledger, "beancount_file_path", "")) == path:
                return slug
        return next(iter(ledgers))
    return path.stem


def set_source_sink(sink) -> None:
    """The app's handler for the editor's save; see ``source_saves``."""
    import source_saves

    source_saves.set_sink(sink)


def stop() -> str:
    """Shut the server down.

    Required, not optional: cheroot's worker threads are not daemon threads, so an engine
    that is never stopped keeps the process alive.
    """
    global _server, _thread

    import extension_state

    extension_state.ready = False
    extension_state.starting = False
    extension_state.errors = {}

    # A restarted engine parses again.
    import ledger

    ledger.drop_entry_cache()

    # Sharing serves the same Fava application, so it cannot outlive it.
    import sharing

    sharing.stop()
    if _server is None:
        return "stop=noop"
    started = time.monotonic()
    _server.stop()
    if _thread is not None:
        _thread.join(timeout=10)
    alive = _thread.is_alive() if _thread is not None else False
    _server, _thread = None, None
    _state.clear()
    return f"stop=ok ms={(time.monotonic() - started) * 1000:.0f} thread_alive={alive}"


def share_start(host: str, port: int, username: str, password_hash: str, allow_edits: bool = False) -> str:
    """Serves the running Fava on [host] for other devices, behind a sign-in.

    [allow_edits] lets a signed-in browser save in Fava's editor; read only unless it is set.
    """
    import sharing

    gate = _state.get("gate")
    if gate is None:
        raise RuntimeError("Reports are not running, so there is nothing to share")
    return sharing.start(
        gate._app, host, int(port), username, password_hash,
        allow_edits=bool(allow_edits), slug=str(_state.get("slug", "")),
    )


def share_stop() -> str:
    import sharing

    return sharing.stop()


def versions() -> str:
    """What is actually running, for the backup manifest and diagnostics.

    Read from the installed packages rather than hard-coded, so an archive records the
    engine that wrote it even after an upgrade changes the pins.
    """
    import platform

    parts = [f"python={platform.python_version()}"]
    for name in ("beancount", "fava", "beanquery"):
        try:
            module = __import__(name)
            parts.append(f"{name}={getattr(module, '__version__', 'unknown')}")
        except Exception:  # noqa: BLE001 - a missing package is information, not a failure
            parts.append(f"{name}=absent")
    return " ".join(parts)


def stats() -> str:
    """Gate counters, for diagnostics. Never includes the token itself."""
    gate = _state.get("gate")
    if gate is None:
        return "engine=stopped"
    return f"engine=serving port={_state['port']} allowed={gate.allowed} rejected={gate.rejected}"
