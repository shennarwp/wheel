package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.Vehicle
import java.io.File
import java.time.LocalDate
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FuelStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun newStore(name: String): TripStore =
        TripStore(File(temp.root, name), JdbcSqliteConnection(File(File(temp.root, name), "wheel.db")), offsetProvider = { 0 })

    private val header = "\uFEFFDate;Odometer;Trip;Quantity;Total price;Currency;Type;Tires;Roads;Driving style;Fuel;Note;Consumption;" +
        "BC-Consumption;BC-Quantity;BC-Speed;Company;Country;Area;Location;Latitude;Longitude"
    private val first = "02.01.2025;10000,00;100,00;20,00;36,00;\"EUR\";3;3;4;1;18;\"\";;0,00;0,00;0,00;\"\";\"\";\"\";\"\";;"
    private val partial = "10.01.2025;10200,00;200,00;12,50;25,00;\"EUR\";2;2;14;2;8;\"Cold; \"\"icy\"\"\";8,00;0,00;0,00;0,00;\"Aral\";\"D\";\"\";\"Bonn\";;"
    private val full = "20.01.2025;11.500,00;1.300,00;107,50;1.234,50;\"EUR\";1;1;2;3;99;\"\";8,00;0,00;0,00;0,00;\"\";\"D\";\"\";\"\";;"

    private fun file(vararg lines: String) = temp.newFile().apply { writeText(lines.joinToString("\r\n")) }

    private fun TripStore.fuelings(vehicleId: String = "car") = loadFuelings(vehicleId).sortedBy { it.epochDay }

    @Test
    fun readsTheExportOfSpritmonitor() {
        val store = newStore("import")
        store.saveVehicles(listOf(Vehicle("car"), Vehicle("other")))
        assertEquals(CsvImportResult(added = 3, duplicateCount = 0, unreadable = 1), store.importSpritmonitorFuelings(file(header, full, partial, first, "x;;;;;;;;;;"), "car"))
        val (start, second, third) = store.fuelings()
        assertEquals(true to true, start.isStart to start.isFull)
        assertEquals(LocalDate.of(2025, 1, 10), second.date)
        assertEquals(
            Fueling(
                second.id, "car", second.epochDay, 12.5, 10_200.0, 200.0, 25.0, "EUR", isFull = false, isStart = false, FuelGrade.SUPER_98,
                "Aral, Bonn", "Cold; \"icy\"",
            ),
            second,
        )
        assertEquals(listOf(11_500.0, 1_300.0, 1_234.5), listOf(third.odometerKm, third.tripKm, third.price))
        assertEquals(null, third.fuel)

        // A longer export later on only adds what is new, and edits stay.
        store.saveFueling(second.copy(note = "Edited"))
        val later = "30.01.2025;12000,00;500,00;40,00;70,00;\"EUR\";1;1;2;3;18;\"\";8,00"
        assertEquals(CsvImportResult(added = 1, duplicateCount = 3, unreadable = 0), store.importSpritmonitorFuelings(file(header, later, full, partial, first), "car"))
        assertEquals("Edited", store.fuelings()[1].note)
        assertEquals(3, store.importSpritmonitorFuelings(file(header, full, partial, first), "other").added)
        val e10 = "05.02.2025;12100,00;100,00;8,00;14,00;\"EUR\";1;1;2;3;9;\"\";8,00"
        store.importSpritmonitorFuelings(file(header, e10), "car")
        assertEquals(listOf(FuelGrade.SUPER_95, FuelGrade.E10), store.fuelings().takeLast(2).map { it.fuel })
    }

    @Test
    fun keepsEqualLinesApartAndRefusesOtherFiles() {
        val store = newStore("equal")
        assertEquals(2, store.importSpritmonitorFuelings(file(header, full, full), "car").added)
        val costs = file("Date;Odometer;Cost type;Total price;Currency;Note;Repetition")
        assertContains(assertFailsWith<WheelFormatException> { store.importSpritmonitorFuelings(costs, "car") }.message!!, "costs")
        assertFailsWith<WheelFormatException> { store.importSpritmonitorFuelings(file("<gpx/>"), "car") }
        assertFailsWith<WheelFormatException> { store.importSpritmonitorFuelings(file(""), "car") }
    }

    @Test
    fun addsTheTankToAnOlderDatabase() {
        val car = Vehicle("car", make = "VW", odometerKm = 5_000.0, notes = "Blue", guid = "g")
        newStore("tank-old").saveVehicles(listOf(car))
        JdbcSqliteConnection(File(temp.root, "tank-old/wheel.db")).use { it.execute("ALTER TABLE vehicles DROP COLUMN tank_liters") }
        assertEquals(listOf(car), newStore("tank-old").loadVehicles())
        newStore("tank-old").saveVehicles(listOf(car.copy(tankLiters = 66.0)))
        assertEquals(listOf(car.copy(tankLiters = 66.0)), newStore("tank-old").loadVehicles())
    }

    @Test
    fun aReadingOnlyMovesTheOdometerForward() {
        val store = newStore("odometer")
        store.saveVehicles(listOf(Vehicle("car", odometerKm = 5_000.0)))
        fun km() = store.loadVehicles().single().odometerKm
        store.saveFueling(Fueling("a", "car", 1, 40.0, odometerKm = 6_000.0))
        assertEquals(5_000.0, km())
        store.saveFueling(Fueling("a", "car", 1, 40.0, odometerKm = 4_000.0), isReading = true)
        assertEquals(5_000.0, km())
        store.saveFueling(Fueling("a", "car", 1, 40.0, odometerKm = 5_100.0), isReading = true)
        assertEquals(5_100.0, km())
        assertEquals(1, store.fuelings().size)
    }

    @Test
    fun goesWithItsVehicleAndIsPartOfBackups() {
        val source = newStore("source")
        source.saveVehicles(listOf(Vehicle("car"), Vehicle("sold")))
        val fueling = Fueling("a", "car", 20_000, 40.0, station = "Aral")
        source.saveFueling(fueling)
        source.saveFueling(Fueling("b", "sold", 20_000, 40.0))
        source.saveVehicles(listOf(Vehicle("car")))
        assertEquals(emptyList(), source.fuelings("sold"))
        val zip = File(temp.root, "fuel.zip").also { source.exportBackup(it) }

        val target = newStore("target")
        target.saveVehicles(listOf(Vehicle("car")))
        target.saveFueling(fueling.copy(note = "Mine"))
        target.saveFueling(Fueling("c", "car", 20_001, 30.0))
        target.importBackup(zip, BackupImportMode.MERGE)
        assertEquals(listOf("Mine", ""), target.fuelings().map { it.note })
        target.importBackup(zip, BackupImportMode.REPLACE)
        assertEquals(listOf(fueling), target.fuelings())
        target.deleteFueling("a")
        assertEquals(emptyList(), target.fuelings())
    }
}
