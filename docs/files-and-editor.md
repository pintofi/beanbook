# Files and the editor

**More, Files** shows everything in your ledger's folder, like a file explorer, and opens text files for editing. Use it when a change is easier to make by hand, when you want to read exactly what Beanbook wrote, or to see what a script created.

## Use it

1. Open **More, Files**. Folders come first, then files. Tap a folder to open it; the path at the top shows where you are, and tapping a step in it goes back. The Back button goes out of a file, then up one folder, then out of the page.
2. Each file shows its size, when it changed, and labels: **Main file**, **Read by the ledger** (it is the main file or one that it includes), and, when Mirror is on, **Mirrored** (the file is what the folder held at the last pass), **Changed since last mirrored**, or **Kept on this phone only** (conflict copies and temporary files). Temporary files and conflict copies are listed too, so you can see what is there.
3. Tap a text file to edit it. A file that is not text, is not UTF-8, or is over 1 MB opens as its details only, so saving can never damage it.
4. Edit the text. In a ledger file Beanbook highlights Beancount syntax. Tap the magnifier to find text: matches are marked, the bar shows how many there are, and the arrows or Enter step through them. **Match case**, **Whole word** and **Regex** narrow it, and the Replace row replaces the current match or all of them (Undo brings back the text from before Replace all). The list icon jumps to a line. As you type in a ledger file, a row of suggestions above the keyboard offers accounts, payees, tags, links, currencies and directives from your ledger; tap one to insert it. Lines Beancount cannot read get a red wavy underline; put the cursor on one to read why.
5. Tap **Save**. In a ledger file, if your edit adds lines Beancount cannot read, Beanbook asks first. The file is written either way, and the errors are listed so you can fix them. Any other file, such as a `.pbtxt` or a CSV, is saved as it is, with no Beancount checks, and Undo can take the save back.

## Good to know

- Every file in the folder that is text can be edited, in both editions. The app's own working files are not shown.
- Save is refused if the file changed on disk since you opened it, and your text stays so you can copy it first.
- Unsaved edits are kept if you leave and come back.
- **New file** and **New folder**, under the add button at the bottom, make an empty file or folder in the folder you are looking at. A new file opens at once. Include it from your main file for the ledger to read it.
- The three dots on a row open **Delete**. A deleted file goes to the **Trash**, which keeps it for 30 days; **Restore** puts it back where it was, and Undo works right after. The main file and files the ledger reads cannot be deleted from here: remove their `include` line first. A folder can be deleted only when it is empty.
- Each time a ledger opens, Beanbook removes what it or Beancount left in the ledger's folder: half-written files older than an hour, Beancount's load cache, Python's `__pycache__` folders, and conflict copies identical to the file beside them. Nothing else is touched, and the diagnostics log says what was removed.
- **Share** hands a copy of one file to the app you pick. Only that copy is shared, from the app's cache, and it is replaced on the next share.
- A PDF or a picture (JPEG, PNG, WebP) opens in the document viewer, with Share, instead of the details page.
- **Run as script** shows for a `.py` file. After you confirm, it runs once against the ledger and the output appears on the Scripts page.
- **Rename or move** on a folder takes everything in it along, as one Undo. A folder that holds the main file, a file the ledger reads or the file you are editing stays put, as does one over 50 files or 20 MB.
- The sort button orders the list by name, date changed or size, reversed if you like, with folders first or mixed in. It is remembered on this device.
- The magnifier in the toolbar searches every text file in the ledger folder, ignoring case. It lists the matching lines, up to 500 in at most 2,000 files, and a tap opens the file at that line. Pictures, PDFs, other files over 1 MB and conflict copies are skipped; the main file and the files it includes have no size limit.
- **Include in the main file** shows for a `.beancount` file the ledger does not read. It adds an `include` line to the end of the main file. If the file would add errors, the line is not kept; Undo takes it out.
- **Rename** and **Move or copy** are in the same menu for files. A move is a copy followed by a delete, and one Undo puts both back. The main file and files the ledger reads cannot be moved or renamed here, and neither can a file open in the editor. Folders cannot be renamed yet.
- With Mirror on, a deleted file is deleted from your mirror folder too at the next pass.

## If something goes wrong

- **Save is refused.** The file changed on disk since you opened it. Copy what you need, reopen it and edit again. Your text is kept meanwhile.
- **A file is not read by the ledger.** Add an `include` line for it in your main file. See Beancount's [syntax guide](https://beancount.github.io/docs/beancount_language_syntax/).
