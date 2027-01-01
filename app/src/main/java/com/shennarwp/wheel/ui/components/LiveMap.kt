package com.shennarwp.wheel.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onClick
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.recording.LiveTrack
import com.shennarwp.wheel.core.recording.LiveZoom
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import kotlinx.coroutines.flow.first

/** The stretches of a running recording. Only the one that still grows is sent to the map again for a new point. */
@Composable
@GoogleMapComposable
private fun LiveLines(track: LiveTrack, width: Float) {
    // The outline is opaque, so that it does not show where stretches overlap, and lies below all of them.
    val outline = when {
        ClusterStyle.isW206 -> Color(0xFF124085) to 2.4f
        ClusterStyle.isW220 -> Color(0xFF14181A) to 1.6f
        else -> null
    }
    track.segments.forEachIndexed { segment, stretches ->
        stretches.forEachIndexed { index, points ->
            key(segment, index) {
                if (outline != null) RouteLine(points, outline.first, width * outline.second)
                RouteLine(points, WheelColors.Route, width, zIndex = 1f)
            }
        }
    }
}

/**
 * The route so far. The camera follows the car until the map is dragged; the centre key resumes following. A tilted map turns with the car.
 * With a [bar], the keys are side by side below it instead of on the map. A small window has no room for them, so it has none without [hasKeys].
 */
@Composable
fun LiveMap(
    track: LiveTrack,
    modifier: Modifier = Modifier,
    keysModifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(),
    hasKeys: Boolean = true,
    bar: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    var following by rememberSaveable { mutableStateOf(true) }
    val first = track.first?.let { LatLng(it.lat, it.lng) }
    val position = track.latest?.let { LatLng(it.lat, it.lng) }

    if (first == null || position == null) {
        Column(modifier) {
            Box(Modifier.weight(1f).fillMaxWidth().background(WheelColors.Tile), contentAlignment = Alignment.Center) { Caption("Waiting for GPS") }
            bar?.invoke()
        }
        return
    }

    val isTilted = MapTilt.isOn(context)
    val camera = rememberCameraPositionState { this.position = CameraPosition.fromLatLngZoom(position, 15f) }
    val chase = remember(camera) { ChaseCamera(camera) }
    val car = remember { LiveCar(track, position) }
    LaunchedEffect(track, isTilted) { car.drive(track, position, glides = isTilted) }
    val mapHeight = remember { mutableFloatStateOf(0f) }
    // From higher up, a small window shows as much of the road.
    LaunchedEffect(chase) { chase.run(context, { mapHeight.floatValue }) { if (hasKeys) car.view else car.view.copy(zoom = car.view.zoom - 0.8f) } }
    LaunchedEffect(isTilted, following) { if (isTilted && following) chase.start() else chase.stop() }
    LaunchedEffect(camera.isMoving) {
        if (camera.isMoving && camera.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE) following = false
    }
    LaunchedEffect(position, following, isTilted) {
        if (following && !isTilted) camera.flatten(context, position)
    }
    val touches = Modifier.mapTouches(chase, { chase.isTouched = it }) { following = false }
    val onTilt = { isOn: Boolean ->
        MapTilt.choose(context, isOn)
        following = true
    }

    val onTap = LocalMapSpace.current?.onTap

    val map = @Composable { mapModifier: Modifier ->
        DarkMap(camera, mapModifier.freeHeight(mapHeight, padding).then(touches), padding) {
            LiveLines(if (isTilted) car.passed else track, width = 16f)
            if (isTilted) NewestLine(car, width = 16f)
            StartMarker(first, onTap)
            // Only the marker is drawn again for each step of the car.
            if (isTilted) CarMarker({ car.position }, onTap) { chase.heading.takeIf { chase.isOn } ?: car.heading } else CarMarker({ position }, onTap) { track.bearingDegrees ?: 0f }
        }
    }
    if (bar != null) {
        Column(modifier) {
            map(Modifier.weight(1f).fillMaxWidth().clip(FrameScreenShape))
            bar()
            MapKeyRow(camera, onCentre = { following = true }, chase, onTilt)
        }
        return
    }
    Box(modifier) {
        map(Modifier.matchParentSize())
        if (hasKeys) MapKeys(
            camera,
            WheelIcons.Gps,
            "Centre on my position",
            onCentre = { following = true },
            keysModifier.align(Alignment.BottomEnd),
            chase = chase,
            onTilt = onTilt,
        )
    }
}

/** The car on a tilted map. It glides from one point of the [passed] track to the next, since a jump every second would shake the map. */
private class LiveCar(track: LiveTrack, start: LatLng) {
    private var newest = track

    /** The track without the piece that the car drives on now. */
    var passed by mutableStateOf(track)
        private set
    var position by mutableStateOf(start)
        private set
    var heading by mutableFloatStateOf(track.bearingDegrees ?: 0f)
        private set
    private val liveZoom = LiveZoom()
    private var zoom by mutableFloatStateOf(LiveZoom.zoomAt((track.latest?.speedMetersPerSecond ?: 0f) * 3.6))

    val view get() = ChaseView(position, heading, zoom, turnSeconds = 0.5f, zoomSeconds = 1.2f)

    suspend fun drive(track: LiveTrack, to: LatLng, glides: Boolean) {
        val before = newest
        newest = track
        val point = track.latest ?: return
        val from = position
        val meters = Geodesic.distanceMeters(from.latitude, from.longitude, to.latitude, to.longitude)
        // The direction of a car that stands is noise.
        val speed = point.speedMetersPerSecond ?: 0f
        zoom = liveZoom.update(speed * 3.6, point.timestampMs)
        if (speed >= 1.4f) {
            val course = point.bearingDegrees
            if (course != null) heading = course else if (meters >= 5.0) heading = Geodesic.bearingDegrees(GeoPoint(from.latitude, from.longitude), point.geoPoint)
        }
        val millis = point.timestampMs - (before.latest?.timestampMs ?: point.timestampMs)
        if (glides && millis > 0 && meters < 300.0 && before.segments.size == track.segments.size) {
            passed = before
            animate(0f, 1f, animationSpec = tween(millis.coerceAtMost(1_500L).toInt(), easing = LinearEasing)) { part, _ -> position = between(from, to, part) }
        }
        position = to
        passed = track
    }
}

/** The piece of the track between its last point and the car. */
@Composable
@GoogleMapComposable
private fun NewestLine(car: LiveCar, width: Float) {
    val from = car.passed.latest ?: return
    val to = car.position
    Polyline(
        points = listOf(LatLng(from.lat, from.lng), to),
        color = WheelColors.Route,
        width = width,
        startCap = RoundCap(),
        endCap = RoundCap(),
        zIndex = 1f,
    )
}

@Composable
@GoogleMapComposable
private fun CarMarker(position: () -> LatLng, onClick: (() -> Unit)?, heading: () -> Float) {
    MarkerComposable(
        state = rememberUpdatedMarkerState(position()),
        anchor = Offset(0.5f, 0.5f),
        rotation = heading(),
        flat = true,
        title = "Your position",
        onClick = markerClick(onClick),
        zIndex = 1f,
    ) {
        PositionArrow()
    }
}
