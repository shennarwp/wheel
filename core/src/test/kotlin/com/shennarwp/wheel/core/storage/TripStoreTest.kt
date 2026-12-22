package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.GpsFilterSettings
import com.shennarwp.wheel.core.model.GpsSensitivity
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Vehicle
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TripStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun newStore(dirName: String): TripStore =
        TripStore(File(temp.root, dirName), offsetProvider = { 120 })

    private fun sampleTrip(
        id: String,
        startSeconds: Double = 1_700_000_000.0,
        eastOffset: Double = 0.0,
        title: String = "Trip $id",
    ): Trip = Trip(
        id = id,
        title = title,
        triggerSource = TriggerSource.MANUAL,
        startUtcMs = (startSeconds * 1000.0).toLong(),
        startUtcOffsetMinutes = 120,
        segments = listOf(
            TrackSegment(
                listOf(
                    point(startSeconds, eastMeters = eastOffset, provider = null, eleMeters = 100.0),
                    point(startSeconds + 1.0, eastMeters = eastOffset + 10.0, provider = null, eleMeters = 101.0, speedMps = 10f),
                    point(startSeconds + 2.0, eastMeters = eastOffset + 20.0, provider = null, eleMeters = 102.0, speedMps = 12f),
                ),
            ),
        ),
    )

    private fun gpxText(name: String?, startSeconds: Double, eastOffset: Double): String {
        val segments = listOf(
            TrackSegment(
                listOf(
                    point(startSeconds, eastMeters = eastOffset, provider = null, speedMps = 10f),
                    point(startSeconds + 1.0, eastMeters = eastOffset + 10.0, provider = null, speedMps = 10f),
                    point(startSeconds + 2.0, eastMeters = eastOffset + 20.0, provider = null, speedMps = 10f),
                ),
            ),
        )
        return GpxCodec.write(segments, title = name ?: "", startUtcMs = (startSeconds * 1000.0).toLong())
    }

    @Test
    fun savesLoadsListsAndDeletesTripsWithFileLayout() {
        val store = newStore("store-basic")
        val trip = sampleTrip("trip-1")
        val saved = store.saveTrip(trip)

        assertNotNull(saved.stats)
        assertTrue(File(temp.root, "store-basic/trips/trip-1.gpx").exists())
        assertTrue(File(temp.root, "store-basic/trips/trip-1.json").exists())
        assertTrue(File(temp.root, "store-basic/manifest.json").exists())

        val loaded = store.loadTrip("trip-1")!!
        assertEquals(trip.id, loaded.id)
        assertEquals(trip.title, loaded.title)
        assertEquals(trip.startUtcMs, loaded.startUtcMs)
        assertEquals(1, loaded.segments.size)
        assertEquals(3, loaded.segments.first().points.size)
        assertEquals(20.0, loaded.stats?.distanceMeters ?: -1.0, 0.5)
        assertEquals(2.0, loaded.stats?.durationSeconds ?: -1.0, 1e-9)
        assertEquals(1, store.listTrips().size)

        val second = store.saveTrip(sampleTrip("trip-2", startSeconds = 1_700_001_000.0))
        assertEquals(listOf("trip-2", "trip-1"), store.listTrips().map { it.id })
        assertNotNull(second.stats)

        val manifest = store.loadManifest()!!
        assertEquals(2, manifest.counts.trips)
        assertEquals(0, manifest.counts.vehicles)

        store.deleteTrip("trip-1")
        assertNull(store.loadTrip("trip-1"))
        assertEquals(1, store.listTrips().size)
        assertEquals(1, store.loadManifest()!!.counts.trips)
    }

    @Test
    fun rejectsUnsafeTripIds() {
        val store = newStore("store-unsafe")
        assertFailsWith<WheelFormatException> { store.saveTrip(sampleTrip("../evil")) }
        assertFailsWith<WheelFormatException> { store.saveTrip(sampleTrip("a/b")) }
        assertFailsWith<WheelFormatException> { store.deleteTrip("..") }
    }

    @Test
    fun vehiclesAndSettingsRoundTrip() {
        val store = newStore("store-meta")
        val vehicles = listOf(
            Vehicle(
                id = "veh-1",
                make = "VW",
                model = "Golf",
                year = 2019,
                plate = "W-AB 123",
                nickname = "Blue",
                fuelType = "diesel",
                odometerKm = 123456.7,
                notes = "Family car",
                guid = "guid-1",
            ),
        )
        store.saveVehicles(vehicles)
        assertEquals(vehicles, store.loadVehicles())
        assertEquals(1, store.loadManifest()!!.counts.vehicles)
        assertTrue(File(temp.root, "store-meta/vehicles.json").readText().contains("\"odometer\": 123456.7"))

        val settings = AppSettings(
            speedThresholds = SpeedThresholds(listOf(20.0, 40.0, 60.0)),
            defaultVehicleId = "veh-1",
            gpsFilter = GpsFilterSettings.NORMAL.withSensitivity(GpsSensitivity.STRICT),
        )
        store.saveSettings(settings)
        assertEquals(settings, store.loadSettings())
        assertTrue(File(temp.root, "store-meta/settings.json").exists())
    }

    @Test
    fun backupExportAndMergeImportDedupeAndMergeVehicles() {
        val source = newStore("store-source")
        val trip1 = source.saveTrip(sampleTrip("trip-1"))
        val trip2 = source.saveTrip(sampleTrip("trip-2", startSeconds = 1_700_001_000.0))
        source.saveVehicles(listOf(Vehicle(id = "veh-1", make = "VW"), Vehicle(id = "veh-2", make = "Audi")))
        source.saveSettings(AppSettings(defaultVehicleId = "veh-1"))

        val zip = File(temp.root, "wheel-backup.zip")
        val exported = source.exportBackup(zip)

        assertTrue(zip.exists())
        assertEquals(2, exported.manifest.counts.trips)
        assertEquals(2, exported.manifest.counts.vehicles)
        val entryNames = zipEntries(zip).keys
        assertTrue(entryNames.containsAll(listOf(
            "trips/trip-1.gpx",
            "trips/trip-1.json",
            "trips/trip-2.gpx",
            "trips/trip-2.json",
            "vehicles.json",
            "settings.json",
            "manifest.json",
        )))

        val target = newStore("store-target")
        target.saveTrip(sampleTrip("existing"))
        target.saveVehicles(listOf(Vehicle(id = "veh-1", make = "Existing")))
        target.saveSettings(AppSettings(defaultVehicleId = "local-default"))

        val mergeResult = target.importBackup(zip, BackupImportMode.MERGE)
        assertEquals(listOf("trip-1", "trip-2"), mergeResult.importedTrips.map { it.id })
        assertEquals(1, mergeResult.vehiclesAdded)
        assertTrue(!mergeResult.settingsReplaced)
        assertEquals(3, target.listTrips().size)
        assertEquals("Existing", target.loadVehicles().first { it.id == "veh-1" }.make)
        assertTrue(target.loadVehicles().any { it.id == "veh-2" })
        assertEquals("local-default", target.loadSettings().defaultVehicleId)
        assertEquals(trip1.title, target.loadTrip("trip-1")!!.title)
        assertEquals(trip2.startUtcMs, target.loadTrip("trip-2")!!.startUtcMs)
        assertEquals(3, target.loadManifest()!!.counts.trips)
        assertEquals(2, target.loadManifest()!!.counts.vehicles)

        val secondMerge = target.importBackup(zip, BackupImportMode.MERGE)
        assertTrue(secondMerge.importedTrips.isEmpty())
        assertEquals(listOf("trip-1", "trip-2"), secondMerge.skippedTripIds)
        assertEquals(0, secondMerge.vehiclesAdded)
    }

    @Test
    fun backupReplaceImportReplacesTripsVehiclesAndSettings() {
        val source = newStore("replace-source")
        source.saveTrip(sampleTrip("trip-1"))
        source.saveVehicles(listOf(Vehicle(id = "veh-new", make = "BMW")))
        source.saveSettings(
            AppSettings(
                defaultVehicleId = "veh-new",
                speedThresholds = SpeedThresholds(listOf(25.0, 75.0)),
            ),
        )
        val zip = File(temp.root, "replace.zip")
        source.exportBackup(zip)

        val target = newStore("replace-target")
        target.saveTrip(sampleTrip("old-trip"))
        target.saveVehicles(listOf(Vehicle(id = "veh-old", make = "Fiat")))
        target.saveSettings(AppSettings(defaultVehicleId = "veh-old"))

        val result = target.importBackup(zip, BackupImportMode.REPLACE)

        assertTrue(result.settingsReplaced)
        assertEquals(listOf("trip-1"), result.importedTrips.map { it.id })
        assertNull(target.loadTrip("old-trip"))
        assertEquals(1, target.listTrips().size)
        assertEquals(listOf("veh-new"), target.loadVehicles().map { it.id })
        assertEquals("veh-new", target.loadSettings().defaultVehicleId)
        assertEquals(listOf(25.0, 75.0), target.loadSettings().speedThresholds.thresholdsKmh)
    }

    @Test
    fun backupImportValidatesSchemaBeforeMutatingTarget() {
        val target = newStore("invalid-target")
        target.saveTrip(sampleTrip("keep-me"))

        val badSchemaZip = File(temp.root, "bad-schema.zip")
        writeZip(
            badSchemaZip,
            mapOf(
                "manifest.json" to """{"schemaVersion": 999, "appVersion": "x", "exportedAt": "", "counts": {"trips": 0, "vehicles": 0}}""",
            ),
        )
        assertFailsWith<WheelFormatException> {
            target.importBackup(badSchemaZip, BackupImportMode.REPLACE)
        }
        assertNotNull(target.loadTrip("keep-me"))

        val missingManifest = File(temp.root, "missing-manifest.zip")
        writeZip(missingManifest, mapOf("vehicles.json" to "[]"))
        assertFailsWith<WheelFormatException> { target.importBackup(missingManifest, BackupImportMode.MERGE) }
    }

    @Test
    fun importsSingleGpxFilesAssignsDefaultVehicleAndDedupes() {
        val store = newStore("store-gpx")
        store.saveSettings(AppSettings(defaultVehicleId = "veh-default"))
        val gpx1 = File(temp.root, "route(1).gpx").apply { writeText(gpxText("Morning run", 1_700_000_000.0, 0.0)) }
        val gpx2 = File(temp.root, "route(2).gpx").apply { writeText(gpxText(null, 1_700_001_000.0, 100.0)) }

        val result = store.importGpxFiles(listOf(gpx1, gpx2))

        assertTrue(result.errors.isEmpty())
        assertEquals(2, result.imported.size)
        assertEquals(0, result.duplicateCount)
        assertEquals(listOf("Morning run", "route(2)"), result.imported.map { it.title })
        assertTrue(result.imported.all { it.triggerSource == TriggerSource.IMPORT })
        assertTrue(result.imported.all { it.vehicleId == "veh-default" })
        assertTrue(result.imported.all { it.startUtcOffsetMinutes == 120 })
        assertTrue(result.imported.all { it.trackHash != null })
        assertTrue(result.imported.all { it.stats != null })
        assertEquals(2, store.listTrips().size)
        val loaded = store.loadTrip(result.imported.first().id)!!
        assertEquals(3, loaded.segments.first().points.size)
        assertEquals(result.imported.first().trackHash, loaded.trackHash)

        val duplicate = store.importGpxFiles(listOf(gpx1, gpx2))
        assertEquals(0, duplicate.imported.size)
        assertEquals(2, duplicate.duplicateCount)
        assertEquals(2, store.listTrips().size)
    }

    @Test
    fun importsZipOfGpxAndDedupesAcrossSources() {
        val store = newStore("store-gpx-zip")
        val zip = File(temp.root, "galileo-gpx.zip")
        writeZip(
            zip,
            mapOf(
                "trips/a.gpx" to gpxText("Zip trip A", 1_700_000_000.0, 0.0),
                "trips/b.gpx" to gpxText("Zip trip B", 1_700_001_000.0, 100.0),
                "trips/notes.txt" to "ignore",
                "trips/bad.gpx" to "<gpx><trk>",
            ),
        )

        val result = store.importGpxFiles(listOf(zip))

        assertEquals(2, result.imported.size)
        assertEquals(listOf("Zip trip A", "Zip trip B"), result.imported.map { it.title })
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.first().contains("bad.gpx"))

        val gpxA = File(temp.root, "again.gpx").apply { writeText(gpxText("Zip trip A", 1_700_000_000.0, 0.0)) }
        val gpxC = File(temp.root, "c.gpx").apply { writeText(gpxText("New trip C", 1_700_002_000.0, 200.0)) }
        val second = store.importGpxFiles(listOf(gpxA, gpxC))
        assertEquals(1, second.imported.size)
        assertEquals("New trip C", second.imported.first().title)
        assertEquals(1, second.duplicateCount)
        assertEquals(3, store.listTrips().size)
    }

    @Test
    fun reportsErrorsForInvalidGpxFilesAndAllowsValidOnesInSameBatch() {
        val store = newStore("store-gpx-errors")
        val invalid = File(temp.root, "broken.gpx").apply { writeText("not xml") }
        val valid = File(temp.root, "valid.gpx").apply { writeText(gpxText(null, 1_700_000_000.0, 0.0)) }

        val result = store.importGpxFiles(listOf(invalid, valid))

        assertEquals(1, result.imported.size)
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.first().startsWith("broken.gpx"))
    }

    private fun zipEntries(file: File): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        java.util.zip.ZipInputStream(file.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }

    private fun writeZip(file: File, entries: Map<String, String>) {
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }
}
