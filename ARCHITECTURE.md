# TapFocus Architecture

This document describes the **actual implementation** of the TapFocus Android app at commit
`8a32fe71` (versionName `1.0.2`, versionCode `3`, working tree including the uncommitted UI restyle).

**Provenance.** Every statement below comes from reading the source files linked in each section.
No app code was changed while writing this document. The app was **not** built or run for this
documentation pass; runtime behaviour is marked *unverified* where it depends on Android system
behaviour or has not been exercised.

**Legend**

- **Implemented** — the logic exists in the linked source and was traced by reading it.
- **Unverified** — the code path exists, but its real-device behaviour depends on Android/OEM/NFC
  dispatch and has not been tested here.
- **Not implemented** — no code exists for it.

Companion documents: [CODEBASE_MAP.md](CODEBASE_MAP.md) · [FLOWS.md](FLOWS.md) ·
[DECISIONS.md](DECISIONS.md) · [KNOWN_ISSUES.md](KNOWN_ISSUES.md) · [AGENTS.md](AGENTS.md)

---

## 1. System at a glance

TapFocus is a single-module, offline Android app (package `com.tapfocus.app`) written in Kotlin
with Jetpack Compose. It has **no backend, no accounts and no `INTERNET` permission**.

| Build setting | Value | Source |
|---|---|---|
| `applicationId` / `namespace` | `com.tapfocus.app` | [app/build.gradle.kts](app/build.gradle.kts) |
| `minSdk` / `targetSdk` / `compileSdk` | 26 / 35 / 35 | [app/build.gradle.kts](app/build.gradle.kts) |
| `versionCode` / `versionName` | 3 / 1.0.2 | [app/build.gradle.kts](app/build.gradle.kts) |
| Android Gradle Plugin / Kotlin | 8.7.3 / 2.0.21 | [build.gradle.kts](build.gradle.kts) |
| Compose BOM | 2024.10.01 | [app/build.gradle.kts](app/build.gradle.kts) |
| Libraries | Navigation Compose 2.8.5, DataStore Preferences 1.1.1, material-icons-extended, savedstate-ktx | [app/build.gradle.kts](app/build.gradle.kts) |
| Tests | JUnit 4.13.2; one JVM test class | [SessionLogicTest.kt](app/src/test/java/com/tapfocus/app/SessionLogicTest.kt) |

Runtime shape:

```text
Launcher ─► MainActivity ─► FocusApp (Compose) ─► Welcome / Focus / Apps / Setup
                                  │
                                  └─ reads/writes ─► FocusStore (DataStore "tapfocus")
                                                           ▲          ▲
NFC tap / Register tag ─► NfcScanActivity ─────────────────┤          │
                                                            │          │
System binds ─► FocusAccessibilityService ── collect ──────┘          │
                    │  onAccessibilityEvent                         │
                    ▼                                               │
              BlockOverlayHost ─► BlockScreen (pause overlay)       │
                                                                     │
BOOT_COMPLETED / MY_PACKAGE_REPLACED ─► BootReceiver ── expireIfNeeded
Application start ─► TapFocusApp.onCreate ────────────── expireIfNeeded
```

---

## 2. Components

### 2.1 `TapFocusApp` — Application entry point

Source: [TapFocusApp.kt](app/src/main/java/com/tapfocus/app/TapFocusApp.kt#L10)

- **Purpose:** owns the single `FocusStore` instance and runs startup housekeeping.
- **Inputs / triggers:** Android process creation (`onCreate()` at line 14).
- **Outputs:** exposes `store` (`lazy { FocusStore(this) }`, line 11).
- **Responsibilities / internal logic:** creates an application-wide
  `CoroutineScope(SupervisorJob() + Dispatchers.IO)` with a `CoroutineExceptionHandler` that
  logs failures, and launches `store.expireIfNeeded()` then `store.reconcileDeveloperMode()`
  once. Creating the lazy `store` is what triggers the DataStore setup when first accessed.
  It also exposes `configureToken` (a random per-process secret used by `NfcScanActivity`
  configure mode) and `mainUiVisible` (set by `MainActivity.onResume`/`onPause`, read by the
  Accessibility service so the overlay never covers TapFocus's own main UI).
- **Data read/written:** reads the session keys and may clear an expired session (via
  `expireIfNeeded`).
- **Calls:** `FocusStore.expireIfNeeded()` at line 16.
- **Lifecycle:** lives for the whole process. No `onTerminate` work.
- **Dependencies / failure:** any failure in the startup coroutine is uncaught in this scope (no
  handler); the app UI still reads DataStore independently.
- **Permissions:** none.

### 2.2 `FocusStore` — persistence and session mutations

Source: [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L34)

- **Purpose:** the only persistence layer. Wraps a Preferences DataStore named `"tapfocus"`
  (file `tapfocus.preferences_pb`) and exposes a `Flow<FocusData>` plus suspend mutation methods.
- **Inputs:** `Context` (application context kept); mutations from UI, `NfcScanActivity`,
  `FocusAccessibilityService`, `BootReceiver`, `TapFocusApp`.
- **Outputs:** `data: Flow<FocusData>` (line 38) and `Boolean` / `ToggleResult` results.
- **Responsibilities / internal logic:**
  - Maps preferences to `FocusData`. The DataStore is created with
    `ReplaceFileCorruptionHandler { emptyPreferences() }`. The `data` flow logs any read
    failure, emits `FocusData()` defaults so the UI and service do not keep stale state, then
    retries every 2 s; it does not terminate on a read error.
  - All session/tag/developer-mode read-modify-write operations take a process-wide `Mutex`
    around `DataStore.edit`. `completeOnboarding`, `setDuration`, `setBlocked` rely on
    DataStore's atomic `edit` and do not take the mutex.
  - `setDeveloperMode(enabled)` writes `developer_mode`, then reconciles: when disabled, a
    `tag_uid` equal to `SIMULATED-TEST-TAG` is removed and an active simulated session is
    ended. `reconcileDeveloperMode()` runs the same cleanup at startup and boot.
  - `setTag(rawUid)` returns `SetTagResult` (`Saved`, `SessionActive`, `InvalidUid`). It rejects
    blank/over-long UIDs, normalizes the UID and stores it only when no active session exists;
    clears a stale expired session first; resets `last_scan_at` to `0`.
  - `toggleByTag(rawUid, origin = PHYSICAL)` (line 93): builds the current `Session` from
    preferences, calls the pure `toggleSession(...)`, persists the outcome per `TagAction`
    (see §3.3), and returns the `ToggleResult`.
  - `endSession()`: clears session keys and resets `last_scan_at` to `0` under the mutex, so a
    tag tap right after a manual end is not debounced.
  - `expireIfNeeded()` (line 146): clears the session only when `session_active == true`,
    `session_ends_at > 0` and `now >= session_ends_at`.
  - `isActive(prefs, now)` (line 157): `session_active == true` and (`ends_at == 0` or now before
    `ends_at`).
  - `clearSession(prefs)` (line 163): sets `session_active=false`, `session_started_at=0`,
    `session_ends_at=0`, removes `session_blocked_packages` and `session_origin`. It **does not**
    change `last_scan_at`, `tag_uid`, `blocked_packages`, `duration_minutes`, `onboarded` or
    `developer_mode`.
- **Data read/written:** all keys in §3.1.
- **Lifecycle:** one instance per process, created lazily by `TapFocusApp` and shared by every
  component through `(application as TapFocusApp).store`.
- **Dependencies / failure:** DataStore only. Active-session decisions depend on
  `System.currentTimeMillis()`; changing the device clock changes expiry.
- **Permissions:** none (app-private storage; `allowBackup=false` in the manifest).

### 2.3 `SessionLogic.kt` — pure state machine and formatters

Source: [SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt)

- **Purpose:** side-effect-free session rules, UID normalization, formatting.
- **Public surface:**
  - Constants: `DEFAULT_DURATION_MINUTES = 45` (line 5), `SCAN_DEBOUNCE_MS = 2_000L` (line 6),
    `SIMULATED_TAG_UID = "SIMULATED-TEST-TAG"` (line 9).
  - `enum SessionOrigin { NONE, PHYSICAL, SIMULATED }` (line 11).
  - `data class Session(active, tagUid, blockedPackages, startedAt, endsAt)` with
    `isActiveAt(now)` (lines 13–21).
  - `enum TagAction { Started, Ended, NoTag, WrongTag, Ignored }` (line 23).
  - `ToggleResult(action, session, lastScanAt)` (line 25).
  - `normalizeUid(uid)` = `trim().uppercase(Locale.US)` (line 31).
  - `toggleSession(current, configuredTag, scannedTag, now, durationMinutes, lastScanAt, debounceMs)`
    (line 33) — exact order of checks:
    1. Debounce: if `lastScanAt > 0 && now >= lastScanAt && now - lastScanAt < debounceMs` →
       `Ignored` (returns the current session and the **same** `lastScanAt`).
    2. No tag configured (`configuredTag.isNullOrBlank()`) → `NoTag`.
    3. Normalized scan differs from normalized configured tag → `WrongTag`.
    4. Current session active at `now` → `Ended` (returns an empty `Session()`, `lastScanAt = now`).
    5. Otherwise → `Started`; `endsAt = now + durationMinutes * 60_000L` when
       `durationMinutes > 0`, else `0` (open-ended). The new session copies
       `current.blockedPackages`, stores the normalized configured tag, and sets
       `lastScanAt = now`.
  - `formatRemaining(ms)` (line 62): `MM:SS`, or `H:MM:SS` when at least one hour.
  - `formatUid(uid)` (line 74): replaces `:` with spaces for display.
- **Inputs / outputs:** pure data in, `ToggleResult` or `String` out.
- **Dependencies:** none but `java.util.Locale`.
- **Tested:** `SessionLogicTest` (7 JVM tests) covers start/snapshot, end, wrong/missing tag,
  debounce, expired-session replacement, simulated-tag toggle/debounce, and formatting. The test
  class was **not executed** for this documentation pass.

### 2.4 `FocusAccessibilityService` — foreground detection and overlay control

Source: [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L23)

- **Purpose:** system-bound Accessibility service that watches foreground window changes during a
  session and shows/hides the pause overlay for blocked packages.
- **Inputs:** `TYPE_WINDOW_STATE_CHANGED` accessibility events (configured in
  [accessibility_service_config.xml](app/src/main/res/xml/accessibility_service_config.xml)) and
  the `FocusStore.data` flow.
- **Outputs:** adds/removes a `BlockOverlayHost` window; launches `store.expireIfNeeded()`;
  writes one log line on overlay failure (`Log.e("TapFocus", ...)`).
- **Responsibilities / internal logic:**
  - `onCreate()`: snapshots `homePackages(this)` and `launchablePackages(this)`, registers a
    package broadcast receiver (added/removed/replaced/changed) that refreshes those sets, then
    collects `store.data` on `Dispatchers.Main.immediate` with a logging
    `CoroutineExceptionHandler`; each emission updates `data` and calls `onDataChanged`.
  - `onDataChanged(value)`: if the session is not active at `now`, hides any overlay, cancels
    the expiry job, and launches `expireIfNeeded()` when `session.active` is still true (expired
    but not yet cleared). If active, calls `scheduleExpiry` and re-evaluates the overlay for the
    tracked `foregroundPackage` (`reconcileForeground`); this shows the overlay when a session
    starts while a blocked app is already in the foreground. `MainActivity` visibility
    (`mainUiVisible`) stops the overlay from covering TapFocus's own UI.
  - `scheduleExpiry(session)`: cancels the old job. For `endsAt > 0`, loops: compute
    `expiryDelayMs(endsAt, now)`, stop at 0, otherwise `delay(wait)`. After the loop calls
    `expireIfNeeded()`, which re-checks the wall clock. Open-ended sessions get no timer.
  - `onAccessibilityEvent(event)`: ignores non-`TYPE_WINDOW_STATE_CHANGED` events, events with
    no package name, and its own package. Otherwise records `foregroundPackage = pkg` and
    delegates to pure `overlayDirectiveFor(...)` (in `service/OverlayPolicy.kt`):
    inactive → `Hide`; home package → `Hide`; package in `session.blockedPackages` → `Show`
    (skipped when the same package already has a showing overlay); other launchable app →
    `Hide`; keyboard/system dialog/System UI/own package → `Keep`. On `Hide` with an expired
    but still flagged session it launches `expireIfNeeded()`.
  - `showOverlay(packageName, session)` (line 99): hides any existing overlay; resolves app label
    and icon with `appIdentity()`; builds `endLabel` = `"Ends at " + DateFormat.getTimeFormat(...)`
    for timed sessions or `"Ends when you tap your tag"` for open-ended sessions; creates a
    `BlockOverlayHost` whose `onLeave` hides the overlay and calls
    `performGlobalAction(GLOBAL_ACTION_HOME)`; if `host.show(...)` fails, logs
    `"Block overlay failed to show for <pkg>"`.
  - `hideOverlay()` (line 119): calls `hide()` on the host and clears host/package references.
  - `onInterrupt()` (line 125): empty. `onUnbind()` (line 127): hides overlay, calls super.
    `onDestroy()` (line 132): hides overlay, cancels expiry job, cancels the coroutine scope.
- **Data read:** `store.data` (`FocusData.session`, package lists); system package-manager data via
  `appIdentity`, `homePackages`, `launchablePackages`.
- **Data written:** session expiry via `expireIfNeeded()` only.
- **Lifecycle:** created by the system when the user enables the service; lives until disabled,
  unbound, or the process dies. If the process restarts, the system rebinds the service when
  Accessibility is still enabled (unverified on device).
- **Dependencies / failure conditions:** Accessibility permission must be enabled. If disabled,
  the service stops and blocked apps open normally until re-enabled. If
  `windowManager.addView` throws, `show()` returns `false` and only a log line is emitted.
  `homeApps`/`launchableApps` are re-read when package add/remove/replace/change broadcasts
  arrive and on a `reconcileForeground` call; the package receiver is unregistered in
  `onDestroy`. Detection uses window-state events plus the session-data reconcile, so a blocked
  app can still draw briefly before the overlay appears (documented in README as a short visual
  flash; unverified here).
- **Permissions:** bound with `BIND_ACCESSIBILITY_SERVICE`; service config uses
  `canRetrieveWindowContent="false"` and only `typeWindowStateChanged`. Produces
  `TYPE_ACCESSIBILITY_OVERLAY` windows through the enabled service, so no
  `SYSTEM_ALERT_WINDOW` permission is needed.

### 2.5 `BlockOverlayHost` / `OverlayOwner` / `BlockScreen` — pause overlay

Sources: [BlockOverlay.kt](app/src/main/java/com/tapfocus/app/service/BlockOverlay.kt#L25),
[BlockScreen.kt](app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt#L49)

- **Purpose:** renders the full-screen pause screen without an Activity, and consumes the Back key.
- **`BlockOverlayHost` inputs:** `AccessibilityService`, `onLeave: () -> Unit`;
  `show(appLabel, appIcon, endLabel): Boolean`; `hide()`. `isShowing` is a read-only property.
- **Internal logic (`show`):**
  - Returns `true` immediately if a root view already exists.
  - Creates an `OverlayOwner` (a `LifecycleOwner` + `SavedStateRegistryOwner` wrapper with
    `LifecycleRegistry` and `SavedStateRegistryController`) and moves it to `CREATED`.
  - Builds a `ComposeView` with `DisposeOnDetachedFromWindowOrReleasedFromPool`, sets the
    lifecycle/saved-state owners, installs an `OnKeyListener` that consumes `KEYCODE_BACK`, and
    sets content `TapFocusTheme { BlockScreen(...) }`.
  - Wraps it in a focusable `FrameLayout` subclass whose `dispatchKeyEvent` returns `true` for
    `KEYCODE_BACK` (consumes Back).
  - Adds it to `WindowManager` with `MATCH_PARENT` × `MATCH_PARENT`,
    `TYPE_ACCESSIBILITY_OVERLAY`, flags `LAYOUT_IN_SCREEN | LAYOUT_NO_LIMITS |
    HARDWARE_ACCELERATED | KEEP_SCREEN_ON`, `PixelFormat.TRANSLUCENT`, top/start gravity, and
    short-edge cutout mode on API 28+.
  - Right after `addView` succeeds it stores `root`/`owner` and sets `isShowing = true`, so any
    later exception (lifecycle resume, focus request) calls `hide()` and cannot leak the window.
    It then moves the owner to `RESUMED`, requests focus and returns `true`. If `addView` throws,
    it destroys the owner, removes child views, logs and returns `false`.
- **`hide()`:** clears state, removes the view with `removeViewImmediate` (logging failure),
  removes all children and always destroys the owner if one exists.
- **`BlockScreen` inputs:** `appLabel`, `appIcon: ImageBitmap?`, `endLabel`, `onLeave`. It draws a
  dark grid background, the TapFocus brand mark, a "FOCUS ON" badge, the paused app icon (or a
  lock icon when `appIcon == null`), the heading "PAUSE *here*.", the sentence
  "`<appLabel>` is paused while your focus session is on...", a "FOCUS SESSION" card with
  `endLabel`, a "GO TO HOME" button calling `onLeave`, and the hint
  "TAP YOUR NFC TAG TO END THE SESSION.".
- **Data read/written:** none directly; strings come from the service.
- **Failure:** window add failure is logged by the service; there is no retry or user-visible
  message.

### 2.6 `NfcScanActivity` — tag registration and background tag toggle

Source: [NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L72)

- **Purpose:** one Activity with two modes:
  1. **Configure mode** — visible registration UI; uses NFC reader mode.
  2. **Tag mode** (default) — launched by the system's `TECH_DISCOVERED` dispatch (or by an
     intent carrying tag extras); toggles the session and finishes immediately.
- **Manifest attributes** ([AndroidManifest.xml](app/src/main/AndroidManifest.xml)):
  `exported="true"`, `launchMode="singleTop"`, `taskAffinity="com.tapfocus.app.tagscan"`,
  `excludeFromRecents="true"`, `autoRemoveFromRecents="true"`, transparent theme
  `Theme.TapFocus.Transparent`, intent filter `android.nfc.action.TECH_DISCOVERED` with
  [nfc_tech_filter.xml](app/src/main/res/xml/nfc_tech_filter.xml) (NfcA, NfcB, NfcF, NfcV, IsoDep,
  Ndef, NdefFormatable, MifareClassic, MifareUltralight), label `TapFocus tag`.
- **Fields:** `configuring`, `handled` (registration only), `readerEnabled`, `nfcAdapter`.
- **Lifecycle / logic:**
  - `onCreate()`: `configuring` is true only when extra `mode == "configure"` **and** extra
    `token` equals `TapFocusApp.configureToken` (a per-process secret only TapFocus can supply).
    In configure mode, enables edge-to-edge and sets `ConfigureTagScreen(onCancel = { finish() })`.
    In tag mode, reads a UID from the intent and calls `toggle(uid)`; if no UID can be parsed,
    calls `finish()` silently.
  - `onNewIntent(intent)` (line 98): updates the intent; parses UID; calls `configure(uid)` in
    configure mode or `toggle(uid)` otherwise.
  - `onResume()` (line 105): only in configure mode and not yet handled; gets the default
    `NfcAdapter`; if enabled, enables reader mode with flags `READER_NFC_A | READER_NFC_B |
    READER_NFC_F | READER_NFC_V | READER_SKIP_NDEF_CHECK`, with this activity as
    `ReaderCallback`. Failure is swallowed (`runCatching ... getOrDefault(false)`).
  - `onTagDiscovered(tag)` (line 128): converts `tag.id` bytes to a UID and posts
    `configure(uid)` / `toggle(uid)` to the UI thread.
  - `onPause()` / `onDestroy()`: disable reader mode.
  - `configure(uid)` (line 141): guards with `handled`, disables reader mode, calls
    `store.setTag(uid)`; toasts `"Tag saved."` on success or
    `"End the current session before changing your tag."` when a session is active; finishes.
  - `toggle(uid)` (line 157): calls `store.toggleByTag(uid, SessionOrigin.PHYSICAL)`; toasts:
    - `Started` → `"Physical NFC tag: focus session started."`
    - `Ended` → `"Physical NFC tag: focus session ended."`
    - `NoTag` → `"No tag saved yet. Open TapFocus to register this tag."`
    - `WrongTag` → `"That is not your registered tag."`
    - `Ignored` → no toast
    Then finishes.
  - `ConfigureTagScreen` (line 175): editorial scan UI. It re-reads `readSystemAccess(context)` on
    `ON_RESUME` and shows one of three messages: NFC unavailable, NFC off (plus an
    "Open NFC settings" button), or scan instructions. Has a Cancel button and a footer note
    that only the public ID is stored on the phone.
  - `uidFromIntent`: requires action `NfcAdapter.ACTION_TECH_DISCOVERED` and a real
    `NfcAdapter.EXTRA_TAG`; if `EXTRA_ID` is present it must equal `tag.id`. It formats the ID
    with pure `formatTagUid` (uppercase hex joined by `:`, e.g. `04:A2:1B:3C`); empty IDs
    return `null`. `configureIntent(context)` builds the explicit intent with `mode=configure`
    and the per-process `token`; used by Setup and Focus.
- **Data read/written:** `tag_uid`, `last_scan_at`, session keys through `FocusStore`; system
  access via `readSystemAccess`.
- **Failure conditions:** no NFC adapter or NFC disabled means reader mode is not enabled and no
  tag can be registered or toggled via NFC; configure UI stays open until Cancel. Background tag
  dispatch while the screen is locked/off is not supported by TapFocus code and is documented as
  unsupported in README. If the tag arrives while the pause overlay is up, dispatch depends on
  the system (README lists this as an untested edge case).
- **Permissions:** `android.permission.NFC`; relies on system NFC dispatch to the exported
  activity.

### 2.7 `BootReceiver` — boot / package-replaced cleanup

Source: [BootReceiver.kt](app/src/main/java/com/tapfocus/app/receiver/BootReceiver.kt#L12)

- **Trigger:** `android.intent.action.BOOT_COMPLETED` and
  `android.intent.action.MY_PACKAGE_REPLACED` (manifest `exported="true"`).
- **Logic:** ignores other actions; calls `goAsync()`; on `Dispatchers.IO` runs
  `TapFocusApp.store.expireIfNeeded()` and `TapFocusApp.store.reconcileDeveloperMode()`; catches
  and logs errors, and always calls `pending.finish()`.
- **Effect:** clears a timed session whose `ends_at` has passed while the phone was off. An
  unexpired session or an open-ended session is left untouched (it stays "active" in DataStore
  after reboot). The receiver does **not** start the Accessibility service or any Activity.
- **Permissions:** `RECEIVE_BOOT_COMPLETED`.

### 2.8 `MainActivity` and Compose shell

Sources: [MainActivity.kt](app/src/main/java/com/tapfocus/app/ui/MainActivity.kt#L11),
[FocusApp.kt](app/src/main/java/com/tapfocus/app/ui/FocusApp.kt)

- **`MainActivity`:** launcher activity (`MAIN`/`LAUNCHER`, exported). `onCreate` (line 12) calls
  `enableEdgeToEdge` with light/transparent system bars, reads `TapFocusApp.store`, and sets
  content `FocusApp(store)`.
- **`FocusApp(store)`** (line 67): collects `store.data` with `collectAsStateWithLifecycle`
  (`initialValue = null`) and wraps everything in `TapFocusTheme`:
  - `null` → blank `Paper`-coloured box (loading first DataStore emission).
  - `!onboarded` → `WelcomeScreen(onStart = { completeOnboarding() })`.
  - otherwise → `MainShell(data, store)`.
- **`MainShell`** (line 84): creates a `NavHost` with start destination `"focus"` and three routes:
  - `focus` → `FocusScreen(data, store, access, onOpenApps, onOpenSetup)`
  - `apps` → `AppsScreen(data, store)`
  - `setup` → `SetupScreen(data, store, access, active, onOpenApps)`
  It computes `access = rememberSystemAccess()` and
  `active = rememberSessionActive(data.session)` (recomputed on session changes and once at the
  exact expiry moment, not continuously), passes `active` to Apps and Setup, and renders
  `PosterBottomBar` in the `Scaffold` bottom bar. Tab presses use `openRoute` with
  `popUpTo(startDestination) { saveState = true }`, `launchSingleTop = true`,
  `restoreState = true`. In-screen buttons use plain `navigate("apps"|"setup") { launchSingleTop }`.
- **`PosterBottomBar`** (line 145): three tabs — Focus (`Icons.Rounded.Nfc`), Apps
  (`Icons.Rounded.Apps`), Setup (`Icons.Rounded.Tune`) — from the private `Tabs` list (line 60).
  The selected tab shows a 3dp `Forest` indicator bar and `Forest` icon/label; others use `Muted`.
- **Permissions:** none.

### 2.9 UI screens

All screens are Compose functions that receive `data: FocusData` and call suspend methods on
`FocusStore` from `rememberCoroutineScope()`.

| Screen | Source | Inputs | Purpose and notable logic |
|---|---|---|---|
| `WelcomeScreen` | [WelcomeScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/WelcomeScreen.kt#L41) | `onStart` | First-run poster: wordmark, 3 steps, "Set up TapFocus" button calls `completeOnboarding()` in `FocusApp`. |
| `FocusScreen` | [FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L99) | `data`, `store`, `access`, `onOpenApps`, `onOpenSetup` | Home tab. Countdown loop (`LaunchedEffect` at line 112) ticks every 500 ms while active/timed and calls `store.expireIfNeeded()` at the end. Computes `active = session.isActiveAt(now)`, `pausedPackages` = session snapshot while active else `data.blockedPackages`, `remaining` string, loads up to 8 app icons on `Dispatchers.IO`, builds the `issues` list. Renders header/badge, heading, `SessionCard`, `SetupWarningCard` (if issues), duration `ChoiceChip`s (only when idle: `Until tag` = 0, `25 min`, `45 min`, `60 min` → `store.setDuration`), `TagCard`, `PausedAppsCard`. Idle "End session" confirm dialog (`END FOCUS SESSION?`) calls `store.endSession()`. |
| `AppsScreen` | [AppsScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/AppsScreen.kt#L74) | `data`, `store` | Loads launchable apps once (`LaunchedEffect(Unit)`, `Dispatchers.IO`), filters by label/package substring, shows count. Rows toggle `store.setBlocked(pkg, !isSelected)`. Shows an amber banner when a session is active ("CHANGES APPLY TO YOUR NEXT SESSION"). Its `active` check is evaluated at composition time. |
| `SetupScreen` | [SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L80) | `data`, `store`, `access`, `active`, `onOpenApps` | Setup checklist. Core readiness = 4 booleans: accessibility enabled, `nfcAvailable && nfcEnabled`, `tagUid != null`, `blockedPackages.isNotEmpty()`. Items 01–05: Accessibility (opens disclosure dialog first when disabled, then `openAccessibilitySettings`), NFC (`openNfcSettings`), NFC tag (starts `NfcScanActivity.configureIntent`; hidden while `active`; disabled when `!nfcAvailable`), Paused apps (goes to Apps), Battery optimization (optional, `requestBatteryExemption`). Sections 06 Developer/Test Mode (`DeveloperTestModeCard`, line 444), 07 How it works, 08 Good to know. |
| `BlockScreen` | [BlockScreen.kt](app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt#L49) | `appLabel`, `appIcon`, `endLabel`, `onLeave` | Pause overlay content; used only by `BlockOverlayHost`. |

Sub-composables worth knowing when changing code:

- `SessionCard` ([FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L300)) —
  idle card shows duration and paused count; active card shows remaining time (or `UNTIL TAG`),
  origin note for `PHYSICAL`/`SIMULATED`, started clock, paused count, and an "End session" button
  that opens the confirm dialog.
- `TagCard` ([FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L566)) —
  shows registered tag or "Add an NFC tag"; simulated tag gets a "Simulated" badge and a
  placeholder label instead of the UID; hides register/replace while active or when a simulated
  tag is linked on a device without NFC.
- `PausedAppsCard` ([FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L701)) —
  icon strip (max 8 + "+N") and "CHOOSE" link to Apps.
- `SetupItem` ([SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L354)) —
  shared checklist row with status badge.
- `DeveloperTestModeCard` ([SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L444)) —
  see §3.5.
- Shared components: [Components.kt](app/src/main/java/com/tapfocus/app/ui/Components.kt) defines
  `HeadingPart`, `BrandMark`, `SectionLabel`, `IndexLabel`, `StatusBadge`, `PosterHeading`,
  `FlatCard`, `PosterButton`, `PosterOutlinedButton`, `IndexTile`, `MetaLine`, `IndexNumber`.
  `SectionLabel` (line 89), `IndexTile` (line 266) and `IndexNumber` (line 324) are currently
  unused by any screen.
- Theme: [Theme.kt](app/src/main/java/com/tapfocus/app/ui/theme/Theme.kt) — logo palette
  (`LogoBlack`, `LogoWhite`, `Lime`, `OnLime`), theme-aware colour tokens as `@Composable`
  getters, Archivo / Barlow Condensed / Instrument Serif families, typography and 2–4 dp
  shapes, light and dark schemes, `resolveDarkTheme`, `ApplySystemBars`, and
  `TapFocusTheme(darkTheme)`. `Forest` is the theme accent (lime `0xFFC6F13A` in dark mode,
  dark lime `0xFF4F6600` in light mode); `DeepForest`/`Cream` are fixed logo black/white.
  The saved `ThemeMode` (`SYSTEM`/`LIGHT`/`DARK`, key `theme_mode`) is set in Setup →
  Appearance; the pause overlay is always dark.

### 2.10 Utilities

**`AppCatalog.kt`** — [source](app/src/main/java/com/tapfocus/app/util/AppCatalog.kt)

- `loadLaunchableApps(context)` (line 19): queries `ACTION_MAIN` + `CATEGORY_LAUNCHER` activities
  (`MATCH_ALL`; API 33+ uses `ResolveInfoFlags`), de-duplicates by package, excludes home
  packages, TapFocus itself and `com.android.settings`, resolves label and a 96×96 icon
  (`runCatching`, icon nullable), sorts by lowercase label. Runs on `Dispatchers.IO` from
  `AppsScreen`.
- `launchablePackages(context)` (line 36): package set of launcher activities (no exclusions);
  used by the service to decide when to hide the overlay.
- `appIdentity(context, packageName)` (line 39): label + 128×128 icon with fallback
  `packageName to null`.
- `homePackages(context)` (line 49): packages handling `ACTION_MAIN` + `CATEGORY_HOME`.
- **Failure:** all package-manager calls are wrapped or default to empty/fallback values.
- **Permission/queries:** relies on the manifest `<queries>` entries for MAIN/LAUNCHER and
  MAIN/HOME (Android 11+ package visibility).

**`SystemAccess.kt`** — [source](app/src/main/java/com/tapfocus/app/util/SystemAccess.kt)

- `SystemAccess(accessibilityEnabled, nfcAvailable, nfcEnabled, batteryUnrestricted)` (line 22).
- `readSystemAccess(context)` (line 29): `NfcAdapter.getDefaultAdapter(context)` (`nfcAvailable =
  adapter != null`, `nfcEnabled = adapter?.isEnabled == true`),
  `PowerManager.isIgnoringBatteryOptimizations(packageName)`, and `isAccessibilityEnabled`.
- `isAccessibilityEnabled(context)`: returns true when `AccessibilityManager`'s enabled-service
  list contains the service component; otherwise it checks `ACCESSIBILITY_ENABLED == 1` and a
  colon-separated entry in `ENABLED_ACCESSIBILITY_SERVICES` (full or `.` short form, parsed by
  pure `util/AccessibilityRules.kt`). This is a best-effort heuristic; OEM variation is
  possible.
- `rememberSystemAccess()` (line 58): Compose state refreshed on construction and on every
  `Lifecycle.Event.ON_RESUME` of the current `LocalLifecycleOwner`.
- `openAccessibilitySettings` (line 72): `ACTION_ACCESSIBILITY_SETTINGS`.
- `openNfcSettings` (line 76): `ACTION_NFC_SETTINGS`, falls back to `ACTION_WIRELESS_SETTINGS`.
- `requestBatteryExemption` (line 81): `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` with
  `package:<app>` URI, falls back to `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`.
- All settings intents use `runCatching` so a missing system Activity cannot crash the app.

---

## 3. Data and state

### 3.1 DataStore schema (`tapfocus`)

Defined in `FocusStore.Keys` ([FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L171))
and mapped in `FocusData` (line 23). File: `tapfocus.preferences_pb` in app-private storage.
`allowBackup="false"` in the manifest.

| Key | Type | Default when absent | Written by | Cleared / reset by | Exposed as |
|---|---|---|---|---|---|
| `blocked_packages` | `Set<String>` | empty set | `setBlocked()` from Apps | removals via `setBlocked(pkg,false)` | `FocusData.blockedPackages` |
| `session_blocked_packages` | `Set<String>` | empty set | `toggleByTag` on `Started` (snapshot of current `blocked_packages`) | `clearSession` (removed) | `FocusData.session.blockedPackages` |
| `tag_uid` | `String` | `null` | `setTag()` (normalized) — triggered by real scan or Developer/Test Mode | replaced by `setTag()` only when no active session; removed when Developer/Test Mode is turned off while it is the simulated placeholder (`reconcileDeveloperMode`) | `FocusData.tagUid`, also `FocusData.session.tagUid` |
| `duration_minutes` | `Int` | `45` (`DEFAULT_DURATION_MINUTES`) | `setDuration()` from Focus chips (0/25/45/60) | never | `FocusData.durationMinutes` |
| `session_active` | `Boolean` | `false` | `toggleByTag` on `Started` (`true`) | `clearSession` (`false`) | `FocusData.session.active` |
| `session_started_at` | `Long` (ms) | `0` | `toggleByTag` on `Started` (`now`) | `clearSession` (`0`) | `FocusData.session.startedAt` |
| `session_ends_at` | `Long` (ms) | `0` | `toggleByTag` on `Started` (`now + minutes*60000`, or `0` = open-ended) | `clearSession` (`0`) | `FocusData.session.endsAt` |
| `last_scan_at` | `Long` (ms) | `0` | `toggleByTag` on `Started`/`Ended` (`now`); reset to `0` by `setTag()` and `endSession()` | not cleared by timer expiry (`clearSession` alone) | `FocusData.lastScanAt` |
| `onboarded` | `Boolean` | `false` | `completeOnboarding()` | never | `FocusData.onboarded` |
| `developer_mode` | `Boolean` | `false` | `setDeveloperMode()` from Setup switch | never | `FocusData.developerMode` |
| `session_origin` | `String` | absent → `NONE` | `toggleByTag` on `Started` (`PHYSICAL` or `SIMULATED` name) | `clearSession` (removed) | `FocusData.sessionOrigin` |

Notes:

- `FocusData.session.tagUid` is populated from `tag_uid` (the currently registered tag), not from
  a separate per-session key.
- Enum decoding uses `SessionOrigin.entries.firstOrNull { it.name == raw } ?: NONE`.
- Some writes are skipped on purpose: on `Ignored`, `NoTag`, `WrongTag` no session keys are
  written; on `Ended` the session keys are cleared and only `last_scan_at` is updated; on
  `NoTag`/`WrongTag` the only possible write is clearing a stale expired session when
  `session_active` was still `true` and `isActiveAt(now)` is false.

### 3.2 Session states and transitions

| Current persisted state | Operation | Result |
|---|---|---|
| No active session (`session_active=false` or expired `ends_at <= now`) | matching tag tap (>= 2 s since `last_scan_at`) | `Started`: active=true, `started_at=now`, `ends_at=now+duration` or `0`, `session_blocked_packages = blocked_packages`, `session_origin = origin`, `last_scan_at=now` |
| Active (including open-ended) | matching tag tap, >= 2 s since `last_scan_at` | `Ended`: session keys cleared, `last_scan_at=now` |
| Active | any tag tap within 2 s of `last_scan_at` | `Ignored`: nothing changes; no toast |
| Active or idle | non-matching tag | `WrongTag`: session untouched (stale expired flag may be cleared); toast |
| Idle / active | no `tag_uid` configured | `NoTag`: session untouched (stale expired flag may be cleared); toast |
| Active timed | timer reaches `ends_at` | cleared by `expireIfNeeded()` from the service timer, FocusScreen loop, app start, or boot receiver |
| Active timed / open-ended | manual "End session" confirm in Focus | `endSession()` → session keys cleared; `last_scan_at` kept |
| Active timed / open-ended | `setTag()` | refused (`false`); UI hides or disables tag change while active |
| Expired-but-flagged (`session_active=true`, `ends_at<=now`) | `expireIfNeeded()`, or next app start / boot / service event / data emission | cleared |
| Active timed / open-ended | device reboot | if expired: cleared by `BootReceiver`; if not expired or open-ended: remains active in DataStore |

`Session.isActiveAt(now)` = `active && (endsAt == 0L || now < endsAt)`. An open-ended session
never expires by itself.

### 3.3 `toggleByTag` persistence detail

[FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L93) reads the current tag,
current `blocked_packages` (used as the new session's blocked list), session keys and duration,
calls `toggleSession`, then:

- `Started` → writes `session_active=true`, `session_started_at`, `session_ends_at`,
  `session_blocked_packages = outcome.session.blockedPackages`, `session_origin = origin.name`,
  `last_scan_at = outcome.lastScanAt`.
- `Ended` → `clearSession(prefs)`, then `last_scan_at = outcome.lastScanAt`.
- `Ignored` → no writes.
- `NoTag` / `WrongTag` → if `session_active` was true and the session was already expired at
  `now`, `clearSession(prefs)`; otherwise no writes.

### 3.4 Tag UID storage and comparison

- Real tags: UID is the tag's public ID bytes formatted as uppercase hex with `:` separators
  (`NfcScanActivity.uidFromBytes`), then `normalizeUid()` trims and uppercases.
- Comparison in `toggleSession` normalizes both configured and scanned UID (`Locale.US`
  uppercase) before comparing, so case differences do not matter.
- The placeholder `SIMULATED-TEST-TAG` is stored in the same `tag_uid` key. Real tag byte
  formatting cannot produce it.
- Display: `formatUid` replaces `:` with spaces in Focus/Setup; the simulated ID is displayed as
  "Simulated test tag (not physical)" instead.
- Registering a new tag replaces `tag_uid` and resets `last_scan_at = 0`. Allowed only when no
  session is active (an expired flagged session is cleared first).
- A UID is not a secret; there is no authentication beyond matching the stored string.

### 3.5 Developer / Test Mode

Implemented in `DeveloperTestModeCard`
([SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L444)).

- The switch calls `store.setDeveloperMode(enabled)` → persisted `developer_mode`.
- The card content only appears when `data.developerMode == true`. It shows:
  - `Active`/`Inactive` badge and a source sentence:
    - active + `SIMULATED` → "Focus session active — simulated NFC start."
    - active + `PHYSICAL` → "Focus session active — physical NFC start."
    - active + other → "Focus session active."
    - inactive → "Focus session inactive."
  - Tag section:
    - `tagUid == null`: button **Register test tag (no scan)** → `store.setTag(SIMULATED_TAG_UID)`.
      Toast on success: "Simulated test tag registered. No NFC scan happened."; on refusal:
      "End the current session before changing the tag."
    - `tagUid == SIMULATED_TAG_UID`: explains no physical tag is linked; that ID works only with
      simulated taps.
    - otherwise (a real tag is registered): explains simulated taps will reuse that UID; no
      physical scan happens.
  - Button **Simulate NFC tap (start session)** / **(end session)** — disabled when `tagUid ==
    null`; calls `store.toggleByTag(tagUid, SessionOrigin.SIMULATED)` with the current
    `tagUid` (could be the simulated placeholder or a real registered UID). Toasts:
    - `Started` → "Simulated NFC tap: focus session started."
    - `Ended` → "Simulated NFC tap: focus session ended."
    - `Ignored` → "Simulated NFC tap ignored: wait 2 seconds between taps, like real NFC."
    - `NoTag` → "Simulated NFC tap: register the test tag first."
    - `WrongTag` → "Simulated NFC tap did not match the registered tag."
  - Footnote stating it calls the same toggle as a real tag, does not use the NFC reader, and
    waits 2 seconds.
- Developer mode does **not** change blocking logic, expiry, debounce or the accessibility
  overlay. It only changes the origin label (`SIMULATED` instead of `PHYSICAL`), the UI copy,
  and the wording of Focus issues when Developer Mode is on:
  - no NFC hardware → "No NFC hardware. Simulated NFC is in Setup."
  - no tag → "No tag is registered. Register a test tag in Setup."
- Turning Developer/Test Mode off hides the card and reconciles stored state: if `tag_uid` is
  `SIMULATED-TEST-TAG` it is removed (and `last_scan_at` reset), and an active session with
  origin `SIMULATED` is ended. A real registered tag and a physical session are untouched.
  Startup and boot run the same reconcile for data written by older builds.
- The Setup core-step "NFC tag" counts `tagUid != null` regardless of whether it is the
  simulated ID; the NFC step still requires an NFC adapter that is enabled.

### 3.6 Session origin distinctions

`SessionOrigin` is persisted in `session_origin` only when a session starts and removed when the
session ends. Where it is shown or used:

- `FocusScreen.SessionCard` — note "Started by a simulated NFC tap (Developer/Test Mode). No
  physical scan happened." or "Started by a physical NFC tag."; `NONE` shows no note.
- `FocusScreen.SessionCard` active labels — simulated sessions show "LEFT IN THIS SIMULATED
  SESSION" / "END IN SETUP → DEVELOPER/TEST MODE WHENEVER YOU ARE READY" and a different footer
  hint; physical sessions show the regular strings.
- `SetupScreen.DeveloperTestModeCard` — active origin sentence (§3.5).
- `NfcScanActivity` passes `PHYSICAL`; the Developer/Test Mode button passes `SIMULATED`.
  `toggleByTag`'s default parameter is `PHYSICAL`.

### 3.7 Blocked application storage

- Selected packages persist in `blocked_packages` (a `Set<String>`), toggled only from
  `AppsScreen` via `store.setBlocked`.
- At session start the set is copied into `session_blocked_packages`; while the session is
  active, the Accessibility service checks `data.session.blockedPackages` (the snapshot), not
  `data.blockedPackages`. Changes made in Apps during a session therefore apply to the next
  session (the Apps screen states this in its banner).
- `FocusScreen` shows the session snapshot while active and the live selection while idle.
- The app picker excludes TapFocus, `com.android.settings`, and all home-launcher packages.
- Blocking is per package name from `TYPE_WINDOW_STATE_CHANGED` events.

### 3.8 Debouncing and duplicate events

- Debounce is time-based: `SCAN_DEBOUNCE_MS = 2_000L` in `toggleSession`, using persisted
  `last_scan_at`. It applies to real NFC and simulated taps because both go through
  `FocusStore.toggleByTag` → `toggleSession`.
- Order of checks in `toggleSession`: `NoTag` (nothing configured) → `WrongTag` (blank or
  non-matching scanned tag) → `Ignored` (matching tag inside debounce) → `Ended` (active) →
  `Started`. A wrong tag is therefore always reported as `WrongTag`, even inside the debounce of
  a previous valid scan.
- Only successful `Started`/`Ended` transitions update `last_scan_at`; `Ignored`, `NoTag` and
  `WrongTag` leave it unchanged. `setTag` and manual `endSession` reset it to `0`.
- Guard `now >= lastScanAt` prevents a backwards clock from blocking taps indefinitely.
- Manual `endSession()` resets `last_scan_at`, so the next valid scan starts a session at once.
  Timer expiry leaves it unchanged; tapping after expiry starts a new session (intended).
- Accessibility duplicate events: `onAccessibilityEvent` ignores a repeat event for the package
  whose overlay is already showing (`overlayPackage == pkg && overlayHost?.isShowing == true`).
  Non-launchable packages do not dismiss the overlay. `NfcScanActivity` guards registration with
  `handled`; tag-mode toggles are guarded by the 2-second debounce (a second dispatch within 2 s
  returns `Ignored`).

---

## 4. Subsystems and dependencies (from the Graphify graph)

Graph snapshot: Graphify `0.9.131`, `graphify-out/graph.json` — **434 nodes, 1264 edges,
18 communities** (6 shown, 12 thin omitted); 99% `EXTRACTED`, 1% `INFERRED`, 0% `AMBIGUOUS`.
The graph was refreshed after the audit fixes (`graphify update .`; working tree on commit
`c9d3e672` plus uncommitted audit changes). It covers the Kotlin source/test files under
`app/src`, including the two new pure helper files `service/OverlayPolicy.kt` and
`util/AccessibilityRules.kt`. It does **not** cover the manifest, XML resources, fonts or
Markdown docs.

Major subsystems (inferred from source, consistent with graph communities):

| Subsystem | Files | Depends on | Depended on by |
|---|---|---|---|
| Data / session core | `data/SessionLogic.kt`, `data/FocusStore.kt`, `TapFocusApp.kt` | Android DataStore | UI screens, `NfcScanActivity`, `FocusAccessibilityService`, `BootReceiver`, `MainActivity` |
| App shell / UI | `ui/MainActivity.kt`, `ui/FocusApp.kt`, `ui/screens/*`, `ui/Components.kt`, `ui/theme/Theme.kt` | FocusStore, SessionLogic, NfcScanActivity, SystemAccess, AppCatalog | — |
| Pause overlay | `ui/BlockScreen.kt`, `service/BlockOverlay.kt` | Compose, lifecycle/savedstate | `FocusAccessibilityService` |
| Foreground detection | `service/FocusAccessibilityService.kt` | FocusStore, BlockOverlayHost, AppCatalog, SystemAccess model | system Accessibility binding |
| NFC entry | `nfc/NfcScanActivity.kt` | FocusStore, SessionLogic, SystemAccess, UI components | system NFC dispatch, Setup/Focus buttons |
| Boot cleanup | `receiver/BootReceiver.kt` | FocusStore, TapFocusApp | system boot/package-replaced broadcasts |
| System/app utilities | `util/SystemAccess.kt`, `util/AppCatalog.kt` | Android Settings/PackageManager/NfcAdapter/PowerManager | UI screens, NFC activity, Accessibility service |

God nodes (most connected symbols) from `graphify god-nodes`: `FocusStore` (26 edges),
`FocusScreen()` (23), `SetupScreen()` (23), `NfcScanActivity` (20), `PosterHeading()` (18),
`FocusData` (17), `Session` (17), `BrandMark()` (16), `FocusAccessibilityService` (15),
`FlatCard()` (15). `FocusData` and `FocusStore` are the main cross-community bridges, which
matches the design: all runtime state flows through `FocusStore.data`.

Graph communities (labels are unnamed because clustering ran with `--no-label`):

| Id | Size | Dominant content |
|---|---|---|
| 0 | 52 | `FocusAccessibilityService`, `TapFocusApp`, `BootReceiver`, AppCatalog helpers |
| 1 | 47 | Compose screens and shared components |
| 2 | 34 | `FocusStore`, `FocusApp`, `MainShell`, bottom bar, DataStore imports |
| 3 | 32 | `SessionLogic`, `SessionLogicTest`, enums and formatters |
| 4 | 27 | `BlockOverlayHost`, `OverlayOwner`, lifecycle/window classes |
| 5 | 25 | Focus/Setup-specific Compose symbols |
| 6 | 22 | `SystemAccess` utilities |
| 7 | 21 | `NfcScanActivity` lifecycle and NFC helpers |
| 8–14 | 8–20 each | Per-file Compose imports/icons/theme symbols |
| 15–18 | 1–4 | `gradlew`, Gradle scripts |

See [CODEBASE_MAP.md](CODEBASE_MAP.md) for the query commands and file-by-file map.

---

## 5. Permissions and manifest declarations

Source: [AndroidManifest.xml](app/src/main/AndroidManifest.xml).

| Declaration | Type | Used for |
|---|---|---|
| `android.permission.NFC` | Normal (install-time) | NFC reader mode and `TECH_DISCOVERED` dispatch |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Normal | `BootReceiver` on `BOOT_COMPLETED` |
| `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Special access (user-granted) | Opening the battery exemption prompt; optional |
| `uses-feature android.hardware.nfc required="false"` | Feature | Keeps the app installable without NFC hardware; app degrades to Developer/Test Mode |
| `queries` MAIN/LAUNCHER, MAIN/HOME | Package visibility | App list (`AppCatalog`) and home-package detection (Android 11+) |
| Accessibility service with `BIND_ACCESSIBILITY_SERVICE`, `exported="true"` | User-enabled special access | Foreground package detection and `TYPE_ACCESSIBILITY_OVERLAY` windows |
| `NfcScanActivity` `exported="true"` with `TECH_DISCOVERED` | Intent filter | Background tag taps; the launcher intent is separate |
| `BootReceiver` `exported="true"` with `BOOT_COMPLETED` + `MY_PACKAGE_REPLACED` | Intent filters | Expired-session cleanup |
| `android:allowBackup="false"` | Application attribute | Keeps DataStore out of Android backup |

Not requested: `INTERNET`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `PACKAGE_USAGE_STATS`,
contacts, location, camera, microphone, advertising ID.

`FocusAccessibilityService` configuration
([accessibility_service_config.xml](app/src/main/res/xml/accessibility_service_config.xml)):
`accessibilityEventTypes="typeWindowStateChanged"`, `feedbackGeneric`, `flagDefault`,
`canRetrieveWindowContent="false"`, `notificationTimeout="100"`,
`settingsActivity="com.tapfocus.app.ui.MainActivity"`, description from
[strings.xml](app/src/main/res/values/strings.xml).

---

## 6. Failure conditions summary

- **Accessibility disabled / revoked:** service stops (or never starts); blocked apps open
  normally; Focus and Setup show the accessibility warning/step as not ready. Re-enabling lets
  the system bind the service again; state is read from DataStore. *(Unverified on device;
  code-level behavior is clear.)*
- **NFC unavailable:** `readSystemAccess` reports `nfcAvailable=false`; NFC step and tag
  register/replace actions are disabled; warnings point to Developer/Test Mode.
- **NFC disabled:** `nfcEnabled=false`; Setup NFC step not ready; configure screen shows a
  button to NFC settings; real tags cannot toggle a session.
- **No registered tag:** tag taps return `NoTag`; Focus lists "No NFC tag is registered."; the
  simulate button is disabled.
- **Wrong tag:** `WrongTag`, session unchanged, toast from `NfcScanActivity`.
- **Rapid double scan:** `Ignored` within 2 s; no state change.
- **Active session + tag change attempt:** `setTag` returns `false`; Setup hides the button and
  Focus hides register/replace; a toast explains.
- **Overlay window add failure:** `BlockOverlayHost.show` returns `false`; service logs
  `"Block overlay failed to show for <pkg>"`; blocking is effectively absent for that event and
  no retry happens until the next relevant event.
- **Force stop / battery killer:** no foreground service or watchdog exists; blocking stops until
  the Accessibility service is running again. State remains in DataStore.
- **Clock change:** remaining time is computed from `System.currentTimeMillis()` against
  `ends_at`; changing the clock changes expiry.
- **DataStore read failure:** corruption resets the file via `ReplaceFileCorruptionHandler`;
  other read errors are logged, emit `FocusData()` defaults, and retry every 2 s. Write failures
  are not caught per UI call.
- **Process death:** all durable state is in DataStore; `TapFocusApp.onCreate` clears expired
  sessions on next process start.
