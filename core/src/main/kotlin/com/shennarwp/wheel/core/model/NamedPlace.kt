package com.shennarwp.wheel.core.model

import com.shennarwp.wheel.core.geo.Geodesic
import kotlinx.serialization.Serializable

/** A place with a name of its own, such as "Home". Trips that start or end within [radiusMeters] belong to it. */
@Serializable
data class NamedPlace(
    val id: String,
    val name: String,
    val point: GeoPoint,
    val radiusMeters: Int = DEFAULT_RADIUS_METERS,
) {
    companion object {
        const val DEFAULT_RADIUS_METERS = 50
    }
}

/** The closest place that [point] belongs to. */
fun List<NamedPlace>.at(point: GeoPoint?): NamedPlace? {
    if (point == null) return null
    return map { it to Geodesic.distanceMeters(it.point, point) }
        .filter { (place, distance) -> distance <= place.radiusMeters }
        .minByOrNull { it.second }
        ?.first
}
