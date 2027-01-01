"""Sends the save of Fava's file editor to the app, which writes it through the write protocol.

Fava's editor saves with ``PUT /<ledger>/api/source``, and Fava writes the file itself. That skips
everything ``ProjectWriter`` does (the lock, the snapshot, the journal, the re-parse, the Undo
entry) and can race with a write the app is making at the same moment. This process never writes
to a project, so the write is handed to the app instead: Fava's own method is replaced by one that
checks what Fava checks, builds the bytes Fava would have written, and asks the app to commit them.

Without a sink the save is refused. It is never written here as a fallback.
"""
import hashlib
import io
import os
import pathlib
import re
import tempfile
import threading
from collections import Counter

_sink = None

# Lines that point Fava at files or code rather than describing money. A browser that can write
# ledger text must not be able to add one: a `document` line names a file Fava will then serve
# (the sharing password hash, another project), and `include`, `plugin`, `option` and Fava's
# own settings can pull in files or run code. Changing them needs the app.
CONTROL_LINE = re.compile(r'^(?:(?:include|plugin|option)\b|\S+\s+document\s|\S+\s+custom\s+"fava-)')
GUARD_REFUSAL = (
    "This change adds or alters include, plugin, option, document or Fava settings lines. "
    "Make that change in the app."
)


# Options the parser works out for itself, which change with ordinary edits.
_DERIVED_OPTIONS = ("filename", "dcontext", "commodities", "input_hash")


def control_lines(text: str) -> Counter:
    return Counter(
        line.rstrip() for line in text.splitlines() if CONTROL_LINE.match(line)
    )


def control_signature(data: bytes, filename: str) -> tuple:
    """What Beancount's parser reads in ``data`` that points at files or code. Loads nothing."""
    from beancount.core.data import Custom, Document
    from beancount.parser import parser

    entries, _errors, options = parser.parse_string(data, report_filename=filename)
    return (
        {name: repr(value) for name, value in options.items() if name not in _DERIVED_OPTIONS},
        Counter((str(e.date), e.account, e.filename) for e in entries if isinstance(e, Document)),
        Counter(
            (str(e.date), e.type, repr([v.value for v in e.values]))
            for e in entries
            if isinstance(e, Custom) and e.type.startswith("fava-")
        ),
    )


def changes_control(before: bytes, after: bytes, filename: str) -> bool:
    """Whether going from ``before`` to ``after`` adds or alters such a thing. Yes when it cannot be told."""
    try:
        # Two readings: the lines as written, and what the parser makes of them (indented, unspaced, and so on).
        if control_lines(before.decode("utf-8", "replace")) != control_lines(after.decode("utf-8", "replace")):
            return True
        return control_signature(before, filename) != control_signature(after, filename)
    except Exception:  # noqa: BLE001 - a text that cannot be compared is not let through
        return True


_local = threading.local()

# Fava's own methods before they were routed, so a test can run both and compare the bytes.
ORIGINALS: dict = {}
_original_open = pathlib.Path.open


class _RoutedWrite(io.StringIO):
    """What ``Path.open("w")`` returns while a routed Fava method runs: the file is not touched.

    Fava's own code builds the new text (it knows how to splice an entry into a file, which line to
    insert at, which newline the file uses). When it closes the file, the bytes it would have written
    are handed to the app instead, and the file on disk is only ever changed by the app. If the app
    refuses, closing raises, so Fava stops before it records a change that did not happen.
    """

    def __init__(self, path, encoding, newline, operation, via_share) -> None:
        super().__init__()
        self._path, self._encoding, self._newline = pathlib.Path(path), encoding or "utf-8", newline
        self._operation, self._via_share = operation, via_share
        # The bytes Fava built its text from, so a change made since then is refused as stale.
        seen = getattr(_local, "seen", {})
        self._before = seen.pop(str(self._path), None)
        if self._before is None:
            self._before = _bytes_of(self._path)

    def __exit__(self, exc_type, exc, traceback):
        text = self.getvalue()
        self.close()
        if exc_type is not None:
            return False
        if self._newline in ("\r\n", "\r"):
            text = text.replace("\n", self._newline)
        data = text.encode(self._encoding)
        if self._via_share and changes_control(self._before or b"", data, str(self._path)):
            raise _refusal(GUARD_REFUSAL)
        expected = hashlib.sha256(self._before).hexdigest() if self._before is not None else ""
        _commit(self._path, data, expected, self._operation, self._via_share)
        return False


def _bytes_of(path):
    try:
        with _original_open(path, "rb") as handle:
            return handle.read()
    except FileNotFoundError:
        return None


def _refusal(reason: str):
    from fava.helpers import FavaAPIError

    class SaveRefused(FavaAPIError):
        """The app did not commit the write."""

        def __init__(self, text: str) -> None:
            super().__init__(text)

    return SaveRefused(reason)


def _commit(path, data: bytes, expected: str, operation: str, via_share: bool) -> None:
    sink = _sink
    if sink is None:
        raise _refusal("Saving is not available right now. Make the change in the app.")
    descriptor, content_path = tempfile.mkstemp(prefix="fava-write-", suffix=".bin")
    try:
        with os.fdopen(descriptor, "wb") as handle:
            handle.write(data)
        answer = str(sink.commit(str(path), content_path, expected, operation, via_share))
    finally:
        try:
            os.unlink(content_path)
        except OSError:
            pass
    if answer != "ok":
        raise _refusal(answer.removeprefix("error: "))


def _open(self, mode="r", *args, **kwargs):
    route = getattr(_local, "route", None)
    if route is not None and mode.startswith("w") and "b" not in mode:
        # Path.open(mode, buffering, encoding, errors, newline)
        names = ("buffering", "encoding", "errors", "newline")
        given = {**dict(zip(names, args)), **kwargs}
        return _RoutedWrite(self, given.get("encoding"), given.get("newline"), *route)
    if route is not None and str(self) not in _local.seen:
        data = _bytes_of(self)
        if data is not None:
            _local.seen[str(self)] = data
    return _original_open(self, mode, *args, **kwargs)


def _routed(original, operation):
    def method(self, *args, **kwargs):
        if _sink is None:
            raise _refusal("Saving is not available right now. Make the change in the app.")
        previous = getattr(_local, "route", None)
        _local.route = (operation, _via_share())
        _local.seen = {}
        try:
            return original(self, *args, **kwargs)
        finally:
            _local.route = previous

    method.__name__ = original.__name__
    return method


def _via_share() -> bool:
    """Whether this request came over Share on Wi-Fi rather than the app's own page."""
    try:
        from flask import has_request_context, request
    except ImportError:
        return False
    return has_request_context() and request.environ.get("beanbook.via") == "share"


def set_sink(sink) -> None:
    """``sink.commit(file_path, content_path, expected_sha, operation, via_share)`` returns ``"ok"`` or ``"error: ..."``."""
    global _sink
    _sink = sink


def install() -> None:
    """Replaces ``FileModule.set_source``. Safe to call again."""
    from fava.core import file as fava_file
    from fava.helpers import FavaAPIError

    if getattr(fava_file.FileModule, "_beanbook_routed", False):
        return

    class SaveRefused(FavaAPIError):
        """The app did not commit the save."""

        def __init__(self, reason: str) -> None:
            super().__init__(reason)

    def set_source(self, path, source, sha256sum):
        sink = _sink
        if sink is None:
            raise SaveRefused("Saving is not available right now. Make the change in the app.")
        with self._lock:
            self.get_source(path)  # Fava's own check that this is one of the ledger's files
            # One read for the stale check, the guard and the hash the app checks.
            before = path.read_bytes()
            as_read = io.TextIOWrapper(io.BytesIO(before), encoding="utf-8").read()
            if fava_file._sha256_str(as_read) != sha256sum:
                raise fava_file.ExternallyChangedError(path)
            via_share = _via_share()
            newline = fava_file._file_newline_character(path)
            data = source.replace("\n", newline).encode("utf-8")
            if via_share and changes_control(before, data, str(path)):
                raise SaveRefused(GUARD_REFUSAL)
            expected = hashlib.sha256(before).hexdigest()
            descriptor, content_path = tempfile.mkstemp(prefix="editor-save-", suffix=".bin")
            try:
                with os.fdopen(descriptor, "wb") as handle:
                    handle.write(data)
                answer = str(sink.commit(str(path), content_path, expected, "editor-save", via_share))
            finally:
                try:
                    os.unlink(content_path)
                except OSError:
                    pass
            if answer != "ok":
                raise SaveRefused(answer.removeprefix("error: "))
            self.ledger.watcher.notify(path)
            self.ledger.extensions.after_write_source(str(path), source)
            self.ledger.load_file()
            return fava_file._sha256_str(source)

    fava_file.FileModule.set_source = set_source
    # The rest of Fava's writes to a ledger file. Each runs Fava's own code; its write goes to the
    # app (see _RoutedWrite) under the operation named here, which the app maps to an error policy.
    for name, operation in (
        ("save_entry_slice", "entry-edit"),
        ("delete_entry_slice", "entry-delete"),
        ("insert_entries", "add-entries"),
        ("insert_metadata", "attach-document"),
    ):
        ORIGINALS[name] = getattr(fava_file.FileModule, name)
        setattr(fava_file.FileModule, name, _routed(ORIGINALS[name], operation))
    # Only a thread inside one of those methods is redirected; every other open is untouched.
    pathlib.Path.open = _open
    fava_file.FileModule._beanbook_routed = True
