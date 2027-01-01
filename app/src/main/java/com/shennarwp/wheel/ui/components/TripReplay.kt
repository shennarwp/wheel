package com.shennarwp.wheel.ui.components

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.Trip

data class ReplayPoint(
    val point: TrackPoint,
    val segmentIndex: Int,
    val replaySeconds: Double,
    val realSeconds: Double,
    /** Distance driven up to here. */
    val meters: Double,
)

data class ReplayFrame(
    val lat: Double,
    val lng: Double,
    val realSeconds: Double,
    val speedKmh: Double?,
    val meters: Double,
    val accuracyMeters: Double?,
)

fun buildReplayTimeline(trip: Trip): List<ReplayPoint> {
    val timeline = mutableListOf<ReplayPoint>()
    val startUtcMs = trip.startUtcMs
    var segmentIndex = 0
    var accumulatedReplay = 0.0
    var meters = 0.0
    for (segment in trip.segments) {
        val points = segment.points
        if (points.isEmpty()) continue
        var previousReal: Double? = null
        var previous: TrackPoint? = null
        for (point in points) {
            val real = ((point.timestampMs - startUtcMs) / 1000.0).coerceAtLeast(0.0)
            val delta = if (previousReal != null) (real - previousReal).coerceAtLeast(0.0) else 0.0
            val replay = accumulatedReplay + delta
            previous?.let { meters += Geodesic.distanceMeters(it.geoPoint, point.geoPoint) }
            previous = point
            timeline.add(
                ReplayPoint(
                    point = point,
                    segmentIndex = segmentIndex,
                    replaySeconds = replay,
                    realSeconds = real,
                    meters = meters,
                ),
            )
            accumulatedReplay = replay
            previousReal = real
        }
        segmentIndex++
    }
    return timeline
}

fun replayFrameAt(timeline: List<ReplayPoint>, replaySeconds: Double): ReplayFrame? {
    if (timeline.isEmpty()) return null
    val target = replaySeconds.coerceAtLeast(0.0)
    var low = 0
    var high = timeline.size
    while (low < high) {
        val middle = (low + high) / 2
        if (timeline[middle].replaySeconds <= target) {
            low = middle + 1
        } else {
            high = middle
        }
    }
    val index = (low - 1).coerceAtLeast(0)
    val a = timeline[index]
    val b = timeline.getOrNull(index + 1)
    if (b == null || b.segmentIndex != a.segmentIndex || b.replaySeconds <= a.replaySeconds) {
        return ReplayFrame(
            lat = a.point.lat,
            lng = a.point.lng,
            realSeconds = a.realSeconds,
            speedKmh = speedKmh(a.point),
            meters = a.meters,
            accuracyMeters = a.point.accuracyMeters?.toDouble(),
        )
    }
    val fraction = ((target - a.replaySeconds) / (b.replaySeconds - a.replaySeconds)).coerceIn(0.0, 1.0)
    return ReplayFrame(
        lat = a.point.lat + (b.point.lat - a.point.lat) * fraction,
        lng = a.point.lng + (b.point.lng - a.point.lng) * fraction,
        realSeconds = a.realSeconds + (b.realSeconds - a.realSeconds) * fraction,
        speedKmh = speedKmh(b.point) ?: speedKmh(a.point),
        meters = a.meters + (b.meters - a.meters) * fraction,
        accuracyMeters = a.point.accuracyMeters?.toDouble(),
    )
}

/** When the replay is at the point of the trip that is [realSeconds] after its start. */
fun replaySecondsAt(timeline: List<ReplayPoint>, realSeconds: Double): Double {
    val index = timeline.binarySearchBy(realSeconds) { it.realSeconds }
    if (index >= 0) return timeline[index].replaySeconds
    val next = timeline.getOrNull(-index - 1) ?: return timeline.lastOrNull()?.replaySeconds ?: 0.0
    // The replay skips a pause, which has no time of its own.
    return (next.replaySeconds - (next.realSeconds - realSeconds)).coerceAtLeast(timeline.getOrNull(-index - 2)?.replaySeconds ?: 0.0)
}

/** The direction of the route from [replaySeconds] to a point about [meters] ahead, or where it ends, from one behind. Null if the car did not move there. */
fun replayHeadingAt(timeline: List<ReplayPoint>, replaySeconds: Double, meters: Double): Float? {
    val here = replayFrameAt(timeline, replaySeconds) ?: return null
    val from = GeoPoint(here.lat, here.lng)
    fun pointAt(meters: Double): GeoPoint {
        val index = timeline.binarySearchBy(meters) { it.meters }.let { if (it < 0) -it - 1 else it }
        return timeline[index.coerceAtMost(timeline.lastIndex)].point.geoPoint
    }
    fun isFar(point: GeoPoint) = Geodesic.distanceMeters(from, point) >= 8.0
    val ahead = pointAt(here.meters + meters)
    if (isFar(ahead)) return Geodesic.bearingDegrees(from, ahead)
    val behind = pointAt(here.meters - meters)
    return if (isFar(behind)) Geodesic.bearingDegrees(behind, from) else null
}

private fun speedKmh(point: TrackPoint): Double? =
    point.speedMetersPerSecond?.takeIf { it >= 0f }?.toDouble()?.times(3.6)
