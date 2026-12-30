package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Reminder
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
import com.shennarwp.wheel.core.stats.DriveCalculator
import com.shennarwp.wheel.core.stats.RoadMapBuilder
import com.shennarwp.wheel.core.stats.StatsCalculator
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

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

/** What a file from the main phone changed here, and how many [trips] there are now. */
data class SyncResult(
    val trips: Int,
    val tripsChanged: Int,
    val tripsDeleted: Int,
)

data class GpxImportResult(
    val imported: List<Trip>,
    val duplicateCount: Int,
    val errors: List<String>,
)

data class FuelioImportResult(
    val importedTrips: List<Trip>,
    val vehiclesAdded: Int,
    val vehiclesUpdated: Int,
    val duplicateCount: Int,
    val warnings: List<String>,
)

data class CsvImportResult(val added: Int, val duplicateCount: Int, val unreadable: Int)

enum class TripChangeKind { DELETE, TRIM, SPLIT, JOIN }

/** A change that took [originals] away. It can be undone unless a later change took its results away in turn. */
data class TripChangeRecord(
    val id: Long,
    val kind: TripChangeKind,
    val atUtcMs: Long,
    val originals: List<Trip>,
    val canUndo: Boolean,
)

private val STRING_LIST_SERIALIZER = ListSerializer(String.serializer())
private val SYNCED_TRIPS_SERIALIZER = MapSerializer(String.serializer(), String.serializer())
private val POINT_LIST_SERIALIZER = ListSerializer(TrackPoint.serializer())

class TripStore(
    private val rootDir: File,
    private val db: SqliteConnection,
    private val offsetProvider: (Long) -> Int = { TimeZone.getDefault().getOffset(it) / 60_000 },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val photosDir = File(rootDir, "vehicle-photos")
    private val legacyTripsDir = File(rootDir, "trips")
    private val legacyVehiclesFile = File(rootDir, "vehicles.json")
    private val legacySettingsFile = File(rootDir, "settings.json")
    private val legacyManifestFile = File(rootDir, "manifest.json")

    private val fuelings = VehicleRecords(db, "fuelings", Fueling.serializer(), Fueling::id, Fueling::vehicleId)
    private val costs = VehicleRecords(db, "costs", Cost.serializer(), Cost::id, Cost::vehicleId)
    private val reminders = VehicleRecords(db, "reminders", Reminder.serializer(), Reminder::id, Reminder::vehicleId)
    private val vehicleRecords = listOf(fuelings, costs, reminders)

    init {
        rootDir.mkdirs()
        createSchema()
        migrateLegacyFilesIfNeeded()
        db.transaction { forgetOldChanges() }
    }

    /** Saves a trip. If it was counted on an odometer and changes vehicle, its distance moves along. */
    fun saveTrip(trip: Trip): Trip {
        validateTripId(trip.id)
        val thresholds = loadSettings().speedThresholds
        return db.transaction {
            val before = countedOnOdometer(trip.id)
            val saved = upsertTrip(trip, thresholds, before?.meters)
            if (before != null && before.vehicleId != saved.vehicleId) {
                correctOdometer(before.vehicleId, -before.meters, endOf(saved))
                correctOdometer(saved.vehicleId, before.meters, endOf(saved))
            }
            writeManifestInternal()
            saved
        }
    }

    /** Saves a trip recorded just now and adds its distance to its vehicle, once even if it is saved again. */
    fun saveRecordedTrip(trip: Trip): Trip {
        validateTripId(trip.id)
        if (countedOnOdometer(trip.id) != null) return saveTrip(trip)
        val thresholds = loadSettings().speedThresholds
        return db.transaction {
            val meters = (trip.stats ?: StatsCalculator.compute(trip.segments, thresholds)).distanceMeters
            val saved = upsertTrip(trip, thresholds, meters)
            addToOdometer(saved.vehicleId, meters)
            writeManifestInternal()
            saved
        }
    }

    /**
     * Saves [updated] only if the trip is still as in [before], so that a slow lookup never undoes an edit. What a lookup
     * doesn't touch may have changed, and stays that way: the star, figures that were added to an older trip, and the
     * weather, which [saveWeather] is for.
     */
    fun saveIfUnchanged(before: Trip, updated: Trip): Boolean = db.transaction {
        fun Trip.like(other: Trip) =
            copy(isStarred = other.isStarred, weather = other.weather, stats = stats?.copy(drive = other.stats?.drive))
        val current = loadTrip(before.id) ?: return@transaction false
        if (current.like(before) != before) return@transaction false
        upsertTrip(updated.like(current), loadSettings().speedThresholds, countedOnOdometer(before.id)?.meters)
        writeManifestInternal()
        true
    }

    /**
     * Puts [results] in the place of [originalIds], for trips that were cut or joined. The originals are remembered,
     * so that importing their files again still skips them. Returns the change, for [undoChange].
     */
    fun replaceTrips(originalIds: List<String>, results: List<Trip>): Long {
        (originalIds + results.map { it.id }).forEach(::validateTripId)
        val thresholds = loadSettings().speedThresholds
        return db.transaction {
            val originals = originalIds.map { loadTrip(it) ?: throw WheelFormatException("Trip $it is gone") }
            val counted = originals.map { countedOnOdometer(it.id) }
            val end = originals.maxOf(::endOf)
            val kind = when {
                originals.size > 1 -> TripChangeKind.JOIN
                results.size > 1 -> TripChangeKind.SPLIT
                else -> TripChangeKind.TRIM
            }
            val change = keepForUndo(kind, originalIds, results.map { it.id })
            originals.forEach { original ->
                val hash = original.trackHash ?: TrackHash.compute(original.allPoints)
                db.prepare("INSERT OR REPLACE INTO replaced_tracks(start_utc_ms, track_hash) VALUES (?, ?)").use { st ->
                    st.bind(1, original.startUtcMs)
                    st.bind(2, hash)
                    st.executeInsert()
                }
                deleteTripInternal(original.id)
            }
            counted.filterNotNull().forEach { correctOdometer(it.vehicleId, -it.meters, end) }
            for (result in results) {
                val meters = when {
                    counted.all { it == null } -> null
                    // A joined trip counts only for the part that was recorded here.
                    counted.any { it == null } -> counted.filterNotNull().sumOf { it.meters }
                    else -> result.stats?.distanceMeters ?: StatsCalculator.compute(result.segments, thresholds).distanceMeters
                }
                upsertTrip(result, thresholds, meters)
                if (meters != null) correctOdometer(result.vehicleId, meters, end)
            }
            writeManifestInternal()
            change
        }
    }

    /** The changes of the last 30 days that took trips away, newest first. */
    fun listChanges(): List<TripChangeRecord> {
        val originals = db.query("SELECT * FROM removed_trips ORDER BY start_utc_ms").groupBy { it.long("change_id") }
        val takenLater = mutableSetOf<String>()
        return db.query("SELECT * FROM trip_changes WHERE at_utc_ms >= ? ORDER BY id DESC", listOf(oldestChange())).map { row ->
            val id = row.long("id")
            val trips = originals[id].orEmpty().map(::tripFromRow)
            val results = resultIds(row)
            TripChangeRecord(
                id = id,
                kind = TripChangeKind.valueOf(row.requiredStr("kind")),
                atUtcMs = row.long("at_utc_ms"),
                originals = trips,
                canUndo = results.none { it in takenLater },
            ).also { takenLater += trips.map { it.id } }
        }
    }

    /** Brings back the trips that a change took away, in the place of its results. Returns their ids. */
    fun undoChange(changeId: Long): List<String> = db.transaction {
        val record = listChanges().firstOrNull { it.id == changeId } ?: throw WheelFormatException("The change is no longer kept")
        if (!record.canUndo) throw WheelFormatException("Undo the later change first")
        val results = resultIds(db.query("SELECT * FROM trip_changes WHERE id = ?", listOf(changeId)).first())
        val counted = results.mapNotNull(::countedOnOdometer)
        results.forEach(::deleteTripInternal)
        for (original in record.originals) {
            // A backup may have brought it back already.
            if (tripExists(original.id)) continue
            copyRows("removed_trips", "trips", "change_id = ? AND id = ?", changeId, original.id)
            copyRows("removed_points", "trip_points", "change_id = ? AND trip_id = ?", changeId, original.id)
        }
        val restored = record.originals.mapNotNull { loadTrip(it.id) }
        // Deleting a trip leaves the odometer alone, and so does bringing it back.
        if (record.kind != TripChangeKind.DELETE && restored.isNotEmpty()) {
            val end = restored.maxOf(::endOf)
            counted.forEach { correctOdometer(it.vehicleId, -it.meters, end) }
            restored.mapNotNull { countedOnOdometer(it.id) }.forEach { correctOdometer(it.vehicleId, it.meters, end) }
            for (trip in restored) {
                db.prepare("DELETE FROM replaced_tracks WHERE start_utc_ms = ? AND track_hash = ?").use { st ->
                    st.bind(1, trip.startUtcMs)
                    st.bind(2, trip.trackHash ?: TrackHash.compute(trip.allPoints))
                    st.executeUpdate()
                }
            }
        }
        forgetChanges("id = ?", changeId)
        writeManifestInternal()
        restored.map { it.id }
    }

    private fun resultIds(row: Map<String, Any?>): List<String> =
        wheelJson.decodeFromString(STRING_LIST_SERIALIZER, row.requiredStr("result_ids_json"))

    private fun oldestChange(): Long = clock() - CHANGE_KEPT_MS

    /** Copies trips exactly as they are stored, so that undoing brings back every detail. */
    private fun keepForUndo(kind: TripChangeKind, tripIds: List<String>, resultIds: List<String>): Long {
        forgetOldChanges()
        db.prepare("INSERT INTO trip_changes(kind, at_utc_ms, result_ids_json) VALUES (?, ?, ?)").use { st ->
            st.bind(1, kind.name)
            st.bind(2, clock())
            st.bind(3, wheelJson.encodeToString(STRING_LIST_SERIALIZER, resultIds))
            st.executeInsert()
        }
        val changeId = db.query("SELECT MAX(id) AS id FROM trip_changes").first().long("id")
        for (id in tripIds) {
            copyRows("trips", "removed_trips", "id = ?", id, extra = "change_id" to changeId)
            copyRows("trip_points", "removed_points", "trip_id = ?", id, extra = "change_id" to changeId)
        }
        return changeId
    }

    private fun copyRows(from: String, to: String, where: String, vararg args: Any, extra: Pair<String, Long>? = null) {
        val columns = columnsOf(if (extra == null) to else from).joinToString()
        val target = if (extra == null) columns else "$columns, ${extra.first}"
        val source = if (extra == null) columns else "$columns, ${extra.second}"
        db.prepare("INSERT INTO $to ($target) SELECT $source FROM $from WHERE $where").use { st ->
            args.forEachIndexed { index, value -> st.bind(index + 1, value) }
            st.executeUpdate()
        }
    }

    private fun columnsOf(table: String): List<String> = db.query("PRAGMA table_info($table)").map { it.requiredStr("name") }

    private fun forgetOldChanges() = forgetChanges("at_utc_ms < ?", oldestChange())

    private fun forgetChanges(where: String, value: Long) {
        for (statement in listOf(
            "DELETE FROM removed_points WHERE change_id IN (SELECT id FROM trip_changes WHERE $where)",
            "DELETE FROM removed_trips WHERE change_id IN (SELECT id FROM trip_changes WHERE $where)",
            "DELETE FROM trip_changes WHERE $where",
        )) {
            db.prepare(statement).use { st ->
                st.bind(1, value)
                st.executeUpdate()
            }
        }
    }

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

    fun listTripSummaries(): List<Trip> {
        val rows = db.query("SELECT * FROM trips ORDER BY start_utc_ms DESC")
        return rows.mapNotNull { row ->
            runCatching { tripFromRow(row) }.getOrNull()
        }
    }

    /** The first and the last point of every trip that has a route, by the id of the trip. */
    fun loadTripEnds(): Map<String, Pair<GeoPoint, GeoPoint>> {
        fun ends(order: String) = db.query(
            """
            SELECT p.trip_id, p.lat, p.lng FROM trips AS t JOIN trip_points AS p ON p.rowid = (
                SELECT rowid FROM trip_points WHERE trip_id = t.id
                ORDER BY segment_index $order, point_index $order LIMIT 1
            )
            """.trimIndent(),
        ).associate { it.requiredStr("trip_id") to GeoPoint(it.double("lat"), it.double("lng")) }
        val last = ends("DESC")
        return ends("ASC").mapNotNull { (id, first) -> last[id]?.let { id to (first to it) } }.toMap()
    }

    /** Changes nothing but the titles of trips, given by their ids. */
    fun renameTrips(titles: Map<String, String>): Unit = db.transaction {
        db.prepare("UPDATE trips SET title = ? WHERE id = ?").use { st ->
            for ((id, title) in titles) {
                st.bind(1, title)
                st.bind(2, id)
                st.executeInsert()
            }
        }
    }

    /** Changes nothing but the star of a trip. */
    fun setStarred(id: String, isStarred: Boolean) {
        validateTripId(id)
        db.prepare("UPDATE trips SET is_starred = ? WHERE id = ?").use { st ->
            st.bind(1, isStarred)
            st.bind(2, id)
            st.executeUpdate()
        }
    }

    /** Changes nothing but the weather of a trip, and only while its route is still the one of [trip]. Returns whether it is. */
    fun saveWeather(trip: Trip, weather: TripWeather): Boolean = db.transaction {
        if (loadTrip(trip.id)?.segments != trip.segments) return@transaction false
        db.prepare("UPDATE trips SET weather_json = ? WHERE id = ?").use { st ->
            st.bind(1, wheelJson.encodeToString(TripWeather.serializer(), weather))
            st.bind(2, trip.id)
            st.executeUpdate()
        }
        true
    }

    /** Works out the [TripStats.drive] figures of a trip that was saved without some of them. Returns whether it has them now. */
    fun addDriveFigures(id: String): Boolean {
        validateTripId(id)
        return db.transaction {
            val stats = db.query("SELECT stats_json FROM trips WHERE id = ?", listOf(id)).firstOrNull()?.str("stats_json")
                ?.let { wheelJson.decodeFromString(TripStats.serializer(), it) }
                ?: return@transaction false
            if (stats.drive?.standingSeconds != null) return@transaction true
            val segments = db.query(
                "SELECT segment_index, timestamp_ms, lat, lng, speed_mps FROM trip_points WHERE trip_id = ? ORDER BY segment_index ASC, point_index ASC",
                listOf(id),
            ).groupBy { it.int("segment_index") }.values.map { rows ->
                TrackSegment(
                    rows.map {
                        TrackPoint(
                            it.long("timestamp_ms"),
                            it.double("lat"),
                            it.double("lng"),
                            speedMetersPerSecond = it.doubleOrNull("speed_mps")?.toFloat(),
                        )
                    },
                )
            }
            if (segments.isEmpty()) return@transaction false
            db.prepare("UPDATE trips SET stats_json = ? WHERE id = ?").use { st ->
                st.bind(1, wheelJson.encodeToString(TripStats.serializer(), stats.copy(drive = DriveCalculator.compute(segments))))
                st.bind(2, id)
                st.executeUpdate()
            }
            true
        }
    }

    /** Deletes a trip. [undoChange] can bring it back for 30 days. Returns the id of the change, or null without such a trip. */
    fun deleteTrip(id: String): Long? {
        validateTripId(id)
        return db.transaction {
            val change = if (tripExists(id)) keepForUndo(TripChangeKind.DELETE, listOf(id), emptyList()) else null
            deleteTripInternal(id)
            writeManifestInternal()
            change
        }
    }

    private fun deleteTripInternal(id: String) {
        deleteTripPoints(id)
        db.prepare("DELETE FROM trips WHERE id = ?").use { st ->
            st.bind(1, id)
            st.executeUpdate()
        }
    }

    /** A thinned out route of about [maxPoints] points, enough to draw its shape in a list. */
    fun loadRoutePreview(id: String, maxPoints: Int = 60): List<TrackSegment> {
        validateTripId(id)
        val count = db.query("SELECT COUNT(*) AS c FROM trip_points WHERE trip_id = ?", listOf(id))
            .firstOrNull()?.long("c") ?: 0L
        val stride = (count / maxPoints).coerceAtLeast(1L)
        val rows = db.query(
            """
            SELECT * FROM trip_points AS p
            WHERE trip_id = ? AND (
                point_index % $stride = 0 OR point_index = (
                    SELECT MAX(point_index) FROM trip_points
                    WHERE trip_id = p.trip_id AND segment_index = p.segment_index
                )
            )
            ORDER BY segment_index ASC, point_index ASC
            """.trimIndent(),
            listOf(id),
        )
        return segmentsFromRows(rows)
    }

    /**
     * Works out which roads each trip was the first to use, from the first trip that is new or has changed since the last
     * time. A trip depends on all earlier ones, but of those only the roads they added are read. Returns whether anything
     * changed.
     */
    fun updateNewRoads(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Boolean {
        val trips = listTripSummaries().sortedWith(compareBy({ it.startUtcMs }, { it.id }))
        // Changes with the trip and with each one before it.
        val versions = trips.runningFold(NEW_ROADS_VERSION) { version, trip ->
            "${trip.id}|${trip.startUtcMs}|${trip.stats?.pointCount}|${trip.stats?.distanceMeters}|${trip.trackHash}"
                .fold(version) { hash, char -> hash * 1_099_511_628_211L + char.code }
        }.drop(1)
        val stored = db.query("SELECT trip_id, version FROM new_roads").associate { it.requiredStr("trip_id") to it.long("version") }
        val gone = stored.keys - trips.map { it.id }.toSet()
        db.transaction {
            db.prepare("DELETE FROM new_roads WHERE trip_id = ?").use { st ->
                gone.forEach {
                    st.bind(1, it)
                    st.executeUpdate()
                }
            }
        }
        val first = trips.indices.firstOrNull { stored[trips[it].id] != versions[it] } ?: return false
        val roads = RoadMapBuilder()
        for (index in 0 until first) roads.addKnown(loadNewRoads(trips[index].id))
        for (index in first..trips.lastIndex) {
            onProgress(index - first, trips.size - first)
            val added = roads.addNew(loadRoutePositions(trips[index]))
            db.prepare("INSERT OR REPLACE INTO new_roads(trip_id, version, meters, lines) VALUES (?, ?, ?, ?)").use { st ->
                st.bind(1, trips[index].id)
                st.bind(2, versions[index])
                st.bind(3, added.meters)
                st.bind(4, LineCodec.encode(added.lines))
                st.executeInsert()
            }
        }
        return true
    }

    /** How far each trip went on roads that no earlier trip used, by the id of the trip, as of the last [updateNewRoads]. */
    fun newRoadMeters(): Map<String, Double> =
        db.query("SELECT trip_id, meters FROM new_roads").associate { it.requiredStr("trip_id") to it.double("meters") }

    /** The roads that no trip before this one used, as of the last [updateNewRoads]. */
    fun loadNewRoads(id: String): List<List<GeoPoint>> =
        db.query("SELECT lines FROM new_roads WHERE trip_id = ?", listOf(id)).firstOrNull()?.requiredStr("lines")?.let(LineCodec::decode).orEmpty()

    /** The stretches of a route by position alone, with points about [ROAD_POINT_METERS] apart if there are that many. */
    fun loadRoutePositions(trip: Trip): List<List<GeoPoint>> {
        val stats = trip.stats
        val spacing = if (stats == null || stats.pointCount == 0) 0.0 else stats.distanceMeters / stats.pointCount
        return loadRoutePositions(trip.id, if (spacing > 0.0) (ROAD_POINT_METERS / spacing).toInt().coerceIn(1, 10) else 1)
    }

    /** The stretches of a route by position alone, with only every [stride]th point. */
    fun loadRoutePositions(id: String, stride: Int): List<List<GeoPoint>> {
        validateTripId(id)
        val stretches = LinkedHashMap<Int, MutableList<GeoPoint>>()
        db.query(
            """
            SELECT segment_index, lat, lng FROM trip_points WHERE trip_id = ? AND point_index % ${stride.coerceAtLeast(1)} = 0
            ORDER BY segment_index ASC, point_index ASC
            """.trimIndent(),
            listOf(id),
        ).forEach { stretches.getOrPut(it.int("segment_index")) { mutableListOf() } += GeoPoint(it.double("lat"), it.double("lng")) }
        return stretches.values.toList()
    }

    fun loadVehicles(): List<Vehicle> = loadVehiclesInternal()

    /** Saves the vehicles. An odometer that changes here is a reading from the car, which earlier trips don't alter. */
    fun saveVehicles(vehicles: List<Vehicle>) {
        db.transaction {
            val before = loadVehiclesInternal().associate { it.id to it.odometerKm }
            vehicles.filter { it.odometerKm != before[it.id] }.forEach(::markOdometerRead)
            replaceVehiclesInternal(vehicles)
            vehicleRecords.forEach { it.deleteWithoutVehicle() }
            writeManifestInternal()
        }
    }

    /** The fill-ups of a vehicle, in no particular order. */
    fun loadFuelings(vehicleId: String): List<Fueling> = fuelings.of(vehicleId)

    /** Saves a fill-up. With [isReading], an odometer that is ahead of the one of the vehicle moves that along. */
    fun saveFueling(fueling: Fueling, isReading: Boolean = false): Unit = db.transaction {
        fuelings.put(fueling)
        if (isReading) advanceOdometer(fueling.vehicleId, fueling.odometerKm)
    }

    private fun advanceOdometer(vehicleId: String, km: Double?) {
        val vehicles = loadVehiclesInternal()
        val vehicle = vehicles.firstOrNull { it.id == vehicleId } ?: return
        if (km != null && km > (vehicle.odometerKm ?: 0.0)) saveVehicles(vehicles.map { if (it.id == vehicleId) it.copy(odometerKm = km) else it })
    }

    fun deleteFueling(id: String) = fuelings.delete(id)

    /** Adds the fill-ups of a file exported by Spritmonitor. Those that were imported before stay as they are. */
    fun importSpritmonitorFuelings(csv: File, vehicleId: String): CsvImportResult {
        val parsed = SpritmonitorImporter.parseFuelings(csv.readText(Charsets.UTF_8), vehicleId)
        return db.transaction {
            val known = fuelings.ids()
            val new = parsed.entries.filter { it.id !in known }
            new.forEach(fuelings::put)
            CsvImportResult(new.size, parsed.entries.size - new.size, parsed.unreadable)
        }
    }

    /** The costs of a vehicle, in no particular order. Those of a series that have come due up to [today] are added first. */
    fun loadCosts(vehicleId: String, today: LocalDate): List<Cost> {
        val saved = costs.of(vehicleId)
        if (saved.none { it.withDue(today).size > 1 }) return saved
        return db.transaction {
            costs.of(vehicleId).map { it.withDue(today) }.filter { it.size > 1 }.flatten().forEach(costs::put)
            costs.of(vehicleId)
        }
    }

    /** Saves a cost. With [isReading], an odometer that is ahead of the one of the vehicle moves that along. */
    fun saveCost(cost: Cost, isReading: Boolean = false): Unit = db.transaction {
        costs.put(cost)
        if (isReading) advanceOdometer(cost.vehicleId, cost.odometerKm)
    }

    fun deleteCost(id: String) = costs.delete(id)

    /**
     * Adds the costs of a file exported by Spritmonitor. Those that were imported before stay as they are. Those that Wheel
     * has added itself, because they came due, or that were typed in aren't added again.
     */
    fun importSpritmonitorCosts(csv: File, vehicleId: String, today: LocalDate): CsvImportResult {
        val parsed = SpritmonitorImporter.parseCosts(csv.readText(Charsets.UTF_8), vehicleId)
        return db.transaction {
            fun content(cost: Cost) = listOf(cost.epochDay, cost.kind, cost.amount)
            val (imported, own) = loadCosts(vehicleId, today).partition { it.id.length == SPRITMONITOR_ID_LENGTH && it.id.startsWith("sm-") }
            val known = imported.mapTo(mutableSetOf()) { it.id }
            val ownContents = own.mapTo(mutableSetOf(), ::content)
            val new = parsed.entries.filter { it.id !in known && content(it) !in ownContents }
            new.forEach(costs::put)
            CsvImportResult(new.size, parsed.entries.size - new.size, parsed.unreadable)
        }
    }

    /** The reminders of a vehicle, in no particular order. */
    fun loadReminders(vehicleId: String): List<Reminder> = reminders.of(vehicleId)

    fun saveReminder(reminder: Reminder) = reminders.put(reminder)

    fun deleteReminder(id: String) = reminders.delete(id)

    private class CountedDistance(val vehicleId: String?, val meters: Double)

    /** What a trip recorded by Wheel has added to an odometer. Null for imported trips and those from before Wheel kept track. */
    private fun countedOnOdometer(tripId: String): CountedDistance? =
        db.query("SELECT vehicle_id, odometer_meters FROM trips WHERE id = ?", listOf(tripId)).firstOrNull()
            ?.let { row -> row.doubleOrNull("odometer_meters")?.let { CountedDistance(row.str("vehicle_id"), it) } }

    /** Changes the odometer of a vehicle. One without a reading is shown as zero, and starts counting from there. */
    private fun addToOdometer(vehicleId: String?, meters: Double) {
        if (vehicleId == null || meters == 0.0) return
        db.prepare(
            "UPDATE vehicles SET odometer_km = MAX(0.0, COALESCE(odometer_km, 0.0) + ?) WHERE id = ?",
        ).use { st ->
            st.bind(1, meters / 1_000.0)
            st.bind(2, vehicleId)
            st.executeUpdate()
        }
    }

    /** Changes the odometer for a trip that ended at [tripEndMs], unless the car's own odometer was read since. */
    private fun correctOdometer(vehicleId: String?, meters: Double, tripEndMs: Long) {
        if (vehicleId == null) return
        val readAt = metadataValue(ODOMETER_READ_KEY + vehicleId)?.toLongOrNull()
        if (readAt == null || readAt < tripEndMs) addToOdometer(vehicleId, meters)
    }

    private fun markOdometerRead(vehicle: Vehicle) = setMetadata(ODOMETER_READ_KEY + vehicle.id, clock().toString())

    private fun endOf(trip: Trip): Long =
        maxOf(trip.endUtcMs, trip.startUtcMs + ((trip.stats?.durationSeconds ?: 0.0) * 1_000).toLong())

    /** The stored JPEG of a vehicle, or null when it has none. */
    fun vehiclePhoto(vehicleId: String): File? = photoFile(vehicleId)?.takeIf { it.isFile }

    fun saveVehiclePhoto(vehicleId: String, jpeg: ByteArray) {
        val file = photoFile(vehicleId) ?: throw WheelFormatException("Invalid vehicle id: $vehicleId")
        writePhoto(file, jpeg)
    }

    fun deleteVehiclePhoto(vehicleId: String) {
        photoFile(vehicleId)?.delete()
    }

    private fun photoFile(vehicleId: String): File? =
        if (isSafeId(vehicleId)) File(photosDir, "$vehicleId.jpg") else null

    /** Writes next to the target first, so an interrupted write never leaves half a photo. */
    private fun writePhoto(file: File, jpeg: ByteArray) {
        photosDir.mkdirs()
        val temp = File(photosDir, "${file.name}.tmp")
        temp.writeBytes(jpeg)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun loadSettings(): AppSettings = loadSettingsInternal()

    fun saveSettings(settings: AppSettings) {
        db.transaction {
            upsertSettingsInternal(settings)
            writeManifestInternal()
        }
    }

    fun loadManifest(): Manifest? {
        val json = metadataValue(MANIFEST_KEY) ?: return null
        return ManifestCodec.decode(json)
    }

    fun exportBackup(outFile: File): BackupExportResult {
        val trips = listTrips().sortedBy { it.id }
        val vehicles = loadVehicles()
        val settings = loadSettings()
        val manifest = db.transaction { writeManifestInternal() }

        outFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            for (trip in trips) {
                putEntry(zip, "trips/${trip.id}.gpx", GpxCodec.write(trip).toByteArray(Charsets.UTF_8))
                putEntry(zip, "trips/${trip.id}.json", SidecarCodec.encode(trip).toByteArray(Charsets.UTF_8))
            }
            for (vehicle in vehicles) {
                vehiclePhoto(vehicle.id)?.let { putEntry(zip, "vehicle-photos/${it.name}", it.readBytes()) }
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

    fun importBackup(zipFile: File, mode: BackupImportMode): BackupImportResult {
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

        val photos = importedVehicles.mapNotNull { vehicle ->
            entries["vehicle-photos/${vehicle.id}.jpg"]?.let { vehicle.id to it }
        }.toMap()

        // Photos live outside the database, so they only change once its transaction has succeeded.
        return when (mode) {
            BackupImportMode.MERGE -> {
                importBackupMerge(importedTrips, importedVehicles, importedSettings, importedRecords).also {
                    // A vehicle that is already here keeps its own photo, but gets one if it has none.
                    writeImportedPhotos(photos.filterKeys { vehiclePhoto(it) == null })
                }
            }

            BackupImportMode.REPLACE ->
                importBackupReplace(importedTrips, importedVehicles, importedSettings, importedRecords).also {
                    photosDir.listFiles()?.forEach { it.delete() }
                    writeImportedPhotos(photos)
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

        val before = tripIds()
        val marks = file.tripMarks()
        // The main phone was set up anew. This may be the last copy of the trips.
        if (marks.isEmpty() && before.isNotEmpty()) throw WheelFormatException("The file has no trips, so the ones here were kept")
        val read = if (readsAll) emptyMap() else metadataValue(SYNCED_TRIPS_KEY)?.let { wheelJson.decodeFromString(SYNCED_TRIPS_SERIALIZER, it) }.orEmpty()
        val changed = marks.filter { (id, mark) -> id !in before || read[id] != mark }.keys.map { id ->
            validateTripId(id)
            val trip = SidecarCodec.decode(file.text("trips/$id.json") ?: throw WheelFormatException("Trip $id is missing"))
            if (trip.id != id) throw WheelFormatException("Trip $id has another id")
            trip.copy(segments = GpxCodec.parse(file.bytes("trips/$id.gpx") ?: throw WheelFormatException("Trip $id is missing its GPX file")).segments)
        }
        val gone = before - marks.keys
        val photos = vehicles.mapNotNull { vehicle -> file.bytes("vehicle-photos/${vehicle.id}.jpg")?.let { vehicle.id to it } }.toMap()

        db.transaction {
            for (table in CHANGE_TABLES) db.execute("DELETE FROM $table")
            gone.forEach(::deleteTripInternal)
            changed.forEach { upsertTrip(it, settings.speedThresholds) }
            replaceVehiclesInternal(vehicles)
            records.forEach { it.replace() }
            upsertSettingsInternal(
                loadSettingsInternal().copy(
                    speedThresholds = settings.speedThresholds,
                    defaultVehicleId = settings.defaultVehicleId,
                    places = settings.places,
                ),
            )
            setMetadata(SYNCED_TRIPS_KEY, wheelJson.encodeToString(SYNCED_TRIPS_SERIALIZER, marks))
            writeManifestInternal()
        }
        photosDir.listFiles()?.filter { it.nameWithoutExtension !in photos }?.forEach { it.delete() }
        // The same photo is not written again.
        writeImportedPhotos(photos.filterNot { (id, jpeg) -> vehiclePhoto(id)?.readBytes()?.contentEquals(jpeg) == true })
        SyncResult(trips = marks.size, tripsChanged = changed.size, tripsDeleted = gone.size)
    }

    private fun tripIds(): Set<String> = db.query("SELECT id FROM trips").mapTo(mutableSetOf()) { it.requiredStr("id") }

    private fun writeImportedPhotos(photos: Map<String, ByteArray>) {
        photos.forEach { (vehicleId, jpeg) -> photoFile(vehicleId)?.let { writePhoto(it, jpeg) } }
    }

    fun importGpxFiles(
        files: List<File>,
        defaultVehicleId: String? = loadSettings().defaultVehicleId,
    ): GpxImportResult {
        if (files.isEmpty()) return GpxImportResult(emptyList(), 0, emptyList())
        val settings = loadSettings()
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
                imported.add(upsertTrip(trip, settings.speedThresholds))
            }
            if (imported.isNotEmpty()) writeManifestInternal()
        }
        return GpxImportResult(imported = imported, duplicateCount = duplicates, errors = errors)
    }

    fun importFuelioBackup(zipFile: File): FuelioImportResult {
        val settings = loadSettings()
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
            val existingVehicles = loadVehiclesInternal().toMutableList()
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
                        if (existing.odometerKm != merged.odometerKm) markOdometerRead(merged)
                        existingVehicles[index] = merged
                        vehiclesUpdated++
                    }
                } else {
                    existingVehicles.add(vehicle)
                    vehiclesAdded++
                }
            }
            if (vehiclesAdded > 0 || vehiclesUpdated > 0) {
                replaceVehiclesInternal(existingVehicles)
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
                importedTrips.add(upsertTrip(trip, settings.speedThresholds))
            }
            if (importedTrips.isNotEmpty() || vehiclesAdded > 0 || vehiclesUpdated > 0) {
                writeManifestInternal()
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
                val points = loadSegments(id).flatMap { it.points }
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

    private fun importBackupMerge(
        importedTrips: List<Trip>,
        importedVehicles: List<Vehicle>,
        importedSettings: AppSettings,
        importedRecords: List<VehicleRecords.Backup<*>>,
    ): BackupImportResult = db.transaction {
        val existingSettings = loadSettingsInternal()
        val existingVehicles = loadVehiclesInternal().toMutableList()
        val existingVehicleIds = existingVehicles.map { it.id }.toMutableSet()
        val importedTripIds = mutableListOf<Trip>()
        val skipped = mutableListOf<String>()

        for (trip in importedTrips) {
            validateTripId(trip.id)
            if (tripExists(trip.id)) {
                skipped.add(trip.id)
                continue
            }
            val saved = upsertTrip(trip, existingSettings.speedThresholds)
            importedTripIds.add(saved)
        }

        var vehiclesAdded = 0
        for (vehicle in importedVehicles) {
            if (existingVehicleIds.add(vehicle.id)) {
                existingVehicles.add(vehicle)
                vehiclesAdded++
            }
        }
        if (vehiclesAdded > 0) replaceVehiclesInternal(existingVehicles)
        importedRecords.forEach { it.merge(existingVehicleIds) }
        val knownPlaces = existingSettings.places.map { it.id }.toSet()
        val newPlaces = importedSettings.places.filter { it.id !in knownPlaces }
        if (newPlaces.isNotEmpty()) upsertSettingsInternal(existingSettings.copy(places = existingSettings.places + newPlaces))
        writeManifestInternal()
        BackupImportResult(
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
        importedRecords: List<VehicleRecords.Backup<*>>,
    ): BackupImportResult = db.transaction {
        deleteAllTripsInternal()
        val importedWithStats = mutableListOf<Trip>()
        for (trip in importedTrips) {
            validateTripId(trip.id)
            importedWithStats.add(upsertTrip(trip, importedSettings.speedThresholds))
        }
        replaceVehiclesInternal(importedVehicles)
        importedRecords.forEach { it.replace() }
        upsertSettingsInternal(importedSettings)
        writeManifestInternal()
        BackupImportResult(
            mode = BackupImportMode.REPLACE,
            importedTrips = importedWithStats,
            skippedTripIds = emptyList(),
            vehiclesAdded = importedVehicles.size,
            settingsReplaced = true,
        )
    }

    private fun upsertTrip(trip: Trip, thresholds: SpeedThresholds, odometerMeters: Double? = null): Trip {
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

    private fun tripFromRow(row: Map<String, Any?>): Trip {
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

    private fun loadSegments(tripId: String): List<TrackSegment> {
        val rows = db.query(
            "SELECT * FROM trip_points WHERE trip_id = ? ORDER BY segment_index ASC, point_index ASC",
            listOf(tripId),
        )
        return segmentsFromRows(rows)
    }

    private fun segmentsFromRows(rows: List<Map<String, Any?>>): List<TrackSegment> {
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

    private fun deleteTripPoints(tripId: String) {
        db.prepare("DELETE FROM trip_points WHERE trip_id = ?").use { st ->
            st.bind(1, tripId)
            st.executeUpdate()
        }
    }

    private fun deleteAllTripsInternal() {
        db.prepare("DELETE FROM trip_points").use { it.executeUpdate() }
        db.prepare("DELETE FROM trips").use { it.executeUpdate() }
        for (table in CHANGE_TABLES) {
            db.prepare("DELETE FROM $table").use { it.executeUpdate() }
        }
    }

    private fun tripExists(id: String): Boolean =
        db.query("SELECT 1 AS present FROM trips WHERE id = ?", listOf(id)).isNotEmpty()

    private fun loadVehiclesInternal(): List<Vehicle> =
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

    private fun replaceVehiclesInternal(vehicles: List<Vehicle>) {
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

    private fun loadSettingsInternal(): AppSettings {
        val json = db.query("SELECT json FROM settings WHERE id = 1").firstOrNull()?.str("json") ?: return AppSettings()
        return JsonCodec.decodeSettings(json)
    }

    private fun upsertSettingsInternal(settings: AppSettings) {
        db.prepare("INSERT OR REPLACE INTO settings(id, json) VALUES (1, ?)").use { st ->
            st.bind(1, JsonCodec.encodeSettings(settings))
            st.executeInsert()
        }
    }

    private fun writeManifestInternal(): Manifest {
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

    private fun setMetadata(key: String, value: String) {
        db.prepare("INSERT OR REPLACE INTO metadata(key, value) VALUES (?, ?)").use { st ->
            st.bind(1, key)
            st.bind(2, value)
            st.executeInsert()
        }
    }

    private fun metadataValue(key: String): String? =
        db.query("SELECT value FROM metadata WHERE key = ?", listOf(key)).firstOrNull()?.str("value")

    private fun createSchema() {
        db.execute("PRAGMA foreign_keys = ON")
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS trips (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                notes TEXT NOT NULL,
                tags_json TEXT NOT NULL,
                vehicle_id TEXT,
                trigger_source TEXT NOT NULL,
                start_utc_ms INTEGER NOT NULL,
                start_utc_offset_minutes INTEGER NOT NULL,
                start_address TEXT,
                end_address TEXT,
                eta_seconds INTEGER,
                eta_source TEXT,
                countries_json TEXT NOT NULL,
                stats_json TEXT,
                anomalies_json TEXT NOT NULL,
                overspeed_json TEXT,
                raw_points_json TEXT,
                track_hash TEXT,
                schema_version INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS trip_points (
                trip_id TEXT NOT NULL,
                segment_index INTEGER NOT NULL,
                point_index INTEGER NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                lat REAL NOT NULL,
                lng REAL NOT NULL,
                ele_meters REAL,
                speed_mps REAL,
                bearing_degrees REAL,
                accuracy_meters REAL,
                speed_accuracy_mps REAL,
                provider TEXT,
                is_mock INTEGER NOT NULL,
                elapsed_realtime_nanos INTEGER,
                PRIMARY KEY (trip_id, segment_index, point_index),
                FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        // Null for every trip that is already there, so that those are never added to an odometer.
        if (db.query("PRAGMA table_info(trips)").none { it.str("name") == "odometer_meters" }) {
            db.execute("ALTER TABLE trips ADD COLUMN odometer_meters REAL")
        }
        addStarTo("trips")
        addWeatherTo("trips")
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS replaced_tracks (
                start_utc_ms INTEGER NOT NULL,
                track_hash TEXT NOT NULL,
                PRIMARY KEY (start_utc_ms, track_hash)
            )
            """.trimIndent(),
        )
        // A column added to trips or trip_points has to be added to its copy here as well.
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS trip_changes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                at_utc_ms INTEGER NOT NULL,
                result_ids_json TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execute("CREATE TABLE IF NOT EXISTS removed_trips AS SELECT 0 AS change_id, * FROM trips WHERE 0")
        addStarTo("removed_trips")
        addWeatherTo("removed_trips")
        db.execute("CREATE TABLE IF NOT EXISTS removed_points AS SELECT 0 AS change_id, * FROM trip_points WHERE 0")
        db.execute("CREATE INDEX IF NOT EXISTS idx_removed_points ON removed_points(change_id, trip_id)")
        db.execute("CREATE INDEX IF NOT EXISTS idx_trips_start ON trips(start_utc_ms DESC)")
        db.execute("CREATE INDEX IF NOT EXISTS idx_trip_points_trip ON trip_points(trip_id, segment_index, point_index)")
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS vehicles (
                id TEXT PRIMARY KEY NOT NULL,
                make TEXT NOT NULL,
                model TEXT NOT NULL,
                year INTEGER,
                plate TEXT NOT NULL,
                nickname TEXT NOT NULL,
                fuel_type TEXT NOT NULL,
                odometer_km REAL,
                notes TEXT NOT NULL,
                guid TEXT,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        if ("tank_liters" !in columnsOf("vehicles")) db.execute("ALTER TABLE vehicles ADD COLUMN tank_liters REAL")
        vehicleRecords.forEach { it.createTable() }
        // Worked out from the routes, and so not part of a backup.
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS new_roads (
                trip_id TEXT PRIMARY KEY NOT NULL,
                version INTEGER NOT NULL,
                meters REAL NOT NULL,
                lines TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execute("CREATE TABLE IF NOT EXISTS settings (id INTEGER PRIMARY KEY CHECK (id = 1), json TEXT NOT NULL)")
        db.execute("CREATE TABLE IF NOT EXISTS metadata (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS recording_checkpoint (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                json TEXT NOT NULL
            )
            """.trimIndent(),
        )
    }

    private fun addStarTo(table: String) {
        if ("is_starred" !in columnsOf(table)) db.execute("ALTER TABLE $table ADD COLUMN is_starred INTEGER NOT NULL DEFAULT 0")
    }

    private fun addWeatherTo(table: String) {
        if ("weather_json" !in columnsOf(table)) db.execute("ALTER TABLE $table ADD COLUMN weather_json TEXT")
    }

    private fun migrateLegacyFilesIfNeeded() {
        if (metadataValue(LEGACY_MIGRATION_KEY) == "1") return
        val hasLegacy = legacyTripsDir.exists() ||
            legacyVehiclesFile.exists() ||
            legacySettingsFile.exists() ||
            legacyManifestFile.exists()
        if (!hasLegacy) {
            setMetadata(LEGACY_MIGRATION_KEY, "1")
            return
        }

        val migratedTripSidecars = mutableListOf<File>()
        var migratedSettings = false
        var migratedVehicles = false
        db.transaction {
            if (legacySettingsFile.exists()) {
                val settings = runCatching {
                    JsonCodec.decodeSettings(legacySettingsFile.readText(Charsets.UTF_8))
                }.getOrNull()
                if (settings != null) {
                    upsertSettingsInternal(settings)
                    migratedSettings = true
                }
            }
            if (legacyVehiclesFile.exists()) {
                val vehicles = runCatching {
                    JsonCodec.decodeVehicles(legacyVehiclesFile.readText(Charsets.UTF_8))
                }.getOrNull()
                if (vehicles != null) {
                    replaceVehiclesInternal(vehicles)
                    migratedVehicles = true
                }
            }
            val thresholds = loadSettingsInternal().speedThresholds
            val sidecarFiles = legacyTripsDir.listFiles { file ->
                file.isFile && file.name.endsWith(".json")
            } ?: emptyArray()
            for (sidecarFile in sidecarFiles) {
                val id = sidecarFile.name.removeSuffix(".json")
                val trip = runCatching { loadLegacyTrip(id, thresholds) }.getOrNull() ?: continue
                upsertTrip(trip, thresholds)
                migratedTripSidecars.add(sidecarFile)
            }
            setMetadata(LEGACY_MIGRATION_KEY, "1")
            writeManifestInternal()
        }

        for (sidecar in migratedTripSidecars) {
            val base = sidecar.name.removeSuffix(".json")
            sidecar.delete()
            File(legacyTripsDir, "$base.gpx").delete()
        }
        legacyTripsDir.listFiles()?.let { remaining ->
            if (remaining.isEmpty()) legacyTripsDir.delete()
        }
        if (migratedVehicles) legacyVehiclesFile.delete()
        if (migratedSettings) legacySettingsFile.delete()
        legacyManifestFile.delete()
    }

    private fun loadLegacyTrip(id: String, thresholds: SpeedThresholds): Trip {
        validateTripId(id)
        val sidecarFile = File(legacyTripsDir, "$id.json")
        val sidecar = SidecarCodec.decode(sidecarFile.readText(Charsets.UTF_8))
        val gpxFile = File(legacyTripsDir, "$id.gpx")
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

    private fun validateTripId(id: String) {
        if (!isSafeId(id)) throw WheelFormatException("Invalid trip id: $id")
    }

    private fun isSafeId(id: String): Boolean = id.length <= 128 && SAFE_ID_PATTERN.matches(id)

    private companion object {
        /** Points of a route closer together than this add nothing to a map of roads. */
        const val ROAD_POINT_METERS = 25.0

        /** Another number makes all new roads be worked out again, after a change to how that is done. */
        const val NEW_ROADS_VERSION = 1L
        /** Ids of imported costs. The ones that follow them in a series are longer. */
        const val SPRITMONITOR_ID_LENGTH = 39
        const val LEGACY_MIGRATION_KEY = "legacy_files_migrated"
        const val MANIFEST_KEY = "manifest"

        /** What [importSynced] has read of each trip. */
        const val SYNCED_TRIPS_KEY = "synced_trips"

        /** What is kept of changed and deleted trips. */
        val CHANGE_TABLES = listOf("replaced_tracks", "removed_points", "removed_trips", "trip_changes")
        const val CHANGE_KEPT_MS = 30L * 24 * 60 * 60 * 1_000
        const val ODOMETER_READ_KEY = "odometer_read_at:"
        val SAFE_ID_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")
        val TRIP_SIDECAR_PATTERN = Regex("^trips/([^/]+)\\.json$")
    }
}

private fun Map<String, Any?>.str(column: String): String? = this[column] as? String

private fun Map<String, Any?>.requiredStr(column: String): String =
    str(column) ?: throw WheelFormatException("Missing database column: $column")

private fun Map<String, Any?>.long(column: String): Long =
    (this[column] as? Number)?.toLong() ?: throw WheelFormatException("Missing integer column: $column")

private fun Map<String, Any?>.longOrNull(column: String): Long? = (this[column] as? Number)?.toLong()

private fun Map<String, Any?>.int(column: String): Int =
    (this[column] as? Number)?.toInt() ?: throw WheelFormatException("Missing integer column: $column")

private fun Map<String, Any?>.intOrNull(column: String): Int? = (this[column] as? Number)?.toInt()

private fun Map<String, Any?>.double(column: String): Double =
    (this[column] as? Number)?.toDouble() ?: throw WheelFormatException("Missing number column: $column")

private fun Map<String, Any?>.doubleOrNull(column: String): Double? = (this[column] as? Number)?.toDouble()
