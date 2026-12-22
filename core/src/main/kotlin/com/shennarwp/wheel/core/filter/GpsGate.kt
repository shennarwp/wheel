package com.shennarwp.wheel.core.filter

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TripGap
import java.util.Locale

enum class GpsRejectReason {
    LOW_ACCURACY,
    MOCK_LOCATION,
    PROVIDER,
    INVALID_TIME,
}

sealed interface GateDecision {
    val liveSpeedKmh: Double?

    data class Accepted(
        val point: TrackPoint,
        override val liveSpeedKmh: Double?,
    ) : GateDecision

    data class Relocation(
        val points: List<TrackPoint>,
        val gap: TripGap,
        override val liveSpeedKmh: Double?,
    ) : GateDecision

    data class Pending(
        val pendingCount: Int,
        val needed: Int,
        override val liveSpeedKmh: Double?,
    ) : GateDecision

    data class Rejected(
        val reason: GpsRejectReason,
        override val liveSpeedKmh: Double?,
    ) : GateDecision
}

class GpsGate(private val config: GpsFilterConfig = GpsFilterConfig()) {
    private var lastAccepted: TrackPoint? = null
    private val pending = mutableListOf<TrackPoint>()
    private val speedWindow = ArrayDeque<Double>()
    private var currentLiveSpeedKmh: Double? = null

    var droppedOutliers: Int = 0
        private set
    var mockRejected: Int = 0
        private set
    var maxImpliedRejectedKmh: Double = 0.0
        private set

    val liveSpeedKmh: Double? get() = currentLiveSpeedKmh
    val lastAcceptedPoint: TrackPoint? get() = lastAccepted
    val pendingCount: Int get() = pending.size

    fun reset() {
        lastAccepted = null
        pending.clear()
        speedWindow.clear()
        currentLiveSpeedKmh = null
        droppedOutliers = 0
        mockRejected = 0
        maxImpliedRejectedKmh = 0.0
    }

    fun process(point: TrackPoint): GateDecision {
        if (point.isMock && config.rejectMock) {
            mockRejected++
            droppedOutliers++
            return GateDecision.Rejected(GpsRejectReason.MOCK_LOCATION, currentLiveSpeedKmh)
        }
        val accuracy = point.accuracyMeters
        if (accuracy != null && accuracy > config.accMaxMeters) {
            droppedOutliers++
            return GateDecision.Rejected(GpsRejectReason.LOW_ACCURACY, currentLiveSpeedKmh)
        }
        val provider = point.provider?.lowercase(Locale.ROOT)
        if (provider != null && provider !in config.allowedProviders) {
            droppedOutliers++
            return GateDecision.Rejected(GpsRejectReason.PROVIDER, currentLiveSpeedKmh)
        }

        val last = lastAccepted
        if (last == null) {
            lastAccepted = point
            updateLiveSpeed(listOf(point), null)
            return GateDecision.Accepted(point, currentLiveSpeedKmh)
        }

        val dt = PointMath.deltaSeconds(last, point)
        if (dt <= 0.0) {
            droppedOutliers++
            return GateDecision.Rejected(GpsRejectReason.INVALID_TIME, currentLiveSpeedKmh)
        }

        val distance = PointMath.distanceMeters(last, point)
        val impliedMps = distance / dt
        val plausibleFromLast = impliedMps <= config.maxSpeedMps
        val pendingLast = pending.lastOrNull()

        if (pendingLast != null) {
            if (PointMath.isPlausible(pendingLast, point, config.maxSpeedMps)) {
                pending.add(point)
                if (pending.size >= config.corroborationK) {
                    return acceptRelocation(last)
                }
                return GateDecision.Pending(pending.size, config.corroborationK, currentLiveSpeedKmh)
            }
            if (plausibleFromLast) {
                droppedOutliers += pending.size
                pending.clear()
                lastAccepted = point
                updateLiveSpeed(listOf(point), last)
                return GateDecision.Accepted(point, currentLiveSpeedKmh)
            }
            droppedOutliers += pending.size
            pending.clear()
            maxImpliedRejectedKmh = maxOf(maxImpliedRejectedKmh, impliedMps * 3.6)
            pending.add(point)
            if (pending.size >= config.corroborationK) {
                return acceptRelocation(last)
            }
            return GateDecision.Pending(pending.size, config.corroborationK, currentLiveSpeedKmh)
        }

        if (plausibleFromLast) {
            lastAccepted = point
            updateLiveSpeed(listOf(point), last)
            return GateDecision.Accepted(point, currentLiveSpeedKmh)
        }

        maxImpliedRejectedKmh = maxOf(maxImpliedRejectedKmh, impliedMps * 3.6)
        pending.add(point)
        if (pending.size >= config.corroborationK) {
            return acceptRelocation(last)
        }
        return GateDecision.Pending(pending.size, config.corroborationK, currentLiveSpeedKmh)
    }

    private fun acceptRelocation(previousLast: TrackPoint): GateDecision.Relocation {
        val points = pending.toList()
        pending.clear()
        val gap = TripGap(
            fromUtcMs = previousLast.timestampMs,
            toUtcMs = points.first().timestampMs,
            distM = Geodesic.distanceMeters(previousLast.geoPoint, points.first().geoPoint),
        )
        lastAccepted = points.last()
        updateLiveSpeed(points, previousLast)
        return GateDecision.Relocation(points, gap, currentLiveSpeedKmh)
    }

    private fun updateLiveSpeed(newPoints: List<TrackPoint>, previousAccepted: TrackPoint?) {
        var derivedSpeedMps: Double? = null
        var previous = previousAccepted
        for (point in newPoints) {
            val reported = point.speedMetersPerSecond
            val speedAccuracy = point.speedAccuracyMps
            if (reported != null && reported >= 0f &&
                (speedAccuracy == null || speedAccuracy <= config.maxSpeedAccuracyMps)
            ) {
                speedWindow.addLast(reported.toDouble())
                while (speedWindow.size > config.liveSpeedWindow) {
                    speedWindow.removeFirst()
                }
            }
            if (derivedSpeedMps == null && previous != null) {
                val dt = PointMath.deltaSeconds(previous, point)
                if (dt > 0.0) {
                    derivedSpeedMps = PointMath.distanceMeters(previous, point) / dt
                }
            }
            previous = point
        }
        currentLiveSpeedKmh = if (speedWindow.isNotEmpty()) {
            medianSpeedKmh()
        } else {
            derivedSpeedMps?.times(3.6)
        }
    }

    private fun medianSpeedKmh(): Double {
        val sorted = speedWindow.sorted()
        val size = sorted.size
        val median = if (size % 2 == 1) {
            sorted[size / 2]
        } else {
            (sorted[size / 2 - 1] + sorted[size / 2]) / 2.0
        }
        return median * 3.6
    }
}
