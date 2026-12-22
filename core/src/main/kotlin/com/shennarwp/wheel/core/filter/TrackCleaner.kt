package com.shennarwp.wheel.core.filter

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TripAnomalies
import com.shennarwp.wheel.core.model.TripGap
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class CleanedTrack(
    val segments: List<TrackSegment>,
    val anomalies: TripAnomalies,
)

class TrackCleaner(private val config: GpsFilterConfig = GpsFilterConfig()) {
    fun clean(rawPoints: List<TrackPoint>, elevationWindow: Int = 5): CleanedTrack {
        var dropped = 0
        var mockRejected = 0
        val valid = ArrayList<TrackPoint>(rawPoints.size)

        for (point in rawPoints) {
            if (point.isMock && config.rejectMock) {
                mockRejected++
                dropped++
                continue
            }
            val accuracy = point.accuracyMeters
            if (accuracy != null && accuracy > config.accMaxMeters) {
                dropped++
                continue
            }
            val provider = point.provider?.lowercase(Locale.ROOT)
            if (provider != null && provider !in config.allowedProviders) {
                dropped++
                continue
            }
            if (valid.isNotEmpty() && point.timestampMs <= valid.last().timestampMs) {
                dropped++
                continue
            }
            valid.add(point)
        }

        val rawSegments = mutableListOf<MutableList<TrackPoint>>()
        val gaps = mutableListOf<TripGap>()
        var maxImpliedRejectedKmh = 0.0
        var index = 0

        while (index < valid.size) {
            val point = valid[index]
            val last = rawSegments.lastOrNull()?.lastOrNull()
            if (last == null) {
                rawSegments.add(mutableListOf(point))
                index++
                continue
            }

            val dt = PointMath.deltaSeconds(last, point)
            if (dt <= 0.0) {
                dropped++
                index++
                continue
            }

            val distance = PointMath.distanceMeters(last, point)
            val impliedMps = distance / dt
            val implausible = impliedMps > config.maxSpeedMps
            if (implausible) {
                maxImpliedRejectedKmh = max(maxImpliedRejectedKmh, impliedMps * 3.6)
            }

            if (dt > config.gapSeconds) {
                val next = valid.getOrNull(index + 1)
                val runLength = chainLength(valid, index)
                val nextAfterRun = valid.getOrNull(index + runLength)

                val isUncorroboratedSpike = next != null &&
                    runLength == 1 &&
                    PointMath.isPlausible(last, next, config.maxSpeedMps) &&
                    !PointMath.isPlausible(point, next, config.maxSpeedMps)

                if (isUncorroboratedSpike) {
                    dropped++
                    index++
                    continue
                }

                if (runLength < config.corroborationK &&
                    nextAfterRun != null &&
                    PointMath.isPlausible(last, nextAfterRun, config.maxSpeedMps)
                ) {
                    dropped += runLength
                    index += runLength
                    continue
                }

                if (implausible && runLength < config.corroborationK && nextAfterRun != null) {
                    dropped += runLength
                    index += runLength
                    continue
                }

                rawSegments.add(mutableListOf(point))
                gaps.add(TripGap(last.timestampMs, point.timestampMs, distance))
                index++
                continue
            }

            if (!implausible) {
                rawSegments.last().add(point)
                index++
                continue
            }

            val next = valid.getOrNull(index + 1)
            if (next != null && PointMath.isPlausible(last, next, config.maxSpeedMps)) {
                dropped++
                index++
                continue
            }

            val runLength = chainLength(valid, index)
            dropped += runLength
            index += runLength
        }

        val segments = rawSegments.map { segment ->
            TrackSegment(smoothElevations(segment, elevationWindow))
        }

        return CleanedTrack(
            segments = segments,
            anomalies = TripAnomalies(
                droppedOutliers = dropped,
                gaps = gaps,
                maxImpliedRejectedKmh = maxImpliedRejectedKmh.takeIf { it > 0.0 },
                mockRejected = mockRejected,
            ),
        )
    }

    private fun chainLength(points: List<TrackPoint>, startIndex: Int): Int {
        var length = 1
        var current = startIndex
        while (current + 1 < points.size &&
            PointMath.isPlausible(points[current], points[current + 1], config.maxSpeedMps)
        ) {
            length++
            current++
        }
        return length
    }

    private fun smoothElevations(points: List<TrackPoint>, window: Int): List<TrackPoint> {
        if (window <= 1 || points.isEmpty() || points.none { it.eleMeters != null }) return points
        val half = window / 2
        return points.mapIndexed { index, point ->
            if (point.eleMeters == null) {
                point
            } else {
                var sum = 0.0
                var count = 0
                for (position in max(0, index - half)..min(points.lastIndex, index + half)) {
                    val value = points[position].eleMeters ?: continue
                    sum += value
                    count++
                }
                point.copy(eleMeters = sum / count)
            }
        }
    }
}

fun List<TrackSegment>.totalDistanceMeters(): Double =
    sumOf { segment ->
        segment.points.zipWithNext { from, to -> Geodesic.distanceMeters(from.geoPoint, to.geoPoint) }.sum()
    }
