package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.filter.PointMath
import com.shennarwp.wheel.core.geo.CountryOutline
import com.shennarwp.wheel.core.geo.CountryPolygons
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import kotlin.math.cos
import kotlin.math.sin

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

    /** The codes of the countries within about [radiusKm] of a [point], its own first. */
    fun around(point: GeoPoint, radiusKm: Int): Set<String> = buildSet {
        fun add(lat: Double, lng: Double) = polygons.lookup(lat, lng)?.let { add(it) }
        add(point.lat, point.lng)
        val north = radiusKm / 111.2
        val east = north / cos(Math.toRadians(point.lat))
        for (ring in 1..4) {
            for (step in 0 until 16) {
                val angle = step * Math.PI / 8
                add(point.lat + north * ring / 4 * cos(angle), point.lng + east * ring / 4 * sin(angle))
            }
        }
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
