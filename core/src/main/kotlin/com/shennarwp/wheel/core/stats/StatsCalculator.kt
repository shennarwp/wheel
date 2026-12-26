package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.filter.PointMath
import com.shennarwp.wheel.core.model.SpeedBucketHistogram
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TripStats
import kotlin.math.max

/** The next [steps] lines between points of a segment, driven at speeds in the same [range]. */
data class SpeedRun(val range: Int, val steps: Int)

object StatsCalculator {
    /**
     * Splits [segment] by speed, with the ranges between [thresholdsKmh] counted from the slowest.
     * Steps without a speed join the ones before them. Empty if the segment has no speeds at all.
     */
    fun speedRuns(segment: TrackSegment, thresholdsKmh: List<Double>): List<SpeedRun> {
        val ranges = segment.points.zipWithNext { from, to -> speedKmh(from, to)?.let { rangeOf(it, thresholdsKmh) } }
        var range = ranges.firstNotNullOfOrNull { it } ?: return emptyList()
        val runs = mutableListOf<SpeedRun>()
        for (next in ranges) {
            range = next ?: range
            val last = runs.lastOrNull()
            if (last?.range == range) runs[runs.lastIndex] = last.copy(steps = last.steps + 1) else runs += SpeedRun(range, 1)
        }
        return runs
    }

    /** The speed reported at [to], or else the one needed to get there. */
    private fun speedKmh(from: TrackPoint, to: TrackPoint): Double? {
        val seconds = PointMath.deltaSeconds(from, to)
        val mps = to.reportedMps ?: if (seconds > 0.0) PointMath.distanceMeters(from, to) / seconds else return null
        return mps * 3.6
    }

    private fun rangeOf(speedKmh: Double, thresholdsKmh: List<Double>): Int =
        thresholdsKmh.indexOfFirst { speedKmh < it }.let { if (it < 0) thresholdsKmh.size else it }

    /** Where [TripStats.maxSpeedKmh] was reached, or null if the car never moved. */
    fun fastestPoint(segments: List<TrackSegment>): TrackPoint? {
        val points = segments.flatMap { it.points }
        if (points.any { it.reportedMps != null }) {
            return points.maxBy { it.reportedMps ?: -1.0 }.takeIf { (it.reportedMps ?: 0.0) > 0.0 }
        }
        return segments.flatMap { it.points.zipWithNext() }
            .filter { (from, to) -> PointMath.deltaSeconds(from, to) > 0.0 && PointMath.distanceMeters(from, to) > 0.0 }
            .maxByOrNull { (from, to) -> PointMath.distanceMeters(from, to) / PointMath.deltaSeconds(from, to) }
            ?.second
    }

    private val TrackPoint.reportedMps: Double? get() = speedMetersPerSecond?.toDouble()?.takeIf { it >= 0.0 }

    fun compute(
        segments: List<TrackSegment>,
        thresholds: SpeedThresholds = SpeedThresholds(),
    ): TripStats {
        val edges = thresholds.thresholdsKmh.filter { it > 0.0 }.distinct().sorted()
        val bucketSeconds = DoubleArray(edges.size + 1)

        var distanceMeters = 0.0
        var durationSeconds = 0.0
        var elevationGain = 0.0
        var elevationLoss = 0.0
        var maxReportedMps: Double? = null
        var maxDerivedMps = 0.0
        var pointCount = 0

        for (segment in segments) {
            val points = segment.points
            pointCount += points.size

            for (point in points) {
                val speed = point.speedMetersPerSecond?.toDouble()
                if (speed != null && speed >= 0.0) {
                    maxReportedMps = max(maxReportedMps ?: 0.0, speed)
                }
            }

            for (index in 1 until points.size) {
                val from = points[index - 1]
                val to = points[index]
                val dt = PointMath.deltaSeconds(from, to)
                if (dt <= 0.0) continue
                val segmentDistance = PointMath.distanceMeters(from, to)
                distanceMeters += segmentDistance
                durationSeconds += dt

                val derivedMps = segmentDistance / dt
                maxDerivedMps = max(maxDerivedMps, derivedMps)
                val speedMps = to.speedMetersPerSecond?.takeIf { it >= 0f }?.toDouble() ?: derivedMps
                bucketSeconds[rangeOf(speedMps * 3.6, edges)] += dt

                val fromEle = from.eleMeters
                val toEle = to.eleMeters
                if (fromEle != null && toEle != null) {
                    val delta = toEle - fromEle
                    if (delta > 0.0) elevationGain += delta else elevationLoss -= delta
                }
            }
        }

        val maxMps = maxReportedMps ?: maxDerivedMps
        val avgSpeedKmh = if (durationSeconds > 0.0) distanceMeters / durationSeconds * 3.6 else 0.0

        return TripStats(
            distanceMeters = distanceMeters,
            durationSeconds = durationSeconds,
            avgSpeedKmh = avgSpeedKmh,
            maxSpeedKmh = maxMps * 3.6,
            elevationGainMeters = elevationGain,
            elevationLossMeters = elevationLoss,
            timeInSpeedBuckets = SpeedBucketHistogram(
                thresholdsKmh = edges,
                seconds = bucketSeconds.toList(),
            ),
            pointCount = pointCount,
            segmentCount = segments.size,
            drive = DriveCalculator.compute(segments),
        )
    }
}
