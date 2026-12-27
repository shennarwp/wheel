package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripAnomalies
import com.shennarwp.wheel.core.stats.StatsCalculator

/**
 * Cuts and joins finished trips. Figures are computed again, and what has to be looked up for the new route
 * (addresses that moved, ETA, countries, speed limits, weather) is left empty for the next lookup.
 */
object TripEditor {
    private const val STOP_RADIUS_METERS = 50.0

    /** The part of [trip] between two times, or null if that leaves no route. */
    fun trim(trip: Trip, fromMs: Long, toMs: Long, thresholds: SpeedThresholds): Trip? {
        val segments = trip.segments.cut(fromMs, toMs)
        val points = segments.flatMap { it.points }
        if (points.isEmpty()) return null
        val keepsStart = points.first() == trip.startPoint
        val keepsEnd = points.last() == trip.endPoint
        return trip.copy(
            startUtcMs = if (keepsStart) trip.startUtcMs else points.first().timestampMs,
            startAddress = trip.startAddress.takeIf { keepsStart },
            endAddress = trip.endAddress.takeIf { keepsEnd },
            anomalies = trip.anomalies.copy(
                gaps = trip.anomalies.gaps.filter { it.fromUtcMs >= fromMs && it.toUtcMs <= toMs },
            ),
        ).withRoute(segments, thresholds)
    }

    /** Two trips that meet at [atMs]. The first keeps the id. Null if either would have no route. */
    fun split(trip: Trip, atMs: Long, secondId: String, thresholds: SpeedThresholds): Pair<Trip, Trip>? {
        // Both parts share the point of the cut, so that no distance is lost.
        val cut = trip.allPoints.lastOrNull { it.timestampMs <= atMs }?.timestampMs ?: return null
        val first = trim(trip, Long.MIN_VALUE, cut, thresholds) ?: return null
        val second = trim(trip, cut, Long.MAX_VALUE, thresholds) ?: return null
        val gapsOnly = TripAnomalies(gaps = second.anomalies.gaps)
        return first to second.copy(id = secondId, anomalies = gapsOnly)
    }

    fun canJoin(first: Trip, second: Trip): Boolean {
        val end = first.endPoint ?: return false
        val start = second.startPoint ?: return false
        return start.timestampMs >= end.timestampMs
    }

    /** One trip from two that follow each other. The way between them is unknown and stays out of the distance. */
    fun join(first: Trip, second: Trip, thresholds: SpeedThresholds): Trip? {
        if (!canJoin(first, second)) return null
        return first.copy(
            title = first.title.ifBlank { second.title },
            notes = listOf(first.notes, second.notes).filter { it.isNotBlank() }.distinct().joinToString("\n"),
            tags = (first.tags + second.tags).distinct(),
            vehicleId = first.vehicleId ?: second.vehicleId,
            endAddress = second.endAddress,
            isStarred = first.isStarred || second.isStarred,
            anomalies = TripAnomalies(
                droppedOutliers = first.anomalies.droppedOutliers + second.anomalies.droppedOutliers,
                gaps = first.anomalies.gaps + second.anomalies.gaps,
                maxImpliedRejectedKmh = listOfNotNull(
                    first.anomalies.maxImpliedRejectedKmh,
                    second.anomalies.maxImpliedRejectedKmh,
                ).maxOrNull(),
                mockRejected = first.anomalies.mockRejected + second.anomalies.mockRejected,
            ),
        ).withRoute(first.segments + second.segments, thresholds)
    }

    /** The middle of the longest stop on the way, where a trip is most likely to be split. */
    fun longestStop(trip: Trip): Long? {
        val points = trip.allPoints
        var best: Pair<TrackPoint, TrackPoint>? = null
        var start = 0
        for (end in points.indices) {
            while (Geodesic.distanceMeters(points[start].geoPoint, points[end].geoPoint) > STOP_RADIUS_METERS) start++
            // Standing at the start or the end of the trip is not a stop on the way.
            if (start == 0 || Geodesic.distanceMeters(points[end].geoPoint, points.last().geoPoint) <= STOP_RADIUS_METERS) continue
            val length = points[end].timestampMs - points[start].timestampMs
            if (length > (best?.let { it.second.timestampMs - it.first.timestampMs } ?: 0L)) best = points[start] to points[end]
        }
        return best?.let { (from, to) -> (from.timestampMs + to.timestampMs) / 2 }
    }

    private fun List<TrackSegment>.cut(fromMs: Long, toMs: Long) =
        map { segment -> TrackSegment(segment.points.filter { it.timestampMs in fromMs..toMs }) }.filter { it.points.size >= 2 }

    private fun Trip.withRoute(segments: List<TrackSegment>, thresholds: SpeedThresholds) = copy(
        segments = segments,
        stats = StatsCalculator.compute(segments, thresholds),
        etaSeconds = null,
        etaSource = null,
        countries = emptyList(),
        overspeed = null,
        weather = null,
        rawPoints = null,
        trackHash = null,
    )
}
