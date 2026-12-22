package com.shennarwp.wheel.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.triggers.AndroidAutoMonitor
import com.shennarwp.wheel.triggers.BluetoothCarAssociation
import com.shennarwp.wheel.triggers.RecordingAutomation

@Composable
fun TriggersSection(
    triggers: TriggerSettings,
    onUpdate: (TriggerSettings) -> Unit,
) {
    val context = LocalContext.current
    var refreshKey by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var showBondedDialog by remember { mutableStateOf(false) }
    var showTimingDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val associatedIds = remember(refreshKey) { BluetoothCarAssociation.associatedIds(context) }
    val linkedIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        associatedIds
    } else {
        triggers.carBluetoothDeviceIds
    }
    val bondedDevices = remember(showBondedDialog, refreshKey) {
        if (showBondedDialog) BluetoothCarAssociation.pairedDevices(context) else emptyList()
    }

    fun startAssociation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            BluetoothCarAssociation.associate(context) { result ->
                result.onSuccess {
                    message = "Car Bluetooth device associated"
                }.onFailure { error ->
                    message = "Association failed: ${error.message}"
                }
                refreshKey++
            }
        } else {
            showBondedDialog = true
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        refreshKey++
        if (WheelPermissions.hasBluetoothPermissions(context)) {
            startAssociation()
        } else {
            message = "Bluetooth permission denied"
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Triggers", style = MaterialTheme.typography.titleSmall)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Car Bluetooth", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Auto-start when the linked car device connects",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = triggers.carBluetoothEnabled,
                    onCheckedChange = { checked ->
                        onUpdate(triggers.copy(carBluetoothEnabled = checked))
                        if (!checked) {
                            RecordingAutomation.onSourceDisabled(context, TriggerSource.CAR_BLUETOOTH)
                        }
                    },
                )
            }
            OutlinedButton(
                onClick = {
                    if (!WheelPermissions.hasBluetoothPermissions(context)) {
                        val missing = WheelPermissions.missingBluetoothPermissions(context)
                        bluetoothPermissionLauncher.launch(missing.toTypedArray())
                    } else {
                        startAssociation()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        "Add car Bluetooth device"
                    } else {
                        "Select paired car Bluetooth device"
                    },
                )
            }
            if (linkedIds.isNotEmpty()) {
                Text(
                    "Linked: ${linkedIds.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            BluetoothCarAssociation.forgetAll(context)
                            message = "Car devices forgotten"
                        } else {
                            onUpdate(triggers.copy(carBluetoothDeviceIds = emptyList()))
                            message = "Car device cleared"
                        }
                        refreshKey++
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Forget linked car devices")
                }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Android Auto", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Auto-start when Android Auto connects",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = triggers.androidAutoEnabled,
                    onCheckedChange = { checked ->
                        onUpdate(triggers.copy(androidAutoEnabled = checked))
                        if (checked) {
                            AndroidAutoMonitor.refresh()
                        } else {
                            RecordingAutomation.onSourceDisabled(context, TriggerSource.ANDROID_AUTO)
                        }
                    },
                )
            }

            HorizontalDivider()
            Text(
                "Auto-stop delay: ${triggers.autoStopDelaySeconds} s · " +
                    "Stationary stop: ${triggers.stationaryStopSeconds?.let { "$it s" } ?: "off"} · " +
                    "Discard window: ${triggers.discardWindowSeconds} s",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { showTimingDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Edit auto-stop timings")
            }
            Text(
                "Samsung Routines: use a Routines+ Touch macro to tap the Wheel widget or Quick Settings tile, " +
                    "or the Start/Stop app shortcut. Automation apps can broadcast " +
                    "com.shennarwp.wheel.action.START / STOP or open wheel://record/start and wheel://record/stop.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showBondedDialog) {
        AlertDialog(
            onDismissRequest = { showBondedDialog = false },
            title = { Text("Select car Bluetooth device") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (bondedDevices.isEmpty()) {
                        Text(
                            "No paired Bluetooth devices found. Pair your car in system Bluetooth settings first.",
                        )
                    } else {
                        bondedDevices.forEach { device ->
                            val label = "${device.name ?: "Unnamed device"} (${device.address})"
                            TextButton(
                                onClick = {
                                    onUpdate(triggers.copy(carBluetoothDeviceIds = listOf(device.address)))
                                    showBondedDialog = false
                                    message = "Car Bluetooth device selected: ${device.name ?: device.address}"
                                },
                            ) {
                                Text(label)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBondedDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showTimingDialog) {
        TriggerTimingDialog(
            triggers = triggers,
            onDismiss = { showTimingDialog = false },
            onSave = { updated ->
                onUpdate(updated)
                showTimingDialog = false
            },
        )
    }
}

@Composable
private fun TriggerTimingDialog(
    triggers: TriggerSettings,
    onDismiss: () -> Unit,
    onSave: (TriggerSettings) -> Unit,
) {
    var autoStopText by remember(triggers) { mutableStateOf(triggers.autoStopDelaySeconds.toString()) }
    var stationaryText by remember(triggers) {
        mutableStateOf(triggers.stationaryStopSeconds?.toString().orEmpty())
    }
    var discardText by remember(triggers) { mutableStateOf(triggers.discardWindowSeconds.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auto-stop timings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = autoStopText,
                    onValueChange = { autoStopText = it.filter(Char::isDigit) },
                    label = { Text("Auto-stop delay (s)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = stationaryText,
                    onValueChange = { stationaryText = it.filter(Char::isDigit) },
                    label = { Text("Stationary stop (s, blank = off)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = discardText,
                    onValueChange = { discardText = it.filter(Char::isDigit) },
                    label = { Text("Discard window (s)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val autoStop = autoStopText.toIntOrNull()
                    val stationary = if (stationaryText.isBlank()) null else stationaryText.toIntOrNull()
                    val discard = discardText.toIntOrNull()
                    if (autoStop == null || autoStop < 0 || discard == null || discard < 0 ||
                        (stationaryText.isNotBlank() && (stationary == null || stationary <= 0))
                    ) {
                        error = "Enter valid non-negative timings"
                        return@TextButton
                    }
                    onSave(
                        triggers.copy(
                            autoStopDelaySeconds = autoStop,
                            stationaryStopSeconds = stationary,
                            discardWindowSeconds = discard,
                        ),
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
