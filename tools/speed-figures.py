#!/usr/bin/env python3
"""Draws the README's speed chart and table from the measured figures, and checks the drawing.

    python3 tools/speed-figures.py           rewrite docs/assets/speed-{light,dark}.svg and the README block
    python3 tools/speed-figures.py --check   exit 1 if any of them is not what would be drawn now

The figures are in docs/speed/phone.md, emulator.md and computer.md: the tables tools/measure-release.py
prints, saved as they came out. The chart and the table are both drawn from them, so they cannot disagree,
and a figure changed by hand fails the check. The text in the chart is outlines of Roboto glyphs, as in the
badges (tools/badges.py), so it looks the same everywhere and nothing has to be installed to read it.

Needs fontTools and brotli (`pip install fonttools brotli`).
"""
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import badges  # noqa: E402  (also the guard for fontTools)

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "docs" / "speed"
OUT = ROOT / "docs" / "assets"
README = ROOT / "README.md"
BEGIN, END = "<!-- speed:begin -->", "<!-- speed:end -->"

SIZES = (1000, 5000, 25000)
# (key in the data, wording in the table, wording in the chart)
FIGURES = (
    ("cold start", "Cold start to the first screen", "Cold start to the first screen"),
    ("engine start", "Engine start (its own process)", "Engine start (its own process)"),
    ("ledger load", "Load, first time, nothing cached", "Load, first time, nothing cached"),
    ("reopen", "Load again, from the saved copy", "Load again, from the saved copy"),
    ("save an entry", "Save an entry", "Save an entry"),
    ("open Reports", "Open Reports", "Open Reports (an upper bound)"),
)
UPPER_BOUND = "open Reports"

# One teal from light to dark, so the three sizes read without colour, and every mark is at least 3:1
# against GitHub's white and #0d1117 backgrounds.
THEMES = {
    "light": {"bars": ("#4f9a94", "#2f7f79", "#0b5f5b"), "ink": "#16201e", "dim": "#44534e", "grid": "#c3cdc7"},
    "dark": {"bars": ("#24766f", "#3fa69d", "#6fd3ca"), "ink": "#e2e8e5", "dim": "#b2beb9", "grid": "#34413e"},
}

WIDTH, LEFT, PER_SECOND, AXIS_SECONDS = 640, 72, 32, 16
BAR, GAP, GROUP_GAP, HEADING, TOP, FOOT = 16, 6, 16, 26, 58, 34


def read(name):
    """{(figure, size): (median, fastest, slowest)} in ms from one saved table."""
    found = {}
    for line in (DATA / name).read_text(encoding="utf-8").splitlines():
        m = re.match(r"\| (\d+) \| ([^|]+?) \| (\d+) \| (\d+) \| (\d+) \|", line)
        if m:
            found[(m[2], int(m[1]))] = (int(m[3]), int(m[4]), int(m[5]))
    return found


def seconds(ms):
    s = ms / 1000
    return f"{s:.2f}" if s < 1 else f"{s:.1f}"


def triple(t):
    return f"{seconds(t[0])} ({seconds(t[1])}–{seconds(t[2])})"


# The rounding is part of what the README promises; these cells were checked against the measurements.
assert seconds(625) == "0.62" and seconds(75) == "0.07" and seconds(13568) == "13.6" and seconds(2227) == "2.2"


class Text:
    """Outlined glyphs, each drawn once in <defs> and placed with <use>."""

    def __init__(self):
        self.faces = {"regular": badges.Face("roboto-regular.woff2"), "medium": badges.Face("roboto-medium.woff2")}
        self.used = {}

    def key(self, face, ch):
        return self.used.setdefault((face, ch), "g" + badges.IDS[len(self.used) // 36] + badges.IDS[len(self.used) % 36])

    def width(self, text, face, size):
        return self.faces[face].width(text) * size / badges.SIZE

    def put(self, text, x, y, face, size, fill, anchor="start"):
        if anchor == "end":
            x -= self.width(text, face, size)
        scale = size / 2048
        out = []
        for ch in text:
            if ch != " ":
                out.append(f'<use href="#{self.key(face, ch)}" transform="matrix({scale:.5f} 0 0 -{scale:.5f} {x:.1f} {y:.1f})"/>')
            x += self.faces[face].advance(ch) * size / badges.SIZE
        return f'<g fill="{fill}">{"".join(out)}</g>'

    def defs(self):
        return "".join(f'<path id="{name}" d="{self.faces[face].outline(ch)}"/>'
                       for (face, ch), name in self.used.items())


def alt(phone):
    lines = []
    for key, label, _ in FIGURES:
        a, b, c = (seconds(phone[(key, n)][0]) for n in SIZES)
        lead = f"{label.split(' (')[0]}, an upper bound: at most" if key == UPPER_BOUND else f"{label.split(' (')[0]}:"
        lines.append(f"{lead} {a}, {b} and {c}.")
    head = ("Bar chart of the speed figures on the phone, a Samsung Galaxy A16, in seconds, with one bar for each "
            "ledger of 1,000, 5,000 and 25,000 transactions and a line from the fastest to the slowest run.")
    return head + " " + " ".join(lines) + " The table below has every figure, with the emulator and the computer."


def chart(theme, phone):
    t, colours = Text(), THEMES[theme]
    height = TOP + len(FIGURES) * (HEADING + 3 * BAR + 2 * GAP + GROUP_GAP) + FOOT
    plot_top, plot_bottom = TOP - 6, height - FOOT + 2
    body = []
    for second in range(0, AXIS_SECONDS + 1, 2):
        x = LEFT + second * PER_SECOND
        body.append(f'<path d="M{x} {plot_top}V{plot_bottom}" stroke="{colours["grid"]}" stroke-width="1"/>')
        body.append(t.put(f"{second} s", x - t.width(f"{second} s", "regular", 12) / 2, height - 12,
                          "regular", 12, colours["dim"]))
    body.append(t.put("Phone: Samsung Galaxy A16. Seconds; each bar is the median of five runs.", 0, 18, "regular", 13, colours["dim"]))
    body.append(t.put("The line runs from the fastest to the slowest run.", 0, 36, "regular", 13, colours["dim"]))
    y = TOP
    for key, _, label in FIGURES:
        body.append(t.put(label, 0, y + 14, "medium", 15, colours["ink"]))
        y += HEADING
        for i, n in enumerate(SIZES):
            median, fastest, slowest = phone[(key, n)]
            w = max(2.0, median / 1000 * PER_SECOND)
            mid = y + BAR / 2
            colour = colours["bars"][i]
            if key == UPPER_BOUND:
                body.append(f'<rect x="{LEFT}" y="{y}" width="{w:.1f}" height="{BAR}" fill="{colour}" fill-opacity=".35" '
                            f'stroke="{colour}" stroke-width="1.5" stroke-dasharray="4 3"/>')
            else:
                body.append(f'<rect x="{LEFT}" y="{y}" width="{w:.1f}" height="{BAR}" fill="{colour}"/>')
            low, high = LEFT + fastest / 1000 * PER_SECOND, LEFT + slowest / 1000 * PER_SECOND
            body.append(f'<path d="M{low:.1f} {mid}H{high:.1f}M{low:.1f} {mid - 4}V{mid + 4}M{high:.1f} {mid - 4}V{mid + 4}" '
                        f'stroke="{colours["ink"]}" stroke-width="1.5" fill="none"/>')
            tag = f"at most {seconds(median)} s" if key == UPPER_BOUND else f"{seconds(median)} s"
            body.append(t.put(tag, max(LEFT + w, high) + 8, y + 12.5, "regular", 12, colours["ink"]))
            body.append(t.put(f"{n:,}", LEFT - 8 - t.width(f"{n:,}", "regular", 12), y + 12.5, "regular", 12, colours["dim"]))
            y += BAR + GAP
        y += GROUP_GAP - GAP
    title = "Speed figures on the phone"
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{WIDTH}" height="{height}" viewBox="0 0 {WIDTH} {height}" '
            f'role="img" aria-labelledby="t d"><title id="t">{title}</title><desc id="d">{alt(phone)}</desc>'
            f"<!-- Drawn by tools/speed-figures.py from docs/speed/ -->"
            f"<defs>{t.defs()}</defs>{''.join(body)}</svg>\n")


def table(phone, emulator, computer):
    rows = ["<table>", "<thead><tr><th>Ledger</th><th>What</th><th>Phone</th><th>Emulator</th><th>Computer</th></tr></thead>",
            "<tbody>"]
    for n in SIZES:
        for i, (key, label, _) in enumerate(FIGURES):
            span = f'<td rowspan="{len(FIGURES) + 1}">{n:,}</td>' if i == 0 else ""
            rows.append(f"<tr>{span}<td>{label.split(' (an')[0]}</td><td>{triple(phone[(key, n)])}</td>"
                        f"<td>{triple(emulator[(key, n)])}</td><td></td></tr>")
        rows.append(f"<tr><td>Check the file with <code>bean-check</code></td><td></td><td></td>"
                    f"<td>{triple(computer[('bean-check', n)])}</td></tr>")
    rows += ["</tbody>", "</table>"]
    return "\n".join(rows)


def block(phone, emulator, computer):
    text = alt(phone)
    return (f"{BEGIN}\n<picture>\n  <source media=\"(prefers-color-scheme: dark)\" srcset=\"docs/assets/speed-dark.svg\">\n"
            f"  <img src=\"docs/assets/speed-light.svg\" width=\"640\" alt=\"{text}\">\n</picture>\n\n"
            f"{table(phone, emulator, computer)}\n{END}")


def drawn():
    phone, emulator, computer = read("phone.md"), read("emulator.md"), read("computer.md")
    return {
        OUT / "speed-light.svg": chart("light", phone),
        OUT / "speed-dark.svg": chart("dark", phone),
    }, block(phone, emulator, computer)


def readme_with(new_block):
    text = README.read_text(encoding="utf-8")
    start, end = text.index(BEGIN), text.index(END) + len(END)
    return text[:start] + new_block + text[end:]


def main():
    files, new_block = drawn()
    updated = readme_with(new_block)
    if "--check" in sys.argv[1:]:
        problems = [f"{p.relative_to(ROOT)} is not what would be drawn from docs/speed/"
                    for p, svg in files.items() if not p.exists() or p.read_text(encoding="utf-8") != svg]
        if README.read_text(encoding="utf-8") != updated:
            problems.append("README.md's speed block is not what would be drawn from docs/speed/")
        print("\n".join(f"speed-figures: {p}; run python3 tools/speed-figures.py" for p in problems) or "speed figures agree")
        sys.exit(1 if problems else 0)
    for path, svg in files.items():
        path.write_text(svg, encoding="utf-8")
        print(f"wrote {path}")
    README.write_text(updated, encoding="utf-8")


if __name__ == "__main__":
    main()
