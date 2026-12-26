package com.shennarwp.wheel.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.search.TripMatch
import com.shennarwp.wheel.core.search.TripSearch
import com.shennarwp.wheel.core.stats.YearReview
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DeleteDialog
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.MonthBar
import com.shennarwp.wheel.ui.components.OnScreen
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SmallKeyText
import com.shennarwp.wheel.ui.components.StackedKey
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.hasNarrowColumns
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.components.screenGlass
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatMonth
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripMonth
import com.shennarwp.wheel.ui.tripTitle
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AllTripsScreen(
    repository: WheelRepository,
    vehicleId: String?,
    onOpenTrip: (String) -> Unit,
    onDeleted: (Long) -> Unit,
    onRestore: () -> Unit,
    onBack: (() -> Unit)?,
    onYearReview: ((Int) -> Unit)? = null,
) {
    val today = rememberToday()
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
                    .onSuccess { change ->
                        trips = trips?.filterNot { it.id == trip.id }
                        change?.let(onDeleted)
                    }
                    .onFailure { error = "Could not delete the trip: ${it.message}" }
            }
        },
        onBack = onBack,
        onRestore = onRestore.takeIf { canRestore },
        reviewYear = YearReview.inSeason(today).takeIf { onYearReview != null },
        onYearReview = { onYearReview?.invoke(it) },
        vehicles = vehicles,
        loadPlaces = { runCatching { repository.placesOfTrips() }.getOrDefault(emptyMap()) },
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
    onBack: (() -> Unit)?,
    onRestore: (() -> Unit)? = null,
    reviewYear: Int? = null,
    onYearReview: (Int) -> Unit = {},
    vehicles: List<Vehicle> = emptyList(),
    loadPlaces: suspend () -> Map<String, List<String>> = { emptyMap() },
) {
    var deleting by remember { mutableStateOf<Trip?>(null) }
    val scope = rememberCoroutineScope()
    val grid = rememberLazyGridState()
    // Null while the search is closed.
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var wantsStarred by rememberSaveable { mutableStateOf(false) }
    val hasStarred = remember(trips) { trips.orEmpty().any { it.isStarred } }
    // A search looks through all trips.
    val onlyStarred = wantsStarred && hasStarred && query == null
    var takesFocus by remember { mutableStateOf(false) }
    val matches = rememberMatches(query, trips, vehicles, loadPlaces, onNewMatches = { grid.requestScrollToItem(0) })
    val isWholeList = query == null && !onlyStarred
    val review = remember(trips, reviewYear, isWholeList) {
        reviewYear?.takeIf { isWholeList }?.let { YearReview.of(it, trips.orEmpty()) }?.takeIf { it.trips.isNotEmpty() }
    }
    val months = remember(trips, matches, onlyStarred) {
        (matches?.trips?.map { it.trip } ?: trips.orEmpty().filter { !onlyStarred || it.isStarred }).groupBy(::tripMonth)
    }
    val reasons = remember(matches) { matches?.trips.orEmpty().associate { it.trip.id to it.reason } }
    var choosingMonth by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .then(rowBackground())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
            query?.let { text ->
                SearchBar(text, { query = it }, onClose = { query = null }, takesFocus, onFocused = { takesFocus = false }, grid.isScrollInProgress)
                return@Box
            }
            val selector = @Composable { modifier: Modifier ->
                SelectorKeys(
                    listOf(false to "All", true to "Starred"),
                    onlyStarred,
                    {
                        wantsStarred = it
                        grid.requestScrollToItem(0)
                    },
                    modifier,
                    height = 48.dp,
                )
            }
            // Sideways it is next to the title, where there is room.
            val hasRoom = isLandscape() && !hasNarrowColumns()
            val keys = @Composable {
                if (onRestore != null || !trips.isNullOrEmpty()) {
                    IconKeyTray {
                        if (!trips.isNullOrEmpty()) {
                            IconKey(WheelIcons.Search, "Search trips", {
                                takesFocus = true
                                query = ""
                            })
                        }
                        if (months.size > 1) IconKey(WheelIcons.Calendar, "Go to month", { choosingMonth = true })
                        if (onRestore != null) IconKey(WheelIcons.Undo, "Restore trips", onRestore)
                    }
                }
            }
            val actions = @Composable {
                if (hasStarred && hasRoom) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        selector(Modifier.width(220.dp))
                        keys()
                    }
                } else {
                    keys()
                }
            }
            Column {
                if (onBack == null) PageTitle(title, actions) else BackHeader(title, onBack, actions)
                if (hasStarred && !hasRoom) selector(Modifier.edgeToEdge().fillMaxWidth().padding(top = 4.dp))
            }
        }
        error?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.RedInk) }
        if (trips != null && trips.isEmpty()) Caption("No trips yet.", Modifier.padding(top = 12.dp))
        if (matches != null && matches.isReady && matches.trips.isEmpty() && !trips.isNullOrEmpty()) Caption("No trips match this search.", Modifier.padding(top = 12.dp))
        // The list of the W220 is on a screen, which this row is not a part of.
        val reviewInList = review != null && !ClusterStyle.isW220
        if (review != null && !reviewInList) YearReviewRow(review) { onYearReview(review.year) }
        val columns = if (isLandscape()) 2 else 1
        val list = @Composable {
            LazyVerticalGrid(
                GridCells.Fixed(columns),
                state = grid,
                contentPadding = PaddingValues(bottom = if (ClusterStyle.isW220) 0.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern) 8.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern) 12.dp else if (ClusterStyle.isW220) 1.dp else 24.dp),
            ) {
                if (review != null && reviewInList) {
                    item(key = "review", span = { GridItemSpan(maxLineSpan) }) { YearReviewRow(review) { onYearReview(review.year) } }
                }
                months.forEach { (month, monthTrips) ->
                    stickyHeader(key = month.toString()) {
                        // The trips scroll away behind it.
                        val distance = formatDistance(monthTrips.sumOf { it.stats?.distanceMeters ?: 0.0 })
                        val summary = "${formatCount(monthTrips.size, "trip")}, $distance"
                        if (ClusterStyle.isW220) {
                            MonthBar(formatMonth(month), summary)
                            return@stickyHeader
                        }
                        Row(Modifier.fillMaxWidth().then(rowBackground()).padding(top = 6.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp)) {
                            SectionTitle(formatMonth(month), Modifier.weight(1f).alignByBaseline())
                            Caption(summary, Modifier.alignByBaseline())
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
                                isFirst = index == 0 && month == months.keys.first(),
                                note = reasons[trip.id],
                            )
                        }
                    }
                }
            }
        }
        if (ClusterStyle.isW220 && months.isNotEmpty()) {
            Box(Modifier.weight(1f, fill = false).padding(top = 6.dp, bottom = 16.dp).wide().bezel().screenGlass()) { OnScreen(list) }
        } else {
            list()
        }
    }

    if (choosingMonth && months.isNotEmpty()) {
        // Every month takes one place for its heading and one for each of its trips.
        val first = if (review != null && !ClusterStyle.isW220) 1 else 0
        val headings = months.values.runningFold(first) { index, monthTrips -> index + 1 + monthTrips.size }
        MonthSheet(
            tripCounts = months.mapValues { it.value.size },
            current = months.keys.elementAt(headings.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceIn(0, months.size - 1)),
            onSelect = { month ->
                choosingMonth = false
                scope.launch { grid.scrollToItem(headings[months.keys.indexOf(month)]) }
            },
            onDismiss = { choosingMonth = false },
        )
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

/** Until it [isReady], a search that was open before has no [trips] yet. */
private class Matches(val trips: List<TripMatch>, val isReady: Boolean = true)

/** The trips that [query] finds, or null if it is empty. */
@Composable
private fun rememberMatches(
    query: String?,
    trips: List<Trip>?,
    vehicles: List<Vehicle>,
    loadPlaces: suspend () -> Map<String, List<String>>,
    onNewMatches: () -> Unit,
): Matches? {
    val isOpen = query != null
    val search by produceState<TripSearch?>(null, trips, vehicles, isOpen) {
        value = if (!isOpen || trips == null) null else withContext(Dispatchers.Default) { TripSearch(trips, vehicles, loadPlaces(), titleOf = ::tripTitle) }
    }
    val text = query.orEmpty().trim()
    // Coming back from a trip, the list waits for its matches instead of showing all trips. It keeps its place then.
    var found by remember { mutableStateOf(if (text.isEmpty()) null else Matches(emptyList(), isReady = false)) }
    var foundText by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(search, text) {
        val current = search
        found = when {
            text.isEmpty() -> null
            current == null -> return@LaunchedEffect
            else -> Matches(withContext(Dispatchers.Default) { current.find(text) })
        }
        if (foundText != text) {
            foundText = text
            onNewMatches()
        }
    }
    return if (text.isEmpty()) null else found
}

/** Takes the place of the title while searching. */
@Composable
private fun SearchBar(
    text: String,
    onText: (String) -> Unit,
    onClose: () -> Unit,
    takesFocus: Boolean,
    onFocused: () -> Unit,
    isScrolling: Boolean,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        if (takesFocus) focus.requestFocus()
        onFocused()
    }
    // The keyboard would cover the trips.
    LaunchedEffect(isScrolling) { if (isScrolling) focusManager.clearFocus() }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        WheelTextField(
            "Search trips",
            text,
            onText,
            Modifier.weight(1f).focusRequester(focus),
            placeholder = "Place, note, car or date",
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            showsLabel = false,
        )
        IconKeyTray { IconKey(WheelIcons.Close, "Close search", onClose) }
    }
}

/** Opens the review of the year that is in season. */
@Composable
private fun YearReviewRow(review: YearReview, onClick: () -> Unit) = Group {
    LinkRow(
        "${review.year} in review",
        "${formatCount(review.trips.size, "trip")}, ${formatDistance(review.meters)}",
        onClick,
        divider = false,
        icon = WheelIcons.Calendar,
        boldTitle = true,
    )
}

/** Steps through the years that have trips. Months without trips can't be chosen. */
@Composable
private fun MonthSheet(tripCounts: Map<YearMonth, Int>, current: YearMonth, onSelect: (YearMonth) -> Unit, onDismiss: () -> Unit) {
    val years = tripCounts.keys.map { it.year }.distinct().sorted()
    var year by rememberSaveable { mutableIntStateOf(current.year) }
    val earlier = years.lastOrNull { it < year }
    val later = years.firstOrNull { it > year }
    WheelSheet("Go to month", onDismiss) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconKeyTray {
                IconKey(WheelIcons.ChevronBack, "Earlier year", { earlier?.let { year = it } }, enabled = earlier != null)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(year.toString(), style = WheelType.Figure)
                Caption(formatCount(tripCounts.filterKeys { it.year == year }.values.sum(), "trip"))
            }
            IconKeyTray {
                IconKey(WheelIcons.Chevron, "Later year", { later?.let { year = it } }, enabled = later != null)
            }
        }
        Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            Month.entries.chunked(if (isLandscape()) 6 else 4).forEach { row ->
                KeyTray(Modifier.fillMaxWidth()) {
                    row.forEach { name ->
                        val month = YearMonth.of(year, name)
                        LabelKey(
                            name.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                            { onSelect(month) },
                            Modifier.weight(1f),
                            tone = if (month == current) KeyTone.Primary else KeyTone.Neutral,
                            height = 50.dp,
                            enabled = month in tripCounts,
                        )
                    }
                }
            }
        }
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
