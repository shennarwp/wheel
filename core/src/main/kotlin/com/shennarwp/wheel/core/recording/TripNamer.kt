package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.at
import java.util.Locale

/** The parts of an address that names of trips are made of. */
data class AddressParts(val street: String?, val city: String?, val countryCode: String?) {
    companion object {
        private val countryCodes: Map<String, String> by lazy {
            Locale.getISOCountries().associateBy { Locale.Builder().setRegion(it).build().getDisplayCountry(Locale.ENGLISH).lowercase(Locale.ROOT) } +
                mapOf("usa" to "US", "uk" to "GB", "czechia" to "CZ", "czech republic" to "CZ", "turkey" to "TR", "türkiye" to "TR")
        }

        // "10178 Berlin", "F-67000 Strasbourg", "1012 AB Amsterdam" and "00-001 Warszawa".
        private val postcodeFirst = Regex("""^(?:[A-Z]{1,2}-)?\d[\d-]{2,}(?: \d{2,3})?(?: [A-Z]{2}(?= \p{Lu}\p{Ll}))? +(\D.*)$""")

        // "London SW1A 2AA", "Sydney NSW 2000" and "ON M5H 2N2".
        private val postcodeLast = Regex("""^(.*?) *(?:\b[A-Z]{2,3} )?(?:\b[A-Z]{1,2}\d[A-Z\d]? ?\d[A-Z]{2}|\b[A-Z]\d[A-Z] ?\d[A-Z]\d|\b\d{4,6}(?:-\d{4})?)$""")
        private val plusCode = Regex("""^[23456789CFGHJMPQRVWX]{4,8}\+[23456789CFGHJMPQRVWX]{2,3}\b *""")
        private val stateOnly = Regex("""^[A-Z]{2,3}$""")
        private val italianProvince = Regex(""" [A-Z]{2}$""")
        private val numberAfter = Regex("""[ ,]+\d+ ?[a-zA-Z]?(?: ?[-–/+] ?\d* ?[a-zA-Z]?)*$""")
        private val numberBefore = Regex("""^\d+[a-zA-Z]?(?:[-–/]\d+[a-zA-Z]?)?(?: (?:bis|ter))?,? +(?=\p{L})""")

        // "Kota SBY" and "Kabupaten Malang".
        private val indonesianKind = Regex("""^(?:Kota|Kabupaten|Kab\.?) +(?=\S)""")

        /** True if [address] is only one name, which can be a street as well as a town. */
        fun isOnlyAName(address: String): Boolean = ',' !in address && !postcodeFirst.matches(address.trim()) && !postcodeLast.matches(address.trim())

        /** Reads addresses such as "Hauptstraße 5, 80331 Munich, Germany". */
        fun of(address: String): AddressParts {
            val all = address.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val country = all.lastOrNull()?.let { countryCodes[it.lowercase(Locale.ROOT)] }
            val parts = (if (country == null) all else all.dropLast(1)).map { it.replace(plusCode, "") }
            val hadPlusCode = all.firstOrNull()?.contains(plusCode) == true
            val streetCount = if (parts.size > 1 && !hadPlusCode) 1 else 0
            val places = parts.drop(streetCount).let { if (country == "ID") withoutProvince(it) else it }
            val city = places.firstNotNullOfOrNull { postcodeFirst.find(it)?.groupValues?.get(1) }
                ?: places.asReversed().map { postcodeLast.find(it)?.groupValues?.get(1) ?: it }.firstOrNull { it.isNotBlank() && !stateOnly.matches(it) }
            return AddressParts(
                street = parts.firstOrNull()?.takeIf { streetCount == 1 && it.isNotEmpty() }?.let(::withoutNumber),
                city = (if (country == "IT") city?.replace(italianProvince, "") else city)?.trim()?.ifEmpty { null },
                countryCode = country,
            )
        }

        /** Indonesian addresses end with the province: "Kota SBY, Jawa Timur 60281". */
        private fun withoutProvince(places: List<String>): List<String> {
            val named = places.filter { place -> place.any { it.isLetter() } }
            if (named.size < 2) return places
            return named.dropLast(1).map { it.replace(indonesianKind, "").replace(Regex("""\bSBY\b"""), "Surabaya").replace(Regex("""\bJkt\b"""), "Jakarta") }
        }

        private fun withoutNumber(street: String): String {
            val name = street.replace(numberAfter, "").replace(numberBefore, "")
            // "A 8" and "Q7 24" are nothing without their numbers.
            return if (name.count { it.isLetter() } >= 3) name else street
        }
    }
}

/**
 * Names trips after where they go: "street → street" within a city, "city → city" between cities, and
 * "city, country code → city, country code" between countries. Named places go before all of these.
 */
object TripNamer {
    private const val ARROW = " → "

    /** The name of [trip] from [start] to [end], or null if one of them is unknown. */
    fun name(trip: Trip, start: GeoPoint?, end: GeoPoint?, places: List<NamedPlace>): String? {
        val from = trip.startAddress?.let(AddressParts::of)
        val to = trip.endAddress?.let(AddressParts::of)
        val sameCountry = from?.countryCode == null || to?.countryCode == null || from.countryCode == to.countryCode
        val sameCity = from?.city == null || to?.city == null || from.city.equals(to.city, ignoreCase = true)

        fun label(place: NamedPlace?, parts: AddressParts?): String? = when {
            place != null -> place.name
            parts == null -> null
            !sameCountry -> listOfNotNull(parts.city ?: parts.street, parts.countryCode).joinToString(", ")
            !sameCity -> parts.city
            else -> parts.street ?: parts.city
        }?.ifBlank { null }

        val fromLabel = label(places.at(start), from) ?: return null
        val toLabel = label(places.at(end), to) ?: return null
        return fromLabel + ARROW + toLabel
    }

    /**
     * A name of [trip] for others to see: the one the user gave it, or else its cities. Names made here can hold streets
     * and named places, so they are not used. Null if the cities are unknown.
     */
    fun publicName(trip: Trip): String? {
        trip.title.trim().takeIf { it.isNotEmpty() && ARROW.trim() !in it }?.let { return it }
        val from = trip.startAddress?.let(AddressParts::of) ?: return null
        val to = trip.endAddress?.let(AddressParts::of) ?: return null
        val isAbroad = from.countryCode != null && to.countryCode != null && from.countryCode != to.countryCode
        fun label(parts: AddressParts) = parts.city?.ifBlank { null }?.let { if (isAbroad) "$it, ${parts.countryCode}" else it }
        return listOf(label(from) ?: return null, label(to) ?: return null).distinct().joinToString(ARROW)
    }

    /** [trip] with a name, if it has none yet. */
    fun nameUntitled(trip: Trip, places: List<NamedPlace>): Trip =
        if (trip.title.isNotBlank()) trip else trip.copy(title = name(trip, places).orEmpty())

    /** The name of a [trip] that was loaded with its route. */
    fun name(trip: Trip, places: List<NamedPlace>): String? = name(trip, trip.startPoint?.geoPoint, trip.endPoint?.geoPoint, places)
}
