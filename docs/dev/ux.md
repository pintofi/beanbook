# UX specification

Design inspiration for information architecture and fast entry is taken at a
**conceptual** level from My Expenses (GPL). No assets, layouts, strings, or code are
copied.

---

## 1. Native vs. web ownership

The rule: **native owns entry, navigation, files, and trust decisions; Fava owns
analysis.**

| Surface | Owner | Why |
|---|---|---|
| Onboarding, mode setup | Native | Needs platform pickers and permission flows |
| Project picker, project health | Native | Multi-project state is an app concern |
| Guided entry, quick-add | Native | Fast, offline, accessible, keyboard-aware |
| Raw source editor | Native | Needs stale-write detection, drafts, atomic save |
| Journal (basic) | Native | Must work before the engine is warm |
| Reports, balance sheet, income statement, holdings, commodities | Fava (WebView) | Highest fidelity, zero divergence risk |
| Charts and graphs | Fava (WebView) | D3 already implemented upstream |
| BQL query page | Fava (WebView) | Upstream editor and result rendering |
| Fava extension pages | Fava (WebView, expert) | By definition upstream-owned |
| Documents, camera, PDF | Native | Platform APIs |
| Backup, restore, import/export, sync conflicts | Native | Destructive actions need native confirmation UX |
| Plugin management, execution logs | Native | Trust decisions must never be rendered by web content |
| Settings, diagnostics, safe mode | Native | Trust and platform integration |

Every trust decision (permissions, plugin enablement, purchases, destructive
confirmations) is rendered natively. Web content never asks for trust.

---

## 2. Information architecture

Home searches behind an icon that opens a full-screen list of entries; the words typed there never narrow
the cards. Words typed in the Journal do, and show on Home as a chip that removes them.

Bottom navigation (phone) / navigation rail (tablet):

1. **Home**: net worth, spending and what needs attention.
2. **Journal**: chronological entries under month headings, search, filter, quick-add FAB. The search row
   tucks away on scrolling down.
3. **Balances**: the account tree with balances.
4. **Reports**: the Fava WebView host, with balance sheet, income statement, trial balance,
   holdings, commodities, queries, charts, extension pages.
5. **More**: ledgers, accounts, files, documents, backup, plugins, settings, diagnostics.

Project switching lives in the top app bar, showing project name and health (parse status,
last write, mirror state). More has a large title instead, with the ledger's name and health under it,
and switches under Ledgers. A ledger with parse errors is a normal state and is shown as an
informative banner with a "Show errors" action, and never a blocking error screen.

---

## 3. Visual system

One system across native and web: Material 3 with dynamic color where available and a
consistent brand fallback; matching type scale, spacing, elevation, and semantic colors.
A generated CSS theme is injected into the Fava WebView so its surfaces adopt the same
palette, radii, and dark-mode state. The app never fights Fava's layout; it re-skins,
does not restructure.

Dark theme is first-class and follows the system setting with a manual override.

---

## 4. Entry workflows

**Quick-add** (one screen, no scrolling on a phone): date, payee with completion,
narration, from/to account. Attach, scan and commodity details wait behind More details. Sensible defaults from recent usage; opening the
account picker is one tap.

**Full entry**: multi-posting, costs `{}`, prices `@`/`@@`, totals, metadata, tags,
links, flags. Postings show a running imbalance indicator; the app never silently
balances a transaction; it shows the residual and offers to add a posting.

**All directive types** have editors: `open` and `close` on the Accounts page, and `commodity`,
`price`, `balance`, `pad`, `event`, `note`, `document`, `query`, `custom` in the entry form's
Directives tab. Unknown/custom directives are editable as raw text and are never rewritten.

**Completion** is derived from the ledger itself (accounts, payees, narrations,
commodities, tags, links), not from a parallel database that could drift.

**Templates and recent values** prefill fields but never alter accounting semantics
(no auto-rounding, no currency substitution, no implicit account creation without the
`open` directive being written). A share rule fills in an account the same way: only when the ledger has it open, it is named in the form, and nothing is saved until the person saves.
A template's reminder works the same way: it only brings the entry up on its day, filled in from the template, and nothing is saved until the person saves. Due entries are listed at the top of Home, one row per template, so a reminder is never only a notification.
Making a layout shows how each marked part is read, in its row. A Next or Save that cannot go on stays pressable and says why, and brings the reason into view; nothing is called wrong before the person has done something.

A bank text or app notification that one of the person's layouts reads (Expert edition, both switched on by the person) follows the same rule: it waits under Ready to add at the top of Home (one entry with Add and Dismiss, several as a count with Show all, which opens a full-screen list of them, each with Add and Dismiss), so a refused notification loses nothing. One notice says so, with no amount or name and nothing on the lock screen. Add opens the form filled in from the layout and the share rules, in that entry's own ledger; nothing is saved until the person saves.

**Before writing**, guided entry shows the exact Beancount text that will be inserted,
with the target file and line. For destructive or broad changes this preview is
mandatory, not optional.

**Undo** restores a durable snapshot, with a clear description of what will be reverted.

**Feedback after an action** comes in two places and never as a toast. Work on the page the person is
looking at answers beside the control that asked, in a status line, where it cannot be scrolled out of
sight (the entry form, Backup, Mirror, and an account being opened). A ledger write that can be undone also
puts "Opened Assets:Bank. Undo" in the bar over the screen, for entries, accounts opened or closed, and
deletes. While the entry form is open the bar waits, because the form says "Saved." itself; the offer
shows when the form closes. A toast cannot carry Undo, cannot be placed above the keyboard and has a fixed
display time, so the app uses none.

A short **haptic** buzz goes with two outcomes the person may not be looking at: a ledger write that landed
(when the Undo offer appears) and one that was refused ("Not saved"), and with the scanner's automatic
shutter. It goes through the system's own haptic feedback, so the person's touch-feedback setting is the
switch, the app needs no vibration permission, and there is none on Android 10, which lacks the effects.
Android 13 and later show their own "Copied" confirmation, so the app's own clipboard message is shown only
before that.
Choice rows and switches also give a light tick on Android 14 and later.

---

## 5. Raw editor

Syntax highlighting, search, account/payee completion, formatting (aligned amounts,
opt-in), wavy red underlines under lines Beancount cannot read (Beancount reports lines, not columns, so the whole line is marked, as in Fava), large-file
handling, and drafts persisted on `onStop`. An open file and a finished message last one visit: leaving
the page, or 30 minutes away from the app, ends it. A file with unsaved typing stays open over the
absence, and closing it keeps the typing as a draft.

Save is refused when the on-disk hash changed since open: the editor says it was not saved and keeps the typed
text. A side-by-side diff is designed, not built.
Save asks first when the edit adds lines Beancount cannot read: **Save anyway** keeps the text and the errors stay marked, **Show the error** goes to the first one. A file that already had errors saves without asking. A guided change (the entry form, editing or deleting an entry, a directive from
the Add form, opening an account or changing its details, refiling a document) that would add errors to the ledger raises a dialog that says how many, lists the first few
as the ledger reports them, and says nothing has been saved: **Don't save** (the first button, and what
Back does) leaves the ledger as it was and the form as typed; **Save anyway** makes the change with the
errors kept, and Undo can take it back.

---

## 6. Accessibility (release-blocking)

- TalkBack semantics on every interactive element; amounts announced with currency and
  sign in words (e.g. "minus 42 dollars 30 cents"), not just a symbol.
- **No color-only financial indicators**: negative/positive amounts always carry a sign
  and, where meaningful, an icon or label.
- 200% font scaling without truncation or overlap; layouts reflow rather than clip.
- Minimum 48dp touch targets; visible focus indicators; full keyboard/D-pad navigation
  (hardware keyboards on tablets and Chromebooks are a real use case for entry).
- Contrast meets WCAG AA in both themes, including inside the Fava WebView theme.
- Content descriptions on charts, plus a data-table fallback for every chart.
- Localization-ready from day one: no concatenated strings, plurals via resources, RTL
  layouts, locale-aware dates and number formatting; **Beancount file content is
  always written in Beancount's own canonical format regardless of locale.**

Each account field in the entry form ends in a button that opens Accounts over the form, ready to type and dated
by the entry; after saving, **Use it in your entry** fills the field that asked. Back fills nothing. Choosing an
account that already exists is what the field's suggestions are for.

---

## 7. Responsive layout

| Width | Layout |
|---|---|
| Compact (< 600dp) | Bottom nav, single pane, FAB quick-add |
| Medium (600–840dp) | Navigation rail, single pane |
| Expanded (840dp and up) | Labelled side rail; Journal list beside the open entry, More's menu beside its page, Files beside the editor |

Rotation and window resizing never lose editor state (drafts persist).

Every page (a More section, an entry, the entry form) opens over the whole window, navigation bar included,
and grows from what was pressed, which turns into the page. The Back gesture only stirs it on a short pull, then plays the leaving by itself, and pulling back undoes that;
Back and the arrow play the same move.
The setup steps are one path, so they turn in from the side instead, and Back turns them back.
The tabs slide sideways, and Back runs that slide in reverse. A swipe moves nothing for its first 32dp. In the introduction and new features pages it
draws the pages back one at a time, and leaving setup for another ledger uncovers the app. From 840dp up, More's sections and the Journal's entry stay beside
their lists instead. A changed entry form holds still and asks first, and nothing moves with motion off.

---

## 8. Widgets

Three widgets: **account balance**, **net worth / selected metric**, **quick add**.

An income/expense-for-a-period widget was built and removed: two figures in one small
box read as neither, and the same numbers belong on the home surface where there is room to
label them. `WidgetSnapshot` still carries them for that reason.

The balance widget names the account it is showing. Which account is a deterministic default
assets first, then alphabetically, because choosing it per widget needs a configuration
activity that does not exist yet.

Behaviour rules:

- Net worth stands on the accent ground, as its cover on Home does; a balance stays on paper. With room, the
  figure is one larger line and net worth is double-ruled.
- Read exclusively from the compact native cache written after a successful parse.
  **A widget never starts the Fava server.**
- Show a last-updated timestamp, and a distinct stale or error state, and never a plausible
  but outdated number presented as current.
- Amounts can be redacted (configurable, and automatically on the lock screen where the
  platform indicates it).
- Deep links carry the project id and target screen and are validated before use.
- Refresh respects Android background limits and update throttling; updates are
  opportunistic, triggered after app-side writes rather than on a timer.

---

## 9. Onboarding

No account, no network. The first run is a welcome page, three introduction pages, a page of ways in, and three steps.

**Welcome.** What the app runs and what it is for: one example entry on ruled paper, ending in the in-balance
stamp, a line on Beancount and Fava running on the device, then
six plain facts, each one something the app does: the ledger at a glance, working on it with the entry
form, plain text files, attached documents, Fava's dashboard and plugins, and no third-party servers. That
the app runs Beancount and Fava is said here once and then taken as read. A setup left half done offers to
pick up where it was. **I already keep a Beancount ledger** goes straight to the ways in, and **Introduction to
plain-text accounting** opens the introduction.

**Introduction.** Three plain pages after the welcome: double-entry accounting (an entry adds up to zero,
what it gives over simple tracking, five kinds of account, and a link to learn more), plain-text
double-entry accounting (what Beancount and Fava are, why plain text and Python tooling are versatile,
links to plaintextaccounting.org and the project documentation), and your first ledger (the files, the
everyday screens against Reports, a server of your own, and where the files live). Each has **Skip to
setup**, and Back steps one page back. The pages also turn with a finger, and a mark for each shows which is
open. The page being read is kept across rotation and a killed process
but is not part of the setup draft, so reading it never counts as a setup in progress. The same three
pages open from About, under **Beancount and Fava**.

**Ways in.** Name the ledger and either **Set it up** (the three steps) or **Create with
defaults** (the device's currency, a short list of everyday accounts, the usual checks).
**Choose your main Beancount file** imports a ledger that already exists: any file name, and the files it
links to come with it in the same folders, after a preview of exactly which files, in a sheet with Import or Cancel. Closing the
sheet any other way is Cancel.
**Restore a backup (.bcaz)** restores one made by the app. The Trash is listed
here when there are no projects, so deleting the only project is never a one-way door.

**Step 1, basics.** Name, main currency (suggested from the device's region), other currencies,
the day the books begin (the first of the month by default), the language and number format
(suggested from the device), the financial year end (31 December), and a Precision group: decimal
places and tolerance for all currencies and for each one, plus what kind of commodity a code that
is not a currency is. Language and year end are also asked on the page before, so even "Create
with defaults" asks them. *Fine-tune* holds the booking method, the page Reports open on, which
other currencies reports also total in, and five optional checks. Each check is a Beancount
plugin; each switch has its explanation under it, in the same style as every other field. All are on
except "every account must be used", which would report every account not yet used as an error.

**Step 2, accounts.** A checklist of common accounts. One switch makes every account use the main
currency (so Beancount refuses a stray currency); with it off, each account takes its own list.
`Equity:Opening-Balances` is always kept. At least one Assets account is required. A custom
account is typed under a root, tidied to a valid name as you type, and refused with the reason
when it is not valid.

**Step 3, get set.** Optional opening balances (written as a `pad` and a `balance` on the day
before the books begin, so the figure is checked and can be corrected by editing one line),
appearance, the notification permission, in the Expert edition the battery permission for background installs, and a folder for a mirror copy.

**Finish.** The ledger is written into a staging folder, read by Beancount, and only then put in
place; a failure leaves nothing behind and offers to try again or create with defaults. Success
offers *Add your first entry* or *Go to Home*, at the foot of the page at once. What Beancount found is
added when it has read the ledger, and the in-balance stamp lands only if it found no errors; neither
moves anything already on the page.

The answers are saved to a small file in app storage after every change, so rotation and a killed
process lose nothing. The file is deleted when the ledger exists, since it can hold opening
balances.

**Connect to my Fava server** is a card on the ways-in page, with the address, user name and password.
Remote mode works beside a local ledger (documents, backups and the mirror stay on the phone), so
connecting there saves the server and the person then sets up or imports a ledger. It can also be
done later under More, Remote.

### Accounts

More, then Accounts, opens with **Open an account**: the form for a new account, folded away once an
account is open (what was typed stays until the account is opened, and a refusal is said under the button).
Then a search box, then the
open accounts by kind (Assets, Liabilities, Equity, Income, Expenses) with their balance and any
currency restriction, then the closed accounts. Each of those groups opens and closes with a tap on its
heading, which says how many accounts it holds and whether it is open; they start open, the choice is kept
for the project while the app runs (not as a setting), and a search shows every group that has a match
without forgetting which the person closed. A new account can carry
any number of details (name and value pairs, written as metadata under the `open` line; a value
that starts with a zero stays text, so an account number is not changed). An empty account can be
closed, on a date the person picks, after a confirmation. Both write to the file chosen for accounts under More → Entry files (`files/accounts.beancount` by default),
after the include line is approved if the ledger does not read it yet. Tapping an account opens its details to
change, add or remove; only the lines that changed are rewritten in the `open` directive, so its
spacing and comments stay as written. The entry form's Directives tab does not open or close
accounts.

In the entry form, an account the ledger has not opened shows an *Open <account>* button beside
the problem; it opens the account on the entry's date without leaving the form or losing what was
typed.

---

## 10. Support, not entitlement

Nothing is locked, so there is no Contribute screen, no lock, no trial card and no countdown.
The Expert edition shows one notice on Home after a week of use -- "Beanbook is free", with
*Support on Ko-fi* and *No thanks* -- and never again once either is pressed. The Play edition
shows no donation notice or link (Play Payments policy); it describes the Expert edition at the
top of More. Never a modal interruption mid-task, and never a dark pattern.

## 11. What's new

After an update, the first time Home is shown, a sheet from the bottom of the screen lists what changed:
the newest release open, older ones folded, each as a version and a date. The text is `CHANGELOG.md`,
copied into the app when it is built, with the references to pull requests and issues taken out, so
the sheet shows no link and needs no network. The Play build is made without the entries that begin
"Expert edition:", and the Expert build shows them with an "Expert" label.

It shows once for each version and is closed by Close, the scrim, a swipe down or Back. It is only ever
hosted by Home, which is composed only when it is the page in front and no entry is being added, so it
never opens over the entry form, the first-run setup, a restore or a passphrase prompt. If the support
notice is also due, it waits for the next launch. A first install records the version and shows nothing:
the introduction on the first run is for new people. A version no newer than the one recorded (a
downgrade, or the same one again) shows nothing and never lowers the record. The record is one line in
`state/whats-new`; it is not in a backup or a mirror. **What's new** in About opens the same sheet at any time.

### New features page

After What's new, a release `x.y.0` may show one more screen: its new features. It is full screen. The first page is a
cover: the version rolling on from the last one seen, and a row for every feature that jumps straight to it. Each
feature then has its own page: a hero on ruled paper that performs the feature once, from the problem to the answer,
using the app's own components and invented values; the title and a one-line hook; two or three numbered steps under
**Try it**, each inking in as the hero performs it; and a **Good to know** note behind the margin rule that carries
what must not be missed. A feature may offer a button named for the page it lives on.

Every page has **Skip** at the top end, beside the page marks and never over them, and Back and Next below. The
hero plays once when its page settles and holds still, because the app does not loop motion; with animation off it
stands on the frame that explains the most. It is shown once: it needs the installed version to be in the page's
minor line and the last version shown to be older than the page, so a patch update inside the line, a downgrade,
the same version again or a fresh install shows nothing, while skipping from 1.0.8 to 1.1.2 still shows the 1.1
page. System Back steps one page back and closes from the cover. The app ships only the current minor's page, and
a release with nothing to show leaves it out. **New in 1.1** in About, under What's new, opens the page again at
any time; it does not change the record.

## 12. Tour

After setting up a ledger, a short tour explains each part of the app: the main pages, adding an entry, the
sections of More, and where the guide is. It is a sheet from the bottom like What's new, one page at a time.
The text scrolls and the buttons stay in place, so Skip, Back and Next stay in reach at any text size.

**Skip tour** is on every page. Back, a tap outside the sheet and a swipe down also skip it; paging back is the
separate **Back** button, so Back does not step to the previous page here. Skipping, finishing and any other
way of closing all record it as seen. The tour can be taken again from **Take the tour** in More, under This
app, and that replay records nothing.

The pages are written against what the app does now, so a change to a part of More or a main page updates the
tour's text in the same pull request.

It is due only after a ledger has been set up (both buttons on the Finish page), so an update never shows it.
Like What's new it is hosted by Home alone, and if both are due the tour goes first. The notification question
waits until it closes. The record is one line, `due` or `seen`, in `state/tour`; it is not in a backup or a
mirror.
