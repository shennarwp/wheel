package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Reminder
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.TripWeather
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.stats.DriveCalculator
import com.shennarwp.wheel.core.stats.RoadMapBuilder
import com.shennarwp.wheel.core.stats.StatsCalculator
import java.io.File
import java.time.LocalDate
import java.util.TimeZone
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class TripStore(
    rootDir: File,
    private val db: SqliteConnection,
    offsetProvider: (Long) -> Int = { TimeZone.getDefault().getOffset(it) / 60_000 },
    clock: () -> Long = System::currentTimeMillis,
) {
    private val fuelings = VehicleRecords(db, "fuelings", Fueling.serializer(), Fueling::id, Fueling::vehicleId)
    private val costs = VehicleRecords(db, "costs", Cost.serializer(), Cost::id, Cost::vehicleId)
    private val reminders = VehicleRecords(db, "reminders", Reminder.serializer(), Reminder::id, Reminder::vehicleId)
    private val vehicleRecords = listOf(fuelings, costs, reminders)

    private val tables = StoreTables(db)
    private val odometer = Odometer(db, tables, clock)
    private val changes = TripChanges(db, tables, clock)
    private val photos = VehiclePhotos(File(rootDir, "vehicle-photos"))
    private val backups = Backups(db, tables, fuelings, costs, vehicleRecords, photos)
    private val imports = TripImports(db, tables, odometer, offsetProvider)

    init {
        rootDir.mkdirs()
        createSchema(db, vehicleRecords)
        LegacyFiles(rootDir, db, tables).migrateIfNeeded()
        db.transaction { changes.forgetOld() }
    }

    fun loadTrip(id: String): Trip? = tables.loadTrip(id)

    fun listTrips(): List<Trip> = tables.listTrips()

    /** The changes of the last 30 days that took trips away, newest first. */
    fun listChanges(): List<TripChangeRecord> = changes.list()

    fun loadVehicles(): List<Vehicle> = tables.loadVehicles()

    /** The stored JPEG of a vehicle, or null when it has none. */
    fun vehiclePhoto(vehicleId: String): File? = photos.of(vehicleId)

    fun saveVehiclePhoto(vehicleId: String, jpeg: ByteArray) = photos.save(vehicleId, jpeg)

    fun deleteVehiclePhoto(vehicleId: String) = photos.delete(vehicleId)

    fun loadSettings(): AppSettings = tables.loadSettings()

    fun loadManifest(): Manifest? = tables.manifest()

    fun exportBackup(outFile: File): BackupExportResult = backups.export(outFile)

    fun importBackup(zipFile: File, mode: BackupImportMode): BackupImportResult = backups.import(zipFile, mode)

    /**
     * Makes the trips, vehicles and entries here the same as in the [zipFile] of the main phone. The settings of this
     * device stay, apart from those that belong to the data. Only trips that changed since the last file are read,
     * unless this [readsAll].
     */
    fun importSynced(zipFile: File, readsAll: Boolean = false): SyncResult = backups.importSynced(zipFile, readsAll)

    fun importGpxFiles(files: List<File>, defaultVehicleId: String? = loadSettings().defaultVehicleId): GpxImportResult =
        imports.gpxFiles(files, defaultVehicleId)

    fun importFuelioBackup(zipFile: File): FuelioImportResult = imports.fuelioBackup(zipFile)

    /** Saves a trip. If it was counted on an odometer and changes vehicle, its distance moves along. */
    fun saveTrip(trip: Trip): Trip {
        validateTripId(trip.id)
        val thresholds = loadSettings().speedThresholds
        return db.transaction {
            val before = odometer.counted(trip.id)
            val saved = tables.upsertTrip(trip, thresholds, before?.meters)
            if (before != null && before.vehicleId != saved.vehicleId) {
                odometer.correct(before.vehicleId, -before.meters, endOf(saved))
                odometer.correct(saved.vehicleId, before.meters, endOf(saved))
            }
            tables.writeManifest()
            saved
        }
    }

    /** Saves a trip recorded just now and adds its distance to its vehicle, once even if it is saved again. */
    fun saveRecordedTrip(trip: Trip): Trip {
        validateTripId(trip.id)
        if (odometer.counted(trip.id) != null) return saveTrip(trip)
        val thresholds = loadSettings().speedThresholds
        return db.transaction {
            val meters = (trip.stats ?: StatsCalculator.compute(trip.segments, thresholds)).distanceMeters
            val saved = tables.upsertTrip(trip, thresholds, meters)
            odometer.add(saved.vehicleId, meters)
            tables.writeManifest()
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
        tables.upsertTrip(updated.like(current), loadSettings().speedThresholds, odometer.counted(before.id)?.meters)
        tables.writeManifest()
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
            val counted = originals.map { odometer.counted(it.id) }
            val end = originals.maxOf(::endOf)
            val kind = when {
                originals.size > 1 -> TripChangeKind.JOIN
                results.size > 1 -> TripChangeKind.SPLIT
                else -> TripChangeKind.TRIM
            }
            val change = changes.keep(kind, originalIds, results.map { it.id })
            originals.forEach { original ->
                val hash = original.trackHash ?: TrackHash.compute(original.allPoints)
                db.prepare("INSERT OR REPLACE INTO replaced_tracks(start_utc_ms, track_hash) VALUES (?, ?)").use { st ->
                    st.bind(1, original.startUtcMs)
                    st.bind(2, hash)
                    st.executeInsert()
                }
                tables.deleteTrip(original.id)
            }
            counted.filterNotNull().forEach { odometer.correct(it.vehicleId, -it.meters, end) }
            for (result in results) {
                val meters = when {
                    counted.all { it == null } -> null
                    // A joined trip counts only for the part that was recorded here.
                    counted.any { it == null } -> counted.filterNotNull().sumOf { it.meters }
                    else -> result.stats?.distanceMeters ?: StatsCalculator.compute(result.segments, thresholds).distanceMeters
                }
                tables.upsertTrip(result, thresholds, meters)
                if (meters != null) odometer.correct(result.vehicleId, meters, end)
            }
            tables.writeManifest()
            change
        }
    }

    /** Brings back the trips that a change took away, in the place of its results. Returns their ids. */
    fun undoChange(changeId: Long): List<String> = db.transaction {
        val record = changes.list().firstOrNull { it.id == changeId } ?: throw WheelFormatException("The change is no longer kept")
        if (!record.canUndo) throw WheelFormatException("Undo the later change first")
        val results = changes.resultIds(db.query("SELECT * FROM trip_changes WHERE id = ?", listOf(changeId)).first())
        val counted = results.mapNotNull(odometer::counted)
        results.forEach(tables::deleteTrip)
        for (original in record.originals) {
            // A backup may have brought it back already.
            if (tables.tripExists(original.id)) continue
            changes.copyRows("removed_trips", "trips", "change_id = ? AND id = ?", changeId, original.id)
            changes.copyRows("removed_points", "trip_points", "change_id = ? AND trip_id = ?", changeId, original.id)
        }
        val restored = record.originals.mapNotNull { loadTrip(it.id) }
        // Deleting a trip leaves the odometer alone, and so does bringing it back.
        if (record.kind != TripChangeKind.DELETE && restored.isNotEmpty()) {
            val end = restored.maxOf(::endOf)
            counted.forEach { odometer.correct(it.vehicleId, -it.meters, end) }
            restored.mapNotNull { odometer.counted(it.id) }.forEach { odometer.correct(it.vehicleId, it.meters, end) }
            for (trip in restored) {
                db.prepare("DELETE FROM replaced_tracks WHERE start_utc_ms = ? AND track_hash = ?").use { st ->
                    st.bind(1, trip.startUtcMs)
                    st.bind(2, trip.trackHash ?: TrackHash.compute(trip.allPoints))
                    st.executeUpdate()
                }
            }
        }
        changes.forget("id = ?", changeId)
        tables.writeManifest()
        restored.map { it.id }
    }

    fun listTripSummaries(): List<Trip> {
        val rows = db.query("SELECT * FROM trips ORDER BY start_utc_ms DESC")
        return rows.mapNotNull { row ->
            runCatching { tables.tripFromRow(row) }.getOrNull()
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
            val change = if (tables.tripExists(id)) changes.keep(TripChangeKind.DELETE, listOf(id), emptyList()) else null
            tables.deleteTrip(id)
            tables.writeManifest()
            change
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
        return tables.segmentsFromRows(rows)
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

    /** Saves the vehicles. An odometer that changes here is a reading from the car, which earlier trips don't alter. */
    fun saveVehicles(vehicles: List<Vehicle>) {
        db.transaction {
            val before = tables.loadVehicles().associate { it.id to it.odometerKm }
            vehicles.filter { it.odometerKm != before[it.id] }.forEach(odometer::markRead)
            tables.replaceVehicles(vehicles)
            vehicleRecords.forEach { it.deleteWithoutVehicle() }
            tables.writeManifest()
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
        val vehicles = tables.loadVehicles()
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

    private fun endOf(trip: Trip): Long =
        maxOf(trip.endUtcMs, trip.startUtcMs + ((trip.stats?.durationSeconds ?: 0.0) * 1_000).toLong())

    fun saveSettings(settings: AppSettings) {
        db.transaction {
            tables.saveSettings(settings)
            tables.writeManifest()
        }
    }

    private companion object {
        /** Points of a route closer together than this add nothing to a map of roads. */
        const val ROAD_POINT_METERS = 25.0

        /** Another number makes all new roads be worked out again, after a change to how that is done. */
        const val NEW_ROADS_VERSION = 1L

        /** Ids of imported costs. The ones that follow them in a series are longer. */
        const val SPRITMONITOR_ID_LENGTH = 39
    }
}
