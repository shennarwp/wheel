package com.shennarwp.wheel.ui.screens

import android.os.Build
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.triggers.BluetoothCarAssociation
import com.shennarwp.wheel.triggers.PairedBluetoothDevice
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.formatSeconds
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.DisplayFont
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons

private val systemManagesDevices = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

private val disconnectChoices = listOf(0, 10, 20, 30, 45, 60, 120, 180, 300, 600)
private val stationaryChoices = listOf(null, 60, 120, 180, 300, 600, 900, 1_800)
private val discardChoices = listOf(0, 10, 20, 30, 45, 60, 120, 180, 300)

@Composable
fun AutomaticRecordingScreen(repository: WheelRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var pairedDevices by remember { mutableStateOf<List<PairedBluetoothDevice>?>(null) }
    var associatedIds by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(repository) { settings = repository.loadSettings() }

    fun refreshDevices() {
        associatedIds = BluetoothCarAssociation.associatedIds(context)
    }
    LifecycleResumeEffect(Unit) {
        refreshDevices()
        onPauseOrDispose { }
    }

    fun update(change: (TriggerSettings) -> TriggerSettings) {
        val current = settings ?: return
        val updated = current.copy(triggers = change(current.triggers))
        settings = updated
        repository.saveSettings(updated)
    }

    fun addDevice() {
        if (systemManagesDevices) {
            BluetoothCarAssociation.associate(context) { result ->
                message = result.fold({ "Car linked" }, { "Could not link the car: ${it.message}" })
                refreshDevices()
            }
        } else {
            pairedDevices = BluetoothCarAssociation.pairedDevices(context)
        }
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
        linkedCount = if (systemManagesDevices) associatedIds.size else triggers.carBluetoothDeviceIds.size,
        message = message,
        onTriggers = { changed -> update { changed } },
        onUpdate = ::update,
        onAddDevice = {
            val missing = WheelPermissions.missingBluetoothPermissions(context)
            if (missing.isEmpty()) addDevice() else permissionLauncher.launch(missing.toTypedArray())
        },
        onForgetDevices = {
            if (systemManagesDevices) {
                BluetoothCarAssociation.forgetAll(context)
            } else {
                update { it.copy(carBluetoothDeviceIds = emptyList()) }
            }
            refreshDevices()
            message = "Linked devices removed"
        },
        onOpenAppInfo = { WheelPermissions.openAppSettings(context) },
        onBack = onBack,
    )

    pairedDevices?.let { devices ->
        WheelSheet("Choose your car", onDismiss = { pairedDevices = null }) {
            if (devices.isEmpty()) {
                Caption("No paired devices. Pair your car in the system Bluetooth settings first.")
            }
            devices.forEachIndexed { index, device ->
                LinkRow(
                    title = device.name ?: "Unnamed device",
                    subtitle = device.address,
                    onClick = {
                        update { it.copy(carBluetoothDeviceIds = listOf(device.address)) }
                        message = "${device.name ?: device.address} linked"
                        pairedDevices = null
                    },
                    divider = index < devices.lastIndex,
                )
            }
        }
    }
}

@Composable
internal fun AutomaticRecordingContent(
    triggers: TriggerSettings,
    linkedCount: Int,
    message: String?,
    onTriggers: (TriggerSettings) -> Unit,
    onUpdate: ((TriggerSettings) -> TriggerSettings) -> Unit,
    onAddDevice: () -> Unit,
    onForgetDevices: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onBack: () -> Unit,
) {
    WheelPage(
        header = { BackHeader("Automatic recording", onBack) },
        second = {
            SectionTitle("Stop", Modifier.padding(top = 20.dp, bottom = 10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimingWheel(
                    "After disconnect",
                    disconnectChoices,
                    triggers.autoStopDelaySeconds,
                    Modifier.weight(1f),
                    read = { it.autoStopDelaySeconds },
                    write = { settings, seconds -> settings.copy(autoStopDelaySeconds = seconds ?: 0) },
                    onUpdate = onUpdate,
                )
                TimingWheel(
                    "When stationary",
                    stationaryChoices,
                    triggers.stationaryStopSeconds,
                    Modifier.weight(1f),
                    read = { it.stationaryStopSeconds },
                    write = { settings, seconds -> settings.copy(stationaryStopSeconds = seconds) },
                    onUpdate = onUpdate,
                )
                TimingWheel(
                    "Discard window",
                    discardChoices,
                    triggers.discardWindowSeconds,
                    Modifier.weight(1f),
                    read = { it.discardWindowSeconds },
                    write = { settings, seconds -> settings.copy(discardWindowSeconds = seconds ?: 0) },
                    onUpdate = onUpdate,
                )
            }

            SectionTitle("Routines and automation", Modifier.padding(top = 20.dp))
            Caption(
                "In Samsung Routines, tap the Wheel widget, tile or shortcut. Other apps can open these links:",
                Modifier.padding(top = 4.dp),
            )
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("wheel://record/start", "wheel://record/stop").forEach { link ->
                    val shape = RoundedCornerShape(8.dp)
                    Text(
                        link,
                        fontFamily = if (ClusterStyle.isW204) DisplayFont else FontFamily.Monospace,
                        fontSize = if (ClusterStyle.isW204) 16.sp else 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(WheelColors.Well, shape)
                            .border(1.dp, WheelColors.Divider, shape)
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
        SectionTitle("Start", Modifier.padding(top = 18.dp))
        TriggerSwitches(triggers, onTriggers)
        KeyTray(Modifier.edgeToEdge().fillMaxWidth().padding(top = 12.dp)) {
            LabelKey("Add car Bluetooth device", onAddDevice, Modifier.weight(1f), WheelIcons.Plus, height = 50.dp)
        }
        if (linkedCount > 0) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Caption(if (linkedCount == 1) "1 car linked" else "$linkedCount cars linked")
                KeyTray {
                    LabelKey(
                        "Forget",
                        onForgetDevices,
                        icon = WheelIcons.Trash,
                        contentColor = WheelColors.RedInk,
                        height = 38.dp,
                    )
                }
            }
        }
        message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.Ink) }
    }
}

@Composable
private fun TimingWheel(
    label: String,
    choices: List<Int?>,
    seconds: Int?,
    modifier: Modifier,
    read: (TriggerSettings) -> Int?,
    write: (TriggerSettings, Int?) -> TriggerSettings,
    onUpdate: ((TriggerSettings) -> TriggerSettings) -> Unit,
) {
    // Older versions accepted any number, so the current value joins the list. "Off" (null) stays first.
    fun options(value: Int?) = (choices + value).distinct().sortedBy { it ?: -1 }
    fun text(value: Int?) = if (value == null) "Off" else formatSeconds(value)
    val options = remember(seconds) { options(seconds) }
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
        )
        Caption(label, Modifier.padding(top = 6.dp))
    }
}
