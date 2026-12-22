package com.shennarwp.wheel.core.filter

import com.shennarwp.wheel.core.TestTracks.point
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GpsGateTest {
    private val config = GpsFilterConfig()

    @Test
    fun acceptsNormalFixesAndMedianSmoothsReportedSpeed() {
        val gate = GpsGate(config.copy(liveSpeedWindow = 3))

        val first = gate.process(point(0.0, eastMeters = 0.0, speedMps = 10f))
        assertIs<GateDecision.Accepted>(first)
        assertEquals(36.0, first.liveSpeedKmh!!, 1e-6)

        val second = gate.process(point(1.0, eastMeters = 10.0, speedMps = 12f))
        assertIs<GateDecision.Accepted>(second)
        assertEquals(39.6, second.liveSpeedKmh!!, 1e-6)

        val noisy = gate.process(point(2.0, eastMeters = 24.0, speedMps = 100f))
        assertIs<GateDecision.Accepted>(noisy)
        assertEquals(43.2, noisy.liveSpeedKmh!!, 1e-6)
    }

    @Test
    fun rejectsLowAccuracyMockAndDisallowedProvider() {
        val gate = GpsGate(config)
        gate.process(point(0.0, speedMps = 5f))

        val lowAccuracy = gate.process(point(1.0, eastMeters = 5.0, accuracyMeters = 51f))
        assertEquals(GpsRejectReason.LOW_ACCURACY, assertIs<GateDecision.Rejected>(lowAccuracy).reason)
        assertEquals(18.0, lowAccuracy.liveSpeedKmh!!, 1e-6)

        val mock = gate.process(point(1.0, eastMeters = 5.0, isMock = true))
        assertEquals(GpsRejectReason.MOCK_LOCATION, assertIs<GateDecision.Rejected>(mock).reason)

        val network = gate.process(point(1.0, eastMeters = 5.0, provider = "network"))
        assertEquals(GpsRejectReason.PROVIDER, assertIs<GateDecision.Rejected>(network).reason)

        assertEquals(18.0, gate.liveSpeedKmh!!, 1e-6)
        assertEquals(1, gate.mockRejected)
        assertEquals(3, gate.droppedOutliers)
    }

    @Test
    fun holdsSpikeThenDropsItWhenFixReturnsNearLastAccepted() {
        val gate = GpsGate(config)
        gate.process(point(0.0, eastMeters = 0.0, speedMps = 10f))

        val spike = gate.process(point(1.0, eastMeters = 5_000.0, speedMps = 30f))
        val pending = assertIs<GateDecision.Pending>(spike)
        assertEquals(1, pending.pendingCount)
        assertEquals(3, pending.needed)
        assertEquals(36.0, pending.liveSpeedKmh!!, 1e-6)
        assertEquals(1, gate.pendingCount)

        val returned = gate.process(point(2.0, eastMeters = 10.0, speedMps = 11f))
        val accepted = assertIs<GateDecision.Accepted>(returned)
        assertEquals(1, gate.droppedOutliers)
        assertEquals(0, gate.pendingCount)
        assertEquals(10.0, TestTracksBase.eastMeters(accepted.point), 0.5)
    }

    @Test
    fun confirmsRelocationAfterKCorroboratingFixes() {
        val gate = GpsGate(config)

        gate.process(point(0.0, eastMeters = 0.0, speedMps = 10f))
        assertIs<GateDecision.Pending>(gate.process(point(1.0, eastMeters = 5_000.0, speedMps = 10f)))
        assertIs<GateDecision.Pending>(gate.process(point(2.0, eastMeters = 5_010.0, speedMps = 10f)))

        val relocation = assertIs<GateDecision.Relocation>(
            gate.process(point(3.0, eastMeters = 5_020.0, speedMps = 10f)),
        )
        assertEquals(3, relocation.points.size)
        assertEquals(0L, relocation.gap.fromUtcMs)
        assertEquals(1_000L, relocation.gap.toUtcMs)
        assertEquals(5_000.0, relocation.gap.distM, 10.0)
        assertEquals(0, gate.droppedOutliers)
        assertTrue(gate.maxImpliedRejectedKmh > 0.0)

        val next = gate.process(point(4.0, eastMeters = 5_030.0, speedMps = 10f))
        assertIs<GateDecision.Accepted>(next)
        assertEquals(0, gate.pendingCount)
    }

    @Test
    fun discordantFixRestartsPendingClusterAndCountsDroppedPending() {
        val gate = GpsGate(config)
        gate.process(point(0.0, eastMeters = 0.0))

        assertIs<GateDecision.Pending>(gate.process(point(1.0, eastMeters = 5_000.0)))
        val restarted = assertIs<GateDecision.Pending>(gate.process(point(2.0, eastMeters = -9_000.0)))
        assertEquals(1, restarted.pendingCount)
        assertEquals(1, gate.droppedOutliers)

        assertIs<GateDecision.Pending>(gate.process(point(3.0, eastMeters = -8_990.0)))
        val relocation = assertIs<GateDecision.Relocation>(
            gate.process(point(4.0, eastMeters = -8_980.0)),
        )
        assertEquals(3, relocation.points.size)
        assertEquals(-9_000.0, TestTracksBase.eastMeters(relocation.points.first()), 2.0)
    }

    @Test
    fun kEqualsOneAcceptsSuspiciousFixImmediatelyAsRelocation() {
        val gate = GpsGate(config.copy(corroborationK = 1))
        gate.process(point(0.0))

        val relocation = assertIs<GateDecision.Relocation>(
            gate.process(point(1.0, eastMeters = 5_000.0)),
        )
        assertEquals(1, relocation.points.size)
        assertEquals(5_000.0, relocation.gap.distM, 10.0)
    }

    @Test
    fun liveSpeedFallsBackToDerivedWhenReportedSpeedIsAbsentOrInaccurate() {
        val gate = GpsGate(config)
        val first = gate.process(point(0.0))
        assertIs<GateDecision.Accepted>(first)
        assertEquals(null, first.liveSpeedKmh)

        val second = gate.process(
            point(1.0, eastMeters = 10.0, speedMps = 50f, speedAccuracyMps = 20f),
        )
        assertIs<GateDecision.Accepted>(second)
        assertEquals(36.0, second.liveSpeedKmh!!, 1.0)
    }

    @Test
    fun usesElapsedRealtimeNanosForDeltaTime() {
        val gate = GpsGate(config)
        val first = point(
            timeSeconds = 0.0,
            elapsedRealtimeNanos = 0L,
            accuracyMeters = 5f,
        )
        val second = point(
            timeSeconds = 100_000.0,
            eastMeters = 10.0,
            elapsedRealtimeNanos = 1_000_000_000L,
        )
        gate.process(first)
        val decision = gate.process(second)
        assertIs<GateDecision.Accepted>(decision)
    }

    @Test
    fun rejectsNonIncreasingTimestamps() {
        val gate = GpsGate(config)
        gate.process(point(10.0))
        val rejected = gate.process(point(10.0, eastMeters = 1.0))
        assertEquals(GpsRejectReason.INVALID_TIME, assertIs<GateDecision.Rejected>(rejected).reason)
    }

    @Test
    fun nullProviderIsAcceptedForImportedOrLegacyPoints() {
        val gate = GpsGate(config)
        assertIs<GateDecision.Accepted>(gate.process(point(0.0, provider = null)))
        assertIs<GateDecision.Accepted>(gate.process(point(1.0, eastMeters = 5.0, provider = null)))
    }
}

private object TestTracksBase {
    private const val BASE_LAT = 50.0
    private const val BASE_LNG = 8.0
    private const val METERS_PER_DEG_LAT = 111_320.0
    private val metersPerDegLng = METERS_PER_DEG_LAT * kotlin.math.cos(Math.toRadians(BASE_LAT))

    fun eastMeters(point: com.shennarwp.wheel.core.model.TrackPoint): Double =
        (point.lng - BASE_LNG) * metersPerDegLng
}
