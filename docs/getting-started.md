# Getting started with Beanbook

This covers setting up a ledger, moving an existing ledger in, getting copies back out, and
what to do when something goes wrong. It assumes you already know Beancount syntax.

Get Beanbook from [F-Droid](https://f-droid.org/en/packages/io.github.pintofi.beanbook.expert/) or
the [GitHub releases page](https://github.com/pintofi/beanbook/releases/latest).
[Installing, checking a download and updating](install-and-updates.md) covers which file to take and how to
check it.

## Your first ledger

The first time you open the app, it asks three short things: the currency and the day your books
begin, which accounts you want, and a few preferences (opening balances, appearance, a folder to
keep a copy in). **Create with defaults** skips the questions. After the app writes the ledger it
has Beancount read it, so what you start with is known to be valid.

Later, open **Ledgers** to create another ledger, select your Beancount file to import one, or restore a backup.

A new ledger is a main file plus files for accounts, commodities, transactions, documents and prices.
Nothing about that layout is required, and an imported ledger keeps whatever structure it
already had.

**More, then Accounts** opens and closes accounts. In the entry form, an account the ledger has
not opened has an *Open* button beside the message about it.

## Adding an entry from outside the app

A launcher shortcut, a Quick Settings tile and Android's Share sheet each open a new entry form. See [Adding an entry from elsewhere](adding-from-elsewhere.md). Templates and their reminders are in [Templates and reminders](templates-and-reminders.md).

## Importing an existing ledger

1. Tap **Choose your main Beancount file** and pick your ledger's main file. Its name does not matter
   (`main.beancount`, `household.bean`, or just `household`); it only has to be text.
2. If that file links to others, Android asks you to allow the folder that holds it, for this import only. If you
   would rather not, the file comes in on its own and the links it could not follow are listed.
3. Beanbook follows what the file links to (its `include` lines, `document` links and `option "documents"` folder,
   and the like) and shows you, in a sheet, the files it would bring, as they are, with their names and folders.
4. Tap **Import**, or **Cancel**. Nothing is copied until you tap Import, and nothing else in your folder is read,
   listed or changed. Your main file keeps its own name and place.

Good to know:

- **The `Download` folder.** A ledger directly in it can only come in on its own, because Android does not let an
  app be given that folder. Move it into a subfolder first.
- **Checks before anything is written.** The import refuses path traversal, absolute paths, symlinks, case
  collisions, duplicate names and a ledger over the size limit.
- **It never overwrites.** An import always creates a new ledger.
- **Errors do not stop it.** An import finishes even when Beancount reports errors, so you can fix them in the raw
  editor with the file, line and column in front of you. A ledger that will not parse is reported, not quietly
  reinterpreted.

## Where your files live

Ledgers live in app-private storage, and that copy is the canonical one. The reason is
mechanical rather than philosophical: Python and Fava need real POSIX paths, and Android's
folder picker gives out content URIs that they cannot use.

Modern Android file managers cannot browse app-private storage, so the app gives you explicit
ways to reach your data:

- **The raw editor.** Every included file is directly editable inside the app, with
  highlighting, search, and validation. This is free, permanently.
- **Export a copy** to any folder you choose through Android's folder picker.
- **Backup archives**, with optional passphrase encryption.
- **Auto-mirror** to a folder, which keeps a copy in step as you work.

Caches, logs, credentials, and generated state are stored outside the
portable ledger tree. An exported copy contains your ledger and its documents, and nothing
belonging to the app.

## Getting data out

- **Export a copy** writes the ledger into a folder you pick. Includes and document links stay valid, so the
  exported tree opens in desktop Beancount unchanged.
- **Backup archives** are a single file with a manifest and per-file checksums. Encryption is optional; when you
  turn it on, the archive uses AES-256-GCM with a key derived from your passphrase using Argon2id. Nobody can
  recover the contents if you lose the passphrase.
- **Auto-mirror** keeps a chosen folder in step after each successful write. It never picks a winner silently. If a
  file changed both in the app and in the folder, both are kept, you get a conflict card, and you decide per file
  with a diff in front of you.
- **Scheduled backups** run through Android's `WorkManager`. Android does not guarantee exact timing for background
  work, and the app says so. Retention is configurable by count and age, and a partial failure is reported per file
  instead of being rounded up to success.

Import, export, backup and restore are free in both editions, like everything else.

## Restoring

Restore is staged, never in place:

1. Beanbook verifies the manifest and every checksum.
2. It extracts into a staging ledger and parses it.
3. It shows you a summary and a diff against what you have now.
4. Only when you confirm does it activate the restored copy. The previous ledger is kept as a rollback point until
   you remove it.

A backup chosen from **Ledgers** or the first screen comes back as a new ledger and never overwrites an existing
one. [Backup and restore](backup-and-restore.md) has the steps in the app.

## Remote mode

Remote mode points the app at a Fava server you host. It is a client, not a sync engine: you get reports and
quick-add while the server is reachable, and that is the whole of it. There is no offline copy, no editing of
existing remote entries, and no two-way sync.

You enter the address yourself, and it decides how safe the connection is:

- **`https://`:** certificate errors end the connection, in every build, with no override.
- **`http://`:** the connection is unencrypted, and anything on the network path can read or change it, including
  your password. The app warns you on screen before you connect.

Cleartext is used only when you type it, and never as a fallback after HTTPS fails.

## When something goes wrong

**A ledger will not load.** The error names the file, line, and column. Open it in the raw
editor and fix it there.

**A save was refused.** The file changed since the editor opened it. The app refuses
last-write-wins and shows you a conflict view instead of discarding one of the versions.

**A plugin breaks startup.** Turn on **safe mode**, which disables all third-party code and
opens the ledger read-only. It is under **More, Plugins** and stays reachable even if the engine
failed to start.

**An Expert package will not install.** Not every dependency has a build that runs on Android.
The resolver tells you what it found, and what it could not, before anything is downloaded. See
[on-demand-packages.md](on-demand-packages.md).

## Large ledgers

The app was designed and measured around ledgers of roughly 25,000 transactions in about
10 MB. Bigger ones work: a ledger of just over 100,000 entries loads correctly.

What it costs is time on the first load after a change, which is tens of seconds at that size.
After that, opening the app is quick, because the figures the native screens need are cached
and checked against the contents of your files. Fava reports and BQL queries still do a full
load each time, so they stay slow on a large ledger.

## Further reading

- [known-limitations.md](known-limitations.md): what the app does not do
- [editions.md](editions.md): Play against Expert, and supporting the project
- [privacy.md](privacy.md): what stays on the device
- [storage-and-backup.md](dev/storage-and-backup.md): the storage model in technical detail
