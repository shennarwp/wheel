package com.shennarwp.wheel.core.search

import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WeatherKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** A trip that was found. [reason] is the text that matched, if a list of trips doesn't show it anyway. */
data class TripMatch(val trip: Trip, val reason: String?)

/**
 * Finds [trips] by their title, places, addresses, notes, tags, vehicle, countries, weather and date.
 *
 * @param titleOf the title that lists show for a trip, also for one without a title of its own
 * @param places the names of the user's own places that a trip starts or ends at, by the id of the trip
 */
class TripSearch(
    trips: List<Trip>,
    vehicles: List<Vehicle>,
    places: Map<String, List<String>> = emptyMap(),
    today: LocalDate = LocalDate.now(),
    titleOf: (Trip) -> String = Trip::title,
) {
    private val vehicleDetails = vehicles.associate { it.id to vehicleDetail(it) }
    private val search = EntrySearch(
        trips,
        today,
        dateOf = { Instant.ofEpochMilli(it.startUtcMs).atOffset(ZoneOffset.ofTotalSeconds(it.startUtcOffsetMinutes * 60)).toLocalDate() },
    ) { trip ->
        buildList {
            add(SearchDetail(titleOf(trip), visible = true))
            places[trip.id]?.forEach { add(SearchDetail(it)) }
            trip.startAddress?.let { add(SearchDetail(it)) }
            trip.endAddress?.let { add(SearchDetail(it)) }
            if (trip.notes.isNotBlank()) add(SearchDetail(trip.notes))
            trip.tags.forEach { add(SearchDetail(it)) }
            trip.vehicleId?.let { vehicleDetails[it] }?.let(::add)
            trip.countries.forEach { code ->
                val name = countryName(code)
                add(SearchDetail(name, wordsOf(name) + code.lowercase(Locale.ROOT)))
            }
            trip.weather?.kinds?.forEach { add(SearchDetail(it.label, wordsOf(it.label) + otherWords(it))) }
        }
    }

    /** The trips that match all of [query], in their usual order. All trips if there is nothing to look for in it. */
    fun find(query: String): List<TripMatch> = search.find(query).map { TripMatch(it.item, it.reason) }

    private companion object {
        val plateParts = Regex("""\p{L}+|\p{N}+""")

        fun vehicleDetail(vehicle: Vehicle): SearchDetail {
            val name = listOf(vehicle.make, vehicle.model).filter { it.isNotBlank() }.joinToString(" ")
            val text = listOf(vehicle.nickname, name, vehicle.plate).filter { it.isNotBlank() }.joinToString(", ")
            // A plate can be typed with or without its gaps, from any part on.
            val plate = plateParts.findAll(vehicle.plate).map { it.value }.toList()
            val joined = plate.indices.flatMap { from -> (from + 1..plate.size).map { plate.subList(from, it).joinToString("") } }
            return SearchDetail(text, wordsOf(text) + joined.flatMap(::spellings))
        }

        fun otherWords(kind: WeatherKind): Set<String> = when (kind) {
            WeatherKind.OVERCAST -> setOf("cloudy")
            WeatherKind.FOG -> setOf("foggy")
            WeatherKind.FREEZING_RAIN -> setOf("ice", "icy")
            else -> emptySet()
        }

        fun countryName(code: String): String =
            runCatching { Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH) }.getOrNull()?.ifBlank { null } ?: code
    }
}
