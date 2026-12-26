package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.math.roundToInt

/** Lines as short text: the steps between points in units of about a meter, to the base of 36. */
internal object LineCodec {
    private const val UNITS_PER_DEGREE = 1e5
    private const val BASE = 36

    fun encode(lines: List<List<GeoPoint>>): String = lines.joinToString(";") { line ->
        var lat = 0
        var lng = 0
        line.joinToString(" ") { point ->
            val nextLat = (point.lat * UNITS_PER_DEGREE).roundToInt()
            val nextLng = (point.lng * UNITS_PER_DEGREE).roundToInt()
            val step = "${(nextLat - lat).toString(BASE)},${(nextLng - lng).toString(BASE)}"
            lat = nextLat
            lng = nextLng
            step
        }
    }

    fun decode(text: String): List<List<GeoPoint>> = if (text.isEmpty()) emptyList() else text.split(';').map { line ->
        var lat = 0
        var lng = 0
        line.split(' ').map { step ->
            lat += step.substringBefore(',').toInt(BASE)
            lng += step.substringAfter(',').toInt(BASE)
            GeoPoint(lat / UNITS_PER_DEGREE, lng / UNITS_PER_DEGREE)
        }
    }
}
