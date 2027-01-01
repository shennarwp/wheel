package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.stats.StatsCalculator
import java.io.File
import java.util.UUID

/** Adds the trips of other apps, and skips those that are here already. */
internal class TripImports(
    private val db: SqliteConnection,
    private val tables: StoreTables,
    private val odometer: Odometer,
    private val offsetProvider: (Long) -> Int,
) {
    fun gpxFiles(
        files: List<File>,
        defaultVehicleId: String?,
    ): GpxImportResult {
        if (files.isEmpty()) return GpxImportResult(emptyList(), 0, emptyList())
        val settings = tables.loadSettings()
        val read = GpxSourceReader.read(files)
        val errors = read.errors.toMutableList()
        val imported = mutableListOf<Trip>()
        var duplicates = 0

        db.transaction {
            val seenKeys = existingDedupeKeys()
            for (candidate in read.candidates) {
                val segments = candidate.parsed.segments.filter { it.points.isNotEmpty() }
                val points: List<TrackPoint> = segments.flatMap { it.points }
                if (segments.isEmpty() || points.isEmpty()) {
                    val reason = if (candidate.parsed.lacksTimes) "the points have no times" else "no track points"
                    errors.add("${candidate.title}: $reason")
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
                imported.add(tables.upsertTrip(trip, settings.speedThresholds))
            }
            if (imported.isNotEmpty()) tables.writeManifest()
        }
        return GpxImportResult(imported = imported, duplicateCount = duplicates, errors = errors)
    }

    fun fuelioBackup(zipFile: File): FuelioImportResult {
        val settings = tables.loadSettings()
        val parsed = FuelioImporter.parse(
            backupZip = zipFile,
            gpsConfig = settings.gpsFilter.toConfig(),
            thresholds = settings.speedThresholds,
            offsetProvider = offsetProvider,
        )
        val warnings = parsed.warnings.toMutableList()

        var vehiclesAdded = 0
        var vehiclesUpdated = 0
        val importedTrips = mutableListOf<Trip>()
        var duplicates = 0

        db.transaction {
            val existingVehicles = tables.loadVehicles().toMutableList()
            for (vehicle in parsed.vehicles) {
                val index = existingVehicles.indexOfFirst { it.id == vehicle.id }
                if (index >= 0) {
                    val existing = existingVehicles[index]
                    // Details may have been edited in Wheel, so only empty ones are filled in. Recorded
                    // trips may have advanced the odometer past the backup's reading.
                    val merged = existing.copy(
                        make = existing.make.ifBlank { vehicle.make },
                        model = existing.model.ifBlank { vehicle.model },
                        year = existing.year ?: vehicle.year,
                        plate = existing.plate.ifBlank { vehicle.plate },
                        nickname = existing.nickname.ifBlank { vehicle.nickname },
                        fuelType = existing.fuelType.ifBlank { vehicle.fuelType },
                        notes = existing.notes.ifBlank { vehicle.notes },
                        guid = existing.guid ?: vehicle.guid,
                        odometerKm = listOfNotNull(existing.odometerKm, vehicle.odometerKm).maxOrNull(),
                    )
                    if (existing != merged) {
                        if (existing.odometerKm != merged.odometerKm) odometer.markRead(merged)
                        existingVehicles[index] = merged
                        vehiclesUpdated++
                    }
                } else {
                    existingVehicles.add(vehicle)
                    vehiclesAdded++
                }
            }
            if (vehiclesAdded > 0 || vehiclesUpdated > 0) {
                tables.replaceVehicles(existingVehicles)
            }

            val seenKeys = existingDedupeKeys()
            for (trip in parsed.trips) {
                val hash = trip.trackHash ?: TrackHash.compute(trip.allPoints)
                val key = trip.startUtcMs to hash
                if (key in seenKeys) {
                    duplicates++
                    continue
                }
                seenKeys.add(key)
                importedTrips.add(tables.upsertTrip(trip, settings.speedThresholds))
            }
            if (importedTrips.isNotEmpty() || vehiclesAdded > 0 || vehiclesUpdated > 0) {
                tables.writeManifest()
            }
        }
        return FuelioImportResult(
            importedTrips = importedTrips,
            vehiclesAdded = vehiclesAdded,
            vehiclesUpdated = vehiclesUpdated,
            duplicateCount = duplicates,
            warnings = warnings,
        )
    }

    private fun existingDedupeKeys(): MutableSet<Pair<Long, String>> {
        val keys = mutableSetOf<Pair<Long, String>>()
        val rows = db.query("SELECT id, start_utc_ms, track_hash FROM trips")
        for (row in rows) {
            val startUtcMs = row.long("start_utc_ms")
            var hash = row.str("track_hash")
            if (hash == null) {
                val id = row.str("id") ?: continue
                val points = tables.loadSegments(id).flatMap { it.points }
                if (points.isEmpty()) continue
                hash = TrackHash.compute(points)
            }
            keys.add(startUtcMs to hash)
        }
        db.query("SELECT start_utc_ms, track_hash FROM replaced_tracks").forEach { row ->
            keys.add(row.long("start_utc_ms") to row.requiredStr("track_hash"))
        }
        return keys
    }
}
