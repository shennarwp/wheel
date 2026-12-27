package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip
import java.time.LocalDate

/** What a tank that was full again on [date] lasted for, at the average temperature of the trips with it. */
data class TankWeather(val date: LocalDate, val temperatureC: Double, val litersPer100Km: Double)

/** How the consumption of a vehicle goes with the temperature. [tanks] are in the order of their dates. */
class TemperatureConsumption(val tanks: List<TankWeather>) {
    /** The straight line closest to all tanks. Null while there are too few, or all at about the same temperature. */
    val trend: Trend? = run {
        if (tanks.size < MIN_TANKS || tanks.maxOf { it.temperatureC } - tanks.minOf { it.temperatureC } < MIN_SPREAD_C) return@run null
        val temperature = tanks.map { it.temperatureC }.average()
        val liters = tanks.map { it.litersPer100Km }.average()
        val slope = tanks.sumOf { (it.temperatureC - temperature) * (it.litersPer100Km - liters) } /
            tanks.sumOf { (it.temperatureC - temperature) * (it.temperatureC - temperature) }
        Trend(liters - slope * temperature, slope)
    }

    data class Trend(val litersAtZero: Double, val litersPerDegree: Double) {
        fun litersAt(temperatureC: Double): Double = litersAtZero + litersPerDegree * temperatureC

        /** The additional consumption when it is 10 °C colder. Less than 0 if it goes down. */
        val per10Colder: Double get() = -10 * litersPerDegree
    }

    companion object {
        const val MIN_TANKS = 5
        const val MIN_SPREAD_C = 5.0

        /** So much of the distance of a tank has to be covered by trips with their weather. */
        private const val MIN_SHARE = 0.25

        /** The [trips] have to be those of the vehicle. Those on the days of the two fill-ups count, since their order is unknown. */
        fun of(tanks: List<Pair<LocalDate, FuelTank>>, trips: List<Trip>): TemperatureConsumption {
            val known = trips.filter { it.weather != null && (it.stats?.distanceMeters ?: 0.0) > 0.0 }.map { it.localDate to it }
            return TemperatureConsumption(
                tanks.mapNotNull { (date, tank) ->
                    val driven = known.filter { (day) -> day >= tank.since && day <= date }.map { it.second }
                    val meters = driven.sumOf { it.stats?.distanceMeters ?: 0.0 }
                    if (meters < tank.km * 1_000 * MIN_SHARE || meters == 0.0) return@mapNotNull null
                    // Long trips use more of the tank, so they count for more.
                    val degreeMeters = driven.sumOf { (it.weather?.averageTemperatureC ?: 0.0) * (it.stats?.distanceMeters ?: 0.0) }
                    TankWeather(date, degreeMeters / meters, tank.litersPer100Km)
                },
            )
        }
    }
}
