package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.stats.FuelEntry
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DeleteDialog
import com.shennarwp.wheel.ui.components.EntryLine
import com.shennarwp.wheel.ui.components.EntryRow
import com.shennarwp.wheel.ui.components.EntryTotals
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.ImportRow
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.MonthHeading
import com.shennarwp.wheel.ui.components.MonthList
import com.shennarwp.wheel.ui.components.SwipeKeys
import com.shennarwp.wheel.ui.components.monthListColumns
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.formatConsumption
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatLiters
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatMonth
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.launch

/** The fill-ups of a vehicle. [onOpen] gets the id of one, or null for a new one. */
@Composable
fun FuelLogScreen(repository: WheelRepository, vehicleId: String, onOpen: (String?) -> Unit, onStats: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val log by produceState<FuelLog?>(null, repository, vehicleId, dataVersion) { value = FuelLog(repository.listFuelings(vehicleId)) }
    var message by remember { mutableStateOf<String?>(null) }
    val import = rememberCsvImport({ message = it }) { importSummary(repository.importFuelings(it, vehicleId), "fill-up") }

    FuelLogContent(
        log = log ?: return,
        message = message,
        onAdd = { onOpen(null) },
        onOpen = { onOpen(it.id) },
        onImport = import,
        onDelete = { fueling ->
            scope.launch {
                message = runCatching { repository.deleteFueling(fueling.id) }.exceptionOrNull()?.let { "Could not delete the fill-up: ${it.message}" }
            }
        },
        onBack = onBack,
        onStats = onStats,
    )
}

@Composable
internal fun FuelLogContent(
    log: FuelLog,
    message: String?,
    onAdd: () -> Unit,
    onOpen: (Fueling) -> Unit,
    onImport: () -> Unit,
    onDelete: (Fueling) -> Unit,
    onBack: () -> Unit,
    onStats: () -> Unit = {},
) {
    val isViewer = LocalIsViewer.current
    var deleting by remember { mutableStateOf<Fueling?>(null) }
    val months = remember(log) { log.entries.asReversed().groupBy { YearMonth.from(it.fueling.date) } }
    val average = log.litersPer100Km
    Column(Modifier.fillMaxSize().then(rowBackground()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
            BackHeader("Fuel", onBack) {
                IconKeyTray {
                    if (months.isEmpty() && !isViewer) IconKey(WheelIcons.Download, "Import from Spritmonitor", onImport)
                    if (months.isNotEmpty()) IconKey(WheelIcons.Chart, "Statistics", onStats)
                    if (!isViewer) IconKey(WheelIcons.Plus, "Add a fill-up", onAdd)
                }
            }
        }
        message?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.Ink) }
        if (months.isEmpty()) {
            Caption(
                if (isViewer) "No fill-ups yet." else "No fill-ups yet. Add one with the plus, or use the arrow to import the CSV file with your fuelings from Spritmonitor.",
                Modifier.padding(top = 12.dp),
            )
        }
        val columns = monthListColumns()
        MonthList(rememberLazyGridState(), isEmpty = months.isEmpty()) {
            if (average != null) item(key = "totals", span = { GridItemSpan(maxLineSpan) }) { EntryTotals(totals(log, average)) }
            months.forEach { (month, entries) ->
                stickyHeader(key = month.toString()) { MonthHeading(formatMonth(month), monthSummary(entries.size, "fill-up", entries.mapNotNull { (fueling) -> fueling.price?.let { it to fueling.currency } })) }
                itemsIndexed(entries, key = { _, entry -> entry.fueling.id }) { index, entry ->
                    SwipeKeys("fill-up", onEdit = { onOpen(entry.fueling) }, onDelete = { deleting = entry.fueling }) { modifier ->
                        FuelRow(entry, average, { onOpen(entry.fueling) }, modifier, divider = index / columns < entries.lastIndex / columns)
                    }
                }
            }
            if (!ClusterStyle.isW220 && months.isNotEmpty()) item(key = "import", span = { GridItemSpan(maxLineSpan) }) { ImportRow(onImport) }
        }
        if (ClusterStyle.isW220 && months.isNotEmpty()) ImportRow(onImport)
    }
    deleting?.let { fueling ->
        DeleteFuelingDialog(
            fueling,
            onDelete = {
                deleting = null
                onDelete(fueling)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
internal fun DeleteFuelingDialog(fueling: Fueling, onDelete: () -> Unit, onDismiss: () -> Unit) = DeleteDialog(
    title = "Delete this fill-up?",
    text = "${formatLiters(fueling.liters)} from ${formatDay(fueling.date)} will be deleted. This can’t be undone.",
    keepLabel = "Keep fill-up",
    onDelete = onDelete,
    onDismiss = onDismiss,
)

private fun totals(log: FuelLog, average: Double) = listOf(
    "l/100 km" to String.format(Locale.ROOT, "%.2f", average),
    "km" to String.format(Locale.ROOT, "%.0f", log.km),
    "Litres" to String.format(Locale.ROOT, "%.0f", log.liters),
)

internal val FuelGrade.label: String
    get() = when (this) {
        FuelGrade.E10 -> "Super E10"
        FuelGrade.SUPER_95 -> "Super E5"
        FuelGrade.SUPER_98 -> "Super 98"
        FuelGrade.PREMIUM_100 -> "Premium 100"
        FuelGrade.DIESEL -> "Diesel"
        FuelGrade.PREMIUM_DIESEL -> "Premium diesel"
        FuelGrade.LPG -> "LPG"
    }

/** A fill-up with its consumption, and whether that is better or worse than the [average]. */
@Composable
private fun FuelRow(entry: FuelEntry, average: Double?, onClick: () -> Unit, modifier: Modifier, divider: Boolean) {
    val fueling = entry.fueling
    val km = fueling.odometerKm?.let { String.format(Locale.ROOT, "%.0f km", it) }
    val price = fueling.price?.let { formatMoney(it, fueling.currency) }
    val perLiter = fueling.pricePerLiter?.let { formatMoney(it, fueling.currency, decimals = 3) + "/l" }
    EntryRow(
        title = formatDay(fueling.date),
        lines = listOf(
            listOfNotNull(km, fueling.fuel?.label).joinToString(" · "),
            listOfNotNull(formatLiters(fueling.liters), price, perLiter).joinToString(" · "),
        ),
        onClick = onClick,
        modifier = modifier,
        divider = divider,
    ) { Consumption(entry, average) }
}

@Composable
private fun Consumption(entry: FuelEntry, average: Double?) {
    val consumption = entry.litersPer100Km
    if (consumption == null) {
        EntryLine(if (!entry.fueling.isFull) "Partial" else "Start")
        return
    }
    // As it is shown, so that no arrow points away from an equal figure.
    val difference = average?.let { Math.round(consumption * 100).compareTo(Math.round(it * 100)) } ?: 0
    val comparison = if (difference > 0) ", more than average" else if (difference < 0) ", less than average" else ""
    Column(
        Modifier.semantics(mergeDescendants = true) { contentDescription = formatConsumption(consumption) + comparison },
        horizontalAlignment = Alignment.End,
    ) {
        val text = buildAnnotatedString {
            if (difference != 0) {
                withStyle(SpanStyle(if (difference > 0) WheelColors.RedInk else WheelColors.Green, fontSize = 13.sp)) { append(if (difference > 0) "▲ " else "▼ ") }
            }
            append(String.format(Locale.ROOT, "%.2f", consumption))
        }
        Text(text, style = WheelType.Figure.onSurface(), maxLines = 1)
        EntryLine("l/100 km")
    }
}
