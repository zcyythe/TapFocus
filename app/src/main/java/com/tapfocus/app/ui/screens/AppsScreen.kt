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
import androidx.compose.foundation.shape.CircleShape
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
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.ui.StatusBadge
import com.tapfocus.app.ui.theme.AmberContainer
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.util.AppEntry
import com.tapfocus.app.util.loadLaunchableApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppsScreen(data: FocusData, store: FocusStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    val selected = data.blockedPackages
    val active = data.session.isActiveAt(System.currentTimeMillis())

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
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

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Paused apps", style = MaterialTheme.typography.headlineMedium, color = Ink)
                Spacer(Modifier.weight(1f))
                StatusBadge(
                    text = if (selected.isEmpty()) "None" else "${selected.size} selected",
                    positive = selected.isNotEmpty(),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Choose the apps that pull you away. They show the pause screen only while a focus session is active.",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
            )
            Spacer(Modifier.height(16.dp))
            if (active) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AmberContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "A focus session is running. Changes apply to your next session.",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Ink,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search apps", color = Muted) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Muted)
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Forest,
                    unfocusedBorderColor = Outline.copy(alpha = 0.7f),
                    focusedContainerColor = CardColor,
                    unfocusedContainerColor = CardColor,
                    cursorColor = Forest,
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink,
                ),
            )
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
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
        shape = RoundedCornerShape(20.dp),
        color = if (selected) PrimaryContainer.copy(alpha = 0.7f) else CardColor,
        border = BorderStroke(
            1.dp,
            if (selected) Forest.copy(alpha = 0.35f) else Outline.copy(alpha = 0.45f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Paper),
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
                fontWeight = FontWeight.Medium,
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (selected) Forest else Color.Transparent)
                    .border(1.5.dp, if (selected) Forest else Outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
