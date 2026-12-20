# TapFocus Codebase Map

Quick index of every relevant file and symbol, plus the Graphify knowledge-graph artifacts and
how to query/refresh them. Source snapshot: commit `8a32fe71`, version `1.0.2` (working tree
includes the uncommitted UI restyle).

**Use the graph first.** Before broad searching, run targeted Graphify queries (see §4). Then
open the cited source file before changing anything. The graph covers Kotlin code only; XML,
manifest, Gradle and docs must be read directly.

---

## 1. Repository layout

```text
.
├── app/                                  Android app module (the product)
│   ├── build.gradle.kts                  Module config, signing config, dependencies
│   ├── proguard-rules.pro                Empty (minify is disabled)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml       Components, permissions, queries, NFC filter
│       │   ├── java/com/tapfocus/app/    18 Kotlin source files (see §2)
│       │   └── res/                      Fonts, colours, themes, strings, XML configs, icons
│       └── test/java/com/tapfocus/app/   SessionLogicTest.kt + AuditLogicTest.kt (25 JVM tests)
├── build.gradle.kts, settings.gradle.kts, gradle.properties, gradlew, gradlew.bat
├── gradle/wrapper/                       Gradle wrapper
├── README.md                             User/developer documentation (see doc drift note)
├── PRIVACY_POLICY.md, GOOGLE_PLAY_READINESS.md
├── screenzen_*.md                        Earlier product/architecture study notes (reference only)
├── ARCHITECTURE.md, CODEBASE_MAP.md, FLOWS.md, DECISIONS.md, KNOWN_ISSUES.md, AGENTS.md
├── graphify-out/                         Generated knowledge graph (see §3)
├── .agents/skills/graphify/              Project-scoped Graphify skill (generic agents)
├── keystore.properties                   Local signing secrets — gitignored, do not expose
├── analysis/, apk/, tools/               Local reverse-engineering artifacts — gitignored, not app code
└── .gradle/, .kotlin/, .ta-avd/, .verify/ Local build/verification scratch — ignored
```

`analysis/`, `apk/` and `tools/` are **not** part of the app or its build; they were excluded
from the Graphify graph.

---

## 2. File-by-file map (app code)

Paths are relative to `app/src/main/java/com/tapfocus/app/`. Line numbers refer to the current
working-tree files.

### Core / data

| File | Key symbols (line) | Role | Notes |
|---|---|---|---|
| [`service/OverlayPolicy.kt`](app/src/main/java/com/tapfocus/app/service/OverlayPolicy.kt) (new, audit) | `OverlayDirective`, `overlayDirectiveFor` | Pure overlay rule (show/hide/keep) used by the Accessibility service | No Android imports; tested in `AuditLogicTest` |
| [`util/AccessibilityRules.kt`](app/src/main/java/com/tapfocus/app/util/AccessibilityRules.kt) (new, audit) | `accessibilityComponentMatches`, `isAccessibilityListed` | Pure parsing of `ENABLED_ACCESSIBILITY_SERVICES` (full/short form) | No Android imports; tested in `AuditLogicTest` |
| [`TapFocusApp.kt`](app/src/main/java/com/tapfocus/app/TapFocusApp.kt) | `TapFocusApp` (10), `store` (11), `onCreate` (14) | Application object; single `FocusStore`; startup `expireIfNeeded()` | Registered via `android:name=".TapFocusApp"` |
| [`data/SessionLogic.kt`](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt) | `DEFAULT_DURATION_MINUTES` (5), `SCAN_DEBOUNCE_MS` (6), `SIMULATED_TAG_UID` (9), `SessionOrigin` (11), `Session` (13), `isActiveAt` (20), `TagAction` (23), `ToggleResult` (25), `normalizeUid` (31), `toggleSession` (33), `formatRemaining` (62), `formatUid` (74) | Pure session rules and formatting | No Android imports; unit-testable |
| [`data/FocusStore.kt`](app/src/main/java/com/tapfocus/app/data/FocusStore.kt) | `FocusData` (23), `FocusStore` (34), `data` (38), `completeOnboarding` (60), `setDuration` (64), `setDeveloperMode` (68), `setBlocked` (72), `setTag` (79), `toggleByTag` (93), `endSession` (140), `expireIfNeeded` (146), `isActive` (157), `clearSession` (163), `Keys` (171) | DataStore persistence and all session mutations | `Mutex` around tag/session edits; schema in [ARCHITECTURE.md §3.1](ARCHITECTURE.md#31-datastore-schema-tapfocus) |

### NFC, service, overlay, receiver

| File | Key symbols (line) | Role | Notes |
|---|---|---|---|
| [`nfc/NfcScanActivity.kt`](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt) | `NfcScanActivity` (72), `onCreate` (79), `onNewIntent` (98), `onResume` (105), `onPause` (123), `onTagDiscovered` (128), `disableReader` (135), `configure` (141), `toggle` (157), `ConfigureTagScreen` (175), `onDestroy` (284), `configureIntent` (293), `uidFromIntent` (296), `tagFromIntent` (303), `uidFromBytes` (306) | Tag registration UI (configure mode) and background tag toggle (tag mode) | Exported; `TECH_DISCOVERED`; reader mode for registration |
| [`service/FocusAccessibilityService.kt`](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt) | `FocusAccessibilityService` (23), `onCreate` (34), `onDataChanged` (46), `scheduleExpiry` (61), `onAccessibilityEvent` (74), `showOverlay` (99), `hideOverlay` (119), `onInterrupt` (125), `onUnbind` (127), `onDestroy` (132) | Foreground app detection; overlay show/hide; expiry timer | `typeWindowStateChanged` only; `canRetrieveWindowContent=false` |
| [`service/BlockOverlay.kt`](app/src/main/java/com/tapfocus/app/service/BlockOverlay.kt) | `BlockOverlayHost` (25), `show`, `hide`, `isShowing`, `OverlayOwner` (116) | Adds/removes the Compose pause view as `TYPE_ACCESSIBILITY_OVERLAY`; consumes Back | Own lifecycle/saved-state owner |
| [`receiver/BootReceiver.kt`](app/src/main/java/com/tapfocus/app/receiver/BootReceiver.kt) | `BootReceiver` (12), `onReceive` (13) | Clears expired sessions on boot or package replace | Does not start any service/activity |

### UI

| File | Key symbols (line) | Role |
|---|---|---|
| [`ui/MainActivity.kt`](app/src/main/java/com/tapfocus/app/ui/MainActivity.kt) | `MainActivity` (11), `onCreate` (12) | Launcher; edge-to-edge; `setContent { FocusApp(store) }` |
| [`ui/FocusApp.kt`](app/src/main/java/com/tapfocus/app/ui/FocusApp.kt) | `Tab` (58), `Tabs` (60), `FocusApp` (67), `MainShell` (84), `PosterBottomBar` (145) | Collects `store.data`; gate between Welcome and main shell; bottom-nav NavHost (`focus`, `apps`, `setup`) |
| [`ui/screens/WelcomeScreen.kt`](app/src/main/java/com/tapfocus/app/ui/screens/WelcomeScreen.kt) | `WelcomeScreen` (41), `WelcomeStep` (145), `StepRule` (174) | First-run poster; `onStart` → `completeOnboarding()` |
| [`ui/screens/FocusScreen.kt`](app/src/main/java/com/tapfocus/app/ui/screens/FocusScreen.kt) | `FocusScreen` (99), `SessionCard` (300), `SessionStat` (470), `SetupWarningCard` (499), `ChoiceChip` (545), `TagCard` (566), `PausedAppsCard` (701), `formatClock` (797) | Home tab: session countdown/end dialog, duration chips, tag card, paused apps, setup issues |
| [`ui/screens/AppsScreen.kt`](app/src/main/java/com/tapfocus/app/ui/screens/AppsScreen.kt) | `AppsScreen` (74), `AppRow` (226) | App picker with search; toggles `blocked_packages`; active-session banner |
| [`ui/screens/SetupScreen.kt`](app/src/main/java/com/tapfocus/app/ui/screens/SetupScreen.kt) | `SetupScreen` (80), `SetupItem` (354), `DeveloperTestModeCard` (444), `SquareSwitch` (569), `NumberedLine` (597), `Bullet` (613) | Setup checklist, accessibility disclosure dialog, Developer/Test Mode, instructions |
| [`ui/BlockScreen.kt`](app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt) | `BlockScreen` (49) | Pause-screen UI rendered in the overlay |
| [`ui/Components.kt`](app/src/main/java/com/tapfocus/app/ui/Components.kt) | `HeadingPart`, `BrandMark`, `SectionLabel` (89), `IndexLabel`, `StatusBadge`, `PosterHeading`, `FlatCard`, `PosterButton`, `PosterOutlinedButton`, `IndexTile` (266), `MetaLine`, `IndexNumber` (324) | Shared editorial UI pieces. `SectionLabel`, `IndexTile`, `IndexNumber` are unused. |
| [`ui/theme/Theme.kt`](app/src/main/java/com/tapfocus/app/ui/theme/Theme.kt) | logo palette (`LogoBlack`, `LogoWhite`, `Lime`, `OnLime`), theme-aware colour tokens (`Paper`, `CardColor`, `Ink`, `Forest`, …), font families (`ArchivoFamily`, `BarlowCondensedFamily`, `InstrumentSerifFamily`), `AppTypography`, `AppShapes`, light/dark schemes, `resolveDarkTheme`, `ApplySystemBars`, `TapFocusTheme(darkTheme)` | Palette/typography/shapes. Brand colours come from the logo: black, warm white `#F7F5EE`, lime `#C6F13A`. `Forest` is the theme accent (lime in dark, dark lime `0xFF4F6600` in light for readable text). |

### Utilities

| File | Key symbols (line) | Role |
|---|---|---|
| [`util/AppCatalog.kt`](app/src/main/java/com/tapfocus/app/util/AppCatalog.kt) | `AppEntry`, `loadLaunchableApps` (19), `launchablePackages` (36), `appIdentity` (39), `homePackages` (49), `launcherActivities` (57) | Installed-app discovery, labels, icons; exclusions (self, Settings, home packages) |
| [`util/SystemAccess.kt`](app/src/main/java/com/tapfocus/app/util/SystemAccess.kt) | `SystemAccess` (22), `readSystemAccess` (29), `isAccessibilityEnabled` (40), `rememberSystemAccess` (58), `openAccessibilitySettings` (72), `openNfcSettings` (76), `requestBatteryExemption` (81) | Permission/NFC/battery state reads and settings intents |

### Tests

| File | Coverage | Notes |
|---|---|---|
| [`app/src/test/java/com/tapfocus/app/SessionLogicTest.kt`](app/src/test/java/com/tapfocus/app/SessionLogicTest.kt) | 7 JVM unit tests around `toggleSession` and `formatRemaining` | Tests: first tap starts with snapshot (L21), second tap ends (L37), wrong/missing tags (L46), debounce (L59), expired session replaced (L74), simulated tag toggle/debounce (L85), time formatting. No instrumentation/UI/NFC/Accessibility tests. |

### Resources and manifest

| File | Content |
|---|---|
| [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) | Permissions `NFC`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; optional NFC feature; `<queries>` MAIN/LAUNCHER + MAIN/HOME; components `MainActivity`, `NfcScanActivity`, `FocusAccessibilityService`, `BootReceiver`; `allowBackup=false`; `TapFocusApp` |
| [`app/src/main/res/xml/accessibility_service_config.xml`](app/src/main/res/xml/accessibility_service_config.xml) | `typeWindowStateChanged`, `feedbackGeneric`, `flagDefault`, `canRetrieveWindowContent=false`, `notificationTimeout=100`, settings activity = MainActivity |
| [`app/src/main/res/xml/nfc_tech_filter.xml`](app/src/main/res/xml/nfc_tech_filter.xml) | Tech lists: NfcA, NfcB, NfcF, NfcV, IsoDep, Ndef, NdefFormatable, MifareClassic, MifareUltralight |
| [`app/src/main/res/values/strings.xml`](app/src/main/res/values/strings.xml) | `app_name`, `tag_scan_label`, `accessibility_label`, `accessibility_description` |
| `app/src/main/res/font/` | `archivo_400..900`, `barlow_condensed_600/700`, `instrument_serif_400`, `instrument_serif_italic` |
| `app/src/main/res/values/colors.xml`, `themes.xml`, `drawable/ic_launcher_foreground.xml`, `drawable/ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/ic_launcher.xml` | Launcher icon (black adaptive background, white/lime vector mark, monochrome variant) and base theme resources |

---

## 3. Graphify artifacts

Installed tool: `graphify 0.9.131` (PyPI package `graphifyy`), installed with `uv tool install
graphifyy` after `pip install --user uv` (no `uv`/`pipx` in the base image; Python 3.12.3 is
compatible with Graphify's Python 3.11.5–3.14 requirement).

| Artifact | Tracked? | Purpose |
|---|---|---|
| `graphify-out/graph.json` | Yes (commit it) | Queryable graph used by `graphify query/path/explain/...` and MCP |
| `graphify-out/GRAPH_REPORT.md` | Yes (commit it) | Human-readable summary: freshness, god nodes, communities, gaps |
| `graphify-out/graph.html` | Yes (commit it) | Interactive graph view |
| `graphify-out/manifest.json` | Yes (commit it) | File hash manifest used by incremental `graphify update` |
| `graphify-out/cache/` | **No** — in `.gitignore` | Extraction cache; rebuildable |
| `graphify-out/.graphify_*` sidecars | **No** — in `.gitignore` | Regenerated metadata; safe to ignore or rebuild |
| `.agents/skills/graphify/` | Yes (commit it) | Project-scoped skill files for generic Agent-Skills agents (written by `graphify install --platform agents --project`) |

Graph facts (from `GRAPH_REPORT.md` and `graphify god-nodes`):

- Refreshed with `graphify update .` after the audit and logo/theme changes (working tree on
  commit `c9d3e672` plus uncommitted changes) on 2026-12-20; **455 nodes, 1315 edges, 18 communities**
  (6 shown, 12 thin omitted); 99% `EXTRACTED`, 1% `INFERRED`.
- Extraction command:

  ```bash
  graphify extract . --code-only \
    --exclude analysis --exclude apk --exclude tools \
    --exclude .ta-avd --exclude .verify --exclude .gradle --exclude .kotlin
  graphify cluster-only . --no-label
  ```

- Code coverage: the 19 Kotlin files under `app/src/main/java` and `app/src/test/java` are
  extracted. `app/build.gradle.kts` produces a syntax-error warning at line 7 and no symbols;
  root `build.gradle.kts`/`settings.gradle.kts` yield no symbols; `gradlew` is scanned as shell.
- **Not in the graph:** `AndroidManifest.xml`, all XML resources (`res/xml`, `values`, layouts),
  fonts, Markdown docs (semantic extraction was skipped with `--code-only`), and the gitignored
  `analysis/`, `apk/`, `tools/` directories. Read those files directly.
- Community labels are unnamed (`Community 0`…`Community 18`). Sizes and dominant content:
  0 = 52 (accessibility service, application, boot receiver, app catalog);
  1 = 47 (screens/components); 2 = 34 (FocusStore, app shell); 3 = 32 (SessionLogic + tests);
  4 = 27 (overlay); 5 = 25 (Focus/Setup UI symbols); 6 = 22 (SystemAccess); 7 = 21
  (NfcScanActivity); 8–14 = per-file Compose/theme symbols; 15–18 = Gradle wrapper/scripts.
- God nodes: `FocusStore` (26), `FocusScreen()` (23), `SetupScreen()` (23), `NfcScanActivity`
  (20), `PosterHeading()` (18), `FocusData` (17), `Session` (17), `BrandMark()` (16),
  `FocusAccessibilityService` (15), `FlatCard()` (15). `FocusData` and `FocusStore` are the
  highest-betweenness bridges.

---

## 4. Querying and refreshing the graph

Run these from the repo root (add `$HOME/.local/bin` to `PATH` if `graphify` is not found):

```bash
# Broad question → token-budgeted subgraph
graphify query "session toggle accessibility overlay" --budget 1500

# Precise lookups
graphify def "FocusStore"                          # definition site
graphify callers "KeyEvent" --depth 2              # call sites / dependents
graphify callees "toggleSession"
graphify chain "toggleByTag" "toggleSession"       # call path
graphify importers "FocusStore"
graphify outline app/src/main/java/com/tapfocus/app/data/FocusStore.kt
graphify explain "FocusAccessibilityService" --all
graphify affected "Session"                        # what touches Session
graphify path "FocusStore" "FocusAccessibilityService" --undirected

# JSON / HTML regeneration
graphify export html
graphify god-nodes --top 12
```

Refresh rules:

- After **any Kotlin code change** (even comments/renames): `graphify update .` — re-extracts
  changed files, no API key or model cost.
- After deleting/moving many files: `graphify extract . --code-only --force` with the exclusion
  flags above, then `graphify cluster-only . --no-label` (or `--force` variant).
- After changing manifest/XML/docs: these are not in the code graph; update the Markdown docs
  (`ARCHITECTURE.md`, `FLOWS.md`, `KNOWN_ISSUES.md`) directly and note the change.
- The graph is a **navigation aid, not proof**: every edge carries a confidence tag
  (`EXTRACTED`/`INFERRED`/`AMBIGUOUS`), and the extractor has known gaps (Gradle scripts, XML,
  Compose call sites that are indirect). Read the source file and line before editing.

Exit codes for `query`/`explain`/`path`: `0` answer, `3` ambiguous name (candidates printed),
`4` no match.

---

## 5. Documentation index

| Document | What it answers |
|---|---|
| [ARCHITECTURE.md](ARCHITECTURE.md) | What each component does, inputs/outputs, permissions, DataStore schema, state machine, dependencies |
| [CODEBASE_MAP.md](CODEBASE_MAP.md) | Where every file and symbol lives; how to query/refresh the graph |
| [FLOWS.md](FLOWS.md) | End-to-end traces for 15 user/system journeys with file:line references |
| [DECISIONS.md](DECISIONS.md) | Why the architecture looks this way, and whether each decision is implemented or only documented |
| [KNOWN_ISSUES.md](KNOWN_ISSUES.md) | Gaps, unverified behaviour, unused code, doc drift, risks |
| [AGENTS.md](AGENTS.md) | Persistent rules for coding agents working in this repo |
