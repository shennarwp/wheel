package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.stats.YearReview
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CardShape
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.MonthChart
import com.shennarwp.wheel.ui.components.RoutesMap
import com.shennarwp.wheel.ui.components.ScreenSection
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.framedPicture
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun YearReviewScreen(repository: WheelRepository, onOpenTrip: (String) -> Unit, onBack: () -> Unit) {
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val trips by produceState<List<Trip>?>(initialValue = null, repository, dataVersion) {
        value = repository.listTripSummaries()
    }
    YearReviewContent(trips, repository::loadRoutePreview, onOpenTrip, onBack, repository::pointsWhereMostDriven)
}

/** The routes of a year, and the points of them that the map opens on. */
private class YearRoutes(val routes: List<List<TrackSegment>>, val focus: List<TrackPoint>)

@Composable
internal fun YearReviewContent(
    trips: List<Trip>?,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onOpenTrip: (String) -> Unit,
    onBack: () -> Unit,
    findFocus: suspend (List<List<TrackSegment>>) -> List<TrackPoint> = { emptyList() },
) {
    val years = remember(trips) { YearReview.years(trips.orEmpty()) }
    var chosenYear by rememberSaveable { mutableStateOf<Int?>(null) }
    val year = chosenYear?.takeIf { it in years } ?: years.firstOrNull()
    val review = remember(trips, year) { year?.let { YearReview.of(it, trips.orEmpty()) } }
    if (review == null) {
        WheelPage(header = { BackHeader("Year in review", onBack) }) {
            if (trips != null) Caption("Your year appears here after the first trip.", Modifier.padding(top = 16.dp))
        }
        return
    }
    val yearRoutes by produceState<YearRoutes?>(null, review.trips) {
        value = null
        val routes = review.trips.map { trip -> runCatching { loadRoute(trip.id) }.getOrDefault(emptyList()) }
        value = YearRoutes(routes, findFocus(routes))
    }
    var mapExpanded by rememberSaveable { mutableStateOf(false) }
    val figures = @Composable {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(16.dp)) {
            LabeledFigure("Trips", review.trips.size.toString(), Modifier.weight(1f))
            LabeledFigure("Days driven", review.daysDriven.toString(), Modifier.weight(1f))
            LabeledFigure("Driving time", formatDuration(review.seconds), Modifier.weight(1f))
        }
    }

    yearRoutes?.takeIf { mapExpanded }?.let { shown ->
        FullScreenDialog(onDismiss = { mapExpanded = false }) {
            ExpandedMap(
                title = review.year.toString(),
                onBack = { mapExpanded = false },
                map = { RoutesMap(shown.routes, it, shown.focus, keysModifier = Modifier.padding(end = 16.dp, bottom = 16.dp)) },
                controls = { Box(Modifier.padding(top = 12.dp)) { figures() } },
            )
        }
    }
    WheelPage(
        header = {
            BackHeader("Year in review", onBack) {
                if (years.size > 1) {
                    val index = years.indexOf(review.year)
                    Thumbwheel(
                        description = "Year",
                        previous = years.getOrNull(index + 1)?.toString(),
                        current = review.year.toString(),
                        next = years.getOrNull(index - 1)?.toString(),
                        onStep = { direction -> years.getOrNull(index - direction)?.let { chosenYear = it } },
                        width = 72.dp,
                        height = 64.dp,
                        textSize = 19f,
                        sideTextSize = 13f,
                    )
                }
            }
        },
        second = {
            Section("Distance by month, km", Modifier.padding(top = 18.dp, bottom = 8.dp), titleOnCard = true) {
                MonthChart(review.metersByMonth)
            }
            review.longest?.let { trip ->
                if (ClusterStyle.isW220) {
                    ScreenSection("Longest trip", Modifier.padding(top = 14.dp), inset = 0.dp) {
                        TripRow(trip, formatTripDate(trip), loadRoute, { onOpenTrip(trip.id) }, divider = false, background = Color.Transparent)
                    }
                    return@let
                }
                SectionTitle("Longest trip", Modifier.padding(top = 18.dp, bottom = if (ClusterStyle.isModern) 6.dp else 0.dp))
                TripRow(trip, formatTripDate(trip), loadRoute, { onOpenTrip(trip.id) }, divider = false, background = Color.Transparent)
            }
            if (review.countries.isNotEmpty()) {
                Section("Countries", Modifier.padding(top = 18.dp), titleOnCard = ClusterStyle.isW220) {
                    review.countries.forEachIndexed { index, (country, count) ->
                        ValueRow(formatCountry(country), formatCount(count, "trip"), divider = index < review.countries.lastIndex)
                    }
                }
            }
        },
    ) {
        val shape = if (ClusterStyle.isModern) CardShape else RoundedCornerShape(10.dp)
        val mapModifier = if (ClusterStyle.isW220) Modifier.padding(top = 14.dp).wide().framedPicture().fillMaxWidth().height(230.dp) else Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .height(230.dp)
            .clip(shape)
            .border(1.dp, WheelColors.Divider, shape)
        yearRoutes?.let { RoutesMap(it.routes, mapModifier, it.focus, onClick = { mapExpanded = true }) } ?: Row(mapModifier) {}
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            SectionTitle(review.year.toString())
            DistanceDrums(review.meters, digits = 6, size = DrumSize.Medium)
        }
        figures()
        if (review.busiestDay == null && review.previousMeters == null) return@WheelPage
        Group(if (ClusterStyle.isModern) Modifier.padding(top = 12.dp) else Modifier) {
            review.busiestDay?.let { (date, meters) ->
                val day = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH).format(date)
                ValueRow("Most in a day", "${formatDistance(meters)} on $day", divider = review.previousMeters != null)
            }
            review.previousMeters?.let { ValueRow("All of ${review.year - 1}", formatDistance(it), divider = false) }
        }
    }
}
