package com.shennarwp.wheel.core.storage

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer

/** Entries that belong to a vehicle, such as its costs. They are in a [table] of their own, and in a file of that name in backups. */
internal class VehicleRecords<T>(
    private val db: SqliteConnection,
    private val table: String,
    private val serializer: KSerializer<T>,
    private val idOf: (T) -> String,
    private val vehicleIdOf: (T) -> String,
) {
    val fileName = "$table.json"

    fun createTable() {
        db.execute("CREATE TABLE IF NOT EXISTS $table (id TEXT PRIMARY KEY NOT NULL, vehicle_id TEXT NOT NULL, json TEXT NOT NULL)")
        db.execute("CREATE INDEX IF NOT EXISTS idx_${table}_vehicle ON $table(vehicle_id)")
    }

    fun all(): List<T> = db.query("SELECT json FROM $table ORDER BY id").map(::decode)

    fun of(vehicleId: String): List<T> = db.query("SELECT json FROM $table WHERE vehicle_id = ?", listOf(vehicleId)).map(::decode)

    fun ids(): Set<String> = db.query("SELECT id FROM $table").mapTo(mutableSetOf()) { it["id"] as String }

    fun put(record: T) {
        db.prepare("INSERT OR REPLACE INTO $table(id, vehicle_id, json) VALUES (?, ?, ?)").use { st ->
            st.bind(1, idOf(record))
            st.bind(2, vehicleIdOf(record))
            st.bind(3, wheelJson.encodeToString(serializer, record))
            st.executeInsert()
        }
    }

    fun delete(id: String) {
        db.prepare("DELETE FROM $table WHERE id = ?").use { st ->
            st.bind(1, id)
            st.executeUpdate()
        }
    }

    fun deleteWithoutVehicle() = db.execute("DELETE FROM $table WHERE vehicle_id NOT IN (SELECT id FROM vehicles)")

    fun encodeAll(): String = wheelJson.encodeToString(ListSerializer(serializer), all())

    /** Reads the file of a backup, which is null in one from before Wheel had these entries. */
    fun readBackup(text: String?): Backup<T> = try {
        Backup(this, text?.let { wheelJson.decodeFromString(ListSerializer(serializer), it) }.orEmpty())
    } catch (error: IllegalArgumentException) {
        throw WheelFormatException("Invalid $fileName", error)
    }

    private fun decode(row: Map<String, Any?>): T = wheelJson.decodeFromString(serializer, row["json"] as String)

    class Backup<T>(private val target: VehicleRecords<T>, private val records: List<T>) {
        /** Adds what isn't there yet, for vehicles that are. */
        fun merge(vehicleIds: Set<String>) {
            val known = target.ids()
            records.filter { target.idOf(it) !in known && target.vehicleIdOf(it) in vehicleIds }.forEach(target::put)
        }

        fun replace() {
            target.db.execute("DELETE FROM ${target.table}")
            records.forEach(target::put)
        }
    }
}
