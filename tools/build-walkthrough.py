#!/usr/bin/env python3
"""Writes the steps of site/walkthrough.html from site/assets/screenshots/manifest.json.

    python3 tools/build-walkthrough.py          rewrite the page between its markers
    python3 tools/build-walkthrough.py --check  exit 1 if the page is not what the manifest says

The walkthrough is the manifest read in order: adding, dropping or re-wording a screen is a manifest edit
(id, title, caption, alt) plus a recapture with tools/capture-screens.py, then this script. The steps are
plain HTML, one per #step-N anchor, so the page works without JavaScript; site.js only shows one at a time.
"""
import html
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PAGE = ROOT / "site" / "walkthrough.html"
MANIFEST = ROOT / "site" / "assets" / "screenshots" / "manifest.json"
BEGIN, END = "<!-- walkthrough:begin -->", "<!-- walkthrough:end -->"


def esc(text):
    return html.escape(text, quote=True)


def render(manifest):
    screens = manifest["screens"]
    cap = manifest.get("capture", {})
    for s in screens:
        for key in ("title", "caption", "alt"):
            value = s.get(key, "").strip()
            if not value or value.upper() == "TODO":
                raise SystemExit(f"build-walkthrough: {s['id']}: no {key}")
    label = f"Screens from Beanbook {cap.get('app', '')}, captured on {cap.get('on', '')}.".replace("  ", " ")
    n = len(screens)
    out = [f'<p class="walk-label">{esc(label)}</p>',
           f'<div class="walk" data-walk>',
           '  <p class="visually-hidden" aria-live="polite" data-walk-status></p>',
           '  <ol class="walk-steps">']
    for i, s in enumerate(screens, 1):
        sid = s["id"]
        base = f"assets/screenshots/{sid}"
        prev = f'<a class="button button-outlined" href="#step-{i - 1}">Back</a>' if i > 1 else ""
        nxt = (f'<a class="button button-filled" href="#step-{i + 1}">Next: {esc(screens[i]["title"])}</a>'
               if i < n else '<a class="button button-filled" href="download.html">Get Beanbook</a>')
        out += [
            f'    <li class="walk-step" id="step-{i}" data-step="{i}" data-shot="{sid}">',
            '      <figure class="walk-figure">',
            '        <picture>',
            f'          <source media="(prefers-color-scheme: dark)" srcset="{base}-dark-540.webp 540w, {base}-dark-1080.webp 1080w" sizes="(min-width: 700px) 340px, 80vw" />',
            f'          <img src="{base}-light-540.webp" srcset="{base}-light-540.webp 540w, {base}-light-1080.webp 1080w" sizes="(min-width: 700px) 340px, 80vw" width="540" height="960" alt="{esc(s["alt"])}"{"" if i == 1 else " loading=\"lazy\""} />',
            '        </picture>',
            '      </figure>',
            '      <div class="walk-text">',
            f'        <p class="walk-count">Step {i} of {n}</p>',
            f'        <h2>{esc(s["title"])}</h2>',
            f'        <p>{esc(s["caption"])}</p>',
            f'        <p class="walk-nav">{prev}{nxt}</p>',
            '      </div>',
            '    </li>']
    out += ['  </ol>', '</div>']
    return "\n".join("      " + line for line in out)


def main():
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    page = PAGE.read_text(encoding="utf-8")
    head, rest = page.split(BEGIN)
    _, tail = rest.split(END)
    new = f"{head}{BEGIN}\n{render(manifest)}\n      {END}{tail}"
    if "--check" in sys.argv:
        if new != page:
            print("build-walkthrough: site/walkthrough.html is out of date; run tools/build-walkthrough.py", file=sys.stderr)
            return 1
        return 0
    PAGE.write_text(new, encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
