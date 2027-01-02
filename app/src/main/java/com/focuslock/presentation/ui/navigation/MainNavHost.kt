package com.focuslock.presentation.ui.navigation

import com.focuslock.presentation.ui.theme.P
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.focuslock.presentation.ui.components.FocusBottomBar
import com.focuslock.presentation.ui.components.FocusNavItem
import com.focuslock.presentation.ui.home.HomeScreen
import com.focuslock.presentation.ui.insights.InsightsScreen
import com.focuslock.presentation.ui.rules.AppPickerScreen
import com.focuslock.presentation.ui.rules.MapPickerScreen
import com.focuslock.presentation.ui.rules.RuleEditorScreen
import com.focuslock.presentation.ui.rules.RulesScreen
import com.focuslock.presentation.ui.settings.SettingsScreen

private val tabs = listOf(
    FocusNavItem(Routes.HOME, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    FocusNavItem(Routes.RULES, "Rules", Icons.Outlined.Place, Icons.Rounded.Place),
    FocusNavItem(Routes.INSIGHTS, "Insights", Icons.Outlined.Insights, Icons.Rounded.Insights),
    FocusNavItem(Routes.SETTINGS, "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings)
)

@Composable
fun MainNavHost(
    onOpenLockScreenPreview: () -> Unit = {}
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val selectedRoute = tabs.firstOrNull { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }?.route
    val showBottomBar = selectedRoute != null

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    androidx.compose.foundation.layout.Box(
        modifier = Modifier
    ) {
        Scaffold(
            containerColor = P.canvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.padding(innerPadding),
                enterTransition = {
                    fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 24 }
                },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = {
                    fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 24 }
                },
                popExitTransition = { fadeOut(tween(160)) }
            ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onAddRule = { navController.navigate(Routes.ruleEditor()) },
                    onOpenRules = { navigateToTab(Routes.RULES) },
                    onOpenSettings = { navigateToTab(Routes.SETTINGS) },
                    onOpenInsights = { navigateToTab(Routes.INSIGHTS) }
                )
            }
            composable(Routes.RULES) {
                RulesScreen(
                    onAddRule = { navController.navigate(Routes.ruleEditor()) },
                    onEditRule = { ruleId -> navController.navigate(Routes.ruleEditor(ruleId)) }
                )
            }
            composable(Routes.INSIGHTS) { InsightsScreen() }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenLockScreenPreview = onOpenLockScreenPreview
                )
            }
            composable(
                route = Routes.RULE_EDITOR,
                arguments = listOf(navArgument("ruleId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = ""
                })
            ) { backStackEntry ->
                val ruleId = backStackEntry.arguments?.getString("ruleId")?.takeIf { it.isNotBlank() }
                val pickedApps = backStackEntry.savedStateHandle.get<List<String>>("picked_apps")
                val pickedLocation = backStackEntry.savedStateHandle.get<Triple<Double, Double, Int>>("picked_location")
                RuleEditorScreen(
                    ruleId = ruleId,
                    pickedApps = pickedApps,
                    pickedLocation = pickedLocation,
                    onPickedAppsConsumed = {
                        backStackEntry.savedStateHandle.remove<List<String>>("picked_apps")
                    },
                    onPickedLocationConsumed = {
                        backStackEntry.savedStateHandle.remove<Triple<Double, Double, Int>>("picked_location")
                    },
                    onPickApps = { current ->
                        navController.currentBackStackEntry?.savedStateHandle?.set("current_apps", current)
                        navController.navigate(Routes.APP_PICKER)
                    },
                    onPickLocation = { lat, lng, radius ->
                        navController.navigate(Routes.mapPicker(lat, lng, radius))
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Routes.APP_PICKER) {
                val current = navController.previousBackStackEntry?.savedStateHandle?.get<List<String>>("current_apps") ?: emptyList()
                AppPickerScreen(
                    initialSelection = current,
                    onDone = { selected ->
                        navController.previousBackStackEntry?.savedStateHandle?.set("picked_apps", selected)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Routes.MAP_PICKER,
                arguments = listOf(
                    navArgument("lat") { type = NavType.StringType; defaultValue = "0.0" },
                    navArgument("lng") { type = NavType.StringType; defaultValue = "0.0" },
                    navArgument("radius") { type = NavType.StringType; defaultValue = "200" }
                )
            ) { backStackEntry ->
                val lat = backStackEntry.arguments?.getString("lat")?.toDoubleOrNull() ?: 0.0
                val lng = backStackEntry.arguments?.getString("lng")?.toDoubleOrNull() ?: 0.0
                val radius = backStackEntry.arguments?.getString("radius")?.toIntOrNull() ?: 200
                MapPickerScreen(
                    initialLat = lat,
                    initialLng = lng,
                    initialRadius = radius,
                    onDone = { newLat, newLng, newRadius ->
                        navController.previousBackStackEntry?.savedStateHandle?.set("picked_location", Triple(newLat, newLng, newRadius))
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }
        }
        if (showBottomBar) {
            FocusBottomBar(
                items = tabs,
                selectedRoute = selectedRoute,
                onSelect = { tab -> navigateToTab(tab.route) },
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
            )
        }
    }
}
