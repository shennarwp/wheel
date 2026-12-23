package com.shennarwp.wheel.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CompactSpeedometer
import com.shennarwp.wheel.ui.components.ControlBar
import com.shennarwp.wheel.ui.components.DisplayText
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.ElapsedDial
import com.shennarwp.wheel.ui.components.ElevationDial
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.KnobAction
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.Lamp
import com.shennarwp.wheel.ui.components.LampStrip
import com.shennarwp.wheel.ui.components.LampTone
import com.shennarwp.wheel.ui.components.LargeKeyText
import com.shennarwp.wheel.ui.components.LiveMap
import com.shennarwp.wheel.ui.components.MapField
import com.shennarwp.wheel.ui.components.SideAction
import com.shennarwp.wheel.ui.components.SmallKeyText
import com.shennarwp.wheel.ui.components.Speedometer
import com.shennarwp.wheel.ui.components.StackedKey
import com.shennarwp.wheel.ui.components.W204CompactSpeedometer
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val GPS_TIMEOUT_MS = 10_000L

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

/** What the vehicle and settings contribute to the dials. */
internal data class DialSetup(
    val thresholds: SpeedThresholds = SpeedThresholds(),
    val odometerKm: Double? = null,
)

@Composable
fun RecordingScreen(
    repository: WheelRepository,
    startSource: TriggerSource?,
    onSaved: (String) -> Unit,
    onClosed: () -> Unit,
) {
    val context = LocalContext.current
    val status by RecordingController.status.collectAsStateWithLifecycle()
    var pendingStart by rememberSaveable { mutableStateOf(startSource != null) }
    var requestedSource by rememberSaveable { mutableStateOf(startSource ?: TriggerSource.MANUAL) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var wasRecording by rememberSaveable { mutableStateOf(false) }

    val setup by produceState(DialSetup(), repository, status.vehicleId) {
        value = runCatching {
            DialSetup(
                thresholds = repository.loadSettings().speedThresholds,
                odometerKm = repository.listVehicles().firstOrNull { it.id == status.vehicleId }?.odometerKm,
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
        onBack = onClosed,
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
) {
    var showMap by rememberSaveable { mutableStateOf(false) }
    val elapsed = rememberElapsedSeconds(status)
    val hasGps = status.lastFixAtUtcMs?.let {
        // Reads the clock again on every elapsed tick.
        elapsed >= 0 && System.currentTimeMillis() - it < GPS_TIMEOUT_MS
    } ?: false
    val distance = remember(status.liveSegments) { trackMeters(status.liveSegments) }
    val w204 = ClusterStyle.isW204

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (isLandscape()) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val mapVisible = showMap && status.isRecording
                if (mapVisible) {
                    LiveMap(
                        segments = status.liveSegments,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        keysModifier = Modifier.padding(end = 20.dp, bottom = 40.dp),
                    )
                } else {
                    Box(
                        Modifier.weight(1f).fillMaxHeight().padding(start = 20.dp, top = 8.dp, bottom = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MainSpeedometer(status, setup, hasGps, distance)
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp)) {
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        when {
                            !status.isRecording -> BackKey(onBack)
                            !(w204 && mapVisible) -> StatusLamps(status, hasGps)
                        }
                    }
                    message?.let { Caption(it, Modifier.padding(horizontal = 20.dp).padding(top = 8.dp), WheelColors.RedInk) }
                    if (mapVisible) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.Center) {
                            if (w204) {
                                Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                                    MapInstruments(status, hasGps, distance, elapsed)
                                }
                            } else {
                                MapReadout(status, distance, elapsed)
                            }
                        }
                    } else {
                        SmallDials(status, hasGps, elapsed, Modifier.weight(1f).padding(horizontal = 20.dp), shrink = true)
                    }
                    Footer(status, showMap, { showMap = !showMap }, onStart, onStop)
                }
            }
        } else if (showMap && status.isRecording) {
            Column(Modifier.fillMaxSize()) {
                LiveMap(
                    segments = status.liveSegments,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    keysModifier = Modifier.padding(end = 20.dp, bottom = 40.dp),
                )
                HorizontalDivider(color = WheelColors.WellBorder)
                if (!w204) MapReadout(status, distance, elapsed)
                Footer(status, showMap, { showMap = !showMap }, onStart, onStop)
            }
            Box(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
                if (w204) MapInstruments(status, hasGps, distance, elapsed) else StatusLamps(status, hasGps)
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
                        // The lamps sit in the corners beside the top of the dial.
                        Box {
                            val dial = Modifier.edgeToEdge(12.dp).fillMaxWidth().padding(top = 26.dp)
                            MainSpeedometer(status, setup, hasGps, distance, dial)
                            if (status.isRecording) StatusLamps(status, hasGps) else BackKey(onBack)
                        }
                    } else {
                        if (status.isRecording) StatusLamps(status, hasGps) else BackKey(onBack)
                        message?.let { Caption(it, Modifier.padding(top = 12.dp), WheelColors.RedInk) }
                        MainSpeedometer(status, setup, hasGps, distance, Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                    SmallDials(status, hasGps, elapsed)
                }
                Footer(status, showMap, { showMap = !showMap }, onStart, onStop)
            }
        }
    }
}

@Composable
private fun MainSpeedometer(
    status: RecordingStatus,
    setup: DialSetup,
    hasGps: Boolean,
    distance: Double,
    modifier: Modifier = Modifier,
) {
    Speedometer(
        speedKmh = if (hasGps) status.liveSpeedKmh else 0.0,
        tripMeters = distance,
        odometerKm = setup.odometerKm?.plus(distance / 1_000.0),
        thresholdsKmh = setup.thresholds.thresholdsKmh,
        modifier = modifier,
        note = triggerLabel(status.triggerSource).first.takeIf { status.isRecording },
    )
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

private fun recordingLabel(status: RecordingStatus) = if (status.isFinalizing) "Saving" else "Recording"

private fun gpsLabel(hasGps: Boolean) = if (hasGps) "GPS" else "No GPS"

@Composable
private fun StatusLamps(status: RecordingStatus, hasGps: Boolean) {
    if (ClusterStyle.isW204) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            CornerLamp(recordingLabel(status), WheelIcons.Record, WheelColors.Red)
            CornerLamp(gpsLabel(hasGps), WheelIcons.Gps, if (hasGps) WheelColors.Green else WheelColors.Amber)
        }
        return
    }
    LampStrip {
        Lamp(recordingLabel(status), null, LampTone.Red, 1.25f)
        Lamp(gpsLabel(hasGps), WheelIcons.Gps, if (hasGps) LampTone.Green else LampTone.Amber, 1f)
        val (label, icon) = triggerLabel(status.triggerSource)
        Lamp(label, icon, LampTone.Off, 1.25f)
    }
}

@Composable
private fun CornerLamp(label: String, icon: ImageVector, color: Color) {
    Column(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(26.dp), color)
        Text(label, style = SmallKeyText, color = color)
    }
}

/** What the W204 design shows over the map: a small speedometer, and the lamps and the time beside it. */
@Composable
private fun MapInstruments(status: RecordingStatus, hasGps: Boolean, distance: Double, elapsed: Long) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        W204CompactSpeedometer(if (hasGps) status.liveSpeedKmh else 0.0, distance, Modifier.weight(1f, fill = false).widthIn(max = 212.dp))
        Column(Modifier.padding(start = 16.dp, top = 6.dp).width(112.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MapField { CornerLamp(gpsLabel(hasGps), WheelIcons.Gps, if (hasGps) WheelColors.Green else WheelColors.Amber) }
            MapField {
                Text(recordingLabel(status), style = SmallKeyText, color = WheelColors.Red)
                DisplayText(formatDuration(elapsed.toDouble()), 26f)
            }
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
            ElevationDial(elevation, accuracy, dialSize())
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
private fun MapReadout(status: RecordingStatus, distance: Double, elapsed: Long) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompactSpeedometer(status.liveSpeedKmh, Modifier.weight(1f))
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
    if (ClusterStyle.isW204) {
        ControlBar(
            knob = if (status.isRecording) {
                KnobAction(
                    if (status.isFinalizing) "Saving" else "Stop",
                    WheelIcons.Stop,
                    WheelColors.Red,
                    if (status.isFinalizing) "Saving trip" else "Stop trip",
                    enabled = !status.isFinalizing,
                    onClick = onStop,
                )
            } else {
                KnobAction("Start", WheelIcons.Play, WheelColors.Amber, "Start trip", onClick = onStart)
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

private fun trackMeters(segments: List<TrackSegment>): Double = segments.sumOf { segment ->
    segment.points.zipWithNext { from, to -> Geodesic.distanceMeters(from.geoPoint, to.geoPoint) }.sum()
}
