package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.provider.GeocodingProvider
import com.shennarwp.wheel.core.provider.ReverseGeocodeResult
import com.shennarwp.wheel.core.provider.RoutingProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

/** Looks up addresses and the ETA of trips. All requests for one trip together take no longer than [limitMs]. */
class TripEnricher(
    private val routingProvider: RoutingProvider? = null,
    private val geocodingProvider: GeocodingProvider? = null,
    private val limitMs: Long = 60_000,
) {
    // Requests block their thread and can't be interrupted. Here, one that hangs is left behind.
    private val requests = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** [trip] with everything that was found in time. */
    suspend fun enrich(trip: Trip): Trip {
        val startedAt = System.nanoTime()
        suspend fun <T> inTime(request: suspend () -> T?): T? {
            val left = limitMs - (System.nanoTime() - startedAt) / 1_000_000
            return withTimeoutOrNull(left) { requests.async { runCatching { request() }.getOrNull() }.await() }
        }

        val points = trip.allPoints
        val start = points.firstOrNull() ?: return trip
        val end = points.lastOrNull() ?: return trip
        val geocoder = geocodingProvider
        val router = routingProvider
        var updated = trip

        if (updated.startAddress == null && geocoder != null) {
            val result = inTime { geocoder.reverseGeocode(start.geoPoint) }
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
                inTime { geocoder.reverseGeocode(end.geoPoint) }
            }
            if (result != null) {
                updated = updated.copy(
                    endAddress = result.address,
                    countries = (updated.countries + listOfNotNull(result.countryCode)).distinct(),
                )
            }
        }

        if (updated.etaSeconds == null && router != null) {
            val eta = inTime { router.estimateEta(start.geoPoint, end.geoPoint, trip.startUtcMs) }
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
