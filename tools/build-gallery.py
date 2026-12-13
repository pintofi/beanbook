#!/usr/bin/env python3
"""Writes the home page's screenshot gallery from site/assets/screenshots/manifest.json.

    python3 tools/build-gallery.py          rewrite the gallery cards, the version label and the structured data
    python3 tools/build-gallery.py --check  exit 1 if site/index.html is not what the manifest says

Adding or dropping a screen is a manifest edit (id, title, caption, alt, overview, notes; notes may be empty) and a recapture
with tools/capture-screens.py, then this script. Each numbered note in the open dialog names the element it is
about (`target`); the capture reads where that element is on the screen and writes the note's x and y, so the
notes follow the layout. This script writes them into site/site.js, and refuses a picture that is not the one
the notes were placed on (`notes_image`), so a replaced picture cannot keep stale notes.

    python3 tools/build-gallery.py --preview DIR   draw the notes onto each picture, to look at them
    python3 tools/build-gallery.py --accept ID     say that the hand-placed (`fixed`) notes of screen ID, a web
                                                   page the capture cannot read, were checked against its picture
"""
import hashlib
import html
import json
import re
import subprocess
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
                  <span class="shot-cue" aria-hidden="true">{'Open with notes' if s.get('notes') else 'Open'}</span>
                </span>
              </a>
            </li>"""


def image_hash(sid):
    return hashlib.sha256((ROOT / "site" / "assets" / "screenshots" / f"{sid}-light-1080.webp").read_bytes()).hexdigest()


def notes_js(manifest):
    out = {}
    for s in manifest["screens"]:
        sid = s["id"]
        notes = s.get("notes") or []
        # A screen may have no notes at all (a list whose rows already say what they are); it is then a plain picture.
        if not s.get("overview", "").strip():
            raise SystemExit(f"build-gallery: {sid}: needs an overview")
        for n in notes:
            if not n.get("label", "").strip() or not n.get("text", "").strip():
                raise SystemExit(f"build-gallery: {sid}: a note has no label or text")
            if "x" not in n or "y" not in n:
                raise SystemExit(f'build-gallery: {sid}: the note "{n["label"]}" has no position; run tools/capture-screens.py')
        if notes and s.get("notes_image") != image_hash(sid):
            raise SystemExit(
                f"build-gallery: the notes of {sid} were not placed on this picture. Recapture it with "
                "tools/capture-screens.py (notes with a target move by themselves)"
                + ("; its `fixed` notes need looking at: run --preview, check them, then --accept " + sid
                   if any(n.get("fixed") for n in notes) else ""))
        out[sid] = {"title": s["title"], "overview": s["overview"],
                    "notes": [{k: n[k] for k in ("x", "y", "via", "label", "text", "tag") if k in n} for n in notes]}
    body = json.dumps(out, indent=2, ensure_ascii=False)
    return "    const NOTES = " + body.replace("\n", "\n    ") + ";\n"


def build(page, manifest):
    screens = manifest["screens"]
    for s in screens:
        for key in ("title", "caption", "alt"):
            if not s.get(key, "").strip() or s[key].strip().upper() == "TODO":
                raise SystemExit(f"build-gallery: {s['id']}: no {key}")
    cap = manifest.get("capture", {})
    label = f"Screens from Beanbook {cap.get('app', '')}, captured on {cap.get('on', '')}."
    cards = "\n".join(card(i, s) for i, s in enumerate(screens))
    page = re.sub(r"(<!-- gallery:begin -->\n).*?(\n\s*<!-- gallery:end -->)", lambda m: m.group(1) + cards + m.group(2), page, flags=re.S)
    page = re.sub(r'(<p class="shots-version">).*?(</p>)', lambda m: m.group(1) + esc(label) + m.group(2), page, flags=re.S)
    urls = ",\n".join(f'    "{BASE}{s["id"]}-light-1080.webp"' for s in screens)
    return re.sub(r'("screenshot": \[\n).*?(\n  \])', lambda m: m.group(1) + urls + m.group(2), page, flags=re.S)


def build_js(js, manifest):
    return re.sub(r"(// notes:begin[^\n]*\n).*?(    // notes:end)", lambda m: m.group(1) + notes_js(manifest) + m.group(2), js, flags=re.S)


def preview(manifest, folder):
    folder = Path(folder)
    folder.mkdir(parents=True, exist_ok=True)
    for s in manifest["screens"]:
        args = ["magick", str(ROOT / "site" / "assets" / "screenshots" / f"{s['id']}-light-1080.webp"),
                "-fill", "#d81b60", "-stroke", "white", "-strokewidth", "3", "-font", "/usr/share/fonts/TTF/Roboto-Bold.ttf", "-pointsize", "44", "-gravity", "NorthWest"]
        for i, n in enumerate(s["notes"], 1):
            cx, cy = n["x"] / 100 * 1080, n["y"] / 100 * 1920
            args += ["-draw", f"circle {cx:.0f},{cy:.0f} {cx + 26:.0f},{cy:.0f}"]
        for n in s["notes"]:
            t = n.get("tag")
            if t:
                x0, y0, w = t["x"] / 100 * 1080, t["y"] / 100 * 1920, t["w"] / 100 * 1080
                args += ["-draw", f"roundrectangle {x0:.0f},{y0:.0f} {x0 + w:.0f},{y0 + 50:.0f} 25,25"]
        args += ["-stroke", "none", "-fill", "white"]
        for i, n in enumerate(s["notes"], 1):
            t = n.get("tag")
            if t:
                args += ["-pointsize", "30", "-annotate", f"+{t['x'] / 100 * 1080 + 12:.0f}+{t['y'] / 100 * 1920 + 8:.0f}", f"{i} {n['label']}", "-pointsize", "44"]
        for i, n in enumerate(s["notes"], 1):
            cx, cy = n["x"] / 100 * 1080, n["y"] / 100 * 1920
            args += ["-annotate", f"+{cx - 11:.0f}+{cy - 24:.0f}", str(i)]
        subprocess.run(args + [str(folder / f"{s['id']}.png")], check=True)


def main():
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    if "--preview" in sys.argv:
        preview(manifest, sys.argv[sys.argv.index("--preview") + 1])
        return 0
    if "--accept" in sys.argv:
        sid = sys.argv[sys.argv.index("--accept") + 1]
        screen = next(s for s in manifest["screens"] if s["id"] == sid)
        screen["notes_image"] = image_hash(sid)
        MANIFEST.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        return 0
    page = PAGE.read_text(encoding="utf-8")
    js = SITE_JS.read_text(encoding="utf-8")
    new, new_js = build(page, manifest), build_js(js, manifest)
    if "--check" in sys.argv:
        if new != page or new_js != js:
            print("build-gallery: site/index.html or site/site.js is out of date; run tools/build-gallery.py", file=sys.stderr)
            return 1
        return 0
    PAGE.write_text(new, encoding="utf-8")
    SITE_JS.write_text(new_js, encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
