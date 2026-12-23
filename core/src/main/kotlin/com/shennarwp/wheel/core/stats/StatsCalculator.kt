package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.filter.PointMath
import com.shennarwp.wheel.core.model.SpeedBucketHistogram
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TripStats
import kotlin.math.max

object StatsCalculator {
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
                val speedKmh = speedMps * 3.6
                val bucketIndex = edges.indexOfFirst { speedKmh < it }.let { if (it < 0) edges.size else it }
                bucketSeconds[bucketIndex] += dt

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
        )
    }
}
