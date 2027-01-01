package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WidgetHighlight
import java.time.LocalDate
import java.time.MonthDay
import java.time.YearMonth
import kotlin.math.abs

/** Something worth showing about the trips or the fuel. */
sealed interface Highlight {
    /** A milestone of the last few days. */
    data class News(val milestone: Milestone) : Highlight

    /** The trip that holds the record of this [kind], or just the last one. A record [isNew] for a few days. */
    data class OfTrip(val kind: WidgetHighlight, val trip: Trip, val isNew: Boolean = false) : Highlight

    /** The longest day or week. */
    data class OfPeriod(val kind: WidgetHighlight, val period: TripPeriod, val isNew: Boolean = false) : Highlight

    /** The distance of this month, and that of the month before up to the same day, which is [until]. */
    data class MonthComparison(val meters: Double, val previousMeters: Double, val until: LocalDate) : Highlight

    /** A part of the distance of this month: on new roads or at night. */
    data class MonthDistance(val kind: WidgetHighlight, val meters: Double, val ofMeters: Double) : Highlight

    /** A part of the time of this month. */
    data class Standing(val seconds: Double, val ofSeconds: Double) : Highlight

    /** The next distance or number of trips, whichever is closer. */
    data class NextDistance(val km: Int, val leftMeters: Double) : Highlight

    data class NextTripCount(val count: Int, val left: Int) : Highlight

    data class LastTank(val vehicle: Vehicle, val date: LocalDate, val tank: FuelTank) : Highlight

    /** The fuel of this month. */
    data class FuelCost(val vehicle: Vehicle, val price: Double, val currency: String, val liters: Double) : Highlight

    data class NextFillUp(val vehicle: Vehicle, val km: Double) : Highlight

    /** A [trip] on the same date, some [years] ago. */
    data class OnThisDay(val trip: Trip, val years: Int) : Highlight
}

/** The latest trip that had started by [nowUtcMs]. An import or a wrong clock can bring trips with a date in the future. */
fun List<Trip>.latestStarted(nowUtcMs: Long): Trip? = filter { it.startUtcMs <= nowUtcMs }.maxByOrNull { it.startUtcMs }

/**
 * Finds highlights in all [trips] as of [today] and [nowUtcMs]. The fuel is that of one [vehicle]. The default goes on to the next one
 * with every [turn]. The [latestStarted] trip ended at [lastEndUtcMs], if that is known.
 */
class Highlights(
    private val trips: List<Trip>,
    private val newRoadMeters: Map<String, Double>,
    private val vehicle: Vehicle?,
    private val fuelings: List<Fueling>,
    private val today: LocalDate,
    private val nowUtcMs: Long,
    private val turn: Int,
    private val lastEndUtcMs: Long? = null,
) {
    private val records by lazy { TripRecords.of(trips) }
    private val thisMonth = trips.filter { YearMonth.from(it.localDate) == YearMonth.from(today) }
    private val fuelLog by lazy { FuelLog(fuelings) }

    /** The [wanted] one, or the default if there is nothing to show for it. Null only without trips and fuel. */
    fun find(wanted: WidgetHighlight): Highlight? = of(wanted) ?: default()

    /** A record of today and a trip that has just ended stay for a while. Later, they take turns with the other figures. */
    private fun default(): Highlight? {
        val allNews = news()
        allNews.firstOrNull(::isOfToday)?.let { return it }
        val news = allNews.firstOrNull()
        val last = trips.latestStarted(nowUtcMs)?.let { Highlight.OfTrip(WidgetHighlight.LAST_TRIP, it) }
        if (last != null && nowUtcMs - endUtcMs(last.trip) < JUST_ENDED_MS) return last
        val figures = listOfNotNull(news, last?.takeIf { it.trip.localDate == today }) + CHANGING.mapNotNull(::of)
        val records = if (trips.size > Milestones.TRIPS_BEFORE_LONGEST) (RECORDS - setOfNotNull(news?.let(::recordOf))).mapNotNull(::of) else emptyList()
        val count = figures.size + if (records.isEmpty()) 0 else 1
        if (count == 0) return last ?: of(WidgetHighlight.LAST_TRIP)
        // One of the records comes after the other figures, and the next one in the next round.
        return figures.getOrNull(turn.mod(count)) ?: records[turn.floorDiv(count).mod(records.size)]
    }

    /** A week can be the longest for days, so that one never stays. */
    private fun isOfToday(news: Highlight): Boolean = when (news) {
        is Highlight.News -> news.milestone.trip.localDate == today
        is Highlight.OfTrip -> news.trip.localDate == today
        is Highlight.OfPeriod -> news.kind == WidgetHighlight.LONGEST_DAY && news.period.from == today
        else -> false
    }

    /** The record that [news] is about, which would otherwise be shown twice in a row. */
    private fun recordOf(news: Highlight): WidgetHighlight? = when (news) {
        is Highlight.News -> WidgetHighlight.LONGEST_TRIP.takeIf { news.milestone is Milestone.LongestTrip }
        is Highlight.OfTrip -> news.kind
        is Highlight.OfPeriod -> news.kind
        else -> null
    }

    /** The duration of a trip lacks the time of gaps in its route. */
    private fun endUtcMs(trip: Trip) = maxOf(lastEndUtcMs ?: 0L, trip.startUtcMs + ((trip.stats?.durationSeconds ?: 0.0) * 1_000).toLong())

    /** Null if there is nothing useful to show. */
    private fun of(kind: WidgetHighlight): Highlight? = when (kind) {
        WidgetHighlight.DEFAULT -> default()
        WidgetHighlight.LAST_TRIP -> ofTrip(kind, trips.maxByOrNull { it.startUtcMs })
        WidgetHighlight.LONGEST_TRIP -> ofTrip(kind, trips.filter { meters(it) > 0.0 }.maxByOrNull(::meters))
        WidgetHighlight.LONGEST_DAY -> records.longestDay?.let { Highlight.OfPeriod(kind, it) }
        WidgetHighlight.LONGEST_WEEK -> records.longestWeek?.let { Highlight.OfPeriod(kind, it) }
        WidgetHighlight.LONGEST_DRIVE -> ofTrip(kind, records.longestDrive)
        WidgetHighlight.MOST_COUNTRIES -> ofTrip(kind, records.mostCountries)
        WidgetHighlight.COLDEST_TRIP -> ofTrip(kind, records.coldest)
        WidgetHighlight.HOTTEST_TRIP -> ofTrip(kind, records.hottest)
        WidgetHighlight.WINDIEST_TRIP -> ofTrip(kind, records.windiest)
        WidgetHighlight.MONTH_COMPARISON -> monthComparison()
        WidgetHighlight.NEW_ROADS -> monthDistance(kind) { newRoadMeters[it.id] }
        WidgetHighlight.NIGHT_DRIVING -> monthDistance(kind) { it.stats?.drive?.nightMeters }
        WidgetHighlight.STANDING_STILL -> standing()
        WidgetHighlight.NEXT_MILESTONE -> nextMilestone()
        WidgetHighlight.LAST_TANK -> vehicle?.let { car ->
            fuelLog.entries.lastOrNull { it.tank != null }?.let { entry -> entry.tank?.let { Highlight.LastTank(car, entry.fueling.date, it) } }
        }
        WidgetHighlight.FUEL_COST -> fuelCost()
        WidgetHighlight.NEXT_FILL_UP -> vehicle?.takeIf { fuelLog.isUpToDate(today) }?.let { car ->
            fuelLog.kmToNextFillUp(car.odometerKm, car.tankLiters)?.let { Highlight.NextFillUp(car, it) }
        }
        WidgetHighlight.ON_THIS_DAY -> onThisDay()
    }

    private fun ofTrip(kind: WidgetHighlight, trip: Trip?) = trip?.let { Highlight.OfTrip(kind, it) }

    /** The milestones and records of the last days. With few trips, almost every one of them would be a record. */
    private fun news(): List<Highlight> {
        fun isRecent(trip: Trip) = trip.localDate > today.minusDays(NEWS_DAYS) && trip.localDate <= today
        val milestones = Milestones.of(trips).filter { isRecent(it.trip) }.map { Highlight.News(it) }
        if (trips.size <= Milestones.TRIPS_BEFORE_LONGEST) return milestones
        val hasWeather = trips.count { it.weather != null } > Milestones.TRIPS_BEFORE_LONGEST
        return milestones + RECORDS.filter { hasWeather || it !in WEATHER }.mapNotNull { kind ->
            when (val record = of(kind)) {
                is Highlight.OfTrip -> if (isRecent(record.trip)) record.copy(isNew = true) else null
                is Highlight.OfPeriod -> if (record.period.trips.any(::isRecent)) record.copy(isNew = true) else null
                else -> null
            }
        }
    }

    private fun monthComparison(): Highlight? {
        val previous = YearMonth.from(today).minusMonths(1)
        val until = previous.atDay(minOf(today.dayOfMonth, previous.lengthOfMonth()))
        val before = trips.filter { it.localDate in previous.atDay(1)..until }.sumOf(::meters)
        val now = thisMonth.sumOf(::meters)
        return if (before < LEAST_METERS || now < LEAST_METERS || abs(now - before) < LEAST_METERS) null else Highlight.MonthComparison(now, before, until)
    }

    private fun monthDistance(kind: WidgetHighlight, part: (Trip) -> Double?): Highlight? {
        val known = thisMonth.filter { part(it) != null }
        val meters = known.sumOf { part(it) ?: 0.0 }
        return if (meters < LEAST_METERS) null else Highlight.MonthDistance(kind, meters, known.sumOf(::meters))
    }

    private fun standing(): Highlight? {
        val known = thisMonth.mapNotNull { it.stats }.filter { it.drive?.standingSeconds != null }
        val seconds = known.sumOf { it.drive?.standingSeconds ?: 0.0 }
        return if (seconds < 60.0) null else Highlight.Standing(seconds, known.sumOf { it.durationSeconds })
    }

    private fun nextMilestone(): Highlight? {
        if (trips.isEmpty()) return null
        val meters = trips.sumOf(::meters)
        val km = ((meters / 1_000 / Milestones.EVERY_KM).toInt() + 1) * Milestones.EVERY_KM
        val left = km * 1_000.0 - meters
        val count = (trips.size / Milestones.EVERY_TRIPS + 1) * Milestones.EVERY_TRIPS
        val tripsLeft = count - trips.size
        val isTripsCloser = tripsLeft.toDouble() / Milestones.EVERY_TRIPS < left / 1_000 / Milestones.EVERY_KM
        return if (isTripsCloser) Highlight.NextTripCount(count, tripsLeft) else Highlight.NextDistance(km, left)
    }

    private fun fuelCost(): Highlight? {
        val car = vehicle ?: return null
        val priced = fuelings.filter { it.price != null && YearMonth.from(it.date) == YearMonth.from(today) }
        val currency = priced.maxByOrNull { it.epochDay }?.currency ?: return null
        val paid = priced.filter { it.currency == currency }
        return Highlight.FuelCost(car, paid.sumOf { it.price ?: 0.0 }, currency, paid.sumOf { it.liters })
    }

    /** The longest trip on this date in the latest year that has one. */
    private fun onThisDay(): Highlight? {
        val sameDay = trips.filter { MonthDay.from(it.localDate) == MonthDay.from(today) && it.localDate.year < today.year }
        val trip = sameDay.maxWithOrNull(compareBy({ it.localDate.year }, ::meters)) ?: return null
        return Highlight.OnThisDay(trip, today.year - trip.localDate.year)
    }

    private fun meters(trip: Trip) = trip.stats?.distanceMeters ?: 0.0

    private companion object {
        const val NEWS_DAYS = 3L

        /** So long after its end, a trip is still shown. */
        const val JUST_ENDED_MS = 2 * 60 * 60 * 1000L

        /** Less than this would be shown as 0 km. */
        const val LEAST_METERS = 1_000.0

        val WEATHER = listOf(WidgetHighlight.COLDEST_TRIP, WidgetHighlight.HOTTEST_TRIP, WidgetHighlight.WINDIEST_TRIP)
        val RECORDS = listOf(
            WidgetHighlight.LONGEST_TRIP,
            WidgetHighlight.LONGEST_DAY,
            WidgetHighlight.LONGEST_WEEK,
            WidgetHighlight.LONGEST_DRIVE,
            WidgetHighlight.MOST_COUNTRIES,
        ) + WEATHER

        val CHANGING = listOf(WidgetHighlight.MONTH_COMPARISON, WidgetHighlight.NEXT_MILESTONE, WidgetHighlight.NEW_ROADS, WidgetHighlight.ON_THIS_DAY)
    }
}
