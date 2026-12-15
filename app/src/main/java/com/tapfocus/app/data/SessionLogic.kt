package com.tapfocus.app.data

import java.util.Locale

const val DEFAULT_DURATION_MINUTES = 45
const val SCAN_DEBOUNCE_MS = 2_000L

// Placeholder tag ID for Developer/Test Mode; no physical NFC tag produces this value.
const val SIMULATED_TAG_UID = "SIMULATED-TEST-TAG"

enum class SessionOrigin { NONE, PHYSICAL, SIMULATED }

data class Session(
    val active: Boolean = false,
    val tagUid: String? = null,
    val blockedPackages: Set<String> = emptySet(),
    val startedAt: Long = 0L,
    val endsAt: Long = 0L,
) {
    fun isActiveAt(now: Long): Boolean = active && (endsAt == 0L || now < endsAt)
}

enum class TagAction { Started, Ended, NoTag, WrongTag, Ignored }

data class ToggleResult(
    val action: TagAction,
    val session: Session,
    val lastScanAt: Long,
)

fun normalizeUid(uid: String): String = uid.trim().uppercase(Locale.US)

fun toggleSession(
    current: Session,
    configuredTag: String?,
    scannedTag: String,
    now: Long,
    durationMinutes: Int,
    lastScanAt: Long = 0L,
    debounceMs: Long = SCAN_DEBOUNCE_MS,
): ToggleResult {
    if (lastScanAt > 0L && now >= lastScanAt && now - lastScanAt < debounceMs) {
        return ToggleResult(TagAction.Ignored, current, lastScanAt)
    }
    if (configuredTag.isNullOrBlank()) return ToggleResult(TagAction.NoTag, current, lastScanAt)
    if (normalizeUid(scannedTag) != normalizeUid(configuredTag)) {
        return ToggleResult(TagAction.WrongTag, current, lastScanAt)
    }
    if (current.isActiveAt(now)) return ToggleResult(TagAction.Ended, Session(), now)

    val endsAt = if (durationMinutes > 0) now + durationMinutes * 60_000L else 0L
    val started = Session(
        active = true,
        tagUid = normalizeUid(configuredTag),
        blockedPackages = current.blockedPackages,
        startedAt = now,
        endsAt = endsAt,
    )
    return ToggleResult(TagAction.Started, started, now)
}

fun formatRemaining(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatUid(uid: String): String = uid.split(':').joinToString(" ")
