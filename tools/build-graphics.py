#!/usr/bin/env python3
"""Draws the three pictures that are laid out, not captured: the store's feature graphic, the social preview
and the README's Balance Sheet comparison.

    python3 tools/build-graphics.py --fava /path/to/bin/fava

The first two show the captured Home screen, so run it after tools/capture-screens.py. --fava is a desktop Fava
of the versions the app bundles (its environment also holds Beancount, which adds up the figures quoted). The
pages are HTML with the repository's own fonts, photographed by headless Firefox. Needs firefox and magick.
"""
import argparse
import base64
import re
import shutil
import socket
import subprocess
import sys
import tempfile
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FIXTURE = ROOT / "fixtures" / "site-screenshots" / "household"
SITE = ROOT / "site" / "assets"
SHOTS = ROOT / "docs" / "assets" / "screenshots"
FEATURE = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images" / "featureGraphic.png"


def data(path, mime):
    return f"data:{mime};base64,{base64.b64encode(path.read_bytes()).decode()}"


def fonts():
    faces = [("Title", "archivo-variable", "100 900"), ("Body", "roboto-regular", "400"),
             ("Body", "roboto-medium", "500"), ("Mono", "roboto-mono-regular", "400")]
    return "".join(
        f"@font-face{{font-family:{family};font-weight:{weight};font-stretch:62% 125%;"
        f"src:url({data(SITE / 'fonts' / (name + '.woff2'), 'font/woff2')})}}"
        for family, name, weight in faces)


def shoot(html, width, height, out, work):
    """Photographs [html] at [width] by [height] and writes it to [out] in the format its name says."""
    page, png, profile = work / "page.html", work / "page.png", work / "profile"
    page.write_text(f"<!doctype html><meta charset=utf-8><style>{fonts()}"
                    f"*{{margin:0;padding:0;box-sizing:border-box}}body{{width:{width}px;height:{height}px;"
                    "overflow:hidden;position:relative;font-family:Body}div,img,span{position:absolute;"
                    f"white-space:nowrap}}</style>{html}", encoding="utf-8")
    profile.mkdir(exist_ok=True)
    png.unlink(missing_ok=True)
    subprocess.run(["firefox", "--headless", "--no-remote", "--profile", str(profile),
                    f"--window-size={width},{height}", "--screenshot", str(png), page.as_uri()],
                   check=True, timeout=120, capture_output=True)
    subprocess.run(["magick", str(png), "-strip", "-quality", "90", str(out)], check=True)


def card(theme, width, height, out, work):
    """The feature graphic (light) and the social preview (dark): one design at two sizes, drawn at 1280 by 640."""
    ink, soft, paper, accent, line, edge, shadow = {
        "light": ("#17201e", "#47534f", "#f3f5f1", "#0b6263", "#dde3de", "#101514", "#b4cbc8"),
        "dark": ("#e2e8e6", "#b4bfbc", "#0e1513", "#6fd3ca", "#1b2623", "#4b5a56", "#213a37"),
    }[theme]
    # The narrower picture keeps the same layout, scaled to its height and pulled together.
    scale = height / 640
    wide = width / scale
    phone = wide - 420
    home = data(SITE / "screenshots" / f"home-{theme}-1080.webp", "image/webp")
    html = (
        f"<div style='zoom:{scale};left:0;top:0;width:{wide}px;height:640px;background:{paper} "
        f"repeating-linear-gradient(transparent 0 39px,{line} 39px 40px)'>"
        f"<div style='left:0;top:0;width:100%;height:9px;background:{accent}'></div>"
        f"<div style='left:55px;top:0;width:8px;height:640px;border-left:2px solid {accent};"
        f"border-right:2px solid {accent};opacity:.55'></div>"
        f"<img src='{data(SITE / 'icon.svg', 'image/svg+xml')}' style='left:112px;top:92px;width:116px;height:116px'>"
        f"<div style='left:256px;top:135px;font:24px Mono;color:{accent}'>Beancount:Fava:Android</div>"
        f"<div style='left:110px;top:232px;font:800 107px/140px Title;font-stretch:125%;color:{ink}'>Beanbook</div>"
        f"<div style='left:112px;top:356px;width:666px;height:13px;border-top:4px solid {accent};"
        f"border-bottom:4px solid {accent}'></div>"
        f"<div style='left:112px;top:392px;font:500 35px/46px Body;color:{soft}'>Beancount’s plain-text double-entry"
        "<br>accounting, on your device.</div>"
        f"<div style='left:112px;top:512px;font:23px Mono;color:{accent}'>No account · No telemetry · GPL-2.0-only</div>"
        f"<div style='left:{phone}px;top:48px;width:314px;height:546px;transform:rotate(4.3deg);border-radius:34px;"
        f"border:3px solid {edge};background:{edge};box-shadow:16px 18px 0 {shadow}'>"
        f"<img src='{home}' style='left:4px;top:4px;width:300px;height:532px;border-radius:28px'></div>"
        f"<div style='left:{phone - 80}px;top:460px;width:124px;height:124px;border-radius:50%;background:{paper};"
        f"border:4px solid {accent};box-shadow:inset 0 0 0 7px {paper},inset 0 0 0 9px {accent}'>"
        f"<div style='left:0;top:35px;width:100%;text-align:center;font:18px/21px Mono;font-weight:700;color:{accent};"
        "transform:rotate(-12deg)'>IN<br>BALANCE</div></div></div>")
    shoot(html, width, height, out, work)


def figures(python):
    """The sample ledger's totals as the picture's caption quotes them, added up by Beancount itself."""
    code = ("import sys\nfrom collections import defaultdict\nfrom beancount import loader\n"
            "from beancount.core import data\nentries = loader.load_file(sys.argv[1])[0]\n"
            "totals = defaultdict(int)\n"
            "for e in entries:\n"
            "    for p in e.postings if isinstance(e, data.Transaction) else ():\n"
            "        parts = p.account.split(':')\n"
            "        for n in range(1, len(parts) + 1): totals[':'.join(parts[:n])] += p.units.number\n"
            "equity = -(totals['Assets'] + totals['Liabilities'])\n"
            "print(f\"Assets {totals['Assets']:.2f} (Bank {totals['Assets:Bank']:.2f}, Cash {totals['Assets:Cash']:.2f}), "
            "Liabilities {totals['Liabilities']:.2f} and Equity {equity:.2f} EUR.\")")
    return subprocess.run([python, "-c", code, str(FIXTURE / "main.beancount")],
                          check=True, capture_output=True, text=True).stdout.strip()


def shoot_fava(fava, work):
    """Desktop Fava's Balance Sheet of the sample ledger, from a copy so nothing is written beside the fixture."""
    ledger = work / "household"
    shutil.copytree(FIXTURE, ledger)
    with socket.socket() as free:
        free.bind(("127.0.0.1", 0))
        port = free.getsockname()[1]
    server = subprocess.Popen([fava, "-p", str(port), str(ledger / "main.beancount")],
                              stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for _ in range(60):
            try:
                with urllib.request.urlopen(f"http://127.0.0.1:{port}/", timeout=5) as answer:
                    base = answer.geturl().rsplit("/", 2)[0]
                break
            except OSError:
                time.sleep(0.5)
        else:
            raise SystemExit("build-graphics: Fava did not start")
        profile, png = work / "fava-profile", work / "fava.png"
        profile.mkdir()
        subprocess.run(["firefox", "--headless", "--no-remote", "--profile", str(profile), "--window-size=1400,700",
                        "--screenshot", str(png), f"{base}/balance_sheet/"], check=True, timeout=120,
                       capture_output=True)
        return png
    finally:
        server.terminate()
        server.wait(10)


def comparison(fava, theme, work, desktop):
    ink, soft, paper, border = {"light": ("#17201e", "#47534f", "#fcfbfc", "#c4c8c6"),
                                "dark": ("#e2e8e6", "#b4bfbc", "#0e1513", "#39433f")}[theme]
    python = str(Path(fava).parent / "python")
    lock = (ROOT / "engine-local" / "requirements.lock").read_text(encoding="utf-8")
    fava_version = re.search(r"(?m)^fava==([\d.]+)", lock).group(1)
    beancount = subprocess.run([python, "-c", "import beancount; print(beancount.__version__)"],
                               check=True, capture_output=True, text=True).stdout.strip()
    phone = data(SHOTS / f"sheet-{theme}.webp", "image/webp")
    html = (
        f"<div style='left:0;top:0;width:1580px;height:1170px;background:{paper};color:{soft};font:20px/32px Body'>"
        f"<div style='left:36px;top:27px;font:500 30px/40px Body;color:{ink}'>"
        "The same Balance Sheet, from the same Beancount file</div>"
        "<div style='left:36px;top:71px'>An invented household ledger, opened with the versions Beanbook bundles: "
        f"Fava {fava_version} and Beancount {beancount}.</div>"
        f"<div style='left:36px;top:145px;font-size:23px;color:{ink}'>Fava on a desktop</div>"
        f"<div style='left:1000px;top:145px;font-size:23px;color:{ink}'>Beanbook on Android</div>"
        f"<img src='{data(desktop, 'image/png')}' style='left:36px;top:190px;width:944px;height:473px;"
        f"border:1px solid {border}'>"
        f"<img src='{phone}' style='left:1000px;top:190px;width:544px;height:964px;border:1px solid {border}'>"
        f"<div style='left:36px;top:717px'>{figures(python)}<br>"
        "The figures are the same, because it is the same Beancount and Fava reading the same file.</div></div>")
    shoot(html, 1580, 1170, SHOTS / f"balance-sheet-compare-{theme}.webp", work)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--fava", default=shutil.which("fava"), help="desktop Fava's executable")
    args = parser.parse_args()
    if not args.fava or not shutil.which("firefox") or not shutil.which("magick"):
        print("build-graphics: needs --fava (or fava on the PATH), firefox and magick", file=sys.stderr)
        return 1
    with tempfile.TemporaryDirectory() as temp:
        work = Path(temp)
        card("light", 1024, 500, FEATURE, work)
        card("dark", 1280, 640, SITE / "social-preview.png", work)
        desktop = shoot_fava(args.fava, work)
        for theme in ("light", "dark"):
            comparison(args.fava, theme, work, desktop)
    print("drew the feature graphic, the social preview and the comparison")
    return 0


if __name__ == "__main__":
    sys.exit(main())
