package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.WeatherKind
import com.shennarwp.wheel.core.stats.DatedValue
import com.shennarwp.wheel.core.stats.YearReview
import com.shennarwp.wheel.core.stats.YearSpending
import com.shennarwp.wheel.core.stats.YearWeather
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CardShape
import com.shennarwp.wheel.ui.components.DistanceDrums
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.FullScreenDialog
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.MonthChart
import com.shennarwp.wheel.ui.components.PageSection
import com.shennarwp.wheel.ui.components.RoutesMap
import com.shennarwp.wheel.ui.components.ScreenSection
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.TripRow
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelPopup
import com.shennarwp.wheel.ui.components.framedPicture
import com.shennarwp.wheel.ui.components.hasWideCards
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.isSidewaysPhone
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.pageInset
import com.shennarwp.wheel.ui.components.produceKeptState
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.components.wideCard
import com.shennarwp.wheel.ui.formatConsumption
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatCountry
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatTemperature
import com.shennarwp.wheel.ui.formatTripDate
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.tripTitle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The current date, which is read again whenever the page comes back to the screen. */
@Composable
internal fun rememberToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    return today
}

/** The review of one [year], or of all finished years to choose from. */
@Composable
fun YearReviewScreen(repository: WheelRepository, year: Int?, onOpenTrip: (String) -> Unit, onBack: () -> Unit) {
    val today = rememberToday()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val trips by produceKeptState<List<Trip>?>("trips", null, repository, dataVersion) { repository.listTripSummaries() }
    val years = remember(trips, year, today) { YearReview.years(trips.orEmpty()).filter { if (year != null) it == year else it < today.year } }
    val spent by produceKeptState("spent", emptyList<Fueling>() to emptyList<Cost>(), repository, dataVersion) {
        val vehicles = repository.listVehicles()
        vehicles.flatMap { repository.listFuelings(it.id) } to vehicles.flatMap { repository.listCosts(it.id) }
    }
    val (fuelings, costs) = spent
    YearReviewContent(trips, years, repository::loadRoutePreview, onOpenTrip, onBack, repository::pointsWhereMostDriven, fuelings, costs)
}

/** How many trips had bad weather, and the coldest and the hottest one. */
@Composable
private fun Weather(weather: YearWeather, trips: Int, onOpenTrip: (String) -> Unit) {
    Section("Weather", Modifier.padding(top = 18.dp), titleOnCard = true) {
        WeatherKind.entries.filter { it >= WeatherKind.FOG }.forEach { kind ->
            weather.tripsByKind[kind]?.let { ValueRow(kind.label, formatCount(it, "trip")) }
        }
        fun figure(label: String, trip: Trip, celsius: Double?) =
            RecordFigure(label, "${tripTitle(trip)}, ${formatDay(trip.localDate)}", formatTemperature(celsius ?: 0.0)) { onOpenTrip(trip.id) }
        RecordRow(figure("Coldest trip", weather.coldest, weather.coldest.weather?.minTemperatureC), divider = true)
        RecordRow(figure("Hottest trip", weather.hottest, weather.hottest.weather?.maxTemperatureC), divider = false)
        if (weather.known < trips) Caption("The weather is known for ${weather.known} of ${formatCount(trips, "trip")}.", Modifier.padding(top = 2.dp, bottom = 6.dp))
    }
}

/** The routes of a year, and the points of them that the map opens on. */
private class YearRoutes(val routes: List<List<TrackSegment>>, val focus: List<TrackPoint>)

@Composable
internal fun YearReviewContent(
    trips: List<Trip>?,
    years: List<Int>,
    loadRoute: suspend (String) -> List<TrackSegment>,
    onOpenTrip: (String) -> Unit,
    onBack: () -> Unit,
    findFocus: suspend (List<List<TrackSegment>>) -> List<TrackPoint> = { emptyList() },
    fuelings: List<Fueling> = emptyList(),
    costs: List<Cost> = emptyList(),
) {
    var choosingYear by rememberSaveable { mutableStateOf(false) }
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
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).pageInset(), Arrangement.spacedBy(16.dp)) {
            LabeledFigure("Trips", review.trips.size.toString(), Modifier.weight(1f))
            LabeledFigure("Days driven", review.daysDriven.toString(), Modifier.weight(1f))
            LabeledFigure("Driving time", formatDuration(review.seconds), Modifier.weight(1f))
        }
    }

    yearRoutes?.takeIf { mapExpanded }?.let { shown ->
        FullScreenDialog(onDismiss = { mapExpanded = false }) {
            val map = @Composable { modifier: Modifier -> RoutesMap(shown.routes, modifier, shown.focus, keysModifier = expandedMapKeys()) }
            if (isSidewaysPhone()) {
                SidewaysMap(
                    title = review.year.toString(),
                    onBack = { mapExpanded = false },
                    shape = remember(shown) { widthToHeight(shown.focus.ifEmpty { shown.routes.flatten().flatMap { it.points } }.map { it.geoPoint }) },
                    map = map,
                    controls = { Box(Modifier.padding(start = 8.dp, top = 6.dp)) { figures() } },
                )
                return@FullScreenDialog
            }
            ExpandedMap(
                title = review.year.toString(),
                onBack = { mapExpanded = false },
                map = map,
                controls = { Box(Modifier.padding(top = 12.dp)) { figures() } },
            )
        }
    }
    if (choosingYear) {
        YearSheet(
            years = years,
            current = review.year,
            onSelect = {
                choosingYear = false
                chosenYear = it
            },
            onDismiss = { choosingYear = false },
        )
    }
    val summary = @Composable {
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            PageSection(review.year.toString())
            DistanceDrums(review.meters, digits = 6, size = DrumSize.Medium)
        }
        figures()
        if (review.busiestDay != null || review.previousMeters != null) {
            Group(if (ClusterStyle.isModern) Modifier.padding(top = 12.dp) else Modifier) {
                review.busiestDay?.let { (date, meters) ->
                    val day = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH).format(date)
                    ValueRow("Most in a day", "${formatDistance(meters)} on $day", divider = review.previousMeters != null)
                }
                review.previousMeters?.let { ValueRow("All of ${review.year - 1}", formatDistance(it), divider = false) }
            }
        }
    }
    // Sideways, the map stays in place and fills the column, on a tablet down to the figures below it.
    val holdsMap = isLandscape()
    val figuresBeside = holdsMap && !isLargeScreen()
    WheelPage(
        holdsContent = holdsMap,
        header = {
            BackHeader("Year in review", onBack) {
                if (years.size > 1) IconKeyTray { IconKey(WheelIcons.Calendar, "Go to year", { choosingYear = true }) }
            }
        },
        second = {
            if (figuresBeside) summary()
            Section("Distance by month, km", Modifier.padding(top = 18.dp, bottom = 8.dp), titleOnCard = true) {
                MonthChart(review.metersByMonth)
            }
            remember(review.year, fuelings, costs) { YearSpending.of(review.year, fuelings, costs) }?.let { FuelAndCosts(it) }
            review.weather?.let { Weather(it, review.trips.size, onOpenTrip) }
            review.longest?.let { trip ->
                if (ClusterStyle.isW220) {
                    ScreenSection("Longest trip", Modifier.padding(top = 14.dp), inset = 0.dp) {
                        TripRow(trip, formatTripDate(trip), loadRoute, { onOpenTrip(trip.id) }, divider = false, background = Color.Transparent)
                    }
                    return@let
                }
                PageSection("Longest trip", Modifier.padding(top = 18.dp, bottom = if (ClusterStyle.isModern) 6.dp else 0.dp))
                Box(if (ClusterStyle.isOneUi) Modifier.wideCard() else Modifier) {
                    TripRow(trip, formatTripDate(trip), loadRoute, { onOpenTrip(trip.id) }, divider = false, background = Color.Transparent)
                }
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
        val mapModifier = if (holdsMap) mapFrame(Modifier.weight(1f)) else mapFrame()
        yearRoutes?.let { RoutesMap(it.routes, mapModifier, it.focus, onClick = { mapExpanded = true }) } ?: Row(mapModifier) {}
        if (!figuresBeside) summary()
    }
}

/** What all vehicles used and cost in a year. */
@Composable
private fun FuelAndCosts(spending: YearSpending) {
    fun money(amount: Double, decimals: Int = 2) = formatMoney(amount, spending.currency, decimals)
    fun price(paid: DatedValue) = "${money(paid.value, 3)}/l on ${DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).format(paid.date)}"
    val rows = buildList {
        if (spending.fillUps > 0) {
            add("Fuel" to "${formatCount(spending.fillUps, "fill-up")}, ${String.format(Locale.ROOT, "%.0f l", spending.liters)}")
            spending.litersPer100Km?.let { add("Consumption" to formatConsumption(it)) }
            spending.cheapest?.let { add("Lowest price" to price(it)) }
            spending.mostExpensive?.let { add("Highest price" to price(it)) }
            add("Fuel costs" to money(spending.fuel))
        }
        if (spending.other != 0.0) {
            add("Other costs" to money(spending.other))
            if (spending.fillUps > 0) add("In total" to money(spending.fuel + spending.other))
        }
    }
    if (rows.isEmpty()) return
    Section("Fuel and costs", Modifier.padding(top = 18.dp), titleOnCard = true) {
        Column { rows.forEachIndexed { index, (label, value) -> ValueRow(label, value, divider = index < rows.lastIndex) } }
    }
}

/** How tall a map within a page is. A tablet has room for more of it. */
@Composable
private fun mapHeight(): Dp = when {
    !isLargeScreen() -> 230.dp
    isLandscape() -> (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    else -> 420.dp
}

/** The size and the edge of a map within a page. */
@Composable
internal fun mapFrame(height: Modifier = Modifier.height(mapHeight())): Modifier {
    if (ClusterStyle.isW220) return Modifier.padding(top = 14.dp).wide().framedPicture().fillMaxWidth().then(height)
    val shape = if (ClusterStyle.isModern) CardShape else RoundedCornerShape(10.dp)
    return Modifier
        .padding(top = 12.dp)
        .then(if (hasWideCards()) Modifier.overMargins() else Modifier)
        .fillMaxWidth()
        .then(height)
        .clip(shape)
        .border(1.dp, WheelColors.Divider, shape)
}

/** All [years] with trips, newest first. */
@Composable
private fun YearSheet(years: List<Int>, current: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    WheelPopup("Go to year", onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val columns = if (isSidewaysPhone()) 6 else 4
            years.chunked(columns).forEach { row ->
                // The keys of the last row are as wide as the others. A tray that shows ends with them.
                val missing = if (years.size > columns) columns - row.size else 0
                val trayShows = !ClusterStyle.isModern && !ClusterStyle.isW220
                Row(Modifier.fillMaxWidth()) {
                    KeyTray(Modifier.weight(if (trayShows) row.size.toFloat() else 1f)) {
                        row.forEach { year ->
                            LabelKey(
                                year.toString(),
                                { onSelect(year) },
                                Modifier.weight(1f),
                                tone = if (year == current) KeyTone.Primary else KeyTone.Neutral,
                                height = 50.dp,
                            )
                        }
                        if (!trayShows) repeat(missing) { Spacer(Modifier.weight(1f)) }
                    }
                    if (trayShows && missing > 0) Spacer(Modifier.weight(missing.toFloat()))
                }
            }
        }
    }
}
