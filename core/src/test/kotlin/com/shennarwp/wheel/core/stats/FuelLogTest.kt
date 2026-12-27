package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Fueling
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class FuelLogTest {
    private fun fill(day: Long, liters: Double, km: Double? = null, trip: Double? = null, full: Boolean = true, start: Boolean = false) =
        Fueling("f$day", "car", day, liters, odometerKm = km, tripKm = trip, isFull = full, isStart = start)

    private fun consumption(vararg fuelings: Fueling) = FuelLog(fuelings.toList()).entries.map { it.litersPer100Km }

    @Test
    fun countsFromTheFirstFullTankInAnyOrder() {
        val log = FuelLog(listOf(fill(20, 45.0, km = 1_500.0), fill(1, 50.0, km = 1_000.0), fill(30, 20.0, km = 1_750.0)))
        assertEquals(listOf(null, 9.0, 8.0), log.entries.map { it.litersPer100Km })
        assertEquals(listOf(null, 500.0, 250.0), log.entries.map { it.km })
        assertEquals(65.0 / 750 * 100, log.litersPer100Km!!, 1e-9)
    }

    @Test
    fun partialFillsCountTowardsTheNextFullTank() {
        assertEquals(
            listOf(null, null, null, 10.0),
            consumption(fill(1, 30.0), fill(2, 10.0, trip = 100.0, full = false), fill(3, 20.0, trip = 200.0, full = false), fill(4, 30.0, trip = 300.0)),
        )
    }

    @Test
    fun whatFollowsTheLastFullTankIsNotPartOfTheTotals() {
        val log = FuelLog(listOf(fill(1, 30.0), fill(2, 40.0, trip = 500.0), fill(3, 10.0, trip = 300.0, full = false)))
        assertEquals(40.0, log.liters)
        assertEquals(500.0, log.km)
    }

    @Test
    fun aMissingFillUpStartsAgain() {
        val log = FuelLog(listOf(fill(1, 30.0, km = 0.0), fill(2, 40.0, km = 1_200.0, start = true), fill(3, 35.0, km = 1_700.0)))
        assertEquals(7.0, log.entries.mapNotNull { it.litersPer100Km }.single(), 1e-9)
        assertEquals(500.0, log.km)
    }

    @Test
    fun anUnknownDistanceLeavesOutItsWholeStretch() {
        val figures = consumption(fill(1, 30.0, km = 0.0), fill(2, 9.0, full = false), fill(3, 40.0, trip = 500.0), fill(4, 40.0, trip = 500.0))
        assertEquals(listOf(null, null, null, 8.0), figures)
    }

    @Test
    fun hasNoFiguresWithoutDistance() {
        assertNull(FuelLog(emptyList()).litersPer100Km)
        assertNull(FuelLog(listOf(fill(1, 30.0, trip = 400.0))).litersPer100Km)
    }
}
