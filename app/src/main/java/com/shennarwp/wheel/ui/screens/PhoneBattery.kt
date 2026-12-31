package com.shennarwp.wheel.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

private const val LOW_BATTERY_PERCENT = 15

/** How full the battery of the phone is, or null while that is not known. */
internal data class PhoneBattery(val percent: Int?, private val isPlugged: Boolean) {
    /** Whether the phone could run out of power during the trip. */
    val isLow: Boolean get() = percent != null && !isPlugged && percent <= LOW_BATTERY_PERCENT
}

@Composable
internal fun rememberPhoneBattery(): PhoneBattery {
    val context = LocalContext.current
    var battery by remember { mutableStateOf(PhoneBattery(null, isPlugged = false)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val isPlugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                battery = PhoneBattery((level * 100 / scale).takeIf { level >= 0 }, isPlugged)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return battery
}
