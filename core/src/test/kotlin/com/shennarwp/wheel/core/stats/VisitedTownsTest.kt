package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Trip
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

class VisitedTownsTest {
    private val day = 24 * 60 * 60 * 1000L
    private val mainz = GeoPoint(50.0, 8.27)
    private val frankfurt = GeoPoint(50.11, 8.68)
    private val frankfurtOder = GeoPoint(52.34, 14.55)

    private fun trip(id: String, onDay: Int, from: String?, to: String?) = Trip(id = id, startUtcMs = onDay * day, startAddress = from, endAddress = to)

    @Test
    fun countsTheTripsOfEachTown() {
        val trips = listOf(
            trip("a", 0, "Rheinstraße 1, 55116 Mainz, Germany", "Zeil 5, 60313 Frankfurt, Germany"),
            trip("b", 3, "Zeil 5, 60313 Frankfurt, Germany", "Zeil 90, 60313 frankfurt, Germany"),
            trip("c", 5, "Markt 1, 15230 Frankfurt, Germany", null),
            trip("without a route", 6, "Markt 1, 10115 Berlin, Germany", null),
        )
        val ends = mapOf("a" to (mainz to frankfurt), "b" to (frankfurt to frankfurt), "c" to (frankfurtOder to mainz))
        val towns = VisitedTowns.of(trips, ends)

        assertEquals(listOf("Frankfurt" to 2, "Frankfurt" to 1, "Mainz" to 1), towns.map { it.name to it.tripCount })
        assertEquals(LocalDate.ofEpochDay(0) to LocalDate.ofEpochDay(3), towns[0].first to towns[0].last)
        assertEquals("DE", towns[0].countryCode)
        assertEquals(50.11, towns[0].point.lat, 1e-9)
        assertEquals(52.34, towns[1].point.lat, 1e-9)
    }

    @Test
    fun countsDistrictsAsTheirTownAndLeavesOutStreets() {
        val trips = listOf(
            trip("a", 0, "Zeil 5, 60313 Frankfurt am Main, Germany", "Mainzer Landstr. 1, 60311 Frankfurt am Main-Innenstadt II, Germany"),
            trip("b", 1, "Kaiserstraße", "Im Bad 1, 60486 Frankfurt am Main West, Germany"),
            trip("c", 2, "B268", "55116 Mainz"),
        )
        val towns = VisitedTowns.of(trips, trips.associate { it.id to (if (it.id == "c") mainz to mainz else frankfurt to frankfurt) })

        assertEquals(listOf("Frankfurt am Main" to 2, "Mainz" to 1), towns.map { it.name to it.tripCount })
    }
}
