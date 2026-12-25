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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.data.DrivenRoads
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.RoadsLegend
import com.shennarwp.wheel.ui.components.RoadsMap
import com.shennarwp.wheel.ui.components.SectionTitle
import com.shennarwp.wheel.ui.formatDistance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

private const val TITLE = "Where you’ve driven"

/** All roads of [trips] on one map. Neither they nor the map are loaded before they are scrolled into view. */
@Composable
internal fun DrivenRoadsSection(trips: List<Trip>, load: (List<Trip>) -> Flow<DrivenRoads>) {
    var wasSeen by rememberSaveable { mutableStateOf(false) }
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val driven by produceState<DrivenRoads?>(null, trips, wasSeen) {
        if (!wasSeen) return@produceState
        value = null
        load(trips).catch { emit(DrivenRoads.Failed) }.collect { value = it }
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
                if (shown.done < shown.total) Caption("Adding trip ${shown.done + 1} of ${shown.total}")
            }
        }
    }

    if (isExpanded && roads != null) {
        FullScreenDialog(onDismiss = { isExpanded = false }) {
            ExpandedMap(
                title = TITLE,
                onBack = { isExpanded = false },
                map = { RoadsMap(roads.roads, driven?.focus.orEmpty(), it, keysModifier = Modifier.padding(end = 16.dp, bottom = 16.dp)) },
                controls = { Box(Modifier.padding(top = 12.dp)) { figures() } },
            )
        }
    }
    Column {
        SectionTitle(TITLE, Modifier.padding(top = 18.dp))
        val frame = mapFrame()
        Box(Modifier.onGloballyPositioned { if (!wasSeen && it.boundsInWindow().height > 0f) wasSeen = true }) {
            if (roads == null) Box(frame) else RoadsMap(roads.roads, driven?.focus.orEmpty(), frame, onClick = { isExpanded = true })
        }
        Box(Modifier.padding(top = 12.dp)) { figures() }
    }
}
