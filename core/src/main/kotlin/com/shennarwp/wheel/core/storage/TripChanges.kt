package com.shennarwp.wheel.core.storage

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

private val STRING_LIST_SERIALIZER = ListSerializer(String.serializer())
private const val CHANGE_KEPT_MS = 30L * 24 * 60 * 60 * 1_000

/** What is kept of changed and deleted trips. */
internal val CHANGE_TABLES = listOf("replaced_tracks", "removed_points", "removed_trips", "trip_changes")

/** Keeps trips that were changed or deleted, so that this can be undone. */
internal class TripChanges(private val db: SqliteConnection, private val tables: StoreTables, private val clock: () -> Long) {
    /** The changes of the last 30 days that took trips away, newest first. */
    fun list(): List<TripChangeRecord> {
        val originals = db.query("SELECT * FROM removed_trips ORDER BY start_utc_ms").groupBy { it.long("change_id") }
        val takenLater = mutableSetOf<String>()
        return db.query("SELECT * FROM trip_changes WHERE at_utc_ms >= ? ORDER BY id DESC", listOf(oldest())).map { row ->
            val id = row.long("id")
            val trips = originals[id].orEmpty().map(tables::tripFromRow)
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

    fun resultIds(row: Map<String, Any?>): List<String> =
        wheelJson.decodeFromString(STRING_LIST_SERIALIZER, row.requiredStr("result_ids_json"))

    private fun oldest(): Long = clock() - CHANGE_KEPT_MS

    /** Copies trips exactly as they are stored, so that undoing brings back every detail. */
    fun keep(kind: TripChangeKind, tripIds: List<String>, resultIds: List<String>): Long {
        forgetOld()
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

    fun copyRows(from: String, to: String, where: String, vararg args: Any, extra: Pair<String, Long>? = null) {
        val columns = db.columnsOf(if (extra == null) to else from).joinToString()
        val target = if (extra == null) columns else "$columns, ${extra.first}"
        val source = if (extra == null) columns else "$columns, ${extra.second}"
        db.prepare("INSERT INTO $to ($target) SELECT $source FROM $from WHERE $where").use { st ->
            args.forEachIndexed { index, value -> st.bind(index + 1, value) }
            st.executeUpdate()
        }
    }

    fun forgetOld() = forget("at_utc_ms < ?", oldest())

    fun forget(where: String, value: Long) {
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
}
