# Installing, checking a download and updating

Beanbook's Expert edition comes from two places. The Play edition is not published yet
([editions](editions.md)).

## Where to get it

- **F-Droid:** [Beanbook on F-Droid](https://f-droid.org/en/packages/io.github.pintofi.beanbook.expert/).
  F-Droid builds the app itself and adds each version some time after its release.
- **GitHub:** [the latest release](https://github.com/pintofi/beanbook/releases/latest) has an APK per
  processor type.

## Which APK

Each release lists three files:

| File | Use it on |
|---|---|
| `beanbook-<version>-arm64-v8a.apk` | Phones and tablets with a 64-bit ARM processor, which is nearly every current Android phone |
| `beanbook-<version>-x86_64.apk` | Emulators and devices with a 64-bit Intel or AMD processor |
| `beanbook-<version>-universal.apk` | Any of them, at a larger download |

If you are not sure, take the universal one.

## If Android blocks the install

The Expert edition can read bank texts and the notifications of banking apps, both off until you turn them on. An app
that declares those permissions is one Google Play Protect treats with suspicion. On some phones it refuses to
install it from a file or a browser, with "App blocked to protect your device" and no *Install anyway* button.
Nothing is wrong with the download. Either:

- **Install from a computer.** Turn on USB debugging, connect the phone, and run
  `adb install beanbook-<version>-arm64-v8a.apk`.
- **Pause Play Protect for the install.** In the Play Store, open your profile picture, then *Play Protect*, then the
  gear icon, and turn off *Scan apps with Play Protect*. Install the APK and turn scanning back on.

On Android 13 and later there is a second step. An app installed from a file has its text and notification
permissions held back until you allow them: open *Settings, Apps, Beanbook*, tap the three-dot menu, and choose
*Allow restricted settings*. Then turn on Read bank texts or Read app notifications in More, Entry files. When
Android has held a permission back, Beanbook says so and offers a button to App info.

The Play edition declares neither permission, so this does not apply to it
([editions](editions.md)).

## Checking a download

Each release page lists the SHA-256 of every file and the SHA-256 of the signing certificate.

- **Check the file.** `sha256sum beanbook-<version>-arm64-v8a.apk` must print the number beside that file in
  the release table. To check all files at once, download `checksums.txt` from the release and run
  `sha256sum -c checksums.txt` in the same folder.
- **Check the signer.** `apksigner verify --print-certs beanbook-<version>-arm64-v8a.apk` prints the
  certificate. Its SHA-256 must match the fingerprint on the release page. `apksigner` is part of the
  Android SDK build tools.

A different number means the file is not the one that was published. Delete it and download it again.

## Updates with Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) installs and updates apps straight from their GitHub releases.
In Obtainium choose *Add app*, paste `https://github.com/pintofi/beanbook`, and open the app's options. Each release
carries three APKs, so set *Filter APKs by regular expression* to `arm64-v8a` (or `universal`) and Obtainium takes
one. It checks the release page for new versions and offers each as an update. Obtainium installs the file itself,
so the first install can meet the Play Protect block above.

## Prereleases

Between releases, GitHub also has prereleases of the Expert edition, such as 1.1.2-beta1. They are built from the
current code after the same checks as a release and signed with the same key, and are marked *Pre-release* on the
[releases page](https://github.com/pintofi/beanbook/releases). The link to the latest release and F-Droid never lead
to one.

- **Install one** like any other APK. It installs over the release you have and keeps your ledgers.
- **With Obtainium,** turn on *Include prereleases* in the app's options and leave *Sort method* at *Release date*.
  With it off, Obtainium only offers releases.
- **Going back.** The next release installs over a prerelease. Android does not install an older version over a newer
  one, so returning to the release before it means removing the app, which also removes the ledgers inside it. Make
  a backup first ([uninstalling](#uninstalling)).

## Updating

- **From F-Droid:** the F-Droid app offers the update when F-Droid has built it.
- **From GitHub:** download the new APK and open it. Android installs it over the old version and keeps
  your ledgers. It refuses a file signed with a different key, which is why the signer check above is
  worth doing once.

Beanbook does not update itself. In the Expert edition you can switch on a background check for newer plugins
and packages (Plugins, **Check for updates by itself**); it only posts a notice, and installing is still a tap.

## Uninstalling

Removing the app from Android also removes the ledgers stored inside it. Make a backup first (More, Backup),
or turn on Auto-mirror, which keeps a copy in a folder you choose ([getting started](getting-started.md)).
