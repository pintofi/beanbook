# Entries

An entry is one line item in your ledger: a purchase, a transfer, a balance check. The entry form writes it in Beancount's plain text, and shows you that text before anything is saved.

## Add an entry

1. Tap **+** in the Journal or Home, or use the [shortcut, tile or Share sheet](adding-from-elsewhere.md).
2. Pick **Transaction**, or **Other directives** for the rest (below).
3. Type the amount in the large field at the top. It belongs to the first posting.
4. Fill in the **Date**, an optional flag, **Payee** and **Description**. Payees, accounts and descriptions are suggested from your own ledger.
5. Give each posting an account and an amount. Leave the amount off one posting and Beancount fills in what balances it; the form says what it will put there.
6. Read **Will be written as**. It is the exact text.
7. Tap **Save entry**. The line above it names the file. The entry is reported as saved only after it has been written and read back.

## The form

- **Flags**: **Cleared** (`*`), **Pending** (`!`) or **Other**.
- **Tag**, **Link** and **Detail** add `#tags`, `^links` and key-value details to the entry. A posting has its own **Detail**.
- **More details** shows the rarer extras: **Attach file**, **Scan document**, **Commodity details** (a cost or price, for holdings and conversions) and details on a posting.
- **Add posting** adds another account line. The form shows what is left unbalanced and never balances an entry silently.
- Attached files and scanned pages are filed with the entry. See [Documents and scanning](documents-and-scanning.md).
- The arrow beside **Save entry** chooses the file. See below.
- **Templates** fills the form from a saved template. **Save as template** keeps the form's accounts, payee, description and amounts (not the date) for next time. A template can also [remind you](templates-and-reminders.md) when it is due.

## Other directives

The **Other directives** tab writes `commodity`, `price`, `balance`, `pad`, `event`, `note`, `document`, `query` and `custom` entries. Open and close an account from **More, Accounts**. What each directive means is in the [Beancount syntax guide](https://beancount.github.io/docs/beancount_language_syntax/).

## Where entries are saved

Entries go to the file chosen from the arrow beside **Save entry**, by default `transactions.beancount`. If that file is not yet read by your ledger, Beanbook asks before adding an `include` line to your main file. Set the defaults in **More, Entry files**.

## Change or remove an entry

Open it in the [Journal](journal.md), then **Edit**, **Clone** or **Delete**. Beanbook offers **Undo** after a change.

## If the entry has errors

If a save would add errors to the ledger, a dialog says how many and lists the first few. Nothing is saved yet. **Don't save** leaves the ledger as it was and your form as typed. **Save anyway** writes the entry with the errors kept; Undo can take it back.

## If something goes wrong

- **"Not saved".** The reason is shown. Your ledger is unchanged and the form keeps what you typed.
- **The amounts do not balance.** The form shows the difference. Add a posting for it, or leave one amount empty.
- **The account is missing.** Open it first from **More, Accounts**. Beanbook does not create accounts implicitly.
