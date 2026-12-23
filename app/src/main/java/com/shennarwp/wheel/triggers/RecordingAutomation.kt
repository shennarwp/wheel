package com.shennarwp.wheel.triggers

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.recording.CarConnections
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
    private var loadedConnections: CarConnections? = null
    private var pendingStopJob: Job? = null

    /**
     * The car connections, including those from before Android restarted the app. A reboot ends them all, and
     * disconnecting always wakes the app, so what was stored since then still holds.
     */
    private fun connections(context: Context): CarConnections = loadedConnections ?: run {
        val stored = preferences(context)
        val names = stored.getStringSet(KEY_SOURCES, null).orEmpty()
            .takeIf { stored.getInt(KEY_BOOT, UNKNOWN_BOOT) == bootCount(context) }
            .orEmpty()
        CarConnections(TriggerSource.entries.filter { it.name in names }.toSet()).also { loadedConnections = it }
    }

    private fun saveConnections(context: Context) {
        preferences(context).edit {
            putStringSet(KEY_SOURCES, connections(context).sources.map { it.name }.toSet())
            putInt(KEY_BOOT, bootCount(context))
        }
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences("car_connections", Context.MODE_PRIVATE)

    private fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, UNKNOWN_BOOT - 1)

    fun onSourceConnectionChanged(context: Context, source: TriggerSource, connected: Boolean) {
        val appContext = context.applicationContext
        scope.launch {
            if (connected) {
                val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                    ?: return@launch
                if (!isEnabled(settings.triggers, source)) return@launch
                connections(appContext).connect(source)
                saveConnections(appContext)
                pendingStopJob?.cancel()
                pendingStopJob = null
                if (!RecordingController.status.value.isRecording) {
                    RecordingController.start(appContext, source)
                }
            } else {
                val isLast = connections(appContext).disconnect(source, tripSource())
                saveConnections(appContext)
                if (!isLast) return@launch
                val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                    ?: return@launch
                if (!isEnabled(settings.triggers, source)) return@launch
                scheduleAutoStop(appContext, settings.triggers.autoStopDelaySeconds)
            }
        }
    }

    fun onSourceDisabled(context: Context, source: TriggerSource) {
        connections(context).forget(source)
        saveConnections(context)
    }

    fun onBluetoothAclEvent(context: Context, address: String, connected: Boolean, onHandled: () -> Unit = {}) {
        val appContext = context.applicationContext
        val job = scope.launch {
            val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                ?: return@launch
            val triggers = settings.triggers
            if (!triggers.carBluetoothEnabled) return@launch
            if (triggers.carBluetoothDeviceIds.none { it.equals(address, ignoreCase = true) }) {
                return@launch
            }
            if (connected) {
                connections(appContext).connect(TriggerSource.CAR_BLUETOOTH)
                saveConnections(appContext)
                pendingStopJob?.cancel()
                pendingStopJob = null
                if (!RecordingController.status.value.isRecording) {
                    RecordingController.start(appContext, TriggerSource.CAR_BLUETOOTH)
                }
            } else {
                val isLast = connections(appContext).disconnect(TriggerSource.CAR_BLUETOOTH, tripSource())
                saveConnections(appContext)
                if (!isLast) return@launch
                scheduleAutoStop(appContext, triggers.autoStopDelaySeconds)
            }
        }
        job.invokeOnCompletion { onHandled() }
    }

    private fun scheduleAutoStop(context: Context, delaySeconds: Int) {
        pendingStopJob?.cancel()
        val delayMs = delaySeconds.coerceAtLeast(0) * 1_000L
        pendingStopJob = scope.launch {
            if (delayMs > 0) delay(delayMs)
            if (connections(context).canStop(tripSource())) RecordingController.stop(context)
        }
    }

    private fun tripSource(): TriggerSource? =
        RecordingController.status.value.takeIf { it.isRecording }?.triggerSource

    private fun repository(context: Context): WheelRepository =
        (context.applicationContext as WheelApplication).repository

    private fun isEnabled(triggers: TriggerSettings, source: TriggerSource): Boolean = when (source) {
        TriggerSource.CAR_BLUETOOTH -> triggers.carBluetoothEnabled
        TriggerSource.ANDROID_AUTO -> triggers.androidAutoEnabled
        else -> false
    }

    private const val KEY_SOURCES = "sources"
    private const val KEY_BOOT = "boot"
    private const val UNKNOWN_BOOT = -1
}
