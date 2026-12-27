package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.DrivingStyle
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.RoadKind
import com.shennarwp.wheel.core.model.Tires
import java.time.LocalDate

/** Which fill-ups count: the last few, those of the last year, or all. */
enum class FuelRange(val count: Int? = null, val years: Long? = null) { LAST_10(10), LAST_20(20), LAST_50(50), YEAR(years = 1), ALL }

/** From one full tank to the next: all [fuelings] after the first one, and the distance driven with them. */
data class FuelTank(val fuelings: List<Fueling>, val km: Double) {
    val liters: Double = fuelings.sumOf { it.liters }

    val litersPer100Km: Double get() = liters / km * 100

    /** Null if a price is missing, or is in another currency. */
    fun price(currency: String): Double? =
        if (fuelings.all { it.price != null && it.currency == currency }) fuelings.sumOf { it.price ?: 0.0 } else null

    /** What burning the fuel gives off. Null if a kind of fuel is missing. */
    val co2Kg: Double?
        get() = if (fuelings.all { it.fuel != null }) fuelings.sumOf { it.liters * (it.fuel?.co2KgPerLiter ?: 0.0) } else null
}

val FuelGrade.co2KgPerLiter: Double
    get() = when (this) {
        FuelGrade.E10, FuelGrade.SUPER_95, FuelGrade.SUPER_98, FuelGrade.PREMIUM_100 -> 2.33
        FuelGrade.DIESEL, FuelGrade.PREMIUM_DIESEL -> 2.64
        FuelGrade.LPG -> 1.64
    }

/** A figure per 100 km, and the total and distance it comes from. */
data class PerDistance(val total: Double, val km: Double) {
    val per100Km: Double get() = total / km * 100
}

data class DatedValue(val date: LocalDate, val value: Double)

/** The figures of a [log] within a [range]. Money is in the [currency] of the latest fill-up or cost, others are left out. */
class FuelStats(log: FuelLog, costs: List<Cost>, range: FuelRange, today: LocalDate) {
    val entries: List<FuelEntry> = when {
        range.count != null -> log.entries.takeLast(range.count)
        range.years != null -> today.minusYears(range.years).let { start -> log.entries.filter { it.fueling.date > start } }
        else -> log.entries
    }

    val currency: String = log.entries.lastOrNull()?.fueling?.currency ?: costs.maxByOrNull { it.epochDay }?.currency ?: "EUR"

    private val tanks = entries.mapNotNull { entry -> entry.tank?.let { entry.fueling.date to it } }

    val consumption: PerDistance? = perDistance { it.liters }
    val co2: PerDistance? = perDistance { it.co2Kg }
    val fuelCosts: PerDistance? = perDistance { it.price(currency) }

    val consumptions: List<DatedValue> = values { it.litersPer100Km }
    val prices: List<DatedValue> = entries.mapNotNull { (fueling) ->
        fueling.pricePerLiter?.takeIf { fueling.currency == currency }?.let { DatedValue(fueling.date, it) }
    }
    val costsPer100Km: List<DatedValue> = values { tank -> tank.price(currency)?.let { it / tank.km * 100 } }
    val distances: List<DatedValue> = values { it.km }

    /** What all litres with a price cost on average. */
    val pricePerLiter: Double? = entries.map { it.fueling }.filter { it.price != null && it.currency == currency && it.liters > 0.0 }
        .takeIf { it.isNotEmpty() }?.let { paid -> paid.sumOf { it.price ?: 0.0 } / paid.sumOf { it.liters } }

    val byTires: Map<Tires, PerDistance> = consumptionBy(Tires.entries) { setOfNotNull(it.tires) }

    /** A tank with several kinds of roads counts for each of them. */
    val byRoads: Map<RoadKind, PerDistance> = consumptionBy(RoadKind.entries) { it.roads }
    val byStyle: Map<DrivingStyle, PerDistance> = consumptionBy(DrivingStyle.entries) { setOfNotNull(it.style) }

    /** What was spent on fuel and on each kind of cost, with the most expensive first. Fuel has no kind. */
    val spending: List<Pair<CostKind?, Double>>

    init {
        val start = when {
            range.years != null -> today.minusYears(range.years).plusDays(1)
            // Without anything left out, costs from before the first fill-up count too.
            entries.size < log.entries.size -> entries.first().fueling.date
            else -> null
        }
        val counted = costs.filter { it.currency == currency && (start == null || it.date >= start) }
        val fuel = entries.filter { it.fueling.currency == currency }.sumOf { it.fueling.price ?: 0.0 }
        val byKind: List<Pair<CostKind?, Double>> = counted.groupBy { it.kind }.map { (kind, of) -> kind to of.sumOf { it.amount } }
        spending = (byKind + listOfNotNull((null to fuel).takeIf { fuel > 0.0 })).sortedByDescending { it.second }
    }

    private fun values(value: (FuelTank) -> Double?) = tanks.mapNotNull { (date, tank) -> value(tank)?.let { DatedValue(date, it) } }

    private fun perDistance(tanks: List<FuelTank> = this.tanks.map { it.second }, amount: (FuelTank) -> Double?): PerDistance? {
        val known = tanks.mapNotNull { tank -> amount(tank)?.let { it to tank.km } }
        return if (known.isEmpty()) null else PerDistance(known.sumOf { it.first }, known.sumOf { it.second })
    }

    /** By what was entered when the tank was full again, which is about the way there. */
    private fun <T> consumptionBy(all: List<T>, of: (Fueling) -> Set<T>): Map<T, PerDistance> = buildMap {
        all.forEach { key ->
            perDistance(tanks.map { it.second }.filter { key in of(it.fuelings.last()) }) { it.liters }?.let { put(key, it) }
        }
    }
}
