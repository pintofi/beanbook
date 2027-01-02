# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.2.0] - 2027-01-02

### Added

- Scheduled backups skip unchanged ledgers, include templates and layouts, and tell you when they keep failing; a backup can be checked without restoring it. ([#775])
- Backups to keep: choose how many scheduled backups of each ledger stay in the folder, any number up to 100. ([#772], [#775])
- Rules, layouts and bank senders each have a switch and a menu to edit or delete, and leaving a half-made layout asks first. ([#783])
- Switching app notifications off and on again now asks for Notification access, instead of reading nothing. ([#783])
- **New layout** makes a bank message layout from a pasted message, or in the Expert edition from a notification that is showing. ([#776])
- Long pages show a scroll bar, and the Journal and entry search get a handle to drag through months. ([#786])

### Changed

- Help opens the user guide on the Wiki. ([#778])
- Buttons that remove, discard or delete are filled red, and deleting a share rule or a bank message layout asks first. ([#777])
- Deleting an entry asks in a pop-up instead of at the foot of the page. ([#777])
- The Backup page writes dates and file counts in words you would use. ([#775])
- Clearer icons, headings and wording across several pages, and large text no longer cuts off the ledger name line. ([#781])
- The Save button on the entry forms has the same space above and below. ([#781])
- Choosing apps is a full page that saves on Done, adding a bank text sender opens a sheet, and the layout builder moves as other pages do. ([#783])
- With dynamic colour on, the whole app takes the wallpaper's colours, and cards stand off the page more clearly. ([#782])
- Light mode has a neutral grey page, and dialogs, buttons and search fields no longer blend into what is behind them. ([#782])
- Going back after changing the theme no longer animates in the old colours. ([#782])
- The file picker's menu shows its whole shadow. ([#782])
- A change of theme or colour fades across the screen, and the Appearance preview follows every setting. ([#782])
- Going back from search shrinks it into its pill instead of squeezing it. ([#789])
- Mirror no longer copies the plugins folder out, brings it in or deletes it. ([#792])
- Mirror asks before bringing in code, or changes to include, plugin, option, document or Fava settings lines. ([#792])
- Mirror says when the folder's side of a conflict is code or points at files. ([#792])
- A scheduled backup of an unchanged ledger finishes much sooner, and an encrypted backup is quicker to open for a restore. ([#792])
- Bank message layouts read dates with month names or without a year, and more amount formats, and say what they cannot read. ([#793])
- An imported or restored ledger opens with its plugins, extensions and import settings off until you allow them. ([#794])

### Fixed

- Scheduled backups cover every ledger, the switch stays on, and a new backup is no longer lost if removing old ones fails. ([#769])
- A bank message stays in Ready to add when an unsaved entry is in the way. ([#780])
- The Journal no longer words some of the errors as all of them. ([#780])
- A one-time code on the line after its code word is recognised. ([#780])
- A share rule still matches when a bank message layout has read the message. ([#780])
- Balances groups can be folded while a period, tag or payee filter is on. ([#785])
- A period filter no longer lists Fava's opening balances as entries of the month before; they show under Opening balances with Other flags. Search groups its results by month. ([#784])
- On Android 10, saving an incomplete entry now scrolls the error into view. ([#790])
- Restoring a backup no longer lets Mirror delete newer files from your folder; Mirror is turned off after a restore. ([#792])
- Share on Wi-Fi with editing checks saved text the way Beancount reads it before accepting it. ([#792])
- The query page can no longer write to files. ([#792])
- Entries saved to a server keep their cost, price and posting metadata; an entry a server cannot keep whole is not sent. ([#792])
- After a failed send, the app says where the entry is kept and that the server may already have it. ([#792])
- Adding an entry no longer changes bytes already in the file that are not UTF-8, and keeps Windows line endings. ([#792])
- Undo can no longer take back a different change than the one offered, or call the ledger unreadable when it only could not be checked. ([#792])
- Deleting several journal entries only removes them where they still are. ([#792])
- TalkBack reads each Mirror conflict button as the words on it. ([#792])
- The engine starts again at once after Android ends its process. ([#792])
- Files you name *.tmp, *.part or *.restore are no longer deleted when a ledger opens, or left out of backups and the mirror. ([#792])
- Mirror reports a file it cannot open and carries on with the others. ([#792])
- A wrong passphrase or a damaged backup no longer leaves a decrypted copy in the app's private cache. ([#792])
- A scheduled backup is written when only the main file choice changed. ([#792])
- The query page no longer opens other files. ([#794])
- A shared browser can no longer run a ledger's importers or read folders that only look like its document folders. ([#794])
- A Fava extension that fails to load is reported again. ([#794])

## [1.1.2] - 2026-12-29

### Added

- GitHub prereleases of the Expert edition, built from new changes between releases. ([#760])
- A button or row turns into the page it opens, and Back turns the page into it again. ([#755])
- Setup steps turn in from the side, and Back turns them back under your finger. ([#756])
- Fine-tune in setup opens and closes its section smoothly. ([#756])
- Back only stirs on a short pull, then finishes by itself; pulling back undoes it. ([#757])
- Account fields in the entry form have a button that opens a new account and brings it back to the field. ([#751])

### Changed

- The website is easier to read and use on a phone, its privacy and plugin text matches the app, and Support is now called Donate. ([#767])
- The first page no longer offers “I run Fava on a server” as a separate choice; it led to the same page. ([#759])
- On right-to-left devices the help, list and new note icons are mirrored. ([#732])

### Fixed

- The Undo bar sits above the buttons at the foot of a screen instead of covering them. ([#765])
- Closing the app on the last setup page no longer leaves the new ledger out of sight. ([#761])
- Files, the scanner, page review and crop, the introduction and setup open the way other pages do, and Back reverses it. ([#753])
- Going back to another tab plays the tab change in reverse, and a brush of the screen edge no longer moves the page. ([#753])
- The Back gesture follows your finger through the introduction and new features pages, and out of adding a ledger. ([#753])
- A discarded new entry no longer comes back the next time you open the form. ([#754])
- The remove buttons in the entry form sit level with their fields. ([#754])
- Saving from Fava no longer fails with "HTTP 500", and the other screens show the change. ([#758])
- A new ledger can no longer take over a deleted ledger's mirror folder when the phone's storage is full. ([#734])
- Closing a file just as its save finishes no longer loses what you typed during the save. ([#736])
- Share on Wi-Fi with “Can edit” no longer sometimes turns read only and signs everyone out as it starts. ([#740])
- Find in file scrolls to the match. ([#741])
- Sharing on Wi-Fi starts again when the network comes back with the same address. ([#742])
- After Undo, an open file shows the restored text. ([#743])
- Groups open smoothly from their heading, and Balances branches now animate. ([#747])
- Pages open over the whole window, and Back closes each the way it opened. ([#748])
- More has the same top bar as the other tabs. ([#748])
- Full-screen viewers and editors open like other pages and follow the Back gesture. ([#749])
- The balance widget shows its accounts when another app draws it inside its own widget. ([#746])

## [1.1.1] - 2026-12-25

### Changed

- The setup language field has a help button that lists the codes, and field examples are plainer. ([#727])
- Text fields, buttons, chips and progress bars have the Material 3 Expressive look, with fewer tick marks. ([#727])
- The Back gesture shows the previous page under your finger as you pull. ([#727])
- An open file and a finished message no longer wait for you after you leave the page. ([#727])
- A second long press in the Journal selects the range of entries. ([#727])
- The opening screen and widget setup follow the app's theme, and widgets show Market value in full. ([#727])
- On wide screens Reports uses the full width, without the separate report list. ([#727])
- Saving on a large ledger is faster: the save check, the reload and Reports share one parse. ([#722])
- The download is about 1 MB smaller: files the app never opens are left out. ([#715])
- Wide screens show More beside the open page, Balances has its own search, and menus, breadcrumbs and Appearance are tidier. ([#711])
- New entry keeps rarer extras under More details; reminders, share rules and account details open as sheets. ([#711])
- The Journal's search row tucks away as you scroll, and an empty search offers a button to undo it. ([#711])
- Wide screens get a labelled side rail and show a Journal entry beside the list. ([#711])
- Documents and the scanner: Attach a file is in the Scan button's menu, each document has its own menu, and the scanner has one toolbar. ([#710])
- More and its pages show the open ledger, backup, mirror and sharing state first, with rarer actions in menus. ([#710])
- First run, the import preview, loading, undo and the Home screen widgets have a new look. ([#710])
- In Files, New file and New folder are behind one add button at the bottom. ([#709])
- The Save button says which file it writes to, and Select all in the Journal leaves generated entries alone. ([#708])
- Filters have one-tap periods and a Done button that stays in view; Appearance previews at the top; widgets take the system's corners. ([#707])
- Home's "Needs attention" box is tinted, and its error line reads correctly for one error. ([#705])
- Save entry is a split button; its arrow picks the file to save to. ([#706])
- Picking Journal entries shows a floating bar with Select all and Delete. ([#703])
- The ledger switcher is a tonal pill, and the scanner's marks follow your colour. ([#704])
- In Balances, a line under each account shows its share of the account above it. ([#700])
- The New entry button shrinks to its icon while you scroll instead of hiding, and switches show a check when on. ([#701])
- An entry's page has a larger title and a floating bar with Clone, Edit and Delete. ([#699], [#727])
- The startup screen is the app's paper with its mark, on Android 12 and later. ([#700])
- Choice rows and switches give a light tick on Android 14 and later. ([#697])
- Quiet actions such as Tag, Install and Create with defaults are tonal buttons. ([#698])
- Filter and choice chips take Material's newer shape and are more compact. ([#696])
- Buttons change shape while you press them, and are a little narrower. ([#695])
- The Journal groups entries under month headings that stay in view as you scroll. ([#693])
- The bottom bar and side rail mark the current page with a pill behind its icon. ([#694])
- The Journal keeps its place when you close an entry, and a pending row on Home opens that entry. ([#692])
- Home opens on a coloured card holding net worth and its Units, At cost and Market value choice, with income and expenses as two tiles under it. ([#690])
- Large ledgers open a little faster, and typing in the Journal search no longer stutters on them. ([#691])
- A new look for type, shape and colour: larger headings and headline figures, rounder buttons, fields and groups, and clearer field borders. ([#689])

### Fixed

- Opening a file no longer leaves a false unsaved draft, and typing during a save is kept. ([#727])
- Right-to-left layouts align amounts in Balances and the Journal. ([#727])
- The file editor completes after an account name with non-English letters. ([#725])
- A Mirror sync no longer overwrites or removes a file changed in your folder while it runs. ([#723])
- On a right-to-left device, amounts and section rules are drawn in the right place. ([#721])
- A plugin installed from a file is no longer left out as changed after its first use. ([#718])
- Mirroring no longer carries a trashed ledger's folder over to a new ledger, or overwrites an edit made while a sync was bringing a file in. ([#714])
- Saving now checks the ledger with your installed plugins, so a plugin's accounts no longer block a save and its rules apply at once, whichever ledger you save to. ([#712], [#713])
- The buttons after setting up a ledger no longer move when its summary appears. ([#697])
- At large text sizes, the search box on Home and Journal keeps its width and Filters moves below it. ([#684])

## [1.1.0] - 2026-12-19

### Added

- Making a layout from a shared bank message: pick a mark (amount, payee, date, changes each time), tap the parts of the message it covers, name it, and the next message like it arrives with its amount, payee and date filled in. A layout reads a one-digit day and a changing part such as a masked account or a time, can be edited, and is listed in More → Entry files. ([#659], [#671], [#673], [#675])
- Expert edition: Beanbook can read bank texts from senders you list (a name or a number) and notifications from banking apps you choose. A message a layout fits waits under Ready to add on Home, as a count with Show all when several wait, and the notice shows no amount. ([#662], [#663], [#671], [#677], [#681])
- Expert edition: before Android asks for text or notification access, Beanbook explains what it reads, what it keeps and how to stop, and a text from a sender you did not list is dropped before it is read. ([#672])
- After an update to a new feature release, a full-screen page shows what is new, and About has a "New in 1.1" row to see it again. ([#665], [#666])
- Bank message layouts are included in backups and come back on restore. ([#660])
- Filters has a period picker (day, range, week, month or year) and a payee filter, and the search box sits beside Filters again. ([#653])
- A folder in Files can be renamed or moved with its contents. ([#651])
- A Python file in Files can be run as a script from its menu. ([#648])
- Home's "This year" follows the ledger's fiscal year end. ([#647])
- A PDF or picture in Files opens in the document viewer. ([#646])
- Files can be sorted by name, date or size, with folders first or mixed in. ([#645])
- Files can search every text file in the ledger folder and open a result at its line. ([#644])
- Files can add an include line for a Beancount file the ledger does not read. ([#643])
- Opening a ledger removes the leftovers Beanbook or Beancount made in its folder. ([#635])
- Files renames, moves, copies and shares a file. ([#634])
- Files makes new files and folders and deletes them; a deleted file stays in a 30-day trash. ([#633])
- Files is now a file explorer for the whole ledger folder, with folders, labels for what the ledger reads and what is mirrored, and editing for any text file. ([#627])
- Plugins: an updated package keeps its earlier version, and Go back under it puts that one back alone. ([#618])
- The editor's find bar can replace one match or all, match whole words or a regular expression, and jump to a line. ([#608])
- The file editor underlines lines Beancount cannot read with a red wave and says why, and Save asks first when an edit adds errors. ([#606])
- Diagnostics: hold a line to select several, then copy or share them; a notice appears after a crash. ([#603])
- The file editor suggests accounts, payees, tags, links, currencies and directives as you type, following Fava's rules. ([#605])
- The file editor has a find bar: match count, next and previous, and match case. ([#595])
- Each package with an update has its own Update button in Plugins, beside Update packages for all of them. ([#598])
- A short tour of the app, shown once after setup, explains each part. ([#591])
- Expert edition: Plugins can install plugin updates and package updates by themselves, each behind its own switch and a confirmation. ([#615])
- Expert edition: Plugins can check for newer plugins and packages on its own, daily, weekly or monthly, and post a notice. ([#593])
- Diagnostics shows each line with its time, a marked level and tag, and can search, filter by level, copy one line and show Android's own record. ([#594])
- A Help button at the top of most screens opens the guide page for that screen. ([#585])
- A Help row in More opens the user guide on GitHub. ([#570])
- A template with a reminder posts one notice on the day, which opens the entry; the hours it may come between can be changed. The lock screen never shows a name or amount. ([#564])
- Templates can be managed from More → Entry files, with their reminders, rename and delete. ([#563])
- A template can remind you every month, every few months or years, or every so many days or weeks; due entries show on Home and open the form filled in, and nothing is saved until you press Save. ([#562])
- A shared message's form has a Make a rule button, and the entry form's extra buttons each have their own icon. ([#560])
- A rule you write, such as text containing "Zomato" going to Expenses:Food, fills in the account of a shared message and is named in the form. Rules are kept per project and can be switched off. ([#283])
- An attached photo has a Tidy as a scan button that crops it to the page and lets you pick how it is drawn. ([#556])
- Sharing a photo or PDF from another app opens a new entry with the file attached, and asks which project when you have more than one. ([#553])

### Changed

- Expert edition: Google Play Protect can block installing the APK from a file, because the app can read texts and notifications; the install guide gives the steps. ([#674])
- The mirror now follows every save, Undo and script run without waiting for the app to be opened again, and says why when it does not run. ([#625])
- The introduction explains each of the five kinds of account in one line. ([#630])
- The app says ledger everywhere it used to say project, including More, Ledgers. ([#571])
- Setting up a new ledger always asks the language and financial year end, and sets decimal places and tolerance for each currency. ([#639])
- A new ledger keeps accounts, commodities, documents and prices under `files/`, with fuller options and plugins in its main file. ([#638])
- The welcome page lists what Beanbook does for a Beancount ledger, and the introduction for newcomers is three pages: double-entry accounting, plain-text accounting, and your first ledger. ([#610])
- Typing in a long file in the editor is faster, and the draft is saved a moment after you stop typing. ([#601])
- Importing a ledger asks for your main file, and the folder question lists the `include` lines it needs to read. ([#552])

### Fixed

- The mirror now sends what a script wrote even when a pass was already running, and Files marks a file Mirrored only when it matches the folder. ([#632])
- Files no longer opens a ledger file that is not UTF-8 for editing, and a file with CRLF line endings keeps them. ([#631])
- A mirror conflict now keeps one copy of the folder's file instead of a new one on every pass, and choosing another mirror folder starts fresh. ([#626])
- The package update check no longer fails when one fetched package is gone upstream, and skips withdrawn releases. ([#619])
- Tapping the plugin updates notice after the app was closed checks again, so the updates are listed. ([#617])
- After an update, the one-time support notice waits for the next launch instead of appearing right after What's new. ([#664])
- A file that fails during a mirror pass no longer stops the others, and Files updates when the pass ends. ([#642])
- A `currency-column` of 0 in the ledger now means amounts are written with one space, not lined up. ([#636])
- New documents are filed in the folder the ledger names with `option "documents"`, not always in `documents/`. ([#637])
- The diagnostic log now removes `access_token`, `client_secret` and similar values, a bare Bearer token and signed-URL parts. ([#603])
- Updating fava-portfolio-returns no longer fails on a missing SciPy, for this release and for later ones that keep the same file. ([#600])
- A plugin update that is stopped before it has loaded is undone, and two installs can no longer run at once. ([#592])
- A plugin update that does not load, and other failed actions, now open in a dialog with the reason instead of a note far down the screen. ([#590])
- The What's new sheet no longer shows empty brackets where an entry named an issue. ([#554])

## [1.0.8] - 2026-12-10

### Added
- The Beancount and Fava introduction pages explain more and each ends with a Read more button that opens the project's own pages in your browser. ([#540], [#543])
- The page after creating or importing a ledger says what Beancount found: files, entries, accounts and errors. ([#541])
- Sharing plain text from another app opens a new entry with the text as its description, fills in a date or amount only when the text names exactly one, and asks which project when you have more than one. ([#493], [#496], [#497], [#498], [#499])
- A Quick Settings tile, "New entry", opens the entry form; add it from the Quick Settings edit panel ([#24]).
- Long-pressing the Beanbook icon on the home screen offers "Add a new entry", which opens the entry form ([#492]).
- An entry you are typing is kept, so switching to another app and having Android end Beanbook does not lose it; the form opens again with "Picked up where you left off" and a Discard button. ([#491], [#500])
- The entry forms have a "Save to" choice: any file your ledger reads, or a new file you name, which Beanbook includes from the main file after you approve the line. ([#489])
- More has an Entry files page, where each kind of entry (transaction, balance, note and the rest) and the accounts you open or close get the file they are saved to by default, per project. The choice comes back with a backup. ([#490])

### Changed
- The add-entry tile and launcher shortcut ask which project the entry goes to when you have more than one. ([#546])
- The Shared text line, the Picked up where you left off line and the message under a plugin's actions now sit in boxes like the app's other messages. ([#545])
- The welcome page offers three ways in as rows: new to plain-text accounting, already keeping a ledger, and running Fava on a server. ([#542])

### Fixed
- Asking for a new entry from the launcher shortcut or a share no longer resets a form that is open. ([#493])
- Reading a ledger file to import shows the same moving banner as the import that follows, and the banner says Importing while files are copied. With animation off its bar holds still. ([#539])
- Exporting a copy of a project that stops part-way now says how many files were written, instead of "Nothing was exported" ([#503]).
- A file that a Fava extension's config names, such as `files/beangrow.pbtxt`, is now mirrored and imported with the ledger. ([#488])

## [1.0.7] - 2026-12-05

### Added
- Opening or closing an account offers Undo, and a saved or refused change gives a short vibration if your phone's touch feedback is on. ([#470])
- After an update, a What's new sheet lists the changes in each version, and About opens it any time. ([#464])
- The first run has two short pages on Beancount and Fava before setup, with Skip to setup, and they can be reopened from About. ([#461])

### Changed
- On the entry form, what is wrong is listed among the boxes instead of in the pinned bar, and a refused Save scrolls to it and reads it out; only the Save button stays pinned. ([#480])
- On the entry form the keyboard's Next key now walks from the date through payee and description to each posting's account and amount, and choosing an account suggestion moves on to its amount. ([#479])
- The entry form no longer says a field is wrong while you are still typing in it or before you reach it; pressing Save says everything that is wrong and writes nothing. ([#478])
- The count under the project name counts transactions, not every line of the ledger, and the setup heading "Reminders" is now "Notifications". ([#476])
- What's new has a header with the version and a count for each kind of change, a card with an icon for each kind, a New label for versions since your last update, and earlier versions folded. ([#471])
- The example entry on the Beancount page looks like the preview in the entry form. ([#471])

### Fixed
- The entry form said "Does not balance" twice, in two banners; it now says it once. ([#485])
- Opening an account from the Accounts page keeps what you typed if it is refused, and says why beside the button. ([#470])
- Android 13 and later no longer show the app's own clipboard message beside the system's. ([#470])
- The suggestion list under a field no longer covers the keyboard when the field is near the bottom of the screen. ([#468])
- The status-bar icon of Beanbook's notifications is larger and easier to recognise. ([#460])

## [1.0.6] - 2026-11-24

### Added
- Backup can include the app's own data, ticked item by item: entry templates, plugins, saved scripts, preferences, the project colour and the remote server address. ([#455])
- Home, Journal and Balances share one Filters sheet: period, text, tags and links, amount, and account. ([#442], [#456])
- Filters can leave entries out: `-#trip` drops a tag, a comma means or, and parentheses group. ([#442], [#448])

### Changed
- A new file or line in your ledger is made only after you approve it. ([#451])
- The entry form says when typed text is not something Beancount accepts. ([#450])
- The document scanner uses OpenCV 5.1.0. ([#445])

### Fixed
- Accounts with non-ASCII letters, such as `Expenses:Lebensmittel:Käse`, work in the entry form. ([#446], [#447])
- Mirror's recent activity lists a file again each time it is sent. ([#449])
- A saved script that disappears while the list is read no longer breaks the list. ([#453])

### Security
- A restored backup turns every plugin off until you turn it on, and a deleted project's templates go with it. ([#452])

## [1.0.5] - 2026-11-16

### Added
- Appearance has a **Reading** section: higher contrast, larger figures, compact rows, reduce motion, and how changes are marked. ([#427])
- Each project can take its colour from your wallpaper or from its own accent: Teal, Indigo, Plum, Ochre or Slate. ([#426], [#438])
- A project can be renamed from the Projects page; **Undo** brings the old name back, and the app restarts afterwards. ([#368])
- Expert edition: plugins can be checked for newer versions on PyPI or GitHub, then updated or replaced, with a way back to the earlier copy. ([#343])
- Expert edition: extra Python packages can be checked for updates, kept only if they load, and rolled back. ([#343])
- Share on Wi-Fi can allow editing, with a warning that the connection is not encrypted; changes use the app's own checked write. ([#388])

### Changed
- Small visual touches: heading ticks, icons in dialogs, and a fade when a message changes. ([#428])
- Errors, results and notes are shown in coloured boxes instead of bare text, and the import preview lists files with icons. ([#424])
- The mirror covers only the files of the project, looked up by path, instead of walking your whole folder. ([#369])
- Importing starts from the Beancount file you select, whatever it is called, and brings only the files it links to, keeping their names and folders. ([#369])
- A change that would add an error to your ledger now asks first: **Don't save**, or **Save anyway**, which Undo can take back. ([#411])
- The Accounts page starts with the form to open an account, then search, then collapsible groups by kind. ([#410])
- Saving an entry shows one working animation instead of two. ([#382])
- **Use last** fills in every amount of the last entry, not only the first. ([#383])

### Removed
- Importing from a .zip file or a whole folder; restoring a Beanbook backup (.bcaz) is unchanged. ([#369], [#421])

### Fixed
- Setup: **Select your Beancount file** on the first screen opens the picker straight away. ([#436])
- Mirror: choosing the main file's own subfolder as the mirror folder is refused before anything is copied, and Home boxes its "not counted" note. ([#434])
- A catalogue plugin is no longer lost if the app stops while it is being updated. ([#343])
- Saves from Fava's file editor, entry edit and add form use the app's checked write, with Undo. ([#388])
- Share on Wi-Fi opens by the phone's network name as well as its address, and says the shared page is for reading. ([#387])
- Reports no longer shows "Web page not available" after the engine restarts. ([#381])
- A script offered while another is starting is refused with a message that stays on screen. ([#379])

## [1.0.4] - 2026-11-07

### Added
- The Accounts page has a search box: type words and only the accounts whose name has all of them stay listed, closed accounts included. ([#314])
- On the Accounts page, the details of an account now include the currencies it allows: add, change or clear them. Only the currency list on its open line is rewritten, in the same single save as any other detail you changed. ([#315])

### Changed
- The widgets take their colours from the system palette when dynamic colour is on (paper, text, the basis row and the accent, as the app does), and on Android 14 and later they follow a change of the system's light or dark setting without waiting for a redraw. ([#357])
- On the entry form, the flag is one choice of Cleared (`*`), Pending (`!`) or Other, and Other opens a field for any flag Beancount takes (one capital letter, or one of `& # ? %`), refusing the rest with a reason. An entry that carries another flag, such as `P`, can now be edited, saved and cloned from the form, and a template keeps its flag when it is applied. ([#361])
- The Journal's Errors, Pending and Other flags filters are one choice: choosing one replaces the last, and choosing it again shows every entry. Flags are named as Beancount does: `*` is Cleared, `!` is Pending, and any other character is an Other flag, replacing "Flagged" across the app. ([#350])
- A Beanbook backup (.bcaz) can be restored from the first-run setup and from the Projects page: it comes back as a new project, and an encrypted one asks for its passphrase. Import zip no longer reads a backup as a ledger. ([#342], [#354])
- Work in progress, such as Saving, Writing or Unlinking, shows as a banner with a larger loading indicator and a moving bar, instead of a small spinner beside small text. ([#339])
- The plugin catalogue in the app no longer lists the two entries that cannot work on a phone (autobean.truelayer and fava-classy-portfolio). The catalogue file and docs/plugin-compatibility.md still record them. ([#340])
- The accounts the entry form suggests follow Fava's: the ones you post to most and most recently come first (a posting from a year ago counts half), the ones used with the payee you typed come ahead of those, typed letters match in order and not only as one piece, and an account that has been closed is still offered, and accepted, for an entry dated up to the day it closed. ([#313])
- Opening or closing an account is always written to files/accounts.beancount. If your ledger does not read that file yet (one brought in from elsewhere, with its accounts in the main file), Beanbook shows the one include line it needs and adds it only after you agree, then finishes the save. Accounts already opened in your ledger stay where they are. ([#318])
- On the entry form, templates saved with Save as template are listed in alphabetical order, in one Templates button that opens the list whether there is one template or many, showing who is paid and the first account of each, with a search box once there are more than eight, and a way to rename or delete each one there. Before, every template was in one row that had to be scrolled sideways. ([#317], [#337])

### Fixed
- In Mirror, choosing a side of a conflict works when the file was deleted: Keep the folder's deletes the file here (through the write protocol, so Undo puts it back), and putting it back or deleting it from the folder are offered too. A record of a file gone from both sides is dropped, so a file that arrives later is no longer removed from the folder as if it had been deleted. ([#341])
- The Balances widget on Android 12 and newer shows the basis you tapped, and its rows are updated in the same step: the list of accounts travels in the update, where a service-backed list made the system hand the launcher only a notice, which the Microsoft Launcher acted on late or not at all. ([#358])
- Tapping Unlink on the Organize page says at once that it is unlinking, instead of showing nothing until the ledger files have been searched. ([#338])
- The Units, At cost and Market value buttons on a home-screen widget no longer vanish for a moment during a resize or when tapped: a widget is redrawn only when its size or place changes how it is drawn, and not each time the launcher repeats the same size. ([#332])
- Market values worked out through a price quoted the other way round (a price of USD in PKR used to value PKR in USD) now round exactly as Beancount and Fava do. In the rare case the exact result was half a cent the app could show a different cent: 0.165 at a rate of 3 shows 0.05 as in Fava, not 0.06. 1,400 conversions were checked against Beancount 3.2.3 to the last digit. ([#328])
- The Accounts page shows each balance with the ledger's own decimal places and separators, as every other screen does, and not at the full length of the number. ([#326])
- The form's sentence "Beancount will put ... on the posting with no amount" now names the figure Beancount really writes. Beancount rounds the leftover to its tolerance (beside 10.1 and 2.22 it writes -12.3, not -12.32), and the sentence used the exact leftover. The balance rule itself, and the figure for the blank posting, were checked against 900 entries run through Beancount 3.2.3 and agree in every one. ([#326])
- "Use last" no longer fills in the currency of the posting whose amount was left blank for Beancount to work out: the commodity stays empty like the amount, so the form and the preview say the same thing. ([#312])
- Tapping a notification from Beanbook opens the page it is about: Share on Wi-Fi opens its page, an install opens Plugins, a running script opens Scripts, filing a document opens Documents, and a saved entry opens the Journal. If the app is already open it is brought forward and moved there, instead of a second copy starting on top. ([#316])
- The suggestion list under a field floats over the fields below it instead of pushing them down, and no longer resizes the File dialog on the Organize page as it opens. ([#352])

## [1.0.3] - 2026-10-30

### Added
- Reports say so when the phone's System WebView is too old to run Fava's pages (older than Chrome 80), instead of staying blank with no explanation: a notice at the top names the version and says to update Android System WebView. The ledger and the native screens are not affected. ([#302])
- A zoom control in the scanner: the zoom is said in the middle of a slider above the shutter, with small lines, a longer line and a plus on the right and the same with a minus on the left. Slide the number to the right and the zoom keeps going up, faster the further over; slide it to the left and it keeps coming down. The number sits in a bordered capsule that follows your finger, and when you let go it springs back to the middle, quicker from further away, and the zoom stays where it is. It is the camera's real zoom. The white corner marks that showed before a page was found are gone. ([#272], [#280], [#285], [#289], [#293])
- The Journal has the Units, At cost and Market value choice that Home and Balances have, the same one for the whole app, and shows its amounts on it; where an amount differs from the units, the units stay beneath it. ([#274])
- Home and Journal have the same Filters button as Balances: a sheet for the period, the search, and tags or links. The period now narrows all three screens. ([#275])

### Changed
- The notification shown while Beanbook installs a package or finishes a save no longer repeats itself with a second line under its title. ([#259])
- Adding a project from the Projects page goes through the same setup as a first run, with Back to my projects. ([#264])
- Units, At cost and Market value are on the widgets themselves: tap one to change that widget's basis, instead of choosing it in the widget's settings. The row is left out on a widget too short to hold it, and the net worth widget no longer has a settings screen. The preview shown when you pick a widget shows the row. ([#277])

### Fixed
- The Units, At cost and Market value choice stacks its three buttons, one to a line, when the text is too large for them to share a row, instead of breaking "Market value" in the middle of a word. ([#245])
- Importing an archive reads an entry name like `a/../main.beancount` as `main.beancount` before anything else is decided, so a shared top folder can no longer leave a path pointing above the project, and two spellings of one file are reported as a duplicate instead of one silently replacing the other. Nothing was ever written outside the project. ([#296])
- Unlinking a document that an entry names in its own `document:` metadata no longer changes every line ending in a ledger saved with Windows (CRLF) line endings. ([#295])
- The Units, At cost and Market value buttons on a widget no longer come and go while you resize it: whether there is room for them is now judged by the size the launcher reports, and by the height that applies when the phone is on its side. ([#286])
- The decimal places box in the new-ledger setup takes numbers only, shows the number keyboard, and can be cleared and retyped; before, it ignored some keys. ([#261])
- The plus/minus button on an amount keeps the cursor on the character it was on: after the 0 of 1230 stays after the 0 of -1230. ([#261])
- Every password and passphrase box now asks the keyboard not to suggest or remember what is typed; four of the eight did not. ([#261])
- Deleting the project that is open no longer sends you to the first-run screen when you have other projects: the most recently changed one opens. Deleting a project that is not open leaves the open one alone. The first-run screen is for a new user, a new ledger, and deleting the only project. ([#263])
- Opening a folder no longer fails with "project already exists" when an unfinished import left a folder of that name behind, or a second one was started while the first was running. ([#266])
- In the new-ledger setup, an account you added can be removed again, the page says a custom account starts with its type, and the buttons read Next instead of naming the next page. ([#265])
- Adding and removing documents no longer makes files/documents.beancount grow by a blank line each time: removing a document's line takes the blank line that followed it too. Lines already added are left as they are. ([#268])
- A running script's output now appears as it prints, like a terminal, instead of all at once when the script has finished. ([#270])

## [1.0.2] - 2026-10-25

### Added
- Two more scanner controls. Crop to the page automatically can be turned off (the button next to automatic shooting), so a shot is kept whole, and Photo size lists the 4:3 picture sizes your phone's camera reports, largest first, with its megapixels and pixels; the default is the camera's largest ordinary picture, as before. ([#180])
- Scanned pages are flattened properly. The old Document style left a shadowed half of a page grey; the lighting is now estimated and divided out per colour, so the paper goes white and the ink dark in the shadow too, while a stamp or a highlighter keeps its colour. Greyscale is flattened and darkened for faded thermal print, and a new Black and white style gives black ink on white paper. The camera offers Automatic, Colour, Document, Greyscale and Black and white, with Automatic chosen: it gives a page a colour scan when it has real colour and a grey one when it does not (a lamp's yellow is not colour). The review says "Chosen automatically", and cropping such a page chooses again until you choose a style yourself. ([#181])
- A page size for scanned documents. In the page review's menu, Page size lets you lay every page on A4 or Letter paper, fitted and centred with a 5 mm margin, instead of the shape it was photographed. The review then shows each page on its sheet, so you see the margins before filing. As scanned stays the default and makes the same files as before. ([#184])
- Retake and Add page in the scanner's review. The camera's tick now opens the review of the batch instead of leaving the scanner; from there Retake takes a new photograph of the page you are looking at (it keeps the page's style and place, and Back returns to the page with nothing changed), and Add page goes back to the camera with the batch kept. Finish with the page count leaves the scanner as the tick used to. ([#180])
- The page review is a new screen that follows the app's theme, in light and dark. It has a strip of thumbnails you can tap to jump or hold and drag to reorder, a style chip for every style with Use for all pages, and Finish with the page count. Removing a page, and Use for all pages, show an Undo bar. Removing the last page leaves the screen open with Undo instead of closing it, and the title moves under the bar at large text sizes instead of being cut off. ([#180])
- The scanner finds more pages. A white receipt on a light table, or a white page on a beige table of the same brightness, used to leave the outline empty and the corners to be placed by hand. Detection now tries several ways of telling the page from the table, picks the outline they agree on, and still returns what the old single pass found when nothing else qualifies. On 60 drawn scenes the old pass found the page in 37 and the new one in all 60; on a real photo it is only as good as the photo, so tell us about pages it misses. ([#183])
- The crop screen is easier to place by touch. A round magnifier shows the held handle larger above your finger, the middle of each long side has a handle that moves the whole side, handles take a 48 dp touch target, and a press that lands on no handle moves nothing. A corner stops where the page would fold, so a crop that cannot be straightened cannot be made. The screen can turn the picture, undo the last move, and find the page again. Each handle has actions for TalkBack and arrow keys for a keyboard. ([#182])
- Scheduled backups can be encrypted. A switch on the Backup screen asks for a passphrase, which the phone keeps wrapped by its Keystore so backups can be made while it is locked. It protects the copies in the backup folder, not someone who can use your unlocked phone. If the passphrase can no longer be read, a scheduled run writes nothing and says so instead of writing a plain backup. ([#68])
- An account can carry details. A new account takes an optional list of name and value pairs, such as the bank or the last digits of its number, written as metadata under its `open` line. Tapping an account on the Accounts page lets you change, add or remove them later; only the lines that changed are rewritten, and it can be undone. ([#208], [#210])
- Amount fields have a plus/minus button, because the number keyboard has no minus sign. ([#138], fixes [#117])
- One search and tag filter is shared by Home, Journal and Balances, shown as chips that can be cleared. ([#138], fixes [#119])
- Each widget has its own basis (units, at cost or market value), and a widget can show one commodity of an account. ([#138], fixes [#120])
- First run is a guided setup: the basics (currency, start date and fine-tuning), the accounts you want, and a few preferences, then a ledger that Beancount has already read. Create with defaults skips the questions. ([#140], [#139], fixes [#127], [#128])
- The first-run page can connect to a Fava server you host, and an import from first run ends with a summary and the choice of adding an entry or going to Home. ([#140], fixes [#129])
- More, then Accounts, opens an account and closes an empty one, and lists closed accounts apart. ([#140], fixes [#130])
- An Open button beside the message when an entry names an account the ledger has not opened. The entry you typed stays as it is. ([#140], fixes [#131])

### Changed
- Lists of things to tick (the accounts in first-run setup, and the cards on Home) share one row. The tick box now starts where the text of every other row starts, not 13 dp further in, and the label follows closely instead of a wide gap away. Headings, notes and status lines above and below the cards now start at that same line, so the box, the names and the headings sit on one edge on every page. ([#229])
- The small add buttons on the entry form (Tag, Link, Detail, Attach file, Scan document, Add posting, Commodity details) are the same outlined button as everywhere else, in the standard size and padding and with room between them, instead of the compact old style. ([#230])
- Opening and closing an account is done on the Accounts page only. The Directives tab of the entry form no longer has Open and Close. Closing an account now asks for the date. ([#208])
- The sharing sign-in password is now stored with 600,000 rounds of PBKDF2 instead of 150,000, the figure OWASP recommends. Saving the password takes a few seconds on a phone and runs in the background; a password saved earlier keeps working. ([#56])
- First-run setup uses the same cards as the rest of the app: Add a ledger, and each of the three setup steps, are a heading and a card for each group, with choices as rows and switches as switch rows. It works as before. ([#197])
- Every button is now either filled (a page's main action) or outlined (everything else), in Material's own size. The outlined ones are no longer taller and tighter than the filled ones beside them. ([#192])
- The Accounts page uses the same cards as the other pages under More: a heading and a card for each type of account, the form to open an account in a card, and closed accounts in a card. ([#189])
- The document scanner uses a newer OpenCV (5.0.0.1, was 4.12.0); page detection and straightening are unchanged. Each APK grows by about 4.5 MB. ([#176])
- Edit opens entries that have comments, metadata on a posting or several currencies in the entry form instead of the text editor. ([#138], fixes [#124])
- Editing and deleting read an entry's text from the file instead of loading the ledger again. ([#138], fixes [#125])
- Every field explanation sits under its field, in one style. ([#138], fixes [#126])
- The Documents Add page resets after filing and keeps one status line, and the Home card for an unlinked document opens Organize. ([#138], fixes [#121], [#122])
- The entry preview keeps long lines whole and scrolls sideways. ([#138], fixes [#123])
- Balances hides a closed account that holds nothing, and the entry form no longer offers closed accounts. ([#140], fixes [#132])
- Actions that looked like plain text (Clear, View, Share, Edit, Delete, Cancel, Fine-tune and the actions in dialogs) are outlined buttons, and a dialog's main action is filled. ([#141], fixes [#134])
- The setup checklist has rounder checkboxes with room before each label, its currency field takes the whole line, and the notification button reads Granted once permission is given. ([#141], fixes [#135])

### Fixed
- Opening a project folder no longer fails on Android 10 to 13. Reading the folder used a call that only newer Android versions have. ([#249])
- Saving an entry with a scanned document no longer needs a second Save. The first time, the app asks to add one `include` line to your main file; pressing Add the line now carries on and saves the entry. ([#234])
- Deleted documents can be found again. The Organize tab on Documents lists what was deleted in the last 30 days, with a button to put each one back or delete it for good, and Empty the trash. ([#235])
- The date picker no longer stutters. Its pencil button, which switched to a second text box and resized the dialog each time, is gone; the date field it opens from is already a text box. ([#236])
- The scanner's light goes out when you open a page for review, instead of staying lit behind it. ([#180])
- Black and white no longer turns every edge into a staircase of whole pixels: edges are smooth, with grey only where ink meets paper. ([#181])
- Document no longer leaves yellow patches on the paper. The brightness of the light is measured once, on the grey page, the colour of the light is measured over the paper and averaged wide, and single-pixel colour speckle is smoothed away, so sensor noise in the blue channel cannot tint the paper. ([#181])
- The scanner no longer takes a page by itself while a page is open for editing behind it. Sampling pauses while the editor is open, and the shutter has to see the page settle again once you are back at the camera. ([#180])
- Coming back to the app no longer reads every file in the mirror folder again. A file is read only when its size or modified time changed since the last pass, so keeping documents in the mirror folder stays cheap. A provider that reports no time is still read each time. ([#66])
- Encrypted backups no longer hold the whole project in memory, so a project with hundreds of megabytes of scanned receipts can be backed up with a passphrase instead of crashing the app. The backup is sealed in small chunks as it is written and opened the same way. Backups made earlier still open. A backup made by this version cannot be opened by an older version of the app. ([#54])
- Delete file on the Documents screen can be undone. The file is moved aside for 30 days instead of removed, an Undo bar appears, and Undo puts it back where it was and relinks the entry. A deleted document is no longer part of the project, so it is not in a backup, a mirror or an export. ([#72])
- Closing the document viewer while a large page is still drawing no longer freezes the screen until the page finishes. The viewer lets go of the file as soon as nothing is drawing. ([#73])
- Totals no longer differ from Fava by a cent. The engine used to round each account's value before the app added them up; it now reports exact values and the total is rounded once, to the places the ledger shows the currency in, as Beancount and Fava do. A currency the ledger never writes, used only as the operating currency, shows two places. ([#60])
- The entry form's balance check follows a ledger's `tolerance_multiplier` and `infer_tolerance_from_cost` options. A ledger that sets either no longer gets the default tolerance in the form, so an entry Beancount accepts is not refused, and one it refuses is not accepted. ([#50])
- Balance and price directives are written at the ledger's own currency column (Fava's `currency-column`), in line with its transactions, instead of always at column 61. The preview on the form shows the same text. ([#49])
- The scanner no longer shoots the same page again and again while it stays in view. Auto-capture waits for the page to hold still for about a second, shows a ring filling on the page while it does, and shoots again only once the page has been taken away or replaced. A shot taken with the shutter button counts too. ([#179])
- Delete and Edit no longer refuse an entry because a plugin rewrote its narration or payee in memory. The entry at the line is checked by its date and the postings its own text writes, so it is still refused if the file has changed to some other entry. ([#70])
- Remove buttons on form rows line up with their field. ([#138], fixes [#116])
- A suggestion that matches the typed text exactly stays in the list. ([#138], fixes [#118])
- An entry sent to a remote Fava that may not have arrived is now kept on the phone until the server confirms it or you discard it, so closing or losing the app no longer loses it or its key. After a restart, Try again asks the server whether it arrived before sending anything. ([#65])
- A saved entry template keeps each posting's own commodity, lot, price and details, so a currency exchange or a purchase at cost is applied as it was saved and no longer shows an imbalance you did not create. Templates saved before this still load. ([#47])
- A damaged plugin list (`plugins/installed.json`) is no longer read as "no plugins". Installing, turning on or removing a plugin is refused with a message instead of writing the list back with every other plugin forgotten, and a copy of the damaged file is kept beside it. ([#58])
- A backup can no longer be written from files that changed while it was being made. Each file is checked against the backup's list as it is copied, and a backup that sees a file change starts again; if a file keeps changing it stops with a message and writes nothing, instead of leaving an archive that fails to restore. ([#53])
- Adding, renaming or deleting a receipt in a ledger's documents folder is no longer hidden behind the saved answer from the last open. The saved answer is now checked against what is in the document folders as well as the ledger's files and plugins. ([#61])
- Importing a project whose main ledger is not called `main.beancount` no longer leaves two copies of it. A main ledger at the top of the project is renamed to `main.beancount`; one inside a folder, or one another file includes, stays where it is and `main.beancount` includes it. The import message says which. ([#55])
- Retrying an entry on a remote Fava no longer sends it again when Fava could not be asked to re-read its ledger first. The retry fails and tells you, instead of storing the entry twice. ([#156])
- Checking or opening a backup no longer reads whatever size the file claims. A manifest over 8 MiB, an encrypted project over 256 MiB or more than 100,000 files is refused with a message before anything is read into memory, so a small crafted backup cannot use up the phone's memory. ([#157])
- A PDF page with an absurd size no longer crashes the document viewer. The viewer draws a page at a size that fits in memory, and says so when a page is too large or oddly shaped to show. ([#158])
- The app no longer stops at start when the file that remembers the open project is empty, and that choice is now written to disk safely. ([#140], fixes [#133])
- When Beancount refuses a new ledger, the message says what is wrong and which step to change, instead of quoting a file and line you cannot open. ([#141], fixes [#136])

## [1.0.1] - 2026-10-18

### Added
- Deleted projects are listed in a Trash section on the Projects screen, with their size, and can be put back or deleted for good, one at a time or all together, after a confirmation that names what goes. Until now they stayed on the phone with no way to remove or restore them. ([#94], fixes [#57])

### Changed
- The bundled Python runtime is 3.13.16 (Chaquopy 17.1.0). ([#98])
- Downloaded build dependencies are checked against recorded checksums, so a changed file fails the build. ([#95], fixes [#82])
- Each processor type (arm64-v8a, x86_64) has its own APK with its own version code, so F-Droid and the phone choose the matching one. The universal APK stays on the release page. ([#90], [#97])

### Fixed
- The entry form no longer refuses an entry Beancount accepts: the balance check now follows Beancount's own per-currency tolerance rule, including `inferred_tolerance_default`. ([#52])
- The project picker no longer fails after restoring a backup. ([#59])
- A save that is interrupted by the screen closing is finished or put back, never left undecided; after a crash, a raw edit you typed is kept even if the engine is down at the next start. ([#59])
- Undo after restoring a backup can no longer put the old project's files back over the restored ones, and Undo stays in order if the device clock is reset. ([#59])
- A snapshot taken before a write is flushed to storage before the ledger is replaced, and a damaged one is never restored over an intact ledger. ([#59])
- Files you named `key` are included in backups and the mirror. ([#59])
- Typed lots accept thousands separators, as Beancount does. ([#52])
- Editing a ledger with Windows (CRLF) line endings keeps its line endings instead of mixing them. ([#62])
- A cached answer is no longer reused after a plugin changes or the app is updated. ([#62])
- A failed engine start no longer makes every later read wait out its timeout. ([#62])
- Displayed amounts round half to even, as Beancount and Fava do. ([#62])
- A remote server address typed with capital letters no longer shows blank pages, and a server under a path prefix such as `/fava` is found correctly. ([#64])
- Deleting or editing an entry checks that the file still holds the entry you were looking at, instead of acting on a line number from an older list. ([#71])
- Text typed in the file editor while a save is running is no longer lost. ([#71])
- The report view recovers when Android closes it to free memory, instead of taking the app down. ([#71])
- A failed backup says what it left behind and removes the unfinished file; copies of backups, imports and script output no longer stay in the app's cache. ([#71])
- Saving a remote password recovers from an unusable Keystore key and reports a failure instead of crashing. ([#71])
- The entry form refuses an amount it cannot read (such as `4,50` or `4.5O`) instead of leaving it out and letting Beancount fill in a figure. ([#74])
- Deleting a selection that includes an entry generated by a plugin no longer removes the entry after it. ([#74])
- The document scanner frees its image memory as it goes instead of waiting for the garbage collector. ([#78])
- Restore cannot be started twice; removing fetched packages or a saved script asks first; a sharing user name can contain a space. ([#74])
- Receipt photos and attached copies are deleted from the app's cache once the document is filed, instead of staying until Android clears the cache. ([#93], fixes [#69])
- Restoring a deleted project whose name has been reused brings it back under the next free name instead of refusing, and the Trash is shown on the Add a ledger page when there are no projects, so deleting the only project can be undone. ([#103], fixes [#101], [#102])
- Unlinking a document no longer removes the link of a different document that has the same file name; a bare name in an entry is matched only when it is unique, and Unlink says so when it is not. ([#92], fixes [#48])

### Security
- Checking a backup is bounded in memory, and a backup archive can no longer ask the app to spend gigabytes deriving its key. ([#59])
- Diagnostics redact `Authorization: Bearer` tokens, cookies and whole passphrases, and no longer risk a crash when logged from several threads. ([#59])
- A ledger cannot list another project's documents by naming a folder with a shared prefix. ([#59])
- A remote server that answers oddly (a hostile ledger name, an endless reply) ends in an error message instead of a crash or a stall. ([#64])
- A link in a report opens in the browser only after you confirm it, and only if it is a web address. ([#71])
- A plugin picked from a file manager cannot be named so that it lands outside the install folder. ([#71])

## [1.0.0] - 2026-10-15

### Added
- Scripts show their output live, can be cancelled, and no longer stop after 30 seconds.
- The Mirror page lists the last ten files and decisions.
- A README with animated artwork, screenshots, a social preview and store images.
- Expert edition: A Support row in About, linking to Ko-fi.
- Units, At cost and Market value on Home, Balances and the widgets, matching Fava's switch.
- Journal filters for errors, pending and flagged entries.
- Add forms follow the ledger's plugins (`commodity_attr`, `leafonly`, `check_commodity`).
- Undo for a saved entry, a delete and a raw-editor save.
- Per-plugin load status and an extension-failure count.
- The Bound Ledger redesign on Material 3 Expressive, built for 200% text, landscape and tablets.

### Fixed
- Pages shared on Wi-Fi are read-only: a signed-in browser can no longer save through Fava's editor.
- Reports no longer flashes the browser error page when the local server is a moment late; the loading cover stays and the load is retried.
- The SciPy-free overlay for `fava_portfolio_returns` was missing from every build (Android drops asset folders starting with an underscore); it ships now.
- Entries are written followed by a blank line, and deleting one removes it, as Fava does.
- Saving an entry with a scanned page no longer crashes the app.
- Deleting an entry also removes the blank line that set it apart, so adding and deleting returns the file to how it was.
- Plugins installed before their Android overlay existed get it applied at start (the SciPy-free `fava_portfolio_returns`).
- Searching the Journal no longer crashes when two entries share a position.
- Native companion libraries are fetched for the device's own architecture.
- The mirror is per project, and Reports follow the open project.
- Filing a scan finishes by itself once the include line is added.
- A refused save names the errors it would add; accounts the ledger has not opened are refused.
- Widgets keep each project's figures.

[Unreleased]: https://github.com/pintofi/beanbook/compare/v1.2.0...HEAD
[1.2.0]: https://github.com/pintofi/beanbook/compare/v1.1.2...v1.2.0
[1.1.2]: https://github.com/pintofi/beanbook/compare/v1.1.1...v1.1.2
[1.1.1]: https://github.com/pintofi/beanbook/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/pintofi/beanbook/compare/v1.0.8...v1.1.0
[1.0.8]: https://github.com/pintofi/beanbook/compare/v1.0.7...v1.0.8
[1.0.7]: https://github.com/pintofi/beanbook/compare/v1.0.6...v1.0.7
[1.0.6]: https://github.com/pintofi/beanbook/compare/v1.0.5...v1.0.6
[1.0.5]: https://github.com/pintofi/beanbook/compare/v1.0.4...v1.0.5
[1.0.4]: https://github.com/pintofi/beanbook/compare/v1.0.3...v1.0.4
[1.0.3]: https://github.com/pintofi/beanbook/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/pintofi/beanbook/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/pintofi/beanbook/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/pintofi/beanbook/releases/tag/v1.0.0
[#24]: https://github.com/pintofi/beanbook/issues/24
[#47]: https://github.com/pintofi/beanbook/issues/47
[#48]: https://github.com/pintofi/beanbook/issues/48
[#49]: https://github.com/pintofi/beanbook/issues/49
[#50]: https://github.com/pintofi/beanbook/issues/50
[#52]: https://github.com/pintofi/beanbook/issues/52
[#53]: https://github.com/pintofi/beanbook/issues/53
[#54]: https://github.com/pintofi/beanbook/issues/54
[#55]: https://github.com/pintofi/beanbook/issues/55
[#56]: https://github.com/pintofi/beanbook/issues/56
[#57]: https://github.com/pintofi/beanbook/issues/57
[#58]: https://github.com/pintofi/beanbook/issues/58
[#59]: https://github.com/pintofi/beanbook/issues/59
[#60]: https://github.com/pintofi/beanbook/issues/60
[#61]: https://github.com/pintofi/beanbook/issues/61
[#62]: https://github.com/pintofi/beanbook/issues/62
[#64]: https://github.com/pintofi/beanbook/issues/64
[#65]: https://github.com/pintofi/beanbook/issues/65
[#66]: https://github.com/pintofi/beanbook/issues/66
[#68]: https://github.com/pintofi/beanbook/issues/68
[#69]: https://github.com/pintofi/beanbook/issues/69
[#70]: https://github.com/pintofi/beanbook/issues/70
[#71]: https://github.com/pintofi/beanbook/issues/71
[#72]: https://github.com/pintofi/beanbook/issues/72
[#73]: https://github.com/pintofi/beanbook/issues/73
[#74]: https://github.com/pintofi/beanbook/issues/74
[#78]: https://github.com/pintofi/beanbook/issues/78
[#82]: https://github.com/pintofi/beanbook/issues/82
[#90]: https://github.com/pintofi/beanbook/issues/90
[#92]: https://github.com/pintofi/beanbook/issues/92
[#93]: https://github.com/pintofi/beanbook/issues/93
[#94]: https://github.com/pintofi/beanbook/issues/94
[#95]: https://github.com/pintofi/beanbook/issues/95
[#97]: https://github.com/pintofi/beanbook/issues/97
[#98]: https://github.com/pintofi/beanbook/issues/98
[#101]: https://github.com/pintofi/beanbook/issues/101
[#102]: https://github.com/pintofi/beanbook/issues/102
[#103]: https://github.com/pintofi/beanbook/issues/103
[#116]: https://github.com/pintofi/beanbook/issues/116
[#117]: https://github.com/pintofi/beanbook/issues/117
[#118]: https://github.com/pintofi/beanbook/issues/118
[#119]: https://github.com/pintofi/beanbook/issues/119
[#120]: https://github.com/pintofi/beanbook/issues/120
[#121]: https://github.com/pintofi/beanbook/issues/121
[#122]: https://github.com/pintofi/beanbook/issues/122
[#123]: https://github.com/pintofi/beanbook/issues/123
[#124]: https://github.com/pintofi/beanbook/issues/124
[#125]: https://github.com/pintofi/beanbook/issues/125
[#126]: https://github.com/pintofi/beanbook/issues/126
[#127]: https://github.com/pintofi/beanbook/issues/127
[#128]: https://github.com/pintofi/beanbook/issues/128
[#129]: https://github.com/pintofi/beanbook/issues/129
[#130]: https://github.com/pintofi/beanbook/issues/130
[#131]: https://github.com/pintofi/beanbook/issues/131
[#132]: https://github.com/pintofi/beanbook/issues/132
[#133]: https://github.com/pintofi/beanbook/issues/133
[#134]: https://github.com/pintofi/beanbook/issues/134
[#135]: https://github.com/pintofi/beanbook/issues/135
[#136]: https://github.com/pintofi/beanbook/issues/136
[#138]: https://github.com/pintofi/beanbook/issues/138
[#139]: https://github.com/pintofi/beanbook/issues/139
[#140]: https://github.com/pintofi/beanbook/issues/140
[#141]: https://github.com/pintofi/beanbook/issues/141
[#156]: https://github.com/pintofi/beanbook/issues/156
[#157]: https://github.com/pintofi/beanbook/issues/157
[#158]: https://github.com/pintofi/beanbook/issues/158
[#176]: https://github.com/pintofi/beanbook/issues/176
[#179]: https://github.com/pintofi/beanbook/issues/179
[#180]: https://github.com/pintofi/beanbook/issues/180
[#181]: https://github.com/pintofi/beanbook/issues/181
[#182]: https://github.com/pintofi/beanbook/issues/182
[#183]: https://github.com/pintofi/beanbook/issues/183
[#184]: https://github.com/pintofi/beanbook/issues/184
[#189]: https://github.com/pintofi/beanbook/issues/189
[#192]: https://github.com/pintofi/beanbook/issues/192
[#197]: https://github.com/pintofi/beanbook/issues/197
[#208]: https://github.com/pintofi/beanbook/issues/208
[#210]: https://github.com/pintofi/beanbook/issues/210
[#229]: https://github.com/pintofi/beanbook/issues/229
[#230]: https://github.com/pintofi/beanbook/issues/230
[#234]: https://github.com/pintofi/beanbook/issues/234
[#235]: https://github.com/pintofi/beanbook/issues/235
[#236]: https://github.com/pintofi/beanbook/issues/236
[#245]: https://github.com/pintofi/beanbook/issues/245
[#249]: https://github.com/pintofi/beanbook/issues/249
[#259]: https://github.com/pintofi/beanbook/issues/259
[#261]: https://github.com/pintofi/beanbook/issues/261
[#263]: https://github.com/pintofi/beanbook/issues/263
[#264]: https://github.com/pintofi/beanbook/issues/264
[#265]: https://github.com/pintofi/beanbook/issues/265
[#266]: https://github.com/pintofi/beanbook/issues/266
[#268]: https://github.com/pintofi/beanbook/issues/268
[#270]: https://github.com/pintofi/beanbook/issues/270
[#272]: https://github.com/pintofi/beanbook/issues/272
[#274]: https://github.com/pintofi/beanbook/issues/274
[#275]: https://github.com/pintofi/beanbook/issues/275
[#277]: https://github.com/pintofi/beanbook/issues/277
[#280]: https://github.com/pintofi/beanbook/issues/280
[#283]: https://github.com/pintofi/beanbook/issues/283
[#285]: https://github.com/pintofi/beanbook/issues/285
[#286]: https://github.com/pintofi/beanbook/issues/286
[#289]: https://github.com/pintofi/beanbook/issues/289
[#293]: https://github.com/pintofi/beanbook/issues/293
[#295]: https://github.com/pintofi/beanbook/issues/295
[#296]: https://github.com/pintofi/beanbook/issues/296
[#302]: https://github.com/pintofi/beanbook/issues/302
[#312]: https://github.com/pintofi/beanbook/issues/312
[#313]: https://github.com/pintofi/beanbook/issues/313
[#314]: https://github.com/pintofi/beanbook/issues/314
[#315]: https://github.com/pintofi/beanbook/issues/315
[#316]: https://github.com/pintofi/beanbook/issues/316
[#317]: https://github.com/pintofi/beanbook/issues/317
[#318]: https://github.com/pintofi/beanbook/issues/318
[#326]: https://github.com/pintofi/beanbook/issues/326
[#328]: https://github.com/pintofi/beanbook/issues/328
[#332]: https://github.com/pintofi/beanbook/issues/332
[#337]: https://github.com/pintofi/beanbook/issues/337
[#338]: https://github.com/pintofi/beanbook/issues/338
[#339]: https://github.com/pintofi/beanbook/issues/339
[#340]: https://github.com/pintofi/beanbook/issues/340
[#341]: https://github.com/pintofi/beanbook/issues/341
[#342]: https://github.com/pintofi/beanbook/issues/342
[#343]: https://github.com/pintofi/beanbook/issues/343
[#350]: https://github.com/pintofi/beanbook/issues/350
[#352]: https://github.com/pintofi/beanbook/issues/352
[#354]: https://github.com/pintofi/beanbook/issues/354
[#357]: https://github.com/pintofi/beanbook/issues/357
[#358]: https://github.com/pintofi/beanbook/issues/358
[#361]: https://github.com/pintofi/beanbook/issues/361
[#368]: https://github.com/pintofi/beanbook/issues/368
[#369]: https://github.com/pintofi/beanbook/issues/369
[#379]: https://github.com/pintofi/beanbook/issues/379
[#381]: https://github.com/pintofi/beanbook/issues/381
[#382]: https://github.com/pintofi/beanbook/issues/382
[#383]: https://github.com/pintofi/beanbook/issues/383
[#387]: https://github.com/pintofi/beanbook/issues/387
[#388]: https://github.com/pintofi/beanbook/issues/388
[#410]: https://github.com/pintofi/beanbook/issues/410
[#411]: https://github.com/pintofi/beanbook/issues/411
[#421]: https://github.com/pintofi/beanbook/issues/421
[#424]: https://github.com/pintofi/beanbook/issues/424
[#426]: https://github.com/pintofi/beanbook/issues/426
[#427]: https://github.com/pintofi/beanbook/issues/427
[#428]: https://github.com/pintofi/beanbook/issues/428
[#434]: https://github.com/pintofi/beanbook/issues/434
[#436]: https://github.com/pintofi/beanbook/issues/436
[#438]: https://github.com/pintofi/beanbook/issues/438
[#442]: https://github.com/pintofi/beanbook/issues/442
[#445]: https://github.com/pintofi/beanbook/issues/445
[#446]: https://github.com/pintofi/beanbook/issues/446
[#447]: https://github.com/pintofi/beanbook/issues/447
[#448]: https://github.com/pintofi/beanbook/issues/448
[#449]: https://github.com/pintofi/beanbook/issues/449
[#450]: https://github.com/pintofi/beanbook/issues/450
[#451]: https://github.com/pintofi/beanbook/issues/451
[#452]: https://github.com/pintofi/beanbook/issues/452
[#453]: https://github.com/pintofi/beanbook/issues/453
[#455]: https://github.com/pintofi/beanbook/issues/455
[#456]: https://github.com/pintofi/beanbook/issues/456
[#460]: https://github.com/pintofi/beanbook/issues/460
[#461]: https://github.com/pintofi/beanbook/issues/461
[#464]: https://github.com/pintofi/beanbook/issues/464
[#468]: https://github.com/pintofi/beanbook/issues/468
[#470]: https://github.com/pintofi/beanbook/issues/470
[#471]: https://github.com/pintofi/beanbook/issues/471
[#476]: https://github.com/pintofi/beanbook/issues/476
[#478]: https://github.com/pintofi/beanbook/issues/478
[#479]: https://github.com/pintofi/beanbook/issues/479
[#480]: https://github.com/pintofi/beanbook/issues/480
[#485]: https://github.com/pintofi/beanbook/issues/485
[#488]: https://github.com/pintofi/beanbook/issues/488
[#489]: https://github.com/pintofi/beanbook/issues/489
[#490]: https://github.com/pintofi/beanbook/issues/490
[#491]: https://github.com/pintofi/beanbook/issues/491
[#492]: https://github.com/pintofi/beanbook/issues/492
[#493]: https://github.com/pintofi/beanbook/issues/493
[#496]: https://github.com/pintofi/beanbook/issues/496
[#497]: https://github.com/pintofi/beanbook/issues/497
[#498]: https://github.com/pintofi/beanbook/issues/498
[#499]: https://github.com/pintofi/beanbook/issues/499
[#500]: https://github.com/pintofi/beanbook/issues/500
[#503]: https://github.com/pintofi/beanbook/issues/503
[#539]: https://github.com/pintofi/beanbook/issues/539
[#540]: https://github.com/pintofi/beanbook/issues/540
[#541]: https://github.com/pintofi/beanbook/issues/541
[#542]: https://github.com/pintofi/beanbook/issues/542
[#543]: https://github.com/pintofi/beanbook/issues/543
[#545]: https://github.com/pintofi/beanbook/issues/545
[#546]: https://github.com/pintofi/beanbook/issues/546
[#552]: https://github.com/pintofi/beanbook/issues/552
[#553]: https://github.com/pintofi/beanbook/issues/553
[#554]: https://github.com/pintofi/beanbook/issues/554
[#556]: https://github.com/pintofi/beanbook/issues/556
[#560]: https://github.com/pintofi/beanbook/issues/560
[#562]: https://github.com/pintofi/beanbook/issues/562
[#563]: https://github.com/pintofi/beanbook/issues/563
[#564]: https://github.com/pintofi/beanbook/issues/564
[#570]: https://github.com/pintofi/beanbook/issues/570
[#571]: https://github.com/pintofi/beanbook/issues/571
[#585]: https://github.com/pintofi/beanbook/issues/585
[#590]: https://github.com/pintofi/beanbook/issues/590
[#591]: https://github.com/pintofi/beanbook/issues/591
[#592]: https://github.com/pintofi/beanbook/issues/592
[#593]: https://github.com/pintofi/beanbook/issues/593
[#594]: https://github.com/pintofi/beanbook/issues/594
[#595]: https://github.com/pintofi/beanbook/issues/595
[#598]: https://github.com/pintofi/beanbook/issues/598
[#600]: https://github.com/pintofi/beanbook/issues/600
[#601]: https://github.com/pintofi/beanbook/issues/601
[#603]: https://github.com/pintofi/beanbook/issues/603
[#605]: https://github.com/pintofi/beanbook/issues/605
[#606]: https://github.com/pintofi/beanbook/issues/606
[#608]: https://github.com/pintofi/beanbook/issues/608
[#610]: https://github.com/pintofi/beanbook/issues/610
[#615]: https://github.com/pintofi/beanbook/issues/615
[#617]: https://github.com/pintofi/beanbook/issues/617
[#618]: https://github.com/pintofi/beanbook/issues/618
[#619]: https://github.com/pintofi/beanbook/issues/619
[#625]: https://github.com/pintofi/beanbook/issues/625
[#626]: https://github.com/pintofi/beanbook/issues/626
[#627]: https://github.com/pintofi/beanbook/issues/627
[#630]: https://github.com/pintofi/beanbook/issues/630
[#631]: https://github.com/pintofi/beanbook/issues/631
[#632]: https://github.com/pintofi/beanbook/issues/632
[#633]: https://github.com/pintofi/beanbook/issues/633
[#634]: https://github.com/pintofi/beanbook/issues/634
[#635]: https://github.com/pintofi/beanbook/issues/635
[#636]: https://github.com/pintofi/beanbook/issues/636
[#637]: https://github.com/pintofi/beanbook/issues/637
[#638]: https://github.com/pintofi/beanbook/issues/638
[#639]: https://github.com/pintofi/beanbook/issues/639
[#642]: https://github.com/pintofi/beanbook/issues/642
[#643]: https://github.com/pintofi/beanbook/issues/643
[#644]: https://github.com/pintofi/beanbook/issues/644
[#645]: https://github.com/pintofi/beanbook/issues/645
[#646]: https://github.com/pintofi/beanbook/issues/646
[#647]: https://github.com/pintofi/beanbook/issues/647
[#648]: https://github.com/pintofi/beanbook/issues/648
[#651]: https://github.com/pintofi/beanbook/issues/651
[#653]: https://github.com/pintofi/beanbook/issues/653
[#659]: https://github.com/pintofi/beanbook/issues/659
[#660]: https://github.com/pintofi/beanbook/issues/660
[#662]: https://github.com/pintofi/beanbook/issues/662
[#663]: https://github.com/pintofi/beanbook/issues/663
[#664]: https://github.com/pintofi/beanbook/issues/664
[#665]: https://github.com/pintofi/beanbook/issues/665
[#666]: https://github.com/pintofi/beanbook/issues/666
[#671]: https://github.com/pintofi/beanbook/issues/671
[#672]: https://github.com/pintofi/beanbook/issues/672
[#673]: https://github.com/pintofi/beanbook/issues/673
[#674]: https://github.com/pintofi/beanbook/issues/674
[#675]: https://github.com/pintofi/beanbook/issues/675
[#677]: https://github.com/pintofi/beanbook/issues/677
[#681]: https://github.com/pintofi/beanbook/issues/681
[#684]: https://github.com/pintofi/beanbook/issues/684
[#689]: https://github.com/pintofi/beanbook/issues/689
[#690]: https://github.com/pintofi/beanbook/issues/690
[#691]: https://github.com/pintofi/beanbook/issues/691
[#692]: https://github.com/pintofi/beanbook/issues/692
[#693]: https://github.com/pintofi/beanbook/issues/693
[#694]: https://github.com/pintofi/beanbook/issues/694
[#695]: https://github.com/pintofi/beanbook/issues/695
[#696]: https://github.com/pintofi/beanbook/issues/696
[#697]: https://github.com/pintofi/beanbook/issues/697
[#698]: https://github.com/pintofi/beanbook/issues/698
[#699]: https://github.com/pintofi/beanbook/issues/699
[#700]: https://github.com/pintofi/beanbook/issues/700
[#701]: https://github.com/pintofi/beanbook/issues/701
[#703]: https://github.com/pintofi/beanbook/issues/703
[#704]: https://github.com/pintofi/beanbook/issues/704
[#705]: https://github.com/pintofi/beanbook/issues/705
[#706]: https://github.com/pintofi/beanbook/issues/706
[#707]: https://github.com/pintofi/beanbook/issues/707
[#708]: https://github.com/pintofi/beanbook/issues/708
[#709]: https://github.com/pintofi/beanbook/issues/709
[#710]: https://github.com/pintofi/beanbook/issues/710
[#711]: https://github.com/pintofi/beanbook/issues/711
[#712]: https://github.com/pintofi/beanbook/issues/712
[#713]: https://github.com/pintofi/beanbook/issues/713
[#714]: https://github.com/pintofi/beanbook/issues/714
[#715]: https://github.com/pintofi/beanbook/issues/715
[#718]: https://github.com/pintofi/beanbook/issues/718
[#721]: https://github.com/pintofi/beanbook/issues/721
[#722]: https://github.com/pintofi/beanbook/issues/722
[#723]: https://github.com/pintofi/beanbook/issues/723
[#725]: https://github.com/pintofi/beanbook/issues/725
[#727]: https://github.com/pintofi/beanbook/issues/727
[#732]: https://github.com/pintofi/beanbook/issues/732
[#734]: https://github.com/pintofi/beanbook/issues/734
[#736]: https://github.com/pintofi/beanbook/issues/736
[#740]: https://github.com/pintofi/beanbook/issues/740
[#741]: https://github.com/pintofi/beanbook/issues/741
[#742]: https://github.com/pintofi/beanbook/issues/742
[#743]: https://github.com/pintofi/beanbook/issues/743
[#746]: https://github.com/pintofi/beanbook/issues/746
[#747]: https://github.com/pintofi/beanbook/issues/747
[#748]: https://github.com/pintofi/beanbook/issues/748
[#749]: https://github.com/pintofi/beanbook/issues/749
[#751]: https://github.com/pintofi/beanbook/issues/751
[#753]: https://github.com/pintofi/beanbook/issues/753
[#754]: https://github.com/pintofi/beanbook/issues/754
[#755]: https://github.com/pintofi/beanbook/issues/755
[#756]: https://github.com/pintofi/beanbook/issues/756
[#757]: https://github.com/pintofi/beanbook/issues/757
[#758]: https://github.com/pintofi/beanbook/issues/758
[#759]: https://github.com/pintofi/beanbook/issues/759
[#760]: https://github.com/pintofi/beanbook/issues/760
[#761]: https://github.com/pintofi/beanbook/issues/761
[#765]: https://github.com/pintofi/beanbook/issues/765
[#767]: https://github.com/pintofi/beanbook/issues/767
[#769]: https://github.com/pintofi/beanbook/issues/769
[#772]: https://github.com/pintofi/beanbook/issues/772
[#775]: https://github.com/pintofi/beanbook/issues/775
[#776]: https://github.com/pintofi/beanbook/issues/776
[#777]: https://github.com/pintofi/beanbook/issues/777
[#778]: https://github.com/pintofi/beanbook/issues/778
[#780]: https://github.com/pintofi/beanbook/issues/780
[#781]: https://github.com/pintofi/beanbook/issues/781
[#782]: https://github.com/pintofi/beanbook/issues/782
[#783]: https://github.com/pintofi/beanbook/issues/783
[#784]: https://github.com/pintofi/beanbook/issues/784
[#785]: https://github.com/pintofi/beanbook/issues/785
[#786]: https://github.com/pintofi/beanbook/issues/786
[#789]: https://github.com/pintofi/beanbook/issues/789
[#790]: https://github.com/pintofi/beanbook/issues/790
[#792]: https://github.com/pintofi/beanbook/issues/792
[#793]: https://github.com/pintofi/beanbook/issues/793
[#794]: https://github.com/pintofi/beanbook/issues/794
