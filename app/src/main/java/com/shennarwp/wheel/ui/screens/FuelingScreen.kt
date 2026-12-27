package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.DrivingStyle
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.RoadKind
import com.shennarwp.wheel.core.model.Tires
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.MultiSelectorKeys
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

/** Adds a fill-up, or edits the one with [fuelingId]. */
@Composable
fun FuelingScreen(repository: WheelRepository, vehicleId: String, fuelingId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<Pair<Vehicle, FuelLog>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(repository, vehicleId, fuelingId) {
        val vehicle = repository.listVehicles().firstOrNull { it.id == vehicleId }
        val fuelings = repository.listFuelings(vehicleId)
        if (vehicle == null || (fuelingId != null && fuelings.none { it.id == fuelingId })) onBack() else loaded = vehicle to FuelLog(fuelings)
    }
    val (vehicle, log) = loaded ?: return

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
    FuelingContent(
        vehicle = vehicle,
        log = log,
        original = log.entries.firstOrNull { it.fueling.id == fuelingId }?.fueling,
        error = error,
        busy = busy,
        onSave = { fueling ->
            // The car stands at the pump, so its odometer shows this now.
            val isReading = fuelingId == null && fueling.date == LocalDate.now()
            change("Could not save the fill-up") { repository.saveFueling(fueling, isReading) }
        },
        onDelete = { change("Could not delete the fill-up") { repository.deleteFueling(it) } },
        onBack = onBack,
    )
}

/** A number typed with a comma or a point. */
private fun String.toNumber(): Double? = replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }

private fun numberText(value: Double?, decimals: Int): String = value?.let { String.format(Locale.ROOT, "%.${decimals}f", it) }.orEmpty()

@Composable
private fun NumberField(label: String, value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "") = WheelTextField(
    label,
    value,
    { text -> onValue(text.filter { it.isDigit() || it == ',' || it == '.' }.take(9)) },
    modifier,
    placeholder,
    KeyboardOptions(keyboardType = KeyboardType.Decimal),
)

@Composable
internal fun FuelingContent(
    vehicle: Vehicle,
    log: FuelLog,
    original: Fueling?,
    error: String?,
    busy: Boolean,
    onSave: (Fueling) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    // What rarely changes from one fill-up to the next starts as it was the last time.
    val template = original ?: log.entries.lastOrNull()?.fueling
    val id = rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    var epochDay by rememberSaveable { mutableLongStateOf(original?.epochDay ?: today.toEpochDay()) }
    val startKm = (if (original != null) original.odometerKm else vehicle.odometerKm)?.toLong() ?: 0L
    var odometer by rememberSaveable { mutableLongStateOf(startKm) }
    var liters by rememberSaveable { mutableStateOf(numberText(original?.liters, 2)) }
    // Only one of the two prices is typed. The other one follows from it.
    var price by rememberSaveable { mutableStateOf(numberText(original?.price, 2)) }
    var isPerLiter by rememberSaveable { mutableStateOf(false) }
    var isFull by rememberSaveable { mutableStateOf(original?.isFull ?: true) }
    var isStart by rememberSaveable { mutableStateOf(original?.isStart ?: false) }
    var trip by rememberSaveable { mutableStateOf(numberText(original?.tripKm, 1)) }
    var fuel by rememberSaveable { mutableStateOf(template?.fuel) }
    var tires by rememberSaveable { mutableStateOf(template?.tires) }
    var roads by rememberSaveable { mutableStateOf(template?.roads.orEmpty().toList()) }
    var style by rememberSaveable { mutableStateOf(template?.style) }
    var station by rememberSaveable { mutableStateOf(original?.station.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }

    val amount = liters.toNumber()
    val total = if (isPerLiter) amount?.let { l -> price.toNumber()?.times(l) } else price.toNumber()
    val perLiter = if (isPerLiter) price.toNumber() else amount?.let { l -> price.toNumber()?.div(l) }
    // Keeps an unset odometer and the tenths unless a wheel was turned.
    val odometerKm = if (odometer == startKm && original != null) original.odometerKm else odometer.toDouble().takeIf { it > 0.0 }

    fun save() {
        if (amount == null) {
            problem = "Enter how many litres you filled up."
            return
        }
        onSave(
            Fueling(
                id = id,
                vehicleId = vehicle.id,
                epochDay = epochDay,
                liters = if (liters == numberText(original?.liters, 2)) original?.liters ?: amount else amount,
                odometerKm = odometerKm,
                tripKm = if (trip == numberText(original?.tripKm, 1)) original?.tripKm else trip.toNumber(),
                price = total?.let { Math.round(it * 100) / 100.0 },
                currency = template?.currency ?: "EUR",
                isFull = isFull,
                isStart = isStart,
                fuel = fuel,
                tires = tires,
                roads = roads.toSet(),
                style = style,
                station = station.trim(),
                note = note.trim(),
            ),
        )
    }

    WheelPage(
        header = {
            BackHeader(if (original == null) "Add a fill-up" else "Edit fill-up", onBack) {
                if (original != null) {
                    IconKeyTray { IconKey(WheelIcons.Trash, "Delete fill-up", { showDelete = true }, contentColor = WheelColors.RedInk) }
                }
            }
        },
        footer = {
            Column {
                (error ?: problem)?.let { Caption(it, Modifier.padding(bottom = 8.dp), WheelColors.RedInk) }
                CancelAndSaveKeys("Save fill-up", onBack, ::save, enabled = !busy, height = 60.dp)
            }
        },
        second = {
            Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
                Choice("Fuel") {
                    val grades = listOf(
                        listOf(FuelGrade.E10 to "E10", FuelGrade.SUPER_95 to "E5", FuelGrade.SUPER_98 to "98", FuelGrade.PREMIUM_100 to "100"),
                        listOf(FuelGrade.DIESEL to "Diesel", FuelGrade.PREMIUM_DIESEL to "Diesel+", FuelGrade.LPG to "LPG"),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        grades.forEach { SelectorKeys(it, fuel, { chosen -> fuel = chosen }, Modifier.fillMaxWidth()) }
                    }
                }
                Choice("Tyres") {
                    SelectorKeys(listOf(Tires.SUMMER to "Summer", Tires.WINTER to "Winter", Tires.ALL_SEASON to "All-season"), tires, { tires = it }, Modifier.fillMaxWidth())
                }
                Choice("Roads, one or more") {
                    MultiSelectorKeys(
                        listOf(RoadKind.CITY to "City", RoadKind.COUNTRY to "Country", RoadKind.MOTORWAY to "Motorway"),
                        roads.toSet(),
                        { roads = it.toList() },
                        Modifier.fillMaxWidth(),
                    )
                }
                Choice("Driving style") {
                    SelectorKeys(listOf(DrivingStyle.CALM to "Calm", DrivingStyle.NORMAL to "Normal", DrivingStyle.FAST to "Fast"), style, { style = it }, Modifier.fillMaxWidth())
                }
                WheelTextField("Station", station, { station = it }, placeholder = "Optional")
                WheelTextField("Note", note, { note = it }, placeholder = "Add a note", singleLine = false)
            }
        },
    ) {
        Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Litres", liters, {
                    liters = it
                    problem = null
                }, Modifier.weight(1f), "0.00")
                NumberField("€ per litre", if (isPerLiter) price else numberText(perLiter, 3), {
                    isPerLiter = true
                    price = it
                }, Modifier.weight(1f), "0.000")
                NumberField("Total, €", if (isPerLiter) numberText(total, 2) else price, {
                    isPerLiter = false
                    price = it
                }, Modifier.weight(1f), "0.00")
            }
            Group {
                SwitchRow("Full tank", "Needed to work out the consumption", WheelIcons.Fuel, isFull, { isFull = it })
                SwitchRow("Missed one before", "Consumption starts again from here", WheelIcons.Undo, isStart, { isStart = it }, divider = false)
            }
            Choice("Date") { DateWheels(LocalDate.ofEpochDay(epochDay), today) { epochDay = it.toEpochDay() } }
            Column {
                Caption("Odometer, km", Modifier.padding(bottom = 6.dp))
                OdometerWheels(odometer, onChange = { change -> odometer = change(odometer) })
            }
            val before = log.entries.lastOrNull { it.fueling.id != id && it.fueling.epochDay <= epochDay }?.fueling?.odometerKm
            val driven = before?.let { odometerKm?.minus(it) }?.takeIf { it > 0.0 }
            NumberField(
                "Distance since the last fill-up, km",
                trip,
                { trip = it },
                Modifier.padding(top = if (ClusterStyle.isW220) 8.dp else 0.dp),
                if (driven == null) "Optional" else "${numberText(driven, 0)} from the odometer",
            )
        }
    }
    if (showDelete && original != null) {
        DeleteFuelingDialog(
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
private fun Choice(label: String, keys: @Composable () -> Unit) {
    Column {
        Caption(label, Modifier.padding(bottom = 6.dp))
        keys()
    }
}

/** A wheel each for the day, month and year of a date up to [latest]. */
@Composable
internal fun DateWheels(date: LocalDate, latest: LocalDate, onChange: (LocalDate) -> Unit) {
    @Composable
    fun Wheel(name: String, text: (LocalDate) -> String, step: (Long) -> LocalDate, position: Float, steps: Int, modifier: Modifier) {
        val next = step(1).takeIf { it <= latest }
        Thumbwheel(
            description = name,
            previous = text(step(-1)),
            current = text(date),
            next = next?.let(text),
            onStep = { direction -> onChange(step(direction.toLong())) },
            modifier = modifier,
            textSize = 21f,
            sideTextSize = 15f,
            position = position,
            knobSteps = steps,
        )
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Wheel("Day", { it.dayOfMonth.toString() }, date::plusDays, (date.dayOfMonth - 1) / 30f, 30, Modifier.weight(1f))
        Wheel("Month", { it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }, date::plusMonths, (date.monthValue - 1) / 11f, 11, Modifier.weight(1f))
        Wheel("Year", { it.year.toString() }, date::plusYears, ((date.year - latest.year + 10) / 10f).coerceIn(0f, 1f), 10, Modifier.weight(1f))
    }
}
