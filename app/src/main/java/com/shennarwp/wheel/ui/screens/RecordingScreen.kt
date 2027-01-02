package com.shennarwp.wheel.ui.screens

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.stats.isUpToDate
import com.shennarwp.wheel.core.stats.tankLeft
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.COMPACT_UNITS
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CompactSpeedometer
import com.shennarwp.wheel.ui.components.ControlBar
import com.shennarwp.wheel.ui.components.DRIVE_UNITS
import com.shennarwp.wheel.ui.components.DisplayText
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DriveFigures
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.ElapsedDial
import com.shennarwp.wheel.ui.components.ElevationDial
import com.shennarwp.wheel.ui.components.FigureStack
import com.shennarwp.wheel.ui.components.Key
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.KnobAction
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LampKey
import com.shennarwp.wheel.ui.components.LargeKeyText
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.LocalBacklight
import com.shennarwp.wheel.ui.components.LocalNeedleSweep
import com.shennarwp.wheel.ui.components.MapBar
import com.shennarwp.wheel.ui.components.MapField
import com.shennarwp.wheel.ui.components.NEEDLE_SWEEP_MS
import com.shennarwp.wheel.ui.components.NoticeBar
import com.shennarwp.wheel.ui.components.SPEEDOMETER_UNITS
import com.shennarwp.wheel.ui.components.SideAction
import com.shennarwp.wheel.ui.components.SmallKeyText
import com.shennarwp.wheel.ui.components.SpeedHeader
import com.shennarwp.wheel.ui.components.Speedometer
import com.shennarwp.wheel.ui.components.StackedKey
import com.shennarwp.wheel.ui.components.StatusTellTales
import com.shennarwp.wheel.ui.components.StopTriangle
import com.shennarwp.wheel.ui.components.TellTale
import com.shennarwp.wheel.ui.components.TellTaleLabels
import com.shennarwp.wheel.ui.components.TellTaleLight
import com.shennarwp.wheel.ui.components.TellTaleStrip
import com.shennarwp.wheel.ui.components.W204CompactSpeedometer
import com.shennarwp.wheel.ui.components.W206CompactSpeedometer
import com.shennarwp.wheel.ui.components.W206Lamp
import com.shennarwp.wheel.ui.components.W206SpeedDial
import com.shennarwp.wheel.ui.components.W220CompactSpeedometer
import com.shennarwp.wheel.ui.components.W220DrivePanel
import com.shennarwp.wheel.ui.components.W220Gauges
import com.shennarwp.wheel.ui.components.W220Speedometer
import com.shennarwp.wheel.ui.components.WideFigure
import com.shennarwp.wheel.ui.components.WithDialLamps
import com.shennarwp.wheel.ui.components.WithHoodLamps
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.compactLamps
import com.shennarwp.wheel.ui.components.driveLamps
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.elevationLamps
import com.shennarwp.wheel.ui.components.horizon
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.speedometerLamps
import com.shennarwp.wheel.ui.components.woodConsole
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext

private const val GPS_TIMEOUT_MS = 10_000L
private const val NEW_RECORDING_MS = 3_000L
private const val LAMPS_OUT_MS = 250L
private const val LAMPS_LIT_MS = 1_200L

/** How much light the page loses at night. It can only get darker than the phone's own brightness, never brighter. */
private val nightShade get() = if (ClusterStyle.isLight) 0.6f else 0.4f

/** Seconds since the recording started, updated every second. */
@Composable
internal fun rememberElapsedSeconds(status: RecordingStatus): Long {
    val startedAt = status.startedAtUtcMs
    fun elapsed() = if (startedAt == null) 0L else ((System.currentTimeMillis() - startedAt) / 1_000L).coerceAtLeast(0L)
    val seconds by produceState(initialValue = elapsed(), startedAt) {
        while (startedAt != null) {
            value = elapsed()
            delay(1_000)
        }
        value = 0L
    }
    return seconds
}

/** Whether the sun is down where the phone is, checked every minute. Without a [livePosition] or another known one it counts as day. */
@Composable
internal fun rememberIsNight(livePosition: GeoPoint?, fallback: suspend () -> GeoPoint? = { null }): Boolean {
    val context = LocalContext.current
    val live by rememberUpdatedState(livePosition)
    // Known from the start, so that no page opens by day first.
    val first = remember { lastKnownPosition(context)?.let { Sun.isDown(System.currentTimeMillis(), it) } == true }
    val isNight by produceState(first) {
        while (true) {
            val position = live ?: lastKnownPosition(context) ?: fallback()
            if (position != null) value = Sun.isDown(System.currentTimeMillis(), position)
            // Before the first fix there may be no position yet.
            delay(if (position == null) 5_000L else 60_000L)
        }
    }
    return isNight
}

@SuppressLint("MissingPermission")
internal fun lastKnownPosition(context: Context): GeoPoint? {
    if (!WheelPermissions.hasForegroundLocation(context)) return null
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    return try {
        manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
            ?.let { GeoPoint(it.latitude, it.longitude) }
    } catch (_: SecurityException) {
        null
    }
}

/** True for a moment after a recording starts while this page is open. A rotation doesn't repeat it. */
@Composable
private fun rememberNeedleSweep(startedAtUtcMs: Long?): Boolean {
    var sweptFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var isSweeping by remember { mutableStateOf(false) }
    LaunchedEffect(startedAtUtcMs) {
        if (startedAtUtcMs == null || startedAtUtcMs == sweptFor) return@LaunchedEffect
        sweptFor = startedAtUtcMs
        val isNew = System.currentTimeMillis() - startedAtUtcMs < NEW_RECORDING_MS
        if (!isNew || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        try {
            isSweeping = true
            delay(NEEDLE_SWEEP_MS + 50L)
        } finally {
            isSweeping = false
        }
    }
    return isSweeping
}

/** The speed limit of the current road, or null while it is unknown. */
@Composable
private fun rememberSpeedLimit(repository: WheelRepository, status: RecordingStatus): Int? {
    val latest by rememberUpdatedState(status.liveTrack.latest)
    val limit by produceState<Int?>(null, repository, status.isRecording) {
        value = null
        if (!status.isRecording) return@produceState
        val limits = repository.speedLimits.live() ?: return@produceState
        snapshotFlow { latest }.filterNotNull().collect { point ->
            value = withContext(Dispatchers.Default) { limits.update(point) }
        }
    }
    return limit
}

/** The lamps are all out for a moment and then all lit, as when the key is turned in a car. */
private enum class LampCheck { Out, Lit }

/** The phase of the lamp check after a recording starts while this page is open, otherwise null. A rotation doesn't repeat it. */
@Composable
private fun rememberLampCheck(startedAtUtcMs: Long?): LampCheck? {
    var checkedFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var isLit by remember(startedAtUtcMs) { mutableStateOf(false) }
    // Known at once, so that the lamps don't flash up before the check.
    val isNew = remember(startedAtUtcMs) {
        startedAtUtcMs != null && System.currentTimeMillis() - startedAtUtcMs < NEW_RECORDING_MS && ValueAnimator.areAnimatorsEnabled()
    }
    LaunchedEffect(startedAtUtcMs) {
        if (isNew && startedAtUtcMs != checkedFor) {
            delay(LAMPS_OUT_MS)
            isLit = true
            delay(LAMPS_LIT_MS)
        }
        checkedFor = startedAtUtcMs
    }
    return when {
        !isNew || startedAtUtcMs == checkedFor -> null
        isLit -> LampCheck.Lit
        else -> LampCheck.Out
    }
}

/** What the vehicle and settings contribute to the dials. */
internal data class DialSetup(
    val thresholds: SpeedThresholds = SpeedThresholds(),
    val odometerKm: Double? = null,
    val nightDimming: Boolean = false,
    val fuelLog: FuelLog? = null,
    val tankLiters: Double? = null,
) {
    /** About how much of the tank is left after [meters] of this trip, from 0 to 1. Null if that cannot be estimated. */
    fun tankLeft(meters: Double): Double? = fuelLog?.tankLeft(odometerKm?.plus(meters / 1_000.0), tankLiters)
}

@Composable
fun RecordingScreen(
    repository: WheelRepository,
    startSource: TriggerSource?,
    onSaved: (String) -> Unit,
    onClosed: () -> Unit,
    startsWithMap: Boolean = false,
) {
    val context = LocalContext.current
    val status by RecordingController.status.collectAsStateWithLifecycle()
    var pendingStart by rememberSaveable { mutableStateOf(startSource != null) }
    var requestedSource by rememberSaveable { mutableStateOf(startSource ?: TriggerSource.MANUAL) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var wasRecording by rememberSaveable { mutableStateOf(false) }

    val setup by produceState(DialSetup(), repository, status.vehicleId) {
        value = runCatching {
            val settings = repository.loadSettings()
            val vehicle = repository.listVehicles().firstOrNull { it.id == status.vehicleId }
            // Only the W212 and the R50 have a fuel gauge.
            val fuelLog = vehicle?.takeIf { ClusterStyle.hasLitDials }?.let { FuelLog(repository.listFuelings(it.id)) }
            DialSetup(
                thresholds = settings.speedThresholds,
                nightDimming = settings.nightDimming,
                odometerKm = vehicle?.odometerKm,
                fuelLog = fuelLog?.takeIf { it.isUpToDate(LocalDate.now()) },
                tankLiters = vehicle?.tankLiters,
            )
        }.getOrDefault(DialSetup())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        permissionDenied = !WheelPermissions.hasForegroundLocation(context)
        if (!permissionDenied) RecordingController.start(context.applicationContext, requestedSource)
    }

    fun requestStart(source: TriggerSource) {
        requestedSource = source
        val missing = WheelPermissions.missingForegroundPermissions(context)
        if (missing.isEmpty()) {
            permissionDenied = false
            RecordingController.start(context.applicationContext, source)
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(Unit) {
        if (pendingStart) {
            pendingStart = false
            requestStart(requestedSource)
        }
    }

    LaunchedEffect(status.isRecording, status.lastSavedTripId, status.lastError) {
        val savedTripId = status.lastSavedTripId
        when {
            status.isRecording -> wasRecording = true
            !wasRecording -> Unit
            savedTripId != null -> onSaved(savedTripId)
            status.lastError == null -> onClosed()
        }
    }

    // The low beam lamp shows it without the dimming as well.
    val isDark = rememberIsNight(status.liveTrack.latest?.geoPoint)
    RecordingContent(
        status = status,
        setup = setup,
        message = when {
            status.lastError != null -> status.lastError
            permissionDenied -> "Allow location access to record trips."
            else -> null
        },
        onStart = { requestStart(TriggerSource.MANUAL) },
        onStop = { RecordingController.stop(context) },
        onDiscard = { RecordingController.discard(context) },
        onBack = onClosed,
        isNight = isDark && setup.nightDimming,
        isDark = isDark,
        limitKmh = rememberSpeedLimit(repository, status),
        startsWithMap = startsWithMap,
    )
}

@Composable
internal fun RecordingContent(
    status: RecordingStatus,
    setup: DialSetup,
    message: String?,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
    isNight: Boolean = false,
    isDark: Boolean = isNight,
    limitKmh: Int? = null,
    startsWithMap: Boolean = false,
    onDiscard: () -> Unit = {},
) {
    val ownBacklight by animateFloatAsState(if (isNight) 1f else 0f, tween(800))
    // Where all pages have lit dials, this is the light of them all.
    val backlight = if (ClusterStyle.hasLitDials) LocalBacklight.current else ownBacklight
    val canDiscard by produceState(false, status.isRecording, status.isFinalizing, status.discardUntilUtcMs) {
        val until = status.discardUntilUtcMs
        val remaining = if (status.isRecording && !status.isFinalizing && until != null) until - System.currentTimeMillis() else 0L
        if (remaining <= 0L) {
            value = false
        } else {
            value = true
            delay(remaining)
            value = false
        }
    }
    CompositionLocalProvider(
        LocalBacklight provides backlight,
        LocalIsDark provides isDark,
        LocalLampCheck provides rememberLampCheck(status.startedAtUtcMs),
        LocalNeedleSweep provides rememberNeedleSweep(status.startedAtUtcMs),
    ) {
        Box(
            Modifier
                .then(if (status.isRecording) Modifier.keepScreenOn() else Modifier)
                .drawWithContent {
                    drawContent()
                    if (backlight > 0f) drawRect(Color.Black.copy(alpha = nightShade * backlight))
                },
        ) {
            RecordingPage(status, setup, limitKmh, message, onStart, onStop, onBack, startsWithMap)
            if (canDiscard) {
                NoticeBar(
                    "Started automatically",
                    "Discard",
                    WheelIcons.Trash,
                    onDiscard,
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun RecordingPage(
    status: RecordingStatus,
    setup: DialSetup,
    recordedLimitKmh: Int?,
    message: String?,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
    startsWithMap: Boolean,
) {
    var showMap by rememberSaveable { mutableStateOf(startsWithMap) }
    val elapsed = rememberElapsedSeconds(status)
    val hasGps = status.lastFixAtUtcMs?.let {
        // Reads the clock again on every elapsed tick.
        elapsed >= 0 && System.currentTimeMillis() - it < GPS_TIMEOUT_MS
    } ?: false
    // Without a signal the car may be on another road by now.
    val limitKmh = recordedLimitKmh.takeIf { hasGps }
    val distance = status.liveTrack.meters
    if (rememberSmallWindow(status.isRecording && !status.isFinalizing)) {
        SmallRecording(status, if (hasGps) status.liveSpeedKmh else 0.0, distance, showMap)
        return
    }
    if (showMap && status.isRecording && isLandscape()) {
        DrivingView(status, setup, hasGps, distance, elapsed, limitKmh, message) { DrivingKeys(status, { showMap = false }, onStop) }
        return
    }
    val w204 = ClusterStyle.isW204
    if (ClusterStyle.isW212) {
        W212RecordingPage(
            status, setup, hasGps, distance, elapsed, limitKmh, message, showMap && status.isRecording, { showMap = !showMap }, onStart, onStop, onBack,
        )
        return
    }
    if (ClusterStyle.isR50) {
        R50RecordingPage(
            status, setup, hasGps, distance, elapsed, limitKmh, message, showMap && status.isRecording, { showMap = !showMap }, onStart, onStop, onBack,
        )
        return
    }
    if (ClusterStyle.isModern) {
        ModernRecordingPage(
            status, setup, hasGps, distance, elapsed, limitKmh, message, showMap && status.isRecording, { showMap = !showMap }, onStart, onStop, onBack,
        )
        return
    }
    if (ClusterStyle.isW220) {
        W220RecordingPage(
            status, setup, hasGps, distance, elapsed, limitKmh, message, showMap && status.isRecording, { showMap = !showMap }, onStart, onStop, onBack,
        )
        return
    }
    if (ClusterStyle.isW206) {
        W206RecordingPage(
            status, setup, hasGps, distance, elapsed, limitKmh, message, showMap && status.isRecording, { showMap = !showMap }, onStart, onStop, onBack,
        )
        return
    }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (isLandscape()) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, top = 8.dp, bottom = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MainSpeedometer(status, setup, hasGps, distance, limitKmh)
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp)) {
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        when {
                            !status.isRecording -> BackKey(onBack)
                            !w204 -> StatusLamps(status, hasGps)
                        }
                    }
                    message?.let { Caption(it, Modifier.padding(horizontal = 20.dp).padding(top = 8.dp), WheelColors.RedInk) }
                    SmallDials(status, hasGps, elapsed, Modifier.weight(1f).padding(horizontal = 20.dp), shrink = true)
                    Footer(status, showMap, { showMap = !showMap }, onStart, onStop)
                }
            }
        } else if (showMap && status.isRecording) {
            Column(Modifier.fillMaxSize()) {
                LiveMap(
                    track = status.liveTrack,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    keysModifier = Modifier.padding(end = 20.dp, bottom = 40.dp),
                )
                HorizontalDivider(color = WheelColors.WellBorder)
                if (!w204) MapReadout(status, distance, elapsed, limitKmh)
                Footer(status, showMap, { showMap = !showMap }, onStart, onStop)
            }
            Box(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
                if (w204) MapInstruments(status, hasGps, distance, elapsed, limitKmh) else StatusLamps(status, hasGps)
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                ) {
                    if (w204) {
                        message?.let { Caption(it, Modifier.padding(bottom = 12.dp), WheelColors.RedInk) }
                        // The lamps are on the dials.
                        Box {
                            val dial = Modifier.edgeToEdge(12.dp).fillMaxWidth().padding(top = 26.dp)
                            MainSpeedometer(status, setup, hasGps, distance, limitKmh, dial)
                            if (!status.isRecording) BackKey(onBack)
                        }
                    } else {
                        if (status.isRecording) StatusLamps(status, hasGps) else BackKey(onBack)
                        message?.let { Caption(it, Modifier.padding(top = 12.dp), WheelColors.RedInk) }
                        MainSpeedometer(status, setup, hasGps, distance, limitKmh, Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                    SmallDials(status, hasGps, elapsed)
                }
                Footer(status, showMap, { showMap = !showMap }, onStart, onStop)
            }
        }
    }
}

/** The W206 recording page: the speed large at the top, and below it the dial over the horizon or the map. */
@Composable
private fun W206RecordingPage(
    status: RecordingStatus,
    setup: DialSetup,
    hasGps: Boolean,
    distance: Double,
    elapsed: Long,
    limitKmh: Int?,
    message: String?,
    showsMap: Boolean,
    onToggleMap: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
) {
    val landscape = isLandscape()
    val speedKmh = if (hasGps) status.liveSpeedKmh else 0.0
    val odometerKm = setup.odometerKm?.plus(distance / 1_000.0)?.toLong()?.toString()
    val tripKm = String.format(Locale.ROOT, "%.1f", distance / 1_000.0)
    val lamps = statusTellTales(status, hasGps).takeIf { status.isRecording }
    val header = @Composable {
        Column {
            SpeedHeader(speedKmh, lamps, compact = landscape) { BackKey(onBack) }
            message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.RedInk) }
        }
    }
    val dial = @Composable { modifier: Modifier ->
        val accuracy = status.accuracyMeters?.takeIf { hasGps }
        W206SpeedDial(speedKmh, accuracy, setup.thresholds.thresholdsKmh, limitKmh, modifier)
    }
    val figures = @Composable { modifier: Modifier ->
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) {
            ElapsedDial(elapsed, Modifier.widthIn(max = 140.dp).weight(1f))
            Column(Modifier.weight(1.3f), horizontalAlignment = Alignment.CenterHorizontally) {
                FigureStack(tripKm, odometerKm, 34f, 22f, Modifier.fillMaxWidth(), tripDescription(tripKm, odometerKm))
                val elevation = status.elevationMeters?.takeIf { hasGps }?.let { "Elevation ${it.roundToInt()} m" }
                elevation?.let { Caption(it, Modifier.padding(top = 2.dp), WheelColors.WheelInk) }
            }
        }
    }
    val mapFigures = @Composable {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val isNarrow = LocalConfiguration.current.screenWidthDp < 350
            FigureStack(tripKm, odometerKm, 26f, 17f, Modifier.width(if (isNarrow) 84.dp else 104.dp), tripDescription(tripKm, odometerKm))
            W206CompactSpeedometer(speedKmh, Modifier.size(if (isNarrow) 100.dp else 128.dp), showsSpeed = false, limitKmh)
            Column(
                Modifier.semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Smaller from an hour on, so that the seconds still fit.
                val time = formatDuration(elapsed.toDouble())
                WideFigure(time, if (time.length > 5) 19f else 26f)
                Caption("Elapsed", color = WheelColors.WheelInk)
            }
        }
    }
    val footer = @Composable { Footer(status, showsMap, onToggleMap, onStart, onStop) }
    val lowBeamLabel = remember { TellTaleLabels() }
    val lowBeam = @Composable { modifier: Modifier ->
        if (lamps?.lowBeam?.light != null) {
            W206Lamp(lamps.lowBeam, 0, lowBeamLabel, modifier.size(48.dp, 44.dp), size = 30.dp, labelAbove = true)
        }
    }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (landscape) {
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, top = 10.dp, bottom = 12.dp).horizon(),
                    contentAlignment = Alignment.Center,
                ) { dial(Modifier) }
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp)) {
                    Box(Modifier.padding(horizontal = 20.dp)) { header() }
                    Box(Modifier.weight(1f).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                        figures(Modifier)
                    }
                    footer()
                }
            }
        } else if (showsMap) {
            LiveMap(
                status.liveTrack,
                Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    // The figures and keys stand on the page, which clears towards the middle of the map.
                    val sky = WheelColors.Background
                    val top = 390.dp.toPx()
                    drawRect(
                        Brush.verticalGradient(0.5f to sky, 1f to sky.copy(alpha = 0f), endY = top),
                        size = Size(size.width, top),
                    )
                    val bottom = size.height - 150.dp.toPx()
                    drawRect(
                        Brush.verticalGradient(0f to sky.copy(alpha = 0f), 0.55f to sky, startY = bottom, endY = size.height),
                        Offset(0f, bottom),
                        Size(size.width, size.height - bottom),
                    )
                },
                Modifier.navigationBarsPadding().padding(end = 20.dp, bottom = 150.dp),
                // The logo of the map stays clear of the low beam lamp.
                PaddingValues(top = 290.dp, bottom = if (lamps?.lowBeam?.light != null) 178.dp else 130.dp),
            )
            Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp), Arrangement.spacedBy(14.dp)) {
                header()
                mapFigures()
            }
            Column(Modifier.align(Alignment.BottomCenter)) {
                lowBeam(Modifier.padding(start = 10.dp))
                footer()
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) { header() }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                ) {
                    // On low screens, the dial leaves room for the figures below it.
                    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
                    val largest = screenHeight * if (screenHeight < 700.dp) 0.33f else 0.42f
                    // The sky ends at the top of this column, which would cut it off.
                    val sky = minOf(190.dp, largest / 2 + 14.dp)
                    Box(Modifier.fillMaxWidth().horizon(above = sky), contentAlignment = Alignment.Center) {
                        dial(Modifier.widthIn(max = largest).fillMaxWidth())
                        // In the free corner below the dial.
                        lowBeam(Modifier.align(Alignment.BottomStart).offset((-10).dp, 7.dp))
                    }
                    figures(Modifier.padding(top = 14.dp))
                }
                footer()
            }
        }
    }
}

/** The W220 recording page: all dials under one hood, or the map in its frame above a low hood. */
@Composable
private fun W220RecordingPage(
    status: RecordingStatus,
    setup: DialSetup,
    hasGps: Boolean,
    distance: Double,
    elapsed: Long,
    limitKmh: Int?,
    message: String?,
    showsMap: Boolean,
    onToggleMap: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
) {
    val landscape = isLandscape()
    val elevation = status.elevationMeters?.takeIf { hasGps }?.let { "Elevation ${it.roundToInt()} m" }
    val figures = DriveFigures(
        speedKmh = if (hasGps) status.liveSpeedKmh else 0.0,
        tripMeters = distance,
        odometerKm = setup.odometerKm?.plus(distance / 1_000.0),
        thresholdsKmh = setup.thresholds.thresholdsKmh,
        limitKmh = limitKmh,
        accuracyMeters = status.accuracyMeters?.takeIf { hasGps },
        elapsedSeconds = elapsed,
        elapsedText = formatDuration(elapsed.toDouble()),
        note = elevation.takeIf { status.isRecording },
    )
    val lamps = if (status.isRecording) statusTellTales(status, hasGps) else null
    val besideDial = lamps?.let(::driveLamps).orEmpty()
    val map = @Composable { modifier: Modifier ->
        LiveMap(status.liveTrack, modifier.bezel()) {
            MapBar(formatDistance(distance), figures.elapsedText)
        }
    }
    val compactDial = @Composable { modifier: Modifier ->
        WithHoodLamps(COMPACT_UNITS, lamps?.let(::compactLamps).orEmpty(), modifier) { W220CompactSpeedometer(figures, Modifier) }
    }
    val error = @Composable { if (message != null) Caption(message, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), WheelColors.RedInk) }
    val keys = @Composable { W220RecordingKeys(status, showsMap, onToggleMap, onStart, onStop) }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (landscape) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                Arrangement.spacedBy(20.dp),
            ) {
                WithHoodLamps(SPEEDOMETER_UNITS, besideDial, Modifier.weight(1f).fillMaxHeight()) { W220Speedometer(figures, Modifier) }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (!status.isRecording) Box(Modifier.padding(bottom = 10.dp)) { BackKey(onBack) }
                    error()
                    W220Gauges(figures, Modifier.weight(1f).fillMaxWidth())
                    Box(Modifier.padding(top = 12.dp)) { keys() }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                if (!status.isRecording) Box(Modifier.padding(start = 20.dp, top = 8.dp)) { BackKey(onBack) }
                error()
                if (showsMap) {
                    map(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp).padding(top = 10.dp, bottom = 14.dp))
                    compactDial(Modifier.fillMaxWidth().aspectRatio(390f / COMPACT_UNITS))
                } else {
                    val dials = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)
                    WithHoodLamps(DRIVE_UNITS, besideDial, dials) { W220DrivePanel(figures, Modifier) }
                }
                Box(Modifier.fillMaxWidth().woodConsole().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 15.dp, bottom = 16.dp)) { keys() }
            }
        }
    }
}

@Composable
private fun W220RecordingKeys(status: RecordingStatus, showsMap: Boolean, onToggleMap: () -> Unit, onStart: () -> Unit, onStop: () -> Unit) {
    if (!status.isRecording) {
        Key(onStart, Modifier.fillMaxWidth().height(62.dp)) {
            Icon(WheelIcons.Play, contentDescription = null, Modifier.size(22.dp), WheelColors.Accent)
            Spacer(Modifier.width(10.dp))
            Text("Start trip", style = LargeKeyText.copy(fontSize = 20.sp))
        }
        return
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val key = Modifier.size(78.dp, 82.dp)
        LampKey("Dials", WheelIcons.Dial, !showsMap, { if (showsMap) onToggleMap() }, key)
        StopTriangle(if (status.isFinalizing) "Saving" else "Stop trip", enabled = !status.isFinalizing, onClick = onStop)
        LampKey("Map", WheelIcons.Map, showsMap, { if (!showsMap) onToggleMap() }, key)
    }
}

/** The keys of each design on the sideways map. */
@Composable
private fun DrivingKeys(status: RecordingStatus, onShowDials: () -> Unit, onStop: () -> Unit) = when (ClusterStyle.design) {
    ClusterDesign.W212 -> KeySpace { W212Keys(status, showsMap = true, onShowDials, onStart = {}, onStop) }
    ClusterDesign.R50 -> KeySpace { R50Keys(status, showsMap = true, onShowDials, onStart = {}, onStop) }
    ClusterDesign.ONE_UI_DARK -> KeySpace { OneUiKeys(status, showsMap = true, onShowDials, onStart = {}, onStop) }
    ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN -> ModernFooter(status, showsMap = true, onShowDials, onStart = {}, onStop)
    ClusterDesign.W220 -> KeySpace { W220RecordingKeys(status, showsMap = true, onShowDials, onStart = {}, onStop) }
    ClusterDesign.W201, ClusterDesign.W204, ClusterDesign.W206 -> Footer(status, showMap = true, onShowDials, onStart = {}, onStop)
}

/** The space around keys that have none of their own. */
@Composable
private fun KeySpace(keys: @Composable () -> Unit) = Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) { keys() }

private fun tripDescription(tripKm: String, odometerKm: String?) =
    listOfNotNull("Trip $tripKm km", odometerKm?.let { "odometer $it km" }).joinToString(", ")

@Composable
private fun MainSpeedometer(
    status: RecordingStatus,
    setup: DialSetup,
    hasGps: Boolean,
    distance: Double,
    limitKmh: Int?,
    modifier: Modifier = Modifier,
) {
    val dial = @Composable { dialModifier: Modifier ->
        Speedometer(
            speedKmh = if (hasGps) status.liveSpeedKmh else 0.0,
            tripMeters = distance,
            odometerKm = setup.odometerKm?.plus(distance / 1_000.0),
            thresholdsKmh = setup.thresholds.thresholdsKmh,
            modifier = dialModifier,
            limitKmh = limitKmh,
        )
    }
    if (ClusterStyle.isW204 && status.isRecording) {
        val lamps = statusTellTales(status, hasGps)
        WithDialLamps(374f, speedometerLamps(lamps.recording, lamps.start), modifier) { dial(Modifier) }
    } else {
        dial(modifier)
    }
}

private fun triggerLabel(source: TriggerSource?): Pair<String, ImageVector> = when (source) {
    TriggerSource.CAR_BLUETOOTH -> "Bluetooth" to WheelIcons.Bluetooth
    TriggerSource.ANDROID_AUTO -> "Android Auto" to WheelIcons.Navigation
    TriggerSource.QUICK_SETTINGS_TILE -> "Tile" to WheelIcons.Settings
    TriggerSource.APP_SHORTCUT -> "Shortcut" to WheelIcons.Play
    TriggerSource.WIDGET -> "Widget" to WheelIcons.Home
    TriggerSource.AUTOMATION_INTENT -> "Automation" to WheelIcons.Settings
    else -> "Manual" to WheelIcons.Play
}

internal fun triggerTellTale(source: TriggerSource?): Pair<String, ImageVector> {
    val (label, icon) = triggerLabel(source)
    return when (source) {
        TriggerSource.CAR_BLUETOOTH, TriggerSource.ANDROID_AUTO -> "Started by $label" to icon
        TriggerSource.QUICK_SETTINGS_TILE, TriggerSource.APP_SHORTCUT, TriggerSource.WIDGET, TriggerSource.AUTOMATION_INTENT ->
            "Started by ${label.lowercase()}" to icon
        else -> "Started manually" to WheelIcons.Key
    }
}

/** Whether the sun is down, for the low beam lamp. */
private val LocalIsDark = compositionLocalOf { false }

private val LocalLampCheck = compositionLocalOf<LampCheck?> { null }

private fun recordingLabel(status: RecordingStatus) = if (status.isFinalizing) "Saving" else "Recording"

private fun gpsLabel(hasGps: Boolean) = if (hasGps) "GPS" else "No GPS"

@Composable
internal fun statusTellTales(status: RecordingStatus, hasGps: Boolean, isBatteryLow: Boolean = false): StatusTellTales {
    val (start, icon) = triggerTellTale(status.triggerSource)
    val isDark = LocalIsDark.current
    val w201 = ClusterStyle.isW201
    val lowBeamIcon = when {
        w201 -> WheelIcons.LowBeam
        ClusterStyle.isW220 -> WheelIcons.LowBeamWide
        else -> WheelIcons.LowBeamLamp
    }
    val check = LocalLampCheck.current
    // In the check, each lamp shows the colour of its warning.
    fun light(usual: TellTaleLight?, warning: TellTaleLight) = when (check) {
        LampCheck.Out -> null
        LampCheck.Lit -> warning
        null -> usual
    }
    val gpsLight = when {
        !hasGps -> TellTaleLight.Amber
        // The gauge below it shows how good the signal is.
        ClusterStyle.isR50 -> null
        w201 -> TellTaleLight.Green
        else -> TellTaleLight.Neutral
    }
    // In the R50, the first is amber, and the second is the blue lamp at the top of the dial.
    val startLight = if (ClusterStyle.isR50) TellTaleLight.Amber else TellTaleLight.Neutral
    val beamLight = if (ClusterStyle.isR50) TellTaleLight.Neutral else TellTaleLight.Green
    return StatusTellTales(
        recording = TellTale(recordingLabel(status), WheelIcons.RecordLamp, light(TellTaleLight.Red, TellTaleLight.Red)),
        gps = TellTale(gpsLabel(hasGps), WheelIcons.Gps, light(gpsLight, TellTaleLight.Amber)),
        start = TellTale(start, icon, light(startLight, startLight)),
        lowBeam = TellTale(
            "Low beam",
            lowBeamIcon,
            light(beamLight.takeIf { isDark }, beamLight),
            if (isDark) "On" else "Off",
        ),
        battery = TellTale(
            "Phone battery",
            WheelIcons.Battery,
            light(TellTaleLight.Red.takeIf { isBatteryLow }, TellTaleLight.Red),
            if (isBatteryLow) "Low" else null,
        ),
    )
}

@Composable
private fun StatusLamps(status: RecordingStatus, hasGps: Boolean) = with(statusTellTales(status, hasGps)) {
    TellTaleStrip(listOf(recording, gps, start, lowBeam))
}

/** What the W204 design shows over the map: a small speedometer, and the lamps and the time beside it. */
@Composable
private fun MapInstruments(status: RecordingStatus, hasGps: Boolean, distance: Double, elapsed: Long, limitKmh: Int?) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        W204CompactSpeedometer(
            if (hasGps) status.liveSpeedKmh else 0.0,
            distance,
            Modifier.weight(1f, fill = false).widthIn(max = 212.dp),
            limitKmh,
        )
        Column(Modifier.padding(start = 16.dp, top = 6.dp).width(112.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            val lamps = statusTellTales(status, hasGps)
            TellTaleStrip(listOf(lamps.recording, lamps.gps))
            TellTaleStrip(listOf(lamps.start, lamps.lowBeam))
            MapField { DisplayText(formatDuration(elapsed.toDouble()), 26f) }
        }
    }
}

/** Elevation and elapsed time. With [shrink] the dials give up width to fit the height they are given. */
@Composable
private fun SmallDials(
    status: RecordingStatus,
    hasGps: Boolean,
    elapsed: Long,
    modifier: Modifier = Modifier,
    shrink: Boolean = false,
) {
    fun ColumnScope.dialSize() = if (shrink) Modifier.weight(1f, fill = false) else Modifier.fillMaxWidth()
    val accuracy = status.accuracyMeters.takeIf { hasGps }
    val elevation = status.elevationMeters.takeIf { hasGps }
    Row(modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            if (ClusterStyle.isW204 && status.isRecording) {
                val lamps = statusTellTales(status, hasGps)
                WithDialLamps(166f, elevationLamps(lamps.lowBeam, lamps.gps), dialSize()) { ElevationDial(elevation, accuracy) }
            } else {
                ElevationDial(elevation, accuracy, dialSize())
            }
            DialCaption(
                when {
                    !status.isRecording -> "–"
                    !hasGps -> "No signal"
                    elevation == null -> "–"
                    else -> "${elevation.roundToInt()} m"
                },
                when {
                    !status.isRecording -> "Elevation"
                    !hasGps -> "Waiting for GPS"
                    accuracy == null -> "Elevation"
                    else -> "Elevation, GPS ±${accuracy.roundToInt()} m"
                },
            )
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            ElapsedDial(elapsed, dialSize())
            DialCaption(formatDuration(elapsed.toDouble()), "Elapsed")
        }
    }
}

@Composable
private fun DialCaption(value: String, label: String) {
    Column(
        Modifier.padding(top = 8.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = WheelType.Section.copy(fontSize = 18.sp))
        Text(label, style = WheelType.Caption, color = WheelColors.Muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MapReadout(status: RecordingStatus, distance: Double, elapsed: Long, limitKmh: Int?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompactSpeedometer(status.liveSpeedKmh, Modifier.weight(1f), limitKmh)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    status.liveSpeedKmh.roundToInt().toString(),
                    style = WheelType.PageTitle.copy(fontSize = 64.sp, lineHeight = 64.sp),
                    modifier = Modifier.alignByBaseline(),
                )
                Text("km/h", modifier = Modifier.alignByBaseline())
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Caption("Trip, km")
                DistanceDrums(distance, digits = 4, size = DrumSize.Small)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Caption("Elapsed")
                Text(formatDuration(elapsed.toDouble()), style = WheelType.Section.copy(fontSize = 18.sp))
            }
        }
    }
}

@Composable
private fun Footer(
    status: RecordingStatus,
    showMap: Boolean,
    onToggleMap: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    if (!ClusterStyle.isW201) {
        ControlBar(
            knob = if (status.isRecording) {
                KnobAction(
                    if (status.isFinalizing) "Saving" else "Stop",
                    WheelIcons.Stop,
                    WheelColors.Red,
                    if (status.isFinalizing) "Saving trip" else "Stop trip",
                    enabled = !status.isFinalizing,
                    longLabel = if (status.isFinalizing) "Saving" else "Stop trip",
                    onClick = onStop,
                )
            } else {
                KnobAction("Start", WheelIcons.Play, WheelColors.Accent, "Start trip", longLabel = "Start trip", onClick = onStart)
            },
            modifier = Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 14.dp),
            left = SideAction("Gauges", WheelIcons.Dial, !showMap) { if (showMap) onToggleMap() }.takeIf { status.isRecording },
            right = SideAction("Map", WheelIcons.Map, showMap) { if (!showMap) onToggleMap() }.takeIf { status.isRecording },
            knobSize = if (isLandscape()) 92.dp else 114.dp,
        )
        return
    }
    Box(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp)) {
        KeyTray(Modifier.fillMaxWidth()) {
            if (status.isRecording) {
                StackedKey(
                    label = if (showMap) "Show dials" else "Show map",
                    icon = if (showMap) WheelIcons.Dial else WheelIcons.Map,
                    onClick = onToggleMap,
                    modifier = Modifier.weight(1f),
                    height = 64.dp,
                    iconSize = 26.dp,
                    gap = 4.dp,
                    textStyle = SmallKeyText,
                )
                LabelKey(
                    label = if (status.isFinalizing) "Saving trip" else "Stop trip",
                    onClick = onStop,
                    modifier = Modifier.weight(2.05f),
                    icon = WheelIcons.Stop,
                    tone = KeyTone.Danger,
                    height = 64.dp,
                    textStyle = LargeKeyText,
                    enabled = !status.isFinalizing,
                )
            } else {
                LabelKey(
                    label = "Start trip",
                    onClick = onStart,
                    modifier = Modifier.weight(1f),
                    icon = WheelIcons.Play,
                    tone = KeyTone.Primary,
                    height = 64.dp,
                    textStyle = LargeKeyText,
                )
            }
        }
    }
}
