#!/usr/bin/env python3
"""Fails unless every set of pictures was redrawn for the version in app/build.gradle.kts.

    python3 tools/check-release-images.py

Run for a release only; prereleases and everyday pull requests keep the last release's pictures.
tools/release-images.py redraws them and writes the stamps this reads.
"""
import importlib
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
cs = importlib.import_module("capture-screens")

stamps = json.loads(cs.STAMP.read_text(encoding="utf-8"))
stamps["site"] = json.loads((cs.DEFAULT_OUT / "manifest.json").read_text(encoding="utf-8")).get("capture", {})
version = cs.app_version()
old = [name for name in ("site", "readme", "fdroid", "widget", "graphics") if stamps.get(name, {}).get("app") != version]
if old:
    print(f"The pictures were not redrawn for {version}: {', '.join(old)}. "
          f"Run tools/release-images.py --steps {','.join(old)}, or the images workflow.", file=sys.stderr)
    sys.exit(1)
print(f"Every set of pictures is from {version}.")
