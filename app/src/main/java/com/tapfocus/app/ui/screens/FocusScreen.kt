package com.tapfocus.app.ui.screens

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.data.SIMULATED_TAG_UID
import com.tapfocus.app.data.Session
import com.tapfocus.app.data.SessionOrigin
import com.tapfocus.app.data.formatRemaining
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
import com.tapfocus.app.ui.theme.BarlowCondensedFamily
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Cream
import com.tapfocus.app.ui.theme.ErrorRed
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Lime
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.OnLime
import com.tapfocus.app.ui.theme.OnPrimaryContainer
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.ui.theme.WarningInk
import com.tapfocus.app.util.SystemAccess
import com.tapfocus.app.util.appIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

@Composable
fun FocusScreen(
    data: FocusData,
    store: FocusStore,
    access: SystemAccess,
    onOpenApps: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = data.session
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmEnd by remember { mutableStateOf(false) }

    LaunchedEffect(session.active, session.startedAt, session.endsAt) {
        now = System.currentTimeMillis()
        if (session.active && session.endsAt > 0L) {
            while (now < session.endsAt) {
                delay(500)
                now = System.currentTimeMillis()
            }
            store.expireIfNeeded()
        }
    }

    val active = session.isActiveAt(now)
    val pausedPackages = if (active) session.blockedPackages else data.blockedPackages
    val remaining = if (active && session.endsAt > 0L) formatRemaining(session.endsAt - now) else null
    var appIcons by remember { mutableStateOf(emptyList<ImageBitmap?>()) }
    LaunchedEffect(pausedPackages) {
        appIcons = withContext(Dispatchers.IO) {
            pausedPackages.take(8).map { appIdentity(context, it).second }
        }
    }
    val issues = buildList {
        if (!access.accessibilityEnabled) add("Accessibility is off. Apps will not pause.")
        if (!access.nfcAvailable) add(
            if (data.developerMode) {
                "No NFC hardware. Simulated NFC is in Setup."
            } else {
                "This phone has no NFC reader. Use Developer/Test Mode in Setup."
            },
        )
        else if (!access.nfcEnabled) add("NFC is off. Tag taps will not work.")
        if (data.tagUid == null) add(
            if (data.developerMode) {
                "No tag is registered. Register a test tag in Setup."
            } else {
                "No NFC tag is registered."
            },
        )
        if (pausedPackages.isEmpty()) add("No apps are selected for this session.")
    }

    Column(
        Modifier
            .fillMaxSize()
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
                    "TAPFOCUS / FOCUS",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                )
                MetaLine(if (active) "SESSION IN PROGRESS" else "READY WHEN YOU ARE")
            }
            StatusBadge(if (active) "Focus on" else "Idle", active)
        }
        Spacer(Modifier.height(28.dp))
        PosterHeading(
            parts = if (active) {
                listOf(
                    HeadingPart("FOCUS IS\n"),
                    HeadingPart("yours", accent = true),
                    HeadingPart(" NOW."),
                )
            } else {
                listOf(
                    HeadingPart("READY WHEN\n"),
                    HeadingPart("you", accent = true),
                    HeadingPart(" ARE."),
                )
            },
            style = MaterialTheme.typography.displayMedium,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (active) {
                "Paused apps wait behind a clean screen until the session ends."
            } else {
                "Tap your tag to turn a stretch of time into focus time."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Muted,
        )
        Spacer(Modifier.height(22.dp))
        SessionCard(
            active = active,
            remaining = remaining,
            session = session,
            durationMinutes = data.durationMinutes,
            origin = data.sessionOrigin,
            pausedCount = pausedPackages.size,
            context = context,
            onEnd = { confirmEnd = true },
        )
        if (issues.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SetupWarningCard(issues = issues, onOpenSetup = onOpenSetup)
        }
        if (!active) {
            Spacer(Modifier.height(26.dp))
            IndexLabel("02", "SESSION LENGTH")
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChoiceChip("Until tag", data.durationMinutes == 0) {
                    scope.launch { store.setDuration(0) }
                }
                ChoiceChip("25 min", data.durationMinutes == 25) {
                    scope.launch { store.setDuration(25) }
                }
                ChoiceChip("45 min", data.durationMinutes == 45) {
                    scope.launch { store.setDuration(45) }
                }
                ChoiceChip("60 min", data.durationMinutes == 60) {
                    scope.launch { store.setDuration(60) }
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        IndexLabel("03", "NFC TAG")
        Spacer(Modifier.height(10.dp))
        TagCard(data = data, active = active, access = access, context = context)
        Spacer(Modifier.height(22.dp))
        IndexLabel("04", "PAUSED APPS")
        Spacer(Modifier.height(10.dp))
        PausedAppsCard(
            count = pausedPackages.size,
            icons = appIcons,
            active = active,
            onOpenApps = onOpenApps,
        )
        Spacer(Modifier.height(30.dp))
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            containerColor = CardColor,
            shape = RoundedCornerShape(2.dp),
            title = {
                Text(
                    "END FOCUS SESSION?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink,
                )
            },
            text = {
                Text(
                    "Your paused apps will open normally until you start another session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEnd = false
                        scope.launch { store.endSession() }
                    },
                ) {
                    Text(
                        "END SESSION",
                        style = MaterialTheme.typography.labelLarge,
                        color = ErrorRed,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEnd = false }) {
                    Text(
                        "KEEP FOCUSING",
                        style = MaterialTheme.typography.labelLarge,
                        color = Ink,
                    )
                }
            },
        )
    }
}

@Composable
private fun SessionCard(
    active: Boolean,
    remaining: String?,
    session: Session,
    durationMinutes: Int,
    origin: SessionOrigin,
    pausedCount: Int,
    context: Context,
    onEnd: () -> Unit,
) {
    if (!active) {
        FlatCard(contentPadding = PaddingValues(18.dp)) {
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IndexLabel("01", "SESSION")
                    Spacer(Modifier.weight(1f))
                    StatusBadge("No active session", positive = false)
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = if (durationMinutes == 0) "UNTIL TAG" else "$durationMinutes MIN",
                    style = MaterialTheme.typography.displayMedium,
                    color = Ink,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (durationMinutes == 0) {
                        "OPEN-ENDED SESSION"
                    } else {
                        "TIMED SESSION"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Forest,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "A quiet phone is a tap away.",
                    style = MaterialTheme.typography.titleLarge,
                    color = Ink,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Start a session and your selected apps will pause until you tap the tag again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SessionStat(
                        label = "TIMER",
                        value = "--:--",
                        modifier = Modifier.weight(1f),
                    )
                    SessionStat(
                        label = "PAUSED APPS",
                        value = pausedCount.toString(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(2.dp),
        color = Lime,
        contentColor = OnLime,
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "01 / SESSION ACTIVE",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnLime.copy(alpha = 0.86f),
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = OnLime.copy(alpha = 0.86f),
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = remaining ?: "UNTIL TAG",
                style = if (remaining != null) {
                    MaterialTheme.typography.displayMedium
                } else {
                    MaterialTheme.typography.headlineLarge
                },
                color = OnLime,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    origin == SessionOrigin.SIMULATED && remaining != null -> "LEFT IN THIS SIMULATED SESSION"
                    origin == SessionOrigin.SIMULATED -> "END IN SETUP → DEVELOPER/TEST MODE WHENEVER YOU ARE READY"
                    remaining != null -> "LEFT IN THIS SESSION"
                    else -> "TAP YOUR TAG WHENEVER YOU ARE READY TO STOP"
                },
                style = MaterialTheme.typography.labelSmall,
                color = OnLime.copy(alpha = 0.78f),
            )
            val originNote = when (origin) {
                SessionOrigin.SIMULATED -> "Started by a simulated NFC tap (Developer/Test Mode). No physical scan happened."
                SessionOrigin.PHYSICAL -> "Started by a physical NFC tag."
                SessionOrigin.NONE -> null
            }
            if (originNote != null) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = OnLime.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, OnLime.copy(alpha = 0.22f)),
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        text = originNote,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = OnLime.copy(alpha = 0.94f),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = OnLime.copy(alpha = 0.24f))
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SessionStat(
                    label = "STARTED",
                    value = formatClock(context, session.startedAt),
                    modifier = Modifier.weight(1f),
                    dark = true,
                )
                SessionStat(
                    label = "PAUSED APPS",
                    value = pausedCount.toString(),
                    modifier = Modifier.weight(1f),
                    dark = true,
                )
            }
            Spacer(Modifier.height(18.dp))
            PosterOutlinedButton(
                text = "End session",
                onClick = onEnd,
                contentColor = OnLime,
                borderColor = OnLime,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (origin == SessionOrigin.SIMULATED) {
                    "End in Setup → Developer/Test Mode, or use End session above."
                } else {
                    "Or tap your registered NFC tag."
                },
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = OnLime.copy(alpha = 0.76f),
            )
        }
    }
}

@Composable
private fun SessionStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
) {
    val borderColor = if (dark) OnLime.copy(alpha = 0.24f) else Outline
    val labelColor = if (dark) OnLime.copy(alpha = 0.70f) else Muted
    val valueColor = if (dark) OnLime else Ink
    Column(
        modifier = modifier
            .border(1.dp, borderColor, RoundedCornerShape(2.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = valueColor,
        )
    }
}

@Composable
private fun SetupWarningCard(issues: List<String>, onOpenSetup: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(2.dp),
        color = AmberContainer,
        border = BorderStroke(1.dp, Amber.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 0.dp,
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Rounded.Warning,
                contentDescription = null,
                tint = WarningInk,
                modifier = Modifier.size(21.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "FINISH SETUP",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = issues.first() + if (issues.size > 1) " (+${issues.size - 1} more)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink.copy(alpha = 0.82f),
                )
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = onOpenSetup,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Text(
                        "OPEN SETUP",
                        style = MaterialTheme.typography.labelLarge,
                        color = Forest,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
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
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.W700 else FontWeight.W600,
            ),
        )
    }
}

@Composable
private fun TagCard(
    data: FocusData,
    active: Boolean,
    access: SystemAccess,
    context: Context,
) {
    val tag = data.tagUid
    val simulatedTag = tag == SIMULATED_TAG_UID
    FlatCard(contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(PrimaryContainer)
                        .border(1.dp, Forest.copy(alpha = 0.25f), RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Nfc,
                        contentDescription = null,
                        tint = Forest,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            tag == null -> "Add an NFC tag"
                            simulatedTag -> "Simulated test tag"
                            else -> "Your NFC tag"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                    )
                    Text(
                        when {
                            tag == null -> "Register any NFC sticker once."
                            simulatedTag -> if (active) {
                                "Simulated tag. End from Developer/Test Mode in Setup."
                            } else {
                                "Simulated tag. Start from Developer/Test Mode in Setup."
                            }
                            active -> "Tap it to end this session."
                            else -> "Tap it to start a session."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
                if (tag != null) StatusBadge(if (simulatedTag) "Simulated" else "Linked", true)
            }
            if (tag != null) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = Paper,
                    border = BorderStroke(1.dp, Outline),
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (simulatedTag) "TAG" else "UID",
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (simulatedTag) "Simulated test tag (not physical)" else formatUid(tag),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (simulatedTag) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "This placeholder ID works only with Developer/Test Mode. It is not linked to a physical NFC sticker.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            if (!active && !(simulatedTag && !access.nfcAvailable)) {
                if (tag == null) {
                    PosterButton(
                        text = "Register tag",
                        onClick = { context.startActivity(NfcScanActivity.configureIntent(context)) },
                        enabled = access.nfcAvailable,
                        icon = Icons.Rounded.Nfc,
                        height = 48.dp,
                    )
                } else {
                    PosterOutlinedButton(
                        text = when {
                            simulatedTag -> "Replace with real tag"
                            else -> "Replace tag"
                        },
                        onClick = { context.startActivity(NfcScanActivity.configureIntent(context)) },
                        enabled = access.nfcAvailable,
                        icon = Icons.Rounded.Nfc,
                        contentColor = Forest,
                        borderColor = Forest,
                    )
                }
            }
            if (active) {
                Text(
                    "End the current session to change your tag.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
            }
            if (!access.nfcAvailable) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "No NFC reader was found on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
            }
        }
    }
}

@Composable
private fun PausedAppsCard(
    count: Int,
    icons: List<ImageBitmap?>,
    active: Boolean,
    onOpenApps: () -> Unit,
) {
    FlatCard(contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Paused apps", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(
                        when {
                            count == 0 -> "None selected yet"
                            active -> "$count in this session"
                            else -> "$count selected"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
                TextButton(
                    onClick = onOpenApps,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        "CHOOSE",
                        style = MaterialTheme.typography.labelLarge,
                        color = Forest,
                    )
                }
            }
            if (count == 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pick the apps that pull you away. They will show the pause screen during a session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                )
            } else if (icons.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    icons.forEachIndexed { index, icon ->
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Paper)
                                .border(1.dp, Outline, RoundedCornerShape(2.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (icon != null) {
                                Image(
                                    bitmap = icon,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Muted,
                                )
                            }
                        }
                    }
                    if (count > icons.size) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Lime),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "+${count - icons.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnLime,
                            )
                        }
                    }
                }
                if (active) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Changes in Apps apply to your next session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
        }
    }
}

private fun formatClock(context: Context, millis: Long): String =
    DateFormat.getTimeFormat(context).format(Date(millis))
