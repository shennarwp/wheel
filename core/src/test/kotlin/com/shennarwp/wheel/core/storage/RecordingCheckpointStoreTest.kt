package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.ActiveRecording
import com.shennarwp.wheel.core.model.TriggerSource
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordingCheckpointStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun newStore(dirName: String = "checkpoint"): Pair<RecordingCheckpointStore, SqliteConnection> {
        val dir = File(temp.root, dirName)
        val db = JdbcSqliteConnection(File(dir, "wheel.db"))
        return RecordingCheckpointStore(dir, db) to db
    }

    @Test
    fun savesLoadsAndClearsCheckpoint() {
        val dir = File(temp.root, "checkpoint")
        val (store, unused) = newStore()
        assertNull(store.load())

        val recording = ActiveRecording(
            tripId = "trip-1",
            startUtcMs = 1_700_000_000_000L,
            startUtcOffsetMinutes = 120,
            triggerSource = TriggerSource.CAR_BLUETOOTH,
            vehicleId = "veh-1",
            rawPoints = listOf(
                point(1_700_000_000.0, eastMeters = 0.0, speedMps = 10f, elapsedRealtimeNanos = 5_000_000_000L),
                point(1_700_000_001.0, eastMeters = 10.0, speedMps = 12f, elapsedRealtimeNanos = 6_000_000_000L),
            ),
        )

        store.save(recording)
        assertTrue(File(dir, "wheel.db").exists())
        assertFalse(File(dir, "recording/active.json").exists())
        assertEquals(recording, store.load())

        store.clear()
        assertNull(store.load())
    }

    @Test
    fun rejectsCorruptAndUnsupportedCheckpointSchema() {
        val (store, db) = newStore()
        db.prepare("INSERT OR REPLACE INTO recording_checkpoint(id, json) VALUES (1, ?)").use { st ->
            st.bind(1, "not json")
            st.executeInsert()
        }
        assertFailsWith<WheelFormatException> { store.load() }

        db.prepare("INSERT OR REPLACE INTO recording_checkpoint(id, json) VALUES (1, ?)").use { st ->
            st.bind(1, """{"schemaVersion": 999, "tripId": "x", "startUtcMs": 0, "rawPoints": []}""")
            st.executeInsert()
        }
        assertFailsWith<WheelFormatException> { store.load() }
    }

    @Test
    fun migratesLegacyCheckpointFileIntoSqlite() {
        val dir = File(temp.root, "checkpoint-legacy")
        val legacyFile = File(dir, "recording/active.json")
        legacyFile.parentFile.mkdirs()
        val recording = ActiveRecording(
            tripId = "trip-legacy",
            startUtcMs = 1_700_000_000_000L,
            rawPoints = listOf(point(1_700_000_000.0, eastMeters = 0.0, speedMps = 10f)),
        )
        legacyFile.writeText(wheelJson.encodeToString(ActiveRecording.serializer(), recording))

        val store = RecordingCheckpointStore(dir, JdbcSqliteConnection(File(dir, "wheel.db")))

        assertEquals(recording, store.load())
        assertFalse(legacyFile.exists())
        assertFalse(legacyFile.parentFile.exists())
    }
}
