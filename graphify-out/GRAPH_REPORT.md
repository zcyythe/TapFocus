# Graph Report - 00a581588fd124d7566f7a34  (2026-12-19)

## Corpus Check
- cluster-only mode — file stats not available

## Summary
- 375 nodes · 1088 edges · 19 communities (6 shown, 13 thin omitted)
- Extraction: 99% EXTRACTED · 1% INFERRED · 0% AMBIGUOUS · INFERRED: 7 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `8a32fe71`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- Community 0
- Community 1
- Community 2
- Community 3
- Community 4
- Community 5
- Community 6
- Community 7
- Community 9
- Community 13
- Community 14

## God Nodes (most connected - your core abstractions)
1. `FocusStore` - 26 edges
2. `FocusScreen()` - 23 edges
3. `SetupScreen()` - 23 edges
4. `NfcScanActivity` - 20 edges
5. `PosterHeading()` - 18 edges
6. `FocusData` - 17 edges
7. `Session` - 17 edges
8. `BrandMark()` - 16 edges
9. `FocusAccessibilityService` - 15 edges
10. `FlatCard()` - 15 edges

## Surprising Connections (you probably didn't know these)
- `FocusAccessibilityService` --calls--> `FocusData`  [EXTRACTED]
  app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt → app/src/main/java/com/tapfocus/app/data/FocusStore.kt
- `FocusAccessibilityService` --references--> `BlockOverlayHost`  [EXTRACTED]
  app/src/main/java/com/tapfocus/app/service/FocusAccessibilityService.kt → app/src/main/java/com/tapfocus/app/service/BlockOverlay.kt
- `TapFocusApp` --references--> `FocusStore`  [EXTRACTED]
  app/src/main/java/com/tapfocus/app/TapFocusApp.kt → app/src/main/java/com/tapfocus/app/data/FocusStore.kt
- `FocusData` --references--> `Session`  [EXTRACTED]
  app/src/main/java/com/tapfocus/app/data/FocusStore.kt → app/src/main/java/com/tapfocus/app/data/SessionLogic.kt
- `FocusData` --references--> `SessionOrigin`  [EXTRACTED]
  app/src/main/java/com/tapfocus/app/data/FocusStore.kt → app/src/main/java/com/tapfocus/app/data/SessionLogic.kt

## Import Cycles
- None detected.

## Communities (19 total, 13 thin omitted)

### Community 0 - "Community 0"
Cohesion: 0.07
Nodes (10): BootReceiver, FocusAccessibilityService, TapFocusApp, AppRow(), AppEntry, appIdentity(), homePackages(), launchablePackages() (+2 more)

### Community 1 - "Community 1"
Cohesion: 0.12
Nodes (32): FocusData, formatUid(), BlockScreen(), BrandMark(), FlatCard(), HeadingPart, IndexLabel(), IndexNumber() (+24 more)

### Community 2 - "Community 2"
Cohesion: 0.08
Nodes (5): FocusStore, Keys, FocusApp(), MainShell(), PosterBottomBar()

### Community 3 - "Community 3"
Cohesion: 0.13
Nodes (16): formatRemaining(), normalizeUid(), Session, SessionOrigin, NONE, PHYSICAL, SIMULATED, TagAction (+8 more)

### Community 4 - "Community 4"
Cohesion: 0.12
Nodes (3): BlockOverlayHost, FrameLayout, OverlayOwner

### Community 6 - "Community 6"
Cohesion: 0.13
Nodes (7): isAccessibilityEnabled(), openAccessibilitySettings(), openNfcSettings(), readSystemAccess(), rememberSystemAccess(), requestBatteryExemption(), SystemAccess

## Knowledge Gaps
- **8 isolated node(s):** `NONE`, `PHYSICAL`, `SIMULATED`, `Ended`, `Ignored` (+3 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 99 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **13 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `FocusData` connect `Community 1` to `Community 0`, `Community 2`, `Community 3`, `Community 5`, `Community 9`, `Community 11`?**
  _High betweenness centrality (0.101) - this node is a cross-community bridge._
- **What connects `NONE`, `PHYSICAL`, `SIMULATED` to the rest of the system?**
  _8 weakly-connected nodes found - possible missing edges._
- **Should `Community 0` be split into smaller, more focused modules?**
  _Cohesion score 0.06862745098039216 - nodes in this community are weakly interconnected._
- **Why does `FocusStore` connect `Community 2` to `Community 0`, `Community 1`, `Community 3`, `Community 5`, `Community 9`, `Community 11`?**
  _High betweenness centrality (0.095) - this node is a cross-community bridge._
- **Should `Community 1` be split into smaller, more focused modules?**
  _Cohesion score 0.12025901942645699 - nodes in this community are weakly interconnected._
- **Why does `NfcScanActivity` connect `Community 7` to `Community 1`, `Community 5`, `Community 8`?**
  _High betweenness centrality (0.071) - this node is a cross-community bridge._
- **Should `Community 2` be split into smaller, more focused modules?**
  _Cohesion score 0.0784313725490196 - nodes in this community are weakly interconnected._