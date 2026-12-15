# ScreenZen — Session and Rule Management

Version `com.screenzen` 2.9.7 (198). Analysis date: 2026-12-15.
Static analysis only; no runtime/device test. See [screenzen_unknowns.md](screenzen_unknowns.md).

Labels: **CONFIRMED**, **INFERRED**, **UNKNOWN**.

---

## 0. Key finding first

**Finding (CONFIRMED, High).** ScreenZen does **not** have an NFC-triggered or user-started "focus session" object. Its blocking is rule-based and persistent: app groups carry schedules, daily limits, pause/unlock durations, cooldowns and grace periods. The closest things to a "session" in ScreenZen are:

1. **Unlock window** — after unlocking an app, it stays open for `unlockTime` (or `quickUnlockTime`), then locks again.
2. **Time windows** on a group — Strict Block, Limit, and Break windows inside a schedule.
3. **Group disable ("Take a break")** — temporarily disables rules for a group for 1 hour, until tomorrow, or until an explicit re-enable.
4. **Event commitment ("Unplug")** — a time-boxed commitment that blocks all apps except an allowlist.
5. **Halo range** — blocking active while the companion device is in/out of range.

Evidence: `GroupDBModel` columns, `GroupExerciseScheduleDBModel`, `EventCommitment`, `HaloGroupDBModel`, `A9.C0031n`, `A9.r`, strings `string_one_hour_break`, `string_one_day_break`, `string_app_group_is_disabled_until`, `string_event_*`.
Implication: our NFC product adds a new state layer ("session") that ScreenZen has no equivalent for. We should design it explicitly (see §9).

---

## 1. Data model for rules

Evidence: `com/cleanarchitecture/domain/model/GroupDBModel.java`, generated Room DAO `A9/h.java` (SQL UPDATE on `GroupTable`), `SubGroupDBModel`, `GroupExerciseScheduleDBModel`, `ScheduleTemplateDBModel`.

### 1.1 Group (rule set)

| Column | Meaning (from name / UI string) | Confidence |
|---|---|---|
| `id` | primary key | CONFIRMED |
| `groupName` | display name | CONFIRMED |
| `themeColor` | block screen color | CONFIRMED |
| `alwaysActive` | group always active (no schedule restriction) | CONFIRMED name; semantics INFERRED |
| `isGroupEnable` | master enable flag | CONFIRMED |
| `groupDisableUntil` | "disabled until" timestamp (until tomorrow / end of break) | CONFIRMED |
| `isStrictBlock` | strict block mode selected | CONFIRMED |
| `isLimitBlock` | limit mode selected | CONFIRMED |
| `justBlockTheApp` | "Always Strict Block" option (block directly without pause) | INFERRED from string `string_always_strict_block` |
| `pauseTime` / `customPauseTime` | pause countdown seconds before Unlock is enabled | CONFIRMED |
| `unlockTime` / `customUnlockTime` | unlock window duration (formatted "%s", default minutes) | CONFIRMED |
| `quickUnlockTime` | shorter unlock duration for Quick Unlock | CONFIRMED |
| `addExtraPauseTime` | add N seconds of pause per daily open | CONFIRMED string |
| `addStrictBlock` | add strict block after daily open goal is reached | CONFIRMED string |
| `dailyOpens` / `customDailyOpens` | daily open limit (count) | CONFIRMED |
| `dailyScreenTimeBlockTime` / `customDailyScreenTimeBlockTime` | daily screen-time budget before block | CONFIRMED |
| `coolDownTime` | time after app locks before it can be unlocked again | CONFIRMED string `string_info_cooldown` |
| `gracePeriodTime` | screen time allowed before pause is enforced; opens not counted; all apps in group tracked together | CONFIRMED string |
| `pauseMessagePosition` | index into predefined pause messages | CONFIRMED name; messages list partially |
| `customMessage` | custom pause message | CONFIRMED |
| `pauseAlternativeType` / `pauseAlternativeActive` | which pause alternative is enabled (breathing, math, reason, replacement app) | CONFIRMED |
| `breathingExerciseTime` | breathing duration | CONFIRMED |
| `replacementAppPackage` / `customReplacementAppPackage` | replacement app to open | CONFIRMED |
| `streakGoal` | daily streak goal | CONFIRMED |
| `countOpenType` | whether an open/quick-unlock counts as 0.5 or 1 | INFERRED |
| `lockSettings`, `lockSettingsType`, `lockSettingsTime`, `lockSettingsInterventionType`, `lockSettingsPasscode`, `lockBreathingExTime` | protection of ScreenZen's own settings (passcode, time lock, intervention, breathing time) | CONFIRMED |
| `totalAppsInGroup`, `totalSitesInGroup`, `totalKeywordsInGroup` | cached counts for list UI | CONFIRMED |

### 1.2 Sub-group item (an app, site or keyword inside a group)

Fields: `id` (package name for apps; URL/keyword text for sites/keywords — INFERRED from usage, CONFIRMED name), `appName`, `isWebsite`, `isKeyword`, `blockKeywordInDomain`, `isAppUnlocked`, `isQuickUnlock`, `appLockedAt`, `appUnlockedAt`, `appUnlockTime`.

These per-item fields are the **session state of an app**: whether it is currently unlocked, when it was locked/unlocked, and until when.

### 1.3 Schedule rule (time window)

`GroupExerciseScheduleDBModel`: `id`, `groupId`, `days` (List<Integer>, day-of-week), `startHour`, `startMinute`, `endHour`, `endMinute`.

- Each window belongs to a group and applies on selected days.
- UI calls these windows Strict block / Limit / Break (`group_time_window_selection_layout.xml`). Whether the window "type" is encoded in another column or inferred from the group's mode is UNKNOWN (no explicit `type` field was seen in the model).
- Time presets: Bedtime 10pm–7am, Workday 9am–5pm, Custom; day chips Mon–Sun.
- `ScheduleTemplateDBModel`: `templateId`, `templateName`, `days`, `startHour`, `startMinute`, `endHour`, `endMinute`, `scheduleIconPos` (preset picker).

### 1.4 Other entities (names only)

- `EventCommitment` (event participation: event id, start/end, allowlist).
- `HaloGroupDBModel`, `HaloSubGroupDBModel`, `Halo*` (location-based groups; inside/outside radius lists).
- Room database file name/schema version: **UNKNOWN**.

---

## 2. Rule lifecycle: how a block decision uses these fields

**Finding (CONFIRMED names, INFERRED combination).** `A9.Y.s()` returns one of the block reasons: `"limit"`, `"schedule"`, `"screen_time"`, `"cooldown"`, `"site"`. The combination logic is in code that was not decompiled (`O9.C0533p`, `s9.Z`, `s9.a0`).

Reconstructed behaviour (INFERRED, Medium):

1. If group disabled (`isGroupEnable=false` or `groupDisableUntil` in future) → allow.
2. If `isStrictBlock` and now is inside a schedule window (days + start/end, handling overnight windows like 10pm–7am) → block with reason `schedule`.
3. If `isLimitBlock`:
   - if daily screen time exceeded → reason `screen_time`;
   - if daily opens reached (`dailyOpens` or custom) → reason `limit` (and `addStrictBlock` turns it into strict block until reset);
   - if `coolDownTime` has not elapsed since `appLockedAt` → reason `cooldown`;
   - if app is currently unlocked (`isAppUnlocked`) and `appUnlockTime` not passed → allow;
   - otherwise show pause overlay; opens counted only after unlock; grace period not counted.
4. Site) if URL/keyword matches site rules → reason `site`.

Overnight window handling, exact boundary semantics (inclusive/exclusive), and daily counter reset time are **UNKNOWN** (reset time is configurable via `RESET_APP_OPEN_TIMING`; `DISABLE_BLOCK_TIME` exists for the disable timer).

---

## 3. Pause → unlock → lock cycle (per app)

State variables on `SubGroupDBModel`: `isAppUnlocked`, `isQuickUnlock`, `appLockedAt`, `appUnlockedAt`, `appUnlockTime`. Group variables: `pauseTime`, `unlockTime`, `quickUnlockTime`, `coolDownTime`, `gracePeriodTime`, `addExtraPauseTime`.

Flow (CONFIRMED parts + INFERRED details):

1. Blocked app comes to foreground and a rule blocks → overlay appears with pause countdown (`A9.T`, seconds = `pauseTime` + extra per open when enabled).
2. "Unlock" becomes enabled when countdown ends. Text = "Open for %s" with unlock duration.
3. Pressing Unlock invokes `A9.Y.v(quickUnlock)`, logs `UNLOCK proceeding pkg=… group=… quickUnlock=…`, runs coroutine `A9.X`.
4. `A9.X` (not recovered) writes unlock state: most likely `isAppUnlocked=true`, `appUnlockedAt=now`, `appUnlockTime=now+unlockTime` (or `quickUnlockTime`), increments daily opens (quick unlock counts 0.5) — INFERRED, Medium.
5. While unlocked, the app is allowed until `appUnlockTime`. Then it locks again; `appLockedAt=now`; cooldown may apply before another pause/unlock.
6. Floating bubble/notification timer (`A9.M`, `A9.d0`) shows remaining time and offers "Relock" → `string_relock_1_2` "Relock (+0.5)" gives back half an open when a quick unlock ended early.
7. "Don't unlock" → Home intent, overlay removed, analytics "Pause Did Not Unlock App". No open counted.

Open counting (`countOpenType`, `dailyOpens`, `dailyOpens` shown on overlay): exact rounding of quick-unlock 0.5 opens is UNKNOWN; the string "Counts as 0.5 opens" is CONFIRMED.

---

## 4. Daily limits and reset

- Daily open goal selection (`bottom_daily_open_goal_selection_sheet.xml`, `spDailyOpens`, `customDailyOpens`), daily screen time budget (`dailyScreenTimeBlockTime`), strict block after goal (`addStrictBlock`), and "1 hour per app" style limits (`string_info_*`).
- Reset timing preference `RESET_APP_OPEN_TIMING` (string status `reset_app_open_timing`, "Time your apps' opens & screen time limits reset", "Every day at %s"). Default value and options UNKNOWN.
- `DailyPulseWorker` (WorkManager) exists for daily housekeeping; exact code UNKNOWN.
- Counters live in Room (`dailyOpens`, per-item fields) and/or prefs; exact place UNKNOWN.
- `DISABLE_BLOCK_TIME`, `string_disable_nblock_time`, `string_disable_timer_message = "Disabled for %ds"` track the "take a break" timer.

---

## 5. Group disable / take a break

- Strings: `string_one_hour_break = "Take a break for 1 hour"`, `string_one_day_break = "Take a break until tomorrow"`, `string_disable_groups_desc`, `string_app_group_is_disabled`, `string_app_group_is_disabled_until`, `string_n_app_group_is_disabled_until`, `string_always_active`, `string_one_hour_break`, `string_one_day_break`.
- Model: `isGroupEnable=false`, `groupDisableUntil=<timestamp>`.
- UI: Settings has quick-disable (`btnDisableGroups`, `cvQuickDisableGroups`, `btnReEnableGroup`, `spEmergencyUnlock`); group rows show active/disabled status (`tvGroupActiveStatus`, `ivGroupStatus`).
- Behaviour: while disabled, rules for that group are not enforced; re-enable clears the flag. Whether the disable survives reboot: INFERRED yes (persisted).
- "Disable timer" and emergency unlock options interplay: UNKNOWN details.

---

## 6. Lock settings, passcode and emergency unlock

- Global lock settings (`GroupCustomizeLockBottomSheet`, `group_customize_lock_layout.xml`, `spLockSettingTime`, `spEmergencyUnlock`): lock ScreenZen's settings with a passcode, lock time changes, lock app uninstalls, or lock settings for a chosen duration.
- Fields on group: `lockSettings`, `lockSettingsType`, `lockSettingsTime`, `lockSettingsInterventionType`, `lockSettingsPasscode`, `lockBreathingExTime`.
- Emergency unlock: started via tip product (`EMERGENCY_UNLOCK_PRODUCT_ID = "kind_tip_consumable"`, label "$5 Tip"), resets passcode and unlocks settings in an emergency (`info_emergency_unlock` CONFIRMED). Billing via Google Play Billing 8.0.0.
- Recovery code: `bottom_recovery_code_layout.xml`, `string_recovery_code` (passcode recovery).
- Lock interventions: breathing/math/passcode before changing settings (`lockSettingsInterventionType`).

---

## 7. Events ("Unplug" commitments) and Halo range

### 7.1 Event commitments
- `EventCommitment` entity; screens `fragment_event_*`, `bottom_sheet_event_join.xml`, `bottom_sheet_event_page.xml`; UI in Apps tab (`cardEventJoined`, `joinedProgress`, `promoProgress`, `btnEventLeave`, `btnEventFinishedDonate`).
- Behaviour: user joins a time-boxed event; `A9.C0031n` shows the event shield overlay for all apps except the allowlist; "eventShieldClosed"; progress bar; on finish, a donate prompt and "Unlock Lifetime Access" button.
- Exact event schedule source (remote config/Firestore/static) UNKNOWN.

### 7.2 Halo proximity
- Halo companion device (BLE/UWB) defines a location radius; app groups can be blocked when inside or outside range; transition window smooths state changes.
- `A9.r` overlay ("Blocked by Halo", buttons "Blocked"/"Close" → HOME) shows when the user opens a blocked app; on release `i()` relaunches the app via `getLaunchIntentForPackage`.
- `HaloGroupDBModel`, `HaloSubGroupDBModel`, `HaloSyncWorker` (1 h periodic), BLE scan in `AppObserverService`, UWB ranging on supported devices, ARCore/calibration screens.
- Not in our MVP; documented for context.

---

## 8. Notifications and unlock timer surfaces

- Prefs: `APP_UNLOCK_TIMER_ON_DEFAULT`, `APP_UNLOCK_NOTIFICATION`, `APP_UNLOCK_FLOATING_BUBBLE`, `NOTIFICATION_TIME`.
- Floating bubble `A9.M` with expand/collapse and "Relock"; notification variant (`string_app_unlocked_notification`).
- Settings: "App unlocked floating timer", "App unlocked notification", "Unlock button location" (Top/Bottom), "Increase pause seconds per open", "Reset app open timing", "Notification time".
- Scheduled daily notification: `NotificationWorker` + `NOTIFICATION_TIME` (exact content UNKNOWN).

---

## 9. Session management design for our NFC app

ScreenZen has no direct equivalent; this section defines what our app must add. See [screenzen_implementation_spec.md](screenzen_implementation_spec.md) for architecture.

### 9.1 Session model (recommended)

```
FocusSession
  id: String (UUID)
  tagId: String            // hashed/opaque NFC tag identifier (UID or NDEF payload id)
  tagLabel: String         // user-friendly name, e.g. "Desk tag"
  startedAt: Instant
  endsAt: Instant?         // optional timer end; null = open-ended until tag tap
  state: ACTIVE | ENDED
  endReason: TAG_TAP | TIMER | MANUAL | APP_RESTART
  blockedPackages: List<String>   // snapshot of selected apps at session start
  pauseSeconds: Int, unlockSeconds: Int, strict: Boolean (optional session overrides)
```

- Persist active session in Room so it survives process death and reboot.
- Only one active session at a time (or allow list; keep simple).
- `SessionRepository.getActiveSession(): Flow<FocusSession?>`.
- The blocking engine checks the active session before any rule evaluation. If no active session → allow all (MVP).

### 9.2 Session lifecycle (NFC toggle)

```
INACTIVE ──(tap provisioned tag, not active)──► ACTIVE (blockedPackages snapshot, endsAt = now + duration or null)
ACTIVE   ──(tap same tag again)──────────────► INACTIVE (endReason=TAG_TAP)
ACTIVE   ──(endsAt reached)──────────────────► INACTIVE (endReason=TIMER)
ACTIVE   ──(tap a different tag)─────────────► show message: "End the current session first" (MVP rule)
```

- Tag tap handling must work when the app is in the foreground and also when the screen is unlocked on the home screen or in another app: use **foreground dispatch** in a transparent helper Activity (or the main Activity when visible) plus **reader mode**; NFC `NDEF_DISCOVERED` intent filter for a custom URI (`nfc://<app>/tag/<id>` or `https://<domain>/tag/<id>`) can launch the app when it is not running, **only if the screen is on and unlocked**.
- For tag identity: write an NDEF record with a random secret ID (or use the tag UID for read-only tags). Store hash of ID in Room. Validate against provisioned tags; reject unknown tags with a toast/snackbar.
- Avoid "tag UID only" security claims: UIDs can be cloned. Our goal is UX, not cryptographic security.
- Optional timer duration: user picks 15/25/45/60/90 min or custom; an exact alarm / WorkManager ends the session at `endsAt`.
- While a session is active: persistent notification with session name, time left and "End session" action. The FGS keeps the observer running.
- End of session: remove any overlay, stop blocking, update UI, log event.
- Reboot: BootReceiver reads DB; if active session still valid (timer not expired) → restart FGS and keep blocking; expired → mark ended.
- Time change: re-compute remaining time from wall clock; if clock moves backwards, cap or re-evaluate (note limitation).

### 9.3 How this maps to ScreenZen concepts

| Our concept | Borrow from ScreenZen | Difference |
|---|---|---|
| Active session | Group with `alwaysActive` rules | Explicit start/stop via NFC instead of always-on |
| Pause overlay | `A9.Y` overlay layout/flow | Shown only during active session |
| Pause time / unlock time | `pauseTime`, `unlockTime` | Session defaults; optional per-tag override |
| Strict mode | `isStrictBlock` / `justBlockTheApp` | Session toggle "Strict (no unlock)" in advanced |
| Blocked apps list | `SubGroupDBModel` (per group) | One global list or tag-linked lists for MVP |
| Cooldown / daily limits / schedules | Group rules | Phase 2+ |
| Take a break | `isGroupEnable`/`groupDisableUntil` | "End session" or temporary pause (advanced) |
| Unlock timer bubble | `A9.M`, `A9.d0` | Optional notification only in MVP |

### 9.4 Edge cases to handle (INFERRED from ScreenZen + platform)

- Tag tap while session active and app in foreground → end session immediately (no overlay).
- Tag tap while a block overlay is visible (another app is open): the helper Activity intercepts the NFC intent on top of the overlay; if overlay is full-screen and focusable, the NFC reader may not deliver to a background activity — test this. Fallback: read NFC in a foreground service dispatcher or let the user open the app. **Risk: needs runtime verification on device.**
- Screen off / locked → NFC intent may not launch activities; show instruction "Unlock your phone and tap again" on next unlock. Reader mode in an Activity cannot run while screen is off.
- NFC disabled → prompt to enable NFC (Settings.ACTION_NFC_SETTINGS).
- Multiple tags: one tag = one session preset (list + duration); MVP can allow one tag per preset.
- Force stop: session persists in DB; FGS not running until user opens app or boots (Android limit). On next open, resume session.
- User removes app / clears data → session lost; acceptable.

---

## 10. Unknowns in this area

- Exact schedule evaluation, time-window type encoding, and overnight window handling.
- Whether `unlockTime` is minutes and how `countOpenType` handles rounding.
- How daily counter reset time works (`RESET_APP_OPEN_TIMING` options/default).
- Where group/schedule rows are written (repository methods not recovered).
- Exact interaction of Emergency Unlock with lock settings and passcode reset.
- Event commitment storage and schedule source.
- Halo distance algorithm and classification thresholds.
