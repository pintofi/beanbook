> [!NOTE]
> **Help get Beanbook onto Google Play.** Google requires 12 people to test the Play edition for 14 days in a row before it can be published. If you keep a Beancount ledger and have an Android 10 or later phone, [join the Play test](https://github.com/pintofi/beanbook/discussions/categories/play-test).

<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/banner-dark.svg">
  <img src="docs/assets/banner-light.svg" width="100%" alt="Beanbook: Beancount's plain-text double-entry accounting, on your device. The app mark, two brackets around two equal rules, beside the name.">
</picture>

<br>

<a href="COPYING"><img src="docs/assets/badges/licence.svg" height="28" alt="Licence: GPL-2.0-only"></a>
<img src="docs/assets/badges/android.svg" height="28" alt="Android 10 or later (API 29)">
<img src="docs/assets/badges/kotlin.svg" height="28" alt="Kotlin and Jetpack Compose">
<img src="docs/assets/badges/beancount.svg" height="28" alt="Beancount 3.2.3">
<img src="docs/assets/badges/fava.svg" height="28" alt="Fava 1.30.15">
<img src="docs/assets/badges/python.svg" height="28" alt="CPython 3.13">
<a href="docs/privacy.md"><img src="docs/assets/badges/telemetry.svg" height="28" alt="Telemetry: none"></a>

<a href="https://f-droid.org/en/packages/io.github.pintofi.beanbook.expert/"><img src="docs/assets/badges/get-it-on-fdroid.png" height="64" alt="Get it on F-Droid"></a>
&nbsp;
<a href="https://github.com/pintofi/beanbook/releases/latest"><img src="docs/assets/badges/get-it-on-github.png" height="64" alt="Download the APK from GitHub Releases"></a>

<sub>On some phones Google Play Protect blocks the Expert edition during install. <a href="#installation"><b>Read Installation first</b></a>.</sub>

<h3>Beancount's plain-text double-entry accounting, on your device</h3>

Beancount and Fava running all on your device.<br>
Take a glance at your net worth and account balances in your Beancount ledger, view Fava's reports,<br>
and modify it with Beanbook's comprehensive entry form, all from the device in your hand.

[**Website**](https://pintofi.github.io/beanbook/) &nbsp;·&nbsp; [**Introduction**](#introduction) &nbsp;·&nbsp; [**Features**](#features) &nbsp;·&nbsp; [**Plain-text accounting**](#introduction-to-plain-text-accounting) &nbsp;·&nbsp; [**How a save is written**](#how-a-save-is-written) &nbsp;·&nbsp; [**Two editions**](#two-editions) &nbsp;·&nbsp; [**Installation**](#installation) &nbsp;·&nbsp; [**Privacy**](#privacy-and-network-use) &nbsp;·&nbsp; [**Getting started**](#getting-started) &nbsp;·&nbsp; [**Performance tests**](#performance-tests) &nbsp;·&nbsp; [**Use of AI**](#use-of-ai) &nbsp;·&nbsp; [**Roadmap**](#roadmap) &nbsp;·&nbsp; [**Documentation**](#documentation)

</div>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/rule-dark.svg">
  <img src="docs/assets/rule-light.svg" width="100%" alt="">
</picture>

## Introduction

Beanbook is an Android app for people who keep their accounts in
[Beancount](https://github.com/beancount/beancount). Open your ledger, see where you stand, and add
or change entries from your device, without going back to a computer. It runs Beancount and
[Fava](https://github.com/beancount/fava) on the device, and can also connect to a Fava server you
host yourself.

- **[Your ledger at a glance](#your-ledger-at-a-glance)**: net worth, income, expenses and the balance of every account.
- **[Work on your ledger](#work-on-your-ledger)**: add, edit, delete and clone entries with a form that shows the exact text it will write.
- **[Still plain text](#still-plain-text)**: open and edit the ledger files themselves whenever you like.
- **[Attach and link documents](#attach-and-link-documents)**: photograph a receipt and link it to its entry.
- **[Fava dashboard and plugins](#fava-dashboard-and-plugins)**: Fava's reports, and the Fava plugins you use.
- **[No third-party servers](#no-third-party-servers)**: your data stays on your device, or on your own server.

New to plain-text accounting? See the [Introduction to plain-text accounting](#introduction-to-plain-text-accounting).

> [!NOTE]
> Beanbook is in early development and changes often. There may be bugs and inconsistencies,
> and some screens or behaviours may change between releases. Your ledger stays plain Beancount
> text files, so keep a backup of it. Bug reports and ideas are welcome in
> [the issues](https://github.com/pintofi/beanbook/issues); see the [roadmap](ROADMAP.md) for
> what is planned.

Beanbook is an independent project. It is built on Beancount and Fava, and is not affiliated
with or endorsed by them.

<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/tour-dark.svg">
  <img src="docs/assets/tour-light.svg" width="300" alt="A tour of the app, one screen after another: Home with net worth 6563.40 EUR, the Journal, the New entry form with its Will be written as preview, Balances, Reports drawn by Fava, Documents, and More.">
</picture>

<sub>Home, Journal, the new-entry preview, Balances, Reports, Documents and More.</sub>

<br><br>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/phones-dark.webp">
  <img src="docs/assets/screenshots/phones-light.webp" width="88%" alt="Three phones. In front, Home: net worth 6563.40 EUR, income 5700.00 EUR, expenses 2486.60 EUR, and where the money went this month. Behind on the left, the Journal with its search, filters and entries. Behind on the right, Reports: Fava's income statement with a monthly chart.">
</picture>

</div>

<details>
<summary><b>More screens</b>: an entry, the entry form, Balances, Documents, Plugins, widgets</summary>
<br>

<table>
<tr>
<td align="center" width="33%">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/entry-dark.webp"><img src="docs/assets/screenshots/entry-light.webp" width="240" alt="An entry: Corner grocer, Weekly shop, 2026-09-12, cleared. Postings Expenses:Food:Groceries 71.85 EUR and Assets:Bank:Checking -71.85 EUR, one receipt PDF with View and Share, and where it is: transactions.beancount line 62. A floating bar with Clone, Edit, Delete and Close."></picture><br>
<sub><b>An entry</b>: its postings, its receipt, and the file and line it lives on.</sub>
</td>
<td align="center" width="33%">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/form4-dark.webp"><img src="docs/assets/screenshots/form4-light.webp" width="240" alt="The New entry form scrolled to its preview, headed Will be written as, showing the exact Beancount text of the transaction, above a Save entry button."></picture><br>
<sub><b>New entry</b>: the exact text is shown before anything is written.</sub>
</td>
<td align="center" width="33%">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/balances-dark.webp"><img src="docs/assets/screenshots/balances-light.webp" width="240" alt="Balances: Assets 6581.90 EUR with Bank and Cash below it, Liabilities -18.50 EUR, Equity -3350.00 EUR, with a Filters button and the Units, At cost and Market value switch."></picture><br>
<sub><b>Balances</b>, in Units, At cost or Market value, as Fava does.</sub>
</td>
</tr>
<tr>
<td align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/journal-dark.webp"><img src="docs/assets/screenshots/journal-light.webp" width="240" alt="The Journal: a Filters button, the Units, At cost and Market value switch, Errors, Pending and Other flags filters, and entries newest first with their postings. One entry is marked pending, one says Has a document."></picture><br>
<sub><b>Journal</b>: search, and filters for errors, pending entries and other flags.</sub>
</td>
<td align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/reports-dark.webp"><img src="docs/assets/screenshots/reports-light.webp" width="240" alt="Reports: Fava's income statement inside the app, with time, account and filter fields, chart options and a monthly stacked bar chart."></picture><br>
<sub><b>Reports</b>: Fava itself, dressed in the app's colours.</sub>
</td>
<td align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/documents-dark.webp"><img src="docs/assets/screenshots/documents-light.webp" width="240" alt="Documents, Organize tab: two PDFs. One attached to the 2026-09-12 Corner grocer entry, one filed under Expenses:Home:Utilities. Each has a View button and a menu."></picture><br>
<sub><b>Documents</b>: receipts filed under an entry or an account.</sub>
</td>
</tr>
<tr>
<td align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/more2-dark.webp"><img src="docs/assets/screenshots/more2-light.webp" width="240" alt="More: grouped rows for Backup, Mirror, Remote (use a Fava server you host yourself), Share on Wi-Fi, Plugins and Scripts."></picture><br>
<sub><b>More</b>: backup, mirror, remote, sharing, plugins, scripts.</sub>
</td>
<td align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/plugins-dark.webp"><img src="docs/assets/screenshots/plugins-light.webp" width="240" alt="Plugins: a notice that reads A plugin is a program you are trusting. It can read and change your whole ledger and use the network. Install only plugins you trust. Below it, a plugin list with search and All, Beancount and Fava filters."></picture><br>
<sub><b>Plugins</b>, with the warning said plainly (Expert edition shown).</sub>
</td>
<td align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/screenshots/widget-home-dark.webp"><img src="docs/assets/screenshots/widget-home-light.webp" width="240" alt="An Android home screen with two Beanbook widgets: Net worth 6563.40 EUR, and Balance listing Checking 6568.65 EUR, Cash 13.25 EUR and Groceries 237.80 EUR, each with a Units, At cost and Market value switch and a plus button to add an entry."></picture><br>
<sub><b>Widgets</b> for net worth and chosen balances, each with a + to add an entry.</sub>
</td>
</tr>
</table>

</details>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/rule-dark.svg">
  <img src="docs/assets/rule-light.svg" width="100%" alt="">
</picture>

## Introduction to plain-text accounting

**Double-entry accounting.** Every entry records an amount leaving one account and arriving in
another, and the two sides always add up to zero:

```beancount
2026-10-21 * "Coffee"
  Expenses:Food    4.50 USD
  Assets:Cash     -4.50 USD
```

A simple tracker shows what you spent. Double-entry also shows where the money came from and where it
went, so net worth, balances and reports all come from the same entries, and a typo shows up as an
entry that stops balancing. For a plain explanation, read
[The Double-Entry Counting Method](https://beancount.github.io/docs/the_double_entry_counting_method/).

**Plain text.** Your books are ordinary text files. Beancount reads them and Fava shows them as
reports; both are free, open source and written in Python. Any editor opens the files, Git keeps their
history, plugins and scripts can read them, and no single app holds your books. To learn more, see
[plaintextaccounting.org](https://plaintextaccounting.org/), the
[Beancount documentation](https://beancount.github.io/docs/) and [Fava](https://beancount.github.io/fava/).

Beanbook is not a general expense tracker, and it will not guess your categories for you.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/rule-dark.svg">
  <img src="docs/assets/rule-light.svg" width="100%" alt="">
</picture>

## Features

### Your ledger at a glance

Home shows net worth, income and expenses, and where the money went this month. Balances lists every
account, and Home, Balances and the widgets show figures in Units, At cost or Market value, the way
Fava's own switch does. The Journal lists every transaction under month headings, with search and filters for errors,
pending entries and other flags. The figures come from Beancount and Fava themselves.

### Work on your ledger

Guided entry for common directives, plus editing, deleting and duplicating existing entries, and
templates for the ones you repeat. The form shows the exact text it will write before you save.
Nothing is reported as saved until it has been written and read back successfully, and a write that
fails leaves the previous version of the file in place. The last change can be undone.

### Still plain text

Every included file opens as text in the editor, with highlighting, find and replace (whole word and
regular expressions), go to line, suggestions for accounts, payees, tags and links, and a wavy underline
under any line Beancount cannot read. Includes, comments, metadata, whitespace outside an edited region and
directives the app has no editor for all survive editing, export and backup. Keep the exported or mirrored
folder in Git or any sync tool you like; the app works on the files and does not run Git itself.

### Attach and link documents

Capture receipts with the camera, crop them, assemble PDFs, and file them against entries or accounts. Documents live
inside the portable ledger tree. Receipts are kept as PDFs; reading amounts off them automatically is not
part of the app yet.

### Fava dashboard and plugins

Reports is Fava: the balance sheet, income statement, trial balance, holdings, commodities, account, payee
and tag views, charts, and BQL queries. Beancount plugins and Fava extensions load with your ledger, and you can
run your own Python scripts against it; a safe mode loads the ledger with no plugins. The Expert edition offers a
catalogue of tested plugins, and the Play edition loads plugin files you provide.
[docs/plugin-compatibility.md](docs/plugin-compatibility.md) says which were tested and how.

### No third-party servers

No third-party servers are involved. Your ledger stays on your device, or on your own Fava server if you connect
one. [Privacy and network use](#privacy-and-network-use) lists the few times the app uses the network.

### Moving data

Import a ledger by selecting its file (the files it links to come with it), export a copy to a folder you choose, write
backup archives, and optionally mirror to a folder or schedule backups. Import, export, backup and restore are free
in both editions, like everything else.

### Remote mode

A deliberately narrow client for a Fava server you host. It shows your server's reports as they are right now and
offers quick-add, so it needs a connection to that server. It does not keep an offline copy, edit existing remote
entries, or attempt two-way sync.

### Share on Wi-Fi

Open your Reports from another device on the same private network, in a browser. Off until you turn it on, behind a
username and password you set, with a notification for as long as it runs. Read only unless you choose Can edit when
you start it.

### Widgets and appearance

Home-screen widgets for net worth and balances. Light, Dark and AMOLED themes, optional dynamic colour.

### Limits

Ledgers of about 25,000 transactions are what the app is designed and measured around (see
[Performance tests](#performance-tests)); bigger ones work, with a longer first load after a change.
[docs/known-limitations.md](docs/known-limitations.md) has the full list.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/rule-dark.svg">
  <img src="docs/assets/rule-light.svg" width="100%" alt="">
</picture>

## How a save is written

<div align="center">
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/ledger-dark.svg">
  <img src="docs/assets/ledger-light.svg" width="100%" alt="A transaction written onto a slip from a ledger file: 2026-09-12, Corner grocer, Weekly shop; Expenses:Food:Groceries 71.85 EUR; Assets:Bank:Checking -71.85 EUR. The postings sum to 0.00 EUR and the slip is stamped In balance. Beside it, the save steps in order: lock the ledger, keep a copy to go back to, note the change, write a temporary file to disk, swap it into place, Beancount reads it back, and only then Saved.">
</picture>
<sub>The order every save follows, from the entry form, the file editor or a delete.</sub>
</div>

Every change, from the entry form, the file editor or a delete, takes the same path. Success is
reported only at the end, after Beancount has read the ledger back.

The editor inside Fava's own pages in Reports takes the same path: Fava builds the change, and the
app writes it through this protocol, so it is snapshotted and can be undone.

A change you typed that would add an error to the ledger is not simply refused. It is undone, and
you are asked: **Don't save** leaves the ledger as it was, and **Save anyway** makes the same change
with the error kept, which Undo can take back.

```mermaid
flowchart TD
    subgraph before["Before anything changes"]
        direction LR
        A["Lock the ledger"] --> B["Keep a copy<br/>to go back to"] --> C["Note the change<br/>about to be made"]
    end
    subgraph write["The write"]
        direction LR
        D["Write a temporary file<br/>and flush it to disk"] --> E["Swap it into place"]
    end
    before --> write
    write --> F{"Beancount reads<br/>the ledger back"}
    F -- "reads cleanly" --> G(["Saved."])
    F -- "fails" --> H["Put the copy back"]
    H --> I(["Not saved: the previous<br/>ledger stands"])
    F -- "adds errors to a change<br/>you typed" --> J["Put the copy back,<br/>and ask you"]
    J -- "Don't save" --> I
    J -- "Save anyway" --> K(["Saved with the errors,<br/>Undo available"])
```

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/rule-dark.svg">
  <img src="docs/assets/rule-light.svg" width="100%" alt="">
</picture>

## Two editions

Play and Expert read the same ledgers, are both entirely free, and share every feature except
the points below. They also update differently:

| | Play | Expert |
|---|:---:|:---:|
| Local Beancount and Fava | Included | Included |
| User plugins and extensions | Pure Python only | Pure Python and compatible native packages |
| Android bridge in user Python | Withheld | Available |
| Optional package downloads | None; a plugin can be added from a file | User-confirmed; the in-app list installs plugins instead |
| App updates | Google Play | Signed package, confirmed by you |
| Read bank texts (asked for when you turn it on) | Not offered | Off until you turn it on, from senders you list |
| Read notifications of banking apps | Not offered | Off until you turn it on, from apps you choose |

<table>
<tr>
<td width="50%" valign="top">

**Choose Play** if you want store-managed updates and your own plugins do not need native
packages or Android APIs.

</td>
<td width="50%" valign="top">

**Choose Expert** if your plugins need compatible native packages or the Android bridge, you
want packages fetched on demand, and you are comfortable installing a signed build directly.

</td>
</tr>
</table>

The Play restrictions are compliance with Google Play's rules about shipping executable code,
not a security boundary: plugins you supply run as ordinary Python in both editions, with your
ledger in reach. The Play edition tells you the Expert edition exists and what it adds.
[docs/editions.md](docs/editions.md) explains which to pick.

> [!NOTE]
> **The Play edition is not on Google Play yet.** Google requires 12 people to test it for 14 days in a row
> before it can be published, so a closed test group is being gathered now. If you keep a Beancount ledger and
> have an Android 10 or later phone,
> [join the Play test](https://github.com/pintofi/beanbook/discussions/categories/play-test). Until then,
> the Expert edition is the one to download.

## Privacy and network use

No account, no sign-in, no telemetry, no analytics, no crash reporting, and no ads, in either
edition. Local mode makes no network requests of its own; the Expert edition goes online when you install a plugin or package, check for updates, or turn on update checks.

```mermaid
flowchart LR
    subgraph phone["Your phone"]
        app["Beanbook"] -- "127.0.0.1 only,<br/>a new token each run" --> fava["Fava, inside the app"]
        files[("Your ledger files")] --- app
    end
    app -. "only if you enter its address" .-> server[("Your own Fava server")]
    app -. "Expert only, when you ask" .-> pkg[("Python package index<br/>or GitHub")]
    other["Another device<br/>on your Wi-Fi"] -. "while Share on Wi-Fi is on,<br/>after sign-in" .-> app
```

The app reaches out to the network only in cases you start:

- **Your own Fava server**, if you enter its address in remote mode.
- **A plugin or an optional Python package**, in the Expert edition only, when you ask for one.
  The Play edition never downloads code from anywhere.

**Share on Wi-Fi** is the one way in. It is off until you turn it on, listens only on the phone's
private network address, shows nothing until someone signs in with the username and password you
set, locks out repeated wrong passwords, and keeps a notification up for as long as it runs. The
connection is plain `http://`, so use it only on a network you trust. It is read only unless you
choose Can edit each time you start it, which lets a signed-in browser save in Fava's editor, edit or
delete an entry and add entries, and which ends when you stop sharing; without encryption, someone
watching the network could take over a signed-in browser, so leave it read only on a network you do not
trust.

If you type an `https://` address, certificate errors are fatal and cannot be overridden in
any build. If you type an `http://` address, that traffic is unencrypted and can be read or
modified on the network path, including any password you set. The app says so on screen before
connecting. Cleartext is never inferred and never used as a fallback after a failed HTTPS
connection; it happens only when you type `http://` yourself.

[docs/privacy.md](docs/privacy.md) has the full position, and
[docs/dev/threat-model.md](docs/dev/threat-model.md) has the reasoning behind it.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/rule-dark.svg">
  <img src="docs/assets/rule-light.svg" width="100%" alt="">
</picture>

## Installation

Take the Expert edition from [F-Droid](https://f-droid.org/en/packages/io.github.pintofi.beanbook.expert/) or from
the [latest GitHub release](https://github.com/pintofi/beanbook/releases/latest). The release has one APK per
processor type; if you are not sure which, take the universal one. [Which file to take, and how to check
it](docs/install-and-updates.md).

<details>
<summary><b>Android says "App blocked to protect your device"</b></summary>

Expert can read bank texts and the notifications of banking apps, both off until you turn them on. An app that
declares those permissions is one Google Play Protect treats with suspicion, and on some phones it refuses to
install it from a file, with no *Install anyway* button. Nothing is wrong with the download. Pick one:

- **Install from a computer.** Connect the phone with USB debugging on and run
  `adb install beanbook-<version>-arm64-v8a.apk`.
- **Pause Play Protect for the install.** In the Play Store, open your profile picture, then *Play Protect*, then the
  gear icon, and turn off *Scan apps with Play Protect*. Install the APK, then turn scanning back on.

On Android 13 and later, Android also keeps the text and notification permissions off for an app installed from a
file until you allow them: open *Settings, Apps, Beanbook*, tap the three-dot menu and choose *Allow restricted
settings*. Beanbook shows a button to App info when it hits this.
</details>

> [!TIP]
> Get new versions with **[Obtainium](https://github.com/ImranR98/Obtainium)**, which installs and updates apps
> straight from their GitHub releases. Choose *Add app*, paste `https://github.com/pintofi/beanbook`, and in the
> app's options set *Filter APKs by regular expression* to `arm64-v8a` (or `universal`) so it takes one file from
> each release. The first install can still run into the Play Protect block above.

## Requirements

- Android 10 (API 29) or later.
- `arm64-v8a` or `x86_64`.

## Getting started

Create a ledger or import an existing one, then work on it. The short version:

1. Open Ledgers and create a new ledger, or select your Beancount file to import one.
2. The files it links to (includes, documents) come with it, in the same folders; Android may ask you
   to allow the folder that holds it.
3. Fix any parse errors in the raw editor, which reports file, line, and column.
4. Set up an export folder, a backup, or mirroring before you rely on the app.

[docs/getting-started.md](docs/getting-started.md) covers each step, where your files actually
live, and what to do when something goes wrong.

<details>
<summary><b>Where your files live</b></summary>
<br>

Ledgers live in app-private storage, which is canonical. That is not an aesthetic choice:
Python and Fava need real POSIX paths, and Android's folder picker hands out content URIs.
Modern file managers cannot browse app-private storage, so the app provides explicit routes
out: an in-app editor for every included file, export to a folder you pick, backup archives,
and optional mirroring. Caches, logs and credentials are kept outside the
portable ledger tree, so an exported copy contains your ledger and nothing else.

</details>

## Use of AI

Beanbook was written with AI coding tools, with a regular power user directing the work and reviewing every change. The tools write fast, so the checks have to be strict; they are listed under [Testing and reliability](#testing-and-reliability).

## Testing and reliability

Every pull request and every push to `main` runs the [verify workflow](.github/workflows/verify.yml):
<!-- count:verify-jobs -->8<!-- /count --> jobs on plain GitHub runners. A release tag runs the same
workflow first, and the job that builds and signs the APKs does not start until it has passed. Tests
that need an emulator run once a week instead, and their failures do not block a merge.

| Check | How much | What it protects | When |
|---|---|---|---|
| Kotlin unit tests | more than <!-- count:jvm-tests -->1,800<!-- /count --> test functions | Amounts, balancing, the save path, backups, import, the remote client | Every change |
| Python engine tests | <!-- count:python-tests -->278<!-- /count --> test methods | What the on-device engine writes to a ledger, plugins, Share on Wi-Fi | Every change |
| Balancing, against Beancount 3.2.3 | <!-- count:balance-cases -->900<!-- /count --> generated entries | An entry balances, and a blank posting gets its figure, as Beancount decides | Every change |
| Display, against Beancount | <!-- count:display-cases -->600<!-- /count --> figures | Decimal places and thousands separators as Beancount prints them | Every change |
| Prices, against Beancount | <!-- count:price-cases -->1,400<!-- /count --> conversions | Converted amounts to Beancount's digits, forwards and through the inverse | Every change |
| Play edition boundary | Build gate | The Play build installs no native code, downloads no code and installs no packages | Every change |
| detekt and Android lint | Static analysis | Every module; lint on both editions | Every change |
| Same APK twice | Byte comparison | Two builds of one commit give an identical Expert APK | Every change |
| On-device tests, API 29 and 36 | more than <!-- count:instrumentation-tests -->900<!-- /count --> test functions | Screens, the engine process, WebView settings, accessibility labels at 200% text, writes on a real file system | Weekly |
| Golden corpus | <!-- count:corpus-ledgers -->6<!-- /count --> ledgers | The device reads each ledger the way desktop Beancount does | Weekly |
| Wheels built twice | Byte comparison | The cross-built beancount and watchfiles wheels F-Droid rebuilds | Weekly |

## Performance tests

Times in seconds: median, with the fastest and slowest run in brackets. They come from a release build of
Beanbook 1.0.7 (Expert), run five times after one warm-up run. The ledgers are generated, with
1,000, 5,000 and 25,000 transactions, and each is one file. The phone is a Samsung Galaxy A16
(SM-A165F) on Android 17. The emulator is a Pixel 6 profile with Google APIs, Android 16 and 4 GB of RAM.
The computer column is Beancount 3.2.3, the version the app bundles, run as `bean-check` on the same file.

<!-- speed:begin -->
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/speed-dark.svg">
  <img src="docs/assets/speed-light.svg" width="640" alt="Bar chart of the speed figures on the phone, a Samsung Galaxy A16, in seconds, with one bar for each ledger of 1,000, 5,000 and 25,000 transactions and a line from the fastest to the slowest run. Cold start to the first screen: 0.86, 0.77 and 0.80. Engine start: 2.2, 3.3 and 7.8. Load, first time, nothing cached: 1.5, 3.4 and 13.6. Load again, from the saved copy: 0.04, 0.16 and 0.83. Save an entry: 0.62, 2.0 and 11.4. Open Reports, an upper bound: at most 9.5, 9.6 and 10.3. The table below has every figure, with the emulator and the computer.">
</picture>

<table>
<thead><tr><th>Ledger</th><th>What</th><th>Phone</th><th>Emulator</th><th>Computer</th></tr></thead>
<tbody>
<tr><td rowspan="7">1,000</td><td>Cold start to the first screen</td><td>0.86 (0.85–0.88)</td><td>0.62 (0.62–0.76)</td><td></td></tr>
<tr><td>Engine start (its own process)</td><td>2.2 (2.2–2.3)</td><td>1.0 (0.95–1.1)</td><td></td></tr>
<tr><td>Load, first time, nothing cached</td><td>1.5 (1.5–1.7)</td><td>0.60 (0.58–0.62)</td><td></td></tr>
<tr><td>Load again, from the saved copy</td><td>0.04 (0.04–0.06)</td><td>0.02 (0.01–0.03)</td><td></td></tr>
<tr><td>Save an entry</td><td>0.62 (0.60–0.68)</td><td>0.16 (0.14–0.18)</td><td></td></tr>
<tr><td>Open Reports</td><td>9.5 (9.3–12.5)</td><td>7.1 (7.0–7.1)</td><td></td></tr>
<tr><td>Check the file with <code>bean-check</code></td><td></td><td></td><td>0.09 (0.09–0.09)</td></tr>
<tr><td rowspan="7">5,000</td><td>Cold start to the first screen</td><td>0.77 (0.73–0.80)</td><td>0.57 (0.55–0.58)</td><td></td></tr>
<tr><td>Engine start (its own process)</td><td>3.3 (3.1–3.9)</td><td>1.2 (1.2–1.2)</td><td></td></tr>
<tr><td>Load, first time, nothing cached</td><td>3.4 (3.3–3.4)</td><td>1.0 (0.92–1.1)</td><td></td></tr>
<tr><td>Load again, from the saved copy</td><td>0.16 (0.16–0.18)</td><td>0.07 (0.07–0.09)</td><td></td></tr>
<tr><td>Save an entry</td><td>2.0 (1.9–2.1)</td><td>0.57 (0.55–0.60)</td><td></td></tr>
<tr><td>Open Reports</td><td>9.6 (9.5–9.6)</td><td>7.1 (7.1–7.1)</td><td></td></tr>
<tr><td>Check the file with <code>bean-check</code></td><td></td><td></td><td>0.23 (0.22–0.23)</td></tr>
<tr><td rowspan="7">25,000</td><td>Cold start to the first screen</td><td>0.80 (0.77–0.82)</td><td>0.65 (0.60–0.66)</td><td></td></tr>
<tr><td>Engine start (its own process)</td><td>7.8 (7.7–8.2)</td><td>2.5 (2.4–2.5)</td><td></td></tr>
<tr><td>Load, first time, nothing cached</td><td>13.6 (13.3–15.3)</td><td>3.4 (3.4–3.5)</td><td></td></tr>
<tr><td>Load again, from the saved copy</td><td>0.83 (0.79–1.1)</td><td>0.39 (0.37–0.41)</td><td></td></tr>
<tr><td>Save an entry</td><td>11.4 (10.8–11.6)</td><td>3.6 (3.2–4.6)</td><td></td></tr>
<tr><td>Open Reports</td><td>10.3 (10.1–10.8)</td><td>7.2 (7.1–7.3)</td><td></td></tr>
<tr><td>Check the file with <code>bean-check</code></td><td></td><td></td><td>0.95 (0.92–0.95)</td></tr>
</tbody>
</table>
<!-- speed:end -->

Some notes on reading these.

- **Loading** is the cost of the first open after a change. Opening the same ledger again reads a saved copy,
  which is the "again" row. A save writes the file, reads it back and checks it, so it tracks the first load.
- **Open Reports** is the time from the tap until the report is on screen, read from the screen by a
  script, which takes one to two seconds a look, so treat it as an upper bound. It barely changes with
  the ledger, which suggests most of it is fixed cost on the first report in a fresh process.
- **Cold start** is the time to the first frame. The engine starts in its own process and finishes after that.
- One device of each kind, one run of the method. Other phones will differ, and a slow one will differ a lot.

The method is in the header of [`tools/measure-release.py`](tools/measure-release.py).

## Roadmap

What is planned, as a checklist. Each item is an issue; [ROADMAP.md](ROADMAP.md) has the reasoning
and the status of every item, and the [changelog](CHANGELOG.md) lists what each release changed.

<details>
<summary><b>Shipped: 1.0 to 1.2.0</b></summary>

- [x] **1.0**: local Beancount and Fava on the phone, entry forms, documents and scanning, backup,
- [x] **1.0.1**: one APK per processor type, Trash for deleted projects, and fixes from the repository review
- [x] **1.0.2 Trust and polish**: the scanner reworked, account details, encrypted scheduled backups, a document trash, and many fixes
- [x] **1.0.3 Trust and polish**: the scanner's zoom slider, one Filters button for Home, Journal and Balances, the basis choice on the Journal and the widgets, a notice for an old WebView, and many fixes
- [x] **1.0.4 Trust and polish, continued**: the flag is Cleared, Pending or any other flag, a backup can be restored from the first-run setup, one Journal filter at a time, widgets that follow the system colours, and many fixes
- [x] **1.0.5 Trust and polish, continued**: plugin and package updates, Share on Wi-Fi editing, importing by selecting your Beancount file, Save anyway, renaming a project, colour for each project, and many fixes
- [x] **1.0.6 Trust and polish, continued**: one Filters sheet, a backup that can carry app data, plugins turned off on restore, and approval before a new ledger file or line
- [x] **1.0.7 Trust and polish, continued**: an entry form you can finish from the keyboard, a What's new sheet, and Undo for account changes
- [x] **1.0.8 Trust and polish, continued**: add an entry from shared text, a Quick Settings tile or a launcher shortcut, a Save to choice, and longer first-run pages
- [x] **1.1.0 Capture**: bank-message layouts and the Ready to add inbox (texts and banking-app notifications in the Expert edition), templates with reminders, rules for shared messages, photos and PDFs, and Files as a ledger-folder explorer
- [x] **1.1.1 and 1.1.2**: smoother movement between pages, and fixes
- [x] **1.2.0**: layouts from a pasted message, backups you can check and limit, code in imported ledgers held until allowed, and many fixes

</details>

- [ ] **1.3.0 Reconcile and import** (now): check the ledger against the bank
  - [ ] A reconcile screen ([#26](https://github.com/pintofi/beanbook/issues/26)): compare the ledger with a bank statement, line by line
  - [ ] Import bank statements on the phone ([#27](https://github.com/pintofi/beanbook/issues/27)): the Beancount importers are already bundled
  - [ ] Syncthing conflict files in Mirror ([#28](https://github.com/pintofi/beanbook/issues/28)): a common way to sync a ledger folder, and it leaves conflict copies
- [ ] **1.4.0 Reach**: use it with less setup and more of the world
  - [ ] A send queue for a remote Fava ([#29](https://github.com/pintofi/beanbook/issues/29)): add entries when the server is not reachable
  - [ ] Price updates on request, Expert edition ([#30](https://github.com/pintofi/beanbook/issues/30)): opt-in, never automatic
  - [ ] Translations ([#31](https://github.com/pintofi/beanbook/issues/31)), on [Hosted Weblate](https://hosted.weblate.org/): Beancount has a large non-English community
  - [ ] Git sync for a project ([#154](https://github.com/pintofi/beanbook/issues/154)): pull and push, never an automatic merge; a conflict stops and asks

Not planned: merging conflicting edits for you, cloud OCR or text AI, accounts, analytics and ads.

## Support Beanbook

Every feature is free in both editions: no trial, no paid tiers, no keys, no ads. If Beanbook is
useful to you, you can help it along:

<p align="center">
  <a href="https://ko-fi.com/pintofi"><img src="https://storage.ko-fi.com/cdn/kofi3.png?v=3" height="64" alt="Support Beanbook on Ko-fi"></a>
</p>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/rule-dark.svg">
  <img src="docs/assets/rule-light.svg" width="100%" alt="">
</picture>

## Build and test

The build needs a little more than a checkout because of the embedded Python runtime: a JDK and
the Android SDK, a host CPython 3.13 for Chaquopy's pip, and the cross-built `beancount` and
`watchfiles` wheels. [CONTRIBUTING.md](CONTRIBUTING.md) walks through it.

```bash
tools/build-wheels.sh --out ~/tools/wheels            # once: the two Android wheels, from pinned sources

./gradlew :core-domain:test :core-data:test :core-engine:test :engine-remote:test :app:testPlayDebugUnitTest
./gradlew :app:assemblePlayDebug :app:assembleExpertDebug
./gradlew :app:verifyPlayFlavorBoundaries             # the Play edition's build gate
./gradlew detekt                                      # gates CI; run it before pushing
```

<details>
<summary><b>More checks</b>: release builds, lint, Python tests, the golden corpus, instrumentation</summary>
<br>

```bash
./gradlew :app:assemblePlayRelease :app:assembleExpertRelease
./gradlew :app:lintPlayDebug :app:lintExpertDebug

# Python layer: needs Beancount and Fava installed (pip install "beancount==3.2.3" "fava==1.30.15")
python -m unittest discover -s engine-local/src/test/python

# Golden corpus: generate fixtures, then verify against upstream Beancount
python tools/corpus/generate.py --out corpus
python tools/corpus/differential.py verify

# Instrumentation, on a device or emulator
./gradlew :app:connectedExpertDebugAndroidTest
```

A change is done when it builds in both editions, debug and release; unit and instrumentation
tests pass on API 29 and 36; the golden corpus round-trips byte-clean; and new screens pass the
accessibility checks. [CONTRIBUTING.md](CONTRIBUTING.md) lists the commands and what each one needs.

</details>

## Documentation

| Document | Contents |
|---|---|
| [Wiki](https://github.com/pintofi/beanbook/wiki) | The user guide as of the latest release, the same pages the app's Help opens |
| [docs/help.md](docs/help.md) | The user guide: every page below, in order |
| [docs/getting-started.md](docs/getting-started.md) | First ledger, adding an entry from outside the app, importing an existing ledger, moving data, troubleshooting |
| [docs/install-and-updates.md](docs/install-and-updates.md) | Which APK to take, checking a download, updating and uninstalling |
| [docs/editions.md](docs/editions.md) | Play against Expert, and moving between them |
| [docs/documents-and-scanning.md](docs/documents-and-scanning.md) | Filing receipts and other documents, and the scanner |
| [docs/widgets.md](docs/widgets.md) | The Balances and Net worth widgets |
| [docs/share-on-wifi.md](docs/share-on-wifi.md) | Opening Reports from another device on your Wi-Fi |
| [docs/plugins.md](docs/plugins.md) | Adding plugins, and safe mode |
| [docs/privacy.md](docs/privacy.md) | What stays on the device and when the network is used |
| [docs/known-limitations.md](docs/known-limitations.md) | What the app cannot do, and why |
| [docs/on-demand-packages.md](docs/on-demand-packages.md) | Fetching extra Python packages, Expert only |
| [docs/plugin-compatibility.md](docs/plugin-compatibility.md) | Which plugins and extensions work, and how that was tested |

## Contributing

Bug reports and patches are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) covers the build,
which needs a little more than a checkout because of the embedded Python runtime, and the
boundaries a change has to keep: the data invariants, the edition split, and the licence.
Everyone taking part is expected to follow the [Code of Conduct](CODE_OF_CONDUCT.md). Security reports go through [SECURITY.md](SECURITY.md). What is planned is in [ROADMAP.md](ROADMAP.md).

## Licence

GPL-2.0-only.

The full text is in [COPYING](COPYING), and the copyright holders are listed in
[AUTHORS](AUTHORS).

Neither edition links any proprietary library for payments: nothing is sold. There is
no additional licence permission: Beanbook is GPL-2.0-only, with nothing added.

Beancount and Fava are independent projects. This app is built on their work and is not
affiliated with or endorsed by them.

The "Get it on F-Droid" badge is by [F-Droid](https://f-droid.org/en/docs/Badges/), licensed
[CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/). Only its empty margin was trimmed.
