# ScreenZen — UI Inventory

Version analysed: `com.screenzen` 2.9.7 (198). Analysis date: 2026-12-15.

**Limits of this inventory.** This is a *static* inventory from decoded layouts, strings, the manifest, and decompiled code. No emulator or device was available, so **no runtime screenshots or live interaction tests were made**. Layout hierarchy, IDs and text strings are CONFIRMED from resources. Behaviour attached to buttons is CONFIRMED only where the click handler was found in decompiled code; otherwise it is marked INFERRED/UNKNOWN.

Related files:
- Decoded resources: `apk/decoded/res/` (372+ layouts, 1272 strings in `analysis/rea/strings_all.txt`).
- Evidence: `ev_5d3d5433…` (resources), `ev_a97ddb4b…` (package/manifest).

---

## 0. Navigation map

```
SplashActivity (launcher, deep links)
 ├─ OnBoardingActivity → IntroFragment
 ├─ PermissionRequestActivity
 └─ MainActivity (singleTask, nav host + 5-tab bottom nav)
      ├─ Apps        → GroupFragment        → item_grouplist_layout (group rows)
      │                 ├─ app selection bottom sheet (bottom_menu_app_selection)
      │                 ├─ group block mode (group_block_mode_layout)
      │                 ├─ limit config (group_daily_limit_layout, group_customize_daily_limit_layout)
      │                 ├─ strict schedule (group_strict_schedule_layout, group_time_window_selection_layout)
      │                 ├─ unlock config (group_unlock_layout, group_customize_unlock_layout)
      │                 ├─ lock config (group_customize_lock_layout)
      │                 └─ theming (group_theming_layout)
      ├─ Options     → SettingsFragment
      ├─ Halo        → HaloFragment          (Halo onboarding / device flows)
      ├─ Launcher    → LauncherFragment
      └─ More        → MoreFragment
─────────────── overlays (not in nav graph) ───────────────
  App pause overlay: WindowManager view (overlay_layout)      [A9.Y]
  Event shield overlay: WindowManager view                    [A9.C0031n, layout reused]
  Halo shield overlay: WindowManager view                     [A9.r, overlay_layout]
  IntentionalReasonActivity  (typed reason unlock)
  MathProblemActivity        (math problem unlock)
  BreathingActivity          (breathing unlock)
  ReplacementAppActivity     (open other app unlock)
```

Manifest declarations (CONFIRMED, `analysis/rea/AndroidManifest.xml`):
- `SplashActivity` — exported; MAIN/LAUNCHER; VIEW `https://halo.screenzen.co/s*`, VIEW `https://screenzen.co/app`, VIEW `https://links.screenzen.co/reset`, VIEW `screenzen://reset`, NFC NDEF_DISCOVERED `https://halo.screenzen.co/s*`.
- `MainActivity` — not exported, `singleTask`, portrait.
- `PermissionRequestActivity`, `OnBoardingActivity`, `HaloPermissionRequestActivity` — not exported, portrait.
- `LauncherActivity` — exported, `enabled=false` in manifest, HOME + DEFAULT categories.
- Overlay activities `MathProblemActivity`, `IntentionalReasonActivity`, `ReplacementAppActivity`, `BreathingActivity` — not exported, portrait.
- `ScreenTimeActivity` — not exported.

---

## 1. SplashActivity

- **Purpose:** cold start routing, deep links, Halo/NFC/deep-link entry (`analysis/jadx_extra/.../SplashActivity.java`, theme `SplashTheme`).
- **UI:** `activity_splash.xml` (splash screen; no user-facing strings found in layout).
- **Navigation:** to onboarding (first launch) or `MainActivity`. Deep-link extras (`haloId`) are forwarded.
- **States/edge cases:** reset deep link `screenzen://reset` / `links.screenzen.co/reset` exists (reset flow). Exact behaviour: UNKNOWN.
- **Confidence:** route existence CONFIRMED; internal logic partially UNKNOWN (decompilation of `SplashActivity` failed, exit=1).

---

## 2. OnBoardingActivity / IntroFragment

- **Purpose:** first-run intro.
- **UI:** `activity_on_boarding.xml` (single "Next" text), `fragment_intro.xml` (shows app name). `IntroFragment` has 62 lines.
- **Buttons:** "Next" text (`string_next`).
- **Navigation:** intro pages → permission screen → main.
- **Empty/loading/error states:** none observed in resources.
- **Evidence:** layout XML, class names; exact page contents UNKNOWN (only a few intro layouts exist; much of onboarding content is likely code-driven).

---

## 3. PermissionRequestActivity (permission onboarding)

Layout: `activity_permission_request.xml`. Root: `ConstraintLayout` → `ScrollView(@id/parentConstrainLayout)` → inner `ConstraintLayout`.

Top to bottom (all CONFIRMED from layout):

| Order | Element (id) | Text / resource | Action |
|---|---|---|---|
| 1 | `ImageView @id/ivPermissionGraphics` | drawable `screenzendarktransparent` | decorative |
| 2 | `TextView @id/tvPermissionMissing` | `string_no_permission_missing` = "%s Permission Missing" | title |
| 3 | `TextView @id/tvPermissionReqDesc` | `string_permission_info` | privacy/reason text |
| 4 | Card `cvUsageAccess` | title "Access App Usage Data"; desc `usage_permission_message`; button `btnGrantPermissionAppUsage` "Grant Permission" | opens usage-access settings |
| 5 | Card `cvDrawOverlay` | title `display_over_other_apps`; desc `display_overlay_permission_message`; button `btnGrantPermissionDisplayOverlay` | opens overlay permission settings |
| 6 | Card `cvAccessibilityPermission` | title "Accessibility Service"; desc `accessibility_summary` (= "Required to access website usage and provide more reliable app blocking."); buttons `btnNotNowAccessibilityPermission` ("Not Now", initially `gone`) and `btnGrantAccessibilityPermission` ("Allow") | opens accessibility settings |
| 7 | Card `cvBatteryOptimization` | title "Ignore Battery Optimization"; desc `battery_permission` (= "Required for ScreenZen to block apps without being disabled."); button `btnGrantPermissionBatteryOptimization` | battery optimization exemption |

Behaviour (CONFIRMED from `PermissionRequestActivity.java`):
- Button handlers start system intents. Observed: `android.settings.USAGE_ACCESS_SETTINGS`; `android.settings.action.MANAGE_OVERLAY_PERMISSION` with `package:<pkg>`; app details intent with `package:<pkg>`; MIUI-specific overlay editor intent (`miui.intent.action.APP_PERM_EDITOR`, class `com.miui.securitycenter/...PermissionsEditorActivity`) with fallback to the standard overlay intent.
- Toast: "Find ScreenZen in list and allow the permission".
- `onResume` re-checks permissions; `onSaveInstanceState` booleans (usage, overlay, accessibility, battery) trigger analytics events and delayed re-checks.
- When all permissions are present → `MainActivity` ("FINISHED_PERMISSION_REQUEST").
- Accessibility can be skipped ("Not Now"); the app still runs app blocking (see [screenzen_blocking_engine.md](screenzen_blocking_engine.md)).
- Portrait only. No loading spinner; permission state is refreshed on resume.

---

## 4. MainActivity (host)

- Layout: `activity_main.xml` — `NavHostFragment @id/activity_main_nav_host_fragment` + `BottomNavigationView @id/activity_main_bottom_navigation_view`.
- Menu: `res/menu/navigation_menu.xml`:

| Menu id | Title string | Fragment class |
|---|---|---|
| `homeFragment` | `string_apps` = "Apps" | `com.screenzen.ui.fragment.home.GroupFragment` |
| `settingFragment` | `string_options` = "Options" | `com.screenzen.ui.fragment.settings.SettingsFragment` |
| `haloFragment` | `string_halo` | `com.screenzen.ui.fragment.halo.HaloFragment` |
| `launcherFragment` | `string_launcher` = "Launcher" | `com.screenzen.ui.fragment.launcher.LauncherFragment` |
| `moreFragment` | `more` | `com.screenzen.ui.fragment.more.MoreFragment` |

- MainActivity is 990 lines. It hosts navigation, snackbars, version/feature checks, and launches Halo flows when a `haloId` extra is present. Portrait, `adjustResize`.

---

## 5. Apps tab — GroupFragment (group list)

Layout: `fragment_group.xml`; row: `item_grouplist_layout.xml`.

Elements (layout IDs, CONFIRMED):
- `rvGroupList` — RecyclerView of groups.
- `btnAddGroup`, `btnAddGroupSecond` — add a group (one for empty state, one for list state).
- `llWarningLayout` — warning banner.
- `btnEmergencyUnlockOption`, `tvDisableTimer`, `passcodeLayout` — emergency unlock/timer/passcode UI.
- Event promo/joined cards: `cardEventJoined`, `cvEventPromo`, `cvEventFinished`, `joinedProgress`, `promoProgress`, `btnEventEditSettings`, `btnEventLeave`, `btnEventFinishedDonate`, `btnUnlockLifetime`.
- Row (`item_grouplist_layout.xml`): `tvGroupName`, `ivGroupStatus`, `tvGroupActiveStatus`, `tvGroupStreak`, `blockItemsLayout` (app/site/keyword counts: `tvMoreAppCount`, `appIconsContainer`, `ivSite`, `tvSiteCount`, `ivKeyWords`, `tvKeywordCount`, `tvNoBlockedData`, `tvBlockExceptLabel` = "Block all except"), `countBackground`, `cvCustomizeLimitSettings`, `btnDelete`.

Empty state text: "No blocking app groups available. Create one to manage restrictions." (`string_no_group_found`).

Disabled-group banner texts (CONFIRMED strings): "App group is disabled. Re-enable to turn limits and blocks back on."; "App group is disabled until %s. Re-enable to turn limits and blocks back on."

---

## 6. App selection bottom sheet

Layout: `bottom_menu_app_selection.xml` (modal sheet).

- Tabs: `btnApps`, `btnSites`, `btnKeywords`; content containers `appsLayout`, `sitesLayout`, `keywordsLayout`.
- Apps tab: `svAppSearch` / search field, `cbSelectAllAps` ("select all"), `rvInstalledApps` (list with icons, checkboxes), `loader` (ProgressBar) for loading state.
- Sites tab: `etSitesSearch`, `cbSelectAllSites`, `rvSites`, `btnAddSite`, `tvSupportedBrowsers`.
- Keywords tab: `etKeywordSearch`, `rvKeywords`, `btnAddKeyword`, `spKeywordBlockType`, `tvKeywordInfo`.
- Actions: `btnDone`, `btnCancel`.
- Row layout: `item_app_icon_select_layout.xml` (icon + name + check).
- Strings: `string_app_select_title` "Select your distracting apps/sites"; `string_more_app_warning` "You've selected a lot of apps! It's best to start with just a few and then add more later."; `string_app_not_shown` "Is your app not shown above?/nSwitch out of ScreenZen and open the app from your home screen."; `string_websites`, `string_keywords`.

Validation: maximum app selection: `string_selected_apps` = "Selected: %1$d/5" suggests a limit of 5 for some flow (UNKNOWN whether the main picker enforces it). Duplicate prevention is implied by checkboxes; behaviour for already-selected apps is UNKNOWN.

---

## 7. Group creation — Blocking mode

Layout: `group_block_mode_layout.xml`.

- Title: "How do you want to manage these apps?"
- Card `cvLimit`: "Limit" — "Set daily screen time limits with mindful pauses".
- Card `cvStrictBlock`: "Strict block" — "Fully block access during scheduled times".
- `ivCheck` / `ivCheckBlock` — selection state.
- `btnContinue` — "Next".

---

## 8. Group creation — Limit configuration

Layouts: `group_daily_limit_layout.xml`, `group_daily_limit_onboard_layout.xml`, `group_customize_daily_limit_layout.xml`, `item_daily_screentime_goal_layout.xml`, `bottom_daily_open_goal_selection_sheet.xml`.

- `group_daily_limit_layout.xml`: daily opens selector (`spDailyOpens`, `tvDailyOpenLabel`, `tvDailyLimitLabel`, `tvDailyLimitDesc`), session length (`spSessionLengthLabel`, `tvSessionLengthLabel`, `dividerSessionLength`), time per app, time calculation text (`tvTimeCalculation`, `tvTimeForApps`), strict block after daily goal (`spBlockAfterLabel`, `tvBlockAfterLabel`, `spBlockAt`, `tvBlockAtValue`), customize limit row (`cvCustomizeLimit`, `ivCustomizeLimit`, `tvCustomizeLimitLabel`), blocked items summary (`blockItemsLayout`, `cvBlockItemsLayout`), `btnSave`, `btnClose`, `ivCustomizeArrow` (link to advanced sheet).
- `group_customize_daily_limit_layout.xml` ("Customize limit"): spinners `spGracePeriod` ("Pause grace period"), `spQuickSession` ("Quick session length"), `spTrackDailyLimit` ("Track daily limit") with info texts `info_grace_period`, `info_quick_unlock`, `info_count_opens`; `btnDone`, `btnBack`, `btnClose`.
- Strings: `string_info_grace_period`, `string_info_quick_unlock`, `string_info_cooldown`, `string_customize_blocking_behaviour`, `string_daily_goal`, `string_daily_strict_limit`, `string_add_limit`, `string_interrupt_excessive_scrolling`.

Validation: spinners constrain input; custom values UNKNOWN.

---

## 9. Group creation — Strict block / schedule

Layouts: `group_strict_schedule_layout.xml`, `group_time_window_selection_layout.xml`, `item_group_schedule_layout.xml`, `item_group_schedule_layout_old.xml`, `item_bottom_keywords.xml`, `item_bottom_websites.xml`, `item_group_simple_layout.xml`.

- `group_strict_schedule_layout.xml`: presets `cvBedtime` ("10pm - 7am"), `cvWorkDay` ("9am - 5pm"), `cvCustomTime`; days `llDays` with `tvMonday` … `tvSunday`; start/end (`cvStartTime` / `tvStartTimeValue` "8:00 AM", `cvEndTime` / `tvEndTimeValue`), `scheduleView`, `btnContinue`.
- `group_time_window_selection_layout.xml`: header `string_add_time_window`; options `cvStrictBlock` ("Strict block — Fully block apps"), `cvLimit` ("Limit — Reduce screen time"), `cvBreak` ("Break — Pause limits or blocks"), with dots/arrows.
- Schedule model (from code): `GroupExerciseScheduleDBModel` fields `id`, `groupId`, `days` (List<Integer>), `startHour`, `startMinute`, `endHour`, `endMinute`. Templates: `ScheduleTemplateDBModel` (`templateId`, `templateName`, `days`, `startHour`, `startMinute`, `endHour`, `endMinute`, `scheduleIconPos`).
- Strings: `string_schedules` = "🗓️ Schedules", `string_schedule`, `string_start_time`, `string_end_time`, `string_custom_time`, `string_work_day`.

---

## 10. Group creation — Unlock behaviour (pause screen config)

Layouts: `group_unlock_layout.xml`, `group_customize_unlock_layout.xml`, `group_before_unlock_onboard_layout.xml`, `group_lock_confirmation_layout.xml`.

- Pause time, pause message (`pause_time_nbefore_unlock`, `pause_message`), pause alternatives: `breathing_alternative_def` ("Box breathing exercise before unlocking app."), `math_problem_alternative_def`, `string_breathing_exercise` = "🧘 Breathing Exercise", `string_intentional_reason` (reason unlock), `string_select_replacement_app` ("Select Replacement App").
- `group_customize_unlock_layout.xml`: `info_cooldown` ("Time after an app locks before you can unlock it again."), `info_increase_sec_scaling` (pause time grows per open — `add_extra_pause_time`), "Done".
- Strings: `add_1s_of_pause_ntime_for_each_daily_nopen` = "Add %ss of Pause Time for each Daily Open:", `breathing_times`, `string_quick_unlock` ("Quick Unlock:"), `string_info_quick_unlock`.

---

## 11. Group creation — Customize lock

Layout: `group_customize_lock_layout.xml`.

- Title: "Customize lock settings"; subtitle: "Choose how to prevent workarounds, this applies across all app groups".
- `swLockUninstalls` — "Lock app uninstalls" (`info_prevent_app_uninstall`).
- `swLockTimeChanges` — "Lock time changes" (`info_lock_time_change`).
- `cvEmergencyUnlock` — "Emergency unlock" with spinner `spEmergencyUnlock` (`info_emergency_unlock`).
- `swLockSettings` etc. live in Settings (see below).
- `btnDone`.

---

## 12. Group creation — Theming and success

- `group_theming_layout.xml`, `group_theming_layout.xml` (in code `GroupThemingBottomSheet`), `bottom_sheet_confirm.xml`, `custom_dialog.xml`: block screen color and image (`string_block_screen_color`, `string_block_screen_image`, `string_theme_desc` "Customize your block screen", `string_theme_preview` "Block screen preview", `string_info_block_screen_color` "Color theme of the block screen. Requires tipping.").
- `bottom_successful_setup.xml`: "You completed the setup!" + "Now switch out of ScreenZen and open %1$s".
- `bottom_sheet_confirm.xml` (`ConfirmBottomSheet`): generic confirm/cancel.

---

## 13. The Block Overlay (pause screen) — most important UI

**Type:** not an Activity. A view inflated from `overlay_layout.xml` and added to `WindowManager` with `TYPE_APPLICATION_OVERLAY` (2038), `dimAmount = 1.0`, focusable, intercepts Back (`A9/Y.java` method `h`, `ViewOnKeyListenerC0033p`). Evidence: `A9/Y.java`, `A9/r.java`, layout `apk/decoded/res/layout/overlay_layout.xml`.

Layout elements (CONFIRMED from `overlay_layout.xml`):

| ID | Default text | Role |
|---|---|---|
| `overlayBackground` / root container | — | full-screen background |
| `innerLayout` | — | content column |
| `ivAppLogoImage` | ScreenZen logo or custom image | branding/theming |
| `tvBlockAppsMessage` | "Is this important?" | main prompt (or custom message / pause message list item) |
| `btnTop` | "Unlock" (after countdown: `string_unlock` = "Open for %s") | primary action; disabled until countdown ends (INFERRED from `A9.T.onFinish` enabling it) |
| `tvBottom` | "Don't unlock." (`@string/don_t_unlock`) | secondary action → HOME |
| `ivCloseOverlay` | — | close icon (in layout; specific handler UNKNOWN) |
| `tvAppOpens` + `rvAppOpens` | "app opens ( not implemented yet ): 0/5" (template text; runtime fills remaining opens) | daily-opens counter |
| `rvStreakGoal` / `tvCurrentStreaks` / `tvBestStreaks` | "Streak: 0 day" / "Best: 1 day" | streak info |
| `tvOnCooldown` | `string_no_more_unlock` = "No more opens until %s" | cooldown / no-opens message |
| `tvBreathingLabel` | "🧘 Breathing Exercise" (`string_breathing_exercise`) | opens BreathingActivity (if configured) |
| `tvSchedulesLabel` | "🗓️ Schedules" (`string_schedules`) | shown when block reason is schedule |
| `tvStrictBlockLabel` | "🔒 Strict Blocking" (`string_strict_blocking`) | shown for strict-block reason |
| `layoutReturnToScreenZen` / `tvReturnToScreenZen` / `tvReturnDesc` | "Return to ScreenZen!" (`string_return_to_screenzen`) | link to open the app/settings |
| `tvPromoText` / `btnPromo` | "Share Our App." | promo card (event/halo promos overwrite the message) |

**Behaviour (CONFIRMED unless noted):**
- On show (`A9.Y.h`): sets theme color; sets message from pause-message list index or custom message; sets `btnTop`/`tvBottom`; shows/hides app-opens, streak, cooldown, schedule labels; adds the view; requests focus; registers a receiver for `android.intent.action.CLOSE_SYSTEM_DIALOGS`.
- Countdown (`A9/T`, a `CountDownTimer`): starts at the configured `pauseTime` (+ extra per-open pause if `addExtraPauseTime` and current open count). On each tick it sets "Open in %ds" (built with helper `a.l(seconds, "Open in ", "s")`). On finish it enables the button/text (`btnTop` or `tvBottom`, passed to the constructor as MaterialButton or TextView), sets `R.string.unlock` = "Open for %s" with the unlock duration, and applies the accent color. CONFIRMED from `A9/T.java`.
- "Don't unlock" (`A9.Y.c`): analytics "Pause Did Not Unlock App", cancels timer, sends `Intent(ACTION_MAIN).addCategory(CATEGORY_HOME).setFlags(0x10000000)`, removes the overlay, notifies the accessibility service. CONFIRMED.
- "Unlock" (`A9.Y.v`): double-tap guard (`f510l0`), logs "UNLOCK proceeding pkg=… group=… quickUnlock=…", runs coroutine `A9.X` (body not decompiled → exact persistence of unlock/opens is UNKNOWN).
- Pause alternatives (`A9.N` click listeners): start `BreathingActivity`, `IntentionalReasonActivity`, `MathProblemActivity`, or `ReplacementAppActivity`; then return to the flow. CONFIRMED.
- Back key is intercepted by `ViewOnKeyListenerC0033p` (details not decompiled; intent = block Back). INFERRED.
- `CLOSE_SYSTEM_DIALOGS` receiver (`C0029l`) handles the case where system dialogs close the overlay (re-show/cleanup; exact behaviour UNKNOWN).
- Error state: `catch` logs "Block screen failed to show: <exception>" and resets `f507i0` if the view was not added. CONFIRMED.
- Same overlay layout is reused by Halo (`A9.r`, text "Blocked by Halo") and Event (`A9.C0031n`) overlays, with different button handlers. CONFIRMED for Halo; Event layout reuse INFERRED.

**Screenshots:** none available (no runtime). To capture them later, run the app on an emulator/device and use `adb exec-out screencap`.

---

## 14. Overlay unlock activities

### 14.1 IntentionalReasonActivity
- Layout: `activity_intentional_reason.xml`. Root `mainLayout`.
- Elements: `btnHome` (round home icon → leave to launcher), `tvHeaderLabel` ("Why are you opening?"), `etCustomMessage` (`hint="@string/reason"` = "Reason…"), `tvPauseTime` ("Pause time: 1s"), `rvUnlockReasons` (list of reason chips), `btnUnlock` ("Open App", initially `gone`).
- Behaviour: shows keyboard on the text field (`A/g.java` case 4); user types/selects a reason; `btnUnlock` visible once valid (exact validation UNKNOWN). Portrait, `adjustResize`.

### 14.2 MathProblemActivity
- Layout: `activity_math_problem.xml`. 1690-line class.
- Elements: `btnHome`, `tvPauseTime` ("Pause time: 1s"), `tvCorrectAndMisses` ("Correct: %s Misses: %s"), `spDifficulty` (difficulty dropdown), `mathProblemTextView`, `inputBoxLayout`, keypad buttons `pin_code_button_0`…`pin_code_button_9`, `btnUnlock` ("Open App", `gone`).
- Behaviour: solve math problems; correct/miss counters; difficulty selectable. Exact pass rule UNKNOWN.

### 14.3 BreathingActivity
- Layout: `activity_breathing.xml`. 337-line class.
- Elements: `btnHome`, `cardCircle` (180dp round card), `tvBreathingInfo`, `btnUnlock` ("Open App"), `progressIndicator` (linear).
- Strings: `string_take_a_deep_breath` ("Take a deep breath."), `breathing_times`, `info_breathing_time`. Box-breathing animation during the pause; unlock after the configured breathing time.

### 14.4 ReplacementAppActivity
- Layout: `activity_replacement_app.xml`. 562-line class.
- Elements: `tvPauseTime` ("Pause time: 300s"), `btnHome`, `cvReplacementAppIcon` / `ivReplacementAppIcon`, `tvReplacementAppName`, `btnUnlock` ("Open App", `gone`).
- Purpose: show the configured replacement app and launch it instead of the blocked app.

---

## 15. Halo tab and flows (summary)

`HaloFragment`, 30+ `halo_*` layouts and 20+ `Halo*BottomSheet` classes. Key screens from layout names/strings:
- Halo onboarding/intro (`halo_onboarding_layout`, `halo_intro_layout`, `halo_get_started_layout`), sign-in (`halo_sign_in_layout`, `HaloSignInBottomSheet`), name (`halo_give_name_layout`), find/select (`halo_find_a_spot_layout`, `halo_finding_layout`, `halo_select_onboard_layout`), radius (`halo_radius_onboarding_layout`, `NonLinearHaloSlider`), room/nook/building presets, transition time (`halo_transition_window_layout`, "Choose how smoothly halo reacts when you move in or out of its reach"), app selection for inside/outside (`halo_match_app_selection_layout`, `HaloJoinBlockList*`), calibration ("Lie down on your bed" / "Sit at your desk"), members/owners (`halo_members_settings_layout`, `HaloMemberDetailsBottomSheet`), share/QR (`halo_qr_layout`), diagnostics/playback (`halo_diagnostic_playback_layout`), check-in/survey, streak reward, conversion/checkout pages.
- This area is large and mostly outside our MVP. Listed for completeness; details UNKNOWN at runtime.

---

## 16. Options tab — SettingsFragment

Layout: `fragment_settings.xml`. Expandable category layout with IDs:
- `stopWorkingCategoryLayout` — "ScreenZen stopped working" diagnostics (shown when service is unhealthy; includes `ivScreenZenStopWorking`).
- `additionalLockingCategoryLayout`: `swLockSettings` ("Lock ScreenZen's Settings"), `swParentalPasscode` ("parental passcode"), `swLockTimeChanges`, `spEmergencyUnlock`, `spLockSettingTime`, `btnChangePasscode`, `passcodeLayout`.
- `advanceCategoryLayout`: `swAppUnlockedFloatingTimer` (floating timer bubble), `swAppUnlockedNotification`, `spUnlockButtonLoc` (unlock button Top/Bottom), `spIncreaseSec` (increase pause seconds), `btnAccessibilityPermission`, `btnBetterPermission`, `etCustomRedirectUrl` / `swCustomBlockSiteUrl` (blocked-site redirect), `spResetAppOpenTime` (daily reset time), `swHideStreaks`, `swDarkMode`.
- `appearanceCategoryLayout`: theme/color options.
- `notificationCategoryLayout`: `spNotificationTime`, `btnDisableNotification`.
- `streakRecoveryCategoryLayout`.
- Group enable/disable: `cvGroupEnableStatus`, `cvQuickDisableGroups`, `btnDisableGroups`, `btnReEnableGroup`, `spEmergencyUnlock`.
- Strings: "Customize lock settings", "Emergency settings unlock:", "Lock ScreenZen's Settings", "Ignore Battery Optimization", "Accessibility Service", "Display over other apps", "Usage access".

- `floating_window_setting_layout.xml`: `swAppUnlockedFloatingTimer`, `btnDone`; text `string_floating_timer_instruction` ("We have added a floating timer which will show the time remaining until the app locks again. If your session is interrupted early, you can tap \"Relock\" to earn back half an open").
- `bottom_battery_optimization.xml`: battery optimization prompt sheet (`tvPermissionName`, `tvPermissionDetails`, `btnGrantPermission`).
- `accessibility_permission_dialog_layout.xml`: rationale dialog for Accessibility.
- `bottom_parental_passcode_layout.xml`, `bottom_recovery_code_layout.xml`, `bottom_recovery_code_layout` (passcode recovery), `dialog_edit_keyword.xml` (keyword editing).

---

## 17. Launcher tab and LauncherActivity

- `LauncherFragment` / `fragment_launcher.xml`: toggles/strings: `string_launcher_default_warn` ("ScreenZen is not the default launcher. Tap to set."), `string_set_as_default`, `string_set_default_desc`, info for wallpaper, app alignment, apps on home, auto open keyboard, date/time display, status bar display, hide blocked apps (`string_hide_blocked_apps` "If enabled, apps that are strictly blocked are hidden from the launcher app drawer entirely."), launcher screen time, `info_launcher_active`.
- `LauncherActivity` (HOME category, `enabled=false` in manifest): custom home screen; `fragment_launcher.xml` / `activity_launcher.xml`; `LauncherAppsData` has `AppBlockedType` = `NotBlocked`, `Blocked`, `StrictBlocked` (drives lock/pause icons).
- Intro: `fragment_launcher_intro.xml`, `LauncherIntroFragment` with titles "Reduce App Temptation", "Out of Sight, Out of Mind", "Instant Clarity on App Status".

---

## 18. More tab — MoreFragment

Layout: `fragment_more.xml`. Items (strings):
- `string_screentime_blocked_apps` ("Screentime: Blocked Apps"), `string_more_tools`, `report_a_bug`, `quick_feedback_survey`, `show_faq`, `link_purchase`, `play_store_review`, `share`, `privacy_policy`, `support`, `string_tip_jar` ("Unlock Lifetime Access"), `string_help_beta_test`.
- Bug report flow: `bug_report_sheet_layout.xml` + `BugReportBottomSheet` (steps: issue area, what happened, when, screen recording, email). `analysis/jadx` has `custom_report_bug_layout`, `bug_report_*` layouts.

---

## 19. Progress tab content (`ProgressFragment`, `ScreenTimeActivity`)

- `fragment_progress.xml`: empty-state text `add_apps_in_app_groups_to_visualize_usage` ("Add Apps in App Groups to Visualize Usage!").
- `ScreenTimeActivity` (`activity_screen_time.xml`): `btnBack` (arrow), `spWeeklyDailySelect` (Daily/Weekly spinner), `rvDailyAndWeekly` (horizontal bars), `rvProgressApp` (per-app rows `item_progress_app_layout.xml`), empty text `tvAppName` = "Add Apps in App Groups to Visualize Usage!".
- `item_progress_week_layout.xml`, `item_progress_app_layout.xml`.

---

## 20. Dialogs and bottom sheets (common)

- `custom_dialog.xml`, `custom_dialog_layout.xml`, `dialog_editfield.xml`, `dialog_checkout.xml`, `improvement_dialog_layout.xml`, `feedback_dialog_layout.xml`.
- `bottom_sheet_confirm.xml` (ConfirmBottomSheet), `bottom_faq.xml`, `bottom_image_cropper.xml`, `bottom_replacement_app_selection.xml`, `bottom_successful_setup.xml`, `bottom_tip_jar.xml`, `bottom_streak_goal_selection_sheet.xml`, `bottom_custom_blocking_layout.xml`, `bottom_battery_optimization.xml`, `bottom_parental_passcode_layout.xml`, `bottom_recovery_code_layout.xml`.
- Event sheets: `bottom_sheet_event_join.xml`, `bottom_sheet_event_page.xml`.
- Halo sheets: 20+ layouts under `halo_*` / `bottom_sheet_halo*`.

---

## 21. System notifications and other surfaces (UI-visible)

From strings/code (`s9/l0.java`, `AppObserverService.java`, `AccessibilityService`):
- Foreground service notification: title "ScreenZen Service", text "Watching for blocked apps" (`AppObserverService.onCreate`, notification id 1014, channel name "Watching for blocked apps Notification").
- Watchdog notifications: "Accessibility Service Needs Restart" / "Please toggle your accessibility service OFF and ON in settings"; "Paused by Advanced Protection" / "Shorts and site blocking are paused. App blocking still works. Tap to review."; "Accessibility Service Disabled".
- In-app banner: `accessibility_killed_message` = "App blocking still works. Turn ScreenZen off and on in Accessibility settings to fix it." with "Open settings".
- Unlock timer surfaces: `string_app_unlocked_floating_bubble` ("App unlocked floating timer"), `string_app_unlocked_nnotification` ("App unlocked notification"), floating bubble view class `A9.M` (expand/collapse animation, `floating_window_setting_layout.xml`), "Relock" action (`string_relock`, `string_relock_1_2` "Relock (+0.5)").

---

## 22. States summary

| State | Where seen | Text / behaviour | Confidence |
|---|---|---|---|
| Loading apps | App selection sheet | `@id/loader` ProgressBar | CONFIRMED (layout) |
| No groups | Apps tab | "No blocking app groups available. Create one to manage restrictions." | CONFIRMED |
| No apps in groups (progress) | Progress | "Add Apps in App Groups to Visualize Usage!" | CONFIRMED |
| No internet / error | Auth & generic | "No Internet Connection", "Something Went Wrong", "We couldn't complete your request right now. Please try again in a moment." | CONFIRMED (strings) |
| Overlay failed to show | Blocking | log "Block screen failed to show: <exception>"; no user message found | CONFIRMED (log) |
| Overlay blocked by system | Blocking | `Settings.canDrawOverlays` false → block path skipped | CONFIRMED (code) |
| Accessibility killed | Watchdog / banner | notification + in-app banner (see §21) | CONFIRMED |
| Accessibility paused by Advanced Protection | Watchdog | notification "Paused by Advanced Protection… App blocking still works." | CONFIRMED |
| Permission missing | PermissionRequestActivity | card with Grant Permission; `%s Permission Missing` title | CONFIRMED |
| App locking countdown | Overlay | "Open in %ds" → "Open for %s" | CONFIRMED |
| No opens left | Overlay | "No more opens until %s" | CONFIRMED (string; runtime condition INFERRED) |
| Blocked by Halo | Overlay | "Blocked by Halo" | CONFIRMED |
| Empty app selection (no installed apps permission) | App picker | UNKNOWN | UNKNOWN |
