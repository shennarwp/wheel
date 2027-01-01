package com.shennarwp.wheel.widget

import android.app.Application
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.DriveFigures
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.model.WidgetHighlight
import com.shennarwp.wheel.core.stats.Highlight
import com.shennarwp.wheel.ui.theme.ClusterStyle
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the overview widget in every design: with the route of a record, and with a figure that has none. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w400dp-h800dp-xhdpi")
class WidgetScreenshots(private val design: ClusterDesign) {
    private val today = LocalDate.of(2026, 3, 30)

    @Before
    fun setUp() {
        ClusterStyle.design = design
    }

    @Test
    fun record() = compare("widget_record", Highlight.OfTrip(WidgetHighlight.LONGEST_DRIVE, trip))

    @Test
    fun figure() = compare("widget_figure", Highlight.FuelCost(Vehicle("car"), 147.2, "EUR", 84.1))

    @Test
    fun share() = compare("widget_share", Highlight.MonthComparison(480_000.0, 360_000.0, LocalDate.of(2026, 2, 28)), DpSize(260.dp, 160.dp))

    @OptIn(ExperimentalRoborazziApi::class)
    private fun compare(name: String, highlight: Highlight, size: DpSize = DpSize(360.dp, 200.dp)) {
        val overview = Overview(
            design = design,
            month = Overview.Month("March", "480 km", "21 trips", listOf("9 h 12 min driving", "9 h 12 min")),
            middle = runBlocking { overviewMiddle(highlight, today) { route } },
            parked = Overview.Line("Hauptstraße", listOf("18:04")),
            reminder = Overview.Line("Oil change", listOf("in 20 days or 1328 km", "in 20 days"), "car"),
        )
        val picture = overviewPicture(ApplicationProvider.getApplicationContext(), overview, overviewLayout(overview, size, 1f))
        // Edges are smoothed a little differently on other systems.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f))
        picture.captureRoboImage("src/test/screenshots/${design.name.lowercase()}_$name.png", options)
    }

    companion object {
        private val route = listOf(listOf(49.60 to 6.10, 49.61 to 6.12, 49.63 to 6.12, 49.64 to 6.16, 49.62 to 6.19).map { (lat, lng) -> GeoPoint(lat, lng) })

        private val trip = Trip(
            id = "1",
            title = "Home → Konrad-Adenauer-Straße",
            startUtcMs = 1_767_261_600_000L,
            stats = TripStats(distanceMeters = 612_340.0, durationSeconds = 22_000.0, drive = DriveFigures(longestDriveMeters = 312_000.0, longestDriveSeconds = 11_220.0)),
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun designs(): List<ClusterDesign> = ClusterDesign.entries
    }
}
