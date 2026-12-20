package com.tapfocus.app.util

/**
 * Pure matching rules for Android's colon-separated accessibility service setting.
 * Entries normally look like "com.tapfocus.app/com.tapfocus.app.service.FocusAccessibilityService"
 * or the short form "com.tapfocus.app/.service.FocusAccessibilityService".
 */
fun accessibilityComponentMatches(entry: String, packageName: String, className: String): Boolean {
    val trimmed = entry.trim()
    val slash = trimmed.indexOf('/')
    if (slash <= 0 || slash >= trimmed.length - 1) return false
    val pkg = trimmed.substring(0, slash).trim()
    if (pkg != packageName) return false
    var cls = trimmed.substring(slash + 1).trim()
    if (cls.startsWith(".")) cls = pkg + cls
    return cls == className
}

fun isAccessibilityListed(
    accessibilityOn: Boolean,
    enabledServices: String?,
    packageName: String,
    className: String,
): Boolean {
    if (!accessibilityOn || enabledServices.isNullOrBlank()) return false
    return enabledServices.split(':').any { accessibilityComponentMatches(it, packageName, className) }
}
