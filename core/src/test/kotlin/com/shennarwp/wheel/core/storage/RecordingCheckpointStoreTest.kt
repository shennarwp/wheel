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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordingCheckpointStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun savesLoadsAndClearsCheckpoint() {
        val store = RecordingCheckpointStore(temp.root)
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
        assertTrue(File(temp.root, "recording/active.json").exists())
        assertEquals(recording, store.load())

        store.clear()
        assertNull(store.load())
    }

    @Test
    fun rejectsCorruptAndUnsupportedCheckpointSchema() {
        val store = RecordingCheckpointStore(temp.root)
        val file = File(temp.root, "recording/active.json")
        file.parentFile.mkdirs()
        file.writeText("not json")
        assertFailsWith<WheelFormatException> { store.load() }

        file.writeText(
            """{"schemaVersion": 999, "tripId": "x", "startUtcMs": 0, "rawPoints": []}""",
        )
        assertFailsWith<WheelFormatException> { store.load() }
    }
}
