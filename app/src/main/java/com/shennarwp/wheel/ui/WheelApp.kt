package com.shennarwp.wheel.ui

import android.net.Uri
import android.util.Log
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.shennarwp.wheel.WheelActivity
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.data.SyncRole
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LocalBacklight
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.LocalPageGlow
import com.shennarwp.wheel.ui.components.LocalTripHighlight
import com.shennarwp.wheel.ui.components.NoticeBar
import com.shennarwp.wheel.ui.components.RowDivider
import com.shennarwp.wheel.ui.components.SilverKeys
import com.shennarwp.wheel.ui.components.TabKey
import com.shennarwp.wheel.ui.components.TripHighlight
import com.shennarwp.wheel.ui.components.chromeBar
import com.shennarwp.wheel.ui.components.fadedEnds
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.metalPlate
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.silverSlot
import com.shennarwp.wheel.ui.components.togglePanel
import com.shennarwp.wheel.ui.components.well
import com.shennarwp.wheel.ui.components.woodConsole
import com.shennarwp.wheel.ui.components.woodRail
import com.shennarwp.wheel.ui.screens.AllTripsScreen
import com.shennarwp.wheel.ui.screens.AutomaticRecordingScreen
import com.shennarwp.wheel.ui.screens.BackupScreen
import com.shennarwp.wheel.ui.screens.CostScreen
import com.shennarwp.wheel.ui.screens.CostsScreen
import com.shennarwp.wheel.ui.screens.DashboardScreen
import com.shennarwp.wheel.ui.screens.FuelLogScreen
import com.shennarwp.wheel.ui.screens.FuelPricesScreen
import com.shennarwp.wheel.ui.screens.FuelStatsScreen
import com.shennarwp.wheel.ui.screens.FuelStop
import com.shennarwp.wheel.ui.screens.FuelingScreen
import com.shennarwp.wheel.ui.screens.GpsScreen
import com.shennarwp.wheel.ui.screens.ParkedCarScreen
import com.shennarwp.wheel.ui.screens.PlacesScreen
import com.shennarwp.wheel.ui.screens.RecordingScreen
import com.shennarwp.wheel.ui.screens.ReminderScreen
import com.shennarwp.wheel.ui.screens.RemindersScreen
import com.shennarwp.wheel.ui.screens.RestoreScreen
import com.shennarwp.wheel.ui.screens.SettingsScreen
import com.shennarwp.wheel.ui.screens.SetupCheckScreen
import com.shennarwp.wheel.ui.screens.StatsScreen
import com.shennarwp.wheel.ui.screens.SyncScreen
import com.shennarwp.wheel.ui.screens.TripDetailScreen
import com.shennarwp.wheel.ui.screens.VehicleEditScreen
import com.shennarwp.wheel.ui.screens.VehicleScreen
import com.shennarwp.wheel.ui.screens.VehiclesScreen
import com.shennarwp.wheel.ui.screens.YearReviewScreen
import com.shennarwp.wheel.ui.screens.rememberElapsedSeconds
import com.shennarwp.wheel.ui.screens.rememberIsNight
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Routes {
    const val DASHBOARD = "dashboard"
    const val RECORD = "record?start={start}&map={map}"
    const val STATS = "stats"
    const val YEAR_REVIEW = "year-review?year={year}"
    const val VEHICLES = "vehicles"
    const val SETTINGS = "settings"
    const val SETTINGS_AUTOMATIC = "settings/automatic"
    const val SETTINGS_CHECK = "settings/automatic/check"
    const val SETTINGS_GPS = "settings/gps"
    const val SETTINGS_PLACES = "settings/places"
    const val SETTINGS_BACKUP = "settings/backup"
    const val SETTINGS_SYNC = "settings/sync"
    const val ALL_TRIPS = "all-trips"
    const val PARKED_CAR = "parked-car"
    const val FUEL_PRICES = "fuel-prices"
    const val VEHICLE_TRIPS = "vehicle/{vehicleId}/trips"
    const val FUEL_LOG = "vehicle/{vehicleId}/fuel"
    const val FUELING = "vehicle/{vehicleId}/fueling?id={id}&station={station}&fuel={fuel}&price={price}"
    const val FUEL_STATS = "vehicle/{vehicleId}/fuel-stats"
    const val COSTS = "vehicle/{vehicleId}/costs"
    const val COST = "vehicle/{vehicleId}/cost?id={id}"
    const val REMINDERS = "vehicle/{vehicleId}/reminders"
    const val REMINDER = "vehicle/{vehicleId}/reminder?id={id}"
    const val RESTORE = "restore"
    const val TRIP_DETAIL = "trip/{tripId}"
    const val VEHICLE = "vehicle/{vehicleId}"
    const val VEHICLE_EDIT = "vehicle-edit?vehicleId={vehicleId}"

    /** [start] begins a recording with that trigger as soon as the screen opens. */
    fun record(start: TriggerSource? = null): String = if (start == null) "record" else "record?start=${start.name}"

    /** The recording that is running, on the map. */
    const val RECORD_MAP = "record?map=true"

    /** The review of one [year], or without it of all finished years. */
    fun yearReview(year: Int? = null): String = if (year == null) "year-review" else "year-review?year=$year"

    fun vehicleTrips(vehicleId: String): String = "vehicle/$vehicleId/trips"

    fun fuelLog(vehicleId: String): String = "vehicle/$vehicleId/fuel"

    /** The fill-up with this [id], or without it a new one. */
    fun fueling(vehicleId: String, id: String? = null): String =
        if (id == null) "vehicle/$vehicleId/fueling" else "vehicle/$vehicleId/fueling?id=$id"

    /** A new fill-up at a [stop]. */
    fun fueling(vehicleId: String, stop: FuelStop): String =
        "vehicle/$vehicleId/fueling?station=${Uri.encode(stop.station)}&fuel=${stop.fuel.name}&price=${stop.perLiter}"

    fun fuelStats(vehicleId: String): String = "vehicle/$vehicleId/fuel-stats"

    fun costs(vehicleId: String): String = "vehicle/$vehicleId/costs"

    /** The cost with this [id], or without it a new one. */
    fun cost(vehicleId: String, id: String? = null): String = if (id == null) "vehicle/$vehicleId/cost" else "vehicle/$vehicleId/cost?id=$id"

    fun reminders(vehicleId: String): String = "vehicle/$vehicleId/reminders"

    /** The reminder with this [id], or without it a new one. */
    fun reminder(vehicleId: String, id: String? = null): String =
        if (id == null) "vehicle/$vehicleId/reminder" else "vehicle/$vehicleId/reminder?id=$id"

    fun tripDetail(tripId: String): String = "trip/$tripId"

    fun vehicle(vehicleId: String): String = "vehicle/$vehicleId"

    fun vehicleEdit(vehicleId: String? = null): String =
        if (vehicleId == null) "vehicle-edit" else "vehicle-edit?vehicleId=$vehicleId"
}

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomDestinations = listOf(
    BottomDestination(Routes.DASHBOARD, "Home", WheelIcons.Home),
    BottomDestination(Routes.ALL_TRIPS, "All trips", WheelIcons.List),
    BottomDestination(Routes.STATS, "Stats", WheelIcons.Dial),
    BottomDestination(Routes.VEHICLES, "Vehicles", WheelIcons.Car),
    BottomDestination(Routes.SETTINGS, "Settings", WheelIcons.Settings),
)

private fun optionalArgument(name: String) = navArgument(name) {
    type = NavType.StringType
    nullable = true
    defaultValue = null
}

private fun NavBackStackEntry.argument(name: String): String? = arguments?.getString(name)

/** Where a page keeps the trip that was opened from it. */
private const val OPENED_TRIP = "openedTrip"

private const val NOTICE_MILLIS = 8_000L

/** Highlights the trip that was open above the page of this [entry]. */
@Composable
private fun WithTripHighlight(entry: NavBackStackEntry, content: @Composable () -> Unit) {
    val opened by entry.savedStateHandle.getStateFlow<String?>(OPENED_TRIP, null).collectAsState()
    val highlight = remember(opened) {
        opened?.let { TripHighlight(it) { entry.savedStateHandle[OPENED_TRIP] = null } }
    }
    CompositionLocalProvider(LocalTripHighlight provides highlight, content)
}

/** The light of the dials on all pages of the W212 and the R50, from 0 by day to 1 after sunset. */
@Composable
private fun rememberBacklight(repository: WheelRepository): Float {
    // A device that only views trips may not know where it is.
    val isNight = rememberIsNight(null) { runCatching { repository.lastTripEnd() }.getOrNull() }
    val backlight by animateFloatAsState(if (isNight && ClusterStyle.dimsAtNight) 1f else 0f, tween(800))
    return backlight
}

private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(Routes.DASHBOARD) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun WheelApp(repository: WheelRepository, initialAction: String? = null, initialVehicle: String? = null, initialTrip: String? = null) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val sync by DeviceSync.state.collectAsStateWithLifecycle()
    val isViewer = sync.role == SyncRole.VIEWER
    // The first page must not change while the app is open.
    val startFromShortcut = remember { initialAction == "start" && !isViewer }

    val showTabs = bottomDestinations.any { it.route == currentRoute }
    val hasRail = isLandscape() && !hasCentredTabs()

    if (initialAction != null && initialAction != WheelActivity.ACTION_START) {
        var isDone by rememberSaveable { mutableStateOf(false) }
        // There is nowhere to go until the first page is there.
        val isReady = currentRoute != null
        LaunchedEffect(isReady) {
            if (!isReady || isDone) return@LaunchedEffect
            isDone = true
            when (initialAction) {
                WheelActivity.ACTION_TRIPS -> navController.openTab(Routes.ALL_TRIPS)
                WheelActivity.ACTION_STATS -> navController.openTab(Routes.STATS)
                WheelActivity.ACTION_VEHICLE -> if (initialVehicle != null) {
                    navController.openTab(Routes.VEHICLES)
                    navController.navigate(Routes.vehicle(initialVehicle))
                }
                WheelActivity.ACTION_REMINDERS -> if (initialVehicle != null) {
                    navController.openTab(Routes.VEHICLES)
                    navController.navigate(Routes.vehicle(initialVehicle))
                    navController.navigate(Routes.reminders(initialVehicle))
                }
                WheelActivity.ACTION_TRIP -> if (initialTrip != null) navController.navigate(Routes.tripDetail(initialTrip))
                WheelActivity.ACTION_PARKED_CAR -> navController.navigate(Routes.PARKED_CAR) { launchSingleTop = true }
                WheelActivity.ACTION_RECORDING -> navController.navigate(Routes.record()) { launchSingleTop = true }
                WheelActivity.ACTION_RECORDING_MAP -> navController.navigate(Routes.RECORD_MAP) { launchSingleTop = true }
            }
        }
    }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val recordingStatus by RecordingController.status.collectAsStateWithLifecycle()
    var deletion by rememberSaveable { mutableStateOf<Long?>(null) }
    fun undoDeletion(change: Long) {
        deletion = null
        scope.launch {
            runCatching { repository.undoTripChange(change).first() }
                .onSuccess { navController.currentBackStackEntry?.savedStateHandle?.set(OPENED_TRIP, it) }
                .onFailure { Log.w("WheelApp", "Could not bring the trip back", it) }
        }
    }

    CompositionLocalProvider(
        LocalPageGlow provides (showTabs || currentRoute == Routes.RECORD),
        LocalIsViewer provides isViewer,
        LocalBacklight provides if (ClusterStyle.hasLitDials) rememberBacklight(repository) else 0f,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .pageBackground()
                // Held sideways, the camera cutout and the navigation buttons can be at the sides.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            if (showTabs && hasRail) TabRail(currentRoute, onSelect = { navController.openTab(it) })
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
                contentColor = WheelColors.Ink,
                contentWindowInsets = WindowInsets(0),
                bottomBar = {
                    val hasTabs = showTabs && !hasRail
                    val showsRecording = recordingStatus.isRecording && currentRoute != Routes.RECORD && currentRoute != Routes.DASHBOARD && !isViewer
                    val barInsets = if (hasTabs || deletion != null) Modifier else Modifier.navigationBarsPadding()
                    Column {
                        if (showsRecording) {
                            RecordingBar(
                                status = recordingStatus,
                                onOpen = { navController.navigate(Routes.record()) { launchSingleTop = true } },
                                onStop = { RecordingController.stop(context) },
                                modifier = barInsets,
                            )
                        }
                        deletion?.let { change ->
                            DeletionNotice(
                                change,
                                onUndo = { undoDeletion(change) },
                                onTimeout = { deletion = null },
                                modifier = if (hasTabs) Modifier else Modifier.navigationBarsPadding(),
                            )
                        }
                        if (hasTabs) BottomBar(currentRoute, onSelect = { navController.openTab(it) })
                    }
                },
            ) { padding ->
                NavHost(
                    navController = navController,
                    startDestination = if (startFromShortcut) Routes.RECORD else Routes.DASHBOARD,
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                    predictivePopEnterTransition = { _ -> EnterTransition.None },
                    predictivePopExitTransition = { _ -> ExitTransition.None },
                    sizeTransform = null,
                ) {
                    composable(Routes.DASHBOARD) { entry ->
                        WithTripHighlight(entry) {
                            DashboardScreen(
                                repository = repository,
                                onStartTrip = { navController.navigate(Routes.record(TriggerSource.MANUAL)) { launchSingleTop = true } },
                                onOpenRecording = { navController.navigate(Routes.record()) { launchSingleTop = true } },
                                onSpeedLimits = { navController.navigate(Routes.SETTINGS_GPS) },
                                onOpenTrip = { navController.navigate(Routes.tripDetail(it)) },
                                onParkedCar = { navController.navigate(Routes.PARKED_CAR) { launchSingleTop = true } },
                                onFuelPrices = { navController.navigate(Routes.FUEL_PRICES) { launchSingleTop = true } },
                                // Small phones have no room for both.
                                showsHints = deletion == null && !isViewer,
                            )
                        }
                    }
                    composable(Routes.PARKED_CAR) {
                        ParkedCarScreen(repository, onBack = { navController.popBackStack(Routes.PARKED_CAR, inclusive = true) })
                    }
                    composable(Routes.FUEL_PRICES) {
                        FuelPricesScreen(
                            repository,
                            onFuelUp = { vehicleId, stop -> navController.navigate(Routes.fueling(vehicleId, stop)) { launchSingleTop = true } },
                            onBack = { navController.popBackStack(Routes.FUEL_PRICES, inclusive = true) },
                        )
                    }
                    composable(Routes.RECORD, listOf(optionalArgument("start"), optionalArgument("map"))) { entry ->
                        fun leaveTo(route: String) = navController.navigate(route) {
                            popUpTo(Routes.RECORD) { inclusive = true }
                            launchSingleTop = true
                        }
                        RecordingScreen(
                            repository = repository,
                            startSource = entry.argument("start")
                                ?.let { name -> TriggerSource.entries.firstOrNull { it.name == name } }
                                ?: if (startFromShortcut && navController.previousBackStackEntry == null) {
                                    TriggerSource.APP_SHORTCUT
                                } else {
                                    null
                                },
                            onSaved = { tripId ->
                                leaveTo(Routes.DASHBOARD)
                                navController.navigate(Routes.tripDetail(tripId))
                            },
                            onClosed = { leaveTo(Routes.DASHBOARD) },
                            startsWithMap = entry.argument("map") != null,
                        )
                    }
                    composable(Routes.ALL_TRIPS) { entry ->
                        WithTripHighlight(entry) {
                            AllTripsScreen(
                                repository = repository,
                                vehicleId = null,
                                onOpenTrip = { navController.navigate(Routes.tripDetail(it)) },
                                onDeleted = { deletion = it },
                                onRestore = { navController.navigate(Routes.RESTORE) },
                                onBack = null,
                                onYearReview = { navController.navigate(Routes.yearReview(it)) },
                            )
                        }
                    }
                    composable(Routes.VEHICLE_TRIPS) { entry ->
                        WithTripHighlight(entry) {
                            AllTripsScreen(
                                repository = repository,
                                vehicleId = entry.argument("vehicleId"),
                                onOpenTrip = { navController.navigate(Routes.tripDetail(it)) },
                                onDeleted = { deletion = it },
                                onRestore = { navController.navigate(Routes.RESTORE) },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                    composable(Routes.RESTORE) {
                        RestoreScreen(
                            repository = repository,
                            onOpenTrip = {
                                navController.navigate(Routes.tripDetail(it)) { popUpTo(Routes.RESTORE) { inclusive = true } }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.TRIP_DETAIL) { entry ->
                        // The list below, if it is one, highlights this trip once it is back.
                        LaunchedEffect(entry) {
                            navController.previousBackStackEntry?.savedStateHandle?.set(OPENED_TRIP, entry.argument("tripId"))
                        }
                        TripDetailScreen(
                            repository = repository,
                            tripId = entry.argument("tripId").orEmpty(),
                            onDeleted = { deletion = it },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.STATS) {
                        StatsScreen(
                            repository,
                            onYearReview = { navController.navigate(Routes.yearReview()) },
                            onOpenTrip = { navController.navigate(Routes.tripDetail(it)) },
                        )
                    }
                    composable(Routes.YEAR_REVIEW, listOf(optionalArgument("year"))) { entry ->
                        YearReviewScreen(
                            repository = repository,
                            year = entry.argument("year")?.toIntOrNull(),
                            onOpenTrip = { navController.navigate(Routes.tripDetail(it)) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.VEHICLES) {
                        VehiclesScreen(
                            repository = repository,
                            onAdd = { navController.navigate(Routes.vehicleEdit()) },
                            onOpen = { navController.navigate(Routes.vehicle(it)) },
                            onReminders = { navController.navigate(Routes.reminders(it)) { launchSingleTop = true } },
                        )
                    }
                    composable(Routes.VEHICLE) { entry ->
                        val vehicleId = entry.argument("vehicleId").orEmpty()
                        VehicleScreen(
                            repository = repository,
                            vehicleId = vehicleId,
                            onEdit = { navController.navigate(Routes.vehicleEdit(vehicleId)) },
                            onShowTrips = { navController.navigate(Routes.vehicleTrips(vehicleId)) },
                            onFuelLog = { navController.navigate(Routes.fuelLog(vehicleId)) },
                            onCosts = { navController.navigate(Routes.costs(vehicleId)) },
                            onReminders = { navController.navigate(Routes.reminders(vehicleId)) },
                            onStats = { navController.navigate(Routes.fuelStats(vehicleId)) },
                            onFuelPrices = { navController.navigate(Routes.FUEL_PRICES) { launchSingleTop = true } },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.FUEL_LOG) { entry ->
                        val vehicleId = entry.argument("vehicleId").orEmpty()
                        FuelLogScreen(
                            repository = repository,
                            vehicleId = vehicleId,
                            onOpen = { navController.navigate(Routes.fueling(vehicleId, it)) { launchSingleTop = true } },
                            onStats = { navController.navigate(Routes.fuelStats(vehicleId)) { launchSingleTop = true } },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.FUELING, listOf("id", "station", "fuel", "price").map(::optionalArgument)) { entry ->
                        val fuel = FuelGrade.entries.firstOrNull { it.name == entry.argument("fuel") }
                        val price = entry.argument("price")?.toDoubleOrNull()
                        FuelingScreen(
                            repository = repository,
                            vehicleId = entry.argument("vehicleId").orEmpty(),
                            fuelingId = entry.argument("id"),
                            onBack = { navController.popBackStack(Routes.FUELING, inclusive = true) },
                            stop = if (fuel != null && price != null) FuelStop(entry.argument("station").orEmpty(), fuel, price) else null,
                        )
                    }
                    composable(Routes.FUEL_STATS) { entry ->
                        FuelStatsScreen(repository, entry.argument("vehicleId").orEmpty(), onBack = { navController.popBackStack(Routes.FUEL_STATS, inclusive = true) })
                    }
                    composable(Routes.COSTS) { entry ->
                        val vehicleId = entry.argument("vehicleId").orEmpty()
                        CostsScreen(
                            repository = repository,
                            vehicleId = vehicleId,
                            onOpen = { navController.navigate(Routes.cost(vehicleId, it)) { launchSingleTop = true } },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.COST, listOf(optionalArgument("id"))) { entry ->
                        CostScreen(
                            repository = repository,
                            vehicleId = entry.argument("vehicleId").orEmpty(),
                            costId = entry.argument("id"),
                            onBack = { navController.popBackStack(Routes.COST, inclusive = true) },
                        )
                    }
                    composable(Routes.REMINDERS) { entry ->
                        val vehicleId = entry.argument("vehicleId").orEmpty()
                        RemindersScreen(
                            repository = repository,
                            vehicleId = vehicleId,
                            onOpen = { navController.navigate(Routes.reminder(vehicleId, it)) { launchSingleTop = true } },
                            onBack = { navController.popBackStack(Routes.REMINDERS, inclusive = true) },
                        )
                    }
                    composable(Routes.REMINDER, listOf(optionalArgument("id"))) { entry ->
                        ReminderScreen(
                            repository = repository,
                            vehicleId = entry.argument("vehicleId").orEmpty(),
                            reminderId = entry.argument("id"),
                            onBack = { navController.popBackStack(Routes.REMINDER, inclusive = true) },
                        )
                    }
                    composable(Routes.VEHICLE_EDIT, listOf(optionalArgument("vehicleId"))) { entry ->
                        VehicleEditScreen(
                            repository = repository,
                            vehicleId = entry.argument("vehicleId"),
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            repository = repository,
                            onAutomatic = { navController.navigate(Routes.SETTINGS_AUTOMATIC) },
                            onGps = { navController.navigate(Routes.SETTINGS_GPS) },
                            onBackup = { navController.navigate(Routes.SETTINGS_BACKUP) },
                            onPlaces = { navController.navigate(Routes.SETTINGS_PLACES) },
                            onSync = { navController.navigate(Routes.SETTINGS_SYNC) },
                        )
                    }
                    composable(Routes.SETTINGS_AUTOMATIC) {
                        AutomaticRecordingScreen(
                            repository = repository,
                            onSetupCheck = { navController.navigate(Routes.SETTINGS_CHECK) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.SETTINGS_CHECK) {
                        SetupCheckScreen(repository, onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SETTINGS_GPS) {
                        GpsScreen(repository, onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SETTINGS_PLACES) {
                        PlacesScreen(repository, onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SETTINGS_BACKUP) {
                        BackupScreen(repository, onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SETTINGS_SYNC) {
                        SyncScreen(repository, onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}

/** Offers to take back the deletion of a trip for a few seconds. After that, it is still under "Restore trips". */
@Composable
private fun DeletionNotice(change: Long, onUndo: () -> Unit, onTimeout: () -> Unit, modifier: Modifier) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(change) {
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(NOTICE_MILLIS, containsIcons = true, containsText = true, containsControls = true)
                ?: NOTICE_MILLIS,
        )
        onTimeout()
    }
    NoticeBar("Trip deleted", "Undo", WheelIcons.Undo, onUndo, modifier.padding(horizontal = 20.dp, vertical = if (isLandscape()) 3.dp else 8.dp))
}

/** Keeps live trip status and a Stop key within reach while browsing other pages. */
@Composable
private fun RecordingBar(
    status: RecordingStatus,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val elapsed = rememberElapsedSeconds(status)
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 28.dp else 18.dp)
    val border = if (ClusterStyle.isModern) WheelColors.PanelBorder else WheelColors.WellBorder
    val label = if (status.isFinalizing) {
        "Saving trip…"
    } else {
        "Recording · ${formatDistance(status.liveTrack.meters)} · ${formatDuration(elapsed.toDouble())}"
    }
    Row(
        modifier
            .padding(horizontal = 20.dp, vertical = if (isLandscape()) 3.dp else 6.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(if (ClusterStyle.isOneUi) WheelColors.Well else WheelColors.Panel)
            .border(1.dp, border, shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = 16.dp, end = 10.dp)
            .padding(vertical = if (isLandscape()) 2.dp else 8.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(WheelColors.Accent, CircleShape))
        Text(label, Modifier.weight(1f), style = WheelType.BodyBold, maxLines = 1)
        if (!status.isFinalizing) {
            IconKey(
                WheelIcons.Stop,
                "Stop trip",
                onStop,
                width = 60.dp,
                height = 46.dp,
                tone = KeyTone.Danger,
            )
        }
    }
}

/** Whether the tabs are a row in the middle of the bottom. The keys of the W201, W204 and W212 designs and the switches of the R50 belong side by side, and a tablet has the height for it. */
@Composable
private fun hasCentredTabs(): Boolean = isLandscape() && isLargeScreen() && (ClusterStyle.isW201 || ClusterStyle.isW204 || ClusterStyle.isW212 || ClusterStyle.isR50)

/** The width of a key in a centred row. */
private val CentredTabWidth = 112.dp

@Composable
private fun BottomBar(currentRoute: String?, onSelect: (String) -> Unit) {
    if (ClusterStyle.isW220) {
        Row(
            Modifier
                .padding(top = 3.dp)
                .fillMaxWidth()
                .woodConsole()
                .navigationBarsPadding()
                .padding(start = 7.dp, end = 7.dp, top = 11.dp, bottom = 14.dp)
                .selectableGroup(),
        ) {
            bottomDestinations.forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Tab(it, currentRoute, onSelect, Modifier.padding(horizontal = 4.dp).widthIn(max = 72.dp).fillMaxWidth().height(74.dp))
                }
            }
        }
        return
    }
    if (ClusterStyle.isW206) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 6.dp)) {
            RowDivider()
            Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp).fillMaxWidth().selectableGroup()) {
                bottomDestinations.forEach { Tab(it, currentRoute, onSelect, Modifier.weight(1f).height(70.dp)) }
            }
        }
        return
    }
    if (ClusterStyle.isW212) {
        Box(Modifier.fillMaxWidth().metalPlate().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 15.dp, bottom = 9.dp), Alignment.Center) {
            SilverKeys(Modifier.widthIn(max = 560.dp).selectableGroup()) {
                bottomDestinations.forEach { Tab(it, currentRoute, onSelect, Modifier.weight(1f).height(58.dp)) }
            }
        }
        return
    }
    if (ClusterStyle.isR50) {
        Box(Modifier.fillMaxWidth().togglePanel().navigationBarsPadding().padding(bottom = 2.dp), Alignment.Center) {
            Row(Modifier.widthIn(max = 460.dp).fadedEnds().selectableGroup()) {
                bottomDestinations.forEach { Tab(it, currentRoute, onSelect, Modifier.weight(1f)) }
            }
        }
        return
    }
    if (ClusterStyle.isModern) {
        Row(
            Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp).fillMaxWidth().selectableGroup(),
            Arrangement.spacedBy(4.dp),
        ) {
            bottomDestinations.forEach { Tab(it, currentRoute, onSelect, Modifier.weight(1f).height(if (ClusterStyle.isOneUi) 54.dp else 64.dp)) }
        }
        return
    }
    if (ClusterStyle.isW204) {
        KeyTray(Modifier.navigationBarsPadding().padding(top = 6.dp, bottom = 10.dp).fillMaxWidth().selectableGroup()) {
            // The bar itself goes from edge to edge.
            val isCentred = hasCentredTabs()
            if (isCentred) Spacer(Modifier.weight(1f))
            bottomDestinations.forEach { Tab(it, currentRoute, onSelect, (if (isCentred) Modifier.width(CentredTabWidth) else Modifier.weight(1f)).height(68.dp)) }
            if (isCentred) Spacer(Modifier.weight(1f))
        }
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .background(WheelColors.Background)
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        KeyTray((if (hasCentredTabs()) Modifier.width(CentredTabWidth * bottomDestinations.size) else Modifier.fillMaxWidth()).selectableGroup()) {
            bottomDestinations.forEach { Tab(it, currentRoute, onSelect, Modifier.weight(1f).height(64.dp)) }
        }
    }
}

/** The tabs down the left side, which leaves the height to the page in landscape. */
@Composable
private fun TabRail(currentRoute: String?, onSelect: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxHeight()
            .then(if (ClusterStyle.isW220) Modifier.woodRail().padding(end = 12.dp) else if (ClusterStyle.isW212) Modifier.metalPlate(sideways = true).padding(end = 12.dp) else if (ClusterStyle.isR50) Modifier.togglePanel(sideways = true).padding(end = 6.dp) else Modifier)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 12.dp, top = 8.dp, bottom = 12.dp)
            .width(if (ClusterStyle.isR50) 82.dp else 76.dp)
            .selectableGroup()
            .then(
                when (ClusterStyle.design) {
                    ClusterDesign.W201 -> Modifier.well().padding(4.dp)
                    ClusterDesign.W204 -> Modifier.chromeBar()
                    ClusterDesign.W212 -> Modifier.silverSlot()
                    ClusterDesign.W206, ClusterDesign.W220, ClusterDesign.R50, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(if (ClusterStyle.isW220) 7.dp else 3.dp),
    ) {
        bottomDestinations.forEach { Tab(it, currentRoute, onSelect, Modifier.weight(1f).fillMaxWidth()) }
    }
}

@Composable
private fun Tab(
    destination: BottomDestination,
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier,
) {
    val isSelected = destination.route == currentRoute
    TabKey(
        label = destination.label,
        icon = destination.icon,
        selected = isSelected,
        onClick = { if (!isSelected) onSelect(destination.route) },
        modifier = modifier,
    )
}
