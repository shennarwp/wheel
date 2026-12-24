package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.filter.GateDecision
import com.shennarwp.wheel.core.filter.GpsFilterConfig
import com.shennarwp.wheel.core.filter.GpsGate
import com.shennarwp.wheel.core.model.ActiveRecording
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip

class RecordingEngine(
    active: ActiveRecording,
    private val config: GpsFilterConfig = GpsFilterConfig(),
) {
    private var identity = active.copy(rawPoints = emptyList())
    private val gate = GpsGate(config)
    private val rawPoints = mutableListOf<TrackPoint>()
    private val acceptedSegments = mutableListOf<MutableList<TrackPoint>>()
    private val live = LiveTrackBuilder()

    init {
        for (stored in active.rawPoints) {
            val normalized = stored.copy(elapsedRealtimeNanos = null)
            rawPoints.add(normalized)
            applyDecision(gate.process(normalized))
        }
    }

    val tripId: String get() = identity.tripId
    val startUtcMs: Long get() = identity.startUtcMs
    val startUtcOffsetMinutes: Int get() = identity.startUtcOffsetMinutes
    val triggerSource get() = identity.triggerSource
    val vehicleId: String? get() = identity.vehicleId
    val liveSpeedKmh: Double? get() = gate.liveSpeedKmh
    val fixCount: Int get() = rawPoints.size

    val acceptedTrack: List<TrackSegment>
        get() = acceptedSegments.map { TrackSegment(it.toList()) }

    /** The accepted track for display while recording. */
    val liveTrack: LiveTrack get() = live.build()

    fun addFix(point: TrackPoint): GateDecision {
        rawPoints.add(point)
        val decision = gate.process(point)
        applyDecision(decision)
        return decision
    }

    fun assignVehicle(vehicleId: String) {
        identity = identity.copy(vehicleId = vehicleId)
    }

    fun snapshot(): ActiveRecording = identity.copy(rawPoints = rawPoints.toList())

    fun finalizeTrip(thresholds: SpeedThresholds = SpeedThresholds()): Trip =
        TripFinalizer.finalize(snapshot(), config, thresholds)

    private fun applyDecision(decision: GateDecision) {
        when (decision) {
            is GateDecision.Accepted -> {
                if (acceptedSegments.isEmpty()) acceptedSegments.add(mutableListOf())
                acceptedSegments.last().add(decision.point)
                live.add(decision.point)
            }

            is GateDecision.Relocation -> {
                acceptedSegments.add(decision.points.toMutableList())
                live.startSegment()
                decision.points.forEach(live::add)
            }

            is GateDecision.Pending, is GateDecision.Rejected -> Unit
        }
    }
}
