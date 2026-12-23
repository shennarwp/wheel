package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.model.TriggerSource.ANDROID_AUTO
import com.shennarwp.wheel.core.model.TriggerSource.CAR_BLUETOOTH
import com.shennarwp.wheel.core.model.TriggerSource.MANUAL
import org.junit.Test
import kotlin.test.assertFalse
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
    fun manualTripsAreNotStopped() {
        connections.connect(CAR_BLUETOOTH)
        assertFalse(connections.disconnect(CAR_BLUETOOTH, MANUAL))
        assertFalse(connections.disconnect(CAR_BLUETOOTH, null))
    }
}
