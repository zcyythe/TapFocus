package com.tapfocus.app.ui.screens

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.data.SIMULATED_TAG_UID
import com.tapfocus.app.data.Session
import com.tapfocus.app.data.SessionOrigin
import com.tapfocus.app.data.formatRemaining
import com.tapfocus.app.data.formatUid
import com.tapfocus.app.nfc.NfcScanActivity
import com.tapfocus.app.ui.BrandMark
import com.tapfocus.app.ui.SectionLabel
import com.tapfocus.app.ui.StatusBadge
import com.tapfocus.app.ui.theme.AmberContainer
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Cream
import com.tapfocus.app.ui.theme.ErrorRed
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.OnPrimaryContainer
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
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
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark()
            Spacer(Modifier.width(10.dp))
            Text("TapFocus", style = MaterialTheme.typography.titleMedium, color = Ink)
            Spacer(Modifier.weight(1f))
            StatusBadge(if (active) "Focus on" else "Idle", active)
        }
        Spacer(Modifier.height(26.dp))
        Text(
            text = if (active) "Focus is yours\nright now." else "Ready when\nyou are.",
            style = MaterialTheme.typography.displayMedium,
            color = Ink,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (active) {
                "Paused apps wait behind a calm screen until the session ends."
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
            SectionLabel("SESSION LENGTH")
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChoicePill("Until tag", data.durationMinutes == 0) {
                    scope.launch { store.setDuration(0) }
                }
                ChoicePill("25 min", data.durationMinutes == 25) {
                    scope.launch { store.setDuration(25) }
                }
                ChoicePill("45 min", data.durationMinutes == 45) {
                    scope.launch { store.setDuration(45) }
                }
                ChoicePill("60 min", data.durationMinutes == 60) {
                    scope.launch { store.setDuration(60) }
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        TagCard(data = data, active = active, access = access, context = context)
        Spacer(Modifier.height(14.dp))
        PausedAppsCard(
            count = pausedPackages.size,
            icons = appIcons,
            active = active,
            onOpenApps = onOpenApps,
        )
        Spacer(Modifier.height(28.dp))
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            containerColor = CardColor,
            title = { Text("End focus session?") },
            text = { Text("Your paused apps will open normally until you start another session.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEnd = false
                        scope.launch { store.endSession() }
                    },
                ) {
                    Text("End session", color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEnd = false }) {
                    Text("Keep focusing")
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
    origin: SessionOrigin,
    pausedCount: Int,
    context: Context,
    onEnd: () -> Unit,
) {
    if (!active) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = CardColor,
            border = BorderStroke(1.dp, Outline.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Outline))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "NO ACTIVE SESSION",
                        style = MaterialTheme.typography.labelMedium,
                        color = Muted,
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    "A quiet phone is\na tap away.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Ink,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Start a session and your selected apps will pause until you tap the tag again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                )
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = Forest,
        contentColor = Cream,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "SESSION ACTIVE",
                    style = MaterialTheme.typography.labelMedium,
                    color = Cream.copy(alpha = 0.8f),
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Cream.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = remaining ?: "Open-ended",
                style = if (remaining != null) {
                    MaterialTheme.typography.displayLarge
                } else {
                    MaterialTheme.typography.headlineLarge
                },
                color = Cream,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    origin == SessionOrigin.SIMULATED && remaining != null -> "left in this simulated session"
                    origin == SessionOrigin.SIMULATED -> "End in Setup → Developer/Test Mode whenever you are ready"
                    remaining != null -> "left in this session"
                    else -> "Tap your tag whenever you are ready to stop"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Cream.copy(alpha = 0.7f),
            )
            val originNote = when (origin) {
                SessionOrigin.SIMULATED -> "Started by a simulated NFC tap (Developer/Test Mode). No physical scan happened."
                SessionOrigin.PHYSICAL -> "Started by a physical NFC tag."
                SessionOrigin.NONE -> null
            }
            if (originNote != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    originNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cream.copy(alpha = 0.82f),
                )
            }
            Spacer(Modifier.height(22.dp))
            HorizontalDivider(color = Cream.copy(alpha = 0.14f))
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Started",
                        style = MaterialTheme.typography.labelSmall,
                        color = Cream.copy(alpha = 0.55f),
                    )
                    Text(
                        formatClock(context, session.startedAt),
                        style = MaterialTheme.typography.titleMedium,
                        color = Cream,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Paused apps",
                        style = MaterialTheme.typography.labelSmall,
                        color = Cream.copy(alpha = 0.55f),
                    )
                    Text(
                        pausedCount.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Cream,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = onEnd,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Cream.copy(alpha = 0.3f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Cream),
            ) {
                Text("End session")
            }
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
                color = Cream.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun SetupWarningCard(issues: List<String>, onOpenSetup: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AmberContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Rounded.Warning,
                contentDescription = null,
                tint = Color(0xFF7A4B00),
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Finish setup", style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = issues.first() + if (issues.size > 1) " (+${issues.size - 1} more)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink.copy(alpha = 0.75f),
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onOpenSetup,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Text("Open setup", style = MaterialTheme.typography.labelLarge, color = Forest)
                }
            }
        }
    }
}

@Composable
private fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) Ink else CardColor,
        contentColor = if (selected) Paper else Ink,
        border = BorderStroke(1.dp, if (selected) Ink else Outline.copy(alpha = 0.6f)),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CardColor,
        border = BorderStroke(1.dp, Outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PrimaryContainer),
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
                Surface(shape = RoundedCornerShape(12.dp), color = Paper) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (simulatedTag) "TAG" else "UID", style = MaterialTheme.typography.labelSmall, color = Muted)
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
                OutlinedButton(
                    onClick = { context.startActivity(NfcScanActivity.configureIntent(context)) },
                    enabled = access.nfcAvailable,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Forest.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Forest),
                ) {
                    Icon(Icons.Rounded.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            simulatedTag -> "Replace with real tag"
                            tag == null -> "Register tag"
                            else -> "Replace tag"
                        },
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
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CardColor,
        border = BorderStroke(1.dp, Outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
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
                TextButton(onClick = onOpenApps) {
                    Text("Choose", color = Forest, fontWeight = FontWeight.SemiBold)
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
                                .clip(RoundedCornerShape(13.dp))
                                .background(Paper),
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
                                Text("${index + 1}", style = MaterialTheme.typography.labelSmall, color = Muted)
                            }
                        }
                    }
                    if (count > icons.size) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(PrimaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "+${count - icons.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnPrimaryContainer,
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
