# Home-screen widgets

Beanbook has two widgets. Add either from your launcher's widget picker, as for any app.

- **Balances** shows one account, or several in a list that scrolls, with **+** to add an entry. When you
  add it, you pick the accounts under **Which balances?**; the search box filters them by name.
- **Net worth** shows your net worth, with **+** to add an entry. It has no settings screen.

Both show **Units**, **At cost** and **Market value** buttons. Tap one to change what that widget shows.
The row is left out on a widget too short to hold it.

## Where the numbers come from

A widget never starts the ledger engine. Each time Beanbook reads your ledger successfully it saves a small
summary for the widgets to draw, and the widgets read only that. So:

- If you have never opened the app, or have not opened it since adding the widget, it asks you to open the
  app once so it can read your ledger.
- A widget shows the figures from the last successful read, and says when that was, rather than implying
  it is live. Open the app to refresh them.
- Widgets hide amounts on the lock screen.

## Colours

The Net worth widget stands on the accent colour. When dynamic colour is on, widgets take their colours from the system palette. On Android 14 and later they
follow the system's light or dark setting.
