import tempfile
import unittest
from pathlib import Path

import wiki

URL = "https://github.com/pintofi/beanbook"


class WikiTest(unittest.TestCase):
    def repo(self, help_links: str, home: str = "# Home\n") -> Path:
        root = Path(tempfile.mkdtemp())
        (root / "docs" / "dev").mkdir(parents=True)
        (root / "docs" / "dev" / "architecture.md").write_text("# Architecture\n")
        (root / "docs" / "help.md").write_text(f"# Help\n\n## Using the app\n\n{help_links}\n")
        (root / "docs" / "home.md").write_text(home)
        return root

    def test_pages_and_links_are_rewritten(self):
        root = self.repo("- [Home](home.md#cards)", "# Home\n\n[Help](help.md), [why](dev/architecture.md).\n")
        files = wiki.build(root, "v1.0.0")
        self.assertEqual({"Home.md", "Home-screen.md", "_Sidebar.md", "_Footer.md"}, set(files))
        self.assertIn("From v1.0.0.", files["_Footer.md"])
        self.assertNotIn("copied from", files["Home.md"])
        self.assertIn(f"- [Home]({URL}/wiki/Home-screen)", files["_Sidebar.md"])
        self.assertIn(f"({URL}/wiki/Home-screen#cards)", files["Home.md"])
        self.assertIn(f"[why]({URL}/blob/v1.0.0/docs/dev/architecture.md)", files["Home-screen.md"])

    def test_a_page_the_index_does_not_list_stops_the_build(self):
        with self.assertRaisesRegex(ValueError, "home.md"):
            wiki.build(self.repo("Nothing."), "main")


if __name__ == "__main__":
    unittest.main()
