package com.shennarwp.wheel.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shennarwp.wheel.permissions.WheelPermissions

@Composable
fun PermissionsSection() {
    val context = LocalContext.current
    var refreshKey by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val foregroundGranted = remember(refreshKey) { WheelPermissions.hasForegroundLocation(context) }
    val backgroundGranted = remember(refreshKey) { WheelPermissions.hasBackgroundLocation(context) }
    val notificationGranted = remember(refreshKey) { WheelPermissions.hasNotificationPermission(context) }
    val bluetoothGranted = remember(refreshKey) { WheelPermissions.hasBluetoothPermissions(context) }
    val batteryExempt = remember(refreshKey) { WheelPermissions.isIgnoringBatteryOptimizations(context) }
    val missingPermissions = remember(refreshKey) {
        WheelPermissions.missingForegroundPermissions(context) +
            WheelPermissions.missingBluetoothPermissions(context)
    }

    val multipleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshKey++ }
    val singleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refreshKey++ }

    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Permissions & battery", style = MaterialTheme.typography.titleSmall)
            PermissionLine("Location", foregroundGranted)
            PermissionLine("Notifications", notificationGranted)
            PermissionLine("Bluetooth (car trigger)", bluetoothGranted)
            if (missingPermissions.isNotEmpty()) {
                OutlinedButton(
                    onClick = { multipleLauncher.launch(missingPermissions.toTypedArray()) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Grant missing permissions")
                }
            }
            PermissionLine("Background location", backgroundGranted)
            if (!backgroundGranted) {
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                            singleLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        } else {
                            WheelPermissions.openAppSettings(context)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                            "Allow background location"
                        } else {
                            "Open app settings for background location"
                        },
                    )
                }
                Text(
                    "On Android 11+, choose Permissions → Location → Allow all the time. " +
                        "Needed for automatic trigger starts while the app is in the background.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Battery optimization", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (batteryExempt) "Unrestricted" else "Optimized",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (batteryExempt) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            if (!batteryExempt) {
                OutlinedButton(
                    onClick = { WheelPermissions.requestIgnoreBatteryOptimizations(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Allow unrestricted battery")
                }
            }
            OutlinedButton(
                onClick = { WheelPermissions.openAppSettings(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open app info (OEM autostart settings)")
            }
            Text(
                "On Samsung, Xiaomi, Huawei, and similar devices, also enable Autostart and allow " +
                    "unrestricted background usage in app info.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionLine(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            if (granted) "Granted" else "Not granted",
            style = MaterialTheme.typography.bodyMedium,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
}
