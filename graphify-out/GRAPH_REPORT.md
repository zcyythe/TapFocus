# Graph Report - 00a581588fd124d7566f7a34  (2026-12-20)

## Corpus Check
- 26 files · ~56,306 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 26 file(s) not represented in the graph (top: .ttf 10, .xml 9, (none) 2)
- WARNING: 26 of 68 files seen (38%) have no supported extractor and are missing from this graph entirely. It may look complete while representing only part of the codebase.

## Summary
- 455 nodes · 1315 edges · 18 communities (7 shown, 11 thin omitted)
- Extraction: 99% EXTRACTED · 1% INFERRED · 0% AMBIGUOUS · INFERRED: 11 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `c9d3e672`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- FocusAccessibilityService.kt
- FocusScreen
- FocusStore
- Session
- BlockOverlay.kt
- SystemAccess.kt
- NfcScanActivity
- FocusApp.kt
- Theme.kt
- MainActivity.kt

## God Nodes (most connected - your core abstractions)
1. `FocusStore` - 32 edges
2. `Session` - 28 edges
3. `SetupScreen()` - 25 edges
4. `FocusScreen()` - 23 edges
5. `AuditLogicTest` - 21 edges
6. `toggleSession()` - 20 edges
7. `FocusData` - 19 edges
8. `NfcScanActivity` - 19 edges
9. `PosterHeading()` - 18 edges
10. `FocusAccessibilityService` - 18 edges

## Surprising Connections (you probably didn't know these)
- `BlockScreen()` --calls--> `BrandMark()`  [INFERRED]
  app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt → app/src/main/java/com/tapfocus/app/ui/Components.kt
- `BlockScreen()` --calls--> `HeadingPart`  [INFERRED]
  app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt → app/src/main/java/com/tapfocus/app/ui/Components.kt
- `BlockScreen()` --calls--> `PosterHeading()`  [INFERRED]
  app/src/main/java/com/tapfocus/app/ui/BlockScreen.kt → app/src/main/java/com/tapfocus/app/ui/Components.kt
- `resolveDarkTheme()` --references--> `ThemeMode`  [EXTRACTED]
  app/src/main/java/com/tapfocus/app/ui/theme/Theme.kt → app/src/main/java/com/tapfocus/app/data/FocusStore.kt
- `FocusData` --references--> `Session`  [EXTRACTED]
  app/src/main/java/com/tapfocus/app/data/FocusStore.kt → app/src/main/java/com/tapfocus/app/data/SessionLogic.kt

## Import Cycles
- None detected.

## Communities (18 total, 11 thin omitted)

### Community 0 - "FocusAccessibilityService.kt"
Cohesion: 0.06
Nodes (10): BootReceiver, FocusAccessibilityService, TapFocusApp, AppRow(), AppEntry, appIdentity(), homePackages(), launchablePackages() (+2 more)

### Community 1 - "FocusScreen"
Cohesion: 0.11
Nodes (35): FocusData, formatRemaining(), formatUid(), BrandMark(), FlatCard(), HeadingPart, IndexLabel(), IndexNumber() (+27 more)

### Community 2 - "FocusStore"
Cohesion: 0.07
Nodes (9): FocusStore, Keys, StoreRead, Failed, Ok, ThemeMode, DARK, LIGHT (+1 more)

### Community 3 - "Session"
Cohesion: 0.07
Nodes (30): DeveloperModeReconcile, expiryDelayMs(), formatTagUid(), isValidTagUid(), normalizeUid(), reconcileDeveloperMode(), Session, SessionOrigin (+22 more)

### Community 4 - "BlockOverlay.kt"
Cohesion: 0.11
Nodes (4): BlockOverlayHost, FrameLayout, OverlayOwner, BlockScreen()

### Community 6 - "SystemAccess.kt"
Cohesion: 0.10
Nodes (8): accessibilityComponentMatches(), isAccessibilityListed(), isAccessibilityEnabled(), openAccessibilitySettings(), openNfcSettings(), readSystemAccess(), rememberSystemAccess(), requestBatteryExemption()

### Community 12 - "Theme.kt"
Cohesion: 0.09
Nodes (7): FocusApp(), MainShell(), PosterBottomBar(), rememberSessionActive(), ApplySystemBars(), resolveDarkTheme(), TapFocusTheme()

## Knowledge Gaps
- **17 isolated node(s):** `SYSTEM`, `LIGHT`, `DARK`, `NONE`, `PHYSICAL` (+12 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 118 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **11 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Session` connect `Session` to `FocusAccessibilityService.kt`, `FocusScreen`, `FocusApp.kt`, `Theme.kt`?**
  _High betweenness centrality (0.117) - this node is a cross-community bridge._
- **What connects `SYSTEM`, `LIGHT`, `DARK` to the rest of the system?**
  _17 weakly-connected nodes found - possible missing edges._
- **Should `FocusAccessibilityService.kt` be split into smaller, more focused modules?**
  _Cohesion score 0.06312098188194039 - nodes in this community are weakly interconnected._
- **Why does `FocusStore` connect `FocusStore` to `FocusAccessibilityService.kt`, `FocusScreen`, `Session`, `SetupScreen.kt`, `FocusApp.kt`, `AppsScreen.kt`, `Theme.kt`?**
  _High betweenness centrality (0.086) - this node is a cross-community bridge._
- **Should `FocusScreen` be split into smaller, more focused modules?**
  _Cohesion score 0.10839598997493734 - nodes in this community are weakly interconnected._
- **Why does `FocusData` connect `FocusScreen` to `FocusAccessibilityService.kt`, `FocusStore`, `Session`, `SetupScreen.kt`, `FocusApp.kt`, `AppsScreen.kt`, `Theme.kt`?**
  _High betweenness centrality (0.080) - this node is a cross-community bridge._
- **Should `FocusStore` be split into smaller, more focused modules?**
  _Cohesion score 0.06504065040650407 - nodes in this community are weakly interconnected._