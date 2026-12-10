# Plugins and safe mode

Beancount plugins and Fava extensions are Python code that runs inside Beanbook, on the phone.
This page is the short version of what to do. [Plugin compatibility](plugin-compatibility.md) lists which
plugins were tested and how, and [on-demand packages](on-demand-packages.md) covers the packages some
need.

## What to know first

Plugins are **not sandboxed**. A plugin you turn on can read and change your ledger and use the network,
in both editions. Beanbook says so when you turn one on and asks you to confirm, and plugins are off by
default for each project. Turn on only code you trust.

## Adding one

Open **More, Plugins**.

- **Expert edition.** **Plugins you can install** lists tested plugins. **Install** first shows what it
  will download, from where and which packages come with it, and fetches only after you agree. Once
  installed, the same row turns the plugin on for the open ledger. **Remove** takes it away without
  affecting the others.
- **Play edition.** The list shows the plugins but does not install them, because Google Play does not allow
  downloading code. Add a plugin from a file instead, or use the Expert edition.

Only pure-Python plugins work in Play. Plugins that need native packages or the Android bridge work in
Expert.

## If something stops working

- **A plugin changed.** Beanbook shows each plugin's origin, import date, size and SHA-256. If the file
  changes, the plugin is turned off again until you confirm it.
- **A plugin stops the ledger from loading.** Turn on **safe mode** in **More, Plugins**. The ledger then
  loads with no plugins, and nothing is deleted. Turn safe mode off after you remove or
  fix the plugin.
- **Scripts.** A script has a time limit and can be cancelled.

If a plugin or an extension you rely on is not listed, a report of what you tried helps: see
[plugin compatibility](plugin-compatibility.md) for what a useful report contains.
