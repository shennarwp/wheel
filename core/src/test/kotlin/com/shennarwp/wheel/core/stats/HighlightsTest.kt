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

    private fun find(wanted: WidgetHighlight, trips: List<Trip>, newRoads: Map<String, Double> = emptyMap(), fuelings: List<Fueling> = emptyList(), on: LocalDate = today, hour: Int = 13, turn: Int = 0, lastEnd: Long? = null) =
        Highlights(trips, newRoads, car, fuelings, on, on.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), turn, lastEnd).find(wanted)

    private fun turns(trips: List<Trip>, on: LocalDate = today, hour: Int = 20) = List(40) { find(WidgetHighlight.DEFAULT, trips, on = on, hour = hour, turn = it) }

    @Test
    fun aRecordStaysForADayAndThenTakesTurnsForTwo() {
        val record = trip(today, km = 612.0)
        val news = Highlight.News(Milestone.LongestTrip(record, 612_000.0))
        assertEquals(setOf<Highlight?>(news), turns(old + record).toSet())
        listOf(1L, 2L).forEach { days ->
            val later = turns(old + record, on = today.plusDays(days))
            assertTrue(news in later)
            assertTrue(later.toSet().size > 3)
        }
        assertTrue(news !in turns(old + record, on = today.plusDays(3)))
    }

    @Test
    fun aNewLongestDayIsARecordToo() {
        val day = List(3) { trip(today, km = 100.0, id = "part$it") }
        val found = assertIs<Highlight.OfPeriod>(find(WidgetHighlight.DEFAULT, old + day))
        assertEquals(WidgetHighlight.LONGEST_DAY, found.kind)
        assertTrue(found.isNew)
    }

    @Test
    fun aTripStaysForTwoHoursAndThenTakesTurnsUntilMidnight() {
        val last = trip(today)
        val shown = Highlight.OfTrip(WidgetHighlight.LAST_TRIP, last)
        assertEquals(setOf<Highlight?>(shown), turns(old + last, hour = 14).toSet())
        val later = turns(old + last, hour = 15)
        assertTrue(shown in later)
        assertTrue(later.toSet().size > 3)
        assertTrue(shown !in turns(old + last, on = today.plusDays(1)))
    }

    @Test
    fun aLongestWeekTakesTurnsFromTheStart() {
        // Three trips from Wednesday to Friday, none of which is a record of its own.
        val week = List(3) { trip(LocalDate.of(2026, 3, 25).plusDays(it.toLong()), km = 150.0) }
        val shown = turns(old + week, on = LocalDate.of(2026, 3, 27))
        assertTrue(shown.any { it is Highlight.OfPeriod && it.kind == WidgetHighlight.LONGEST_WEEK && it.isNew })
        assertTrue(shown.toSet().size > 3)
    }

    @Test
    fun aRecordOfTodayStaysDespiteOtherNews() {
        // The trip of yesterday passes the first 10,000 km.
        val milestone = trip(today.minusDays(1), km = 10_000.0 - old.sumOf { it.stats!!.distanceMeters } / 1_000)
        val day = List(70) { trip(today, km = 100.0, id = "part$it") }
        val shown = turns(old + milestone + day).toSet()
        assertEquals(WidgetHighlight.LONGEST_DAY, assertIs<Highlight.OfPeriod>(shown.single()).kind)
    }

    @Test
    fun aNewRecordIsNotShownTwiceInARow() {
        val shown = turns(old + trip(today.minusDays(1), km = 612.0))
        fun tripOf(highlight: Highlight?) = when (highlight) {
            is Highlight.News -> highlight.milestone.trip
            is Highlight.OfTrip -> highlight.trip
            else -> null
        }
        shown.zipWithNext { one, next -> assertTrue(tripOf(one) == null || tripOf(one) != tripOf(next)) }
    }

    @Test
    fun aTripInTheFutureDoesNotStay() {
        val future = trip(today.plusYears(1), km = 900.0)
        assertTrue(turns(old + future).toSet().size > 3)
        assertTrue(turns(old + future).none { it is Highlight.News })
        val last = trip(today)
        assertEquals(Highlight.OfTrip(WidgetHighlight.LAST_TRIP, last), find(WidgetHighlight.DEFAULT, old + future + last))
    }

    @Test
    fun aTripWithAGapStaysForTwoHoursAfterItsEnd() {
        val last = trip(today)
        val end = last.startUtcMs + 5 * 60 * 60 * 1_000
        fun shown(hour: Int) = List(10) { find(WidgetHighlight.DEFAULT, old + last, hour = hour, turn = it, lastEnd = end) }.toSet()
        assertEquals(setOf<Highlight?>(Highlight.OfTrip(WidgetHighlight.LAST_TRIP, last)), shown(18))
        assertTrue(shown(19).size > 3)
    }

    @Test
    fun everyTurnShowsAnotherFigure() {
        val shown = turns(old)
        shown.zipWithNext { one, next -> assertNotEquals(one, next) }
        // All records have their turn: the longest trip, day and week, and the next milestone between them.
        assertEquals(4, shown.toSet().size)
    }

    @Test
    fun fewTripsShowTheLastOneOrTheNextMilestone() {
        assertNull(find(WidgetHighlight.DEFAULT, emptyList()))
        val trips = old.take(2)
        turns(trips).forEach { assertIs<Highlight.NextDistance>(it) }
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
