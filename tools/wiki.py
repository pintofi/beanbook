#!/usr/bin/env python3
"""Build the GitHub Wiki from the user pages in docs/. docs/ is the only place anyone edits them.

    python3 tools/wiki.py --check                      every page builds
    python3 tools/wiki.py --out DIR --ref v1.2.0       write the Wiki's pages

A user page is a .md file directly in docs/; developer documents are in docs/dev/ and stay in the repository.
The wiki workflow publishes the result when a release is published.
"""
import argparse
import os
import re
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
GITHUB = "https://github.com/pintofi/beanbook"
# support.md names the donation page, and a wiki lists every page beside the others.
LEFT_OUT = {"support"}
# help is the front page; wiki names ignore case, so home needs another one.
NAMES = {"help": "Home", "home": "Home-screen"}
LINK = re.compile(r"(!?)\[((?:[^\[\]]|\[[^\]]*\])*)\]\(([^)\s]+)\)")
FENCE = re.compile(r"^ {0,3}(```|~~~)")


def pages(repo: Path) -> dict[Path, str]:
    """Each user page and its Wiki name."""
    return {
        page: NAMES.get(page.stem, page.stem[0].upper() + page.stem[1:])
        for page in sorted((repo / "docs").glob("*.md")) if page.stem not in LEFT_OUT
    }


def rewrite(text: str, page: Path, repo: Path, names: dict[Path, str], ref: str) -> str:
    """[text] with every relative link pointing at the Wiki or at the repository at [ref]."""

    def one(match: re.Match) -> str:
        image, label, target = match.groups()
        if image:
            raise ValueError(f"{page.name}: the Wiki publisher has no rule for pictures yet ({target})")
        if target.startswith(("#", "https://", "http://", "mailto:")):
            return match[0]
        path, _, anchor = target.partition("#")
        found = Path(os.path.normpath(page.parent / path))
        if found in names:
            url = f"{GITHUB}/wiki/{names[found]}"
        elif found.exists():
            url = f"{GITHUB}/{'tree' if found.is_dir() else 'blob'}/{ref}/{found.relative_to(repo).as_posix()}"
        else:
            raise ValueError(f"{page.name}: {target} is not there")
        return f"[{label}]({url}{'#' + anchor if anchor else ''})"

    out, fenced = [], False
    for line in text.splitlines(keepends=True):
        if FENCE.match(line):
            fenced = not fenced
        out.append(line if fenced else LINK.sub(one, line))
    return "".join(out)


def sidebar(repo: Path, names: dict[Path, str]) -> str:
    """The guide index's sections as a list, so there is nothing else to keep up to date."""
    out = [f"**[Beanbook help]({GITHUB}/wiki)**"]
    heading = None
    for line in (repo / "docs" / "help.md").read_text(encoding="utf-8").splitlines():
        if line.startswith("## "):
            heading = None if line == "## For contributors" else line[3:]
            if heading:
                out += ["", f"**{heading}**", ""]
        elif heading:
            for _, label, target in LINK.findall(line):
                found = repo / "docs" / target.partition("#")[0]
                if found in names:
                    out.append(f"- [{label}]({GITHUB}/wiki/{names[found]})")
    return "\n".join(out) + "\n"


def build(repo: Path, ref: str) -> dict[str, str]:
    """File name to text for the whole Wiki. Raises ValueError on anything that would publish wrong."""
    if not (repo / "docs" / "dev").is_dir():
        raise ValueError("docs/dev/ is missing, so developer documents could be published as user pages")
    names = pages(repo)
    if len({name.lower() for name in names.values()}) != len(names):
        raise ValueError("two pages would get the same Wiki name")
    side = sidebar(repo, names)
    unlisted = [p.name for p, name in names.items() if name != "Home" and f"/wiki/{name})" not in side]
    if unlisted:
        raise ValueError(f"add these to docs/help.md: {', '.join(unlisted)}")
    source = "the main branch" if ref == "main" else ref
    files = {"_Sidebar.md": side}
    for page, name in names.items():
        relative = page.relative_to(repo).as_posix()
        files[f"{name}.md"] = (
            rewrite(page.read_text(encoding="utf-8"), page, repo, names, ref)
            + f"\n---\n\nFrom {source}. This page is copied from `{relative}`, so changes made in the Wiki are "
            f"replaced. [Suggest a change]({GITHUB}/edit/main/{relative}).\n"
        )
    return files


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    what = parser.add_mutually_exclusive_group(required=True)
    what.add_argument("--check", action="store_true")
    what.add_argument("--out", type=Path)
    parser.add_argument("--ref", default="main", help="the tag or branch links into the repository point at")
    args = parser.parse_args()
    try:
        files = build(REPO, args.ref)
    except ValueError as error:
        print(f"wiki: {error}", file=sys.stderr)
        return 1
    if args.out:
        args.out.mkdir(parents=True, exist_ok=True)
        for name, text in files.items():
            (args.out / name).write_text(text, encoding="utf-8")
    print(f"wiki: {len(files) - 1} pages")
    return 0


if __name__ == "__main__":
    sys.exit(main())
