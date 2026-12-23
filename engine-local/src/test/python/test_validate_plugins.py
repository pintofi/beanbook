"""The check run around a save loads the ledger with the installed plugins, as the screens do."""

import json
import pathlib
import sys
import tempfile
import textwrap
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[2] / "main" / "python"))

import writer

OPENS_FEE_ACCOUNTS = """
from beancount.core import data
__plugins__ = ("open_fees",)

def open_fees(entries, options_map):
    accounts = {p.account for e in entries if isinstance(e, data.Transaction) for p in e.postings}
    opened = [data.Open(data.new_metadata("plugin", 0), entries[0].date, a, None, None)
              for a in sorted(accounts) if a.startswith("Expenses:Fees:")]
    return opened + list(entries), []
"""

CAPS_CASH = """
import collections
from beancount.core import data
__plugins__ = ("cap",)
Error = collections.namedtuple("Error", "source message entry")

def cap(entries, options_map):
    return entries, [Error(e.meta, "Cash payment over 100", e)
                     for e in entries if isinstance(e, data.Transaction)
                     for p in e.postings if p.account == "Assets:Cash" and p.units.number < -100]
"""


class ValidateWithPlugins(unittest.TestCase):
    def check(self, module, source, ledger):
        root = pathlib.Path(tempfile.mkdtemp())
        (root / "site").mkdir()
        (root / "site" / f"{module}.py").write_text(textwrap.dedent(source))
        main = root / "main.beancount"
        main.write_text(f'plugin "{module}"\n2026-01-01 open Assets:Cash\n' + textwrap.dedent(ledger))
        found = [e["message"] for e in json.loads(writer.validate(str(main), str(root / "site")))["errors"]]
        # A file written into the folder would make the integrity check call the plugin changed.
        self.assertEqual([f"{module}.py"], [p.name for p in (root / "site").iterdir()])
        return found

    def test_an_account_a_plugin_opens_is_not_an_error(self):
        errors = self.check("open_fees_plugin", OPENS_FEE_ACCOUNTS, """
            2026-02-01 * "Card fee"
              Expenses:Fees:Card  3 USD
              Assets:Cash
        """)
        self.assertEqual([], errors)

    def test_a_plugins_rule_is_reported_at_the_save(self):
        errors = self.check("cap_plugin", CAPS_CASH, """
            2026-01-01 open Expenses:Food
            2026-02-01 * "Dinner"
              Expenses:Food  500 USD
              Assets:Cash
        """)
        self.assertEqual(["Cash payment over 100"], errors)


if __name__ == "__main__":
    unittest.main()
