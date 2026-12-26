package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import java.time.Instant
import kotlin.test.assertEquals
import org.junit.Test

class DriveCalculatorTest {
    private var seconds = 0.0
    private var east = 0.0
    private val points = mutableListOf<TrackPoint>()

    private fun startAt(utc: String) {
        seconds = Instant.parse(utc).epochSecond.toDouble()
        points += point(seconds, east)
    }

    /** One point every five seconds, at 20 m/s or standing with a little drift. */
    private fun drive(minutes: Int) = repeat(minutes * 12) {
        seconds += 5
        east += 100
        points += point(seconds, east)
    }

    private fun stand(minutes: Int) = repeat(minutes * 12) {
        seconds += 5
        points += point(seconds, east + it % 3 * 5)
    }

    private fun compute() = DriveCalculator.compute(listOf(TrackSegment(points)))

    @Test
    fun countsOnlyTheWayAfterSunset() {
        // At 50 N, 8 E the sun sets at about 15:27 UTC on that day.
        startAt("2026-12-21T15:07:00Z")
        drive(60)
        val figures = compute()
        assertEquals(40 * 60.0, figures.nightSeconds, 120.0)
        assertEquals(40 * 1_200.0, figures.nightMeters, 2_400.0)
    }

    @Test
    fun daylightHasNoNight() {
        startAt("2026-06-21T10:00:00Z")
        drive(30)
        assertEquals(0.0, compute().nightMeters)
        assertEquals(0.0, compute().nightSeconds)
    }

    @Test
    fun aStopEndsADriveButALightDoesNot() {
        startAt("2026-06-21T10:00:00Z")
        drive(10)
        stand(2)
        drive(20)
        stand(15)
        drive(25)
        val figures = compute()
        assertEquals(32 * 60.0, figures.longestDriveSeconds, 15.0)
        assertEquals(30 * 1_200.0, figures.longestDriveMeters, 150.0)
    }

    @Test
    fun theLastDriveCanBeTheLongest() {
        startAt("2026-06-21T10:00:00Z")
        drive(10)
        stand(6)
        drive(40)
        stand(20)
        assertEquals(40 * 60.0, compute().longestDriveSeconds, 15.0)
    }

    @Test
    fun aGapIsAStopOnlyIfTheCarHardlyMoved() {
        startAt("2026-06-21T10:00:00Z")
        drive(10)
        // A long tunnel.
        seconds += 600
        east += 12_000
        val tunnel = points.size
        points += point(seconds, east)
        drive(10)
        val driven = DriveCalculator.compute(listOf(TrackSegment(points.take(tunnel)), TrackSegment(points.drop(tunnel))))
        assertEquals(30 * 60.0, driven.longestDriveSeconds, 1.0)
        assertEquals(20 * 1_200.0, driven.longestDriveMeters, 50.0)
        // Parked without a signal.
        seconds += 1_800
        east += 200
        points += point(seconds, east)
        drive(5)
        assertEquals(30 * 60.0, compute().longestDriveSeconds, 1.0)
    }

    @Test
    fun aCarThatNeverMovedHasNoDrive() {
        startAt("2026-06-21T10:00:00Z")
        stand(30)
        assertEquals(0.0, compute().longestDriveSeconds)
        assertEquals(0.0, DriveCalculator.compute(emptyList()).longestDriveSeconds)
    }

    @Test
    fun countsTheTimeStandingStill() {
        startAt("2026-06-21T10:00:00Z")
        drive(10)
        stand(2)
        drive(5)
        stand(1)
        points.replaceAll { it.copy(speedMetersPerSecond = 15f) }
        assertEquals(0.0, compute().standingSeconds)
        // The first two minutes after ten of driving, with the small speeds that GPS reports while standing.
        for (index in 121..144) points[index] = points[index].copy(speedMetersPerSecond = 0.3f)
        assertEquals(120.0, compute().standingSeconds!!, 0.1)
    }

    @Test
    fun tellsStandingFromPositionsAlone() {
        var x = 0.0
        val track = List(300) { second ->
            if (second !in 100 until 200) x += 12.0
            point(1_800_000_000.0 + second, x + second % 2)
        }
        assertEquals(100.0, DriveCalculator.compute(listOf(TrackSegment(track))).standingSeconds!!, 8.0)
    }
}
