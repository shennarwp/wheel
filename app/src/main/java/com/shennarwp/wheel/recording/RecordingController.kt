package com.shennarwp.wheel.recording

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TriggerSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RecordingStatus(
    val isRecording: Boolean = false,
    val isFinalizing: Boolean = false,
    val startedAtUtcMs: Long? = null,
    val triggerSource: TriggerSource? = null,
    val liveSpeedKmh: Double = 0.0,
    val liveSegments: List<TrackSegment> = emptyList(),
    val lastSavedTripId: String? = null,
    val lastError: String? = null,
)

object RecordingController {
    private val _status = MutableStateFlow(RecordingStatus())
    val status: StateFlow<RecordingStatus> = _status.asStateFlow()

    fun canStart(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    fun start(context: Context, source: TriggerSource): Boolean {
        val current = _status.value
        if (current.isRecording || current.isFinalizing) return true
        if (!canStart(context)) return false
        val appContext = context.applicationContext
        val intent = Intent(appContext, RecordingService::class.java)
            .setAction(RecordingService.ACTION_START)
            .putExtra(RecordingService.EXTRA_SOURCE, source.name)
        ContextCompat.startForegroundService(appContext, intent)
        return true
    }

    fun stop(context: Context) {
        val current = _status.value
        if (!current.isRecording || current.isFinalizing) return
        val appContext = context.applicationContext
        try {
            appContext.startService(
                Intent(appContext, RecordingService::class.java).setAction(RecordingService.ACTION_STOP),
            )
        } catch (_: IllegalStateException) {
        }
    }

    internal fun onStarted(source: TriggerSource, startUtcMs: Long) {
        _status.update { current ->
            if (current.isRecording && !current.isFinalizing) {
                current
            } else {
                RecordingStatus(
                    isRecording = true,
                    startedAtUtcMs = startUtcMs,
                    triggerSource = source,
                )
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

    internal fun onLiveTrack(segments: List<TrackSegment>) {
        _status.update { current ->
            if (current.isRecording && !current.isFinalizing) {
                current.copy(liveSegments = segments)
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
}
