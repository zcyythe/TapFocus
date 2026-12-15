# ScreenZen — Blocking Engine

Version `com.screenzen` 2.9.7 (198). Analysis date: 2026-12-15.
Static analysis only; no runtime/device test. See [screenzen_unknowns.md](screenzen_unknowns.md).

Labels: **CONFIRMED** (direct evidence), **INFERRED** (strong support), **UNKNOWN**.

---

## 1. Engine overview

ScreenZen blocks in two ways:

1. **App blocking:** when a monitored app comes to the foreground, a full-screen overlay (`A9.Y`, layout `overlay_layout.xml`) is shown above it. The user can wait and then unlock, choose "Don't unlock" (returns Home), or complete a configured pause alternative.
2. **Content blocking (Accessibility only):** website blocking (URL/keyword checks in supported browsers), short-form video blocking in specific apps (Instagram Reels, YouTube Shorts, Snapchat Spotlight/Stories, Facebook Reels/comments), and event/Halo shields (`A9.C0031n`, `A9.r`).

Foreground detection has two inputs:
- `AppObserverService` polling `UsageStatsManager.queryEvents` (CONFIRMED).
- `MyAccessibilityService.onAccessibilityEvent` handling `TYPE_WINDOW_STATE_CHANGED` / `TYPE_WINDOWS_CHANGED` (CONFIRMED).

Both converge on overlay controller `A9.Y` (JADX `A9/Y.java`, REA trace `ev_de2556bb…`).

```
Foreground change ──► detector (UsageStats poll OR a11y event)
                         │
                         ▼
                 rule evaluation: own package? overlay active? group enabled? schedule window? limit reached? strict? cooldown? grace? site? Halo? event?
                         │
              blocked ───┼───► A9.Y.h(context, group, subGroup, items, exerciseSchedule, pkg, flag, url, browserPkg)
                         │            ├─ inflate overlay_layout, addView (type 2038)
                         │            ├─ start countdown A9.T
                         │            └─ on Unlock → A9.X (unlock bookkeeping) → remove overlay
                         └─ allowed ─► nothing
```

---

## 2. Foreground detection path A — UsageStatsManager polling (CONFIRMED, High)

Evidence: `com/screenzen/service/AppObserverService.java` (REA class `ev_bbb2b3d1…`), `ka/J0.java` helpers, log string `POLL foreground=`.

- Service type: foreground service, `foregroundServiceType="specialUse"`, START_STICKY, notification "ScreenZen Service" / "Watching for blocked apps" (id 1014).
- `onCreate` registers a receiver for `ACTION_USER_PRESENT` / screen on/off; `onDestroy` unregisters it.
- `onStartCommand` posts a delayed Runnable (400 ms) and returns `1`.
- Poll function `e(UsageStatsManager)`:
  - `lastTs == 0` → query from `now - 600000` (last 10 minutes), else from `lastTs - 2000`.
  - `queryEvents(start, now)` requires `PACKAGE_USAGE_STATS`.
  - Resulting events are reduced by helper `e6.X` to the current foreground package. Log line `POLL foreground=<pkg>`.
  - Own package (`J0.P`) is skipped.
  - On a monitored foreground package, the service triggers the block check (calls into the same overlay/decision path; exact call site in `AppObserverService` is partially readable — INFERRED, Medium).
- Exact repeat interval of the polling loop: **UNKNOWN** (the Runnable delay is 400 ms; no explicit period recovered).
- Foreground service survives app switches; on process death Android restarts it (START_STICKY), and the watchdog/boot receivers restart it if needed.

**Risk/limits (INFERRED, High):** `queryEvents` has coarse timestamps (seconds granularity) and can lag; a fast app open/close may be missed. On Android 10+ background activity start restrictions do not affect adding an overlay from a foreground service.

---

## 3. Foreground detection path B — Accessibility events (CONFIRMED for structure)

Evidence: REA `ev_85c1c36e…` (`MyAccessibilityService.onAccessibilityEvent`), `analysis/decompiled/MyAccessibilityService.onAccessibilityEvent.java`, `analysis/jadx/sources/com/screenzen/service/MyAccessibilityService.java`.

- Event types handled: `TYPE_WINDOW_STATE_CHANGED` (32), `TYPE_WINDOWS_CHANGED` (4194304), `TYPE_WINDOW_CONTENT_CHANGED`, `TYPE_VIEW_CLICKED`.
- Watchdog heartbeat `s9.l0.m()` is updated on events.
- `TYPE_WINDOWS_CHANGED`:
  - Iterates `getWindows()`, finds focused `TYPE_APPLICATION` window.
  - Ignores picture-in-picture windows.
  - If window is floating/split (not full-screen), logs `FLOATING_FOCUS check pkg=<pkg> window=<w>x<h>` and performs the floating-window check, unless audio mode is not 0 (phone call / audio playback active).
- `TYPE_WINDOW_STATE_CHANGED`:
  - Gets package name; verifies the event comes from a real Activity (cache map of package/class → `ActivityInfo`, max 500 entries).
  - Skips events from own package; skips when any ScreenZen overlay is showing; skips when screen is off (`A9.d0.f552f`).
  - Sends the event to coroutine `O9.p` (`O9.C0533p`), which runs the block decision; the body of `O9.C0533p.invokeSuspend` was not decompiled (UNKNOWN).
  - Emits structured log `DECISION src=a11y pkg=<pkg> group="<group>" result=<result>` via `MyAccessibilityService.J`.
  - For Chrome/browser windows runs site check: `w(str, str2)` logs "Checking blocked site:" then calls `C9.d`.
- Accessibility also tracks screen content for Shorts/Reels blocking: constructor holds constants `3000, 60, 500, 20, 5, 1500 ms` (timeouts/debounce/thresholds; exact meaning UNKNOWN) and match strings for Chrome title, Facebook comments, share/favorite controls.

---

## 4. Decision step (CONFIRMED parts; algorithm partially UNKNOWN)

Evidence: `A9.Y.s()` returns the block reason; `s9.V`, `s9.S`, `s9.K` (single-class JADX in `analysis/jadx_extra/`); `A9.Y.h` parameters.

- `A9.Y.s()` block reasons (CONFIRMED strings returned): `"limit"` (daily opens reached, with `addStrictBlock`), `"schedule"` (strict block time window), `"screen_time"` (daily screen-time limit), `"cooldown"` (coolDownTime since `appLockedAt`), `"site"` (adult/porn site list).
- Entry checks in `s9.V` before showing the overlay:
  - `J0.L(ctx)` (context/settings precondition),
  - overlay not already showing,
  - `Settings.canDrawOverlays(ctx)` true,
  - sets showing flag `Y.f507i0 = true`,
  - `Y.i()` sets a 2-second grace field `Y.f518t0`,
  - `performGlobalAction(GLOBAL_ACTION_BACK=1)` via `s9.K` helper (dismisses system dialogs/keyboard on top? exact purpose UNKNOWN),
  - then `Y.h(...)`.
- `s9.S` is a second variant of the same entry (likely from a different detector/flow; UNKNOWN difference).
- Decision-specific logic (how the matching group is chosen, how enabled/schedule/limit checks combine, daily budget arithmetic) is in non-decompiled classes (`O9.C0533p`, `s9.Z`, `s9.a0`, `A9.X`) → **UNKNOWN**.

**Rule inputs available in the model (CONFIRMED fields):**
`isGroupEnable`, `groupDisableUntil`, `alwaysActive`, `isStrictBlock`, `isLimitBlock`, `dailyOpens`, `customDailyOpens`, `dailyScreenTimeBlockTime`, `customDailyScreenTimeBlockTime`, `addStrictBlock`, `justBlockTheApp`, `coolDownTime`, `gracePeriodTime`, `addExtraPauseTime`, `quickUnlockTime`, `unlockTime`, `pauseTime`, `SubGroupDBModel.isAppUnlocked`, `isQuickUnlock`, `appLockedAt`, `appUnlockedAt`, `appUnlockTime`, plus `GroupExerciseScheduleDBModel` time windows and schedule template presets.

---

## 5. Overlay display (CONFIRMED, High)

Evidence: `A9/Y.java`, `A9/r.java`, `A9/C0031n.java`, `overlay_layout.xml`.

### 5.1 Window parameters

- Inflate `R.layout.overlay_layout` with `LayoutInflater`.
- `WindowManager.LayoutParams(width, height, type, flags, format)`:
  - `type = 2038` = `TYPE_APPLICATION_OVERLAY` (needs `SYSTEM_ALERT_WINDOW`).
  - width = `MATCH_PARENT`, height = `MATCH_PARENT`.
  - `flags`: decimal `-2080374238` = `0x84000222`. This includes `FLAG_DIM_BEHIND` (0x2), `FLAG_NOT_TOUCH_MODAL`? (0x20), `FLAG_LAYOUT_NO_LIMITS` (0x200), `FLAG_HARDWARE_ACCELERATED` (0x01000000), and high layout bits (0x04000000, 0x80000000). `dimAmount` is set to 1.0. Focusable/back-receiving due to the chosen flags + key listener (exact bit meaning of 0x04000000/0x80000000 was not decoded against the target SDK; the view receives key events via `setOnKeyListener`).
  - `format = 1` = `PixelFormat.RGBA_8888`.
- `windowManager.addView(view, params)`; if it throws, log `Block screen failed to show: <exception>` and reset state.
- `setOnKeyListener(ViewOnKeyListenerC0033p)`: intercepts Back (and possibly other keys) so Back cannot dismiss the overlay. Exact handled keys UNKNOWN.
- Registers `BroadcastReceiver` for `android.intent.action.CLOSE_SYSTEM_DIALOGS` (`C0029l`) → cleanup/close handling.
- `removeView` in cleanup (`b()`), plus fallback "Overlay remove failed" log.

### 5.2 Overlay state machine

```
HIDDEN ──(block trigger)──► SHOWING_COUNTDOWN ──(timer ends)──► SHOWING_UNLOCK_READY
   ▲                               │                                   │
   │                               ├─ "Don't unlock" ──► HOME intent ──┤
   │                               ├─ pause alternative activity ──────┤ (returns; unlock per settings)
   │                               └─ BACK key ── blocked ─────────────┤
   └───────────────────────────────(unlock recorded: A9.X)─────────────┘
```

Guards: static/instance booleans prevent two overlays (`f507i0`, `f510l0` double-tap guard in `v(boolean quickUnlock)`); a 2 s grace field `f518t0` after showing. Lock/visibility flags are checked before removing. Exact race handling UNKNOWN.

### 5.3 Countdown and controls (CONFIRMED)

- `A9.T` is a `CountDownTimer(millisInFuture = pauseTime*1000 (+ extra), 1000)` (CONFIRMED from `A9/T.java`).
- Tick: sets text on the button/text target (`btnTop` or `tvBottom`): format "Open in %ds" built as `a.l((millis/1000)+1, "Open in ", "s")` (CONFIRMED; no string resource).
- Finish: enables the button/text, sets `R.string.unlock` = "Open for %s" with the unlock duration label, and tints the button with the theme accent color. For quick unlock the duration string is the quick session length. (CONFIRMED from `A9/T.java`.)
- `tvBottom` "Don't unlock" (`A9.Y.c()`):
  - analytics "Pause Did Not Unlock App";
  - cancels timer;
  - `Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)` → `startActivity`;
  - removes overlay; signals accessibility service.
  - The code branch is guarded by unlock-button-position setting (if unlock is on top vs bottom).
- `btnTop` "Unlock" (`A9.Y.v(boolean quickUnlock)`):
  - guard `f510l0`; logs `UNLOCK proceeding pkg=… group=… quickUnlock=<bool>`;
  - launches coroutine `A9.X` (body NOT recovered → exact persistence of `appUnlockedAt`, open count, unlock duration UNKNOWN);
  - overlay removed after unlock (INFERRED from flow and logs).
- Pause alternatives (`A9.N` click listeners):
  - `tvBreathingLabel` → `BreathingActivity`;
  - reason option → `IntentionalReasonActivity`;
  - math option → `MathProblemActivity`;
  - replacement app option → `ReplacementAppActivity` (opens selected replacement app).
  - All activities have `btnHome` (HOME intent) and `btnUnlock` "Open App"; they show "Pause time: Xs".
  - When the alternative completes, the activity probably returns a result that lets the overlay unlock (INFERRED; the exact result contract was not recovered).
- Unlock timer UI (`A9.d0`, `A9.M` floating bubble): after unlock, the app can show a notification and/or floating bubble with remaining session time and a "Relock" action ("Relock (+0.5)" adds half an open back for a quick unlock). CONFIRMED strings/classes.

### 5.4 Other overlay controllers

| Controller | Purpose | Evidence |
|---|---|---|
| `A9.r` | Halo shield: same `overlay_layout`, message "Blocked by Halo"; buttons "Blocked"/"Close" send HOME; receiver `CLOSE_SYSTEM_DIALOGS`; on release relaunches target app via `getLaunchIntentForPackage` | `A9/r.java`, strings |
| `A9.C0031n` | Event shield: blocks all apps except allowlist during an Event/Unplug commitment. Layout reuse INFERRED; strings `event_shield_*`, `eventShieldClosed` | `A9/C0031n.java` |
| Site block overlay/page | For browser websites: shows a blocked-site page or redirects to `CUSTOM_BLOCK_SITE_REDIRECT_URL` (default `www.google.com`), after `C9.d` site check | `A9.Y.w`, `A9.Y.h` `capturedUrl`/browser package params, strings |

---

## 6. Reliability, watchdog and failure handling

Evidence: `s9/l0.java`, `com/screenzen/broadcast/*`, `watchdog` strings.

### 6.1 Watchdog (`s9.l0`)

- Persists state in `service_watchdog_prefs` per service hash: `watchdog_enabled_<hash>`, `last_event_heartbeat_<hash>`, `last_service_heartbeat_<hash>`, `alarms_scheduled_<hash>`, `last_notification_shown_<hash>`.
- Schedules 4 `AlarmManager` alarms (request codes `hash+1001..1004`; intervals described in the UI strings as 1, 5, 10, 15 minutes).
- Alarms fire into `WatchdogReceiver` → `s9.l0.h()`:
  - checks `AccessibilityManager` enabled and service bound (`J0.C/z/D` helpers);
  - uses `ActivityManager.getRunningServices` to check `AppObserverService` / accessibility service;
  - sends `appLockBroadcast` with `FROM_WATCH_DOG=true` (no-op receiver `AppLockedBroadcastReceivers`);
  - if a service is dead, restarts it and schedules notifications.
- Notifications (CONFIRMED strings):
  - "Accessibility Service Needs Restart" / "Please toggle your accessibility service OFF and ON in settings".
  - "Accessibility Service Disabled".
  - "Paused by Advanced Protection" / "Shorts and site blocking are paused. App blocking still works. Tap to review."
  - "Accessibility Service Killed" variant: "App blocking still works. Turn ScreenZen off and on in Accessibility settings to fix it." (`accessibility_killed_message`).
- `MyAccessibilityService` events call `s9.l0.m()` to refresh the event heartbeat.
- `AppObserverService` also refreshes the service heartbeat (via its polling runnable; INFERRED from `last_service_heartbeat` naming + watchdog logic, Medium).

**Interpretation (INFERRED, Medium):** App blocking is primarily driven by UsageStats + overlay so that it continues if Accessibility dies. Accessibility is required for website/Shorts blocking and for "more reliable" app blocking. This matches the string "App blocking still works" and the Play policy statement that Accessibility is used to block websites/Shorts. Runtime verification is missing.

### 6.2 Boot and package replace (CONFIRMED, from `BootDeviceReceivers` `ev_38a372c3…`)

- On `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` (and probably quickboot variants):
  - if `AppObserverService` is not running: start it;
  - enable watchdogs for `AppObserverService` and `MyAccessibilityService`;
  - schedule `HaloSyncWorker` periodic 1 h.
- After reboot, persisted Room rules and prefs remain; schedules are evaluated again when apps open (INFERRED; no runtime check).

### 6.3 WorkManager workers (CONFIRMED classes)

- `ServiceRestartWorkManager` — restarts services (periodic/one-time; exact constraints UNKNOWN).
- `AppConfigRefreshWorker` — periodic 6 h, registered in `ScreenZenApplication` (remote config refresh).
- `DailyPulseWorker` — daily reset/housekeeping (streak/open counters; exact logic UNKNOWN).
- `NotificationWorker` — posts scheduled notifications (`NOTIFICATION_TIME` pref; daily usage/streak reminders; exact logic UNKNOWN).
- `HaloSyncWorker` — Halo sync every 1 h.

### 6.4 Permission loss and error paths

| Failure | Behaviour | Confidence |
|---|---|---|
| `SYSTEM_ALERT_WINDOW` revoked | `Settings.canDrawOverlays` check fails → overlay path skipped; log "Block screen failed to show" on exception. User sees Settings card "Display over other apps". | CONFIRMED for check; user-visible runtime behaviour UNKNOWN |
| `PACKAGE_USAGE_STATS` revoked | `queryEvents` returns empty → polling finds no foreground app; a11y path may still block. App shows permission card. | INFERRED (High platform behaviour; runtime UNKNOWN) |
| Accessibility disabled/killed | Watchdog notifications; app blocking continues via UsageStats path. In-app diagnostic banner in Settings (`stopWorkingCategoryLayout`, `accessibility_killed_message`). | CONFIRMED (strings/code) for notifications; runtime behaviour INFERRED |
| Advanced Protection active (Android 16+) | Watchdog detects via `QUERY_ADVANCED_PROTECTION_MODE`; notification "Paused by Advanced Protection"; site/Shorts blocking paused; app blocking still works. | CONFIRMED for detection/strings; platform exact effect UNKNOWN |
| Battery optimization active | Onboarding/settings prompt for exemption; service may be killed by OEM. | CONFIRMED prompt; runtime UNKNOWN |
| Force stop by user | Alarms cancelled, services stopped, no restart until user opens app (Android platform rule). | INFERRED (platform rule, High); ScreenZen recovery behaviour UNKNOWN |
| Overlay already showing | Second block is skipped (flag `f507i0`). | CONFIRMED |
| Screen off / lock | a11y path skips (screen-off flag); polling path may still see foreground package — UNKNOWN whether overlay shows on lock screen (overlay type 2038 does not show over keyguard by default; `FLAG_SHOW_WHEN_LOCKED` not in flags) → INFERRED: hidden behind keyguard. |
| Incoming call / audio mode != 0 | Floating-window check skipped. | CONFIRMED |
| PiP window | Ignored by `TYPE_WINDOWS_CHANGED` handling. | CONFIRMED |
| Device admin active | Uninstall requires deactivating admin first. | CONFIRMED |
| Time change | Receivers `TIME_SET`, `TIMEZONE_CHANGED`, `DATE_CHANGED` re-arm/reschedule (exact logic UNKNOWN). | INFERRED from receiver names |
| App update / package replaced | `MY_PACKAGE_REPLACED` boot receiver restarts services/watchdog. | CONFIRMED |
| Malformed overlay state | `catch` log "Block screen failed to show: …"; reset `f507i0`. | CONFIRMED |

---

## 7. Anti-bypass measures (CONFIRMED list)

1. Overlay is full-screen, `TYPE_APPLICATION_OVERLAY`, dim = 1.0, focusable; Back key is intercepted.
2. "Don't unlock" sends the user to the HOME screen (not back to the app).
3. Overlay re-shows on every new foreground event for a blocked app.
4. Device admin makes uninstall harder.
5. Optional lock of ScreenZen settings: passcode, time-change lock, lock settings (`LOCK_SETTING_TIME_V2`, `lockSettings*` columns).
6. Emergency unlock can be limited or disabled (`spEmergencyUnlock`, paid tip product).
7. `QUERY_ALL_PACKAGES` + launcher filters limit hiding places.
8. Watchdog + FGS + boot receiver + WorkManager keep services alive.

**Anti-bypass gaps (INFERRED, High):** Rooted devices, ADB (`pm disable-user`), safe mode, user disabling Accessibility (website/Shorts stop), force stop, and clearing app data are not preventable with public APIs. ScreenZen relies on friction and detection, not an unbreakable lock.

---

## 8. Reproducibility with public Android APIs for our app

| ScreenZen behaviour | Public API | Can we reproduce? | Notes |
|---|---|---|---|
| Detect foreground app | `UsageStatsManager.queryEvents` + `PACKAGE_USAGE_STATS` | Yes | Poll ~300–700 ms; accept lag; check `AppOpsManager` for grant. |
| Event-based foreground detection | `AccessibilityService` `TYPE_WINDOW_STATE_CHANGED` | Yes, but restricted | Play policy disclosure required; can be killed; Android 13+ restricted settings for sideloaded apps need "Allow restricted settings". |
| Block screen overlay | `WindowManager.addView` with `TYPE_APPLICATION_OVERLAY` + `SYSTEM_ALERT_WINDOW` | Yes | Overlay permission is a special access. |
| Disable Back / dismiss app | `View.setOnKeyListener` on overlay; `performGlobalAction(GLOBAL_ACTION_HOME)` in a11y; HOME intent from a normal app | Yes | From an overlay key listener you can consume Back; pressing Home still works and overlay goes away when target leaves foreground. |
| Countdown / unlock alternatives | Activities (Compose) with timer | Yes | Same design; we can simplify. |
| Persistent service | Foreground service (`specialUse` on 34+) + `START_STICKY` | Yes | Needs a `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` declaration and Play Console justification; for sideloaded/enterprise builds no review issue. |
| Restart after reboot | `BroadcastReceiver` `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` | Yes | User must unlock device once after boot on some devices. |
| Watchdog | `AlarmManager` (`setExactAndAllowWhileIdle` needs `SCHEDULE_EXACT_ALARM` on 31+; or `setAndAllowWhileIdle`) | Yes | Doze limits exact alarms; use inexact + FGS where possible. |
| Scheduled strict windows | Room + evaluation at event time + `WorkManager` / `AlarmManager` for boundary notifications | Yes | Evaluation on foreground is more robust than boundary alarms. |
| Uninstall protection | `DeviceAdminReceiver` | Yes | Empty policies only; Play requires justification for device admin. |
| Usage charts | `UsageStatsManager.queryUsageStats` / `queryEvents` aggregated | Yes | Per-package usage. |
| NFC tag session start/stop | `NfcAdapter` reader mode + `Ndef` / `NfcA` UID | Yes | New for us. Requires screen on and unlocked for foreground dispatch; see implementation spec. |
| Website blocking / Shorts detection | `AccessibilityService` window content + URL parsing | Hard | Browser-dependent, fragile, Play-policy sensitive; do not include in MVP. |
| Halo BLE/UWB proximity | BLE scan + UWB range | Possible but large | Out of scope. |
| Event shields, cloud sync, launcher | Various | Possible | Out of scope for MVP. |
