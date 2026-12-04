#!/usr/bin/env python3
"""Builds the README's tour animation and phones montage from its captured screens.

    python3 tools/build-tour.py            write docs/assets/tour-{light,dark}.svg and phones-{light,dark}.webp
    python3 tools/build-tour.py --check    exit 1 if a tour SVG is not what the screens would give

The screens are the 480 x 853 WebP files that `tools/capture-screens.py --profile readme` writes into
docs/assets/screenshots. The tour is plain text over those bytes, so the same screens always give the same
SVG and CI can check it. The phones montage is drawn with ImageMagick, whose encoder differs between
versions, so it is rebuilt but not checked byte for byte.
"""
import base64
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "docs" / "assets" / "screenshots"
OUT = ROOT / "docs" / "assets"

# (file in SHOTS, label under the phone), in the order the tour shows them.
TOUR = [("home", "Home"), ("journal", "Journal"), ("form4", "New entry"), ("balances", "Balances"),
        ("reports", "Reports"), ("documents", "Documents"), ("more", "More")]
TITLE = "A tour of the app: Home, Journal, the New entry preview, Balances, Reports, Documents and More, one after another."
HOLD, CHANGE = 3.0, 0.7
THEMES = {"light": {"body": "#101413", "label": "#16201e"}, "dark": {"body": "#0d1211", "label": "#e4eae7"}}
FONT = "system-ui,-apple-system,Segoe UI,Roboto,sans-serif"


def pct(x):
    return f"{x:.3f}%"


def keyframes(n):
    slot = 100 / n
    hold = slot * HOLD / (HOLD + CHANGE)
    out = []
    for i in range(n):
        a, h, b = slot * i, slot * i + hold, slot * (i + 1)
        shown, gone = "opacity:1;transform:translateX(0) scale(1)", "opacity:0;transform:translateX(-36px) scale(1.012)"
        held, coming = "opacity:1;transform:translateX(0) scale(1.012)", "opacity:0;transform:translateX(36px) scale(1)"
        if i == 0:
            frames = [("0%", shown), (pct(h), held), (pct(b), gone),
                      (pct(slot * (n - 1) + hold), coming), ("100%", shown)]
        else:
            frames = [(f"0%,{pct(slot * (i - 1) + hold)}", coming), (pct(a), shown), (pct(h), held), (pct(b), gone)]
            if i < n - 1:
                frames.append(("100%", gone))
        out.append(f"@keyframes k{i}{{" + "".join(f"{k}{{{v}}}" for k, v in frames) + "}")
        total = (HOLD + CHANGE) * n
        out.append(f".s{i}{{animation:k{i} {total:g}s cubic-bezier(.3,.1,.2,1) infinite}}"
                   f".l{i}{{animation:k{i} {total:g}s linear infinite}}")
    return "".join(out)


def tour(theme):
    colour = THEMES[theme]
    images, labels = [], []
    for i, (name, label) in enumerate(TOUR):
        data = base64.b64encode((SHOTS / f"{name}-{theme}.webp").read_bytes()).decode()
        images.append(f'<image class="s s{i}" x="12" y="12" width="316" height="562" preserveAspectRatio="xMidYMid slice"'
                      f' clip-path="url(#scr)" href="data:image/webp;base64,{data}"/>')
        labels.append(f'<text class="l l{i}" x="170" y="678" text-anchor="middle" font-family="{FONT}" font-size="17"'
                      f' font-weight="600" fill="{colour["label"]}">{label}</text>')
    style = ("svg{background:none}.s,.l{opacity:0}.s{transform-box:fill-box;transform-origin:center}"
             "@media (prefers-reduced-motion:reduce){.s,.l{animation:none!important}.s0,.l0{opacity:1}}" + keyframes(len(TOUR)))
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 340 700" width="340" height="700" role="img" aria-labelledby="t">'
            f'<title id="t">{TITLE}</title><style>{style}</style>'
            '<defs><clipPath id="scr"><rect x="12" y="12" width="316" height="562" rx="26"/></clipPath></defs>'
            f'<rect x="2" y="2" width="336" height="588" rx="40" fill="{colour["body"]}" stroke="#3b4643" stroke-width="2"/>'
            '<rect x="12" y="12" width="316" height="562" rx="26" fill="#000"/>'
            + "".join(images) + "".join(labels) + "</svg>")


def magick(*args):
    subprocess.run(["magick", *map(str, args)], check=True)


def phone(screen, out, theme, scale, angle):
    """One phone: the screen with rounded corners in a dark body, scaled, turned and given a soft shadow."""
    body = THEMES[theme]["body"]
    magick(screen, "-alpha", "set", "(", "-size", "480x853", "xc:none", "-fill", "white", "-draw",
           "roundrectangle 0,0 479,852 38,38", ")", "-compose", "DstIn", "-composite", out.with_suffix(".screen.png"))
    magick("-size", "508x881", "xc:none", "-fill", body, "-stroke", "#3b4643", "-strokewidth", "2", "-draw",
           "roundrectangle 1,1 506,879 54,54", out.with_suffix(".screen.png"), "-geometry", "+14+14", "-composite",
           "-background", "none", "-resize", f"{scale * 100}%", "-rotate", angle,
           "(", "+clone", "-background", "black", "-shadow", "45x14+0+10", ")", "+swap", "-background", "none",
           "-layers", "merge", "+repage", out)
    out.with_suffix(".screen.png").unlink()


def phones(theme):
    with tempfile.TemporaryDirectory() as tmp:
        parts = {}
        for name, scale, angle in (("journal", 0.8, -8), ("reports", 0.8, 8), ("home", 0.9, 0)):
            parts[name] = Path(tmp) / f"{name}.png"
            phone(SHOTS / f"{name}-{theme}.webp", parts[name], theme, scale, angle)
        # The side phones sit against the canvas edges, so a turned phone is never cut off.
        magick("-size", "1200x850", "xc:none", "-gravity", "northwest", parts["journal"], "-geometry", "+0+60", "-composite",
               "-gravity", "northeast", parts["reports"], "-geometry", "+0+60", "-composite",
               "-gravity", "north", parts["home"], "-geometry", "+0+10", "-composite",
               "-quality", "82", OUT / "screenshots" / f"phones-{theme}.webp")


def main():
    check = "--check" in sys.argv
    stale = []
    for theme in THEMES:
        svg = tour(theme)
        path = OUT / f"tour-{theme}.svg"
        if check:
            if not path.exists() or path.read_text(encoding="utf-8") != svg:
                stale.append(path.name)
        else:
            path.write_text(svg, encoding="utf-8")
    if check:
        if stale:
            print(f"build-tour: {', '.join(stale)} out of date; run tools/build-tour.py", file=sys.stderr)
            return 1
        return 0
    for theme in THEMES:
        phones(theme)
    return 0


if __name__ == "__main__":
    sys.exit(main())
