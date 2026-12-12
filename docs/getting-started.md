# Getting started with Beanbook

This covers setting up a project, moving an existing ledger in, getting copies back out, and
what to do when something goes wrong. It assumes you already know Beancount syntax.

Get Beanbook from [F-Droid](https://f-droid.org/en/packages/io.github.pintofi.beanbook.expert/) or
the [GitHub releases page](https://github.com/pintofi/beanbook/releases/latest).
[Installing, checking a download and updating](install-and-updates.md) covers which file to take and how to
check it.

## Your first project

The first time you open the app, it asks three short things: the currency and the day your books
begin, which accounts you want, and a few preferences (opening balances, appearance, a folder to
keep a copy in). **Create with defaults** skips the questions. After the app writes the ledger it
has Beancount read it, so what you start with is known to be valid.

Later, open **Projects** to create another ledger, select your Beancount file to import one, or restore a backup.

A new project is a main file plus files for commodities, accounts, transactions and prices.
Nothing about that layout is required, and an imported project keeps whatever structure it
already had.

**More, then Accounts** opens and closes accounts. In the entry form, an account the ledger has
not opened has an *Open* button beside the message about it.

## Adding an entry from outside the app

Three things open a new entry form without going through the app first:

- **The launcher shortcut.** Long-press the Beanbook icon and choose **Add a new entry**.
- **The Quick Settings tile.** Add **New entry** from the Quick Settings edit panel, then tap it from the
  notification shade.
- **Sharing.** Choose Beanbook in another app's Share sheet.

With more than one project, each of these asks which project the entry goes into before the form opens. The
open project is the first choice, and Cancel drops the share. Nothing is written until you press Save in the form.

**Shared text.** A bank message or a note becomes the description of the entry (one line, at most 300
characters). Beanbook also fills in the date if the text holds exactly one date written as `2026-12-10`, and the
amount if it holds exactly one amount with a currency it can tell: a currency code such as `EUR` or `INR`, or the
`€` or `£` sign. A bare `$` is not read, because it could be several currencies. Text that is empty, longer than
10,000 characters or holds control characters is refused with a sentence.

**Rules for shared text.** A rule is some words and an account: shared text that contains the words (any case) gets that
account on the first posting, and the form says which rule did it. Write rules in More → Entry files, or press Make a
rule in the form of a shared message. They are kept per project, can be switched off one by one or all at once, and an
account the ledger does not have is never filled in. A rule only fills a gap: you still see the entry and save it yourself.

**Reminders on templates.** The Templates list in More → Entry files (and the one in the form) has a bell on each template to set a reminder, and rename and delete buttons: every month, 3 months,
6 months or year, or a number of days, weeks, months or years of your own, from a first day you pick. When a day comes, the
entry shows under **Due** at the top of Home. **Enter** opens the form on that day, filled in from the template, and you
save it yourself; **Mark done** clears it without adding an entry, for one you made elsewhere or want to skip. Days you
missed queue up oldest first. A reminder is kept with its template, in backups too.

On the day, Beanbook also posts one notice ("Rent is due"); tapping it opens the form for that entry, or the Due list when
several are waiting. On the lock screen it says only that an entry is due, and it never shows an amount. Notices come between
8:00 and 22:00 by default; **Change hours** in the reminder dialog sets the hours for this phone. If notifications are off, the
dialog says so and Home still lists what is due.

**Shared photos and PDFs.** A JPEG, PNG or PDF (up to ten at a time, each at most 25 MiB) opens the form with the
files attached as they are, the same as **Attach file** in the form. They are filed with the entry when you save.
A photo can be tidied with **Tidy as a scan** beside its name: it becomes a scanner page, cropped to the page found in it, with the style that suits it, and opens in the page editor to check. A PDF is never turned into a picture, because it would lose its text. Other file types are not
offered. A file share is refused while documents are being worked on and while the app is connected to a
server, because the server save carries no documents. Any share is refused while you have an entry open, so it
cannot replace what you are typing.

## Importing an existing ledger

Tap **Choose your main Beancount file** and pick your ledger's main file. Its name does not matter
(`main.beancount`, `household.bean`, or just `household`); it only has to be text. The app follows what that file
links to (its `include` lines, `document` links and `option "documents"` folder, and the like) and
brings exactly those files, with their names and folders as they are. It shows you the list of files
first, with **Import** and **Cancel**; nothing is copied until you tap Import, and nothing else in your
folder is read, listed or changed. Your main file keeps its own name and place.

Android gives the app access to the one file you picked. If that file links to others, it asks you to
allow the folder that holds it, for this import only. If you would rather not, the file can come in on
its own, and the links it could not follow are listed. A ledger directly in the `Download` folder can
only come in on its own, because Android does not let an app be given that folder; move it into a
subfolder first.

Before writing anything, the import refuses path traversal, absolute paths, symlinks, case
collisions, and duplicate names, and a project over the size limit. It always creates a new project
rather than overwriting one you already have.

An import finishes even when Beancount reports errors, so you can fix them in the raw editor
with the file, line, and column in front of you. A ledger that will not parse is reported, not
quietly reinterpreted.

## Where your files live

Projects live in app-private storage, and that copy is the canonical one. The reason is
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
portable project tree. An exported copy contains your ledger and its documents, and nothing
belonging to the app.

## Getting data out

**Export a copy** writes the project into a folder you pick. Includes and document links stay
valid, so the exported tree opens in desktop Beancount unchanged.

**Backup archives** are a single file with a manifest and per-file checksums. Encryption is
optional; when you turn it on, the archive uses AES-256-GCM with a key derived from your
passphrase using Argon2id. Nobody can recover the contents if you lose the passphrase.

**Auto-mirror** keeps a chosen folder in step after each successful write. It never
picks a winner silently. If a file changed both in the app and in the folder, both are kept,
you get a conflict card, and you decide per file with a diff in front of you.

**Scheduled backups** run through Android's `WorkManager`. Android does not guarantee
exact timing for background work, and the app says so rather than pretending otherwise. Retention is
configurable by count and age, and a partial failure is reported per file instead of being
rounded up to success.

Import, export, backup, and restore are free in both editions, like everything else.

## Restoring

Restore is staged, never in place. The app verifies the manifest and every checksum first,
extracts into a staging project, parses it, and shows you a summary and a diff against what you
have now. Only when you confirm does it activate the restored copy, and the previous project is
kept as a rollback point until you remove it. A backup chosen from **Projects** or the first screen
comes back as a new project and never overwrites an existing one.

## Remote mode

Remote mode points the app at a Fava server you host. It is a client, not a sync engine: you
get reports and quick-add while the server is reachable, and that is the whole of it. There is
no offline copy, no editing of existing remote entries, and no two-way sync.

Enter the address yourself. If it starts with `https://`, certificate errors end the
connection, in every build, with no override. If it starts with `http://`, the connection is
unencrypted and anything on the network path can read or change it, including your password;
the app warns you on screen before you connect. Cleartext is used only when you type it, and
never as a fallback after HTTPS fails.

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
- [storage-and-backup.md](storage-and-backup.md): the storage model in technical detail
