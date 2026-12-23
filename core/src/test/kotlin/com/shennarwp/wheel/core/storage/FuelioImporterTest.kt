package com.shennarwp.wheel.core.storage

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuelioImporterTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun newStore(offset: Int = 60): TripStore {
        val dir = File(temp.root, "store")
        return TripStore(dir, JdbcSqliteConnection(File(dir, "wheel.db")), offsetProvider = { offset })
    }

    @Test
    fun importsVehiclesTripsRouteDataAndPolylineFallback() {
        val backup = File(temp.root, "backup-2026-12-21_13-12.fuelio.zip")
        writeClaimBackup(backup)
        val store = newStore()

        val result = store.importFuelioBackup(backup)

        assertEquals(2, result.importedTrips.size)
        assertEquals(1, result.vehiclesAdded)
        assertEquals(0, result.duplicateCount)
        assertEquals(1, result.warnings.size, result.warnings.joinToString())
        assertTrue(result.warnings.first().contains("Missing route data"))

        val vehicles = store.loadVehicles()
        assertEquals(1, vehicles.size)
        val vehicle = vehicles.first()
        assertEquals("veh-guid-1", vehicle.id)
        assertEquals("Test Car", vehicle.nickname)
        assertEquals("VW", vehicle.make)
        assertEquals("Golf", vehicle.model)
        assertEquals(2019, vehicle.year)
        assertEquals("AB123", vehicle.plate)
        assertEquals(12345.0, vehicle.odometerKm!!, 1e-6)
        assertEquals("veh-guid-1", vehicle.guid)
        assertTrue(vehicle.notes.contains("Family car"))
        assertTrue(vehicle.notes.contains("VIN: VIN123"))

        val trips = store.listTrips()
        val routeTrip = trips.first { it.title == "Morning, \"commute\"" }
        assertEquals("Home", routeTrip.startAddress)
        assertEquals("Office", routeTrip.endAddress)
        assertEquals(listOf("Work"), routeTrip.tags)
        assertEquals("Note with comma, ok", routeTrip.notes)
        assertEquals("veh-guid-1", routeTrip.vehicleId)
        assertEquals(60, routeTrip.startUtcOffsetMinutes)
        assertEquals(1, routeTrip.segments.size)
        assertEquals(4, routeTrip.segments.first().points.size)
        val routeStats = assertNotNull(routeTrip.stats)
        assertEquals(42.0, routeStats.distanceMeters, 3.0)
        assertEquals(3.0, routeStats.durationSeconds, 1e-6)
        assertNotNull(routeTrip.trackHash)
        assertEquals(1_700_000_000_000L, routeTrip.startUtcMs)

        val fallbackTrip = trips.first { it.title == "Fallback" }
        assertNull(fallbackTrip.startAddress)
        assertNull(fallbackTrip.endAddress)
        assertEquals(1, fallbackTrip.segments.size)
        assertEquals(3, fallbackTrip.segments.first().points.size)
        assertEquals(30.0, assertNotNull(fallbackTrip.stats).durationSeconds, 1.0)
        assertEquals(listOf("Work"), fallbackTrip.tags)

        val storedRouteTrip = store.loadTrip(routeTrip.id)
        assertNotNull(storedRouteTrip)
        assertEquals(routeTrip.title, storedRouteTrip.title)
        assertEquals(routeTrip.vehicleId, storedRouteTrip.vehicleId)
        assertEquals(routeTrip.tags, storedRouteTrip.tags)
    }

    @Test
    fun reimportingBackupSkipsDuplicatesAndDoesNotDuplicateVehicles() {
        val backup = File(temp.root, "backup.fuelio.zip")
        writeClaimBackup(backup)
        val store = newStore()

        store.importFuelioBackup(backup)
        val second = store.importFuelioBackup(backup)

        assertEquals(0, second.importedTrips.size)
        assertEquals(2, second.duplicateCount)
        assertEquals(0, second.vehiclesAdded)
        assertEquals(0, second.vehiclesUpdated)
        assertEquals(1, store.loadVehicles().size)
        assertEquals(2, store.listTrips().size)
    }

    @Test
    fun reimportingBackupKeepsTheHigherOdometer() {
        val backup = File(temp.root, "backup.fuelio.zip")
        writeClaimBackup(backup)
        val store = newStore()
        store.importFuelioBackup(backup)

        store.saveVehicles(store.loadVehicles().map { it.copy(odometerKm = 12400.0) })
        val afterDriving = store.importFuelioBackup(backup)
        assertEquals(0, afterDriving.vehiclesUpdated)
        assertEquals(12400.0, store.loadVehicles().single().odometerKm!!, 1e-6)

        store.saveVehicles(store.loadVehicles().map { it.copy(odometerKm = 12000.0) })
        val withOlderReading = store.importFuelioBackup(backup)
        assertEquals(1, withOlderReading.vehiclesUpdated)
        assertEquals(12345.0, store.loadVehicles().single().odometerKm!!, 1e-6)
    }

    @Test
    fun reimportingBackupKeepsEditedDetailsAndFillsEmptyOnes() {
        val backup = File(temp.root, "backup.fuelio.zip")
        writeClaimBackup(backup)
        val store = newStore()
        store.importFuelioBackup(backup)
        val imported = store.loadVehicles().single()
        val edited = imported.copy(nickname = "My car", plate = "", year = null, fuelType = "Diesel", notes = "Winter tyres")
        store.saveVehicles(listOf(edited))

        assertEquals(1, store.importFuelioBackup(backup).vehiclesUpdated)
        assertEquals(edited.copy(plate = imported.plate, year = imported.year), store.loadVehicles().single())
        assertEquals(0, store.importFuelioBackup(backup).vehiclesUpdated)
    }

    @Test
    fun rejectsInvalidZipGracefully() {
        val bad = File(temp.root, "not-a-zip.zip").apply { writeText("nope") }
        val store = newStore()
        val result = store.importFuelioBackup(bad)
        assertTrue(result.importedTrips.isEmpty())
        assertEquals(1, result.warnings.size)
        assertTrue(result.warnings.first().contains("Could not read Fuelio backup ZIP"))
    }

    private fun writeClaimBackup(file: File) {
        val vehicleCsv = listOf(
            listOf("## Vehicle"),
            listOf(
                "Name", "Description", "VIN", "Plate", "Make", "Model", "Year", "guid", "lastupdated",
            ),
            listOf(
                "Test Car", "Family car", "VIN123", "AB123", "VW", "Golf", "2019", "veh-guid-1", "1000",
            ),
            listOf("## Log"),
            listOf("Data", "Odo (km)", "lastupdated"),
            listOf("2026-01-01 10:00", "12345.0", "2000"),
            listOf("## Category"),
            listOf("IdCategory", "Name", "guid", "lastupdated"),
            listOf("1", "Work", "cat-guid", "10"),
            listOf("## TripLog"),
            listOf(
                "title", "StartName", "StartLat", "StartLong", "StartDate",
                "EndName", "EndLat", "EndLong", "EndDate", "TripCategory", "TripNote",
                "TripLogFile", "TripDuration", "guid", "lastupdated",
            ),
            listOf(
                "Morning, \"commute\"", "Home", "50.0", "8.0", "2026-01-02 08:00",
                "Office", "50.0001", "8.0001", "2026-01-02 08:05", "1", "Note with comma, ok",
                "abc", "300", "trip-guid-1", "3000",
            ),
            listOf(
                "Fallback", "GPS", "50.0", "8.0", "2026-01-03 09:00",
                "GPS", "50.002", "8.002", "2026-01-03 09:02", "1", "",
                "def", "30", "trip-guid-2", "4000",
            ),
            listOf(
                "Missing", "A", "50.0", "8.0", "2026-01-04 09:00",
                "B", "50.001", "8.001", "2026-01-04 09:05", "1", "",
                "zzz", "300", "trip-guid-3", "5000",
            ),
        ).joinToString("\n") { row -> row.joinToString(",") { csvField(it) } }

        val routeData = zipBytes(
            "route-abc.data" to nestedRouteDataZip(),
            "route-def.route" to encodePolyline(
                listOf(50.0 to 8.0, 50.001 to 8.001, 50.002 to 8.002),
            ).toByteArray(),
        )
        file.writeBytes(
            zipBytes(
                "vehicle-1-local.csv" to vehicleCsv.toByteArray(),
                "routes.data" to routeData,
            ),
        )
    }

    private fun nestedRouteDataZip(): ByteArray {
        val lat = 50.0
        val lines = (0..3).joinToString("\n") { index ->
            val ts = 1_700_000_000_000L + index * 1_000L
            val lng = 8.0 + index * 0.0002
            "$ts,$lat,$lng,0.0,10.0,${100.0 + index},5.0"
        }
        return zipBytes("route-abc.csv" to lines.toByteArray())
    }

    private fun zipBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun csvField(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

    private fun encodePolyline(points: List<Pair<Double, Double>>): String {
        val output = StringBuilder()
        var previousLat = 0
        var previousLng = 0
        for ((lat, lng) in points) {
            val latValue = Math.round(lat * 100_000).toInt()
            val lngValue = Math.round(lng * 100_000).toInt()
            encodeValue(output, latValue - previousLat)
            encodeValue(output, lngValue - previousLng)
            previousLat = latValue
            previousLng = lngValue
        }
        return output.toString()
    }

    private fun encodeValue(output: StringBuilder, value: Int) {
        var encoded = if (value < 0) (value shl 1).inv() else value shl 1
        while (encoded >= 0x20) {
            output.append((((encoded and 0x1f) or 0x20) + 63).toChar())
            encoded = encoded ushr 5
        }
        output.append((encoded + 63).toChar())
    }
}
