package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

private val SYNCED_TRIPS_SERIALIZER = MapSerializer(String.serializer(), String.serializer())

/** What [Backups.importSynced] has read of each trip. */
private const val SYNCED_TRIPS_KEY = "synced_trips"
private val TRIP_SIDECAR_PATTERN = Regex("^trips/([^/]+)\\.json$")

/** Writes everything to a ZIP file, and reads it from one of a backup or of the main phone. */
internal class Backups(
    private val db: SqliteConnection,
    private val tables: StoreTables,
    private val fuelings: VehicleRecords<Fueling>,
    private val costs: VehicleRecords<Cost>,
    private val vehicleRecords: List<VehicleRecords<*>>,
    private val photos: VehiclePhotos,
) {
    fun export(outFile: File): BackupExportResult {
        val trips = tables.listTrips().sortedBy { it.id }
        val vehicles = tables.loadVehicles()
        val settings = tables.loadSettings()
        val manifest = db.transaction { tables.writeManifest() }

        outFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            for (trip in trips) {
                putEntry(zip, "trips/${trip.id}.gpx", GpxCodec.write(trip).toByteArray(Charsets.UTF_8))
                putEntry(zip, "trips/${trip.id}.json", SidecarCodec.encode(trip).toByteArray(Charsets.UTF_8))
            }
            for (vehicle in vehicles) {
                photos.of(vehicle.id)?.let { putEntry(zip, "vehicle-photos/${it.name}", it.readBytes()) }
            }
            putEntry(zip, "vehicles.json", JsonCodec.encodeVehicles(vehicles).toByteArray(Charsets.UTF_8))
            vehicleRecords.forEach { putEntry(zip, it.fileName, it.encodeAll().toByteArray(Charsets.UTF_8)) }
            CsvExporter.fileNames(vehicles).forEach { (vehicleId, name) ->
                fun putCsv(list: String, text: String) = putEntry(zip, "csv/$name - $list.csv", text.toByteArray(Charsets.UTF_8))
                fuelings.of(vehicleId).takeIf { it.isNotEmpty() }?.let { putCsv("fuel", CsvExporter.fuelings(it)) }
                costs.of(vehicleId).takeIf { it.isNotEmpty() }?.let { putCsv("costs", CsvExporter.costs(it)) }
            }
            putEntry(zip, "settings.json", JsonCodec.encodeSettings(settings).toByteArray(Charsets.UTF_8))
            putEntry(zip, "manifest.json", ManifestCodec.encode(manifest).toByteArray(Charsets.UTF_8))
        }
        return BackupExportResult(outFile, manifest)
    }

    fun import(zipFile: File, mode: BackupImportMode): BackupImportResult {
        val entries = readZipEntries(zipFile)
        checkManifest(entries["manifest.json"])

        val importedSettings = entries["settings.json"]?.let {
            JsonCodec.decodeSettings(it.toString(Charsets.UTF_8))
        } ?: AppSettings()
        val importedVehicles = entries["vehicles.json"]?.let {
            JsonCodec.decodeVehicles(it.toString(Charsets.UTF_8))
        } ?: emptyList()

        val importedRecords = vehicleRecords.map { it.readBackup(entries[it.fileName]?.toString(Charsets.UTF_8)) }

        val importedTrips = mutableListOf<Trip>()
        for ((name, bytes) in entries) {
            val match = TRIP_SIDECAR_PATTERN.matchEntire(name) ?: continue
            val baseId = match.groupValues[1]
            val sidecarTrip = SidecarCodec.decode(bytes.toString(Charsets.UTF_8))
            val id = sidecarTrip.id
            validateTripId(id)
            val gpxBytes = entries["trips/$id.gpx"]
                ?: entries["trips/$baseId.gpx"]
                ?: throw WheelFormatException("Backup trip $id is missing its GPX file")
            val parsed = GpxCodec.parse(gpxBytes)
            importedTrips.add(sidecarTrip.copy(id = id, segments = parsed.segments))
        }

        val newPhotos = importedVehicles.mapNotNull { vehicle ->
            entries["vehicle-photos/${vehicle.id}.jpg"]?.let { vehicle.id to it }
        }.toMap()

        // Photos live outside the database, so they only change once its transaction has succeeded.
        return when (mode) {
            BackupImportMode.MERGE -> {
                merge(importedTrips, importedVehicles, importedSettings, importedRecords).also {
                    // A vehicle that is already here keeps its own photo, but gets one if it has none.
                    photos.writeAll(newPhotos.filterKeys { photos.of(it) == null })
                }
            }

            BackupImportMode.REPLACE ->
                replace(importedTrips, importedVehicles, importedSettings, importedRecords).also {
                    photos.deleteAllBut(emptySet())
                    photos.writeAll(newPhotos)
                }
        }
    }

    private fun checkManifest(bytes: ByteArray?) {
        if (bytes == null) throw WheelFormatException("Backup is missing manifest.json")
        val manifest = ManifestCodec.decode(bytes.toString(Charsets.UTF_8))
        if (manifest.schemaVersion > WheelFormat.SCHEMA_VERSION) {
            throw WheelFormatException(
                "Unsupported backup schemaVersion ${manifest.schemaVersion} (supported ${WheelFormat.SCHEMA_VERSION})",
            )
        }
        if (manifest.schemaVersion < 1) {
            throw WheelFormatException("Invalid backup schemaVersion ${manifest.schemaVersion}")
        }
    }

    private fun merge(
        importedTrips: List<Trip>,
        importedVehicles: List<Vehicle>,
        importedSettings: AppSettings,
        importedRecords: List<VehicleRecords.Backup<*>>,
    ): BackupImportResult = db.transaction {
        val existingSettings = tables.loadSettings()
        val existingVehicles = tables.loadVehicles().toMutableList()
        val existingVehicleIds = existingVehicles.map { it.id }.toMutableSet()
        val importedTripIds = mutableListOf<Trip>()
        val skipped = mutableListOf<String>()

        for (trip in importedTrips) {
            validateTripId(trip.id)
            if (tables.tripExists(trip.id)) {
                skipped.add(trip.id)
                continue
            }
            val saved = tables.upsertTrip(trip, existingSettings.speedThresholds)
            importedTripIds.add(saved)
        }

        var vehiclesAdded = 0
        for (vehicle in importedVehicles) {
            if (existingVehicleIds.add(vehicle.id)) {
                existingVehicles.add(vehicle)
                vehiclesAdded++
            }
        }
        if (vehiclesAdded > 0) tables.replaceVehicles(existingVehicles)
        importedRecords.forEach { it.merge(existingVehicleIds) }
        val knownPlaces = existingSettings.places.map { it.id }.toSet()
        val newPlaces = importedSettings.places.filter { it.id !in knownPlaces }
        if (newPlaces.isNotEmpty()) tables.saveSettings(existingSettings.copy(places = existingSettings.places + newPlaces))
        tables.writeManifest()
        BackupImportResult(
            mode = BackupImportMode.MERGE,
            importedTrips = importedTripIds,
            skippedTripIds = skipped,
            vehiclesAdded = vehiclesAdded,
            settingsReplaced = false,
        )
    }

    private fun replace(
        importedTrips: List<Trip>,
        importedVehicles: List<Vehicle>,
        importedSettings: AppSettings,
        importedRecords: List<VehicleRecords.Backup<*>>,
    ): BackupImportResult = db.transaction {
        tables.deleteAllTrips()
        val importedWithStats = mutableListOf<Trip>()
        for (trip in importedTrips) {
            validateTripId(trip.id)
            importedWithStats.add(tables.upsertTrip(trip, importedSettings.speedThresholds))
        }
        tables.replaceVehicles(importedVehicles)
        importedRecords.forEach { it.replace() }
        tables.saveSettings(importedSettings)
        tables.writeManifest()
        BackupImportResult(
            mode = BackupImportMode.REPLACE,
            importedTrips = importedWithStats,
            skippedTripIds = emptyList(),
            vehiclesAdded = importedVehicles.size,
            settingsReplaced = true,
        )
    }

    /**
     * Makes the trips, vehicles and entries here the same as in the [zipFile] of the main phone. The settings of this
     * device stay, apart from those that belong to the data. Only trips that changed since the last file are read,
     * unless this [readsAll].
     */
    fun importSynced(zipFile: File, readsAll: Boolean = false): SyncResult = SyncFile.open(zipFile).use { file ->
        checkManifest(file.bytes("manifest.json"))
        val settings = file.text("settings.json")?.let(JsonCodec::decodeSettings) ?: AppSettings()
        val vehicles = file.text("vehicles.json")?.let(JsonCodec::decodeVehicles).orEmpty()
        val records = vehicleRecords.map { it.readBackup(file.text(it.fileName)) }

        val before = tables.tripIds()
        val marks = file.tripMarks()
        // The main phone was set up anew. This may be the last copy of the trips.
        if (marks.isEmpty() && before.isNotEmpty()) throw WheelFormatException("The file has no trips, so the ones here were kept")
        val read = if (readsAll) emptyMap() else tables.metadata(SYNCED_TRIPS_KEY)?.let { wheelJson.decodeFromString(SYNCED_TRIPS_SERIALIZER, it) }.orEmpty()
        val changed = marks.filter { (id, mark) -> id !in before || read[id] != mark }.keys.map { id ->
            validateTripId(id)
            val trip = SidecarCodec.decode(file.text("trips/$id.json") ?: throw WheelFormatException("Trip $id is missing"))
            if (trip.id != id) throw WheelFormatException("Trip $id has another id")
            trip.copy(segments = GpxCodec.parse(file.bytes("trips/$id.gpx") ?: throw WheelFormatException("Trip $id is missing its GPX file")).segments)
        }
        val gone = before - marks.keys
        val newPhotos = vehicles.mapNotNull { vehicle -> file.bytes("vehicle-photos/${vehicle.id}.jpg")?.let { vehicle.id to it } }.toMap()

        db.transaction {
            for (table in CHANGE_TABLES) db.execute("DELETE FROM $table")
            gone.forEach(tables::deleteTrip)
            changed.forEach { tables.upsertTrip(it, settings.speedThresholds) }
            tables.replaceVehicles(vehicles)
            records.forEach { it.replace() }
            tables.saveSettings(
                tables.loadSettings().copy(
                    speedThresholds = settings.speedThresholds,
                    defaultVehicleId = settings.defaultVehicleId,
                    places = settings.places,
                ),
            )
            tables.setMetadata(SYNCED_TRIPS_KEY, wheelJson.encodeToString(SYNCED_TRIPS_SERIALIZER, marks))
            tables.writeManifest()
        }
        photos.deleteAllBut(newPhotos.keys)
        // The same photo is not written again.
        photos.writeAll(newPhotos.filterNot { (id, jpeg) -> photos.of(id)?.readBytes()?.contentEquals(jpeg) == true })
        SyncResult(trips = marks.size, tripsChanged = changed.size, tripsDeleted = gone.size)
    }

    private fun readZipEntries(zipFile: File): Map<String, ByteArray> {
        if (!zipFile.exists()) throw WheelFormatException("Backup file not found: ${zipFile.path}")
        val entries = linkedMapOf<String, ByteArray>()
        try {
            ZipInputStream(zipFile.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name.removePrefix("./")
                    entries[name] = zip.readBytes()
                }
            }
        } catch (error: WheelFormatException) {
            throw error
        } catch (error: Exception) {
            throw WheelFormatException("Invalid backup ZIP", error)
        }
        return entries
    }

    private fun putEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }
}
