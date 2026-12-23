package com.shennarwp.wheel.core.overspeed

import com.shennarwp.wheel.core.model.TrackPoint
import org.junit.Test
import kotlin.test.assertEquals

class LiveSpeedLimitTest {
    // A 100 road running east, crossed by a 30 road running north at 8.0550.
    private val limit = LiveSpeedLimit(
        RoadSpeedIndex.load(
            writeTestRoadSpeedIndex(
                listOf(
                    TestRoadSegment(50.0500, 8.0500, 50.0500, 8.0600, 100),
                    TestRoadSegment(50.0450, 8.0550, 50.0550, 8.0550, 30),
                ),
            ).inputStream(),
        ),
    )

    private fun fix(lat: Double, lng: Double, bearing: Float?, speed: Float = 20f) =
        limit.update(TrackPoint(0L, lat, lng, speedMetersPerSecond = speed, bearingDegrees = bearing))

    @Test
    fun followsTheRoadBeingDrivenAcrossACrossing() {
        assertEquals(null, fix(50.05001, 8.0510, 90f))
        for (step in 11..90) assertEquals(100, fix(50.05001, 8.0500 + step * 1e-4, 88f))
        assertEquals(100, fix(50.05001, 8.0550, 270f), "the other way along the same road")
    }

    @Test
    fun changesAfterTwoFixesAndGoesOutWithoutARoad() {
        repeat(2) { fix(50.0500, 8.0540, 90f) }
        assertEquals(100, fix(50.0502, 8.0550, 0f))
        assertEquals(30, fix(50.0504, 8.0550, 0f))
        assertEquals(30, fix(50.0504, 8.0550, null, speed = 0f), "standing at a light")
        repeat(4) { assertEquals(30, fix(50.0530, 8.0580, 0f)) }
        assertEquals(null, fix(50.0530, 8.0580, 0f))
    }
}
