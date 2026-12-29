package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.filter.PointMath
import com.shennarwp.wheel.core.geo.CountryOutline
import com.shennarwp.wheel.core.geo.CountryPolygons
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment

class CountryDetector(
    private val polygons: CountryPolygons,
    private val minSustainedPoints: Int = 3,
) {
    init {
        require(minSustainedPoints >= 1) { "minSustainedPoints must be at least 1" }
    }

    fun detect(segments: List<TrackSegment>): List<String> {
        val present = linkedSetOf<String>()
        for (segment in segments) {
            var currentCode: String? = null
            var runLength = 0
            for (point in segment.points) {
                val code = polygons.lookup(point.lat, point.lng)
                if (code != null && code == currentCode) {
                    runLength++
                } else {
                    currentCode = code
                    runLength = if (code != null) 1 else 0
                }
                if (currentCode != null && runLength >= minSustainedPoints) {
                    present.add(currentCode)
                }
            }
        }
        return present.toList()
    }

    /** The country with this [code], to draw on a map. */
    fun outline(code: String): CountryOutline? = polygons.outline(code)

    /** The points of all [routes] in the country with the longest distance driven. Empty outside of known countries. */
    fun pointsWhereMostDriven(routes: List<List<TrackSegment>>): List<TrackPoint> {
        val points = mutableMapOf<String, MutableList<TrackPoint>>()
        val meters = mutableMapOf<String, Double>()
        for (segment in routes.flatten()) {
            segment.points.forEachIndexed { index, point ->
                val code = polygons.lookup(point.lat, point.lng) ?: return@forEachIndexed
                points.getOrPut(code) { mutableListOf() } += point
                val distance = if (index == 0) 0.0 else PointMath.distanceMeters(segment.points[index - 1], point)
                meters[code] = (meters[code] ?: 0.0) + distance
            }
        }
        return meters.maxByOrNull { it.value }?.let { points[it.key] }.orEmpty()
    }
}
