package com.shennarwp.wheel.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.model.LatLng
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.at
import com.shennarwp.wheel.core.provider.weatherAlongRoute
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.stats.StatsCalculator
import com.shennarwp.wheel.core.storage.GpxCodec
import com.shennarwp.wheel.data.SafFiles
import com.shennarwp.wheel.data.SharedFiles
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.breakableTitle
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CardShape
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.FrameScreenShape
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.LocalMapSpace
import com.shennarwp.wheel.ui.components.MapWeather
import com.shennarwp.wheel.ui.components.RouteMap
import com.shennarwp.wheel.ui.components.RouteSpeeds
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.SpeedBuckets
import com.shennarwp.wheel.ui.components.TimeChart
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.buildReplayTimeline
import com.shennarwp.wheel.ui.components.elevationChartSeries
import com.shennarwp.wheel.ui.components.glassScreen
import com.shennarwp.wheel.ui.components.hasWideCards
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.isSidewaysPhone
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.photoFade
import com.shennarwp.wheel.ui.components.replayFrameAt
import com.shennarwp.wheel.ui.components.replaySecondsAt
import com.shennarwp.wheel.ui.components.speedChartSeries
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatGpxFileName
import com.shennarwp.wheel.ui.formatShare
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTemperature
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripTitle
import com.shennarwp.wheel.ui.weatherIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [onDeleted] gets the change that brings the trip back. Beside a list, the trip [isPane] and has no key to go back. [onShown] gets the trip that is left after a change. */
@Composable
fun TripDetailScreen(
    repository: WheelRepository,
    tripId: String,
    onDeleted: (Long) -> Unit,
    onBack: () -> Unit,
    isPane: Boolean = false,
    onShown: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val lookingUp by repository.lookups.lookingUp.collectAsStateWithLifecycle()
    // Joining with an earlier trip keeps the id of that one.
    var shownId by rememberSaveable(tripId) { mutableStateOf(tripId) }
    LaunchedEffect(shownId) { onShown(shownId) }
    var trip by remember { mutableStateOf<Trip?>(null) }
    var missing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var lastChange by rememberSaveable { mutableStateOf<Long?>(null) }
    val vehicles by produceState(initialValue = emptyList<Vehicle>(), repository) {
        value = runCatching { repository.listVehicles() }.getOrDefault(emptyList())
    }
    val neighbours by produceState(Neighbours(null, null), repository, shownId, dataVersion) {
        value = runCatching {
            val trips = repository.listTripSummaries().sortedBy { it.startUtcMs }
            val index = trips.indexOfFirst { it.id == shownId }
            if (index < 0) Neighbours(null, null) else Neighbours(trips.getOrNull(index - 1), trips.getOrNull(index + 1))
        }.getOrDefault(Neighbours(null, null))
    }
    LaunchedEffect(repository, dataVersion) { repository.workOutFigures() }
    val newRoadMeters by produceState<Double?>(null, repository, shownId, dataVersion) {
        value = runCatching { repository.newRoadMeters(shownId) }.getOrNull()
    }
    val tripVehicleId = trip?.vehicleId
    val fuelLog by produceState<FuelLog?>(null, repository, tripVehicleId, dataVersion) {
        value = tripVehicleId?.let { id -> runCatching { FuelLog(repository.listFuelings(id)) }.getOrNull() }
    }
    val places by produceState(emptyList<NamedPlace>(), repository, dataVersion) {
        value = runCatching { repository.loadSettings().places }.getOrDefault(emptyList())
    }
    LaunchedEffect(repository, shownId, dataVersion) {
        // A trip that was just deleted stays on screen until the page has closed.
        runCatching { repository.loadTrip(shownId) }.getOrNull()?.let { trip = it }
        missing = trip == null
    }

    fun change(change: TripChange) {
        val before = trip ?: return
        scope.launch {
            runCatching {
                val thresholds = repository.loadSettings().speedThresholds
                val (originals, results) = withContext(Dispatchers.Default) { change.apply(before, thresholds, repository::loadTrip) }
                lastChange = repository.replaceTrips(originals, results)
                shownId = results.first().id
                trip = repository.loadTrip(shownId)
                message = change.doneMessage
            }.onFailure { message = "Could not change the trip: ${it.message}" }
        }
    }

    fun undo(change: Long) {
        scope.launch {
            runCatching {
                shownId = repository.undoTripChange(change).first()
                trip = repository.loadTrip(shownId)
            }.onSuccess {
                lastChange = null
                message = "Undone"
            }.onFailure { message = "Could not undo the change: ${it.message}" }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val exported = checkNotNull(repository.loadTrip(shownId)) { "the trip is gone" }
                    withContext(Dispatchers.IO) { SafFiles.writeTextToUri(context, uri, GpxCodec.write(exported)) }
                }.onSuccess {
                    message = "GPX saved"
                    lastChange = null
                }.onFailure {
                    message = "Could not save the GPX file: ${it.message}"
                }
            }
        }
    }

    val current = trip
    if (current == null) {
        WheelPage(header = { if (!isPane) BackHeader("Trip", onBack) }) {
            if (missing) Caption("This trip no longer exists.", Modifier.padding(top = 16.dp))
        }
        return
    }

    TripDetailContent(
        trip = current,
        vehicles = vehicles,
        neighbours = neighbours,
        message = message,
        onChange = ::change,
        onUndo = lastChange?.let { change -> { undo(change) } },
        onShare = {
            scope.launch {
                runCatching {
                    val gpx = withContext(Dispatchers.Default) { GpxCodec.write(current) }
                    SharedFiles.shareGpx(context, formatGpxFileName(current), gpx)
                }.onFailure { message = "Could not share the trip: ${it.message}" }
            }
        },
        onSharePicture = { picture ->
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { SharedFiles.sharePicture(context, "trip-${current.localDate}.png", picture) } }
                    .onFailure { message = "Could not share the picture: ${it.message}" }
            }
        },
        onSaveGpx = { exportLauncher.launch(formatGpxFileName(current)) },
        onSave = { updated ->
            scope.launch {
                runCatching { repository.saveTrip(updated) }
                    .onSuccess {
                        trip = updated
                        message = null
                        lastChange = null
                    }
                    .onFailure { message = "Could not save the trip: ${it.message}" }
            }
        },
        onDelete = {
            scope.launch {
                runCatching { repository.deleteTrip(shownId) }
                    .onSuccess {
                        it?.let(onDeleted)
                        onBack()
                    }
                    .onFailure { message = "Could not delete the trip: ${it.message}" }
            }
        },
        onBack = onBack.takeIf { !isPane },
        isLookingUp = shownId in lookingUp,
        places = places,
        newRoadMeters = newRoadMeters,
        fuelLog = fuelLog,
        onStar = { isStarred ->
            scope.launch {
                runCatching { repository.setStarred(shownId, isStarred) }.onFailure { message = "Could not change the star: ${it.message}" }
            }
        },
        onSavePlace = { place ->
            scope.launch {
                runCatching { repository.savePlace(place) }
                    .onSuccess { message = "Saved “${place.name}”. To use it in the names of older trips, rename them in Settings." }
                    .onFailure { message = "Could not save the place: ${it.message}" }
                lastChange = null
            }
        },
        onDeletePlace = { place ->
            scope.launch {
                runCatching { repository.deletePlace(place.id) }.onFailure { message = "Could not delete the place: ${it.message}" }
            }
        },
    )
}

/** A small map over the page while a finger is on a chart and the map of the page is out of view. It is above the chart, whose upper edge is at [chartTop] in the window, or else below it. */
@Composable
private fun MomentMap(isShown: Boolean, segments: List<TrackSegment>, position: () -> LatLng?, chartTop: Float) = BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
    val height = minOf(170.dp, maxHeight / 3)
    val isAbove = with(LocalDensity.current) { chartTop.toDp() } > height + 100.dp
    AnimatedVisibility(
        isShown,
        // Above the chart, it is below the keys of the page.
        if (isAbove) Modifier.align(Alignment.TopCenter).padding(top = 64.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        RouteMap(segments, startLabel = null, endLabel = null, Modifier.padding(horizontal = 20.dp).widthIn(max = 520.dp).fillMaxWidth().height(height).mapPanel(), position)
    }
}

/** Text whose longest word fits on a line. The letters get smaller for it, down to two thirds. */
@Composable
private fun WholeWords(text: String, style: TextStyle) = BoxWithConstraints {
    val measurer = rememberTextMeasurer()
    val longest = remember(text, style, measurer) { text.split(' ', '\u200B').maxOf { measurer.measure(it, style).size.width } }
    val part = (constraints.maxWidth / longest.coerceAtLeast(1).toFloat()).coerceIn(0.66f, 1f)
    // A little less, as letters do not shrink evenly.
    Text(text, style = if (part == 1f) style else style.copy(fontSize = style.fontSize * part * 0.98f))
}

private enum class TripPanel { Share, Edit, Cut, Delete }

@Composable
internal fun TripDetailContent(
    trip: Trip,
    vehicles: List<Vehicle>,
    message: String?,
    onShare: () -> Unit,
    onSaveGpx: () -> Unit,
    onSave: (Trip) -> Unit,
    onDelete: () -> Unit,
    onBack: (() -> Unit)?,
    neighbours: Neighbours = Neighbours(null, null),
    onChange: (TripChange) -> Unit = {},
    onUndo: (() -> Unit)? = null,
    isLookingUp: Boolean = false,
    places: List<NamedPlace> = emptyList(),
    newRoadMeters: Double? = null,
    fuelLog: FuelLog? = null,
    onSavePlace: (NamedPlace) -> Unit = {},
    onDeletePlace: (NamedPlace) -> Unit = {},
    onStar: (Boolean) -> Unit = {},
    onSharePicture: (Bitmap) -> Unit = {},
) {
    val isViewer = LocalIsViewer.current
    var editingPlace by remember { mutableStateOf<NamedPlace?>(null) }
    val startPlace = places.at(trip.startPoint?.geoPoint)
    val endPlace = places.at(trip.endPoint?.geoPoint)
    var panel by rememberSaveable { mutableStateOf<TripPanel?>(null) }
    val timeline = remember(trip) { buildReplayTimeline(trip) }
    val totalReplaySeconds = timeline.lastOrNull()?.replaySeconds ?: 0.0
    var replaySeconds by remember(trip.id) { mutableStateOf(0.0) }
    var playing by remember(trip.id) { mutableStateOf(false) }
    var replayRate by rememberSaveable { mutableStateOf(1) }
    // Changes many times a second. Only what shows it may read it, never this whole page.
    val frame = remember(timeline) {
        { if (playing || replaySeconds > 0.0) replayFrameAt(timeline, replaySeconds) else null }
    }
    val stats = trip.stats ?: TripStats()
    val speedSeries = remember(trip.segments, trip.startUtcMs) { speedChartSeries(trip.segments, trip.startUtcMs) }
    val elevationSeries = remember(trip.segments, trip.startUtcMs) {
        elevationChartSeries(trip.segments, trip.startUtcMs)
    }

    LaunchedEffect(playing, replayRate, totalReplaySeconds) {
        var last = System.nanoTime()
        while (playing && replaySeconds < totalReplaySeconds) {
            delay(50)
            // A step can take longer while the map moves along.
            val now = System.nanoTime()
            replaySeconds = (replaySeconds + ((now - last) / 1e9).coerceAtMost(0.5) * replayRate).coerceAtMost(totalReplaySeconds)
            last = now
        }
        playing = false
    }

    // A finger on a chart moves the replay there, with its marker on the map. At the very start, there would be no marker.
    var isMapInView by remember { mutableStateOf(true) }
    var moments by remember(trip.id) { mutableIntStateOf(0) }
    var showsMoment by remember(trip.id) { mutableStateOf(false) }
    var chartTop by remember { mutableFloatStateOf(0f) }
    val showMoment = { seconds: Double ->
        replaySeconds = replaySecondsAt(timeline, seconds).coerceIn(minOf(0.1, totalReplaySeconds), totalReplaySeconds)
        moments++
        showsMoment = true
    }
    val momentChart = @Composable { content: @Composable (Modifier, (Double) -> Unit) -> Unit ->
        var top by remember { mutableFloatStateOf(0f) }
        content(Modifier.onGloballyPositioned { top = it.positionInWindow().y }) { seconds ->
            chartTop = top
            showMoment(seconds)
        }
    }
    LaunchedEffect(moments) {
        delay(4_000)
        showsMoment = false
    }
    val noticesView = Modifier.onGloballyPositioned { isMapInView = it.boundsInWindow().height > it.size.height / 2 }

    val scrollState = rememberScrollState()
    val hasHero = ClusterStyle.isW206 && !isLandscape()
    val isLarge = isLargeScreen()
    val heroHeight = if (isLarge) 460.dp else 300.dp
    // Sideways, the map stays in place, beside the speeds. The keys of the replay are below it on a tablet, and at the right on a phone, where they would leave little of the map.
    val holdsMap = isLandscape()
    val replayBeside = holdsMap && !isLarge
    // Over a hero map, the title moves to the header just before it slides under the keys.
    val titleHeight = with(LocalDensity.current) { (if (hasHero) heroHeight - 100.dp else 60.dp).roundToPx() }
    val titleHidden by remember(titleHeight, holdsMap) { derivedStateOf { !holdsMap && scrollState.value > titleHeight } }

    var mapExpanded by rememberSaveable { mutableStateOf(false) }
    val floatsPanels = isSidewaysPhone()
    // The page and the expanded map are in windows of their own.
    val keepsOn = if (playing) Modifier.keepScreenOn() else Modifier
    val fastest = remember(trip.segments) { StatsCalculator.fastestPoint(trip.segments)?.let { LatLng(it.lat, it.lng) } }
    val thresholds = stats.timeInSpeedBuckets.thresholdsKmh
    val speeds = remember(trip.segments, thresholds) { RouteSpeeds(trip.segments, thresholds).takeIf { it.isKnown } }
    var showSpeeds by rememberSaveable(trip.id) { mutableStateOf(false) }
    var selectedSpeedBucket by rememberSaveable(trip.id) { mutableStateOf<Int?>(null) }
    val weather = remember(trip) {
        trip.weatherAlongRoute().map { (point, reading) ->
            val temperature = formatTemperature(reading.temperatureC)
            val icon = weatherIcon(reading.kind, Sun.isDown(point.timestampMs, point.geoPoint))
            MapWeather(LatLng(point.lat, point.lng), icon, temperature, "${reading.kind.label}, $temperature")
        }
    }
    // The keys to zoom and the weather belong to the expanded map. A tap on the small one expands it.
    // Once for each trip that is opened.
    var hasOpened by rememberSaveable(trip.id) { mutableStateOf(false) }
    val map = @Composable { modifier: Modifier, padding: PaddingValues, keysModifier: Modifier? ->
        RouteMap(
            segments = trip.segments,
            startLabel = startPlace?.name ?: trip.startAddress?.substringBefore(','),
            endLabel = endPlace?.name ?: trip.endAddress?.substringBefore(','),
            replayPosition = { frame()?.let { LatLng(it.lat, it.lng) } },
            padding = padding,
            modifier = modifier,
            onClick = if (keysModifier == null) ({ mapExpanded = true }) else null,
            keysModifier = keysModifier,
            fastest = fastest,
            fastestLabel = formatSpeed(trip.stats?.maxSpeedKmh ?: 0.0),
            speeds = speeds,
            showSpeeds = showSpeeds,
            onShowSpeeds = {
                showSpeeds = it
                selectedSpeedBucket = null
            },
            highlightedSpeedRange = selectedSpeedBucket,
            onHighlightSpeedRange = { selectedSpeedBucket = it },
            weather = if (keysModifier == null) emptyList() else weather,
            isPlaying = playing,
            chaseView = if (keysModifier == null || totalReplaySeconds <= 0.0) null else ({ chaseView(timeline, replaySeconds, replayRate) }),
            drawsIn = keysModifier == null && !hasOpened,
            onDrawn = { hasOpened = true },
        )
    }

    val replayControls = @Composable {
        if (totalReplaySeconds > 0.0) {
            ReplayControls(
                seconds = { replaySeconds },
                totalSeconds = totalReplaySeconds,
                playing = playing,
                rate = replayRate,
                onPlayPause = {
                    if (!playing && replaySeconds >= totalReplaySeconds) replaySeconds = 0.0
                    playing = !playing
                },
                onSeek = { replaySeconds = it },
                onRate = { replayRate = it },
                inRow = floatsPanels && mapExpanded,
                speedKmh = { frame()?.speedKmh },
            )
        }
    }

    val titleAndDate = @Composable { modifier: Modifier ->
        Column(modifier) {
            if (holdsMap) Text(tripTitle(trip), style = WheelType.TripTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) else WholeWords(breakableTitle(trip), WheelType.TripTitle)
            val tags = trip.tags.joinToString(", ")
            // The star lines up with the title. The space around it to touch reaches into the margin.
            Row(Modifier.offset(x = if (isViewer && !trip.isStarred) 0.dp else (-9).dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isViewer) StarToggle(trip.isStarred, onStar) else if (trip.isStarred) Star(true, Modifier.padding(horizontal = 9.dp))
                Caption(if (tags.isEmpty()) formatTripDate(trip) else "${formatTripDate(trip)}. $tags")
            }
        }
    }

    val speedPanel = @Composable {
        if (ClusterStyle.isOneUi) TripSummary(stats)
        SpeedPanel(stats) { frame()?.speedKmh }
    }
    // Upright, the replay of the One UI design is on the whole screen.
    val replaysOnMap = ClusterStyle.isOneUi && !holdsMap && totalReplaySeconds > 0.0

    WheelPage(
        modifier = keepsOn,
        scrollState = scrollState,
        holdsContent = holdsMap,
        hero = if (hasHero) {
            { map(noticesView.fillMaxWidth().height(heroHeight).photoFade(), PaddingValues(start = 12.dp, end = 12.dp, top = 84.dp, bottom = 26.dp), null) }
        } else {
            null
        },
        coversHero = titleHidden,
        footer = if (!replaysOnMap) null else {
            {
                val replay = {
                    if (replaySeconds >= totalReplaySeconds) replaySeconds = 0.0
                    playing = true
                    mapExpanded = true
                }
                LabelKey("Replay", replay, Modifier.fillMaxWidth(), WheelIcons.Play)
            }
        },
        second = {
            if (replayBeside) {
                Box(if (ClusterStyle.isW220) Modifier.padding(top = 14.dp).wide().fillMaxWidth().bezel() else Modifier) { replayControls() }
            }
            if (holdsMap) {
                speedPanel()
                if (trip.notes.isNotBlank()) Text(trip.notes, Modifier.padding(top = 12.dp))
            }
            Section("Speed, km/h", Modifier.padding(top = 12.dp, bottom = 4.dp), titleOnCard = true) {
                if (ClusterStyle.isOneUi) Caption("Maximum ${formatSpeed(stats.maxSpeedKmh)}, average ${formatSpeed(stats.avgSpeedKmh)}", Modifier.padding(bottom = 8.dp))
                momentChart { chart, onTouch ->
                    TimeChart(speedSeries, "Speed over trip time", chart, fixedMinY = 0.0, average = stats.avgSpeedKmh.takeIf { ClusterStyle.isOneUi }, unitName = "km/h", cursorX = { frame()?.realSeconds }, onTouch = onTouch)
                }
            }
            Section("Elevation, m", Modifier.padding(top = 16.dp, bottom = 4.dp), titleOnCard = true) {
                momentChart { chart, onTouch -> TimeChart(elevationSeries, "Elevation over trip time", chart, unitName = "m", cursorX = { frame()?.realSeconds }, onTouch = onTouch) }
            }
            if (!ClusterStyle.isOneUi) Section("Time by speed, km/h", Modifier.padding(top = 16.dp), titleOnCard = true) {
                SpeedBuckets(
                    stats.timeInSpeedBuckets,
                    Modifier.padding(top = 4.dp),
                    selectedBucket = selectedSpeedBucket,
                    onSelectBucket = {
                        selectedSpeedBucket = it
                        showSpeeds = it != null
                    },
                )
            }
            stats.drive?.standingSeconds?.let { standing ->
                Section("Moving and standing", Modifier.padding(top = 16.dp), titleOnCard = true) {
                    ValueRow("Moving", formatDuration(stats.durationSeconds - standing))
                    ValueRow("Standing still", "${formatDuration(standing)} (${formatShare(standing, stats.durationSeconds)})", divider = false)
                }
            }
            TripDetails(trip, stats, vehicles, startPlace, endPlace, isLookingUp, newRoadMeters, fuelLog, onEditPlace = { editingPlace = it })
            OverspeedDetails(trip)
        },
        header = {
            if (titleHidden) {
                BackHeader(tripTitle(trip), onBack ?: {}) {
                    DistanceDrums(stats.distanceMeters, digits = 4, size = DrumSize.Small)
                }
            } else {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    if (onBack != null) BackKey(onBack)
                    if (holdsMap) {
                        titleAndDate(Modifier.weight(1f))
                        DistanceDrums(stats.distanceMeters, digits = 4, size = DrumSize.Medium)
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    IconKeyTray {
                        IconKey(WheelIcons.Share, "Share trip", { panel = TripPanel.Share })
                        if (isViewer) return@IconKeyTray
                        IconKey(WheelIcons.Edit, "Edit trip", { panel = TripPanel.Edit })
                        IconKey(WheelIcons.Cut, "Trim, split or join trip", { panel = TripPanel.Cut })
                        IconKey(
                            WheelIcons.Trash,
                            "Delete trip",
                            { panel = TripPanel.Delete },
                            contentColor = WheelColors.RedInk,
                        )
                    }
                }
            }
        },
    ) {
        if (!holdsMap) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                titleAndDate(Modifier.weight(1f).padding(start = if (ClusterStyle.isOneUi) 4.dp else 0.dp))
                if (!ClusterStyle.isOneUi) DistanceDrums(stats.distanceMeters, digits = 4, size = DrumSize.Medium)
            }
        }
        if (trip.notes.isNotBlank() && !holdsMap) Text(trip.notes, Modifier.padding(top = 8.dp))
        message?.let {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Caption(it, Modifier.weight(1f), WheelColors.Ink)
                if (onUndo != null) SmallKey("Undo", onUndo, icon = WheelIcons.Undo)
            }
        }

        if (ClusterStyle.isW220) {
            Column(Modifier.then(if (holdsMap) Modifier.weight(1f) else Modifier).padding(top = 14.dp).wide().fillMaxWidth().bezel()) {
                map(noticesView.fillMaxWidth().then(if (holdsMap) Modifier.weight(1f) else Modifier.height(if (isLarge) 420.dp else 180.dp)).clip(FrameScreenShape), PaddingValues(), null)
                if (!replayBeside) replayControls()
            }
        } else if (!hasHero) {
            val mapShape = if (ClusterStyle.isModern) CardShape else RoundedCornerShape(10.dp)
            map(
                noticesView
                    .then(if (holdsMap) Modifier.weight(1f) else Modifier)
                    .padding(top = 12.dp)
                    .then(if (hasWideCards()) Modifier.overMargins() else Modifier)
                    .fillMaxWidth()
                    .then(if (holdsMap) Modifier else Modifier.height(if (isLarge) 420.dp else if (ClusterStyle.isOneUi) 210.dp else 188.dp))
                    .then(if (ClusterStyle.isW212) Modifier.glassScreen() else Modifier.clip(mapShape).border(1.dp, WheelColors.Divider, mapShape)),
                PaddingValues(),
                null,
            )
        }
        if (!ClusterStyle.isW220 && !replayBeside && !replaysOnMap) replayControls()
        if (!holdsMap) speedPanel()
    }

    if (!holdsMap) MomentMap(
        isShown = showsMoment && !isMapInView && !scrollState.isScrollInProgress,
        segments = trip.segments,
        position = { frame()?.let { LatLng(it.lat, it.lng) } },
        chartTop = chartTop,
    )

    editingPlace?.let { place ->
        PlaceEditor(
            place = place,
            onSave = {
                editingPlace = null
                onSavePlace(it)
            },
            onDelete = {
                editingPlace = null
                onDeletePlace(place)
            },
            onDismiss = { editingPlace = null },
        )
    }

    if (mapExpanded) {
        FullScreenDialog(onDismiss = { mapExpanded = false }) {
            val hasReplay = totalReplaySeconds > 0.0
            val fullDial = fullSpeedometerSize()
            val dialSize = fullDial ?: if (floatsPanels) SmallSpeedometer else 132.dp
            val expandedMap = @Composable { modifier: Modifier ->
                Box(modifier.then(keepsOn)) {
                    map(Modifier.matchParentSize(), PaddingValues(), expandedMapKeys())
                    // Upright, the speed is beside the time in the One UI design.
                    if (hasReplay && (!ClusterStyle.isOneUi || isLarge || holdsMap)) {
                        ReplayingSpeedometer(
                            frame,
                            trip.startUtcMs,
                            thresholds,
                            isFull = fullDial != null,
                            Modifier
                                .align(Alignment.BottomStart)
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                                // Above the logo of the map, which has to stay visible. On a sideways phone, the logo is beside it.
                                .padding(start = 12.dp, bottom = LocalMapSpace.current?.cornerBottom?.plus(if (floatsPanels) 12.dp else 24.dp) ?: 30.dp)
                                .size(dialSize),
                        )
                    }
                }
            }
            if (floatsPanels) {
                SidewaysMap(
                    title = tripTitle(trip),
                    onBack = { mapExpanded = false },
                    shape = remember(trip.segments) { widthToHeight(trip.allPoints.map { it.geoPoint }) },
                    map = expandedMap,
                    startCorner = if (hasReplay) dialSize else 0.dp,
                    controls = if (hasReplay) replayControls else null,
                )
                return@FullScreenDialog
            }
            ExpandedMap(
                title = tripTitle(trip),
                onBack = { mapExpanded = false },
                startCorner = if (hasReplay) dialSize + 12.dp else 0.dp,
                map = expandedMap,
                controls = {
                    if (ClusterStyle.isW220 && totalReplaySeconds > 0.0) Column(Modifier.padding(top = 10.dp).bezel()) { replayControls() } else replayControls()
                },
            )
        }
    }

    when (panel) {
        TripPanel.Share -> WheelSheet("Share trip", onDismiss = { panel = null }) {
            SharedPicture(trip) {
                panel = null
                onSharePicture(it)
            }
            Caption("A GPX file holds the full route with its times and speeds.", Modifier.padding(top = 20.dp))
            Spacer(Modifier.height(16.dp))
            KeyTray(Modifier.fillMaxWidth()) {
                LabelKey(
                    "Save file",
                    {
                        panel = null
                        onSaveGpx()
                    },
                    Modifier.weight(1f),
                    WheelIcons.Download,
                )
                LabelKey(
                    "Share file",
                    {
                        panel = null
                        onShare()
                    },
                    Modifier.weight(1f),
                    WheelIcons.Share,
                )
            }
        }
        TripPanel.Edit -> EditTripSheet(
            trip = trip,
            vehicles = vehicles,
            onSave = {
                panel = null
                onSave(it)
            },
            onDismiss = { panel = null },
        )
        TripPanel.Cut -> CutTripSheet(
            trip = trip,
            neighbours = neighbours,
            onChange = {
                panel = null
                onChange(it)
            },
            onDismiss = { panel = null },
        )
        TripPanel.Delete -> DeleteTripDialog(
            trip = trip,
            onDelete = {
                panel = null
                onDelete()
            },
            onDismiss = { panel = null },
        )
        null -> Unit
    }
}
