package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.model.TriggerSource.ANDROID_AUTO
import com.shennarwp.wheel.core.model.TriggerSource.CAR_BLUETOOTH
import com.shennarwp.wheel.core.model.TriggerSource.MANUAL
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CarConnectionsTest {
    private val connections = CarConnections()

    @Test
    fun lastDisconnectStopsTheTripWhicheverSourceStartedIt() {
        for (tripSource in listOf(CAR_BLUETOOTH, ANDROID_AUTO)) {
            for ((first, last) in listOf(CAR_BLUETOOTH to ANDROID_AUTO, ANDROID_AUTO to CAR_BLUETOOTH)) {
                connections.connect(CAR_BLUETOOTH)
                connections.connect(ANDROID_AUTO)
                assertFalse(connections.disconnect(first, tripSource), "$tripSource trip, $first dropped first")
                assertTrue(connections.disconnect(last, tripSource), "$tripSource trip, $last dropped last")
            }
        }
    }

    @Test
    fun reconnectingKeepsTheTrip() {
        connections.connect(CAR_BLUETOOTH)
        assertTrue(connections.disconnect(CAR_BLUETOOTH, CAR_BLUETOOTH))
        connections.connect(ANDROID_AUTO)
        assertFalse(connections.canStop(CAR_BLUETOOTH))
    }

    @Test
    fun afterRestartOnlyTheStartingSourceCountsWithoutAConnection() {
        assertFalse(connections.disconnect(ANDROID_AUTO, CAR_BLUETOOTH))
        assertTrue(connections.disconnect(CAR_BLUETOOTH, CAR_BLUETOOTH))
    }

    @Test
    fun afterRestartARestoredConnectionKeepsTheTrip() {
        val before = CarConnections()
        before.connect(CAR_BLUETOOTH)
        before.connect(ANDROID_AUTO)
        for (tripSource in listOf(CAR_BLUETOOTH, ANDROID_AUTO)) {
            val restarted = CarConnections(before.sources)
            assertFalse(restarted.disconnect(ANDROID_AUTO, tripSource), "$tripSource trip, still on Bluetooth")
            assertTrue(restarted.disconnect(CAR_BLUETOOTH, tripSource), "$tripSource trip, all gone")
        }
    }

    @Test
    fun theCarStaysConnectedUntilItsLastDeviceIsGone() {
        val connections = CarConnections()
        connections.connectDevice("a")
        connections.connectDevice("b")
        assertFalse(connections.disconnectDevice("a", CAR_BLUETOOTH))
        val restarted = CarConnections(connections.sources, connections.devices)
        assertTrue(restarted.disconnectDevice("b", CAR_BLUETOOTH))
        connections.forgetDevice("b")
        assertTrue(connections.sources.isEmpty() && connections.devices.isEmpty())
    }

    @Test
    fun manualTripsAreNotStopped() {
        connections.connect(CAR_BLUETOOTH)
        assertFalse(connections.disconnect(CAR_BLUETOOTH, MANUAL))
        assertFalse(connections.disconnect(CAR_BLUETOOTH, null))
    }

    @Test
    fun afterAStopByHandTheSameDriveStartsNoTrip() {
        var now = 100_000L
        val connections = CarConnections(clock = { now })
        connections.connect(CAR_BLUETOOTH, AWAY)
        connections.onStoppedByHand()
        connections.connect(ANDROID_AUTO, AWAY)
        assertNotNull(connections.stoppedByHandAt, "Android Auto connected late")

        connections.disconnect(ANDROID_AUTO, null)
        connections.disconnect(CAR_BLUETOOTH, null)
        now += AWAY - 1
        connections.connect(CAR_BLUETOOTH, AWAY)
        assertNotNull(connections.stoppedByHandAt, "the connection only dropped out")

        connections.disconnect(CAR_BLUETOOTH, null)
        now += AWAY
        connections.connect(CAR_BLUETOOTH, AWAY)
        assertNull(connections.stoppedByHandAt, "the car was away")
    }

    @Test
    fun aStopByHandDuringADropoutCounts() {
        var now = 100_000L
        val connections = CarConnections(clock = { now })
        connections.connect(CAR_BLUETOOTH, AWAY)
        connections.disconnect(CAR_BLUETOOTH, CAR_BLUETOOTH)
        now += 5_000
        connections.onStoppedByHand()
        connections.connect(CAR_BLUETOOTH, AWAY)
        assertNotNull(connections.stoppedByHandAt)
    }

    @Test
    fun aStopByHandWithoutACarHoldsNothingBack() {
        connections.onStoppedByHand()
        connections.connect(CAR_BLUETOOTH, AWAY)
        assertNull(connections.stoppedByHandAt)
    }

    @Test
    fun aStopByHandOutlivesARestart() {
        connections.connect(ANDROID_AUTO, AWAY)
        connections.onStoppedByHand()
        val restarted = CarConnections(connections.sources, connections.devices, connections.stoppedByHandAt, connections.disconnectedAt)
        restarted.connect(ANDROID_AUTO, AWAY)
        assertNotNull(restarted.stoppedByHandAt)
        restarted.forget(ANDROID_AUTO)
        assertNull(restarted.stoppedByHandAt, "switched off")
    }

    private companion object {
        const val AWAY = 30_000L
    }
}
