package com.shennarwp.wheel.core.model

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class FuelStationTest {
    private val here = GeoPoint(49.0, 7.0)

    /** About [km] north of [here]. */
    private fun station(id: String, km: Double, price: Double?, isOpen: Boolean? = true) = FuelStation(
        id, "Brand $id", "", "", GeoPoint(49.0 + km / 111.2, 7.0), if (price == null) emptyMap() else mapOf(FuelGrade.E10 to FuelPrice(price)), isOpen,
    )

    private val stations = listOf(
        station("a", 1.0, 1.759),
        station("b", 4.0, 1.699),
        station("c", 2.0, 1.699),
        station("d", 3.0, 1.659, isOpen = false),
        station("e", 0.5, 1.799, isOpen = null),
        station("f", 8.0, 1.599),
        station("g", 0.1, null),
    )

    private fun ids(offers: List<FuelOffer>) = offers.joinToString("") { it.station.id }

    @Test
    fun sortsAndFilters() {
        fun find(search: FuelSearch, brand: String? = null) = ids(fuelOffers(stations, here, FuelGrade.E10, search, brand))
        assertEquals("dcbae", find(FuelSearch()))
        assertEquals("eacdb", find(FuelSearch(order = FuelOrder.NEAREST)))
        assertEquals("cbae", find(FuelSearch(openOnly = true)))
        assertEquals("fdcbae", find(FuelSearch(radiusKm = 10)))
        assertEquals("b", find(FuelSearch(), brand = "brand B"))
        assertTrue(fuelOffers(stations, here, FuelGrade.DIESEL, FuelSearch()).isEmpty())
    }

    @Test
    fun takesSuper98WhereThereIsNoSuper95() {
        val both = station("a", 1.0, null).copy(prices = mapOf(FuelGrade.SUPER_95 to FuelPrice(1.9), FuelGrade.SUPER_98 to FuelPrice(2.0)))
        val only98 = station("b", 1.0, null).copy(prices = mapOf(FuelGrade.SUPER_98 to FuelPrice(2.0)))
        val offers = fuelOffers(listOf(both, only98), here, FuelGrade.SUPER_95, FuelSearch())
        assertEquals(listOf(FuelGrade.SUPER_95, FuelGrade.SUPER_98), offers.map { it.grade })
        assertTrue(fuelOffers(listOf(only98), here, FuelGrade.E10, FuelSearch()).isEmpty())
    }

    @Test
    fun ratesThePricesOfOpenStations() {
        val levels = fuelOffers(stations, here, FuelGrade.E10, FuelSearch()).associate { it.station.id to it.level }
        val expected = mapOf("d" to null, "c" to PriceLevel.LOWEST, "b" to PriceLevel.LOWEST, "a" to PriceLevel.NORMAL, "e" to PriceLevel.HIGH)
        assertEquals(expected, levels)
        val motorway = listOf(1.7, 1.75, 1.76, 1.77, 2.04, 2.35).mapIndexed { index, price -> station("$index", 1.0, price) }
        val normal = PriceLevel.NORMAL
        assertEquals(listOf(PriceLevel.LOWEST, normal, normal, normal, PriceLevel.HIGH, PriceLevel.HIGH), fuelOffers(motorway, here, FuelGrade.E10, FuelSearch()).map { it.level })
        val close = listOf(station("a", 1.0, 1.700), station("b", 1.0, 1.729))
        assertEquals(listOf(PriceLevel.LOWEST, PriceLevel.NORMAL), fuelOffers(close, here, FuelGrade.E10, FuelSearch()).map { it.level })
    }
}
