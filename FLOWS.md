# TapFocus User and System Flows

End-to-end execution traces for the 15 journeys required by the knowledge-system task. Each step
cites the actual file and line in the current working tree (commit `8a32fe71` + uncommitted UI
restyle). All of this was traced by **reading source**, not by running the app.

Status tags:

- **Implemented** — code path exists and was read in full.
- **Unverified** — depends on Android system/OEM/NFC behaviour and has not been exercised.
- **Not implemented** — no code path exists.

For component details see [ARCHITECTURE.md](ARCHITECTURE.md); for data keys see
[ARCHITECTURE.md §3](ARCHITECTURE.md#3-data-and-state).

> **Audit update (2026-12-19):** the overlay is now re-evaluated when session data changes, not
> only on window events; Developer/Test Mode off removes the simulated tag and ends a simulated
> session; `NfcScanActivity` validates the dispatch action, `EXTRA_TAG`/`EXTRA_ID` and a
> per-process configure token; manual end resets the scan debounce. See KNOWN_ISSUES.md §2.

---

## 1. Initial application launch

**Trigger:** user taps the TapFocus launcher icon. Launcher activity is `.ui.MainActivity`
(`MAIN`/`LAUNCHER`, `exported="true"` — [AndroidManifest.xml](app/src/main/AndroidManifest.xml)).

1. Android creates the process and `TapFocusApp`. `TapFocusApp.onCreate()` (line 14) launches
   `store.expireIfNeeded()` on an IO coroutine scope
   ([TapFocusApp.kt](app/src/main/java/com/tapfocus/app/TapFocusApp.kt#L14)).
2. `MainActivity.onCreate()` (line 12) calls `enableEdgeToEdge(...)`, reads
   `(application as TapFocusApp).store`, and calls `setContent { FocusApp(store) }`
   ([MainActivity.kt](app/src/main/java/com/tapfocus/app/ui/MainActivity.kt#L12)).
3. `FocusApp(store)` (line 67) calls `store.data.collectAsStateWithLifecycle(initialValue = null)`
   (line 68) ([FocusApp.kt](app/src/main/java/com/tapfocus/app/ui/FocusApp.kt#L67)).
   - First composition has `data == null` → blank `Paper`-coloured `Box`.
   - `FocusStore.data` (line 38) reads DataStore file `tapfocus`; on `IOException` it emits
     `emptyPreferences()` ([FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L38)).
4. First real emission arrives with `FocusData(onboarded = false)` by default:
   - `!current.onboarded` → `WelcomeScreen(onStart = { scope.launch { store.completeOnboarding() } })`.
5. After the user taps "Set up TapFocus", `completeOnboarding()` (line 60) writes
   `onboarded = true`; the flow re-emits and `FocusApp` switches to `MainShell` (line 84), whose
   `NavHost` starts at route `"focus"` with bottom tabs Focus / Apps / Setup.
6. `MainShell` calls `rememberSystemAccess()` (re-read on each `ON_RESUME`) and computes
   `active = data.session.isActiveAt(System.currentTimeMillis())`.

**Parallel startup work:** if the previous process left a timed session whose `ends_at` has
passed, the `TapFocusApp` coroutine clears it via `expireIfNeeded()` (line 146). An unexpired or
open-ended session is left active, so the UI opens showing the active session.

**Data read/written:** reads `onboarded`, session keys, all DataStore keys; may clear expired
session keys. **Failure:** DataStore `IOException` → defaults; non-IO exceptions propagate.

---

## 2. First-time setup

**Trigger:** fresh install (`onboarded` absent/false) → `WelcomeScreen`
([WelcomeScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/WelcomeScreen.kt#L41)).

1. Welcome shows the three steps and "Set up TapFocus"; pressing it calls
   `FocusStore.completeOnboarding()` (line 60) → `MainShell` at `"focus"`.
2. The Focus tab lists setup issues from `FocusScreen`'s `issues` builder:
   accessibility off, NFC unavailable/off, no tag, no paused apps. "OPEN SETUP" navigates to
   `"setup"` (`onOpenSetup`).
3. Setup (`SetupScreen`, line 80) computes four core readiness booleans:
   `access.accessibilityEnabled`, `access.nfcAvailable && access.nfcEnabled`,
   `data.tagUid != null`, `data.blockedPackages.isNotEmpty()`. The header badge shows `Ready` or
   `N / 4`; item 04 in the card is the same count.
4. The five checklist items (sections 01–05):
   - **01 Accessibility service** — when disabled, opens the in-app disclosure dialog
     ("ACCESSIBILITY PERMISSION", confirm "I UNDERSTAND, OPEN SETTINGS") which calls
     `openAccessibilitySettings(context)`; when enabled, the button directly opens settings.
     A note mentions Android 13+ "Allow restricted settings" for sideloaded APKs.
   - **02 NFC** — description depends on `access.nfcAvailable`; button opens `openNfcSettings`
     and is disabled when no adapter exists.
   - **03 NFC tag** — button starts `NfcScanActivity.configureIntent(context)`; hidden while a
     session is active (`active` argument); disabled when `!access.nfcAvailable`; shows the UID
     or simulated-tag note. (See flows 5–6.)
   - **04 Paused apps** — `onOpenApps` navigates to `"apps"` (`AppsScreen`).
   - **05 Battery optimization** — optional; `requestBatteryExemption(context)`.
5. Apps tab: `AppsScreen` loads launchable apps, lets the user toggle rows (`store.setBlocked`).
6. Sections 06–08: Developer/Test Mode (flow 12), "HOW IT WORKS", "GOOD TO KNOW".
7. Setup is scrollable; `verticalScroll(rememberScrollState())`.

---

## 3. Accessibility permission activation

**Trigger:** user enables "TapFocus app blocking" inside system Accessibility settings, or
toggles it in the app.

1. App side: Setup item 01 → `showAccessibilityDisclosure = true` → dialog → confirm calls
   `openAccessibilitySettings(context)` → `Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)`
   ([SystemAccess.kt](app/src/main/java/com/tapfocus/app/util/SystemAccess.kt#L72)).
2. User selects "TapFocus app blocking" in Settings. Android binds
   `.service.FocusAccessibilityService` using
   [accessibility_service_config.xml](app/src/main/res/xml/accessibility_service_config.xml):
   events `typeWindowStateChanged`, `flagDefault`, `canRetrieveWindowContent=false`,
   `notificationTimeout=100` ([AndroidManifest.xml](app/src/main/AndroidManifest.xml)).
3. `FocusAccessibilityService.onCreate()` (line 34) snapshots `homePackages(this)` and
   `launchablePackages(this)` and starts collecting `store.data` on
   `Dispatchers.Main.immediate`. The first emission calls `onDataChanged` → schedules expiry if
   the stored session is active and timed, or hides overlay/clears expired session otherwise
   ([FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L34)).
4. User returns to TapFocus. `MainActivity` resumes → `rememberSystemAccess()`'s lifecycle
   observer refreshes `readSystemAccess(context)` on `ON_RESUME`
   ([SystemAccess.kt](app/src/main/java/com/tapfocus/app/util/SystemAccess.kt#L58)).
   `isAccessibilityEnabled` (line 40) checks `ACCESSIBILITY_ENABLED == 1` **and** that
   `ENABLED_ACCESSIBILITY_SERVICES` contains a `ComponentName` equal to
   `FocusAccessibilityService`.
5. Setup item 01 turns READY and the Focus warning disappears once the state refreshes.

**Failure branches:** on Android 13+ sideloaded installs the Settings toggle may be greyed out
until "Allow restricted settings" is enabled (copy in Setup; platform behaviour, unverified
here). Opening settings is wrapped in `runCatching`, so a missing settings Activity cannot crash
the app.

---

## 4. NFC availability detection

**Trigger:** any `readSystemAccess(context)` call — on `MainShell` composition and on every
`ON_RESUME` through `rememberSystemAccess()`; also in `NfcScanActivity.ConfigureTagScreen`
(line 175) via its own `ON_RESUME` observer.

1. `readSystemAccess(context)` (line 29) calls `NfcAdapter.getDefaultAdapter(context)`.
   - `nfcAvailable = adapter != null`
   - `nfcEnabled = adapter?.isEnabled == true`
   ([SystemAccess.kt](app/src/main/java/com/tapfocus/app/util/SystemAccess.kt#L29)).
2. NfcScanActivity `onResume()` (line 105) uses the same `getDefaultAdapter`; it enables reader
   mode only when `configuring && !handled && adapter?.isEnabled == true`.
3. UI effects of the flags:
   - Setup item 02: READY only when `nfcAvailable && nfcEnabled`; when unavailable, description
     says real tag taps will not work and points to Developer/Test Mode; action disabled.
   - Setup item 03 / Focus `TagCard`: register/replace buttons require `access.nfcAvailable`.
   - Configure screen: `!nfcAvailable` → "This phone does not report an NFC reader.";
     `!nfcEnabled` → "NFC is off. Turn it on, then come back to scan." plus "Open NFC settings".
   - Focus `issues`: no hardware → "This phone has no NFC reader. Use Developer/Test Mode in
     Setup." (or "No NFC hardware. Simulated NFC is in Setup." when Developer Mode is on);
     hardware present but disabled → "NFC is off. Tag taps will not work."
4. `uses-feature android.hardware.nfc required="false"` lets the app install without NFC.

---

## 5. Physical NFC tag registration

**Trigger:** user presses "Register tag", "Replace tag", or "Replace with a real tag" in Setup
item 03 or Focus `TagCard`. Both call
`context.startActivity(NfcScanActivity.configureIntent(context))`.

1. `NfcScanActivity.configureIntent` (line 293) builds an explicit intent with extra
   `mode = "configure"`.
2. `onCreate()` (line 79): `configuring = true`; enables edge-to-edge and renders
   `ConfigureTagScreen(onCancel = { finish() })` (line 175). No tag toggle happens in this mode.
3. `onResume()` (line 105): if not yet `handled`, gets the adapter; if NFC is enabled, calls
   `adapter.enableReaderMode(this, this, flags, null)` with `NFC_A | NFC_B | NFC_F | NFC_V |
   SKIP_NDEF_CHECK` (flag constant `FLAG_READER_*`). Failure is ignored (`runCatching`).
4. User holds the phone near a tag → system calls `onTagDiscovered(tag)` (line 128) →
   `uidFromBytes(tag.id)` → posts to UI thread → `configure(uid)` (line 141).
5. `configure(uid)`: if `handled` already true, return; else `handled = true`, disables reader
   mode, launches `store.setTag(uid)` (line 79).
6. `FocusStore.setTag` (line 79) under the mutex:
   - `isActive(prefs, now)` (line 157): if a session is active (flag true and not expired), it
     writes nothing and returns `false`.
   - Otherwise: if `session_active` was true but expired, `clearSession(prefs)`; stores
     `tag_uid = normalizeUid(rawUid)` (trim + uppercase, `Locale.US`); resets
     `last_scan_at = 0`; returns `true`.
7. Toast: `"Tag saved."` on success, or `"End the current session before changing your tag."` on
   refusal. `finish()` ends the activity ([NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L141)).
8. Focus `TagCard`/Setup item 03 update from the `FocusStore.data` flow. A simulated tag is
   replaced by the real UID in `tag_uid`.

**Edge cases (implemented):** scanning a second tag on `onNewIntent` (line 98) is guarded by
`handled`; pressing Cancel finishes without saving; NFC off or absent prevents reader mode and
the screen shows guidance. **Unverified:** real reader-mode behaviour, NDEF skip flags, and
OEM-specific prompts.

---

## 6. UID extraction and persistence

**UID extraction** ([NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L296)):

- `uidFromIntent(intent)` (line 296) first reads `NfcAdapter.EXTRA_ID` (ByteArray). If absent, it
  falls back to `tagFromIntent(intent)?.id` using the deprecated
  `getParcelableExtra(NfcAdapter.EXTRA_TAG)` (line 303).
- `uidFromBytes(bytes)` (line 306) formats each byte as two uppercase hex digits (`%02X`,
  `Locale.US`) joined by `:`, e.g. `04:A2:1B:3C`.
- This path is used for the system-launched tag mode (`onCreate` line 79, `onNewIntent` line 98);
  reader mode delivers `Tag.id` through `onTagDiscovered` (line 128) and uses the same
  `uidFromBytes`.

**Persistence** ([FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L79)):

- `tag_uid` stores `normalizeUid(rawUid)` = `trim().uppercase(Locale.US)`
  ([SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L31)).
- `last_scan_at` is reset to `0` so the next tap is not debounced by a previous scan.
- The placeholder ID `SIMULATED-TEST-TAG` ([SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L9))
  is written through the same `setTag()` call from Developer/Test Mode. It never comes from NFC
  bytes.
- Nothing is written to the tag itself; only the UID string is stored in DataStore
  (`tapfocus.preferences_pb`).
- Display formatting: `formatUid` (line 74) replaces `:` with spaces; `FocusScreen` shows
  "Simulated test tag (not physical)" when the stored value equals `SIMULATED_TAG_UID`.

**Comparison:** `toggleSession` compares `normalizeUid(scannedTag)` with
`normalizeUid(configuredTag)` ([SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L33)).

---

## 7. Physical NFC session start

**Trigger:** phone unlocked, screen on, NFC on, app not in foreground (or foreground is fine);
user taps the registered tag. System resolves the manifest `TECH_DISCOVERED` filter
([nfc_tech_filter.xml](app/src/main/res/xml/nfc_tech_filter.xml)) to `NfcScanActivity` (separate
task affinity, transparent theme, no recents entry).

1. System starts `NfcScanActivity` with `ACTION_TECH_DISCOVERED` and tag extras (or delivers
   `onNewIntent` if an instance is on top).
2. `onCreate()` (line 79): `configuring` is false (no `mode` extra) → tag mode →
   `uidFromIntent(intent)` → `toggle(uid)`. If no UID can be parsed, `finish()` and nothing
   happens.
3. `toggle(uid)` (line 157) launches `store.toggleByTag(uid, SessionOrigin.PHYSICAL)` (line 93).
4. `FocusStore.toggleByTag` under the mutex builds the current session from preferences
   (`session_active`, `session_started_at`, `session_ends_at`, and `blockedPackages =
   blocked_packages`), and calls `toggleSession(...)` (line 33) with the configured
   `tag_uid`, `last_scan_at`, and `duration_minutes` (default 45).
5. `toggleSession` (idle or expired state, matching tag, outside debounce):
   - `endsAt = now + durationMinutes * 60_000L` if duration > 0, else `0` (until-tag).
   - Returns `ToggleResult(Started, Session(active=true, tagUid=normalized tag,
     blockedPackages=current.blockedPackages, startedAt=now, endsAt=endsAt), lastScanAt=now)`.
6. `toggleByTag` persists on `Started`: `session_active=true`, `session_started_at`,
   `session_ends_at`, `session_blocked_packages` (snapshot of `blocked_packages`),
   `session_origin="PHYSICAL"`, `last_scan_at=now`.
7. Toast: `"Physical NFC tag: focus session started."`; `finish()` returns to the previous app
   ([NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L157)).
8. Side effects of the new emission:
   - `FocusAccessibilityService`'s `store.data` collector updates its `data` and calls
     `onDataChanged` → `scheduleExpiry(session)` (delayed `expireIfNeeded()` at `endsAt` for timed
     sessions; none for open-ended).
   - `FocusApp`/`FocusScreen` recompose; the countdown `LaunchedEffect` ticks every 500 ms while
     timed ([FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L99)).

**Overlay at start:** `onDataChanged` calls `reconcileForeground`. If the tracked foreground
package is blocked (for example the app under the transparent NFC activity), the pause screen is
shown immediately. If TapFocus's main UI is visible or the foreground package is unknown, it
waits for the next window event (flow 10).
**Failure branches:** `NoTag` / `WrongTag` (toasts below), `Ignored` (debounce, no toast),
active-session state → `Ended` (flow 8). **Unverified:** real NFC dispatch timing and
`TECH_DISCOVERED` delivery when the pause overlay is already showing.

---

## 8. Physical NFC session termination

**Trigger:** a second tap of the same registered tag while a session is active (timed or
open-ended), at least 2 seconds after the last successful scan that changed state.

1. Same entry path as flow 7: `NfcScanActivity` tag mode → `toggle(uid)` (line 157) →
   `store.toggleByTag(uid, SessionOrigin.PHYSICAL)` (line 93).
2. `toggleSession` sees `current.isActiveAt(now) == true` (and debounce has passed, tags match)
   → returns `ToggleResult(Ended, Session(), now)` ([SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L33)).
3. `toggleByTag` handles `Ended`: `clearSession(prefs)` (line 163) sets `session_active=false`,
   `session_started_at=0`, `session_ends_at=0`, removes `session_blocked_packages` and
   `session_origin`; then writes `last_scan_at = now`. `tag_uid`, `blocked_packages`,
   `duration_minutes`, `developer_mode`, `onboarded` are untouched.
4. Toast `"Physical NFC tag: focus session ended."`; `finish()`.
5. Service collector receives the emission → `onDataChanged` sees `!session.isActiveAt(now)` →
   `hideOverlay()`, cancels `expiryJob`. Focus UI recomposes to idle; if the blocked app is still
   in the foreground no overlay remains.

**Other termination paths (implemented):**

- **Manual end:** Focus `SessionCard` "End session" → confirm dialog → `store.endSession()`
  (line 140) → `clearSession` only (does **not** reset `last_scan_at`).
- **Timer expiry:** `FocusAccessibilityService.scheduleExpiry` (line 61) delayed call;
  `FocusScreen` countdown loop calls `store.expireIfNeeded()` when `now >= endsAt`;
  `TapFocusApp.onCreate`; `BootReceiver`. All call `expireIfNeeded()` (line 146), which clears
  only when `session_active == true && ends_at > 0 && now >= ends_at`.
- **Tag change:** refused while active (`setTag` returns false).

**Unverified:** whether Android delivers the NFC intent while the full-screen overlay is up (see
[KNOWN_ISSUES.md](KNOWN_ISSUES.md)).

---

## 9. Accessibility event processing

**Source:** [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L74)
(`onAccessibilityEvent`, line 74).

Event delivered by the system (only `TYPE_WINDOW_STATE_CHANGED` is requested in the config;
`notificationTimeout = 100`):

1. `if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return`.
2. `val pkg = event.packageName?.toString() ?: return`.
3. `if (pkg == packageName) return` — ignores TapFocus's own windows.
4. Record `foregroundPackage = pkg`, then read `now = System.currentTimeMillis()` and
   `session = data.session` (the last value collected from `FocusStore.data`; there can be a
   brief lag after a session mutation).
5. Call pure `overlayDirectiveFor(pkg, session, homeApps, launchableApps, now, ownPackage,
   ownUiVisible = false)`:
   - `!session.isActiveAt(now)` → `Hide`: hide an existing overlay; if `session.active` is still
     true (expired but not yet cleared), launch `store.expireIfNeeded()`.
   - `pkg in homeApps` → `Hide`.
   - `pkg in session.blockedPackages` → `Show`: skip when `overlayPackage == pkg &&
     overlayHost?.isShowing == true`, otherwise `showOverlay(pkg, session)`.
   - `pkg in launchableApps` (another launchable app) → `Hide`.
   - Any other package (keyboards/IME, system dialogs, System UI, own package) → `Keep`; an
     existing overlay stays.
6. The same directive is re-evaluated by `onDataChanged` on every `FocusStore.data` emission
   using the remembered `foregroundPackage`; when `MainActivity` is visible (`mainUiVisible`)
   it returns `Keep` so TapFocus's own UI is never covered.

**Data consumed:** `session.blockedPackages` (the snapshot from `session_blocked_packages`),
`session.endsAt`, `homeApps`/`launchableApps` (refreshed on package broadcasts), the latest
`FocusData`, and the tracked `foregroundPackage`. **Data written:** only via `expireIfNeeded()`.
**Permissions:** user-enabled Accessibility; no window-content retrieval.

---

## 10. Blocked application detection

**Trigger:** during an active session, the user opens an app whose package is in the session's
blocked snapshot.

1. Android sends `TYPE_WINDOW_STATE_CHANGED` for the blocked package to
   `FocusAccessibilityService.onAccessibilityEvent` (flow 9, steps 1–7).
2. The session snapshot `session.blockedPackages` is checked, not the live `blocked_packages`, so
   apps selected or deselected in the Apps tab after the session started do not affect the
   running session ([FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L93),
   `AppsScreen` banner).
3. `showOverlay(pkg, session)` (line 99):
   - `hideOverlay()` first (clears any previous overlay).
   - `appIdentity(this, pkg)` resolves label and 128×128 icon, falling back to
     `(pkg, null)` ([AppCatalog.kt](app/src/main/java/com/tapfocus/app/util/AppCatalog.kt#L39)).
   - `endLabel` = `"Ends at " + DateFormat.getTimeFormat(this).format(Date(session.endsAt))` if
     `endsAt > 0`, else `"Ends when you tap your tag"`.
   - Creates `BlockOverlayHost(this) { hideOverlay(); performGlobalAction(GLOBAL_ACTION_HOME) }`
     and calls `host.show(label, icon, endLabel)`.
4. If `show()` returns true, `overlayHost`/`overlayPackage` are stored. If false, logs
   `"Block overlay failed to show for <pkg>"` at tag `TapFocus`; nothing else happens (no retry,
   no toast).
5. Apps without a launcher activity are never in the picker, so they cannot be blocked. TapFocus,
   Settings (`com.android.settings`), and home launchers are excluded from the picker
   ([AppCatalog.kt](app/src/main/java/com/tapfocus/app/util/AppCatalog.kt#L19)).

**Detection timing:** window-state-change based, so the blocked app can render briefly before
the overlay is added (README calls this the "short visual flash"; unverified here).
`homeApps`/`launchableApps` are captured once in `onCreate`; package changes need a service
restart to be reflected.

---

## 11. Pause-screen display and dismissal

**Display path** (from flow 10 → `FocusAccessibilityService.showOverlay` line 99 →
`BlockOverlayHost.show` [BlockOverlay.kt](app/src/main/java/com/tapfocus/app/service/BlockOverlay.kt#L25)):

1. `show()` creates an `OverlayOwner` (LifecycleOwner + SavedStateRegistryOwner; `create()` restores
   saved state and moves lifecycle to `CREATED`).
2. Builds a `ComposeView` that consumes `KEYCODE_BACK` through `setOnKeyListener`, attaches the
   owners via `setViewTreeLifecycleOwner` / `setViewTreeSavedStateRegistryOwner`, sets
   `DisposeOnDetachedFromWindowOrReleasedFromPool`, and composes
   `TapFocusTheme { BlockScreen(appLabel, appIcon, endLabel, onLeave) }`.
3. Wraps the ComposeView in a focusable `FrameLayout` subclass whose `dispatchKeyEvent` returns
   `true` for `KEYCODE_BACK`.
4. Adds the container to `WindowManager` with `TYPE_ACCESSIBILITY_OVERLAY`, full-screen,
   `LAYOUT_IN_SCREEN | LAYOUT_NO_LIMITS | HARDWARE_ACCELERATED | KEEP_SCREEN_ON`,
   `TRANSLUCENT`, cutout `SHORT_EDGES` on API 28+.
5. On success: `isShowing = true`, lifecycle → `RESUMED`, `container.requestFocus()`. On any
   exception: owner destroyed, child views removed, returns `false`.

`BlockScreen`
([BlockScreen.kt](app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt#L49)) renders the dark
grid, the paused app icon/name (`appLabel`), the "GO TO HOME" button (calls `onLeave`), and the
session card with `endLabel`.

**Dismissal conditions:**

| Action | Path | Result |
|---|---|---|
| Tap **GO TO HOME** | `BlockScreen.onLeave` → service lambda: `hideOverlay()` + `performGlobalAction(GLOBAL_ACTION_HOME)` | Overlay removed, launcher shown |
| Press Home | Home package's window-state event → `pkg in homeApps` → `hideOverlay()` | Overlay removed |
| Switch to another launchable, unblocked app | Window-state event → `pkg in launchableApps` and not blocked → `hideOverlay()` | Overlay removed |
| Session ends (tag, manual, expiry) | `store.data` emission → `onDataChanged` sees inactive → `hideOverlay()` | Overlay removed (and expiry job cancelled) |
| Service unbound / destroyed | `onUnbind` (line 127) / `onDestroy` (line 132) → `hideOverlay()` | Overlay removed |
| Press Back | `FrameLayout.dispatchKeyEvent` / `ComposeView` key listener consume Back | Stays on pause screen |
| Keyboard / system dialog / System UI window event | Not in `homeApps` or `launchableApps`, not blocked → no branch runs | Overlay stays |
| Recents | Not intercepted by TapFocus; system UI handles it. If the next foreground activity is launchable/unblocked, its window event hides the overlay. | System-dependent (unverified) |

`hide()` removes the view immediately (`removeViewImmediate`), removes children, destroys the
owner, and clears `root`/`owner`/`isShowing`.

---

## 12. Developer / Test Mode

**Trigger:** user turns on the "Developer/Test Mode" switch in Setup section 06
([SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L444),
`DeveloperTestModeCard`, line 444; `SquareSwitch`, line 569).

1. `onCheckedChange` → `scope.launch { store.setDeveloperMode(enabled) }` → writes
   `developer_mode` ([FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L68)).
2. With `developerMode == true`, the card shows:
   - Active/Inactive badge and source sentence (PHYSICAL / SIMULATED / generic).
   - **No tag registered:** "Register test tag (no scan)" → `store.setTag(SIMULATED_TAG_UID)`
     (line 79). Stores `tag_uid = "SIMULATED-TEST-TAG"`, resets `last_scan_at=0`. Refused with a
     toast if a session is active. Toast on success reports no NFC scan happened.
   - **Simulated tag registered:** text says no physical tag is linked; the ID works only with
     simulated taps.
   - **Real tag registered:** text says simulated taps will reuse the registered UID; no
     physical scan happens.
   - **Simulate NFC tap (start/end session)** button: disabled while `tagUid == null`; otherwise
     `store.toggleByTag(tagUid, SessionOrigin.SIMULATED)` (line 93) — same `toggleSession`
     rules, same 2 s debounce, same DataStore writes; `session_origin` becomes `"SIMULATED"`.
     Toast per `TagAction` (see [ARCHITECTURE.md §3.5](ARCHITECTURE.md#35-developer--test-mode)).
3. The NFC adapter is never touched. Blocking, expiry timers and the pause overlay work exactly
   as for a physical session. The origin is shown in Focus `SessionCard` and Setup.
4. Turning Developer/Test Mode off writes `developer_mode=false`, hides the card, removes a
   simulated `tag_uid` (`SIMULATED-TEST-TAG`) and ends an active simulated session. A real tag
   and a physical session are untouched. Startup/boot reconcile the same state.
5. Focus `issues` copy changes when `developerMode` is on (no hardware / no tag messages point to
   Setup).

**Unverified:** none specific to the toggle; runtime UI was not exercised in this pass.

---

## 13. Application restart and data persistence

**Triggers:** process death and relaunch; app swiped from Recents; orientation/config change;
force stop then reopen; system killing the process while the Accessibility service runs.

1. Durable state is only in DataStore `tapfocus` (keys in
   [ARCHITECTURE.md §3.1](ARCHITECTURE.md#31-datastore-schema-tapfocus)):
   `blocked_packages`, `session_blocked_packages`, `tag_uid`, `duration_minutes`,
   `session_active`, `session_started_at`, `session_ends_at`, `last_scan_at`, `onboarded`,
   `developer_mode`, `session_origin`.
2. On process start `TapFocusApp.onCreate` (line 14) runs `expireIfNeeded()` (line 146): clears a
   timed session whose `ends_at <= now`; leaves unexpired timed and open-ended sessions active.
3. `MainActivity` → `FocusApp` collects `store.data`; `onboarded` decides Welcome vs `MainShell`;
   `MainShell` starts on `"focus"` (navigation back stack is not persisted across process death;
   `rememberNavController` state is saved only per composition/saved-state).
4. Lost on process death (in-memory only): Apps search query and loaded app list, Focus confirm
   dialog state, Setup dialog state, `NfcScanActivity.handled`, overlay host, service `data`
   copy and expiry job, `homeApps`/`launchableApps` snapshots, `now` tick state.
5. If the Accessibility service is still enabled, the system rebinds it on process creation (or
   restarts the process for the service); `onCreate` re-snapshots packages and recollects
   `store.data`. If the service was force-stopped by the user, Android does not restart it until
   the user re-enables/opens the app or the system decides to rebind (unverified OEM behaviour).
6. Reopening the app after a force stop shows the persisted active session. Blocking itself
   depends on the Accessibility service being alive.

---

## 14. Device reboot behaviour

1. `BOOT_COMPLETED` is delivered to `BootReceiver` (manifest action, exported=true)
   ([BootReceiver.kt](app/src/main/java/com/tapfocus/app/receiver/BootReceiver.kt#L13)).
2. `onReceive` ignores any other action; for boot (and `MY_PACKAGE_REPLACED`) it calls
   `goAsync()`, launches on `Dispatchers.IO`, calls `app.store.expireIfNeeded()` (line 146), and
   calls `pending.finish()` in `finally`.
3. Effect on the stored session:
   - Timed and `ends_at <= now` → `clearSession` (session keys cleared, `session_origin` removed).
   - Timed and `ends_at > now` → unchanged, still marked active.
   - Open-ended (`ends_at == 0`) → never expires; unchanged.
   - `tag_uid`, `blocked_packages`, `duration_minutes`, `onboarded`, `developer_mode` unchanged.
4. `BootReceiver` does **not** start `MainActivity` or the Accessibility service. If the user had
   enabled Accessibility, Android binds `FocusAccessibilityService` after boot; its `onCreate`
   (line 34) recollects data and `onDataChanged` schedules expiry for an active timed session or
   clears an expired one.
5. After unlocking, opening TapFocus shows the persisted state. A real NFC tag tap works only
   when the phone is unlocked and NFC is on.

**Unverified:** actual boot/rebinding order and whether the overlay blocks a blocked app before
the user opens TapFocus (depends on the system binding the Accessibility service).

---

## 15. Permission revocation and recovery

**Revocation triggers:** user disables the Accessibility service in Settings, or Android
unbinds it (force stop, data clear, service killed).

1. System calls `FocusAccessibilityService.onUnbind` (line 127) and/or `onDestroy` (line 132):
   - `hideOverlay()` removes any pause overlay.
   - `onDestroy` cancels `expiryJob` and the coroutine scope.
2. Blocking stops immediately; blocked apps open normally. No crash path is present in the
   service teardown.
3. When TapFocus is brought back to the foreground, `MainActivity` resumes →
   `rememberSystemAccess()` re-reads on `ON_RESUME` → `isAccessibilityEnabled` returns false
   (either global switch off or component missing).
4. UI consequences:
   - `FocusScreen.issues` includes "Accessibility is off. Apps will not pause."; the
     `SetupWarningCard` shows it with "OPEN SETUP".
   - Setup core count drops; item 01 shows NEEDS ACTION and the disclosure dialog before opening
     settings.
   - An active session in DataStore is unchanged; it continues to count down or stay open-ended.
5. **Recovery:** user re-enables the service (on Android 13+ sideloads, possibly after
   "Allow restricted settings"). Android binds the service → `onCreate` re-snapshots packages,
   collects the current `FocusData`, schedules expiry if active. Blocking resumes for the
   existing active session; no new session is needed. Returning to the app refreshes
   `SystemAccess` on `ON_RESUME` and clears the warnings.
6. **Other permission-style losses:** NFC turned off → `nfcEnabled=false`, tag taps stop, setup
   warning; battery exemption removed → step 05 optional not ready; no crash. Force stop → same
   as revocation until the service runs again.

**Unverified:** real device/system behaviour for revoke/re-enable, restricted settings on
Android 13+, and OEM background limits.
