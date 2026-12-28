#!/usr/bin/env python3
"""Captures the website's screenshots from the app on an emulator, in both themes, in one command.

    python3 tools/capture-screens.py [--profile site|readme|fdroid] [--out DIR] [--themes light,dark]
                                     [--only home,journal] [--serial SERIAL] [--package ID] [--dry-run]

The same capture feeds three places, chosen with `--profile`:

  site    (default) the website's pictures from site/assets/screenshots/manifest.json.
          Each numbered note on the home page gallery names the element it is about; the capture reads
          where that element is and writes the note's position into the manifest, and stops if the
          element is gone. Then run tools/build-gallery.py (see its docstring for the web page, whose
          notes are placed by hand and have to be checked again whenever its picture changes).
  readme  the README's pictures in docs/assets/screenshots: Home, the opened entry (written as entry), the
          entry preview (form4), balances, journal, reports, documents, More (and scrolled down, more2) and
          plugins, in both themes, 480 x 853 WebP. Then run tools/build-tour.py, which draws the tour
          animation and the phones montage from them, and tools/capture-widget.py, which draws the widget
          pictures. tools/build-graphics.py makes the Balance Sheet comparison from the Balance Sheet (written as sheet).
  fdroid  the store listing's eight phone screenshots, 1.png to 8.png in fastlane/.../phoneScreenshots:
          Home, Journal, the entry preview, Balances, Reports, Documents, More, and Home in the dark theme.

`readme` and `fdroid` write when they were captured, and from which commit, to docs/assets/screenshots/
capture.json, which tools/check-site-screens.py reads to say when the app's screens have changed since.

It replaces the ten-step recipe in fixtures/site-screenshots/README.md. What it does:

  1. Puts the emulator in the state the set was made in: 1080 x 1920 at 420 dpi, font scale 1,
     the system status bar in demo mode at 09:41, and the clock on 2026-09-18, the day after the
     invented `household` ledger's last entry. Without a fixed clock "This month" on Home would
     show an empty month. Setting the clock needs a rootable image (a `google_apis` emulator, not
     a Play one); on any other device it stops with that reason.
  2. Clears the app's data, copies the ledger in, makes it the open project, and writes the
     appearance for the theme being captured.
  3. Drives the app by what is written on the screen (uiautomator), never by pixel positions, so
     a layout change does not break it, and a renamed label stops it with a clear message.
  4. Takes each screen, and writes `<id>-<theme>-1080.webp` and `<id>-<theme>-540.webp`.
  5. Records what it used in the `capture` block of `manifest.json`.

The screens to capture are the ones listed in `manifest.json` (its `screens` hold the captions and
alt text people wrote; this script never edits them). `--only` captures any screen the script knows,
whether or not the manifest lists it, and leaves the manifest alone.

Needs `adb`, ImageMagick's `magick`, a running emulator with the Expert debug build installed
(`./gradlew :app:installExpertDebug`), and a rootable image. Nothing leaves the machine.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FIXTURE = ROOT / "fixtures" / "site-screenshots" / "household"
DEFAULT_OUT = ROOT / "site" / "assets" / "screenshots"
PACKAGE = "io.github.pintofi.beanbook.expert.debug"
ACTIVITY = "io.github.pintofi.beanbook.app.MainActivity"
# The day the screens are taken: after the household ledger's last entry (2026-09-17), so "This month"
# on Home holds that month's figures. Fixed, so a screenshot taken in any real month looks the same.
CLOCK = "2026-09-18"
STATUS_BAR_TIME = "0941"
SIZE, DENSITY = "1080x1920", "420"


class Stop(Exception):
    """Something the script cannot get past; the message says what to do."""


class Device:
    def __init__(self, serial=None):
        self.prefix = ["adb"] + (["-s", serial] if serial else [])

    def run(self, *args, check=True, binary=False):
        result = subprocess.run(self.prefix + list(args), capture_output=True)
        if check and result.returncode != 0:
            raise Stop(f"adb {' '.join(args)} failed: {result.stderr.decode(errors='replace').strip()}")
        return result.stdout if binary else result.stdout.decode(errors="replace")

    def shell(self, command, check=True):
        return self.run("shell", command, check=check)

    # --- what is on the screen ---------------------------------------------------------------
    def dump(self):
        """The screen as uiautomator describes it. It refuses while the screen is busy, so it is asked again."""
        for _ in range(8):
            said = self.shell("rm -f /sdcard/capture-ui.xml; uiautomator dump /sdcard/capture-ui.xml 2>&1", check=False)
            xml = self.run("exec-out", "cat", "/sdcard/capture-ui.xml", check=False, binary=True)
            if xml.startswith(b"<?xml"):
                return ET.fromstring(xml)
            time.sleep(2)
        raise Stop(f"the screen could not be read: {said.strip()}")

    def nodes(self):
        found = []
        for node in self.dump().iter("node"):
            bounds = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if not bounds:
                continue
            x1, y1, x2, y2 = map(int, bounds.groups())
            found.append((node.get("text", "").strip(), node.get("content-desc", "").strip(),
                          ((x1 + x2) // 2, (y1 + y2) // 2)))
        return found

    def locate(self, label, prefix=False):
        nodes = self.nodes()
        # A freshly booted emulator often shows "System UI isn't responding" over the app. It is not the
        # app's, and it hides what is being photographed, so it is answered the way a person would.
        for text, desc, centre in nodes:
            if text == "Wait" and any(t.startswith("System UI isn't responding") or t.endswith("isn't responding")
                                      for t, _, _ in nodes):
                self.shell(f"input tap {centre[0]} {centre[1]}")
                time.sleep(1.0)
                return self.locate(label, prefix)
        for text, desc, centre in nodes:
            for have in (text, desc):
                if have and (have.startswith(label) if prefix else have == label):
                    return centre
        return None

    def rect(self, label, prefix=False):
        """Where the element called [label] is, as (left, top, right, bottom) in pixels, or None."""
        for node in self.dump().iter("node"):
            bounds = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            for have in (node.get("text", "").strip(), node.get("content-desc", "").strip()):
                if bounds and have and (have.startswith(label) if prefix else have == label):
                    return tuple(map(int, bounds.groups()))
        return None

    def wait_for(self, label, timeout=25, prefix=False):
        end = time.time() + timeout
        while time.time() < end:
            centre = self.locate(label, prefix)
            if centre:
                return centre
            time.sleep(0.7)
        raise Stop(f'"{label}" never appeared on the screen within {timeout} s; the app text may have '
                   "changed, so update the step in tools/capture-screens.py")

    def tap(self, label, prefix=False, timeout=25):
        x, y = self.wait_for(label, timeout, prefix)
        self.shell(f"input tap {x} {y}")
        time.sleep(1.0)

    def tab(self, label):
        """Opens a tab of the bottom bar, leaving whatever page is over it first: pages cover the whole window."""
        for _ in range(5):
            if self.locate("Journal") and self.locate("Balances"):
                break
            self.shell("input keyevent BACK")
            time.sleep(1.2)
        self.tap(label)

    def scroll_to(self, label, prefix=False, swipes=10):
        """Scrolls a list down until `label` is on screen."""
        for _ in range(swipes):
            if self.locate(label, prefix):
                return
            self.swipe_up()
        raise Stop(f'"{label}" was not found after scrolling')

    def drag(self, start, end):
        """Moves a list by the finger's travel and no further: a swipe flings it a different distance each time."""
        moves = [start + (end - start) * step // 8 for step in range(1, 9)]
        self.shell(f"input motionevent DOWN 540 {start}; "
                   + "".join(f"input motionevent MOVE 540 {y}; " for y in moves)
                   + f"sleep 0.4; input motionevent MOVE 540 {end}; input motionevent UP 540 {end}")

    def swipe_up(self):
        self.drag(1300, 450)
        time.sleep(0.8)

    def png(self):
        return self.run("exec-out", "screencap", "-p", binary=True)


# --- preparing the device ----------------------------------------------------------------------

def prepare(dev, package):
    if dev.run("get-state", check=False).strip() != "device":
        raise Stop("no emulator is running; start one (API 36, google_apis) and install the Expert debug build")
    if f"package:{package}" not in dev.shell("pm list packages " + package):
        raise Stop(f"{package} is not installed; run ./gradlew :app:installExpertDebug")
    root = dev.run("root", check=False)
    # Becoming root restarts adbd, and the device is offline until it is back.
    for _ in range(30):
        time.sleep(2)
        if "uid=0" in dev.shell("id", check=False):
            break
    else:
        raise Stop(f"this device cannot be rooted ({root.strip()}), so its clock cannot be set; use a google_apis "
                   "emulator image (one without Play), which the capture needs so that 'This month' is the same "
                   "every time")
    dev.shell("settings put global auto_time 0; settings put global auto_time_zone 0")
    y, m, d = CLOCK.split("-")
    dev.shell(f"date {m}{d}0941{y}.00")
    dev.shell("am broadcast -a android.intent.action.TIME_SET >/dev/null")
    dev.shell(f"wm size {SIZE}; wm density {DENSITY}; settings put system font_scale 1.0")
    dev.shell("settings put global sysui_demo_allowed 1")
    for command in (
        "command enter",
        f"command clock -e hhmm {STATUS_BAR_TIME}",
        "command battery -e level 100 -e plugged false",
        "command network -e wifi show -e level 4 -e fully true",
        "command network -e mobile hide",
        "command notifications -e visible false",
    ):
        dev.shell(f"am broadcast -a com.android.systemui.demo -e {command} >/dev/null")
    date = dev.shell("date +%Y-%m-%d").strip()
    if date != CLOCK:
        raise Stop(f"the device clock is {date}, not {CLOCK}")


def reset_app(dev, package, theme, dynamic=False):
    dev.shell(f"am force-stop {package}")
    dev.shell(f"pm clear {package} >/dev/null")
    dev.shell(f"pm grant {package} android.permission.POST_NOTIFICATIONS", check=False)
    dev.shell("rm -rf /data/local/tmp/household")
    dev.run("push", str(FIXTURE), "/data/local/tmp/")
    dev.shell("chmod -R a+rX /data/local/tmp/household")  # pushed as root, read by the app's own user
    dev.shell(
        f"run-as {package} sh -c 'mkdir -p files/projects files/state && cp -r /data/local/tmp/household "
        f"files/projects/ && printf household > files/state/active-project && "
        # No What's new sheet and no tour over the screens: both are recorded as already shown.
        f"printf \"99.0.0\\n\" > files/state/whats-new && printf \"seen\\n\" > files/state/tour && "
        f"printf \"{theme.upper()}\\n{str(dynamic).lower()}\\n\" > files/state/appearance'"
    )
    dev.shell("rm -rf /data/local/tmp/household")


def start(dev, package):
    dev.shell(f"am start -n {package}/{ACTIVITY} >/dev/null")
    dev.wait_for("Net worth", timeout=60, prefix=True)
    time.sleep(2.5)  # the figures settle


# --- the screens -------------------------------------------------------------------------------
# Each step leaves the app on the screen to photograph. Several build on the one before, so they run
# in this order; `--only` runs the ones asked for in this order too.

def home(dev):
    dev.tab("Home")
    dev.wait_for("Net worth", prefix=True)
    time.sleep(1.5)


def journal(dev):
    dev.tab("Journal")
    dev.wait_for("Filters", prefix=True)
    time.sleep(1.5)


def entry(dev):
    # An existing entry, opened and cloned: the form as it looks with something in it.
    dev.tab("Journal")
    dev.scroll_to("2026-09-12, Corner grocer", prefix=True)  # month headings push it down
    dev.tap("2026-09-12, Corner grocer", prefix=True)
    dev.tap("Clone")
    dev.wait_for("Save entry")
    time.sleep(1.0)


def detail(dev):
    """An entry opened, with its postings, its document and its floating Clone and Edit bar."""
    dev.tab("Journal")
    dev.scroll_to("2026-09-12, Corner grocer", prefix=True)  # month headings push it down
    dev.tap("2026-09-12, Corner grocer", prefix=True)
    dev.wait_for("Clone")
    time.sleep(1.0)


def close_detail(dev):
    dev.tap("Close")
    time.sleep(0.8)


def preview(dev):
    if not dev.locate("Save entry"):
        entry(dev)
    for _ in range(10):
        if dev.locate("Will be written as", prefix=True):
            break
        dev.swipe_up()
    else:
        raise Stop('"Will be written as" was not found below the entry form')
    for _ in range(6):  # its button is under the preview, and a note points at it
        if dev.locate("Save as template"):
            break
        dev.drag(1300, 1150)
        time.sleep(0.6)
    time.sleep(0.8)


def close_form(dev):
    """Leaves the cloned entry. It holds typed text, so the app asks whether to discard it."""
    dev.tap("Close the entry form")
    end = time.time() + 3
    while time.time() < end:
        centre = dev.locate("Discard")  # the button; the dialog's title also starts with the word
        if centre:
            dev.shell(f"input tap {centre[0]} {centre[1]}")
            time.sleep(1.0)
            return
        time.sleep(0.5)


def balances(dev):
    dev.tab("Balances")
    dev.wait_for("Filters", prefix=True)
    time.sleep(1.5)


def reports(dev):
    dev.tab("Reports")
    time.sleep(35)  # Fava draws its charts after the page loads; there is nothing on screen to wait for


def documents(dev):
    dev.tab("More")
    dev.scroll_to("Documents", prefix=True)
    dev.tap("Documents", prefix=True)
    dev.tap("Organize")
    time.sleep(1.5)


def more(dev):
    more_top(dev)  # More keeps its scroll position
    time.sleep(1.0)


def more_top(dev):
    """More from its first row, whatever the last screen left it scrolled to."""
    dev.tab("More")
    for _ in range(3):
        dev.shell("input swipe 540 450 540 1500 250")
        time.sleep(0.5)
    dev.wait_for("Ledgers", prefix=True)


def more_from(dev, label):
    """More scrolled so that [label] is the first row under the top bar.

    The pages of More are taken one after another: each starts at the row after the last one the page before
    showed whole, so every row appears in a picture and none is cut off at an edge.
    """
    more_top(dev)
    last, still = None, 0
    for _ in range(80):
        box = dev.rect(label)
        # The end of the list is the other stop: a short page cannot bring the row all the way up.
        still = still + 1 if box and box == last else 0
        if box and (box[1] <= 420 or still >= 2):
            time.sleep(0.8)
            return
        last = box
        dev.drag(1300, 1100)
        time.sleep(0.6)
    raise Stop(f'More could not be scrolled so that "{label}" is at the top')


def more_end(dev):
    """The second page of More, from Backup."""
    more_from(dev, "Backup")


def more_app(dev):
    """The third page of More, from Scripts."""
    more_from(dev, "Scripts")


def more_last(dev):
    """The last page of More: scrolled to the end, so the rows after Diagnostics are all in view."""
    more_top(dev)
    dev.scroll_to("Restart the app", prefix=True)
    time.sleep(1.0)


def plugins(dev):
    more_top(dev)  # More keeps its scroll position, and Plugins may be above it
    dev.scroll_to("Plugins", prefix=True)
    dev.tap("Plugins", prefix=True)
    time.sleep(1.5)


# id -> (step, what to do afterwards to get back to a known place): the form is closed after the two
# screens that leave it open.
SCREENS = {
    "home": (home, None),
    "journal": (journal, None),
    "detail": (detail, close_detail),
    "entry": (entry, close_form),
    "preview": (preview, close_form),
    "balances": (balances, None),
    "reports": (reports, None),
    "documents": (documents, None),
    "more": (more, None),
    "more_end": (more_end, None),
    "more_app": (more_app, None),
    "more_last": (more_last, None),
    "plugins": (plugins, None),
}
ORDER = list(SCREENS)


# --- output ------------------------------------------------------------------------------------

README_DIR = ROOT / "docs" / "assets" / "screenshots"
FDROID_DIR = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images" / "phoneScreenshots"
STAMP = README_DIR / "capture.json"
# What the README calls each screen it shows.
README_NAMES = {"home": "home", "detail": "entry", "preview": "form4", "balances": "balances", "journal": "journal",
                "reports": "reports", "documents": "documents", "more": "more", "more_end": "more2", "more_app": "more3", "more_last": "more4", "plugins": "plugins",
                "sheet": "sheet"}
# The store listing, in the order it shows: (file number, screen, theme).
FDROID_SET = [(1, "home", "light"), (2, "journal", "light"), (3, "preview", "light"), (4, "balances", "light"),
              (5, "reports", "light"), (6, "documents", "light"), (7, "more", "light"), (8, "home", "dark")]


def encode_readme(png, out_dir, screen, theme):
    with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as handle:
        handle.write(png)
        path = handle.name
    try:
        subprocess.run(["magick", path, "-strip", "-resize", "480x853!", "-quality", "82",
                        str(out_dir / f"{README_NAMES[screen]}-{theme}.webp")], check=True)
    finally:
        os.unlink(path)


def encode_fdroid(png, out_dir, number):
    with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as handle:
        handle.write(png)
        path = handle.name
    try:
        subprocess.run(["magick", path, "-strip", str(out_dir / f"{number}.png")], check=True)
    finally:
        os.unlink(path)


def write_stamp(profile, themes):
    stamp = json.loads(STAMP.read_text(encoding="utf-8")) if STAMP.exists() else {}
    stamp[profile] = {"on": time.strftime("%Y-%m-%d"), "app": app_version(), "commit": git("rev-parse", "HEAD"),
                      "device": f"Android emulator, {SIZE} at {DENSITY} dpi, font scale 1.0, en-US, portrait",
                      "fixture": "fixtures/site-screenshots/household", "clock": CLOCK, "themes": themes}
    STAMP.write_text(json.dumps(stamp, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def encode(png, out_dir, name):
    with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as handle:
        handle.write(png)
        path = handle.name
    try:
        subprocess.run(["magick", path, "-strip", "-quality", "82", str(out_dir / f"{name}-1080.webp")], check=True)
        subprocess.run(["magick", path, "-strip", "-resize", "540x960", "-quality", "80",
                        str(out_dir / f"{name}-540.webp")], check=True)
    finally:
        os.unlink(path)


def app_version():
    text = (ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    return re.search(r'versionName\s*=\s*"([^"]+)"', text).group(1)


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True).stdout.strip()


def capture_set(args):
    """The README's or the store listing's pictures: the screens they show, in the themes they show them."""
    if args.profile == "readme":
        out = args.out or README_DIR
        themes = args.themes.split(",")
        steps = [(theme, [name for name in ORDER if name in README_NAMES]) for theme in themes]
    else:
        out = args.out or FDROID_DIR
        themes = ["light", "dark"]
        steps = [(theme, [s for _, s, t in FDROID_SET if t == theme]) for theme in themes]
    if args.only:
        wanted = args.only.split(",")
        steps = [(theme, [s for s in names if s in wanted]) for theme, names in steps]
    if not shutil.which("magick") or not shutil.which("adb"):
        print("capture: needs adb and ImageMagick's magick on the PATH", file=sys.stderr)
        return 1
    if args.dry_run:
        print(f"would capture {steps} into {out}")
        return 0
    out.mkdir(parents=True, exist_ok=True)
    dev = Device(args.serial)
    try:
        prepare(dev, args.package)
        for theme, names in steps:
            if not names:
                continue
            reset_app(dev, args.package, theme)
            start(dev, args.package)
            for screen in [s for s in ORDER if s in names]:
                step, after = SCREENS[screen]
                step(dev)
                png = dev.png()
                if args.profile == "readme":
                    encode_readme(png, out, screen, theme)
                else:
                    encode_fdroid(png, out, next(n for n, s, t in FDROID_SET if s == screen and t == theme))
                print(f"captured {screen}-{theme}")
                if after:
                    after(dev)
        if args.profile == "readme" and (not args.only or "sheet" in args.only.split(",")):
            for theme in themes:
                balance_sheet(dev, args.package, theme, out)
    except Stop as stop:
        print(f"capture: {stop}", file=sys.stderr)
        return 1
    finally:
        dev.shell("am broadcast -a com.android.systemui.demo -e command exit >/dev/null", check=False)
        dev.shell("wm size reset; wm density reset", check=False)
    if not args.only:
        write_stamp(args.profile, themes)
        print(f"wrote {STAMP}")
    return 0


def balance_sheet(dev, package, theme, out):
    """Reports opened on the Balance Sheet and scrolled to its tables, for the comparison with desktop Fava.

    Fava's page is not readable by uiautomator, so nothing in it can be tapped by name. A Fava option in the
    device's copy of the ledger opens it there instead.
    """
    reset_app(dev, package, theme)
    option = '2026-01-01 custom \\"fava-option\\" \\"default-page\\" \\"balance_sheet/\\"'
    dev.shell(f"""run-as {package} sh -c 'echo "{option}" >> files/projects/household/main.beancount'""")
    start(dev, package)
    reports(dev)
    dev.swipe_up()
    encode_readme(dev.png(), out, "sheet", theme)
    print(f"captured sheet-{theme}")


def resolve_notes(dev, screen):
    """Where each numbered note of [screen] points, read from the screen itself, so the notes follow the layout.

    A note names the element it is about (`target`, matched on its text or description, or on how it starts when
    `prefix` is set); its point is the middle of that element, in percent of the screen. A note that cannot be
    found stops the capture: the screen changed and the note needs a new target. A note with `fixed` points at a
    place that is not an element (a web page), keeps the point it has, and is checked by hand: see
    tools/build-gallery.py.
    """
    width, height = map(int, SIZE.split("x"))
    taken = []
    for note in screen.get("notes", []):
        if note.get("fixed"):
            continue
        box = dev.rect(note["target"], note.get("prefix", False))
        if not box:
            raise Stop(f'{screen["id"]}: the note "{note["label"]}" points at "{note["target"]}", which is not on the '
                       "screen; give the note a target that is, in site/assets/screenshots/manifest.json")
        cx, cy = place_note(box, taken, width)
        taken.append((cx, cy))
        note["x"] = round(cx / width * 100, 1)
        note["y"] = round(cy / height * 100, 1)
        note.pop("tag", None)


MARKER = 26  # radius of a note marker on the 1080 pixel wide picture


def place_note(box, taken, width):
    """The centre of the marker for the element at [box]: always right beside it, on its right.

    The marker sits just past the element's right edge at its middle height, or against the picture's right edge
    for an element that runs that far. It may lie over text or a button the note does not name. Two markers never
    overlap: a later one is moved down until clear.
    Returns (x, y) in pixels.
    """
    left, top, right, bottom = box
    x = min(right + MARKER + 4, width - MARKER)
    y = (top + bottom) // 2
    while any(abs(x - t[0]) < 2 * MARKER and abs(y - t[1]) < 2 * MARKER for t in taken):
        y += MARKER
    return x, y


def image_hash(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--profile", choices=("site", "readme", "fdroid"), default="site")
    parser.add_argument("--out", type=Path, default=None, help="where to write; the profile's own folder if left out")
    parser.add_argument("--themes", default="light,dark")
    parser.add_argument("--only", help="comma-separated screen ids; any the script knows")
    parser.add_argument("--serial", default=os.environ.get("ANDROID_SERIAL"))
    parser.add_argument("--package", default=PACKAGE)
    parser.add_argument("--dry-run", action="store_true", help="check the manifest and the tools, touch no device")
    args = parser.parse_args()

    if args.profile != "site":
        return capture_set(args)
    args.out = args.out or DEFAULT_OUT
    manifest_path = DEFAULT_OUT / "manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.exists() else {"screens": []}
    listed = [s["id"] for s in manifest["screens"]]
    wanted = args.only.split(",") if args.only else listed
    if not wanted:
        print("capture: manifest.json lists no screens; add some, or name them with --only", file=sys.stderr)
        return 1
    unknown = [s for s in wanted if s not in SCREENS]
    if unknown:
        print(f"capture: no step for {unknown}; the script knows {ORDER}", file=sys.stderr)
        return 1
    if not shutil.which("magick") or not shutil.which("adb"):
        print("capture: needs adb and ImageMagick's magick on the PATH", file=sys.stderr)
        return 1
    themes = args.themes.split(",")
    order = [s for s in ORDER if s in wanted]
    if args.dry_run:
        print(f"would capture {order} in {themes} into {args.out}")
        return 0

    args.out.mkdir(parents=True, exist_ok=True)
    dev = Device(args.serial)
    try:
        prepare(dev, args.package)
        for theme in themes:
            reset_app(dev, args.package, theme)
            start(dev, args.package)
            for screen in order:
                step, after = SCREENS[screen]
                step(dev)
                by_id = {s["id"]: s for s in manifest["screens"]}
                if theme == themes[0] and screen in by_id:
                    resolve_notes(dev, by_id[screen])
                encode(dev.png(), args.out, f"{screen}-{theme}")
                if theme == themes[0] and screen in by_id and not any(n.get("fixed") for n in by_id[screen].get("notes", [])):
                    by_id[screen]["notes_image"] = image_hash(args.out / f"{screen}-{theme}-1080.webp")
                print(f"captured {screen}-{theme}")
                if after:
                    after(dev)
    except Stop as stop:
        print(f"capture: {stop}", file=sys.stderr)
        return 1
    finally:
        dev.shell("am broadcast -a com.android.systemui.demo -e command exit >/dev/null", check=False)
        dev.shell("wm size reset; wm density reset", check=False)

    if args.only:
        manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    else:
        manifest["capture"] = {
            "on": time.strftime("%Y-%m-%d"),
            "app": app_version(),
            "commit": git("rev-parse", "HEAD"),
            "device": f"Android emulator, {SIZE} at {DENSITY} dpi, font scale 1.0, en-US, portrait",
            "fixture": "fixtures/site-screenshots/household",
            "clock": CLOCK,
            "themes": themes,
        }
        manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(f"wrote {manifest_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
