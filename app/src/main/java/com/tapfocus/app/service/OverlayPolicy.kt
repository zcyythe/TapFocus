package com.tapfocus.app.service

import com.tapfocus.app.data.Session

/** What the Accessibility service should do with the pause overlay for one foreground package. */
enum class OverlayDirective { Show, Hide, Keep }

/**
 * Pure overlay rule used by both accessibility events and DataStore emissions.
 *
 * - Inactive session: always hide.
 * - TapFocus's own main UI is visible: keep (never cover our own screens).
 * - No foreground package known yet: keep (wait for the next window event).
 * - Home package: hide.
 * - Foreground package is in the session's blocked snapshot: show.
 * - Another launchable app: hide.
 * - Anything else (keyboard, system dialog, System UI): keep, so it cannot dismiss the overlay.
 */
fun overlayDirectiveFor(
    foregroundPackage: String?,
    session: Session,
    homePackages: Set<String>,
    launchablePackages: Set<String>,
    now: Long,
    ownPackage: String = "",
    ownUiVisible: Boolean = false,
): OverlayDirective {
    if (!session.isActiveAt(now)) return OverlayDirective.Hide
    if (ownUiVisible) return OverlayDirective.Keep
    val pkg = foregroundPackage ?: return OverlayDirective.Keep
    if (pkg == ownPackage) return OverlayDirective.Keep
    if (pkg in homePackages) return OverlayDirective.Hide
    if (pkg in session.blockedPackages) return OverlayDirective.Show
    // Block the system Settings app during a session so the user cannot disable
    // the Accessibility service (or force-stop the app) mid-session. Heuristic:
    // shortcut: package-name contains "settings"; OEM settings packages that do
    // not match this name are not covered.
    if (pkg.lowercase().contains("settings")) return OverlayDirective.Show
    if (pkg in launchablePackages) return OverlayDirective.Hide
    return OverlayDirective.Keep
}
