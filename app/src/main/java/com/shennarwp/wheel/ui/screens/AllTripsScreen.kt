package com.shennarwp.wheel.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DeleteDialog
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SmallKeyText
import com.shennarwp.wheel.ui.components.StackedKey
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.formatTripMonth
import com.shennarwp.wheel.ui.formatVehicleName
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
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var trips by remember { mutableStateOf<List<Trip>?>(null) }
    var title by remember { mutableStateOf(if (vehicleId == null) "All trips" else "Trips") }
    var error by remember { mutableStateOf<String?>(null) }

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
        onDelete = { trip ->
            scope.launch {
                runCatching { repository.deleteTrip(trip.id) }
                    .onSuccess { trips = trips?.filterNot { it.id == trip.id } }
                    .onFailure { error = "Could not delete the trip: ${it.message}" }
            }
        },
        onBack = onBack,
    )
}

@Composable
internal fun AllTripsContent(
    title: String,
    trips: List<Trip>?,
    error: String?,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onOpenTrip: (String) -> Unit,
    onDelete: (Trip) -> Unit,
    onBack: () -> Unit,
) {
    var deleting by remember { mutableStateOf<Trip?>(null) }
    val months = remember(trips) { trips.orEmpty().groupBy { formatTripMonth(it) } }

    Column(
        Modifier
            .fillMaxSize()
            .background(WheelColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) { BackHeader(title, onBack) }
        error?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.RedInk) }
        if (trips != null && trips.isEmpty()) Caption("No trips yet.", Modifier.padding(top = 12.dp))
        val columns = if (isLandscape()) 2 else 1
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            contentPadding = PaddingValues(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            months.forEach { (month, monthTrips) ->
                item(key = month, span = { GridItemSpan(maxLineSpan) }) {
                    SectionTitle(month, Modifier.padding(top = 6.dp, bottom = 2.dp))
                }
                itemsIndexed(monthTrips, key = { _, trip -> trip.id }) { index, trip ->
                    SwipeToDelete(onDelete = { deleting = trip }) { rowModifier ->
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
        text = "“${tripTitle(trip)}” from $date will be deleted. This can’t be undone.",
        keepLabel = "Keep trip",
        onDelete = onDelete,
        onDismiss = onDismiss,
    )
}

/** Slides the row left to uncover a delete key. */
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, row: @Composable (Modifier) -> Unit) {
    val scope = rememberCoroutineScope()
    val reveal = with(LocalDensity.current) { 96.dp.toPx() }
    val offset = remember { Animatable(0f) }
    Box(Modifier.fillMaxWidth()) {
        if (offset.value < 0f) {
            KeyTray(Modifier.align(Alignment.CenterEnd)) {
                StackedKey(
                    label = "Delete",
                    icon = WheelIcons.Trash,
                    onClick = {
                        scope.launch { offset.animateTo(0f) }
                        onDelete()
                    },
                    modifier = Modifier.width(74.dp),
                    height = 47.dp,
                    iconSize = 22.dp,
                    gap = 2.dp,
                    tone = KeyTone.Danger,
                    textStyle = SmallKeyText,
                )
            }
        }
        row(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    state = rememberDraggableState { delta ->
                        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-reveal, 0f)) }
                    },
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val open = offset.value + velocity * 0.1f < -reveal / 2
                        offset.animateTo(if (open) -reveal else 0f)
                    },
                )
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Delete trip") {
                            onDelete()
                            true
                        },
                    )
                },
        )
    }
}
