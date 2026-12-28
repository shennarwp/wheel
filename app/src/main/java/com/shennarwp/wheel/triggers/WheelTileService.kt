package com.shennarwp.wheel.triggers

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

class WheelTileService : TileService() {
    private val scope: CoroutineScope = MainScope()
    private var updates: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        updates?.cancel()
        // A trip starts and ends a moment after the tap, while the tile is still on screen.
        updates = scope.launch {
            RecordingController.status
                .distinctUntilChangedBy { Triple(it.isRecording, it.isFinalizing, it.startedAtUtcMs) }
                .collect(::updateTile)
        }
    }

    override fun onStopListening() {
        updates?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (RecordingController.status.value.isRecording) {
            RecordingController.stop(this)
        } else {
            RecordingController.start(this, TriggerSource.QUICK_SETTINGS_TILE)
        }
    }

    private fun updateTile(status: RecordingStatus) {
        val tile = qsTile ?: return
        tile.state = when {
            status.isRecording -> Tile.STATE_ACTIVE
            DeviceSync.isViewer -> Tile.STATE_UNAVAILABLE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = if (status.isRecording) "Stop Wheel" else "Record Wheel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                status.isFinalizing -> "Saving trip"
                status.isRecording -> status.startedAtUtcMs?.let { "Since ${formatTime(it)}" }
                else -> null
            }
        }
        tile.updateTile()
    }
}
