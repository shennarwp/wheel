package com.shennarwp.wheel.core.overspeed

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TripOverspeed
import org.junit.Test
import kotlin.test.assertEquals

class OverspeedAnalyzerTest {
    // TestTracks base point is at lat 50.0, lng 8.0; road runs east for ~111m.
    private val index = RoadSpeedIndex.load(
        writeTestRoadSpeedIndex(
            listOf(
                TestRoadSegment(
                    lat1 = 50.0,
                    lng1 = 8.0,
                    lat2 = 50.0,
                    lng2 = 8.0016,
                    speedKmh = 50,
                ),
            ),
        ).inputStream(),
    )

    @Test
    fun computesOverLimitTimeDistanceAndMaxOverage() {
        val segment = TrackSegment(
            listOf(
                point(0.0, eastMeters = 0.0, speedMps = 10f), // 36 km/h
                point(1.0, eastMeters = 20.0, speedMps = 20f), // 72 km/h -> 22 over
                point(2.0, eastMeters = 30.0, speedMps = 10f), // 36 km/h
                point(3.0, eastMeters = 45.0, speedMps = 35f), // 126 km/h -> 76 over
            ),
        )

        val result = OverspeedAnalyzer.analyze(listOf(segment), index)

        assertEquals(2.0, result.overLimitSeconds, 1e-9)
        assertEquals(35.0, result.overLimitDistanceMeters, 2.0)
        assertEquals(76.0, result.maxOverageKmh, 2.0)
        assertEquals(3.0, result.analyzedSeconds, 1e-9)
        assertEquals(45.0, result.analyzedDistanceMeters, 3.0)
    }

    @Test
    fun skipsPointsWithoutNearbyRoadAndSplitsSegments() {
        val nearRoad = TrackSegment(
            listOf(
                point(0.0, eastMeters = 0.0, speedMps = 20f),
                point(1.0, eastMeters = 10.0, speedMps = 20f),
            ),
        )
        val farFromRoad = TrackSegment(
            listOf(
                point(2.0, eastMeters = 20.0, northMeters = 500.0, speedMps = 30f),
                point(3.0, eastMeters = 30.0, northMeters = 500.0, speedMps = 30f),
            ),
        )

        val result = OverspeedAnalyzer.analyze(listOf(nearRoad, farFromRoad), index)

        assertEquals(1.0, result.analyzedSeconds, 1e-9)
        assertEquals(1.0, result.overLimitSeconds, 1e-9)
        assertEquals(22.0, result.maxOverageKmh, 2.0)
    }

    @Test
    fun returnsZerosForEmptyOrUnderLimitInput() {
        val empty = OverspeedAnalyzer.analyze(emptyList(), index)
        assertEquals(TripOverspeed(), empty)

        val slow = TrackSegment(
            listOf(
                point(0.0, eastMeters = 0.0),
                point(1.0, eastMeters = 10.0),
            ),
        )
        val result = OverspeedAnalyzer.analyze(listOf(slow), index)
        assertEquals(0.0, result.overLimitSeconds, 1e-9)
        assertEquals(0.0, result.overLimitDistanceMeters, 1e-9)
        assertEquals(0.0, result.maxOverageKmh, 1e-9)
        assertEquals(1.0, result.analyzedSeconds, 1e-9)
    }
}
