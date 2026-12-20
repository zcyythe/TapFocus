package com.tapfocus.app.data

import java.util.Locale

const val DEFAULT_DURATION_MINUTES = 45
const val SCAN_DEBOUNCE_MS = 2_000L
const val MAX_TAG_UID_LENGTH = 64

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

/** Result of registering a tag (or the simulated test tag). */
enum class SetTagResult { Saved, SessionActive, InvalidUid }

/** What must be cleaned up when Developer/Test Mode is disabled. */
data class DeveloperModeReconcile(
    val clearTag: Boolean = false,
    val clearSession: Boolean = false,
)

fun normalizeUid(uid: String): String = uid.trim().uppercase(Locale.US)

/** A UID must contain something after normalization and stay a sane length. */
fun isValidTagUid(uid: String): Boolean {
    val normalized = normalizeUid(uid)
    return normalized.isNotEmpty() && normalized.length <= MAX_TAG_UID_LENGTH
}

/** Formats raw NFC tag ID bytes as uppercase colon-separated hex. Returns null for empty input. */
fun formatTagUid(bytes: ByteArray?): String? {
    if (bytes == null || bytes.isEmpty()) return null
    return bytes.joinToString(":") { String.format(Locale.US, "%02X", it) }
}

fun toggleSession(
    current: Session,
    configuredTag: String?,
    scannedTag: String,
    now: Long,
    durationMinutes: Int,
    lastScanAt: Long = 0L,
    debounceMs: Long = SCAN_DEBOUNCE_MS,
): ToggleResult {
    // Tag checks come first so a wrong (or blank) tag is always reported as WrongTag,
    // even inside the debounce window of a previous valid scan.
    if (configuredTag.isNullOrBlank()) return ToggleResult(TagAction.NoTag, current, lastScanAt)
    if (!isValidTagUid(scannedTag) || normalizeUid(scannedTag) != normalizeUid(configuredTag)) {
        return ToggleResult(TagAction.WrongTag, current, lastScanAt)
    }
    if (lastScanAt > 0L && now >= lastScanAt && now - lastScanAt < debounceMs) {
        return ToggleResult(TagAction.Ignored, current, lastScanAt)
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

/**
 * Tapping the tag after a timed session has expired starts a new session.
 * This is the intended product behaviour and is covered by tests; see DECISIONS.md (D6/D17).
 */
fun expiryDelayMs(endsAt: Long, now: Long): Long = (endsAt - now).coerceAtLeast(0L)

/**
 * When Developer/Test Mode is off, a stored simulated test tag is unusable (no physical tag can
 * match it and the simulate controls are hidden). It must be removed. If a simulated session is
 * still flagged active, end it too so the user is not left in a session that has no tag control.
 */
fun reconcileDeveloperMode(
    developerMode: Boolean,
    tagUid: String?,
    session: Session,
    origin: SessionOrigin,
    now: Long,
): DeveloperModeReconcile {
    if (developerMode) return DeveloperModeReconcile()
    val simulatedTag = tagUid?.let(::normalizeUid) == SIMULATED_TAG_UID
    if (!simulatedTag) return DeveloperModeReconcile()
    val simulatedSession = session.active && origin == SessionOrigin.SIMULATED
    return DeveloperModeReconcile(clearTag = true, clearSession = simulatedSession)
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
