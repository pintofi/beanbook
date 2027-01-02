# Storage, synchronization, and backup

---

## 1. Why the ledger lives in app-private storage

Python and Fava require real POSIX paths (`open()`, `os.walk`, relative `include`
resolution). Android user-visible storage is exposed through SAF as `content://` URIs
with no filesystem path. There is no way to hand Fava a `content://` URI.

Therefore: **the app-private workspace is canonical**, and SAF locations are
import/export/mirror endpoints. This is a deliberate, documented trade-off, not a
limitation we hide.

```
<app-private files>/
├── projects/<project-id>/            ← canonical portable project tree
│     └── documents/<Account>/…       ← receipts, in Beancount's own documents layout
├── snapshots/<project-id>/           ← pre-write snapshots for rollback
├── journal/<project-id>/<txn-id>/    ← one folder per write: op, files, baseline, state
├── drafts/<project-id>/              ← unsaved editor buffers
├── entry-drafts/<project-id>         ← the entry being typed in the form
├── templates/<project-id>.templates  ← named entry templates and their reminders (prefill, not directives)
├── entry-files/<project-id>          ← which file each kind of entry is saved to
├── share-rules/<project-id>          ← rules that suggest an account for shared text
├── message-layouts/<project-id>      ← layouts that read bank messages
├── capture-inbox                     ← bank messages read and waiting to be added (parsed fields only)
├── roots/<project-id>                ← which file is the project's main file
├── held/                             ← writes held back for approval
├── document-trash/<project-id>/      ← deleted documents, kept 30 days
├── cache/<project-id>/               ← Mirror state and backup scratch (never backed up)
└── state/                            ← active project, settings, folder grants, widgets.json, trash/
```

The ledger's parse cache is not here but in Android's own cache folder (`ledger-snapshots`, `LedgerReader.kt`).
This list is read from `ProjectWorkspace.kt`; `ondemand/`, `catalogue/` and `plugin-keep/` hold installed plugins and
packages and are described with them. A deleted project goes to `state/trash/<id>-<time>` with its `.root`, `.templates`
and `.entryfiles` files beside it, and is removed only by Delete or Empty trash, never on a timer; deleted documents are
purged after 30 days.

Runtime caches, indexes, logs, credentials, and generated app state are **outside** the
portable project tree, so an exported project is clean.

### 1.1 What "raw file access" does and does not mean

Two different things get called raw access, and only one of them is possible:

| | Supported? | |
|---|:--:|---|
| **In-app raw editing** of every included file, highlighting, search, completion, validation, stale-write detection | ✅ **Yes, free, permanently** | Core to the plain-text promise |
| **Browsing the canonical files with a file manager or another app** | ❌ **No** | Not a product choice but an Android constraint |

The canonical store must be app-private because Fava and Beancount need real POSIX paths,
and app-private storage is not visible to file managers on modern Android
(`Android/data/<pkg>/` was closed to file managers in Android 11+). There is no
configuration in which the user browses the canonical files *and* Fava runs in-process
against them. Import, export, and mirror are the bridge; on a rooted device or over `adb`
the directory is reachable, but that is not a supported path.

A consequence worth stating plainly: because the raw editor is free, a user can already
copy ledger text out of the app by hand. Gating export would therefore be a weak lock that
mainly inconveniences honest users, which is why manual import, export, backup and
restore are all free. See [distribution.md](distribution.md) §4.4.

---

## 2. Portable project layout

```
<project>/
├── main.beancount
├── files/
│   ├── accounts.beancount, commodities.beancount, transactions.beancount
│   ├── documents.beancount    the document entries Beanbook adds
│   ├── documents/             receipts, invoices, statements
│   └── prices/                one file per commodity
├── scripts/        user scripts (expert)
└── plugins/        external plugins (expert)
```

New projects are generated in this shape, from the answers the first-run setup collected: the
main file holds the options and plugins and includes `files/accounts.beancount`, `files/commodities.beancount`,
`files/prices/*.beancount`, `files/transactions.beancount` and `files/documents.beancount`. It reads plugins in
the order listed (`plugin_processing_mode "raw"`), so it names `pad` and `balance` last. A new
project is built in a `.creating-<id>` staging folder inside `projects/`, read by Beancount, and
renamed into place, so a ledger the app generated that Beancount will not read is never kept. A
staging folder left by a killed process is removed at the next start. **Imported projects keep their own shape**;
these filenames are a convention for new users, never a requirement. The app discovers
structure from the root file's `include` graph.

**Which file an entry goes to.** Every entry is appended to one file. Unless the person chooses another on
the entry form (the arrow beside Save), the app writes where it always did: `files/transactions.beancount` when the
ledger reads it, `files/commodities.beancount` for a commodity when the ledger reads it, and the main file
when it does not. Fava's `default-file` line is not used for writing. The choices are the files the ledger
reads, named relative to the main file's folder, and nothing depends on what they are called. A new file is
named by the person, relative to the main file's folder (no `..`, no quotes or glob characters); it is
created, and an `include "<path>"` line is added to the main file, only after both are shown and approved.
A choice lasts for the open project until it is changed.

**The entry being typed.** A new entry's boxes are kept, as typed, in `<app files>/entry-drafts/<id>`, one
small file per project, a moment after typing stops, so that Android ending the app in the background does not
lose them. It holds amounts, so it stays in the app's private storage, outside the project folder (an export
and the mirror carry nothing of it) and is not part of a backup. It is deleted when the entry is saved, when
the person discards it, and when the project goes to the trash. The next time the entry form opens it is put
back, with "Picked up where you left off" and a Discard button. An entry being edited, its comments and the
photographed pages are not kept. A file this version cannot read is treated as no draft.

**Default file per kind.** More → Entry files sets the file for each kind of entry (transaction, balance,
pad, note, price, document, event, commodity, query, custom) and for accounts you open or close, per project. It is kept outside the project, in
`<app files>/entry-files/<id>`, one `KIND<TAB>path` line per kind, written durably, so an export and the
mirror carry nothing of it. It follows the project to the trash and back and is deleted with it, comes back
from a backup as the app data item "Where entries are saved", and is brought back automatically when a
backup is restored as a new project. A saved file the ledger does not read yet is included on the first save
to it, after the line is shown and approved, like a new file. Without a setting, the app's own choice applies.

**Rules for shared text.** A rule is a piece of text and an account: shared text that contains it (ignoring case) is
suggested that account. They are kept per project, since each ledger names its own accounts, outside the project in
`<app files>/share-rules/<id>`: one `on|off<TAB>text<TAB>account` line per rule and an `ALL<TAB>off` line while every
rule is off, written durably, so an export and the mirror carry nothing of it. At most 200 rules, with text of up to
100 characters; a line that is not a usable rule is skipped on reading. The file follows the project to the trash and
back and is deleted with it. A backup carries it as the app data item "Rules for shared text", and it is brought
back automatically when a backup is restored as a new project.

**Held code.** `plugins/code-held` inside a ledger's folder marks one that arrived by import or restore and has not
been allowed to run its code (threat model 3.6a). It is written in the staging folder, so it arrives with the files,
and is never in a backup, an export or the mirror. An older app ignores it.

**Bank message layouts.** A layout is the text of one kind of bank message with its changing parts marked, and how to
read its numbers and dates. They are kept per project, outside it, in `<app files>/message-layouts/<id>`: one line of
eight tab-separated fields per layout, written durably, at most 50. Like the rules, the file follows the project to the
trash and back and is deleted with it. A backup carries it as the app data item "Bank message layouts" (backup format 5,
so an older app says the backup was made by a newer version), and it is brought back automatically when a backup is
restored as a new project. The number style `BY_SHAPE` and the date styles `BY_SHAPE`, `DAY_FIRST`, `MONTH_FIRST`, `NO_YEAR_DAY_FIRST` and
`NO_YEAR_MONTH_FIRST`
read any written form; an older app skips a line with one of them and drops it at its next save.

**The capture inbox.** A bank message that a layout reads (see `docs/adding-from-elsewhere.md`) waits in
`<app files>/capture-inbox` until the person adds or dismisses it: one tab-separated line per message with an id, the
ledger, the time it arrived, the layout's name, direction, currency and bank account, and what was read (amount, payee,
date). The message, its sender and any other words from it are never written. At most 20 entries are kept, for 7 days;
the same amount, currency and date arriving twice within 15 minutes is kept once. It is written durably, covers every
ledger at once, and an entry for a ledger that is gone is dropped when the file is read. It is not in a backup, an
export or the mirror: a backup restored on another phone brings the layouts but not what was waiting.

Preserved on every write: user file layout, comments, whitespace outside the edited
region, include structure, and relative paths.

**The main file.** A new project's main file is `main.beancount`. A project imported from a file
with another name or place keeps that name and place, and says so in a record kept **outside the
project**, in `<app files>/roots/<id>`: one line, the main file's path relative to the project
folder, written durably before anything depends on it. The project folder holds the person's files
and nothing of the app's, so an export and the mirror carry no record. No record means
`main.beancount`, so projects made before records existed need no migration, and a record that says
something unusable (a path that leaves the project) is read as `main.beancount`. The record follows
the project to the trash (`<folder>.root` beside the trashed folder), back out of it under whatever id
it gets, and is deleted with it. `ProjectWorkspace.mainFile(id)` is the only way to get the file, and
a test fails if any other code spells its name. A documents folder written above a main file that sits
in a subfolder (`../documents`) is judged against the whole project, not the main file's folder.

---

## 3. Atomic write protocol

Every mutation, whether from guided entry or the raw editor:

1. **Lock** the project: one in-process mutex, and only the app process writes (the engine hands writes back to it); there is no lock file on disk (`ProjectWriter.kt`).
2. **Snapshot** the affected files into `snapshots/<project>/<txn-id>/`.
3. **Journal** an intent record (`txn-id`, files, hashes before, operation).
4. Write each file to `<name>.bbtmp`, `fsync`, `rename()` over the original (atomic on the
   same filesystem), `fsync` the directory.
5. **Re-parse** the whole project with Beancount.
6. On success: commit the journal record, drop the lock, *then* show success in the UI.
7. On an exception, or on new errors under the rollback policy: restore from the snapshot, mark the journal
   record rolled back, and surface the exact Beancount error with file, line, and column. The raw editor saves
   with the keep-and-report policy instead: it keeps the text, and says how many errors Beancount reports
   (`EditorController.kt`).

**A change that adds errors.** A change the person wrote directly (the entry form, editing or deleting an
entry, a directive from the Add form, opening an account or changing its details, refiling a document)
that would add errors the ledger did not have is undone as above,
and the app holds the exact change, the whole new text of the file and not a recipe, outside the project
and on disk. The person is asked, with the new errors listed: Don't save leaves the ledger as it was;
Save anyway makes the same change again with the errors kept, journalled as `with-errors:` and the
original operation so Undo can take it back. It is checked against the file as it was before the first
attempt, so a second tap or an outside change in between is refused as stale and nothing is written
twice. A question open when the app is stopped returns when the project is opened again. The mirror, a
write from another device, a line the app adds itself, a write that is several in one go (unlinking
a document, deleting several entries, attaching one) and Undo never ask: the person did
not write those, and a broken result there is a bug or a risk, not a choice.

**Recovery on start:** an uncommitted journal record means the process died mid-write.
If the rename completed and the re-parse succeeds, roll forward and commit; otherwise
roll back to the snapshot. Recovery is reported to the user, never silent.

**Stale-write detection:** the raw editor records the file's content hash at open. If the
hash changed before save (external mirror, another edit, a script), the save is refused
and the editor says it was not saved and keeps the typed text. No last-write-wins. A side-by-side diff is
designed, not built.

**Snapshot retention:** the last 50 writes per project are kept, pruned by count only (`WriteJournal.kt`,
`DEFAULT_UNDO_DEPTH`; nothing changes the 50), stored outside the project tree. The app offers Undo only for
the latest write, right after it; there is no screen for going back further yet.

---

## 4. SAF import

**Choose your main Beancount file.** The person selects one file (`ACTION_OPEN_DOCUMENT`). Its name and
extension do not matter; it has to be UTF-8 text with no NUL bytes. The app follows what the file links to
(`LedgerLinks`: `include` lines and globs, `document` directives and metadata, `option "documents"`
folders, Fava's `default-file` and `import-config`, files named in a `fava-extension` config string, and plugin or extension modules beside the ledger when
`insert_pythonpath` is `TRUE`), and **no other file is read, listed, copied or changed**. Before anything is
copied, a preview shows the tree the project will have, with the main file marked, and the links that could
not be followed (the file, the line and the text as written), and offers **Import** or **Cancel**. A
backup (`.bcaz`) is restored through its own row; a `.zip` of a ledger and a whole folder are no longer
imported.

**Reaching the linked files.** A grant for one file reaches only that file. If the file links to others,
the person is asked to allow the folder that holds it (`ACTION_OPEN_DOCUMENT_TREE`, opened where the file
is), and a link that goes up (`../x`) asks for the folder that many levels up. The grant is used for this
import only; no persistable permission is taken. A file is found by name in its own folder, and a
folder's entries are read only where a link points into it (a glob, a documents folder) and are not kept.
If the person declines, or the provider cannot say where the file is, the file can come in alone with every
link reported as out of reach. Android 11 and later refuse the root of internal storage and the `Download`
folder itself, so a ledger directly in `Download` comes in alone unless it is moved into a subfolder; some
cloud providers offer no folder access at all.

**Layout.** Every file keeps its name and its folder below the project's base, which is the highest folder
any linked file is in. The main file keeps its own name and place and the project records it (§2); nothing
is renamed, wrapped, flattened or stripped.

Validation applied to **every** entry before anything is written:

| Threat | Check |
|---|---|
| Path traversal | Reject any normalized path escaping the project root |
| Absolute paths | Reject |
| Symlinks | Reject (archives) / not followed (trees) |
| Zip bombs | Size and entry-count caps (100,000 entries, an 8 MiB manifest, a sealed payload of 256 MiB or, streamed, 8 GiB, 1 MiB per app-data file); there is no compression-ratio check |
| Case collisions | Detect `Foo.beancount` vs `foo.beancount` and refuse with a clear report |
| Duplicate names | Refuse |
| Unsafe overwrite | Import always targets a fresh project id; never overwrites in place |
| Include escape | `include` targets resolving outside the project root are reported, not silently rewritten |

After copying, the project is parsed. Errors are shown with file/line/column; the import
still completes so the user can fix them in the app (a ledger with errors is a normal
state in Beancount).

Manual import is free and unlimited, for any number of projects. Onboarding
must never start with a paywall, and a per-count import limit would be both unenforceable
in spirit (the raw editor already accepts pasted text) and impossible to define cleanly.

---

## 5. SAF export

Two forms, both free in every edition:

- **Plain folder export** to a user-chosen SAF tree: ordinary files, readable by desktop
  Beancount. Interoperability first.
- **Archive export**: see §7.

Export writes each file directly to its final name (replacing one that is there) and stops at the first
failure (`SafBridge.kt`, `ImportExport.kt`). A staging name with a rename per file is designed, not built.

---

## 6. Auto-mirror

Optional. The private workspace stays canonical; after every successful commit, changed
files are mirrored to the user's SAF folder.

Conflict semantics: the rule is **never silently pick a winner**:

| Internal changed | External changed | Behaviour |
|:--:|:--:|---|
| ✅ | ❌ | Mirror out |
| ❌ | ✅ | Pull in without asking, through the write protocol; a file that would add ledger errors is rolled back and reported. A change to `include`, `plugin`, `option`, `document` or Fava settings lines, or a `.py`, `.pyc` or `.so` file, waits for a choice (threat-model.md §3.6a) |
| ✅ | ✅ | **Conflict**: both versions preserved (`<file>.conflict-<timestamp>`), a conflict card appears, user chooses per file. The card shows no diff. Nothing is overwritten until they choose. |

A file deleted in the folder is never deleted on this device without a decision. A file deleted here, on purpose in Files or by a script, is deleted from the folder at the next pass unless the folder's copy changed since the last one, and Files keeps a copy in the trash for 30 days. Each choice is
checked against the files as they are when it is made (if they changed again since the card was
shown, nothing is done):

| State | Keep the folder's | Keep this device's |
|---|---|---|
| Deleted in the folder, unchanged here, or changed here | The file is deleted here **through the write protocol**: snapshotted, re-parsed, and Undo puts it back. The main ledger file is never deleted, and deleting a file the ledger includes is rolled back because the re-parse finds the broken `include`. | The file is copied back out to the folder. |
| Deleted here, changed in the folder | The folder's file is brought in. | The folder's copy is deleted. The `<file>.conflict-<timestamp>` copy made when the conflict was found stays here. |

**What is mirrored.** Exactly the project's own files, in the same folders: the mirror folder is the
project's base folder, the folder a ledger was imported from when it was imported (§4). The folder side is
**looked up by path**, not walked: a file the project has is found by its place, a folder's entries are read
only for the folders that hold a project file, and every other file in the folder (a repository, other
ledgers, scans, the `.git` folder) is never listed, hashed, offered or deleted, whatever it is. The paths asked about are
the project's files and the ones recorded as synced, so a file deleted here is still found there and its
deletion is carried to the folder, never undone. A new file reaches the project only when a ledger file in the folder now
links to it (a new `include`, a new `document` line): the mirror walks the links of the main file as it is
in the folder (`LedgerLinks`, §4) and brings in the files it names as ordinary pull-ins, through the write
protocol like any other. The walk reads every ledger file over the provider, so it runs only on the first
pass and when a file known there differs from what was last synced, never on a pass where nothing changed. A link that goes above the
folder is not followed. A file the ledger no longer links to stays in the project and is still mirrored;
nothing is deleted because a link went away. Conflict copies, the app's own state and the project's `plugins/` folder are never mirrored, in either direction.

A sync record for a file that is gone from both sides is dropped, so a file of the same content that
arrives later is treated as new and is not removed as if it had been deleted.

External change detection uses `DocumentFile` last-modified plus content hash: modified
time alone is unreliable across providers. Mirroring is skipped while a write transaction
is open. Mirror state (per-file hash of the last known-synced version) lives in the cache
directory, never in the project tree.

The folder, the switch, the last-pass time and the recent activity follow the project to the trash and back and
are deleted with it. The sync record does not: a restored project compares both sides afresh. A pull is refused
if the file here changed after the pass compared it, and a pass stops when the project's folder is gone.
When the app starts, mirror settings left under
an id with no project are moved to the trashed ledger they belong to, or dropped if there is none or the
move fails (a full disk): left in place, a new ledger with that id would write over the old one's folder.

---

## 7. Backup archives

Explicit backups, not Android Auto Backup. Auto Backup's 25 MB quota and opaque
scheduling are unsuitable for ledgers with documents; the app turns **Auto Backup off
entirely** (`android:allowBackup="false"`, no extraction rules).

Archive format (`.bcaz`, a zip with a strict manifest):

```
manifest.json      schema_version, app_version, engine_versions (python/beancount/fava),
                   created_at, project_id, file list with sizes + SHA-256, encryption info
project/…          the portable project tree
```

Excluded by default: caches, indexes, logs, runtime binaries, mirror state, credentials.

**The main file.** A project whose main file is not `main.beancount` (see §2) is written with a
`root_file` in the manifest, the main file's path inside `project/`, and as `schema_version` 2. An
ordinary project is still written as 1, with no `root_file`, so its archive is unchanged and an older
app restores it. An older app reads a 2 as "written by a newer version" and refuses it, rather than
restoring a project whose main file it cannot find. A manifest whose `root_file` leaves the project, or
names a file the archive does not hold, is refused. Restoring sets the project's recorded main file to
the backup's (and forgets one the backup does not have), whether it restores over a project or as a
new one.

**Update settings are not part of a backup.** How often plugins and packages are checked, whether either installs by
itself, and which versions failed to install that way are kept on the phone only (`state/plugin-updates`,
`state/plugin-updates-notified`, `state/plugin-updates-failed`), so a restore never turns installing on.

**Reminder timing is not part of a backup.** The hours reminders may come between and the day of the last notice are kept
on the phone only (`state/reminders-window`, `state/reminders-notified`), so a restore on another phone starts with the
default hours. A reminder itself is a line in the template's file and does travel; an older app that restores a backup
made by a newer one drops the line.

**App data.** A backup can also carry some of Beanbook's own data that is not part of the ledger. The
person ticks each item on the Backup screen. Without "Also include app data", nothing of it is added, and
the plugins in the project travel with it as before. With it, the items are grouped: entry templates, each with its reminder (one by
one, ticked), where entries are saved (ticked), the plugins in the project (one by one, ticked; an unticked plugin is left out with its line in
the plugin list), the catalogue plugins installed (name and version only, ticked), saved scripts (one by one,
off), the theme, Home layout and valuation basis (each on its own, off), the project's colour (ticked) and
the remote server's address and user name (off). A script whose file name the format cannot hold is shown
with the reason and cannot be ticked. The password, the Share on Wi-Fi sign-in, the scheduled-backup
passphrase, folder grants, widgets, Mirror state, drafts, held writes, the undo journal, trash and
diagnostics and the record of which version's changes were shown are never included. Scheduled backups do not include app data.

A backup with app data is `schema_version` 3 (4 when it carries share rules), with an `app_data` list in the manifest (group, path, size,
checksum) and the files under `appdata/`. In a sealed archive the project's files move under `project/` as
well, so a project file can never collide with an app-data file. Each group may only use fixed paths, a
manifest naming anything else is refused, every file is checked like a project file, and an unlisted
`appdata/` file is refused. An older app reads a newer number as "written by a newer version" and refuses it, so a backup with share rules is not half-restored by an app that does not know them. A
backup without app data is still written as before.

Restoring stages the app data apart from the project and shows each item: new, already here, one that
replaces a setting here, or only a reminder (catalogue plugins, with an Install again button in the Expert
edition). Only what is ticked is applied, and new items start ticked except scripts and the server address.
A template or script with the name of one already here is kept, replaced, or kept alongside, as chosen; a template kept alongside has no reminder, so the same bill is not reminded twice;
a preference, the colour and the server address are replaced when ticked. Each kind is written on its own,
so one that cannot be written is named and the others still come back. Restored scripts are only saved;
nothing runs. A restored server address is read by the same rules as the Remote screen, and the saved
password is removed unless the server and user are the same. Restoring a backup as a new project from the
start screen brings back its templates, where entries are saved, and colour only. A checksum shows a backup is intact, not who made
it, so nothing from a backup is run, and code and the server address are never ticked for you.

**Encryption:** optional, off by default. Plain archives are interoperable and
recoverable without this app, which is the right default for a plain-text-accounting product.
When enabled: AES-256-GCM with a key derived by Argon2id from the user's passphrase. The
inner zip is sealed in independent 64 KiB chunks (`AES-256-GCM-CHUNKED`), so a project of any
size is written and checked with a small, fixed amount of memory. Each chunk's nonce is four
random bytes plus the chunk number, and one byte of associated data marks the last chunk, so a
payload that is cut, reordered or repeated fails its tag. Archives made before this, sealed in
one piece (`AES-256-GCM`), still open, but only up to 256 MiB. Salt and parameters are
recorded in the manifest; the manifest itself stays readable so a
user can identify an archive without the passphrase. The UI warns unmistakably that a
forgotten passphrase means permanently lost data; we cannot recover it.

**Restore is staged, never in-place:**

1. Verify manifest, schema version, and every checksum before touching live data.
2. Extract into a staging project.
3. Parse with Beancount; show a summary and a diff against the current project.
4. Only on explicit confirmation, atomically activate the staged project and retain the
   previous one as a rollback point.

**Never overwrite the only good copy**: activation is a rename, and the prior project is
kept as `<id>.previous-<time>`. The Backup screen lists these under "Kept from earlier restores" and has no
action to prune them; a way to remove them is designed, not built.

**Scheduled backups** use `WorkManager` with constraints; exact timing is not
guaranteed by Android and the UI says so. Each run backs up every ledger.
A scheduled backup carries the ledger's templates, entry files, share rules, layouts, colour and catalogue plugin list,
never scripts or server addresses. A ledger whose files and settings match its last backup in the folder is skipped.

**Retention** is a count per ledger, or everything (the default). `state/scheduled-backups/<ledger>` lists what this
install wrote, in order; only those files are ever removed. A file is listed before any byte goes in, read back and
verified, and only then are older ones removed, each only if its manifest still names this ledger and the recorded
moment. A lost record means nothing old is deleted, and deleting a ledger drops its record.
A ledger that fails is named in the last-run line, and the run is never summarised as success.

Scheduled backups can be encrypted (off by default). The passphrase is kept in app-private
state, wrapped by an Android Keystore key, because a backup made with the screen off cannot ask
for it. That protects the archives in the chosen folder, which may be synced elsewhere; it does
not protect against someone who can use the unlocked phone. If encryption is on and the
passphrase can no longer be read (the Keystore key is lost), the run writes nothing and records
why, rather than writing a plain archive.

---

## 8. Documents

Stored under `documents/` inside the project so they travel with it. Filenames are
deterministic and collision-resistant:
`documents/<Account path>/<date>[.<label>].<first 12 of sha256>[-n].<ext>`; a document attached to an entry
goes to `documents/attached/` (`DocumentName.kt`).

The app distinguishes, in wording and in confirmation dialogs, **unlinking** a document
(removing the directive/metadata) from **deleting** the underlying file. Imported PDFs
and images are treated as untrusted input: rendered in a sandboxed viewer, never passed
to a component with elevated privileges, and never auto-parsed without consent.
