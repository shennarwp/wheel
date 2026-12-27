package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.Reminder
import com.shennarwp.wheel.core.model.Vehicle
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CostStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val today = LocalDate.of(2025, 2, 20)

    private fun newStore(name: String): TripStore =
        TripStore(File(temp.root, name), JdbcSqliteConnection(File(File(temp.root, name), "wheel.db")), offsetProvider = { 0 })
            .apply { saveVehicles(listOf(Vehicle("car", odometerKm = 10_000.0))) }

    private val header = "\uFEFFDate;Odometer;Cost type;Total price;Currency;Note;Repetition"

    private fun file(vararg lines: String) = temp.newFile().apply { writeText(lines.joinToString("\r\n")) }

    private fun TripStore.costs(today: LocalDate = this@CostStoreTest.today) = loadCosts("car", today).sortedBy { it.epochDay }

    private fun cost(id: String, date: LocalDate, repeatMonths: Int = 0) =
        Cost(id, "car", date.toEpochDay(), CostKind.INSURANCE, 50.0, repeatMonths = repeatMonths)

    @Test
    fun aSeriesGoesOnUntilToday() {
        val store = newStore("series")
        store.saveCost(cost("a", LocalDate.of(2024, 12, 31), repeatMonths = 1).copy(note = "Policy", odometerKm = 9_000.0))
        // The end of a short month doesn't move the ones after it.
        val expected = listOf(LocalDate.of(2024, 12, 31), LocalDate.of(2025, 1, 31), LocalDate.of(2025, 2, 28), LocalDate.of(2025, 3, 31))
        assertEquals(expected.take(2), store.costs().map { it.date })
        assertEquals(LocalDate.of(2025, 2, 28), store.costs().last().nextDate)
        assertEquals(expected, store.costs(LocalDate.of(2025, 4, 1)).map { it.date })
        assertEquals(listOf(0, 0, 0, 1), store.costs().map { it.repeatMonths })
        assertEquals(listOf("Policy" to null), store.costs().drop(1).map { it.note to it.odometerKm }.distinct())
        assertEquals(4, store.costs().map { it.id }.distinct().size)

        // Without its last cost, the series is over.
        store.deleteCost(store.costs().last().id)
        assertEquals(3, store.costs(LocalDate.of(2026, 1, 1)).size)
    }

    @Test
    fun readsTheExportOfSpritmonitor() {
        val store = newStore("import")
        val rate = "31.01.2025;10000,00;Financing;1.200,50;\"EUR\";\"Rate\";1"
        val fine = "05.01.2025;;Speeding;30,00;\"EUR\";\"Once\";0"
        val refund = "04.01.2025;;Refund;20,00;\"EUR\";\"\";0"
        assertEquals(CsvImportResult(added = 3, duplicateCount = 0, unreadable = 1), store.importSpritmonitorCosts(file(header, rate, fine, refund, "x;;;;;;"), "car", today))
        val (first, second, third) = store.costs()
        assertEquals(CostKind.REFUND to -20.0, first.kind to first.amount)
        assertEquals(CostKind.OTHER to "Speeding: Once", second.kind to second.note)
        assertEquals(Cost(third.id, "car", LocalDate.of(2025, 1, 31).toEpochDay(), CostKind.FINANCING, 1_200.5, "EUR", 10_000.0, "Rate", 1), third)

        // By now, both have added the next rate, and its interval has moved on to it in the file.
        val march = LocalDate.of(2025, 3, 5)
        val next = "28.02.2025;10000,00;Financing;1.200,50;\"EUR\";\"Rate\";1"
        val later = file(header, next, rate.dropLast(1) + "0", fine, refund, "01.03.2025;;Care;9,00;\"EUR\";\"\";0")
        assertEquals(CsvImportResult(added = 1, duplicateCount = 4, unreadable = 0), store.importSpritmonitorCosts(later, "car", march))
        assertEquals(5, store.costs(march).size)
        assertEquals(1, store.costs(march).count { it.repeatMonths > 0 })
        assertEquals(CsvImportResult(added = 0, duplicateCount = 5, unreadable = 0), store.importSpritmonitorCosts(later, "car", march))
    }

    @Test
    fun saysWhichListIsWrong() {
        val store = newStore("wrong")
        val error = assertFailsWith<WheelFormatException> { store.importSpritmonitorCosts(file("Date;Odometer;Trip;Quantity;Total price;Type"), "car", today) }
        assertEquals("This is the list of fuelings. Choose the one of costs", error.message)
    }

    @Test
    fun onlyAReadingMovesTheOdometer() {
        val store = newStore("odometer")
        store.saveCost(cost("a", today).copy(odometerKm = 10_500.0))
        assertEquals(10_000.0, store.loadVehicles().single().odometerKm)
        store.saveCost(cost("b", today).copy(odometerKm = 10_500.0), isReading = true)
        store.saveCost(cost("c", today).copy(odometerKm = 10_200.0), isReading = true)
        assertEquals(10_500.0, store.loadVehicles().single().odometerKm)
    }

    @Test
    fun areInTheBackupAndGoWithTheirVehicle() {
        val source = newStore("source")
        val mine = cost("a", today, repeatMonths = 12)
        source.saveCost(mine)
        val reminder = Reminder("r", "car", "Oil", odometerKm = 20_000.0, createdEpochDay = 1)
        source.saveReminder(reminder)
        val zip = File(temp.root, "costs.zip").also { source.exportBackup(it) }
        val target = newStore("target")
        target.saveCost(mine.copy(note = "Mine"))
        target.saveCost(cost("b", today))
        target.importBackup(zip, BackupImportMode.MERGE)
        assertEquals(setOf("a" to "Mine", "b" to ""), target.costs().map { it.id to it.note }.toSet())
        target.importBackup(zip, BackupImportMode.REPLACE)
        assertEquals(listOf(mine), target.costs())
        assertEquals(listOf(reminder), target.loadReminders("car"))
        target.saveVehicles(emptyList())
        assertEquals(emptyList(), target.costs())
        assertEquals(emptyList(), target.loadReminders("car"))
    }
}
