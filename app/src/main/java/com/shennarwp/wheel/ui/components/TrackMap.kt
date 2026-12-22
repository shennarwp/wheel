package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import kotlin.math.roundToInt

@Composable
fun TrackMap(
    segments: List<TrackSegment>,
    thresholds: SpeedThresholds,
    modifier: Modifier = Modifier,
    highlightPosition: LatLng? = null,
) {
    val allPoints = remember(segments) { segments.flatMap { it.points } }
    if (allPoints.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                "No GPS track to display",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val start = allPoints.first()
    val end = allPoints.last()
    val startLatLng = LatLng(start.lat, start.lng)
    val endLatLng = LatLng(end.lat, end.lng)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(startLatLng, 14f)
    }
    val lines = remember(segments, thresholds) { buildColoredTrackLines(segments, thresholds) }
    val bounds = remember(segments) {
        LatLngBounds.builder().apply {
            allPoints.forEach { include(LatLng(it.lat, it.lng)) }
        }.build()
    }
    LaunchedEffect(bounds) {
        if (bounds.northeast == bounds.southwest) {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(bounds.northeast, 16f))
        } else {
            cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(bounds, 100))
        }
    }
    val startMarkerState = rememberUpdatedMarkerState(position = startLatLng)
    val endMarkerState = rememberUpdatedMarkerState(position = endLatLng)
    val highlightMarkerState = rememberUpdatedMarkerState(position = highlightPosition ?: startLatLng)

    GoogleMap(
        modifier = modifier,
        cameraPositionState = cameraPositionState,
    ) {
        lines.forEach { line ->
            Polyline(points = line.points, color = line.color, width = 10f)
        }
        Marker(state = startMarkerState, title = "Start")
        Marker(state = endMarkerState, title = "End")
        if (highlightPosition != null) {
            Marker(state = highlightMarkerState, title = "Replay")
        }
    }
}

internal data class ColoredTrackLine(
    val points: List<LatLng>,
    val color: Color,
)

internal fun buildColoredTrackLines(
    segments: List<TrackSegment>,
    thresholds: SpeedThresholds,
): List<ColoredTrackLine> {
    val edges = thresholds.thresholdsKmh.filter { it > 0.0 }.distinct().sorted()
    val bucketCount = edges.size + 1
    val result = mutableListOf<ColoredTrackLine>()

    for (segment in segments) {
        val points = segment.points
        if (points.size < 2) continue
        var run = mutableListOf<TrackPoint>()
        var runBucket = -1

        fun flush() {
            if (run.size >= 2) {
                result.add(
                    ColoredTrackLine(
                        points = run.map { LatLng(it.lat, it.lng) },
                        color = bucketColor(runBucket, bucketCount),
                    ),
                )
            }
        }

        for (index in 1 until points.size) {
            val from = points[index - 1]
            val to = points[index]
            val speedKmh = speedKmhFor(from, to)
            val bucket = edges.indexOfFirst { speedKmh < it }.let { if (it < 0) edges.size else it }
            if (run.isEmpty()) {
                run.add(from)
                run.add(to)
                runBucket = bucket
            } else if (bucket == runBucket) {
                run.add(to)
            } else {
                flush()
                run = mutableListOf(from, to)
                runBucket = bucket
            }
        }
        flush()
    }
    return result
}

private fun speedKmhFor(from: TrackPoint, to: TrackPoint): Double {
    val reported = to.speedMetersPerSecond?.takeIf { it >= 0f }?.toDouble()
    if (reported != null) return reported * 3.6
    val dtSeconds = (to.timestampMs - from.timestampMs) / 1000.0
    if (dtSeconds <= 0.0) return 0.0
    return Geodesic.distanceMeters(from.geoPoint, to.geoPoint) / dtSeconds * 3.6
}

private fun bucketColor(bucket: Int, bucketCount: Int): Color {
    val palette = listOf(
        Color(0xFF2E7D32),
        Color(0xFF9CCC65),
        Color(0xFFFFC107),
        Color(0xFFF57C00),
        Color(0xFFD32F2F),
    )
    if (bucketCount <= palette.size) {
        val index = if (bucketCount <= 1) {
            0
        } else {
            ((bucket.toFloat() / (bucketCount - 1)) * (palette.size - 1)).roundToInt()
        }
        return palette[index.coerceIn(0, palette.lastIndex)]
    }
    val fraction = if (bucketCount <= 1) 0f else bucket.toFloat() / (bucketCount - 1)
    return Color.hsv(120f * (1f - fraction), 0.75f, 0.8f)
}
