package com.shennarwp.wheel.core.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable

/** Something to do for a vehicle on a date, at a distance on its odometer, or at whichever comes first. */
@Serializable
data class Reminder(
    val id: String,
    val vehicleId: String,
    val note: String,
    val epochDay: Long? = null,
    /** From how many days before the date on it counts as due. */
    val daysBefore: Int = 7,
    val repeatMonths: Int = 0,
    val odometerKm: Double? = null,
    val repeatKm: Double = 0.0,
    /** When a reminder that doesn't repeat was done. */
    val doneEpochDay: Long? = null,
    /** Where its progress starts if it doesn't repeat. */
    val createdEpochDay: Long,
    val createdKm: Double? = null,
) {
    val date: LocalDate? get() = epochDay?.let(LocalDate::ofEpochDay)

    val isDone: Boolean get() = doneEpochDay != null

    private val repeatsByDate get() = epochDay != null && repeatMonths > 0

    private val repeatsByDistance get() = odometerKm != null && repeatKm > 0.0

    val repeats: Boolean get() = repeatsByDate || repeatsByDistance

    /**
     * This reminder after it was done [today] with [km] on the odometer. A date or a distance goes on from where it was due,
     * so that being late or early doesn't move the ones after it. With both, whichever comes first was the reason, and both
     * count from now on.
     */
    fun done(today: LocalDate, km: Double?): Reminder {
        if (!repeats) return copy(doneEpochDay = today.toEpochDay())
        val hasBoth = epochDay != null && odometerKm != null
        val nextDate = date?.takeIf { repeatsByDate }?.let { due ->
            if (hasBoth) today.plusMonths(repeatMonths.toLong()) else generateSequence(1L) { it + 1 }.map { due.plusMonths(it * repeatMonths) }.first { it > today }
        }
        val nextKm = odometerKm?.takeIf { repeatsByDistance }?.let { due ->
            val now = km ?: due
            if (hasBoth) Math.floor(now) + repeatKm else due + repeatKm * (Math.floor((now - due) / repeatKm) + 1).coerceAtLeast(1.0)
        }
        return copy(epochDay = nextDate?.toEpochDay(), odometerKm = nextKm)
    }

    fun status(today: LocalDate, km: Double?): ReminderStatus {
        val daysLeft = date?.let { ChronoUnit.DAYS.between(today, it) }
        val kmLeft = odometerKm?.let { due -> km?.let { due - it } }
        val byDate = date?.let { due ->
            val start = if (repeatMonths > 0) due.minusMonths(repeatMonths.toLong()).toEpochDay() else createdEpochDay
            progress(start.toDouble(), due.toEpochDay().toDouble(), today.toEpochDay().toDouble())
        }
        val byDistance = odometerKm?.let { due -> km?.let { progress(if (repeatKm > 0.0) due - repeatKm else createdKm ?: it, due, it) } }
        return ReminderStatus(this, daysLeft, kmLeft, maxOf(byDate ?: 0.0, byDistance ?: 0.0))
    }

    private fun progress(start: Double, due: Double, now: Double): Double =
        if (now >= due) 1.0 else ((now - start) / (due - start)).coerceIn(0.0, 1.0)
}

/** How far off a reminder is. What is left is below zero once it is late, and null if it doesn't depend on that. */
data class ReminderStatus(val reminder: Reminder, val daysLeft: Long?, val kmLeft: Double?, val progress: Double) {
    val isDueByDate: Boolean get() = !reminder.isDone && daysLeft != null && daysLeft <= reminder.daysBefore

    val isDueByDistance: Boolean get() = !reminder.isDone && kmLeft != null && kmLeft <= 0.0

    val isDue: Boolean get() = isDueByDate || isDueByDistance

    /** Whether the date or the distance itself has been reached. */
    val isReached: Boolean get() = isDueByDistance || (isDueByDate && daysLeft != null && daysLeft <= 0)

    companion object {
        /** The most urgent first, also among those of several vehicles. */
        val byUrgency: Comparator<ReminderStatus> =
            compareByDescending<ReminderStatus> { it.isReached }.thenByDescending { it.isDue }.thenBy { if (it.isDue) it.daysLeft ?: 0L else 0L }.thenByDescending { it.progress }

        /** The reminders that aren't done, with the most urgent first. */
        fun of(reminders: List<Reminder>, today: LocalDate, km: Double?): List<ReminderStatus> = reminders
            .filterNot { it.isDone }
            .map { it.status(today, km) }
            .sortedWith(byUrgency)
    }
}
