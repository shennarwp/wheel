package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.provider.GeocodingProvider
import com.shennarwp.wheel.core.provider.ReverseGeocodeResult
import com.shennarwp.wheel.core.provider.RoutingProvider

class TripEnricher(
    private val routingProvider: RoutingProvider? = null,
    private val geocodingProvider: GeocodingProvider? = null,
) {
    suspend fun enrich(trip: Trip): Trip {
        val points = trip.allPoints
        val start = points.firstOrNull() ?: return trip
        val end = points.lastOrNull() ?: return trip
        val geocoder = geocodingProvider
        val router = routingProvider
        var updated = trip

        if (updated.startAddress == null && geocoder != null) {
            val result = runCatching { geocoder.reverseGeocode(start.geoPoint) }.getOrNull()
            if (result != null) {
                updated = updated.copy(
                    startAddress = result.address,
                    countries = (updated.countries + listOfNotNull(result.countryCode)).distinct(),
                )
            }
        }

        if (updated.endAddress == null && geocoder != null) {
            val samePoint = Geodesic.distanceMeters(start.geoPoint, end.geoPoint) < 25.0
            val result = if (samePoint && updated.startAddress != null) {
                ReverseGeocodeResult(address = updated.startAddress, countryCode = null)
            } else {
                runCatching { geocoder.reverseGeocode(end.geoPoint) }.getOrNull()
            }
            if (result != null) {
                updated = updated.copy(
                    endAddress = result.address,
                    countries = (updated.countries + listOfNotNull(result.countryCode)).distinct(),
                )
            }
        }

        if (updated.etaSeconds == null && router != null) {
            val eta = runCatching {
                router.estimateEta(start.geoPoint, end.geoPoint, updated.startUtcMs)
            }.getOrNull()
            if (eta != null) {
                updated = updated.copy(
                    etaSeconds = eta.durationSeconds,
                    etaSource = eta.source,
                )
            }
        }

        return updated
    }
}
