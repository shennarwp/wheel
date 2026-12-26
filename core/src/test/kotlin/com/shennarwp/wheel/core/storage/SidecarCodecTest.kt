package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.DriveFigures
import com.shennarwp.wheel.core.model.SpeedBucketHistogram
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripAnomalies
import com.shennarwp.wheel.core.model.TripGap
import com.shennarwp.wheel.core.model.TripOverspeed
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.TriggerSource
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SidecarCodecTest {
    @Test
    fun encodesAndDecodesFullSidecar() {
        val stats = TripStats(
            distanceMeters = 1234.5,
            durationSeconds = 120.0,
            avgSpeedKmh = 37.0,
            maxSpeedKmh = 80.0,
            elevationGainMeters = 10.4,
            elevationLossMeters = 3.2,
            timeInSpeedBuckets = SpeedBucketHistogram(
                thresholdsKmh = listOf(30.0, 50.0, 80.0, 120.0),
                seconds = listOf(10.0, 20.0, 30.0, 40.0, 20.0),
            ),
            pointCount = 121,
            segmentCount = 2,
            drive = DriveFigures(1.0, 2.0, 3.0, 4.0, 5.0),
        )
        val trip = Trip(
            id = "trip-abc",
            title = "Work commute",
            notes = "Via A3",
            tags = listOf("work", "morning"),
            vehicleId = "veh-1",
            triggerSource = TriggerSource.CAR_BLUETOOTH,
            startUtcMs = 1_786_701_600_250L,
            startUtcOffsetMinutes = 120,
            segments = emptyList(),
            startAddress = "Home Street 1",
            endAddress = "Office Street 2",
            etaSeconds = 1800,
            etaSource = "google-directions",
            countries = listOf("DE", "AT"),
            stats = stats,
            anomalies = TripAnomalies(
                droppedOutliers = 4,
                gaps = listOf(TripGap(1_786_701_600_000L, 1_786_701_690_000L, 850.0)),
                maxImpliedRejectedKmh = 420.0,
                mockRejected = 1,
            ),
            overspeed = TripOverspeed(
                overLimitSeconds = 12.5,
                overLimitDistanceMeters = 340.0,
                maxOverageKmh = 18.0,
                analyzedSeconds = 100.0,
                analyzedDistanceMeters = 1800.0,
            ),
            rawPoints = listOf(point(1_786_701_600.0, provider = null)),
            trackHash = "abc123",
            isStarred = true,
        )

        val json = SidecarCodec.encode(trip)
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"maxImpliedRejected\": 420.0"))
        assertTrue(json.contains("\"droppedOutliers\": 4"))
        assertTrue(json.contains("\"mockRejected\": 1"))
        assertTrue(json.contains("\"fromUtc\": \"2026-08-14T10:00:00Z\""))
        assertTrue(json.contains("\"gaps\""))
        assertTrue(json.contains("\"startUtc\": \"2026-08-14T10:00:00.250Z\""))

        val decoded = SidecarCodec.decode(json)

        assertEquals(trip.id, decoded.id)
        assertEquals(trip.title, decoded.title)
        assertEquals(trip.notes, decoded.notes)
        assertEquals(trip.tags, decoded.tags)
        assertEquals(trip.vehicleId, decoded.vehicleId)
        assertEquals(trip.triggerSource, decoded.triggerSource)
        assertEquals(trip.startUtcMs, decoded.startUtcMs)
        assertEquals(trip.startUtcOffsetMinutes, decoded.startUtcOffsetMinutes)
        assertEquals(trip.startAddress, decoded.startAddress)
        assertEquals(trip.endAddress, decoded.endAddress)
        assertEquals(trip.etaSeconds, decoded.etaSeconds)
        assertEquals(trip.etaSource, decoded.etaSource)
        assertEquals(trip.countries, decoded.countries)
        assertEquals(trip.stats, decoded.stats)
        assertEquals(trip.anomalies, decoded.anomalies)
        assertEquals(trip.overspeed, decoded.overspeed)
        assertEquals(trip.rawPoints, decoded.rawPoints)
        assertEquals(trip.trackHash, decoded.trackHash)
        assertTrue(decoded.isStarred)
        assertEquals(trip.schemaVersion, decoded.schemaVersion)
        assertTrue(decoded.segments.isEmpty())
    }

    @Test
    fun omitsNullFieldsGracefullyAndDefaultsAnomalies() {
        val trip = Trip(id = "minimal", startUtcMs = 1_700_000_000_000L)
        val decoded = SidecarCodec.decode(SidecarCodec.encode(trip))
        assertEquals("minimal", decoded.id)
        assertNull(decoded.stats)
        assertEquals(TripAnomalies(), decoded.anomalies)
    }

    @Test
    fun rejectsUnsupportedSchemaVersionAndInvalidJson() {
        assertFailsWith<WheelFormatException> { SidecarCodec.decode("not json") }
        assertFailsWith<WheelFormatException> {
            SidecarCodec.decode(
                """{"schemaVersion": 999, "id": "x", "startUtc": "2026-01-01T00:00:00Z"}""",
            )
        }
        assertFailsWith<WheelFormatException> {
            SidecarCodec.decode("""{"schemaVersion": 0, "id": "x", "startUtc": "2026-01-01T00:00:00Z"}""")
        }
    }

    @Test
    fun ignoresUnknownKeys() {
        val decoded = SidecarCodec.decode(
            """{
                "schemaVersion": 1,
                "id": "x",
                "startUtc": "2026-01-01T00:00:00Z",
                "futureField": "ignored"
            }""",
        )
        assertEquals("x", decoded.id)
    }
}
