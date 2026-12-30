"""Checks the web addresses the user guide sends people to, once a week.

The guide links to Fava, Beancount and Android's own pages instead of explaining them, so a page that
moves breaks the guide quietly. This is run by weekly.yml, never by a pull request, so a slow or
rate-limited site cannot block a change. Each address is tried three times. A fragment (`#anchor`) is
looked for in the page text and reported as a warning only. A refusal (403, 429) is a warning too,
because some sites turn away scripts; a missing page (404, 410) or a site that does not answer fails.

    python3 tools/check-external-links.py
"""

from __future__ import annotations

import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
DOCS = [REPO / "README.md", REPO / "CONTRIBUTING.md", *sorted((REPO / "docs").rglob("*.md"))]
LINK = re.compile(r"\]\((https?://[^)\s]+)\)")
SKIP = ("https://github.com/PintoFi/beanbook", "https://github.com/pintofi/beanbook", "https://ko-fi.com",
        "https://f-droid.org", "https://storage.ko-fi.com", "https://keepachangelog.com", "https://semver.org",
        "https://img.shields.io")
AGENT = {"User-Agent": "Mozilla/5.0 (compatible; beanbook-link-check)"}


def fetch(url: str) -> tuple[int, str]:
    last = (0, "")
    for attempt in range(3):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=30) as r:
                return r.status, r.read(3_000_000).decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            last = (e.code, "")
            if e.code in (404, 410):
                break
        except (urllib.error.URLError, TimeoutError, OSError) as e:
            last = (0, str(e))
        time.sleep(2 * (attempt + 1))
    return last


def main() -> int:
    found: dict[str, list[str]] = {}
    for doc in DOCS:
        for url in LINK.findall(doc.read_text(encoding="utf-8")):
            if not url.startswith(SKIP):
                found.setdefault(url, []).append(doc.name)
    failed, warned = [], []
    pages: dict[str, tuple[int, str]] = {}
    for url, where in sorted(found.items()):
        base, _, frag = url.partition("#")
        status, text = pages.setdefault(base, fetch(base))
        label = f"{url} (in {', '.join(sorted(set(where)))})"
        if status in (403, 429):
            warned.append(f"{label}: refused with {status}")
        elif status != 200:
            failed.append(f"{label}: {status or 'no answer'}")
        elif frag and f'"{frag}"' not in text and f"'{frag}'" not in text and frag not in text.lower():
            warned.append(f"{label}: the page loads but the anchor was not found")
    for w in warned:
        print(f"warning: {w}")
    for f in failed:
        print(f"FAILED: {f}", file=sys.stderr)
    print(f"{len(found)} addresses, {len(failed)} failed, {len(warned)} warnings")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
