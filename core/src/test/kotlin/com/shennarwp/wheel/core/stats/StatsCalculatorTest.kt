package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StatsCalculatorTest {
    @Test
    fun computesDistanceSpeedBucketsAndElevation() {
        val segment = TrackSegment(
            listOf(
                point(0.0, eastMeters = 0.0, eleMeters = 100.0, speedMps = 10f),
                point(1.0, eastMeters = 10.0, eleMeters = 110.0, speedMps = 12f),
                point(2.0, eastMeters = 20.0, eleMeters = 105.0, speedMps = 15f),
            ),
        )

        val stats = StatsCalculator.compute(listOf(segment))

        assertEquals(20.0, stats.distanceMeters, 0.5)
        assertEquals(2.0, stats.durationSeconds, 1e-9)
        assertEquals(36.0, stats.avgSpeedKmh, 0.9)
        assertEquals(54.0, stats.maxSpeedKmh, 1e-6)
        assertEquals(10.0, stats.elevationGainMeters, 1e-6)
        assertEquals(5.0, stats.elevationLossMeters, 1e-6)
        assertEquals(3, stats.pointCount)
        assertEquals(1, stats.segmentCount)

        val buckets = stats.timeInSpeedBuckets
        assertEquals(SpeedThresholds().thresholdsKmh, buckets.thresholdsKmh)
        assertEquals(5, buckets.seconds.size)
        assertEquals(0.0, buckets.seconds[0], 1e-6)
        assertEquals(1.0, buckets.seconds[1], 1e-6)
        assertEquals(1.0, buckets.seconds[2], 1e-6)
        assertEquals(2.0, buckets.seconds.sum(), 1e-9)
    }

    @Test
    fun splitsRouteBySpeed() {
        val speeds = listOf(0f, 5f, 6f, 20f, null, 40f)
        val segment = TrackSegment(speeds.map { point(0.0, speedMps = it) })

        val runs = StatsCalculator.speedRuns(segment, listOf(30.0, 50.0, 80.0, 120.0))

        // The point without a speed or a time of its own keeps the colour of the one before.
        assertEquals(listOf(SpeedRun(0, 2), SpeedRun(2, 2), SpeedRun(4, 1)), runs)
    }

    @Test
    fun derivesSpeedOfRouteFromTimes() {
        val segment = TrackSegment(listOf(point(0.0, eastMeters = 0.0), point(1.0, eastMeters = 10.0), point(2.0, eastMeters = 40.0)))

        assertEquals(listOf(SpeedRun(1, 1), SpeedRun(3, 1)), StatsCalculator.speedRuns(segment, listOf(30.0, 50.0, 80.0, 120.0)))
    }

    @Test
    fun routeWithoutTimesHasNoSpeeds() {
        val segment = TrackSegment(listOf(point(0.0, eastMeters = 0.0), point(0.0, eastMeters = 10.0)))

        assertTrue(StatsCalculator.speedRuns(segment, listOf(30.0)).isEmpty())
    }

    @Test
    fun excludesCrossSegmentDistanceAndDuration() {
        val first = TrackSegment(
            listOf(
                point(0.0, eastMeters = 0.0),
                point(1.0, eastMeters = 10.0),
            ),
        )
        val second = TrackSegment(
            listOf(
                point(31.0, eastMeters = 5_000.0),
                point(32.0, eastMeters = 5_010.0),
                point(33.0, eastMeters = 5_020.0),
            ),
        )

        val stats = StatsCalculator.compute(listOf(first, second))

        assertEquals(30.0, stats.distanceMeters, 0.5)
        assertEquals(3.0, stats.durationSeconds, 1e-9)
        assertEquals(2, stats.segmentCount)
        assertEquals(5, stats.pointCount)
    }

    @Test
    fun derivesMaxSpeedAndBucketsWhenPointSpeedsMissing() {
        val segment = TrackSegment(
            listOf(
                point(0.0, eastMeters = 0.0),
                point(1.0, eastMeters = 20.0),
                point(2.0, eastMeters = 60.0),
            ),
        )

        val stats = StatsCalculator.compute(listOf(segment))

        assertEquals(144.0, stats.maxSpeedKmh, 3.0)
        val buckets = stats.timeInSpeedBuckets.seconds
        assertEquals(1.0, buckets[2], 1e-6)
        assertEquals(1.0, buckets[4], 1e-6)
    }

    @Test
    fun customThresholdsReshapeHistogram() {
        val segment = TrackSegment(
            listOf(
                point(0.0, eastMeters = 0.0),
                point(10.0, eastMeters = 100.0, speedMps = 25f),
            ),
        )

        val stats = StatsCalculator.compute(
            listOf(segment),
            SpeedThresholds(listOf(10.0, 50.0)),
        )

        assertEquals(listOf(10.0, 50.0), stats.timeInSpeedBuckets.thresholdsKmh)
        assertEquals(3, stats.timeInSpeedBuckets.seconds.size)
        assertEquals(10.0, stats.timeInSpeedBuckets.seconds[2], 1e-9)
        assertTrue(stats.timeInSpeedBuckets.seconds.sum() == 10.0)
    }

    @Test
    fun labelsBucketsAndFormatsBoundaries() {
        val histogram = com.shennarwp.wheel.core.model.SpeedBucketHistogram()

        assertEquals("<30 km/h", histogram.labelFor(0))
        assertEquals("30–50 km/h", histogram.labelFor(1))
        assertEquals("80–120 km/h", histogram.labelFor(3))
        assertEquals("≥120 km/h", histogram.labelFor(4))
    }

    @Test
    fun findsTheFastestPoint() {
        val slow = TrackSegment(listOf(point(0.0, eastMeters = 0.0, speedMps = 5f), point(1.0, eastMeters = 9.0, speedMps = 8f)))
        val fast = TrackSegment(listOf(point(9.0, eastMeters = 90.0, speedMps = 20f), point(10.0, eastMeters = 95.0, speedMps = 3f)))
        assertEquals(fast.points[0], StatsCalculator.fastestPoint(listOf(slow, fast)))

        // Without reported speeds, the end of the fastest stretch. The way between segments does not count.
        val first = TrackSegment(listOf(point(0.0, eastMeters = 0.0), point(1.0, eastMeters = 10.0), point(2.0, eastMeters = 15.0)))
        val second = TrackSegment(listOf(point(3.0, eastMeters = 900.0), point(4.0, eastMeters = 904.0)))
        assertEquals(first.points[1], StatsCalculator.fastestPoint(listOf(first, second)))

        assertEquals(null, StatsCalculator.fastestPoint(listOf(TrackSegment(listOf(point(0.0, eastMeters = 0.0, speedMps = 0f))))))
        assertEquals(null, StatsCalculator.fastestPoint(emptyList()))
    }
}
