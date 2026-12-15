# Implementation Specification — NFC Focus App Locker (inspired by ScreenZen)

Date: 2026-12-15. Status: **PLAN ONLY**. This document defines the architecture, behaviour mapping, platform limits, MVP scope, and roadmap for our app. No application code is written in this phase.

Inputs: [screenzen_product_analysis.md](screenzen_product_analysis.md), [screenzen_ui_inventory.md](screenzen_ui_inventory.md), [screenzen_technical_architecture.md](screenzen_technical_architecture.md), [screenzen_blocking_engine.md](screenzen_blocking_engine.md), [screenzen_session_management.md](screenzen_session_management.md), [screenzen_unknowns.md](screenzen_unknowns.md).

Product one-liner: **Tap an NFC tag on a physical object to start a focus session. During the session, selected distracting apps show a ScreenZen-style pause screen. Tap the tag again to end the session.**

Target stack (per request): Kotlin, native Android, Jetpack Compose, Android NFC APIs, local persistence, Accessibility APIs (optional).

---

## 1. Recommended architecture

### 1.1 Module layout (single Gradle project, multi-module optional)

```
:app                     – Application, DI (Hilt), navigation, MainActivity, theme
:core:model              – data classes: Tag, AppRule, FocusSession, BlockEvent
:core:data               – Room database, DAOs, DataStore prefs, repositories
:core:nfc                – NFC tag read/write, payload format, NfcSessionDispatcher
:core:blocking           – ForegroundDetector (UsageStats), RuleEngine, OverlayController, BlockingService
:core:accessibility      – optional FocusAccessibilityService (fast detection + optional HOME action)
:feature:onboarding      – permission onboarding (usage access, overlay, battery, notifications, NFC)
:feature:apps            – app picker (installed launchable apps)
:feature:session         – start/end session UI, timer, active session banner
:feature:tags            – tag provisioning (write tag), tag list
:feature:settings        – pause time, unlock time, strict mode, about/diagnostics
```

For a fast MVP, modules can be packages inside `:app`; keep package boundaries the same so they can be split later.

### 1.2 Component diagram

```
┌──────────────── UI (Compose) ────────────────┐
│ MainActivity/nav: Home(session) · Apps · Tags · Settings │
│ Overlay UI: ComposeView inside WindowManager (or Activity) │
│ PauseAlternative screens (optional)             │
└───────────────┬───────────────────────────────┘
                │ StateFlow / ViewModel (Hilt)
┌───────────────▼──────────── Domain / repos ─────────────────┐
│ SessionRepository   TagRepository   RuleRepository   PrefsRepo │
│ RuleEngine: isBlocked(pkg, now, session, rule) -> Decision    │
└──────┬───────────────────────┬───────────────────────┬───────┘
       │                       │                       │
┌──────▼─────┐        ┌────────▼────────┐     ┌────────▼────────┐
│ Room DB    │        │ DataStore       │     │ BlockingService │  FGS specialUse
│ sessions,  │        │ pauseSec,       │     │ ForegroundDetector (UsageStats poll)
│ tags, apps,│        │ unlockSec, prefs│     │ OverlayController (WindowManager)
│ rules      │        └─────────────────┘     │ Notification (session + end action)
└────────────┘                                └────────┬────────┘
                                                       │
                            ┌──────────────────────────┼──────────────────────────┐
                            │                          │                          │
                   NfcSessionDispatcher        FocusAccessibilityService    BootReceiver /
                   (Activity + reader mode /   (optional fast path)         AlarmManager /
                    NDEF intent)                                            WorkManager
```

### 1.3 Key design rules

1. **One decision point.** `RuleEngine.decide(pkg, now, session, rules)` is pure and unit-testable. Both detectors call it.
2. **One overlay controller.** Singleton with a mutex/state (`HIDDEN`, `SHOWING`, `UNLOCKED`) and a watchdog timeout so a stuck overlay cannot block the phone forever.
3. **Blocking is gated by an active session.** If `SessionRepository.activeSession == null`, the detector ignores everything. This is the main difference from ScreenZen.
4. **No blocking without overlay permission.** If `Settings.canDrawOverlays()` is false, show a persistent warning in the app and post a "permission needed" notification; do not crash or silently fail.
5. **Fail open, visibly.** On any internal error, remove the overlay and log it; never trap the user (ScreenZen logs "Block screen failed to show" and resets state).
6. **Local-only data.** No backend, no accounts in MVP. All data in Room/DataStore. No analytics in MVP.

### 1.4 Dependencies (recommended)

| Need | Choice | Notes |
|---|---|---|
| UI | Jetpack Compose (BOM), Material 3, Navigation Compose | Required stack |
| DI | Hilt (or Koin) | Hilt is standard; ScreenZen uses Koin, no need to copy |
| Async | Kotlin Coroutines + Flow | |
| DB | Room (KSP) | Export schema, `fallbackToDestructiveMigration` only in debug |
| Prefs | DataStore Preferences | settings only |
| Background | Foreground Service, WorkManager, AlarmManager | `specialUse` FGS on API 34+ |
| NFC | `android.nfc` (`NfcAdapter`, `Ndef`, `NdefFormatable`, `NfcA` for UID) | No third-party library needed |
| Permissions | Activity Result APIs | |
| Testing (optional, when asked) | JUnit for `RuleEngine`, instrumented test for NFC | Not in MVP per plan-only rules |
| Min/target SDK | minSdk 26 (matches ScreenZen), compile/target 35 or 36 | targetSdk 37 exists in ScreenZen but is very new; pick latest stable and test. Do not use targetSdk 37 unless the Play requirement demands it. |

No Firebase, no Billing, no BLE/ARCore, no analytics in MVP.

---

## 2. Permissions and onboarding

| Permission / special access | Why | When asked | If missing |
|---|---|---|---|
| `PACKAGE_USAGE_STATS` (Usage access) | Detect which app is in the foreground | Onboarding step 1, with AppOps check | No blocking; show setup banner |
| `SYSTEM_ALERT_WINDOW` (Display over other apps) | Show the pause overlay | Onboarding step 2 | No blocking; show setup banner |
| `POST_NOTIFICATIONS` (API 33+) | Persistent session notification + end action | Onboarding step 3 | FGS notification hidden; app still works; warn |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevent OEM/system from killing the service | Onboarding step 4 (optional) | May stop unexpectedly; show info |
| NFC enabled | Start/end sessions | On scan / home screen | Prompt `Settings.ACTION_NFC_SETTINGS` |
| `RECEIVE_BOOT_COMPLETED` (normal) | Restart FGS after reboot | Manifest only | Session not restored until app opens |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` (normal) | Blocking service | Manifest only | – |
| `SCHEDULE_EXACT_ALARM` (optional) | Timer end accuracy | Only if exact end is needed | Use WorkManager/inexact alarm; end when a foreground event happens |
| Accessibility (`BIND_ACCESSIBILITY_SERVICE`) | **Not required for MVP** | Optional "faster detection" step | Blocking still works from UsageStats |
| `QUERY_ALL_PACKAGES` | **Avoid.** Use `Intent(ACTION_MAIN, CATEGORY_LAUNCHER)` query; Play allows this for launchers/app lockers with declaration | Manifest `<queries>` element for launcher intent | App picker works only if query allowed by `<queries>`; check Play policy |
| Device admin | Out of MVP | – | – |

**Play policy notes (High confidence, verify before release):**
- Accessibility use requires disclosure and an in-app prominent disclosure + consent; app blocking is a permitted use case, but Play may ask for justification.
- `QUERY_ALL_PACKAGES` is restricted; prefer `<queries>` with launcher intent filter. If app picker lists other apps, a `<queries>` entry for `ACTION_MAIN`/`CATEGORY_LAUNCHER` is sufficient and is allowed for device-management/security apps. Verify.
- `SYSTEM_ALERT_WINDOW` and `PACKAGE_USAGE_STATS` are allowed with declaration.
- Foreground service type `specialUse` requires a Play Console declaration string.
- If the app is distributed outside Play (sideload), policy notes do not block, but Android 13+ restricted settings still apply to Accessibility for non-store installs.

---

## 3. NFC design

### 3.1 Tag payload

Recommended: write one NDEF record with an external type or custom URI scheme:
- MIME/URI: `nfc://focus.tag/<random-32-hex>` or HTTPS `https://<our-domain>/t/<id>`.
- Alternative for read-only tags: use `NfcA` UID (7-byte) hashed with a local salt. Lower security, simpler; do not rely on UID alone for anti-clone claims.
- Store in Room: `Tag(id, secretHash, label, preset: {durationMin?, pauseSec?, unlockSec?, strict?}, createdAt)`.

Provisioning flow:
1. Tags screen → "Write new tag" → choose label/preset → "Tap tag to write".
2. Activity with `NfcAdapter.enableReaderMode` or foreground dispatch; write NDEF with `Ndef.writeNdefMessage`; handle read-only / `NdefFormatable` / `IOException`; show success/failure.
3. Save tag to Room only after write succeeds.

Reading flow (session toggle):
1. `MainActivity` (or a small transparent `NfcDispatchActivity`) enables foreground dispatch in `onResume`, disables in `onPause`. Also declare an `NDEF_DISCOVERED` intent filter for the custom scheme so a tap launches the app when it is not running.
2. On tag discovery: read payload → hash → look up tag in Room → find active session:
   - no active session → start session (insert session with `blockedPackages` snapshot, start `BlockingService`, show notification).
   - active session with same tag → end session (clear, stop service, remove overlay).
   - active session with different tag → snackbar "A session is active. Tap its tag again to end it." (MVP rule).
   - unknown tag → snackbar "Unknown tag".
3. If the screen is locked/off, Android will not launch the activity. Keep the NDEF intent path; after unlock the user can tap again. Document this as a known limit.

### 3.2 Risk: NFC tap while overlay is showing or another app is in foreground

- A full-screen focusable overlay may prevent a background Activity from receiving the NFC intent. Test on a real device.
- Mitigations (in order):
  1. Handle NFC with a **foreground dispatcher in `BlockingService`** if possible: in the service, use `NfcAdapter.enableReaderMode`? (Reader mode is Activity-only.) Alternative: register a `BroadcastReceiver` for `NFC_TECH_DISCOVERED` / `NDEF_DISCOVERED` with `PendingIntent`? Android does not deliver NFC intents to a service directly; the system launches an Activity.
  2. Use a **transparent no-display Activity** with `showWhenLocked=false`, or make the overlay non-fullscreen with a cutout? Not good UX.
  3. Rely on the user pressing Home/Unlock-less path: overlay's "Don't unlock" sends Home; then tap tag (app is in foreground on Home). Or a "Tap tag to end session" hint on the overlay and a notification action.
  4. Test whether NFC discovery still launches `NfcDispatchActivity` on top of the `TYPE_APPLICATION_OVERLAY` when the overlay window is focusable. On many devices, the NFC dispatch goes to the foreground app; if our overlay is not an Activity, the foreground app is still the blocked app, and `NDEF_DISCOVERED` is delivered to **our** app because it owns the URI (the blocked app does not handle it) → likely works. **Verify on device.**
- Keep a manual "End session" action in the notification as a guaranteed fallback.

### 3.3 Tag UX

- Home screen: big status card ("No active session" / "Focus session · 24:10 left"), tag list with presets, last tap result.
- Optional: sound/vibration on tag tap (`Vibrator`), toast/snackbar.
- Duplicate tap debounce (ignore same tag within ~1.5 s) to avoid start+end in one tap (NFC can fire twice).

---

## 4. Blocking engine design

### 4.1 Foreground detection — primary: UsageStats polling

- `BlockingService` (foreground service, `specialUse` on API 34+, `START_STICKY`) runs a coroutine loop while a session is active.
- Every ~500 ms: `usageStatsManager.queryEvents(lastPoll - 2000, now)`; find last `ACTIVITY_RESUMED` event (API 29+) or `MOVE_TO_FOREGROUND` (older); update `foregroundPkg`.
- On change to a new package: call `RuleEngine`; if blocked → `OverlayController.show(pkg)`.
- Ignore own package, system UI, package installer, launcher (configurable ignore list), and `null`.
- Stop polling when no session; keep service alive only during a session (plus a short idle state) to save battery. Start service when a session starts; stop when the session ends (notification removed).
- Permission check: `AppOpsManager.checkOpNoThrow(OPSTR_GET_USAGE_STATS, uid, pkg) == MODE_ALLOWED`; fallback `queryUsageStats` non-empty check. Open Settings with `Settings.ACTION_USAGE_ACCESS_SETTINGS` (try `Uri.parse("package:$pkg")` first, fall back to generic).
- Edge cases: app opens and closes within 500 ms; overlay appears slightly late; user sees app for ~0.2–0.7 s. Acceptable. Add a fast path if Accessibility is enabled.

### 4.2 Foreground detection — optional: AccessibilityService

- `FocusAccessibilityService` with `typeWindowStateChanged`; on event, if package changed → call the same `RuleEngine` + overlay; also updates a heartbeat.
- Use it only if the user grants it. In onboarding, present as "Faster blocking (optional)". Do not require it.
- Do not use it for content blocking (websites/Reels) in MVP.
- Restricted settings (Android 13+ sideload): the user must allow "Restricted settings" in App info before enabling. Show a help dialog.
- If we later add "disable Back / go Home", use `performGlobalAction(GLOBAL_ACTION_HOME)` only in strict mode.

### 4.3 Overlay

- `OverlayController` singleton with `WindowManager` and a ComposeView (or a custom `FrameLayout` hosting a ComposeView via `ComposeView` + `ViewTreeLifecycleOwner`/`SavedStateRegistryOwner` setup; simpler alternative: a full-screen `BlockActivity` — but background activity launch is restricted on Android 10+, so **overlay is the reliable way**).
- `WindowManager.LayoutParams`:
  - `TYPE_APPLICATION_OVERLAY` (2038), `MATCH_PARENT` × `MATCH_PARENT`,
  - flags: `FLAG_DIM_BEHIND` + `FLAG_LAYOUT_IN_SCREEN` + `FLAG_LAYOUT_NO_LIMITS` + `FLAG_HARDWARE_ACCELERATED` (do not use `FLAG_NOT_FOCUSABLE` if Back must be consumed),
  - `dimAmount = 1.0f`, `format = RGBA_8888`,
  - `FLAG_NOT_TOUCH_MODAL` is not needed for full-screen.
- Content (Compose): app icon/name of the blocked app, message ("Pause. Is this important?"), countdown ("Open in Ns"), primary button "Unlock" (disabled until countdown ends, then "Open for Nm"), secondary "Don't unlock" → Home intent + remove overlay, optional streak/opens counter.
- Back key: `setOnKeyListener` on the root view consuming `KEYCODE_BACK` while showing (during countdown only, or always in strict mode).
- Cleanup: remove overlay in `onDestroy` of service, on session end, on permission revocation, and on a maximum-show timeout (e.g. 5 minutes) to avoid a stuck screen.
- Unlock: record unlock window in session runtime state (in-memory + DataStore if needed): `unlockedPkg`, `unlockedUntil = now + unlockSec`; the overlay is removed; re-block when `now > unlockedUntil` on next foreground check. No need to persist unlock timestamps in MVP (session ends → state cleared).
- Strict mode (advanced): no Unlock button, only "Close" → Home, until session ends.
- Pause alternatives (advanced): reuse the same activities as ScreenZen — reason input, math problem, breathing timer, replacement app — implemented in Compose. Not in MVP.

### 4.4 RuleEngine (MVP)

```text
decide(pkg, now, session, unlockedUntil, strict):
  if session == null or session.state != ACTIVE: ALLOW
  if now >= session.endsAt (if set): ALLOW (session ends)
  if pkg not in session.blockedPackages: ALLOW
  if pkg == ownPackage: ALLOW
  if unlockedUntil[pkg] != null and now < unlockedUntil[pkg]: ALLOW
  if strict: BLOCK(strict)
  BLOCK(pause)
```

Phase 2 extends with rules per app: schedule windows, cooldowns, grace periods, daily limits.

### 4.5 Service lifecycle and reliability

- Start: session start (NFC) → `ContextCompat.startForegroundService` → `startForeground(NOTIF_ID, notification, FOREGROUND_SERVICE_TYPE_SPECIAL_USE)` on API 34+; create notification channel "Focus session".
- Stop: session end → `stopForeground(STOP_FOREGROUND_REMOVE)`, `stopSelf()`.
- `START_STICKY`: if killed with an active session, system restarts service; `onStartCommand` checks session in DB. If no active session → stopSelf.
- BootReceiver (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`): if active session exists and timer not expired → start FGS; if expired → mark ended.
- Timer end: `AlarmManager.setExactAndAllowWhileIdle` if `canScheduleExactAlarms()` else `setAndAllowWhileIdle` / WorkManager one-time; also check `endsAt` in every poll as the reliable fallback.
- Watchdog (optional, advanced): periodic WorkManager or AlarmManager every 15 min checks whether FGS is running during active session; if not, restart and post a notification.
- Battery optimization: show a one-time prompt; never block the app if declined.
- Doze: FGS is generally kept; OEMs may still kill; document.

---

## 5. Data layer

Room entities:

| Entity | Fields |
|---|---|
| `TagEntity` | `id` (hash of tag payload), `label`, `payload` (optional), `durationMin` (nullable), `pauseSec` (nullable), `unlockSec` (nullable), `strict` (bool), `createdAt` |
| `AppRuleEntity` / `BlockedAppEntity` | `packageName`, `label`, `enabled`, `addedAt` — global blocked list for MVP |
| `FocusSessionEntity` | `id`, `tagId`, `label`, `startedAt`, `endsAt`, `state`, `endReason`, `blockedPackagesJson` (or relation table `SessionBlockedApp`) |
| `BlockEventEntity` (optional, for stats) | `id`, `sessionId`, `packageName`, `shownAt`, `outcome` (UNLOCKED / DISMISSED / HOME) |

DataStore: `pauseSeconds` (default 10), `unlockSeconds` (default 60), `strictDefault`, `onboardingDone`, `batteryPromptShown`, `ignoreSystemApps`.

DAOs: `SessionDao.activeSession(): Flow<FocusSession?>`, `start`, `end`; `TagDao`; `BlockedAppDao`.

Repositories: `SessionRepository` (single source of truth; owns service start/stop side effects via a `SessionCoordinator`), `TagRepository`, `BlockedAppRepository`, `SettingsRepository`.

Schema export: `room.schemaLocation`; keep migrations for future phases.

---

## 6. UI design (Compose)

Screens for MVP:
1. **Onboarding** (pager): what the app does → permissions (Usage access, Overlay, Notifications, battery) with status and buttons → "You're ready".
2. **Home**: active session card (tag name, time left, "End session"), start hint ("Tap your tag to start"), tag list (name, preset, "Write tag").
3. **Apps**: searchable list of launchable apps with checkboxes; "Select all", "Done". Empty state. Uses `<queries>` launcher intent.
4. **Tags**: list tags; "Add tag" → name + optional duration + optional overrides → "Tap tag to write" with progress/result; rename/delete.
5. **Settings**: pause seconds, unlock seconds, strict by default, diagnostics (permissions status, last poll, last decision), about.
6. **Block overlay** (see §4.3).
7. Optional **pause alternatives** (phase 2): Reason, Math, Breathing, Replacement app.

Visual style: clean, calm; borrow ScreenZen's pause layout ideas (big message, large countdown, primary button, secondary "Don't unlock") but with our own branding. Dark mode via Material 3 dynamic color.

Accessibility: content descriptions, large touch targets, countdown text should update at most 1/s and announce changes.

---

## 7. ScreenZen behaviour → our implementation

| ScreenZen behaviour | Evidence | Reproduce how | MVP? |
|---|---|---|---|
| Detect foreground app with UsageStats polling | `AppObserverService.e()` | `UsageStatsManager.queryEvents` loop ~500 ms | Yes |
| Detect app events with AccessibilityService | `MyAccessibilityService.onAccessibilityEvent` | Optional `FocusAccessibilityService` | Optional |
| Full-screen pause overlay | `A9.Y.h`, `overlay_layout.xml` | ComposeView in WindowManager, TYPE_APPLICATION_OVERLAY | Yes |
| Pause countdown then Unlock | `A9.T` | Compose timer; "Open in Ns" → "Open for Nm" | Yes |
| "Don't unlock" → Home | `A9.Y.c` | HOME intent + remove overlay | Yes |
| Back key blocked | `OnKeyListener` | Consume `KEYCODE_BACK` | Yes |
| Pause alternatives (math/reason/breathing/replacement app) | `A9.N`, four activities | Compose screens | Phase 2 |
| Unlock window timer + floating bubble/notification | `A9.d0`, `A9.M` | Notification with time left; bubble phase 3 | Phase 2 |
| App groups with limits/schedules/cooldowns | `GroupDBModel`, `A9.Y.s()` | Rule engine extension | Phase 2–3 |
| Strict block / always strict | `isStrictBlock`, `justBlockTheApp` | "Strict session" toggle | Phase 2 |
| Watchdog + boot receiver + FGS | `s9.l0`, `BootDeviceReceivers` | FGS + BootReceiver + WorkManager + optional alarm watchdog | Yes (minimal) |
| Battery optimization onboarding | `PermissionRequestActivity` | Onboarding card | Yes |
| Uninstall protection (device admin) | `DeviceAdminReceiver` | Optional, phase 3 | No |
| Website/Shorts blocking | a11y content checks | Not feasible reliably | No |
| Halo BLE/UWB proximity | `A9.r`, BLE scan | Different product; skip | No |
| Event commitments | `A9.C0031n` | Skip (or later "shared challenge") | No |
| Custom launcher | `LauncherActivity` | Skip | No |
| Usage charts/streaks | `ScreenTimeActivity`, `ProgressFragment` | Skip in MVP; add session history later | No |
| Tipping/billing | Play Billing | Skip | No |
| Cloud sync/accounts | Firebase | Skip | No |
| NFC session toggle | **none** (only Halo deep link) | Our design: NDEF tag + foreground dispatch | Yes (core) |

**Behaviours reproducible with public APIs:** foreground detection (UsageStats), overlay display, countdown, Home navigation, persistent FGS, boot restart, exact/inexact alarms, notifications, local persistence, app list, NFC read/write, optional Accessibility event detection, optional device admin.
**Behaviours needing different implementations:** NFC-triggered session (ScreenZen has no equivalent; use NDEF + reader mode); website/Shorts content blocking (fragile and policy-sensitive; not planned); Halo BLE/UWB proximity (different hardware; not planned); ScreenZen's remote config/analytics/tipping (not needed); custom launcher (large separate feature).

---

## 8. Android platform limits and risks

| Limit | Impact | Mitigation |
|---|---|---|
| No API to intercept app launch | Cannot stop an app before it draws; overlay appears after detection | Fast polling + optional a11y; count the brief flash as acceptable |
| `TYPE_APPLICATION_OVERLAY` requires `SYSTEM_ALERT_WINDOW` | User may deny or revoke | Onboarding + banner + re-check on resume |
| Android 10+ background activity launch restriction | Cannot start a block Activity from background | Use overlay windows from a foreground service |
| Android 12+ exact alarms need `SCHEDULE_EXACT_ALARM` | Timer end may be late | Poll checks `endsAt`; WorkManager fallback; request permission optionally |
| Android 13+ restricted settings for Accessibility (sideload) | User cannot enable a11y until "Allow restricted settings" | Help dialog; a11y is optional |
| Android 14+ FGS types | Must declare `specialUse` and subtype | Manifest + Play declaration; for sideload no review issue |
| Android 15/16 changes | Stricter background/FGS rules; Advanced Protection can block a11y/sideload | Keep blocking via UsageStats + overlay; test on targetSdk |
| Doze / OEM battery managers | FGS may be killed (Xiaomi, Huawei, Samsung, Oppo, Vivo) | Battery exemption prompt; BootReceiver; watchdog; document OEM caveats |
| User force stop | Services/alarms cancelled until app opened again | Cannot prevent; session persists; restart when app opens |
| User clears data / uninstalls | Everything lost | Optional device admin lock in advanced phase; accept for MVP |
| NFC needs screen unlocked (and usually on) | Tag tap may not work from lock screen | UI hint; NFC intent filter handles unlock case |
| NFC overlay interference | Tag tap during full-screen overlay may not reach our Activity | Test; notification "End session" fallback; Home-then-tap path |
| Unknown/cloned tags | Tag IDs are not strong authentication | Treat as UX, not security; hash + random payload |
| `QUERY_ALL_PACKAGES` policy | App picker may be rejected on Play | Use `<queries>` launcher intent; declare use if required |
| Accessibility policy | Play review may reject or require disclosure | Keep Accessibility optional; never require it |
| Screen-off/lock screen overlay | `TYPE_APPLICATION_OVERLAY` does not show over keyguard | Not needed for focus use; do not try to show on lock screen |
| Multi-window / PiP / calls | App still "foreground" while in split screen/PiP | Ignore PiP; handle split-screen by treating visible app as foreground (simple) |
| Locale/time changes | Timer calculations wrong if clock changes | Recompute from `endsAt`; clamp backward jumps |

---

## 9. MVP vs advanced

### MVP (first usable build)
- Onboarding with Usage access, Overlay, Notifications, battery exemption.
- Installed-app picker (launchable apps only; search; select all).
- NFC tag provisioning (write NDEF URI with random ID) + tag list.
- Tap tag → start session (optional duration); tap same tag → end session.
- Foreground service using UsageStats polling (~500 ms).
- Block overlay (Compose): app name, message, countdown (configurable 0–60 s, default 10 s), Unlock (configurable unlock window, default 60 s), "Don't unlock" → Home, Back blocked.
- Strict session toggle: no Unlock, only Home/Close.
- Persistent notification with session name, time left, End action.
- Room persistence; active session survives process death and reboot (BootReceiver).
- Timer end via AlarmManager/WorkManager + poll fallback.
- Settings: pause seconds, unlock seconds, diagnostics (permission status, last foreground app, last decision).
- Manual "End session" always available.

### Advanced (later)
- Pause alternatives: reason input, math problem, breathing timer, replacement app.
- Unlock timer notification and floating bubble with "Relock".
- App groups with per-group rules; schedules (strict/limit/break windows); cooldown; grace period; daily opens and screen-time limits; streaks.
- Optional Accessibility fast path; optional HOME action in strict mode.
- Watchdog alarms + "service stopped working" diagnostics.
- Statistics: blocks, unlocks, session history, screen time per app.
- Multiple tags/presets; widget; Quick Settings tile; Wear OS.
- Device admin uninstall protection; passcode-protected end.
- Optional cloud sync/backup and shared sessions.
- Website/Reels blocking (probably never; policy + fragility).

---

## 10. Complexity estimate

| Area | Size | Notes |
|---|---|---|
| Project setup, Hilt, Compose theme, navigation | S | 0.5–1 day |
| Onboarding + permission handling (usage/overlay/notif/battery) | M | 1–2 days; OEM specific intents |
| App picker (launchable apps via `<queries>`) | M | 1 day |
| Room + DataStore + repositories | M | 1 day |
| NFC write/read + dispatcher + tag list | M–L | 2–3 days; device testing critical |
| Session lifecycle + notification + timer | M | 1–2 days |
| Foreground service + UsageStats detector | M | 1–2 days |
| Overlay controller with ComposeView | L | 2–4 days; WindowManager + lifecycle pitfalls |
| Blocking flow (countdown, unlock window, Home, Back) | M | 1–2 days |
| Boot/restart/persistence/reliability | M | 1–2 days |
| Settings + diagnostics | S | 0.5–1 day |
| **MVP total** | **~3–5 weeks** for one experienced Android developer | Device testing across 2–3 OEMs adds time |
| Advanced pause alternatives | M | 1 week |
| Groups, schedules, cooldown, limits, streaks | XL | 3–5 weeks |
| Accessibility fast path | M | 3–5 days + policy/compliance |
| Watchdog + hardening | M | 3–5 days |
| Floating bubble, stats, widgets | L | 1–2 weeks |
| Device admin / passcode lock | M | 3–5 days |
| Cloud sync / accounts | XL | weeks |

Key risk is not code volume; it is **device/OEM behavior and permission edge cases**. Reserve ≥30% of MVP time for real-device testing (NFC tap timing, overlay on top of blocked apps, reboot restore, OEM battery killers).

---

## 11. Prerequisites and dependencies

- JDK 17+; Android Studio (latest stable) with SDK platform 35/36 and build tools; Kotlin 2.x; Gradle 8.x.
- Physical Android device with NFC for tag testing (emulator NFC support is limited and not sufficient for reader-mode/dispatch tests).
- Test NFC tags: NTAG213/215/216 (NDEF, writable) and at least one read-only tag; a second device to simulate "other app".
- For Play distribution: Play Console account, policy declarations (specialUse FGS, Accessibility if added, usage access, overlay), privacy policy.
- No backend, no accounts, no API keys needed for MVP.
- Optional later: Firebase project, domain for HTTPS tag links.

---

## 12. Phased roadmap

| Phase | Goal | Deliverables | Exit check |
|---|---|---|---|
| 0. Setup | Project skeleton | Gradle modules, Hilt, Compose theme, navigation shell, Room/DataStore, lint/format | App builds and runs; empty screens navigate |
| 1. Onboarding & permissions | Get required access | Pager, permission cards, AppOps/overlay checks, battery prompt, diagnostics screen | All four statuses correct on a real device; button opens right Settings screens |
| 2. Data & app picker | Configure what to block | Room entities, repositories, launchable app list, selection persistence | Select apps, kill app, data persists |
| 3. NFC tags | Provision and detect tags | NDEF writer, tag list, `NfcDispatchActivity`/foreground dispatch, tag lookup | Write tag, read tag, unknown tag message, duplicate debounce |
| 4. Session lifecycle | Start/stop logic | SessionRepository, active session UI, notification with End action, timer/alarm, BootReceiver persistence | Tap tag starts/stops session; reboot keeps/cleans session; timer ends |
| 5. Blocking engine | Core value | FGS `specialUse`, UsageStats poll, RuleEngine, overlay ComposeView, countdown, Unlock window, Don't unlock→Home, Back block | Open blocked app → overlay appears; Unlock works; Home works; unblocked apps and outside-session apps are unaffected |
| 6. Reliability & polish | Trust | Battery prompt, permission-loss banner, stuck-overlay timeout, diagnostics logs, OEM test pass, strict mode | Force-kill/restart, reboot, permission revoke, screen off/on, multi-window, calls |
| 7. Advanced (post-MVP) | Depth | Pause alternatives, schedules/groups/limits, a11y fast path, stats, watchdog, strict enhancements | Separate plan after MVP feedback |

Testing guidance (for when development starts): unit-test `RuleEngine` and session transitions; manual device checks for NFC dispatch, overlay display, OEM battery behavior, and permission revocation. Do not claim runtime success before these checks.
