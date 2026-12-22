package com.shennarwp.wheel.triggers

import android.content.Context
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.recording.RecordingController

interface TripTrigger {
    val source: TriggerSource

    fun start(context: Context): Boolean = RecordingController.start(context, source)

    fun stop(context: Context) {
        RecordingController.stop(context)
    }
}

object ManualTrigger : TripTrigger {
    override val source: TriggerSource = TriggerSource.MANUAL
}

object AutomationIntentTrigger : TripTrigger {
    override val source: TriggerSource = TriggerSource.AUTOMATION_INTENT
}

object AndroidAutoTrigger : TripTrigger {
    override val source: TriggerSource = TriggerSource.ANDROID_AUTO
}
