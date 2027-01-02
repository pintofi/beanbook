# Mirror

Mirror keeps a copy of your ledger in a folder you choose, in step with the phone. Use it to reach your files from a computer or a sync app.

## Use it

1. Open **More, Mirror** and choose a folder.
2. Turn on **Mirror after every change** to update the folder after each save, or tap **Mirror now** when you want.
3. The page shows whether anything needs you, and any conflicts.

## If both copies changed

A file changed only in the folder is brought into the app by itself at the next pass, unless it is code or changes lines that point at files or code (`include`, `plugin`, `option`, `document`, Fava settings): then you are asked first. Beanbook never picks a winner silently between two changes: if a file changed both in the app and in the folder, both are kept and a conflict is shown. You decide per file, and the page says when the version in your folder is code or changes lines that point at files or code. The page names the file and what happened to it, but does not show the differences. When the folder still has a copy that differs, it is saved beside yours with a name containing `.conflict-`, so you can open it in Files before you choose. The version on the phone stays as it is until you choose.

## Good to know

- The mirror is a plain copy of your ledger and its documents. Plugins are not mirrored: the ledger's `plugins` folder is never copied out, brought in or deleted by it.
- It is not a backup: it follows your changes, including deletions. See [Backup and restore](backup-and-restore.md).

## If something goes wrong

- **The folder cannot be written.** Choose the folder again, and check the sync app or storage has room.
