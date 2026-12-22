package com.shennarwp.wheel.core.model

import com.shennarwp.wheel.core.WheelFormat
import kotlinx.serialization.Serializable

@Serializable
data class ActiveRecording(
    val schemaVersion: Int = WheelFormat.SCHEMA_VERSION,
    val tripId: String,
    val startUtcMs: Long,
    val startUtcOffsetMinutes: Int = 0,
    val triggerSource: TriggerSource = TriggerSource.MANUAL,
    val vehicleId: String? = null,
    val rawPoints: List<TrackPoint> = emptyList(),
)
