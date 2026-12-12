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

## Checking a download

Each release page lists the SHA-256 of every file and the SHA-256 of the signing certificate.

- **Check the file.** `sha256sum beanbook-<version>-arm64-v8a.apk` must print the number beside that file in
  the release table. To check all files at once, download `checksums.txt` from the release and run
  `sha256sum -c checksums.txt` in the same folder.
- **Check the signer.** `apksigner verify --print-certs beanbook-<version>-arm64-v8a.apk` prints the
  certificate. Its SHA-256 must match the fingerprint on the release page. `apksigner` is part of the
  Android SDK build tools.

A different number means the file is not the one that was published. Delete it and download it again.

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
