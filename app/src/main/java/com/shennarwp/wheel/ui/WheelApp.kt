package com.shennarwp.wheel.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.screens.DashboardScreen
import com.shennarwp.wheel.ui.screens.RecordingScreen
import com.shennarwp.wheel.ui.screens.SettingsScreen
import com.shennarwp.wheel.ui.screens.StatsScreen
import com.shennarwp.wheel.ui.screens.TripDetailScreen
import com.shennarwp.wheel.ui.screens.VehiclesScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val RECORD = "record"
    const val STATS = "stats"
    const val VEHICLES = "vehicles"
    const val SETTINGS = "settings"
    const val TRIP_DETAIL = "trip/{tripId}"

    fun tripDetail(tripId: String): String = "trip/$tripId"
}

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomDestinations = listOf(
    BottomDestination(Routes.DASHBOARD, "Home", Icons.Default.Home),
    BottomDestination(Routes.RECORD, "Record", Icons.Default.PlayArrow),
    BottomDestination(Routes.STATS, "Stats", Icons.AutoMirrored.Filled.List),
    BottomDestination(Routes.VEHICLES, "Vehicles", Icons.Default.Star),
    BottomDestination(Routes.SETTINGS, "Settings", Icons.Default.Settings),
)

@Composable
fun WheelApp(repository: WheelRepository, initialAction: String? = null) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val startDestination = if (initialAction == "start") Routes.RECORD else Routes.DASHBOARD

    Scaffold(
        bottomBar = {
            if (currentRoute == null || bottomDestinations.any { it.route == currentRoute }) {
                NavigationBar {
                    bottomDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                if (currentRoute != destination.route) {
                                    navController.navigate(destination.route) {
                                        popUpTo(Routes.DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    repository = repository,
                    onRecord = { navController.navigate(Routes.RECORD) { launchSingleTop = true } },
                    onOpenTrip = { tripId -> navController.navigate(Routes.tripDetail(tripId)) },
                )
            }
            composable(Routes.RECORD) {
                RecordingScreen(
                    repository = repository,
                    autoStart = initialAction == "start",
                    onOpenDashboard = {
                        navController.navigate(Routes.DASHBOARD) {
                            popUpTo(Routes.DASHBOARD) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.STATS) {
                StatsScreen(repository)
            }
            composable(Routes.VEHICLES) {
                VehiclesScreen(repository)
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(repository)
            }
            composable(
                route = Routes.TRIP_DETAIL,
                arguments = listOf(navArgument("tripId") { type = NavType.StringType }),
            ) { entry ->
                TripDetailScreen(
                    repository = repository,
                    tripId = entry.arguments?.getString("tripId").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
