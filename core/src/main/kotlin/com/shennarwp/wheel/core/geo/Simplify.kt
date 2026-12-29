package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

private const val METERS_PER_DEGREE = 111_195.0

/** Leaves out the points that lie on a straight line between others, or less than [toleranceMeters] beside it (Douglas-Peucker). */
internal fun simplify(points: List<GeoPoint>, toleranceMeters: Double): List<GeoPoint> {
    if (points.size < 3) return points
    val metersPerLng = METERS_PER_DEGREE * cos(Math.toRadians(points.first().lat))
    val keeps = BooleanArray(points.size)
    keeps[0] = true
    keeps[points.lastIndex] = true
    val open = ArrayDeque(listOf(0 to points.lastIndex))
    while (open.isNotEmpty()) {
        val (first, last) = open.removeLast()
        val a = points[first]
        val dx = (points[last].lng - a.lng) * metersPerLng
        val dy = (points[last].lat - a.lat) * METERS_PER_DEGREE
        val length = hypot(dx, dy)
        var furthest = -1
        var distance = toleranceMeters
        for (index in first + 1 until last) {
            val x = (points[index].lng - a.lng) * metersPerLng
            val y = (points[index].lat - a.lat) * METERS_PER_DEGREE
            val away = if (length < 1.0) hypot(x, y) else abs(x * dy - y * dx) / length
            if (away > distance) {
                furthest = index
                distance = away
            }
        }
        if (furthest < 0) continue
        keeps[furthest] = true
        open += first to furthest
        open += furthest to last
    }
    return points.filterIndexed { index, _ -> keeps[index] }
}
