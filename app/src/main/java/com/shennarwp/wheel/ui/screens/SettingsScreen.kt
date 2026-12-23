package com.shennarwp.wheel.ui.screens

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.shennarwp.wheel.data.AutoBackup
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.triggers.AndroidAutoMonitor
import com.shennarwp.wheel.triggers.RecordingAutomation
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LampStrip
import com.shennarwp.wheel.ui.components.LampTone
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.LocalSharedWheelPanel
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.StackedLamp
import com.shennarwp.wheel.ui.components.SwitchKey
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.wheelPanel
import com.shennarwp.wheel.ui.formatSeconds
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun SettingsScreen(
    repository: WheelRepository,
    onAutomatic: () -> Unit,
    onGps: () -> Unit,
    onBackup: () -> Unit,
) {
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    val autoBackup by AutoBackup.state.collectAsStateWithLifecycle()
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository) { value = repository.listVehicles() }
    LaunchedEffect(repository) { settings = repository.loadSettings() }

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
        onNightDimming = { on -> update { it.copy(nightDimming = on) } },
        onThresholdStep = { index, direction ->
            update { it.copy(speedThresholds = SpeedThresholds(stepThreshold(it.speedThresholds.thresholdsKmh, index, direction))) }
        },
        onDefaultVehicle = { id -> update { it.copy(defaultVehicleId = id) } },
        onAutomatic = onAutomatic,
        onGps = onGps,
        onBackup = onBackup,
        backupFailed = autoBackup.hasFailed,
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
) {
    var choosingVehicle by remember { mutableStateOf(false) }
    WheelPage(
        header = { PageTitle("Settings") },
        second = {
            SectionTitle("Design", Modifier.padding(top = 8.dp, bottom = 10.dp))
            SelectorKeys(
                ClusterDesign.entries.map { it to it.name },
                settings.design,
                onDesign,
                Modifier.edgeToEdge().fillMaxWidth(),
            )
            Caption(
                when (settings.design) {
                    ClusterDesign.W201 -> "Classic dials with a rolling odometer"
                    ClusterDesign.W204 -> "Silver rings and a display"
                    ClusterDesign.W206 -> "Digital dials over a blue horizon"
                },
                Modifier.padding(top = 8.dp),
            )
            SwitchRow(
                title = "Dim at night",
                subtitle = "Recording page, after sunset",
                icon = WheelIcons.Moon,
                checked = settings.nightDimming,
                onCheckedChange = onNightDimming,
                divider = false,
            )

            SectionTitle("Speed thresholds, km/h", Modifier.padding(top = 18.dp, bottom = 10.dp))
            val thresholds = settings.speedThresholds.thresholdsKmh
            val sharesPanel = ClusterStyle.isW206 && thresholds.size == 4
            FlowRow(
                Modifier.fillMaxWidth().then(if (sharesPanel) Modifier.wheelPanel(4) else Modifier),
                horizontalArrangement = if (thresholds.size % 4 == 0) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = 4,
            ) {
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
                            modifier = if (sharesPanel) Modifier.weight(1f) else Modifier,
                            position = (thresholds[index] / if (thresholds.last() > 160.0) MAX_THRESHOLD else 160.0).toFloat(),
                        )
                    }
                }
            }

            SectionTitle("Recording and data", Modifier.padding(top = 18.dp))
            LinkRow(
                title = "Default vehicle",
                subtitle = vehicles.firstOrNull { it.id == settings.defaultVehicleId }?.let(::formatVehicleName) ?: "Not set",
                onClick = { choosingVehicle = true },
            )
            val sensitivity = if (settings.gpsFilter.sensitivity == GpsSensitivity.STRICT) "Strict" else "Normal"
            LinkRow("GPS and maps", "$sensitivity sensitivity", onGps)
            val backupSummary = if (backupFailed) "Automatic backup failed" else "ZIP, GPX or Fuelio"
            LinkRow("Backup and import", backupSummary, onBackup, divider = false)
        },
    ) {
        permissions()
        SectionTitle("Start automatically", Modifier.padding(top = 14.dp))
        TriggerSwitches(settings.triggers, onTriggers)
        LinkRow("Auto-stop", autoStopSummary(settings.triggers), onAutomatic, divider = false)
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
internal fun TriggerSwitches(triggers: TriggerSettings, onTriggers: (TriggerSettings) -> Unit) {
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
            PermissionLamp.Location, PermissionLamp.Alerts ->
                launcher.launch(WheelPermissions.missingForegroundPermissions(context).toTypedArray())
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

/** Green lamps are granted. Amber ones are missing and can be tapped. */
@Composable
internal fun PermissionStrip(missing: List<PermissionLamp>, onRequest: (PermissionLamp) -> Unit) {
    LampStrip(Modifier.padding(top = 6.dp)) {
        PermissionLamp.entries.forEach { lamp ->
            val isMissing = lamp in missing
            StackedLamp(
                label = lamp.label,
                icon = lamp.icon,
                tone = if (isMissing) LampTone.Amber else LampTone.Green,
                onClick = if (isMissing) ({ onRequest(lamp) }) else null,
                modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {
                    stateDescription = if (isMissing) "Missing" else "Granted"
                },
            )
        }
    }
    Caption(
        if (missing.isEmpty()) "All permissions granted" else "${missing.first().help} Tap the amber lamp.",
        Modifier.padding(top = 8.dp),
        if (missing.isEmpty()) WheelColors.Muted else WheelColors.Ink,
    )
}
