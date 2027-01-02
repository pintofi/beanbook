# Backup and restore

A backup is one `.bcaz` file holding a ledger, ready to restore on this phone or another.

## Make a backup

1. Open **More, Backup**. The card at the top shows whether scheduled backups are on and how the last one went.
2. Choose what goes in. Passwords are never included. Tick **Also include app data** to add your templates, share rules and similar settings.
3. Tick **Encrypt with a passphrase** to protect the file. If you forget the passphrase nobody can open the backup, so write it down.
4. Save the file where you want it.

Without a passphrase the file is an ordinary zip that anyone with it can open.

## Back up automatically

Choose a folder, then turn on **Back up automatically**. Each run writes one file for every ledger that changed, with its templates, entry files, share rules, layouts and colour, and reads it back to check it. If backups fail for three days, a notification says so.

**Backups to keep** limits how many of each ledger stay in the folder: any number from 1 to 100, or All, where it starts. Only files this phone wrote on schedule are removed, oldest first. Backups you made yourself, other phones' files and files from before you updated are left alone. Tick **Encrypt scheduled backups** to give them a passphrase; it is stored on this phone, so it protects the folder, not an unlocked phone. Android decides the exact time, so a backup may come a little late.

## Check a backup

**More, Backup, Check a backup** opens a file and tells you whether it can be restored, and whether your passphrase opens it. Nothing is changed.

## Restore

1. Open **More, Backup, Restore a backup (.bcaz)**, or choose a backup when you set up the app.
2. Beanbook checks the file, rebuilds the ledger in a separate place and shows you a summary.
3. Confirm to bring it in. It comes back as a new ledger and never replaces an existing one; your current ledger is kept so you can go back.

A restored or imported ledger opens with its code off. If it names plugins, extensions or import settings of its
own, Beanbook lists them with **Allow code**. Allow it only if you trust who made the ledger, even if that was you.

## Good to know

- A backup that includes app data opens only in this version of Beanbook or a later one.
- Export a copy (**More, Ledgers**) writes a folder of plain files instead, for desktop Beancount.
- Backups are free in both editions.

## If something goes wrong

- **Wrong passphrase.** The backup cannot be opened without the right one. Try again; there is no reset.
- **The file is damaged.** Beanbook checks it before restoring and refuses it. Nothing is changed.
