# Files and the editor

**More, Files** lists your ledger's files and opens any of them as text. Use it when a change is easier to make by hand, or when you want to read exactly what Beanbook wrote.

## Use it

1. Open **More, Files** and tap a file.
2. Edit the text. Beanbook highlights Beancount syntax. Tap the magnifier to find text: matches are marked, the bar shows how many there are, and the arrows or Enter step through them. **Match case**, **Whole word** and **Regex** narrow it, and the Replace row replaces the current match or all of them (Undo brings back the text from before Replace all). The list icon jumps to a line. As you type, a row of suggestions above the keyboard offers accounts, payees, tags, links, currencies and directives from your ledger; tap one to insert it. Lines Beancount cannot read get a red wavy underline; put the cursor on one to read why.
3. Tap **Save**. If your edit adds lines Beancount cannot read, Beanbook asks first. The file is written either way, and the errors are listed so you can fix them.
4. Tap **New file…** to add a file. Include it from your main file for the ledger to read it.

## Good to know

- Every included file is editable, in both editions.
- Save is refused if the file changed on disk since you opened it, and your text stays so you can copy it first.
- Unsaved edits are kept if you leave and come back.

## If something goes wrong

- **Save is refused.** The file changed on disk since you opened it. Copy what you need, reopen it and edit again. Your text is kept meanwhile.
- **A file is not read by the ledger.** Add an `include` line for it in your main file. See Beancount's [syntax guide](https://beancount.github.io/docs/beancount_language_syntax/).
