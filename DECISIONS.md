# TapFocus Design Decisions

Each decision lists what the code does, where it lives, its status, and the rationale that is
stated in the repository (README/comments) or inferred from the implementation.

**Status key**

- **Implemented** — the decision is visible in the current source.
- **Documented** — stated in `README.md` / study notes.
- **Inferred** — deduced from code structure; no written rationale exists in the repo.

---

## D1. Offline, single-module Android app with no backend

- **Decision:** Kotlin + Jetpack Compose, one `:app` module, no network permission, no accounts,
  no cloud.
- **Where:** [app/build.gradle.kts](app/build.gradle.kts), [AndroidManifest.xml](app/src/main/AndroidManifest.xml)
  (no `INTERNET` permission), `allowBackup="false"`.
- **Status:** Implemented, Documented.
- **Rationale:** README states "No account, no cloud, no internet permission. Data stays on this
  phone." Keeps the Play data-safety surface minimal.

## D2. Manual dependency wiring with a single `FocusStore`

- **Decision:** `TapFocusApp` owns the only `FocusStore` (lazy); every component resolves it via
  `(application as TapFocusApp).store`. No Hilt/Koin/ViewModel layer.
- **Where:** [TapFocusApp.kt](app/src/main/java/com/tapfocus/app/TapFocusApp.kt#L11),
  [MainActivity.kt](app/src/main/java/com/tapfocus/app/ui/MainActivity.kt#L18),
  [NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L73),
  [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L32),
  [BootReceiver.kt](app/src/main/java/com/tapfocus/app/receiver/BootReceiver.kt#L16).
- **Status:** Implemented, Documented (README "Key decisions").
- **Rationale:** one repository, prototype scope; simpler than a DI framework.

## D3. Preferences DataStore instead of Room

- **Decision:** all state lives in one Preferences DataStore file `tapfocus`; no database, no
  schema migrations.
- **Where:** [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L34)
  (`preferencesDataStore(name = "tapfocus")`, keys at line 171).
- **Status:** Implemented, Documented.
- **Rationale:** small flat preferences plus one active session; README notes Room should be
  added only if session history or per-app rules appear.

## D4. One pure session state machine

- **Decision:** all start/stop/debounce/tag rules live in pure functions and data classes in
  `SessionLogic.kt`; `FocusStore` only persists results; `SessionLogicTest` tests the rules on
  the JVM.
- **Where:** [SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L33),
  [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L93),
  [SessionLogicTest.kt](app/src/test/java/com/tapfocus/app/SessionLogicTest.kt).
- **Status:** Implemented, Documented (README).
- **Rationale:** deterministic, device-free testing of the critical logic.

## D5. Single registered tag, UID normalised and compared as a string

- **Decision:** one `tag_uid`; scanned tags are trimmed/uppercased and must match exactly; wrong
  tags are rejected with a message; registering a new tag replaces the old one; tag changes are
  refused while a session is active (an expired flagged session is cleared first).
- **Where:** `normalizeUid` ([SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L31)),
  `toggleSession` (line 33), `FocusStore.setTag` (line 79).
- **Status:** Implemented, Documented.
- **Rationale:** a physical single-switch metaphor; README acknowledges a UID can be copied and
  TapFocus is not a security lock.

## D6. Two-second scan debounce using persisted `last_scan_at`

- **Decision:** a matching scan within 2,000 ms of the last successful state change is ignored
  (`TagAction.Ignored`). Only `Started`/`Ended` update `last_scan_at`; `setTag` and manual
  `endSession` reset it to 0; `expireIfNeeded` leaves it unchanged. A backwards clock does not
  suppress taps. Tag checks (`NoTag`, `WrongTag`) run before the debounce, so a wrong tag is
  never reported as `Ignored`.
- **Where:** `SCAN_DEBOUNCE_MS` and `toggleSession`
  ([SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L6)), persistence in
  [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L93).
- **Status:** Implemented, Unit-tested (JVM tests exist; not run in this pass), Documented.
- **Rationale:** prevents one physical tap from double-dispatching and immediately ending the
  session; also guards duplicate simulated taps.

## D7. Session snapshot of blocked apps

- **Decision:** `blocked_packages` is the editable selection; `session_blocked_packages` is a
  copy taken at session start and is what the Accessibility service checks while active.
- **Where:** [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L93),
  [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L90),
  [AppsScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/AppsScreen.kt#L74) (active banner).
- **Status:** Implemented, Documented.
- **Rationale:** changes during a session should not silently change the rules mid-session;
  README calls this "snapshot semantics".

## D8. Developer/Test Mode reuses the real toggle path

- **Decision:** simulated taps call `FocusStore.toggleByTag(uid, SessionOrigin.SIMULATED)`, the
  same function and state machine used by `NfcScanActivity`. A placeholder UID
  `SIMULATED-TEST-TAG` can stand in for a physical tag. Origin is persisted in `session_origin`
  and surfaced in UI copy.
- **Where:** [SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L444),
  [SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L9),
  [NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L157).
- **Status:** Implemented, Unit-tested for the pure toggle path, Documented.
- **Rationale:** test on NFC-less devices while never claiming a physical scan happened; README
  stresses the session is labelled simulated.

## D9. Session origin as a separate persisted enum

- **Decision:** `SessionOrigin { NONE, PHYSICAL, SIMULATED }` stored only while a session exists
  (`session_origin`), cleared by `clearSession`. UI distinguishes simulated vs physical sessions.
- **Where:** [SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L11),
  [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L52),
  [FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L300).
- **Status:** Implemented, Documented.
- **Rationale:** honesty about session source, including when a real UID is reused by the
  simulated button.

## D10. Background NFC via an exported `TECH_DISCOVERED` Activity, not the UI

- **Decision:** `NfcScanActivity` handles tag taps while the app is not in the foreground, in a
  separate task affinity, excluded from Recents, transparent, finishing immediately after the
  toggle; registration uses reader mode inside the same Activity.
- **Where:** [AndroidManifest.xml](app/src/main/AndroidManifest.xml),
  [NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt#L72),
  [nfc_tech_filter.xml](app/src/main/res/xml/nfc_tech_filter.xml).
- **Status:** Implemented, Documented (background tag taps, tech-list rationale).
- **Rationale:** Android launches an Activity for `TECH_DISCOVERED` while the phone is unlocked;
  the activity finishes so the previous app returns. No foreground service is needed for tag
  handling.

## D11. Pause screen as an Accessibility overlay, not a background Activity

- **Decision:** `FocusAccessibilityService` adds a ComposeView directly to `WindowManager` with
  `TYPE_ACCESSIBILITY_OVERLAY`; no `SYSTEM_ALERT_WINDOW`, no background activity start.
- **Where:** [BlockOverlay.kt](app/src/main/java/com/tapfocus/app/service/BlockOverlay.kt#L25),
  [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L99).
- **Status:** Implemented, Documented.
- **Rationale:** works with the Accessibility permission alone and avoids Android 10+
  background-activity-start restrictions.

## D12. Back is consumed only on the pause screen; Home and Recents stay free

- **Decision:** the overlay `FrameLayout.dispatchKeyEvent` and the `ComposeView` key listener
  swallow `KEYCODE_BACK`; the "GO TO HOME" button is the intended exit (`performGlobalAction
  (GLOBAL_ACTION_HOME)` + hide). Home/Recents are never intercepted. Dismissal is narrow: home
  package or another launchable app hides it; keyboards/system dialogs/System UI do not.
- **Where:** [BlockOverlay.kt](app/src/main/java/com/tapfocus/app/service/BlockOverlay.kt#L25),
  [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L74).
- **Status:** Implemented, Documented.
- **Rationale:** keep the phone recoverable and avoid trapping the user; README lists this under
  "Key decisions".

## D13. Accessibility scope kept minimal

- **Decision:** service config requests only `typeWindowStateChanged`, sets
  `canRetrieveWindowContent="false"`, `flagDefault`, 100 ms notification timeout, and a settings
  activity. The app reads only `event.packageName`.
- **Where:** [accessibility_service_config.xml](app/src/main/res/xml/accessibility_service_config.xml),
  [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L74),
  strings in [strings.xml](app/src/main/res/values/strings.xml).
- **Status:** Implemented, Documented (permission disclosure).
- **Rationale:** Google Play disclosure requirements and user trust; only package names are
  needed to show the pause screen.

## D14. Exclude TapFocus, Settings, and launchers from the block picker

- **Decision:** `loadLaunchableApps` filters out home packages, `com.android.settings`, and the
  app's own package; the service treats home packages specially (always dismisses overlay).
- **Where:** [AppCatalog.kt](app/src/main/java/com/tapfocus/app/util/AppCatalog.kt#L19),
  [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L84).
- **Status:** Implemented, Documented.
- **Rationale:** blocking Settings/launchers would make recovery hard and complicate the
  permission disclosure; only launcher apps are blockable.

## D15. No foreground service, watchdog, or exact alarms

- **Decision:** rely on the system-bound Accessibility service for blocking; expiry is
  best-effort via coroutine delays in the service and Focus screen, plus `expireIfNeeded()` on
  app start and boot/package-replaced broadcasts.
- **Where:** [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt#L61),
  [FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L110),
  [BootReceiver.kt](app/src/main/java/com/tapfocus/app/receiver/BootReceiver.kt#L13),
  [TapFocusApp.kt](app/src/main/java/com/tapfocus/app/TapFocusApp.kt#L14).
- **Status:** Implemented, Documented (tradeoff acknowledged in README).
- **Rationale:** avoids a persistent notification and the Play `specialUse` declaration; the
  accepted cost is that force stop/vendor battery savers/revoked permission stop blocking.

## D16. Manual `End session` fallback in Focus

- **Decision:** the Focus active card always offers "End session" with a confirmation dialog
  calling `store.endSession()`, regardless of session origin or how it started.
- **Where:** [FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L300),
  [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L140).
- **Status:** Implemented, Documented.
- **Rationale:** recovery if NFC dispatch fails while the overlay is up, or for open-ended
  sessions.

## D17. Session lengths 0/25/45/60 minutes; `0` means open-ended

- **Decision:** duration is an `Int` in minutes, default 45; the UI offers "Until tag" (0),
  25, 45, 60; `0` produces `endsAt = 0` and `Session.isActiveAt` never expires it.
- **Where:** [SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt#L5),
  [FocusScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt#L99) (chips),
  [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt#L64).
- **Status:** Implemented, Documented.
- **Rationale:** simple fixed choices without a picker dialog; changing duration during a
  session has no effect on the running session's `ends_at`.

## D18. Setup readiness = four core checks; battery is optional

- **Decision:** readiness counts accessibility, NFC available+enabled, tag present, and at least
  one blocked app; battery exemption is shown as OPTIONAL and never counted.
- **Where:** [SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L80).
- **Status:** Implemented.
- **Rationale:** battery exemption is device-specific and not required to function; the copy
  says "The battery step is optional."

## D19. Transparency in setup copy and the accessibility disclosure dialog

- **Decision:** Setup shows an in-app explanation of what Accessibility is used for before
  opening Settings, plus notes about Android 13 restricted settings, tag UID copyability, force
  stop/revocation limits, and no-internet behaviour.
- **Where:** [SetupScreen.kt](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt#L80).
- **Status:** Implemented, Documented (README/Play readiness).
- **Rationale:** Play policy review for Accessibility usage and honest expectations.

## D20. Editorial poster visual system in app UI only

- **Decision:** local bundled fonts (Archivo, Barlow Condensed, Instrument Serif), sharp 2–4 dp
  corners, flat surfaces, no gradients or shadows; palette tokens in `Theme.kt`. The palette
  was later replaced by the logo theme (see D28); token names are kept.
- **Where:** [Theme.kt](app/src/main/java/com/tapfocus/app/ui/theme/Theme.kt),
  [Components.kt](app/src/main/java/com/tapfocus/app/ui/Components.kt), screens, `res/font/`.
- **Status:** Implemented in the working tree (uncommitted restyle); no behaviour changes.
- **Rationale:** visual restyle requested earlier; kept separate from session logic. Note token
  names (`Forest`, `DeepForest`) predate the palette changes; see D28 for current values.

## D21. Distribution and signing

- **Decision:** the release build type uses a `release` signing config fed by `keystore.properties`
  (gitignored) or `TAPFOCUS_*` environment variables; `isMinifyEnabled = false`; debug builds
  use the default debug key. APKs/AABs and keystores are gitignored.
- **Where:** [app/build.gradle.kts](app/build.gradle.kts), [.gitignore](.gitignore).
- **Status:** Implemented; secrets are not in the repository.
- **Rationale:** keep signing credentials out of source control; Play release artifacts are
  attached as release assets rather than committed.

## D22. Reverse-engineering notes are reference material only

- **Decision:** `screenzen_*.md` study notes stay in the repository as product/architecture
  reference; `analysis/`, `apk/`, `tools/` are gitignored local artifacts and are not part of the
  app build or the Graphify graph.
- **Where:** [.gitignore](.gitignore), README "Repository notes".
- **Status:** Implemented, Documented.
- **Rationale:** no ScreenZen code or assets are used (README).

## D23. Knowledge system: Graphify graph + Markdown docs

- **Decision:** use Graphify's deterministic AST code graph (`--code-only`, no LLM/API key) for
  structural navigation, with curated Markdown docs for behaviour, flows and decisions. Commit
  `graph.json`, `GRAPH_REPORT.md`, `graph.html`, `manifest.json` and the project-scoped skill;
  ignore the rebuildable cache and regenerable `.graphify_*` sidecars.
- **Where:** [graphify-out/](graphify-out), [.agents/skills/graphify/](.agents/skills/graphify),
  [AGENTS.md](AGENTS.md), this document.
- **Status:** Implemented (this documentation pass).
- **Rationale:** the graph is fast and deterministic but omits XML/manifest and non-code files
  and cannot explain intent; the docs cover those gaps and must be kept in sync manually.

## D24. Tapping after a timed session expires starts a new session

- **Decision:** when a timed session has expired (`ends_at <= now`) but its stored flag is not
  cleared yet, a matching tag tap starts a new session instead of returning `Ended`. The
  expiry path clears stale session state on the next data emission / event / startup.
- **Where:** `toggleSession` ([SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt)),
  `isActiveAt`; tests `expiredSessionIsReplacedByNewTap` and
  `sessionExpiresAtExactEndTimeAndTapStartsNewOne`.
- **Status:** Implemented, unit-tested, preserved in the audit pass.
- **Rationale:** an expired session is over; a tap is a clear request to start focusing again.

## D25. Overlay is reconciled from tracked foreground state

- **Decision:** the Accessibility service remembers the last non-TapFocus window package and
  re-evaluates the overlay on every session data emission as well as on window events, using
  pure `overlayDirectiveFor`. It does not cover TapFocus's own main UI (`TapFocusApp.mainUiVisible`).
- **Where:** [FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt),
  [OverlayPolicy.kt](app/src/main/java/com/tapfocus/app/service/OverlayPolicy.kt),
  [MainActivity.kt](app/src/main/java/com/tapfocus/app/ui/MainActivity.kt).
- **Status:** Implemented, rule unit-tested; on-device timing unverified.
- **Rationale:** a blocked app that is already in the foreground when a session starts must be
  covered without waiting for another window event.

## D26. Exported NFC activity validates its inputs

- **Decision:** tag mode accepts only `ACTION_TECH_DISCOVERED` with a real `EXTRA_TAG` and a
  matching `EXTRA_ID` when present; the UID must be valid (non-empty, at most 64 chars).
  Configure mode requires a per-process random token supplied by `TapFocusApp`.
- **Where:** [NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt),
  [TapFocusApp.kt](app/src/main/java/com/tapfocus/app/TapFocusApp.kt),
  `isValidTagUid`/`formatTagUid` in `SessionLogic.kt`.
- **Status:** Implemented; pure parts unit-tested. Complete caller authentication is not
  possible with public Android APIs (a crafted `Parcelable Tag` is still accepted).
- **Rationale:** stop trivial forged extras and external scan-UI launches without breaking
  system NFC dispatch.

## D27. Developer/Test Mode cleans up its simulated tag when disabled

- **Decision:** disabling Developer/Test Mode removes `tag_uid` when it is
  `SIMULATED-TEST-TAG` and ends an active simulated session. Startup and boot reconcile old
  data. A real tag / physical session is untouched.
- **Where:** `FocusStore.setDeveloperMode`/`reconcileDeveloperMode`, pure
  `reconcileDeveloperMode` in `SessionLogic.kt`; called from `TapFocusApp` and `BootReceiver`.
- **Status:** Implemented, rule unit-tested.
- **Rationale:** the hidden simulate controls otherwise leave a tag that no real sticker can
  match, trapping the user.

## D28. Logo-based theme with light and dark mode

- **Decision:** the app uses the logo palette everywhere: black `#000000`, warm white
  `#F7F5EE`, lime `#C6F13A`. Dark mode has a black background; light mode has a warm-white
  background. Buttons, selected chips, the active-session card and the pause overlay use lime
  with black content. Accent text in light mode uses a dark lime `#4F6600` for contrast.
- **Theme setting:** `FocusData.themeMode` (`ThemeMode.SYSTEM`, `LIGHT`, `DARK`, default
  `SYSTEM`) is saved in DataStore as `theme_mode`. Setup → Appearance lets the user pick
  System, Light or Dark. The pause overlay is always dark.
- **Where:** [Theme.kt](app/src/main/java/com/tapfocus/app/ui/theme/Theme.kt),
  [FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt),
  [FocusApp.kt](app/src/main/java/com/tapfocus/app/ui/FocusApp.kt), `ui/screens/*`,
  `ui/BlockScreen.kt`, `nfc/NfcScanActivity.kt`, `ui/MainActivity.kt`.
- **Status:** Implemented. `ThemeMode.fromKey` is unit-tested. Light and dark rendering was
  not checked on a device or emulator.
- **Rationale:** one visual identity that matches the launcher icon, with a readable light
  option.
