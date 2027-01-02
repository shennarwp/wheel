package com.shennarwp.wheel.recording

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.shennarwp.wheel.core.recording.LiveTrack
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.permissions.WheelPermissions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RecordingStatus(
    val isRecording: Boolean = false,
    val isFinalizing: Boolean = false,
    val startedAtUtcMs: Long? = null,
    val discardUntilUtcMs: Long? = null,
    val triggerSource: TriggerSource? = null,
    val vehicleId: String? = null,
    val lastFixAtUtcMs: Long? = null,
    val accuracyMeters: Double? = null,
    val elevationMeters: Double? = null,
    val liveSpeedKmh: Double = 0.0,
    val liveTrack: LiveTrack = LiveTrack.EMPTY,
    val lastSavedTripId: String? = null,
    val lastError: String? = null,
)

object RecordingController {
    private val _status = MutableStateFlow(RecordingStatus())
    val status: StateFlow<RecordingStatus> = _status.asStateFlow()

    fun canStart(context: Context): Boolean = WheelPermissions.hasForegroundLocation(context)

    fun start(context: Context, source: TriggerSource): Boolean {
        val current = _status.value
        if (current.isFinalizing) {
            // The last trip is still being saved. Say so, instead of pretending that a new one started.
            _status.update { it.copy(lastError = "The last trip is still being saved. Try again in a moment.") }
            return false
        }
        if (current.isRecording) return true
        if (DeviceSync.isViewer || !canStart(context)) return false
        val appContext = context.applicationContext
        val intent = Intent(appContext, RecordingService::class.java)
            .setAction(RecordingService.ACTION_START)
            .putExtra(RecordingService.EXTRA_SOURCE, source.name)
        return try {
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not start recording service", error)
            false
        }
    }

    fun stop(context: Context) {
        val current = _status.value
        if (!current.isRecording || current.isFinalizing) return
        val appContext = context.applicationContext
        try {
            appContext.startService(
                Intent(appContext, RecordingService::class.java).setAction(RecordingService.ACTION_STOP),
            )
        } catch (error: IllegalStateException) {
            // Android refuses a background stop; the trip keeps recording, so say so in the log.
            Log.w(TAG, "Could not stop the recording service", error)
        }
    }

    /** Throws away an auto-started trip while its discard window is still open. */
    fun discard(context: Context) {
        val current = _status.value
        if (!current.isRecording || current.isFinalizing) return
        val appContext = context.applicationContext
        try {
            appContext.startService(
                Intent(appContext, RecordingService::class.java).setAction(RecordingService.ACTION_DISCARD),
            )
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Could not discard the recording", error)
        }
    }

    /** Gives the running trip to another vehicle. */
    fun assignVehicle(context: Context, vehicleId: String) {
        val current = _status.value
        if (!current.isRecording || current.isFinalizing) return
        val appContext = context.applicationContext
        try {
            appContext.startService(
                Intent(appContext, RecordingService::class.java)
                    .setAction(RecordingService.ACTION_ASSIGN_VEHICLE)
                    .putExtra(RecordingService.EXTRA_VEHICLE, vehicleId),
            )
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Could not change the vehicle of the trip", error)
        }
    }

    internal fun onVehicleAssigned(vehicleId: String) {
        _status.update { if (it.isRecording) it.copy(vehicleId = vehicleId) else it }
    }

    internal fun onStarted(source: TriggerSource, startUtcMs: Long, vehicleId: String?, discardUntilUtcMs: Long? = null) {
        _status.update { current ->
            if (current.isRecording && !current.isFinalizing) {
                current
            } else {
                RecordingStatus(
                    isRecording = true,
                    startedAtUtcMs = startUtcMs,
                    discardUntilUtcMs = discardUntilUtcMs,
                    triggerSource = source,
                    vehicleId = vehicleId,
                )
            }
        }
    }

    internal fun onFix(accuracyMeters: Double?, elevationMeters: Double?) {
        _status.update { current ->
            if (current.isRecording && !current.isFinalizing) {
                current.copy(
                    lastFixAtUtcMs = System.currentTimeMillis(),
                    accuracyMeters = accuracyMeters,
                    elevationMeters = elevationMeters,
                )
            } else {
                current
            }
        }
    }

    internal fun onLiveSpeed(speedKmh: Double) {
        _status.update { current ->
            if (current.isRecording && !current.isFinalizing) {
                current.copy(liveSpeedKmh = speedKmh)
            } else {
                current
            }
        }
    }

    internal fun onLiveTrack(track: LiveTrack) {
        _status.update { current ->
            if (current.isRecording && !current.isFinalizing) {
                current.copy(liveTrack = track)
            } else {
                current
            }
        }
    }

    internal fun onFinalizing() {
        _status.update { current ->
            if (current.isRecording) current.copy(isFinalizing = true) else current
        }
    }

    internal fun onSaved(tripId: String) {
        _status.value = RecordingStatus(lastSavedTripId = tripId)
    }

    internal fun onError(message: String) {
        _status.value = RecordingStatus(lastError = message)
    }

    internal fun onStopped() {
        _status.value = RecordingStatus()
    }

    private const val TAG = "RecordingController"
}
