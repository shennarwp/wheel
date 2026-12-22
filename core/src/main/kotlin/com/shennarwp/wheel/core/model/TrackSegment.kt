package com.shennarwp.wheel.core.model

import kotlinx.serialization.Serializable

@Serializable
data class TrackSegment(
    val points: List<TrackPoint>,
) {
    val isEmpty: Boolean get() = points.isEmpty()
}
