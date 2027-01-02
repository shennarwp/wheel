package com.shennarwp.wheel.ui.screens

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GpsSensitivity
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WidgetHighlight
import com.shennarwp.wheel.data.AutoBackup
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.data.RenameResult
import com.shennarwp.wheel.data.SyncRole
import com.shennarwp.wheel.data.TripLookup
import com.shennarwp.wheel.data.WeatherLookup
import com.shennarwp.wheel.data.WeatherStop
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.triggers.AndroidAutoMonitor
import com.shennarwp.wheel.triggers.RecordingAutomation
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.ChoiceMenu
import com.shennarwp.wheel.ui.components.ClimateHeight
import com.shennarwp.wheel.ui.components.ConfirmDialog
import com.shennarwp.wheel.ui.components.GlossLampStrip
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.LocalBacklight
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.LocalSharedWheelPanel
import com.shennarwp.wheel.ui.components.MapSpeedometer
import com.shennarwp.wheel.ui.components.ModernLamps
import com.shennarwp.wheel.ui.components.PageSection
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.R50LampStrip
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.SwitchKey
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.TellTale
import com.shennarwp.wheel.ui.components.TellTaleLight
import com.shennarwp.wheel.ui.components.TellTaleStrip
import com.shennarwp.wheel.ui.components.ThresholdBar
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.card
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.sharedPanel
import com.shennarwp.wheel.ui.components.wideCard
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatSeconds
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.widget.label
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: WheelRepository,
    onAutomatic: () -> Unit,
    onGps: () -> Unit,
    onBackup: () -> Unit,
    onPlaces: () -> Unit,
    onSync: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var renameMessage by remember { mutableStateOf<String?>(null) }
    val tripCount by produceState(0, repository) { value = runCatching { repository.listTripSummaries().size }.getOrDefault(0) }
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    val autoBackup by AutoBackup.state.collectAsStateWithLifecycle()
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository) { value = repository.listVehicles() }
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val sync by DeviceSync.state.collectAsStateWithLifecycle()
    // On a viewer, the main phone can change them while this page is open.
    LaunchedEffect(repository, if (sync.role == SyncRole.VIEWER) dataVersion else 0L) { settings = repository.loadSettings() }
    val lookup by repository.lookups.details.collectAsStateWithLifecycle()
    val isLookingUp by repository.lookups.isRunning.collectAsStateWithLifecycle()
    val incomplete by produceState<Int?>(null, repository, dataVersion, isLookingUp) {
        value = runCatching { repository.lookups.countIncompleteTrips() }.getOrNull()
    }

    val weatherLookup by repository.lookups.weather.collectAsStateWithLifecycle()
    val withoutWeather by produceState<Int?>(null, repository, dataVersion, isLookingUp) {
        value = runCatching { repository.lookups.countTripsWithoutWeather() }.getOrNull()
    }

    fun update(change: (AppSettings) -> AppSettings) {
        val updated = change(settings ?: return)
        settings = updated
        repository.saveSettings(updated)
    }

    SettingsContent(
        settings = settings ?: return,
        vehicles = vehicles,
        permissions = { PermissionLamps() },
        onTriggers = { triggers -> update { it.copy(triggers = triggers) } },
        onDesign = { design ->
            ClusterStyle.design = design
            update { it.copy(design = design) }
        },
        onNightDimming = { on ->
            ClusterStyle.dimsAtNight = on
            update { it.copy(nightDimming = on) }
        },
        onSimpleGraphics = { on ->
            ClusterStyle.isSimple = on
            update { it.copy(simpleGraphics = on) }
        },
        onIconFollowsDesign = { on -> update { it.copy(iconFollowsDesign = on) } },
        onWidgetHighlight = { highlight -> update { it.copy(widgetHighlight = highlight) } },
        onMonthlySummary = { on -> update { it.copy(monthlySummary = on) } },
        onMilestones = { on -> update { it.copy(milestones = on) } },
        onThresholdStep = { index, direction ->
            update { it.copy(speedThresholds = SpeedThresholds(stepThreshold(it.speedThresholds.thresholdsKmh, index, direction))) }
        },
        onDefaultVehicle = { id -> update { it.copy(defaultVehicleId = id) } },
        onAutomatic = onAutomatic,
        onGps = onGps,
        onBackup = onBackup,
        backupFailed = autoBackup.hasFailed,
        incompleteTrips = incomplete,
        lookup = lookup,
        isLookingUp = isLookingUp,
        onLookup = repository.lookups::lookUpMissing,
        onWeather = { on -> update { it.copy(weather = on) } },
        withoutWeather = withoutWeather,
        weatherLookup = weatherLookup,
        onPlaces = onPlaces,
        syncSummary = syncSummary(sync),
        onSync = onSync,
        tripCount = tripCount,
        renameMessage = renameMessage,
        onRenameTrips = {
            scope.launch {
                renameMessage = runCatching { repository.renameAllTrips() }.fold(::renameSummary) { "Could not rename the trips: ${it.message}" }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsContent(
    settings: AppSettings,
    vehicles: List<Vehicle>,
    permissions: @Composable () -> Unit,
    onTriggers: (TriggerSettings) -> Unit,
    onDesign: (ClusterDesign) -> Unit,
    onNightDimming: (Boolean) -> Unit,
    onThresholdStep: (Int, Int) -> Unit,
    onDefaultVehicle: (String?) -> Unit,
    onAutomatic: () -> Unit,
    onGps: () -> Unit,
    onBackup: () -> Unit,
    backupFailed: Boolean = false,
    incompleteTrips: Int? = null,
    lookup: TripLookup? = null,
    isLookingUp: Boolean = false,
    onLookup: () -> Unit = {},
    onPlaces: () -> Unit = {},
    syncSummary: String = "Off",
    onSync: () -> Unit = {},
    tripCount: Int = 0,
    renameMessage: String? = null,
    onRenameTrips: () -> Unit = {},
    onSimpleGraphics: (Boolean) -> Unit = {},
    onIconFollowsDesign: (Boolean) -> Unit = {},
    onWidgetHighlight: (WidgetHighlight) -> Unit = {},
    onMonthlySummary: (Boolean) -> Unit = {},
    onMilestones: (Boolean) -> Unit = {},
    onWeather: (Boolean) -> Unit = {},
    withoutWeather: Int? = null,
    weatherLookup: WeatherLookup? = null,
) {
    val isViewer = LocalIsViewer.current
    var confirmsRename by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    var choosingVehicle by remember { mutableStateOf(false) }
    WheelPage(
        header = { PageTitle("Settings") },
        scrollsApart = true,
        second = {
            PageSection("Design", Modifier.padding(top = 8.dp, bottom = 10.dp))
            DesignPreview(settings.design, Modifier.padding(bottom = 10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ClusterDesign.entries.map { it to it.label }.chunked(3).forEach {
                    SelectorKeys(it, settings.design, onDesign, Modifier.edgeToEdge().fillMaxWidth())
                }
            }
            Group(Modifier.padding(top = 10.dp)) {
                SwitchRow(
                    title = "App icon follows design",
                    subtitle = "Changes when you leave",
                    icon = WheelIcons.Home,
                    checked = settings.iconFollowsDesign,
                    onCheckedChange = onIconFollowsDesign,
                )
                if (!isViewer || ClusterStyle.hasLitDials) {
                    SwitchRow(
                        title = "Dim at night",
                        subtitle = if (ClusterStyle.isW212) "Black dials after sunset, dimmer recording" else if (ClusterStyle.isR50) "Red dials after sunset, dimmer recording" else "Recording page, after sunset",
                        icon = WheelIcons.Moon,
                        checked = settings.nightDimming,
                        onCheckedChange = onNightDimming,
                    )
                }
                SwitchRow(
                    title = "Simple graphics",
                    subtitle = "Faster on slow phones",
                    icon = WheelIcons.Dial,
                    checked = settings.simpleGraphics,
                    onCheckedChange = onSimpleGraphics,
                    divider = false,
                )
            }

            Section("Overview widget", Modifier.padding(top = 18.dp)) {
                var choosesHighlight by remember { mutableStateOf(false) }
                Box {
                    LinkRow(
                        title = "What to show",
                        subtitle = settings.widgetHighlight.label,
                        onClick = { choosesHighlight = true },
                        divider = false,
                        icon = WheelIcons.Star,
                        endIcon = WheelIcons.Expand,
                    )
                    ChoiceMenu(choosesHighlight, WidgetHighlight.entries, settings.widgetHighlight, { it.label }, onDismiss = { choosesHighlight = false }, onWidgetHighlight)
                }
            }
            Caption(
                if (settings.widgetHighlight == WidgetHighlight.DEFAULT) "New records and the latest trip first, then another figure about every hour" else "While there is nothing to show for it, the widget shows the default",
                Modifier.padding(top = 8.dp),
            )

            // The rest belongs to the data, or to recording it.
            if (isViewer) return@WheelPage

            PageSection("Speed thresholds, km/h", Modifier.padding(top = 18.dp, bottom = if (ClusterStyle.isModern && !ClusterStyle.isW212) 6.dp else 10.dp))
            val thresholds = settings.speedThresholds.thresholdsKmh
            val sharesPanel = (ClusterStyle.isW206 || ClusterStyle.isW212 || ClusterStyle.isW220) && thresholds.size == 4
            if (ClusterStyle.isModern && !sharesPanel) {
                Group(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp)) {
                    if (thresholds.isNotEmpty()) ThresholdBar(thresholds, ::plainNumber, ::stepThreshold, onThresholdStep)
                }
            } else {
                FlowRow(
                    Modifier.fillMaxWidth().then(if (sharesPanel) Modifier.sharedPanel(4) else Modifier),
                    horizontalArrangement = if (thresholds.size % 4 == 0) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = if (ClusterStyle.isW204) 2 else 4,
                ) {
                    val scaleEnd = if (thresholds.last() > 160.0) MAX_THRESHOLD else 160.0
                    thresholds.indices.forEach { index ->
                        fun neighbour(direction: Int): String? =
                            stepThreshold(thresholds, index, direction)[index].takeIf { it != thresholds[index] }?.let(::plainNumber)
                        CompositionLocalProvider(LocalSharedWheelPanel provides sharesPanel) {
                            Thumbwheel(
                                description = "Speed threshold ${index + 1}, km/h",
                                previous = neighbour(-1),
                                current = plainNumber(thresholds[index]),
                                next = neighbour(1),
                                onStep = { onThresholdStep(index, it) },
                                modifier = if (sharesPanel || ClusterStyle.isW204) Modifier.weight(1f) else Modifier,
                                position = (thresholds[index] / scaleEnd).toFloat(),
                                width = if (isNarrow()) 64.dp else 76.dp,
                                height = if (ClusterStyle.isW212) ClimateHeight else 92.dp,
                                knobSize = 124.dp,
                                knobSteps = (scaleEnd / THRESHOLD_STEP).toInt(),
                            )
                        }
                    }
                }
            }

            Section("Recording and data", Modifier.padding(top = 18.dp)) {
                LinkRow(
                    title = "Default vehicle",
                    subtitle = vehicles.firstOrNull { it.id == settings.defaultVehicleId }?.let(::formatVehicleName) ?: "Not set",
                    onClick = { choosingVehicle = true },
                    icon = WheelIcons.Car,
                )
                LinkRow(
                    "Named places",
                    settings.places.map { it.name }.sortedBy { it.lowercase() }.joinToString(", ").ifEmpty { "Home, work and others" },
                    onPlaces,
                    icon = WheelIcons.Pin,
                )
                val sensitivity = if (settings.gpsFilter.sensitivity == GpsSensitivity.STRICT) "Strict" else "Normal"
                LinkRow("GPS and maps", "$sensitivity sensitivity", onGps, icon = WheelIcons.Gps)
                SwitchRow(
                    title = "Monthly summary",
                    subtitle = "Notification on the 1st",
                    icon = WheelIcons.Calendar,
                    checked = settings.monthlySummary,
                    onCheckedChange = onMonthlySummary,
                )
                SwitchRow(
                    title = "Milestones",
                    subtitle = "Notification after the trip",
                    icon = WheelIcons.Star,
                    checked = settings.milestones,
                    onCheckedChange = onMilestones,
                )
                LinkRow("Sync", syncSummary, onSync, icon = WheelIcons.Automatic)
                val backupSummary = if (backupFailed) "Automatic backup failed" else "ZIP, GPX or Fuelio"
                LinkRow("Backup and import", backupSummary, onBackup, divider = false, icon = WheelIcons.Upload)
            }

            Section("Trip details", Modifier.padding(top = 18.dp)) {
                SwitchRow(
                    title = "Weather",
                    subtitle = "Sends dates and rough locations",
                    icon = WheelIcons.Cloud,
                    checked = settings.weather,
                    onCheckedChange = onWeather,
                )
                LinkRow(
                    "Weather data by Open-Meteo.com",
                    "Licence CC BY 4.0",
                    { runCatching { uriHandler.openUri("https://open-meteo.com/") } },
                    divider = false,
                    icon = WheelIcons.Share,
                )
            }
            val withoutWanted = if (settings.weather) withoutWeather else 0
            Caption(
                missingSummary(incompleteTrips, lookup, withoutWanted, weatherLookup.takeIf { settings.weather }, isLookingUp),
                Modifier.padding(top = 8.dp, bottom = 10.dp),
            )
            KeyTray(Modifier.edgeToEdge().fillMaxWidth()) {
                LabelKey(
                    "Look up missing details",
                    onLookup,
                    Modifier.weight(1f),
                    WheelIcons.Place,
                    height = 50.dp,
                    enabled = !isLookingUp && (incompleteTrips ?: 0) + (withoutWanted ?: 0) > 0,
                )
            }

            PageSection("Trip names", Modifier.padding(top = 18.dp))
            Caption(
                renameMessage ?: "New trips are named after their streets, or their cities if these differ. Named places come first.",
                Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            KeyTray(Modifier.edgeToEdge().fillMaxWidth()) {
                LabelKey(
                    "Rename all trips",
                    { confirmsRename = true },
                    Modifier.weight(1f),
                    WheelIcons.Edit,
                    height = 50.dp,
                    enabled = tripCount > 0,
                )
            }
        },
    ) {
        if (isViewer) {
            permissions()
            Section("Data of the main phone", Modifier.padding(top = 14.dp)) {
                LinkRow("Sync", syncSummary, onSync, icon = WheelIcons.Automatic)
                LinkRow("Backup", if (backupFailed) "Automatic backup failed" else "ZIP", onBackup, divider = false, icon = WheelIcons.Upload)
            }
            return@WheelPage
        }
        permissions()
        Section("Start automatically", Modifier.padding(top = 14.dp)) {
            TriggerSwitches(settings.triggers, onTriggers)
            LinkRow("Auto-stop", autoStopSummary(settings.triggers), onAutomatic, divider = false, icon = WheelIcons.Automatic)
        }
    }

    if (confirmsRename) {
        ConfirmDialog(
            title = if (tripCount == 1) "Rename your trip?" else "Rename all $tripCount trips?",
            text = "All names will be changed, also those you typed yourself:\n\n" +
                "Same city: street → street\n" +
                "Different cities: city → city\n" +
                "Different countries: city, DE → city, AT\n\n" +
                "Your named places come first. Trips without an address keep their name. This can’t be undone.",
            cancelLabel = "Cancel",
            confirmLabel = "Rename",
            icon = WheelIcons.Edit,
            tone = KeyTone.Primary,
            onConfirm = {
                confirmsRename = false
                onRenameTrips()
            },
            onDismiss = { confirmsRename = false },
        )
    }
    if (choosingVehicle) {
        WheelSheet("Default vehicle", onDismiss = { choosingVehicle = false }) {
            VehicleKeys(vehicles, settings.defaultVehicleId) {
                onDefaultVehicle(it)
                choosingVehicle = false
            }
            Caption(
                if (vehicles.isEmpty()) "Add a vehicle first, under Vehicles." else "Used for new trips.",
                Modifier.padding(top = 12.dp),
            )
        }
    }
}

private fun renameSummary(result: RenameResult): String {
    val named = "Renamed ${formatCount(result.named, "trip")}."
    return if (result.unknown == 0) named else "$named ${formatCount(result.unknown, "trip")} without an address kept their name."
}

private fun missingSummary(incomplete: Int?, lookup: TripLookup?, withoutWeather: Int?, weather: WeatherLookup?, isLookingUp: Boolean): String {
    if (isLookingUp) {
        return when {
            weather?.isRunning == true -> "Looking up the weather of trip ${weather.done + 1} of ${weather.total}"
            lookup?.isRunning == true -> "Looking up trip ${lookup.done + 1} of ${lookup.total}"
            else -> "Looking up"
        }
    }
    if (incomplete == null || withoutWeather == null) return "Addresses, ETA, countries and weather"
    val found = listOfNotNull(
        lookup?.changed?.takeIf { it > 0 }?.let { "Updated ${formatCount(it, "trip")}." },
        weather?.added?.takeIf { it > 0 }?.let { "Added the weather to ${formatCount(it, "trip")}." },
        when (weather?.stop) {
            WeatherStop.LIMIT -> "Open-Meteo takes no more requests for now."
            WeatherStop.NO_CONNECTION -> "Open-Meteo can’t be reached. Check your internet connection."
            null -> "Nothing found. Check your internet connection.".takeIf { lookup != null && lookup.total > 0 && lookup.changed == 0 && incomplete > 0 }
        },
    )
    val missing = listOfNotNull(
        when (incomplete) {
            0 -> null
            1 -> "1 trip lacks an address, ETA or other details."
            else -> "$incomplete trips lack an address, ETA or other details."
        },
        when (withoutWeather) {
            0 -> null
            1 -> "1 trip has no weather."
            else -> "$withoutWeather trips have no weather."
        },
    )
    val rest = if (missing.isEmpty()) listOf("All trips are complete.") else missing + "Checked once a day."
    return (found + rest).joinToString(" ")
}

@Composable
private fun DesignPreview(design: ClusterDesign, modifier: Modifier = Modifier) {
    val hasDayNight = !ClusterStyle.isModern || ClusterStyle.hasRaisedKeys
    var previewNight by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().card().padding(14.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalBacklight provides if (hasDayNight && previewNight) 1f else 0f) {
            MapSpeedometer(speedKmh = 84.0, tripMeters = 12_400.0, modifier = Modifier.size(116.dp))
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(design.label, style = WheelType.BodyBold)
            Caption(design.summary)
            if (hasDayNight) {
                SmallKey(
                    if (previewNight) "Night" else "Day",
                    { previewNight = !previewNight },
                    Modifier.padding(top = 4.dp),
                    icon = if (previewNight) WheelIcons.Moon else WheelIcons.Sun,
                )
            }
        }
    }
}

private val ClusterDesign.summary: String
    get() = when (this) {
        ClusterDesign.W201 -> "Classic dials with a rolling odometer"
        ClusterDesign.W204 -> "Silver rings and a display"
        ClusterDesign.W206 -> "Digital dials over a blue horizon"
        ClusterDesign.W212 -> "Deep silver dials and silver keys"
        ClusterDesign.W220 -> "Segment dials and wood"
        ClusterDesign.R50 -> "Silver dials and toggle switches"
        ClusterDesign.LIGHT_BLUE -> "Modern and bright, with blue accents"
        ClusterDesign.DARK_GREEN -> "Modern and dark, with green accents"
        ClusterDesign.ONE_UI_DARK -> "Black, like the apps on a Samsung phone"
    }

private val ClusterDesign.label: String
    get() = when (this) {
        ClusterDesign.W201, ClusterDesign.W204, ClusterDesign.W206, ClusterDesign.W212, ClusterDesign.W220, ClusterDesign.R50 -> name
        ClusterDesign.LIGHT_BLUE -> "Light blue"
        ClusterDesign.DARK_GREEN -> "Dark green"
        ClusterDesign.ONE_UI_DARK -> "One UI Dark"
    }

private const val THRESHOLD_STEP = 5
private const val MAX_THRESHOLD = 250.0

private fun plainNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

/** Moves one threshold to the next multiple of 5, never past its neighbours. */
internal fun stepThreshold(thresholds: List<Double>, index: Int, direction: Int): List<Double> {
    val current = thresholds[index] / THRESHOLD_STEP
    val steps = if (direction > 0) floor(current) + 1 else ceil(current) - 1
    val target = steps * THRESHOLD_STEP
    val lower = thresholds.getOrNull(index - 1) ?: 0.0
    val upper = thresholds.getOrNull(index + 1) ?: (MAX_THRESHOLD + 1)
    if (target <= lower || target >= upper) return thresholds
    return thresholds.toMutableList().also { it[index] = target }
}

private fun autoStopSummary(triggers: TriggerSettings): String {
    val disconnect = "${formatSeconds(triggers.autoStopDelaySeconds)} after disconnecting"
    val stationary = triggers.stationaryStopSeconds ?: return disconnect
    return "$disconnect, ${formatSeconds(stationary)} when stationary"
}

@Composable
internal fun TriggerSwitches(triggers: TriggerSettings, onTriggers: (TriggerSettings) -> Unit, lastDivider: Boolean = true) {
    val context = LocalContext.current
    fun onBluetooth(checked: Boolean) {
        onTriggers(triggers.copy(carBluetoothEnabled = checked))
        if (!checked) RecordingAutomation.onSourceDisabled(context, TriggerSource.CAR_BLUETOOTH)
    }

    fun onAndroidAuto(checked: Boolean) {
        onTriggers(triggers.copy(androidAutoEnabled = checked))
        if (checked) {
            AndroidAutoMonitor.refresh()
        } else {
            RecordingAutomation.onSourceDisabled(context, TriggerSource.ANDROID_AUTO)
        }
    }

    if (ClusterStyle.isW204) {
        KeyTray(Modifier.padding(vertical = 10.dp).edgeToEdge().fillMaxWidth()) {
            SwitchKey("Car Bluetooth", WheelIcons.Bluetooth, triggers.carBluetoothEnabled, ::onBluetooth)
            SwitchKey("Android Auto", WheelIcons.Navigation, triggers.androidAutoEnabled, ::onAndroidAuto)
        }
        return
    }
    SwitchRow(
        title = "Car Bluetooth",
        subtitle = "When your car connects",
        icon = WheelIcons.Bluetooth,
        checked = triggers.carBluetoothEnabled,
        onCheckedChange = ::onBluetooth,
    )
    SwitchRow(
        title = "Android Auto",
        subtitle = "When Android Auto connects",
        icon = WheelIcons.Navigation,
        checked = triggers.androidAutoEnabled,
        onCheckedChange = ::onAndroidAuto,
        divider = lastDivider,
    )
}

internal enum class PermissionLamp(
    val label: String,
    val icon: ImageVector,
    val help: String,
    val isGranted: (Context) -> Boolean,
) {
    Location(
        "Location",
        WheelIcons.Gps,
        "Allow location to record trips.",
        WheelPermissions::hasForegroundLocation,
    ),
    Alerts(
        "Alerts",
        WheelIcons.Bell,
        "Allow notifications to see and stop a recording.",
        WheelPermissions::hasNotificationPermission,
    ),
    Bluetooth(
        "Bluetooth",
        WheelIcons.Bluetooth,
        "Allow nearby devices to start with your car.",
        WheelPermissions::hasBluetoothPermissions,
    ),
    AlwaysOn(
        "Always on",
        WheelIcons.Place,
        "Set location to “Allow all the time” for automatic starts.",
        WheelPermissions::hasBackgroundLocation,
    ),
    Battery(
        "Battery",
        WheelIcons.Battery,
        "Allow unrestricted battery use so recording keeps running.",
        WheelPermissions::isIgnoringBatteryOptimizations,
    ),
}

/** The missing permissions, and how to ask for each of them. */
internal class PermissionRequests(val missing: List<PermissionLamp>, val request: (PermissionLamp) -> Unit)

@Composable
internal fun rememberPermissionRequests(): PermissionRequests {
    val context = LocalContext.current
    val isViewer = LocalIsViewer.current
    fun missing() = PermissionLamp.entries.filterNot { it.isGranted(context) }
    var missing by remember { mutableStateOf(missing()) }
    LifecycleResumeEffect(Unit) {
        missing = missing()
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        missing = missing()
        // Android stops showing its dialog after repeated refusals; app info still works.
        if (results.isNotEmpty() && results.values.none { it }) WheelPermissions.openAppSettings(context)
    }
    return PermissionRequests(missing) { lamp ->
        when (lamp) {
            PermissionLamp.Location, PermissionLamp.Alerts -> {
                // A viewer has no recording to notify about.
                val wanted = if (isViewer) WheelPermissions.missingLocationPermissions(context) else WheelPermissions.missingForegroundPermissions(context)
                launcher.launch(wanted.toTypedArray())
            }
            PermissionLamp.Bluetooth ->
                launcher.launch(WheelPermissions.missingBluetoothPermissions(context).toTypedArray())
            PermissionLamp.AlwaysOn -> when {
                !WheelPermissions.hasForegroundLocation(context) ->
                    launcher.launch(WheelPermissions.missingForegroundPermissions(context).toTypedArray())
                Build.VERSION.SDK_INT == Build.VERSION_CODES.Q ->
                    launcher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                else -> WheelPermissions.openAppSettings(context)
            }
            PermissionLamp.Battery -> WheelPermissions.requestIgnoreBatteryOptimizations(context)
        }
    }
}

@Composable
private fun PermissionLamps() {
    val permissions = rememberPermissionRequests()
    PermissionStrip(permissions.missing, permissions.request)
}

/** Green lamps are granted. Amber ones are missing and can be tapped. A viewer only needs the location, so its other lamps are white, or off in the W212 and the R50. */
@Composable
internal fun PermissionStrip(missing: List<PermissionLamp>, onRequest: (PermissionLamp) -> Unit) {
    val isViewer = LocalIsViewer.current
    val needsHelp = if (isViewer) PermissionLamp.Location in missing else missing.isNotEmpty()
    val help = when {
        isViewer && needsHelp -> "Allow location to see where you are on the map of the parked car. Tap the location lamp."
        isViewer -> "Location is allowed. Only a phone that records needs the others."
        needsHelp -> "${missing.first().help} Tap the amber lamp."
        else -> "All permissions granted"
    }
    val tellTales = PermissionLamp.entries.map { lamp ->
        if (isViewer) {
            val state = if (lamp !in missing) "Granted" else if (lamp == PermissionLamp.Location) "Missing" else "Not needed"
            val light = if (lamp == PermissionLamp.Location && state == "Granted") TellTaleLight.Green else TellTaleLight.White
            TellTale(lamp.label, lamp.icon, light, state, if (state == "Missing") ({ onRequest(lamp) }) else null)
        } else if (lamp in missing) {
            TellTale(lamp.label, lamp.icon, TellTaleLight.Amber, "Missing") { onRequest(lamp) }
        } else {
            TellTale(lamp.label, lamp.icon, TellTaleLight.Green, "Granted")
        }
    }
    if (ClusterStyle.isModern) {
        Column(Modifier.padding(top = 6.dp).fillMaxWidth().wideCard().padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 10.dp)) {
            when {
                ClusterStyle.isW212 -> GlossLampStrip(tellTales, Modifier.padding(horizontal = 8.dp))
                ClusterStyle.isR50 -> R50LampStrip(tellTales, Modifier.padding(horizontal = 8.dp))
                else -> ModernLamps(tellTales, Arrangement.SpaceAround)
            }
            Text(
                help,
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
                style = WheelType.Caption,
                color = WheelColors.Ink,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    TellTaleStrip(tellTales, Modifier.padding(top = 6.dp))
    Caption(help, Modifier.padding(top = 8.dp), if (needsHelp) WheelColors.Ink else WheelColors.Muted)
}
