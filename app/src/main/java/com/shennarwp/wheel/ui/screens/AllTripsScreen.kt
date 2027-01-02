package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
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
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.LocalOpenTrip
import com.shennarwp.wheel.ui.components.LocalTripHighlight
import com.shennarwp.wheel.ui.components.MonthHeading
import com.shennarwp.wheel.ui.components.MonthList
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.SearchBar
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SwipeKeys
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.WheelPopup
import com.shennarwp.wheel.ui.components.aroundMonthList
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.hasNarrowColumns
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.monthLines
import com.shennarwp.wheel.ui.components.monthListColumns
import com.shennarwp.wheel.ui.components.monthRows
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.rowBackground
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    val isViewer = LocalIsViewer.current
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

    // Beside the list, one trip is always open: the one with the id [open]. Trimming or joining it can change the [shown] one.
    val hasPane = hasTripPane()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    var place by rememberSaveable { mutableIntStateOf(0) }
    fun open(id: String?) {
        open = id
        shown = id
    }
    fun openNextTo(deleted: String) {
        val others = trips.orEmpty().filterNot { it.id == deleted }
        open(others.getOrNull(place.coerceAtMost(others.lastIndex))?.id)
    }
    val highlight = LocalTripHighlight.current
    LaunchedEffect(highlight) { highlight?.let { open(it.tripId) } }
    LaunchedEffect(trips, shown, hasPane) {
        val all = trips?.takeIf { hasPane && it.isNotEmpty() } ?: return@LaunchedEffect
        val index = all.indexOfFirst { it.id == shown }
        if (index >= 0) {
            place = index
            return@LaunchedEffect
        }
        // The list may only be about to learn of a trip that was changed or brought back.
        if (shown != null) delay(1_000)
        open(all[place.coerceAtMost(all.lastIndex)].id)
    }

    val list = @Composable {
        AllTripsContent(
            title = title,
            trips = trips,
            error = error,
            loadRoute = repository::loadRoutePreview,
            onOpenTrip = if (hasPane) ::open else onOpenTrip,
            onEdit = { editingId = it.id },
            onDelete = { trip ->
                scope.launch {
                    runCatching { repository.deleteTrip(trip.id) }
                        .onSuccess { change ->
                            if (trip.id == shown) openNextTo(trip.id)
                            trips = trips?.filterNot { it.id == trip.id }
                            change?.let(onDeleted)
                        }
                        .onFailure { error = "Could not delete the trip: ${it.message}" }
                }
            },
            onBack = onBack,
            onRestore = onRestore.takeIf { canRestore && !isViewer },
            reviewYear = YearReview.inSeason(today).takeIf { onYearReview != null },
            onYearReview = { onYearReview?.invoke(it) },
            vehicles = vehicles,
            loadPlaces = { runCatching { repository.placesOfTrips() }.getOrDefault(emptyMap()) },
        )
    }
    if (hasPane) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(ListWidth)) {
                CompositionLocalProvider(LocalOpenTrip provides shown.orEmpty(), content = list)
            }
            Box(Modifier.weight(1f).fillMaxHeight().pageBackground()) {
                open?.let { id ->
                    key(id) {
                        TripDetailScreen(repository, id, onDeleted, onBack = { openNextTo(id) }, isPane = true, onShown = { if (open == id) shown = it })
                    }
                }
            }
        }
    } else {
        list()
    }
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

private val ListWidth = 400.dp

/** Whether there is room for a trip in its two columns beside the list. */
@Composable
private fun hasTripPane(): Boolean = isLandscape() && isLargeScreen() && LocalConfiguration.current.screenWidthDp >= 1_100

/** With a [LocalOpenTrip] beside it, the list is in one column. */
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
    val openTrip = LocalOpenTrip.current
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
    val columns = if (openTrip != null) 1 else monthListColumns()
    var start by remember { mutableFloatStateOf(0f) }

    Column(
        Modifier
            .onGloballyPositioned { start = it.positionInWindow().x }
            .fillMaxSize()
            .then(rowBackground())
            .statusBarsPadding()
            .navigationBarsPadding()
            .aroundMonthList()
            .padding(horizontal = 20.dp),
    ) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
            query?.let { text ->
                SearchBar("Search trips", "Place, car, weather or date", text, { query = it }, onClose = { query = null }, takesFocus, onFocused = { takesFocus = false }, grid.isScrollInProgress)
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
            val hasRoom = isLandscape() && !hasNarrowColumns() && openTrip == null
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
                if (onBack == null) PageTitle(title, actions) else BackHeader(title, onBack, trailing = actions)
                if (hasStarred && !hasRoom) selector(Modifier.edgeToEdge().fillMaxWidth().padding(top = 4.dp))
            }
        }
        error?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.RedInk) }
        if (trips != null && trips.isEmpty()) Caption("No trips yet.", Modifier.padding(top = 12.dp))
        if (matches != null && matches.isReady && matches.trips.isEmpty() && !trips.isNullOrEmpty()) Caption("No trips match this search.", Modifier.padding(top = 12.dp))
        // The list of the W220 is on a screen, which this row is not a part of.
        val reviewInList = review != null && !ClusterStyle.isW220
        if (review != null && !reviewInList) YearReviewRow(review) { onYearReview(review.year) }
        MonthList(grid, isEmpty = months.isEmpty()) {
            if (review != null && reviewInList) {
                item(key = "review") { YearReviewRow(review) { onYearReview(review.year) } }
            }
            months.forEach { (month, monthTrips) ->
                stickyHeader(key = month.toString()) {
                    val distance = formatDistance(monthTrips.sumOf { it.stats?.distanceMeters ?: 0.0 })
                    MonthHeading(formatMonth(month), "${formatCount(monthTrips.size, "trip")}, $distance")
                }
                monthRows(monthTrips, columns, keyOf = { it.id }) { index, trip, divider ->
                    SwipeKeys("trip", onEdit = { onEdit(trip) }, onDelete = { deleting = trip }) { rowModifier ->
                        TripRow(
                            trip,
                            formatTripDate(trip),
                            loadRoute,
                            onClick = { onOpenTrip(trip.id) },
                            modifier = rowModifier,
                            divider = divider,
                            isFirst = if (openTrip != null) trip.id == openTrip else index == 0 && month == months.keys.first(),
                            note = reasons[trip.id],
                        )
                    }
                }
            }
        }
    }

    if (choosingMonth && months.isNotEmpty()) {
        // Every month takes one place for its heading and one for each line of its trips.
        val first = if (review != null && !ClusterStyle.isW220) 1 else 0
        val headings = months.values.runningFold(first) { index, monthTrips -> index + 1 + monthLines(monthTrips.size, columns) }
        MonthSheet(
            tripCounts = months.mapValues { it.value.size },
            current = months.keys.elementAt(headings.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceIn(0, months.size - 1)),
            onSelect = { month ->
                choosingMonth = false
                scope.launch { grid.scrollToItem(headings[months.keys.indexOf(month)]) }
            },
            onDismiss = { choosingMonth = false },
            start = with(LocalDensity.current) { start.toDp() + 20.dp }.takeIf { openTrip != null },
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
private fun MonthSheet(tripCounts: Map<YearMonth, Int>, current: YearMonth, onSelect: (YearMonth) -> Unit, onDismiss: () -> Unit, start: Dp?) {
    val years = tripCounts.keys.map { it.year }.distinct().sorted()
    var year by rememberSaveable { mutableIntStateOf(current.year) }
    val earlier = years.lastOrNull { it < year }
    val later = years.firstOrNull { it > year }
    WheelPopup("Go to month", onDismiss, start) {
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
            Month.entries.chunked(if (isLandscape() && !isLargeScreen()) 6 else 4).forEach { row ->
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
