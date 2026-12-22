package com.shennarwp.wheel.core.model

import kotlinx.serialization.Serializable

@Serializable
data class TrackPoint(
    val timestampMs: Long,
    val lat: Double,
    val lng: Double,
    val eleMeters: Double? = null,
    val speedMetersPerSecond: Float? = null,
    val bearingDegrees: Float? = null,
    val accuracyMeters: Float? = null,
    val speedAccuracyMps: Float? = null,
    val provider: String? = null,
    val isMock: Boolean = false,
    val elapsedRealtimeNanos: Long? = null,
) {
    val geoPoint: GeoPoint get() = GeoPoint(lat, lng)
}
