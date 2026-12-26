package com.shennarwp.wheel.core.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class SpeedBucketHistogram(
    val thresholdsKmh: List<Double> = SpeedBucketHistogram.DEFAULT_THRESHOLDS_KMH,
    val seconds: List<Double> = List(SpeedBucketHistogram.DEFAULT_THRESHOLDS_KMH.size + 1) { 0.0 },
) {
    fun labelFor(index: Int): String {
        val edges = thresholdsKmh
        return when {
            index <= 0 -> "<${formatSpeed(edges.first())} km/h"
            index >= edges.size -> "≥${formatSpeed(edges.last())} km/h"
            else -> "${formatSpeed(edges[index - 1])}–${formatSpeed(edges[index])} km/h"
        }
    }

    private fun formatSpeed(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.ROOT, "%.1f", value)

    companion object {
        val DEFAULT_THRESHOLDS_KMH = listOf(30.0, 50.0, 80.0, 120.0)
    }
}

@Serializable
data class SpeedThresholds(
    val thresholdsKmh: List<Double> = SpeedBucketHistogram.DEFAULT_THRESHOLDS_KMH,
)

/** Figures that need the times and the whole route of a trip. */
@Serializable
data class DriveFigures(
    /** Driven between sunset and sunrise. */
    val nightMeters: Double = 0.0,
    val nightSeconds: Double = 0.0,
    /** The longest part of the trip without a stop. */
    val longestDriveMeters: Double = 0.0,
    val longestDriveSeconds: Double = 0.0,
    /** The part of the duration in which the car stood still. Null for trips saved before Wheel had it. */
    val standingSeconds: Double? = null,
)

@Serializable
data class TripStats(
    val distanceMeters: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val elevationGainMeters: Double = 0.0,
    val elevationLossMeters: Double = 0.0,
    val timeInSpeedBuckets: SpeedBucketHistogram = SpeedBucketHistogram(),
    val pointCount: Int = 0,
    val segmentCount: Int = 0,
    /** Null for trips saved before Wheel had these figures, until they are worked out. */
    val drive: DriveFigures? = null,
)
