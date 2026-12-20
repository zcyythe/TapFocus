package com.tapfocus.app

import com.tapfocus.app.data.SIMULATED_TAG_UID
import com.tapfocus.app.data.Session
import com.tapfocus.app.data.SessionOrigin
import com.tapfocus.app.data.TagAction
import com.tapfocus.app.data.ThemeMode
import com.tapfocus.app.data.expiryDelayMs
import com.tapfocus.app.data.formatTagUid
import com.tapfocus.app.data.isValidTagUid
import com.tapfocus.app.data.reconcileDeveloperMode
import com.tapfocus.app.data.toggleSession
import com.tapfocus.app.service.OverlayDirective
import com.tapfocus.app.service.overlayDirectiveFor
import com.tapfocus.app.util.isAccessibilityListed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditLogicTest {
    private val tag = "04:A2:1B:3C"
    private val t0 = 1_000_000L
    private val blocked = setOf("com.example.social")
    private val home = setOf("com.example.launcher")
    private val launchable = setOf("com.example.launcher", "com.example.social", "com.example.notes")
    private val active = Session(active = true, blockedPackages = blocked, startedAt = t0, endsAt = t0 + 60_000L)

    // --- Finding 7: wrong tag must not be hidden by the debounce of a previous valid scan ---

    @Test
    fun wrongTagInsideDebounceIsStillWrongTag() {
        val result = toggleSession(
            current = active,
            configuredTag = tag,
            scannedTag = "AA:BB:CC:DD",
            now = t0 + 500L,
            durationMinutes = 45,
            lastScanAt = t0,
        )
        assertEquals(TagAction.WrongTag, result.action)
        assertEquals(t0, result.lastScanAt)
        assertTrue(result.session.isActiveAt(t0 + 500L))
    }

    @Test
    fun matchingTagInsideDebounceIsStillIgnored() {
        val result = toggleSession(
            current = active,
            configuredTag = tag,
            scannedTag = tag.lowercase(),
            now = t0 + 1_999L,
            durationMinutes = 45,
            lastScanAt = t0,
        )
        assertEquals(TagAction.Ignored, result.action)
        assertEquals(t0, result.lastScanAt)
    }

    @Test
    fun matchingTagAtExactDebounceBoundaryEndsSession() {
        val result = toggleSession(
            current = active,
            configuredTag = tag,
            scannedTag = tag,
            now = t0 + 2_000L,
            durationMinutes = 45,
            lastScanAt = t0,
        )
        assertEquals(TagAction.Ended, result.action)
        assertEquals(t0 + 2_000L, result.lastScanAt)
    }

    @Test
    fun blankScannedTagIsWrongTagAndNoTagWinsWhenNothingConfigured() {
        val blank = toggleSession(active, tag, "   ", t0 + 5_000L, 45)
        assertEquals(TagAction.WrongTag, blank.action)
        val none = toggleSession(active, null, "   ", t0 + 5_000L, 45)
        assertEquals(TagAction.NoTag, none.action)
    }

    // --- Finding 9: tapping after a timed session expired starts a new session (preserved) ---

    @Test
    fun sessionExpiresAtExactEndTimeAndTapStartsNewOne() {
        assertTrue(active.isActiveAt(t0 + 59_999L))
        assertFalse(active.isActiveAt(t0 + 60_000L))
        val result = toggleSession(active, tag, tag, t0 + 60_000L, 45)
        assertEquals(TagAction.Started, result.action)
        assertEquals(t0 + 60_000L + 45 * 60_000L, result.session.endsAt)
    }

    // --- Finding 13: blank or invalid UID boundary ---

    @Test
    fun invalidTagUidsAreRejected() {
        assertFalse(isValidTagUid(""))
        assertFalse(isValidTagUid("   "))
        assertTrue(isValidTagUid(" 04:a2:1b:3c "))
        assertTrue(isValidTagUid(SIMULATED_TAG_UID))
        assertFalse(isValidTagUid("A".repeat(65)))
    }

    @Test
    fun tagBytesFormatting() {
        assertEquals("04:A2:1B:3C:FF:80", formatTagUid(byteArrayOf(0x04, 0xA2.toByte(), 0x1B, 0x3C, 0xFF.toByte(), 0x80.toByte())))
        assertNull(formatTagUid(ByteArray(0)))
        assertNull(formatTagUid(null))
    }

    // --- Finding 14: expiry delay helper ---

    @Test
    fun themeModeParsesStoredValueAndFallsBackToSystem() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("DARK"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("LIGHT"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("SYSTEM"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("UNKNOWN"))
    }

    @Test
    fun expiryDelayIsNeverNegative() {
        assertEquals(5_000L, expiryDelayMs(t0 + 5_000L, t0))
        assertEquals(0L, expiryDelayMs(t0, t0))
        assertEquals(0L, expiryDelayMs(t0 - 1L, t0))
    }

    // --- Finding 2: simulated tag + Developer Mode off ---

    @Test
    fun developerModeOnKeepsEverything() {
        val plan = reconcileDeveloperMode(
            developerMode = true,
            tagUid = SIMULATED_TAG_UID,
            session = active,
            origin = SessionOrigin.SIMULATED,
            now = t0 + 1_000L,
        )
        assertFalse(plan.clearTag)
        assertFalse(plan.clearSession)
    }

    @Test
    fun developerModeOffClearsIdleSimulatedTag() {
        val plan = reconcileDeveloperMode(
            developerMode = false,
            tagUid = SIMULATED_TAG_UID,
            session = Session(),
            origin = SessionOrigin.NONE,
            now = t0,
        )
        assertTrue(plan.clearTag)
        assertFalse(plan.clearSession)
    }

    @Test
    fun developerModeOffEndsActiveSimulatedSession() {
        val simulatedOrigin = active.copy(tagUid = SIMULATED_TAG_UID)
        val plan = reconcileDeveloperMode(false, SIMULATED_TAG_UID, simulatedOrigin, SessionOrigin.SIMULATED, t0 + 1_000L)
        assertTrue(plan.clearTag)
        assertTrue(plan.clearSession)
    }

    @Test
    fun developerModeOffLeavesRealTagAndPhysicalSessionAlone() {
        val realTagActive = reconcileDeveloperMode(false, tag, active, SessionOrigin.PHYSICAL, t0 + 1_000L)
        assertFalse(realTagActive.clearTag)
        assertFalse(realTagActive.clearSession)

        // A simulated tag with a physical-origin active session: clear the unusable tag only.
        val mixed = reconcileDeveloperMode(false, SIMULATED_TAG_UID, active, SessionOrigin.PHYSICAL, t0 + 1_000L)
        assertTrue(mixed.clearTag)
        assertFalse(mixed.clearSession)
    }

    @Test
    fun developerModeOffHandlesExpiredSimulatedSessionFlag() {
        val expired = Session(active = true, startedAt = t0, endsAt = t0 + 10_000L)
        val plan = reconcileDeveloperMode(false, SIMULATED_TAG_UID, expired, SessionOrigin.SIMULATED, t0 + 20_000L)
        assertTrue(plan.clearTag)
        assertTrue(plan.clearSession)
    }

    // --- Findings 1 and 10: overlay directive ---

    @Test
    fun overlayShowsWhenSessionStartsOverBlockedApp() {
        assertEquals(
            OverlayDirective.Show,
            overlayDirectiveFor("com.example.social", active, home, launchable, t0 + 1_000L),
        )
    }

    @Test
    fun overlayDirectiveForInactiveSessionAlwaysHides() {
        assertEquals(
            OverlayDirective.Hide,
            overlayDirectiveFor("com.example.social", Session(), home, launchable, t0),
        )
        assertEquals(
            OverlayDirective.Hide,
            overlayDirectiveFor("com.example.social", active, home, launchable, t0 + 60_000L),
        )
    }

    @Test
    fun overlayHiddenForHomeAndOtherLaunchableAppsButKeptForKeyboards() {
        assertEquals(OverlayDirective.Hide, overlayDirectiveFor("com.example.launcher", active, home, launchable, t0))
        assertEquals(OverlayDirective.Hide, overlayDirectiveFor("com.example.notes", active, home, launchable, t0))
        assertEquals(OverlayDirective.Keep, overlayDirectiveFor("com.example.keyboard", active, home, launchable, t0))
        assertEquals(OverlayDirective.Keep, overlayDirectiveFor(null, active, home, launchable, t0))
    }

    @Test
    fun overlayIsNotShownOverTapFocusOwnUi() {
        assertEquals(
            OverlayDirective.Keep,
            overlayDirectiveFor(
                foregroundPackage = "com.example.social",
                session = active,
                homePackages = home,
                launchablePackages = launchable,
                now = t0,
                ownUiVisible = true,
            ),
        )
        assertEquals(
            OverlayDirective.Keep,
            overlayDirectiveFor("com.tapfocus.app", active, home, launchable, t0, ownPackage = "com.tapfocus.app"),
        )
    }

    @Test
    fun overlayBlocksSettingsAppDuringSession() {
        assertEquals(
            OverlayDirective.Show,
            overlayDirectiveFor("com.android.settings", active, home, launchable, t0),
        )
        assertEquals(
            OverlayDirective.Hide,
            overlayDirectiveFor("com.android.settings", Session(), home, launchable, t0),
        )
    }

    // --- Finding 16: accessibility settings parsing ---

    @Test
    fun accessibilitySettingFullAndShortForms() {
        val pkg = "com.tapfocus.app"
        val cls = "com.tapfocus.app.service.FocusAccessibilityService"
        assertTrue(isAccessibilityListed(true, "$pkg/$cls", pkg, cls))
        assertTrue(isAccessibilityListed(true, "$pkg/.service.FocusAccessibilityService", pkg, cls))
        assertTrue(isAccessibilityListed(true, "com.other/.Svc:$pkg/$cls:com.third/.X", pkg, cls))
        assertFalse(isAccessibilityListed(false, "$pkg/$cls", pkg, cls))
        assertFalse(isAccessibilityListed(true, null, pkg, cls))
        assertFalse(isAccessibilityListed(true, "", pkg, cls))
        assertFalse(isAccessibilityListed(true, "com.other/$cls", pkg, cls))
        assertFalse(isAccessibilityListed(true, "$pkg/com.other.Svc", pkg, cls))
        assertFalse(isAccessibilityListed(true, "malformed-entry", pkg, cls))
    }
}
