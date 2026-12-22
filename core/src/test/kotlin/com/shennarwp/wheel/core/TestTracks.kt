package com.shennarwp.wheel.core

import com.shennarwp.wheel.core.model.TrackPoint
import kotlin.math.cos

object TestTracks {
    private const val BASE_LAT = 50.0
    private const val BASE_LNG = 8.0
    private const val METERS_PER_DEG_LAT = 111_320.0
    private val metersPerDegLng = METERS_PER_DEG_LAT * cos(Math.toRadians(BASE_LAT))

    fun point(
        timeSeconds: Double,
        eastMeters: Double = 0.0,
        northMeters: Double = 0.0,
        eleMeters: Double? = null,
        speedMps: Float? = null,
        bearingDegrees: Float? = null,
        accuracyMeters: Float? = 5f,
        speedAccuracyMps: Float? = null,
        provider: String? = "gps",
        isMock: Boolean = false,
        elapsedRealtimeNanos: Long? = null,
    ): TrackPoint = TrackPoint(
        timestampMs = (timeSeconds * 1000.0).toLong(),
        lat = BASE_LAT + northMeters / METERS_PER_DEG_LAT,
        lng = BASE_LNG + eastMeters / metersPerDegLng,
        eleMeters = eleMeters,
        speedMetersPerSecond = speedMps,
        bearingDegrees = bearingDegrees,
        accuracyMeters = accuracyMeters,
        speedAccuracyMps = speedAccuracyMps,
        provider = provider,
        isMock = isMock,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
    )
}
