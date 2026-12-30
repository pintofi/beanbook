"""Checks that every link between the repository's own documents still lands.

Covers relative links in README.md, CONTRIBUTING.md and docs/*.md: the file must exist, and a
`#fragment` must match a heading in it, using GitHub's own rule for turning a heading into an
anchor. The app's Help opens these pages by address, so a renamed page or heading breaks Help
in apps that are already installed. External addresses are not fetched here (a slow site must
not fail a pull request).

    python3 tools/check-links.py
"""

from __future__ import annotations

import re
import sys
from pathlib import Path
from urllib.parse import unquote

REPO = Path(__file__).resolve().parents[1]
DOCS = [REPO / "README.md", REPO / "CONTRIBUTING.md", *sorted((REPO / "docs").rglob("*.md")),
        *(REPO / n for n in ("SECURITY.md", "SUPPORT.md", "AUTHORS") if (REPO / n).is_file())]

LINK = re.compile(r"(?<!\!)\[[^\]]*\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)")
HEADING = re.compile(r"^ {0,3}#{1,6}\s+(.*?)\s*#*\s*$")
FENCE = re.compile(r"^ {0,3}(```|~~~)")


def slug(heading: str) -> str:
    """GitHub's anchor: lower-case, drop punctuation except - and _, spaces to hyphens."""
    text = re.sub(r"<[^>]+>", "", heading)  # inline html
    text = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", text)  # a link keeps its text
    text = text.replace("`", "").replace("*", "")
    out = []
    for ch in text.lower():
        if ch.isalnum() or ch in "-_":
            out.append(ch)
        elif ch in " \t":
            out.append("-")
    return "".join(out)


def anchors(path: Path) -> set[str]:
    seen: dict[str, int] = {}
    found: set[str] = set()
    fenced = False
    for line in path.read_text(encoding="utf-8").splitlines():
        if FENCE.match(line):
            fenced = not fenced
            continue
        m = None if fenced else HEADING.match(line)
        if not m:
            continue
        base = slug(m.group(1))
        n = seen.get(base, 0)
        seen[base] = n + 1
        found.add(base if n == 0 else f"{base}-{n}")
    return found


def selftest() -> None:
    for heading, want in {
        "1. Why it works": "1-why-it-works",
        "Share on Wi-Fi": "share-on-wi-fi",
        "What's new?": "whats-new",
        "Save & close": "save--close",
        "The `.bcaz` file (v2)": "the-bcaz-file-v2",
    }.items():
        assert slug(heading) == want, (heading, slug(heading), want)


def main() -> int:
    selftest()
    problems: list[str] = []
    cache: dict[Path, set[str]] = {}
    for doc in DOCS:
        fenced = False
        for no, line in enumerate(doc.read_text(encoding="utf-8").splitlines(), 1):
            if FENCE.match(line):
                fenced = not fenced
            if fenced:
                continue
            for target in LINK.findall(line):
                if re.match(r"[a-z][a-z0-9+.-]*:", target) or target.startswith("//"):
                    continue
                name, _, frag = target.partition("#")
                dest = (doc.parent / unquote(name)).resolve() if name else doc
                where = f"{doc.relative_to(REPO)}:{no}"
                if not dest.exists():
                    problems.append(f"{where}: {target} does not exist")
                elif frag and dest.suffix == ".md":
                    found = cache.setdefault(dest, anchors(dest))
                    if unquote(frag).lower() not in found:
                        problems.append(f"{where}: {target} has no such heading")
    for p in problems:
        print(p, file=sys.stderr)
    print(f"{len(DOCS)} documents, {len(problems)} broken links")
    return 1 if problems else 0


if __name__ == "__main__":
    raise SystemExit(main())
