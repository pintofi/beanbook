# Troubleshooting

## The ledger will not load

The error names the file, line and column. Open the file under **More, Files**, fix it, and save. The Home card **Needs attention** lists the errors.

## A save was refused

Either the file changed on disk since you opened it, or the new text does not parse. Beanbook shows the difference or the error and keeps your text. See [Files and the editor](files-and-editor.md).

## A plugin breaks startup

Turn on **Safe mode** in **More, Plugins**. It loads the ledger with no plugins. It stays reachable even if the engine failed to start. See [Plugins](plugins.md).

## Reports are blank

Reports need a recent Android System WebView. Update it from your app store. The rest of the app is not affected.

## The app stopped reading the ledger

Android may have closed part of the app to free memory. Tap **Try again**. If it keeps happening, **More** has **Restart the app**, which closes and reopens Beanbook. Your ledger is not changed; text typed in a form and not saved is lost.

## Reporting a problem

**More, Diagnostics** shows what the app recorded while it ran. Passwords, keys and access codes are removed, and
entries are never included. Nothing is sent unless you share it.

1. Open **More, Diagnostics** and read the list. Tap a line to read it whole and copy it. Hold a line to select it,
   tap or hold others to add them, then copy or share the selection.
2. Use **Share the diagnostic report**, or **Copy all**.

Search and the level chips narrow the list, and **System** shows what Android recorded for the app. After a crash, a
notice at the top says so. **Clear the recorded log** empties it.

## More

- [Known limitations](known-limitations.md)
- [Getting started](getting-started.md)
