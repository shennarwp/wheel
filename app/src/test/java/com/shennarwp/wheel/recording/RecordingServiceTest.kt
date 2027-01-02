package com.shennarwp.wheel.recording

import android.Manifest
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.model.ActiveRecording
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/** Records trips with the real service, the real app and its database. Only the GPS fixes are made up. */
@RunWith(RobolectricTestRunner::class)
@Config(application = WheelApplication::class, sdk = [36])
class RecordingServiceTest {
    private val app = ApplicationProvider.getApplicationContext<WheelApplication>()
    private val store get() = app.repository.tripStore()
    private val checkpoints get() = app.repository.recordingCheckpointStore()
    private val locationManager = app.getSystemService(LocationManager::class.java)
    private val startMs = System.currentTimeMillis()
    private var service: ServiceController<RecordingService>? = null
    private var seconds = 0
    private var eastMeters = 0.0

    @Before
    fun setUp() {
        // Nothing is looked up on the internet: with this, work that needs a connection never starts.
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        store.saveVehicles(listOf(Vehicle("car"), Vehicle("other")))
        store.saveSettings(store.loadSettings().copy(defaultVehicleId = "car"))
        RecordingController.onStopped()
    }

    @After
    fun tearDown() {
        service?.destroy()
        RecordingController.onStopped()
    }

    private fun intent(action: String) = Intent(app, RecordingService::class.java).setAction(action)

    /** A new service, as Android makes one. Without an [intent], it starts again after the app was closed. */
    private fun create(intent: Intent?) {
        service = Robolectric.buildService(RecordingService::class.java, intent).create().startCommand(0, 1)
        // The settings and the unfinished trip are read in the background first.
        waitUntil("the service has decided to start or stop") { !service!!.get().isStarting }
    }

    private fun start(source: TriggerSource = TriggerSource.MANUAL) =
        create(intent(RecordingService.ACTION_START).putExtra(RecordingService.EXTRA_SOURCE, source.name))

    /** Goes to the service that is running. */
    private fun send(intent: Intent) {
        service!!.withIntent(intent).startCommand(0, 2)
    }

    private fun fix(speedMps: Float, east: Double = eastMeters) {
        val location = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 50.0
            // So many meters are one degree of longitude there.
            longitude = 8.0 + east / 71_555.0
            time = startMs + seconds * 1_000L
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() + seconds * 1_000_000_000L
            speed = speedMps
            accuracy = 5f
        }
        seconds++
        shadowOf(locationManager).simulateLocation(location)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** One fix a second at 54 km/h. */
    private fun drive(fixes: Int) = repeat(fixes) {
        eastMeters += 15.0
        fix(15f)
    }

    /** Saving runs on other threads, and then goes on with the main one. */
    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            if (System.nanoTime() > end) throw AssertionError("Waited in vain: $what. ${RecordingController.status.value}")
            Thread.sleep(10)
        }
    }

    private fun savedTrip(): Trip {
        waitUntil("the trip is saved") { RecordingController.status.value.lastSavedTripId != null }
        val trip = store.listTrips().single()
        assertEquals(RecordingController.status.value.lastSavedTripId, trip.id)
        assertNull(checkpoints.load())
        return trip
    }

    @Test
    fun savesATrip() {
        start()
        assertTrue(RecordingController.status.value.isRecording)
        drive(30)
        assertEquals(54.0, RecordingController.status.value.liveSpeedKmh, 1.0)
        send(intent(RecordingService.ACTION_STOP))

        val trip = savedTrip()
        assertEquals("car", trip.vehicleId)
        assertEquals(TriggerSource.MANUAL, trip.triggerSource)
        assertEquals(30, trip.allPoints.size)
        assertEquals(29 * 15.0, trip.stats!!.distanceMeters, 2.0)
        assertEquals(29.0, trip.stats!!.durationSeconds, 0.01)
        assertTrue(shadowOf(service!!.get()).isStoppedBySelf)
        val lookups = WorkManager.getInstance(app).getWorkInfosForUniqueWork("trip-lookup-${trip.id}").get()
        assertEquals(listOf(WorkInfo.State.ENQUEUED), lookups.map { it.state })
    }

    @Test
    fun goesOnAfterAndroidHasClosedTheApp() {
        start(TriggerSource.CAR_BLUETOOTH)
        drive(25)
        waitUntil("the trip so far is kept") { (checkpoints.load()?.rawPoints?.size ?: 0) >= 10 }
        val kept = checkpoints.load()!!
        service!!.destroy()

        // Android starts the service again without an intent.
        create(intent = null)
        assertTrue(RecordingController.status.value.isRecording)
        drive(20)
        send(intent(RecordingService.ACTION_STOP))

        val trip = savedTrip()
        assertEquals(kept.tripId, trip.id)
        assertEquals(kept.startUtcMs, trip.startUtcMs)
        assertEquals(TriggerSource.CAR_BLUETOOTH, trip.triggerSource)
        assertEquals("car", trip.vehicleId)
        assertEquals(startMs, trip.allPoints.first().timestampMs)
        assertEquals(startMs + 44_000, trip.allPoints.last().timestampMs)
        assertTrue(trip.allPoints.size >= 30)
    }

    @Test
    fun doesNotStartByItselfWithoutATripToGoOnWith() {
        create(intent = null)
        assertTrue(shadowOf(service!!.get()).isStoppedBySelf)
        assertEquals(RecordingStatus(), RecordingController.status.value)
    }

    @Test
    fun aDiscardedTripIsGone() {
        start(TriggerSource.CAR_BLUETOOTH)
        drive(5)
        waitUntil("the trip so far is kept") { checkpoints.load() != null }
        send(intent(RecordingService.ACTION_DISCARD))
        assertEquals(RecordingStatus(), RecordingController.status.value)
        assertTrue(shadowOf(service!!.get()).isStoppedBySelf)
        assertNull(checkpoints.load())
        assertEquals(emptyList<Trip>(), store.listTrips())
    }

    @Test
    fun stopsWhenTheCarStandsStill() {
        val settings = store.loadSettings()
        store.saveSettings(settings.copy(triggers = settings.triggers.copy(stationaryStopSeconds = 3)))
        start()
        drive(20)
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
        assertTrue(RecordingController.status.value.isRecording)
        repeat(5) { fix(0f) }
        shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
        assertTrue(RecordingController.status.value.isRecording)
        shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
        assertTrue(savedTrip().stats!!.distanceMeters > 200)
    }

    @Test
    fun savesTheTripWhenThePermissionIsTakenAway() {
        start()
        drive(20)
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
        assertEquals(20, savedTrip().allPoints.size)
    }

    @Test
    fun aTripLeftOpenLongAgoIsNotContinued() {
        val longAgo = startMs - 2 * 60 * 60_000L
        checkpoints.save(ActiveRecording(tripId = "old", startUtcMs = longAgo))
        start()
        assertTrue(RecordingController.status.value.isRecording)
        assertTrue(RecordingController.status.value.startedAtUtcMs != longAgo)
        waitUntil("the new trip is saved") { checkpoints.load()?.let { it.tripId != "old" } == true }
    }

    @Test
    fun doesNotStartWithoutThePermission() {
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        start()
        assertTrue(shadowOf(service!!.get()).isStoppedBySelf)
        assertNotNull(RecordingController.status.value.lastError)
        assertNull(checkpoints.load())
    }

    @Test
    fun theTripGoesToAnotherVehicle() {
        start()
        drive(5)
        send(intent(RecordingService.ACTION_ASSIGN_VEHICLE).putExtra(RecordingService.EXTRA_VEHICLE, "other"))
        assertEquals("other", RecordingController.status.value.vehicleId)
        drive(5)
        send(intent(RecordingService.ACTION_STOP))
        assertEquals("other", savedTrip().vehicleId)
    }

    @Test
    fun leavesOutAWrongFix() {
        start()
        drive(10)
        fix(15f, east = eastMeters + 40_000)
        drive(10)
        send(intent(RecordingService.ACTION_STOP))
        val trip = savedTrip()
        assertEquals(1, trip.segments.size)
        assertEquals(20, trip.allPoints.size)
        assertEquals(1, trip.anomalies.droppedOutliers)
    }
}
