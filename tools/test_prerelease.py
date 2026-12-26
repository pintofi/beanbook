#!/usr/bin/env python3
"""Checks tools/prerelease.py against small repositories made for each case, and this repository's own files.

    python3 tools/test_prerelease.py
"""
import json
import os
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

import prerelease

REPO = prerelease.ROOT
GRADLE = '        versionCode = {}\n        versionName = "{}"\n'
ONE = "- One. ([#1])"
TWO = "- Two. ([#2], fixes [#1])"
THREE = "- Three,\n  on two lines. ([#3])"


class Decide(unittest.TestCase):
    """A repository with 1.1.1 released, to which each test adds commits and tags."""

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = prerelease.ROOT = Path(folder.name)
        self.addCleanup(setattr, prerelease, "ROOT", REPO)
        self.real_run = prerelease.run
        prerelease.run = self.run_command
        self.addCleanup(setattr, prerelease, "run", self.real_run)
        self.drafts = set()
        self.verify = "success"
        self.builds = 0
        self.git("init", "-q", "-b", "main")
        self.version("1.1.1", 11)
        self.commit(ONE, released="1.1.0")
        self.git("tag", "v1.1.1")

    def git(self, *args):
        # A fixed identity, and none of the machine's own settings such as signed tags.
        env = os.environ | {"GIT_CONFIG_GLOBAL": os.devnull, "GIT_CONFIG_SYSTEM": os.devnull}
        subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@example.org", *args],
                       cwd=self.root, check=True, stdout=subprocess.DEVNULL, env=env)

    def run_command(self, *command):
        if command[:3] == ("gh", "release", "list"):
            tags = self.real_run("git", "tag").splitlines()
            return json.dumps([{"tagName": t} for t in tags if t not in self.drafts])
        if command[:3] == ("gh", "run", "list"):
            return json.dumps([] if self.verify is None else [{"conclusion": self.verify}])
        return self.real_run(*command)

    def version(self, name, code):
        path = self.root / prerelease.GRADLE
        path.parent.mkdir(exist_ok=True)
        path.write_text(GRADLE.format(code, name))

    def commit(self, *unreleased, released="", app=True):
        """Commits a changelog with [unreleased] entries, a [released] section holding #1, and a change to the app."""
        text = "# Changelog\n\n## [Unreleased]\n\n"
        text += "### Fixed\n\n" + "\n".join(unreleased) + "\n\n" if unreleased else ""
        text += f"## [{released or '1.1.1'}] - 2026-12-25\n\n### Added\n\n{ONE}\n\n[#1]: https://example.org/1\n"
        (self.root / "CHANGELOG.md").write_text(text)
        self.builds += 1
        (self.root / ("app/code.kt" if app else "README.md")).write_text(str(self.builds))
        self.git("add", "-A")
        self.git("commit", "-q", "-m", "x")

    def due(self):
        return prerelease.decide()[0]

    def test_a_new_entry_is_due_once(self):
        self.commit(TWO)
        self.assertEqual("1.1.2-beta1", self.due())
        self.assertEqual("1.1.2-beta1", self.due(), "a run that failed left no tag, so it is tried again")
        self.git("tag", "v1.1.2-beta1")
        self.assertIsNone(self.due())

    def test_nothing_unreleased(self):
        self.commit()
        self.assertIsNone(self.due())

    def test_reworded_moved_and_removed_entries_are_not_new(self):
        self.commit(TWO, THREE)
        self.git("tag", "v1.1.2-beta1")
        for entries in ([THREE, TWO], ["- Two, said better. ([#2])", THREE], [THREE]):
            self.commit(*entries)
            self.assertIsNone(self.due(), entries)

    def test_only_what_is_new_is_in_the_notes(self):
        self.commit(TWO)
        self.git("tag", "v1.1.2-beta1")
        self.commit(TWO, THREE)
        self.assertEqual("1.1.2-beta2", self.due())
        self.assertEqual(("1.1.2-beta1", "### Fixed\n\n" + THREE), prerelease.notes())

    def test_beta_ten_comes_after_beta_nine(self):
        self.commit(TWO)
        for n in range(1, 11):
            self.git("tag", f"v1.1.2-beta{n}")
        self.commit(TWO, THREE)
        self.assertEqual("1.1.2-beta11", self.due())

    def test_a_stable_release_in_between(self):
        self.commit(TWO)
        self.git("tag", "v1.1.2-beta1")
        self.version("1.2.0", 100)
        self.commit(TWO.replace("Two", "Late"), "- Late. ([#4])")
        self.assertIsNone(self.due(), "1.2.0 is not tagged yet")
        self.git("tag", "v1.2.0")
        self.commit(THREE)
        self.drafts = {"v1.2.0"}
        self.assertIsNone(self.due(), "1.2.0 is still a draft")
        self.drafts = set()
        self.assertEqual("1.2.1-beta1", self.due())

    def test_an_entry_without_a_change_to_the_app_waits_for_one(self):
        self.commit(TWO, app=False)
        self.assertIsNone(self.due())
        self.commit(TWO)
        self.assertEqual("1.1.2-beta1", self.due())

    def test_main_must_have_passed(self):
        self.commit(TWO)
        for self.verify in ("failure", "cancelled", "", None):
            self.assertIsNone(self.due(), self.verify)


class Version(unittest.TestCase):
    def test_codes_rise_from_stable_through_prereleases_to_the_next_stable(self):
        for code in (11, 100, 1200):
            written = [code]
            for n in (1, 2, 10, 88):
                gradle = prerelease.with_version(GRADLE.format(code, "1.1.1"), f"1.1.2-beta{n}")
                written.append(int(prerelease.CODE.search(gradle)[2]))
                self.assertIn(f'versionName = "1.1.2-beta{n}"', gradle)
            written.append(prerelease.next_stable_code(code))
            self.assertEqual(sorted(set(written)), written)

    def test_it_stops_when_the_codes_run_out(self):
        self.assertEqual("1.1.2-beta88", prerelease.next_version("1.1.1", 11, ["v1.1.2-beta87"]))
        with self.assertRaises(SystemExit):
            prerelease.next_version("1.1.1", 11, ["v1.1.2-beta88"])

    def test_only_a_prerelease_version_is_written(self):
        for version in ("1.1.2", "1.1.2-beta", "1.1.2-beta0", '1.1.2-beta1"', "1.1.2-beta1\n", "../x"):
            with self.assertRaises(SystemExit, msg=version):
                prerelease.with_version(GRADLE.format(11, "1.1.1"), version)

    def test_this_repository(self):
        gradle = (REPO / prerelease.GRADLE).read_text()
        self.assertRegex(prerelease.with_version(gradle, "9.9.9-beta1"), r'versionName = "9\.9\.9-beta1"')
        name, code = prerelease.declared()
        self.assertRegex(name, r"^\d+\.\d+\.\d+$")
        self.assertTrue(code == 11 or code % 100 == 0,
                        f"{prerelease.GRADLE}: versionCode {code} must be a multiple of 100; the codes between "
                        "are for prereleases (CONTRIBUTING.md, Releasing)")
        changelog = (REPO / "CHANGELOG.md").read_text()
        self.assertEqual([], prerelease.new_entries(changelog, changelog))
        unreleased = re.search(r"## \[Unreleased\]\n(.*?)\n## \[", changelog, re.S)[1]
        self.assertEqual(len(re.findall(r"^- ", unreleased, re.M)), len(prerelease.new_entries(changelog, "")))


if __name__ == "__main__":
    unittest.main()
