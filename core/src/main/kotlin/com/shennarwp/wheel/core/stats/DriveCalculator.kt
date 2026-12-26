package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.filter.PointMath
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.DriveFigures
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import kotlin.math.abs

object DriveCalculator {
    /** A car that stays within [STOP_RADIUS_METERS] for this long has stopped. Shorter waits are lights and queues. */
    private const val STOP_MS = 5 * 60_000L
    private const val STOP_RADIUS_METERS = 50.0

    /** Without any points in between, a car that got no faster than on foot has stood somewhere. */
    private const val WALKING_METERS_PER_SECOND = 1.4

    /** A car slower than this stands. GPS rarely says exactly zero. */
    private const val STANDING_METERS_PER_SECOND = 0.8

    /** Positions closer together than this are too uncertain to tell a speed from. */
    private const val SPEED_SECONDS = 5.0

    /** The sun moves a quarter of a degree in this time. */
    private const val SUN_STEP_MS = 60_000L

    fun compute(segments: List<TrackSegment>): DriveFigures {
        val night = night(segments)
        val drive = longestDrive(segments)
        return DriveFigures(
            nightMeters = night.meters,
            nightSeconds = night.seconds,
            longestDriveMeters = drive.meters,
            longestDriveSeconds = drive.seconds,
            standingSeconds = segments.sumOf(::standingSeconds),
        )
    }

    private class Stretch(val meters: Double, val seconds: Double)

    private fun night(segments: List<TrackSegment>): Stretch {
        var meters = 0.0
        var seconds = 0.0
        var checkedMs: Long? = null
        var isDark = false
        for (segment in segments) {
            for ((from, to) in segment.points.zipWithNext()) {
                val duration = PointMath.deltaSeconds(from, to)
                if (duration <= 0.0) continue
                if (checkedMs == null || abs(from.timestampMs - checkedMs) >= SUN_STEP_MS) {
                    checkedMs = from.timestampMs
                    isDark = Sun.isDown(from.timestampMs, from.geoPoint)
                }
                if (isDark) {
                    meters += PointMath.distanceMeters(from, to)
                    seconds += duration
                }
            }
        }
        return Stretch(meters, seconds)
    }

    private fun standingSeconds(segment: TrackSegment): Double {
        val points = segment.points
        var seconds = 0.0
        // The latest point that is at least SPEED_SECONDS before the current one.
        var earlier = 0
        for (index in 1..points.lastIndex) {
            val point = points[index]
            val duration = PointMath.deltaSeconds(points[index - 1], point)
            if (duration <= 0.0) continue
            while (earlier + 1 < index && PointMath.deltaSeconds(points[earlier + 1], point) >= SPEED_SECONDS) earlier++
            val speed = point.speedMetersPerSecond?.toDouble()?.takeIf { it >= 0.0 } ?: PointMath.impliedSpeedMps(points[earlier], point)
            if (speed < STANDING_METERS_PER_SECOND) seconds += duration
        }
        return seconds
    }

    /** The longest time between two stops. Lights, queues and gaps in the route on the way don't end it. */
    private fun longestDrive(segments: List<TrackSegment>): Stretch {
        val points = ArrayList<TrackPoint>()
        // The distance up to each point, without the unknown way between segments, as in the distance of a trip.
        val meters = ArrayList<Double>()
        for (segment in segments) {
            segment.points.forEachIndexed { index, point ->
                val previous = if (index > 0) segment.points[index - 1] else null
                val step = if (previous != null && PointMath.deltaSeconds(previous, point) > 0.0) PointMath.distanceMeters(previous, point) else 0.0
                points += point
                meters += (meters.lastOrNull() ?: 0.0) + step
            }
        }
        var longest = Stretch(0.0, 0.0)
        var start = 0
        fun endAt(index: Int) {
            val seconds = (points[index].timestampMs - points[start].timestampMs) / 1_000.0
            if (seconds > longest.seconds) longest = Stretch(meters[index] - meters[start], seconds)
        }

        var isStanding = false
        // The earliest point from which on the car has stayed near the current one.
        var near = 0
        for (index in 1..points.lastIndex) {
            val point = points[index]
            val previous = points[index - 1]
            val gapMs = point.timestampMs - previous.timestampMs
            if (gapMs >= STOP_MS && Geodesic.distanceMeters(previous.geoPoint, point.geoPoint) < gapMs / 1_000.0 * WALKING_METERS_PER_SECOND) {
                if (!isStanding) endAt(index - 1)
                start = index
                near = index
                isStanding = false
                continue
            }
            while (Geodesic.distanceMeters(points[near].geoPoint, point.geoPoint) > STOP_RADIUS_METERS) near++
            val stands = point.timestampMs - points[near].timestampMs >= STOP_MS
            if (stands) {
                if (!isStanding) endAt(near)
                start = index
            }
            isStanding = stands
        }
        if (points.isNotEmpty() && !isStanding) endAt(points.lastIndex)
        return longest
    }
}
