package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.WeatherReading
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class TemperatureConsumptionTest {
    private val start = LocalDate.of(2026, 1, 1).toEpochDay()

    private fun fill(day: Long, liters: Double) = Fueling("f$day", "car", start + day, liters, tripKm = 500.0)

    private fun trip(day: Long, km: Double, celsius: Double?) = Trip(
        id = "t$day-$km",
        startUtcMs = (start + day) * 86_400_000L + 36_000_000L,
        stats = TripStats(distanceMeters = km * 1_000),
        weather = celsius?.let { TripWeather(listOf(WeatherReading(0, it - 1, 0.0, 0.0, 0.0, 0), WeatherReading(0, it + 1, 0.0, 0.0, 0.0, 0))) },
    )

    private fun of(fuelings: List<Fueling>, trips: List<Trip>) =
        TemperatureConsumption.of(FuelStats(FuelLog(fuelings), emptyList(), FuelRange.ALL, LocalDate.of(2026, 12, 31)).tanks, trips)

    @Test
    fun weighsTheTripsOfEachTankByDistance() {
        val fuelings = listOf(fill(0, 40.0), fill(5, 20.0).copy(isFull = false), fill(10, 20.0), fill(20, 30.0))
        val found = of(fuelings, listOf(trip(1, 300.0, 0.0), trip(7, 100.0, 8.0), trip(8, 50.0, null), trip(15, 100.0, 20.0)))
        // The second tank only has the weather of a fifth of its distance.
        assertEquals(listOf(TankWeather(LocalDate.of(2026, 1, 11), 2.0, 4.0)), found.tanks)
        assertNull(found.trend)
    }

    @Test
    fun findsHowMuchMoreColdTakes() {
        val fuelings = listOf(fill(0, 40.0)) + (1L..5L).map { fill(it * 10, 40.0 - it) }
        val trips = (1L..5L).map { trip(it * 10 - 5, 400.0, it * 4.0) }
        val trend = of(fuelings, trips).trend!!
        // One litre less per 500 km for every 4 degrees.
        assertEquals(0.5, trend.per10Colder, 1e-9)
        assertEquals(7.8, trend.litersAt(4.0), 1e-9)
        assertNull(of(fuelings.dropLast(1), trips).trend)
        assertNull(of(fuelings, (1L..5L).map { trip(it * 10 - 5, 400.0, 10.0 + it) }).trend)
    }
}
