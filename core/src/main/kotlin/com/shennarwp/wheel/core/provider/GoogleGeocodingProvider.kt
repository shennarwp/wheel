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
        val key = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
        val url = "$endpointUrl?latlng=$lat,$lng&language=en&key=$key"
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
            "OK" -> {
                val result = parsed.results.firstOrNull() ?: return null
                val address = result.formattedAddress.trim().takeIf { it.isNotEmpty() } ?: return null
                val country = result.addressComponents
                    .firstOrNull { "country" in it.types }
                    ?.shortName
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                ReverseGeocodeResult(address = address, countryCode = country)
            }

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
)

@Serializable
private data class GeocodingAddressComponent(
    @SerialName("short_name")
    val shortName: String = "",
    @SerialName("long_name")
    val longName: String = "",
    val types: List<String> = emptyList(),
)
