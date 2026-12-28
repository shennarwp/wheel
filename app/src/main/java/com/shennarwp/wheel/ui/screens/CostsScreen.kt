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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.search.EntrySearch
import com.shennarwp.wheel.core.search.SearchDetail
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
import com.shennarwp.wheel.ui.components.SearchBar
import com.shennarwp.wheel.ui.components.SwipeKeys
import com.shennarwp.wheel.ui.components.monthListColumns
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatMonth
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.launch

/** What a vehicle cost apart from fuel. [onOpen] gets the id of a cost, or null for a new one. */
@Composable
fun CostsScreen(repository: WheelRepository, vehicleId: String, onOpen: (String?) -> Unit, onBack: () -> Unit) {
    val today = rememberToday()
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    val entries by produceState<Pair<List<Cost>, List<Fueling>>?>(null, repository, vehicleId, dataVersion, today) {
        value = repository.listCosts(vehicleId) to repository.listFuelings(vehicleId)
    }
    var message by remember { mutableStateOf<String?>(null) }
    val import = rememberCsvImport({ message = it }) { importSummary(repository.importCosts(it, vehicleId), "cost") }
    val (costs, fuelings) = entries ?: return
    CostsContent(
        costs = costs,
        fuelings = fuelings,
        message = message,
        onAdd = { onOpen(null) },
        onOpen = { onOpen(it.id) },
        onImport = import,
        onDelete = { cost ->
            scope.launch {
                message = runCatching { repository.deleteCost(cost.id) }.exceptionOrNull()?.let { "Could not delete the cost: ${it.message}" }
            }
        },
        onBack = onBack,
        today = today,
    )
}

@Composable
internal fun CostsContent(
    costs: List<Cost>,
    fuelings: List<Fueling>,
    message: String?,
    onAdd: () -> Unit,
    onOpen: (Cost) -> Unit,
    onImport: () -> Unit,
    onDelete: (Cost) -> Unit,
    onBack: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val isViewer = LocalIsViewer.current
    val grid = rememberLazyGridState()
    var deleting by remember { mutableStateOf<Cost?>(null) }
    // Null while the search is closed.
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var takesFocus by remember { mutableStateOf(false) }
    val sorted = remember(costs) { costs.sortedWith(compareByDescending(Cost::epochDay).thenBy(Cost::id)) }
    val search = remember(sorted) {
        EntrySearch(sorted, today, Cost::date) { listOf(SearchDetail(it.kind.label), SearchDetail(it.note)) }
    }
    val isSearching = !query.isNullOrBlank()
    val shown = remember(search, query) { if (isSearching) search.find(query.orEmpty()).map { it.item } else sorted }
    val months = remember(shown) { shown.groupBy { YearMonth.from(it.date) } }

    Column(Modifier.fillMaxSize().then(rowBackground()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
            val text = query
            if (text != null) {
                SearchBar(
                    "Search costs",
                    "Kind, note or date",
                    text,
                    {
                        query = it
                        grid.requestScrollToItem(0)
                    },
                    onClose = { query = null },
                    takesFocus,
                    onFocused = { takesFocus = false },
                    grid.isScrollInProgress,
                )
            } else {
                BackHeader("Costs", onBack) {
                    IconKeyTray {
                        if (costs.isNotEmpty()) {
                            IconKey(WheelIcons.Search, "Search costs", {
                                takesFocus = true
                                query = ""
                            })
                        }
                        if (costs.isEmpty() && !isViewer) IconKey(WheelIcons.Download, "Import from Spritmonitor", onImport)
                        if (!isViewer) IconKey(WheelIcons.Plus, "Add a cost", onAdd)
                    }
                }
            }
        }
        message?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.Ink) }
        if (costs.isEmpty()) {
            Caption(
                if (isViewer) "No costs yet." else "No costs yet. Add one with the plus, or use the arrow to import the CSV file with your costs from Spritmonitor.",
                Modifier.padding(top = 12.dp),
            )
        } else if (shown.isEmpty()) {
            Caption("No costs match this search.", Modifier.padding(top = 12.dp))
        }
        val columns = monthListColumns()
        MonthList(grid, isEmpty = months.isEmpty()) {
            if (shown.isNotEmpty()) {
                item(key = "totals", span = { GridItemSpan(maxLineSpan) }) {
                    EntryTotals(if (isSearching) foundTotals(shown, today) else totals(sorted, fuelings, today))
                }
            }
            months.forEach { (month, monthCosts) ->
                stickyHeader(key = month.toString()) {
                    MonthHeading(formatMonth(month, today), monthSummary(monthCosts.size, "cost", monthCosts.map { it.amount to it.currency }))
                }
                itemsIndexed(monthCosts, key = { _, cost -> cost.id }) { index, cost ->
                    SwipeKeys("cost", onEdit = { onOpen(cost) }, onDelete = { deleting = cost }) { modifier ->
                        CostRow(cost, today, { onOpen(cost) }, modifier, divider = index / columns < monthCosts.lastIndex / columns)
                    }
                }
            }
            if (!ClusterStyle.isW220 && query == null && costs.isNotEmpty()) item(key = "import", span = { GridItemSpan(maxLineSpan) }) { ImportRow(onImport) }
        }
        if (ClusterStyle.isW220 && query == null && costs.isNotEmpty()) ImportRow(onImport)
    }
    deleting?.let { cost ->
        DeleteCostDialog(
            cost,
            onDelete = {
                deleting = null
                onDelete(cost)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
internal fun DeleteCostDialog(cost: Cost, onDelete: () -> Unit, onDismiss: () -> Unit) = DeleteDialog(
    title = "Delete this cost?",
    text = "${cost.kind.label}, ${formatMoney(cost.amount, cost.currency)} from ${formatDay(cost.date)} will be deleted. " +
        (if (cost.repeatMonths > 0) "It won’t repeat any more. " else "") + "This can’t be undone.",
    keepLabel = "Keep cost",
    onDelete = onDelete,
    onDismiss = onDismiss,
)

/** Only what is in the currency of the latest cost can be added up. */
private fun totals(costs: List<Cost>, fuelings: List<Fueling>, today: LocalDate): List<Pair<String, String>> {
    val currency = costs.first().currency
    val all = costs.sum(currency)
    val fuel = fuelings.filter { it.currency == currency }.sumOf { it.price ?: 0.0 }
    return listOf(
        figure(today.year.toString(), currency, costs.filter { it.date.year == today.year }.sum(currency)),
        figure("In total", currency, all),
        figure("+ Fuel", currency, all + fuel),
    )
}

private fun foundTotals(costs: List<Cost>, today: LocalDate): List<Pair<String, String>> {
    val currency = costs.first().currency
    return listOf(
        "Found" to costs.size.toString(),
        figure(today.year.toString(), currency, costs.filter { it.date.year == today.year }.sum(currency)),
        figure("In total", currency, costs.sum(currency)),
    )
}

private fun List<Cost>.sum(currency: String): Double = filter { it.currency == currency }.sumOf { it.amount }

private fun figure(label: String, currency: String, amount: Double) = "$label, ${currencySign(currency)}" to String.format(Locale.ROOT, "%.0f", amount)

internal fun currencySign(currency: String): String = if (currency == "EUR") "€" else currency

@Composable
private fun CostRow(cost: Cost, today: LocalDate, onClick: () -> Unit, modifier: Modifier, divider: Boolean) {
    val km = cost.odometerKm?.let { String.format(Locale.ROOT, "%.0f km", it) }
    EntryRow(
        title = cost.kind.label,
        lines = listOf(listOfNotNull(formatDay(cost.date, today), km).joinToString(" · "), cost.note.replace('\n', ' ')),
        onClick = onClick,
        modifier = modifier,
        divider = divider,
    ) {
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatMoney(cost.amount, cost.currency),
                style = WheelType.Figure.onSurface(),
                color = if (cost.amount < 0.0) WheelColors.Green else Color.Unspecified,
                maxLines = 1,
            )
            EntryLine(repeatLabel(cost.repeatMonths))
        }
    }
}

/** "Every 3 months", or nothing for a cost that doesn't repeat. */
private fun repeatLabel(months: Int): String = when (months) {
    0 -> ""
    1 -> "Monthly"
    12 -> "Yearly"
    else -> "Every $months months"
}

internal val CostKind.label: String
    get() = when (this) {
        CostKind.MAINTENANCE -> "Maintenance"
        CostKind.OIL_CHANGE -> "Oil change"
        CostKind.REPAIR -> "Repair"
        CostKind.TIRES -> "Tyres"
        CostKind.SPARE_PARTS -> "Spare parts"
        CostKind.ACCESSORIES -> "Accessories"
        CostKind.CARE -> "Care"
        CostKind.INSPECTION -> "Inspection"
        CostKind.TUNING -> "Tuning"
        CostKind.INSURANCE -> "Insurance"
        CostKind.TAX -> "Tax"
        CostKind.REGISTRATION -> "Registration"
        CostKind.FINANCING -> "Financing"
        CostKind.PAYMENT -> "Payment"
        CostKind.PURCHASE -> "Purchase"
        CostKind.PARKING -> "Parking"
        CostKind.TOLL -> "Toll"
        CostKind.FINE -> "Fine"
        CostKind.CHARGING_FEE -> "Charging fee"
        CostKind.DIGITAL_SERVICES -> "Digital services"
        CostKind.REFUND -> "Refund"
        CostKind.GHG_BONUS -> "GHG bonus"
        CostKind.OTHER -> "Other"
    }
