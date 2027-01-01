package com.shennarwp.wheel.ui.components

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment

/** A route that draws itself on a map. It has fewer points than the trip, since the map gets its line again for every step. */
internal class GrowingRoute(segments: List<TrackSegment>) {
    private val lines: List<List<TrackPoint>> = run {
        val step = segments.sumOf { segment -> segment.points.zipWithNext { a, b -> Geodesic.distanceMeters(a.geoPoint, b.geoPoint) }.sum() } / STEPS
        segments.map { segment ->
            var left = 0.0
            segment.points.filterIndexed { index, point ->
                if (index == 0 || index == segment.points.lastIndex) return@filterIndexed true
                left -= Geodesic.distanceMeters(segment.points[index - 1].geoPoint, point.geoPoint)
                (left <= 0.0).also { if (it) left += step }
            }
        }
    }
    private val count = lines.sumOf { it.size }

    /** The first [part] of the route, from 0 to 1. */
    fun upTo(part: Float): List<TrackSegment> {
        var rest = (count * part).toInt()
        return lines.mapNotNull { line ->
            val shown = line.take(rest)
            rest -= shown.size
            if (shown.size < 2) null else TrackSegment(shown)
        }
    }

    private companion object {
        const val STEPS = 240
    }
}
