package com.shennarwp.wheel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.FuelOffer
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.PriceLevel
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.math.cos
import kotlinx.coroutines.launch

/** A map to move under a pin in its middle. The circle around the pin is what belongs to the place. */
@Composable
fun PlaceMap(camera: CameraPositionState, radiusMeters: Int, onCentre: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.semantics { contentDescription = "Map. Move it until the pin is on the place." }) {
        DarkMap(camera, Modifier.matchParentSize()) {
            Circle(
                center = camera.position.target,
                radius = radiusMeters.toDouble(),
                fillColor = WheelColors.Accent.copy(alpha = 0.2f),
                strokeColor = WheelColors.Accent,
                strokeWidth = 4f,
            )
        }
        Box(Modifier.matchParentSize().padding(LocalMapSpace.current?.free ?: PaddingValues()), Alignment.Center) {
            Canvas(Modifier.size(1.dp)) { drawPin(center, 1.3f) }
        }
        MapKeys(
            camera,
            WheelIcons.Gps,
            "Centre on my position",
            onCentre,
            Modifier.padding(end = 16.dp, bottom = 16.dp).align(Alignment.BottomEnd),
        )
    }
}

/** The parked [car] and the [position] of the user, if it is known. A key shows both again. */
@Composable
internal fun ParkedMap(car: GeoPoint, position: GeoPoint?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val parked = LatLng(car.lat, car.lng)
    val here = position?.let { LatLng(it.lat, it.lng) }
    val camera = rememberCameraPositionState { this.position = CameraPosition.fromLatLngZoom(parked, 17f) }
    var wasMoved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(camera.isMoving) {
        if (camera.isMoving && camera.cameraMoveStartedReason != CameraMoveStartedReason.DEVELOPER_ANIMATION) wasMoved = true
    }
    suspend fun showBoth() = camera.animateTo(context) {
        // Around two points close to each other, the map would show little more than a lawn.
        if (position == null || Geodesic.distanceMeters(car, position) < 60.0) {
            CameraUpdateFactory.newLatLngZoom(parked, 18f)
        } else {
            CameraUpdateFactory.newLatLngBounds(LatLngBounds.builder().include(parked).include(here!!).build(), 150)
        }
    }
    LaunchedEffect(position != null) { if (position != null && !wasMoved) showBoth() }
    Box(modifier.semantics { contentDescription = "Map of the parked car" }) {
        DarkMap(camera, Modifier.matchParentSize()) {
            if (here != null) {
                MarkerComposable(state = rememberUpdatedMarkerState(here), anchor = Offset(0.5f, 0.5f), title = "Your position") { PositionDot() }
            }
            MarkerComposable(state = rememberUpdatedMarkerState(parked), anchor = Offset(0.5f, 1f), title = "Parked car", zIndex = 1f) { ParkingPin() }
        }
        MapKeys(
            camera,
            WheelIcons.Gps,
            "Show the car and my position",
            onCentre = { scope.launch { showBoth() } },
            Modifier.padding(end = 16.dp, bottom = 16.dp).align(Alignment.BottomEnd),
        )
    }
}

/** The prices around the [centre]. The [position] of the user can be somewhere else. A key shows the whole area again. */
@Composable
internal fun FuelMap(centre: GeoPoint, position: GeoPoint?, radiusKm: Int, offers: List<FuelOffer>, onOpen: (FuelOffer) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val area = remember(centre, radiusKm) {
        val north = radiusKm / 111.2
        val east = north / cos(Math.toRadians(centre.lat))
        LatLngBounds(LatLng(centre.lat - north, centre.lng - east), LatLng(centre.lat + north, centre.lng + east))
    }
    val camera = rememberCameraPositionState { this.position = CameraPosition.fromLatLngZoom(LatLng(centre.lat, centre.lng), 11f) }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    suspend fun showArea() = camera.animateTo(context) { CameraUpdateFactory.newLatLngBounds(area, 0) }
    LaunchedEffect(area) {
        // After a rotation, the map stays where it was.
        if (shown == area.toString()) return@LaunchedEffect
        camera.openWith(context, { CameraUpdateFactory.newLatLngBounds(area, 0) }) { showArea() }
        shown = area.toString()
    }
    Box(modifier.semantics { contentDescription = "Map of the fuel prices" }) {
        DarkMap(camera, Modifier.matchParentSize()) {
            if (position != null) {
                MarkerComposable(
                    state = rememberUpdatedMarkerState(LatLng(position.lat, position.lng)),
                    anchor = Offset(0.5f, 0.5f),
                    title = "Your position",
                ) { PositionDot() }
            }
            offers.forEach { offer ->
                key(offer.station.id) {
                    val point = offer.station.point
                    MarkerComposable(
                        offer,
                        state = rememberUpdatedMarkerState(LatLng(point.lat, point.lng)),
                        anchor = Offset(0.5f, 1f),
                        // Where they overlap, the best one is on top.
                        zIndex = when (offer.level) {
                            PriceLevel.LOWEST -> 4f
                            PriceLevel.NORMAL -> 3f
                            PriceLevel.HIGH -> 2f
                            null -> 1f
                        },
                        onClick = {
                            onOpen(offer)
                            true
                        },
                    ) { PricePin(offer) }
                }
            }
        }
        MapKeys(
            camera,
            WheelIcons.Gps,
            "Show the whole area",
            onCentre = { scope.launch { showArea() } },
            Modifier.padding(end = 16.dp, bottom = 16.dp).align(Alignment.BottomEnd),
        )
    }
}

/** A pin with the brand and the price. Its edge is green for the lowest price, and grey if the station is closed. */
@Composable
private fun PricePin(offer: FuelOffer) {
    if (ClusterStyle.isOneUi) {
        PricePill(offer)
        return
    }
    val color = when (offer.level) {
        PriceLevel.LOWEST -> WheelColors.Green
        PriceLevel.NORMAL -> WheelColors.WellBorder
        PriceLevel.HIGH -> WheelColors.Warning
        null -> WheelColors.Divider
    }
    val isClosed = offer.level == null
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.background(WheelColors.Panel, PinShape).border(2.dp, color, PinShape).padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val name = offer.station.name
            if (name.isNotEmpty()) {
                Text(name, Modifier.widthIn(max = 72.dp), style = WheelType.Lamp, color = WheelColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                String.format(Locale.ROOT, "%.3f", offer.price.perLiter),
                style = WheelType.Lamp.copy(fontWeight = FontWeight.Bold, textDecoration = if (isClosed) TextDecoration.LineThrough else null),
                color = if (isClosed) WheelColors.Muted else WheelColors.Ink,
                maxLines = 1,
            )
        }
        PinTip(color)
    }
}

private val PinShape = RoundedCornerShape(10.dp)

/** The price alone, in blue where it is the lowest. */
@Composable
private fun PricePill(offer: FuelOffer) {
    val isLowest = offer.level == PriceLevel.LOWEST
    val face = if (isLowest) ModernColors.Filled else OneUiColors.Floating
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            String.format(Locale.ROOT, "%.3f", offer.price.perLiter),
            Modifier.background(face, CircleShape).border(1.dp, if (isLowest) face else WheelColors.WellBorder, CircleShape).padding(horizontal = 11.dp, vertical = 5.dp),
            style = WheelType.Caption.copy(fontWeight = FontWeight.Bold, textDecoration = if (offer.level == null) TextDecoration.LineThrough else null),
            color = if (offer.level == null) WheelColors.Muted else Color.White,
            maxLines = 1,
        )
        PinTip(if (isLowest) face else WheelColors.WellBorder)
    }
}

fun placeCamera(point: GeoPoint): CameraPosition = CameraPosition.fromLatLngZoom(LatLng(point.lat, point.lng), 17f)
