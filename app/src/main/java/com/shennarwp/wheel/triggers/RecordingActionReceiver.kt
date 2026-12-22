package com.shennarwp.wheel.triggers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.shennarwp.wheel.recording.RecordingController

class RecordingActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            ACTION_START -> RecordingController.start(appContext, AutomationIntentTrigger.source)
            ACTION_STOP -> RecordingController.stop(appContext)
        }
    }

    companion object {
        const val ACTION_START = "com.shennarwp.wheel.action.START"
        const val ACTION_STOP = "com.shennarwp.wheel.action.STOP"
    }
}
