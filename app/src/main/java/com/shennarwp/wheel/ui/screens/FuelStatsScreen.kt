package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.stats.DatedValue
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.stats.FuelRange
import com.shennarwp.wheel.core.stats.FuelStats
import com.shennarwp.wheel.core.stats.MonthSpending
import com.shennarwp.wheel.core.stats.TemperatureConsumption
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.LevelBar
import com.shennarwp.wheel.ui.components.Section
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SpendingChart
import com.shennarwp.wheel.ui.components.SpendingColors
import com.shennarwp.wheel.ui.components.TemperatureChart
import com.shennarwp.wheel.ui.components.ValueChart
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.formatConsumption
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatMonth
import com.shennarwp.wheel.ui.formatShortDay
import com.shennarwp.wheel.ui.formatTemperature
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelType
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/** Consumption, CO₂ and costs of a vehicle. */
@Composable
fun FuelStatsScreen(repository: WheelRepository, vehicleId: String, onBack: () -> Unit) {
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val today = rememberToday()
    val entries by produceState<Pair<FuelLog, List<Cost>>?>(null, repository, vehicleId, dataVersion, today) {
        value = FuelLog(repository.listFuelings(vehicleId)) to repository.listCosts(vehicleId)
    }
    val trips by produceState(emptyList<Trip>(), repository, vehicleId, dataVersion) {
        value = repository.listTripSummaries().filter { it.vehicleId == vehicleId }
    }
    val (log, costs) = entries ?: return
    FuelStatsContent(log, costs, onBack, today, trips)
}

private val FuelRange.label: String
    get() = when (this) {
        FuelRange.LAST_10 -> "Last 10"
        FuelRange.LAST_20 -> "Last 20"
        FuelRange.YEAR -> "Year"
        FuelRange.ALL -> "All"
    }

/** What the chart can show. */
private enum class FuelFigure(val title: String) {
    CONSUMPTION("Consumption"),
    PRICE("Price per litre"),
    COSTS("Fuel cost per 100 km"),
    DISTANCE("Distance per tank"),
    ;

    /** Short enough for a quarter of a small screen. */
    fun key(currency: String): String = when (this) {
        CONSUMPTION -> "l/100"
        PRICE -> "${currencySign(currency)}/l"
        COSTS -> "${currencySign(currency)}/100"
        DISTANCE -> "km"
    }

    fun values(stats: FuelStats): List<DatedValue> = when (this) {
        CONSUMPTION -> stats.consumptions
        PRICE -> stats.prices
        COSTS -> stats.costsPer100Km
        DISTANCE -> stats.distances
    }

    fun average(stats: FuelStats): Double? = when (this) {
        CONSUMPTION -> stats.consumption?.per100Km
        PRICE -> stats.pricePerLiter
        COSTS -> stats.fuelCosts?.per100Km
        DISTANCE -> stats.distances.map { it.value }.average().takeIf { !it.isNaN() }
    }

    fun format(value: Double, currency: String): String = when (this) {
        CONSUMPTION -> formatConsumption(value)
        PRICE -> formatMoney(value, currency, decimals = 3)
        COSTS -> formatMoney(value, currency)
        DISTANCE -> kilometres(value)
    }
}

@Composable
internal fun FuelStatsContent(log: FuelLog, costs: List<Cost>, onBack: () -> Unit, today: LocalDate = LocalDate.now(), trips: List<Trip> = emptyList()) {
    var chosen by rememberSaveable { mutableStateOf(FuelRange.ALL) }
    val choices = FuelRange.choices(log.entries.size)
    // Fill-ups may have been deleted since.
    val range = if (chosen in choices) chosen else FuelRange.ALL
    val stats = remember(log, costs, range, today) { FuelStats(log, costs, range, today) }
    val hasData = log.entries.isNotEmpty() || costs.isNotEmpty()
    WheelPage(
        header = {
            val isTight = isLandscape() && !isLargeScreen()
            // Next to the title, "Last 10" only fits on one of three keys with the narrow letters of the W204 and W220. The line below them says what "10" counts.
            val isShort = isTight && (choices.size > 3 || !(ClusterStyle.isW204 || ClusterStyle.isW220))
            val titleStyle = if (isTight) WheelType.ScreenTitle.copy(fontSize = 20.sp) else WheelType.ScreenTitle
            val ranges = @Composable { modifier: Modifier ->
                SelectorKeys(choices.map { it to if (isShort) it.label.removePrefix("Last ") else it.label }, range, { chosen = it }, modifier, height = 48.dp)
            }
            TitleAndChoice(
                { BackHeader("Statistics", onBack, titleStyle) },
                if (hasData) ({ beside -> ranges(if (beside) Modifier.fillMaxWidth() else Modifier.edgeToEdge().fillMaxWidth().padding(top = 6.dp)) }) else null,
            )
        },
        second = {
            MonthlyCosts(log, costs, stats.currency, today)
            Spending(stats)
        },
    ) {
        if (!hasData) {
            Caption("The statistics appear here after the first fill-ups.", Modifier.padding(top = 20.dp))
        } else {
            Caption(rangeText(stats, range, today), Modifier.padding(top = 10.dp))
        }
        if (stats.entries.isNotEmpty()) {
            Chart(stats, today)
            Averages(stats)
            Temperature(stats, trips, today)
        }
    }
}

private fun rangeText(stats: FuelStats, range: FuelRange, today: LocalDate): String {
    val first = stats.entries.firstOrNull()?.fueling?.date
    return when {
        first != null -> "${formatCount(stats.entries.size, "fill-up")} since ${formatDay(first, today)}"
        range == FuelRange.YEAR -> "No fill-ups in the last year"
        else -> "No fill-ups yet"
    }
}

@Composable
private fun Chart(stats: FuelStats, today: LocalDate) {
    var figure by rememberSaveable { mutableStateOf(FuelFigure.CONSUMPTION) }
    val values = remember(stats, figure) { figure.values(stats) }
    // The latest one, until another one is touched.
    var touched by remember(values) { mutableStateOf<Int?>(null) }
    SelectorKeys(FuelFigure.entries.map { it to it.key(stats.currency) }, figure, { figure = it }, Modifier.edgeToEdge().fillMaxWidth().padding(top = 10.dp), height = 48.dp)
    Section(figure.title, Modifier.padding(top = 18.dp, bottom = 4.dp), titleOnCard = true) {
        Column {
            if (values.isEmpty()) {
                val reason = if (figure == FuelFigure.PRICE) "a fill-up with its price" else "two full tanks in a row"
                Caption("This needs $reason.", Modifier.padding(vertical = 8.dp))
                return@Column
            }
            val selected = touched ?: values.lastIndex
            val value = values[selected]
            ValueRow(formatDay(value.date, today), figure.format(value.value, stats.currency), divider = false)
            val average = figure.average(stats).takeIf { values.size > 1 }
            ValueChart(
                values = values.map { it.value },
                average = average,
                selected = selected,
                onSelect = { touched = it },
                firstLabel = formatShortDay(values.first().date, today),
                lastLabel = formatShortDay(values.last().date, today),
                description = "${figure.title}, ${formatCount(values.size, "value")} from ${figure.format(values.minOf { it.value }, stats.currency)}" +
                    " to ${figure.format(values.maxOf { it.value }, stats.currency)}",
            )
            if (average != null) Caption("Dashed: average ${figure.format(average, stats.currency)}", Modifier.padding(top = 2.dp, bottom = 4.dp))
        }
    }
}

@Composable
private fun Averages(stats: FuelStats) {
    val currency = stats.currency
    val rows = buildList {
        stats.consumption?.let {
            add("Consumption" to formatConsumption(it.per100Km))
            add("Distance" to kilometres(it.km))
            add("Fuel used" to String.format(Locale.ROOT, "%.1f l", it.total))
        }
        stats.fuelCosts?.let { add("Fuel cost" to "${formatMoney(it.per100Km, currency)}/100 km") }
        stats.everything?.let { add("All costs" to "${formatMoney(it.per100Km, currency)}/100 km") }
        stats.pricePerLiter?.let { add("Price per litre" to formatMoney(it, currency, decimals = 3)) }
        stats.co2?.let {
            // Per 100 km in kg is per km in 10 g.
            add("CO₂ per km" to String.format(Locale.ROOT, "%.0f g", it.per100Km * 10))
            add("CO₂ in total" to String.format(Locale.ROOT, "%.0f kg", it.total))
        }
    }
    if (rows.isEmpty()) return
    Section("On average and in total", Modifier.padding(top = 18.dp), titleOnCard = true) {
        Column { rows.forEachIndexed { index, (label, value) -> ValueRow(label, value, divider = index < rows.lastIndex) } }
    }
}

/** The consumption of each tank by the temperature of its trips. Only there once trips have their weather. */
@Composable
private fun Temperature(stats: FuelStats, trips: List<Trip>, today: LocalDate) {
    val found = remember(stats, trips) { TemperatureConsumption.of(stats.tanks, trips) }
    if (found.tanks.isEmpty()) return
    var touched by remember(found) { mutableStateOf<Int?>(null) }
    val selected = touched ?: found.tanks.lastIndex
    val tank = found.tanks[selected]
    Section("Consumption by temperature", Modifier.padding(top = 18.dp, bottom = 4.dp), titleOnCard = true) {
        Column {
            ValueRow("${formatDay(tank.date, today)}, ${formatTemperature(tank.temperatureC)}", formatConsumption(tank.litersPer100Km), divider = false)
            TemperatureChart(found, selected, onSelect = { touched = it })
            Caption(trendText(found.trend), Modifier.padding(top = 2.dp, bottom = 4.dp))
        }
    }
}

private fun trendText(trend: TemperatureConsumption.Trend?): String {
    val change = trend?.per10Colder
    return when {
        change == null -> "One point per tank. A trend needs ${TemperatureConsumption.MIN_TANKS} tanks, some of them in colder weather."
        abs(change) < 0.05 -> "One point per tank. Dashed: the temperature makes almost no difference."
        else -> "One point per tank. Dashed: ${String.format(Locale.ROOT, "%.1f", abs(change))} l/100 km ${if (change > 0) "more" else "less"} when it is 10 °C colder."
    }
}

/** The last twelve months, whatever range is chosen. Tapping a month shows its figures. */
@Composable
private fun MonthlyCosts(log: FuelLog, costs: List<Cost>, currency: String, today: LocalDate) {
    val months = remember(log, costs, currency, today) { MonthSpending.lastYear(log.entries.map { it.fueling }, costs, currency, today) }
    if (months.all { it.fuel == 0.0 && it.other == 0.0 }) return
    var touched by remember(months) { mutableStateOf<Int?>(null) }
    val selected = touched ?: months.lastIndex
    val month = months[selected]
    Section("Costs by month, ${currencySign(currency)}", Modifier.padding(top = 18.dp, bottom = 4.dp), titleOnCard = true) {
        Column {
            SpendingChart(months, selected, onSelect = { touched = it })
            ValueRow(formatMonth(month.month, today), formatMoney(month.total, currency))
            ValueRow("Fuel", formatMoney(month.fuel, currency), marker = SpendingColors.Fuel)
            ValueRow("Other costs", formatMoney(month.other, currency), divider = false, marker = SpendingColors.Other)
            if (costs.any { it.kind == CostKind.PURCHASE }) Caption("Without the purchase of the vehicle.", Modifier.padding(top = 2.dp, bottom = 4.dp))
        }
    }
}

@Composable
private fun Spending(stats: FuelStats) {
    if (stats.spending.isEmpty()) return
    val total = stats.spending.sumOf { it.second }
    val highest = stats.spending.first().second
    Section("Costs by kind", Modifier.padding(top = 18.dp, bottom = 4.dp), titleOnCard = true) {
        Column {
            stats.spending.forEach { (kind, amount) ->
                BarRow(kind?.label ?: "Fuel", formatMoney(amount, stats.currency), if (amount > 0.0) amount / highest else null, WheelColors.Green.takeIf { amount < 0.0 })
            }
            ValueRow("In total", formatMoney(total, stats.currency), divider = false)
        }
    }
}

/** A figure above a bar, or without a bar if it has no [fraction]. */
@Composable
private fun BarRow(label: String, value: String, fraction: Double?, color: Color? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = WheelType.Row.onSurface(), maxLines = 1)
            Text(value, style = WheelType.RowBold.onSurface(), color = color ?: Color.Unspecified, maxLines = 1)
        }
        if (fraction != null) LevelBar(fraction.toFloat(), Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

private fun kilometres(km: Double): String = String.format(Locale.ROOT, "%.0f km", km)
