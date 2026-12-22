package com.shennarwp.wheel.core.filter

data class GpsFilterConfig(
    val accMaxMeters: Double = 50.0,
    val maxSpeedKmh: Double = 250.0,
    val gapSeconds: Double = 20.0,
    val corroborationK: Int = 3,
    val rejectMock: Boolean = true,
    val allowedProviders: Set<String> = setOf("gps", "fused"),
    val liveSpeedWindow: Int = 5,
    val maxSpeedAccuracyMps: Double = 10.0,
) {
    init {
        require(accMaxMeters > 0.0) { "accMaxMeters must be positive" }
        require(maxSpeedKmh > 0.0) { "maxSpeedKmh must be positive" }
        require(gapSeconds > 0.0) { "gapSeconds must be positive" }
        require(corroborationK >= 1) { "corroborationK must be at least 1" }
        require(liveSpeedWindow >= 1) { "liveSpeedWindow must be at least 1" }
    }

    val maxSpeedMps: Double get() = maxSpeedKmh / 3.6
}
