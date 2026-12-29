package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import kotlin.test.assertEquals
import org.junit.Test

class MilestonesTest {
    private val day = 24 * 60 * 60 * 1000L

    private fun trip(number: Int, km: Double = 10.0, countries: List<String> = listOf("DE")) =
        Trip(id = "t$number", startUtcMs = number * day, countries = countries, stats = TripStats(distanceMeters = km * 1_000))

    private fun keys(trips: List<Trip>) = Milestones.of(trips).map { it.key to it.trip.id }

    @Test
    fun findsDistancesAndTripCountsWithTheNewestFirst() {
        val trips = List(200) { trip(it + 1, km = 100.0) }.shuffled()
        assertEquals(listOf("trips:200" to "t200", "km:20000" to "t200", "trips:100" to "t100", "km:10000" to "t100"), keys(trips))
    }

    @Test
    fun oneTripCanReachSeveralDistances() {
        assertEquals(listOf("km:20000" to "t1", "km:10000" to "t1"), keys(listOf(trip(1, km = 25_000.0))))
    }

    @Test
    fun theFirstCountryIsHome() {
        val trips = listOf(trip(1, countries = emptyList()), trip(2), trip(3, countries = listOf("DE", "AT", "IT", "AT")), trip(4, countries = listOf("AT", "DE")))
        assertEquals(listOf("country:IT" to "t3", "country:AT" to "t3"), keys(trips))
        assertEquals(listOf("country:AT" to "t1"), keys(listOf(trip(1, countries = listOf("DE", "AT")))))
    }

    @Test
    fun theLongestTripCountsOnceThereAreSomeToCompare() {
        val trips = List(10) { trip(it + 1, km = 10.0 + it) } + trip(11, km = 19.0) + trip(12, km = 50.0) + trip(13, km = 49.0)
        assertEquals(listOf("longest:t12" to "t12"), keys(trips))
    }

    @Test
    fun tellsOnlyAboutWhatIsNewAndRecent() {
        val milestones = Milestones.of(List(200) { trip(it + 1, km = 100.0) })
        val now = 201 * day
        assertEquals(listOf("trips:200"), Milestones.news(milestones, setOf("km:20000"), newTrips = 1, now).map { it.key })
        assertEquals(emptyList(), Milestones.news(milestones, emptySet(), newTrips = 200, now))
        assertEquals(emptyList(), Milestones.news(milestones, emptySet(), newTrips = 1, 210 * day))
    }
}
