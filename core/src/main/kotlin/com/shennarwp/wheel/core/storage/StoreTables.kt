package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripAnomalies
import com.shennarwp.wheel.core.model.TripOverspeed
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.stats.StatsCalculator
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

private val STRING_LIST_SERIALIZER = ListSerializer(String.serializer())
private val POINT_LIST_SERIALIZER = ListSerializer(TrackPoint.serializer())
private const val MANIFEST_KEY = "manifest"
private val SAFE_ID_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")

internal fun validateTripId(id: String) {
    if (!isSafeId(id)) throw WheelFormatException("Invalid trip id: $id")
}

internal fun isSafeId(id: String): Boolean = id.length <= 128 && SAFE_ID_PATTERN.matches(id)

/** Reads and writes the rows of trips, vehicles, settings and metadata. Changes to several of them belong in a transaction of the caller. */
internal class StoreTables(private val db: SqliteConnection) {
    fun loadTrip(id: String): Trip? {
        validateTripId(id)
        val row = db.query("SELECT * FROM trips WHERE id = ?", listOf(id)).firstOrNull() ?: return null
        val segments = loadSegments(id)
        val trip = tripFromRow(row).copy(segments = segments)
        return if (trip.stats == null && segments.any { it.points.isNotEmpty() }) {
            trip.copy(stats = StatsCalculator.compute(segments, loadSettings().speedThresholds))
        } else {
            trip
        }
    }

    fun listTrips(): List<Trip> {
        val thresholds = loadSettings().speedThresholds
        val rows = db.query("SELECT * FROM trips ORDER BY start_utc_ms DESC")
        return rows.mapNotNull { row ->
            runCatching {
                val id = row.str("id") ?: return@runCatching null
                val segments = loadSegments(id)
                val trip = tripFromRow(row).copy(segments = segments)
                if (trip.stats == null && segments.any { it.points.isNotEmpty() }) {
                    trip.copy(stats = StatsCalculator.compute(segments, thresholds))
                } else {
                    trip
                }
            }.getOrNull()
        }
    }

    fun upsertTrip(trip: Trip, thresholds: SpeedThresholds, odometerMeters: Double? = null): Trip {
        validateTripId(trip.id)
        val withStats = if (trip.stats == null) {
            trip.copy(stats = StatsCalculator.compute(trip.segments, thresholds))
        } else {
            trip
        }
        db.prepare(
            """
            INSERT OR REPLACE INTO trips(
                id, title, notes, tags_json, vehicle_id, trigger_source, start_utc_ms,
                start_utc_offset_minutes, start_address, end_address, eta_seconds, eta_source,
                countries_json, stats_json, anomalies_json, overspeed_json, raw_points_json,
                track_hash, schema_version, odometer_meters, is_starred, weather_json
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use { st ->
            var index = 1
            st.bind(index++, withStats.id)
            st.bind(index++, withStats.title)
            st.bind(index++, withStats.notes)
            st.bind(index++, wheelJson.encodeToString(STRING_LIST_SERIALIZER, withStats.tags))
            st.bind(index++, withStats.vehicleId)
            st.bind(index++, withStats.triggerSource.name)
            st.bind(index++, withStats.startUtcMs)
            st.bind(index++, withStats.startUtcOffsetMinutes)
            st.bind(index++, withStats.startAddress)
            st.bind(index++, withStats.endAddress)
            st.bind(index++, withStats.etaSeconds)
            st.bind(index++, withStats.etaSource)
            st.bind(index++, wheelJson.encodeToString(STRING_LIST_SERIALIZER, withStats.countries))
            st.bind(index++, withStats.stats?.let { wheelJson.encodeToString(TripStats.serializer(), it) })
            st.bind(index++, wheelJson.encodeToString(TripAnomalies.serializer(), withStats.anomalies))
            st.bind(index++, withStats.overspeed?.let { wheelJson.encodeToString(TripOverspeed.serializer(), it) })
            st.bind(
                index++,
                withStats.rawPoints?.let { wheelJson.encodeToString(POINT_LIST_SERIALIZER, it) },
            )
            st.bind(index++, withStats.trackHash)
            st.bind(index++, withStats.schemaVersion)
            st.bind(index++, odometerMeters)
            st.bind(index++, withStats.isStarred)
            st.bind(index, withStats.weather?.let { wheelJson.encodeToString(TripWeather.serializer(), it) })
            st.executeInsert()
        }
        deleteTripPoints(withStats.id)
        if (withStats.segments.any { it.points.isNotEmpty() }) {
            db.prepare(
                """
                INSERT INTO trip_points(
                    trip_id, segment_index, point_index, timestamp_ms, lat, lng, ele_meters,
                    speed_mps, bearing_degrees, accuracy_meters, speed_accuracy_mps,
                    provider, is_mock, elapsed_realtime_nanos
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use { st ->
                for ((segmentIndex, segment) in withStats.segments.withIndex()) {
                    for ((pointIndex, point) in segment.points.withIndex()) {
                        var index = 1
                        st.bind(index++, withStats.id)
                        st.bind(index++, segmentIndex)
                        st.bind(index++, pointIndex)
                        st.bind(index++, point.timestampMs)
                        st.bind(index++, point.lat)
                        st.bind(index++, point.lng)
                        st.bind(index++, point.eleMeters)
                        st.bind(index++, point.speedMetersPerSecond?.toDouble())
                        st.bind(index++, point.bearingDegrees?.toDouble())
                        st.bind(index++, point.accuracyMeters?.toDouble())
                        st.bind(index++, point.speedAccuracyMps?.toDouble())
                        st.bind(index++, point.provider)
                        st.bind(index++, if (point.isMock) 1L else 0L)
                        st.bind(index, point.elapsedRealtimeNanos)
                        st.executeInsert()
                    }
                }
            }
        }
        return withStats
    }

    fun tripFromRow(row: Map<String, Any?>): Trip {
        val statsJson = row.str("stats_json")
        val anomaliesJson = row.str("anomalies_json")
        val overspeedJson = row.str("overspeed_json")
        val rawPointsJson = row.str("raw_points_json")
        val triggerSource = runCatching { TriggerSource.valueOf(row.requiredStr("trigger_source")) }
            .getOrDefault(TriggerSource.MANUAL)
        return Trip(
            id = row.requiredStr("id"),
            title = row.str("title") ?: "",
            notes = row.str("notes") ?: "",
            tags = row.str("tags_json")?.let { wheelJson.decodeFromString(STRING_LIST_SERIALIZER, it) } ?: emptyList(),
            vehicleId = row.str("vehicle_id"),
            triggerSource = triggerSource,
            startUtcMs = row.long("start_utc_ms"),
            startUtcOffsetMinutes = row.int("start_utc_offset_minutes"),
            segments = emptyList(),
            startAddress = row.str("start_address"),
            endAddress = row.str("end_address"),
            etaSeconds = row.intOrNull("eta_seconds"),
            etaSource = row.str("eta_source"),
            countries = row.str("countries_json")?.let { wheelJson.decodeFromString(STRING_LIST_SERIALIZER, it) } ?: emptyList(),
            stats = statsJson?.let { wheelJson.decodeFromString(TripStats.serializer(), it) },
            anomalies = anomaliesJson?.let { wheelJson.decodeFromString(TripAnomalies.serializer(), it) } ?: TripAnomalies(),
            overspeed = overspeedJson?.let { wheelJson.decodeFromString(TripOverspeed.serializer(), it) },
            rawPoints = rawPointsJson?.let { wheelJson.decodeFromString(POINT_LIST_SERIALIZER, it) },
            trackHash = row.str("track_hash"),
            schemaVersion = row.int("schema_version"),
            isStarred = row.long("is_starred") != 0L,
            weather = row.str("weather_json")?.let { wheelJson.decodeFromString(TripWeather.serializer(), it) },
        )
    }

    fun loadSegments(tripId: String): List<TrackSegment> {
        val rows = db.query(
            "SELECT * FROM trip_points WHERE trip_id = ? ORDER BY segment_index ASC, point_index ASC",
            listOf(tripId),
        )
        return segmentsFromRows(rows)
    }

    fun segmentsFromRows(rows: List<Map<String, Any?>>): List<TrackSegment> {
        val bySegment = LinkedHashMap<Int, MutableList<TrackPoint>>()
        for (row in rows) {
            val segmentIndex = row.int("segment_index")
            val point = TrackPoint(
                timestampMs = row.long("timestamp_ms"),
                lat = row.double("lat"),
                lng = row.double("lng"),
                eleMeters = row.doubleOrNull("ele_meters"),
                speedMetersPerSecond = row.doubleOrNull("speed_mps")?.toFloat(),
                bearingDegrees = row.doubleOrNull("bearing_degrees")?.toFloat(),
                accuracyMeters = row.doubleOrNull("accuracy_meters")?.toFloat(),
                speedAccuracyMps = row.doubleOrNull("speed_accuracy_mps")?.toFloat(),
                provider = row.str("provider"),
                isMock = row.long("is_mock") != 0L,
                elapsedRealtimeNanos = row.longOrNull("elapsed_realtime_nanos"),
            )
            bySegment.getOrPut(segmentIndex) { mutableListOf() }.add(point)
        }
        return bySegment.values.map { TrackSegment(it) }
    }

    fun deleteTrip(id: String) {
        deleteTripPoints(id)
        db.prepare("DELETE FROM trips WHERE id = ?").use { st ->
            st.bind(1, id)
            st.executeUpdate()
        }
    }

    private fun deleteTripPoints(tripId: String) {
        db.prepare("DELETE FROM trip_points WHERE trip_id = ?").use { st ->
            st.bind(1, tripId)
            st.executeUpdate()
        }
    }

    fun deleteAllTrips() {
        db.prepare("DELETE FROM trip_points").use { it.executeUpdate() }
        db.prepare("DELETE FROM trips").use { it.executeUpdate() }
        for (table in CHANGE_TABLES) {
            db.prepare("DELETE FROM $table").use { it.executeUpdate() }
        }
    }

    fun tripExists(id: String): Boolean =
        db.query("SELECT 1 AS present FROM trips WHERE id = ?", listOf(id)).isNotEmpty()

    fun tripIds(): Set<String> = db.query("SELECT id FROM trips").mapTo(mutableSetOf()) { it.requiredStr("id") }

    fun loadVehicles(): List<Vehicle> =
        db.query("SELECT * FROM vehicles ORDER BY sort_order ASC").map { row ->
            Vehicle(
                id = row.requiredStr("id"),
                make = row.str("make") ?: "",
                model = row.str("model") ?: "",
                year = row.intOrNull("year"),
                plate = row.str("plate") ?: "",
                nickname = row.str("nickname") ?: "",
                fuelType = row.str("fuel_type") ?: "",
                odometerKm = row.doubleOrNull("odometer_km"),
                notes = row.str("notes") ?: "",
                guid = row.str("guid"),
                tankLiters = row.doubleOrNull("tank_liters"),
            )
        }

    fun replaceVehicles(vehicles: List<Vehicle>) {
        db.prepare("DELETE FROM vehicles").use { it.executeUpdate() }
        if (vehicles.isEmpty()) return
        db.prepare(
            """
            INSERT OR REPLACE INTO vehicles(
                id, make, model, year, plate, nickname, fuel_type, odometer_km, notes, guid, tank_liters, sort_order
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use { st ->
            vehicles.forEachIndexed { sortOrder, vehicle ->
                var index = 1
                st.bind(index++, vehicle.id)
                st.bind(index++, vehicle.make)
                st.bind(index++, vehicle.model)
                st.bind(index++, vehicle.year)
                st.bind(index++, vehicle.plate)
                st.bind(index++, vehicle.nickname)
                st.bind(index++, vehicle.fuelType)
                st.bind(index++, vehicle.odometerKm)
                st.bind(index++, vehicle.notes)
                st.bind(index++, vehicle.guid)
                st.bind(index++, vehicle.tankLiters)
                st.bind(index, sortOrder)
                st.executeInsert()
            }
        }
    }

    fun loadSettings(): AppSettings {
        val json = db.query("SELECT json FROM settings WHERE id = 1").firstOrNull()?.str("json") ?: return AppSettings()
        return JsonCodec.decodeSettings(json)
    }

    fun saveSettings(settings: AppSettings) {
        db.prepare("INSERT OR REPLACE INTO settings(id, json) VALUES (1, ?)").use { st ->
            st.bind(1, JsonCodec.encodeSettings(settings))
            st.executeInsert()
        }
    }

    fun writeManifest(): Manifest {
        val tripCount = db.query("SELECT COUNT(*) AS c FROM trips").firstOrNull()?.long("c")?.toInt() ?: 0
        val vehicleCount = db.query("SELECT COUNT(*) AS c FROM vehicles").firstOrNull()?.long("c")?.toInt() ?: 0
        val manifest = Manifest(
            schemaVersion = WheelFormat.SCHEMA_VERSION,
            appVersion = WheelFormat.APP_VERSION,
            exportedAt = TimeFormat.formatUtc(System.currentTimeMillis()),
            counts = ManifestCounts(trips = tripCount, vehicles = vehicleCount),
        )
        setMetadata(MANIFEST_KEY, ManifestCodec.encode(manifest))
        return manifest
    }

    fun setMetadata(key: String, value: String) {
        db.prepare("INSERT OR REPLACE INTO metadata(key, value) VALUES (?, ?)").use { st ->
            st.bind(1, key)
            st.bind(2, value)
            st.executeInsert()
        }
    }

    fun metadata(key: String): String? =
        db.query("SELECT value FROM metadata WHERE key = ?", listOf(key)).firstOrNull()?.str("value")

    fun manifest(): Manifest? = metadata(MANIFEST_KEY)?.let(ManifestCodec::decode)
}
