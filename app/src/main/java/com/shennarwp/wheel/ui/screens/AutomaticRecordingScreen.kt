package com.shennarwp.wheel.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.triggers.PairedBluetoothDevice
import com.shennarwp.wheel.triggers.RecordingAutomation
import com.shennarwp.wheel.triggers.pairedBluetoothDevices
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.LocalSharedWheelPanel
import com.shennarwp.wheel.ui.components.MenuRow
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.sharedPanel
import com.shennarwp.wheel.ui.formatSeconds
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons

private val disconnectChoices = listOf(0, 10, 20, 30, 45, 60, 120, 180, 300, 600)
private val stationaryChoices = listOf(null, 60, 120, 180, 300, 600, 900, 1_800)
private val discardChoices = listOf(0, 10, 20, 30, 45, 60, 120, 180, 300)

@Composable
fun AutomaticRecordingScreen(repository: WheelRepository, onSetupCheck: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var pairedDevices by remember { mutableStateOf<List<PairedBluetoothDevice>?>(null) }
    var editedCar by rememberSaveable { mutableStateOf<String?>(null) }
    val vehicles by produceState(emptyList<Vehicle>(), repository) { value = repository.listVehicles() }
    val permissions = rememberPermissionRequests()
    LaunchedEffect(repository) { settings = repository.loadSettings() }

    fun update(change: (TriggerSettings) -> TriggerSettings) {
        val current = settings ?: return
        val updated = current.copy(triggers = change(current.triggers))
        settings = updated
        repository.saveSettings(updated)
    }

    fun addDevice() {
        pairedDevices = pairedBluetoothDevices(context)
        message = if (pairedDevices == null) "Turn on Bluetooth to choose your car." else null
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (WheelPermissions.hasBluetoothPermissions(context)) {
            addDevice()
        } else {
            message = "Allow nearby devices to link your car."
        }
    }

    val triggers = settings?.triggers ?: return
    AutomaticRecordingContent(
        triggers = triggers,
        vehicles = vehicles,
        setupSummary = setupSummary(checkSetup(context, triggers, permissions.missing)),
        message = message,
        onTriggers = { changed -> update { changed } },
        onUpdate = ::update,
        onAddDevice = {
            val missing = WheelPermissions.missingBluetoothPermissions(context)
            if (missing.isEmpty()) addDevice() else permissionLauncher.launch(missing.toTypedArray())
        },
        onCar = { editedCar = it },
        onSetupCheck = onSetupCheck,
        onOpenAppInfo = { WheelPermissions.openAppSettings(context) },
        onBack = onBack,
    )

    pairedDevices?.let { devices ->
        WheelSheet("Choose your car", onDismiss = { pairedDevices = null }) {
            if (devices.isEmpty()) {
                Caption("No paired devices. Pair your car in the Bluetooth settings of your phone first.")
            }
            devices.forEachIndexed { index, device ->
                LinkRow(
                    title = device.name ?: "Unnamed device",
                    subtitle = device.address,
                    onClick = {
                        update {
                            it.withCar(device.address, it.car(device.address).copy(name = device.name))
                                .copy(carBluetoothEnabled = true)
                        }
                        message = "${device.name ?: device.address} linked. Trips start the next time it connects."
                        pairedDevices = null
                        if (vehicles.isNotEmpty()) editedCar = device.address
                    },
                    divider = index < devices.lastIndex,
                )
            }
        }
    }

    editedCar?.takeIf(triggers::isLinked)?.let { address ->
        val car = triggers.car(address)
        WheelSheet(car.name ?: address, onDismiss = { editedCar = null }) {
            Caption("Trips with this car go to", Modifier.padding(bottom = 6.dp))
            VehicleKeys(vehicles, car.vehicleId, noneLabel = "Default vehicle") { vehicleId ->
                update { it.withCar(address, it.car(address).copy(vehicleId = vehicleId)) }
                editedCar = null
            }
            KeyTray(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                LabelKey(
                    "Forget this car",
                    {
                        update { it.withoutCar(address) }
                        RecordingAutomation.onDeviceUnlinked(context, address)
                        message = "${car.name ?: address} is no longer linked"
                        editedCar = null
                    },
                    Modifier.weight(1f),
                    WheelIcons.Trash,
                    contentColor = WheelColors.RedInk,
                )
            }
        }
    }
}

@Composable
internal fun AutomaticRecordingContent(
    triggers: TriggerSettings,
    vehicles: List<Vehicle>,
    setupSummary: String,
    message: String?,
    onTriggers: (TriggerSettings) -> Unit,
    onUpdate: ((TriggerSettings) -> TriggerSettings) -> Unit,
    onAddDevice: () -> Unit,
    onCar: (String) -> Unit,
    onSetupCheck: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onBack: () -> Unit,
) {
    WheelPage(
        header = { BackHeader("Automatic recording", onBack) },
        second = {
            SectionTitle("Stop", Modifier.padding(top = 20.dp, bottom = if (ClusterStyle.isModern) 6.dp else 10.dp))
            val w206 = ClusterStyle.isW206
            val timings = @Composable { wheel: Modifier ->
                TimingChoice(
                    "After disconnect",
                    disconnectChoices,
                    triggers.autoStopDelaySeconds,
                    wheel,
                    read = { it.autoStopDelaySeconds },
                    write = { settings, seconds -> settings.copy(autoStopDelaySeconds = seconds ?: 0) },
                    onUpdate = onUpdate,
                )
                TimingChoice(
                    "When stationary",
                    stationaryChoices,
                    triggers.stationaryStopSeconds,
                    wheel,
                    read = { it.stationaryStopSeconds },
                    write = { settings, seconds -> settings.copy(stationaryStopSeconds = seconds) },
                    onUpdate = onUpdate,
                )
                TimingChoice(
                    "Discard window",
                    discardChoices,
                    triggers.discardWindowSeconds,
                    wheel,
                    read = { it.discardWindowSeconds },
                    write = { settings, seconds -> settings.copy(discardWindowSeconds = seconds ?: 0) },
                    onUpdate = onUpdate,
                    divider = false,
                )
            }
            if (ClusterStyle.isModern) {
                Group { timings(Modifier) }
            } else {
                val shared = w206 || ClusterStyle.isW220
                CompositionLocalProvider(LocalSharedWheelPanel provides shared) {
                    Row(
                        Modifier.fillMaxWidth().then(if (shared) Modifier.sharedPanel(3) else Modifier),
                        horizontalArrangement = Arrangement.spacedBy(if (w206) 0.dp else if (shared) 4.dp else 12.dp),
                    ) { timings(Modifier.weight(1f)) }
                }
            }

            SectionTitle("Routines and automation", Modifier.padding(top = 20.dp))
            Caption(
                "In Samsung Routines, tap the Wheel widget, tile or shortcut. Other apps can open these links:",
                Modifier.padding(top = 4.dp),
            )
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("wheel://record/start", "wheel://record/stop").forEach { link ->
                    val shape = RoundedCornerShape(if (w206 || ClusterStyle.isModern) 12.dp else 8.dp)
                    Text(
                        link,
                        fontFamily = if (ClusterStyle.isW204 || ClusterStyle.isW220) DisplayFont else FontFamily.Monospace,
                        fontSize = if (ClusterStyle.isW204 || ClusterStyle.isW220) 16.sp else 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (ClusterStyle.isModern) ModernColors.Tonal else WheelColors.Well, shape)
                            .then(if (ClusterStyle.isModern) Modifier else Modifier.border(1.dp, WheelColors.Divider, shape))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            }
            Caption(
                "If recording stops in the background, allow autostart in app info.",
                Modifier.padding(top = 14.dp, bottom = 10.dp),
            )
            KeyTray(Modifier.edgeToEdge().fillMaxWidth()) {
                LabelKey("Open app info", onOpenAppInfo, Modifier.weight(1f), height = 50.dp)
            }
        },
    ) {
        Section("Start", Modifier.padding(top = 18.dp)) {
            LinkRow("Setup check", setupSummary, onSetupCheck, icon = WheelIcons.Check)
            TriggerSwitches(triggers, onTriggers, lastDivider = !ClusterStyle.isModern)
        }
        KeyTray(Modifier.edgeToEdge().fillMaxWidth().padding(top = 12.dp)) {
            LabelKey("Add car Bluetooth device", onAddDevice, Modifier.weight(1f), WheelIcons.Plus, height = 50.dp)
        }
        if (triggers.carBluetoothDeviceIds.isNotEmpty()) {
            Group(Modifier.padding(top = 10.dp)) {
                triggers.carBluetoothDeviceIds.forEachIndexed { index, address ->
                    val car = triggers.car(address)
                    val vehicle = vehicles.firstOrNull { it.id == car.vehicleId }?.let(::formatVehicleName) ?: "Default vehicle"
                    LinkRow(car.name ?: address, vehicle, { onCar(address) }, divider = index < triggers.carBluetoothDeviceIds.lastIndex, icon = WheelIcons.Bluetooth)
                }
            }
        }
        message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.Ink) }
    }
}

/** A wheel, or a row with a menu in the modern designs. */
@Composable
private fun TimingChoice(
    label: String,
    choices: List<Int?>,
    seconds: Int?,
    modifier: Modifier,
    read: (TriggerSettings) -> Int?,
    write: (TriggerSettings, Int?) -> TriggerSettings,
    onUpdate: ((TriggerSettings) -> TriggerSettings) -> Unit,
    divider: Boolean = true,
) {
    // Older versions accepted any number, so the current value joins the list. "Off" (null) stays first.
    fun options(value: Int?) = (choices + value).distinct().sortedBy { it ?: -1 }
    fun text(value: Int?) = if (value == null) "Off" else formatSeconds(value)
    val options = remember(seconds) { options(seconds) }
    if (ClusterStyle.isModern) {
        MenuRow(label, options, seconds, ::text, divider) { chosen -> onUpdate { write(it, chosen) } }
        return
    }
    val index = options.indexOf(seconds)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Thumbwheel(
            description = label,
            previous = options.getOrNull(index - 1).let { if (index > 0) text(it) else null },
            current = text(seconds),
            next = if (index < options.lastIndex) text(options[index + 1]) else null,
            onStep = { direction ->
                onUpdate { settings ->
                    val value = read(settings)
                    val latest = options(value)
                    val target = latest.indexOf(value) + direction
                    if (target in latest.indices) write(settings, latest[target]) else settings
                }
            },
            modifier = Modifier.fillMaxWidth(),
            width = 108.dp,
            textSize = 20f,
            position = index.toFloat() / options.lastIndex.coerceAtLeast(1),
            knobSize = 102.dp,
            knobSteps = options.lastIndex,
        )
        Caption(label, Modifier.padding(top = if (ClusterStyle.isW220) 14.dp else 6.dp))
    }
}
