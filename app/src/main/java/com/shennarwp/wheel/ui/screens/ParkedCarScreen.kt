package com.shennarwp.wheel.ui.screens

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationListenerCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.ParkedCar
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.ParkedMap
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.VehiclePhoto
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.formatAgo
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatMoment
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.io.File
import kotlinx.coroutines.delay

/** The parked [car], with the vehicle and its photo if the trip had one. */
internal data class ParkedVehicle(val car: ParkedCar, val vehicle: Vehicle? = null, val photo: File? = null)

/** Where the last trip ended, and the way there. */
@Composable
fun ParkedCarScreen(repository: WheelRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val status by RecordingController.status.collectAsStateWithLifecycle()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var parked by remember { mutableStateOf<ParkedVehicle?>(null) }
    LaunchedEffect(repository, dataVersion, status.isRecording) {
        // While driving, the car is not parked. Its trip can also be deleted.
        val car = if (status.isRecording) null else runCatching { repository.parkedCar() }.getOrNull()
        if (car == null) {
            onBack()
            return@LaunchedEffect
        }
        val vehicle = car.vehicleId?.let { id -> repository.listVehicles().firstOrNull { it.id == id } }
        parked = ParkedVehicle(car, vehicle, vehicle?.let { repository.vehiclePhoto(it.id) })
    }
    val permissions = rememberPermissionRequests()
    val canLocate = PermissionLamp.Location !in permissions.missing
    ParkedCarContent(
        parked = parked ?: return,
        position = rememberPosition(canLocate),
        canLocate = canLocate,
        onAllowLocation = { permissions.request(PermissionLamp.Location) },
        onWalk = { showWay(context, it, "walking") },
        onBack = onBack,
    )
}

@Composable
internal fun ParkedCarContent(parked: ParkedVehicle, position: GeoPoint?, canLocate: Boolean, onAllowLocation: () -> Unit, onWalk: (GeoPoint) -> Unit, onBack: () -> Unit) {
    val car = parked.car
    val now by produceState(System.currentTimeMillis(), car) {
        while (true) {
            value = System.currentTimeMillis()
            delay(30_000)
        }
    }
    ExpandedMap(
        title = "Parked car",
        onBack = onBack,
        map = { ParkedMap(car.point, position, it) },
        controls = {
            Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    val name = parked.vehicle?.let(::formatVehicleName)
                    if (name != null) VehiclePhoto(parked.photo, "Photo of $name", Modifier.size(96.dp, 64.dp).clip(RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f)) {
                        val place = car.place ?: "Unknown address"
                        Text(name ?: place, style = WheelType.BodyBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (name != null) Text(place, style = WheelType.Row, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Caption(formatMoment(car.sinceUtcMs))
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    LabeledFigure("Parked", formatAgo(car.sinceUtcMs, now), Modifier.weight(1f))
                    LabeledFigure("Distance", position?.let { formatDistance(Geodesic.distanceMeters(it, car.point)) } ?: "–", Modifier.weight(1f))
                }
                if (!canLocate) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Caption("Allow Wheel to use your location to see where you are.", Modifier.weight(1f))
                        SmallKey("Allow", onAllowLocation)
                    }
                }
                KeyTray(Modifier.edgeToEdge().fillMaxWidth()) {
                    LabelKey("Navigate", { onWalk(car.point) }, Modifier.weight(1f), WheelIcons.Navigation, KeyTone.Primary, height = 52.dp)
                }
            }
        },
    )
}

/** Where the phone is, followed for as long as the page is visible. */
@Composable
private fun rememberPosition(canLocate: Boolean): GeoPoint? {
    val context = LocalContext.current
    var latest by remember { mutableStateOf<Location?>(null) }
    LifecycleStartEffect(context, canLocate) {
        val listener = LocationListenerCompat { if (isBetter(it, latest)) latest = it }
        val manager = context.getSystemService(LocationManager::class.java)
        if (manager != null) requestPosition(manager, listener)
        onStopOrDispose { manager?.removeUpdates(listener) }
    }
    val first = remember(canLocate) { lastKnownPosition(context) }
    return latest?.let { GeoPoint(it.latitude, it.longitude) } ?: first
}

@SuppressLint("MissingPermission")
private fun requestPosition(manager: LocationManager, listener: LocationListenerCompat) {
    val fused = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null
    val known = manager.allProviders
    val providers = if (fused in known) listOfNotNull(fused) else listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { it in known }
    providers.forEach {
        try {
            manager.requestLocationUpdates(it, 2_000L, 0f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
            // Without the permission, or with the approximate one only.
        }
    }
}

/** Keeps a rough position from the network from replacing a recent one from GPS. */
internal fun isBetter(new: Location, current: Location?): Boolean =
    current == null || new.accuracy <= current.accuracy * 1.5f || new.elapsedRealtimeNanos - current.elapsedRealtimeNanos > 10_000_000_000L

/** Shows the way to [point] in Google Maps, or in the browser on a phone without it. The [mode] is "walking" or "driving". */
internal fun showWay(context: Context, point: GeoPoint, mode: String) {
    val uri = "https://www.google.com/maps/dir/?api=1&destination=${point.lat},${point.lng}&travelmode=$mode".toUri()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can show the way", Toast.LENGTH_LONG).show()
    }
}
