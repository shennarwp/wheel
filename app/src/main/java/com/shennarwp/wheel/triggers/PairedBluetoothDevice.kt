package com.shennarwp.wheel.triggers

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import com.shennarwp.wheel.permissions.WheelPermissions

data class PairedBluetoothDevice(
    val name: String?,
    val address: String,
)

/** The devices paired in the system settings, or null while Bluetooth is off, when Android doesn't list them. */
@SuppressLint("MissingPermission")
fun pairedBluetoothDevices(context: Context): List<PairedBluetoothDevice>? {
    if (!WheelPermissions.hasBluetoothPermissions(context)) return null
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
    if (!adapter.isEnabled) return null
    return adapter.bondedDevices.orEmpty()
        .map { PairedBluetoothDevice(it.name, it.address) }
        .sortedBy { it.name?.lowercase() ?: "\uffff" }
}
