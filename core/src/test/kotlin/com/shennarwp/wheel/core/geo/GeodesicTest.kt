package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import org.junit.Test
import kotlin.test.assertEquals

class GeodesicTest {
    private val home = GeoPoint(49.0, 7.0)

    @Test
    fun bearingIsClockwiseFromNorth() {
        assertEquals(0f, Geodesic.bearingDegrees(home, GeoPoint(49.01, 7.0)), 0.1f)
        assertEquals(90f, Geodesic.bearingDegrees(home, GeoPoint(49.0, 7.01)), 0.1f)
        assertEquals(180f, Geodesic.bearingDegrees(home, GeoPoint(48.99, 7.0)), 0.1f)
        assertEquals(270f, Geodesic.bearingDegrees(home, GeoPoint(49.0, 6.99)), 0.1f)
    }

    @Test
    fun pointAtLiesInTheDirectionAndDistance() {
        for (bearing in listOf(0f, 35f, 120f, 200f, 310f)) {
            val point = Geodesic.pointAt(home, bearing, 500.0)
            assertEquals(500.0, Geodesic.distanceMeters(home, point), 0.5)
            assertEquals(0f, Geodesic.turnDegrees(bearing, Geodesic.bearingDegrees(home, point)), 0.2f)
        }
    }

    @Test
    fun turnTakesTheShorterWayAcrossNorth() {
        assertEquals(20f, Geodesic.turnDegrees(350f, 10f), 0.001f)
        assertEquals(-20f, Geodesic.turnDegrees(10f, 350f), 0.001f)
        assertEquals(180f, Geodesic.turnDegrees(0f, 180f), 0.001f)
        assertEquals(350f, Geodesic.normalDegrees(-10f), 0.001f)
    }
}
