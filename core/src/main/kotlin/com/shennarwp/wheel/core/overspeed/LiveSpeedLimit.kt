package com.shennarwp.wheel.core.overspeed

import com.shennarwp.wheel.core.model.TrackPoint

/**
 * The speed limit while driving. A single fix can match a crossing or a parallel road, so a new limit has to be
 * confirmed by a second fix, and the last one stays for a few fixes without a match.
 */
class LiveSpeedLimit(private val index: RoadSpeedIndex) {
    private var shown: Int? = null
    private var candidate: Int? = null
    private var misses = 0

    fun update(point: TrackPoint): Int? {
        val speed = point.speedMetersPerSecond ?: 0f
        val bearing = point.bearingDegrees
        // Standing still, the direction is unknown and the limit can't have changed.
        if (speed < MIN_SPEED_MPS || bearing == null) return shown
        val found = index.nearestMaxSpeedKmh(point.geoPoint, MATCH_DISTANCE_METERS, bearing.toDouble())
        when (found) {
            null -> {
                candidate = null
                if (++misses >= MAX_MISSES) shown = null
            }
            shown -> {
                candidate = null
                misses = 0
            }
            candidate -> {
                shown = found
                candidate = null
                misses = 0
            }
            else -> candidate = found
        }
        return shown
    }

    private companion object {
        const val MIN_SPEED_MPS = 3f

        /** Tighter than for finished trips, because roads without a limit are missing from the data. */
        const val MATCH_DISTANCE_METERS = 15.0
        const val MAX_MISSES = 5
    }
}
