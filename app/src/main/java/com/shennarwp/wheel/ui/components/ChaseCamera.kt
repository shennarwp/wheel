package com.shennarwp.wheel.ui.components

import android.animation.ValueAnimator
import android.content.Context
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.edit
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** Whether maps that follow the car are tilted and turn with it, as on a navigation device. Each device keeps its own choice. */
internal object MapTilt {
    private const val TILTED = "tilted"
    private var chosen by mutableStateOf<Boolean?>(null)

    fun isOn(context: Context): Boolean = chosen ?: preferences(context).getBoolean(TILTED, true)

    fun choose(context: Context, isOn: Boolean) {
        chosen = isOn
        preferences(context).edit { putBoolean(TILTED, isOn) }
    }

    private fun preferences(context: Context) = context.getSharedPreferences("map-view", Context.MODE_PRIVATE)
}

/** What a [ChaseCamera] looks at. Without a [heading], it keeps the last one. A turn takes about twice the [turnSeconds], and a new [zoom] twice the [zoomSeconds]. */
internal data class ChaseView(val position: LatLng, val heading: Float?, val zoom: Float, val turnSeconds: Float, val zoomSeconds: Float = 0.4f)

/** A tilted camera behind the car, which looks ahead in its direction. */
internal class ChaseCamera(private val camera: CameraPositionState) {
    var isOn by mutableStateOf(false)
        private set

    /** The direction that is up on the map. */
    var heading by mutableFloatStateOf(0f)
        private set

    /** What the keys have added to the zoom. */
    private var addedZoom by mutableFloatStateOf(0f)

    /** Fingers on the map would lose it to the next step of the camera. */
    var isTouched by mutableStateOf(false)

    fun start() {
        isOn = true
    }

    fun stop() {
        isOn = false
    }

    fun zoomBy(steps: Float) {
        addedZoom = (addedZoom + steps).coerceIn(-5f, 4f)
    }

    /** Goes on after the map was dragged, with the zoom that it has now. */
    fun resume(view: ChaseView) {
        addedZoom = (camera.position.zoom - view.zoom).coerceIn(-5f, 4f)
        isOn = true
    }

    /** Moves the camera while it [isOn]. [height] is that of the free part of the map in dp. */
    suspend fun run(context: Context, height: () -> Float, view: () -> ChaseView?) {
        if (MapsInitializer.initialize(context) != ConnectionResult.SUCCESS) return
        snapshotFlow { isOn }.collectLatest { if (it) chase(height, view) }
    }

    private suspend fun chase(height: () -> Float, view: () -> ChaseView?) {
        val opening = if (ValueAnimator.areAnimatorsEnabled()) 0f else 1f
        // The camera flies from here to its place behind the car.
        var from = camera.position
        var flown = opening
        var car: LatLng? = null
        var zoom = 0f
        var added = 0f
        var aim: Float? = null
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            // Half of the frames are smooth enough and spare the battery.
            if (last != 0L && now - last < STEP_NANOS) continue
            val seconds = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
            if (isTouched) {
                from = camera.position
                flown = opening
                continue
            }
            val seen = Seen(view(), addedZoom, height())
            val target = seen.view
            if (target != null) {
                aim = target.heading ?: aim ?: from.bearing
                val before = car
                if (before == null) {
                    car = target.position
                    zoom = target.zoom
                    added = seen.addedZoom
                    heading = aim
                } else {
                    car = between(before, target.position, nearing(seconds, 0.12f))
                    zoom += (target.zoom - zoom) * nearing(seconds, target.zoomSeconds)
                    // The keys act at once.
                    added += (seen.addedZoom - added) * nearing(seconds, 0.2f)
                    heading = Geodesic.normalDegrees(heading + Geodesic.turnDegrees(heading, aim) * nearing(seconds, target.turnSeconds))
                }
                flown = (flown + seconds / FLIGHT_SECONDS).coerceAtMost(1f)
                camera.move(CameraUpdateFactory.newCameraPosition(blend(from, behind(car, (zoom + added).coerceIn(10f, 20f), seen.height), flown * flown * (3f - 2f * flown))))
                val isThere = Geodesic.distanceMeters(car.latitude, car.longitude, target.position.latitude, target.position.longitude) < 0.3 &&
                    abs(Geodesic.turnDegrees(heading, aim)) < 0.2f && abs(zoom - target.zoom) + abs(added - seen.addedZoom) < 0.005f
                if (flown < 1f || !isThere) continue
            }
            // Nothing moves, so there is nothing to draw until something changes.
            snapshotFlow { Seen(view(), addedZoom, height()) to isTouched }.first { it.first != seen || it.second }
            last = 0L
        }
    }

    private data class Seen(val view: ChaseView?, val addedZoom: Float, val height: Float)

    /** The camera for a [car] in the lower part of the map, so that more of the road ahead is visible. */
    private fun behind(car: LatLng, zoom: Float, height: Float): CameraPosition {
        // The map allows less from further away.
        val tilt = if (zoom >= 15.5f) TILT else if (zoom >= 14f) 45f else 30f
        val metersPerDp = 156_543.0 * cos(Math.toRadians(car.latitude)) / 2.0.pow(zoom.toDouble())
        val middle = Geodesic.pointAt(GeoPoint(car.latitude, car.longitude), heading, height * 0.3 * tilt / TILT * metersPerDp)
        return CameraPosition(LatLng(middle.lat, middle.lng), zoom, tilt, heading)
    }

    private fun blend(from: CameraPosition, to: CameraPosition, part: Float) = CameraPosition(
        between(from.target, to.target, part),
        from.zoom + (to.zoom - from.zoom) * part,
        from.tilt + (to.tilt - from.tilt) * part,
        Geodesic.normalDegrees(from.bearing + Geodesic.turnDegrees(from.bearing, to.bearing) * part),
    )

    /** How much of the way is done after some [seconds] if it slows down towards its end. */
    private fun nearing(seconds: Float, pace: Float) = 1f - exp(-seconds / pace)

    private companion object {
        const val TILT = 55f
        const val FLIGHT_SECONDS = 1.1f
        const val STEP_NANOS = 30_000_000L
    }
}

internal fun between(from: LatLng, to: LatLng, part: Float) =
    LatLng(from.latitude + (to.latitude - from.latitude) * part, from.longitude + (to.longitude - from.longitude) * part)

/** Notices fingers on a map, and when they move it. */
internal fun Modifier.mapTouches(key: Any, onTouch: (Boolean) -> Unit, onDrag: () -> Unit): Modifier = pointerInput(key) {
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onTouch(true)
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1 || event.changes.any { (it.position - first.position).getDistance() > viewConfiguration.touchSlop }) onDrag()
            } while (event.changes.any { it.pressed })
        } finally {
            onTouch(false)
        }
    }
}
