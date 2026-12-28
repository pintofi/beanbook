#!/usr/bin/env python3
"""Draws the README's widget picture: the launcher with the Net worth and Account balances widgets placed.

    python3 tools/capture-widget.py [--serial emulator-5556]

Writes docs/assets/screenshots/widget-home-light.webp and -dark.webp (480 x 853). The dark one has
the whole device in dark mode, not only the app. Needs what tools/capture-screens.py needs
(a rootable API 36 google_apis emulator, with the Expert debug build installed), and its launcher
must be the stock one. Dynamic colour is on, so the widgets take their colours from the wallpaper, as on
a phone. The launcher is reset first, so no earlier widgets are left on the screen. The widgets are put
there the way a person does it: the launcher's own picker, a drag, and the resize handles.
"""
import argparse
import importlib.util
import os
import re
import subprocess
import sys
import tempfile
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("capture_screens", ROOT / "tools" / "capture-screens.py")
cs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cs)

OUT = ROOT / "docs" / "assets" / "screenshots"
# Where the side handles are dragged to: the launcher's own margins, so the widget fills the row.
EDGE_LEFT, EDGE_RIGHT = 40, 1040
LAUNCHER = "com.google.android.apps.nexuslauncher"
DOCK = 1537  # the height of the dock's icons on the 1080x1920 screen


def bounds_of(node):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    return tuple(map(int, m.groups())) if m else None


def find(dev, predicate):
    for node in dev.dump().iter("node"):
        if predicate(node) and bounds_of(node):
            return bounds_of(node)
    return None


def wait_find(dev, predicate, what, timeout=20):
    end = time.time() + timeout
    while time.time() < end:
        found = find(dev, predicate)
        if found:
            return found
        time.sleep(0.8)
    raise cs.Stop(f"{what} never appeared on the launcher; the launcher may differ from the stock one")


def centre(b):
    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2


def drag(dev, a, b, ms=1200):
    dev.shell(f"input draganddrop {a[0]} {a[1]} {b[0]} {b[1]} {ms}")
    time.sleep(1.2)


def place(dev, widget, drop, taller, accounts=()):
    """Add [widget] by dragging it from the picker to [drop], then stretch it across the screen and [taller] px down."""
    dev.shell("input keyevent KEYCODE_HOME")
    time.sleep(1.5)
    dev.shell("input swipe 540 1250 540 1252 1300")  # long press on an empty part of the workspace
    dev.tap("Widgets")
    dev.tap("Beanbook")
    preview = wait_find(dev, lambda n: n.get("content-desc") == widget, f'the "{widget}" widget in the picker')
    drag(dev, centre(preview), drop, 2500)
    if accounts:  # the balance widget asks which accounts first
        dev.wait_for("Which balances?")
        for account in accounts:
            dev.tap(account)
        dev.tap("Add this widget", prefix=True)
        time.sleep(2)
    wait_find(dev, lambda n: n.get("content-desc") == f"Widget Resize Frame for {widget}", f"the resize frame of {widget}")
    # The frame goes away after a few seconds, so where its handles are is read once, and each is dragged in
    # an order that leaves the others where they were: down first, then right, then left.
    where = {side: centre(wait_find(dev, lambda n, side=side: n.get("resource-id", "").endswith(f"widget_resize_{side}_handle"),
                                    f"the {side} handle of {widget}")) for side in ("bottom", "right", "left")}
    drag(dev, where["bottom"], (where["bottom"][0], where["bottom"][1] + taller), 700)
    drag(dev, where["right"], (EDGE_RIGHT, where["right"][1]), 700)
    drag(dev, where["left"], (EDGE_LEFT, where["left"][1]), 700)


def dock(dev):
    """Put Beanbook in the dock's middle place: left alone, the launcher suggests whichever app it likes there."""
    dev.shell("input keyevent KEYCODE_HOME")
    time.sleep(1.5)
    dev.shell("input swipe 540 1500 540 500 200")  # the list of apps
    icon = wait_find(dev, lambda n: n.get("text") == "Beanbook", "Beanbook in the list of apps")
    drag(dev, centre(icon), (540, DOCK), 2500)


def capture(dev, theme):
    dev.shell(f"cmd uimode night {'yes' if theme == 'dark' else 'no'}")
    cs.reset_app(dev, cs.PACKAGE, theme, dynamic=True)
    dev.shell(f"am force-stop {LAUNCHER}; pm clear {LAUNCHER} >/dev/null")
    cs.start(dev, cs.PACKAGE)
    dev.wait_for("Home", timeout=40)
    time.sleep(6)  # the widgets read what the app has worked out
    place(dev, "Net worth", (540, 640), 190)
    place(dev, "Account balances", (540, 980), 190,
          accounts=("Assets:Bank:Checking", "Assets:Cash", "Expenses:Food:Groceries"))
    dock(dev)
    dev.shell("input keyevent KEYCODE_HOME")  # lets go of the resize frame
    time.sleep(5)
    out = OUT / f"widget-home-{theme}.webp"
    with tempfile.NamedTemporaryFile(suffix=".png") as handle:
        handle.write(dev.png())
        handle.flush()
        subprocess.run(["magick", handle.name, "-strip", "-resize", "480x853!", "-quality", "82", str(out)], check=True)
    print(f"wrote {out}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--serial", default=os.environ.get("ANDROID_SERIAL"))
    args = parser.parse_args()
    if not (cs.shutil.which("magick") and cs.shutil.which("adb")):
        print("capture-widget: needs adb and ImageMagick's magick on the PATH", file=sys.stderr)
        return 1
    dev = cs.Device(args.serial)
    try:
        for theme in ("light", "dark"):
            cs.prepare(dev, cs.PACKAGE)  # sets the clock, which the widgets print, back for each theme
            capture(dev, theme)
    except cs.Stop as stop:
        print(f"capture-widget: {stop}", file=sys.stderr)
        return 1
    finally:
        dev.shell("am broadcast -a com.android.systemui.demo -e command exit >/dev/null", check=False)
        dev.shell("dumpsys battery reset", check=False)
        dev.shell("wm size reset; wm density reset; cmd uimode night no", check=False)
    return 0


if __name__ == "__main__":
    sys.exit(main())
