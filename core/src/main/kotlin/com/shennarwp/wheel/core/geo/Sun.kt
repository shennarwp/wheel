package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Position of the sun, accurate to well under a degree, after the Astronomical Almanac's low-precision formulas. */
object Sun {
    /** At sunset the upper edge of the sun is on the horizon, and the air bends its light by half a degree. */
    private const val SUNSET_DEGREES = -0.833
    private const val MS_PER_DAY = 86_400_000.0

    private const val MINUTES_PER_DAY = 1_440

    /** Days from 1 January 1970, 00:00 UTC, to 1 January 2000, 12:00 UTC. */
    private const val DAYS_TO_J2000 = 10_957.5

    fun isDown(utcMs: Long, position: GeoPoint): Boolean = elevationDegrees(utcMs, position) < SUNSET_DEGREES

    /** When the next sunrise or sunset is, to the minute. Null if there is none within a day, as in the polar summer. */
    fun nextTurn(utcMs: Long, position: GeoPoint): Long? {
        val isDown = isDown(utcMs, position)
        return (1..MINUTES_PER_DAY).asSequence().map { utcMs + it * 60_000L }.firstOrNull { isDown(it, position) != isDown }
    }

    fun elevationDegrees(utcMs: Long, position: GeoPoint): Double {
        val days = utcMs / MS_PER_DAY - DAYS_TO_J2000
        val anomaly = Math.toRadians(357.529 + 0.98560028 * days)
        val longitude = Math.toRadians(280.459 + 0.98564736 * days + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly))
        val tilt = Math.toRadians(23.439 - 0.00000036 * days)
        val rightAscension = atan2(cos(tilt) * sin(longitude), cos(longitude))
        val declination = asin(sin(tilt) * sin(longitude))
        val siderealTime = Math.toRadians(280.46061837 + 360.98564736629 * days + position.lng)
        val latitude = Math.toRadians(position.lat)
        return Math.toDegrees(
            asin(
                sin(latitude) * sin(declination) +
                    cos(latitude) * cos(declination) * cos(siderealTime - rightAscension),
            ),
        )
    }
}
