package com.shennarwp.wheel.core.filter

import com.shennarwp.wheel.core.TestTracks.point
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackCleanerTest {
    private val config = GpsFilterConfig()

    @Test
    fun prefilterDropsMockLowAccuracyAndDisallowedProvider() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0),
            point(1.0, eastMeters = 10.0, isMock = true),
            point(2.0, eastMeters = 20.0, accuracyMeters = 80f),
            point(3.0, eastMeters = 30.0, provider = "network"),
            point(4.0, eastMeters = 40.0),
        )

        val cleaned = cleaner.clean(points)

        assertEquals(1, cleaned.segments.size)
        assertEquals(2, cleaned.segments.first().points.size)
        assertEquals(3, cleaned.anomalies.droppedOutliers)
        assertEquals(1, cleaned.anomalies.mockRejected)
    }

    @Test
    fun dropsSingleTransientSpike() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0),
            point(1.0, eastMeters = 10.0),
            point(2.0, eastMeters = 5_000.0),
            point(3.0, eastMeters = 30.0),
            point(4.0, eastMeters = 40.0),
        )

        val cleaned = cleaner.clean(points)

        assertEquals(1, cleaned.segments.size)
        assertEquals(4, cleaned.segments.first().points.size)
        assertEquals(1, cleaned.anomalies.droppedOutliers)
        assertTrue(cleaned.anomalies.gaps.isEmpty())
        assertNotNull(cleaned.anomalies.maxImpliedRejectedKmh)
    }

    @Test
    fun dropsMultiPointTransientSpikeThatReturnsNearLastAccepted() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0),
            point(1.0, eastMeters = 10.0),
            point(2.0, eastMeters = 5_000.0),
            point(3.0, eastMeters = 5_010.0),
            point(4.0, eastMeters = 40.0),
            point(5.0, eastMeters = 50.0),
        )

        val cleaned = cleaner.clean(points)

        assertEquals(1, cleaned.segments.size)
        assertEquals(listOf(0.0, 1.0, 4.0, 5.0), cleaned.segments.first().points.map { it.timestampMs / 1000.0 })
        assertEquals(2, cleaned.anomalies.droppedOutliers)
        assertTrue(cleaned.anomalies.gaps.isEmpty())
    }

    @Test
    fun sustainedRelocationAfterLongGapStartsNewSegmentWithGap() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0),
            point(1.0, eastMeters = 10.0),
            point(31.0, eastMeters = 1_000.0),
            point(32.0, eastMeters = 1_010.0),
            point(33.0, eastMeters = 1_020.0),
            point(34.0, eastMeters = 1_030.0),
        )

        val cleaned = cleaner.clean(points)

        assertEquals(2, cleaned.segments.size)
        assertEquals(listOf(0.0, 1.0), cleaned.segments[0].points.map { it.timestampMs / 1000.0 })
        assertEquals(listOf(31.0, 32.0, 33.0, 34.0), cleaned.segments[1].points.map { it.timestampMs / 1000.0 })
        assertEquals(1, cleaned.anomalies.gaps.size)
        val gap = cleaned.anomalies.gaps.first()
        assertEquals(1_000L, gap.fromUtcMs)
        assertEquals(31_000L, gap.toUtcMs)
        assertEquals(990.0, gap.distM, 5.0)
        assertEquals(0, cleaned.anomalies.droppedOutliers)
    }

    @Test
    fun singleSpikeAfterLongGapIsDroppedWhenNextFixReturnsNearOriginal() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0),
            point(1.0, eastMeters = 10.0),
            point(31.0, eastMeters = 2_000.0),
            point(32.0, eastMeters = 20.0),
            point(33.0, eastMeters = 30.0),
            point(34.0, eastMeters = 40.0),
            point(35.0, eastMeters = 50.0),
        )

        val cleaned = cleaner.clean(points)

        assertEquals(1, cleaned.anomalies.droppedOutliers)
        assertEquals(2, cleaned.segments.size)
        assertEquals(20.0, TestTrackMath.eastMeters(cleaned.segments[1].points.first()), 1.0)
        assertEquals(1, cleaned.anomalies.gaps.size)
    }

    @Test
    fun sustainedWrongClusterAtShortDeltaIsDroppedUntilPlausibleFix() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0),
            point(1.0, eastMeters = 10.0),
            point(2.0, eastMeters = 5_000.0),
            point(3.0, eastMeters = 5_010.0),
            point(4.0, eastMeters = 5_020.0),
            point(5.0, eastMeters = 50.0),
            point(6.0, eastMeters = 60.0),
        )

        val cleaned = cleaner.clean(points)

        assertEquals(1, cleaned.segments.size)
        assertEquals(listOf(0.0, 1.0, 5.0, 6.0), cleaned.segments.first().points.map { it.timestampMs / 1000.0 })
        assertEquals(3, cleaned.anomalies.droppedOutliers)
        assertTrue(cleaned.anomalies.gaps.isEmpty())
    }

    @Test
    fun longTimeGapWithoutJumpStillBreaksSegmentAndRecordsGap() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0),
            point(1.0, eastMeters = 10.0),
            point(25.0, eastMeters = 10.0),
            point(26.0, eastMeters = 20.0),
        )

        val cleaned = cleaner.clean(points)

        assertEquals(2, cleaned.segments.size)
        assertEquals(1, cleaned.anomalies.gaps.size)
        assertEquals(0.0, cleaned.anomalies.gaps.first().distM, 0.01)
    }

    @Test
    fun smoothsElevationSeparately() {
        val cleaner = TrackCleaner(config)
        val points = listOf(
            point(0.0, eastMeters = 0.0, eleMeters = 100.0),
            point(1.0, eastMeters = 10.0, eleMeters = 130.0),
            point(2.0, eastMeters = 20.0, eleMeters = 100.0),
            point(3.0, eastMeters = 30.0, eleMeters = 100.0),
            point(4.0, eastMeters = 40.0, eleMeters = 100.0),
        )

        val cleaned = cleaner.clean(points)
        val elevations = cleaned.segments.first().points.map { it.eleMeters!! }

        assertEquals(107.5, elevations[1], 1e-6)
        assertEquals(106.0, elevations[2], 1e-6)
        assertEquals(107.5, elevations[3], 1e-6)
        assertTrue(elevations.max() < 130.0)
    }

    @Test
    fun strictPresetRejectsAccuracyAbove25Meters() {
        val normal = TrackCleaner(config)
        val strict = TrackCleaner(config.copy(accMaxMeters = 25.0))
        val points = listOf(
            point(0.0, eastMeters = 0.0, accuracyMeters = 30f),
            point(1.0, eastMeters = 10.0, accuracyMeters = 30f),
        )

        assertEquals(2, normal.clean(points).segments.first().points.size)
        assertTrue(strict.clean(points).segments.isEmpty())
    }
}

private object TestTrackMath {
    private const val BASE_LAT = 50.0
    private const val BASE_LNG = 8.0
    private const val METERS_PER_DEG_LAT = 111_320.0
    private val metersPerDegLng = METERS_PER_DEG_LAT * kotlin.math.cos(Math.toRadians(BASE_LAT))

    fun eastMeters(point: com.shennarwp.wheel.core.model.TrackPoint): Double =
        (point.lng - BASE_LNG) * metersPerDegLng
}
