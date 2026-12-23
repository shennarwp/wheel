package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.ActiveRecording
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File

class RecordingCheckpointStore(
    private val rootDir: File,
    private val db: SqliteConnection,
) {
    private val legacyFile = File(rootDir, "recording/active.json")

    init {
        db.execute(
            """
            CREATE TABLE IF NOT EXISTS recording_checkpoint (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                json TEXT NOT NULL
            )
            """.trimIndent(),
        )
        migrateLegacyFile()
    }

    fun load(): ActiveRecording? {
        val row = db.query("SELECT json FROM recording_checkpoint WHERE id = 1").firstOrNull() ?: return null
        val json = row["json"] as? String ?: return null
        val recording = try {
            wheelJson.decodeFromString<ActiveRecording>(json)
        } catch (error: Exception) {
            throw WheelFormatException("Invalid recording checkpoint", error)
        }
        if (recording.schemaVersion > WheelFormat.SCHEMA_VERSION) {
            throw WheelFormatException(
                "Unsupported recording checkpoint schemaVersion ${recording.schemaVersion} " +
                    "(supported ${WheelFormat.SCHEMA_VERSION})",
            )
        }
        if (recording.schemaVersion < 1) {
            throw WheelFormatException("Invalid recording checkpoint schemaVersion ${recording.schemaVersion}")
        }
        return recording
    }

    fun save(recording: ActiveRecording) {
        val json = wheelJson.encodeToString(recording)
        db.prepare("INSERT OR REPLACE INTO recording_checkpoint(id, json) VALUES (1, ?)").use { st ->
            st.bind(1, json)
            st.executeInsert()
        }
    }

    fun clear() {
        db.prepare("DELETE FROM recording_checkpoint WHERE id = 1").use { it.executeUpdate() }
    }

    private fun migrateLegacyFile() {
        if (!legacyFile.exists()) return
        if (db.query("SELECT 1 AS present FROM recording_checkpoint WHERE id = 1").isNotEmpty()) {
            legacyFile.delete()
            return
        }
        val recording = runCatching {
            val json = legacyFile.readText(Charsets.UTF_8)
            val decoded = wheelJson.decodeFromString<ActiveRecording>(json)
            if (decoded.schemaVersion > WheelFormat.SCHEMA_VERSION || decoded.schemaVersion < 1) {
                null
            } else {
                decoded
            }
        }.getOrNull() ?: return
        save(recording)
        legacyFile.delete()
        if (legacyFile.parentFile?.listFiles()?.isEmpty() == true) {
            legacyFile.parentFile?.delete()
        }
    }
}
