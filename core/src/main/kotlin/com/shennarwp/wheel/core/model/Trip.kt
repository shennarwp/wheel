package com.shennarwp.wheel.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class TriggerSource {
    MANUAL,
    CAR_BLUETOOTH,
    ANDROID_AUTO,
    QUICK_SETTINGS_TILE,
    APP_SHORTCUT,
    WIDGET,
    AUTOMATION_INTENT,
    IMPORT,
}

data class Trip(
    val id: String,
    val title: String = "",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val vehicleId: String? = null,
    val triggerSource: TriggerSource = TriggerSource.MANUAL,
    val startUtcMs: Long,
    val startUtcOffsetMinutes: Int = 0,
    val segments: List<TrackSegment> = emptyList(),
    val startAddress: String? = null,
    val endAddress: String? = null,
    val etaSeconds: Int? = null,
    val etaSource: String? = null,
    val countries: List<String> = emptyList(),
    val stats: TripStats? = null,
    val anomalies: TripAnomalies = TripAnomalies(),
    val overspeed: TripOverspeed? = null,
    val rawPoints: List<TrackPoint>? = null,
    val trackHash: String? = null,
    val schemaVersion: Int = com.shennarwp.wheel.core.WheelFormat.SCHEMA_VERSION,
    val isStarred: Boolean = false,
    val weather: TripWeather? = null,
) {
    val allPoints: List<TrackPoint> get() = segments.flatMap { it.points }

    val startPoint: TrackPoint? get() = allPoints.firstOrNull()

    val endPoint: TrackPoint? get() = allPoints.lastOrNull()

    val endUtcMs: Long get() = endPoint?.timestampMs ?: startUtcMs

    /** The date on which the trip started, where it started. */
    val localDate: LocalDate
        get() = Instant.ofEpochMilli(startUtcMs).atOffset(ZoneOffset.ofTotalSeconds(startUtcOffsetMinutes * 60)).toLocalDate()
}
