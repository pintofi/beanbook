"""Runs release-notes.py with a stand-in `gh`, for the New Contributors section."""
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parent / "release-notes.py"


def notes(generated):
    with tempfile.TemporaryDirectory() as folder:
        gh = Path(folder) / "gh"
        gh.write_text(f"#!{sys.executable}\nprint({generated!r})\n")
        gh.chmod(0o755)
        checksums = Path(folder) / "checksums.txt"
        checksums.write_text("0" * 64 + "  beanbook-1.1.1-universal.apk\n")
        env = dict(os.environ, PATH=f"{folder}{os.pathsep}{os.environ['PATH']}", GITHUB_REPOSITORY="o/r")
        return subprocess.run(
            [sys.executable, "-I", str(SCRIPT), "1.1.1", str(checksums)],
            env=env, check=True, capture_output=True, text=True,
        ).stdout


class NewContributorsTest(unittest.TestCase):
    def test_follows_the_changes_without_bots(self):
        text = notes(
            "## What's Changed\r\n* A by @x in u/1\r\n\r\n## New Contributors\r\n"
            "* @someone made their first contribution in u/2\r\n"
            "* @dependabot[bot] made their first contribution in u/3\r\n\r\n**Full Changelog**: u"
        )
        self.assertIn("## New Contributors\n* @someone made their first contribution in u/2\n\n### Download", text)
        self.assertNotIn("dependabot", text)
        self.assertNotIn("What's Changed", text)

    def test_is_left_out_when_nobody_is_new(self):
        text = notes("## New Contributors\n* @dependabot[bot] made their first contribution in u/3\n")
        self.assertNotIn("New Contributors", text)


if __name__ == "__main__":
    unittest.main()
