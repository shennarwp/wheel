package com.shennarwp.wheel.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.shennarwp.wheel.R
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.screens.AllTripsScreen
import com.shennarwp.wheel.ui.screens.DashboardScreen
import com.shennarwp.wheel.ui.screens.RecordingScreen
import com.shennarwp.wheel.ui.screens.SettingsScreen
import com.shennarwp.wheel.ui.screens.StatsScreen
import com.shennarwp.wheel.ui.screens.TripDetailScreen
import com.shennarwp.wheel.ui.screens.VehiclesScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val RECORD = "record"
    const val ALL_TRIPS = "all-trips"
    const val STATS = "stats"
    const val VEHICLES = "vehicles"
    const val SETTINGS = "settings"
    const val TRIP_DETAIL = "trip/{tripId}?edit={edit}"

    fun tripDetail(tripId: String, edit: Boolean = false): String =
        if (edit) "trip/$tripId?edit=true" else "trip/$tripId"
}

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: @Composable () -> Unit,
)

private val bottomDestinations = listOf(
    BottomDestination(Routes.DASHBOARD, "Home") {
        Icon(Icons.Default.Home, contentDescription = "Home")
    },
    BottomDestination(Routes.STATS, "Stats") {
        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Stats")
    },
    BottomDestination(Routes.VEHICLES, "Vehicles") {
        Icon(painterResource(R.drawable.ic_directions_car), contentDescription = "Vehicles")
    },
    BottomDestination(Routes.SETTINGS, "Settings") {
        Icon(Icons.Default.Settings, contentDescription = "Settings")
    },
)

@Composable
fun WheelApp(repository: WheelRepository, initialAction: String? = null) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val recordingStatus by RecordingController.status.collectAsStateWithLifecycle()
    val startDestination = if (initialAction == "start") Routes.RECORD else Routes.DASHBOARD
    val showTopLevelChrome = currentRoute == null || bottomDestinations.any { it.route == currentRoute }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (WheelPermissions.hasForegroundLocation(context)) {
            RecordingController.start(context.applicationContext, TriggerSource.MANUAL)
        }
    }

    fun toggleRecording() {
        val current = RecordingController.status.value
        if (current.isFinalizing) return
        if (current.isRecording) {
            RecordingController.stop(context)
            return
        }
        val missing = WheelPermissions.missingForegroundPermissions(context)
        if (missing.isEmpty()) {
            RecordingController.start(context.applicationContext, TriggerSource.MANUAL)
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    Scaffold(
        bottomBar = {
            if (showTopLevelChrome) {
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
                            icon = { destination.icon() },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (currentRoute == Routes.DASHBOARD) {
                val isActiveRecording = recordingStatus.isRecording || recordingStatus.isFinalizing
                FloatingActionButton(
                    onClick = { toggleRecording() },
                    containerColor = if (isActiveRecording) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (isActiveRecording) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                ) {
                    Icon(
                        imageVector = if (isActiveRecording) Icons.Default.Close else Icons.Default.PlayArrow,
                        contentDescription = if (isActiveRecording) "Stop recording" else "Start recording",
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            predictivePopEnterTransition = { _ -> EnterTransition.None },
            predictivePopExitTransition = { _ -> ExitTransition.None },
            sizeTransform = null,
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    repository = repository,
                    onOpenRecording = {
                        navController.navigate(Routes.RECORD) { launchSingleTop = true }
                    },
                    onOpenTrip = { tripId -> navController.navigate(Routes.tripDetail(tripId)) },
                    onEditTrip = { tripId -> navController.navigate(Routes.tripDetail(tripId, edit = true)) },
                    onOpenAllTrips = { navController.navigate(Routes.ALL_TRIPS) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                )
            }
            composable(Routes.ALL_TRIPS) {
                AllTripsScreen(
                    repository = repository,
                    onOpenTrip = { tripId -> navController.navigate(Routes.tripDetail(tripId)) },
                    onEditTrip = { tripId -> navController.navigate(Routes.tripDetail(tripId, edit = true)) },
                    onBack = { navController.popBackStack() },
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
                arguments = listOf(
                    navArgument("tripId") { type = NavType.StringType },
                    navArgument("edit") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                TripDetailScreen(
                    repository = repository,
                    tripId = entry.arguments?.getString("tripId").orEmpty(),
                    startEditing = entry.arguments?.getBoolean("edit") ?: false,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
