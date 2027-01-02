"""A ledger marked as held runs none of the code that came with it (docs/dev/threat-model.md 3.6a)."""

import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "main" / "python"))

import ledger  # noqa: E402
import writer  # noqa: E402
from held_code import REFUSAL  # noqa: E402

LEDGER = """option "title" "Held"
2026-01-01 open Assets:Cash
2026-01-01 open Expenses:Food
2026-01-02 * "Tea"
  Expenses:Food  2 EUR
  Assets:Cash
"""


class HeldCodeTest(unittest.TestCase):
    def setUp(self):
        self.dir = Path(tempfile.mkdtemp())
        self.ran = self.dir / "ran"
        self.main = self.dir / "main.beancount"
        cache = tempfile.mkdtemp()
        patched = mock.patch.dict(os.environ, {"BEANBOOK_LOADER_CACHE_DIR": cache})
        patched.start()
        self.addCleanup(patched.stop)
        self.addCleanup(self._forget)
        self._modules = set(sys.modules)

    def _forget(self):
        for name in set(sys.modules) - self._modules:
            if name.startswith("held_"):
                del sys.modules[name]

    def module(self, name):
        (self.dir / f"{name}.py").write_text(
            f"open({str(self.ran)!r}, 'w').close()\n"
            "__plugins__ = ['go']\n"
            "def go(entries, options): return entries, []\n"
        )

    def write(self, extra, hold=True):
        self.main.write_text(LEDGER + extra)
        if hold:
            (self.dir / "plugins").mkdir(exist_ok=True)
            (self.dir / "plugins" / "code-held").write_text("")

    def load(self):
        ledger.drop_entry_cache()
        return ledger.json.loads(ledger.inspect(str(self.main)))

    def sneaky(self):
        """Text that a bundled plugin would `eval`, creating the marker file."""
        return f"open({str(self.ran)!r}, 'w').close() or 0.1"

    def test_a_plugin_beside_the_ledger_does_not_run(self):
        self.module("held_beside")
        self.write('option "insert_pythonpath" "true"\nplugin "held_beside"\n')
        payload = self.load()
        writer.validate(str(self.main))
        self.assertFalse(self.ran.exists())
        self.assertEqual(["held_beside"], payload["held_code"])

    def test_indented_and_included_lines_are_held_too(self):
        self.module("held_indented")
        (self.dir / "more.beancount").write_text('option "insert_pythonpath" "true"\n')
        self.write('include "more.beancount"\n  plugin "held_indented"\n')
        self.load()
        self.assertFalse(self.ran.exists())

    def test_text_a_bundled_plugin_would_run_is_held(self):
        for name in ("check_average_cost", "check_commodity", "commodity_attr", "pedantic"):
            self.write(f'plugin "beancount.plugins.{name}" "{self.sneaky()}"\n')
            self.load()
            self.assertFalse(self.ran.exists(), name)

    def test_bundled_plugins_with_plain_settings_still_run(self):
        self.write('plugin "beancount.plugins.auto_accounts"\nplugin "beancount.plugins.check_average_cost" "0.01"\n')
        payload = self.load()
        self.assertEqual([], payload["held_code"])
        self.assertEqual(0, payload["error_count"])

    def test_a_plain_setting_in_any_alphabet_is_not_code(self):
        self.write('plugin "beancount.plugins.currency_accounts" "Equity:Конвертация"\n')
        self.assertEqual([], self.load()["held_code"])

    def test_extensions_and_import_settings_are_named(self):
        self.write('2026-01-01 custom "fava-extension" "held_ext"\n2026-01-01 custom "fava-option" "import-config" "go.txt"\n')
        self.assertEqual(["held_ext", "go.txt"], self.load()["held_code"])

    def test_a_ledger_in_a_subfolder_is_held_by_the_mark_above_it(self):
        self.module("held_sub")
        (self.dir / "books").mkdir()
        self.main = self.dir / "books" / "main.beancount"
        (self.dir / "held_sub.py").rename(self.dir / "books" / "held_sub.py")
        self.write('option "insert_pythonpath" "true"\nplugin "held_sub"\n')
        self.load()
        self.assertFalse(self.ran.exists())

    def test_allowing_runs_it_with_no_change_to_the_ledger(self):
        self.module("held_later")
        self.write('option "insert_pythonpath" "true"\nplugin "held_later"\n')
        self.load()
        (self.dir / "plugins" / "code-held").unlink()
        payload = self.load()
        self.assertTrue(self.ran.exists())
        self.assertEqual([], payload["held_code"])

    def test_a_ledger_without_the_mark_runs_as_before(self):
        self.module("held_mine")
        self.write('option "insert_pythonpath" "true"\nplugin "held_mine"\n', hold=False)
        self.load()
        self.assertTrue(self.ran.exists())


class HeldFavaTest(HeldCodeTest):
    """The same through Fava, which imports extensions and import settings by itself."""

    def start(self, extra, hold=True):
        import engine
        import fava.core.ingest  # noqa: F401

        self.write(extra, hold)
        engine.guard_fava()
        from fava.application import create_app

        app = create_app([self.main], load=True)
        return app.config["LEDGERS"].ledgers[0], app

    def test_fava_imports_neither_extension_nor_import_settings(self):
        (self.dir / "held_fext.py").write_text(f"open({str(self.ran)!r}, 'w').close()\n")
        (self.dir / "go.txt").write_text(f"open({str(self.ran)!r}, 'w').close()\nCONFIG = []\n")
        served, self.app = self.start(
            '2026-01-01 custom "fava-extension" "held_fext"\n'
            '2026-01-01 custom "fava-option" "import-config" "go.txt"\n'
        )
        self.assertFalse(self.ran.exists())
        self.assertTrue(any("held_fext" in error.message for error in served.errors))
        # Extension health reads the same list, and says so rather than calling it loaded.
        import engine
        import extension_state

        engine._record_extension_errors(self.app)
        self.assertEqual(REFUSAL, extension_state.errors["held_fext"])

    def test_a_made_up_bundled_extension_does_not_leave_the_folder_importable(self):
        self.start('2026-01-01 custom "fava-extension" "fava.ext.nope"\n')
        self.assertNotIn(str(self.dir), sys.path)

    def test_a_folder_swapped_in_during_a_load_runs_nothing(self):
        import held_code
        from beancount.parser import booking

        self.module("held_swapped")
        self.write('option "insert_pythonpath" "true"\nplugin "held_swapped"\n', hold=False)
        book = booking.book

        def swap_then_book(*args):
            (self.dir / "plugins").mkdir(exist_ok=True)
            (self.dir / "plugins" / "code-held").write_text("")
            return book(*args)

        held_code.install()
        with mock.patch.object(booking, "book", swap_then_book):
            self.load()
        self.assertFalse(self.ran.exists())

    def test_the_mark_is_never_a_document_to_delete_or_move(self):
        import fava.json_api as api

        served, _ = self.start('2026-01-01 custom "fava-option" "import-dirs" "plugins"\n')
        self.assertFalse(api.is_document_or_import_file(str(self.dir / "plugins" / "code-held"), served))

    def test_a_folder_with_a_like_name_is_not_an_import_folder(self):
        import fava.json_api as api

        served, _ = self.start('2026-01-01 custom "fava-option" "import-dirs" "inbox"\n', hold=False)
        inside = api.is_document_or_import_file(str(self.dir / "inbox" / "a.csv"), served)
        sibling = api.is_document_or_import_file(str(self.dir / "inbox-private" / "a.csv"), served)
        climbed = api.is_document_or_import_file(str(self.dir / "inbox" / ".." / "main.beancount"), served)
        self.assertEqual((True, False, False), (inside, sibling, climbed))


# HeldFavaTest borrows the helpers only.
for _name in [n for n in vars(HeldCodeTest) if n.startswith("test_")]:
    setattr(HeldFavaTest, _name, None)

if __name__ == "__main__":
    unittest.main()
