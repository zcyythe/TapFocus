package com.tapfocus.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.ui.BrandMark
import com.tapfocus.app.ui.HeadingPart
import com.tapfocus.app.ui.IndexLabel
import com.tapfocus.app.ui.MetaLine
import com.tapfocus.app.ui.PosterHeading
import com.tapfocus.app.ui.StatusBadge
import com.tapfocus.app.ui.theme.Amber
import com.tapfocus.app.ui.theme.AmberContainer
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Lime
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.OnLime
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.util.AppEntry
import com.tapfocus.app.util.loadLaunchableApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppsScreen(data: FocusData, store: FocusStore, active: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    val selected = data.blockedPackages

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }
    // Refresh the app list after returning from system settings or after install/uninstall.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && apps != null) {
                scope.launch {
                    apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val filtered = remember(apps, query) {
        val list = apps.orEmpty()
        if (query.isBlank()) {
            list
        } else {
            val needle = query.trim()
            list.filter {
                it.label.contains(needle, ignoreCase = true) ||
                    it.packageName.contains(needle, ignoreCase = true)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Paper).statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "TAPFOCUS / APPS",
                        style = MaterialTheme.typography.labelMedium,
                        color = Ink,
                    )
                    MetaLine("SELECT YOUR DISTRACTIONS")
                }
                StatusBadge(
                    text = if (selected.isEmpty()) "None" else "${selected.size} selected",
                    positive = selected.isNotEmpty(),
                )
            }
            Spacer(Modifier.height(24.dp))
            PosterHeading(
                parts = listOf(
                    HeadingPart("PAUSED\n"),
                    HeadingPart("apps", accent = true),
                ),
                style = MaterialTheme.typography.displayMedium,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Choose the apps that pull you away. They show the pause screen only while a focus session is active.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
            )
            Spacer(Modifier.height(16.dp))
            if (active) {
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = AmberContainer,
                    border = BorderStroke(1.dp, Amber.copy(alpha = 0.85f)),
                    modifier = Modifier.fillMaxWidth(),
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        text = "A FOCUS SESSION IS RUNNING. CHANGES APPLY TO YOUR NEXT SESSION.",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Ink,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        "Search apps",
                        color = Muted,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted)
                },
                singleLine = true,
                shape = RoundedCornerShape(2.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Forest,
                    unfocusedBorderColor = Outline,
                    focusedContainerColor = CardColor,
                    unfocusedContainerColor = CardColor,
                    cursorColor = Forest,
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink,
                ),
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IndexLabel("01", "ALL APPS")
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${filtered.size} FOUND",
                    style = MaterialTheme.typography.labelSmall,
                    color = Muted,
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        val loaded = apps
        when {
            loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Forest)
            }
            filtered.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (query.isBlank()) {
                        "No launchable apps found."
                    } else {
                        "No apps match \"${query.trim()}\"."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val isSelected = app.packageName in selected
                    AppRow(app = app, selected = isSelected) {
                        scope.launch { store.setBlocked(app.packageName, !isSelected) }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppEntry, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(2.dp),
        color = if (selected) PrimaryContainer else CardColor,
        border = BorderStroke(1.dp, if (selected) Forest else Outline),
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Paper)
                    .border(1.dp, if (selected) Forest.copy(alpha = 0.35f) else Outline, RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val icon = app.icon
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        app.label.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Muted,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = app.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.W600,
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (selected) Lime else Color.Transparent)
                    .border(1.5.dp, if (selected) Lime else Outline, RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = OnLime,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}
