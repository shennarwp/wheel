package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.filter.GpsFilterConfig
import com.shennarwp.wheel.core.filter.TrackCleaner
import com.shennarwp.wheel.core.model.ActiveRecording
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.stats.StatsCalculator

object TripFinalizer {
    fun finalize(
        recording: ActiveRecording,
        config: GpsFilterConfig = GpsFilterConfig(),
        thresholds: SpeedThresholds = SpeedThresholds(),
    ): Trip {
        val cleaned = TrackCleaner(config).clean(recording.rawPoints)
        val stats = StatsCalculator.compute(cleaned.segments, thresholds)
        return Trip(
            id = recording.tripId,
            triggerSource = recording.triggerSource,
            startUtcMs = recording.startUtcMs,
            startUtcOffsetMinutes = recording.startUtcOffsetMinutes,
            segments = cleaned.segments,
            vehicleId = recording.vehicleId,
            stats = stats,
            anomalies = cleaned.anomalies,
            schemaVersion = WheelFormat.SCHEMA_VERSION,
        )
    }
}
