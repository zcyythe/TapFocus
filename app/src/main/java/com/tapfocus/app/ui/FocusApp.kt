package com.tapfocus.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.data.Session
import com.tapfocus.app.data.ThemeMode
import com.tapfocus.app.data.expiryDelayMs
import com.tapfocus.app.ui.screens.AppsScreen
import com.tapfocus.app.ui.screens.FocusScreen
import com.tapfocus.app.ui.screens.SetupScreen
import com.tapfocus.app.ui.screens.WelcomeScreen
import com.tapfocus.app.ui.theme.ApplySystemBars
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.TapFocusTheme
import com.tapfocus.app.ui.theme.resolveDarkTheme
import com.tapfocus.app.util.rememberSystemAccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val Tabs = listOf(
    Tab("focus", "Focus", Icons.Rounded.Nfc),
    Tab("apps", "Apps", Icons.Rounded.Apps),
    Tab("setup", "Setup", Icons.Rounded.Tune),
)

@Composable
fun FocusApp(store: FocusStore) {
    val data by store.data.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val current = data
    val dark = resolveDarkTheme(current?.themeMode ?: ThemeMode.SYSTEM, isSystemInDarkTheme())

    TapFocusTheme(darkTheme = dark) {
        ApplySystemBars(dark)
        when {
            current == null -> Box(Modifier.fillMaxSize().background(Paper))
            !current.onboarded -> WelcomeScreen(
                onStart = { scope.launch { store.completeOnboarding() } },
            )
            else -> MainShell(data = current, store = store)
        }
    }
}

@Composable
private fun MainShell(data: FocusData, store: FocusStore) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: "focus"
    val access = rememberSystemAccess()
    val active = rememberSessionActive(data.session)

    fun openRoute(target: String) {
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = Paper,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            PosterBottomBar(route = route, onSelect = ::openRoute)
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "focus",
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
            composable("focus") {
                FocusScreen(
                    data = data,
                    store = store,
                    access = access,
                    onOpenApps = {
                        navController.navigate("apps") { launchSingleTop = true }
                    },
                    onOpenSetup = {
                        navController.navigate("setup") { launchSingleTop = true }
                    },
                )
            }
            composable("apps") {
                AppsScreen(data = data, store = store, active = active)
            }
            composable("setup") {
                SetupScreen(
                    data = data,
                    store = store,
                    access = access,
                    active = active,
                    onOpenApps = {
                        navController.navigate("apps") { launchSingleTop = true }
                    },
                )
            }
        }
    }
}

/**
 * Tracks whether the session is active without ticking every frame. It recomputes when the
 * session changes and wakes once at the exact expiry moment, so Setup and Apps do not stay stale.
 */
@Composable
private fun rememberSessionActive(session: Session): Boolean {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.active, session.startedAt, session.endsAt) {
        now = System.currentTimeMillis()
        if (session.active && session.endsAt > 0L) {
            val wait = expiryDelayMs(session.endsAt, System.currentTimeMillis())
            if (wait > 0L) delay(wait)
            now = System.currentTimeMillis()
        }
    }
    return session.isActiveAt(now)
}

@Composable
private fun PosterBottomBar(route: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(CardColor)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Outline))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp)) {
            Tabs.forEach { tab ->
                val selected = route == tab.route
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            onClick = { onSelect(tab.route) },
                            role = Role.Tab,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .height(3.dp)
                            .width(28.dp)
                            .background(if (selected) Forest else Color.Transparent),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) Forest else Muted,
                            modifier = Modifier.size(21.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tab.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Forest else Muted,
                        )
                    }
                }
            }
        }
    }
}
