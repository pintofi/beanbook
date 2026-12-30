# Share on Wi-Fi

Share on Wi-Fi lets another device on the same private Wi-Fi network, such as a laptop, open your Reports in
its browser. It is off until you turn it on, in both editions. [Privacy](privacy.md) and the
[threat model](dev/threat-model.md) describe what it opens and what it does not.

## Start sharing

1. Open **More, Share on Wi-Fi**.
2. Set a username and password and tap **Save sign-in**. The password is kept on the phone only as a
   hash. Nothing can sign in without it.
3. Decide whether the other device may change your ledger. The default is read only: the other device
   can look and search, and nothing can be changed from it. Choosing **Can edit** shows a confirmation
   first, because the connection is not encrypted.
4. Tap **Start sharing**. The screen shows an address under "Open this address on the other device".
5. On the other device, connected to the same Wi-Fi, type that address into a browser and sign in.

A notification stays on for as long as sharing is on.

## Stop sharing

Tap **Stop sharing** on the screen, or use the notification. Every signed-in browser is signed out when
sharing stops.

## Good to know

- **The connection is plain `http://`.** Anyone watching that network could read the pages while it is on.
  Use it only on a network you trust.
- **Read only is chosen at every start.** Beanbook does not remember Can edit. If Reports restart, or you move
  to another network, the share goes back to read only, and the screen says so. Stop and start sharing to
  allow editing again.
- **With Can edit,** anyone signed in on the other device can change your ledger until you stop sharing.
  Each change is saved the way the app saves, with Undo.
- **Only private networks.** Beanbook uses the phone's private Wi-Fi or Ethernet address and refuses to
  start on any other.
- **Wrong passwords are limited.** Repeated wrong passwords are locked out.
- **Nothing goes out.** Sharing makes no outgoing request, and nothing about it is sent to anyone.
