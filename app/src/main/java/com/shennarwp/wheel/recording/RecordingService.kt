package com.shennarwp.wheel.recording

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.shennarwp.wheel.MainActivity
import com.shennarwp.wheel.R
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
import java.util.Locale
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
                    val started = beginSession(requestedSource = source, allowCreateNew = true)
                    if (!started) {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return START_NOT_STICKY
                    }
                } else {
                    startTicker()
                }
                return START_STICKY
            }

            ACTION_STOP -> {
                if (!finalizing) {
                    // Also comes from the automatic stop, but by then the car has been away long enough.
                    RecordingAutomation.onStoppedByHand(this)
                    stopRecordingAndFinalize()
                }
                return START_NOT_STICKY
            }

            ACTION_ASSIGN_VEHICLE -> {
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
                if (!finalizing) {
                    RecordingAutomation.onStoppedByHand(this)
                    discardRecording()
                }
                return START_NOT_STICKY
            }

            else -> {
                startForegroundCompat(buildNotification())
                if (finalizing) return START_STICKY
                if (engine == null) {
                    val resumed = beginSession(requestedSource = TriggerSource.MANUAL, allowCreateNew = false)
                    if (!resumed) {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return START_NOT_STICKY
                    }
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

    private fun beginSession(requestedSource: TriggerSource, allowCreateNew: Boolean): Boolean {
        if (!RecordingController.canStart(this)) {
            RecordingController.onError("Location permission is required to record")
            return false
        }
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
        val active = checkpoint ?: if (allowCreateNew) {
            val startUtcMs = System.currentTimeMillis()
            ActiveRecording(
                tripId = UUID.randomUUID().toString(),
                startUtcMs = startUtcMs,
                startUtcOffsetMinutes = TimeZone.getDefault().getOffset(startUtcMs) / 60_000,
                triggerSource = requestedSource,
                vehicleId = RecordingAutomation.vehicleForNewTrip(this, settings),
                rawPoints = emptyList(),
            )
        } else {
            return false
        }
        val newEngine = RecordingEngine(active, settings.gpsFilter.toConfig())
        engine = newEngine
        stationaryStopSeconds = settings.triggers.stationaryStopSeconds
        discardWindowSeconds = settings.triggers.discardWindowSeconds
        sessionAutoStarted = active.triggerSource == TriggerSource.CAR_BLUETOOTH ||
            active.triggerSource == TriggerSource.ANDROID_AUTO
        stationaryTicks = 0
        RecordingController.onStarted(active.triggerSource, active.startUtcMs, active.vehicleId)
        RecordingController.onLiveSpeed(newEngine.liveSpeedKmh ?: 0.0)
        RecordingController.onLiveTrack(newEngine.acceptedTrack)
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
            RecordingController.onLiveTrack(current.acceptedTrack)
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
        val elapsedSeconds = status.startedAtUtcMs?.let { started ->
            ((System.currentTimeMillis() - started) / 1_000L).coerceAtLeast(0L)
        } ?: 0L
        val speed = String.format(Locale.ROOT, "%.0f", status.liveSpeedKmh)
        val latestPoint = status.liveSegments.lastOrNull()?.points?.lastOrNull()
        val triggerLabel = status.triggerSource
            ?.name
            ?.lowercase(Locale.ROOT)
            ?.replace('_', ' ')
            ?.replaceFirstChar { it.titlecase(Locale.ROOT) }
            ?: "Manual"
        val title = if (status.isFinalizing) "Wheel" else "Wheel · $triggerLabel"
        val text = when {
            status.isFinalizing -> "Saving trip…"
            latestPoint == null -> "Waiting for GPS… · ${formatElapsed(elapsedSeconds)}"
            else -> buildList {
                add("$speed km/h")
                add(formatElapsed(elapsedSeconds))
                latestPoint.bearingDegrees?.let { bearing ->
                    add(String.format(Locale.ROOT, "heading %.0f°", bearing))
                }
                latestPoint.accuracyMeters?.takeIf { it > 0f }?.let { accuracy ->
                    add(String.format(Locale.ROOT, "±%.0f m", accuracy))
                }
            }.joinToString(" · ")
        }

        val stopIntent = Intent(this, RecordingService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openPendingIntent = PendingIntent.getActivity(
            this,
            2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wheel_mono)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
        val showDiscard = !status.isFinalizing && sessionAutoStarted &&
            discardWindowSeconds > 0 && elapsedSeconds <= discardWindowSeconds
        if (showDiscard) {
            val discardIntent = Intent(this, RecordingService::class.java).setAction(ACTION_DISCARD)
            val discardPendingIntent = PendingIntent.getService(
                this,
                3,
                discardIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Discard", discardPendingIntent)
        }
        return builder.build()
    }

    private fun formatElapsed(totalSeconds: Long): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }

    companion object {
        const val ACTION_START = "com.shennarwp.wheel.recording.START"
        const val ACTION_STOP = "com.shennarwp.wheel.recording.STOP"
        const val ACTION_DISCARD = "com.shennarwp.wheel.recording.DISCARD"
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
