package com.shennarwp.wheel.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DeleteDialog
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SmallKeyText
import com.shennarwp.wheel.ui.components.StackedKey
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.formatTripMonth
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.tripTitle
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun AllTripsScreen(
    repository: WheelRepository,
    vehicleId: String?,
    onOpenTrip: (String) -> Unit,
    onRestore: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var trips by remember { mutableStateOf<List<Trip>?>(null) }
    var title by remember { mutableStateOf(if (vehicleId == null) "All trips" else "Trips") }
    var error by remember { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Trip?>(null) }
    val vehicles by produceState(emptyList<Vehicle>(), repository, dataVersion) {
        value = runCatching { repository.listVehicles() }.getOrDefault(emptyList())
    }
    val canRestore by produceState(false, repository, dataVersion) {
        value = runCatching { repository.listTripChanges().isNotEmpty() }.getOrDefault(false)
    }
    LaunchedEffect(editingId) {
        // The rows carry no route, so the whole trip is needed to save it.
        editing = editingId?.let { id -> runCatching { repository.loadTrip(id) }.getOrNull() }
        if (editing == null) editingId = null
    }

    LaunchedEffect(repository, vehicleId, dataVersion) {
        trips = repository.listTripSummaries().filter { vehicleId == null || it.vehicleId == vehicleId }
        if (vehicleId != null) {
            repository.listVehicles().firstOrNull { it.id == vehicleId }?.let { title = formatVehicleName(it) }
        }
    }

    AllTripsContent(
        title = title,
        trips = trips,
        error = error,
        loadRoute = repository::loadRoutePreview,
        onOpenTrip = onOpenTrip,
        onEdit = { editingId = it.id },
        onDelete = { trip ->
            scope.launch {
                runCatching { repository.deleteTrip(trip.id) }
                    .onSuccess { trips = trips?.filterNot { it.id == trip.id } }
                    .onFailure { error = "Could not delete the trip: ${it.message}" }
            }
        },
        onBack = onBack,
        onRestore = onRestore.takeIf { canRestore },
    )
    editing?.let { trip ->
        EditTripSheet(
            trip = trip,
            vehicles = vehicles,
            onSave = { updated ->
                editingId = null
                scope.launch {
                    runCatching { repository.saveTrip(updated) }
                        .onSuccess { error = null }
                        .onFailure { error = "Could not save the trip: ${it.message}" }
                }
            },
            onDismiss = { editingId = null },
        )
    }
}

@Composable
internal fun AllTripsContent(
    title: String,
    trips: List<Trip>?,
    error: String?,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onOpenTrip: (String) -> Unit,
    onEdit: (Trip) -> Unit,
    onDelete: (Trip) -> Unit,
    onBack: () -> Unit,
    onRestore: (() -> Unit)? = null,
) {
    var deleting by remember { mutableStateOf<Trip?>(null) }
    val months = remember(trips) { trips.orEmpty().groupBy { formatTripMonth(it) } }

    Column(
        Modifier
            .fillMaxSize()
            .then(rowBackground())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
            BackHeader(title, onBack) {
                if (onRestore != null) IconKeyTray { IconKey(WheelIcons.Undo, "Restore trips", onRestore) }
            }
        }
        error?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.RedInk) }
        if (trips != null && trips.isEmpty()) Caption("No trips yet.", Modifier.padding(top = 12.dp))
        val columns = if (isLandscape()) 2 else 1
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern) 8.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern) 12.dp else 24.dp),
        ) {
            months.forEach { (month, monthTrips) ->
                item(key = month, span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), Arrangement.spacedBy(12.dp)) {
                        SectionTitle(month, Modifier.weight(1f).alignByBaseline())
                        val distance = formatDistance(monthTrips.sumOf { it.stats?.distanceMeters ?: 0.0 })
                        Caption("${formatCount(monthTrips.size, "trip")}, $distance", Modifier.alignByBaseline())
                    }
                }
                itemsIndexed(monthTrips, key = { _, trip -> trip.id }) { index, trip ->
                    SwipeKeys(onEdit = { onEdit(trip) }, onDelete = { deleting = trip }) { rowModifier ->
                        TripRow(
                            trip,
                            formatTripDate(trip),
                            loadRoute,
                            onClick = { onOpenTrip(trip.id) },
                            modifier = rowModifier,
                            divider = index / columns < monthTrips.lastIndex / columns,
                        )
                    }
                }
            }
        }
    }

    deleting?.let { trip ->
        DeleteTripDialog(
            trip = trip,
            onDelete = {
                deleting = null
                onDelete(trip)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
internal fun DeleteTripDialog(trip: Trip, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val date = formatTripDate(trip).replaceFirst("Today", "today")
    DeleteDialog(
        title = "Delete this trip?",
        text = "“${tripTitle(trip)}” from $date will be deleted. You can restore it from All trips for 30 days.",
        keepLabel = "Keep trip",
        onDelete = onDelete,
        onDismiss = onDismiss,
    )
}

/** Slides the row left to uncover a delete key, and right for an edit key. */
@Composable
private fun SwipeKeys(onEdit: () -> Unit, onDelete: () -> Unit, row: @Composable (Modifier) -> Unit) {
    val scope = rememberCoroutineScope()
    val reveal = with(LocalDensity.current) { 96.dp.toPx() }
    val offset = remember { Animatable(0f) }

    @Composable
    fun BoxScope.UncoveredKey(label: String, icon: ImageVector, tone: KeyTone, alignment: Alignment, onClick: () -> Unit) {
        KeyTray(Modifier.align(alignment)) {
            StackedKey(
                label = label,
                icon = icon,
                onClick = {
                    scope.launch { offset.animateTo(0f) }
                    onClick()
                },
                modifier = Modifier.width(74.dp),
                height = 47.dp,
                iconSize = 22.dp,
                gap = 2.dp,
                tone = tone,
                textStyle = SmallKeyText,
            )
        }
    }
    Box(Modifier.fillMaxWidth()) {
        if (offset.value < 0f) UncoveredKey("Delete", WheelIcons.Trash, KeyTone.Danger, Alignment.CenterEnd, onDelete)
        if (offset.value > 0f) UncoveredKey("Edit", WheelIcons.Edit, KeyTone.Neutral, Alignment.CenterStart, onEdit)
        row(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    state = rememberDraggableState { delta ->
                        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-reveal, reveal)) }
                    },
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val end = offset.value + velocity * 0.1f
                        offset.animateTo(
                            when {
                                end < -reveal / 2 && offset.value < 0f -> -reveal
                                end > reveal / 2 && offset.value > 0f -> reveal
                                else -> 0f
                            },
                        )
                    },
                )
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Edit trip") {
                            onEdit()
                            true
                        },
                        CustomAccessibilityAction("Delete trip") {
                            onDelete()
                            true
                        },
                    )
                },
        )
    }
}
