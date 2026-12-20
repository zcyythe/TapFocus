# TapFocus Known Issues, Gaps and Unverified Behaviour

This file separates what is **known from source**, what is **unverified**, and what is
**missing or inconsistent**. Do not present unverified items as tested.

**Verification state of the audit pass (2026-12-19):** the audit fixes were checked with the
JVM unit tests (standalone `kotlinc` run: 25 tests OK) and Gradle (`testDebugUnitTest`,
`lintDebug`, `assembleDebug`) where the environment allowed. The exact Gradle result is recorded
at the end of this file. No physical NFC tag, Accessibility overlay, reboot or OEM device flow was
executed. Treat every item in §1 as unverified.

---

## 1. Implemented but unverified at runtime

These paths exist and were traced in source, but need a real device and are not covered by any
automated test:

1. **Physical NFC dispatch** (`TECH_DISCOVERED`, reader mode, `EXTRA_ID`/`EXTRA_TAG` check) —
   [NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt).
   Only the pure UID formatting/validation is unit-tested; the Android NFC integration is not.
2. **NFC tap while the pause overlay is showing** — README flags this as an untested edge case;
   Android may or may not deliver the tag intent to `NfcScanActivity` while an accessibility
   overlay is focused. Fallback: "End session" in Focus
   ([FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L300)).
3. **NFC on lock screen / screen off** — not supported by any TapFocus code; README states tags
   work only when unlocked with NFC on. Behaviour without unlock is unverified on device.
4. **Accessibility blocking end-to-end** — overlay display, Back consumption, overlay dismissal
   on Home/other launchable apps, and keeping overlay over IME/system dialogs have not been
   run on a device here.
5. **Overlay in the same process as the UI** — `BlockOverlayHost` hosts Compose inside a
   `TYPE_ACCESSIBILITY_OVERLAY` window with a custom `LifecycleOwner`/`SavedStateRegistryOwner`.
   This is a non-standard Compose host; runtime behaviour (recomposition, process pressure,
   `removeViewImmediate` timing) is unverified.
6. **Foreground tracking and overlay activation at session start** — the service remembers the
   last non-TapFocus window package and re-checks the overlay whenever session data changes
   ([FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt)).
   Whether the remembered package is fresh on every OEM after a transparent NFC activity
   finishes, and whether `MainActivity.onPause` always runs before the next window event, is
   unverified on a device.
7. **Timer expiry while the app is not running** — relies on the Accessibility service's
   `delay` loop (`scheduleExpiry`) or the next `expireIfNeeded()` trigger (app start, boot,
   Focus countdown, next window event). Delayed coroutines can resume late after deep sleep;
   expiry is always re-checked against the wall clock, so blocking stops at the first window
   event after `ends_at` even if the delayed task is late. No exact alarm is used.
   ([FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt),
   [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt)).
8. **Reboot:** `BootReceiver` clears only expired timed sessions and reconciles Developer Mode
   ([BootReceiver.kt](app/src/main/java/com/tapfocus/app/receiver/BootReceiver.kt)). Whether
   the system rebinds the Accessibility service promptly after boot and whether blocking resumes
   before the user opens the app is OEM-dependent and unverified.
9. **Permission revocation/recovery and force stop** — code handles service teardown
   (`onUnbind`/`onDestroy`) and re-reads access on `ON_RESUME`, but the full cycle is unverified.
10. **Restricted settings on Android 13+ sideloads** — Setup copy mentions "App info → ⋮ → Allow
    restricted settings"; platform behaviour is unverified.
11. **Battery exemption / OEM battery savers** — the request intent can fail silently
    (`runCatching` in `requestBatteryExemption`), and blocking reliability under battery savers
    is unverified.
12. **Simulated sessions on a real device** — the state machine path is unit-tested; the actual
    UI flow and overlay blocking with `SessionOrigin.SIMULATED` are unverified here.
13. **Package-list refresh broadcast** — the service re-reads home and launchable packages when
    the system sends package added/removed/replaced/changed. Broadcast timing and whether every
    launcher change sends one of these are unverified on device.

---

## 2. Audit findings: status after the fix pass

### Fixed (confirmed bugs / security / evidenced risks)

| # | Finding | Fix | Where |
|---|---|---|---|
| 1 | Blocked app already foreground at session start could stay accessible until the next window event | Service now tracks the last foreground package and re-evaluates the overlay on every session data change; does not cover TapFocus's own main UI | `FocusAccessibilityService.kt`, `service/OverlayPolicy.kt`, `MainActivity.kt`, `TapFocusApp.kt` |
| 2 | Simulated tag left registered after Developer/Test Mode off; hidden controls | Turning the mode off removes `tag_uid` when it is `SIMULATED-TEST-TAG` and ends an active simulated session; startup reconcile cleans old data | `FocusStore.kt`, `SessionLogic.kt`, `TapFocusApp.kt`, `BootReceiver.kt` |
| 3 | Exported `NfcScanActivity` accepted forged extras and external configure launches | Tag mode requires action `TECH_DISCOVERED`, a real `EXTRA_TAG`, matching `EXTRA_ID` when present, and valid bytes; configure mode requires a per-process token only TapFocus can supply | `NfcScanActivity.kt`, `TapFocusApp.kt` |
| 4 | DataStore flow terminated on error; non-IO crash | Corruption handler resets corrupt file; read failures log, emit safe defaults, and retry instead of ending the flow | `FocusStore.kt` |
| 5 | Uncaught coroutine failures in app scope, service scope, boot receiver | `CoroutineExceptionHandler` + logging; boot cleanup catches errors and still finishes `goAsync` | `TapFocusApp.kt`, `FocusAccessibilityService.kt`, `BootReceiver.kt` |
| 6 | Setup/Apps `active` state stayed stale after timed expiry | Shared `rememberSessionActive` wakes once at expiry; `AppsScreen` receives `active` | `FocusApp.kt`, `AppsScreen.kt` |
| 7 | Wrong tag inside debounce was reported as `Ignored` | Tag checks run before debounce; matching tag still debounced | `SessionLogic.kt` |
| 8 | Manual `endSession` kept `last_scan_at` and suppressed next tap | `endSession` resets `last_scan_at = 0` | `FocusStore.kt` |
| 10 | Cached service data could leave an obsolete overlay | Overlay re-evaluated on every data emission; inactive session hides overlay | `FocusAccessibilityService.kt`, `OverlayPolicy.kt` |
| 11 | Home/launcher package snapshots never refreshed; app list loaded once | Service refreshes package sets on package broadcasts; Apps screen reloads on `ON_RESUME` | `FocusAccessibilityService.kt`, `AppsScreen.kt` |
| 12 | Overlay attach could leak a window if setup threw after `addView`; removal errors | State is stored right after `addView`; later failures call `hide()`; `hide()` logs removal errors and always destroys the owner | `BlockOverlay.kt` |
| 13 | Blank UID accepted by `setTag`; empty NFC bytes formatted as `""` | `isValidTagUid`, `formatTagUid` (null on empty), `SetTagResult.InvalidUid` | `SessionLogic.kt`, `FocusStore.kt`, `NfcScanActivity.kt`, `SetupScreen.kt` |
| 14 | Delayed expiry task could wake late after deep sleep | `scheduleExpiry` re-checks the wall clock in a loop; expiry decision stays wall-clock based; no exact alarm | `FocusAccessibilityService.kt`, `SessionLogic.kt` |
| 16 | Accessibility detection relied on one settings format | `AccessibilityManager` enabled list is checked first, then the settings string with full/short form parsing | `SystemAccess.kt`, `util/AccessibilityRules.kt` |

### Preserved design decisions / remaining risks

- **Finding 9 — expired session tap starts a new session:** kept. Covered by
  `expiredSessionIsReplacedByNewTap` and `sessionExpiresAtExactEndTimeAndTapStartsNewOne`.
  See DECISIONS.md.
- **NFC tag-mode spoofing cannot be fully excluded:** Android has no public API that proves an
  intent came from the NFC service. A malicious app that crafts a `Parcelable Tag` plus the
  `TECH_DISCOVERED` action could still request a toggle. Impact is limited to starting or
  ending a focus session; it cannot read data or register a tag. See §4.
- **DataStore read failure shows defaults:** on a failed read the flow emits `FocusData()`
  defaults (including `onboarded = false`), logs the error and retries every 2 s until a read
  succeeds. A persistent failure therefore shows the Welcome screen / idle state rather than
  stale data. Write failures (for example from UI button coroutines) are not caught per call.
- **Overlay failure is only logged:** if `WindowManager.addView` throws, `BlockOverlayHost.show`
  returns `false` and the service logs `"Block overlay failed to show for <pkg>"`. There is no
  user-visible error, retry, or Home fallback.
- **Package snapshots can still lag briefly:** refresh depends on system package broadcasts.
  A newly installed launcher is treated as Home from the next refresh; a blocked package is
  still matched by package name directly.
- **Foreground tracking is event-based:** if no window-state event has arrived yet
  (`foregroundPackage == null`), the service waits for the next event. A stale remembered
  package can only cause an overlay when a session becomes active; the service never covers
  TapFocus's own main UI (`mainUiVisible`) or its own package.
- **UI mutation coroutine errors:** `rememberCoroutineScope` launches in screens are still
  uncaught; a DataStore write failure there would follow Compose's default behaviour. Normal
  writes were not changed.
- **Accessibility detection remains a heuristic:** two sources reduce false negatives, but OEM
  formatting differences cannot be ruled out.
- **`saveState`/`restoreState` mismatch between tabs and in-screen navigation** (unchanged).
- **Session origin `NONE` with an active session** only from old/corrupt data (unchanged).

---

## 3. Unused or unreachable code

- [`Components.kt`](app/src/main/java/com/tapfocus/app/ui/Components.kt) defines `SectionLabel` (line 89),
  `IndexTile` (line 266) and `IndexNumber` (line 324); a search across `app/src` finds only the
  definitions — no call sites. They are reachable only as Compose previews/tests if added later.
- `FocusAccessibilityService.onInterrupt()` is an empty override (`= Unit`).
- `NfcScanActivity.tagFromIntent` is only used inside `uidFromIntent`.
- `SessionOrigin.NONE` is not produced by any current start path.
- `BlockScreen` is reachable only through `BlockOverlayHost`; there is no in-app preview route.
- `Theme.kt` exports `Ice` (unused token) alongside the palette tokens used by screens.
- `PosterBottomBar`/`MainShell` are private to `FocusApp.kt`; no external entry points.

---

## 4. Security / robustness observations

- **`NfcScanActivity` tag mode:** requires `Intent.ACTION_TECH_DISCOVERED`, a `Tag` in
  `EXTRA_TAG`, a non-empty ID, and (if present) `EXTRA_ID` equal to the tag ID. Validation is
  in `uidFromIntent`. A crafted `Parcelable Tag` is still accepted because Android exposes no
  caller-identity API for NFC dispatch that is reliable across OEMs.
- **`NfcScanActivity` configure mode:** requires a random per-process token (`EXTRA_TOKEN`)
  created by `TapFocusApp.configureToken`. Other apps cannot open the scan UI or replay a
  configure intent. The token dies with the process.
- **UID boundary:** blank or over-long UIDs (over 64 characters) are rejected; empty tag ID
  bytes produce `null` and the activity finishes without changing state.
- **UID is not a secret:** the registered UID is compared as a plain string; UIDs are cloneable.
  README explicitly says TapFocus is not a security lock.
- **`FocusAccessibilityService`** is `exported="true"` with `BIND_ACCESSIBILITY_SERVICE`, the
  standard requirement; only the system holds that permission. It still retrieves no window
  content and only uses package names.
- **`tag_uid` display** is masked to "Simulated test tag" only for the placeholder; real UIDs
  are shown in the UI with spaces.
- **`allowBackup="false"`** keeps the DataStore out of Android backup.
- No secrets are stored in the repo; `keystore.properties`, `*.jks`, `.env*` are gitignored.
  Do not print or commit their contents.

---

## 5. Documentation drift already present in the repository

These are in existing files and were **not** edited in this pass (to avoid unrelated changes):

1. **README theme description** says "editorial cream, ink, and forest-green theme"; the current
   `Theme.kt` palette uses the logo colours: black, warm white `0xFFF7F5EE` and lime
   `0xFFC6F13A`, with light and dark schemes (D28). The token names still say
   "Forest"/"DeepForest".
2. **README "Debug build only"**: the limitation list says "There is no release signing config or
   ProGuard shrinking... Debug build only", but `app/build.gradle.kts` now defines a `release`
   build type with a `release` signing config (fed by `keystore.properties` or `TAPFOCUS_*` env
   vars) and `versionName = "1.0.3"`. Minify is still disabled.
3. **README "Build status"** says no physical phone/emulator was available; later sessions used
   an API 28 x86_64 emulator for UI screenshots. Core NFC/Accessibility/reboot flows remain
   unverified (see §1).
4. **README "forest-green theme"** in "What is implemented" also lags the restyle.
5. **README session section says "Tag taps work when the phone is unlocked and NFC is on"**,
   consistent with code. No contradiction found there.

---

## 6. Graph / tooling limitations

- Graphify `0.9.131` extracts only code. `AndroidManifest.xml`, `res/xml/*`,
  `res/values/*`, fonts and Markdown docs are not in the graph. Manifest and XML were read
  directly.
- `app/build.gradle.kts` triggered a tree-sitter syntax warning at line 7 (`import` after the
  `plugins {}` block) and produced no symbols; root `build.gradle.kts` and `settings.gradle.kts`
  produced no symbols. Dependencies/versions are not in the graph — read
  [app/build.gradle.kts](app/build.gradle.kts).
- Community labels are unnamed (`Community N`); `.graphify_analysis.json` is the sidecar that
  maps community ids to members. It is ignored by `.gitignore` (`graphify-out/.graphify_*`), so
  a fresh clone must regenerate it with `graphify extract` / `graphify cluster-only`.
- The graph is rebuilt from the working tree; `GRAPH_REPORT.md` records the commit at build time.
  After any structural code change run `graphify update .`; after deleting files run a forced
  full extract (see [CODEBASE_MAP.md §4](CODEBASE_MAP.md#4-querying-and-refreshing-the-graph)).
- Graphify was installed for this user under `$HOME/.local/bin` (`uv tool install graphifyy`).
  A new shell may need `export PATH="$HOME/.local/bin:$PATH"` before calling `graphify`.

---

## 7. Build/test record for the audit pass

- Standalone JVM run (`kotlinc` + JUnit 4.13.2 on the pure files `SessionLogic.kt`,
  `OverlayPolicy.kt`, `AccessibilityRules.kt`, `SessionLogicTest.kt`, `AuditLogicTest.kt`):
  `OK (25 tests)`.
- Gradle (JDK 17, Android SDK 35 with build-tools 35.0.0, Gradle 8.10.2, `--no-daemon`):
  - `./gradlew testDebugUnitTest` — passed: `SessionLogicTest` 7 tests, `AuditLogicTest`
    18 tests, 0 failures/errors/skipped (25 total).
  - `./gradlew lintDebug` — 0 errors, 12 warnings (all pre-existing categories: BatteryLife,
    GradleDependency, DataExtractionRules, ObsoleteSdkInt, UnusedResources).
  - `./gradlew assembleDebug` — passed; `app-debug.apk` produced.
  - `./gradlew assembleRelease` — passed (`BUILD SUCCESSFUL`, including `lintVitalRelease`);
    `app-release.apk` produced. Signing used the local gitignored `keystore.properties`; values
    were not read or shown.
- Not run: any physical-device or emulator flow, NFC dispatch, Accessibility overlay, reboot,
  OEM permission behaviour, instrumentation tests (none exist in the repo).
- Graphify was refreshed with `graphify update .` after the code changes: 434 nodes, 1264 edges,
  18 communities.

## 8. Emulator robot test (mobile-agent-testers, 2026-12-20)

The free `map=robot` mode of `pierridotite/mobile-agent-testers` ran on GitHub Actions
emulators against branch `ui-logo-theme-audit`. No AI model was used and no issue was flagged.

- Small phone (Nexus 5, Android 11, light, 130% text): app opened on the welcome screen;
  the robot did not tap because it does not scroll and the first button is below the fold.
- Pixel 7 (Android 14, dark) and Pixel Tablet (Android 14, light): the robot reached 4 screens
  (Welcome, Focus, Apps, Setup) with 21 and 16 taps. Light and dark themes both showed the
  logo palette and the Setup → Appearance Theme choices.
- **Open finding:** on a small phone with large text, the "Set up TapFocus" button and the
  step cards sit below the fold on the welcome screen. Cards and buttons rendered correctly in
  both themes on the captured screenshots.
- **Not covered:** focus session, NFC scan, pause overlay, and the AI persona testers (they need
  a model key). The robot only maps screens; it cannot judge content.
