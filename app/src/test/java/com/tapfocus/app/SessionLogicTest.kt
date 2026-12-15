package com.tapfocus.app

import com.tapfocus.app.data.SIMULATED_TAG_UID
import com.tapfocus.app.data.Session
import com.tapfocus.app.data.TagAction
import com.tapfocus.app.data.formatRemaining
import com.tapfocus.app.data.toggleSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLogicTest {
    private val tag = "04:A2:1B:3C"
    private val t0 = 1_000_000L
    private val blocked = setOf("com.example.social")

    @Test
    fun firstTapStartsTimedSessionWithSnapshot() {
        val result = toggleSession(
            current = Session(blockedPackages = blocked),
            configuredTag = tag,
            scannedTag = tag.lowercase(),
            now = t0,
            durationMinutes = 45,
        )

        assertEquals(TagAction.Started, result.action)
        assertTrue(result.session.isActiveAt(t0 + 1))
        assertEquals(t0 + 45 * 60_000L, result.session.endsAt)
        assertEquals(blocked, result.session.blockedPackages)
        assertEquals(t0, result.lastScanAt)
    }

    @Test
    fun secondTapEndsActiveSession() {
        val active = Session(active = true, blockedPackages = blocked, startedAt = t0, endsAt = t0 + 60_000L)
        val result = toggleSession(active, tag, tag, t0 + 5_000L, 45)

        assertEquals(TagAction.Ended, result.action)
        assertFalse(result.session.isActiveAt(t0 + 5_000L))
    }

    @Test
    fun wrongAndMissingTagsDoNotChangeSession() {
        val active = Session(active = true, startedAt = t0, endsAt = 0L)
        val wrong = toggleSession(active, tag, "AA:BB", t0 + 10_000L, 45)
        val missing = toggleSession(active, null, tag, t0 + 10_000L, 45)

        assertEquals(TagAction.WrongTag, wrong.action)
        assertEquals(TagAction.NoTag, missing.action)
        assertTrue(wrong.session.isActiveAt(t0 + 10_000L))
        assertTrue(missing.session.isActiveAt(t0 + 10_000L))
    }

    @Test
    fun repeatedScanInsideDebounceIsIgnored() {
        val result = toggleSession(
            current = Session(active = true, startedAt = t0, endsAt = 0L),
            configuredTag = tag,
            scannedTag = tag,
            now = t0 + 1_500L,
            durationMinutes = 45,
            lastScanAt = t0,
        )

        assertEquals(TagAction.Ignored, result.action)
        assertTrue(result.session.isActiveAt(t0 + 1_500L))
        assertEquals(t0, result.lastScanAt)
    }

    @Test
    fun expiredSessionIsReplacedByNewTap() {
        val expired = Session(active = true, startedAt = t0, endsAt = t0 + 60_000L)
        val result = toggleSession(expired, tag, tag, t0 + 60_000L, 0)

        assertEquals(TagAction.Started, result.action)
        assertEquals(0L, result.session.endsAt)
        assertTrue(result.session.isActiveAt(Long.MAX_VALUE / 2))
    }

    @Test
    fun simulatedTagUsesSameToggleAndDebounce() {
        val first = toggleSession(
            current = Session(blockedPackages = blocked),
            configuredTag = SIMULATED_TAG_UID,
            scannedTag = SIMULATED_TAG_UID,
            now = t0,
            durationMinutes = 25,
        )
        assertEquals(TagAction.Started, first.action)

        val ignored = toggleSession(
            current = first.session,
            configuredTag = SIMULATED_TAG_UID,
            scannedTag = SIMULATED_TAG_UID,
            now = t0 + 1_000L,
            durationMinutes = 25,
            lastScanAt = first.lastScanAt,
        )
        assertEquals(TagAction.Ignored, ignored.action)

        val second = toggleSession(
            current = first.session,
            configuredTag = SIMULATED_TAG_UID,
            scannedTag = SIMULATED_TAG_UID,
            now = t0 + 2_500L,
            durationMinutes = 25,
            lastScanAt = first.lastScanAt,
        )
        assertEquals(TagAction.Ended, second.action)
        assertFalse(second.session.isActiveAt(t0 + 2_500L))
    }

    @Test
    fun remainingTimeFormatting() {
        assertEquals("00:09", formatRemaining(9_400L))
        assertEquals("01:01", formatRemaining(61_000L))
        assertEquals("1:00:00", formatRemaining(3_600_000L))
    }
}
