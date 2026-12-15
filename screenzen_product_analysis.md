# ScreenZen — Product Analysis

Version analysed: `com.screenzen` 2.9.7 (versionCode 198)
Analysis date: 2026-12-15
Method: static analysis of the public APK (REA + JADX + apktool) and public store/policy pages. No device, emulator, or runtime test was available. See [screenzen_unknowns.md](screenzen_unknowns.md).

Evidence labels used in all documents:

- **CONFIRMED** — directly supported by inspected artifact, manifest, resource, decompiled code, or a public statement cited here.
- **INFERRED** — strongly suggested by the evidence, but not directly observed.
- **UNKNOWN** — cannot be established with current access.

---

## 1. What ScreenZen is

**Finding (CONFIRMED, High).** ScreenZen is a free, donation-supported screen-time app for iOS, Android, macOS and Windows. On Android it blocks distracting apps, websites, and short-form video features (Reels, Shorts, Spotlight, Stories). It uses friction (pause/wait screens, daily open limits, scheduled strict blocks) instead of hard walls only.

Evidence:
- Package identity: `com.screenzen`, label ScreenZen, minSdk 26, targetSdk 37 (REA `inspect_android_package`, evidence `ev_a97ddb4b…`).
- Play Store listing description: "Delay opening, interrupt scrolling, block apps and websites, reduce screen time"; "ScreenZen uses Accessibility permissions to block websites."
- Official privacy policy (`https://screenzen.co/policies/privacy-policy`, last updated 5 Nov 2026): "On Android, ScreenZen uses the Accessibility service to block apps, websites, Shorts and Reels, and to protect your settings."
- Developer: SCREENZEN LLC (Play Store listing).

Implication: the product is a multi-strategy friction/blocking system, not a single "lock app" switch. Our NFC app should borrow the *interaction model*, not the whole product surface.

---

## 2. Core concepts in the product (as evidenced in the app)

| Concept | What it is | Evidence | Confidence |
|---|---|---|---|
| **App group** | A named set of apps, websites and keywords with its own blocking rules | `GroupTable` schema, `GroupDBModel`, `fragment_group.xml`, "No blocking app groups available" string | CONFIRMED |
| **Limit mode** | Daily open count and/or daily screen-time budget per app group, with a pause before opening | `isLimitBlock`, `dailyOpens`, `dailyScreenTimeBlockTime`, `group_daily_limit_layout.xml`, strings `string_limit`, `string_limit_and_block` | CONFIRMED |
| **Strict block** | Fully block access during scheduled time windows | `isStrictBlock`, `GroupExerciseScheduleDBModel`, `group_strict_schedule_layout.xml`, string "Fully block access during scheduled times" | CONFIRMED |
| **Break** | A scheduled window that pauses limits/blocks | `group_time_window_selection_layout.xml` ("Break — Pause limits or blocks") | CONFIRMED |
| **Pause (the "block screen")** | A full-screen overlay shown before a restricted app opens. It shows a message ("Is this important?"), a countdown, and an Unlock button | `overlay_layout.xml`, `A9.Y`, `A9.T` | CONFIRMED |
| **Pause alternatives** | Optional friction before unlock: breathing exercise, math problem, typed reason, replacement app | `A9.N`, `BreathingActivity`, `MathProblemActivity`, `IntentionalReasonActivity`, `ReplacementAppActivity`, strings `breathing_alternative_def`, `math_problem_alternative_def` | CONFIRMED |
| **Quick Unlock** | A shorter unlock session that counts as 0.5 of an open | string `string_info_quick_unlock`, `quickUnlockTime` column, `isQuickUnlock` field | CONFIRMED |
| **Cooldown** | Time after an app locks before it can be unlocked again | string `string_info_cooldown`, `coolDownTime` column, `appLockedAt` field | CONFIRMED |
| **Grace period** | Screen time allowed before the pause is enforced; opens are not counted during it | string `string_info_grace_period`, `gracePeriodTime` column | CONFIRMED |
| **Theming** | Custom color / image for the block screen | `ThemeColor`, `GroupThemingBottomSheet`, strings `string_custom_block_screen` | CONFIRMED |
| **Lock settings** | Optional protection of ScreenZen's own settings with passcode, time lock, uninstall lock | `GroupCustomizeLockBottomSheet`, strings `string_lock_screezen_s_settings`, `string_prevent_app_uninstall`, `string_prevent_time_change` | CONFIRMED |
| **Emergency Unlock** | A paid/tipping unlock path for locked settings | strings `string_emergency_unlock`, `EMERGENCY_UNLOCK_PRODUCT_ID = kind_tip_consumable`, `EMERGENCY_UNLOCK_PRICE = $5 Tip` | CONFIRMED |
| **Streaks** | Daily streak goal and best streak, shown on the pause screen | `rvStreakGoal`, `tvCurrentStreaks`, `tvBestStreaks`, `streakGoal` column | CONFIRMED |
| **Halo** | A separate physical Bluetooth LE companion device that blocks apps inside/outside a location radius | `AppObserverService` BLE scan, `HaloGroupTable`, `A9.r` ("Blocked by Halo"), `halo_*` layouts, privacy policy | CONFIRMED (Bluetooth LE; UWB not evidenced in manifest) |
| **Event / Unplug** | Time-boxed commitment that blocks all apps except an allowlist | `A9.C0031n` (event shield), `EventCommitment`, `event_*` strings | CONFIRMED |
| **Custom Launcher** | Optional launcher that hides strictly blocked apps and shows lock/pause icons | `LauncherActivity` (HOME category), `fragment_launcher.xml`, `string_launcher_intro_desc_*` | CONFIRMED |
| **NFC** | Only an NDEF deep link to `https://halo.screenzen.co/s*` into `SplashActivity`; no NFC permission, no session toggling | `AndroidManifest.xml` intent filter; no `android.permission.NFC` | CONFIRMED |

**Key product observation (CONFIRMED, High).** ScreenZen's "session" is not a user-started stopwatch. Blocking is rule-driven and always-on (a group is enabled, with schedules, limits, cooldowns, and pause time). The only time-boxed "hard" modes are scheduled strict blocks, Event commitments, and Halo range. There is no user action like "tap a tag to start a 45-minute session". Our NFC toggle is therefore a genuinely different product mechanic. See [screenzen_session_management.md](screenzen_session_management.md).

---

## 3. User journeys

### 3.1 First-run / onboarding

1. **Splash** (`SplashActivity`): launcher entry and deep-link handler (`halo.screenzen.co`, `screenzen.co/app`, `links.screenzen.co/reset`, `screenzen://reset`, NFC NDEF).
2. **Intro** (`OnBoardingActivity` + `IntroFragment`): intro pages, then "Next" / "Get Started".
3. **Permissions** (`PermissionRequestActivity`): four cards shown on one screen:
   - **Usage access** — "Access App Usage Data" — required "to detect when a distracting app is opened to block it. Also used to track screen time."
   - **Display over other apps** — "Required to display a block screen over your distracting apps."
   - **Accessibility Service** — "Required to access website usage and provide more reliable app blocking." Has Allow / Not Now (Not Now is hidden in layout by default; visibility is set at runtime).
   - **Ignore battery optimization** — "Required for ScreenZen to block apps without being disabled."
   - Each card opens the matching system Settings screen (or the app's details page) and detects on return (`onResume`) whether the permission was granted.
4. **Main app** with the Apps tab and an empty group list; "Add group".
5. Optional: Halo sign-in and setup, notifications permission, launcher setup.

Evidence: `activity_permission_request.xml`, `PermissionRequestActivity.java` (single-class JADX output in `analysis/jadx_extra/`), strings `usage_permission_message`, `display_overlay_permission_message`, `accessibility_summary`, `battery_permission`.

### 3.2 Create an app group (core journey)

1. **Apps tab → Add group**: choose apps/websites/keywords (`bottom_menu_app_selection.xml`: tabs Apps / Websites / Keywords, search, Select All, Done/Cancel).
2. **Blocking mode** (`group_block_mode_layout.xml`): "How do you want to manage these apps?" →
   - **Limit** — "Set daily screen time limits with mindful pauses"
   - **Strict block** — "Fully block access during scheduled times"
3. **Configure the chosen mode**:
   - Limit: daily opens (count), time per open, daily screen time, strict block after daily goal, quick session length, grace period, cooldown, add extra pause time per open.
   - Strict block: choose preset (Bedtime 10pm–7am, Workday 9am–5pm, Custom), pick days (Mon–Sun), start and end time.
   - Add time windows: Strict block / Limit / Break (`group_time_window_selection_layout.xml`).
4. **Before unlock** (`group_unlock_layout.xml`): pause time, pause message, pause alternatives (breathing / math / intentional reason / replacement app), quick unlock.
5. **Customize lock** (`group_customize_lock_layout.xml`): lock settings (passcode, time), lock time changes, lock app uninstalls, emergency unlock option. Applies across all app groups.
6. **Theming**: block screen color and image, preview.
7. **Done**: "You completed the setup! Now switch out of ScreenZen and open %s" (`bottom_successful_setup.xml`).

### 3.3 Daily use

- User opens a restricted app → full-screen ScreenZen pause overlay appears.
- Overlay shows a message, remaining opens info/streak, and a countdown.
- **Don't unlock** → overlay closes and the device goes to the Home screen (HOME intent).
- **Unlock** becomes enabled after the pause countdown → user may need to complete the configured alternative → app is opened with a time-limited unlock window.
- If the unlock window or daily budget expires, the app locks again.
- No opens left → "No more opens until %s".

Evidence: `A9/Y.java`, `A9/T.java`, `A9/N.java`, `A9/Y.java` method `c()` (HOME intent), `overlay_layout.xml`.

### 3.4 Block screen without an app open (settings / group management)

Main bottom navigation has five tabs (`res/menu/navigation_menu.xml`):

| Tab | Fragment | Purpose |
|---|---|---|
| Apps | `GroupFragment` | List groups, add/edit group, event banner, emergency unlock option |
| Options | `SettingsFragment` | Global settings (permissions, notifications, floating timer, dark mode, lock settings, etc.) |
| Halo | `HaloFragment` | Companion device setup/members |
| Launcher | `LauncherFragment` | Custom launcher settings |
| More | `MoreFragment` | Share, rate, FAQ, report a bug, privacy, tip jar, "Screentime Blocked Apps", support, beta test |

### 3.5 Other journeys (documented, out of scope for our MVP)

- **Halo**: sign in, pair BLE device, define room radius, choose apps blocked inside/outside, transition time, streaks, group members.
- **Event / Unplug**: join a time-boxed event; all apps except an allowlist are blocked until the event ends.
- **Screen time**: `ProgressFragment` / `ScreenTimeActivity` show daily and weekly usage of apps in groups.
- **Launcher**: set ScreenZen as default HOME; hide strictly blocked apps; show lock/pause icons.
- **Tips / billing**: Google Play Billing 8.0.0, tip products, "lifetime access" perk, Emergency Unlock product.
- **Bug report / feedback**: `BugReportBottomSheet`, screen recording, log file.

---

## 4. Notable product decisions and strings

| Area | Evidence (string or code) | Meaning |
|---|---|---|
| Default pause message | `Is this important?` in `overlay_layout.xml` | Signature friction prompt |
| Pause message is configurable | `getPauseMessagePosition()` selects from a list, or `getCustomMessage()` | User picks a prompt or writes one |
| Pause alternatives | Breathing ("Box breathing exercise before unlocking app"), Math ("Math problems of varying difficulty"), Reason ("Why are you opening?"), Replacement app | Multi-modal friction |
| Strict close | Overlay back key is intercepted; "Don't unlock" sends HOME | User cannot simply press Back to bypass |
| Website blocking | Supported browsers, keyword matching in URL, redirect page (default `www.google.com`) | Separate from app blocking |
| Shorts/Reels blocking | Presence of specific UI nodes/texts in Instagram, YouTube, Snapchat, Facebook | Requires Accessibility; special-cased |
| Uninstall protection | Device admin receiver (`DeviceAdminService`) + `REQUEST_DELETE_PACKAGES` | Slows removal of ScreenZen |
| Time-change protection | "Lock time change" feature | Prevents clock workaround |
| Emergency settings unlock | Tipping trigger `kind_tip_consumable`, price label "$5 Tip" | Paid escape hatch for locked settings |
| Analytics | Self-hosted OpenPanel (privacy policy), local log file `screenzen_log.txt` | Product telemetry, no PII per policy |
| Take a break | "Take a break for 1 hour", "Take a break until tomorrow" | Temporary disable of a group's rules |

---

## 5. Product implications for our NFC app locker

1. **Adopt the pause interaction model.** Full-screen overlay, configurable prompt, short enforced wait, deliberate Unlock, clear "Don't unlock" path to Home. It fits a focus session product.
2. **Do not copy the whole ScreenZen surface.** Halo (BLE/AR), events, social accountability, launcher, tipping, website/Shorts blocking are large features. They are not needed for an NFC-first MVP.
3. **NFC changes the session model.** ScreenZen's rules are persistent. Our product needs an explicit session state (started by a tag, ended by a tag or timer), so blocking must be conditional on an active session.
4. **Keep the data model simple at first.** One "focus session" with a set of blocked packages, a start time, an optional end time, and a tag ID. Add groups, schedules and limits later.
5. **Copy the reliability posture, not the feature list.** Foreground service, watchdog, boot receiver, battery exemption prompt, overlay + usage access are the minimum to be trusted as an app locker.

---

## 6. Sources

- APK (v2.9.7 XAPK) downloaded from APKPure mirror via `apkeep` (version pin `com.screenzen@2.9.7`). SHA-256: XAPK `62bcd2f89cac4323000dd4f3a9114386b10930ff632c79f36f922d76c188ac66`, base APK `b303942ed7f1e4a79f60710376c1cbb86222192ad6fc56ee3d4cec78e4e69362`. Signature was not verified by REA (`signature_verification: not_performed`). The mirror may differ from the Play build.
- REA `inspect_android_package` — evidence `ev_a97ddb4b302b51bf970442f465d438349796defc7c36c80501e1b8399ebf5a48`.
- REA `decode_android_resources` — evidence `ev_5d3d54338f86658d1651126a2499f203f2ec9c3140a6720e2c05b38c8502de12`.
- ScreenZen Play Store listing: https://play.google.com/store/apps/details?id=com.screenzen
- ScreenZen privacy policy: https://screenzen.co/policies/privacy-policy
- ScreenZen home page: https://screenzen.co/
- Third-party context (not primary evidence): Fresh reviews and guides; used only to confirm public positioning.

Artifact copies and decoded data are in `apk/` and `analysis/`. Processed strings: `analysis/rea/strings_all.txt`. Manifest: `analysis/rea/AndroidManifest.xml`.
