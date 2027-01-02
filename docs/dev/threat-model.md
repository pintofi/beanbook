# Threat model

Scope: the Android application, its embedded Python engine, its storage, and its
network interactions. Revised as the app changes.

---

## 1. Assets

| Asset | Why it matters |
|---|---|
| A1 Ledger files | The user's complete financial history. Loss or corruption is the worst outcome in this product. |
| A2 Documents | Receipts, invoices, statements; they often contain names, addresses, card fragments |
| A3 Remote credentials | Access to a self-hosted Fava, potentially the whole ledger |
| A5 Backup archives | A1+A2 in one portable, exfiltratable file; with app data ticked, also saved scripts and a server address (never a password) |
| A6 App integrity | A tampered APK could exfiltrate everything above |

---

## 2. Adversaries

| # | Adversary | Capability |
|---|---|---|
| T1 | Malicious ledger file | Arbitrary text the parser must survive; crafted `include` paths, huge inputs |
| T2 | Malicious plugin / script | **Arbitrary code with full app privileges**. A backup can carry saved scripts; they come back unticked and never run by themselves |
| T3 | Malicious archive | Zip bomb, traversal, symlink, case collision |
| T4 | Malicious PDF / image | Parser exploits in system components |
| T5 | Malicious or compromised remote server | Hostile HTML/JS in the WebView, hostile API responses |
| T6 | Other app on the device | Reaching the loopback port; reading world-readable files; intent injection |
| T7 | Network attacker | TLS interception, downgrade, DNS spoofing |
| T8 | Supply chain | Compromised PyPI/Maven dependency, compromised build machine, compromised signing key |
| T9 | Device thief | Physical access to an unlocked or locked device |
| T10 | The developer's own mistakes | Data-destroying bugs, statistically the most likely threat to A1 |

---

## 3. Attack surfaces and mitigations

### 3.1 Ledger and file parsing

Beancount's own parser handles malformed input by producing errors, not crashes; we
surface those errors. Parsing runs off the main thread with a size guard and a cancellable
timeout. `include` targets that escape the project root are reported, never followed
silently. Files are read as bytes and decoded explicitly; encoding failures are errors,
not silent replacements.

### 3.2 Plugin execution, both editions: accepted residual risk

User Python runs **in the engine process (`:engine`), with the app's permissions**: the same
user id, so it can read and destroy the ledger, read anything the app can read, and use the
network. A separate process protects the UI from a crash, not the data from the code.
Android offers no mechanism that both isolates it and keeps Fava's integration.

We therefore do not claim safety. We provide:

- A warning above the list of plugins: this is executable code you are trusting.
- Per-project enable/disable, off by default. A plugin replaced with a newer file starts off
  again: approving a file is not approving what the new one runs. The copy it replaced is kept
  outside the project (so backups and mirrors do not carry it), is hashed before it is brought
  back, and is the only one kept; that hash catches accidents, not anything that can rewrite the
  app's own storage.
- Provenance display: source path, import date, SHA-256, and a change alert when the file
  changes.
- Execution logs with timestamps, arguments, working directory, exit status, and captured
  output, with secret redaction.
- **Safe mode:** no plugin or fetched package is loaded at all, and your choices are kept.
- **Recovery:** a plugin that was loading when the app last died is turned off before the
  next start, and you are told.
- Cancellation for scripts, with a deadline if one is set; a script that hangs can be
  stopped.
- Native imports that cannot work fail at import time with an explanation.

The `play` edition has this surface too: a plugin you add there runs as ordinary Python with the
same reach. It refuses native code and withholds the Android bridge because store policy requires it,
and neither is a security boundary (see [editions.md](../editions.md)).

### 3.3 Loopback service (T6)

- Bound to `127.0.0.1` only, ephemeral port, never a LAN interface. (Sharing on Wi-Fi,
  §3.3a, is a separate server the user turns on.)
- 256-bit per-process token required on every request; missing/incorrect → `403`.
- `Host` must name the bound address (DNS rebinding). The token is an `HttpOnly`,
  `SameSite=Strict` cookie, so another site cannot make the browser send it.
- Server stopped when not needed; never kept alive for widgets.
- A save in Fava's file editor (`PUT /api/source`) is not written by the engine. It is handed
  to the app, which commits it through the write protocol (lock, snapshot, journal, re-parse,
  Undo) with the file's byte hash as the expected state, so a file changed since is refused.
  Nothing new is reachable from the network without Can edit on Share on Wi-Fi (§3.3a).
- No `INTERNET`-independent assumption: local mode functions with the network off, which
  is also the strongest privacy demonstration we can offer.

### 3.3a Sharing on Wi-Fi

The one exception to "never a LAN interface", added on 2026-09-27.
Off until the user turns it on, in both editions, and a separate server from the loopback
one, which is unchanged.

- Binds the device's own private IPv4 address on Wi-Fi or Ethernet, never `0.0.0.0`, and
  refuses to start on an address that is not private.
- Answers only clients on private, link-local or loopback addresses; anything else is `403`
  before the sign-in page.
- `Host` must be the bound address, or a name only a private network resolves (`.home.arpa`, `.local`, `.lan`, `.internal`, `.localdomain`, `.home`, `.corp`, `.intranet`, or a name with no dot), on the bound port. A page on the internet can reach the server only through a name it owns, which is a public one and is refused (DNS rebinding).
- A username and password the user sets. Only a salted PBKDF2-SHA256 hash (600,000
  rounds; hashes made earlier with 150,000 still work) is stored, in the app's private state
  folder, excluded from Android backup, never in a project, backup or mirror; the password never reaches the engine process.
- A signed-in browser holds a random 256-bit session id in an `HttpOnly`,
  `SameSite=Strict` cookie; sessions expire after 12 idle hours, are capped at 32, and all
  end when sharing stops. `SameSite=Strict` is the CSRF defence.
- Read only is the default, and the choice is made at every Start and never remembered: a signed-in
  browser may use `GET`, `HEAD` and `OPTIONS` only. Fava's saves are `PUT`, `POST` and `DELETE`,
  and are refused with `405`, so the shared pages cannot change the ledger.
- **Can edit** is chosen on the Share screen behind a confirmation that says the connection is not
  encrypted and what that means for a write. It lasts for that share: stopping, restarting Reports
  or moving to another network returns to read only, and the screen says so. It allows exactly the
  routes in `EDIT_ROUTES`: the file editor (`PUT api/source`, `PUT api/format_source`), editing and
  deleting one entry (`PUT` and `DELETE api/source_slice`) and the add-entry form (`PUT
  api/add_entries`). Each needs a matching `Origin` and, if the browser sends it,
  `Sec-Fetch-Site: same-origin`; a `PUT` needs a JSON body of a stated size and a `DELETE` has none. Uploads, moving and deleting documents, the importers and every
  extension write stay refused. A session that can write is tied to the address that signed in,
  idles out after 30 minutes and ends after 8 hours.
- A write from a shared page is not written by the engine: it is handed to the app, which commits
  it through the write protocol (snapshot, journal, re-parse, Undo) and checks again that the share
  allows editing. The journal records it as `shared:` and the operation (`editor-save`, `entry-edit`, `entry-delete`, `add-entries`).
- The engine refuses a shared-page write that adds or changes an `include`, `plugin`, `option`,
  `document` or `custom "fava-…"` line, on any file. Otherwise a browser that can write ledger text
  could name any file the app can read in a `document` line and have Fava serve it (the sharing
  password hash, another project), or pull in code. Those lines are changed in the app. The engine
  compares what Beancount's parser reads in the old and new bytes, not only the lines as text, and
  refuses when it cannot compare.
- `/api/extract` and `/api/imports` are refused on a shared page: they run the importers the ledger
  configures, which is code and not a view of the ledger. Extension pages are shown: they are the
  owner's own reports.
- Five wrong attempts from one address lock that address out for a minute, doubling each
  time up to a day.
- A foreground service with a notification naming the address and offering Stop runs for
  exactly as long as sharing is on; the engine is kept running in the background only then.

**Residual risk, accepted and said on screen:** the connection is plain HTTP. Anyone who can
observe the network can read the pages and replay the session cookie while it is valid. With Read
only that is a read. With Can edit it is a write, from the address that signed in, which pinning
the session to that address does not stop against someone who can spoof it on the same network; the
write is limited to the editor's routes, is journalled and can be undone, and ends with the share or
after 30 idle minutes. The screen says to use it only on a trusted network and to turn it off after. HTTPS would need a
certificate the other device trusts, which a phone on a home network cannot obtain without
the user installing one; that is not built.

### 3.4 WebView (T5)

`allowFileAccess`, `allowContentAccess`, `allowFileAccessFromFileURLs`,
`allowUniversalAccessFromFileURLs` all `false`; `mixedContentMode = NEVER_ALLOW`; no
JavaScript bridge into the Fava WebView; `setWebContentsDebuggingEnabled` only in debug
builds; navigation restricted to an origin allowlist (loopback + configured remote host),
with external links opening in the browser only after a confirmation, and only if they are
`http` or `https`. The WebView has no download handler, so a download started from a
report does nothing.

### 3.5 Remote mode (T5, T7)

`https` and `http` are both accepted. Certificate errors are **fatal**: there is no "trust
anyway" affordance in any build, and no `trustAll` code may exist in the repository
(enforced by a secret/pattern scan in CI).

**Cleartext (revised).** `http` was once refused outright. The refusal was
well-intentioned and, for a self-hoster, frequently unworkable: Fava on a home LAN or behind
a VPN has no name a public CA will certify, and `192.168.1.5` cannot be given a certificate
at all without running a private CA and installing it on the device. In practice the rule did
not prevent cleartext, it pushed people towards worse arrangements, and the app has no way to
tell a home LAN from a hotel network anyway.

So cleartext is now the user's decision, made explicitly, with these properties:

- It is never inferred. A bare hostname is still assumed to be `https`; typing `http://` is
  the only way to get it.
- It is never a fallback. Nothing retries an `https` address over `http` after a failure, and
  the transport contains no code that can rewrite a scheme (asserted in
  `CertificateIsFatalTest` and scanned in CI).
- It is never silent. The remote screen shows what an `http` address means, in terms of the
  user's ledger, while they are still typing, and says so more sharply when a password has
  been entered, because that would go in the clear on every request.
- The WebView origin allowlist still matches origins **exactly**, so an `https` allowlist
  cannot be satisfied by the `http` version of the same host.

The residual risk is real and accepted: on a hostile network an `http` remote is readable and
modifiable, including the entries the app writes. We do not claim otherwise. Credentials and
tokens are stored via Keystore. Write operations carry an
idempotency key so a retry after a timeout cannot duplicate an entry. The server's Fava and
Beancount versions are shown when it reports them.

### 3.6 Archives, PDFs, images (T3, T4)

See [storage-and-backup.md](storage-and-backup.md) §4 for archive validation. Documents
are rendered by the platform's own PDF and image decoders, shared only via `FileProvider`
with per-URI grants, and never handed to a component with elevated privileges.

### 3.6a A mirror folder others can write to

A folder kept by a sync service or a shared computer can be changed by others. Mirror never
copies the project's `plugins/` folder in either direction. A change from the folder that adds or
alters a line of the kinds listed in §3.3a, or that is a `.py`, `.pyc` or `.so` file, is not
brought in by itself: it waits for the person's choice, and the choice covers only the copy that
was shown. Other changes come in without asking, through the write protocol.

A ledger that is **imported** or **restored from a backup** arrives with its code held
(`plugins/code-held`, never in a backup or an export), and its plugins off. While the mark is there
only the plugins and extensions that ship with Beancount and Fava run: none from beside the ledger
or installed on the phone, no `fava-extension`, no `import-config`, and no setting a bundled plugin
would `eval` unless it is a plain value. The engine checks the mark on every load. **Allow code**
removes it for that ledger.

**What stays open.** Allow code is full trust, not a sandbox. Ledgers that arrived before this, and
files the person edits themselves, are not held. Lines that name files (`include`, `document`,
`import-dirs`) still take effect, so a held ledger can point at any file the app can read, and a
shared page would serve it. The guard wraps Beancount and Fava functions, so recheck it when either
is updated. The mirror check is also not a sandbox: a file of code the ledger already points at,
with an ending not listed above, is not recognised.

### 3.7 Supply chain (T8)

Exact version pins everywhere, with hashes for Python wheels (Maven checksums are not verified yet; see the issue tracker); a generated SBOM and licence inventory per release; wheels we cross-build ourselves are built from verified upstream sdists with recorded hashes and reproducible build scripts; CI scans for TLS bypasses, key material and unhashed pins, and Dependabot reports new versions; the release signing key is stored as encrypted repository secrets and used only by the tag-triggered release workflow, whose actions are pinned to commit hashes; force-pushes to and deletion of the main branch are blocked. Anyone who can change a workflow file could use the key, which is why the workflow, its actions and the branch are the things to protect.

### 3.8 Device loss (T9)

All project data lives in app-private storage, protected by the platform's
full-disk/file-based encryption and the device lock. The app has no lock of its own and does
not block screenshots. Widgets can hide amounts, and always do on the lock screen. Backups
may be passphrase-encrypted before leaving the device.

### 3.8a Text and files shared from another app

Beanbook accepts plain text shared from another app, and the launcher offers "Add a new entry". Any app can send
the share, so the text is untrusted. It is refused when it is empty, longer than 10,000 characters or contains
control characters other than line breaks and tabs, and the person is told in one sentence. What is accepted
becomes only the description (one line, at most 300 characters) of an entry in the form, plus a date or an amount
when the text holds exactly one ISO date or exactly one amount with an unambiguous currency. The share cannot
choose a project, a file or an account, except through a rule the person wrote for that project (plain text matching, so shared text cannot make the match hang, and the account is used only when the ledger has it open) (with more than one project the person is asked which, before the form opens), and nothing is written until the person presses Save. Text arrives at a small activity with no screen
(`ShareActivity`), which forwards only the text to the main activity in Beanbook's own task; a share replayed from Recents is ignored. The share is never
used to replace an entry being typed or edited. The page name the
shortcut sends is checked against the app's own list, as for notifications. The Quick Settings tile can be bound only by the system (`BIND_QUICK_SETTINGS_TILE`), takes no input, and opens the form through the same checked page name; on the lock screen it asks for unlock first.

Photos and PDFs shared from another app (up to ten at a time) are copied into the app's cache before anything is
asked, because the sender's read grant ends with the share. Only `content://` links are read, and never one of
Beanbook's own documents provider, so a sender cannot have the app copy its private files. A file must be JPEG, PNG
or PDF by its declared type and by the extension its copy will have; SVG, HTML and every other type are refused,
because documents are served to Fava on the loopback origin. A copy stops at 25 MiB (the cap also holds for the
Attach file buttons). The files are attached to a new entry as they are and filed only when the person presses Save;
a share is refused while documents are being worked on, while connected to a server, and while an entry is open.
Nothing is sent anywhere.

Reminders (a template can repeat) add one notice, built on the phone from the person's own templates. A periodic
check reads only the templates file and two small device files (the hours and the last day noticed); it makes no
network request. The notice names the template only once the phone is unlocked; the lock screen shows "an entry is
due", and no amount is ever put in a notice. Tapping it carries only a page name, checked against the app's own
list like every other notice, and opens the form filled in. Nothing is written to a ledger until the person
presses Save.

### 3.8b Bank texts from chosen senders (Expert)

The Expert edition can read incoming text messages, so the permission and the code are absent from the Play edition
(`verifyPlayFlavorBoundaries` and the merged-manifest check fail the build if `RECEIVE_SMS` appears there). The
permission is requested only when the person turns on Read bank texts, and the receiver is disabled in the manifest
until then. It is exported only so the system can deliver, and is protected by `BROADCAST_SMS`, which only the system
holds, so another app cannot send it a text. A text is looked at only when the sender is on the list (the whole
address or a whole piece between dashes, never part of a word) and it carries no one-time code: the sender is checked
first, and a message from any other sender is dropped before its body is read. It is read with the person's layouts by a pattern built from the layout, never from the text. What a layout reads is kept as parsed fields only, in the capture inbox; the text, the sender and the layout's
words are never stored, logged or put in a notice. A text can still be forged from a listed sender name, so the
result is a prefilled form that is saved only when the person presses Save; it cannot choose a file, or write to a
ledger. The notice carries no amount, payee or ledger, shows nothing on the lock screen, and opens only a checked page
name, like every other notice. The inbox keeps at most 20 entries for 7 days, is outside every ledger, and is not in a
backup, export or mirror. Turning the switch off, or refusing the permission, disables the receiver again.

Notifications of chosen apps follow the same rules through a `NotificationListenerService`, which is also Expert only,
disabled in the manifest until the person turns it on, bound only by the system (`BIND_NOTIFICATION_LISTENER_SERVICE`),
and useful only after the person allows Notification access in the phone's settings, a page Beanbook cannot grant to
itself. Notification access lets a listener see every notification, so the code checks the posting app's package
name against the person's list before it opens any text, and never opens Beanbook's own notices; text from other apps
is not read, kept or logged. A notification with a code in it, an ongoing one and a group summary are skipped. The list
of apps to choose from comes from the launcher-icon apps (a `<queries>` entry for the launcher intent, not
`QUERY_ALL_PACKAGES`). A bank that sends a text and a notification for one payment is added once by the inbox's
repeat check.

**From a notification**, under New layout, lists what the chosen apps are showing at that moment so a layout can be
made from one. The same checks come first: the app is on the list, no code, not ongoing, not a group summary. The text
is held in memory while the page is open and is not written, logged or copied. The saved layout keeps the message's
fixed words, so names and account numbers in it should be marked as changing. Android 15 and later may hide text it
takes for a code before Beanbook sees it.

### 3.9 Our own bugs (T10)

Treated as a first-class threat, because it is the most probable one: journaled atomic
writes, pre-write snapshots, staged restores, byte-diff round-trip tests on a golden
corpus, differential testing against upstream `bean-check`/`bean-query`, and the rule that
no success is reported before a durable, re-parsed write.

---

## 4. Privacy posture

- Local mode makes **zero** network requests unless you turn on update checks (Expert only, off by default). Verifiable by the user with airplane mode. Buttons such as Help, Source code and Read more hand a link to the browser when tapped; the app itself sends nothing.
- No analytics, telemetry, crash reporting, ad SDKs, or attribution SDKs in any edition.
- Nothing is sold, so there is no licence check of any kind.
- The Play edition never checks for updates. In the Expert edition a background check is off until the user
  picks an interval; it asks only the hosts below. Installing by itself is two further switches, one for plugins and
  one for packages, both off and each behind a confirmation (see "Unattended code updates" below). **Check for updates** on the Plugins page asks `pypi.org` and `api.github.com` (over HTTPS, no
  redirects, nothing else) where each installed catalogue plugin came from, only when it is tapped,
  and the page says so before and shows when it last ran. What it sends is a project name or a
  repository name and a version; no account, device or ledger data. The Play edition does not check.
  An update is downloaded only from `files.pythonhosted.org` and `codeload.github.com`; a file PyPI
  published a SHA-256 for must match it before anything is unpacked, and a GitHub archive publishes
  none, so only HTTPS stands behind it and the install record says "checked only by HTTPS". An update
  is kept only if the new version imports in the engine (a probe that leaves the running interpreter
  as it was); otherwise the earlier version goes back by itself. That proves it loads, not that it is
  right, and the plugin card says it was not tested with this app.
  **Unattended code updates.** With **Install plugin updates by themselves** or **Install package updates by
  themselves** on, upstream code is installed without being seen first. The risk is a compromised upstream
  account publishing a release that imports cleanly and is malicious; the safeguards limit when it lands and
  what can land, not whether it is safe. They are: Expert edition only; off by default; confirmed when turned on;
  a SHA-256 published by PyPI, so GitHub and Chaquopy releases are never installed this way; the same project or
  repository as the install; no new required package, and for packages only newer versions of ones already
  fetched; an unmetered network, battery and storage not low, and Beanbook not open, with no save, script or
  Share on Wi-Fi in progress; and an update that does not import is undone and never tried by itself again.
  A plugin added from a file can be given a PyPI project as its source (Expert only); **Check for a newer
  version** asks `pypi.org`, and replacing downloads from `files.pythonhosted.org`, checks PyPI's published
  SHA-256, and goes through the same read, policy check and kept earlier copy as any replacement, starting
  off. The version recorded for it is the one that was replaced with, so a later check compares like with
  like; with none recorded the latest is shown for the person to decide.
  **Check for package updates** does the same for fetched Python packages against `pypi.org` and
  `chaquo.com`: PyPI's published SHA-256 must match before a wheel is unpacked, Chaquopy publishes none, the
  update is built beside the folder in use and kept only if it imports in a fresh engine, and the earlier
  packages are kept to go back to (docs/on-demand-packages.md). Packages the APK ships are never offered.
- The diagnostics report is built only when the user asks, redacts credentials, tokens and
  cookies, and is shown on screen before it can be shared. It is a log of what the app did,
  so it can still contain file names and messages from the engine; read it before sending.
- Permissions requested: `CAMERA` (at point of use), `INTERNET`, `POST_NOTIFICATIONS`
  (the notice while work or sharing continues, and the reminders you set), `FOREGROUND_SERVICE` (with the data-sync and
  special-use types), `WAKE_LOCK` (held with a timeout while a save or install finishes),
  `ACCESS_NETWORK_STATE` (to find the Wi-Fi address when sharing), `RECEIVE_BOOT_COMPLETED`
  (added by the scheduler library for backups, reminders and update checks) and, in the Expert edition only,
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (asked for on the last setup step and when installing updates by
  themselves is turned on, so those installs are not cut short; refusing it changes nothing else) and
  `RECEIVE_SMS` (asked for only when Read bank texts is turned on) and, through the system's Notification access
  page rather than a permission, notifications of chosen apps (section 3.8b). No storage permissions; SAF only. No
  location, contacts, or account access.

**About `INTERNET`, stated plainly.** Android refuses socket creation without it,
including a bind to `127.0.0.1`, so the app must declare `INTERNET` even in local-only
mode, where it makes no outbound connections at all
(measured). The permission list therefore
overstates what the app does, and it is our job to close that gap rather than let users
infer it: the store listing, Play Data Safety declaration, and in-app privacy screen must
say that local mode contacts nothing, that the permission exists solely to run the
on-device Fava server on loopback, and that the claim is verifiable by using the app in
airplane mode. Cleartext is permitted by the network security config, because the embedded
Fava is on `http://127.0.0.1` and a self-hoster may choose an `http://` address; section 3.5
says how that is kept deliberate.

---

## 5. Accepted residual risks

| # | Risk | Why accepted |
|---|---|---|
| R1 | Plugins are unsandboxed in both editions | No Android mechanism achieves isolation with in-process Fava; disclosed and controllable. `play` refuses native code and the Android bridge, which is not a sandbox |
| R4 | Loopback port is visible to other apps on the device | Mitigated by the per-process token and the `Host` check; documented |
| R5 | A forgotten backup passphrase is unrecoverable | Correct cryptographic behaviour; warned about explicitly, and encryption is off by default |
| R6 | ML Kit (future OCR) is proprietary and GPL-incompatible without a linking exception | Tracked as a licensing task before OCR ships; no OCR in v1 |
