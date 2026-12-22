package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.filter.GateDecision
import com.shennarwp.wheel.core.filter.GpsFilterConfig
import com.shennarwp.wheel.core.model.ActiveRecording
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TripAnomalies
import com.shennarwp.wheel.core.model.TriggerSource
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordingEngineTest {
    private val config = GpsFilterConfig()

    private fun active(points: List<com.shennarwp.wheel.core.model.TrackPoint> = emptyList()) = ActiveRecording(
        tripId = "trip-rec-1",
        startUtcMs = 1_700_000_000_000L,
        startUtcOffsetMinutes = 120,
        triggerSource = TriggerSource.CAR_BLUETOOTH,
        vehicleId = "veh-1",
        rawPoints = points,
    )

    @Test
    fun liveGateTracksSpeedDropsSpikeAndFinalizeCleansAndKeepsMetadata() {
        val engine = RecordingEngine(active(), config)

        assertIs<GateDecision.Accepted>(
            engine.addFix(point(1_700_000_000.0, eastMeters = 0.0, speedMps = 10f)),
        )
        assertEquals(36.0, engine.liveSpeedKmh!!, 1e-6)
        assertIs<GateDecision.Accepted>(
            engine.addFix(point(1_700_000_001.0, eastMeters = 10.0, speedMps = 12f)),
        )
        assertEquals(39.6, engine.liveSpeedKmh!!, 1e-6)

        assertIs<GateDecision.Pending>(
            engine.addFix(point(1_700_000_002.0, eastMeters = 5_000.0, speedMps = 50f)),
        )
        assertEquals(39.6, engine.liveSpeedKmh!!, 1e-6)

        assertIs<GateDecision.Accepted>(
            engine.addFix(point(1_700_000_003.0, eastMeters = 30.0, speedMps = 11f)),
        )
        assertEquals(4, engine.fixCount)
        assertEquals(1, engine.acceptedTrack.size)
        assertEquals(3, engine.acceptedTrack.first().points.size)

        val trip = engine.finalizeTrip(SpeedThresholds())

        assertEquals("trip-rec-1", trip.id)
        assertEquals(TriggerSource.CAR_BLUETOOTH, trip.triggerSource)
        assertEquals(1_700_000_000_000L, trip.startUtcMs)
        assertEquals(120, trip.startUtcOffsetMinutes)
        assertEquals("veh-1", trip.vehicleId)
        assertEquals(1, trip.segments.size)
        assertEquals(3, trip.segments.first().points.size)
        assertEquals(1, trip.anomalies.droppedOutliers)
        assertTrue((trip.anomalies.maxImpliedRejectedKmh ?: 0.0) > 0.0)
        assertEquals(0, trip.anomalies.mockRejected)
        val stats = assertNotNull(trip.stats)
        assertEquals(30.0, stats.distanceMeters, 1.0)
        assertEquals(3.0, stats.durationSeconds, 1e-9)
    }

    @Test
    fun confirmedRelocationBecomesNewSegmentAndGap() {
        val engine = RecordingEngine(active(), config)

        assertIs<GateDecision.Accepted>(
            engine.addFix(point(1_700_000_000.0, eastMeters = 0.0)),
        )
        assertIs<GateDecision.Pending>(
            engine.addFix(point(1_700_000_031.0, eastMeters = 5_000.0)),
        )
        assertIs<GateDecision.Pending>(
            engine.addFix(point(1_700_000_032.0, eastMeters = 5_010.0)),
        )
        val relocation = assertIs<GateDecision.Relocation>(
            engine.addFix(point(1_700_000_033.0, eastMeters = 5_020.0)),
        )
        assertEquals(3, relocation.points.size)
        assertEquals(2, engine.acceptedTrack.size)
        assertEquals(1, engine.acceptedTrack[0].points.size)
        assertEquals(3, engine.acceptedTrack[1].points.size)

        val trip = engine.finalizeTrip()

        assertEquals(2, trip.segments.size)
        assertEquals(1, trip.anomalies.gaps.size)
        assertEquals(0, trip.anomalies.droppedOutliers)
        assertEquals(31_000L, trip.anomalies.gaps.first().toUtcMs - 1_700_000_000_000L)
        assertEquals(5_000.0, trip.anomalies.gaps.first().distM, 10.0)
    }

    @Test
    fun resumeFromCheckpointNormalizesElapsedTimeAndAcceptsNewFixes() {
        val firstSession = RecordingEngine(active(), config)
        firstSession.addFix(
            point(
                1_700_000_000.0,
                eastMeters = 0.0,
                speedMps = 10f,
                elapsedRealtimeNanos = 5_000_000_000L,
            ),
        )
        firstSession.addFix(
            point(
                1_700_000_001.0,
                eastMeters = 10.0,
                speedMps = 12f,
                elapsedRealtimeNanos = 6_000_000_000L,
            ),
        )
        val snapshot = firstSession.snapshot()
        assertEquals(5_000_000_000L, snapshot.rawPoints.first().elapsedRealtimeNanos)

        val resumed = RecordingEngine(snapshot, config)

        assertNull(resumed.snapshot().rawPoints.first().elapsedRealtimeNanos)
        assertEquals(39.6, resumed.liveSpeedKmh!!, 1e-6)
        assertEquals(2, resumed.fixCount)

        val decision = resumed.addFix(
            point(
                1_700_000_002.0,
                eastMeters = 20.0,
                speedMps = 11f,
                elapsedRealtimeNanos = 500_000_000L,
            ),
        )
        assertIs<GateDecision.Accepted>(decision)
        assertEquals(3, resumed.fixCount)
    }

    @Test
    fun finalizesEmptyRecordingWithZeroStats() {
        val engine = RecordingEngine(active(), config)

        val trip = engine.finalizeTrip()

        assertTrue(trip.segments.isEmpty())
        assertEquals(TripAnomalies(), trip.anomalies)
        assertEquals(0.0, trip.stats?.distanceMeters ?: -1.0, 1e-9)
        assertEquals(0.0, trip.stats?.durationSeconds ?: -1.0, 1e-9)
        assertEquals(0, trip.stats?.pointCount ?: -1)
    }

    @Test
    fun rawMockAndLowAccuracyFixesAreCountedInFinalAnomalies() {
        val engine = RecordingEngine(active(), config)
        engine.addFix(point(1_700_000_000.0, eastMeters = 0.0, provider = "gps"))
        assertIs<GateDecision.Rejected>(
            engine.addFix(point(1_700_000_001.0, eastMeters = 5.0, isMock = true)),
        )
        assertIs<GateDecision.Rejected>(
            engine.addFix(point(1_700_000_002.0, eastMeters = 10.0, accuracyMeters = 100f)),
        )
        engine.addFix(point(1_700_000_003.0, eastMeters = 30.0))

        val trip = engine.finalizeTrip()

        assertEquals(1, trip.segments.size)
        assertEquals(2, trip.anomalies.droppedOutliers)
        assertEquals(1, trip.anomalies.mockRejected)
        assertEquals(2, engine.acceptedTrack.first().points.size)
    }
}

class TripFinalizerTest {
    @Test
    fun appliesCleanerAndStatsUsingInjectedSettings() {
        val recording = ActiveRecording(
            tripId = "final-1",
            startUtcMs = 1_700_000_000_000L,
            startUtcOffsetMinutes = -300,
            triggerSource = TriggerSource.IMPORT,
            vehicleId = "veh-9",
            rawPoints = listOf(
                point(1_700_000_000.0, eastMeters = 0.0, speedMps = 20f),
                point(1_700_000_001.0, eastMeters = 20.0, speedMps = 20f),
            ),
        )
        val tightConfig = GpsFilterConfig(accMaxMeters = 10.0)

        val trip = TripFinalizer.finalize(
            recording,
            config = tightConfig,
            thresholds = SpeedThresholds(listOf(20.0)),
        )

        assertEquals("final-1", trip.id)
        assertEquals(-300, trip.startUtcOffsetMinutes)
        assertEquals(TriggerSource.IMPORT, trip.triggerSource)
        assertEquals(listOf(20.0), trip.stats!!.timeInSpeedBuckets.thresholdsKmh)
        assertEquals(2, trip.segments.first().points.size)
    }
}
