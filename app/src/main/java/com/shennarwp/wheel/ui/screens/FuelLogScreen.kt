package com.shennarwp.wheel.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.stats.FuelEntry
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.storage.FuelImportResult
import com.shennarwp.wheel.data.SafFiles
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DeleteDialog
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.LocalOnScreen
import com.shennarwp.wheel.ui.components.MonthHeading
import com.shennarwp.wheel.ui.components.MonthList
import com.shennarwp.wheel.ui.components.ScreenColors
import com.shennarwp.wheel.ui.components.SwipeKeys
import com.shennarwp.wheel.ui.components.TonalStrip
import com.shennarwp.wheel.ui.components.bottomDivider
import com.shennarwp.wheel.ui.components.card
import com.shennarwp.wheel.ui.components.monthListColumns
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.formatConsumption
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatLiters
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatMonth
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.io.File
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The fill-ups of a vehicle. [onOpen] gets the id of one, or null for a new one. */
@Composable
fun FuelLogScreen(repository: WheelRepository, vehicleId: String, onOpen: (String?) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val log by produceState<FuelLog?>(null, repository, vehicleId, dataVersion) { value = FuelLog(repository.listFuelings(vehicleId)) }
    var message by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val directory = File(context.cacheDir, "fuel-import-${System.nanoTime()}")
            message = runCatching {
                val csv = withContext(Dispatchers.IO) { SafFiles.copyToTempFile(context, uri, directory) }
                importSummary(repository.importFuelings(csv, vehicleId))
            }.getOrElse { "Could not import the file: ${it.message}." }
            withContext(Dispatchers.IO) { directory.deleteRecursively() }
        }
    }

    FuelLogContent(
        log = log ?: return,
        message = message,
        onAdd = { onOpen(null) },
        onOpen = { onOpen(it.id) },
        // Not every file app knows the type of a CSV file.
        onImport = { picker.launch(arrayOf("*/*")) },
        onDelete = { fueling ->
            scope.launch {
                message = runCatching { repository.deleteFueling(fueling.id) }.exceptionOrNull()?.let { "Could not delete the fill-up: ${it.message}" }
            }
        },
        onBack = onBack,
    )
}

private fun importSummary(result: FuelImportResult): String = buildString {
    append("Imported ${formatCount(result.added, "fill-up")}.")
    if (result.duplicateCount > 0) append(" Skipped ${result.duplicateCount} you already have.")
    if (result.unreadable > 0) append(" ${formatCount(result.unreadable, "line")} could not be read.")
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
) {
    var deleting by remember { mutableStateOf<Fueling?>(null) }
    val months = remember(log) { log.entries.asReversed().groupBy { YearMonth.from(it.fueling.date) } }
    val average = log.litersPer100Km
    Column(Modifier.fillMaxSize().then(rowBackground()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
            BackHeader("Fuel", onBack) {
                IconKeyTray {
                    IconKey(WheelIcons.Download, "Import from Spritmonitor", onImport)
                    IconKey(WheelIcons.Plus, "Add a fill-up", onAdd)
                }
            }
        }
        message?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.Ink) }
        if (months.isEmpty()) {
            Caption(
                "No fill-ups yet. Add one with the plus, or use the arrow to import the CSV file with your fuelings from Spritmonitor.",
                Modifier.padding(top = 12.dp),
            )
        }
        val columns = monthListColumns()
        MonthList(rememberLazyGridState(), isEmpty = months.isEmpty()) {
            if (average != null) item(key = "totals", span = { GridItemSpan(maxLineSpan) }) { FuelTotals(log, average) }
            months.forEach { (month, entries) ->
                stickyHeader(key = month.toString()) { MonthHeading(formatMonth(month), monthSummary(entries.map { it.fueling })) }
                itemsIndexed(entries, key = { _, entry -> entry.fueling.id }) { index, entry ->
                    SwipeKeys("fill-up", onEdit = { onOpen(entry.fueling) }, onDelete = { deleting = entry.fueling }) { modifier ->
                        FuelRow(entry, average, { onOpen(entry.fueling) }, modifier, divider = index / columns < entries.lastIndex / columns)
                    }
                }
            }
        }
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

/** "2 fill-ups, 177.26 €". Amounts in different currencies aren't added up. */
private fun monthSummary(fuelings: List<Fueling>): String {
    val prices = fuelings.mapNotNull { fueling -> fueling.price?.let { it to fueling.currency } }
    val currency = prices.map { it.second }.distinct().singleOrNull()
    return formatCount(fuelings.size, "fill-up") + if (currency == null) "" else ", " + formatMoney(prices.sumOf { it.first }, currency)
}

@Composable
private fun FuelTotals(log: FuelLog, average: Double) {
    val figures = listOf(
        "l/100 km" to String.format(Locale.ROOT, "%.2f", average),
        "km" to String.format(Locale.ROOT, "%.0f", log.km),
        "Litres" to String.format(Locale.ROOT, "%.0f", log.liters),
    )
    if (ClusterStyle.isModern) {
        TonalStrip(*figures.toTypedArray(), modifier = Modifier.padding(top = 6.dp))
        return
    }
    val onScreen = LocalOnScreen.current
    val face = if (onScreen) Modifier.background(ScreenColors.Row).padding(horizontal = 12.dp, vertical = 6.dp) else Modifier.padding(top = 4.dp, bottom = 8.dp)
    Row(Modifier.fillMaxWidth().then(face), Arrangement.spacedBy(12.dp)) {
        figures.forEach { (label, value) -> LabeledFigure(label, value, Modifier.weight(1f)) }
    }
}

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

private val FuelCard = RoundedCornerShape(18.dp)

/** A fill-up with its consumption, and whether that is better or worse than the [average]. */
@Composable
private fun FuelRow(entry: FuelEntry, average: Double?, onClick: () -> Unit, modifier: Modifier, divider: Boolean) {
    val fueling = entry.fueling
    val face = when {
        ClusterStyle.isModern -> modifier.card(FuelCard).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp)
        ClusterStyle.isW220 ->
            modifier.background(ScreenColors.Row).bottomDivider(divider).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp)
        else -> modifier.then(rowBackground()).bottomDivider(divider).clickable(role = Role.Button, onClick = onClick)
    }
    Row(face.fillMaxWidth().heightIn(min = 82.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(formatDay(fueling.date), style = WheelType.BodyBold.onSurface(), maxLines = 1)
            val km = fueling.odometerKm?.let { String.format(Locale.ROOT, "%.0f km", it) }
            OneLine(listOfNotNull(km, fueling.fuel?.label).joinToString(" · "))
            val price = fueling.price?.let { formatMoney(it, fueling.currency) }
            val perLiter = fueling.pricePerLiter?.let { formatMoney(it, fueling.currency, decimals = 3) + "/l" }
            OneLine(listOfNotNull(formatLiters(fueling.liters), price, perLiter).joinToString(" · "))
        }
        Consumption(entry, average)
    }
}

@Composable
private fun OneLine(text: String) {
    if (text.isNotEmpty()) Text(text, style = WheelType.Caption.onSurface(), color = if (LocalOnScreen.current) ScreenColors.Muted else WheelColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Consumption(entry: FuelEntry, average: Double?) {
    val consumption = entry.litersPer100Km
    if (consumption == null) {
        OneLine(if (!entry.fueling.isFull) "Partial" else "Start")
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
        OneLine("l/100 km")
    }
}
