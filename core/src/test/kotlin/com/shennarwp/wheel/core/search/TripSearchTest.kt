package com.shennarwp.wheel.core.search

import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WeatherReading
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class TripSearchTest {
    private val golf = Vehicle(id = "v1", make = "Volkswagen", model = "Golf", plate = "S-AB 123", nickname = "Rocket")
    private val benz = Vehicle(id = "v2", make = "Mercedes-Benz", model = "C 200", plate = "MXY99")

    private fun trip(id: String, date: String, title: String, from: String? = null, to: String? = null) = Trip(
        id = id,
        title = title,
        startUtcMs = OffsetDateTime.parse("${date}T10:00:00Z").toInstant().toEpochMilli(),
        startAddress = from,
        endAddress = to,
    )

    private val trips = listOf(
        trip("munich", "2026-12-25", "Home → Office", "Leopoldstraße 12, 80802 München, Germany", "Hauptbahnhof, 70173 Stuttgart, Germany")
            .copy(vehicleId = "v1", countries = listOf("DE")),
        trip("berlin", "2026-12-24", "City tour", "Unter den Linden 5, 10117 Berlin, Germany").copy(vehicleId = "v2", tags = listOf("business")),
        trip("alps", "2025-07-04", "Holiday").copy(countries = listOf("AT", "CH"), notes = "Long drive over the pass,\nstopped at the Großglockner for lunch"),
        trip("plain", "2025-03-25", "Errands"),
    )
    private val search = TripSearch(trips, listOf(golf, benz), mapOf("berlin" to listOf("Grandma")), LocalDate.of(2026, 12, 25))

    private fun found(query: String) = search.find(query).map { it.trip.id }
    private fun reason(query: String) = search.find(query).single().reason

    @Test
    fun findsNothingSpecialWithoutWords() {
        assertEquals(trips.map { it.id }, found(" "))
        assertEquals(trips.map { it.id }, found("→"))
    }

    @Test
    fun ignoresCapitalsAndAccents() {
        for (query in listOf("münchen", "MUNCHEN", "muenchen", "Mu\u0308nchen", "munch")) assertEquals(listOf("munich"), found(query), query)
        for (query in listOf("leopoldstrasse", "leopoldstraße", "strasse", "bahnhof")) assertEquals(listOf("munich"), found(query), query)
        assertEquals(listOf("alps"), found("grossglockner"))
    }

    @Test
    fun allowsTypos() {
        for (query in listOf("stutgart", "sttutgart", "stuttgrat", "stutgar", "leopoltstrase")) assertEquals(listOf("munich"), found(query), query)
        assertEquals(listOf("berlin"), found("berln"))
        assertEquals(emptyList(), found("bern"))
        assertEquals(emptyList(), found("xyz"))
        // "Office" is spelled right, so nothing that only looks like it is found.
        assertEquals(listOf("munich"), found("office"))
    }

    @Test
    fun comparesNumbersExactly() {
        assertEquals(listOf("munich", "berlin"), found("2026"))
        assertEquals(emptyList(), found("2027"))
        assertEquals(listOf("munich"), found("80802"))
        assertEquals(listOf("munich"), found("808"))
        assertEquals(emptyList(), found("80"))
        assertEquals(emptyList(), found("80803"))
    }

    @Test
    fun needsEveryWordInAnyDetail() {
        assertEquals(listOf("munich"), found("stuttgart december golf"))
        assertEquals(emptyList(), found("stuttgart july"))
    }

    @Test
    fun findsVehicles() {
        for (query in listOf("golf", "rocket", "volks", "SAB123", "s-ab 123", "S AB 123", "sab 123", "ab123")) assertEquals(listOf("munich"), found(query), query)
        for (query in listOf("mxy99", "M-XY 99", "mercedes-benz", "c 200")) assertEquals(listOf("berlin"), found(query), query)
    }

    @Test
    fun findsDates() {
        assertEquals(listOf("munich"), found("25.12."))
        assertEquals(listOf("munich"), found("25/12/26"))
        assertEquals(listOf("munich"), found("2026-12-25"))
        assertEquals(listOf("munich", "berlin"), found("12.2026"))
        assertEquals(listOf("munich", "berlin"), found("dec 2026"))
        assertEquals(listOf("munich", "plain"), found("25"))
        assertEquals(listOf("munich"), found("today"))
        assertEquals(listOf("berlin"), found("yesterday"))
        assertEquals(listOf("munich", "alps"), found("friday"))
        assertEquals(emptyList(), found("25.13."))
    }

    @Test
    fun findsCountriesByNameAndCode() {
        assertEquals(listOf("alps"), found("austria"))
        assertEquals(listOf("alps"), found("CH"))
        assertEquals("Switzerland", reason("ch"))
    }

    @Test
    fun tellsWhatMatchedUnlessTheListShowsIt() {
        assertNull(reason("office"))
        assertNull(reason("home 25.12."))
        assertEquals("Leopoldstraße 12, 80802 München, Germany", reason("leopold"))
        assertEquals("…München, Germany", reason("munchen"))
        assertEquals("…Großglockner for lunch", reason("grossglockner"))
        assertEquals("Rocket, Volkswagen Golf, S-AB 123", reason("rocket"))
        assertEquals("…Golf, S-AB 123", reason("golf"))
        assertEquals("Grandma · business", reason("grandma business"))
    }

    @Test
    fun findsAnyWeatherOnTheWay() {
        fun weather(vararg codes: Int) = TripWeather(codes.map { WeatherReading(0, 1.0, 0.0, 0.0, 5.0, it) })
        val search = TripSearch(
            listOf(
                trip("winter", "2026-01-10", "Skiing").copy(weather = weather(3, 73, 61)),
                trip("ice", "2026-01-12", "Work").copy(weather = weather(66)),
                trip("spring", "2026-04-12", "Lake").copy(weather = weather(2, 0)),
                trip("unknown", "2026-04-13", "Lake"),
            ),
            emptyList(),
        )
        fun found(query: String) = search.find(query).map { it.trip.id }
        assertEquals(listOf("winter"), found("snow"))
        assertEquals(listOf("winter", "ice"), found("rain"))
        assertEquals(listOf("ice"), found("icy"))
        assertEquals(listOf("winter", "spring"), found("cloudy"))
        assertEquals(listOf("spring"), found("clear april"))
        assertEquals("Snow", search.find("snow").single().reason)
    }

    @Test
    fun usesTheTitleOfTheList() {
        val untitled = TripSearch(listOf(trip("a", "2026-01-01", "")), emptyList()) { "Morning drive" }
        assertEquals(1, untitled.find("morning").size)
    }
}
