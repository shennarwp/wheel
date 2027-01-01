package com.shennarwp.wheel.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.model.LatLng
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.NamedPlace
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.at
import com.shennarwp.wheel.core.provider.weatherAlongRoute
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.stats.StatsCalculator
import com.shennarwp.wheel.core.stats.estimate
import com.shennarwp.wheel.core.storage.GpxCodec
import com.shennarwp.wheel.data.SafFiles
import com.shennarwp.wheel.data.SharedFiles
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.MapPicture
import com.shennarwp.wheel.ui.PICTURE_MAP_SIDE
import com.shennarwp.wheel.ui.breakableTitle
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.BarPart
import com.shennarwp.wheel.ui.components.BigFigure
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CardShape
import com.shennarwp.wheel.ui.components.ChaseView
import com.shennarwp.wheel.ui.components.ControlBar
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.FrameScreenShape
import com.shennarwp.wheel.ui.components.FullMapSpeedometer
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.Key
import com.shennarwp.wheel.ui.components.KeyShape
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.KnobAction
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.LocalMapSpace
import com.shennarwp.wheel.ui.components.MapCamera
import com.shennarwp.wheel.ui.components.MapDrive
import com.shennarwp.wheel.ui.components.MapSpace
import com.shennarwp.wheel.ui.components.MapSpeedometer
import com.shennarwp.wheel.ui.components.MapWeather
import com.shennarwp.wheel.ui.components.MapWithSheet
import com.shennarwp.wheel.ui.components.OneUiColors
import com.shennarwp.wheel.ui.components.ReplayBar
import com.shennarwp.wheel.ui.components.ReplayFrame
import com.shennarwp.wheel.ui.components.ReplayPoint
import com.shennarwp.wheel.ui.components.ReplayRuler
import com.shennarwp.wheel.ui.components.RouteMap
import com.shennarwp.wheel.ui.components.RouteSpeeds
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SegmentBar
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SideAction
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.SpeedBuckets
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.TimeChart
import com.shennarwp.wheel.ui.components.TripSpeedDial
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.blackPanel
import com.shennarwp.wheel.ui.components.bucketLabel
import com.shennarwp.wheel.ui.components.buildReplayTimeline
import com.shennarwp.wheel.ui.components.card
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.elevationChartSeries
import com.shennarwp.wheel.ui.components.floating
import com.shennarwp.wheel.ui.components.glassScreen
import com.shennarwp.wheel.ui.components.hasWideCards
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.isSidewaysPhone
import com.shennarwp.wheel.ui.components.mutedInk
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.photoFade
import com.shennarwp.wheel.ui.components.replayFrameAt
import com.shennarwp.wheel.ui.components.replayHeadingAt
import com.shennarwp.wheel.ui.components.replaySecondsAt
import com.shennarwp.wheel.ui.components.speedChartSeries
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.components.wideCard
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatGpxFileName
import com.shennarwp.wheel.ui.formatHours
import com.shennarwp.wheel.ui.formatLiters
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatShare
import com.shennarwp.wheel.ui.formatSignedDuration
import com.shennarwp.wheel.ui.formatSpeed
import com.shennarwp.wheel.ui.formatTemperature
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.formatWeather
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripPicture
import com.shennarwp.wheel.ui.tripTitle
import com.shennarwp.wheel.ui.weatherIcon
import java.util.Locale
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.min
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
    val lookingUp by repository.lookingUp.collectAsStateWithLifecycle()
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
            onShowSpeeds = { showSpeeds = it },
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
                SpeedBuckets(stats.timeInSpeedBuckets, Modifier.padding(top = 4.dp))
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

/** How long the map for the picture of a trip may take. */
private const val MAP_PATIENCE_MS = 12_000L

/** The picture of a trip as others will see it, and a key to share it. */
@Composable
private fun SharedPicture(trip: Trip, onShare: (Bitmap) -> Unit) {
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

/** The distance and the time, and how much of it was at which speed. */
@Composable
private fun TripSummary(stats: TripStats) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().wideCard().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            BigFigure("Distance", formatDistance(stats.distanceMeters))
            BigFigure("Time", formatHours(stats.durationSeconds), alignment = Alignment.End)
        }
        val histogram = stats.timeInSpeedBuckets
        val last = histogram.seconds.lastIndex.coerceAtLeast(1)
        val parts = histogram.seconds.mapIndexed { index, seconds ->
            BarPart("${bucketLabel(histogram.thresholdsKmh, index)} km/h", seconds, formatDuration(seconds), OneUiColors.speed(index / last.toFloat()))
        }
        SegmentBar(parts.filter { it.amount > 0.0 }, Modifier.padding(top = 14.dp))
    }
}

/** The speeds of the trip on a dial, which follows a replay, and the most important figures beside it. */
@Composable
private fun SpeedPanel(stats: TripStats, replayKmh: () -> Double?) {
    val dialPanel = when {
        ClusterStyle.isOneUi -> Modifier.padding(top = 12.dp).wideCard().padding(horizontal = 24.dp, vertical = 14.dp)
        ClusterStyle.isModern -> Modifier.padding(top = 12.dp).card().padding(horizontal = 14.dp, vertical = 10.dp)
        ClusterStyle.isW220 -> Modifier.padding(top = 14.dp).wide().blackPanel().padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
        else -> Modifier.padding(top = 16.dp)
    }
    Row(
        dialPanel,
        horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isModern) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReplayingDial(stats, replayKmh, Modifier.weight(1f))
        // The colours of the needles. The W201 design shows them on the dial alone.
        val (averageInk, maximumInk) = when (ClusterStyle.design) {
            ClusterDesign.W201 -> null to null
            ClusterDesign.W204, ClusterDesign.W212 -> WheelColors.Ink to WheelColors.Accent
            ClusterDesign.W206 -> WheelColors.Yellow to WheelColors.Green
            ClusterDesign.W220 -> Color(0xFFEDE6DA) to WheelColors.Accent
            ClusterDesign.R50, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> WheelColors.Accent to ModernColors.Second
        }
        // Speeds of three digits stay on one line at a width of 360 dp.
        val figuresWeight = when {
            ClusterStyle.isW201 -> 1f
            ClusterStyle.isW206 -> 1.35f
            ClusterStyle.isModern -> 1.65f
            else -> 1.2f
        }
        Column(Modifier.weight(figuresWeight)) {
            ValueRow("Average", formatSpeed(stats.avgSpeedKmh), marker = averageInk)
            ValueRow("Maximum", formatSpeed(stats.maxSpeedKmh), marker = maximumInk)
            ValueRow("Climb", "${stats.elevationGainMeters.toInt()} m")
            ValueRow("Descent", "${stats.elevationLossMeters.toInt()} m", divider = false)
        }
    }
}

@Composable
private fun ReplayingDial(stats: TripStats, replayKmh: () -> Double?, modifier: Modifier) =
    TripSpeedDial(stats.avgSpeedKmh, stats.maxSpeedKmh, replayKmh(), modifier)

/** The speed on the expanded map, which redraws alone. The needle rests until the replay starts. */
@Composable
private fun ReplayingSpeedometer(frame: () -> ReplayFrame?, startUtcMs: Long, thresholdsKmh: List<Double>, isFull: Boolean, modifier: Modifier) {
    val now = frame()
    if (isFull) FullMapSpeedometer(MapDrive(now, startUtcMs), thresholdsKmh, modifier) else MapSpeedometer(now?.speedKmh ?: 0.0, now?.meters ?: 0.0, modifier)
}

/** The view of a camera behind the marker. A fast replay looks further ahead and from higher up, and turns more slowly. */
private fun chaseView(timeline: List<ReplayPoint>, seconds: Double, rate: Int): ChaseView? {
    val now = replayFrameAt(timeline, seconds) ?: return null
    return ChaseView(
        LatLng(now.lat, now.lng),
        replayHeadingAt(timeline, seconds, meters = 25.0 + 10.0 * rate),
        zoom = 17f - 0.5f * log2(rate.toFloat()),
        turnSeconds = 0.45f + 0.05f * rate,
    )
}

/** The time of the replay, which redraws alone. */
@Composable
private fun ReplayTime(seconds: () -> Double, color: Color = mutedInk()) = Caption(formatDuration(seconds()), color = color)

/** The speed at this moment of the replay, and how fast the replay is. */
@Composable
private fun ReplaySpeed(speedKmh: () -> Double?, rate: Int) =
    Text(listOfNotNull(speedKmh()?.let(::formatSpeed), "$rate×").joinToString(" · "), style = WheelType.Caption.copy(fontWeight = FontWeight.Bold))

/** How large the whole speedometer of the recording page can be on an expanded map. Null where only the small one fits. */
@Composable
private fun fullSpeedometerSize(): Dp? = fullSpeedometerSize(above = 84.dp, beside = 400.dp)

/** The same with room for what is [above] the dial and [beside] it, next to the keys of the map. */
@Composable
internal fun fullSpeedometerSize(above: Dp, beside: Dp): Dp? {
    if (isLargeScreen()) return FullSpeedometer
    if (!isLandscape()) return null
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val height = window.height - bars.calculateTopPadding() - bars.calculateBottomPadding() - above
    val sides = bars.calculateLeftPadding(LayoutDirection.Ltr) + bars.calculateRightPadding(LayoutDirection.Ltr)
    val width = window.width - sides - 108.dp - beside
    return minOf(height, width, FullSpeedometer).takeIf { it >= 220.dp }
}

private val FullSpeedometer = 320.dp

/**
 * A map on the whole screen, with the [controls] below it, or beside it in landscape. On a tablet, the title and the controls
 * are on panels over the map, and [startCorner] is the width of what the map has in its lower left corner.
 */
@Composable
internal fun ExpandedMap(
    title: String,
    onBack: () -> Unit,
    map: @Composable (Modifier) -> Unit,
    controls: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    startCorner: Dp = 0.dp,
) {
    if (isLargeScreen()) {
        LargeExpandedMap(title, onBack, map, controls, trailing, startCorner)
    } else if (ClusterStyle.isOneUi && !isLandscape()) {
        MapWithSheet(corner = { BackKey(onBack) }, map = map) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).semantics { heading() }, style = WheelType.ScreenTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    trailing?.invoke()
                }
                controls()
            }
        }
    } else if (isLandscape()) {
        Row(Modifier.fillMaxSize().pageBackground()) {
            map(Modifier.weight(1.5f).fillMaxHeight())
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .safeDrawingPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                Arrangement.SpaceBetween,
            ) {
                BackHeader(title, onBack, trailing = trailing)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { controls() }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().pageBackground().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)) { BackHeader(title, onBack, trailing = trailing) }
            map(Modifier.fillMaxWidth().weight(1f))
            Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) { controls() }
        }
    }
}

@Composable
private fun LargeExpandedMap(
    title: String,
    onBack: () -> Unit,
    map: @Composable (Modifier) -> Unit,
    controls: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)?,
    startCorner: Dp,
) {
    var titleHeight by remember { mutableStateOf(0.dp) }
    var controlsHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    // Whether the panel with the controls leaves the lower corners free.
    val hasDial = startCorner > 0.dp
    val between = LocalConfiguration.current.screenWidthDp.dp - (if (hasDial) startCorner + 28.dp else 240.dp) * 2
    val hasCorners = between >= if (hasDial) 520.dp else ControlsWidth
    val controlsWidth = if (hasCorners) minOf(between, ControlsWidth) else ControlsWidth
    // Without free corners, the dial stands above the controls. The route is then beside it, or above it on an upright tablet.
    val isBesideDial = hasCorners || isLandscape()
    val barHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val space = MapSpace(
        free = PaddingValues(
            start = if (isBesideDial) startCorner else 0.dp,
            top = titleHeight,
            end = if (hasCorners) 80.dp else 0.dp,
            bottom = if (isBesideDial) controlsHeight else controlsHeight + startCorner,
        ),
        cornerBottom = if (hasCorners) barHeight else controlsHeight,
    )
    Box(Modifier.fillMaxSize().pageBackground()) {
        // The map shows its whole route once, so it has to know its space from the start.
        if (titleHeight > 0.dp && controlsHeight > 0.dp) {
            CompositionLocalProvider(LocalMapSpace provides space) { map(Modifier.matchParentSize()) }
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { titleHeight = with(density) { it.height.toDp() } }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                .padding(start = 16.dp, top = 8.dp)
                .widthIn(max = 440.dp)
                .mapPanel()
                .padding(8.dp),
        ) { BackHeader(title, onBack, trailing = trailing) }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { controlsHeight = with(density) { it.height.toDp() } }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(16.dp)
                .widthIn(max = controlsWidth)
                .fillMaxWidth()
                .mapPanel()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        ) { controls() }
    }
}

/** Where the keys of an expanded map are. On a sideways phone, the navigation buttons can be beside them. */
@Composable
internal fun expandedMapKeys(): Modifier =
    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)).padding(end = 16.dp, bottom = 16.dp)

/** How wide the area of these points is for its height, as a map shows it. */
internal fun widthToHeight(points: List<GeoPoint>): Float {
    if (points.isEmpty()) return 1f
    val south = points.minOf { it.lat }
    val north = points.maxOf { it.lat }
    val width = (points.maxOf { it.lng } - points.minOf { it.lng }) * cos(Math.toRadians((south + north) / 2))
    return (width / (north - south).coerceAtLeast(1e-6)).toFloat().coerceIn(0.01f, 100f)
}

/**
 * A map on the whole screen of a sideways phone, with the title and a row of [controls] on panels over it. A tap on the map hides them and its keys.
 * [shape] is how wide the shown routes are for their height. They get the space next to the title or the one below it, where they are larger.
 * [startCorner] is the width of what the map has in its lower left corner.
 */
@Composable
internal fun SidewaysMap(
    title: String,
    onBack: () -> Unit,
    shape: Float,
    map: @Composable (Modifier) -> Unit,
    startCorner: Dp = 0.dp,
    controls: (@Composable () -> Unit)?,
) {
    var showPanels by rememberSaveable { mutableStateOf(true) }
    var titleSize by remember { mutableStateOf(DpSize.Zero) }
    var controlsHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    // What the dial takes at the left and the keys at the right.
    val start = sides.calculateLeftPadding(LayoutDirection.Ltr) + if (startCorner > 0.dp) startCorner + 24.dp else 12.dp
    val end = sides.calculateRightPadding(LayoutDirection.Ltr) + 84.dp
    val barHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize().pageBackground()) {
        val bottom = if (controls == null) barHeight else controlsHeight
        fun routeHeight(from: Dp, top: Dp) = min((maxWidth - from - end - RouteMargin).value / shape, (maxHeight - top - bottom - RouteMargin).value)
        val beside = maxOf(start, titleSize.width)
        val isBeside = routeHeight(beside, 0.dp) > routeHeight(start, titleSize.height)
        val free = if (isBeside) PaddingValues(beside, 0.dp, end, bottom) else PaddingValues(start, titleSize.height, end, bottom)
        // The map shows its whole route once, so it has to know its space from the start.
        if (titleSize.height > 0.dp && (controls == null || controlsHeight > 0.dp)) {
            CompositionLocalProvider(LocalMapSpace provides MapSpace(free, cornerBottom = barHeight, showsKeys = showPanels, onTap = { showPanels = !showPanels })) { map(Modifier.matchParentSize()) }
        }
        AnimatedVisibility(showPanels, Modifier.align(Alignment.TopStart), enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .onSizeChanged { titleSize = with(density) { DpSize(it.width.toDp(), it.height.toDp()) } }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                    .padding(start = 12.dp, top = 4.dp)
                    .widthIn(max = 300.dp)
                    .width(IntrinsicSize.Max)
                    .mapPanel()
                    .padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            ) { BackHeader(title, onBack, WheelType.ScreenTitle.copy(fontSize = 18.sp)) }
        }
        if (controls != null) {
            AnimatedVisibility(showPanels, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                Box(
                    Modifier
                        .onSizeChanged { controlsHeight = with(density) { it.height.toDp() } }
                        .padding(start = start, end = end, bottom = barHeight + 12.dp)
                        .fillMaxWidth()
                        .mapPanel()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) { controls() }
            }
        }
    }
}

/** What a route leaves free around itself on a map, for its labels. */
private val RouteMargin = 110.dp

internal val SmallSpeedometer = 112.dp

private val ControlsWidth = 720.dp

/** A panel over a map, which gets no touches from it. */
@Composable
internal fun Modifier.mapPanel(): Modifier {
    if (ClusterStyle.isOneUi) return floating().pointerInput(Unit) {}
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 24.dp else 16.dp)
    return clip(shape).pageBackground().border(1.dp, WheelColors.PanelBorder, shape).pointerInput(Unit) {}
}

@Composable
private fun ReplayControls(
    seconds: () -> Double,
    totalSeconds: Double,
    playing: Boolean,
    rate: Int,
    onPlayPause: () -> Unit,
    onSeek: (Double) -> Unit,
    onRate: (Int) -> Unit,
    inRow: Boolean = false,
    speedKmh: () -> Double? = { null },
) {
    val rates = listOf(1, 2, 4, 8, 16)
    val index = rates.indexOf(rate).coerceAtLeast(0)
    if (inRow) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            IconKey(
                if (playing) WheelIcons.Pause else WheelIcons.Play,
                if (playing) "Pause replay" else "Play replay",
                onPlayPause,
                width = 48.dp,
                height = 48.dp,
                contentColor = WheelColors.Accent,
            )
            ReplayTime(seconds, WheelColors.Ink)
            ReplayRuler(seconds, totalSeconds, onSeek, Modifier.weight(1f))
            Caption(formatDuration(totalSeconds))
            // Back to normal speed after the fastest one.
            Key(
                { onRate(rates[(index + 1) % rates.size]) },
                Modifier.size(56.dp, 44.dp),
                description = "Replay speed ${rates[index]}×",
                shape = if (ClusterStyle.isW206) CircleShape else KeyShape,
                outlined = ClusterStyle.isW206,
            ) { Text("${rates[index]}×", Modifier.clearAndSetSemantics {}, style = WheelType.BodyBold, maxLines = 1) }
        }
        return
    }
    if (ClusterStyle.isOneUi) {
        Column(Modifier.padding(top = 8.dp)) {
            ReplayRuler(seconds, totalSeconds, onSeek)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                ReplayTime(seconds)
                ReplaySpeed(speedKmh, rates[index])
                Caption(formatDuration(totalSeconds))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                IconKey(WheelIcons.Slower, "Slower", { onRate(rates[index - 1]) }, enabled = index > 0)
                Key(onPlayPause, Modifier.size(60.dp), KeyTone.Primary, description = if (playing) "Pause replay" else "Play replay", shape = CircleShape) {
                    Icon(if (playing) WheelIcons.Pause else WheelIcons.Play, contentDescription = null, Modifier.size(26.dp))
                }
                IconKey(WheelIcons.Faster, "Faster", { onRate(rates[index + 1]) }, enabled = index < rates.lastIndex)
            }
        }
        return
    }
    if (ClusterStyle.isW212) {
        Column(Modifier.padding(top = 14.dp)) {
            ReplayRuler(seconds, totalSeconds, onSeek)
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), Arrangement.SpaceBetween) {
                ReplayTime(seconds, WheelColors.Ink)
                Caption(formatDuration(totalSeconds))
            }
            KeyTray(Modifier.fillMaxWidth()) {
                LabelKey(if (playing) "Pause" else "Replay", onPlayPause, Modifier.weight(1f), if (playing) WheelIcons.Pause else WheelIcons.Play, height = 48.dp)
                // Back to normal speed after the fastest one.
                Key({ onRate(rates[(index + 1) % rates.size]) }, Modifier.size(84.dp, 48.dp), description = "Replay speed ${rates[index]}×") {
                    Text("${rates[index]}×", Modifier.clearAndSetSemantics {}, style = WheelType.BodyBold, maxLines = 1)
                }
            }
        }
        return
    }
    if (ClusterStyle.isModern) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Key(
                onPlayPause,
                Modifier.size(52.dp),
                KeyTone.Primary,
                description = if (playing) "Pause replay" else "Play replay",
            ) { Icon(if (playing) WheelIcons.Pause else WheelIcons.Play, contentDescription = null, Modifier.size(22.dp)) }
            Column(Modifier.weight(1f)) {
                ReplayRuler(seconds, totalSeconds, onSeek)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    ReplayTime(seconds, WheelColors.Ink)
                    Caption(formatDuration(totalSeconds))
                }
            }
            // Back to normal speed after the fastest one.
            Key(
                { onRate(rates[(index + 1) % rates.size]) },
                Modifier.size(60.dp, 44.dp),
                description = "Replay speed ${rates[index]}×",
            ) { Text("${rates[index]}×", Modifier.clearAndSetSemantics {}, style = WheelType.BodyBold, maxLines = 1) }
        }
        return
    }
    if (!ClusterStyle.isW201) {
        Column(if (ClusterStyle.isW220) Modifier else Modifier.padding(top = 8.dp)) {
            if (ClusterStyle.isW220) {
                ReplayBar(seconds, totalSeconds, onSeek)
            } else {
                ReplayRuler(seconds, totalSeconds, onSeek)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ReplayTime(seconds)
                    Caption(formatDuration(totalSeconds))
                }
            }
            ControlBar(
                knob = KnobAction(
                    "${rates[index]}×",
                    if (playing) WheelIcons.Pause else WheelIcons.Play,
                    WheelColors.Accent,
                    (if (playing) "Pause replay" else "Play replay") + ", speed ${rates[index]}×",
                    longLabel = "${if (playing) "Pause" else "Play"} ${rates[index]}×",
                    onClick = onPlayPause,
                ),
                modifier = Modifier.edgeToEdge(8.dp).padding(top = 6.dp),
                left = SideAction("Slower", WheelIcons.Slower, enabled = index > 0) { onRate(rates[index - 1]) },
                right = SideAction("Faster", WheelIcons.Faster, enabled = index < rates.lastIndex) { onRate(rates[index + 1]) },
                knobSize = 92.dp,
            )
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyTray {
            IconKey(
                if (playing) WheelIcons.Pause else WheelIcons.Play,
                if (playing) "Pause replay" else "Play replay",
                onPlayPause,
                width = 46.dp,
                height = 46.dp,
                tone = KeyTone.Primary,
            )
        }
        Column(Modifier.weight(1f)) {
            ReplayRuler(seconds, totalSeconds, onSeek)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ReplayTime(seconds)
                Caption(formatDuration(totalSeconds))
            }
        }
        Thumbwheel(
            description = "Replay speed",
            previous = rates.getOrNull(index - 1)?.let { "$it×" },
            current = "${rates[index]}×",
            next = rates.getOrNull(index + 1)?.let { "$it×" },
            onStep = { direction -> rates.getOrNull(index + direction)?.let(onRate) },
            width = 56.dp,
            height = 64.dp,
            textSize = 17f,
            sideTextSize = 12f,
        )
    }
}

@Composable
private fun TripDetails(
    trip: Trip,
    stats: TripStats,
    vehicles: List<Vehicle>,
    startPlace: NamedPlace?,
    endPlace: NamedPlace?,
    isLookingUp: Boolean,
    newRoadMeters: Double?,
    fuelLog: FuelLog?,
    onEditPlace: (NamedPlace) -> Unit,
) {
    val isViewer = LocalIsViewer.current
    // Tapping an end of the trip names the place, or changes the one that is there.
    @Composable
    fun EndRow(label: String, address: String?, place: NamedPlace?, point: GeoPoint?) = ValueRow(
        label,
        listOfNotNull(place?.name, address).joinToString("\n").ifEmpty { if (isLookingUp) "Looking up…" else "Not looked up" },
        onClick = point?.takeIf { !isViewer }?.let { { onEditPlace(place ?: newPlace(it)) } },
    )
    Section("Details", Modifier.padding(top = 16.dp), titleOnCard = true) {
        EndRow("From", trip.startAddress, startPlace, trip.startPoint?.geoPoint)
        EndRow("To", trip.endAddress, endPlace, trip.endPoint?.geoPoint)
        if (trip.countries.isNotEmpty()) ValueRow("Countries", trip.countries.joinToString(", ", transform = ::formatCountry))
        if (newRoadMeters != null) {
            // Less than this is a parking space or the other side of a road.
            val isAny = newRoadMeters >= 100.0
            ValueRow("New roads", if (isAny) "${formatDistance(newRoadMeters)} (${formatShare(newRoadMeters, stats.distanceMeters)})" else "None")
        }
        trip.weather?.let { weather ->
            val isNight = trip.startPoint?.let { Sun.isDown(trip.startUtcMs, it.geoPoint) } == true
            ValueRow("Weather") {
                Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp, Alignment.End), Alignment.CenterVertically) {
                    Icon(weatherIcon(weather.kind, isNight), contentDescription = null, Modifier.size(28.dp), mutedInk())
                    Text(
                        "${formatWeather(weather)}\nWind ${formatSpeed(weather.maxWindKmh)}",
                        style = WheelType.RowBold.onSurface(),
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        val vehicle = when (val id = trip.vehicleId) {
            null -> "None"
            else -> vehicles.firstOrNull { it.id == id }?.let(::formatVehicleName) ?: "Deleted vehicle"
        }
        ValueRow("Vehicle", vehicle)
        fuelLog?.estimate(stats.distanceMeters / 1_000, trip.localDate)?.let { fuel ->
            ValueRow("Fuel, estimated", listOfNotNull(formatLiters(fuel.liters), fuel.price?.let { formatMoney(it, fuel.currency) }).joinToString(", "))
        }
        val eta = trip.etaSeconds
        if (eta == null) {
            ValueRow("ETA", "Not computed", divider = false)
        } else {
            ValueRow("ETA", formatDuration(eta.toDouble()))
            val difference = stats.durationSeconds - eta
            val percent = if (eta > 0) String.format(Locale.ROOT, " (%+.0f%%)", difference / eta * 100.0) else ""
            ValueRow("Against the ETA", formatSignedDuration(difference) + percent, divider = false)
        }
    }
}

@Composable
private fun OverspeedDetails(trip: Trip) {
    val overspeed = trip.overspeed ?: return
    Section("Over the speed limit", Modifier.padding(top = 16.dp), titleOnCard = true) {
        if (overspeed.analyzedSeconds <= 0.0) {
            Caption("No roads on this trip have a speed limit in the data.", Modifier.padding(top = 4.dp))
            return@Section
        }
        ValueRow("Time", formatDuration(overspeed.overLimitSeconds))
        ValueRow("Distance", formatDistance(overspeed.overLimitDistanceMeters))
        ValueRow("Most over the limit", formatSpeed(overspeed.maxOverageKmh))
        ValueRow(
            "Checked",
            "${formatDistance(overspeed.analyzedDistanceMeters)}, ${formatDuration(overspeed.analyzedSeconds)}",
            divider = false,
        )
    }
}

/** Marks a trip, to find it again under "Starred" in the list of all trips. */
@Composable
private fun StarToggle(isStarred: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .toggleable(isStarred, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 20.dp), role = Role.Checkbox, onValueChange = onChange)
            .semantics { contentDescription = "Star" },
        contentAlignment = Alignment.Center,
    ) { Star(isStarred) }
}

@Composable
private fun Star(isStarred: Boolean, modifier: Modifier = Modifier) = Icon(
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
