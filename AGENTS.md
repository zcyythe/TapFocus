# AGENTS.md — TapFocus agent instructions

Persistent instructions for coding agents working in this repository. Follow these rules in every
session.

## 1. Start from the knowledge system

This repo has a Graphify knowledge graph and curated architecture docs. Use them **before**
broad source exploration.

| Question | Read / run |
|---|---|
| What does each component do? Data schema, states, permissions | [ARCHITECTURE.md](ARCHITECTURE.md) |
| Where is a file or symbol? How do I query/refresh the graph? | [CODEBASE_MAP.md](CODEBASE_MAP.md) |
| How does a user/system flow execute end to end? | [FLOWS.md](FLOWS.md) |
| Why is the code structured this way? | [DECISIONS.md](DECISIONS.md) |
| What is unverified, unused, stale or risky? | [KNOWN_ISSUES.md](KNOWN_ISSUES.md) |
| Structural map of the Kotlin code | `graphify-out/graph.json`, `graphify-out/GRAPH_REPORT.md` |

**Rules**

1. **Consult Graphify before broad source-code exploration.** If `graphify-out/graph.json`
   exists, query it first. Do not start with a full-repo grep/read.
2. **Use targeted graph queries to locate relevant files and dependencies.** Run from the repo
   root (add `$HOME/.local/bin` to `PATH` if `graphify` is not found):

   ```bash
   graphify query "session toggle accessibility overlay" --budget 1500
   graphify def "FocusStore"
   graphify callers "KeyEvent" --depth 2
   graphify callees "toggleSession"
   graphify chain "toggleByTag" "toggleSession"
   graphify importers "FocusStore"
   graphify outline app/src/main/java/com/tapfocus/app/data/FocusStore.kt
   graphify explain "FocusAccessibilityService" --all
   graphify affected "Session"
   ```

   The graph covers **Kotlin only** (19 files under `app/src/main/java` and `app/src/test/java`).
   `AndroidManifest.xml`, `res/xml`, `res/values`, fonts and Markdown are **not** in the graph —
   read those files directly. Gradle scripts are also not represented.
3. **Read the actual source file before modifying code.** Every graph edge has a confidence tag
   (`EXTRACTED` / `INFERRED` / `AMBIGUOUS`). Open the cited file and line, confirm the behaviour,
   and trust the source over the graph or the docs when they disagree.
4. **Never assume the graph is perfectly current.** Check `GRAPH_REPORT.md` ("Built from commit")
   against `git rev-parse --short HEAD`, and remember the working tree may have uncommitted
   changes. If the graph lacks a symbol you know exists, it is stale or the file type is not
   covered. Treat the graph as navigation, not proof.
5. **Update the graph after structural code changes** (new/renamed/moved/deleted Kotlin files,
   new classes/functions, changed call relationships):

   ```bash
   graphify update .
   ```

   After deleting or moving files, do a forced rebuild:

   ```bash
   graphify extract . --code-only \
     --exclude analysis --exclude apk --exclude tools \
     --exclude .ta-avd --exclude .verify --exclude .gradle --exclude .kotlin --force
   graphify cluster-only . --no-label
   ```

   Then update the affected Markdown docs (`ARCHITECTURE.md`, `CODEBASE_MAP.md`, `FLOWS.md`,
   `KNOWN_ISSUES.md`, `DECISIONS.md`) in the same change. Manifest/XML changes cannot be
   refreshed in the graph; update the docs directly.
6. **Never claim something is tested unless it was actually tested.** Say exactly what you ran
   (command + result) and what you did not run. A build or JVM unit test does not test NFC,
   Accessibility blocking, overlay, reboot or permission flows on a device. Unit tests exist only
   in `app/src/test/java/com/tapfocus/app/SessionLogicTest.kt`.

## 2. Project facts and conventions

- **Platform:** single-module Android app, Kotlin + Jetpack Compose, package `com.tapfocus.app`.
  `minSdk 26`, `targetSdk 35`, `versionName 1.0.2`, `versionCode 3`.
- **Offline by design:** no `INTERNET` permission, no accounts, no backend, no analytics. Do not
  add network calls or SDKs without an explicit request.
- **Source roots:**
  - `app/src/main/java/com/tapfocus/app/` — app code (data, nfc, service, receiver, ui, util)
  - `app/src/test/java/com/tapfocus/app/` — JVM tests
  - `app/src/main/res/` — fonts, colours, themes, strings, XML configs
- **Key files:**
  - Session rules: [data/SessionLogic.kt](app/src/main/java/com/tapfocus/app/data/SessionLogic.kt)
    (`toggleSession`, `Session`, `SessionOrigin`, `TagAction`, `SCAN_DEBOUNCE_MS = 2000`).
  - Persistence + mutation: [data/FocusStore.kt](app/src/main/java/com/tapfocus/app/data/FocusStore.kt)
    (DataStore `tapfocus`; keys defined in `FocusStore.Keys`). Keep existing key names stable.
  - NFC entry: [nfc/NfcScanActivity.kt](app/src/main/java/com/tapfocus/app/nfc/NfcScanActivity.kt)
    (configure mode UI + tag-mode toggle).
  - Blocking: [service/FocusAccessibilityService.kt](app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt)
    and [service/BlockOverlay.kt](app/src/main/java/com/tapfocus/app/service/BlockOverlay.kt).
  - App shell/UI: [ui/FocusApp.kt](app/src/main/java/com/tapfocus/app/ui/FocusApp.kt),
    `ui/screens/*`, [ui/BlockScreen.kt](app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt),
    [ui/Components.kt](app/src/main/java/com/tapfocus/app/ui/Components.kt),
    [ui/theme/Theme.kt](app/src/main/java/com/tapfocus/app/ui/theme/Theme.kt).
  - System helpers: [util/AppCatalog.kt](app/src/main/java/com/tapfocus/app/util/AppCatalog.kt),
    [util/SystemAccess.kt](app/src/main/java/com/tapfocus/app/util/SystemAccess.kt).
  - Manifest and permissions: [AndroidManifest.xml](app/src/main/AndroidManifest.xml).
- **Do not edit** `analysis/`, `apk/`, `tools/` — gitignored local artifacts, not app code.
- **Do not expose secrets or signing credentials.** `keystore.properties`, `*.jks`, `.env*` are
  gitignored. Never print, commit, or paste their values. Signing config reads
  `keystore.properties` or `TAPFOCUS_*` environment variables.
- **Do not change existing release versions** (`versionCode`, `versionName`) unless explicitly
  asked.
- **Do not change app behaviour for a visual/copy change.** The current working tree contains an
  uncommitted "editorial poster" restyle that intentionally touches only UI/theme/fonts; keep
  session, persistence, NFC, service, and receiver behaviour intact.
- **UI conventions (logo theme):** flat 2–4 dp corners, no shadows/gradients, local fonts
  (Archivo, Barlow Condensed, Instrument Serif), palette tokens in `Theme.kt`. Brand colours
  come from the logo: black, warm white `#F7F5EE`, lime `#C6F13A`. `Forest` is the theme
  accent (lime in dark mode, dark lime `#4F6600` for readable text in light mode). Theme
  tokens are `@Composable` getters, so screens switch with light/dark mode. Theme choice is
  saved as `ThemeMode` (`SYSTEM`/`LIGHT`/`DARK`) and set in Setup → Appearance.
- **Build environment (this VM, if not already installed):** JDK 17 at `/tmp/ta-jdk`, Android SDK
  at `/tmp/ta-android-sdk`, Gradle user home `/tmp/ta-gradle`:

  ```bash
  export JAVA_HOME=/tmp/ta-jdk ANDROID_HOME=/tmp/ta-android-sdk GRADLE_USER_HOME=/tmp/ta-gradle
  export PATH=/tmp/ta-jdk/bin:$PATH
  ./gradlew assembleDebug          # debug APK → app/build/outputs/apk/debug/app-debug.apk
  ./gradlew testDebugUnitTest      # 7 JVM tests in SessionLogicTest
  ```

  Run the smallest check that covers your change. If you change Kotlin logic, run
  `./gradlew testDebugUnitTest`; if you change app code/resources, run `./gradlew assembleDebug`.
  Report the real result; do not say "tested" for flows that were not executed on a device.

## 3. Knowledge-system maintenance

- `graphify-out/graph.json`, `GRAPH_REPORT.md`, `graph.html`, `manifest.json` and
  `.agents/skills/graphify/` are tracked. `graphify-out/cache/` is ignored.
- `.graphify_*` sidecars are regenerable; do not hand-edit generated files.
- When you learn a new durable fact (a new flow, a constraint, a known failure), update the
  matching doc rather than leaving it only in chat. Keep implemented vs unverified claims
  separate.
- If the graph and docs disagree with source, source wins; fix the docs (and refresh the graph)
  in the same change.
