package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.DriveFigures
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WidgetHighlight
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class HighlightsTest {
    private val today = LocalDate.of(2026, 3, 30)
    private val car = Vehicle("car", odometerKm = 1_600.0)

    private fun trip(date: LocalDate, km: Double = 10.0, drive: DriveFigures? = null, id: String = date.toString()) = Trip(
        id = id,
        startUtcMs = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        countries = listOf("DE"),
        stats = TripStats(distanceMeters = km * 1_000, durationSeconds = km * 60, drive = drive),
    )

    /** Far back, and the first of them is the longest. */
    private val old = List(20) { trip(LocalDate.of(2024, 5, 1).plusDays(it * 9L), km = 200.0 - it) }

    private fun find(wanted: WidgetHighlight, trips: List<Trip>, newRoads: Map<String, Double> = emptyMap(), fuelings: List<Fueling> = emptyList(), on: LocalDate = today) =
        Highlights(trips, newRoads, car, fuelings, on).find(wanted)

    @Test
    fun aRecordIsShownForThreeDays() {
        val record = trip(today.minusDays(2), km = 612.0)
        val trips = old + record + trip(today)
        val news = assertIs<Highlight.News>(find(WidgetHighlight.DEFAULT, trips))
        assertEquals(Milestone.LongestTrip(record, 612_000.0), news.milestone)
        assertTrue(find(WidgetHighlight.DEFAULT, trips, on = today.plusDays(1)) !is Highlight.News)
    }

    @Test
    fun aNewLongestDayIsARecordToo() {
        val day = List(3) { trip(today, km = 100.0, id = "part$it") }
        val found = assertIs<Highlight.OfPeriod>(find(WidgetHighlight.DEFAULT, old + day))
        assertEquals(WidgetHighlight.LONGEST_DAY, found.kind)
        assertTrue(found.isNew)
    }

    @Test
    fun theTripOfTodayComesBeforeOtherFigures() {
        val last = trip(today)
        assertEquals(Highlight.OfTrip(WidgetHighlight.LAST_TRIP, last), find(WidgetHighlight.DEFAULT, old + last))
    }

    @Test
    fun theDefaultChangesEveryDay() {
        val days = List(40) { find(WidgetHighlight.DEFAULT, old, on = today.plusDays(it.toLong())) }
        days.zipWithNext { one, next -> if (one !is Highlight.NextDistance && one !is Highlight.NextTripCount) assertNotEquals(one, next) }
        assertTrue(days.filterIsInstance<Highlight.OfTrip>().map { it.kind }.distinct().size + days.filterIsInstance<Highlight.OfPeriod>().map { it.kind }.distinct().size >= 3)
    }

    @Test
    fun fewTripsShowTheLastOneOrTheNextMilestone() {
        assertNull(find(WidgetHighlight.DEFAULT, emptyList()))
        val trips = old.take(2)
        List(10) { find(WidgetHighlight.DEFAULT, trips, on = today.plusDays(it.toLong())) }.forEach { assertIs<Highlight.NextDistance>(it) }
    }

    @Test
    fun aChoiceWithoutDataShowsTheDefault() {
        val last = trip(today)
        listOf(WidgetHighlight.MOST_COUNTRIES, WidgetHighlight.COLDEST_TRIP, WidgetHighlight.NEXT_FILL_UP, WidgetHighlight.NEW_ROADS, WidgetHighlight.ON_THIS_DAY)
            .forEach { assertEquals(Highlight.OfTrip(WidgetHighlight.LAST_TRIP, last), find(it, old + last)) }
    }

    @Test
    fun aChosenRecordStays() {
        val trips = old + trip(today)
        assertEquals(Highlight.OfTrip(WidgetHighlight.LONGEST_TRIP, old.first()), find(WidgetHighlight.LONGEST_TRIP, trips))
        assertEquals(old.first().localDate, assertIs<Highlight.OfPeriod>(find(WidgetHighlight.LONGEST_DAY, trips)).period.from)
    }

    @Test
    fun comparesWithTheSameDaysOfLastMonth() {
        val trips = listOf(trip(LocalDate.of(2026, 2, 10), km = 100.0), trip(LocalDate.of(2026, 2, 28), km = 50.0), trip(LocalDate.of(2026, 3, 5), km = 180.0))
        // February is shorter.
        assertEquals(Highlight.MonthComparison(180_000.0, 150_000.0, LocalDate.of(2026, 2, 28)), find(WidgetHighlight.MONTH_COMPARISON, trips))
        assertEquals(Highlight.MonthComparison(180_000.0, 100_000.0, LocalDate.of(2026, 2, 20)), find(WidgetHighlight.MONTH_COMPARISON, trips, on = LocalDate.of(2026, 3, 20)))
    }

    @Test
    fun addsUpThisMonth() {
        val first = trip(LocalDate.of(2026, 3, 1), km = 40.0, drive = DriveFigures(nightMeters = 10_000.0, standingSeconds = 300.0))
        val second = trip(LocalDate.of(2026, 3, 2), km = 60.0, drive = DriveFigures(nightMeters = 5_000.0, standingSeconds = 300.0))
        val trips = listOf(trip(LocalDate.of(2026, 2, 28), km = 500.0, drive = DriveFigures(nightMeters = 90_000.0)), first, second)
        assertEquals(Highlight.MonthDistance(WidgetHighlight.NIGHT_DRIVING, 15_000.0, 100_000.0), find(WidgetHighlight.NIGHT_DRIVING, trips))
        assertEquals(Highlight.Standing(600.0, 6_000.0), find(WidgetHighlight.STANDING_STILL, trips))
        // The second trip is not worked out yet.
        assertEquals(Highlight.MonthDistance(WidgetHighlight.NEW_ROADS, 20_000.0, 40_000.0), find(WidgetHighlight.NEW_ROADS, trips, newRoads = mapOf(first.id to 20_000.0)))
    }

    @Test
    fun theNextMilestoneIsTheCloserOne() {
        assertEquals(Highlight.NextTripCount(100, 80), find(WidgetHighlight.NEXT_MILESTONE, old.map { it.copy(stats = null) }))
        assertEquals(Highlight.NextDistance(20_000, 1_000_000.0), find(WidgetHighlight.NEXT_MILESTONE, List(10) { trip(today.minusDays(it.toLong()), km = 1_900.0) }))
    }

    @Test
    fun findsTheSameDateInTheLatestYear() {
        val lastYear = trip(today.minusYears(1))
        val trips = listOf(trip(today.minusYears(2), km = 300.0), lastYear, trip(today.minusYears(1), km = 5.0, id = "short"), trip(today.minusYears(1).plusDays(1)))
        assertEquals(Highlight.OnThisDay(lastYear, 1), find(WidgetHighlight.ON_THIS_DAY, trips))
    }

    @Test
    fun fuelIsThatOfTheVehicle() {
        fun fueling(date: LocalDate, odometerKm: Double, price: Double) = Fueling("$date", "car", date.toEpochDay(), liters = 40.0, odometerKm = odometerKm, price = price, isStart = odometerKm == 0.0)
        val fuelings = listOf(fueling(LocalDate.of(2026, 2, 1), 0.0, 60.0), fueling(LocalDate.of(2026, 3, 1), 500.0, 70.0), fueling(LocalDate.of(2026, 3, 20), 1_500.0, 80.0))
        assertEquals(Highlight.FuelCost(car, 150.0, "EUR", 80.0), find(WidgetHighlight.FUEL_COST, old, fuelings = fuelings))
        val tank = assertIs<Highlight.LastTank>(find(WidgetHighlight.LAST_TANK, old, fuelings = fuelings))
        assertEquals(4.0, tank.tank.litersPer100Km, 1e-9)
        // 80 l in 1500 km, and 100 km since.
        assertEquals(650.0, assertIs<Highlight.NextFillUp>(find(WidgetHighlight.NEXT_FILL_UP, old, fuelings = fuelings)).km, 1e-6)
    }
}
