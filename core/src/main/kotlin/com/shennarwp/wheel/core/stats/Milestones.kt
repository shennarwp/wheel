package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.Trip

/** Something that was reached with a [trip]. The [key] stays the same when older trips are added or deleted, as far as possible. */
sealed interface Milestone {
    val trip: Trip
    val key: String

    /** All trips together are [km] long. */
    data class Distance(override val trip: Trip, val km: Int) : Milestone {
        override val key get() = "km:$km"
    }

    data class TripCount(override val trip: Trip, val count: Int) : Milestone {
        override val key get() = "trips:$count"
    }

    data class NewCountry(override val trip: Trip, val country: String) : Milestone {
        override val key get() = "country:$country"
    }

    data class LongestTrip(override val trip: Trip, val meters: Double) : Milestone {
        override val key get() = "longest:${trip.id}"
    }
}

object Milestones {
    const val EVERY_KM = 10_000
    const val EVERY_TRIPS = 100

    /** With fewer trips before it, almost every trip would be the longest. */
    internal const val TRIPS_BEFORE_LONGEST = 10

    private const val NEWS_MS = 3 * 24 * 60 * 60 * 1000L

    /** More new trips than this at once come from a backup or an import. */
    private const val MOST_NEW_TRIPS = 3

    /** All milestones of [trips], with the newest first. The country of the first trip is home, and not a new one. */
    fun of(trips: List<Trip>): List<Milestone> {
        val milestones = mutableListOf<Milestone>()
        val countries = mutableSetOf<String>()
        var meters = 0.0
        var longest = 0.0
        var nextKm = EVERY_KM
        trips.sortedBy { it.startUtcMs }.forEachIndexed { index, trip ->
            val distance = trip.stats?.distanceMeters ?: 0.0
            meters += distance
            while (meters >= nextKm * 1_000.0) {
                milestones += Milestone.Distance(trip, nextKm)
                nextKm += EVERY_KM
            }
            val count = index + 1
            if (count % EVERY_TRIPS == 0) milestones += Milestone.TripCount(trip, count)
            val isFirst = countries.isEmpty()
            trip.countries.distinct().filter { countries.add(it) }.drop(if (isFirst) 1 else 0).forEach { milestones += Milestone.NewCountry(trip, it) }
            if (distance > longest) {
                if (index >= TRIPS_BEFORE_LONGEST) milestones += Milestone.LongestTrip(trip, distance)
                longest = distance
            }
        }
        return milestones.asReversed()
    }

    /**
     * Those to tell about: of a recent trip, and not among the [seen] keys. There are none while [newTrips] is so high that the trips were
     * brought in from elsewhere.
     */
    fun news(milestones: List<Milestone>, seen: Set<String>, newTrips: Int, nowUtcMs: Long): List<Milestone> =
        if (newTrips > MOST_NEW_TRIPS) emptyList() else milestones.filter { it.key !in seen && nowUtcMs - it.trip.startUtcMs < NEWS_MS }
}
