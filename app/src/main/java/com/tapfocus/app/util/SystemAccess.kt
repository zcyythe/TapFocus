package com.tapfocus.app.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tapfocus.app.service.FocusAccessibilityService

data class SystemAccess(
    val accessibilityEnabled: Boolean,
    val nfcAvailable: Boolean,
    val nfcEnabled: Boolean,
    val batteryUnrestricted: Boolean,
)

fun readSystemAccess(context: Context): SystemAccess {
    val adapter = NfcAdapter.getDefaultAdapter(context)
    val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return SystemAccess(
        accessibilityEnabled = isAccessibilityEnabled(context),
        nfcAvailable = adapter != null,
        nfcEnabled = adapter?.isEnabled == true,
        batteryUnrestricted = power.isIgnoringBatteryOptimizations(context.packageName),
    )
}

fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, FocusAccessibilityService::class.java)
    val enabledSetting = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    )
    val accessibilityOn = Settings.Secure.getInt(
        context.contentResolver,
        Settings.Secure.ACCESSIBILITY_ENABLED,
        0,
    ) == 1
    if (!accessibilityOn || enabledSetting.isNullOrBlank()) return false
    return enabledSetting.split(':').any {
        ComponentName.unflattenFromString(it.trim()) == expected
    }
}

@Composable
fun rememberSystemAccess(): SystemAccess {
    val context = LocalContext.current
    var access by remember { mutableStateOf(readSystemAccess(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) access = readSystemAccess(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return access
}

fun openAccessibilitySettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
}

fun openNfcSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) } }
}

fun requestBatteryExemption(context: Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(direct) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
}
