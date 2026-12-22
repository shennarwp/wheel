package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.storage.TimeFormat
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.math.ceil

class GoogleRoutesProvider(
    private val apiKey: String,
    private val endpointUrl: String = DEFAULT_ENDPOINT,
    private val transport: HttpTransport = UrlConnectionHttpTransport,
    private val extraHeaders: Map<String, String> = emptyMap(),
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) : RoutingProvider {
    init {
        require(apiKey.isNotBlank()) { "Routes API key is required" }
    }

    override suspend fun estimateEta(
        origin: GeoPoint,
        destination: GeoPoint,
        departureUtcMs: Long,
    ): EtaEstimate? {
        val departureTime = departureUtcMs
            .takeIf { it >= nowProvider() }
            ?.let { TimeFormat.formatUtc(it) }
        val body = buildJsonObject {
            putJsonObject("origin") {
                putJsonObject("location") {
                    putJsonObject("latLng") {
                        put("latitude", origin.lat)
                        put("longitude", origin.lng)
                    }
                }
            }
            putJsonObject("destination") {
                putJsonObject("location") {
                    putJsonObject("latLng") {
                        put("latitude", destination.lat)
                        put("longitude", destination.lng)
                    }
                }
            }
            put("travelMode", "DRIVE")
            put("routingPreference", "TRAFFIC_AWARE")
            put("units", "METRIC")
            put("languageCode", "en")
            if (departureTime != null) {
                put("departureTime", departureTime)
            }
        }.toString()

        val headers = linkedMapOf(
            "Content-Type" to "application/json",
            "Accept" to "application/json",
            "X-Goog-Api-Key" to apiKey,
            "X-Goog-FieldMask" to FIELD_MASK,
        )
        headers.putAll(extraHeaders)

        val response = try {
            transport.execute(HttpRequest(endpointUrl, "POST", headers, body))
        } catch (error: Exception) {
            throw MapsProviderException("Routes API request failed", error)
        }
        if (response.statusCode !in 200..299) {
            throw MapsProviderException("Routes API HTTP ${response.statusCode}: ${response.body.take(200)}")
        }
        val parsed = try {
            providerJson.decodeFromString<RoutesResponse>(response.body)
        } catch (error: Exception) {
            throw MapsProviderException("Invalid Routes API response", error)
        }
        val route = parsed.routes.firstOrNull() ?: return null
        val durationSeconds = parseDurationSeconds(route.duration) ?: return null
        return EtaEstimate(
            durationSeconds = durationSeconds,
            distanceMeters = route.distanceMeters?.toDouble(),
            source = GOOGLE_ROUTES_SOURCE,
        )
    }

    private fun parseDurationSeconds(value: String?): Int? {
        if (value.isNullOrBlank()) return null
        val number = value.trim().removeSuffix("s").toDoubleOrNull() ?: return null
        return ceil(number).toInt()
    }

    private companion object {
        const val DEFAULT_ENDPOINT = "https://routes.googleapis.com/directions/v2:computeRoutes"
        const val FIELD_MASK = "routes.duration,routes.distanceMeters"
        val providerJson = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private data class RoutesResponse(
    val routes: List<RouteResponse> = emptyList(),
)

@Serializable
private data class RouteResponse(
    val duration: String? = null,
    val distanceMeters: Int? = null,
)
