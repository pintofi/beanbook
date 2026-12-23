"""One parse is shared by the check around a save, the reload after it and Fava, and never a stale one."""

import json
import os
import pathlib
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, str(pathlib.Path(__file__).parents[2] / "main" / "python"))

import engine
import ledger
import writer

MAIN = """option "documents" "docs"
include "years/*.beancount"
2026-01-01 open Assets:Cash
2026-01-01 open Expenses:Food
"""
ENTRY = '2026-02-0{} * "Lunch"\n  Expenses:Food  {} USD\n  Assets:Cash\n'
OLD = (1_000_000_000, 1_000_000_000)


class SharedParseTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.addCleanup(ledger.drop_entry_cache)
        ledger.drop_entry_cache()
        self.root = pathlib.Path(folder.name).resolve()
        (self.root / "docs" / "Expenses" / "Food").mkdir(parents=True)
        (self.root / "years").mkdir()
        self.main = self.root / "main.beancount"
        self.main.write_text(MAIN)
        self.year = self.root / "years" / "2026.beancount"
        self.year.write_text(ENTRY.format(1, 10))
        self.age()
        self.real_parse = ledger._parse
        # Through Beancount's saved parse, as a large ledger goes: every load here writes one.
        from beancount import loader

        cache = tempfile.TemporaryDirectory()
        self.addCleanup(cache.cleanup)
        mock.patch.dict(os.environ, {"BEANBOOK_LOADER_CACHE_DIR": cache.name}).start()
        mock.patch.object(loader, "PICKLE_CACHE_THRESHOLD", 0).start()
        self.parses = mock.patch.object(ledger, "_parse", wraps=ledger._parse).start()
        self.addCleanup(mock.patch.stopall)

    def age(self):
        for path in [self.root, *self.root.rglob("*")]:
            os.utime(path, OLD)

    def load(self, plugin_dirs="", allow_bridge=True):
        """The number of real parses one load took, and what it returned."""
        before = self.parses.call_count
        loaded = ledger._load(str(self.main), plugin_dirs, allow_bridge)
        return self.parses.call_count - before, loaded

    def assert_parsed_again_after(self, change):
        self.load()
        self.assertEqual(0, self.load()[0])
        change()
        parses, loaded = self.load()
        self.assertEqual(1, parses)
        fresh = ledger._parse(str(self.main), "", True)
        self.assertEqual(fresh[0], loaded[0])
        self.assertEqual([e.message for e in fresh[1]], [e.message for e in loaded[1]])
        return loaded

    def test_the_check_and_the_reload_share_the_parse_of_a_save(self):
        self.load()
        self.year.write_text(ENTRY.format(1, 10) + ENTRY.format(2, 20))  # just now, as a save does
        before = self.parses.call_count
        self.assertEqual([], json.loads(writer.validate(str(self.main)))["errors"])
        self.assertEqual(2, len(json.loads(ledger.inspect(str(self.main)))["journal"]))
        self.assertEqual(1, self.parses.call_count - before)

    def test_a_same_size_edit_with_the_old_time_put_back(self):
        def change():
            self.year.write_text(ENTRY.format(1, 99))
            os.utime(self.year, OLD)

        loaded = self.assert_parsed_again_after(change)
        self.assertIn("99", str(loaded[0][-1].postings[0].units))

    def test_a_new_file_an_include_matches(self):
        loaded = self.assert_parsed_again_after(
            lambda: (self.root / "years" / "2027.beancount").write_text(ENTRY.format(3, 5))
        )
        self.assertEqual(4, len(loaded[0]))

    def test_an_included_file_removed(self):
        self.assert_parsed_again_after(self.year.unlink)

    def test_a_document_that_appears_in_the_folder(self):
        loaded = self.assert_parsed_again_after(
            lambda: (self.root / "docs" / "Expenses" / "Food" / "2026-02-01.bill.pdf").write_bytes(b"x")
        )
        self.assertIn("Document", [type(e).__name__ for e in loaded[0]])

    def test_a_named_document_that_goes_missing(self):
        bill = self.root / "bill.pdf"
        bill.write_bytes(b"x")
        self.main.write_text(MAIN + '2026-02-01 document Expenses:Food "bill.pdf"\n')
        self.age()
        self.assertEqual(1, len(self.assert_parsed_again_after(bill.unlink)[1]))

    def test_another_plugin_set_bridge_rule_or_a_changed_plugin(self):
        site = self.root / "site"
        site.mkdir()
        self.load()
        self.assertEqual(1, self.load(str(site))[0])
        self.assertEqual(1, self.load(str(site), allow_bridge=False)[0])
        (site / "newly_installed.py").write_text("")
        self.assertEqual(1, self.load(str(site), allow_bridge=False)[0])

    def test_a_ledger_using_a_plugin_that_is_not_beancounts_is_always_parsed(self):
        site = self.root / "site"
        site.mkdir()
        plugin = "__plugins__ = ('run',)\ndef run(entries, options):\n    return entries, []\n"
        (site / "my_plugin.py").write_text(plugin)
        self.main.write_text('plugin "my_plugin"\n' + MAIN)
        self.age()
        self.assertEqual(1, self.load(str(site))[0])
        self.assertEqual(1, self.load(str(site))[0])

    def test_a_restarted_engine_parses_again(self):
        self.load()
        engine.stop()
        self.assertEqual(1, self.load()[0])

    def edit_during_the_next_load(self):
        real = self.real_parse

        def parse_then_edit(*args):
            loaded = real(*args)
            self.year.write_text(ENTRY.format(1, 99))  # same size, and the old time put back
            os.utime(self.year, OLD)
            return loaded

        self.parses.side_effect = parse_then_edit

    def assert_the_edit_is_seen(self):
        self.parses.side_effect = None
        parses, loaded = self.load()
        self.assertEqual(1, parses)
        self.assertIn("99", str(loaded[0][-1].postings[0].units))

    def test_an_edit_during_the_first_load(self):
        self.edit_during_the_next_load()
        self.load()
        self.assert_the_edit_is_seen()

    def test_an_edit_during_the_load_after_a_save(self):
        self.load()
        self.year.write_text(ENTRY.format(1, 10) + ENTRY.format(2, 20))
        self.edit_during_the_next_load()
        self.load()
        self.assert_the_edit_is_seen()

    def test_an_include_that_matched_nothing_and_then_does(self):
        self.main.write_text(MAIN + 'include"later/*.beancount"\n')
        (self.root / "later").mkdir()
        self.age()
        self.assert_parsed_again_after(
            lambda: (self.root / "later" / "a.beancount").write_text(ENTRY.format(4, 1))
        )

    def test_a_document_deleted_during_the_load(self):
        bill = self.root / "docs" / "bill.pdf"
        bill.write_bytes(b"x")
        self.main.write_text(MAIN + '2026-02-01 document Expenses:Food "docs/bill.pdf"\n')
        self.age()
        real = self.real_parse

        def parse_then_delete(*args):
            loaded = real(*args)
            bill.unlink()
            return loaded

        self.parses.side_effect = parse_then_delete
        self.load()
        # Not kept. (Beancount's own saved parse does not look at documents, here or before.)
        self.assertIsNone(ledger._ENTRY_CACHE)

    def test_the_kept_parse_is_what_a_fresh_one_gives_after_every_reader(self):
        self.main.write_text(
            MAIN + 'plugin "beancount.plugins.auto_accounts"\n2026-03-01 balance Assets:Cash 5 USD\n'
            '2026-03-02 document Expenses:Food "missing.pdf"\n'
        )
        (self.root / "docs" / "Expenses" / "Food" / "2026-02-01.bill.pdf").write_bytes(b"x")
        self.age()
        import fava.core

        self.addCleanup(setattr, fava.core, "load_uncached", fava.core.load_uncached)
        ledger.share_with_fava()
        ledger.inspect(str(self.main))
        ledger.view(str(self.main), time="2026")
        ledger.matching_transactions(str(self.main), "#none")
        book = fava.core.FavaLedger(str(self.main))
        book.get_filtered(time="2026").root_tree  # noqa: B018 - reads the tree
        self.assertEqual(1, self.parses.call_count)
        kept, fresh = self.load()[1], ledger._parse(str(self.main), "", True)
        self.assertEqual(fresh[0], kept[0])  # entries, metadata included
        self.assertEqual([(e.source, e.message) for e in fresh[1]], [(e.source, e.message) for e in kept[1]])
        options = lambda o: {k: v for k, v in o.items() if k != "dcontext"}
        self.assertEqual(options(fresh[2]), options(kept[2]))

    def test_a_saved_parse_from_before_is_not_taken_for_a_check_or_for_fava(self):
        import fava.core

        self.addCleanup(setattr, fava.core, "load_uncached", fava.core.load_uncached)
        ledger.share_with_fava()
        self.load()
        ledger.drop_entry_cache()
        (self.root / "docs" / "Expenses" / "Food" / "2026-02-01.bill.pdf").write_bytes(b"x")
        self.age()
        self.load()  # answered by Beancount's saved parse, which does not look in the folders
        book = fava.core.FavaLedger(str(self.main))
        self.assertIn("Document", [type(e).__name__ for e in book.all_entries])

    def test_what_one_reader_changes_the_next_does_not_see(self):
        first = self.load()[1]
        first[0].clear()
        first[2]["title"] = "changed"
        again = self.load()[1]
        self.assertEqual(3, len(again[0]))
        self.assertNotEqual("changed", again[2]["title"])

    def test_fava_takes_the_kept_parse_only_while_it_matches(self):
        import fava.core

        real = fava.core.load_uncached
        self.addCleanup(setattr, fava.core, "load_uncached", real)
        fava_parses = mock.Mock(wraps=real)
        fava.core.load_uncached = fava_parses
        ledger.share_with_fava()
        ledger.share_with_fava()
        self.load()
        book = fava.core.FavaLedger(str(self.main))
        self.assertEqual(0, fava_parses.call_count)
        self.assertEqual(3, len(book.all_entries))
        self.year.write_text(ENTRY.format(1, 10) + ENTRY.format(2, 20))
        book.load_file()
        self.assertEqual(1, fava_parses.call_count)
        self.assertEqual(4, len(book.all_entries))

    def test_fava_parses_for_itself_when_the_ledger_names_an_extension(self):
        import fava.core

        real = fava.core.load_uncached
        self.addCleanup(setattr, fava.core, "load_uncached", real)
        fava_parses = mock.Mock(wraps=real)
        fava.core.load_uncached = fava_parses
        ledger.share_with_fava()
        self.main.write_text(MAIN + '2026-01-01 custom "fava-extension" "nothing_there"\n')
        self.age()
        self.load()
        fava.core.FavaLedger(str(self.main))
        self.assertEqual(1, fava_parses.call_count)


if __name__ == "__main__":
    unittest.main()
