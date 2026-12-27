package com.shennarwp.wheel.core.model

import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

class ReminderTest {
    private val today = LocalDate.of(2025, 6, 10)

    private fun byDate(date: LocalDate, repeatMonths: Int = 0) =
        Reminder("r", "car", "Do it", date.toEpochDay(), repeatMonths = repeatMonths, createdEpochDay = today.minusDays(10).toEpochDay())

    private fun byDistance(km: Double, repeatKm: Double = 0.0) =
        Reminder("r", "car", "Do it", odometerKm = km, repeatKm = repeatKm, createdEpochDay = today.toEpochDay(), createdKm = 1_000.0)

    @Test
    fun isDueSomeDaysBeforeItsDate() {
        fun state(days: Long) = byDate(today.plusDays(days)).status(today, null).let { it.isDue to it.isReached }
        assertEquals(listOf(false to false, true to false, true to true, true to true), listOf(8L, 7L, 0L, -1L).map(::state))
        assertEquals(false, byDate(today).copy(doneEpochDay = today.toEpochDay()).status(today, null).isDue)
    }

    @Test
    fun isDueAtItsDistance() {
        assertEquals(listOf(false, true, true), listOf(1_999.0, 2_000.0, 2_001.0).map { byDistance(2_000.0).status(today, it).isDue })
        // Without an odometer, nothing is known.
        assertEquals(false, byDistance(2_000.0).status(today, null).isDue)
    }

    @Test
    fun showsHowMuchOfTheTimeOrDistanceIsOver() {
        assertEquals(0.5, byDate(today.plusDays(10)).status(today, null).progress)
        assertEquals(0.25, byDistance(2_000.0).status(today, 1_250.0).progress)
        assertEquals(0.75, byDistance(9_000.0, repeatKm = 4_000.0).status(today, 8_000.0).progress)
        val both = byDistance(2_000.0).copy(epochDay = today.plusDays(10).toEpochDay(), createdEpochDay = today.minusDays(30).toEpochDay())
        assertEquals(0.75, both.status(today, 1_250.0).progress)
    }

    @Test
    fun oneThatDoesNotRepeatIsDone() {
        assertEquals(today.toEpochDay(), byDate(today).done(today, 5.0).doneEpochDay)
    }

    @Test
    fun seriesGoOnFromWhereTheyWereDue() {
        assertEquals(LocalDate.of(2026, 6, 1), byDate(LocalDate.of(2025, 6, 1), 12).done(today, null).date)
        // Early, late by more than one interval, and on the day.
        assertEquals(LocalDate.of(2025, 8, 1), byDate(LocalDate.of(2025, 7, 1), 1).done(today, null).date)
        assertEquals(LocalDate.of(2025, 6, 30), byDate(LocalDate.of(2025, 1, 30), 1).done(today, null).date)
        assertEquals(LocalDate.of(2025, 7, 10), byDate(today, 1).done(today, null).date)
        assertEquals(
            listOf(117_000.0, 117_000.0, 117_000.0, 123_000.0),
            listOf(110_000.0, 111_000.0, 116_999.0, 117_000.0).map { byDistance(111_000.0, 6_000.0).done(today, it).odometerKm },
        )
    }

    @Test
    fun withDateAndDistanceBothCountFromNowOn() {
        val both = byDistance(60_000.0, 15_000.0).copy(epochDay = today.plusDays(3).toEpochDay(), repeatMonths = 12)
        val next = both.done(today, 52_000.7)
        assertEquals(LocalDate.of(2026, 6, 10) to 67_000.0, next.date to next.odometerKm)
        // One that doesn't repeat isn't due again.
        assertEquals(null, both.copy(repeatKm = 0.0).done(today, 61_000.0).odometerKm)
    }

    @Test
    fun theMostUrgentComesFirst() {
        val late = byDate(today.minusDays(3)).copy(id = "late")
        val soon = byDate(today.plusDays(3)).copy(id = "soon")
        val reached = byDistance(2_000.0).copy(id = "reached")
        val near = byDistance(2_100.0).copy(id = "near")
        val far = byDistance(9_000.0).copy(id = "far")
        val done = late.copy(id = "done", doneEpochDay = 1)
        assertEquals(listOf("late", "reached", "soon", "near", "far"), ReminderStatus.of(listOf(far, soon, done, near, reached, late), today, 2_000.0).map { it.reminder.id })
    }
}
