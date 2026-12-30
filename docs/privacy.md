# Privacy

The short version: your ledger is a folder of text files on your device, and Beanbook
never sends it anywhere.

This describes the app's behaviour. The [privacy policy on the
website](https://pintofi.github.io/beanbook/privacy.html) says the same things; if the two ever disagree, the
code is the authority and this file is the bug.

## What the project collects

Nothing. There is no account system, no server operated by this project, and no database
anywhere but your device. That is not a promise about careful handling of data received; it is
a statement that none is received.

There is no analytics, telemetry, crash reporting, advertising, attribution, or tracking SDK in
either edition.

Nothing is sold in either edition, so neither contains a billing library, and there is no
licence server or key check to phone home to. If you choose to donate on Ko-fi, that happens in
your browser, on Ko-fi, and the app learns nothing about it.

## What stays on your device

- **Ledger files.** Plain Beancount text in the ledger you created or imported.
- **Documents and receipt photos**, stored inside the ledger tree. The app never reads your
  photo library; it sees images you capture in it or choose yourself in the system picker.
  The camera originals wait in the app's cache while you put a document together and are
  deleted once it is filed. Pages you abandon stay there until you discard them or Android
  clears the cache.
- **Backups**, written where you choose, encrypted with your passphrase if you ask for that.
- **Settings**, including your theme.
- **Bank messages a layout has read** (Expert edition, only if you turn on Read bank texts or Read app notifications):
  the amount, payee and date, for up to 7 days and 20 entries, until you add or dismiss them. The text, its sender and
  the notification are never kept, texts from senders you did not list are passed over, and notifications of apps you
  did not choose are not opened. **From a notification**, under New layout, shows you what your chosen apps are showing
  at that moment, and keeps none of it except the fixed words of a layout you save. Beanbook explains this in the app before Android asks, and sends nothing from a message.
- **One date**: when the app was first opened, so the single mention of donations comes after
  a week (Expert edition), and whether you have answered it.
- **A password for your own server, if you set one.** Encrypted with a key held in the Android
  Keystore, which the app itself cannot read.

The app sets `allowBackup="false"`, so Android's own cloud backup does not copy app-private
storage off the device.

## When the app uses the network

In local mode the app makes no network requests of its own, and works with the network off. The Expert edition
goes online only when you install a plugin or package or check for updates, and on a schedule if you turn on
update checks (off by default). The embedded Fava binds only to `127.0.0.1` on an ephemeral port and requires
a token generated per process, so it is reachable from inside the app and nowhere else, unless you turn on
Share on Wi-Fi (below).

Some buttons, such as Help, Source code and Read more, open a web page in your browser, and only when you tap
them. Your browser then visits that site, which sees your address as with any visit. Beanbook sends nothing with
the link.

There are three ways the app uses the network, and each is one you start or turn on:

**Your own Fava server.** If you enter an address for remote mode, the app connects to it and
sends what is needed to show your ledger, including a username and password if your server asks
for them. That destination is a machine you control. There is no default server to fall back
on.

**Optional Python packages and plugins, Expert edition only.** When you ask for a package or a catalogue
plugin, it is downloaded from the Python Package Index (`pypi.org` and `files.pythonhosted.org`), from
Chaquopy's index of Android builds (`chaquo.com`), or from GitHub (`codeload.github.com`). The request
contains the package name; none of your ledger goes with it. If you turn on checking by itself, the app asks
these hosts on its own at the interval you chose; if you also turn on installing updates by themselves, it
downloads them without asking each time. A download from the Python Package Index must match the hash the
index publishes before it is unpacked. A GitHub archive publishes none, so only HTTPS protects it, and the app
records that. The Play edition never downloads code from anywhere.

**Share on Wi-Fi (incoming connections, off by default).** If you turn this on in More → Share on Wi-Fi, other
devices on the same private Wi-Fi network can open your Reports in a browser. It is read only by default; you
can choose **Can edit** when you start it, which is not remembered and ends when you stop or restart Reports.
It does not start until you start it. It listens only on the phone's private network address, never a public
one. It shows nothing until someone signs in with the username and password you set, it locks out repeated
wrong passwords, and a notification is shown for as long as it is on. It stops when you tap Stop sharing, or
from the notification. The connection is plain `http://`, which is not encrypted: anyone watching that network
could read the pages while it is on, so use it only on a network you trust. Your password is kept only as a
salted hash. Nothing about sharing is sent to the developer or to anyone else, and sharing makes no outgoing
request.

Sharing a document to another app is a fourth transfer, but it happens only when you tap Share
and choose the recipient. Android grants that app read access to the one file.

**App updates are not one of those paths.** Neither edition checks for one, and neither can install
a package: no build requests `REQUEST_INSTALL_PACKAGES`. Play delivers updates for the Play
edition; the Expert edition comes from F-Droid or as an APK from GitHub Releases, so F-Droid offers new
versions, or you download and open them yourself. Android refuses an update signed with a different key from the app
you have.

## `https` and `http`

If the address you enter starts with `https://`, certificate verification is strict. A
certificate error ends the connection, in every build, with no override anywhere in the app.

If the address starts with `http://`, the connection is unencrypted. Anything on the network
path can read and modify it, including your ledger contents and your password. The app tells
you this on screen while you are entering the address.

Cleartext exists because people host Fava on a home network or behind a VPN, where a
certificate for `192.168.1.5` is not a reasonable thing to ask for. It is never inferred, and
never used as a fallback after HTTPS fails. It happens when you type `http://` yourself and at
no other time.

## Permissions

- **Camera**, only for photographing receipts, and only when you open the camera in the app.
- **Storage**, through Android's folder picker, limited to folders you choose.
- **Internet**, used for the cases above. It is required even in local mode because the app
  runs Fava as a local web server on the device itself.
- **Notifications and foreground service**, to show that a save, an install or sharing is
  still going after you leave the app, and to tell you when an entry you set a reminder for
  is due. A check every few hours reads only files on the phone. **Wake lock**, held with a timeout while that work
  finishes. **Network state**, to find the Wi-Fi address when you share Reports.
- **Read texts** (`RECEIVE_SMS`) and **Notification access**, Expert edition only, and only when you turn on Read bank
  texts or Read app notifications. Android asks at that moment, and Notification access is a switch on its own
  Android page. Texts from senders you did not list and notifications from apps you did not choose are not read.
- **Run at start-up**, added by the scheduler library so scheduled backups, reminders and update checks
  continue after a restart.
- **Ignore battery optimisation**, Expert edition only, and only asked for: on the last setup step, and when you
  turn on installing plugin or package updates by themselves. It lets those installs finish without Android
  stopping them. Refusing it changes nothing else.

Neither edition asks to install packages.

## What is deliberately absent

No device fingerprinting, and nothing that would need it: there is no trial to protect.

No advertising identifiers, no analytics or attribution SDKs, and no hidden diagnostic uploads.
Diagnostics stay on the device unless you share them yourself.

No third-party component in the app talks to anyone.

## Deleting your data

Uninstalling removes app-private storage, including any stored server password. Your exported copies, backups,
and mirrored folders are left alone, because they live where you put them. There is no account to close.

## Further reading

[threat-model.md](dev/threat-model.md) sets out the assets, the adversaries considered, the
mitigations, and the risks accepted rather than solved.
