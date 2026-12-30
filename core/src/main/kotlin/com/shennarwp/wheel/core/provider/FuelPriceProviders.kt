package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.FuelPrice
import com.shennarwp.wheel.core.model.FuelStation
import com.shennarwp.wheel.core.model.GeoPoint
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull

/** A price service answered, but without prices. The message is from the service. */
class FuelPriceException(message: String) : Exception(message)

private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** About 100 m are exact enough to look around, and the service need not know more. */
private fun rounded(degrees: Double) = String.format(Locale.ROOT, "%.3f", degrees)

private fun HttpTransport.get(url: String): HttpResponse = execute(HttpRequest(url, "GET", mapOf("Accept" to "application/json"), null))

/**
 * The prices that German stations have to report, from tankerkoenig.de (CC BY 4.0). Needs a personal key.
 * The service only wants requests that the user asked for, and about one a minute at most.
 */
class TankerkoenigProvider(private val apiKey: String, private val transport: HttpTransport = UrlConnectionHttpTransport) {
    fun stationsAround(point: GeoPoint, radiusKm: Int): List<FuelStation> {
        val url = "$ENDPOINT?lat=${rounded(point.lat)}&lng=${rounded(point.lng)}&rad=${radiusKm.coerceIn(1, MAX_RADIUS_KM)}" +
            "&type=all&sort=dist&apikey=${URLEncoder.encode(apiKey, "UTF-8")}"
        val response = transport.get(url)
        // An error also comes as JSON, with any status.
        val answer = runCatching { json.decodeFromString<TankerkoenigAnswer>(response.body) }.getOrNull()
        if (answer?.ok != true) throw FuelPriceException(answer?.message?.takeIf { it.isNotBlank() } ?: "HTTP ${response.statusCode}")
        return answer.stations.map { it.toStation() }
    }

    companion object {
        const val MAX_RADIUS_KM = 25
        private const val ENDPOINT = "https://creativecommons.tankerkoenig.de/json/list.php"
    }
}

@Serializable
private data class TankerkoenigAnswer(val ok: Boolean = false, val message: String? = null, val stations: List<TankerkoenigStation> = emptyList())

@Serializable
private data class TankerkoenigStation(
    val id: String,
    val name: String = "",
    val brand: String = "",
    val street: String = "",
    val houseNumber: String = "",
    val postCode: JsonPrimitive? = null,
    val place: String = "",
    val lat: Double,
    val lng: Double,
    val isOpen: Boolean? = null,
    // A fuel that is not sold is null or false.
    val e5: JsonPrimitive? = null,
    val e10: JsonPrimitive? = null,
    val diesel: JsonPrimitive? = null,
) {
    fun toStation() = FuelStation(
        id = "de-$id",
        name = brand.trim().ifEmpty { name.trim() },
        street = "${street.trim()} ${houseNumber.trim()}".trim(),
        // As a number, it has lost the zero at its start.
        town = "${postCode?.contentOrNull?.padStart(5, '0').orEmpty()} ${place.trim()}".trim(),
        point = GeoPoint(lat, lng),
        prices = buildMap {
            for ((grade, price) in listOf(FuelGrade.SUPER_95 to e5, FuelGrade.E10 to e10, FuelGrade.DIESEL to diesel)) {
                price?.doubleOrNull?.takeIf { it > 0.0 }?.let { put(grade, FuelPrice(it)) }
            }
        },
        isOpen = isOpen,
    )
}

/** The prices that French stations have to report, from data.economie.gouv.fr (Licence Ouverte). It has no names of stations. */
class FrenchFuelProvider(
    private val transport: HttpTransport = UrlConnectionHttpTransport,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    fun stationsAround(point: GeoPoint, radiusKm: Int): List<FuelStation> {
        val area = "within_distance(geom, geom'POINT(${rounded(point.lng)} ${rounded(point.lat)})', ${radiusKm}km)"
        val fields = "id,geom,adresse,cp,ville,horaires,gazole_prix,gazole_maj,sp95_prix,sp95_maj,sp98_prix,sp98_maj,e10_prix,e10_maj"
        val response = transport.get("$ENDPOINT?where=${URLEncoder.encode(area, "UTF-8")}&select=$fields")
        if (response.statusCode !in 200..299) throw FuelPriceException("HTTP ${response.statusCode}")
        val now = Instant.ofEpochMilli(nowProvider()).atZone(Paris)
        return json.decodeFromString<List<FrenchStation>>(response.body).mapNotNull { it.toStation(now) }
    }

    private companion object {
        const val ENDPOINT =
            "https://data.economie.gouv.fr/api/explore/v2.1/catalog/datasets/prix-des-carburants-en-france-flux-instantane-v2/exports/json"
    }
}

private val Paris = ZoneId.of("Europe/Paris")

/** An older price is from a station that has closed or no longer reports. */
private const val MAX_AGE_DAYS = 30L
private const val DAY_MINUTES = 24 * 60

@Serializable
private data class FrenchPoint(val lat: Double, val lon: Double)

@Serializable
private data class FrenchStation(
    val id: Long,
    val geom: FrenchPoint? = null,
    @SerialName("adresse") val address: String = "",
    @SerialName("cp") val postCode: String = "",
    @SerialName("ville") val town: String = "",
    @SerialName("horaires") val hours: String? = null,
    @SerialName("gazole_prix") val diesel: Double? = null,
    @SerialName("gazole_maj") val dieselSince: String? = null,
    @SerialName("sp95_prix") val super95: Double? = null,
    @SerialName("sp95_maj") val super95Since: String? = null,
    @SerialName("sp98_prix") val super98: Double? = null,
    @SerialName("sp98_maj") val super98Since: String? = null,
    @SerialName("e10_prix") val e10: Double? = null,
    @SerialName("e10_maj") val e10Since: String? = null,
) {
    fun toStation(now: ZonedDateTime): FuelStation? {
        fun price(perLiter: Double?, since: String?): FuelPrice? {
            // The times end with +00:00, but they are French local times.
            val time = since?.let { runCatching { LocalDateTime.parse(it.take(19)).atZone(Paris) }.getOrNull() }
            if (perLiter == null || perLiter <= 0.0 || time == null || time < now.minusDays(MAX_AGE_DAYS)) return null
            return FuelPrice(perLiter, time.toInstant().toEpochMilli())
        }
        val prices = buildMap {
            price(super95, super95Since)?.let { put(FuelGrade.SUPER_95, it) }
            price(super98, super98Since)?.let { put(FuelGrade.SUPER_98, it) }
            price(e10, e10Since)?.let { put(FuelGrade.E10, it) }
            price(diesel, dieselSince)?.let { put(FuelGrade.DIESEL, it) }
        }
        if (geom == null || prices.isEmpty()) return null
        return FuelStation("fr-$id", "", address.trim(), "$postCode ${town.trim()}".trim(), GeoPoint(geom.lat, geom.lon), prices, isOpenAt(now))
    }

    /** Null without opening hours. Many stations have not filled them in. */
    private fun isOpenAt(now: ZonedDateTime): Boolean? {
        val week = hours?.let { runCatching { json.decodeFromString<FrenchHours>(it) }.getOrNull() } ?: return null
        if (week.isAutomatic == "1") return true
        val days = week.days.list<FrenchDay>()
        // A station that is closed every day would not report prices.
        if (days.all { it.isClosed == "1" }) return null
        val today = days.firstOrNull { it.number == now.dayOfWeek.value.toString() } ?: return null
        if (today.isClosed == "1") return false
        val times = today.times.list<FrenchTimes>().mapNotNull { it.range() }
        if (times.isEmpty()) return null
        val minute = now.hour * 60 + now.minute
        return times.any { minute in it }
    }
}

/** One entry comes alone, several come in a list. */
private inline fun <reified T> JsonElement?.list(): List<T> = when (this) {
    is JsonArray -> map { json.decodeFromJsonElement<T>(it) }
    is JsonObject -> listOf(json.decodeFromJsonElement<T>(this))
    else -> emptyList()
}

@Serializable
private data class FrenchHours(
    @SerialName("@automate-24-24") val isAutomatic: String = "",
    @SerialName("jour") val days: JsonElement? = null,
)

@Serializable
private data class FrenchDay(
    @SerialName("@id") val number: String = "",
    @SerialName("@ferme") val isClosed: String = "",
    @SerialName("horaire") val times: JsonElement? = null,
)

@Serializable
private data class FrenchTimes(@SerialName("@ouverture") val from: String = "", @SerialName("@fermeture") val to: String = "") {
    /** The minutes of the day. */
    fun range(): IntRange? {
        fun minutes(text: String) = runCatching { LocalTime.parse(text.replace('.', ':')).toSecondOfDay() / 60 }.getOrNull()
        val start = minutes(from) ?: return null
        val end = minutes(to) ?: return null
        // 23.59 and 00.00 both stand for midnight.
        return start until if (end <= start || end == DAY_MINUTES - 1) DAY_MINUTES else end
    }
}
