# Files and the editor

**More, Files** lists your ledger's files and opens any of them as text. Use it when a change is easier to make by hand, or when you want to read exactly what Beanbook wrote.

## Use it

1. Open **More, Files** and tap a file.
2. Edit the text. Beanbook highlights Beancount syntax, completes account and payee names, and marks errors on the line and column Beancount reports.
3. Tap **Save**. The file is written only if the result still parses.
4. Tap **New file…** to add a file. Include it from your main file for the ledger to read it.

## Good to know

- Every included file is editable, in both editions.
- Save is refused if the file changed on disk since you opened it, and you see the difference. It is also refused if the new text does not parse; the error is shown at its place and your text stays.
- Unsaved edits are kept if you leave and come back.

## If something goes wrong

- **Save is refused.** Read the error at the marked line, fix it, and save again. Your text is kept meanwhile.
- **A file is not read by the ledger.** Add an `include` line for it in your main file. See Beancount's [syntax guide](https://beancount.github.io/docs/beancount_language_syntax/).
