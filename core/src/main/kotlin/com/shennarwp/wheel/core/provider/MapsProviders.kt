package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.GeoPoint

data class EtaEstimate(
    val durationSeconds: Int,
    val distanceMeters: Double? = null,
    val source: String = GOOGLE_ROUTES_SOURCE,
)

data class ReverseGeocodeResult(
    val address: String,
    val countryCode: String?,
)

const val GOOGLE_ROUTES_SOURCE = "google-routes"

interface RoutingProvider {
    suspend fun estimateEta(
        origin: GeoPoint,
        destination: GeoPoint,
        departureUtcMs: Long,
    ): EtaEstimate?
}

interface GeocodingProvider {
    suspend fun reverseGeocode(point: GeoPoint): ReverseGeocodeResult?
}

class MapsProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)
