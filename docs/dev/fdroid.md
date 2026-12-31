# F-Droid and fastlane

## The `fastlane/` folder

`fastlane/metadata/android/en-US/` holds the store text in the layout both F-Droid and Google
Play (through fastlane `supply`) read: `title.txt`, `short_description.txt` (80 characters at
most), `full_description.txt`, `changelogs/<versionCode>.txt` and `images/`. It is the one
source for listing text; write to it, not to a store console. A new release adds
`changelogs/<versionCode>.txt` for its `versionCode`.

`images/` holds the icon, the feature graphic and eight phone screenshots. Seven-inch and
ten-inch screenshots are optional and not present.

## Status

The Expert edition is listed on F-Droid at
<https://f-droid.org/en/packages/io.github.pintofi.beanbook.expert/>: version 1.0.1 was added on
2026-10-22. The recipe's pipeline passed on 2026-10-15, including the build job, which
cross-built the wheels, built the APK from source and checked it against the signed APK on the
GitHub release ([pipeline](https://gitlab.com/fdroid/fdroiddata/-/pipelines/2952392596)).

What F-Droid sees:

- **No proprietary libraries.** Billing and ML Kit are gone; nothing from Google Play services
  is linked.
- **Licence.** GPL-2.0-only with no additional permissions.
- **Source build of the Python layer.** The embedded engine needs `beancount` and `watchfiles`
  cross-built for Android (`tools/build-wheels.sh`, pinned sdists and backends) and Chaquopy's
  Gradle plugin; the recipe runs that script and fetches the pinned Chaquopy wheels.
- **Edition.** The Expert edition, which fetches Python packages from the network only when
  the user asks, and runs user scripts. The Play edition is not submitted here.
- **Signing.** The app signing key is a repository secret used by the release workflow, with an
  offline backup. The recipe lists the certificate in `AllowedAPKSigningKeys`, so F-Droid
  verifies its own build against ours and publishes the signed APK.

## The recipe

`fdroid/io.github.pintofi.beanbook.expert.yml` is the fdroiddata build recipe for the **Expert
edition** (application ID `io.github.pintofi.beanbook.expert`). It points `Binaries` at the signed
APK on the GitHub release and lists the project's signing certificate in
`AllowedAPKSigningKeys`, so F-Droid can verify its own build against ours and publish the
signed APK. Expert can install Python packages and run user scripts when the user asks; the
maintainers have been told.

### Building the wheels on F-Droid's server

F-Droid's SDK has no Google `cmdline-tools`, which is what the Android CPython toolchain uses
to install the NDK. `tools/build-wheels.sh` therefore also accepts an NDK 27 supplied through
`ANDROID_NDK_HOME` (the recipe's `ndk:` line) and links it into a private SDK directory. The
recipe installs `rustup` and runs `rustup default stable` so the Android standard library can be
added for `watchfiles`. The recipe asks for NDK r27d; F-Droid's build server does not have it
preinstalled, so its log says `Android NDK version 'r27d' could not be found!` and then
downloads and installs it as 27.3.13750724. That warning is expected. The recipe pins the
v1.0.0 tag by commit.

### Reproducible wheels

The wheels are byte-for-byte reproducible, which is what F-Droid's `Binaries` check needs.
`tools/build-wheels.sh` fixes `SOURCE_DATE_EPOCH`, makes cibuildwheel's temporary directory names
count instead of being random, drops the GNU build-id from beancount's extension (a patch), and
pins the Rust compiler. The NDK is r27d (27.3.13750724), the same as the release build. Checked
2026-10-15: two builds on one machine, and a build on a second machine against the wheels
GitHub's runner built, are identical for all four wheels. An unsigned universal APK built from
those wheels in two different checkout paths is identical too. F-Droid's own build of the
Expert edition was compared with the signed APK in the pipeline above ("compared built
binary to supplied reference binary successfully").

### One APK per processor type (from 1.0.1)

From 1.0.1 the recipe builds the arm64-v8a and x86_64 APKs separately, instead of the universal
one, so a phone downloads only its own libraries. Each file has its own `versionCode`, derived
in `app/build.gradle.kts` as the release number times ten plus a suffix: 1 for arm64-v8a, 2 for
x86_64, and 0 for the universal APK and the Play bundle. Release 2 (version 1.0.1) is
therefore 21 and 22. x86_64 has the higher suffix on purpose: a device that can run both ABIs
(an emulator, a Chromebook with ARM translation) installs the highest code it can run, and that
must be its native build. Version 1.0.0 shipped as a single universal APK with versionCode 1, which
is below every later code, so existing installs update.

The release workflow checks each APK's code with `aapt2` before it publishes anything. The store
text for a code is read from `changelogs/<versionCode>.txt`, so each release adds one file for
each of its three codes.

For each release the recipe has one `Builds` entry per ABI, each pointing at its own file on
the GitHub release through `binary:`. This is the shape to submit to `fdroiddata` once the
release commit exists; the commit, and the final recipe text, are filled in at release time. Only the
latest version is kept in the submitted metadata: the fdroiddata maintainers ask for the old
versions to be replaced by the new ones, so each release swaps the two entries instead of adding
two. The finished entries are in `fdroid/io.github.pintofi.beanbook.expert.yml`; F-Droid's server has not yet built
this layout:

```yaml
Builds:
  - versionName: 1.0.1
    versionCode: 21
    commit: <commit that v1.0.1 points at>
    binary: https://github.com/pintofi/beanbook/releases/download/v%v/beanbook-%v-arm64-v8a.apk
    output: build/outputs/apk/expert/release/*arm64-v8a*.apk
    # subdir, sudo, init, gradle, prebuild and ndk as in the recipe file
  - versionName: 1.0.1
    versionCode: 22
    commit: <commit that v1.0.1 points at>
    binary: https://github.com/pintofi/beanbook/releases/download/v%v/beanbook-%v-x86_64.apk
    output: build/outputs/apk/expert/release/*x86_64*.apk
    # the same remaining fields
```

`Binaries` at the top of the recipe is replaced by these per-entry `binary:` lines, and
`CurrentVersionCode` becomes 22.

`checkupdates` reads `versionCode = 2` from `app/build.gradle.kts` at the tag, which is the
release number, not the code of either APK. Without help it reports "current version is newer:
old vercode=22, new vercode=2" and fails. The recipe therefore carries

```yaml
VercodeOperation:
  - 10 * %c + 1
  - 10 * %c + 2
```

which turns the 2 into 21 and 22, the same arithmetic as `app/build.gradle.kts`. The entries
must stay in ascending order of code (arm64-v8a, then x86_64), because `AutoUpdateMode` copies
the last entries and gives them the sorted codes in that order. With this, `fdroid rewritemeta`
leaves the file unchanged and `fdroid checkupdates` reports no error against `v1.0.1`.

`UpdateCheckMode: Tags ^v\d+\.\d+\.\d+$` leaves out the tags of prereleases (`v1.1.2-beta1`). At such a tag the build
file still names the last stable release, so without the pattern F-Droid could build that release from the
prerelease's commit, and the result would not match the published APK.
