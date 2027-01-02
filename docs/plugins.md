# Plugins and safe mode

Beancount plugins and Fava extensions are Python code that runs inside Beanbook, on the phone. Open **More,
Plugins** to add, update, hold back or remove them. This page walks through that screen.
[Plugin compatibility](plugin-compatibility.md) lists which plugins were tested and how, and
[on-demand packages](on-demand-packages.md) covers the packages some plugins need.

## What to know first

Plugins are **not sandboxed**. A plugin you run can read and change your whole ledger and use the
network, in both editions, and the Plugins screen says so at the top. Run only code you trust.

## Code that arrives with a ledger

A ledger you import or restore may name its own plugins, Fava extensions or import settings. They stay off, and a
notice names them, until you tap **Allow code**. Until then the switches of the plugins it brought stay off too.
Plugins that ship with Beancount and Fava still run. Some figures
can differ while the code is off. Once allowed, it can read and change your ledgers and use the network.

## Adding a plugin

- **Expert edition.** **Plugins you can install** lists tested plugins, and you can search the list.
  **Install** downloads the plugin and the packages it needs straight away. It runs in a ledger once that
  ledger names it with a `plugin` or `fava-extension` line.
- **From a file, Play edition.** **Install from a file** copies a plugin you choose into the app. It is
  listed under **Added from a file**, and stays off until you turn it on.
- **Play edition.** The list shows the plugins but cannot install them, because Google Play does not allow
  downloading code. Add one from a file instead, or use the Expert edition. The Expert edition installs from
  the list only; a plugin added from a file earlier stays under **Added from a file**.

Only pure-Python plugins work in Play. Plugins that need native packages, or that call Android, work in
Expert.

## Changing or removing one

A plugin added from a file has a switch that turns it on or off for the open ledger. The rarer actions are in
its menu, and a plugin installed from the list has **Remove** there.

- **Remove** takes that plugin away and leaves the others as they are, after you confirm.
- **Replace with a file** picks a newer file. The new one stays off until you turn it on, and your current
  copy is kept, so **Go back to the earlier copy** works.
- If a plugin's files change after you added it, Beanbook does not load it. Add it again to use it.

## Updates

- **Check for updates** asks where each plugin came from whether there is a newer version, and shows when it last
  checked. Updating works the same way as replacing: your current copy is kept.
- **Check for updates by itself** is off until you pick Daily, Weekly or Monthly. Android decides the exact time, so
  the interval is a floor, and it runs only with a network and a battery that is not low. It asks the same hosts as
  the button and posts one notice, without names, that opens this page when something is newer. If notifications are
  off, a newer version shows only here. The setting stays on this phone and is not in a backup. The Play edition has
  no such setting.
- **Install plugin updates by themselves** and **Install package updates by themselves** are two more switches, both
  off, and they appear only once a check interval is chosen. Each asks you to confirm, because new code then runs
  without you seeing it first. Plugins and packages are decided separately: one can be on while the other is off.

An update installs by itself only when all of this holds:

- the phone is on an unmetered network, the battery and storage are not low, and Beanbook is not open;
- no install, save, script or Share on Wi-Fi is running;
- the update comes from the same project or repository as the install, from the host that published its digest
  (PyPI), and the digest matches;
- it adds no package the installed version did not already need, and for packages every one in the set is a
  newer version of a package you fetched, never a new one.

Anything else is only announced, and you install it from this page. Plugins from GitHub and Chaquopy's Android builds
publish no digest, so they are never installed by themselves. Plugins added from a file are not updated by themselves
either.

If an update does not load:

- It is undone, one notice says so, and that version is not tried by itself again. The earlier version is kept, as
  for a tap.
- If Android ends the app part way through, the earlier version is put back at the next start.

While an update installs, the same "keep working" notice as for a tapped install is shown, so Android does not end
the app half way. Android only lets a background job show it for some apps, such as those excluded from battery
optimisation, so the setup's last step and the confirmation for either switch offer to ask for that. Where it
refuses, the install carries on without it.

If Beanbook does not know where a plugin came from, use **Set where it comes from** to name its project on
[PyPI](https://docs.pypi.org/) (or **Forget source** to clear it). A plugin added from a file has no source until you
set one.

## Extra Python packages (Expert edition)

Some plugins need libraries the app does not carry, such as numpy or pandas. These packages are other people's code
and run with the app's permissions, like a plugin.

1. In **Extra Python packages**, type the name of the project.
2. Tap **See what it needs**. Beanbook lists what would be downloaded and how much room it takes unpacked.
3. Tap **Download** to fetch it, or **Not now** to leave things as they are.

Fetched packages appear under **Fetched and available to plugins**, where you can:

- **Remove fetched packages**: deletes them all; plugins that need them stop working until you fetch them again.
- **Check for package updates**: works like the plugin check.
- **Update packages**, or **Update** on one package: keeps the version you had, and if the new ones do not load, the
  earlier ones come back by themselves.
- **Go back to** the earlier version, under an updated package: puts back that package alone. It is refused, and says
  why, if a package that is there needs the newer one.

The Play edition installs no extra packages. A plugin that needs one names the missing module and stops.

## If something stops working

- **A plugin stops the ledger from loading.** Turn on **Safe mode** in **More, Plugins**. The ledger then
  loads with no plugins, and nothing is deleted. Turn safe mode off after you remove or fix the plugin.
- **An update does not load.** Use **Go back to the earlier copy** (a plugin) or **Go back to** the
  earlier version under the package.
- **Scripts.** A script has a time limit and can be cancelled. See [scripts](scripts.md).

If a plugin or an extension you rely on is not listed, a report of what you tried helps: see
[plugin compatibility](plugin-compatibility.md) for what a useful report contains.
