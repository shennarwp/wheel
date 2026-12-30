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
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.stats.Town
import com.shennarwp.wheel.data.VisitedPlaces
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.KeptValues
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.OnScreen
import com.shennarwp.wheel.ui.components.PageSection
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.VisitedMap
import com.shennarwp.wheel.ui.components.WheelPopup
import com.shennarwp.wheel.ui.components.bezel
import com.shennarwp.wheel.ui.components.isSidewaysPhone
import com.shennarwp.wheel.ui.components.pageInset
import com.shennarwp.wheel.ui.components.screenGlass
import com.shennarwp.wheel.ui.components.visitedFocus
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.theme.ClusterStyle
import kotlinx.coroutines.CancellationException

private const val TITLE = "Places visited"

private val Town.fullName: String get() = listOfNotNull(name, countryCode?.let(::formatCountry)).joinToString(", ")

private fun visits(town: Town): String =
    formatCount(town.tripCount, "trip") + if (town.first == town.last) ", ${formatDay(town.first)}" else ", ${formatDay(town.first)} to ${formatDay(town.last)}"

/** The countries of [trips] on a map, with the towns in which they started or ended. It is loaded once it is scrolled into view. */
@Composable
internal fun VisitedPlacesSection(trips: List<Trip>, load: suspend (List<Trip>) -> VisitedPlaces) {
    if (trips.none { it.countries.isNotEmpty() }) return
    var wasSeen by rememberSaveable { mutableStateOf(false) }
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var showsCountries by rememberSaveable { mutableStateOf(false) }
    var showsTowns by rememberSaveable { mutableStateOf(false) }
    var hasFailed by remember { mutableStateOf(false) }
    // Kept with their trips, so that the page is as long as before when one comes back to it.
    val kept = viewModel<KeptValues>()
    val places by produceState(kept.get<Pair<List<Trip>, VisitedPlaces>>(TITLE)?.takeIf { it.first == trips }?.second, trips, wasSeen) {
        if (!wasSeen) return@produceState
        hasFailed = false
        try {
            value = kept.get<Pair<List<Trip>, VisitedPlaces>>(TITLE)?.takeIf { it.first == trips }?.second ?: load(trips).also { kept[TITLE] = trips to it }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            hasFailed = true
        }
    }
    val figures = @Composable { modifier: Modifier ->
        val shown = places
        if (shown == null) {
            Caption(if (hasFailed) "Could not load the places." else "Loading places", modifier)
        } else {
            Row(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                LabeledFigure("Countries", shown.countries.size.toString(), Modifier.weight(1f), if (shown.countries.isEmpty()) null else ({ showsCountries = true }))
                LabeledFigure("Towns", shown.towns.size.toString(), Modifier.weight(1f), if (shown.towns.isEmpty()) null else ({ showsTowns = true }))
            }
        }
    }

    val loaded = places
    if (isExpanded && loaded != null) {
        FullScreenDialog(onDismiss = { isExpanded = false }) {
            var selected by remember { mutableStateOf<Town?>(null) }
            val map = @Composable { modifier: Modifier ->
                VisitedMap(loaded.countries, loaded.towns, modifier, selected = selected, onSelect = { selected = it }, keysModifier = expandedMapKeys())
            }
            val town = @Composable { modifier: Modifier ->
                val chosen = selected
                if (chosen == null) {
                    LabeledFigure(
                        "Tap a town to see its name",
                        "${if (loaded.countries.size == 1) "1 country" else "${loaded.countries.size} countries"}, ${formatCount(loaded.towns.size, "town")}",
                        modifier,
                    )
                } else {
                    LabeledFigure(visits(chosen), chosen.fullName, modifier)
                }
            }
            if (isSidewaysPhone()) {
                SidewaysMap(
                    title = TITLE,
                    onBack = { isExpanded = false },
                    shape = remember(loaded) { widthToHeight(visitedFocus(loaded.countries, loaded.towns)) },
                    map = map,
                    controls = { town(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) },
                )
            } else {
                ExpandedMap(title = TITLE, onBack = { isExpanded = false }, map = map, controls = { town(Modifier.padding(top = 12.dp)) })
            }
        }
    }
    if (showsCountries) ListPopup("Countries", onDismiss = { showsCountries = false }) { CountryRows(trips) }
    if (showsTowns && loaded != null) {
        ListPopup("Towns", onDismiss = { showsTowns = false }) {
            Column {
                loaded.towns.forEachIndexed { index, town ->
                    ValueRow(town.fullName, formatCount(town.tripCount, "trip"), divider = index < loaded.towns.lastIndex, wrapsLabel = true)
                }
            }
        }
    }
    Column {
        PageSection(TITLE, Modifier.padding(top = 18.dp))
        val frame = mapFrame()
        Box(Modifier.onGloballyPositioned { if (!wasSeen && it.boundsInWindow().height > 0f) wasSeen = true }, Alignment.Center) {
            if (loaded == null) Box(frame) else VisitedMap(loaded.countries, loaded.towns, frame, onClick = { isExpanded = true })
        }
        figures(Modifier.padding(top = 12.dp).pageInset())
    }
}

@Composable
private fun ListPopup(title: String, onDismiss: () -> Unit, list: @Composable () -> Unit) {
    WheelPopup(title, onDismiss = onDismiss) {
        if (ClusterStyle.isW220) Column(Modifier.bezel().screenGlass().padding(horizontal = 12.dp, vertical = 4.dp)) { OnScreen(list) } else list()
    }
}
