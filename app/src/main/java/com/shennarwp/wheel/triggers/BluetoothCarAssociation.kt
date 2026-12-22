package com.shennarwp.wheel.triggers

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

data class PairedBluetoothDevice(
    val name: String?,
    val address: String,
)

object BluetoothCarAssociation {
    @Suppress("DEPRECATION")
    fun associatedIds(context: Context): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return emptyList()
        return try {
            val manager = context.getSystemService(CompanionDeviceManager::class.java)
                ?: return emptyList()
            manager.associations
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Suppress("DEPRECATION")
    fun forgetAll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            val manager = context.getSystemService(CompanionDeviceManager::class.java) ?: return
            manager.associations.forEach { manager.disassociate(it) }
        } catch (_: Exception) {
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun associate(context: Context, onResult: (Result<String?>) -> Unit) {
        val manager = context.getSystemService(CompanionDeviceManager::class.java)
        if (manager == null) {
            onResult(Result.failure(IllegalStateException("CompanionDeviceManager unavailable")))
            return
        }
        val request = AssociationRequest.Builder()
            .setSingleDevice(true)
            .setDisplayName("Wheel car")
            .addDeviceFilter(BluetoothDeviceFilter.Builder().build())
            .build()
        try {
            manager.associate(
                request,
                ContextCompat.getMainExecutor(context),
                object : CompanionDeviceManager.Callback() {
                    override fun onAssociationCreated(associationInfo: AssociationInfo) {
                        onResult(Result.success(associationInfo.deviceMacAddress?.toString()))
                    }

                    override fun onFailure(error: CharSequence?) {
                        onResult(
                            Result.failure(
                                IllegalStateException(error?.toString() ?: "Bluetooth association failed"),
                            ),
                        )
                    }
                },
            )
        } catch (error: Exception) {
            onResult(Result.failure(error))
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun pairedDevices(context: Context): List<PairedBluetoothDevice> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return adapter.bondedDevices
            ?.map { device -> PairedBluetoothDevice(device.name, device.address) }
            .orEmpty()
    }
}
