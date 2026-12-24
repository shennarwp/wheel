package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.maps.android.compose.rememberCameraPositionState
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.PlaceMap
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.placeCamera
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
fun PlacesScreen(repository: WheelRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val places by produceState<List<NamedPlace>?>(null, repository, dataVersion) { value = repository.loadSettings().places }
    var editing by remember { mutableStateOf<NamedPlace?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    PlacesContent(
        places = places ?: return,
        error = error,
        onAdd = { scope.launch { editing = newPlace(lastKnownPosition(context) ?: repository.lastTripEnd() ?: Frankfurt) } },
        onOpen = { editing = it },
        onBack = onBack,
    )
    editing?.let { place ->
        fun change(action: suspend () -> Unit) {
            editing = null
            scope.launch { error = runCatching { action() }.exceptionOrNull()?.let { "Could not save the place: ${it.message}" } }
        }
        PlaceEditor(
            place = place,
            onSave = { change { repository.savePlace(it) } },
            onDelete = { change { repository.deletePlace(place.id) } },
            onDismiss = { editing = null },
        )
    }
}

internal fun newPlace(point: GeoPoint) = NamedPlace(UUID.randomUUID().toString(), "", point)

/** Where the map starts without any trip or position. */
private val Frankfurt = GeoPoint(50.1109, 8.6821)

@Composable
internal fun PlacesContent(
    places: List<NamedPlace>,
    error: String?,
    onAdd: () -> Unit,
    onOpen: (NamedPlace) -> Unit,
    onBack: () -> Unit,
) {
    WheelPage(
        header = { BackHeader("Named places", onBack) },
        footer = {
            KeyTray(Modifier.edgeToEdge().fillMaxWidth()) {
                LabelKey("Add a place", onAdd, Modifier.weight(1f), WheelIcons.Plus, height = 52.dp)
            }
        },
    ) {
        Caption(
            "Trips that start or end here are named after the place, such as “Home → Work”. You can also add one from a trip, under Details.",
            Modifier.padding(top = 12.dp, bottom = 10.dp),
        )
        error?.let { Caption(it, Modifier.padding(bottom = 10.dp), WheelColors.RedInk) }
        if (places.isEmpty()) return@WheelPage
        val sorted = places.sortedBy { it.name.lowercase() }
        Group {
            sorted.forEachIndexed { index, place ->
                LinkRow(
                    place.name,
                    "Within ${place.radiusMeters} m",
                    { onOpen(place) },
                    divider = index < sorted.lastIndex,
                    icon = WheelIcons.Pin,
                )
            }
        }
    }
}

/** Names a place and puts it on the map. A [place] without a name is a new one. */
@Composable
internal fun PlaceEditor(place: NamedPlace, onSave: (NamedPlace) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val isNew = place.name.isBlank()
    var name by rememberSaveable { mutableStateOf(place.name) }
    var radius by rememberSaveable { mutableStateOf(place.radiusMeters) }
    val camera = rememberCameraPositionState { position = placeCamera(place.point) }
    FullScreenDialog(onDismiss) {
        ExpandedMap(
            title = if (isNew) "Add a place" else "Edit place",
            onBack = onDismiss,
            trailing = if (isNew) {
                null
            } else {
                { IconKeyTray { IconKey(WheelIcons.Trash, "Delete place", onDelete, contentColor = WheelColors.RedInk) } }
            },
            map = { modifier ->
                PlaceMap(
                    camera,
                    radius,
                    onCentre = { camera.position = placeCamera(lastKnownPosition(context) ?: place.point) },
                    modifier,
                )
            },
            controls = {
                Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
                    WheelTextField("Name", name, { name = it }, placeholder = "Home")
                    Column {
                        Caption("Trips count within", Modifier.padding(bottom = 6.dp))
                        SelectorKeys(RADII.map { it to "$it m" }, radius, { radius = it }, Modifier.fillMaxWidth(), height = 48.dp)
                    }
                    CancelAndSaveKeys(
                        saveLabel = "Save place",
                        onCancel = onDismiss,
                        onSave = {
                            val target = camera.position.target
                            // The camera rounds a little, which shouldn't move a place that stays where it is.
                            val moved = camera.position != placeCamera(place.point)
                            onSave(
                                place.copy(
                                    name = name.trim(),
                                    point = if (moved) GeoPoint(target.latitude, target.longitude) else place.point,
                                    radiusMeters = radius,
                                ),
                            )
                        },
                        enabled = name.isNotBlank(),
                        height = 52.dp,
                    )
                }
            },
        )
    }
}

private val RADII = listOf(50, 100, 200)
