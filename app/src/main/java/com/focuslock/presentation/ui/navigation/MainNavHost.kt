package com.focuslock.presentation.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.focuslock.presentation.ui.home.HomeScreen
import com.focuslock.presentation.ui.insights.InsightsScreen
import com.focuslock.presentation.ui.rules.AppPickerScreen
import com.focuslock.presentation.ui.rules.MapPickerScreen
import com.focuslock.presentation.ui.rules.RuleEditorScreen
import com.focuslock.presentation.ui.rules.RulesScreen
import com.focuslock.presentation.ui.settings.SettingsScreen
import com.focuslock.presentation.ui.theme.Emerald500
import com.focuslock.presentation.ui.theme.Navy800
import com.focuslock.presentation.ui.theme.Navy900
import com.focuslock.presentation.ui.theme.Navy950

data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val tabs = listOf(
    BottomTab(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    BottomTab(Routes.RULES, "Rules", Icons.Filled.Rule, Icons.Outlined.Rule),
    BottomTab(Routes.INSIGHTS, "Insights", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    BottomTab(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
fun MainNavHost(
    onOpenLockScreenPreview: () -> Unit = {},
    onOpenEmergencyPreview: () -> Unit = {}
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val showBottomBar = tabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    Scaffold(
        containerColor = Navy950,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = Navy900,
                    tonalElevation = 0.dp
                ) {
                    tabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Emerald500,
                                selectedTextColor = Emerald500,
                                indicatorColor = Navy800,
                                unselectedIconColor = androidx.compose.ui.graphics.Color(0xFF94A3B8),
                                unselectedTextColor = androidx.compose.ui.graphics.Color(0xFF94A3B8)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onAddRule = { navController.navigate(Routes.ruleEditor()) },
                    onOpenRules = { navController.navigate(Routes.RULES) }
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
                    onOpenLockScreenPreview = onOpenLockScreenPreview,
                    onOpenEmergencyPreview = onOpenEmergencyPreview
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
                if (pickedApps != null) backStackEntry.savedStateHandle.remove<List<String>>("picked_apps")
                if (pickedLocation != null) backStackEntry.savedStateHandle.remove<Triple<Double, Double, Int>>("picked_location")
                RuleEditorScreen(
                    ruleId = ruleId,
                    pickedApps = pickedApps,
                    pickedLocation = pickedLocation,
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
}
