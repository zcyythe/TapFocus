package com.tapfocus.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.FocusStore
import com.tapfocus.app.ui.screens.AppsScreen
import com.tapfocus.app.ui.screens.FocusScreen
import com.tapfocus.app.ui.screens.SetupScreen
import com.tapfocus.app.ui.screens.WelcomeScreen
import com.tapfocus.app.ui.theme.CardColor
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.ui.theme.TapFocusTheme
import com.tapfocus.app.util.rememberSystemAccess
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

    TapFocusTheme {
        val current = data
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
    val active = data.session.isActiveAt(System.currentTimeMillis())

    Scaffold(
        containerColor = Paper,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(containerColor = CardColor, tonalElevation = 0.dp) {
                Tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Forest,
                            selectedTextColor = Forest,
                            indicatorColor = PrimaryContainer,
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted,
                        ),
                    )
                }
            }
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
                AppsScreen(data = data, store = store)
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
