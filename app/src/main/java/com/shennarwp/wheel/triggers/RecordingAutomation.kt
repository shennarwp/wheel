package com.shennarwp.wheel.triggers

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.TriggerSettings
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.recording.CarConnections
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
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
        val isSameBoot = stored.getInt(KEY_BOOT, UNKNOWN_BOOT) == bootCount(context)
        fun names(key: String) = if (isSameBoot) stored.getStringSet(key, null).orEmpty() else emptySet()
        val sources = names(KEY_SOURCES)
        fun time(key: String) = stored.getLong(key, 0L).takeIf { isSameBoot && it > 0L }
        CarConnections(
            restored = TriggerSource.entries.filter { it.name in sources }.toSet(),
            restoredDevices = names(KEY_DEVICES),
            // Android Auto can disconnect while the app is closed. So a stop by hand does not count forever.
            stoppedByHandAt = time(KEY_STOPPED_BY_HAND)?.takeIf { SystemClock.elapsedRealtime() - it < STOPPED_BY_HAND_LIMIT_MS },
            disconnectedAt = time(KEY_DISCONNECTED),
            clock = SystemClock::elapsedRealtime,
        ).also { loadedConnections = it }
    }

    private fun saveConnections(context: Context) {
        val connections = connections(context)
        preferences(context).edit {
            putStringSet(KEY_SOURCES, connections.sources.map { it.name }.toSet())
            putStringSet(KEY_DEVICES, connections.devices)
            putLong(KEY_STOPPED_BY_HAND, connections.stoppedByHandAt ?: 0L)
            putLong(KEY_DISCONNECTED, connections.disconnectedAt ?: 0L)
            putInt(KEY_BOOT, bootCount(context))
        }
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences("car_connections", Context.MODE_PRIVATE)

    private fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, UNKNOWN_BOOT - 1)

    /** The vehicle for a trip that starts now: the one of the connected car, or else the default. */
    fun vehicleForNewTrip(context: Context, settings: AppSettings): String? =
        settings.vehicleFor(if (settings.triggers.carBluetoothEnabled) connections(context).devices else emptySet())

    fun onSourceConnectionChanged(context: Context, source: TriggerSource, connected: Boolean) {
        if (DeviceSync.isViewer) return
        val appContext = context.applicationContext
        scope.launch {
            val name = if (source == TriggerSource.ANDROID_AUTO) "Android Auto" else "Car"
            if (connected) {
                val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                    ?: return@launch
                if (!isEnabled(settings.triggers, source)) return@launch
                // Android Auto reports its state again whenever the app starts.
                val isNew = source !in connections(appContext).sources
                if (isNew) AutomationEvents.add(appContext, "$name connected")
                connections(appContext).connect(source, settings.triggers.autoStopDelaySeconds * 1_000L)
                saveConnections(appContext)
                startTrip(appContext, source, isNew)
            } else {
                if (source in connections(appContext).sources) AutomationEvents.add(appContext, "$name disconnected")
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

    /** Keeps the connections of this drive from starting another trip. */
    fun onStoppedByHand(context: Context) {
        connections(context).onStoppedByHand()
        saveConnections(context)
    }

    fun onDeviceUnlinked(context: Context, address: String) {
        connections(context).forgetDevice(address)
        saveConnections(context)
    }

    fun onBluetoothAclEvent(context: Context, address: String, connected: Boolean, onHandled: () -> Unit = {}) {
        if (DeviceSync.isViewer) {
            onHandled()
            return
        }
        val appContext = context.applicationContext
        val job = scope.launch {
            val settings = runCatching { repository(appContext).loadSettings() }.getOrNull()
                ?: return@launch
            val triggers = settings.triggers
            if (!triggers.isLinked(address)) return@launch
            val name = triggers.car(address).name ?: "Car"
            if (!triggers.carBluetoothEnabled) {
                if (connected) AutomationEvents.add(appContext, "$name connected, but Car Bluetooth is off", isProblem = true)
                return@launch
            }
            if (connected) {
                AutomationEvents.add(appContext, "$name connected")
                connections(appContext).connectDevice(address, triggers.autoStopDelaySeconds * 1_000L)
                saveConnections(appContext)
                val recording = RecordingController.status.value
                val vehicleId = triggers.car(address).vehicleId
                // The trip began before the car was known, for example by Android Auto or by hand.
                if (recording.isRecording && vehicleId != null && recording.vehicleId in listOf(null, settings.defaultVehicleId)) {
                    RecordingController.assignVehicle(appContext, vehicleId)
                }
                startTrip(appContext, TriggerSource.CAR_BLUETOOTH, isNewConnection = true)
            } else {
                AutomationEvents.add(appContext, "$name disconnected")
                val isLast = connections(appContext).disconnectDevice(address, tripSource())
                saveConnections(appContext)
                if (!isLast) return@launch
                scheduleAutoStop(appContext, triggers.autoStopDelaySeconds)
            }
        }
        job.invokeOnCompletion { onHandled() }
    }

    /** Starts a trip unless one is running or was stopped by hand on this drive, and notes down what came of it. */
    private fun startTrip(context: Context, source: TriggerSource, isNewConnection: Boolean) {
        pendingStopJob?.cancel()
        pendingStopJob = null
        val status = RecordingController.status.value
        if (status.isRecording && !status.isFinalizing) return
        if (connections(context).stoppedByHandAt != null) {
            if (isNewConnection) AutomationEvents.add(context, "Trip not started: you stopped the last one by hand")
            return
        }
        val problem = when {
            status.isFinalizing -> "the last one was still being saved"
            !WheelPermissions.hasForegroundLocation(context) -> "location isn’t allowed"
            // Android then gives no location in the background, and newer versions refuse the start.
            !WheelPermissions.hasBackgroundLocation(context) && !(context as WheelApplication).isVisible ->
                "location isn’t set to “Allow all the time”"
            !RecordingController.start(context, source) -> "Android didn’t allow it in the background"
            else -> null
        }
        AutomationEvents.add(context, if (problem == null) "Trip started" else "Trip not started: $problem", problem != null)
    }

    private fun scheduleAutoStop(context: Context, delaySeconds: Int) {
        pendingStopJob?.cancel()
        val delayMs = delaySeconds.coerceAtLeast(0) * 1_000L
        pendingStopJob = scope.launch {
            if (delayMs > 0) delay(delayMs)
            if (connections(context).canStop(tripSource())) {
                AutomationEvents.add(context, "Trip stopped after disconnecting")
                RecordingController.stop(context)
            }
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
    private const val KEY_DEVICES = "devices"
    private const val KEY_STOPPED_BY_HAND = "stopped_by_hand"
    private const val KEY_DISCONNECTED = "disconnected"
    private const val KEY_BOOT = "boot"
    private const val STOPPED_BY_HAND_LIMIT_MS = 4 * 60 * 60 * 1_000L
    private const val UNKNOWN_BOOT = -1
}
