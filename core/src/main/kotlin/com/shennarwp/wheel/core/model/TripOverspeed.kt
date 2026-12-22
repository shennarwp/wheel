package com.shennarwp.wheel.core.model

import kotlinx.serialization.Serializable

@Serializable
data class TripOverspeed(
    val overLimitSeconds: Double = 0.0,
    val overLimitDistanceMeters: Double = 0.0,
    val maxOverageKmh: Double = 0.0,
    val analyzedSeconds: Double = 0.0,
    val analyzedDistanceMeters: Double = 0.0,
)
