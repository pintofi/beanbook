# Editions

Two builds exist, Play and Expert. They read the same ledgers, are both free, and share every
feature except where Google Play's policies decide otherwise. A ledger created in one
opens unchanged in the other, and in desktop Beancount.

## Play against Expert

| | Play | Expert |
|---|---|---|
| Local Beancount and Fava | Included | Included |
| User plugins and extensions | Pure Python only | Pure Python and compatible native packages |
| Android bridge in user Python | Withheld | Available |
| Optional package downloads | None; a plugin can be added from a file | User-confirmed, or automatic if you turn on installing updates by themselves; the in-app list installs plugins instead |
| App updates | Google Play | Signed package, confirmed by you |
| Read bank texts (`RECEIVE_SMS`, asked for when you turn it on) | Not offered | Off until you turn it on, from senders you list |
| Read notifications of banking apps (Notification access) | Not offered | Off until you turn it on, from apps you choose |

The Play edition leaves bank texts and notifications out by choice for now. Google Play restricts SMS permissions to a
few uses that need a declaration and review, so adding them there would be a separate decision.

Everything not in that table is shared: reports, editing, documents, backups, remote mode,
plugins and scripts.

**Choose Play** if you want store-managed updates and your own plugins do not need native
packages or Android APIs.

**Choose Expert** if your plugins need compatible native packages or the Android bridge, you
want packages fetched on demand, and you are comfortable installing a signed build directly.

## Using both editions, or moving between them

The two editions are separate apps with different application IDs (`io.github.pintofi.beanbook` for
Play, `io.github.pintofi.beanbook.expert` for Expert), so they install side by side. Each keeps its own
ledgers and settings, and installing one never changes the other.

To move a ledger, make a backup in one and restore it in the other:

1. In the edition that has the ledger, open **More, Backup** and make a backup. Tick **Also include
   app data** to carry things like entry templates, where entries are saved, and the theme. You choose
   each item. Your passwords and the Share on Wi-Fi sign-in are never included.
2. Copy the `.bcaz` file to the phone if it is not there already, then open the other edition and choose
   **Restore a backup** from **Ledgers** or the first screen.
3. The ledger comes back as a new ledger. Nothing is overwritten.

### What the Play restrictions are, and are not

They are compliance with Google Play's rules about shipping executable code, not a security
boundary. Plugins you supply run as ordinary Python in both editions, with your ledger in
reach. The Play build declines to load native code and withholds the Android bridge because
the store's policy requires it, and the app does not pretend that this sandboxes anything.

[plugin-compatibility.md](plugin-compatibility.md) records which plugins and extensions were
tested and how. [on-demand-packages.md](on-demand-packages.md) covers the Expert package
fetcher, including what it costs in storage.
