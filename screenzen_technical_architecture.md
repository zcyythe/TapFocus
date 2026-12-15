# ScreenZen — Technical Architecture

Version: `com.screenzen` 2.9.7 (198). Analysis date: 2026-12-15.
Method: static analysis (REA 7.1.0 + JADX 1.5.1 + apktool 2.12.0) of the APK. No runtime/device test. Obfuscated code (R8) limits decompilation for some classes; see [screenzen_unknowns.md](screenzen_unknowns.md).

Evidence shorthand: `ev_a97ddb4b…` = package/manifest; `ev_5d3d5433…` = resources; `ev_85c1c36e…` = `MyAccessibilityService.onAccessibilityEvent`; `ev_de2556bb…` = reference trace from `A9.Y`; class pages `ev_bbb2b3d1…` (AppObserverService), `ev_de7bea6a…` (MyAccessibilityService), `ev_38a372c3…` (BootDeviceReceivers), `ev_493c5da7…` (WatchdogReceiver), `ev_7725df54…` (AppLockedBroadcastReceivers), `ev_3d15b037…` (DeviceAdminService).

---

## 1. App package facts (CONFIRMED, High)

| Item | Value | Source |
|---|---|---|
| Package / version | `com.screenzen`, 2.9.7 (198) | ev_a97ddb4b… |
| minSdk / targetSdk / compileSdk | 26 / 37 / 37 | ev_a97ddb4b… |
| Application class | `com.screenzen.ScreenZenApplication` | manifest |
| DEX classes | 12,612 | REA package report |
| Obfuscation | R8 (single-letter packages `A9`, `s9`, `O9`, `F4`, `ka`, `E4`, `H4`, …) | JADX output |
| Language / stack | Kotlin (coroutines, sealed/data classes, Koin DI) + Android Views/XML + ViewBinding | JADX (`La.c` = coroutine continuation, `Rb.a` = Koin module, `a.java` bound `*Binding` fields) |
| Source size (for scale) | ~6,000+ classes in 36 packages; `com.screenzen.*` keeps readable names (137 classes) | `analysis/rea/screenzen_classes.txt` |
| Signature verification | not performed by REA | package report |
| APK origin | APKPure mirror via `apkeep`; XAPK sha256 `62bcd2f8…ac66`, base APK sha256 `b303942e…9362` | workspace `apk/` |

---

## 2. High-level architecture

```
┌────────────────────────────── UI layer (ViewBinding + Activities/Fragments/ViewModels) ─────────────────────────────┐
│ SplashActivity  OnBoardingActivity  PermissionRequestActivity  MainActivity (5-tab nav)                           │
│ GroupFragment  SettingsFragment  HaloFragment  LauncherFragment  MoreFragment  ScreenTimeActivity                    │
│ Overlay intervention activities: IntentionalReason / MathProblem / Breathing / ReplacementApp                        │
└───────────────────────────────────────────────────────┬─────────────────────────────────────────────────────────────┘
                                                        │ (Koin DI: Rb.a; providers in com.cleanarchitecture.domain.model.a)
┌────────────────────────────────────── Domain / application layer ──────────────────────────────────────────────────┐
│ A9.* overlay controllers:  A9.Y app pause overlay   A9.r Halo overlay   A9.C0031n event shield   A9.M floating timer  │
│ A9.T countdown  A9.N alternative launcher  A9.X unlock coroutine (body not recovered)                                  │
│ s9.* blocking glue:  s9.l0 watchdog  s9.V / s9.S app-block entry  s9.K window helpers  s9.Z / s9.a0 site coroutines  │
│ O9.* decision coroutines (O9.p / O9.C0533p — bodies not recovered)                                                     │
│ E4.* coroutine dispatchers/cases (E4.J)                                                                                │
│ F4.b AppListManager (installed app discovery)                                                                         │
└─────────────────────────────────────────────┬────────────────────────────────────────────────────────────┘
                                              │
┌──────────────────── Data layer (Room + SharedPreferences + files) ─────────────────────┐   ┌──── Platform / OS ────┐
│ Room: GroupDBModel, SubGroupDBModel, GroupExerciseScheduleDBModel, ScheduleTemplateDBModel, │   │ UsageStatsManager      │
│       HaloGroupDBModel, HaloSubGroupDBModel, EventCommitment, … (DAOs H4.*)                │   │ AccessibilityService   │
│ SharedPreferences: app settings, "service_watchdog_prefs", "app_config_secure",            │   │ WindowManager overlay  │
│       "app_config_secure_fallback", "diagnostic_playback"                                  │   │ AlarmManager / WorkManager│
│ File: filesDir/screenzen_log.txt (in-app diagnostic log)                                   │   │ NotificationManager    │
└────────────────────────────────────────────────────────────────────────────────────────────┘   │ DeviceAdmin / BLE / ARCore / NFC deep link │
                                                                                                 └────────────────────────┘
┌────────────────────────────── Background survival layer ──────────────────────────────┐
│ AppObserverService (FGS, specialUse, START_STICKY)  •  MyAccessibilityService            │
│ BootDeviceReceivers (BOOT_COMPLETED, MY_PACKAGE_REPLACED)  •  WatchdogReceiver (alarms)   │
│ WorkManager: ServiceRestartWorkManager, AppConfigRefreshWorker(6h), DailyPulseWorker,     │
│              NotificationWorker, HaloSyncWorker(1h periodic)                                │
└────────────────────────────────────────────────────────────────────────────────────────────┘
```

**Finding (CONFIRMED, High).** The architecture is a *hybrid* blocking system: a foreground service that polls `UsageStatsManager` and a separate AccessibilityService that reacts to window events. Both feed the same overlay controller (`A9.Y`).

---

## 3. Android components (CONFIRMED, from manifest `ev_a97ddb4b…`)

### 3.1 Services

| Component | Declaration | Notes |
|---|---|---|
| `com.screenzen.service.AppObserverService` | `foregroundServiceType="specialUse"`, exported=false | Property `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` = `@string/string_foreground_service_desc`. `onCreate`: notification channel + `startForeground(1014, notification, 1073741824)`. `onStartCommand`: posts a delayed `Runnable` (400 ms) and returns `1` (START_STICKY). `onDestroy`: unregisters `USER_PRESENT` receiver. Also hosts Halo BLE scan logic on API 31+ (INFERRED; BLE scan permissions are declared). |
| `com.screenzen.service.MyAccessibilityService` | `BIND_ACCESSIBILITY_SERVICE`, exported=true; intent filter `android.accessibilityservice.AccessibilityService`; meta-data `android.accessibilityservice` → `@xml/config_accessibility` | See §5. |
| `DeviceAdminService` (JADX: `com/screenzen/service/DeviceAdminService`) | `BIND_DEVICE_ADMIN`, meta-data `android.app.device_admin` → `@xml/device_admin_policy` | Receiver is a `DeviceAdminReceiver`; policies file is empty (`<uses-policies/>`). Used only to make uninstall require deactivating device admin. |
| Firebase / messaging services | exported=false | FCM push (Halo/events/notifications), Firebase components in manifest. |

`config_accessibility.xml` (CONFIRMED):
- `accessibilityEventTypes`: `typeViewClicked | typeWindowStateChanged | typeWindowContentChanged | typeWindowsChanged`.
- `accessibilityFlags`: `flagDefault | flagIncludeNotImportantViews | flagRequestTouchExplorationMode | flagRequestEnhancedWebAccessibility | flagReportViewIds | flagRetrieveInteractiveWindows`.
- `canRetrieveWindowContent=true`, `notificationTimeout=100`, `accessibilityFeedbackType=feedbackGeneric`.
- Description string: "Used to provide stats on website usage time and block website overuse."

### 3.2 Receivers

| Receiver | Intent filters / purpose | Evidence |
|---|---|---|
| `BootDeviceReceivers` (JADX lists BootDeviceReceivers, BootIntentReceiver, BootCompletedReceiver, BootReceiver in `com/screenzen/broadcast/receivers/`) | `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, possibly `QUICKBOOT_POWERON`, `LOCKED_BOOT_COMPLETED` | REA class `ev_38a372c3…`; manifest |
| `AppLockedBroadcastReceivers` (PackageReplacedReceiver, AppUpdateReceiver, TimeChangeReceiver, ScreenReceiver, ServicesReceiver) | e.g. `appLockBroadcast` (custom), `TIME_SET`, `TIMEZONE_CHANGED`, `DATE_CHANGED`, `USER_PRESENT`, `MY_PACKAGE_REPLACED` | REA `ev_7725df54…`; manifest |
| `WatchdogReceiver` | Internal broadcast/alarm → `s9.l0.h()` | REA `ev_493c5da7…`; manifest |
| `LauncherReceiver`, `LocaleReceiver`, `SystemBarReceiver`, `NotificationReceiver`, `WorkManager` receivers, `ScreenZenMessagingService` | Launcher state, locale, notification actions | manifest |

### 3.3 Activities

| Activity | Exported | Notes |
|---|---|---|
| `SplashActivity` | yes | LAUNCHER; deep links (see UI inventory §1). |
| `MainActivity` | no | `singleTask`, portrait; hosting nav graph + bottom nav. |
| `OnBoardingActivity`, `PermissionRequestActivity`, `HaloPermissionRequestActivity` | no | First run and permission flows. |
| `MathProblemActivity`, `IntentionalReasonActivity`, `ReplacementAppActivity`, `BreathingActivity` | no | Overlay intervention screens. |
| `LauncherActivity` | yes, `enabled=false` | HOME launcher (enabled programmatically). |
| `ScreenTimeActivity` | no | Usage charts. |
| Halo debug/AR activities | no | `HaloDiagnosticPlaybackActivity`, `HaloClassificationDebugActivity`, `HaloArc…`, calibration. |

### 3.4 ContentProviders

- `FileProvider` instances (authorities derived from `${applicationId}.fileprovider` / `screenzen.fileprovider`) for bug report attachments and cropper output.

---

## 4. Permissions (CONFIRMED, manifest)

**Complete manifest list (32 declarations, CONFIRMED by XML parse of `analysis/rea/AndroidManifest.xml`):**

- Core blocking: `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `EXPAND_STATUS_BAR`, `REQUEST_DELETE_PACKAGES`, `QUERY_ALL_PACKAGES`, `QUERY_ADVANCED_PROTECTION_MODE`.
- Network / billing: `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_WIFI_STATE`, `com.android.vending.BILLING`.
- Halo / sensors: `BLUETOOTH`, `BLUETOOTH_ADMIN`, `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT`, `ACTIVITY_RECOGNITION`.
- Media: `CAMERA`, `RECORD_AUDIO`, `VIBRATE`.
- Firebase / ads / install referrer (library-injected): `com.google.android.c2dm.permission.RECEIVE`, `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE`, `com.google.android.gms.permission.AD_ID`, `com.google.android.providers.gsf.permission.READ_GSERVICES`, `ACCESS_ADSERVICES_AD_ID`, `ACCESS_ADSERVICES_ATTRIBUTION`, `com.screenzen.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

`PACKAGE_USAGE_STATS` and `SYSTEM_ALERT_WINDOW` are app-op/special-access permissions, not normal runtime grants. `SCHEDULE_EXACT_ALARM` is a special app access on Android 12+.

**Notable absences (CONFIRMED):** no `android.permission.NFC`; no location permissions (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`); no `ACCESS_WIFI_STATE`; no `READ_MEDIA_IMAGES`/`READ_EXTERNAL_STORAGE`; no `USE_FULL_SCREEN_INTENT`; no `UWB_RANGING`; no devices-admin-requiring `BIND_*` beyond the component declarations; no `READ_SMS`/contacts. `<uses-feature>`: `android.hardware.camera`, `android.hardware.camera.ar` (ARCore).

Implication: Halo uses Bluetooth LE scanning only (UWB is not evidenced in the manifest); media access uses the Android photo picker / CameraX and bug-recording audio.

**Runtime-protected, user-granted on special screens (INFERRED from PermissionRequestActivity + docs):**
- `PACKAGE_USAGE_STATS` — "Usage access" (app-op, `AppOpsManager` check).
- `SYSTEM_ALERT_WINDOW` — "Display over other apps" (`Settings.canDrawOverlays`).
- `BIND_ACCESSIBILITY_SERVICE` — enabled by user in Accessibility settings; app checks enabled/bound via `AccessibilityManager`.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — dialog intent (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), not a manifest permission (manifest declares it as normal permission for the request).
- `POST_NOTIFICATIONS` (Android 13+).
- `SCHEDULE_EXACT_ALARM` (special app access on Android 12+; `AlarmManager.canScheduleExactAlarms`).
- Device admin activation.

**Manifest flags:** `allowBackup=false`, `fullBackupContent=@xml/backup_rules` (empty), `requestLegacyExternalStorage=true`, `networkSecurityConfig` with `cleartextTrafficPermitted=true`, `usesCleartextTraffic` possibly true, `extractNativeLibs` default. `QUERY_ALL_PACKAGES` is declared; app discovery also queries launcher intents.

**Implications:** ScreenZen asks for a very broad permission set to maximize reliability and Halo hardware support. Our app should request only what its features need and explain each in onboarding, because Play policy restricts `QUERY_ALL_PACKAGES`, Accessibility, and `SYSTEM_ALERT_WINDOW` use.

---

## 5. Accessibility service internals (CONFIRMED unless marked)

Class: `com.screenzen.service.MyAccessibilityService` (REA `ev_de7bea6a…`; REA method `ev_85c1c36e…`; JADX in `analysis/jadx/sources/com/screenzen/service/MyAccessibilityService.java`; REA decompile `analysis/decompiled/MyAccessibilityService.onAccessibilityEvent.java`).

- Static state: `f17864O0` = last foreground package, `f17866Q0`, `f17869T0` = service instance.
- Helper accessors: `D()` → `A9.Y` overlay controller, `A()` → `A9.r` Halo overlay, `F()` → `A9.d0` unlock-timer/floating bubble helper, `f17891b0` → `A9.C0031n` event shield, `L()` starts coroutine `k0` → `MyAccessibilityService.s(...)`.
- `onAccessibilityEvent(event)`:
  - Reads `event.getEventType()`.
  - `TYPE_WINDOWS_CHANGED` (0x400000 = 4194304): finds focused `TYPE_APPLICATION` window via `getWindows()`; ignores picture-in-picture; if window is not full-screen (floating / split), logs `FLOATING_FOCUS check pkg=… window=WxH` and applies floating-window check, skipped when audio mode != 0 (call/audio active). This path also updates service heartbeat/watchdog state: `s9.l0.m()` (watchdog heartbeat).
  - `TYPE_WINDOW_STATE_CHANGED` (32): gets `event.getPackageName()`; gets the focused activity class; validates it is a real activity via a cache (`Map`, max 500 entries) of `getActivityInfo`; ignores events from own package; skips while a ScreenZen overlay is active; skips while screen is off (`F().f552f`); launches coroutine `O9.p` (`O9.C0533p`) with the event data → decision + blocking. Also handles Chrome/website checks (`w(str, str2)` logs "Checking blocked site:" then `C9.d`), Shorts/Reels detection using window text/search (keywords such as `chrome_title`, share/favorite strings for Facebook comments, and strings for Shorts/Reels handling – exact match rules are constants in the constructor: 3000, 60, 500, 20, 5, 1500).
  - Other event types trigger watchdog heartbeat updates (`s9.l0.m()`).
- `onAccessibilityEvent` JADX lines: `l0.m()` calls exist on multiple paths; `i.b0` structured log tag emits `DECISION src=a11y pkg=… group="…" result=…` via helper `MyAccessibilityService.J`.
- Accessibility can be killed by the system; watchdog handles it (see [screenzen_blocking_engine.md](screenzen_blocking_engine.md) §6). The app's own text says "App blocking still works" when Accessibility is off → the usage-stats path must be able to block without Accessibility (INFERRED, Medium; strings CONFIRMED, runtime untested).

**Obfuscation limits:** `O9.C0533p.invokeSuspend` and `s9.Z`, `s9.a0` bodies were not decompiled ("Method dump skipped" in JADX). Exact decision algorithm (how the group and rule are chosen) is UNKNOWN; the call chain to `A9.Y.h` and the log formats are CONFIRMED.

---

## 6. Foreground service: AppObserverService (CONFIRMED, Medium-High)

- **Foreground notification** id `1014`: title "ScreenZen Service", text "Watching for blocked apps"; channel id/name "Watching for blocked apps Notification"; `startForeground` called with 3 args (Android 14+ signature with type). Notification importance: low (default). Notification action: open app / stop service (notification actions exist in code; exact set partially readable).
- **onCreate:** creates channel, starts foreground, registers `ScreenReceiver` for `ACTION_USER_PRESENT`, `ACTION_SCREEN_OFF`, `ACTION_SCREEN_ON` (unregistered in `onDestroy`).
- **onStartCommand:** posts a delayed `Runnable` (400 ms) on a handler and returns `1` (START_STICKY). `onDestroy` unregisters receiver.
- **Polling loop:** `e(UsageStatsManager)` (mapping from JADX `AppObserverService.java`):
  - `now = System.currentTimeMillis()`; window start = `lastTs == 0 ? now - 600000 : lastTs - 2000`; calls `usageStatsManager.queryEvents(windowStart, now)`.
  - Iterates `UsageEvents.Event`; tracks `lastTs`; feeds helper `e6.X` to compute the foreground package; logs `POLL foreground=…`.
  - Skips own package (`J0.P` check); a resumed package triggers further check/block logic.
  - The exact loop period is set by the delayed Runnable (400 ms is the start delay; the repeating interval was not recovered: UNKNOWN; likely a handler postDelayed loop around 300–1000 ms).
- **Halo:** same service also registers BLE scan callbacks on Android 12+/31+ (`BLUETOOTH_SCAN` with `neverForLocation`, `BLUETOOTH_CONNECT`), listens for beacons, estimates distance/range state, and triggers Halo overlay `A9.r`. Halo also uses `ACTIVITY_RECOGNITION`, camera (ARCore calibration) and audio recording (diagnostics). No location permission and no UWB permission are declared; UWB use is not confirmed.
- **START_STICKY + boot:** restarted by `BootDeviceReceivers` and `ServiceRestartWorkManager` if killed.

**Implication:** ScreenZen does not rely on a single mechanism. Usage polling is the primary "app opened" detector; Accessibility gives faster/more accurate event signals and website/Shorts detection.

---

## 7. Persistence

**Finding (CONFIRMED, High).** Data is stored locally in Room plus several SharedPreferences files. No evidence of a remote database for blocking rules (Firebase is used for auth/analytics/Halo, not core rule storage — the DB accesses in `A9.Y`/`A9.h` are local DAO calls `D()`, `F()`, etc.).

### 7.1 Room entities and schema (CONFIRMED for fields; table names partly inferred)

`GroupDBModel` (`com/cleanarchitecture/domain/model/GroupDBModel.java`) maps to `GroupTable` via generated `A9.h` (Room DAO impl). Confirmed SQL from `A9.h` UPDATE statement lists columns:
`id, groupName, themeColor, alwaysActive, pauseTime, customPauseTime, unlockTime, customUnlockTime, dailyOpens, customDailyOpens, addExtraPauseTime, addStrictBlock, justBlockTheApp, dailyScreenTimeBlockTime, customDailyScreenTimeBlockTime, quickUnlockTime, coolDownTime, gracePeriodTime, pauseMessagePosition, customMessage, isGroupEnable, groupDisableUntil, totalAppsInGroup, totalSitesInGroup, totalKeywordsInGroup, pauseAlternativeType, pauseAlternativeActive, breathingExerciseTime, replacementAppPackage, customReplacementAppPackage, streakGoal, countOpenType, isStrictBlock, isLimitBlock, lockSettings, lockSettingsType, lockSettingsTime, lockSettingsInterventionType, lockSettingsPasscode, lockBreathingExTime`.

Related entities:
- `SubGroupDBModel`: `id, appName, isWebsite, isKeyword, blockKeywordInDomain, isAppUnlocked, isQuickUnlock, appLockedAt, appUnlockedAt, appUnlockTime` (+ group relation; package name stored in `id` per selection code usage).
- `GroupExerciseScheduleDBModel`: `id, groupId, days: List<Integer>, startHour, startMinute, endHour, endMinute` (time-window rules per group; used for Strict Block / Limit / Break windows).
- `ScheduleTemplateDBModel`: `templateId, templateName, days, startHour, startMinute, endHour, endMinute, scheduleIconPos`.
- `HaloGroupDBModel`, `HaloSubGroupDBModel`, `EventCommitment`, plus others not enumerated.

**UNKNOWN:** Room database file name, schema version, migrations, whether Room DB is encrypted (no SQLCipher dependency was identified), and exact table names except `GroupTable`.

### 7.2 SharedPreferences (CONFIRMED keys from `ScreenZenApplication`)

Default prefs file keys:
`DEFAULT_DARK_MODE`, `DARK_MODE`, `APP_UNLOCK_TIMER_ON_DEFAULT`, `APP_UNLOCK_NOTIFICATION`, `APP_UNLOCK_FLOATING_BUBBLE`, `FIRST_OPEN`, `UNLOCK_BUTTON_LOC` (default "Top"), `LOCK_SETTING_TIME_V2`, `DISABLE_BLOCK_TIME`, `NOTIFICATION_TIME`, `INCREASE_SEC_SCALING`, `RESET_APP_OPEN_TIMING`, `CUSTOM_BLOCK_SITE_REDIRECT_URL` (default `www.google.com`), `EMERGENCY_UNLOCK_PRICE` ("$5 Tip"), `EMERGENCY_UNLOCK_PRODUCT_ID` ("kind_tip_consumable"), `HOME_APP_LIST`, `HOME_APP_COUNT` (4), `LAUNCHER_DATE_TIME_DISPLAY`, `LAUNCHER_SHOW_LOCK_ICON`.

Watchdog prefs `service_watchdog_prefs` (CONFIRMED in `s9.l0`):
`watchdog_enabled_<hash>`, `last_event_heartbeat_<hash>`, `last_service_heartbeat_<hash>`, `alarms_scheduled_<hash>`, `last_notification_shown_<hash>`.

Other prefs files: `app_config_secure`, `app_config_secure_fallback` (secure remote config cache), `diagnostic_playback` (Halo diagnostics).

Diagnostic log file: `filesDir/screenzen_log.txt` with structured lines (`POLL foreground=`, `DECISION src=a11y …`, `UNLOCK proceeding …`, `FLOATING_FOCUS check …`).

---

## 8. Background survival and restart architecture

| Mechanism | Detail | Evidence |
|---|---|---|
| Foreground service | `AppObserverService` START_STICKY, specialUse FGS, persistent notification | manifest + code |
| Accessibility service | Bound by system when enabled; watchdog checks binding; restarted by disabling/enabling | `s9.l0` |
| Alarm watchdog | `s9.l0` schedules AlarmManager alarms using request codes `hash+1001..1004`; status text says intervals 1 / 5 / 10 / 15 min; on fire → `WatchdogReceiver.h()` | `s9/l0.java`, `WatchdogReceiver` (`ev_493c5da7…`) |
| Heartbeats | Accessibility events and service runnable update `last_event_heartbeat_*` / `last_service_heartbeat_*`; missing heartbeat → notification + re-arm | `s9.l0` |
| Pending/watchdog broadcast | `s9.l0` sends `appLockBroadcast` with extra `FROM_WATCH_DOG=true`; receiver `AppLockedBroadcastReceivers` has empty `onReceive` (so it is a decoy/legacy or only used as a signal) | `ev_7725df54…` |
| WorkManager | `ServiceRestartWorkManager` restarts services; `AppConfigRefreshWorker` every 6 h (registered in `ScreenZenApplication`); `DailyPulseWorker`; `NotificationWorker`; `HaloSyncWorker` every 1 h periodic (scheduled from boot receiver) | `com/screenzen/workmanager/*`, manifest |
| Boot | `BootDeviceReceivers` on `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`: checks if AppObserverService is running, starts it; enables watchdog for both services; schedules `HaloSyncWorker` | `ev_38a372c3…` |
| Time changes | Manifest receivers for `TIME_SET` etc. re-evaluate schedules/alarms (INFERRED from receiver names & `TimeChangeReceiver`; exact logic partially readable) | manifest, broadcast classes |
| Battery optimization | Onboarding asks for exemption via `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; settings card "Ignore Battery Optimization" | layout + strings |
| Uninstall protection | Device admin receiver active; empty policy set. Deactivating admin needed before uninstall. | `ev_3d15b037…`, `device_admin_policy.xml` |
| Advanced Protection (Android 16+) | `QUERY_ADVANCED_PROTECTION_MODE` permission; watchdog detects and shows "Paused by Advanced Protection" notification | manifest + strings + `J0.D` |

**OEM / process death (INFERRED):** The alarm watchdog can restart the foreground service when the process is killed by the system, but not after a user force-stop (Android cancels alarms and blocks restart until the user opens the app). Behavior on OEM background killers is UNKNOWN.

---

## 9. Installed-app discovery and launcher integration

Class `F4.b` (`AppListManager`):
- `d()`: `queryIntentActivities(Intent(ACTION_MAIN).addCategory(CATEGORY_LAUNCHER), 131072)` → dedupe by `packageName` → `getApplicationInfo(pkg, 0)` → keep apps with `(flags & 8) == 0` (`FLAG_PERSISTENT` excluded, so preloaded/persistent system apps are filtered). Uses `QUERY_ALL_PACKAGES`.
- `b(pkg)`: app label; `a()`, `e(int)`: list helpers.
- Launcher app list uses `LauncherAppsData(id, appName, packageName, AppBlockedType)` with enum `NotBlocked, Blocked, StrictBlocked`.
- LauncherActivity is enabled separately (manifest `enabled=false`); `LauncherFragment` has "Set as default launcher" action. Exact enabling code path UNKNOWN.

---

## 10. Third-party libraries (CONFIRMED via manifest/dex string scan)

| Area | Library |
|---|---|
| UI | AndroidX AppCompat, Material Components, ConstraintLayout, ViewPager2, RecyclerView, Fragment/Navigation, SplashScreen, Lottie? (no direct evidence; skip), PhotoView? |
| Compose | Not used for the main UI (XML layouts); some Compose runtime classes present in dependency graph (UNKNOWN if screens use it; layouts indicate XML). |
| DI | Koin (`Rb.a`, `org.koin`) |
| Async | Kotlin Coroutines, WorkManager, AndroidX Lifecycle |
| DB | Room (`androidx.room` generated DAOs in `H4/*`, `A9.h`) |
| Preferences | AndroidX Preference? (settings use custom layout) / SharedPreferences |
| Network | Retrofit/OkHttp (from strings; Retrofit/OkHttp error classes), Firebase SDKs, Ktor? |
| Firebase | Auth, Firestore, Storage, Functions, Messaging, Analytics, Crashlytics, Remote Config, App Check, Installations, Performance (UNKNOWN subset enabled; classes present) |
| Payments | Google Play Billing 8.0.0 (`com.android.billingclient`) |
| Analytics | OpenPanel self-hosted (privacy policy), Firebase Analytics, Crashlytics, BugLife (`com.buglife.sdk` in dex) |
| Media/camera | CameraX, ExoPlayer/Media3 (screen recording, playback), Glide, CanHub Cropper, ARCore |
| Halo hardware | Nordic BLE scanner library (`no.nordicsemi.android.support.v18.scanner` etc.), Android UWB (`androidx.core.uwb` / `android.uwb`), sensors |
| Misc | Gson? (org.json), Material DateTimePicker? (time pickers custom), ML Kit? (not confirmed) |

Full dependency versions in `analysis/rea/package.json` / dex string scan (`analysis/` artifacts); the Gradle files are not in the APK.

---

## 11. Logging and observability

- Structured local log via helper `i.b0` (tag + message pairs) to `screenzen_log.txt`: `POLL foreground=`, `DECISION src=a11y pkg=… group="…" result=…`, `UNLOCK proceeding … quickUnlock=`, `FLOATING_FOCUS check …`, `CHECK_APP …`, `Overlay remove failed`, `Block screen failed to show: …`, `Checking blocked site:`, `SERVICE_STATE …`, `WATCHDOG …`.
- Analytics events (OpenPanel/Firebase): e.g., "Pause Did Not Unlock App", "UNLOCK_APP", permission events (`APP_USAGE_PERMISSION_SUCCESS`, etc.).
- The "ScreenZen stopped working" diagnostics category in Settings reads watchdog/service state and offers fixes.

**Implication for us:** a local debug log plus a visible health/diagnostics screen is valuable for an app whose core function depends on special permissions. Keep one.

---

## 12. Architecture implications for our app

1. **Reuse the dual-detector pattern, simplified:** `UsageStatsManager.queryEvents` polling as the reliable baseline + optional `AccessibilityService` for faster events. Do not require Accessibility for basic blocking.
2. **Isolate the overlay controller** as a single object with explicit state (`IDLE/SHOWING/UNLOCKED`), guard flags, and timeout cleanup. ScreenZen's `A9.Y` shows the complexity needed (theming, reasons, promo, countdown, receiver cleanup).
3. **Add a session layer**: `SessionRepository` (active session, tag ID, start/end, blocked package snapshot) checked by the detector before any block. ScreenZen has no such layer; we must add it.
4. **Persistence:** Room for entities + DataStore/SharedPreferences for settings; schema export for migrations.
5. **Reliability:** FGS specialUse + START_STICKY, boot receiver, WorkManager for periodic evaluation, alarm watchdog for the service, battery-optimization prompt, uninstall protection optional.
6. **NFC is new:** reader-mode NFC in the foreground activity/service that writes/reads a signed tag payload; screen-on requirement; tag ID storage in Room.
7. **Dependency choices:** prefer Hilt (or Koin if matching ScreenZen), Compose UI (our stack requirement) and a thin platform layer; avoid Firebase/BLE/ARCore/Billing for the MVP.
