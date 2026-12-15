# ScreenZen — Unknowns, Limits of Evidence, and Open Questions

Version `com.screenzen` 2.9.7 (198). Analysis date: 2026-12-15.

This file states exactly what could **not** be established in this planning phase. Every document refers here for unverified claims.

---

## 1. Method limits (apply to all seven documents)

| Limit | Detail | Effect |
|---|---|---|
| **No runtime observation** | No Android device, emulator, or ADB was available in the workspace. No screenshot, no live tap-through, no permission dialogs, no timing measurement. | All runtime behaviour (overlay latency, detection accuracy, service restart, OEM behavior, NFC delivery, force-stop behavior) is **UNKNOWN or INFERRED**, never observed. |
| **Static APK analysis only** | APK was decompiled with JADX 1.5.1 (full run reached ~94% before OOM; missing classes recovered with `--single-class`) and with REA 7.1.0 (JADX headless MCP 0.8.0, apktool 2.12.0). | Some classes/bodies were not decompiled: `JADX: "Method dump skipped"` or files absent. |
| **R8 obfuscation** | Packages renamed to single letters (`A9`, `s9`, `O9`, `F4`, `ka`, `E4`, `H4`, `C9`, `La`, `Rb`, `i`, `e6`). Kotlin coroutine state machines (`O9.C0533p`, `s9.k0`, `A9.X`) are hard to read. | Several control-flow paths are known only by call site and log strings. |
| **APK source** | `com.screenzen@2.9.7` XAPK came from the APKPure mirror via `apkeep 1.1.0` (Play blocked direct download). Base APK SHA-256 `b303942e…9362`. REA did **not** verify the signature (`signature_verification: not_performed`). | The mirror build could differ from the Play build. No malware/tamper check was done. |
| **No web-app/backend access** | ScreenZen's backend (Firebase project, config endpoints, Halo services) was not inspected. Privacy policy and Play listing were read only as public statements. | Cloud behaviour, remote config keys/semantics, and server-side events are **UNKNOWN**. |
| **No screenshots** | User asked for "screens". Only static layouts/strings exist; no rendered images can be supplied from this environment. | Visual design must be recreated from XML structure; exact spacing/colors/images were not reviewed. |
| **Skill setup is ephemeral** | REA tools were installed to `/tmp` (JDK 17, JADX jars, apktool, `rea-agents` 7.1.0, `apkeep`) and the `find-skills` / `reverse-engineer-anything` skills were saved to the account. Runner restarts can remove `/tmp` tools. Workspace artifacts (`apk/`, `analysis/`) persist. | Listing tools/inventory for details. |

---

## 2. Missing decompiled code (highest-value unknowns)

| Class / method | Why it matters | Status | How to resolve |
|---|---|---|---|
| `O9.C0533p.invokeSuspend` (`O9.p`) | Main accessibility-event decision coroutine: how a window event becomes a block/allowed decision | JADX: method body skipped | Re-decompile single class with a larger heap or use smali (`baksmali`/apktool `smali` output) |
| `s9.k0` / `MyAccessibilityService.s(...)` | Continuation of event handling; calls into `s9` helpers | Only stub recovered | Same as above |
| `s9.Z`, `s9.a0` | Site/Halo coroutine entry points | Bodies not recovered | smali read of `A9/Y` and `s9` helpers |
| `A9.X` | Unlock bookkeeping coroutine (writes unlock state, increments opens) | Body not recovered | smali read; look for Room DAO calls |
| `A9.Y.o/p/q` | Show/update/cleanup helper methods of overlay controller | JADX skipped methods | smali read |
| `A9.h` (DAO impl) full methods | Exact table names, queries, relations | Only parts visible (UPDATE GroupTable SQL) | smali or Room schema inference from annotations |
| `AppObserverService` polling loop period | The delayed Runnable is 400 ms (start), but the repeating period is not confirmed | Not recovered | Read smali of the Runnable class (`RunnableC2498t` in AppObserverService) |
| `SplashActivity` logic | Deep-link and reset flow | Decompilation failed (exit=1); class file in `analysis/jadx_extra/` partial | smali read |
| `Halo` classes | BLE/UWB ranging, classification thresholds | Mostly not reviewed (out of scope) | Full REA trace |
| `J0` helper methods | Permission/precondition checks (`J0.L`, `J0.P`, `J0.C`, `J0.z`, `J0.D`) | Methods obfuscated/short names; semantics inferred from call sites | smali read or dynamic test |

---

## 3. Specific unknowns in ScreenZen behaviour

### 3.1 Blocking engine
- Exact rule-evaluation algorithm and precedence (schedule vs limit vs cooldown vs grace vs site).
- Whether app blocking still works fully when Accessibility is disabled. Evidence: string `accessibility_killed_message` ("App blocking still works…") and notification "App blocking still works" → strongly suggests Yes; but the code shows both a11y and polling call into the overlay path. **Runtime test required.**
- Behaviour when Usage access is revoked while a session/rule is active.
- Overlay timing: delay from app open to overlay visible; whether the app content is briefly visible; behaviour on cold start vs warm start.
- Whether the overlay suppresses Home/Recents or only Back; whether `ivCloseOverlay` does anything in app overlay vs Halo/Event overlay.
- Whether an unlocked app that goes to background and returns within `unlockTime` is allowed (expected yes) and how `appLockedAt` is updated.
- Whether the pause overlay shows over the lock screen or keyguard (flags do not include `FLAG_SHOW_WHEN_LOCKED`; likely not).
- Behaviour for split-screen / floating windows beyond the logged `FLOATING_FOCUS check`.
- Handling of work-profile apps, cloned apps (dual apps), and secondary users.
- Handling of uninstalled/updated apps that remain in a group.
- Whether the system "Settings" app or package installer can be blocked (own app cannot be blocked; Settings likely excluded by list selection?).
- Shorts/Reels detection algorithm, constants (3000, 60, 500, 20, 5, 1500), browser URL extraction, keyword matching rules.
- Exact site redirect mechanism (web page vs overlay vs `www.google.com` redirect).

### 3.2 Session/state management
- Room database file name, schema version, migration policy, encryption.
- How daily counters reset (`RESET_APP_OPEN_TIMING` default/options; `DailyPulseWorker` logic).
- Semantics of `countOpenType` and quick-unlock 0.5 opens rounding.
- How `GroupExerciseScheduleDBModel` rows encode window type (Strict/Limit/Break) and overnight windows.
- How group enable/disable and `groupDisableUntil` interact with schedules (does disable skip schedules?).
- Unlock coroutine `A9.X` exact writes and the meaning of `appLockedAt` vs `appUnlockedAt`.
- Event commitment data source (remote config/Firestore), schedule, allowlist mechanics.
- Halo distance/range logic, classification, transition window, diagnostics format.

### 3.3 Reliability
- Force-stop recovery: expected Android behaviour (no restart until launch), but ScreenZen's own recovery path (if any) was not observed.
- OEM-specific behaviour (MIUI, One UI, ColorOS, etc.): not testable here.
- Exact watchdog alarm intervals and status thresholds; the UI status text lists 1/5/10/15 min, but exact mapping to request codes `hash+1001..1004` is INFERRED.
- Whether `AppLockedBroadcastReceivers` with empty `onReceive` is a legacy leftover or relies on manifest-declared side effects.
- `Advanced Protection` detection details on Android 16+: only permission, string, and helper references; runtime effect unverified.
- Exact WorkManager constraints/periods for `ServiceRestartWorkManager`, `DailyPulseWorker`, `NotificationWorker` (6 h and 1 h confirmed for app config and Halo sync).
- Whether the foreground service notification can be dismissed (Android 13+ users can dismiss FGS notifications; service still runs).

### 3.4 Permissions and policy
- Complete final list of manifest permissions (the summary above is from the manifest; some may be library-injected and not used).
- Which permissions are requested at runtime vs only declared (e.g., Bluetooth, camera, microphone, location are for Halo/cropping/bug recording; exact gating logic partly unread).
- Whether `QUERY_ALL_PACKAGES` is needed in addition to the launcher query (manifest declares both).
- Play policy compliance statements in the Play Console (not visible).
- Signature verification / APK provenance (see §1).

### 3.5 UI
- No rendered screenshots; colors, spacing, icons, animations, and exact layouts are not reviewed.
- Intro/onboarding pages content: only a few layouts exist; the rest may be code-constructed.
- Exact behaviour of many bottom sheets and spinners (settings ranges/defaults).
- Halo screens (30+ layouts) are listed by name only.
- Whether the app uses any Compose screens (dependencies contain Compose classes but the reviewed screens use XML/ViewBinding).

---

## 4. Open questions for our own product (decisions needed before build)

1. **Session rule:** can a second tag start a new session while one is active (replace) or should it be refused? (Recommended MVP: refuse and tell the user.)
2. **Timer:** should a session always have an end time, or is open-ended allowed? (Recommended: allow both; default 45 min.)
3. **Tag identity:** NDEF payload ID (recommended) vs raw UID? Do we support read-only tags?
4. **Strict session:** one global "Strict" toggle in MVP, or per-tag preset?
5. **End-session fallback:** notification action only, or also a "End session" button on the overlay? (Overlay button is a bypass risk; keep it out of strict mode.)
6. **Target SDK:** 35/36 vs 37 (ScreenZen targets 37). Pick the latest stable that is well tested on target devices.
7. **Distribution:** Play Store or direct APK? This changes whether Accessibility and `QUERY_ALL_PACKAGES` are worth including.
8. **OEM test devices:** which devices must pass for release (Xiaomi, Samsung, Pixel, OnePlus)?
9. **Pause alternatives in MVP or phase 2:** recommended phase 2.
10. **Data retention:** keep block history locally? If yes, for how long?

---

## 5. Evidence that would close the gaps

| Gap | Best next step |
|---|---|
| Runtime behaviour of blocking, overlay, watchdog | Run the APK on a physical Android device or emulator with Google APIs; capture `logcat` for tags `POLL foreground=`, `DECISION src=a11y`, `UNLOCK proceeding`; use `adb exec-out screencap` for screenshots |
| Non-decompiled bodies | Re-run JADX with `-Xmx3g`/`--single-class` or read smali from `apktool d` output; use REA `trace_android_references` from `A9.Y` and `s9.V` |
| Room DB name/schema | `adb shell run-as com.screenzen ls databases` (debug build or rooted device); or JADX annotations on `@Database` classes |
| Permission gating | Instrument with `adb shell appops` / `pm revoke` while running; observe logs and UI |
| API policy constraints | Read current Play Console policy pages for Accessibility, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `specialUse` FGS before submission |
| APK authenticity | Verify APK signature with `apksigner verify --print-certs` and compare with Play's signer certificate |

---

## 6. Confidence summary

| Topic | Overall confidence | Why |
|---|---|---|
| Package facts, manifest, permissions, components | High | Direct manifest/package inspection |
| Resource inventory (layouts, strings, navigation) | High for existence and IDs; Low for visual appearance | Static resources only |
| Blocking flow structure (detectors → overlay → controls) | High for structure; Medium for exact decision logic | Call sites, log strings, and decompiled `A9.Y`, `A9.T`, `s9.V`; some bodies missing |
| Storage model | High for column lists; Low for DB name/schema details | Room SQL and model classes seen; DB class not recovered |
| Watchdog/boot/WorkManager structure | Medium-High | Classes and prefs keys read; runtime thresholds partly inferred |
| Session/limit/schedule semantics | Medium | Field names + strings + UI; evaluation code missing |
| Runtime reliability and OEM behaviour | Low | Not tested |
| Halo/Event/analytics/billing | Low–Medium | Partially reviewed; out of scope |
| Our implementation spec | Plan-level | Based on public Android APIs; must be validated on device |
