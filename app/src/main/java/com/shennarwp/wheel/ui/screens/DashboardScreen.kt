package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.R
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CardShape
import com.shennarwp.wheel.ui.components.ControlBar
import com.shennarwp.wheel.ui.components.DayRing
import com.shennarwp.wheel.ui.components.DistanceDial
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.FigureStack
import com.shennarwp.wheel.ui.components.FuelKey
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.Key
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.KnobAction
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LargeKeyText
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.ModernKeyText
import com.shennarwp.wheel.ui.components.ModernTotals
import com.shennarwp.wheel.ui.components.OnScreen
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.ParkingKey
import com.shennarwp.wheel.ui.components.ParkingKeyMargin
import com.shennarwp.wheel.ui.components.R50DistanceDial
import com.shennarwp.wheel.ui.components.ScreenTitle
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.SideAction
import com.shennarwp.wheel.ui.components.SlitLamp
import com.shennarwp.wheel.ui.components.SquareClock
import com.shennarwp.wheel.ui.components.TitledScreen
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.TripTile
import com.shennarwp.wheel.ui.components.W204DistanceDial
import com.shennarwp.wheel.ui.components.W206DistanceDial
import com.shennarwp.wheel.ui.components.W212DistanceDial
import com.shennarwp.wheel.ui.components.W220DistanceDial
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.card
import com.shennarwp.wheel.ui.components.drawParkingSign
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.hasWideCards
import com.shennarwp.wheel.ui.components.horizon
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.raised
import com.shennarwp.wheel.ui.components.screenDivider
import com.shennarwp.wheel.ui.components.screenGlass
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.components.wideCard
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatHours
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import com.shennarwp.wheel.ui.tripStart
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    repository: WheelRepository,
    onStartTrip: () -> Unit,
    onOpenRecording: () -> Unit,
    onSpeedLimits: () -> Unit,
    onOpenTrip: (String) -> Unit,
    onParkedCar: () -> Unit,
    onFuelPrices: () -> Unit,
    showsHints: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val status by RecordingController.status.collectAsStateWithLifecycle()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val trips by produceState<List<Trip>?>(initialValue = null, repository, dataVersion) {
        value = repository.listTripSummaries()
    }
    val suggestsLimits by produceState(initialValue = false, repository, dataVersion) {
        value = !repository.hasMaxspeedIndex() && runCatching { !repository.loadSettings().speedLimitHintClosed }.getOrDefault(false)
    }
    val isParked by produceState(initialValue = false, repository, dataVersion) {
        value = runCatching { repository.parkedCar() }.getOrNull() != null
    }
    val isFuelLow by produceState(initialValue = false, repository, dataVersion) {
        value = runCatching { repository.usualFuel().isLow }.getOrDefault(false)
    }
    DashboardContent(
        trips,
        status,
        repository::loadRoutePreview,
        onStartTrip,
        onOpenRecording,
        onOpenTrip,
        limitHint = if (suggestsLimits && showsHints) {
            LimitHint(onSpeedLimits) { scope.launch { repository.closeSpeedLimitHint() } }
        } else {
            null
        },
        // While driving, the car is not parked.
        onParkedCar = onParkedCar.takeIf { isParked && !status.isRecording && !status.isFinalizing },
        onFuelPrices = onFuelPrices,
        isFuelLow = isFuelLow,
    )
}

/** Suggests to download the speed limits until that is done or the suggestion is closed. */
internal class LimitHint(val onOpen: () -> Unit, val onClose: () -> Unit)

@Composable
internal fun DashboardContent(
    trips: List<Trip>?,
    status: RecordingStatus,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onStartTrip: () -> Unit,
    onOpenRecording: () -> Unit,
    onOpenTrip: (String) -> Unit,
    limitHint: LimitHint? = null,
    onParkedCar: (() -> Unit)? = null,
    onFuelPrices: () -> Unit = {},
    isFuelLow: Boolean = false,
) {
    val context = LocalContext.current
    val isViewer = LocalIsViewer.current
    val landscape = isLandscape()
    val allTrips = trips.orEmpty()
    val last30Threshold = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
    val last30 = allTrips.filter { it.startUtcMs >= last30Threshold }

    // Upright, the round dials of the W204 and W206 designs leave a free corner for the parking sign.
    val parksBesideDial = !landscape && (ClusterStyle.isW204 || ClusterStyle.isW206)
    val titleKeys = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            onParkedCar?.takeIf { !parksBesideDial }?.let { ParkingKey(it) }
            FuelKey(onFuelPrices, isFuelLow)
        }
    }
    val besideDial: @Composable BoxScope.() -> Unit = {
        onParkedCar?.takeIf { parksBesideDial }?.let {
            ParkingKey(it, Modifier.align(Alignment.BottomEnd).offset(x = ParkingKeyMargin))
        }
    }

    if (ClusterStyle.isOneUi) {
        val today = LocalDate.now()
        val byDay = allTrips.groupBy { tripStart(it).toLocalDate() }
        val days = (29L downTo 0L).map { byDay[today.minusDays(it)].orEmpty() }
        val recent = days.flatten()
        WheelPage(
            header = { PageTitle("Wheel", titleKeys) },
            footer = if (isViewer) null else ({ ModernHomeKeys(status, onStartTrip, onOpenRecording) }),
            scrolls = false,
            second = { OneUiRecentTrips(trips, limitHint, loadRoute, onOpenTrip, Modifier.weight(1f).padding(top = if (landscape) 0.dp else 14.dp)) },
        ) {
            // Upright, it leaves the room for some trips.
            val largest = LocalConfiguration.current.screenHeightDp.dp * 0.39f
            Box(Modifier.fillMaxWidth().then(if (landscape) Modifier.weight(1f) else Modifier), Alignment.Center) {
                DayRing(
                    days.map { day -> day.sumOf { it.stats?.distanceMeters ?: 0.0 } },
                    formatCount(recent.size, "trip"),
                    formatHours(recent.sumOf { it.stats?.durationSeconds ?: 0.0 }),
                    if (landscape) Modifier else Modifier.widthIn(max = largest),
                )
            }
        }
        return
    }

    if (ClusterStyle.isW212) {
        WheelPage(
            header = { PageTitle("Wheel") { SquareClock(Modifier.padding(top = 4.dp).size(60.dp)) } },
            footer = {
                KeyTray(Modifier.fillMaxWidth()) {
                    val side = Modifier.size(62.dp, HomeKeyHeight)
                    if (onParkedCar != null && !status.isRecording) {
                        Key(onParkedCar, side, description = "Parked car") { Canvas(Modifier.size(28.dp)) { drawParkingSign(size.width) } }
                    }
                    if (isViewer) Spacer(Modifier.weight(1f)) else W212HomeKeys(status, onStartTrip, onOpenRecording)
                    Key(onFuelPrices, side, description = if (isFuelLow) "Fuel prices, the tank is nearly empty" else "Fuel prices", contentColor = if (isFuelLow) WheelColors.Warning else WheelColors.Ink) {
                        Icon(WheelIcons.Fuel, contentDescription = null, Modifier.size(26.dp))
                    }
                }
            },
            scrolls = false,
            second = {
                Column(Modifier.weight(1f).padding(top = if (landscape && !isLargeScreen()) 0.dp else 16.dp)) {
                    limitHint?.let { LimitHintCard(it, Modifier.padding(bottom = 10.dp)) }
                    if (trips != null) BoxWithConstraints {
                        // A screen without a row is not worth its frame.
                        if (maxHeight < 98.dp * LocalDensity.current.fontScale) return@BoxWithConstraints
                        TitledScreen("Recent trips", isLow = true) {
                            if (trips.isEmpty()) Caption(noTrips(), Modifier.padding(12.dp)) else TripRows(trips, loadRoute, onOpenTrip, Modifier)
                        }
                    }
                }
            },
        ) {
            // Upright, it leaves the room for two trips with long names. The configuration counts the system bars on some phones only.
            val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            val largest = window * if (limitHint != null) 0.29f else if (isLowScreen()) 0.3f else 0.32f
            Box(Modifier.fillMaxWidth().then(if (landscape) Modifier.weight(1f).padding(bottom = 14.dp) else Modifier.raised(14.dp)), Alignment.Center) {
                W212DistanceDial(
                    last30.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    last30.size,
                    allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    if (landscape) Modifier else Modifier.widthIn(max = largest),
                )
            }
        }
        return
    }

    if (ClusterStyle.isR50) {
        WheelPage(
            header = { PageTitle("Wheel", titleKeys) },
            footer = if (isViewer) null else ({ ModernHomeKeys(status, onStartTrip, onOpenRecording) }),
            scrolls = false,
            second = { R50RecentTrips(trips, limitHint, loadRoute, onOpenTrip, Modifier.weight(1f).padding(top = if (landscape) 0.dp else 16.dp)) },
        ) {
            // Upright, it leaves the room for some trips.
            val largest = LocalConfiguration.current.screenHeightDp.dp * if (limitHint != null) 0.27f else if (isLowScreen()) 0.33f else 0.38f
            Box(Modifier.fillMaxWidth().then(if (landscape) Modifier.weight(1f).padding(bottom = 14.dp) else Modifier.padding(top = 6.dp)), Alignment.Center) {
                R50DistanceDial(
                    last30.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    last30.size,
                    allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    if (landscape) Modifier else Modifier.widthIn(max = largest),
                )
            }
        }
        return
    }

    if (ClusterStyle.isModern) {
        WheelPage(
            header = { ModernHomeTitle(titleKeys) },
            footer = if (isViewer) null else ({ ModernHomeKeys(status, onStartTrip, onOpenRecording) }),
            scrolls = false,
            second = {
                RecentTrips(trips, limitHint, loadRoute, onOpenTrip, Modifier.weight(1f).padding(top = if (landscape) 0.dp else 8.dp))
            },
        ) {
            ModernTotals(
                last30.sumOf { it.stats?.distanceMeters ?: 0.0 },
                formatCount(last30.size, "trip"),
                allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 },
                formatCount(allTrips.size, "trip"),
                Modifier.padding(top = 10.dp).fillMaxWidth().then(if (landscape) Modifier.weight(1f) else Modifier),
            )
        }
        return
    }

    if (ClusterStyle.isW220) {
        val control = @Composable { HomeControl(status, onStartTrip, onOpenRecording) }
        WheelPage(
            header = { PageTitle("Wheel", titleKeys) },
            scrolls = false,
            second = {
                Column(Modifier.weight(1f).padding(top = if (landscape) 4.dp else 14.dp, bottom = 14.dp)) {
                    limitHint?.let { LimitHintCard(it, Modifier.padding(bottom = 12.dp)) }
                    Column(Modifier.weight(1f).wide().bezel()) {
                        Column(Modifier.weight(1f).fillMaxWidth().screenGlass()) {
                            OnScreen {
                                ScreenTitle("Recent trips")
                                if (trips?.isEmpty() == true) Caption(noTrips(), Modifier.padding(12.dp))
                                if (trips != null) TripRows(trips, loadRoute, onOpenTrip, Modifier.weight(1f))
                            }
                        }
                        if (!isViewer) Box(Modifier.padding(top = 7.dp)) { control() }
                    }
                }
            },
        ) {
            // Upright, the dial leaves at least half of the screen to the trips and the keys.
            val largest = LocalConfiguration.current.screenHeightDp.dp * if (isLowScreen()) 0.33f else 0.38f
            BoxWithConstraints(if (landscape) Modifier.weight(1f).padding(bottom = 14.dp) else Modifier.overMargins()) {
                W220DistanceDial(
                    last30.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    last30.size,
                    allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    allTrips.size,
                    if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(minOf(maxWidth * 0.83f, largest)),
                )
            }
        }
        return
    }

    if (!ClusterStyle.isW201) {
        val control = @Composable { HomeControl(status, onStartTrip, onOpenRecording) }
        WheelPage(
            header = { PageTitle("Wheel", titleKeys) },
            footer = if (landscape || isViewer) null else control,
            scrolls = false,
            second = {
                val fills = landscape || ClusterStyle.isW204
                RecentTrips(
                    trips,
                    limitHint,
                    loadRoute,
                    onOpenTrip,
                    (if (fills) Modifier.weight(1f) else Modifier).padding(top = if (landscape) 0.dp else 10.dp),
                )
                if (landscape && !isViewer) Box(Modifier.padding(vertical = 10.dp)) { control() }
            },
        ) {
            // Upright, the dial leaves at least half of the screen to the trips and the keys.
            val dial = if (landscape) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().raised(20.dp)
            val screenHeight = LocalConfiguration.current.screenHeightDp.dp
            if (ClusterStyle.isW206) {
                // Upright, the dial takes what the total, the trips and the keys leave.
                val space = if (landscape) dial else Modifier.weight(1f, fill = false).then(dial)
                Box(space.horizon(), contentAlignment = Alignment.Center) {
                    W206DistanceDial(
                        last30.sumOf { it.stats?.distanceMeters ?: 0.0 },
                        last30.size,
                        if (landscape) Modifier else Modifier.widthIn(max = 300.dp),
                    )
                    besideDial()
                }
                FigureStack(
                    String.format(Locale.ROOT, "%.1f", allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 } / 1_000.0),
                    formatCount(allTrips.size, "trip"),
                    26f,
                    17f,
                    Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.72f).padding(bottom = if (landscape) 10.dp else 0.dp),
                )
                return@WheelPage
            }
            val largest = screenHeight * 0.38f
            Box(dial, contentAlignment = Alignment.Center) {
                W204DistanceDial(
                    last30.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    last30.size,
                    allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 },
                    allTrips.size,
                    if (landscape) Modifier.padding(bottom = 14.dp) else Modifier.widthIn(max = largest),
                )
                besideDial()
            }
        }
        return
    }

    val homeKeys = @Composable {
        KeyTray(Modifier.fillMaxWidth()) {
            if (status.isRecording) {
                OpenRecordingKey(status, onOpenRecording, Modifier.weight(1f))
                IconKey(
                    WheelIcons.Stop,
                    "Stop trip",
                    { RecordingController.stop(context) },
                    width = 66.dp,
                    height = 54.dp,
                    tone = KeyTone.Danger,
                    enabled = !status.isFinalizing,
                )
            } else {
                LabelKey(
                    "Start trip",
                    onStartTrip,
                    Modifier.weight(1f),
                    WheelIcons.Play,
                    KeyTone.Primary,
                    height = 54.dp,
                    textStyle = LargeKeyText,
                )
            }
        }
    }
    WheelPage(
        header = { PageTitle("Wheel", titleKeys) },
        footer = if (isViewer) null else homeKeys,
        scrolls = false,
        second = {
            RecentTrips(
                trips,
                limitHint,
                loadRoute,
                onOpenTrip,
                Modifier.weight(1f).padding(top = if (landscape) 0.dp else 14.dp),
            )
        },
    ) {
        Totals(
            allTrips,
            last30,
            if (landscape) Modifier.weight(1f) else Modifier.padding(top = 8.dp),
            compact = landscape,
        )
    }
}

@Composable
private fun ModernHomeTitle(action: (@Composable () -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_wheel_mono), contentDescription = null, Modifier.size(38.dp), WheelColors.Accent)
        Text("Wheel", style = WheelType.PageTitle, modifier = Modifier.weight(1f).semantics { heading() })
        action?.invoke()
    }
}

/** Starts a trip. While recording, one key opens the recording and the other one stops it. */
@Composable
private fun ModernHomeKeys(status: RecordingStatus, onStartTrip: () -> Unit, onOpenRecording: () -> Unit) {
    val context = LocalContext.current
    if (!status.isRecording) {
        LabelKey("Start trip", onStartTrip, Modifier.fillMaxWidth(), WheelIcons.Play, KeyTone.Primary, textStyle = ModernKeyText)
        return
    }
    val elapsed = formatDuration(rememberElapsedSeconds(status).toDouble())
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Key(onOpenRecording, Modifier.weight(1f).height(56.dp), description = "Open recording, $elapsed") {
            Box(Modifier.size(12.dp).background(WheelColors.Accent, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(elapsed, Modifier.clearAndSetSemantics {}, style = ModernKeyText, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Icon(WheelIcons.Chevron, contentDescription = null, Modifier.size(20.dp))
        }
        LabelKey(
            if (status.isFinalizing) "Saving trip" else "Stop trip",
            { RecordingController.stop(context) },
            Modifier.weight(1.15f),
            WheelIcons.Stop,
            if (ClusterStyle.isR50) KeyTone.Danger else KeyTone.Primary,
            textStyle = ModernKeyText,
            enabled = !status.isFinalizing,
        )
    }
}

private val HomeKeyHeight = 54.dp

/** The keys for the recording, between the others of the row. */
@Composable
private fun RowScope.W212HomeKeys(status: RecordingStatus, onStartTrip: () -> Unit, onOpenRecording: () -> Unit) {
    val context = LocalContext.current
    if (!status.isRecording) {
        LabelKey("Start trip", onStartTrip, Modifier.weight(1f), WheelIcons.Play, KeyTone.Primary, height = HomeKeyHeight, textStyle = ModernKeyText)
        return
    }
    val elapsed = formatDuration(rememberElapsedSeconds(status).toDouble())
    Key(onOpenRecording, Modifier.weight(1f).height(HomeKeyHeight), description = "Open recording, $elapsed") {
        SlitLamp(lit = true)
        Spacer(Modifier.width(9.dp))
        Text(elapsed, Modifier.clearAndSetSemantics {}, style = ModernKeyText, maxLines = 1)
    }
    LabelKey(
        if (status.isFinalizing) "Saving" else "Stop",
        { RecordingController.stop(context) },
        Modifier.weight(1f),
        WheelIcons.Stop,
        height = HomeKeyHeight,
        textStyle = ModernKeyText,
        enabled = !status.isFinalizing,
    )
}

/** The start key of the W204 and W206 designs. While recording it stops the trip, and the right key opens the recording. */
@Composable
private fun HomeControl(
    status: RecordingStatus,
    onStartTrip: () -> Unit,
    onOpenRecording: () -> Unit,
) {
    val context = LocalContext.current
    val elapsed = formatDuration(rememberElapsedSeconds(status).toDouble())
    ControlBar(
        knob = if (status.isRecording) {
            KnobAction(
                if (status.isFinalizing) "Saving" else "Stop",
                WheelIcons.Stop,
                WheelColors.Red,
                if (status.isFinalizing) "Saving trip" else "Stop trip",
                enabled = !status.isFinalizing,
                longLabel = if (status.isFinalizing) "Saving" else "Stop trip",
            ) { RecordingController.stop(context) }
        } else {
            KnobAction("Start", WheelIcons.Play, WheelColors.Accent, "Start trip", longLabel = "Start trip", onClick = onStartTrip)
        },
        modifier = Modifier.edgeToEdge(8.dp),
        right = if (status.isRecording) {
            SideAction(elapsed, WheelIcons.Dial, selected = true, description = "Open recording, $elapsed", onClick = onOpenRecording)
        } else {
            null
        },
        blanks = true,
        knobSize = if (isLandscape() || (ClusterStyle.isW220 && isLowScreen())) 92.dp else 108.dp,
    )
}

/** True for screens where the dial and the keys give up some height to the trips. */
@Composable
private fun isLowScreen() = LocalConfiguration.current.screenHeightDp < 700

@Composable
private fun Totals(allTrips: List<Trip>, last30: List<Trip>, modifier: Modifier, compact: Boolean) {
    Row(modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        DistanceDial(last30.sumOf { it.stats?.distanceMeters ?: 0.0 }, Modifier.weight(2f, fill = false))
        Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 18.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Caption("Last 30 days")
                TripCount(last30.size, compact)
            }
            Column {
                Caption("All time, km", Modifier.padding(bottom = 6.dp))
                DistanceDrums(allTrips.sumOf { it.stats?.distanceMeters ?: 0.0 }, digits = 5, size = DrumSize.Small)
            }
            TripCount(allTrips.size, compact)
        }
    }
}

@Composable
private fun RecentTrips(
    trips: List<Trip>?,
    limitHint: LimitHint?,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onOpenTrip: (String) -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        limitHint?.let { LimitHintCard(it, Modifier.padding(bottom = 10.dp)) }
        SectionTitle("Recent trips", if (ClusterStyle.isW204 || ClusterStyle.isW206) Modifier else Modifier.padding(vertical = 6.dp))
        // Upright, the dial above leaves the room for one row of tiles.
        if (ClusterStyle.isW206 && !isLandscape()) {
            Box(Modifier.heightIn(min = TileHeight)) {
                if (trips?.isEmpty() == true) Caption(noTrips(), Modifier.padding(top = 8.dp)) else TripTiles(trips.orEmpty(), 0, loadRoute, onOpenTrip)
            }
            return@Column
        }
        if (trips == null) return@Column
        if (trips.isEmpty()) {
            Caption(noTrips(), Modifier.padding(top = 8.dp))
        }
        if (ClusterStyle.isW206) {
            BoxWithConstraints(Modifier.weight(1f)) {
                if (maxHeight >= TileHeight) {
                    FittingRows((trips.size + TILES - 1) / TILES, Modifier) { row -> TripTiles(trips, row, loadRoute, onOpenTrip) }
                } else {
                    TripRows(trips, loadRoute, onOpenTrip, Modifier)
                }
            }
            return@Column
        }
        TripRows(trips, loadRoute, onOpenTrip, Modifier.weight(1f))
    }
}

/** As many trips as fit on one card, which also has the totals. */
@Composable
private fun OneUiRecentTrips(trips: List<Trip>?, limitHint: LimitHint?, loadRoute: suspend (String) -> List<TrackSegment>, onOpenTrip: (String) -> Unit, modifier: Modifier) {
    Column(modifier) {
        limitHint?.let { LimitHintCard(it, Modifier.padding(bottom = 10.dp)) }
        if (trips == null) return@Column
        Column(Modifier.wideCard().padding(top = 16.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp)) {
                SectionTitle("Recent trips", Modifier.weight(1f).alignByBaseline())
                val km = (trips.sumOf { it.stats?.distanceMeters ?: 0.0 } / 1_000.0).toLong()
                if (trips.isNotEmpty()) Caption("All time $km km · ${formatCount(trips.size, "trip")}", Modifier.alignByBaseline())
            }
            if (trips.isEmpty()) Caption(noTrips(), Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            TripRows(trips, loadRoute, onOpenTrip, Modifier.weight(1f, fill = false))
        }
    }
}

/** As many trips as fit on one card below their title. */
@Composable
private fun R50RecentTrips(trips: List<Trip>?, limitHint: LimitHint?, loadRoute: suspend (String) -> List<TrackSegment>, onOpenTrip: (String) -> Unit, modifier: Modifier) {
    Column(modifier) {
        limitHint?.let { LimitHintCard(it, Modifier.padding(bottom = 10.dp)) }
        SectionTitle("Recent trips", Modifier.padding(bottom = 7.dp))
        if (trips == null) return@Column
        if (trips.isEmpty()) Caption(noTrips()) else Box(Modifier.card()) { TripRows(trips, loadRoute, onOpenTrip, Modifier) }
    }
}

@Composable
private fun TripRows(
    trips: List<Trip>,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onOpenTrip: (String) -> Unit,
    modifier: Modifier,
) {
    FittingRows(trips.size, modifier, fills = !ClusterStyle.sharesCards) { index ->
        val trip = trips[index]
        TripRow(
            trip,
            formatTripDate(trip, short = true),
            loadRoute,
            onClick = { onOpenTrip(trip.id) },
            modifier = when {
                index == 0 -> Modifier
                ClusterStyle.isOneUi -> Modifier.topDivider(start = 80.dp, end = 24.dp)
                ClusterStyle.isR50 -> Modifier.topDivider(start = 70.dp, end = 14.dp)
                ClusterStyle.isW212 -> Modifier.topDivider()
                ClusterStyle.isModern -> Modifier.padding(top = 8.dp)
                // The first row is lit without a line below it.
                ClusterStyle.isW220 -> if (index == 1) Modifier else Modifier.screenDivider()
                else -> Modifier.topDivider()
            },
            divider = false,
            background = Color.Transparent,
            isFirst = index == 0 && !ClusterStyle.isW212,
            isLow = ClusterStyle.isW212,
        )
    }
}

@Composable
private fun noTrips() = if (LocalIsViewer.current) "No trips from the main phone yet. See Sync in Settings." else "Your trips appear here once you record or import one."

/** Recent trips side by side in the W206 design, unless the space is too low for that. */
private const val TILES = 3
private val TileHeight = 130.dp

@Composable
private fun TripTiles(trips: List<Trip>, row: Int, loadRoute: suspend (String) -> List<TrackSegment>, onOpenTrip: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        for (index in row * TILES until (row + 1) * TILES) {
            val trip = trips.getOrNull(index)
            if (trip == null) {
                Spacer(Modifier.weight(1f))
            } else {
                TripTile(trip, formatTripDate(trip, short = true), loadRoute, { onOpenTrip(trip.id) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LimitHintCard(hint: LimitHint, modifier: Modifier) {
    val shape = if (ClusterStyle.isModern) CardShape else RoundedCornerShape(10.dp)
    Row(
        modifier
            .then(if (hasWideCards()) Modifier.overMargins() else Modifier)
            .fillMaxWidth()
            .clip(shape)
            .background(if (ClusterStyle.isModern) WheelColors.Panel else WheelColors.Tile)
            .then(if (ClusterStyle.isOneUi) Modifier else Modifier.border(1.dp, WheelColors.Divider, shape))
            .padding(start = if (ClusterStyle.isOneUi) 24.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).clickable(role = Role.Button, onClick = hint.onOpen).padding(vertical = 9.dp),
        ) {
            Text("Add speed limits", style = WheelType.RowBold)
            Caption("Download the data for Germany to see the limit while driving.")
        }
        Box(
            Modifier
                .size(48.dp)
                .clickable(role = Role.Button, onClick = hint.onClose)
                .semantics { contentDescription = "Close suggestion" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(WheelIcons.Close, contentDescription = null, Modifier.size(20.dp), WheelColors.Muted)
        }
    }
}

/** Shows as many whole rows from the start of a list as the height allows, and leaves out the rest. It [fills] the height or wraps its rows. */
@Composable
private fun FittingRows(count: Int, modifier: Modifier, fills: Boolean = true, row: @Composable (Int) -> Unit) {
    SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val rowConstraints = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val rows = mutableListOf<Placeable>()
        var used = 0
        // Expect the next row to be as tall as the last one, to avoid loading a trip that will not fit.
        while (rows.size < count && used + (rows.lastOrNull()?.height ?: 0) <= constraints.maxHeight) {
            val index = rows.size
            val next = subcompose(index) { row(index) }.first().measure(rowConstraints)
            if (used + next.height > constraints.maxHeight) break
            rows += next
            used += next.height
        }
        layout(constraints.maxWidth, if (fills) constraints.maxHeight else used) {
            var y = 0
            rows.forEach {
                it.placeRelative(0, y)
                y += it.height
            }
        }
    }
}

private fun Modifier.topDivider(start: Dp = 0.dp, end: Dp = 0.dp) = drawWithContent {
    drawContent()
    drawLine(WheelColors.Divider, Offset(start.toPx(), 0f), Offset(size.width - end.toPx(), 0f), 1.dp.toPx())
}

/** A number of trips, with the word below it or, when [compact], beside it. */
@Composable
private fun TripCount(count: Int, compact: Boolean) {
    val number = @Composable { modifier: Modifier ->
        Text(count.toString(), modifier, style = WheelType.PageTitle.copy(lineHeight = 34.sp))
    }
    val noun = if (count == 1) "trip" else "trips"
    if (compact) {
        Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(6.dp)) {
            number(Modifier.alignByBaseline())
            Caption(noun, Modifier.alignByBaseline())
        }
    } else {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            number(Modifier)
            Caption(noun)
        }
    }
}

@Composable
private fun OpenRecordingKey(status: RecordingStatus, onClick: () -> Unit, modifier: Modifier) {
    val elapsed = rememberElapsedSeconds(status)
    Key(onClick, modifier.height(54.dp)) {
        Spacer(Modifier.width(16.dp))
        Box(Modifier.size(12.dp).background(WheelColors.Red, CircleShape))
        Spacer(Modifier.width(12.dp))
        val style = WheelType.BodyBold.copy(fontSize = 17.sp)
        Text(if (status.isFinalizing) "Saving trip" else "Open recording", style = style, maxLines = 1, modifier = Modifier.weight(1f))
        Text(formatDuration(elapsed.toDouble()), style = style)
        Spacer(Modifier.width(16.dp))
    }
}
