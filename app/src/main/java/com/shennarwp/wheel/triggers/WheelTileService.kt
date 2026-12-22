package com.shennarwp.wheel.triggers

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.recording.RecordingController

class WheelTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (RecordingController.status.value.isRecording) {
            RecordingController.stop(this)
        } else {
            RecordingController.start(this, TriggerSource.QUICK_SETTINGS_TILE)
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val recording = RecordingController.status.value.isRecording
        tile.state = if (recording) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (recording) "Stop Wheel" else "Record Wheel"
        tile.updateTile()
    }
}
