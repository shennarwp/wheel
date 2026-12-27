package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.GpsFilterSettings
import com.shennarwp.wheel.core.model.GpsSensitivity
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WeatherReading
import com.shennarwp.wheel.core.recording.TripEditor
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TripStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun newStore(dirName: String): TripStore =
        TripStore(
            File(temp.root, dirName),
            JdbcSqliteConnection(File(File(temp.root, dirName), "wheel.db")),
            offsetProvider = { 120 },
        )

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
        assertTrue(File(temp.root, "store-basic/wheel.db").exists())
        assertTrue(!File(temp.root, "store-basic/trips").exists())
        assertTrue(!File(temp.root, "store-basic/manifest.json").exists())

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
        assertTrue(!File(temp.root, "store-meta/vehicles.json").exists())

        val settings = AppSettings(
            speedThresholds = SpeedThresholds(listOf(20.0, 40.0, 60.0)),
            defaultVehicleId = "veh-1",
            gpsFilter = GpsFilterSettings.NORMAL.withSensitivity(GpsSensitivity.STRICT),
        )
        store.saveSettings(settings)
        assertEquals(settings, store.loadSettings())
        assertTrue(!File(temp.root, "store-meta/settings.json").exists())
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

    @Test
    fun migratesLegacyFilesIntoSqliteAndRemovesThem() {
        val rootDir = File(temp.root, "legacy-store")
        val legacyTrips = File(rootDir, "trips").apply { mkdirs() }
        val trip = sampleTrip("legacy-1")
        File(legacyTrips, "legacy-1.gpx").writeText(GpxCodec.write(trip))
        File(legacyTrips, "legacy-1.json").writeText(SidecarCodec.encode(trip))

        val badTrip = sampleTrip("legacy-bad-gpx", startSeconds = 1_700_001_000.0)
        File(legacyTrips, "legacy-bad-gpx.gpx").writeText("<gpx><trk>")
        File(legacyTrips, "legacy-bad-gpx.json").writeText(SidecarCodec.encode(badTrip))

        File(rootDir, "vehicles.json").writeText(JsonCodec.encodeVehicles(listOf(Vehicle(id = "veh-legacy", make = "VW"))))
        File(rootDir, "settings.json").writeText(JsonCodec.encodeSettings(AppSettings(defaultVehicleId = "veh-legacy")))

        val store = TripStore(rootDir, JdbcSqliteConnection(File(rootDir, "wheel.db")), offsetProvider = { 120 })

        val loaded = assertNotNull(store.loadTrip("legacy-1"))
        assertEquals(trip.title, loaded.title)
        assertEquals(3, loaded.segments.first().points.size)
        assertEquals(20.0, loaded.stats?.distanceMeters ?: -1.0, 0.5)
        val badLoaded = assertNotNull(store.loadTrip("legacy-bad-gpx"))
        assertEquals(badTrip.title, badLoaded.title)
        assertTrue(badLoaded.segments.isEmpty())
        assertEquals(listOf("legacy-1", "legacy-bad-gpx"), store.listTripSummaries().map { it.id }.sorted())
        assertEquals(listOf("veh-legacy"), store.loadVehicles().map { it.id })
        assertEquals("veh-legacy", store.loadSettings().defaultVehicleId)
        assertEquals(2, store.loadManifest()!!.counts.trips)
        assertEquals(1, store.loadManifest()!!.counts.vehicles)

        assertTrue(File(rootDir, "wheel.db").exists())
        assertTrue(!legacyTrips.exists())
        assertTrue(!File(rootDir, "vehicles.json").exists())
        assertTrue(!File(rootDir, "settings.json").exists())
    }

    @Test
    fun tripRoundTripsAllFieldsThroughSqlite() {
        val store = newStore("store-roundtrip")
        val trip = sampleTrip("trip-full").copy(
            notes = "Line one\nLine two",
            tags = listOf("Work", "Private"),
            vehicleId = "veh-1",
            startAddress = "Home",
            endAddress = "Office",
            etaSeconds = 1234,
            etaSource = "google_routes",
            countries = listOf("LU", "DE"),
            anomalies = com.shennarwp.wheel.core.model.TripAnomalies(
                droppedOutliers = 2,
                gaps = listOf(com.shennarwp.wheel.core.model.TripGap(1_700_000_001_000L, 1_700_000_002_000L, 12.5)),
                maxImpliedRejectedKmh = 250.0,
                mockRejected = 1,
            ),
            overspeed = com.shennarwp.wheel.core.model.TripOverspeed(
                overLimitSeconds = 4.5,
                overLimitDistanceMeters = 120.0,
                maxOverageKmh = 12.0,
                analyzedSeconds = 100.0,
                analyzedDistanceMeters = 2000.0,
            ),
            rawPoints = tripRawPoints(),
            trackHash = "abc123",
            schemaVersion = 1,
        )
        val saved = store.saveTrip(trip)
        val loaded = assertNotNull(store.loadTrip(saved.id))

        assertEquals(saved.title, loaded.title)
        assertEquals(saved.notes, loaded.notes)
        assertEquals(saved.tags, loaded.tags)
        assertEquals(saved.vehicleId, loaded.vehicleId)
        assertEquals(saved.triggerSource, loaded.triggerSource)
        assertEquals(saved.startUtcMs, loaded.startUtcMs)
        assertEquals(saved.startUtcOffsetMinutes, loaded.startUtcOffsetMinutes)
        assertEquals(saved.startAddress, loaded.startAddress)
        assertEquals(saved.endAddress, loaded.endAddress)
        assertEquals(saved.etaSeconds, loaded.etaSeconds)
        assertEquals(saved.etaSource, loaded.etaSource)
        assertEquals(saved.countries, loaded.countries)
        assertEquals(saved.stats, loaded.stats)
        assertEquals(saved.anomalies, loaded.anomalies)
        assertEquals(saved.overspeed, loaded.overspeed)
        assertEquals(saved.rawPoints, loaded.rawPoints)
        assertEquals(saved.trackHash, loaded.trackHash)
        assertEquals(saved.schemaVersion, loaded.schemaVersion)
        assertEquals(saved.segments, loaded.segments)
    }

    private fun tripRawPoints() = listOf(
        point(1_700_000_000.0, eastMeters = 0.0, provider = "gps", eleMeters = 100.0, speedMps = 10f)
            .copy(bearingDegrees = 45f, accuracyMeters = 3f, speedAccuracyMps = 0.5f, isMock = false),
    )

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

    @Test
    fun vehiclePhotosTravelWithBackups() {
        val source = newStore("photo-source")
        source.saveVehicles(listOf(Vehicle(id = "car-1"), Vehicle(id = "car-2")))
        source.saveVehiclePhoto("car-1", byteArrayOf(1, 2, 3))
        val zip = File(temp.root, "photos.zip")
        source.exportBackup(zip)

        for (mode in BackupImportMode.entries) {
            val target = newStore("photo-target-$mode")
            target.saveVehiclePhoto("old-car", byteArrayOf(9))
            target.importBackup(zip, mode)
            assertEquals(listOf<Byte>(1, 2, 3), target.vehiclePhoto("car-1")?.readBytes()?.toList())
            assertNull(target.vehiclePhoto("car-2"))
            assertEquals(mode == BackupImportMode.MERGE, target.vehiclePhoto("old-car") != null)
        }

        source.deleteVehiclePhoto("car-1")
        assertNull(source.vehiclePhoto("car-1"))
    }

    @Test
    fun mergeOnlyFillsInMissingVehiclePhotos() {
        val source = newStore("photo-merge-source")
        val vehicles = listOf(Vehicle(id = "bare"), Vehicle(id = "pictured"))
        source.saveVehicles(vehicles)
        vehicles.forEach { source.saveVehiclePhoto(it.id, byteArrayOf(1, 2, 3)) }
        val zip = File(temp.root, "photos-merge.zip")
        source.exportBackup(zip)

        val target = newStore("photo-merge-target")
        target.saveVehicles(vehicles)
        target.saveVehiclePhoto("pictured", byteArrayOf(9))
        target.importBackup(zip, BackupImportMode.MERGE)

        assertEquals(listOf<Byte>(1, 2, 3), target.vehiclePhoto("bare")?.readBytes()?.toList())
        assertEquals(listOf<Byte>(9), target.vehiclePhoto("pictured")?.readBytes()?.toList())
    }

    @Test
    fun vehiclePhotoRejectsUnsafeIds() {
        val store = newStore("photo-unsafe")
        assertFailsWith<WheelFormatException> { store.saveVehiclePhoto("../settings", byteArrayOf(1)) }
        assertNull(store.vehiclePhoto("../settings"))
    }

    private fun drive(id: String, km: Double, vehicleId: String?, startMs: Long = 1_000_000L): Trip {
        val points = List(11) { point(startMs / 1_000.0 + it * 60, eastMeters = it * km * 100.0) }
        return Trip(id = id, startUtcMs = startMs, vehicleId = vehicleId, segments = listOf(TrackSegment(points)))
    }

    private fun TripStore.odometers() = loadVehicles().map { it.odometerKm }

    private fun assertOdometers(store: TripStore, vararg expected: Double?) {
        store.odometers().zip(expected.toList()).forEach { (actual, wanted) ->
            if (wanted == null) assertNull(actual) else assertEquals(wanted, actual!!, 0.2)
        }
    }

    private fun odometerStore(name: String, now: () -> Long = { 0L }): TripStore {
        val dir = File(temp.root, name)
        val store = TripStore(dir, JdbcSqliteConnection(File(dir, "wheel.db")), offsetProvider = { 120 }, clock = now)
        store.saveVehicles(listOf(Vehicle(id = "a", odometerKm = 100.0), Vehicle(id = "b", odometerKm = 500.0), Vehicle(id = "c")))
        return store
    }

    @Test
    fun recordedTripsCountOnceOnTheirVehicle() {
        val store = odometerStore("odometer-recorded")
        store.saveRecordedTrip(drive("1", 11.4, "a"))
        store.saveRecordedTrip(drive("1", 11.4, "a"))
        store.saveRecordedTrip(drive("2", 11.4, "c"))
        store.saveRecordedTrip(drive("3", 11.4, null))
        assertOdometers(store, 111.4, 500.0, 11.4)
    }

    @Test
    fun aRecordedTripMovesWithItsVehicle() {
        val store = odometerStore("odometer-moved")
        store.saveRecordedTrip(drive("1", 10.0, "a"))
        store.saveTrip(store.loadTrip("1")!!.copy(vehicleId = "b"))
        assertOdometers(store, 100.0, 510.0, null)
        store.saveTrip(store.loadTrip("1")!!.copy(title = "Renamed"))
        store.saveTrip(store.loadTrip("1")!!.copy(vehicleId = null))
        assertOdometers(store, 100.0, 500.0, null)
        store.saveTrip(store.loadTrip("1")!!.copy(vehicleId = "a"))
        assertOdometers(store, 110.0, 500.0, null)
        assertEquals(listOf(11, 4), listOf(1, 3).map { store.loadRoutePositions("1", it).single().size })
        val change = store.deleteTrip("1")!!
        assertOdometers(store, 110.0, 500.0, null)
        assertNull(store.deleteTrip("1"))
        assertEquals(listOf("1"), store.undoChange(change))
        assertEquals("a", store.loadTrip("1")!!.vehicleId)
        assertOdometers(store, 110.0, 500.0, null)
    }

    @Test
    fun existingAndImportedTripsNeverCount() {
        val dir = File(temp.root, "odometer-old").apply { mkdirs() }
        // A database from before trips were counted.
        odometerStore("odometer-old").saveTrip(drive("old", 10.0, null))
        JdbcSqliteConnection(File(dir, "wheel.db")).use { it.execute("ALTER TABLE trips DROP COLUMN odometer_meters") }
        val store = newStore("odometer-old")
        store.saveTrip(store.loadTrip("old")!!.copy(vehicleId = "a"))
        assertOdometers(store, 100.0, 500.0, null)

        val gpx = File(temp.root, "one.gpx").apply { writeText(GpxCodec.write(drive("x", 10.0, null, 9_000_000L))) }
        val imported = store.importGpxFiles(listOf(gpx), defaultVehicleId = "a").imported.single()
        store.saveTrip(store.loadTrip(imported.id)!!.copy(vehicleId = "b"))
        assertOdometers(store, 100.0, 500.0, null)

        val source = odometerStore("odometer-source")
        source.saveRecordedTrip(drive("backed-up", 10.0, "a", 5_000_000L))
        val zip = File(temp.root, "odometer.zip").also { source.exportBackup(it) }
        store.importBackup(zip, BackupImportMode.MERGE)
        store.saveTrip(store.loadTrip("backed-up")!!.copy(vehicleId = "b"))
        assertOdometers(store, 100.0, 500.0, null)
        store.importBackup(zip, BackupImportMode.REPLACE)
        assertOdometers(store, 110.0, 500.0, null)
        store.saveTrip(store.loadTrip("backed-up")!!.copy(vehicleId = "b"))
        assertOdometers(store, 110.0, 500.0, null)
    }

    @Test
    fun aReadingEnteredByHandIsNotChangedByEarlierTrips() {
        var now = 0L
        val store = odometerStore("odometer-reading") { now }
        store.saveRecordedTrip(drive("1", 10.0, null))
        now = 100_000_000L
        store.saveVehicles(store.loadVehicles().map { if (it.id == "a") it.copy(odometerKm = 250.0) else it })
        store.saveTrip(store.loadTrip("1")!!.copy(vehicleId = "a"))
        assertOdometers(store, 250.0, 500.0, null)
        store.saveTrip(store.loadTrip("1")!!.copy(vehicleId = "b"))
        assertOdometers(store, 250.0, 510.0, null)
        store.saveRecordedTrip(drive("2", 10.0, "a", startMs = 200_000_000L))
        assertOdometers(store, 260.0, 510.0, null)
    }

    @Test
    fun cuttingAndJoiningKeepsTheOdometerInStep() {
        val store = odometerStore("odometer-edited")
        val thresholds = SpeedThresholds()
        store.saveRecordedTrip(drive("1", 10.0, "a"))
        val (first, second) = TripEditor.split(store.loadTrip("1")!!, 1_300_000L, "2", thresholds)!!
        store.replaceTrips(listOf("1"), listOf(first, second))
        assertOdometers(store, 110.0, 500.0, null)
        store.saveTrip(store.loadTrip("2")!!.copy(vehicleId = "b"))
        assertOdometers(store, 105.0, 505.0, null)
        val joined = TripEditor.join(store.loadTrip("1")!!, store.loadTrip("2")!!, thresholds)!!
        store.replaceTrips(listOf("1", "2"), listOf(joined))
        assertOdometers(store, 110.0, 500.0, null)
        assertEquals(listOf("1"), store.listTrips().map { it.id })
        store.replaceTrips(listOf("1"), listOf(TripEditor.trim(joined, 0L, 1_300_000L, thresholds)!!))
        assertOdometers(store, 105.0, 500.0, null)
    }

    @Test
    fun undoingACutBringsBackTheTripAndTheOdometer() {
        val store = odometerStore("undo-cut")
        val thresholds = SpeedThresholds()
        store.saveRecordedTrip(drive("1", 10.0, "a").copy(title = "Whole", notes = "Kept"))
        val original = store.loadTrip("1")!!
        val split = store.replaceTrips(listOf("1"), TripEditor.split(original, 1_300_000L, "2", thresholds)!!.toList())
        store.saveTrip(store.loadTrip("2")!!.copy(vehicleId = "b"))
        val trim = store.replaceTrips(listOf("2"), listOf(TripEditor.trim(store.loadTrip("2")!!, 0L, 1_480_000L, thresholds)!!))
        assertEquals(listOf(true, false), store.listChanges().map { it.canUndo })
        assertFailsWith<WheelFormatException> { store.undoChange(split) }
        store.undoChange(trim)
        assertOdometers(store, 105.0, 505.0, null)
        assertEquals(listOf("1"), store.undoChange(split))
        assertEquals(original, store.loadTrip("1"))
        assertEquals(1, store.listTrips().size)
        assertOdometers(store, 110.0, 500.0, null)
        assertEquals(emptyList(), store.listChanges())
        // It counts as recorded again, so it still moves with its vehicle.
        store.saveTrip(store.loadTrip("1")!!.copy(vehicleId = "b"))
        assertOdometers(store, 100.0, 510.0, null)
    }

    @Test
    fun undoingAJoinBringsBackBothTrips() {
        val store = odometerStore("undo-join")
        store.saveRecordedTrip(drive("1", 10.0, "a"))
        store.saveTrip(drive("2", 10.0, "a", 5_000_000L))
        val before = store.listTrips()
        val change = store.replaceTrips(listOf("1", "2"), listOf(TripEditor.join(before[1], before[0], SpeedThresholds())!!))
        assertEquals(TripChangeKind.JOIN, store.listChanges().single().kind)
        assertEquals(listOf("1", "2"), store.undoChange(change))
        assertEquals(before, store.listTrips())
        assertOdometers(store, 110.0, 500.0, null)
    }

    @Test
    fun aDeletedTripCanBeRestoredForThirtyDays() {
        var now = 100_000_000L
        val store = odometerStore("undo-delete") { now }
        store.saveRecordedTrip(drive("1", 10.0, "a", 200_000_000L))
        store.saveRecordedTrip(drive("2", 10.0, "a", 300_000_000L))
        val original = store.loadTrip("1")
        store.deleteTrip("1")
        store.deleteTrip("missing")
        assertOdometers(store, 120.0, 500.0, null)
        assertEquals("1", store.listChanges().single().originals.single().id)
        store.undoChange(store.listChanges().single().id)
        assertEquals(original, store.loadTrip("1"))
        assertOdometers(store, 120.0, 500.0, null)

        store.deleteTrip("1")
        now += 31L * 24 * 60 * 60 * 1_000
        assertEquals(emptyList(), store.listChanges())
        store.deleteTrip("2")
        assertEquals(listOf("2"), store.listChanges().flatMap { it.originals }.map { it.id })
    }

    @Test
    fun importingAgainSkipsTripsThatWereCut() {
        val store = newStore("replaced")
        val gpx = File(temp.root, "cut.gpx").apply { writeText(GpxCodec.write(drive("x", 10.0, null))) }
        val trip = store.importGpxFiles(listOf(gpx)).imported.single()
        store.replaceTrips(listOf(trip.id), listOf(TripEditor.trim(trip, 1_120_000L, 1_480_000L, SpeedThresholds())!!))
        assertEquals(1, store.importGpxFiles(listOf(gpx)).duplicateCount)
        assertEquals(1, store.listTrips().size)
        assertFailsWith<WheelFormatException> { store.replaceTrips(listOf("gone"), listOf(trip)) }
        assertEquals(1, store.listTrips().size)
    }

    @Test
    fun aLookupDoesNotUndoAnEdit() {
        val store = newStore("lookup")
        store.saveTrip(drive("1", 10.0, null))
        val before = store.loadTrip("1")!!
        assertTrue(store.saveIfUnchanged(before, before.copy(startAddress = "Home")))
        store.saveTrip(store.loadTrip("1")!!.copy(title = "Edited"))
        assertEquals(false, store.saveIfUnchanged(before, before.copy(endAddress = "Office")))
        assertEquals("Edited", store.loadTrip("1")!!.title)
    }

    @Test
    fun weatherSurvivesLookupsBackupsAndUndoButNotACut() {
        val store = newStore("weather")
        val weather = TripWeather(listOf(WeatherReading(1_000_000L, -1.5, 0.4, 0.2, 12.0, 71)))
        store.saveTrip(drive("1", 10.0, null))
        val before = store.loadTrip("1")!!
        assertNull(before.weather)
        assertTrue(store.saveWeather(before, weather))
        // A lookup that began before the weather was known.
        assertTrue(store.saveIfUnchanged(before, before.copy(startAddress = "Home")))
        val saved = store.loadTrip("1")!!
        assertEquals("Home" to weather, saved.startAddress to saved.weather)

        val backup = File(temp.root, "weather.zip")
        store.exportBackup(backup)
        val target = newStore("weather-target")
        target.importBackup(backup, BackupImportMode.MERGE)
        assertEquals(weather, target.loadTrip("1")!!.weather)

        val cut = TripEditor.trim(saved, 1_120_000L, 1_480_000L, SpeedThresholds())!!
        val change = store.replaceTrips(listOf("1"), listOf(cut))
        assertNull(store.loadTrip("1")!!.weather)
        // The weather of the whole route is not that of the part.
        assertEquals(false, store.saveWeather(saved, weather))
        store.undoChange(change)
        assertEquals(weather, store.loadTrip("1")!!.weather)
    }

    @Test
    fun routePreviewIsThinnedButKeepsTheEnds() {
        val store = newStore("preview")
        val points = List(1_000) { TrackPoint(timestampMs = 1_700_000_000_000L + it * 1_000L, lat = 49.0 + it * 1e-4, lng = 7.0) }
        store.saveTrip(
            Trip(
                id = "long",
                triggerSource = TriggerSource.MANUAL,
                startUtcMs = points.first().timestampMs,
                startUtcOffsetMinutes = 0,
                segments = listOf(TrackSegment(points)),
            ),
        )
        val preview = store.loadRoutePreview("long").single().points
        assertTrue(preview.size in 50..70)
        assertEquals(points.first().lat, preview.first().lat)
        assertEquals(points.last().lat, preview.last().lat)
        assertEquals(emptyList(), store.loadRoutePreview("missing"))
    }

    @Test
    fun keepsTheDesignAndDefaultsToTheFirstOne() {
        val store = newStore("store-design")
        assertEquals(ClusterDesign.W201, store.loadSettings().design)
        store.saveSettings(AppSettings(design = ClusterDesign.W204))
        assertEquals(ClusterDesign.W204, store.loadSettings().design)
        // Settings saved before there was a choice.
        assertEquals(ClusterDesign.W201, JsonCodec.decodeSettings("""{"schemaVersion":1}""").design)
    }

    @Test
    fun renamesTripsAndFindsTheirEnds() {
        val store = newStore("store-names")
        val first = store.saveTrip(sampleTrip("a"))
        val second = store.saveTrip(sampleTrip("b", eastOffset = 500.0))
        store.saveTrip(sampleTrip("empty").copy(segments = emptyList<TrackSegment>()))

        val ends = store.loadTripEnds()
        assertEquals(setOf("a", "b"), ends.keys)
        assertEquals(second.startPoint!!.geoPoint to second.endPoint!!.geoPoint, ends["b"])

        store.renameTrips(mapOf("a" to "Home → Work"))
        assertEquals(first.copy(title = "Home → Work"), store.loadTrip("a"))
        assertEquals("Trip b", store.loadTrip("b")?.title)
    }

    @Test
    fun keepsPlacesInSettingsAndAddsThoseOfAMergedBackup() {
        val home = NamedPlace("1", "Home", GeoPoint(48.1, 11.5))
        val source = newStore("store-places")
        source.saveSettings(AppSettings(places = listOf(home, NamedPlace("2", "Work", GeoPoint(48.2, 11.6), 100))))
        val backup = File(temp.root, "places.zip")
        source.exportBackup(backup)

        val target = newStore("store-places-target")
        target.saveSettings(AppSettings(design = ClusterDesign.W206, places = listOf(home.copy(name = "My home"))))
        target.importBackup(backup, BackupImportMode.MERGE)
        assertEquals(listOf("My home", "Work"), target.loadSettings().places.map { it.name })
        assertEquals(ClusterDesign.W206, target.loadSettings().design)
    }

    @Test
    fun starsSurviveEditsLookupsBackupsAndUndo() {
        val store = newStore("stars")
        store.saveTrip(sampleTrip("a"))
        val before = store.loadTrip("a")!!
        store.setStarred("a", true)
        // A lookup that began before the star was set.
        assertTrue(store.saveIfUnchanged(before, before.copy(startAddress = "Home")))
        assertEquals(true to "Home", store.loadTrip("a")!!.let { it.isStarred to it.startAddress })
        store.saveTrip(store.loadTrip("a")!!.copy(title = "Edited"))
        assertTrue(store.listTripSummaries().single().isStarred)

        store.undoChange(store.deleteTrip("a")!!)
        assertTrue(store.loadTrip("a")!!.isStarred)
        val zip = File(temp.root, "stars.zip").also { store.exportBackup(it) }
        val other = newStore("stars-other").also { it.importBackup(zip, BackupImportMode.MERGE) }
        assertTrue(other.loadTrip("a")!!.isStarred)
        store.setStarred("a", false)
        assertEquals(false, store.loadTrip("a")!!.isStarred)
    }

    @Test
    fun addsStarsToAnOlderDatabase() {
        val dir = File(temp.root, "stars-old")
        newStore("stars-old").run {
            saveTrip(sampleTrip("a"))
            saveTrip(sampleTrip("b", startSeconds = 1_700_001_000.0))
            deleteTrip("b")
        }
        JdbcSqliteConnection(File(dir, "wheel.db")).use { db ->
            for (table in listOf("trips", "removed_trips")) db.execute("ALTER TABLE $table DROP COLUMN is_starred")
        }
        val store = newStore("stars-old")
        store.undoChange(store.listChanges().single().id)
        assertEquals(listOf("b" to false, "a" to false), store.listTripSummaries().map { it.id to it.isStarred })
        store.setStarred("b", true)
        store.deleteTrip("b")
        store.undoChange(store.listChanges().single().id)
        assertTrue(store.loadTrip("b")!!.isStarred)
    }

    @Test
    fun addsDriveFiguresToOlderTrips() {
        val store = newStore("drive-figures")
        val complete = store.saveTrip(sampleTrip("a")).stats!!
        assertNotNull(complete.drive)
        store.saveTrip(sampleTrip("a").copy(stats = complete.copy(drive = null)))
        val before = store.loadTrip("a")!!
        assertNull(before.stats!!.drive)
        assertTrue(store.addDriveFigures("a"))
        assertTrue(store.addDriveFigures("a"))
        assertEquals(complete, store.listTripSummaries().single().stats)
        assertTrue(store.saveIfUnchanged(before, before.copy(endAddress = "Office")))
        assertEquals(complete, store.loadTrip("a")!!.stats)
        assertEquals(false, store.addDriveFigures("missing"))
        store.saveTrip(Trip(id = "empty", startUtcMs = 0L, stats = complete.copy(drive = null)))
        assertEquals(false, store.addDriveFigures("empty"))
    }

    @Test
    fun keepsNewRoadsUpToDate() {
        val store = newStore("new-roads")
        /** A straight road north from [from] km to [to] km, with a point every 20 m. */
        fun trip(id: String, day: Int, from: Int, to: Int): Trip {
            val start = day * 86_400_000L
            val points = (from * 50..to * 50).mapIndexed { index, step -> TrackPoint(start + index * 1_000L, 50.0 + step * 20 / 111_195.0, 8.0) }
            return Trip(id = id, startUtcMs = start, segments = listOf(TrackSegment(points)))
        }
        fun km() = store.newRoadMeters().mapValues { (it.value / 1_000).roundToInt() }
        store.saveTrip(trip("b", 2, 0, 10))
        store.saveTrip(trip("d", 4, 5, 12))
        assertTrue(store.updateNewRoads())
        assertEquals(mapOf("b" to 10, "d" to 2), km())
        assertEquals(false, store.updateNewRoads())
        assertEquals(2_000.0, store.loadNewRoads("d").single().let { Geodesic.distanceMeters(it.first(), it.last()) }, 60.0)

        // A later trip needs only itself. An earlier one changes those after it.
        val steps = mutableListOf<Pair<Int, Int>>()
        store.saveTrip(trip("e", 5, 8, 15))
        assertTrue(store.updateNewRoads { done, total -> steps += done to total })
        assertEquals(listOf(0 to 1), steps)
        assertEquals(mapOf("b" to 10, "d" to 2, "e" to 3), km())
        store.saveTrip(trip("c", 3, 10, 11))
        assertTrue(store.updateNewRoads())
        assertEquals(mapOf("b" to 10, "c" to 1, "d" to 1, "e" to 3), km())
        store.deleteTrip("b")
        assertTrue(store.updateNewRoads())
        assertEquals(mapOf("c" to 1, "d" to 6, "e" to 3), km())
        // Neither a star nor a new title does.
        store.setStarred("c", true)
        store.renameTrips(mapOf("d" to "Home"))
        assertEquals(false, store.updateNewRoads())
        store.deleteTrip("e")
        store.updateNewRoads()
        assertEquals(setOf("c", "d"), km().keys)
        assertEquals(emptyList(), store.loadNewRoads("e"))
    }

    @Test
    fun keepsLinesAsText() {
        val lines = listOf(listOf(GeoPoint(-33.86785, 151.20732), GeoPoint(-33.86, 151.3)), listOf(GeoPoint(50.0, -8.00001), GeoPoint(50.00001, 8.0), GeoPoint(0.0, 0.0)))
        val decoded = LineCodec.decode(LineCodec.encode(lines))
        lines.flatten().zip(decoded.flatten()).forEach { (a, b) -> assertTrue(Geodesic.distanceMeters(a, b) < 1.0) }
        assertEquals(lines.map { it.size }, decoded.map { it.size })
        assertEquals(emptyList(), LineCodec.decode(LineCodec.encode(emptyList())))
    }
}
