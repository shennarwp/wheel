package com.shennarwp.wheel.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.recording.RecordingController

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val appContext = context.applicationContext
        val store = (appContext as WheelApplication).repository.recordingCheckpointStore()
        val checkpoint = try {
            store.load()
        } catch (error: Exception) {
            Log.w(TAG, "Ignoring invalid recording checkpoint", error)
            null
        } ?: return
        if (!WheelPermissions.hasForegroundLocation(appContext)) return
        try {
            RecordingController.start(appContext, checkpoint.triggerSource)
        } catch (error: Exception) {
            Log.w(TAG, "Could not resume recording after boot", error)
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
