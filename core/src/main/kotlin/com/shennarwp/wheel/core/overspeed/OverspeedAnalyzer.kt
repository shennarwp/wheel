package com.shennarwp.wheel.core.overspeed

import com.shennarwp.wheel.core.filter.PointMath
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TripOverspeed

object OverspeedAnalyzer {
    fun analyze(
        segments: List<TrackSegment>,
        index: RoadSpeedIndex,
        maxDistanceMeters: Double = RoadSpeedIndex.DEFAULT_MATCH_DISTANCE_METERS,
    ): TripOverspeed {
        var overLimitSeconds = 0.0
        var overLimitDistanceMeters = 0.0
        var maxOverageKmh = 0.0
        var analyzedSeconds = 0.0
        var analyzedDistanceMeters = 0.0

        for (segment in segments) {
            val points = segment.points
            for (indexInSegment in 1 until points.size) {
                val from = points[indexInSegment - 1]
                val to = points[indexInSegment]
                val dt = PointMath.deltaSeconds(from, to)
                if (dt <= 0.0) continue
                val distance = PointMath.distanceMeters(from, to)
                val speedKmh = to.speedMetersPerSecond
                    ?.takeIf { it >= 0f }
                    ?.toDouble()
                    ?.times(3.6)
                    ?: distance / dt * 3.6
                val midpoint = GeoPoint(
                    lat = (from.lat + to.lat) / 2.0,
                    lng = (from.lng + to.lng) / 2.0,
                )
                val limit = index.nearestMaxSpeedKmh(midpoint, maxDistanceMeters) ?: continue
                analyzedSeconds += dt
                analyzedDistanceMeters += distance
                val overage = speedKmh - limit
                if (overage > 0.0) {
                    overLimitSeconds += dt
                    overLimitDistanceMeters += distance
                    if (overage > maxOverageKmh) maxOverageKmh = overage
                }
            }
        }

        return TripOverspeed(
            overLimitSeconds = overLimitSeconds,
            overLimitDistanceMeters = overLimitDistanceMeters,
            maxOverageKmh = maxOverageKmh,
            analyzedSeconds = analyzedSeconds,
            analyzedDistanceMeters = analyzedDistanceMeters,
        )
    }
}
