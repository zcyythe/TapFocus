# TapFocus Known Issues, Gaps and Unverified Behaviour

This file separates what is **known from source**, what is **unverified**, and what is
**missing or inconsistent**. Do not present unverified items as tested.

**Verification state of this documentation pass:** source read only. Graphify extract/cluster
ran successfully. The app was **not** built, unit-tested, or run on a device/emulator during this
pass. Earlier sessions built and unit-tested the app and viewed some screens on an API 28
emulator, but that does not verify NFC, Accessibility blocking, reboot or permission flows.

---

## 1. Implemented but unverified at runtime

These paths exist and were traced in source, but need a real device and are not covered by any
automated test:

1. **Physical NFC dispatch** (`TECH_DISCOVERED`, reader mode, `EXTRA_ID`/`EXTRA_TAG` fallback) —
   [NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L72).
   Only the JVM state machine is unit-tested; the Android NFC integration is not.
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
6. **Timer expiry while the app is not running** — relies on the Accessibility service's
   `delay` (`scheduleExpiry`) or the next `expireIfNeeded()` trigger (app start, boot, Focus
   countdown). If the process is dead, there is no exact alarm; the stored session can remain
   "active" until one of those runs. No blocking happens while the process is dead.
   ([FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L61),
   [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L146)).
7. **Reboot:** `BootReceiver` clears only expired timed sessions
   ([BootReceiver.kt](app/src/main/java/com/tapfocus/app/receiver/BootReceiver.kt#L13)). Whether
   the system rebinds the Accessibility service promptly after boot and whether blocking resumes
   before the user opens the app is OEM-dependent and unverified.
8. **Permission revocation/recovery and force stop** — code handles service teardown
   (`onUnbind`/`onDestroy`) and re-reads access on `ON_RESUME`, but the full cycle is unverified.
9. **Restricted settings on Android 13+ sideloads** — Setup copy mentions "App info → ⋮ → Allow
   restricted settings"; platform behaviour is unverified.
10. **Battery exemption / OEM battery savers** — the request intent can fail silently
    (`runCatching` in `requestBatteryExemption`), and blocking reliability under battery savers
    is unverified.
11. **Simulated sessions on a real device** — the state machine path is unit-tested; the actual
    UI flow and overlay blocking with `SessionOrigin.SIMULATED` are unverified here.

---

## 2. Implementation gaps and edge cases (from source)

### 2.1 Overlay start is event-driven, not state-driven

`onDataChanged` only schedules expiry; it does not show the overlay when a session becomes
active while a blocked app is already in the foreground
([FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L46)).
The overlay appears only when a subsequent `TYPE_WINDOW_STATE_CHANGED` for a blocked package
arrives. Starting a session from the Setup screen while the blocked app is underneath may or may
not produce a new event for that app when `NfcScanActivity` finishes; unverified.

### 2.2 Event flow can lag behind DataStore writes

`onAccessibilityEvent` uses a cached `data` copy updated asynchronously from `FocusStore.data`.
Right after starting/ending a session, events may be evaluated against older state. In practice
the debounce and the next window event usually cover this, but it is a race.

### 2.3 `homeApps` / `launchableApps` are snapshots

`FocusAccessibilityService.onCreate` computes these once. Installing, disabling or changing the
default launcher while the service process is alive will not update them until the service is
recreated. A newly installed app that is selected later can still be blocked via package name
(the blocked check does not depend on `launchableApps`), but a newly installed launcher would
not be treated as Home until restart.

### 2.4 Overlay failure is only logged

If `WindowManager.addView` throws, `BlockOverlayHost.show` returns `false` and the service logs
`"Block overlay failed to show for <pkg>"`. There is no user-visible error, retry, or fallback
(such as going Home).

### 2.5 Simulated tag can remain registered with Developer Mode off

Turning Developer/Test Mode off hides the simulate controls but does not clear
`tag_uid = SIMULATED-TEST-TAG`. In that state:
- no physical tag can match the configured UID, so no session can be started;
- the Focus tag card still counts the tag as "Linked"/"Simulated";
- Setup core readiness (`tagUid != null`) counts the tag step as ready (though the NFC step still
  requires an NFC adapter that is enabled);
- the user must re-enable Developer/Test Mode or register a real tag (if NFC is available).
This is a UX trap but not a crash.

### 2.6 Manual end keeps debounce timestamp

`endSession()` calls `clearSession` only and does not reset `last_scan_at`
([FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L140)). A tag tap within
2 seconds of the last successful tag scan is ignored even after a manual end. `setTag` does
reset `last_scan_at = 0`.

### 2.7 Session origin `NONE` can persist for an active session

`SessionCard` treats `SessionOrigin.NONE` as "no origin note". `toggleByTag` always writes
`PHYSICAL` or `SIMULATED`, so `NONE` with an active session only occurs if the data was created
by an older build or corrupted. Similarly, `FocusData.session.tagUid` is the currently
registered tag, not a per-session value.

### 2.8 Setup/Focus "active" values are not ticked

- `MainShell` computes `active = data.session.isActiveAt(System.currentTimeMillis())` during
  composition. It is only refreshed on recomposition (DataStore changes, access refresh, nav).
- `AppsScreen` computes `active` the same way inside its composition.
- `SetupScreen` receives this `active` value for hiding the tag action while a session is
  active. If a timed session expires while the user is staring at Setup/Apps with no other state
  change, the active-specific copy can stay stale until something triggers recomposition.
  `FocusScreen` is the only screen with its own 500 ms tick loop.

### 2.9 `NfcScanActivity` tag mode finishes silently if no UID

In tag mode, if `uidFromIntent(intent)` returns `null` (no `EXTRA_ID` and no `EXTRA_TAG`), the
activity calls `finish()` with no toast
([NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L79)).

### 2.10 Configure screen with NFC unavailable or off

Reader mode is never enabled; the screen shows the explanation and stays open until Cancel.
`SetupItem` disables the action when NFC hardware is absent, but the exposed Activity could
still be opened via an intent with `mode=configure` by another app (see §4).

### 2.11 Accessibility detection is heuristic

`isAccessibilityEnabled` requires both `ACCESSIBILITY_ENABLED == 1` and the component string in
`ENABLED_ACCESSIBILITY_SERVICES`. Some OEMs format the setting differently; the check would then
report disabled even when the service runs. Unverified on non-stock Android.

### 2.12 `FocusStore.data` read error fallback

Only `IOException` is mapped to `emptyPreferences()`; any other exception from DataStore
propagates and can cancel the flow collection.

### 2.13 Uncaught coroutine failures

`TapFocusApp`'s `appScope` and `FocusAccessibilityService`'s `scope` have no `CoroutineExceptionHandler`.
Exceptions from `expireIfNeeded()` or DataStore edits would crash the app process under default
Android behaviour. No code path is known to throw in normal use.

### 2.14 `saveState`/`restoreState` mismatch between tabs and in-screen navigation

Bottom tabs use `popUpTo(startDestination) { saveState = true }` + `restoreState = true`; the
in-screen "CHOOSE"/"OPEN SETUP" navigations use plain `navigate(route) { launchSingleTop = true }`.
Both work, but the back stack can differ depending on entry path (e.g. back from Apps opened via
Setup returns to Setup, while Apps opened via the tab returns to Focus).

---

## 3. Unused or unreachable code

- [`Components.kt`](app/src/main/java/com/tapfocus/app/ui/Components.kt) defines `SectionLabel` (line 89),
  `IndexTile` (line 266) and `IndexNumber` (line 324); a search across `app/src` finds only the
  definitions — no call sites. They are reachable only as Compose previews/tests if added later.
- `FocusAccessibilityService.onInterrupt()` (line 125) is an empty override (`= Unit`).
- `NfcScanActivity.tagFromIntent` (line 303) is only a fallback when `EXTRA_ID` is missing.
- `SessionOrigin.NONE` is not produced by any current start path (see §2.7).
- `BlockScreen` is reachable only through `BlockOverlayHost`; there is no in-app preview route.
- `Theme.kt` exports `Ice` (unused token) alongside the palette tokens used by screens.
- `PosterBottomBar`/`MainShell` are private to `FocusApp.kt`; no external entry points.

---

## 4. Security / robustness observations (not necessarily bugs)

- `NfcScanActivity` is `exported="true"` (required for system NFC dispatch). Configure mode is
  selected by an ordinary string extra (`mode=configure`), so any app on the device can start
  the scan UI. It cannot register a tag without a physical tag scan, so impact is low (UI
  spoofing/overlay phishing only).
- `FocusAccessibilityService` is `exported="true"` with `BIND_ACCESSIBILITY_SERVICE`, which is
  the standard requirement; only the system holds that permission.
- The registered UID is compared as a plain string; UIDs are cloneable. README explicitly says
  TapFocus is not a security lock.
- `tag_uid` display is masked to "Simulated test tag" only for the placeholder; real UIDs are
  shown in the UI with spaces.
- `allowBackup="false"` keeps the DataStore out of Android backup.
- No secrets are stored in the repo; `keystore.properties`, `*.jks`, `.env*` are gitignored.
  Do not print or commit their contents.

---

## 5. Documentation drift already present in the repository

These are in existing files and were **not** edited in this pass (to avoid unrelated changes):

1. **README theme description** says "editorial cream, ink, and forest-green theme"; the current
   `Theme.kt` palette uses cobalt blue (`Forest = 0xFF2F5BFF`) and navy
   (`DeepForest = 0xFF0A1B2A`) with cream/paper neutrals. The token names still say
   "Forest"/"DeepForest".
2. **README "Debug build only"**: the limitation list says "There is no release signing config or
   ProGuard shrinking... Debug build only", but `app/build.gradle.kts` now defines a `release`
   build type with a `release` signing config (fed by `keystore.properties` or `TAPFOCUS_*` env
   vars) and `versionName = "1.0.2"`. Minify is still disabled.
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
  directly for this documentation.
- `app/build.gradle.kts` triggered a tree-sitter syntax warning at line 7 (`import` after the
  `plugins {}` block) and produced no symbols; root `build.gradle.kts` and `settings.gradle.kts`
  produced no symbols. Dependencies/versions are not in the graph — read
  [app/build.gradle.kts](app/build.gradle.kts).
- Community labels are unnamed (`Community N`); `.graphify_analysis.json` is the sidecar that
  maps community ids to members. It is ignored by `.gitignore` (`graphify-out/.graphify_*`), so
  a fresh clone must regenerate it with `graphify extract` / `graphify cluster-only`.
- The graph is built from the **working tree** (including uncommitted restyle changes) while
  `GRAPH_REPORT.md` records the commit `8a32fe71`. After any structural code change run
  `graphify update .`; after deleting files run a forced full extract (see
  [CODEBASE_MAP.md §4](CODEBASE_MAP.md#4-querying-and-refreshing-the-graph)).
- Graphify was installed for this user under `$HOME/.local/bin` (`uv tool install graphifyy`).
  A new shell may need `export PATH="$HOME/.local/bin:$PATH"` before calling `graphify`.
