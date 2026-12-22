package com.shennarwp.wheel.triggers

import android.companion.CompanionDeviceService
import android.os.Build
import androidx.annotation.RequiresApi
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.recording.RecordingController

@RequiresApi(Build.VERSION_CODES.S)
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class BluetoothCarTriggerService : CompanionDeviceService() {
    override fun onDeviceAppeared(associationId: String) {
        super.onDeviceAppeared(associationId)
        RecordingController.start(this, TriggerSource.CAR_BLUETOOTH)
    }

    override fun onDeviceDisappeared(associationId: String) {
        super.onDeviceDisappeared(associationId)
        RecordingController.stop(this)
    }
}
