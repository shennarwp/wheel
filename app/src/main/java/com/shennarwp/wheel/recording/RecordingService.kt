package com.shennarwp.wheel.recording

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.filter.GateDecision
import com.shennarwp.wheel.core.model.ActiveRecording
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.recording.RecordingEngine
import com.shennarwp.wheel.core.recording.TripFinalizer
import com.shennarwp.wheel.triggers.AutomationEvents
import com.shennarwp.wheel.triggers.RecordingAutomation
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RecordingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var tickerJob: Job? = null
    private var checkpointJob: Job? = null
    private var engine: RecordingEngine? = null
    private var locationManager: LocationManager? = null
    private var finalizing = false
    private var tickerTicks = 0
    private var fixesSinceCheckpoint = 0
    private var stationaryStopSeconds: Int? = null
    private var discardWindowSeconds = 0
    private var sessionAutoStarted = false
    private var stationaryTicks = 0
    private var isPinned = true

    /** True while the settings and the unfinished trip are read, before the trip starts. */
    private var starting = false
    private var stopRequestedWhileStarting = false

    /** Whether the trip is still being set up in the background. */
    internal val isStarting: Boolean get() = starting

    private val repository by lazy {
        (application as WheelApplication).repository
    }
    private val checkpointStore by lazy {
        repository.recordingCheckpointStore()
    }
    private val tripStore by lazy {
        repository.tripStore()
    }

    /** Keeps the processor running while the screen is off. */
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wheel:save-trip")
            .apply { setReferenceCounted(false) }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocation(location)
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForegroundCompat(buildNotification())
                if (finalizing) return START_STICKY
                if (engine == null) {
                    val source = intent.getStringExtra(EXTRA_SOURCE)
                        ?.let { name -> TriggerSource.entries.firstOrNull { it.name == name } }
                        ?: TriggerSource.MANUAL
                    startInBackground(requestedSource = source, allowCreateNew = true)
                } else {
                    startTicker()
                }
                return START_STICKY
            }

            ACTION_STOP -> {
                if (starting) {
                    stopRequestedWhileStarting = true
                    return START_NOT_STICKY
                }
                if (!finalizing) {
                    // Also comes from the automatic stop, but by then the car has been away long enough.
                    RecordingAutomation.onStoppedByHand(this)
                    stopRecordingAndFinalize()
                }
                return START_NOT_STICKY
            }

            ACTION_ASSIGN_VEHICLE -> {
                // The trip is still being set up: the vehicle is already chosen from the settings then.
                if (starting) return START_STICKY
                val vehicleId = intent.getStringExtra(EXTRA_VEHICLE)
                val current = engine
                if (current == null || finalizing) {
                    if (!finalizing) stopSelf(startId)
                    return START_NOT_STICKY
                }
                if (vehicleId != null) {
                    current.assignVehicle(vehicleId)
                    RecordingController.onVehicleAssigned(vehicleId)
                    saveCheckpointAsync()
                }
                return START_STICKY
            }

            ACTION_DISCARD -> {
                if (starting) {
                    stopRequestedWhileStarting = true
                    return START_NOT_STICKY
                }
                if (!finalizing) {
                    RecordingAutomation.onStoppedByHand(this)
                    discardRecording()
                }
                return START_NOT_STICKY
            }

            ACTION_UNPIN -> {
                if (starting) {
                    isPinned = false
                    return START_STICKY
                }
                if (engine == null && !finalizing) {
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                isPinned = false
                return START_STICKY
            }

            else -> {
                startForegroundCompat(buildNotification())
                if (finalizing) return START_STICKY
                if (engine == null) {
                    startInBackground(requestedSource = TriggerSource.MANUAL, allowCreateNew = false)
                } else {
                    startTicker()
                }
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        tickerJob?.cancel()
        tickerJob = null
        stopLocationUpdates()
        if (RecordingController.status.value.isRecording && !finalizing) {
            RecordingController.onStopped()
        }
        serviceScope.cancel()
        if (!finalizing) {
            ioScope.cancel()
        }
        super.onDestroy()
    }

    /** The settings and the trip to continue or start, read in the background so that the main thread doesn't wait. */
    private class PreparedSession(val active: ActiveRecording, val settings: AppSettings)

    /**
     * Prepares a trip on a background thread, then starts it on the main thread. Without a trip to
     * start, the service stops itself.
     */
    private fun startInBackground(requestedSource: TriggerSource, allowCreateNew: Boolean) {
        if (starting) return
        starting = true
        stopRequestedWhileStarting = false
        ioScope.launch {
            val session = try {
                prepareSession(requestedSource, allowCreateNew)
            } catch (error: Exception) {
                Log.e(TAG, "Could not prepare the trip", error)
                RecordingController.onError("Could not save the unfinished trip: ${error.message ?: "unknown reason"}")
                null
            }
            withContext(Dispatchers.Main.immediate) {
                starting = false
                val started = session != null && !stopRequestedWhileStarting &&
                    beginSession(session.active, session.settings)
                if (!started) {
                    ServiceCompat.stopForeground(this@RecordingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    /** The trip to continue, or a new one if [allowCreateNew]. A trip left open for long is saved as its own trip first. */
    private suspend fun prepareSession(requestedSource: TriggerSource, allowCreateNew: Boolean): PreparedSession? {
        val settings = try {
            tripStore.loadSettings()
        } catch (error: Exception) {
            Log.w(TAG, "Could not load settings; using defaults", error)
            AppSettings()
        }
        val checkpoint = try {
            checkpointStore.load()
        } catch (error: Exception) {
            Log.w(TAG, "Discarding invalid recording checkpoint", error)
            checkpointStore.clear()
            null
        }
        val unfinished = if (checkpoint != null && isStale(checkpoint)) {
            Log.i(TAG, "Saving the trip that was left open long ago")
            saveUnfinished(checkpoint, settings)
            null
        } else {
            checkpoint
        }
        val active = unfinished ?: if (allowCreateNew) newRecording(requestedSource, settings) else return null
        return PreparedSession(active, settings)
    }

    /** A trip with no fix for a long time is not continued: a new drive would be joined to an old one. */
    private fun isStale(recording: ActiveRecording): Boolean {
        val lastMs = recording.rawPoints.maxOfOrNull { it.timestampMs } ?: recording.startUtcMs
        return System.currentTimeMillis() - lastMs > STALE_CHECKPOINT_MS
    }

    /** Saves [recording] as a trip of its own. If that fails, the checkpoint stays, so nothing is lost. */
    private suspend fun saveUnfinished(recording: ActiveRecording, settings: AppSettings) {
        if (recording.rawPoints.isNotEmpty()) {
            val trip = TripFinalizer.finalize(recording, settings.gpsFilter.toConfig(), settings.speedThresholds)
            repository.saveRecordedTrip(trip)
        }
        checkpointStore.clear()
    }

    private fun newRecording(requestedSource: TriggerSource, settings: AppSettings): ActiveRecording {
        val startUtcMs = System.currentTimeMillis()
        return ActiveRecording(
            tripId = UUID.randomUUID().toString(),
            startUtcMs = startUtcMs,
            startUtcOffsetMinutes = TimeZone.getDefault().getOffset(startUtcMs) / 60_000,
            triggerSource = requestedSource,
            vehicleId = RecordingAutomation.vehicleForNewTrip(this, settings),
            rawPoints = emptyList(),
        )
    }

    private fun beginSession(active: ActiveRecording, settings: AppSettings): Boolean {
        if (!RecordingController.canStart(this)) {
            RecordingController.onError("Location permission is required to record")
            return false
        }
        val newEngine = RecordingEngine(active, settings.gpsFilter.toConfig())
        engine = newEngine
        stationaryStopSeconds = settings.triggers.stationaryStopSeconds
        discardWindowSeconds = settings.triggers.discardWindowSeconds
        sessionAutoStarted = active.triggerSource == TriggerSource.CAR_BLUETOOTH ||
            active.triggerSource == TriggerSource.ANDROID_AUTO
        stationaryTicks = 0
        isPinned = true
        val discardUntil = if (sessionAutoStarted && discardWindowSeconds > 0) {
            active.startUtcMs + discardWindowSeconds * 1_000L
        } else {
            null
        }
        RecordingController.onStarted(active.triggerSource, active.startUtcMs, active.vehicleId, discardUntil)
        RecordingController.onLiveSpeed(newEngine.liveSpeedKmh ?: 0.0)
        RecordingController.onLiveTrack(newEngine.liveTrack)
        startTicker()
        if (!startLocationUpdates()) {
            stopRecordingAndFinalize()
            return true
        }
        saveCheckpointAsync()
        updateNotification()
        return true
    }

    private fun startLocationUpdates(): Boolean {
        if (locationManager != null) return true
        val manager = getSystemService(LocationManager::class.java) ?: return false
        return try {
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                LOCATION_INTERVAL_MS,
                0f,
                locationListener,
                Looper.getMainLooper(),
            )
            locationManager = manager
            true
        } catch (error: SecurityException) {
            Log.e(TAG, "Location permission denied while starting updates", error)
            false
        } catch (error: IllegalArgumentException) {
            Log.e(TAG, "GPS provider unavailable", error)
            false
        }
    }

    private fun stopLocationUpdates() {
        locationManager?.removeUpdates(locationListener)
        locationManager = null
    }

    private fun handleLocation(location: Location) {
        val current = engine ?: return
        if (finalizing) return
        val point = location.toTrackPoint()
        val decision = current.addFix(point)
        RecordingController.onFix(point.accuracyMeters?.toDouble(), point.eleMeters)
        RecordingController.onLiveSpeed(current.liveSpeedKmh ?: 0.0)
        if (decision is GateDecision.Accepted || decision is GateDecision.Relocation) {
            RecordingController.onLiveTrack(current.liveTrack)
        }
        fixesSinceCheckpoint++
        if (fixesSinceCheckpoint >= CHECKPOINT_EVERY_FIXES) {
            fixesSinceCheckpoint = 0
            saveCheckpointAsync()
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            while (isActive) {
                delay(1_000)
                if (!RecordingController.canStart(this@RecordingService)) {
                    Log.w(TAG, "Location permission lost; finalizing current trip")
                    stopRecordingAndFinalize()
                    return@launch
                }
                val stationaryLimit = stationaryStopSeconds
                val currentEngine = engine
                if (stationaryLimit != null && stationaryLimit > 0 && currentEngine != null &&
                    currentEngine.fixCount > 0 && RecordingController.status.value.liveSpeedKmh < STATIONARY_SPEED_KMH
                ) {
                    stationaryTicks++
                    if (stationaryTicks >= stationaryLimit) {
                        Log.i(TAG, "Stationary auto-stop triggered")
                        AutomationEvents.add(this@RecordingService, "Trip stopped, the car stood still")
                        stopRecordingAndFinalize()
                        return@launch
                    }
                } else {
                    stationaryTicks = 0
                }
                updateNotification()
                tickerTicks++
                if (tickerTicks % CHECKPOINT_EVERY_SECONDS == 0) {
                    saveCheckpointAsync()
                }
            }
        }
    }

    private fun saveCheckpointAsync() {
        val current = engine ?: return
        if (finalizing) return
        if (checkpointJob?.isActive == true) return
        val snapshot = current.snapshot()
        checkpointJob = ioScope.launch {
            try {
                checkpointStore.save(snapshot)
            } catch (error: Exception) {
                Log.w(TAG, "Could not write recording checkpoint", error)
            }
        }
    }

    private fun stopRecordingAndFinalize() {
        if (finalizing) return
        finalizing = true
        // Without GPS updates the phone may fall asleep before the trip is saved.
        wakeLock.acquire(SAVE_LIMIT_MS)
        stopLocationUpdates()
        tickerJob?.cancel()
        tickerJob = null
        RecordingController.onFinalizing()
        updateNotification()
        val current = engine
        engine = null
        if (current == null) {
            RecordingController.onStopped()
            finishService()
            return
        }
        val snapshot = current.snapshot()
        ioScope.launch {
            val outcome = runCatching {
                val settings = tripStore.loadSettings()
                val finalized = TripFinalizer.finalize(
                    recording = snapshot,
                    config = settings.gpsFilter.toConfig(),
                    thresholds = settings.speedThresholds,
                )
                val saved = repository.saveRecordedTrip(finalized)
                checkpointStore.clear()
                // The trip is safe by now. A lookup can take long without a good connection, so it comes later.
                runCatching { TripLookupWorker.enqueue(this@RecordingService, saved.id) }
                    .onFailure { Log.w(TAG, "Could not plan the lookup for the trip", it) }
                saved.id
            }
            withContext(Dispatchers.Main.immediate) {
                outcome.fold(
                    onSuccess = { tripId -> RecordingController.onSaved(tripId) },
                    onFailure = { error ->
                        Log.e(TAG, "Trip finalize and save failed", error)
                        RecordingController.onError(error.message ?: "Failed to save trip")
                    },
                )
                finishService()
            }
        }
    }

    private fun finishService() {
        tickerJob?.cancel()
        tickerJob = null
        stopLocationUpdates()
        finalizing = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun discardRecording() {
        if (finalizing) return
        finalizing = true
        stopLocationUpdates()
        tickerJob?.cancel()
        tickerJob = null
        engine = null
        try {
            checkpointStore.clear()
        } catch (_: Exception) {
        }
        RecordingController.onStopped()
        finishService()
    }

    @SuppressLint("MissingPermission")
    private fun updateNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Trip recording",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Ongoing trip recording"
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val status = RecordingController.status.value
        val elapsedSeconds = status.startedAtUtcMs?.let { ((System.currentTimeMillis() - it) / 1_000L).coerceAtLeast(0L) } ?: 0L
        val canDiscard = sessionAutoStarted && discardWindowSeconds > 0 && elapsedSeconds <= discardWindowSeconds
        return TripNotification.build(this, CHANNEL_ID, status, canDiscard, isPinned)
    }

    companion object {
        const val ACTION_START = "com.shennarwp.wheel.recording.START"
        const val ACTION_STOP = "com.shennarwp.wheel.recording.STOP"
        const val ACTION_DISCARD = "com.shennarwp.wheel.recording.DISCARD"

        /** The user swiped the live notification away. The trip goes on, with an ordinary one. */
        const val ACTION_UNPIN = "com.shennarwp.wheel.recording.UNPIN"
        const val ACTION_ASSIGN_VEHICLE = "com.shennarwp.wheel.recording.ASSIGN_VEHICLE"
        const val EXTRA_SOURCE = "source"
        const val EXTRA_VEHICLE = "vehicle"
        private const val TAG = "RecordingService"
        private const val CHANNEL_ID = "wheel_recording"
        private const val NOTIFICATION_ID = 1001
        private const val LOCATION_INTERVAL_MS = 1_000L
        private const val CHECKPOINT_EVERY_FIXES = 10
        private const val CHECKPOINT_EVERY_SECONDS = 10
        private const val STATIONARY_SPEED_KMH = 1.0
        private const val SAVE_LIMIT_MS = 2 * 60_000L
        private const val STALE_CHECKPOINT_MS = 30 * 60_000L
    }
}

@Suppress("DEPRECATION")
private fun Location.toTrackPoint(): TrackPoint = TrackPoint(
    timestampMs = if (time > 0L) time else System.currentTimeMillis(),
    lat = latitude,
    lng = longitude,
    eleMeters = if (hasAltitude()) altitude else null,
    speedMetersPerSecond = if (hasSpeed()) speed else null,
    bearingDegrees = if (hasBearing()) bearing else null,
    accuracyMeters = if (hasAccuracy()) accuracy else null,
    speedAccuracyMps = if (hasSpeedAccuracy()) speedAccuracyMetersPerSecond else null,
    provider = provider,
    isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) this.isMock else isFromMockProvider(),
    elapsedRealtimeNanos = elapsedRealtimeNanos.takeIf { it > 0L },
)
