package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.DrivingStyle
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.RoadKind
import com.shennarwp.wheel.core.model.Tires
import com.shennarwp.wheel.core.model.Vehicle
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipFile
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CsvExporterTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val day = LocalDate.of(2025, 3, 9).toEpochDay()
    private val fuelings = listOf(
        Fueling("2", "car", day + 10, 42.5, 10_500.0, price = 76.46, fuel = FuelGrade.SUPER_95, tires = Tires.ALL_SEASON, roads = setOf(RoadKind.CITY, RoadKind.MOTORWAY), style = DrivingStyle.CALM, note = "Full; \"cheap\"\nagain"),
        Fueling("1", "car", day, 30.0, 10_000.0, isFull = false, isStart = true),
    )
    private val costs = listOf(Cost("b", "car", day + 1, CostKind.GHG_BONUS, -80.0), Cost("a", "car", day, CostKind.OIL_CHANGE, 129.999, odometerKm = 10_000.4, note = "Öl", repeatMonths = 12))

    private fun lines(csv: String) = Csv.parse(csv, ';').filter { it.size > 1 }

    @Test
    fun writesFuelings() {
        val (header, first, second) = lines(CsvExporter.fuelings(fuelings))
        assertEquals(15, header.size)
        assertEquals(listOf("09.03.2025", "10000,0", "", "30,00", "", "EUR", "", "", "Partial", "", "", "", "", "", ""), first)
        assertEquals(
            listOf("19.03.2025", "10500,0", "500,0", "42,50", "76,46", "EUR", "1,799", "8,50", "Full", "Super E5", "All season", "Motorway, City", "Calm", "", "Full; \"cheap\"\nagain"),
            second,
        )
    }

    @Test
    fun writesCosts() {
        assertEquals(
            listOf(listOf("09.03.2025", "10000,4", "Oil change", "130,00", "EUR", "Öl", "12"), listOf("10.03.2025", "", "GHG bonus", "-80,00", "EUR", "", "")),
            lines(CsvExporter.costs(costs)).drop(1),
        )
    }

    @Test
    fun namesFilesAfterVehicles() {
        val vehicles = listOf(Vehicle("1", nickname = "A/B: Käfer?"), Vehicle("2", make = "VW", model = "Golf"), Vehicle("3", nickname = "vw golf"), Vehicle("4", nickname = "../.."))
        assertEquals(listOf("A B Käfer", "VW Golf", "vw golf 2", "Vehicle"), CsvExporter.fileNames(vehicles).values.toList())
    }

    @Test
    fun isPartOfBackupsAndDoesNotDisturbRestoring() {
        fun store(name: String) = File(temp.root, name).let { TripStore(it, JdbcSqliteConnection(File(temp.root, "$name.db"))) }
        val source = store("source")
        source.saveVehicles(listOf(Vehicle("car", nickname = "Käfer"), Vehicle("other", nickname = "Unused")))
        fuelings.forEach { source.saveFueling(it) }
        costs.forEach { source.saveCost(it) }
        val zip = File(temp.root, "backup.zip")
        source.exportBackup(zip)
        val names = ZipFile(zip).use { file -> file.entries().asSequence().map { it.name }.filter { it.startsWith("csv/") }.toList() }
        assertEquals(listOf("csv/Käfer - fuel.csv", "csv/Käfer - costs.csv"), names)

        val target = store("target")
        target.importBackup(zip, BackupImportMode.REPLACE)
        assertEquals(fuelings.toSet(), target.loadFuelings("car").toSet())
    }
}
