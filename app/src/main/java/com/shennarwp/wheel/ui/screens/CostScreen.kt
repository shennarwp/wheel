package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.CostKind
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Adds a cost, or edits the one with [costId]. */
@Composable
fun CostScreen(repository: WheelRepository, vehicleId: String, costId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<Pair<Vehicle, Cost?>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(repository, vehicleId, costId) {
        val vehicle = repository.listVehicles().firstOrNull { it.id == vehicleId }
        val cost = costId?.let { id -> repository.listCosts(vehicleId).firstOrNull { it.id == id } }
        if (vehicle == null || (costId != null && cost == null)) onBack() else loaded = vehicle to cost
    }
    val (vehicle, original) = loaded ?: return

    fun change(failure: String, action: suspend () -> Unit) {
        busy = true
        scope.launch {
            runCatching { action() }
                .onSuccess { onBack() }
                .onFailure {
                    busy = false
                    error = "$failure: ${it.message}"
                }
        }
    }
    CostContent(
        vehicle = vehicle,
        original = original,
        error = error,
        busy = busy,
        onSave = { cost ->
            val isReading = costId == null && cost.date == LocalDate.now()
            change("Could not save the cost") { repository.saveCost(cost, isReading) }
        },
        onDelete = { change("Could not delete the cost") { repository.deleteCost(it) } },
        onBack = onBack,
    )
}

private val RepeatIntervals = listOf(0, 1, 3, 6, 12)

@Composable
internal fun CostContent(
    vehicle: Vehicle,
    original: Cost?,
    error: String?,
    busy: Boolean,
    onSave: (Cost) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val id = rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    val startAmount = numberText(original?.let { abs(it.amount) }, 2)
    var amount by rememberSaveable { mutableStateOf(startAmount) }
    val startKm = numberText(original?.odometerKm, 0)
    var odometer by rememberSaveable { mutableStateOf(startKm) }
    var kind by rememberSaveable { mutableStateOf(original?.kind) }
    var epochDay by rememberSaveable { mutableLongStateOf(original?.epochDay ?: today.toEpochDay()) }
    var repeatMonths by rememberSaveable { mutableIntStateOf(original?.repeatMonths ?: 0) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var choosesKind by rememberSaveable { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val currency = original?.currency ?: "EUR"

    /** The cost as entered, or null and a [problem]. */
    fun entered(): Cost? {
        val chosen = kind
        val typed = if (amount == startAmount && original != null) abs(original.amount) else amount.toNumber()
        problem = when {
            typed == null -> "Enter the amount."
            chosen == null -> "Choose what kind of cost it is."
            else -> null
        }
        if (typed == null || chosen == null) return null
        // Other kinds than refunds can also be money that came back, if they were imported like that.
        val isIncome = chosen.isIncome || (original != null && original.amount < 0.0 && !original.kind.isIncome)
        return Cost(
            id = id,
            vehicleId = vehicle.id,
            epochDay = epochDay,
            kind = chosen,
            amount = if (isIncome) -typed else typed,
            currency = currency,
            odometerKm = if (odometer == startKm) original?.odometerKm else odometer.toNumber(),
            note = note.trim(),
            repeatMonths = repeatMonths,
            repeatDay = original?.repeatDay?.takeIf { epochDay == original.epochDay && repeatMonths > 0 },
        )
    }

    WheelPage(
        header = {
            BackHeader(if (original == null) "Add a cost" else "Edit cost", onBack) {
                if (original != null) {
                    IconKeyTray { IconKey(WheelIcons.Trash, "Delete cost", { showDelete = true }, contentColor = WheelColors.RedInk) }
                }
            }
        },
        footer = {
            Column {
                (error ?: problem)?.let { Caption(it, Modifier.padding(bottom = 8.dp), WheelColors.RedInk) }
                CancelAndSaveKeys("Save cost", onBack, { entered()?.let(onSave) }, enabled = !busy, height = 60.dp)
            }
        },
        second = {
            Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
                Column {
                    Choice("Repeats every … months") {
                        // An imported cost can have another interval.
                        val intervals = (RepeatIntervals + listOfNotNull(original?.repeatMonths)).distinct().sorted()
                        SelectorKeys(
                            intervals.map { it to if (it == 0) "Off" else it.toString() },
                            repeatMonths,
                            { repeatMonths = it },
                            Modifier.fillMaxWidth(),
                        )
                    }
                    val next = Cost(id, vehicle.id, epochDay, CostKind.OTHER, 0.0, repeatMonths = repeatMonths, repeatDay = original?.repeatDay?.takeIf { epochDay == original.epochDay }).nextDate
                    if (next != null) {
                        val text = if (next > today) "Wheel adds the next one on ${formatDay(next, today)}." else "Wheel adds those due since then when you save."
                        Caption(text, Modifier.padding(top = 8.dp))
                    }
                }
                WheelTextField("Note", note, { note = it }, placeholder = "Add a note", singleLine = false)
            }
        },
    ) {
        Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Amount, ${currencySign(currency)}", amount, {
                    amount = it
                    problem = null
                }, Modifier.weight(1f), "0.00")
                NumberField("Odometer, km", odometer, { odometer = it }, Modifier.weight(1f), "Optional")
            }
            Group {
                LinkRow("Kind", kind?.label ?: "Choose one", { choosesKind = true }, divider = false, icon = WheelIcons.Tag)
            }
            Choice("Date") { DateWheels(LocalDate.ofEpochDay(epochDay), today) { epochDay = it.toEpochDay() } }
        }
    }
    if (choosesKind) {
        WheelSheet("Kind of cost", onDismiss = { choosesKind = false }) {
            KindKeys(kind) {
                choosesKind = false
                problem = null
                kind = it
            }
        }
    }
    if (showDelete && original != null) {
        DeleteCostDialog(
            original,
            onDelete = {
                showDelete = false
                onDelete(original.id)
            },
            onDismiss = { showDelete = false },
        )
    }
}

@Composable
internal fun KindKeys(selected: CostKind?, onSelect: (CostKind) -> Unit) {
    BoxWithConstraints {
        // "Maintenance" needs more than a third of most screens.
        val rows = if (maxWidth < 300.dp) CostKind.entries.chunked(2) else listOf(CostKind.entries.take(2)) + CostKind.entries.drop(2).chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                SelectorKeys<CostKind?>(row.map { it to it.keyLabel }, selected, { it?.let(onSelect) }, Modifier.fillMaxWidth(), height = 48.dp)
            }
        }
    }
}

/** Short enough for a third of a screen. */
private val CostKind.keyLabel: String
    get() = when (this) {
        CostKind.CHARGING_FEE -> "Charging"
        CostKind.DIGITAL_SERVICES -> "Digital"
        else -> label
    }
