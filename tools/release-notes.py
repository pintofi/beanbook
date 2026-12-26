#!/usr/bin/env python3
"""Writes the text of a GitHub release from the template.

Usage: tools/release-notes.py <version> <checksums-file>

The changes come straight from the version's section of CHANGELOG.md, so the file is the one place
they are written: its `###` headings (Added, Changed, Fixed, Security and so on) and its entries,
with the `[#123]` references turned into plain #123, which GitHub links in a release.

Every release opens with a short summary a person writes, in release-notes/<version>.md; without
it the release is stopped, so a draft is never made with the changes alone. A prerelease (1.1.2-beta1)
has no summary and no section of its own: its changes are the entries under [Unreleased] that the
release or prerelease before it did not have (tools/prerelease.py).

After the changes comes "New Contributors", as GitHub writes it: GitHub is asked, through `gh`,
who is new since the previous release, and bots are left out. With nobody new there is no section,
and outside GitHub Actions (no GITHUB_REPOSITORY) nothing is asked.

The certificate fingerprint is read from the F-Droid recipe, so it lives in one place. The output
goes to stdout. A version with no section, or an empty one, in the changelog stops the release.
"""
import os
import re
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent
version, checksums = sys.argv[1], Path(sys.argv[2])

changelog = (root / "CHANGELOG.md").read_text()
if "-" in version:
    sys.path.insert(0, str(root / "tools"))  # python -I leaves it out
    import prerelease
    previous, changes = prerelease.notes()
    if not changes:
        sys.exit(f"CHANGELOG.md has nothing under [Unreleased] that {previous} does not have")
    summary = f"Prerelease of the Expert edition, built from `main`. Changes since {previous}:\n\n"
else:
    section = re.search(rf"^## \[{re.escape(version)}\][^\n]*\n(.*?)(?=^## \[|^\[Unreleased\]:|\Z)", changelog, re.M | re.S)
    if not section or "- " not in section.group(1):
        sys.exit(f"CHANGELOG.md has no entries under [{version}]")
    changes = section.group(1).strip()

    summary_file = root / "release-notes" / f"{version}.md"
    if not summary_file.is_file() or not summary_file.read_text().strip():
        sys.exit(f"missing release-notes/{version}.md: write the release summary first")
    summary = summary_file.read_text().strip() + "\n\n"

    versions = re.findall(r"^## \[(\d+\.\d+\.\d+)\]", changelog, re.M)
    if version not in versions:
        sys.exit(f"CHANGELOG.md has no [{version}] section")
    later = versions[versions.index(version) + 1:]
    previous = later[0] if later else None

recipe = (root / "fdroid" / "io.github.pintofi.beanbook.expert.yml").read_text()
cert = re.search(r"^AllowedAPKSigningKeys:\s*([0-9a-f]{64})\s*$", recipe, re.M)
if not cert:
    sys.exit("no signing certificate fingerprint in the F-Droid recipe")

def new_contributors():
    repo = os.environ.get("GITHUB_REPOSITORY")
    if not repo or previous is None or "-" in version:
        return ""
    # The previous release is named, or GitHub picks one itself. A failure stops the release notes.
    generated = subprocess.run(
        ["gh", "api", f"repos/{repo}/releases/generate-notes", "-f", f"tag_name=v{version}",
         "-f", f"previous_tag_name=v{previous}", "-q", ".body"],
        check=True, capture_output=True, text=True,
    ).stdout
    found = re.search(r"^## New Contributors\s*\n((?:\*[^\n]*\n?)+)", generated.replace("\r", ""), re.M)
    lines = [line for line in (found.group(1).splitlines() if found else []) if "[bot]" not in line]
    return "\n\n## New Contributors\n" + "\n".join(lines) if lines else ""


text = (root / ".github" / "release-notes-template.md").read_text()
if previous is None:
    text = "\n".join(line for line in text.split("\n") if "{{PREVIOUS}}" not in line)
text = text.replace("{{PREVIOUS}}", previous or "").replace("{{VERSION}}", version)
text = text.replace("{{CHANGES}}", summary + re.sub(r"\[#(\d+)\]", r"#\1", changes) + new_contributors())
text = text.replace("{{CERT_SHA256}}", cert.group(1))

# One row per APK: the file name links to the release asset, and the column beside it holds its
# checksum. The link is the release-download address, which is the same before and after the
# draft is published.
ORDER = ["arm64-v8a", "x86_64", "universal"]
base = f"https://github.com/pintofi/beanbook/releases/download/v{version}"
sums = {}
for line in checksums.read_text().splitlines():
    if line.strip():
        digest, name = line.split(None, 1)
        sums[name.strip().lstrip("*")] = digest


def rank(name):
    return next((i for i, abi in enumerate(ORDER) if abi in name), len(ORDER))


rows = ["| File | SHA-256 |", "|---|---|"]
for name in sorted(sums, key=lambda n: (rank(n), n)):
    rows.append(f"| [{name}]({base}/{name}) | `{sums[name]}` |")
text = text.replace("{{DOWNLOADS}}", "\n".join(rows))
sys.stdout.write(text)
