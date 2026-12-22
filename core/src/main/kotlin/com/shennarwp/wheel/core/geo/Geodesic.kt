package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.math.asin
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
}
