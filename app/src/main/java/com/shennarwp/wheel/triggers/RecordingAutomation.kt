package com.shennarwp.wheel.triggers

import android.content.Context
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object RecordingAutomation {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val connectedSources = mutableSetOf<TriggerSource>()
    private var pendingStopJob: Job? = null

    fun onSourceConnectionChanged(context: Context, source: TriggerSource, connected: Boolean) {
        val appContext = context.applicationContext
        scope.launch {
            if (connected) {
                val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                    ?: return@launch
                if (!isEnabled(settings.triggers, source)) return@launch
                connectedSources.add(source)
                pendingStopJob?.cancel()
                pendingStopJob = null
                if (!RecordingController.status.value.isRecording) {
                    RecordingController.start(appContext, source)
                }
            } else {
                connectedSources.remove(source)
                val status = RecordingController.status.value
                if (!status.isRecording || status.triggerSource != source) return@launch
                if (connectedSources.isNotEmpty()) return@launch
                val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                    ?: return@launch
                if (!isEnabled(settings.triggers, source)) return@launch
                scheduleAutoStop(appContext, source, settings.triggers.autoStopDelaySeconds)
            }
        }
    }

    fun onSourceDisabled(context: Context, source: TriggerSource) {
        connectedSources.remove(source)
    }

    fun onBluetoothAclEvent(context: Context, address: String, connected: Boolean) {
        val appContext = context.applicationContext
        scope.launch {
            val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                ?: return@launch
            val triggers = settings.triggers
            if (!triggers.carBluetoothEnabled) return@launch
            if (triggers.carBluetoothDeviceIds.none { it.equals(address, ignoreCase = true) }) {
                return@launch
            }
            if (connected) {
                connectedSources.add(TriggerSource.CAR_BLUETOOTH)
                pendingStopJob?.cancel()
                pendingStopJob = null
                if (!RecordingController.status.value.isRecording) {
                    RecordingController.start(appContext, TriggerSource.CAR_BLUETOOTH)
                }
            } else {
                connectedSources.remove(TriggerSource.CAR_BLUETOOTH)
                val status = RecordingController.status.value
                if (!status.isRecording || status.triggerSource != TriggerSource.CAR_BLUETOOTH) return@launch
                if (connectedSources.isNotEmpty()) return@launch
                scheduleAutoStop(appContext, TriggerSource.CAR_BLUETOOTH, triggers.autoStopDelaySeconds)
            }
        }
    }

    private fun scheduleAutoStop(context: Context, source: TriggerSource, delaySeconds: Int) {
        pendingStopJob?.cancel()
        val delayMs = delaySeconds.coerceAtLeast(0) * 1_000L
        pendingStopJob = scope.launch {
            if (delayMs > 0) delay(delayMs)
            val latest = RecordingController.status.value
            if (latest.isRecording && latest.triggerSource == source && source !in connectedSources) {
                RecordingController.stop(context)
            }
        }
    }

    private fun repository(context: Context): WheelRepository =
        (context.applicationContext as WheelApplication).repository

    private fun isEnabled(triggers: TriggerSettings, source: TriggerSource): Boolean = when (source) {
        TriggerSource.CAR_BLUETOOTH -> triggers.carBluetoothEnabled
        TriggerSource.ANDROID_AUTO -> triggers.androidAutoEnabled
        else -> false
    }
}
