package com.shennarwp.wheel.core.filter

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.TrackPoint

internal object PointMath {
    fun deltaSeconds(from: TrackPoint, to: TrackPoint): Double {
        val fromElapsed = from.elapsedRealtimeNanos
        val toElapsed = to.elapsedRealtimeNanos
        if (fromElapsed != null && toElapsed != null) {
            return (toElapsed - fromElapsed) / 1_000_000_000.0
        }
        return (to.timestampMs - from.timestampMs) / 1000.0
    }

    fun distanceMeters(from: TrackPoint, to: TrackPoint): Double =
        Geodesic.distanceMeters(from.geoPoint, to.geoPoint)

    fun impliedSpeedMps(from: TrackPoint, to: TrackPoint): Double {
        val dt = deltaSeconds(from, to)
        if (dt <= 0.0) return Double.POSITIVE_INFINITY
        return distanceMeters(from, to) / dt
    }

    fun isPlausible(from: TrackPoint, to: TrackPoint, maxSpeedMps: Double): Boolean {
        val dt = deltaSeconds(from, to)
        if (dt <= 0.0) return false
        return distanceMeters(from, to) / dt <= maxSpeedMps
    }
}
