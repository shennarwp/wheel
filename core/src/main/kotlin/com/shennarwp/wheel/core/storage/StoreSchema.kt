package com.shennarwp.wheel.core.storage

/** Creates the tables, and adds what those of an older version lack. */
internal fun createSchema(db: SqliteConnection, vehicleRecords: List<VehicleRecords<*>>) {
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
    db.addStarTo("trips")
    db.addWeatherTo("trips")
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
    db.addStarTo("removed_trips")
    db.addWeatherTo("removed_trips")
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
    if ("tank_liters" !in db.columnsOf("vehicles")) db.execute("ALTER TABLE vehicles ADD COLUMN tank_liters REAL")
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

private fun SqliteConnection.addStarTo(table: String) {
    if ("is_starred" !in columnsOf(table)) execute("ALTER TABLE $table ADD COLUMN is_starred INTEGER NOT NULL DEFAULT 0")
}

private fun SqliteConnection.addWeatherTo(table: String) {
    if ("weather_json" !in columnsOf(table)) execute("ALTER TABLE $table ADD COLUMN weather_json TEXT")
}
