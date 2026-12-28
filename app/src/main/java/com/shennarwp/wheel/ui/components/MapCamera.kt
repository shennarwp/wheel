package com.shennarwp.wheel.ui.components

import android.content.Context
import android.graphics.Point
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.ui.MapPicture

/**
 * Takes a picture of the map around [points], [side] pixels wide and high. The map has to be on the screen for that, but takes
 * no space and can be covered. Without a connection, [onPicture] is never called.
 */
@Composable
internal fun MapCamera(points: List<GeoPoint>, side: Int, onPicture: (MapPicture) -> Unit) {
    val currentOnPicture by rememberUpdatedState(onPicture)
    AndroidView(
        factory = { context -> CameraView(context).apply { photograph(points, side) { currentOnPicture(it) } } },
        modifier = Modifier.layout { measurable, _ ->
            val content = measurable.measure(Constraints.fixed(side, side))
            layout(0, 0) { content.place(0, 0) }
        },
        onRelease = { it.release() },
    )
}

private class CameraView(context: Context) : MapView(context) {
    private var isTakingPicture = false
    private var isReleased = false

    init {
        onCreate(Bundle())
        onStart()
        onResume()
    }

    fun photograph(points: List<GeoPoint>, side: Int, onPicture: (MapPicture) -> Unit) = getMapAsync { map ->
        if (isReleased) return@getMapAsync
        map.setMapStyle(MapStyleOptions(detailedMapStyle()))
        map.uiSettings.setAllGesturesEnabled(false)
        // Keeps the logo of Google, which has to stay visible, out of the round corner.
        map.setPadding(24, 0, 0, 12)
        val bounds = LatLngBounds.builder().apply { points.forEach { include(LatLng(it.lat, it.lng)) } }.build()
        // Closer than this, a short trip would only show a parking space.
        map.setMaxZoomPreference(17f)
        // The space around the route has room for the pin with the maximum speed.
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, side, side, side / 7))
        // The names on the map appear a moment after the rest.
        map.setOnMapLoadedCallback { postDelayed({ takePicture(map, side, onPicture) }, 800) }
    }

    private fun takePicture(map: GoogleMap, side: Int, onPicture: (MapPicture) -> Unit) {
        if (isReleased) return
        val topLeft = map.projection.fromScreenLocation(Point(0, 0))
        val bottomRight = map.projection.fromScreenLocation(Point(side, side))
        isTakingPicture = true
        map.snapshot { bitmap ->
            isTakingPicture = false
            if (isReleased) {
                Handler(Looper.getMainLooper()).post { close() }
            } else if (bitmap != null) {
                onPicture(MapPicture(bitmap, GeoPoint(topLeft.latitude, topLeft.longitude), GeoPoint(bottomRight.latitude, bottomRight.longitude)))
            }
        }
    }

    /** Some versions of Google Maps crash the app if the map stops while its picture is being taken, so the picture comes first. */
    fun release() {
        isReleased = true
        if (!isTakingPicture) close()
    }

    private fun close() {
        onPause()
        onStop()
        onDestroy()
    }
}
