package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.Fueling
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.assertEquals
import org.junit.Test

class SpendingTest {
    private val start = LocalDate.of(2025, 1, 1)

    private fun fill(day: Long, liters: Double, km: Double?, price: Double? = null, full: Boolean = true) =
        Fueling("f$day", "car", start.plusDays(day).toEpochDay(), liters, km, price = price, isFull = full)

    private fun cost(day: Long, kind: CostKind, amount: Double) = Cost("c$day", "car", start.plusDays(day).toEpochDay(), kind, amount)

    // 8 and 6 l/100 km, 7 on average.
    private val fills = listOf(fill(0, 50.0, 1_000.0, 100.0), fill(10, 40.0, 1_500.0, 60.0), fill(20, 30.0, 2_000.0, 60.0))

    private fun FuelLog.estimate(day: Long) = estimate(100.0, start.plusDays(day))?.let { listOf(it.liters, it.price) }

    @Test
    fun estimatesATripWithTheTankOfThatTime() {
        val log = FuelLog(fills)
        assertEquals(listOf(8.0, 16.0), log.estimate(5))
        assertEquals(listOf(8.0, 12.0), log.estimate(10))
        assertEquals(listOf(6.0, 9.0), log.estimate(15))
        // Before and after what is on record, the average counts.
        assertEquals(7.0, log.estimate(-5)!![0]!!, 1e-9)
        assertEquals(14.0, log.estimate(30)!![1]!!, 1e-9)
        assertEquals(null, FuelLog(fills.take(1)).estimate(5))
        assertEquals(listOf(8.0, null), FuelLog(fills.map { it.copy(price = null) }).estimate(5))
    }

    @Test
    fun estimatesWhatIsLeftInTheTank() {
        // The largest fill-up was 50 l, and the car uses 7 l.
        val log = FuelLog(fills)
        assertEquals(1.0, log.tankLeft(2_000.0))
        assertEquals(0.3, log.tankLeft(2_500.0)!!, 1e-9)
        assertEquals(0.0, log.tankLeft(2_900.0))
        assertEquals(0.5, FuelLog(fills + fill(25, 10.0, 2_250.0, full = false)).tankLeft(2_500.0)!!, 1e-9)
        assertEquals(listOf(null, null, null), listOf(log.tankLeft(null), log.tankLeft(1_900.0), FuelLog(fills.take(2)).tankLeft(1_600.0)))
        assertEquals(listOf(true, false), listOf(100L, 400L).map { log.isUpToDate(start.plusDays(it)) })
        assertEquals(false, FuelLog(emptyList()).isUpToDate(start))
        // The size of the tank takes the place of the largest fill-up, and one measured tank is enough then.
        assertEquals(0.5, log.tankLeft(2_500.0, 70.0)!!, 1e-9)
        assertEquals(0.8, FuelLog(fills.take(2)).tankLeft(1_600.0, 40.0)!!, 1e-9)
        assertEquals(listOf(null, null), listOf(log.tankLeft(null, 70.0), FuelLog(fills.take(1)).tankLeft(1_100.0, 70.0)))
    }

    @Test
    fun saysWhenAKnownTankIsLow() {
        val log = FuelLog(fills)
        // Three quarters of 56 l are 42 l, which are good for 600 km.
        assertEquals(600.0, log.kmToNextFillUp(2_000.0, 56.0)!!, 1e-9)
        assertEquals(LOW_TANK, log.tankLeft(2_600.0, 56.0)!!, 1e-9)
        assertEquals(0.0, log.kmToNextFillUp(2_700.0, 56.0))
        assertEquals(null, FuelLog(fills.take(1)).kmToNextFillUp(1_100.0, 56.0))
    }

    @Test
    fun saysWhenToFillUpAgain() {
        val log = FuelLog(fills)
        // Usually, 35 l are missing, which are good for 500 km.
        assertEquals(500.0, log.kmToNextFillUp(2_000.0)!!, 1e-9)
        assertEquals(200.0, log.kmToNextFillUp(2_300.0)!!, 1e-9)
        assertEquals(0.0, log.kmToNextFillUp(2_900.0))
        assertEquals(300.0, FuelLog(fills + fill(25, 7.0, 2_250.0, full = false)).kmToNextFillUp(2_300.0)!!, 1e-9)
        assertEquals(listOf(null, null, null), listOf(log.kmToNextFillUp(null), log.kmToNextFillUp(1_900.0), FuelLog(fills.take(2)).kmToNextFillUp(1_600.0)))
    }

    @Test
    fun addsUpMonths() {
        val costs = listOf(cost(31, CostKind.TAX, 80.0), cost(32, CostKind.REFUND, -10.0), cost(33, CostKind.PURCHASE, 9_000.0), cost(-300, CostKind.TOLL, 5.0), cost(-400, CostKind.TOLL, 7.0))
        val months = MonthSpending.lastYear(fills, costs, "EUR", LocalDate.of(2025, 2, 15))
        assertEquals(12, months.size)
        assertEquals(YearMonth.of(2024, 3), months.first().month)
        assertEquals(listOf(MonthSpending(YearMonth.of(2025, 1), 220.0, 0.0), MonthSpending(YearMonth.of(2025, 2), 0.0, 70.0)), months.takeLast(2))
        assertEquals(5.0, months.dropLast(2).sumOf { it.total })
    }

    @Test
    fun addsUpAYear() {
        val costs = listOf(cost(31, CostKind.TAX, 80.0), cost(-1, CostKind.TOLL, 5.0), cost(35, CostKind.PURCHASE, 9_000.0), cost(40, CostKind.FINE, 30.0).copy(currency = "CHF"))
        val year = YearSpending.of(2025, fills + fill(-3, 20.0, 700.0, 30.0), costs)!!
        assertEquals(listOf(3.0, 120.0, 220.0, 80.0), listOf(year.fillUps.toDouble(), year.liters, year.fuel, year.other))
        assertEquals(120.0 / 1_300 * 100, year.litersPer100Km!!, 1e-9)
        assertEquals(DatedValue(start.plusDays(10), 1.5) to 2.0, year.cheapest to year.mostExpensive?.value)
        assertEquals(listOf(null, null), listOf(YearSpending.of(2023, fills, costs), YearSpending.of(2025, emptyList(), costs.slice(2..2))))
        assertEquals(null, YearSpending.of(2025, fills.take(1), emptyList())!!.cheapest)
    }

    @Test
    fun knowsWhatEverythingCostsPerDistance() {
        val costs = listOf(cost(0, CostKind.TAX, 500.0), cost(5, CostKind.TAX, 80.0), cost(6, CostKind.PURCHASE, 9_000.0), cost(21, CostKind.TOLL, 9.0))
        assertEquals(PerDistance(200.0, 1_000.0), FuelStats(FuelLog(fills), costs, FuelRange.ALL, start).everything)
        assertEquals(null, FuelStats(FuelLog(fills.take(1)), costs, FuelRange.ALL, start).everything)
    }
}
