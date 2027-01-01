package com.shennarwp.wheel.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.ui.MapPicture
import com.shennarwp.wheel.ui.PICTURE_MAP_SIDE
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.MapCamera
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.tripPicture
import com.shennarwp.wheel.ui.tripTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** How long the map for the picture of a trip may take. */
private const val MAP_PATIENCE_MS = 12_000L

/** The picture of a trip as others will see it, and a key to share it. */
@Composable
internal fun SharedPicture(trip: Trip, onShare: (Bitmap) -> Unit) {
    val context = LocalContext.current
    var map by remember(trip) { mutableStateOf<MapPicture?>(null) }
    // Without a connection, the picture has the route alone.
    var isMapMissing by remember(trip) { mutableStateOf(trip.allPoints.isEmpty()) }
    LaunchedEffect(trip) {
        delay(MAP_PATIENCE_MS)
        if (map == null) isMapMissing = true
    }
    val picture by produceState<Bitmap?>(null, trip, map, isMapMissing) {
        if (map == null && !isMapMissing) return@produceState
        value = withContext(Dispatchers.Default) { runCatching { tripPicture(context, trip, map) }.getOrNull() }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(12.dp)
        Box(Modifier.size(240.dp, 356.dp), Alignment.Center) {
            if (map == null && !isMapMissing) {
                Box(Modifier.matchParentSize().clip(shape)) { MapCamera(trip.allPoints.map { it.geoPoint }, PICTURE_MAP_SIDE) { map = it } }
            }
            // Covers the map while its picture is taken.
            Box(Modifier.matchParentSize().background(if (ClusterStyle.isModern) WheelColors.Background else WheelColors.Panel))
            picture?.let { Image(it.asImageBitmap(), "Picture of the trip", Modifier.clip(shape).border(1.dp, WheelColors.Divider, shape)) } ?: Caption("Loading the map")
        }
        val note = when {
            map != null -> "The map shows where the trip starts and ends."
            isMapMissing -> "The map could not be loaded."
            else -> ""
        }
        Caption(note, Modifier.padding(top = 8.dp))
    }
    Spacer(Modifier.height(12.dp))
    KeyTray(Modifier.fillMaxWidth()) {
        LabelKey("Share picture", { picture?.let(onShare) }, Modifier.weight(1f), WheelIcons.Share, KeyTone.Primary, enabled = picture != null)
    }
}

/** Marks a trip, to find it again under "Starred" in the list of all trips. */
@Composable
internal fun StarToggle(isStarred: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .toggleable(isStarred, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 20.dp), role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = "Star" },
        contentAlignment = Alignment.Center,
    ) { Star(isStarred) }
}

@Composable
internal fun Star(isStarred: Boolean, modifier: Modifier = Modifier) = Icon(
    if (isStarred) WheelIcons.StarFilled else WheelIcons.Star,
    contentDescription = if (isStarred) "Starred" else null,
    modifier.size(22.dp),
    if (isStarred) WheelColors.Accent else WheelColors.Muted,
)

@Composable
internal fun EditTripSheet(
    trip: Trip,
    vehicles: List<Vehicle>,
    onSave: (Trip) -> Unit,
    onDismiss: () -> Unit,
) {
    // The lookup may name the trip while this is open.
    val titleBefore = rememberSaveable { trip.title }
    var title by rememberSaveable { mutableStateOf(trip.title) }
    var notes by rememberSaveable { mutableStateOf(trip.notes) }
    var tags by rememberSaveable { mutableStateOf(trip.tags.joinToString(", ")) }
    var vehicleId by rememberSaveable { mutableStateOf(trip.vehicleId) }
    WheelSheet("Edit trip", onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WheelTextField("Title", title, { title = it }, placeholder = tripTitle(trip.copy(title = "")))
            WheelTextField("Notes", notes, { notes = it }, placeholder = "Add a note", singleLine = false)
            WheelTextField("Tags, separated by commas", tags, { tags = it })
            Column {
                Caption("Vehicle", Modifier.padding(bottom = 6.dp))
                VehicleKeys(vehicles, vehicleId, onSelect = { vehicleId = it })
            }
        }
        Spacer(Modifier.height(20.dp))
        CancelAndSaveKeys(
            saveLabel = "Save trip",
            onCancel = onDismiss,
            onSave = {
                onSave(
                    trip.copy(
                        title = if (title == titleBefore) trip.title else title.trim(),
                        notes = notes.trim(),
                        tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        vehicleId = vehicleId,
                    ),
                )
            },
        )
    }
}

/** Vehicle choice as keys, two to a row so names stay readable. */
@Composable
internal fun VehicleKeys(
    vehicles: List<Vehicle>,
    selected: String?,
    noneLabel: String = "None",
    onSelect: (String?) -> Unit,
) {
    val options = listOf<Pair<String?, String>>(null to noneLabel) + vehicles.map { it.id to formatVehicleName(it) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(2).forEach { SelectorKeys(it, selected, onSelect) }
    }
}
