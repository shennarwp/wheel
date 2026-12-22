package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.stats.StatsCalculator
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class BackupImportMode {
    MERGE,
    REPLACE,
}

data class BackupExportResult(
    val file: File,
    val manifest: Manifest,
)

data class BackupImportResult(
    val mode: BackupImportMode,
    val importedTrips: List<Trip>,
    val skippedTripIds: List<String>,
    val vehiclesAdded: Int,
    val settingsReplaced: Boolean,
)

data class GpxImportResult(
    val imported: List<Trip>,
    val duplicateCount: Int,
    val errors: List<String>,
)

class TripStore(
    private val rootDir: File,
    private val offsetProvider: (Long) -> Int = { TimeZone.getDefault().getOffset(it) / 60_000 },
) {
    private val tripsDir = File(rootDir, "trips")
    private val vehiclesFile = File(rootDir, "vehicles.json")
    private val settingsFile = File(rootDir, "settings.json")
    private val manifestFile = File(rootDir, "manifest.json")

    init {
        rootDir.mkdirs()
        tripsDir.mkdirs()
    }

    fun saveTrip(trip: Trip): Trip {
        val thresholds = loadSettings().speedThresholds
        val saved = writeTripFiles(trip, thresholds)
        writeManifest()
        return saved
    }

    fun loadTrip(id: String): Trip? {
        validateTripId(id)
        val sidecarFile = File(tripsDir, "$id.json")
        if (!sidecarFile.exists()) return null
        val sidecar = SidecarCodec.decode(sidecarFile.readText(Charsets.UTF_8))
        val gpxFile = File(tripsDir, "$id.gpx")
        val segments: List<TrackSegment> = if (gpxFile.exists()) {
            GpxCodec.parse(gpxFile.inputStream()).segments
        } else {
            emptyList()
        }
        val trip = sidecar.copy(segments = segments)
        return if (trip.stats == null && segments.isNotEmpty()) {
            trip.copy(stats = StatsCalculator.compute(segments, loadSettings().speedThresholds))
        } else {
            trip
        }
    }

    fun listTrips(): List<Trip> {
        val files = tripsDir.listFiles { file -> file.isFile && file.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            val id = file.name.removeSuffix(".json")
            runCatching { loadTrip(id) }.getOrNull()
        }.sortedByDescending { it.startUtcMs }
    }

    fun deleteTrip(id: String) {
        validateTripId(id)
        File(tripsDir, "$id.json").delete()
        File(tripsDir, "$id.gpx").delete()
        writeManifest()
    }

    fun loadVehicles(): List<Vehicle> {
        if (!vehiclesFile.exists()) return emptyList()
        return JsonCodec.decodeVehicles(vehiclesFile.readText(Charsets.UTF_8))
    }

    fun saveVehicles(vehicles: List<Vehicle>) {
        writeVehiclesFile(vehicles)
        writeManifest()
    }

    fun loadSettings(): AppSettings {
        if (!settingsFile.exists()) return AppSettings()
        return JsonCodec.decodeSettings(settingsFile.readText(Charsets.UTF_8))
    }

    fun saveSettings(settings: AppSettings) {
        writeSettingsFile(settings)
        writeManifest()
    }

    fun loadManifest(): Manifest? {
        if (!manifestFile.exists()) return null
        return ManifestCodec.decode(manifestFile.readText(Charsets.UTF_8))
    }

    fun exportBackup(outFile: File): BackupExportResult {
        val trips = listTrips().sortedBy { it.id }
        val vehicles = loadVehicles()
        val settings = loadSettings()
        val manifest = Manifest(
            schemaVersion = WheelFormat.SCHEMA_VERSION,
            appVersion = WheelFormat.APP_VERSION,
            exportedAt = TimeFormat.formatUtc(System.currentTimeMillis()),
            counts = ManifestCounts(trips = trips.size, vehicles = vehicles.size),
        )
        writeBytes(manifestFile, ManifestCodec.encode(manifest).toByteArray(Charsets.UTF_8))

        outFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            for (trip in trips) {
                putEntry(zip, "trips/${trip.id}.gpx", GpxCodec.write(trip).toByteArray(Charsets.UTF_8))
                putEntry(zip, "trips/${trip.id}.json", SidecarCodec.encode(trip).toByteArray(Charsets.UTF_8))
            }
            putEntry(zip, "vehicles.json", JsonCodec.encodeVehicles(vehicles).toByteArray(Charsets.UTF_8))
            putEntry(zip, "settings.json", JsonCodec.encodeSettings(settings).toByteArray(Charsets.UTF_8))
            putEntry(zip, "manifest.json", ManifestCodec.encode(manifest).toByteArray(Charsets.UTF_8))
        }
        return BackupExportResult(outFile, manifest)
    }

    fun importBackup(zipFile: File, mode: BackupImportMode): BackupImportResult {
        val entries = readZipEntries(zipFile)
        val manifestBytes = entries["manifest.json"]
            ?: throw WheelFormatException("Backup is missing manifest.json")
        val manifest = ManifestCodec.decode(manifestBytes.toString(Charsets.UTF_8))
        if (manifest.schemaVersion > WheelFormat.SCHEMA_VERSION) {
            throw WheelFormatException(
                "Unsupported backup schemaVersion ${manifest.schemaVersion} (supported ${WheelFormat.SCHEMA_VERSION})",
            )
        }
        if (manifest.schemaVersion < 1) {
            throw WheelFormatException("Invalid backup schemaVersion ${manifest.schemaVersion}")
        }

        val importedSettings = entries["settings.json"]?.let {
            JsonCodec.decodeSettings(it.toString(Charsets.UTF_8))
        } ?: AppSettings()
        val importedVehicles = entries["vehicles.json"]?.let {
            JsonCodec.decodeVehicles(it.toString(Charsets.UTF_8))
        } ?: emptyList()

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

        return when (mode) {
            BackupImportMode.MERGE -> importBackupMerge(importedTrips, importedVehicles, importedSettings)
            BackupImportMode.REPLACE -> importBackupReplace(importedTrips, importedVehicles, importedSettings)
        }
    }

    fun importGpxFiles(
        files: List<File>,
        defaultVehicleId: String? = loadSettings().defaultVehicleId,
    ): GpxImportResult {
        if (files.isEmpty()) return GpxImportResult(emptyList(), 0, emptyList())
        val settings = loadSettings()
        val read = GpxSourceReader.read(files)
        val errors = read.errors.toMutableList()
        val seenKeys = existingDedupeKeys()
        val imported = mutableListOf<Trip>()
        var duplicates = 0

        for (candidate in read.candidates) {
            val segments = candidate.parsed.segments.filter { it.points.isNotEmpty() }
            val points: List<TrackPoint> = segments.flatMap { it.points }
            if (segments.isEmpty() || points.isEmpty()) {
                errors.add("${candidate.title}: no track points")
                continue
            }
            val startUtcMs = points.first().timestampMs
            val trackHash = TrackHash.compute(points)
            val key = startUtcMs to trackHash
            if (key in seenKeys) {
                duplicates++
                continue
            }
            seenKeys.add(key)
            val trip = Trip(
                id = UUID.randomUUID().toString(),
                title = candidate.title,
                triggerSource = TriggerSource.IMPORT,
                startUtcMs = startUtcMs,
                startUtcOffsetMinutes = offsetProvider(startUtcMs),
                segments = segments,
                vehicleId = defaultVehicleId,
                stats = StatsCalculator.compute(segments, settings.speedThresholds),
                trackHash = trackHash,
                schemaVersion = WheelFormat.SCHEMA_VERSION,
            )
            val saved = writeTripFiles(trip, settings.speedThresholds)
            imported.add(saved)
        }
        if (imported.isNotEmpty()) writeManifest()
        return GpxImportResult(imported = imported, duplicateCount = duplicates, errors = errors)
    }

    private fun existingDedupeKeys(): MutableSet<Pair<Long, String>> {
        val keys = mutableSetOf<Pair<Long, String>>()
        for (trip in listTrips()) {
            val points = trip.allPoints
            if (points.isEmpty()) continue
            val hash = trip.trackHash ?: TrackHash.compute(points)
            keys.add(trip.startUtcMs to hash)
        }
        return keys
    }

    private fun importBackupMerge(
        importedTrips: List<Trip>,
        importedVehicles: List<Vehicle>,
        importedSettings: AppSettings,
    ): BackupImportResult {
        val existingSettings = loadSettings()
        val existingVehicles = loadVehicles().toMutableList()
        val existingVehicleIds = existingVehicles.map { it.id }.toMutableSet()
        val importedTripIds = mutableListOf<Trip>()
        val skipped = mutableListOf<String>()

        for (trip in importedTrips) {
            validateTripId(trip.id)
            if (File(tripsDir, "${trip.id}.json").exists()) {
                skipped.add(trip.id)
                continue
            }
            val saved = writeTripFiles(trip, existingSettings.speedThresholds)
            importedTripIds.add(saved)
        }

        var vehiclesAdded = 0
        for (vehicle in importedVehicles) {
            if (existingVehicleIds.add(vehicle.id)) {
                existingVehicles.add(vehicle)
                vehiclesAdded++
            }
        }
        if (vehiclesAdded > 0) writeVehiclesFile(existingVehicles)
        writeManifest()
        return BackupImportResult(
            mode = BackupImportMode.MERGE,
            importedTrips = importedTripIds,
            skippedTripIds = skipped,
            vehiclesAdded = vehiclesAdded,
            settingsReplaced = false,
        )
    }

    private fun importBackupReplace(
        importedTrips: List<Trip>,
        importedVehicles: List<Vehicle>,
        importedSettings: AppSettings,
    ): BackupImportResult {
        tripsDir.listFiles()?.forEach { it.delete() }
        val importedWithStats = mutableListOf<Trip>()
        for (trip in importedTrips) {
            validateTripId(trip.id)
            importedWithStats.add(writeTripFiles(trip, importedSettings.speedThresholds))
        }
        writeVehiclesFile(importedVehicles)
        writeSettingsFile(importedSettings)
        writeManifest()
        return BackupImportResult(
            mode = BackupImportMode.REPLACE,
            importedTrips = importedWithStats,
            skippedTripIds = emptyList(),
            vehiclesAdded = importedVehicles.size,
            settingsReplaced = true,
        )
    }

    private fun writeTripFiles(trip: Trip, thresholds: com.shennarwp.wheel.core.model.SpeedThresholds): Trip {
        validateTripId(trip.id)
        val withStats = if (trip.stats == null) {
            trip.copy(stats = StatsCalculator.compute(trip.segments, thresholds))
        } else {
            trip
        }
        writeBytes(File(tripsDir, "${withStats.id}.gpx"), GpxCodec.write(withStats).toByteArray(Charsets.UTF_8))
        writeBytes(File(tripsDir, "${withStats.id}.json"), SidecarCodec.encode(withStats).toByteArray(Charsets.UTF_8))
        return withStats
    }

    private fun writeVehiclesFile(vehicles: List<Vehicle>) {
        writeBytes(vehiclesFile, JsonCodec.encodeVehicles(vehicles).toByteArray(Charsets.UTF_8))
    }

    private fun writeSettingsFile(settings: AppSettings) {
        writeBytes(settingsFile, JsonCodec.encodeSettings(settings).toByteArray(Charsets.UTF_8))
    }

    private fun writeManifest() {
        val manifest = Manifest(
            schemaVersion = WheelFormat.SCHEMA_VERSION,
            appVersion = WheelFormat.APP_VERSION,
            exportedAt = TimeFormat.formatUtc(System.currentTimeMillis()),
            counts = ManifestCounts(
                trips = tripsDir.listFiles { file -> file.isFile && file.name.endsWith(".json") }?.size ?: 0,
                vehicles = loadVehicles().size,
            ),
        )
        writeBytes(manifestFile, ManifestCodec.encode(manifest).toByteArray(Charsets.UTF_8))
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

    private fun writeBytes(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.${System.nanoTime()}.tmp")
        temp.writeBytes(bytes)
        try {
            Files.move(
                temp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun validateTripId(id: String) {
        if (id.length > 128 || !TRIP_ID_PATTERN.matches(id)) {
            throw WheelFormatException("Invalid trip id: $id")
        }
    }

    private companion object {
        val TRIP_ID_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")
        val TRIP_SIDECAR_PATTERN = Regex("^trips/([^/]+)\\.json$")
    }
}
