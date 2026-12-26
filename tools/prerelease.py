#!/usr/bin/env python3
"""Decides whether main has something new to put in a prerelease, and prepares its build.

    tools/prerelease.py check             say whether a prerelease is due, why, and what is new in it; changes nothing
    tools/prerelease.py apply <version>   write the prerelease's version into app/build.gradle.kts, in this checkout only

.github/workflows/prerelease.yml runs the first and release.yml the second. `check` asks GitHub two things
with `gh`, and needs the repository's tags and history.

There is no state file. A tag, stable or prerelease, marks a commit, and CHANGELOG.md at that commit says
what it contained. An entry under [Unreleased] is new when it cites a pull request or issue that the
changelog at the nearest tag does not cite, so rewording, moving or removing an entry is not new. The tag of
a prerelease is made only when the prerelease is published, so a failed run is simply tried again.

Prereleases of the release after 1.1.1 are v1.1.2-beta1, v1.1.2-beta2 and so on, whatever that release is
called in the end: each sorts after 1.1.1 and before 1.1.2 or 1.2.0. There is no dot before the number because
Obtainium does not recognise the form with one. Their versionCode is the stable one plus the prerelease's
number, which is why a stable release's versionCode is a multiple of 100 (from the release after 1.1.1).
"""
import json
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GRADLE = "app/build.gradle.kts"
REFERENCE = re.compile(r"\[#(\d+)\]")
CODE = re.compile(r"^( *versionCode = )(\d+)$", re.M)
NAME = re.compile(r'^( *versionName = ")([^"]+)(")$', re.M)
PRERELEASE = re.compile(r"(\d+\.\d+\.\d+)-beta([1-9]\d*)")
# A change to these alone leaves the app as it was.
NOT_THE_APP = ("*.md", "docs", "site", ".github", "fastlane", "fdroid")


def run(*command: str) -> str:
    return subprocess.run(command, cwd=ROOT, check=True, stdout=subprocess.PIPE, text=True).stdout.strip()


def new_entries(changelog: str, before: str) -> list[tuple[str, str]]:
    """The (heading, entry) pairs under [Unreleased] that cite something the changelog [before] does not."""
    section = re.search(r"^## \[Unreleased\][^\n]*\n(.*?)(?=^## \[|^\[Unreleased\]:|\Z)", changelog, re.M | re.S)
    if not section:
        sys.exit("CHANGELOG.md has no [Unreleased] section")
    known = set(REFERENCE.findall(before))
    found = []
    heading = ""
    for block in re.split(r"\n(?=- |### )", "\n" + section.group(1)):
        block = block.strip()
        if block.startswith("### "):
            heading = block
        elif block.startswith("- ") and set(REFERENCE.findall(block)) - known:
            found.append((heading, block))
    return found


def next_version(name: str, code: int, tags: list[str]) -> str:
    """The version of the next prerelease after stable [name], whose versionCode is [code]."""
    major, minor, patch = map(int, name.split("."))
    base = f"{major}.{minor}.{patch + 1}"
    used = [int(m[2]) for tag in tags if (m := PRERELEASE.fullmatch(tag.removeprefix("v"))) and m[1] == base]
    number = max(used, default=0) + 1
    if code + number >= next_stable_code(code):
        sys.exit(f"no versionCode left below {next_stable_code(code)} for another prerelease of {base}")
    return f"{base}-beta{number}"


def next_stable_code(code: int) -> int:
    return (code // 100 + 1) * 100


def with_version(gradle: str, version: str) -> str:
    """The build file with the versionName and versionCode of prerelease [version]."""
    match = PRERELEASE.fullmatch(version)
    if not match:
        sys.exit(f"{version!r} is not a prerelease version such as 1.1.2-beta1")
    gradle, codes = CODE.subn(lambda m: f"{m[1]}{int(m[2]) + int(match[2])}", gradle)
    gradle, names = NAME.subn(lambda m: f"{m[1]}{version}{m[3]}", gradle)
    if (codes, names) != (1, 1):
        sys.exit(f"{GRADLE}: expected one versionCode and one versionName, found {codes} and {names}")
    return gradle


def declared() -> tuple[str, int]:
    gradle = (ROOT / GRADLE).read_text()
    return NAME.search(gradle)[2], int(CODE.search(gradle)[2])


def previous_tag() -> str:
    return run("git", "describe", "--tags", "--abbrev=0", "--match", "v[0-9]*")


def changes_since(tag: str) -> list[tuple[str, str]]:
    return new_entries((ROOT / "CHANGELOG.md").read_text(), run("git", "show", f"{tag}:CHANGELOG.md"))


def decide() -> tuple[str | None, str]:
    """The version of the prerelease that is due, or None, and the reason."""
    tag = previous_tag()
    entries = changes_since(tag)
    if not entries:
        return None, f"no changelog entry that {tag} does not have"
    if not run("git", "diff", "--name-only", tag, "HEAD", "--", ".", *(f":!{path}" for path in NOT_THE_APP)):
        return None, f"nothing in the app has changed since {tag}"
    name, code = declared()
    tags = run("git", "tag").splitlines()
    if f"v{name}" not in tags:
        return None, f"{name} is being released: v{name} is not tagged yet"
    published = json.loads(run("gh", "release", "list", "--exclude-drafts", "--limit", "200", "--json", "tagName"))
    if {"tagName": f"v{name}"} not in published:
        return None, f"{name} is being released: its draft is not published yet"
    runs = json.loads(run("gh", "run", "list", "--workflow", "verify.yml", "--commit", run("git", "rev-parse", "HEAD"),
                          "--limit", "1", "--json", "conclusion"))
    if [r["conclusion"] for r in runs] != ["success"]:
        return None, "the verify run of this commit has not passed"
    return next_version(name, code, tags), f"{len(entries)} new since {tag}"


def notes() -> tuple[str, str]:
    """The version before this prerelease, and the new changelog entries under their headings."""
    previous = previous_tag()
    text = ""
    last = None
    for heading, entry in changes_since(previous):
        text += (f"\n{heading}\n\n" if heading != last else "") + entry + "\n"
        last = heading
    return previous.removeprefix("v"), text.strip()


def main(args: list[str]) -> None:
    match args:
        case ["check"]:
            version, reason = decide()
            text = f"Prerelease {version}: {reason}\n\n{notes()[1]}" if version else f"No prerelease: {reason}"
            print(text)
            for name, line in (("GITHUB_OUTPUT", f"version={version or ''}"), ("GITHUB_STEP_SUMMARY", text)):
                if name in os.environ:
                    with open(os.environ[name], "a") as file:
                        file.write(line + "\n")
        case ["apply", version]:
            path = ROOT / GRADLE
            path.write_text(with_version(path.read_text(), version))
            print("{} with versionCode {}".format(*declared()))
        case _:
            sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
