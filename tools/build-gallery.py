#!/usr/bin/env python3
"""Writes the home page's screenshot gallery from site/assets/screenshots/manifest.json.

    python3 tools/build-gallery.py          rewrite the gallery cards, the version label and the structured data
    python3 tools/build-gallery.py --check  exit 1 if site/index.html is not what the manifest says

Adding or dropping a screen is a manifest edit (id, title, caption, alt) and a recapture with
tools/capture-screens.py, then this script. The numbered notes in the open dialog are written by hand in
site/site.js (NOTES), one entry per id.
"""
import html
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PAGE = ROOT / "site" / "index.html"
MANIFEST = ROOT / "site" / "assets" / "screenshots" / "manifest.json"
SITE_JS = ROOT / "site" / "site.js"
BASE = "https://pintofi.github.io/beanbook/assets/screenshots/"


def esc(text):
    return html.escape(text, quote=True)


def card(i, s):
    sid, base = s["id"], f"assets/screenshots/{s['id']}"
    return f"""            <li class="shot" data-shot="{sid}" style="--i: {i % 5}">
              <a class="shot-open" href="{base}-light-1080.webp" aria-label="Open annotated {esc(s['title'])} screen">
                <span class="shot-card">
                  <picture>
                    <source media="(prefers-color-scheme: dark)" srcset="{base}-dark-540.webp" />
                    <img src="{base}-light-540.webp" width="540" height="960" alt="{esc(s['alt'])}"{'' if i == 0 else ' loading="lazy"'} />
                  </picture>
                </span>
                <span class="shot-text">
                  <strong>{esc(s['title'])}</strong>
                  <span>{esc(s['caption'])}</span>
                  <span class="shot-cue" aria-hidden="true">Open with notes</span>
                </span>
              </a>
            </li>"""


def build(page, manifest):
    screens = manifest["screens"]
    notes = SITE_JS.read_text(encoding="utf-8")
    for s in screens:
        for key in ("title", "caption", "alt"):
            if not s.get(key, "").strip() or s[key].strip().upper() == "TODO":
                raise SystemExit(f"build-gallery: {s['id']}: no {key}")
        if not re.search(rf"^      {s['id']}: \{{$", notes, re.M):
            raise SystemExit(f"build-gallery: {s['id']}: no NOTES entry in site/site.js")
    cap = manifest.get("capture", {})
    label = f"Screens from Beanbook {cap.get('app', '')}, captured on {cap.get('on', '')}."
    cards = "\n".join(card(i, s) for i, s in enumerate(screens))
    page = re.sub(r"(<!-- gallery:begin -->\n).*?(\n\s*<!-- gallery:end -->)", lambda m: m.group(1) + cards + m.group(2), page, flags=re.S)
    page = re.sub(r'(<p class="shots-version">).*?(</p>)', lambda m: m.group(1) + esc(label) + m.group(2), page, flags=re.S)
    urls = ",\n".join(f'    "{BASE}{s["id"]}-light-1080.webp"' for s in screens)
    return re.sub(r'("screenshot": \[\n).*?(\n  \])', lambda m: m.group(1) + urls + m.group(2), page, flags=re.S)


def main():
    page = PAGE.read_text(encoding="utf-8")
    new = build(page, json.loads(MANIFEST.read_text(encoding="utf-8")))
    if "--check" in sys.argv:
        if new != page:
            print("build-gallery: site/index.html is out of date; run tools/build-gallery.py", file=sys.stderr)
            return 1
        return 0
    PAGE.write_text(new, encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
