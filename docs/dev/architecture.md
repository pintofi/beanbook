# Architecture

Verified against upstream on **2026-08-16**.

---

## 1. Verified upstream facts

| Component | Pinned version | License | Android status |
|---|---|---|---|
| Chaquopy | 17.2.0 (2026-10-26) | MIT | Python 3.10–3.15, minSdk 24, AGP 7.3–9.5 |
| CPython | 3.13 (via Chaquopy) | PSF | Runtime supplied by Chaquopy |
| Beancount | 3.2.3 | **GPL-2.0-only** | ❌ No Android wheel: **must cross-build** (meson-python, bison ≥3.8, flex ≥2.6.4, C++) |
| Fava | 1.30.15 | MIT | ✅ pure-Python `any` wheel |
| Beanquery | 0.2.0 | GPL-2.0 | ✅ `any` wheel (Fava requires `<0.3`) |
| Beangulp | 0.2.0 | GPL-2.0 | ✅ `any` wheel |
| watchfiles | 1.2.0 | MIT | ❌ Rust/PyO3: **must cross-build** or shim |
| cheroot | 11.1.2 | BSD | ✅ `any` wheel |
| simplejson | 3.20.2 | MIT/AFL-2.1 | ✅ `any` wheel (pure fallback) |
| protobuf | not pinned | BSD-3 | ✅ `any` wheel. Only the Expert edition fetches it from PyPI, on demand, for beangrow reports; it is not shipped |
| numpy / pandas / scipy / matplotlib | Chaquopy repo | BSD-family | ✅ prebuilt Android wheels |
| beangrow | — | GPL-2.0 | **Not shipped in either edition; Expert installs it on demand.** It imports `scipy` for one call and no scipy build exists for CPython 3.13 on Android, so a patched copy is used ([on-demand-packages.md](../on-demand-packages.md)) |

Sources: [Chaquopy versions](https://chaquo.com/chaquopy/doc/current/versions.html),
[Chaquopy wheel index](https://chaquo.com/pypi-13.1/), PyPI JSON API,
[Beancount COPYING](https://github.com/beancount/beancount/blob/master/COPYING),
[Fava pyproject](https://github.com/beancount/fava/blob/main/pyproject.toml),
[Play target API policy](https://support.google.com/googleplay/android-developer/answer/11926878).

### 1.1 Licensing conclusion

Beancount's `COPYING` states GPL **v2 only**, explicitly *not* "v2 or any later version".
Beanquery and Beangulp are also GPL-2.0. The engine runs in-process with the app, so the
distributed APK is a combined work: **the application is licensed GPL-2.0-only.** GPLv3
is incompatible and must not be introduced. All third-party Android dependencies must be
GPL-2.0-compatible (Apache-2.0 is *not* GPL-2.0-compatible; see §7.1 for the
consequence, which is real and constrains dependency choice).

### 1.2 The two hard build problems

Everything else installs as an ordinary pure-Python wheel. The entire native risk of this
project is:

1. **Beancount's C++ parser**: meson-python build backend, bison/flex-generated sources,
   cross-compiled for `aarch64-linux-android21+` and `x86_64-linux-android21+` via
   Chaquopy's `build-wheel` tool. This is the part that shapes the architecture.
2. **watchfiles' Rust extension**: cross-compiled with maturin against the NDK.
   *Mitigation already identified:* `fava.core.watcher` provides a pure-Python polling
   `Watcher`, selected by `FavaLedger(poll_watcher=True)`. `watchfiles` is only imported
   at module scope, so a ~30-line import shim providing `Change`, `DefaultFilter`, and
   `watch` removes the Rust dependency entirely if the cross-build proves unmaintainable.
   Polling is also the *better* choice on Android, where inotify on app-private storage is
   cheap and battery matters.

---

## 2. Component map

```
┌──────────────────────────── Android process ──────────────────────────────┐
│                                                                           │
│  ┌────────────── Kotlin / Compose (Material 3) ──────────────┐            │
│  │ Onboarding · Project picker · Guided entry   · Raw editor │            │
│  │ Documents  · Backup/Restore · Settings       · Safe mode  │            │
│  │ Widgets    · Diagnostics    · Support notice              │            │
│  └───────────────┬───────────────────────────┬───────────────┘            │
│                  │                           │                            │
│        ┌─────────▼─────────┐       ┌─────────▼──────────┐                 │
│        │  Ledger (domain)  │       │  Hardened WebView  │                 │
│        │  core-domain      │       │  origin allowlist  │                 │
│        └─────────┬─────────┘       └─────────┬──────────┘                 │
│                  │                           │ http://127.0.0.1:<port>    │
│        ┌─────────▼───────────────────────────▼────────────┐               │
│        │            EngineClient (interface)              │               │
│        │   LocalEngineClient  │  RemoteEngineClient       │               │
│        └─────────┬────────────┴─────────────┬─────────────┘               │
│                  │ Chaquopy JNI             │ Platform HTTPS, strict TLS  │
│  ┌───────────────▼──────────────┐           │                             │
│  │  CPython 3.13 (Chaquopy)     │           │                             │
│  │  Fava (cheroot, loopback)    │           │                             │
│  │  Beancount · Beanquery       │           │                             │
│  │  [expert] user plugins       │           │                             │
│  └───────────────┬──────────────┘           │                             │
└──────────────────┼──────────────────────────┼─────────────────────────────┘
                   │ POSIX paths              │ HTTPS
      ┌────────────▼─────────────┐   ┌────────▼──────────┐
      │ App-private workspace    │   │ Self-hosted Fava  │
      │ (canonical ledger)       │   └───────────────────┘
      └────────────┬─────────────┘
                   │ explicit import/export/mirror
            ┌──────▼───────────────────────┐
            │ SAF (content://) user folder │
            └──────────────────────────────┘
```

The diagram draws the Compose UI and CPython in one box. The engine runs in its own `:engine` process (§5, §7.1).

---

## 3. Trust boundaries

| # | Boundary | Direction | Control |
|---|---|---|---|
| B1 | User ↔ app | in | Android permission model; per-use rationale |
| B2 | SAF folder ↔ private workspace | in | Path traversal, symlink, zip-bomb, case-collision validation on every import |
| B3 | Kotlin ↔ CPython | both | Typed `EngineClient` calls only; no `eval` of UI-supplied strings |
| B4 | WebView ↔ loopback Fava | both | Origin allowlist, per-process bearer token, no file access, no JS bridge |
| B5 | App ↔ remote Fava | both | HTTPS only, strict cert validation, no bypass path in any build |
| B6 | Engine ↔ user plugin code (expert) | in | **Not a security boundary**: same process, same privileges. Documented as such. |
| B7 | Other apps and the radio ↔ capture inbox (expert) | in | Text receiver (`BROADCAST_SMS`) and notification listener (`BIND_NOTIFICATION_LISTENER_SERVICE`) are disabled until the person turns them on; both feed one entry point that applies the sender or app list and the one-time-code guard first, then keeps parsed fields only. Nothing reaches a ledger without Save. |

Detailed adversary analysis: [threat-model.md](threat-model.md).

---

## 4. The loopback Fava service

- Binds **only** to `127.0.0.1` on an ephemeral port obtained by binding port `0`. Never
  `0.0.0.0`, never a LAN interface.
- A 256-bit per-process token is generated at start and required on every request via a
  cookie set from the initial load URL; requests lacking it get `403`. This defends
  against other apps on the device reaching the port (Android's loopback is not
  app-isolated below API 31 for all cases) and against localhost request forgery: it is an
  `HttpOnly`, `SameSite=Strict` cookie, and the `Host` header must name the bound address.
- The server is started lazily, stopped when the app is backgrounded beyond a grace
  period, and never runs solely to refresh widgets.
- WebView configuration: `javaScriptEnabled = true` (Fava requires it),
  `allowFileAccess = false`, `allowContentAccess = false`,
  `allowFileAccessFromFileURLs = false`, `allowUniversalAccessFromFileURLs = false`,
  `mixedContentMode = NEVER_ALLOW`, no `addJavascriptInterface` in the Fava WebView,
  `setWebContentsDebuggingEnabled` only in debug builds, and a
  `WebViewClient` that hard-blocks any navigation outside the allowlisted origin
  (loopback, or the configured remote host); external links open in the browser after a
  confirmation.

---

## 5. Process and lifecycle model

- The engine lives in a bound `Service` running in **its own process** (`:engine`), for the
  licensing reason in §7.1 and for crash isolation; Expert plugins are unsandboxed by
  design, and a plugin that kills the interpreter must not take the UI with it. Large
  payloads cross via files in the app's cache, never Binder, whose ~1 MB limit a 7.7 MB
  ledger would exceed. The engine never writes to a project. The one request that would
  make it, a save in Fava's file editor, is handed to the app over a Binder callback
  (`IFavaWriteSink`), which writes through `ProjectWriter` and answers; with no app handler
  registered the save is refused. The call names the operation and says whether it came over
  Share on Wi-Fi; the app chooses the error policy and checks that the share allows editing. Superseded note: an earlier draft said the engine lives in the main process (Chaquopy
  initialises one interpreter per process; a second process would double memory and
  complicate wheel loading). Engine state is authoritative on disk, never in memory.
- **Process death is assumed, not exceptional.** Every mutation goes through a
  write-ahead journal in app-private storage:
  `snapshot → write temp → fsync → atomic rename → re-parse → commit journal entry`.
  On start, an uncommitted journal entry triggers recovery: either roll forward (the
  rename completed) or roll back to the snapshot.
- Unsaved editor buffers are saved as drafts on each edit and on close, keyed by project and
  file, and restored on relaunch with a visible "restored draft" banner.
- Rotation and low-memory recreation are ViewModel/SavedStateHandle concerns and never
  touch the engine.
- Widgets read `state/widgets.json`, written after a successful parse. They never
  start the engine.

---

## 6. Dependency direction

```
:app                            ← Compose shell; the play and expert editions are product
  │                               flavors of this one module (app/build.gradle.kts), thin
  │                               and with no business logic of their own
  ├──> :core-data               ← workspace, project files, backup, drafts
  │       └──> :core-domain     ← entities, parsing, invariants (pure Kotlin)
  ├──> :core-engine             ← EngineClient interface, edition policy types
  │       └──> :core-domain
  ├──> :engine-local            ← Chaquopy, Python assets; depends on :core-data, :core-engine
  ├──> :engine-remote           ← platform HTTPS, strict TLS; depends on :core-domain, :core-engine
  ├──> :scanner                 ← OpenCV document detection and page pipeline; depends on :core-domain
  └──> :core-domain
```

There are no `:app-play`, `:app-expert` or `:feature-*` modules; the screens live in `:app`
(source of truth: `settings.gradle.kts` and each module's `build.gradle.kts`).

Rules:
- `:core-domain` depends on nothing Android-specific and holds every invariant.
- **No billing or payment SDK exists in any module.** Nothing is sold; the Play edition
  names no donation page.
- Plugin/script loading is **shared** by both flavors (parity), but the loader takes a
  `PluginPolicy` supplied per flavor:
  `PlayPluginPolicy`: pure-Python only, no native wheel installation, Java/Android bridge
  withheld from the user import context; `ExpertPluginPolicy`: unrestricted.
  A Gradle verification task fails the `play` build if native-wheel installation, the
  bridge, self-update, or any payment dependency is reachable. This is the build-time
  proof required by Play policy.

---

## 7. Consequences we accept

### 7.1 GPL-2.0 and Apache-2.0

**Correction.** An earlier version of this section claimed the Apache-2.0 problem
"narrows to future OCR only". That was wrong, and the mistake matters.

Apache-2.0 is incompatible with GPL-2.0-**only**, and *AndroidX itself is Apache-2.0*,
`core-ktx`, Compose, `lifecycle`, `documentfile`, the test libraries, all of it. So the
incompatibility is not a corner case about OCR; it sits in the middle of the dependency
graph of any modern Android app. Dropping Play Billing removed one proprietary dependency
but changed nothing here.

We cannot grant an exception for Beancount's code: it is GPL-2.0-only, copyright Martin
Blais (as are beanquery and beangulp). We can only grant one for our own.

Three realistic resolutions, in the order they should be considered:

1. **Separate the processes.** Run CPython + Beancount + Fava in their own Android process
   (`android:process=":engine"`), talking to the Kotlin app only over the loopback HTTP
   interface it already exposes. Beancount then runs as an independent program that the
   app communicates with at arm's length, rather than as a library linked into an
   Apache-2.0-laden process. This is the strongest structural answer and is *almost the
   present design already*: Fava is an HTTP server; the only coupling is that Chaquopy
   currently hosts the interpreter in the app's own process. Costs: a second process's
   memory, IPC for the non-HTTP calls (`ledger.inspect`, `writer.validate`), and a
   lifecycle to manage.
2. **Ask upstream for a linking exception.** A short, specific request to the Beancount
   maintainer covering Android platform and AndroidX libraries. Cheap to ask; outside our
   control.
3. **Accept and document the risk.** Many GPL Android apps ship against AndroidX. The
   practical exposure is that a copyright holder objects; the honest position is that this
   is a real incompatibility under the strict reading, not a solved problem.

### Decision: option 1, separate the processes

**Resolved.** Beancount, beanquery, Fava and the whole CPython runtime run in `:engine`, a
separate OS process, reached over a binder. The app process links AndroidX and never links
GPL-2.0-only code.

This was almost the design already (the AIDL split landed earlier for reliability reasons),
so the decision was mostly about committing to it and then making it true, because it was
not quite:

* `PluginLoader` called `PythonRuntime.ensureStarted` directly, starting an interpreter in
  whichever process called it, and a debug harness in `MainActivity` did exactly that.
  Plugin loading and script running now go through the same binder as everything else.
* Separation is a property of the code, not of the intent, so
  `:verifyPlayFlavorBoundaries` now fails the build if anything compiled into the app
  process mentions `PythonRuntime`, `Python.start` or `com.chaquo.python`. Verified by
  re-introducing the call and watching the gate reject it.

What this does **not** claim: that the question is closed as a matter of law. It is the
strongest structural answer available, it is now enforced rather than asserted, and the
inventory it would be argued from is [sbom.md](sbom.md). Asking upstream for a linking
exception (option 2) remains worth doing and costs nothing to ask.

Tracked as risk R9.

### 7.2 Expert plugins are not sandboxed

User Python runs in the `:engine` process, with the app's user id and permissions. There is no Android
mechanism that makes this safe while keeping in-process Fava integration. We document the
residual risk plainly, offer per-project enable/disable, provenance and checksums,
execution logs, safe mode, and a plugin-free relaunch, and we never call it secure.

### 7.3 Size

Two ABIs × (CPython + numpy-class wheels for Expert) is large. Play AAB splits deliver
one ABI per device; the Expert APK is a universal or per-ABI download.
