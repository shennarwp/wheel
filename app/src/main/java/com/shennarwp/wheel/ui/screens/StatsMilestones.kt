package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.stats.Milestone
import com.shennarwp.wheel.core.stats.Milestones
import com.shennarwp.wheel.ui.components.OnScreen
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPopup
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.screenGlass
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatShortDay
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.tripTitle
import java.util.Locale

/** How many milestones are on the page itself. */
private const val SHOWN = 4

internal val Milestone.title: String
    get() = when (this) {
        is Milestone.Distance -> String.format(Locale.US, "%,d km in total", km)
        is Milestone.TripCount -> String.format(Locale.US, "%,d trips", count)
        is Milestone.NewCountry -> "First trip in ${formatCountry(country)}"
        is Milestone.LongestTrip -> "New longest trip, ${formatDistance(meters)}"
    }

/** What was reached with the [trips] of the chosen period, counted from the first of [allTrips]. Each one opens its trip. */
@Composable
internal fun MilestoneList(allTrips: List<Trip>, trips: List<Trip>, onOpenTrip: (String) -> Unit) {
    val milestones = remember(allTrips, trips) {
        val shown = trips.mapTo(mutableSetOf()) { it.id }
        Milestones.of(allTrips).filter { it.trip.id in shown }
    }
    if (milestones.isEmpty()) return
    // Still open after coming back from one of the trips.
    var showsAll by rememberSaveable { mutableStateOf(false) }
    val rows = @Composable { some: List<Milestone>, endsWithDivider: Boolean ->
        some.forEachIndexed { index, milestone ->
            val trip = milestone.trip
            RecordRow(
                RecordFigure(milestone.title, tripTitle(trip), formatShortDay(trip.localDate)) { onOpenTrip(trip.id) },
                divider = endsWithDivider || index < some.lastIndex,
            )
        }
    }
    Section("Milestones", Modifier.padding(top = 18.dp), titleOnCard = true) {
        val hasMore = milestones.size > SHOWN
        rows(milestones.take(SHOWN), hasMore)
        if (hasMore) ValueRow("All milestones", milestones.size.toString(), divider = false, onClick = { showsAll = true })
    }
    if (showsAll) {
        WheelPopup("Milestones", onDismiss = { showsAll = false }) {
            val list = @Composable { Column { rows(milestones, false) } }
            if (ClusterStyle.isW220) Column(Modifier.bezel().screenGlass().padding(horizontal = 12.dp, vertical = 4.dp)) { OnScreen(list) } else list()
        }
    }
}
