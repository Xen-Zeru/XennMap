package com.xennmap.presentation

import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import com.xennmap.ui.icons.XennIcons
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.xennmap.presentation.dashboard.DashboardScreen
import com.xennmap.presentation.locations.LocationsScreen
import com.xennmap.presentation.map.MapScreen
import com.xennmap.presentation.navigation.NavigationScreen
import com.xennmap.presentation.profile.ProfileScreen
import com.xennmap.presentation.navigation.NavigateTab

object Routes {
    const val DASHBOARD = "dashboard"
    const val MAP = "map"
    const val LOCATIONS = "locations"
    const val NAVIGATION = "navigation"
    const val TRACKS = "tracks"
    const val PROFILE = "profile"
    const val OFFLINE = "offline"
}

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

private val bottomTabs = listOf(
    BottomTab(Routes.DASHBOARD, "Home", XennIcons.Home),
    BottomTab(Routes.MAP, "Map", XennIcons.Map),
    BottomTab(Routes.NAVIGATION, "Navigate", XennIcons.Navigation),
    BottomTab(Routes.LOCATIONS, "Locations", XennIcons.Place),
    BottomTab(Routes.PROFILE, "Settings", XennIcons.Settings),
)

@Composable
fun XennApp(
    navController: NavHostController = rememberNavController(),
    viewModel: AppViewModel = hiltViewModel(),
    notificationPermissionGranted: Boolean = true,
    locationPermissionGranted: Boolean = true,
    onRequestLocationPermission: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    // Strip optional arguments ("navigation?tab={tab}") so the tab matches its base route.
    val currentRoute = backStackEntry?.destination?.route?.substringBefore('?')
    // Home is a launch pad with its own buttons, so the tab bar shows on the other tabs only.
    val showBottomBar = currentRoute != Routes.DASHBOARD && bottomTabs.any { it.route == currentRoute }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                XennTabBar(
                    tabs = bottomTabs,
                    currentRoute = currentRoute,
                    onSelect = { navController.navigateTo(it.route) },
                )
            }
        },
    ) { padding ->
        // Consume the bars here so nested statusBarsPadding()/Scaffolds never add them twice.
        Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()) {
            SessionBanner(
                viewModel = viewModel,
                notificationPermissionGranted = notificationPermissionGranted,
                locationPermissionGranted = locationPermissionGranted,
                onRequestLocationPermission = onRequestLocationPermission,
                onOpenNotificationSettings = onOpenNotificationSettings,
            )
            NavHost(
                navController = navController,
                startDestination = Routes.DASHBOARD,
                modifier = Modifier.weight(1f),
            ) {
                composable(Routes.DASHBOARD) {
                    DashboardScreen(
                        onOpenMap = { navController.navigateTo(Routes.MAP) },
                        onOpenLocations = { navController.navigateTo(Routes.LOCATIONS) },
                        onOpenRecords = { navController.openRecords() },
                    )
                }
                composable(Routes.MAP) {
                    MapScreen(
                        onOpenLocations = { navController.navigateTo(Routes.LOCATIONS) },
                        onOpenDashboard = { navController.navigateTo(Routes.DASHBOARD) },
                        onOpenProfile = { navController.navigateTo(Routes.PROFILE) },
                    )
                }
                composable(Routes.LOCATIONS) {
                    LocationsScreen(onGoToMap = { navController.navigateTo(Routes.MAP) })
                }
                composable(
                    route = Routes.NAVIGATION + "?tab={tab}",
                    arguments = listOf(androidx.navigation.navArgument("tab") {
                        type = androidx.navigation.NavType.StringType
                        defaultValue = NavigateTab.GO.name
                    }),
                ) { entry ->
                    val tab = entry.arguments?.getString("tab")
                        ?.let { name -> NavigateTab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
                        ?: NavigateTab.GO
                    NavigationScreen(onGoToMap = { navController.navigateTo(Routes.MAP) }, initialTab = tab)
                }
                composable(Routes.TRACKS) {
                    // Tracks merged into Navigate → Records (v1.0.7); a restored old destination redirects there.
                    LaunchedEffect(Unit) {
                        navController.navigate(Routes.NAVIGATION + "?tab=" + NavigateTab.RECORDS.name) {
                            popUpTo(Routes.TRACKS) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                composable(Routes.PROFILE) {
                    ProfileScreen()
                }
                composable(Routes.OFFLINE) {
                    // A restored retired destination must not instantiate its screen/viewmodel.
                    LaunchedEffect(Unit) {
                        navController.navigate(Routes.MAP) {
                            popUpTo(Routes.OFFLINE) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
    }
}

/** Navigate tab opened on Records (fresh args, so it is not overridden by restored state). */
private fun androidx.navigation.NavController.openRecords() {
    navigate(Routes.NAVIGATION + "?tab=" + NavigateTab.RECORDS.name) {
        launchSingleTop = true
        popUpTo(graph.findStartDestination().id)
    }
}

private fun androidx.navigation.NavController.navigateTo(route: String) {
    // Home is the start destination. Restoring its saved state would bring back the tab that
    // was saved under it (e.g. Navigate), so the Home tab would appear to do nothing. Pop instead.
    if (route == Routes.DASHBOARD) {
        if (!popBackStack(Routes.DASHBOARD, inclusive = false)) {
            navigate(Routes.DASHBOARD) { launchSingleTop = true }
        }
        return
    }
    navigate(route) {
        launchSingleTop = true
        popUpTo(graph.findStartDestination().id) { saveState = true }
        restoreState = true
    }
}

/**
 * Slim bottom tab bar (64 dp instead of Material's 80 dp) so the map keeps more room.
 * Each tab is a selectable Tab with its label, which also names it for TalkBack.
 */
@Composable
private fun XennTabBar(tabs: List<BottomTab>, currentRoute: String?, onSelect: (BottomTab) -> Unit) {
    androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        androidx.compose.foundation.layout.Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .selectableGroup(),
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else com.xennmap.ui.theme.XennThemeExtended.colors.textSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 56.dp, height = 30.dp)
                            .background(
                                if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    com.xennmap.ui.components.FitText(
                        tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else tint,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }
        }
        }
    }
}
