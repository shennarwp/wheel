package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.DrivenRoads
import com.shennarwp.wheel.data.TripLookup
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.KeptValues
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.MonthChart
import com.shennarwp.wheel.ui.components.NewRoadsLegend
import com.shennarwp.wheel.ui.components.PageSection
import com.shennarwp.wheel.ui.components.RoadsLegend
import com.shennarwp.wheel.ui.components.RoadsMap
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.isSidewaysPhone
import com.shennarwp.wheel.ui.components.pageInset
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatShare
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

private const val TITLE = "Where you’ve driven"

/** All roads of [trips] on one map, with the [newRoads] in another colour. Neither they nor the map are loaded before they are scrolled into view. */
@Composable
internal fun DrivenRoadsSection(trips: List<Trip>, newRoads: List<List<GeoPoint>>, load: (List<Trip>) -> Flow<DrivenRoads>) {
    var wasSeen by rememberSaveable { mutableStateOf(false) }
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    // Kept with their trips, so that the page is as long as before when one comes back to it.
    val kept = viewModel<KeptValues>()
    val driven by produceState(kept.get<Pair<List<Trip>, DrivenRoads>>(TITLE)?.takeIf { it.first == trips }?.second, trips, wasSeen) {
        if (!wasSeen) return@produceState
        val last = kept.get<Pair<List<Trip>, DrivenRoads>>(TITLE)?.takeIf { it.first == trips }?.second
        value = last
        if (last != null) return@produceState
        load(trips).catch { emit(DrivenRoads.Failed) }.collect {
            value = it
            if (it.map != null && it.done == it.total) kept[TITLE] = trips to it
        }
    }
    val roads = driven?.map
    val figures = @Composable {
        val shown = driven
        when {
            shown == DrivenRoads.Failed -> Caption("Could not load the routes.")
            roads == null || shown == null -> Caption("Loading routes")
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
                    LabeledFigure("Different roads", formatDistance(roads.meters), Modifier.weight(1f))
                    RoadsLegend()
                }
                if (newRoads.isNotEmpty()) NewRoadsLegend()
                if (shown.done < shown.total) Caption("Adding trip ${shown.done + 1} of ${shown.total}")
            }
        }
    }

    if (isExpanded && roads != null) {
        FullScreenDialog(onDismiss = { isExpanded = false }) {
            val map = @Composable { modifier: Modifier -> RoadsMap(roads.roads, driven?.focus.orEmpty(), modifier, newRoads, keysModifier = expandedMapKeys()) }
            if (isSidewaysPhone()) {
                val focus = driven?.focus.orEmpty()
                SidewaysMap(
                    title = TITLE,
                    onBack = { isExpanded = false },
                    shape = remember(roads, focus) { widthToHeight(if (focus.isEmpty()) roads.roads.flatMap { it.points } else focus.map { it.geoPoint }) },
                    map = map,
                    controls = {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                            LabeledFigure("Different roads", formatDistance(roads.meters), Modifier.weight(1f))
                            if (newRoads.isNotEmpty()) NewRoadsLegend()
                            RoadsLegend()
                        }
                    },
                )
                return@FullScreenDialog
            }
            ExpandedMap(
                title = TITLE,
                onBack = { isExpanded = false },
                map = map,
                controls = { Box(Modifier.padding(top = 12.dp)) { figures() } },
            )
        }
    }
    Column {
        PageSection(TITLE, Modifier.padding(top = 18.dp))
        val frame = mapFrame()
        Box(Modifier.onGloballyPositioned { if (!wasSeen && it.boundsInWindow().height > 0f) wasSeen = true }) {
            if (roads == null) Box(frame) else RoadsMap(roads.roads, driven?.focus.orEmpty(), frame, newRoads, onClick = { isExpanded = true })
        }
        Box(Modifier.padding(top = 12.dp).pageInset()) { figures() }
    }
}

/** How much of [trips] was on roads that no trip before used, and how much that was in each of the last twelve months. */
@Composable
internal fun NewRoads(allTrips: List<Trip>, trips: List<Trip>, metersByTrip: Map<String, Double>, reading: TripLookup?) {
    val known = trips.filter { it.id in metersByTrip }
    if (known.isEmpty() && reading == null) return
    val today = rememberToday()
    Section("New roads", Modifier.padding(top = 18.dp), titleOnCard = true) {
        if (reading != null) {
            Reading(reading)
            return@Section
        }
        val meters = known.sumOf { metersByTrip.getValue(it.id) }
        ValueRow("On new roads", formatDistance(meters))
        ValueRow("Share of all km", formatShare(meters, known.sumOf { it.stats?.distanceMeters ?: 0.0 }), divider = false)
        val first = YearMonth.from(today).minusMonths(11)
        val byMonth = remember(allTrips, metersByTrip, first) {
            val months = allTrips.groupBy({ YearMonth.from(it.localDate) }, { metersByTrip[it.id] ?: 0.0 })
            List(12) { months[first.plusMonths(it.toLong())]?.sum() ?: 0.0 }
        }
        Caption("New km by month, last 12 months", Modifier.padding(top = 10.dp, bottom = 4.dp))
        MonthChart(byMonth, firstMonth = first.monthValue, title = "New roads by month")
    }
}
