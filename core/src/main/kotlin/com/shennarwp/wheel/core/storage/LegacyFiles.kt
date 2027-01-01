package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.stats.StatsCalculator
import java.io.File

private const val MIGRATION_KEY = "legacy_files_migrated"

/** The files in which Wheel kept its data before it had a database. */
internal class LegacyFiles(rootDir: File, private val db: SqliteConnection, private val tables: StoreTables) {
    private val tripsDir = File(rootDir, "trips")
    private val vehiclesFile = File(rootDir, "vehicles.json")
    private val settingsFile = File(rootDir, "settings.json")
    private val manifestFile = File(rootDir, "manifest.json")

    fun migrateIfNeeded() {
        if (tables.metadata(MIGRATION_KEY) == "1") return
        val hasLegacy = tripsDir.exists() ||
            vehiclesFile.exists() ||
            settingsFile.exists() ||
            manifestFile.exists()
        if (!hasLegacy) {
            tables.setMetadata(MIGRATION_KEY, "1")
            return
        }

        val migratedTripSidecars = mutableListOf<File>()
        var migratedSettings = false
        var migratedVehicles = false
        db.transaction {
            if (settingsFile.exists()) {
                val settings = runCatching {
                    JsonCodec.decodeSettings(settingsFile.readText(Charsets.UTF_8))
                }.getOrNull()
                if (settings != null) {
                    tables.saveSettings(settings)
                    migratedSettings = true
                }
            }
            if (vehiclesFile.exists()) {
                val vehicles = runCatching {
                    JsonCodec.decodeVehicles(vehiclesFile.readText(Charsets.UTF_8))
                }.getOrNull()
                if (vehicles != null) {
                    tables.replaceVehicles(vehicles)
                    migratedVehicles = true
                }
            }
            val thresholds = tables.loadSettings().speedThresholds
            val sidecarFiles = tripsDir.listFiles { file ->
                file.isFile && file.name.endsWith(".json")
            } ?: emptyArray()
            for (sidecarFile in sidecarFiles) {
                val id = sidecarFile.name.removeSuffix(".json")
                val trip = runCatching { loadTrip(id, thresholds) }.getOrNull() ?: continue
                tables.upsertTrip(trip, thresholds)
                migratedTripSidecars.add(sidecarFile)
            }
            tables.setMetadata(MIGRATION_KEY, "1")
            tables.writeManifest()
        }

        for (sidecar in migratedTripSidecars) {
            val base = sidecar.name.removeSuffix(".json")
            sidecar.delete()
            File(tripsDir, "$base.gpx").delete()
        }
        tripsDir.listFiles()?.let { remaining ->
            if (remaining.isEmpty()) tripsDir.delete()
        }
        if (migratedVehicles) vehiclesFile.delete()
        if (migratedSettings) settingsFile.delete()
        manifestFile.delete()
    }

    private fun loadTrip(id: String, thresholds: SpeedThresholds): Trip {
        validateTripId(id)
        val sidecarFile = File(tripsDir, "$id.json")
        val sidecar = SidecarCodec.decode(sidecarFile.readText(Charsets.UTF_8))
        val gpxFile = File(tripsDir, "$id.gpx")
        val segments: List<TrackSegment> = if (gpxFile.exists()) {
            runCatching { GpxCodec.parse(gpxFile.inputStream()).segments }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val trip = sidecar.copy(segments = segments)
        return if (trip.stats == null && segments.any { it.points.isNotEmpty() }) {
            trip.copy(stats = StatsCalculator.compute(segments, thresholds))
        } else {
            trip
        }
    }
}
