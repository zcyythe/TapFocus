package com.tapfocus.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.data.SIMULATED_TAG_UID
import com.tapfocus.app.data.SessionOrigin
import com.tapfocus.app.data.SetTagResult
import com.tapfocus.app.data.TagAction
import com.tapfocus.app.data.ThemeMode
import com.tapfocus.app.data.formatUid
import com.tapfocus.app.nfc.NfcScanActivity
import com.tapfocus.app.ui.BrandMark
import com.tapfocus.app.ui.FlatCard
import com.tapfocus.app.ui.HeadingPart
import com.tapfocus.app.ui.IndexLabel
import com.tapfocus.app.ui.MetaLine
import com.tapfocus.app.ui.PosterButton
import com.tapfocus.app.ui.PosterHeading
import com.tapfocus.app.ui.PosterOutlinedButton
import com.tapfocus.app.ui.StatusBadge
import com.tapfocus.app.ui.theme.Amber
import com.tapfocus.app.ui.theme.AmberContainer
import com.tapfocus.app.ui.theme.ArchivoFamily
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Lime
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.OnAccent
import com.tapfocus.app.ui.theme.OnLime
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.ui.theme.Sand
import com.tapfocus.app.ui.theme.WarningInk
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
    val scope = rememberCoroutineScope()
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
            .background(Paper)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(size = 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "TAPFOCUS / SETUP",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                )
                MetaLine("FOUR STEPS TO FOCUS")
            }
            StatusBadge(
                text = if (ready == 4) "Ready" else "$ready / 4",
                positive = ready == 4,
            )
        }
        Spacer(Modifier.height(24.dp))
        PosterHeading(
            parts = listOf(
                HeadingPart("SET "),
                HeadingPart("up", accent = true),
                HeadingPart(".\nREADY TO FOCUS."),
            ),
            style = MaterialTheme.typography.displayMedium,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Four quick checks. The battery step is optional.",
            style = MaterialTheme.typography.bodyMedium,
            color = Muted,
        )
        Spacer(Modifier.height(18.dp))
        FlatCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IndexLabel("00", "SETUP STATUS")
                    Spacer(Modifier.weight(1f))
                    StatusBadge(
                        text = if (ready == 4) "READY" else "INCOMPLETE",
                        positive = ready == 4,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$ready / 4",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontFamily = ArchivoFamily,
                            fontWeight = FontWeight.W800,
                        ),
                        color = if (ready == 4) Forest else Ink,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                        Text(
                            text = if (ready == 4) "READY TO FOCUS." else "STEPS READY",
                            style = MaterialTheme.typography.labelMedium,
                            color = Ink,
                        )
                        Text(
                            text = if (ready == 4) {
                                "Tap your tag and get to work."
                            } else {
                                "Finish the four core steps below."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(Sand),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(ready / 4f)
                            .height(6.dp)
                            .background(Lime),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        IndexLabel("01", "APPEARANCE")
        Spacer(Modifier.height(10.dp))
        FlatCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
            Column(Modifier.fillMaxWidth()) {
                Text("Theme", style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Follow your phone, or lock TapFocus to light or dark.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeModeChip("System", data.themeMode == ThemeMode.SYSTEM) {
                        scope.launch { store.setThemeMode(ThemeMode.SYSTEM) }
                    }
                    ThemeModeChip("Light", data.themeMode == ThemeMode.LIGHT) {
                        scope.launch { store.setThemeMode(ThemeMode.LIGHT) }
                    }
                    ThemeModeChip("Dark", data.themeMode == ThemeMode.DARK) {
                        scope.launch { store.setThemeMode(ThemeMode.DARK) }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        IndexLabel("02", "CORE CHECKS")
        Spacer(Modifier.height(10.dp))
        SetupItem(
            number = "01",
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
        Spacer(Modifier.height(10.dp))
        SetupItem(
            number = "02",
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
        Spacer(Modifier.height(10.dp))
        SetupItem(
            number = "03",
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
        Spacer(Modifier.height(10.dp))
        SetupItem(
            number = "04",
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
        Spacer(Modifier.height(10.dp))
        SetupItem(
            number = "05",
            title = "Battery optimization",
            description = "Optional. Some phone brands pause background services more often. Allowing TapFocus to run unrestricted can help blocking stay reliable.",
            ready = access.batteryUnrestricted,
            optional = true,
            actionLabel = if (access.batteryUnrestricted) null else "Allow background",
            onClick = { requestBatteryExemption(context) },
        )
        Spacer(Modifier.height(26.dp))
        IndexLabel("06", "DEVELOPER / TEST MODE")
        Spacer(Modifier.height(10.dp))
        DeveloperTestModeCard(data = data, active = active, store = store)
        Spacer(Modifier.height(26.dp))
        IndexLabel("07", "HOW IT WORKS")
        Spacer(Modifier.height(10.dp))
        FlatCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberedLine("01", "Register your tag once.")
                NumberedLine("02", "Choose apps to pause.")
                NumberedLine("03", "Tap the tag to start. Open a paused app to see the pause screen.")
                NumberedLine("04", "Tap the same tag to end the session.")
            }
        }
        Spacer(Modifier.height(26.dp))
        IndexLabel("08", "GOOD TO KNOW")
        Spacer(Modifier.height(10.dp))
        FlatCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Bullet("Tag taps work when the phone is unlocked and NFC is on.")
                Bullet("Pressing Home always leaves a paused app. Back is ignored only on the pause screen.")
                Bullet("A force stop, revoked Accessibility permission, or some aggressive battery savers can stop blocking until you turn it back on.")
                Bullet("A tag UID can be copied. TapFocus is a focus aid, not a high-security lock.")
                Bullet("No account, no cloud, no internet permission. Data stays on this phone.")
            }
        }
        Spacer(Modifier.height(30.dp))
    }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            containerColor = CardColor,
            shape = RoundedCornerShape(2.dp),
            title = {
                Text(
                    "ACCESSIBILITY PERMISSION",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink,
                )
            },
            text = {
                Text(
                    "TapFocus needs the Android Accessibility service to detect when a selected app becomes active during a focus session. " +
                        "It then shows a full-screen pause screen over that app.\n\n" +
                        "The service reads only the foreground app package name. " +
                        "It does not read screen content, typed text, notifications, passwords, or other app data.\n\n" +
                        "All processing happens on this device. TapFocus has no internet permission and does not send data off the device.\n\n" +
                        "You can turn this permission off at any time in Android settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAccessibilityDisclosure = false
                        openAccessibilitySettings(context)
                    },
                ) {
                    Text(
                        "I UNDERSTAND, OPEN SETTINGS",
                        style = MaterialTheme.typography.labelLarge,
                        color = Forest,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text(
                        "NOT NOW",
                        style = MaterialTheme.typography.labelLarge,
                        color = Muted,
                    )
                }
            },
        )
    }
}

@Composable
private fun SetupItem(
    number: String,
    title: String,
    description: String,
    ready: Boolean,
    optional: Boolean = false,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onClick: () -> Unit = {},
    note: String? = null,
) {
    FlatCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(if (ready) Lime else AmberContainer, RoundedCornerShape(2.dp))
                    .border(
                        1.dp,
                        if (ready) Lime else Amber.copy(alpha = 0.85f),
                        RoundedCornerShape(2.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = ArchivoFamily,
                        fontWeight = FontWeight.W800,
                    ),
                    color = if (ready) OnLime else Ink,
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
                            ready && optional -> "ALLOWED"
                            ready -> "READY"
                            optional -> "OPTIONAL"
                            else -> "NEEDS ACTION"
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
                        color = WarningInk,
                    )
                }
                if (actionLabel != null) {
                    Spacer(Modifier.height(14.dp))
                    val isOptional = optional
                    if (ready || isOptional) {
                        PosterOutlinedButton(
                            text = actionLabel,
                            onClick = onClick,
                            enabled = actionEnabled,
                            contentColor = if (ready) Ink else Forest,
                            borderColor = if (ready) Ink else Forest,
                            height = 46.dp,
                        )
                    } else {
                        PosterButton(
                            text = actionLabel,
                            onClick = onClick,
                            enabled = actionEnabled,
                            height = 46.dp,
                        )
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

    FlatCard(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        borderColor = if (data.developerMode) Forest else Outline,
    ) {
        Column(Modifier.fillMaxWidth()) {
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
                SquareSwitch(
                    checked = data.developerMode,
                    onCheckedChange = { enabled -> scope.launch { store.setDeveloperMode(enabled) } },
                )
            }

            if (data.developerMode) {
                Spacer(Modifier.height(16.dp))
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
                        PosterOutlinedButton(
                            text = "Register test tag (no scan)",
                            onClick = {
                                scope.launch {
                                    val message = when (store.setTag(SIMULATED_TAG_UID)) {
                                        SetTagResult.Saved ->
                                            "Simulated test tag registered. No NFC scan happened."
                                        SetTagResult.SessionActive ->
                                            "End the current session before changing the tag."
                                        SetTagResult.InvalidUid ->
                                            "Could not register the test tag."
                                    }
                                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentColor = Forest,
                            borderColor = Forest,
                        )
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
                PosterButton(
                    text = if (active) "Simulate NFC tap (end session)" else "Simulate NFC tap (start session)",
                    onClick = {
                        val uid = tagUid ?: return@PosterButton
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
                    icon = Icons.Rounded.Nfc,
                    height = 52.dp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "This calls the same session toggle as a real NFC tag. It does not use the NFC reader or scan a sticker. Wait at least 2 seconds between taps (same debounce as real NFC). Turning this mode off removes a simulated test tag and ends any simulated session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
            }
        }
    }
}

@Composable
private fun SquareSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = 50.dp, height = 28.dp)
            .background(if (checked) Lime else Sand, RoundedCornerShape(2.dp))
            .border(1.dp, if (checked) Lime else Outline, RoundedCornerShape(2.dp))
            .semantics { contentDescription = "Developer/Test Mode" }
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .background(if (checked) OnAccent else Muted, RoundedCornerShape(1.dp)),
        )
    }
}

@Composable
private fun ThemeModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(2.dp),
        color = if (selected) Lime else CardColor,
        contentColor = if (selected) OnLime else Ink,
        border = BorderStroke(1.dp, if (selected) Lime else Outline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Text(
            text = label.uppercase(),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun NumberedLine(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = number,
            modifier = Modifier.width(30.dp),
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = ArchivoFamily,
                fontWeight = FontWeight.W800,
            ),
            color = Forest,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Ink)
    }
}

@Composable
private fun Bullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 7.dp)
                .size(5.dp)
                .background(Forest),
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}
