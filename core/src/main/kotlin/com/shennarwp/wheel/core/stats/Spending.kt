package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.Fueling
import java.time.LocalDate
import java.time.YearMonth

/** What a month cost: [fuel], and everything [other] but the purchase of the vehicle. */
data class MonthSpending(val month: YearMonth, val fuel: Double, val other: Double) {
    val total: Double get() = fuel + other

    companion object {
        /** The twelve months up to [today] in one [currency], with the oldest first. */
        fun lastYear(fuelings: List<Fueling>, costs: List<Cost>, currency: String, today: LocalDate): List<MonthSpending> {
            val fuel = fuelings.filter { it.currency == currency }.groupBy { YearMonth.from(it.date) }
            val other = costs.filter { it.currency == currency && it.kind != CostKind.PURCHASE }.groupBy { YearMonth.from(it.date) }
            return (11L downTo 0L).map { back ->
                val month = YearMonth.from(today).minusMonths(back)
                MonthSpending(month, fuel[month].orEmpty().sumOf { it.price ?: 0.0 }, other[month].orEmpty().sumOf { it.amount })
            }
        }
    }
}

/** Fuel and costs of all vehicles in a year, without buying any. Money is in the [currency] of its latest fill-up or cost, others are left out. */
data class YearSpending(
    val fillUps: Int,
    val liters: Double,
    val litersPer100Km: Double?,
    val currency: String,
    val fuel: Double,
    val other: Double,
    /** Null unless there are two different prices. */
    val cheapest: DatedValue?,
    val mostExpensive: DatedValue?,
) {
    companion object {
        /** Null for a year without either. */
        fun of(year: Int, fuelings: List<Fueling>, costs: List<Cost>): YearSpending? {
            val filled = fuelings.filter { it.date.year == year }.sortedBy { it.epochDay }
            val spent = costs.filter { it.date.year == year && it.kind != CostKind.PURCHASE }.sortedBy { it.epochDay }
            if (filled.isEmpty() && spent.isEmpty()) return null
            val currency = filled.lastOrNull()?.currency ?: spent.last().currency
            val tanks = fuelings.groupBy { it.vehicleId }.values.flatMap { FuelLog(it).entries }.filter { it.fueling.date.year == year }.mapNotNull { it.tank }
            val prices = filled.filter { it.currency == currency }.mapNotNull { fueling -> fueling.pricePerLiter?.let { DatedValue(fueling.date, it) } }
            val differ = prices.distinctBy { it.value }.size > 1
            return YearSpending(
                fillUps = filled.size,
                liters = filled.sumOf { it.liters },
                litersPer100Km = tanks.sumOf { it.km }.takeIf { it > 0.0 }?.let { km -> tanks.sumOf { it.liters } / km * 100 },
                currency = currency,
                fuel = filled.filter { it.currency == currency }.sumOf { it.price ?: 0.0 },
                other = spent.filter { it.currency == currency }.sumOf { it.amount },
                cheapest = if (differ) prices.minBy { it.value } else null,
                mostExpensive = if (differ) prices.maxBy { it.value } else null,
            )
        }
    }
}
