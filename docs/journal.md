# Journal

The Journal lists every entry in your ledger, newest first, with its postings, under a heading for each month. It is where you search, filter, open an entry and change it.

## Use it

1. Open **Journal** from the bottom bar.
2. Type in **Search entries** to narrow the list. A comma means "or". The search row tucks away as you scroll down and comes back when you scroll up.
3. Tap **Filters** for more ways to narrow it (below).
4. Tap an entry to see it in full: its postings, tags, links, documents, and the file and line it is written at. On a wide screen, such as a tablet, it opens beside the list.
5. From an entry you can **Clone** or **Edit** it. **Delete** is in the menu beside them. The last change can be undone from the bar that appears at the bottom.
6. Hold an entry to select it, then tap others. The bar at the bottom can **Select all** or delete them. Entries Beancount generated are left out of Select all.
7. Tap **+** to add an entry. See [Entries](entries.md).

## Filters

**Filters** combines these. The button shows how many are on.

- **Period**: tap **This month**, **Last month**, **This year** or **Last year**, type one, or tap **Choose a period** to pick a day, a range of days, a week, a month or a year. Examples: `2024`, `2024-03`, `2024-Q1`, `FY2024`, `2024-01-15 to 2024-03-10`.
- **Text**: searches payees, descriptions and notes.
- **Tags and links**: `#trip` keeps entries with that tag, `-#reimbursed` leaves them out, `^invoice-4411` matches a link.
- **Amount**: `>100`, `>=100`, `<50`, `<=50` or `=12.5`.
- **Account**: entries with a posting to an account whose name contains the text.
- **Payee**: entries whose payee contains the text. The ledger's payees are suggested as you type.
- **Flags and errors**: show only **Errors**, **Pending** (`!`) or **Other flags**.

The button at the bottom of the sheet applies them. When it can, it says how many entries you will see.

These are Fava's filters, so Fava's own pages explain every case: [filter syntax](https://github.com/beancount/fava/blob/v1.30.15/src/fava/help/filters.md).

Filters apply to Home, the Journal and Balances together. While a period filter is on, balances show what each account held at the end of the period. A search or filter that matches nothing offers a button to undo it.

## Good to know

- Entries with an error are marked.
- An entry written by hand can still be opened. Saving it from the form keeps every word and figure but lines it up the way Beanbook writes entries.

## If something goes wrong

- **The list is empty but you have entries.** A filter is on. Tap **Clear all**.
- **Entries are missing after an import.** Check that the files they live in are included from your main file. See [Getting started](getting-started.md).
