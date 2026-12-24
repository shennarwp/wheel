package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.TrackPoint

/**
 * The track of a running recording. Each segment consists of stretches, of which only the last one still grows, so that
 * a map has little to redraw for a new point. A stretch starts at the last point of the one before it.
 */
class LiveTrack(val segments: List<List<List<TrackPoint>>>, val meters: Double) {
    val first: TrackPoint? get() = segments.firstOrNull()?.firstOrNull()?.firstOrNull()
    val latest: TrackPoint? get() = segments.lastOrNull()?.lastOrNull()?.lastOrNull()

    /** The latest known direction in the current segment. */
    val bearingDegrees: Float?
        get() = segments.lastOrNull()?.asReversed()?.firstNotNullOfOrNull { stretch ->
            stretch.lastOrNull { it.bearingDegrees != null }?.bearingDegrees
        }

    companion object {
        val EMPTY = LiveTrack(emptyList(), 0.0)
    }
}

/** Collects the points of a [LiveTrack]. What one point costs does not depend on the length of the trip. */
internal class LiveTrackBuilder(private val stretchPoints: Int = 100) {
    private class Segment {
        val finished = mutableListOf<List<TrackPoint>>()
        val growing = mutableListOf<TrackPoint>()
    }

    private val segments = mutableListOf<Segment>()
    private var meters = 0.0

    fun startSegment() {
        segments += Segment()
    }

    fun add(point: TrackPoint) {
        if (segments.isEmpty()) startSegment()
        val segment = segments.last()
        segment.growing.lastOrNull()?.let { meters += Geodesic.distanceMeters(it.geoPoint, point.geoPoint) }
        segment.growing += point
        if (segment.growing.size >= stretchPoints) {
            segment.finished += segment.growing.toList()
            segment.growing.clear()
            segment.growing += point
        }
    }

    fun build() = LiveTrack(segments.map { it.finished + listOf(it.growing.toList()) }, meters)
}
