package com.tapfocus.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.Locale

data class AppEntry(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
)

fun loadLaunchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val excluded = homePackages(context) + context.packageName + "com.android.settings"

    return launcherActivities(context).asSequence()
        .map { it.activityInfo.packageName to it }
        .distinctBy { it.first }
        .filter { it.first !in excluded }
        .map { (packageName, info) ->
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(packageName)
            val icon = runCatching { info.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            AppEntry(packageName, label, icon)
        }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }
        .toList()
}

fun launchablePackages(context: Context): Set<String> =
    launcherActivities(context).map { it.activityInfo.packageName }.toSet()

fun appIdentity(context: Context, packageName: String): Pair<String, ImageBitmap?> {
    val pm = context.packageManager
    return runCatching {
        val info = pm.getApplicationInfo(packageName, 0)
        val label = pm.getApplicationLabel(info).toString()
        val icon = pm.getApplicationIcon(info).toBitmap(128, 128).asImageBitmap()
        label to icon
    }.getOrElse { packageName to null }
}

fun homePackages(context: Context): Set<String> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return runCatching {
        pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())
}

private fun launcherActivities(context: Context): List<ResolveInfo> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return if (Build.VERSION.SDK_INT >= 33) {
        pm.queryIntentActivities(
            intent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
        )
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
    }
}
