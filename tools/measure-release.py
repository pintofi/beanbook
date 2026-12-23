#!/usr/bin/env python3
"""Speed figures for the README (issue #363): a release build on a device, driven from outside.

A one-off, not something CI keeps up to date. Nothing here changes the app: it reads the timings the release build already writes
to logcat (LedgerState "load_ms", LedgerReader "served from cache", ProjectWriter "Committed",
EngineManager "engine started") and `am start -W`.

    # 1. A release build, signed for measuring only (the release signing config is not touched):
    #    ./gradlew :app:assembleExpertRelease
    #    apksigner sign --ks <a throwaway keystore> --out /tmp/bench.apk \
    #        app/build/outputs/apk/expert/release/app-expert-<abi>-release-unsigned.apk
    #    adb -s <serial> install -r /tmp/bench.apk
    # 2. python3 tools/measure-release.py --serial <serial>

Corpora come from tools/corpus/generate.py (--large-transactions N). Its main file includes two others;
they are joined into one file, because the import then needs one file pick, not a file pick and a folder
grant through the system picker. The same joined files go to the desktop bean-check for the reference.

What each figure is:
  cold start      `am start -W` TotalTime after a force-stop: process start to the first frame.
  engine start    the engine's process start to its "engine started" line.
  ledger load     the first load after importing the file: a real parse, nothing cached. The app clears
                  its own data and imports again for every run.
  reopen          the same ledger opened again: the saved snapshot is read, so this is what a person
                  waits for on every launch after the first.
  nothing saved   a launch after the saved copy is deleted (needs a device that can be rooted): the ledger load,
                  and the engine from process start to "engine started".
  save an entry   a tap on "Save entry" to the writer's "Committed" line (write, re-parse, check).
  open Reports    a tap on "Reports" until the report is on screen. This one is read from the screen
                  with uiautomator, whose dump takes one to two seconds, so it is an upper bound with
                  that resolution.
Several runs; the first is a warm-up and is dropped. Median, fastest and slowest are printed as a table.

`--bean-check` times desktop `bean-check` (Beancount on a computer, the version the app bundles) on the same
joined files instead, with no device. Save each table under docs/speed/ (phone.md, emulator.md, computer.md)
and run tools/speed-figures.py, which draws the README's chart and table from them.
"""
import argparse
import importlib.util
import re
import statistics
import subprocess
import sys
import tempfile
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("capture_screens", ROOT / "tools" / "capture-screens.py")
cs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cs)

PKG = "io.github.pintofi.beanbook.expert"
MAIN = f"{PKG}/io.github.pintofi.beanbook.app.MainActivity"


def corpus(size: int, work: Path) -> Path:
    """The generated ledger of about [size] transactions as one file."""
    out = work / f"corpus{size}"
    subprocess.run([sys.executable, str(ROOT / "tools/corpus/generate.py"), "--out", str(out),
                    "--large-transactions", str(size)], check=True, capture_output=True)
    base = out / "large"
    lines = []
    for line in (base / "main.beancount").read_text().splitlines():
        include = re.match(r'include\s+"([^"]+)"', line)
        lines.append((base / include.group(1)).read_text() if include else line)
    flat = work / f"ledger-{size}.beancount"
    flat.write_text("\n".join(lines) + "\n")
    return flat


class Run:
    def __init__(self, serial: str):
        self.dev = cs.Device(serial)

    def sh(self, command):
        return self.dev.shell(command, check=False)

    def log(self):
        return self.dev.run("logcat", "-d", "-v", "epoch", check=False)

    def clear_log(self):
        self.dev.run("logcat", "-c", check=False)

    def wait_log(self, pattern, timeout=300):
        end = time.time() + timeout
        while time.time() < end:
            found = re.search(pattern, self.log())
            if found:
                return found
            time.sleep(0.5)
        raise cs.Stop(f"no log line matching {pattern!r} within {timeout} s")

    def start(self):
        """Force-stop, then start; returns am start -W's TotalTime in ms."""
        self.sh(f"am force-stop {PKG}")
        time.sleep(1.0)
        self.clear_log()
        out = self.sh(f"am start -W -n {MAIN}")
        return int(re.search(r"TotalTime: (\d+)", out).group(1))

    def skip_notification_prompt(self):
        for _ in range(6):
            for label in ("Don’t allow", "Don't allow"):
                if self.dev.locate(label):
                    self.dev.tap(label)
                    return
            time.sleep(0.5)

    def settle(self):
        """Android stops asking for the notification permission after two refusals; the prompt over a
        timed launch would spoil it, so it is refused twice before anything is measured."""
        for _ in range(2):
            self.sh(f"am force-stop {PKG}")
            self.sh(f"am start -n {MAIN}")
            time.sleep(3.0)
            self.skip_notification_prompt()

    def import_ledger(self, size: int):
        """From cleared app data to a loaded ledger, through the app's own import. Returns load_ms."""
        d = self.dev
        self.sh(f"pm clear {PKG}")
        time.sleep(1.0)
        self.clear_log()
        self.sh(f"am start -n {MAIN}")
        # The welcome page is taller than the screen.
        d.wait_for("Beanbook", timeout=60)
        d.scroll_to("I already keep a Beancount ledger")
        d.tap("I already keep a Beancount ledger", timeout=60)
        d.tap("Choose your main Beancount file")
        time.sleep(2.0)
        d.tap("Search")
        self.sh(f"input text ledger-{size}")
        self.sh("input keyevent 66")
        d.tap(f"ledger-{size}.beancount", timeout=40)
        d.tap("Import these files")
        d.tap("Go to Home", timeout=120)
        found = self.wait_log(r"LedgerState: ledger loaded .*load_ms=(\d+)")
        self.skip_notification_prompt()
        time.sleep(1.0)
        if d.locate("Skip tour"):
            d.tap("Skip tour")
        self.wait_log(r"EngineManager: engine started", 120)
        return int(found.group(1))

    def engine_ms(self):
        """The engine process starting to the engine saying it started."""
        log = self.log()
        began = re.search(r"([\d.]+) +\d+ +\d+ I ActivityManager: Start proc \d+:[^ ]*:engine", log)
        ready = re.search(r"([\d.]+) +\d+ +\d+ I EngineManager: engine started", log)
        if not (began and ready):
            return None
        return round((float(ready.group(1)) - float(began.group(1))) * 1000)

    def reopen(self):
        """Cold start, the reopened ledger's load time and the engine start, from one launch."""
        total = self.start()
        found = self.wait_log(r"LedgerState: ledger loaded .*load_ms=(\d+)", 60)
        self.wait_log(r"EngineManager: engine started", 60)
        time.sleep(1.0)
        return total, int(found.group(1)), self.engine_ms()

    def unsaved_open(self):
        """A launch with no saved copy, as after an update or an outside edit: the load and the engine start."""
        self.sh(f"am force-stop {PKG}")
        self.sh(f"rm -rf /data/data/{PKG}/cache/ledger-snapshots")
        self.sh(f"find /data/data/{PKG}/files -name '*.picklecache' -delete")
        self.start()
        found = self.wait_log(r"LedgerState: ledger loaded .*load_ms=(\d+)", 120)
        self.wait_log(r"EngineManager: engine started", 120)
        time.sleep(1.0)
        return int(found.group(1)), self.engine_ms()

    def save(self):
        d = self.dev
        d.tap("Journal")
        time.sleep(2.0)
        rows = [xy for text, desc, xy in d.nodes() if re.match(r"20\d\d-\d\d-\d\d, ", text or desc)]
        d.shell(f"input tap {rows[0][0]} {rows[0][1]}")
        time.sleep(1.5)
        d.tap("Clone")
        x, y = d.wait_for("Save entry")
        time.sleep(1.0)
        self.clear_log()
        before = float(d.shell(f"date +%s.%N; input tap {x} {y}").split()[0])
        found = self.wait_log(r"([\d.]+) +\d+ +\d+ I ProjectWriter: write .*Committed", 60)
        return round((float(found.group(1)) - before) * 1000)

    def reports(self):
        d = self.dev
        d.tap("Home") if d.locate("Home") else None
        time.sleep(1.0)
        began = time.time()
        d.tap("Reports")
        # tap() waits a second after the tap; that second is part of the figure, so it is counted.
        while time.time() - began < 120:
            names = [text or desc for text, desc, _ in d.nodes()]
            if any(n.startswith("Income Statement") for n in names) and \
                    not any(n.startswith("Drawing the report") for n in names):
                return round((time.time() - began) * 1000)
        raise cs.Stop("the report never appeared")


def summary(values):
    kept = values[1:]  # the first is a warm-up
    return statistics.median(kept), min(kept), max(kept)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--serial")
    parser.add_argument("--bean-check", action="store_true", help="time desktop bean-check, no device")
    parser.add_argument("--sizes", type=int, nargs="+", default=[1000, 5000, 25000])
    parser.add_argument("--runs", type=int, default=6, help="runs per figure; the first is dropped")
    args = parser.parse_args()
    work = Path(tempfile.mkdtemp(prefix="measure-release-"))
    rows = []
    if args.bean_check:
        for size in args.sizes:
            flat = corpus(size, work)
            times = []
            for _ in range(args.runs):
                started = time.perf_counter()
                subprocess.run(["bean-check", str(flat)], check=True, capture_output=True)
                times.append(round((time.perf_counter() - started) * 1000))
            rows.append((size, "bean-check", *summary(times)))
        return table(rows)
    if not args.serial:
        parser.error("--serial is required unless --bean-check is given")
    run = Run(args.serial)
    for size in args.sizes:
        flat = corpus(size, work)
        run.dev.run("push", str(flat), "/sdcard/Download/")
        results = {"ledger load": [], "first engine ready": [], "cold start": [], "engine start": [], "reopen": [], "save an entry": [],
                   "open Reports": [],
                   "open, nothing saved": [], "engine ready, nothing saved": []}
        try:
            for _ in range(args.runs):
                results["ledger load"].append(run.import_ledger(size))
                results["first engine ready"].append(run.engine_ms())
            run.settle()
            for _ in range(args.runs):
                total, load, engine = run.reopen()
                results["cold start"].append(total)
                results["reopen"].append(load)
                results["engine start"].append(engine)
            run.dev.run("root", check=False)
            run.dev.run("wait-for-device")
            for _ in range(args.runs):
                load, engine = run.unsaved_open()
                results["open, nothing saved"].append(load)
                results["engine ready, nothing saved"].append(engine)
            for _ in range(args.runs):
                run.start()
                run.wait_log(r"EngineManager: engine started", 60)
                results["open Reports"].append(run.reports())
            run.start()
            for _ in range(args.runs):
                results["save an entry"].append(run.save())
        finally:
            # A step that fails must not throw away what was already measured.
            for name, values in results.items():
                if len(values) < 2:
                    continue
                median, fastest, slowest = summary([v for v in values if v is not None])
                rows.append((size, name, median, fastest, slowest))
            table(rows)
        print(f"{size}: done", file=sys.stderr)
    table(rows)


def table(rows):
    print("| Ledger | Figure | Median (ms) | Fastest | Slowest |\n|---|---|---|---|---|")
    for size, name, median, fastest, slowest in rows:
        print(f"| {size} | {name} | {median:.0f} | {fastest} | {slowest} |")


if __name__ == "__main__":
    main()
