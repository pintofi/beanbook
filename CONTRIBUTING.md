# Contributing to Beanbook

Bug reports, patches, and plugin compatibility results are welcome. This file takes you from "I want
to help" to a merged pull request.

- [Ways to help](#ways-to-help)
- [Licence, before anything else](#licence-before-anything-else)
- [Ask first](#ask-first)
- [Quick start, with no setup](#quick-start-with-no-setup)
- [Full setup](#full-setup)
- [From change to merge](#from-change-to-merge)
- [What CI runs, and how to run it yourself](#what-ci-runs-and-how-to-run-it-yourself)
- [Device tests and screenshots](#device-tests-and-screenshots)
- [Constraints a change has to keep](#constraints-a-change-has-to-keep)
- [Project layout](#project-layout)
- [For maintainers: dependencies and releasing](#for-maintainers-dependencies-and-releasing)
- [Further reading](#further-reading)

This is not a plain Android checkout. The app embeds a CPython runtime and two Python packages
that have no upstream Android builds, so a full build needs some setting up. You can get a long way
without it; see the quick start.

## Ways to help

- **Report a bug.** Use the bug report form (**New issue** on the Issues tab). It asks for the app
  version, the edition and the steps. Do not paste your own ledger: a few lines that show the
  problem are better, and nobody has to read your accounts.
- **Report a security problem privately.** Follow [SECURITY.md](SECURITY.md). Do not open a public issue.
- **Suggest a feature.** Use the feature request form, and say what you were trying to do, not only what
  to build.
- **Try it on your phone.** A report of what worked or broke on your phone, Android version and edition is
  useful, particularly on vendor builds of Android and with a screen reader. The Google Play test needs 12
  people for 14 days; see the [Play test](https://github.com/pintofi/beanbook/discussions/categories/play-test).
- **Report a plugin or Fava extension result.** [docs/plugin-compatibility.md](docs/plugin-compatibility.md)
  describes what a useful report contains.
- **Improve the documentation or the website.** Edits to the README, `docs/` and `site/` are pull requests
  like any other. Several numbers and pictures in them are generated or checked by a script, so a change
  can fail CI for a reason that is not obvious; [what CI runs](#what-ci-runs-and-how-to-run-it-yourself)
  lists them.
- **Write code.** Everything below.
- **Translate.** Translations are being set up on [Hosted Weblate](https://hosted.weblate.org/) and are not
  open yet. Please do not send translated `strings.xml` files. See [Translations](#translations).

## Translations

- English is the source: add or change text only in `values/strings.xml`. Weblate writes the `values-*` folders,
  so do not edit them by hand.
- Screen text goes in string resources, with `<plurals>` for counts and a comment where the meaning is not
  obvious. Much older text is still written in the code, so a translated app is part English for now.
- Translations are GPL-2.0-only, like the app. The name and e-mail a translator sets in Weblate become part of
  the public git history.
- Weblate's pull requests are merged with a merge commit, not squashed, so that Weblate recognises its own
  changes.
- Before renaming or removing a translated string, commit and push from Weblate, merge that, then lock the
  component until the change is in.

## Licence, before anything else

The app is **GPL-2.0-only**. Beancount, beanquery, and beangulp are GPL-2.0-*only*, explicitly
not "or later", and they run in-process, so the combined work carries the same terms.

- **GPLv3 code cannot go in.** There is no exception to this.
- Apache-2.0 is not GPL-2.0-compatible for linked code. It is used for build-time tooling and
  for AndroidX, which an Android app cannot avoid; see
  [docs/dev/architecture.md](docs/dev/architecture.md) §7.1 for how that is reconciled.
- Any new dependency needs a licence check before it is added, not after.
- **Your contribution is licensed GPL-2.0-only**, the same as the rest of the project, and you keep the
  copyright on what you wrote. There is no contributor agreement to sign and no sign-off line to add.
  By opening a pull request you say you wrote the change, or have the right to submit it under that licence.

## Ask first

Open an issue and wait for a go-ahead before you write code that touches any of these. A mistake in them
costs user data, the licence position or the release pipeline, and a patch we cannot take is wasted work
for you.

- **Dependencies:** adding or upgrading one, other than the automated bumps, because of the licence check
  and the checksum file.
- **Licensing:** anything that changes the licence position or adds third-party code or assets.
- **Storage and ledger files:** the write path, import, export, backup and restore, and anything that changes
  how files are read or kept.
- **The two editions:** anything that moves the line between Play and Expert.
- **Security surface:** authentication, remote access, plugins, permissions, new network listeners.
- **Release configuration:** signing, secrets, workflows.
- **Large changes:** a redesign of a screen, a new screen, or a refactor across modules.

Small fixes, tests, documentation and bug reports do not need one.

## Quick start, with no setup

You need JDK 21 and the Android SDK (see [Full setup](#full-setup) for the exact version). You do **not**
need the Python wheels or a host Python for the pure-Kotlin modules:

```bash
./gradlew :core-domain:test :core-data:test :core-engine:test :engine-remote:test detekt
```

That covers the data layer, the engine boundary and the static analysis, which is where most patches live.
It was checked with no wheels and no build Python present. Anything that builds the app itself
(`:app:*`) needs the full setup, because the app packages the Python engine.

## Full setup

- **JDK 21.** The Kotlin toolchain is pinned to 21; the app compiles against Java 17 bytecode.
- **Android SDK** with `compileSdk` 37.1. That platform package is named `platforms;android-37.1`
  rather than `android-37`, which trips people up.
- **Gradle 9.9.4**, via the wrapper in this repository. Use `./gradlew`.
- **A host CPython 3.13.** Chaquopy runs pip with it at build time. It is a build tool, not the
  interpreter that ships in the APK.
- **The two cross-built wheels**, `beancount` and `watchfiles`. Neither publishes an Android
  build upstream, so this repository builds them itself.

Two Gradle properties point at the last two:

```
-Pbeancount.buildPython=/path/to/python3.13
-Pbeancount.wheelDir=/path/to/wheels
```

`buildPython` defaults to `~/tools/py313/bin/python3.13` if that file exists, otherwise to `python3.13`
on your `PATH`. `wheelDir` defaults to `~/tools/wheels`. If your setup matches, leave both out.

Build the wheels once:

```bash
tools/build-wheels.sh --out ~/tools/wheels
```

The script checks the machine first and lists everything that is missing at once. It needs:

- network access: everything is fetched with a pinned hash, nothing is taken from your machine;
- `python3` with `venv` (Debian: `python3-venv`);
- `rustup`, for `watchfiles`. A distribution's own `cargo` is not enough, because the Android
  standard library comes from rustup;
- `m4`, and a C compiler that can link a program (Debian: `gcc libc6-dev`);
- the Android NDK `27.3.13750724`, at `$ANDROID_HOME/ndk/27.3.13750724`. If it is not there, the script
  installs it with the SDK command-line tools (`sdkmanager`), or uses the NDK that `ANDROID_NDK_HOME`
  points to.

It also writes `engine-local/requirements-local.lock`, which pins those two wheels for your machine
(the file is untracked on purpose). The other Python dependencies are pinned with hashes in
`engine-local/requirements.lock`, so pip runs in `--require-hashes` mode and any mismatch stops
the build.

Changing a wheel means rebuilding `:engine-local`'s Python assets. Cleaning only `app/build`
leaves the previous `.so` inside the APK while the tests still pass, which is a confusing hour
if you do not know to expect it.

Then build:

```bash
./gradlew :app:assemblePlayDebug :app:assembleExpertDebug
./gradlew :app:assemblePlayRelease :app:assembleExpertRelease
```

Release signing material is not in this repository and never will be. A build without it
succeeds and produces an **unsigned** APK, so that anyone can build without being able to sign
as the project.

## From change to merge

1. **Open or find an issue**, for anything beyond a small fix. A one-line fix or a typo can go straight to
   a pull request.
2. **Branch** from `main` with a short name that starts with the kind of change: `fix/`, `feat/`, `docs/`,
   `tests/` or `build/`, then a few words joined by hyphens (`fix/export-partial-message`).
3. **Commit** with a message that starts with the area, a colon and what changes, in plain words:
   `Export: a stop part-way says how many files were written`. Keep commits small.
4. **Add a test** for the behaviour you changed, where one is practical, and run the
   [checks below](#what-ci-runs-and-how-to-run-it-yourself) that apply to your change.
5. **Open the pull request** against `main`. The template asks what and why, the commands you ran and what
   they printed ("looks fine" is not a result), and the invariants the change must keep. Link the issue
   with `Closes #123` or `Part of #123`. You do not need to edit `CHANGELOG.md`: the maintainer adds the line
   when the change is merged.
6. **Review.** The maintainer reviews every pull request, and `.github/CODEOWNERS` names the areas where a
   mistake costs user data or the release pipeline. Expect questions in those. Push fixes to the same branch.
7. **Merge.** A pull request is merged when its required checks (below) have passed and the review is done. It
   is squash-merged, so the history gets one commit per pull request, titled like your commit with `(#N)`
   added, and the branch is deleted.

Rules that apply to every pull request:

- Everyone taking part in issues, pull requests and discussions is expected to follow the
  [Code of Conduct](CODE_OF_CONDUCT.md).
- Versions are pinned. Upgrades are their own change, with the golden corpus re-run, rather
  than a drive-by bump inside a feature.
- Do not add placeholder implementations presented as finished, disabled or skipped tests,
  swallowed exceptions, or blanket lint suppressions.
- New user-facing surfaces need accessibility semantics. There is an automated gate at normal
  and 200% font size, and it carries a negative control that fails if the checks stop biting.
- Say what you actually ran. Commands and their results are more useful than an assurance that
  something was checked.

## What CI runs, and how to run it yourself

Seven checks must pass on a pull request: *Build both editions*, *Cross-build the Android wheels*, *Kotlin
unit tests + boundary gate*, *Python engine tests*, *Secret and TLS-bypass scan*, *Two builds of the same commit
are identical* and *Workflows are valid*. Here is what is behind them and the command for each.

**Kotlin unit tests and static analysis** (needs the full setup for `:app`):

```bash
./gradlew :core-domain:test :core-data:test :core-engine:test \
          :engine-remote:test :app:testPlayDebugUnitTest
./gradlew detekt :app:verifyPlayFlavorBoundaries
./gradlew :app:lintPlayDebug :app:lintExpertDebug
```

`detekt` gates CI and is attached to no other task, so it is easy to forget until a pull request goes red.
Every rule that is switched off is named in `config/detekt.yml` with a reason.
`:app:verifyPlayFlavorBoundaries` is the Play edition's policy boundary, a build gate rather than a lint.

**Python engine tests.** The interpreter needs Beancount and Fava at the versions the app ships, because some
cases load a ledger that uses a Fava plugin:

```bash
pip install "beancount==3.2.3" "fava==1.30.15"
python -m unittest discover -b -s engine-local/src/test/python
python tools/gen-link-cases.py --check
```

**The golden corpus** checks the app's parsing against upstream Beancount (CI runs it weekly):

```bash
python tools/corpus/generate.py --out corpus
python tools/corpus/differential.py verify
```

**Documentation, the website and generated files.** A pull request that touches these can fail a check that
looks unrelated. Each script says how to fix what it reports:

| If you changed | Run | Needs |
|---|---|---|
| A version, a dependency, a README badge | `python3 tools/check-versions.py --require-badges` (`python3 tools/badges.py` redraws the badges) | `pip install fonttools brotli` |
| Tests (added, removed) | `python3 tools/check-test-counts.py --write`, and commit the README | |
| `CHANGELOG.md` | `python3 tools/changelog-links.py` | |
| `tools/prerelease.py`, or a `versionCode` | `python3 tools/test_prerelease.py` | |
| The bundled package list or a Python lock | `python3 tools/bundled-packages.py --check` | |
| A page under `site/` | `python3 tools/site-seo.py check`, then `python3 tools/site-seo.py sitemap` | |
| The README's speed chart or table | `python3 tools/speed-figures.py --check` | `pip install fonttools brotli` |
| The README's tour animation | `python3 tools/build-tour.py --check` | `pip install fonttools brotli` |

`check-test-counts.py` counts a test if it is a `@Test` function or a `test*` method in a `unittest.TestCase`;
commented-out and `@Ignore`d ones do not count. A new test source set must be added to the table at the top of
the script, which also says where CI runs it.

**Everything at once, nearly.** `./tools/run-ci-locally.sh .github/workflows/verify.yml` runs each step of a
workflow in order. It is not a GitHub runner, and three of its 24 steps cannot pass on a developer machine
(they need `rustup` or variables that GitHub provides), so a good result is "21 passed, 3 failed, and those
3". It also rewrites `engine-local/requirements-local.lock`, and the next Gradle build then fails with a hash
error that looks like a supply-chain alarm. Put the file back with
`python3 tools/lock-python.py --refresh-local --wheel-dir ~/tools/wheels`. The header of the script has the
details.

## Device tests and screenshots

Instrumentation tests need a device or emulator. They run every Monday on API 29 and 36
(`.github/workflows/weekly.yml`), outside the required checks, and a maintainer can start that run by hand
from the Actions tab on a branch of this repository. If you cannot run them yourself, say so in the pull
request. For a change to screens, the engine or storage, the maintainer runs them on your branch before
merging. Gradle refuses to run with several devices attached, and Wi-Fi ADB changes port on reconnect, so pin
the serial:

```bash
export ANDROID_SERIAL=<serial from adb devices>
./gradlew :app:connectedExpertDebugAndroidTest
```

Use the emulator the weekly run uses: a Pixel 6 profile with Google APIs, 4 GB of RAM and animations off
(`adb shell settings put global window_animation_scale 0`, and the same for `transition_animation_scale` and
`animator_duration_scale`). A smaller screen or less memory has hung or crashed the run on a developer machine.

A few tests need something a fresh emulator cannot provide. They are written to fail with the reason rather
than pass quietly:

- `SafExportTest`, `ScriptWithMissingModuleTest` and `ZakatExtensionTest` are skipped by the weekly run
  (see `tools/weekly-instrumentation.sh`), so they fail locally unless you set up what they need.
  `SafExportTest` writes through a real `DocumentsProvider`, so it needs a folder granted to the app once per
  device. The grant is persistable, so only the first run opens the system picker. Android refuses to grant
  `Download` and the other shared collections, so create a folder in the picker and grant that one.
  `ScriptWithMissingModuleTest` needs a script pushed with `adb push commodities.py /data/local/tmp/`, and
  `ZakatExtensionTest` needs `beancount_zakat.zip` pushed the same way, and network access.
- `WheelFetcherTest`, `BeangrowOnDeviceTest`, and one case in `FavaExtensionTest` need network
  access, because they exercise the on-demand package installer and there is no other way to
  test it. `BeangrowOnDeviceTest` fetches 37 MB the first time and reuses it afterwards.

`./gradlew :benchmark:connectedBenchmarkAndroidTest` times a cold start and a scroll of the release-like
build. It times whatever ledger that install holds, and on an emulator needs
`-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR`; emulator figures
compare two builds on one machine and say nothing about a phone.
If dependency verification refuses that task, build with `:app:assembleExpertBenchmark
:benchmark:assembleBenchmark` and run the test APK directly:

```bash
adb install -r app/build/outputs/apk/expert/benchmark/app-expert-x86_64-benchmark.apk
adb install -r -t -g benchmark/build/outputs/apk/benchmark/benchmark-benchmark.apk
adb shell appops set io.github.pintofi.beanbook.benchmark MANAGE_EXTERNAL_STORAGE allow
adb shell am instrument -w -e androidx.benchmark.suppressErrors EMULATOR -e no-isolated-storage true \
  io.github.pintofi.beanbook.benchmark/androidx.test.runner.AndroidJUnitRunner
```

`ScreenshotTest` draws the main screens (Home, Journal, Balances, Documents, More, Add entry) in
light and dark at normal and double text size and compares them with the pictures in
`app/src/androidTest/assets/screenshots`. It only runs on API 36, where the pictures are drawn, and
the weekly job reports a difference as a failure, not a block. A pull request that changes screen code
also runs it alone (`.github/workflows/screenshots.yml`), so a stale picture shows up on that pull request
instead of the next Monday; that check is not required either. A failing run keeps what was drawn and a picture with the differing
pixels in red.

If you changed how a screen looks on purpose, say so in the pull request and the maintainer redraws
the pictures: the workflow that draws them (the weekly one, started by hand with "Draw the screenshots
again" ticked) can only be started by someone with write access to this repository. When the pictures
are redrawn they go into the same pull request as the code, so a reviewer sees them.

The pictures in the README (`docs/assets/screenshots`) and the store listing
(`fastlane/metadata/android/en-US/images/phoneScreenshots`) are drawn from the same sample ledger as
the site's, on an emulator, with one command each: `python3 tools/capture-screens.py --profile readme` and `--profile fdroid`
(see `fixtures/site-screenshots/README.md` for what the emulator needs).

All of them, the widget pictures, the tour, the feature graphic, the social preview and the Balance Sheet comparison
are redrawn once per release with `tools/release-images.py` ([Releasing](#releasing), step 4). A contributor changing
a screen does not need to run it. `tools/check-site-screens.py`, which CI runs, warns when the app's screens have
changed since the pictures were drawn; the warning does not fail the build.

## Constraints a change has to keep

These are the things most likely to make an otherwise good patch unmergeable.

**Money is `Decimal`.** Binary floating point must not touch an amount at any layer.

**Nothing reports success before it is durable.** A write is locked, snapshotted, journalled,
written to a temporary file and fsynced, atomically renamed, and re-parsed. Only then does the
app say it worked. On failure the snapshot is restored.
[docs/dev/storage-and-backup.md](docs/dev/storage-and-backup.md) §3 has the protocol.

**A failed operation leaves the previous valid project recoverable**, and a retried write does
not create a duplicate entry.

**Unknown syntax survives.** Directives the app has no editor for, along with metadata,
comments, whitespace outside an edited region, `include` directives, and relative document
paths, all have to come through editing, export, and backup intact.

**The edition split is a build gate.** `:app:verifyPlayFlavorBoundaries` fails the build if the
Play edition gains the ability to install native code, download code from a network source,
expose the Android bridge to user Python, or self-update. Plugin loading is shared code
parameterised by a policy type rather than two implementations. Note that these are Play policy
compliance, not a security sandbox, and the UI must not suggest otherwise.

**Security rules that are not negotiable.** The loopback Fava binds `127.0.0.1` on an ephemeral
port with a per-process token, never a LAN interface. The Fava WebView keeps file and content
access off, universal file access off, `mixedContentMode = NEVER_ALLOW`, an origin allowlist,
and no JavaScript bridge. Certificate errors on an `https://` address are fatal in every build,
and no `trustAll` TLS code may exist anywhere in the repository, which CI scans for. No
telemetry, analytics, crash uploads, or ads, in any edition. No secrets in source, logs,
backups, screenshots, or diagnostics.

## Project layout

Eight Gradle modules, with the dependency direction described in
[docs/dev/architecture.md](docs/dev/architecture.md) §6:

| Module | Contents |
|---|---|
| `core-domain` | Pure Kotlin. Holds the data invariants. |
| `core-data` | Workspace layout and project files |
| `core-engine` | The engine boundary and the flavor policy types |
| `engine-local` | Chaquopy, Beancount and Fava, the loopback server |
| `engine-remote` | Hardened client for a self-hosted Fava |
| `scanner` | OpenCV document detection and the page pipeline |
| `app` | Compose shell, with the `play` and `expert` flavors |
| `benchmark` | On-device start and scroll timings of the release-like build; in no APK |

The engine runs in its own process. That is deliberate and load-bearing for the licence
position as well as for stability; `docs/dev/architecture.md` §5 and §7.1 explain why.

Patches to upstream Python packages live in `patches/`, one file per patch, documented and
rebasable. The project does not fork upstream.

## For maintainers: dependencies and releasing

### Gradle dependency checksums

`gradle/verification-metadata.xml` holds the SHA-256 of every library and plugin the build
downloads, and Gradle refuses one that does not match. A dependency change therefore also
changes that file, in the same pull request. Regenerate it by running the tasks CI runs with
`--write-verification-metadata sha256`, then review the diff: only the artifacts you meant to add
or change should appear.

```bash
./gradlew --write-verification-metadata sha256 -Pbeancount.wheelDir="$HOME/tools/wheels" \
  :app:assembleExpertRelease :app:assemblePlayRelease :app:assembleExpertDebugAndroidTest \
  :app:assemblePlayDebugAndroidTest :app:lintPlayDebug :app:lintExpertDebug \
  :app:testPlayDebugUnitTest :core-domain:test :core-data:test :core-engine:test detekt \
  :app:assembleExpertBenchmark :benchmark:assembleBenchmark
```

The checksums are recorded the first time an artifact is seen, so they catch a later change to
an artifact, not one that was already wrong when first downloaded. Signatures are not checked.

### Releasing

A release is a tag, but the text is written before it. Before step 1, read the tour pages (`tour_*` in `strings.xml`,
laid out in `TourSheet.kt`), `docs/`, `site/` and the README against what the release changed, and fix what is
stale: a change a person can see updates the pages that describe it in the same pull request, and this is the
last check. Publishing the release also copies the user pages in `docs/` to the Wiki (`tools/wiki.py`); never edit the Wiki itself.
For version `x.y.z`:

1. Raise `versionName` and `versionCode` in `app/build.gradle.kts` (the code to the next multiple of 100, so 11 is
   followed by 100 and then 200; the numbers between belong to [prereleases](#prereleases), and CI refuses one of
   them here). For `x.y.0`, also replace
   `NEW_FEATURES` in `app/.../about/NewFeatures.kt` with this release's page: its strings go in `strings.xml`,
   and each feature gets a specimen in `NewFeatureSpecimens.kt`, drawn with the app's own components and
   invented values, never with real ledger data. Delete the previous page's strings and specimens. A release
   with nothing to show sets an empty list. The unit test `NewFeaturesTest` fails without one or the other.
2. Move the `[Unreleased]` entries of `CHANGELOG.md` under a new `## [x.y.z] - YYYY-MM-DD`
   heading, newest version first, and leave `[Unreleased]` empty at the top. The file follows
   [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/) and Semantic Versioning. Group
   entries under `### Added`, `### Changed`, `### Deprecated`, `### Removed`, `### Fixed` and
   `### Security`, and leave out a section with nothing in it. List every deprecation, removal and
   breaking change, even a small one. An entry that only the Expert edition has starts with
   `Expert edition:`, and the Play build leaves it out of the "What's new" sheet. A release that had to be pulled keeps its heading with
   ` [YANKED]` after the date. Write for the people who use the app, not as a commit log. Every
   entry ends with the pull request or issue it came from, written as `([#93], fixes [#69])`. Add
   one `fastlane/metadata/android/en-US/changelogs/<code>.txt` for each of the three codes (`<code>`
   is the release number followed by 0, 1 and 2). Then run `tools/changelog-links.py`, which writes
   the link definitions at the bottom, so each `[x.y.z]`, `[Unreleased]` and `[#N]` is a link. CI runs
   the same script with `--check` and fails on a missing date, an unknown or empty section, an entry
   with no reference, or a stale link; it runs again on the tag.
3. Write the summary that opens the release in `release-notes/x.y.z.md`: a few plain sentences
   on what the release is for, whatever its size. The rest of the release text is built by the
   release workflow from the version's section in `CHANGELOG.md` (its types as headings, `[#93]`
   turned into a link GitHub shows), followed by the same Download table with each file's checksum,
   Verify section and compare link every release has. The workflow stops, before the build, if the
   summary is missing, and stops if the changelog section is missing or empty.
4. Redraw the pictures on the release branch, after step 1: start the `images` workflow on it (Actions, images,
   Run workflow), then `python3 tools/release-images.py --fetch <run id>`, look through the pictures, the before-and-after
   sheet and `notes.png` (every screenshot note beside its picture: is each sentence still true?), and
   commit. A step that fails there can be run on your own emulator with
   `python3 tools/release-images.py --steps <step> --fava <desktop fava>`. Verify and the release workflow fail
   until every set is from the new version.
5. Update `ROADMAP.md` and the README checklist. The F-Droid recipe is not edited by hand for a
   release: its `AutoUpdateMode: Version` and `UpdateCheckMode: Tags` (stable tags only) make F-Droid's updater add the
   new version's two builds, at the commit the tag points at, and raise `CurrentVersion` and
   `CurrentVersionCode` itself (`docs/dev/fdroid.md` has the details). Its builds download the APKs from the
   GitHub release, so that release has to be published before they can pass.
6. Tag `vx.y.z`. The workflow builds and signs the APKs and drafts the release from
   `.github/release-notes-template.md`: your notes, a download table, the certificate fingerprint,
   the checksums and a link to the changes since the previous release. A person reads the draft and publishes it.

### Prereleases

`.github/workflows/prerelease.yml` runs every day. Its first job builds nothing: `tools/prerelease.py check` looks for
an entry under `[Unreleased]` that cites a pull request or issue the changelog at the latest tag, stable or
prerelease, does not cite. It stops there if there is none, if only documentation changed since that tag, if a
release is being made (its version is not tagged, or its draft is not published), or if the verify run of that commit
of `main` has not passed. Otherwise `release.yml` runs the same gates, build and signing as for a release, and
publishes a GitHub prerelease with the new entries as its text. No one reads a draft first.

- **Version.** After 1.1.1 they are 1.1.2-beta1, 1.1.2-beta2 and so on, even if the next release turns out to be
  1.2.0. The `versionCode` is the stable one plus that number, so each installs over the one before it and the next
  stable release installs over all of them. The version is written at build time only: the tag marks `main`'s own
  commit, where `app/build.gradle.kts` still names the last stable release.
- **What was already included** is read from the tags. Rewording, moving or removing an entry does not count as new,
  and a run that failed before publishing leaves no tag, so the next one tries again.
- **By hand.** Actions, prerelease, Run workflow, on `main`. `check` only says what is due, `build` keeps the APKs
  with the run for seven days without making a release, `publish` does what the schedule does.
  `python3 tools/prerelease.py check` gives the same answer locally; it needs `gh` and the tags (`git fetch --tags`).
- **To stop them,** disable the workflow in the Actions tab.

## Further reading

| Document | Contents |
|---|---|
| [docs/help.md](docs/help.md) | The user guide index. The app's Help opens it, so a page or heading is never renamed |
| [docs/dev/architecture.md](docs/dev/architecture.md) | Components, trust boundaries, process model, dependency direction |
| [docs/dev/storage-and-backup.md](docs/dev/storage-and-backup.md) | Workspace layout, atomic writes, SAF import and export, archives |
| [docs/dev/threat-model.md](docs/dev/threat-model.md) | Assets, adversaries, mitigations, accepted risk |
| [docs/dev/distribution.md](docs/dev/distribution.md) | Edition matrix, update channels, the Play payment rules |
