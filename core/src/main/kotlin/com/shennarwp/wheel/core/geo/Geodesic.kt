package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geodesic {
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    fun distanceMeters(from: GeoPoint, to: GeoPoint): Double =
        distanceMeters(from.lat, from.lng, to.lat, to.lng)

    fun distanceMeters(fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): Double {
        val lat1 = Math.toRadians(fromLat)
        val lat2 = Math.toRadians(toLat)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(toLng - fromLng)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** The direction at the start of the way, clockwise from north. */
    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Float {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLon = Math.toRadians(to.lng - from.lng)
        val east = sin(dLon) * cos(lat2)
        val north = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalDegrees(Math.toDegrees(atan2(east, north)).toFloat())
    }

    /** The point some [meters] away. It is exact enough for a few kilometres. */
    fun pointAt(from: GeoPoint, bearingDegrees: Float, meters: Double): GeoPoint {
        val direction = Math.toRadians(bearingDegrees.toDouble())
        val north = Math.toDegrees(meters * cos(direction) / EARTH_RADIUS_METERS)
        val east = Math.toDegrees(meters * sin(direction) / EARTH_RADIUS_METERS / cos(Math.toRadians(from.lat)))
        return GeoPoint(from.lat + north, from.lng + east)
    }

    /** The shorter turn between two directions, from -180 to 180 and clockwise if positive. */
    fun turnDegrees(from: Float, to: Float): Float = normalDegrees(to - from).let { if (it > 180f) it - 360f else it }

    /** The same direction from 0 up to 360. */
    fun normalDegrees(degrees: Float): Float = degrees.mod(360f)
}
