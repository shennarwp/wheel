package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.RoadKind
import com.shennarwp.wheel.core.model.Tires
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

class FuelStatsTest {
    private val today = LocalDate.of(2025, 6, 1)

    private fun fill(daysAgo: Long, liters: Double, trip: Double?, price: Double? = null) =
        Fueling("f$daysAgo", "car", today.minusDays(daysAgo).toEpochDay(), liters, tripKm = trip, price = price, fuel = FuelGrade.E10)

    private fun cost(daysAgo: Long, kind: CostKind, amount: Double) = Cost("c$daysAgo", "car", today.minusDays(daysAgo).toEpochDay(), kind, amount)

    private fun stats(vararg fuelings: Fueling, range: FuelRange = FuelRange.ALL, costs: List<Cost> = emptyList()) =
        FuelStats(FuelLog(fuelings.toList()), costs, range, today)

    @Test
    fun worksOutConsumptionCostsAndCo2() {
        val stats = stats(fill(30, 50.0, null, 90.0), fill(20, 10.0, 100.0, 20.0).copy(isFull = false), fill(10, 30.0, 400.0, 50.0), fill(5, 20.0, 300.0, 40.0))
        assertEquals(PerDistance(60.0, 800.0), stats.consumption)
        assertEquals(7.5, stats.consumption!!.per100Km)
        assertEquals(PerDistance(110.0, 800.0), stats.fuelCosts)
        assertEquals(60 * 2.33, stats.co2!!.total, 1e-9)
        assertEquals(200.0 / 110, stats.pricePerLiter!!, 1e-9)
        assertEquals(listOf(8.0, 20.0 / 3), stats.consumptions.map { it.value })
        assertEquals(listOf(1400L, 1333L), stats.costsPer100Km.map { Math.round(it.value * 100) })
        assertEquals(listOf(1.8, 2.0, 5.0 / 3, 2.0), stats.prices.map { it.value })
    }

    @Test
    fun leavesOutWhatIsNotKnown() {
        val stats = stats(
            fill(30, 50.0, null),
            fill(20, 30.0, 500.0),
            fill(10, 30.0, 400.0, 60.0).copy(fuel = null),
            fill(5, 20.0, 300.0, 40.0).copy(currency = "CHF"),
            fill(1, 20.0, 250.0, 44.0),
        )
        assertEquals(PerDistance(104.0, 650.0), stats.fuelCosts)
        assertEquals(1050.0, stats.co2!!.km)
        assertEquals(null, stats().consumption)
    }

    @Test
    fun countsTheLastFillUpsOrTheLastYear() {
        val fills = (0L..24L).map { fill(it * 30, 10.0 + it, 100.0) }.toTypedArray()
        assertEquals(listOf(10, 20, 25, 13, 25), FuelRange.entries.map { stats(*fills, range = it).entries.size })
        // The first tank in the range counts, although it began before.
        assertEquals(PerDistance(145.0, 1000.0), stats(*fills, range = FuelRange.LAST_10).consumption)
    }

    @Test
    fun comparesTiresAndRoads() {
        val stats = stats(
            fill(30, 50.0, null).copy(tires = Tires.WINTER),
            fill(20, 40.0, 400.0).copy(tires = Tires.WINTER, roads = setOf(RoadKind.CITY)),
            fill(10, 30.0, 500.0).copy(tires = Tires.SUMMER, roads = setOf(RoadKind.CITY, RoadKind.MOTORWAY)),
            fill(5, 30.0, 500.0),
        )
        assertEquals(mapOf(Tires.SUMMER to PerDistance(30.0, 500.0), Tires.WINTER to PerDistance(40.0, 400.0)), stats.byTires)
        assertEquals(mapOf(RoadKind.MOTORWAY to PerDistance(30.0, 500.0), RoadKind.CITY to PerDistance(70.0, 900.0)), stats.byRoads)
        assertEquals(emptyMap(), stats.byStyle)
    }

    @Test
    fun addsUpWhatWasSpent() {
        val fills = (0L..11L).map { fill(it * 40, 10.0, 100.0, 20.0) }.toTypedArray()
        val costs = listOf(cost(1, CostKind.TAX, 100.0), cost(2, CostKind.TAX, 50.0), cost(3, CostKind.REFUND, -30.0), cost(900, CostKind.INSURANCE, 500.0), cost(364, CostKind.TOLL, 9.0), cost(365, CostKind.FINE, 8.0))
        assertEquals(
            listOf(CostKind.INSURANCE to 500.0, null to 240.0, CostKind.TAX to 150.0, CostKind.TOLL to 9.0, CostKind.FINE to 8.0, CostKind.REFUND to -30.0),
            stats(*fills, costs = costs).spending,
        )
        assertEquals(listOf(null to 200.0, CostKind.TAX to 150.0, CostKind.TOLL to 9.0, CostKind.REFUND to -30.0), stats(*fills, costs = costs, range = FuelRange.YEAR).spending)
        // Only since the first of these fill-ups.
        assertEquals(listOf(null to 200.0, CostKind.TAX to 150.0, CostKind.REFUND to -30.0), stats(*fills, costs = costs, range = FuelRange.LAST_10).spending)
    }
}
