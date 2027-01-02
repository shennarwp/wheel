package com.shennarwp.wheel.ui

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.components.ChartPoint
import com.shennarwp.wheel.ui.components.FullMapSpeedometer
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.MapDrive
import com.shennarwp.wheel.ui.components.MapSpeedometer
import com.shennarwp.wheel.ui.components.RecordingBar
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SpeedLegend
import com.shennarwp.wheel.ui.components.TimeChart
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.WithFloatingBar
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelTheme
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the same things in every design, since a change for one of them can alter the others. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class DesignScreenshots(private val design: ClusterDesign) {
    private val zone = TimeZone.getDefault()
    private val locale = Locale.getDefault()

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.UK)
        ClusterStyle.design = design
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(zone)
        Locale.setDefault(locale)
    }

    @Test
    fun dials() = compare("dials") {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            val drive = MapDrive(
                speedKmh = 87.0,
                meters = 12_340.0,
                seconds = 1_234,
                accuracyMeters = 4.0,
                startUtcMs = START,
                limitKmh = 100,
                odometerKm = 123_456.0,
            )
            FullMapSpeedometer(drive, listOf(50.0, 100.0, 130.0), Modifier.size(320.dp))
            MapSpeedometer(speedKmh = 87.0, tripMeters = 12_340.0, Modifier.size(112.dp))
        }
    }

    @Test
    fun parts() = compare("parts") {
        Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp)) {
            LabelKey("Start trip", {}, Modifier.fillMaxWidth(), WheelIcons.Play, KeyTone.Primary)
            LabelKey("Show map", {}, Modifier.fillMaxWidth(), WheelIcons.Map)
            Column {
                TripRow(trip, "Thu 1 Jan, 10:00", { trip.segments }, {}, isFirst = true)
                TripRow(trip.copy(id = "2", isStarred = true), "Wed 31 Dec, 18:30", { trip.segments }, {}, divider = false, note = "Coldest trip")
            }
            Section("Speed, km/h", titleOnCard = true) {
                TimeChart(speeds, "Speed over trip time", fixedMinY = 0.0, average = 62.0, unitName = "km/h", cursorX = { 600.0 })
            }
        }
    }

    @Test
    fun recordingBar() = compare("recording_bar") {
        // It floats over the page.
        WithFloatingBar(Modifier, bar = { RecordingBar(RecordingStatus(isRecording = true), {}, {}) }) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                TripRow(trip, "Thu 1 Jan, 10:00", { trip.segments }, {}, isFirst = true)
                TripRow(trip.copy(id = "2"), "Wed 31 Dec, 18:30", { trip.segments }, {}, divider = false)
            }
        }
    }

    @Test
    fun speedLegend() = compare("speed_legend") {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            val thresholds = listOf(30.0, 50.0, 80.0, 120.0)
            SpeedLegend(thresholds, setOf(0, 1, 2, 3), selected = null, onSelect = {})
            SpeedLegend(thresholds, setOf(0, 1, 2, 3), selected = 2, onSelect = {}, Modifier.width(248.dp))
        }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun compare(name: String, content: @Composable () -> Unit) = captureRoboImage(
        "src/test/screenshots/${design.name.lowercase()}_$name.png",
        // Edges are smoothed a little differently on other systems.
        RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
    ) {
        WheelTheme { Column(Modifier.pageBackground()) { content() } }
    }

    companion object {
        private const val START = 1_767_261_600_000L

        private val trip = Trip(
            id = "1",
            title = "Home to Konrad-Adenauer-Straße",
            startUtcMs = START,
            segments = listOf(
                TrackSegment(
                    listOf(49.60 to 6.10, 49.61 to 6.12, 49.63 to 6.12, 49.64 to 6.16, 49.62 to 6.19)
                        .mapIndexed { index, (lat, lng) -> TrackPoint(START + index * 300_000L, lat, lng) },
                ),
            ),
            stats = TripStats(distanceMeters = 12_340.0, durationSeconds = 1_234.0, avgSpeedKmh = 36.0, maxSpeedKmh = 87.0),
        )

        private val speeds = listOf(listOf(0.0, 48.0, 52.0, 97.0, 104.0, 88.0, 30.0, 0.0).mapIndexed { index, speed -> ChartPoint(index * 175.0, speed) })

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun designs(): List<ClusterDesign> = ClusterDesign.entries
    }
}
