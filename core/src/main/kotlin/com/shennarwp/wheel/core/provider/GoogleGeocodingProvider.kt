package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.GeoPoint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.util.Locale

class GoogleGeocodingProvider(
    private val apiKey: String,
    private val endpointUrl: String = DEFAULT_ENDPOINT,
    private val transport: HttpTransport = UrlConnectionHttpTransport,
    private val extraHeaders: Map<String, String> = emptyMap(),
) : GeocodingProvider {
    init {
        require(apiKey.isNotBlank()) { "Geocoding API key is required" }
    }

    override suspend fun reverseGeocode(point: GeoPoint): ReverseGeocodeResult? {
        val lat = String.format(Locale.ROOT, "%.7f", point.lat)
        val lng = String.format(Locale.ROOT, "%.7f", point.lng)
        val result = request("latlng=$lat,$lng") ?: return null
        val address = result.formattedAddress.trim().takeIf { it.isNotEmpty() } ?: return null
        val country = result.addressComponents
            .firstOrNull { "country" in it.types }
            ?.shortName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return ReverseGeocodeResult(address = address, countryCode = country)
    }

    /** The place that best matches a postcode, a town or an address. A postcode alone is taken as a German one. */
    fun find(text: String): FoundPlace? {
        val result = request("address=${URLEncoder.encode(text, Charsets.UTF_8.name())}&region=de") ?: return null
        val location = result.geometry?.location ?: return null
        return FoundPlace(result.formattedAddress.trim().ifEmpty { text }, GeoPoint(location.lat, location.lng))
    }

    /** The first result, or null if there is none. */
    private fun request(query: String): GeocodingResult? {
        val key = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
        val url = "$endpointUrl?$query&language=en&key=$key"
        val headers = linkedMapOf("Accept" to "application/json")
        headers.putAll(extraHeaders)

        val response = try {
            transport.execute(HttpRequest(url, "GET", headers, null))
        } catch (error: Exception) {
            throw MapsProviderException("Geocoding API request failed", error)
        }
        if (response.statusCode !in 200..299) {
            throw MapsProviderException("Geocoding API HTTP ${response.statusCode}: ${response.body.take(200)}")
        }
        val parsed = try {
            providerJson.decodeFromString<GeocodingResponse>(response.body)
        } catch (error: Exception) {
            throw MapsProviderException("Invalid Geocoding API response", error)
        }
        return when (parsed.status) {
            "OK" -> parsed.results.firstOrNull()
            "ZERO_RESULTS" -> null
            else -> throw MapsProviderException(
                "Geocoding API error ${parsed.status}: ${parsed.errorMessage.orEmpty()}",
            )
        }
    }

    private companion object {
        const val DEFAULT_ENDPOINT = "https://maps.googleapis.com/maps/api/geocode/json"
        val providerJson = Json { ignoreUnknownKeys = true }
    }
}

/** A place that was looked up by its name. */
data class FoundPlace(val name: String, val point: GeoPoint)

@Serializable
private data class GeocodingResponse(
    val status: String = "",
    val results: List<GeocodingResult> = emptyList(),
    @SerialName("error_message")
    val errorMessage: String? = null,
)

@Serializable
private data class GeocodingResult(
    @SerialName("formatted_address")
    val formattedAddress: String = "",
    @SerialName("address_components")
    val addressComponents: List<GeocodingAddressComponent> = emptyList(),
    val geometry: GeocodingGeometry? = null,
)

@Serializable
private data class GeocodingGeometry(val location: GeocodingLocation? = null)

@Serializable
private data class GeocodingLocation(val lat: Double, val lng: Double)

@Serializable
private data class GeocodingAddressComponent(
    @SerialName("short_name")
    val shortName: String = "",
    @SerialName("long_name")
    val longName: String = "",
    val types: List<String> = emptyList(),
)
