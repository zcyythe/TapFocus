# TapFocus — NFC Physical App Locker

TapFocus is an Android-first focus app. A registered NFC tag is the physical switch for your attention. A clearly labelled **Developer/Test Mode** simulates the tag tap for phones without NFC hardware; the session is always marked as simulated.

1. Tap the tag to start a focus session.
2. Selected distracting apps show a calm, full-screen pause screen when opened.
3. Choose **Go to Home** to leave the app.
4. Tap the same tag again to end the session.

This is an original implementation. The ScreenZen study documents in this repository (`screenzen_*.md`) were used as a product and architecture reference, but no ScreenZen code or assets are used. See `screenzen_unknowns.md` for the limits of that static study.

## What is implemented

- First-run welcome screen and a setup checklist.
- Native Kotlin + Jetpack Compose UI with the TapFocus logo theme: black, warm white and lime, with light and dark modes (Setup → Appearance).
- Installed-app picker with app icons, search, and multi-select persistence.
- NFC tag registration by UID, and NFC tap handling while the app is in the background.
- Developer/Test Mode in Setup: register a placeholder test tag, see active/inactive status and the session source, and simulate a tag tap without NFC hardware.
- Session length options: until tag tap, 25 min, 45 min, 60 min (default 45 min).
- Persistent session state with a 2-second scan debounce.
- Accessibility service that detects selected apps coming to the foreground during a session.
- Full-screen pause screen with **Go to Home**, blocked Back key, and a live session hint.
- Manual **End session** action in the app as a safety fallback.
- Permission and NFC status cards, battery-optimization request, and transparent setup notes.
- Boot receiver that clears a session whose timer expired while the phone was off.

Not implemented: websites, short-form video blocking, cloud sync, accounts, subscriptions, statistics, schedules, app groups, or floating timers.

## Build status and verification

- `./gradlew assembleDebug testDebugUnitTest lintDebug` succeeds.
- 7 JVM unit tests pass for the session state machine (`SessionLogicTest`), including a simulated-tag start, debounce and end test.
- Android lint reports 0 errors and 11 warnings (mostly pinned dependency versions and optional backup/battery advice).
- The debug APK is signed with the local Android debug key and verified with `apksigner`. Package `com.tapfocus.app`, minSdk 26, targetSdk 35.
- **No physical Android phone, NFC tag, or emulator was available in the build environment.** NFC tap handling, the Accessibility pause screen, Home navigation, reboot, permission revocation, battery saving, force-stop, and crashes were **not** run on a device here. Treat the phone checklist below as required work before a demo.

## Requirements

- JDK 17.
- Android SDK Platform 35 and Build-Tools 35.0.0 (Android Studio Ladybug or newer works).
- Android 8.0 (API 26) or newer.
- For real tag taps: a phone with NFC and an NFC sticker or tag. Any common tag works; TapFocus reads the tag UID and never writes to the sticker.
- No NFC hardware or sticker is needed for Developer/Test Mode.

## Build

From the project root:

```bash
# Linux / macOS
./gradlew assembleDebug
./gradlew testDebugUnitTest

# Windows
gradlew.bat assembleDebug
gradlew.bat testDebugUnitTest
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

For the GitHub release, the debug APK is attached as a release asset (not committed to the source tree). You can also build it yourself with the command above. A local copy placed in `dist/` is ignored by Git.

If the SDK is in a non-standard location, set `ANDROID_HOME` or create a local `local.properties` file with `sdk.dir=...`. Do not commit `local.properties`.

## Install on a phone

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the phone and open it. Allow installation from the file manager or browser when asked.

## First run on a phone

1. Open **TapFocus**. Read the welcome screen and tap **Set up TapFocus**.
2. Open **Setup** and enable **Accessibility service**:
   - Go to **Settings → Accessibility → TapFocus app blocking → On**.
   - On Android 13 and newer, a sideloaded APK may show a greyed-out setting. Open **Settings → Apps → TapFocus → ⋮ → Allow restricted settings**, then return to Accessibility and enable it.
3. Check that **NFC** is on. Use **Open NFC settings** if needed.
4. Tap **Register tag** and hold the back of the phone against the sticker until you hear or feel a confirmation. The tag UID is saved on the phone only.
5. Open **Apps** and select the apps you want to pause.
6. Return to **Focus**, choose a session length, and tap the registered tag while the phone is unlocked.
7. Open a selected app. The pause screen appears. Tap **Go to Home**.
8. Tap the registered tag again to end the session. The pause screen disappears at once.

You can also test without blocking first: start the tag session, confirm it shows in **Focus**, open an unselected app (it should work), then open a selected app (pause screen should appear).

## Test without NFC hardware (Developer/Test Mode)

Developer/Test Mode exercises the same session transition, debounce, persistence and blocking path as real NFC. It never uses the NFC adapter and never claims a physical scan occurred.

1. Install and open TapFocus, then go to **Setup**.
2. Enable **Accessibility service** and select apps in **Apps** as usual. Real NFC is not needed in this mode.
3. Scroll to **Developer / Test Mode** and turn the switch on. The card shows **Active** or **Inactive** and the session source.
4. Tap **Register test tag (no scan)**. This links a placeholder ID (`SIMULATED-TEST-TAG`), not a physical sticker. No physical scan is performed.
5. Tap **Simulate NFC tap (start session)**. The app calls the same `toggleByTag` session toggle used by NFC with the simulated origin. Confirm **Focus** shows the active session and the note that it was started by a simulated tap.
6. Open a selected app and confirm the pause screen appears. Tap **Go to Home**.
7. Return to **Setup** and tap **Simulate NFC tap (end session)** to end the session. Confirm the pause screen disappears and the status shows **Inactive**.
8. Start again, wait at least 2 seconds, then tap **Simulate NFC tap** a second time and confirm it ends the session. Tapping again within 2 seconds is ignored by the same debounce as real NFC.

Notes:

- Focus and Setup distinguish the source: a simulated session says **"Started by a simulated NFC tap (Developer/Test Mode). No physical scan happened."** A real tag session says **"Started by a physical NFC tag."**
- Registering a real tag later replaces the simulated test tag. While the simulated test tag is linked, simulated taps use it; they do not pretend to scan a real sticker.
- If a real tag UID is already registered, the simulated button reuses that UID with the simulated origin. The resulting session is still labelled as simulated.
- Developer/Test Mode is persisted in DataStore via `developer_mode`. It can be turned off at any time.

## Permissions and why

| Permission / access | Type | Why TapFocus uses it |
|---|---|---|
| `android.permission.NFC` | Install-time | Read the registered tag UID. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Install-time | Clear a timed session that expired while the phone was off. |
| `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional special access | Opens the system prompt so the user can exempt TapFocus from battery saving. Never required to use the app. |
| Accessibility service (`BIND_ACCESSIBILITY_SERVICE`) | User-enabled in Settings | Detect when a selected app window comes to the foreground during an active session, so the pause screen can be shown. |

Accessibility disclosure:

- TapFocus listens only to `TYPE_WINDOW_STATE_CHANGED` and reads the foreground package name.
- `canRetrieveWindowContent="false"` is set. TapFocus does not read screen text, typed text, notifications, passwords, or window content.
- TapFocus does not use Accessibility to block Settings, Home, Recents, uninstall, or other apps.
- The setup screen explains this in plain language before the user opens Accessibility settings.

TapFocus does **not** request internet, usage access, overlay, contacts, location, camera, microphone, or advertising permissions. There is no `SYSTEM_ALERT_WINDOW` request because the pause screen uses `TYPE_ACCESSIBILITY_OVERLAY`, which the enabled Accessibility service can add itself.

`<uses-feature android:name="android.hardware.nfc" android:required="false" />` keeps the APK installable on emulators and phones without NFC for UI review, but a real tag cannot start a session without NFC.

Google Play note: app blocking with Accessibility and NFC is a permitted use case, but Play review normally requires a prominent in-app disclosure and a short justification. This prototype includes the disclosure in **Setup** and this README. Review current Play policies before any store submission.

## Architecture

```text
app/src/main/java/com/tapfocus/app/
├── TapFocusApp.kt                  Application + one FocusStore instance
├── data/
│   ├── SessionLogic.kt             Pure session state machine + formatting helpers
│   └── FocusStore.kt               DataStore preferences and session persistence
├── nfc/
│   └── NfcScanActivity.kt          Tag registration UI + background tag toggle
├── service/
│   ├── FocusAccessibilityService.kt  Foreground-app detection + lifecycle
│   └── BlockOverlay.kt             ComposeView overlay host + Back handling
├── receiver/
│   └── BootReceiver.kt             Clears expired sessions after reboot
├── ui/
│   ├── MainActivity.kt             Edge-to-edge host
│   ├── FocusApp.kt                 Theme, first-run flow, bottom navigation
│   ├── BlockScreen.kt              Pause screen UI
│   ├── Components.kt               Small shared UI pieces
│   ├── theme/Theme.kt              Colors, type, shapes
│   └── screens/                    Welcome, Focus, Apps, Setup
└── util/
    ├── AppCatalog.kt               Launchable app discovery, labels, icons
    └── SystemAccess.kt             Permission/NFC checks and settings intents
```

### Key decisions

- **Kotlin, Compose, DataStore, no Room.** The app stores small preferences and one active session. A database would add schema and migration work for no gain. If session history or per-app rules are added later, add Room then.
- **Manual dependency wiring.** `TapFocusApp` owns a single `FocusStore`. This is simpler than Hilt or Koin for a prototype with one repository.
- **One pure session state machine.** `toggleSession()` in `SessionLogic.kt` handles start, stop, wrong tag, missing tag, debounce, and expiry. `FocusStore` persists its result; `SessionLogicTest` covers the transitions.
- **One registered tag.** The UID is normalized and stored in DataStore. A tag that does not match is ignored with a message. Tapping the same tag toggles the session. A second tap within 2 seconds is ignored, which prevents a single physical tap from starting and immediately ending a session.
- **Simulated NFC uses the same path.** Developer/Test Mode calls `FocusStore.toggleByTag(uid, SessionOrigin.SIMULATED)`, the same function `NfcScanActivity` calls with `SessionOrigin.PHYSICAL`. Both run the same `toggleSession()` logic, debounce and persistence. The simulated button never touches the NFC adapter. The session origin is stored and shown in Focus and Setup.
- **Background tag taps.** `NfcScanActivity` declares a manifest `TECH_DISCOVERED` filter with a tech-list covering common NFC tag types. The system launches it when the phone is on and unlocked, even while another app is open. The activity uses a separate task affinity and finishes immediately after toggling, so the previous app comes back. Registration uses NFC reader mode in the visible scan screen.
- **Tag taps while the pause screen is visible.** The pause screen is an overlay, not an Activity. Android still dispatches the tag to `NfcScanActivity`. If the system or device blocks this on a particular phone, use **End session** in TapFocus as the fallback. This edge case must be tested on real hardware.
- **Accessibility overlay, not a background Activity.** `FocusAccessibilityService` adds a ComposeView directly to `WindowManager` as `TYPE_ACCESSIBILITY_OVERLAY`. This works without overlay permission and without starting an Activity from the background.
- **Back is consumed only on the pause screen.** The overlay root FrameLayout consumes `KEYCODE_BACK`. The Home button and Recents are never intercepted. **Go to Home** calls `performGlobalAction(GLOBAL_ACTION_HOME)` and removes the overlay.
- **Overlay dismissal is narrow.** The overlay is removed when Home or another launchable app comes forward, when the session ends, when the service unbinds or is destroyed, or when the timer expires. Keyboard, system dialogs, and System UI window events do not dismiss it.
- **No foreground service or watchdog.** The system binds the enabled Accessibility service, and that is what blocks apps. A foreground service would require a persistent notification and a Play `specialUse` declaration. The tradeoff is that a force stop, vendor battery killer, or revoked permission stops blocking; TapFocus shows that state in Setup and Focus and does not pretend it cannot happen.

### Session persistence keys (DataStore file `tapfocus`)

- `blocked_packages` — selected packages.
- `tag_uid` — registered tag UID.
- `duration_minutes` — 0 (until tag), 25, 45, or 60.
- `session_active`, `session_started_at`, `session_ends_at` — active session.
- `session_blocked_packages` — package snapshot taken at session start. Changes in **Apps** apply to the next session.
- `last_scan_at` — debounce timestamp.
- `onboarded` — first-run state.
- `developer_mode` — Developer/Test Mode switch.
- `session_origin` — `PHYSICAL` or `SIMULATED` for the stored session; cleared when the session ends.

## Privacy and Google Play readiness

- TapFocus has no internet permission. All data stays on the device.
- See [PRIVACY_POLICY.md](PRIVACY_POLICY.md) for the privacy policy.
- See [GOOGLE_PLAY_READINESS.md](GOOGLE_PLAY_READINESS.md) for the Play readiness checklist and compliance gaps.

## Known limitations

- **Not runtime-tested in this environment.** Build, unit tests, manifest packaging, and APK signature were checked. Device behavior was not. Visual appearance was not reviewed on a screen.
- **Phone must be unlocked and NFC on.** Tags cannot be read on the lock screen or while the screen is off. There is no workaround that is reliable across devices.
- **Tag UID is not a secret.** It can be copied with another reader. TapFocus is a focus aid, not a security lock.
- **No manual start outside Developer/Test Mode.** Without a working NFC tag or Developer/Test Mode, a session cannot start. **End session** in Focus remains the fallback to stop a session.
- **Simulated mode is not physical NFC.** Simulated taps bypass the NFC adapter, so they cannot verify real tag dispatch, lock-screen limits, or NFC hardware behavior. Use a physical NFC phone and tag before relying on real NFC. A simulated session is always labelled as simulated.
- **Accessibility is required.** If the user disables it, revokes it, force-stops the app, or an aggressive battery manager stops the service, blocked apps open normally until the service is restored. Setup and Focus show warnings, but Android provides no guaranteed restart after a force stop.
- **Short visual flash.** Detection happens when the selected app's window state event arrives. The app may draw for a moment before the pause screen covers it.
- **Launchable apps only.** The picker excludes TapFocus, the system Settings package, and home launchers. Blocking Settings or the launcher would make the phone harder to recover and would weaken the permission disclosure.
- **Snapshot semantics.** The paused-app list is fixed when a session starts; later edits in **Apps** apply to the next session.
- **Timer accuracy is best-effort.** The service coroutine and Focus screen countdown expire a session at `endsAt`; the boot receiver clears expired sessions after a reboot. There is no exact alarm, so a session whose process is dead may remain marked active until the app or Accessibility service runs again. It is not blocking while dead. Changing the phone clock changes the remaining time.
- **Back handling scoped to the pause screen.** Home and Recents remain available. The app does not and should not try to prevent uninstalling, clearing data, or disabling Accessibility.
- **Emulator limits.** Most emulators have no NFC hardware. The app installs because NFC is marked optional. Real tag flows need a real phone and a real tag; Developer/Test Mode can exercise the session and blocking flow without them.
- **Debug build only.** There is no release signing config or ProGuard shrinking. The APK is signed with a local debug key and is suitable for sideloading and demos, not store release.
- **Distribution policy.** Before Play distribution, complete the Accessibility disclosure and declaration, confirm the NFC and no-internet declarations, and run a policy review.

## Test on a phone

Use this checklist before the demo. Record what passes and what fails.

### Without NFC hardware

1. **Developer/Test Mode:** open **Setup**, turn on **Developer/Test Mode**, and confirm the card is visible with the switch on and an **Active**/**Inactive** badge.
2. **Register test tag:** tap **Register test tag (no scan)**. Confirm **Focus** shows **Simulated test tag**, not a physical UID.
3. **Simulated start:** tap **Simulate NFC tap (start session)**. Confirm **Focus** shows the active session and the simulated-source note.
4. **Blocking:** open a selected app and confirm the pause screen appears. Confirm **Go to Home** works.
5. **Simulated end:** return to **Setup** and tap **Simulate NFC tap (end session)**. Confirm the status becomes **Inactive** and the pause screen disappears.
6. **Debounce:** start again, tap twice within 2 seconds, and confirm the second tap is ignored with a toast.
7. **Real NFC intact:** on a phone with NFC, turn Developer/Test Mode off, register a physical tag, and repeat the physical checklist below.

1. **Install and launch:** install the APK, open TapFocus, finish the welcome screen.
2. **Accessibility:** enable the service. Revoke it and confirm Setup shows the warning and the app does not crash. Re-enable it.
3. **App selection:** select three apps, force-stop TapFocus, reopen it, and confirm the selection is still checked. Deselect one and confirm it is removed.
4. **Tag registration:** register a tag. Tap a different tag and confirm it is rejected. Register a new tag and confirm it replaces the old one.
5. **Start session:** choose 25 min, tap the tag. Confirm Focus shows the timer and countdown. Tap the tag again immediately twice and confirm the debounce prevents an accidental toggle.
6. **Blocking:** open a selected app. Confirm the pause screen covers it, Back does nothing, and **Go to Home** returns to the home screen.
7. **Repeated attempts:** reopen the selected app several times. Confirm the pause screen appears each time. Open an unselected app and confirm it opens normally.
8. **Home and Recents:** with the pause screen up, press Home and confirm the overlay disappears. Press Recents, switch to an unselected app, and confirm no overlay remains over it. Return to the selected app and confirm the pause screen returns.
9. **End via NFC:** from the pause screen, tap the registered tag. Confirm the session ends and the selected app no longer shows the pause screen. If the tag is not delivered while the overlay is up, record the device and Android version; this is the known risk.
10. **Timer expiry:** start a 1-minute session (not available in UI; use a short wait or change device clock forward), wait for expiry, and confirm the pause screen disappears and Focus returns to idle.
11. **Manual end:** start a session, use **End session** in Focus, and confirm the pause screen disappears.
12. **Process death:** with a session active, swipe TapFocus away from Recents. Open a selected app and confirm blocking still works if Accessibility service survived. Reopen TapFocus and confirm the session state is intact.
13. **Reboot:** with an active timed session, reboot, unlock, and confirm Focus reflects the correct state and blocking still works if Accessibility is enabled. With an expired session, confirm it is cleared.
14. **Permission loss:** disable Accessibility during an active session. Confirm no crash and that Focus shows the warning. Re-enable and confirm blocking resumes.
15. **Battery optimization:** allow background use and repeat a session after the screen has been off for several minutes.
16. **Force stop:** force-stop TapFocus during a session. Confirm honest behavior: blocking stops until Accessibility is restored, and reopening TapFocus shows the active session.
17. **Crash check:** run `adb logcat -s TapFocus AndroidRuntime` while repeating the core flow and record any crash or overlay error.

## Repository notes

- `screenzen_*.md`, `apk/`, `analysis/`, and `tools/` are the earlier reverse-engineering study artifacts. Only the `screenzen_*.md` reference notes are committed; `apk/`, `analysis/`, and `tools/` are ignored and are not part of the app build.
- `.gitignore` excludes build output, `dist/`, APKs and AABs, IDE files, local SDK paths, keystores, and secret files.
- No API keys, secrets, accounts, or network calls exist in the app.
