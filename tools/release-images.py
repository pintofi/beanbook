#!/usr/bin/env python3
"""Redraws every picture of the app for a release: the website's, the README's, the store's, the widgets,
and the three laid-out ones.

    python3 tools/release-images.py --fava /path/to/bin/fava [--steps site,readme,fdroid,widget,graphics]
    python3 tools/release-images.py --fetch RUN_ID      take the pictures the "images" workflow drew

Needs what tools/capture-screens.py and tools/build-graphics.py need, with the Expert debug build of the
version being released installed. A picture that looks the same as the committed one is put back, so only
real changes show in the diff. Each step that finishes is stamped with the version, which
tools/check-release-images.py asks for before a release. A failed step is tried again once, then the others
still run. --out collects the changed files and a before-and-after sheet.
"""
import argparse
import json
import shutil
import subprocess
import sys
import tempfile
import textwrap
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import importlib  # noqa: E402

cs = importlib.import_module("capture-screens")
gallery = importlib.import_module("build-gallery")
ROOT = cs.ROOT
STEPS = ["site", "readme", "fdroid", "widget", "graphics"]
# Everything a redraw may write; --fetch copies nothing else.
WRITES = ["docs/assets/", "site/assets/", "site/index.html", "site/site.js", "fastlane/metadata/android/en-US/images/"]
# Pixels may differ this much in colour, and this many of them, before a picture counts as changed.
FUZZ, PIXELS = "5%", 100


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, check=True, capture_output=True, text=True).stdout.splitlines()


def changed():
    return sorted(set(git("diff", "--name-only", "--", *WRITES))
                  | set(git("ls-files", "--others", "--exclude-standard", "--", *WRITES)))


def committed(path, into):
    """The committed version of [path], written into [into]; None for a new file."""
    shown = subprocess.run(["git", "show", f"HEAD:{path}"], cwd=ROOT, capture_output=True)
    if shown.returncode:
        return None
    old = into / Path(path).name
    old.write_bytes(shown.stdout)
    return old


def looks_same(old, new):
    def picture(path):
        width, height = map(int, subprocess.run(["magick", "identify", "-format", "%w %h", str(path)],
                                                capture_output=True, text=True, check=True).stdout.split())
        # A phone's status bar is not ours, and its Wi-Fi icon differs from run to run: read only what is under it.
        bar = height // 20 if height > width * 1.7 else 0
        return f"{path}[{width}x{height - bar}+0+{bar}]" if bar else str(path)

    result = subprocess.run(["magick", "compare", "-metric", "AE", "-fuzz", FUZZ, picture(old), picture(new),
                             "null:"], capture_output=True, text=True)
    # 0 alike, 1 different, 2 could not compare (another size, say).
    return result.returncode < 2 and float(result.stderr.split()[0]) < PIXELS


def drop_unchanged():
    # Captured with the README's set, but no page shows them.
    for extra in cs.README_DIR.glob("more[34]-*.webp"):
        extra.unlink()
    with tempfile.TemporaryDirectory() as temp:
        for path in changed():
            if path.endswith((".png", ".webp")):
                old = committed(path, Path(temp))
                if old and looks_same(old, ROOT / path):
                    git("checkout", "--", path)
    # A note's picture is named by its hash, which has to be that of the file that stayed.
    # Not for hand-placed notes: their hash says a person checked them against that picture.
    manifest_path = cs.DEFAULT_OUT / "manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    for screen in manifest["screens"]:
        if "notes_image" in screen and not any(n.get("fixed") for n in screen["notes"]):
            screen["notes_image"] = cs.image_hash(cs.DEFAULT_OUT / f"{screen['id']}-light-1080.webp")
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def stamp(name):
    record = json.loads(cs.STAMP.read_text(encoding="utf-8"))
    record[name] = {"on": time.strftime("%Y-%m-%d"), "app": cs.app_version(), "commit": cs.git("rev-parse", "HEAD")}
    cs.STAMP.write_text(json.dumps(record, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tool(name, *args):
    return subprocess.run([sys.executable, str(ROOT / "tools" / name), *args], cwd=ROOT).returncode == 0


def draw(step, fava):
    if step == "widget":
        done = tool("capture-widget.py")
    elif step == "graphics":
        # The tour, the montage and the gallery are made from the screens, so they follow them.
        done = tool("build-tour.py") and tool("build-gallery.py") and tool("build-graphics.py", "--fava", fava)
    else:
        return tool("capture-screens.py", "--profile", step)  # stamps itself
    if done:
        stamp(step)
    return done


def labelled(out):
    """[out]/notes.png: every screenshot that has notes, with its markers on it and each note's words below.

    All of them, changed or not: the capture only knows that what a note points at is still there, not that the
    sentence about it is still true.
    """
    manifest = json.loads((cs.DEFAULT_OUT / "manifest.json").read_text(encoding="utf-8"))
    screens = [s for s in manifest["screens"] if s["notes"]]
    with tempfile.TemporaryDirectory() as temp:
        gallery.preview({"screens": screens}, temp)
        tiles = []
        for screen in screens:
            words = [screen["id"]]
            for number, note in enumerate(screen["notes"], 1):
                words += textwrap.wrap(f"{number}. {note['label']}: {note['text']}", 50)
            # montage reads % in a label as the start of a property.
            tiles += ["-label", "\n".join(words).replace("%", "%%"), str(Path(temp) / f"{screen['id']}.png")]
        subprocess.run(["magick", "montage", "-pointsize", "17", *tiles, "-tile", "4x", "-geometry", "540x960+12+12",
                        str(out / "notes.png")], check=True)


def collect(out):
    """The changed files under [out]/files, and [out]/before-and-after.png."""
    files = changed()
    with tempfile.TemporaryDirectory() as temp:
        pairs = []
        for number, path in enumerate(files):
            target = out / "files" / path
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT / path, target)
            if not path.endswith((".png", ".webp")) or path.endswith("-540.webp"):
                continue
            folder = Path(temp) / str(number)
            folder.mkdir()
            old = committed(path, folder)
            pairs += ["-label", f"before: {Path(path).name}", str(old) if old else "xc:white[400x400]",
                      "-label", "after", str(ROOT / path)]
        if pairs:
            subprocess.run(["magick", "montage", *pairs, "-tile", "2x", "-geometry", "480x480+8+8",
                            str(out / "before-and-after.png")], check=True)
    out.mkdir(parents=True, exist_ok=True)
    labelled(out)
    print(f"{len(files)} changed files in {out}")


def fetch(run):
    with tempfile.TemporaryDirectory() as temp:
        subprocess.run(["gh", "run", "download", run, "-n", "release-images", "-D", temp], cwd=ROOT, check=True)
        top = Path(temp) / "files"
        for source in top.rglob("*"):
            path = source.relative_to(top).as_posix()
            if source.is_file() and not source.is_symlink() and path.startswith(tuple(WRITES)):
                (ROOT / path).parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(source, ROOT / path)
                print(path)
        for name in ("before-and-after.png", "notes.png"):
            sheet = Path(temp) / name
            if sheet.exists():
                kept = Path(tempfile.gettempdir()) / name
                shutil.copyfile(sheet, kept)
                print(f"look at {kept}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--fava", default=shutil.which("fava"), help="desktop Fava's executable")
    parser.add_argument("--steps", default=",".join(STEPS))
    parser.add_argument("--out", type=Path)
    parser.add_argument("--fetch", metavar="RUN_ID")
    args = parser.parse_args()
    if args.fetch:
        fetch(args.fetch)
        return 0
    steps = args.steps.split(",")
    if set(steps) - set(STEPS) or ("graphics" in steps and not args.fava):
        parser.error(f"--steps takes {STEPS}, and graphics needs --fava")
    failed = []
    for step in [s for s in STEPS if s in steps]:
        if step == "graphics":
            drop_unchanged()  # so what is made from the screens is made from the ones that stay
        if not draw(step, args.fava) and not draw(step, args.fava):
            failed.append(step)
    drop_unchanged()
    if args.out:
        collect(args.out.resolve())
    if failed:
        print(f"release-images: these failed, and are not stamped: {', '.join(failed)}", file=sys.stderr)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
