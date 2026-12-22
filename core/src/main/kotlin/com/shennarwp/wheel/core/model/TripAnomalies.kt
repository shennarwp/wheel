package com.shennarwp.wheel.core.model

data class TripGap(
    val fromUtcMs: Long,
    val toUtcMs: Long,
    val distM: Double,
)

data class TripAnomalies(
    val droppedOutliers: Int = 0,
    val gaps: List<TripGap> = emptyList(),
    val maxImpliedRejectedKmh: Double? = null,
    val mockRejected: Int = 0,
)
