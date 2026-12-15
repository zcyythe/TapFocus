package com.tapfocus.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.data.SIMULATED_TAG_UID
import com.tapfocus.app.data.SessionOrigin
import com.tapfocus.app.data.TagAction
import com.tapfocus.app.data.formatUid
import com.tapfocus.app.nfc.NfcScanActivity
import com.tapfocus.app.ui.BrandMark
import com.tapfocus.app.ui.SectionLabel
import com.tapfocus.app.ui.StatusBadge
import com.tapfocus.app.ui.theme.Amber
import com.tapfocus.app.ui.theme.AmberContainer
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.ui.theme.Sand
import com.tapfocus.app.util.SystemAccess
import com.tapfocus.app.util.openAccessibilitySettings
import com.tapfocus.app.util.openNfcSettings
import com.tapfocus.app.util.requestBatteryExemption
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(
    data: FocusData,
    store: FocusStore,
    access: SystemAccess,
    active: Boolean,
    onOpenApps: () -> Unit,
) {
    val context = LocalContext.current
    val coreSteps = listOf(
        access.accessibilityEnabled,
        access.nfcAvailable && access.nfcEnabled,
        data.tagUid != null,
        data.blockedPackages.isNotEmpty(),
    )
    val ready = coreSteps.count { it }
    val simulatedTag = data.tagUid == SIMULATED_TAG_UID
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark()
            Spacer(Modifier.width(10.dp))
            Text("Setup", style = MaterialTheme.typography.headlineMedium, color = Ink)
        }
        Spacer(Modifier.height(16.dp))
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Ink,
            contentColor = Paper,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(22.dp)) {
                Text(
                    text = if (ready == 4) "Ready to focus." else "$ready of 4 steps ready",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Paper,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (ready == 4) {
                        "Tap your tag and get to work."
                    } else {
                        "Finish the four core steps below. The battery step is optional."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Paper.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { ready / 4f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = Amber,
                    trackColor = Color.White.copy(alpha = 0.16f),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        SetupItem(
            title = "Accessibility service",
            description = "Lets TapFocus see which app comes to the foreground during a session, so it can show the pause screen. It reads only the app package name. It does not read screen content, and it cannot block Settings, Home, or uninstall.",
            ready = access.accessibilityEnabled,
            actionLabel = if (access.accessibilityEnabled) "Open accessibility settings" else "Enable TapFocus",
            onClick = {
                if (access.accessibilityEnabled) {
                    openAccessibilitySettings(context)
                } else {
                    showAccessibilityDisclosure = true
                }
            },
            note = if (!access.accessibilityEnabled) {
                "Android 13+ sideloaded APKs may need App info → ⋮ → Allow restricted settings before the toggle works."
            } else {
                null
            },
        )
        Spacer(Modifier.height(12.dp))
        SetupItem(
            title = "NFC",
            description = if (!access.nfcAvailable) {
                "This phone does not report an NFC reader. Real tag taps will not work. Use Developer/Test Mode below to simulate taps."
            } else {
                "NFC reads your registered tag. Keep it on while you use TapFocus. The phone must be unlocked when you tap."
            },
            ready = access.nfcAvailable && access.nfcEnabled,
            actionLabel = if (access.nfcAvailable) "Open NFC settings" else null,
            actionEnabled = access.nfcAvailable,
            onClick = { openNfcSettings(context) },
        )
        Spacer(Modifier.height(12.dp))
        SetupItem(
            title = "NFC tag",
            description = when {
                data.tagUid == null -> "Hold the back of your phone against any NFC sticker to link it. One registered tag controls your sessions."
                simulatedTag -> "Simulated test tag is linked (Developer/Test Mode). No physical NFC tag is registered."
                else -> "Tag ${formatUid(data.tagUid)} is linked. Tap it to start or end a focus session."
            },
            ready = data.tagUid != null,
            actionLabel = when {
                active -> null
                data.tagUid == null -> "Register tag"
                simulatedTag -> if (access.nfcAvailable) "Replace with a real tag" else null
                else -> "Register a different tag"
            },
            actionEnabled = access.nfcAvailable,
            onClick = { context.startActivity(NfcScanActivity.configureIntent(context)) },
            note = if (active) "End the current session before changing your tag." else null,
        )
        Spacer(Modifier.height(12.dp))
        SetupItem(
            title = "Paused apps",
            description = if (data.blockedPackages.isEmpty()) {
                "Pick the apps that pull you away. They will show the pause screen during a focus session."
            } else {
                "${data.blockedPackages.size} apps selected. You can change the list at any time."
            },
            ready = data.blockedPackages.isNotEmpty(),
            actionLabel = if (data.blockedPackages.isEmpty()) "Choose apps" else "Edit apps",
            onClick = onOpenApps,
        )
        Spacer(Modifier.height(12.dp))
        SetupItem(
            title = "Battery optimization",
            description = "Optional. Some phone brands pause background services more often. Allowing TapFocus to run unrestricted can help blocking stay reliable.",
            ready = access.batteryUnrestricted,
            optional = true,
            actionLabel = if (access.batteryUnrestricted) null else "Allow background",
            onClick = { requestBatteryExemption(context) },
        )
        Spacer(Modifier.height(22.dp))
        SectionLabel("DEVELOPER / TEST MODE")
        Spacer(Modifier.height(10.dp))
        DeveloperTestModeCard(data = data, active = active, store = store)
        Spacer(Modifier.height(22.dp))
        SectionLabel("HOW IT WORKS")
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = CardColor,
            border = BorderStroke(1.dp, Outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberedLine("1", "Register your tag once.")
                NumberedLine("2", "Choose apps to pause.")
                NumberedLine("3", "Tap the tag to start. Open a paused app to see the pause screen.")
                NumberedLine("4", "Tap the same tag to end the session.")
            }
        }
        Spacer(Modifier.height(22.dp))
        SectionLabel("GOOD TO KNOW")
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = CardColor,
            border = BorderStroke(1.dp, Outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Bullet("Tag taps work when the phone is unlocked and NFC is on.")
                Bullet("Pressing Home always leaves a paused app. Back is ignored only on the pause screen.")
                Bullet("A force stop, revoked Accessibility permission, or some aggressive battery savers can stop blocking until you turn it back on.")
                Bullet("A tag UID can be copied. TapFocus is a focus aid, not a high-security lock.")
                Bullet("No account, no cloud, no internet permission. Data stays on this phone.")
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            title = { Text("Accessibility permission") },
            text = {
                Text(
                    "TapFocus needs the Android Accessibility service to detect when a selected app becomes active during a focus session. " +
                        "It then shows a full-screen pause screen over that app.\n\n" +
                        "The service reads only the foreground app package name. " +
                        "It does not read screen content, typed text, notifications, passwords, or other app data.\n\n" +
                        "All processing happens on this device. TapFocus has no internet permission and does not send data off the device.\n\n" +
                        "You can turn this permission off at any time in Android settings.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAccessibilityDisclosure = false
                        openAccessibilitySettings(context)
                    },
                ) {
                    Text("I understand, open settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text("Not now")
                }
            },
        )
    }
}

@Composable
private fun SetupItem(
    title: String,
    description: String,
    ready: Boolean,
    optional: Boolean = false,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onClick: () -> Unit = {},
    note: String? = null,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CardColor,
        border = BorderStroke(1.dp, Outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (ready) PrimaryContainer else AmberContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (ready) Icons.Rounded.Check else Icons.Rounded.Info,
                        contentDescription = null,
                        tint = if (ready) Forest else Color(0xFF7A4B00),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(
                            text = when {
                                ready && optional -> "Allowed"
                                ready -> "Ready"
                                optional -> "Optional"
                                else -> "Needs action"
                            },
                            positive = ready,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(description, style = MaterialTheme.typography.bodyMedium, color = Muted)
                    if (note != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            note,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7A4B00),
                        )
                    }
                    if (actionLabel != null) {
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onClick,
                            enabled = actionEnabled,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (ready) Sand else Ink,
                                contentColor = if (ready) Ink else Paper,
                                disabledContainerColor = Sand,
                                disabledContentColor = Muted,
                            ),
                        ) {
                            Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperTestModeCard(data: FocusData, active: Boolean, store: FocusStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tagUid = data.tagUid

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CardColor,
        border = BorderStroke(
            1.dp,
            if (data.developerMode) Forest.copy(alpha = 0.5f) else Outline.copy(alpha = 0.5f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Developer/Test Mode", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Test the full flow on a phone without NFC hardware. Simulated taps are clearly marked and are not real scans.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = data.developerMode,
                    onCheckedChange = { enabled -> scope.launch { store.setDeveloperMode(enabled) } },
                )
            }

            if (data.developerMode) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(if (active) "Active" else "Inactive", active)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = when {
                            active && data.sessionOrigin == SessionOrigin.SIMULATED ->
                                "Focus session active — simulated NFC start."
                            active && data.sessionOrigin == SessionOrigin.PHYSICAL ->
                                "Focus session active — physical NFC start."
                            active -> "Focus session active."
                            else -> "Focus session inactive."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                when {
                    tagUid == null -> {
                        Text(
                            "No tag is registered. Register a simulated test tag to try the flow without a physical sticker.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Muted,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val saved = store.setTag(SIMULATED_TAG_UID)
                                    Toast.makeText(
                                        context,
                                        if (saved) {
                                            "Simulated test tag registered. No NFC scan happened."
                                        } else {
                                            "End the current session before changing the tag."
                                        },
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Sand, contentColor = Ink),
                        ) {
                            Text("Register test tag (no scan)", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    tagUid == SIMULATED_TAG_UID -> {
                        Text(
                            "Simulated test tag is registered. No physical NFC tag is linked. This ID works only with simulated taps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Muted,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    else -> {
                        Text(
                            "Simulated taps will use your registered tag UID. No physical scan happens.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Muted,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
                Button(
                    onClick = {
                        val uid = tagUid ?: return@Button
                        scope.launch {
                            val result = store.toggleByTag(uid, SessionOrigin.SIMULATED)
                            val message = when (result.action) {
                                TagAction.Started -> "Simulated NFC tap: focus session started."
                                TagAction.Ended -> "Simulated NFC tap: focus session ended."
                                TagAction.Ignored -> "Simulated NFC tap ignored: wait 2 seconds between taps, like real NFC."
                                TagAction.NoTag -> "Simulated NFC tap: register the test tag first."
                                TagAction.WrongTag -> "Simulated NFC tap did not match the registered tag."
                            }
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = tagUid != null,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Ink,
                        contentColor = Paper,
                        disabledContainerColor = Sand,
                        disabledContentColor = Muted,
                    ),
                ) {
                    Icon(Icons.Rounded.Nfc, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (active) "Simulate NFC tap (end session)" else "Simulate NFC tap (start session)",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "This calls the same session toggle as a real NFC tag. It does not use the NFC reader or scan a sticker. Wait at least 2 seconds between taps (same debounce as real NFC).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
            }
        }
    }
}

@Composable
private fun NumberedLine(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = number,
            modifier = Modifier.width(22.dp),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium,
            color = Forest,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink)
    }
}

@Composable
private fun Bullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = "•",
            modifier = Modifier.width(18.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Forest,
            fontWeight = FontWeight.Bold,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}
