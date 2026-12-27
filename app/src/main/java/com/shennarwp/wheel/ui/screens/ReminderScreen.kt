package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import com.shennarwp.wheel.core.model.Reminder
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch

/** Adds a reminder, or edits the one with [reminderId]. */
@Composable
fun ReminderScreen(repository: WheelRepository, vehicleId: String, reminderId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<Pair<Vehicle, Reminder?>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(repository, vehicleId, reminderId) {
        val vehicle = repository.listVehicles().firstOrNull { it.id == vehicleId }
        val reminder = reminderId?.let { id -> repository.listReminders(vehicleId).firstOrNull { it.id == id } }
        if (vehicle == null || (reminderId != null && reminder == null)) onBack() else loaded = vehicle to reminder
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
    ReminderContent(
        vehicle = vehicle,
        original = original,
        error = error,
        busy = busy,
        onSave = { change("Could not save the reminder") { repository.saveReminder(it) } },
        onDelete = { change("Could not delete the reminder") { repository.deleteReminder(it) } },
        onBack = onBack,
    )
}

private val RepeatMonths = listOf(0, 1, 3, 6, 12, 24)
private val DaysBefore = listOf(1, 3, 7, 14)

@Composable
internal fun ReminderContent(
    vehicle: Vehicle,
    original: Reminder?,
    error: String?,
    busy: Boolean,
    onSave: (Reminder) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val id = rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var hasDate by rememberSaveable { mutableStateOf(original == null || original.epochDay != null) }
    var epochDay by rememberSaveable { mutableLongStateOf(original?.epochDay ?: today.plusMonths(1).toEpochDay()) }
    var repeatMonths by rememberSaveable { mutableIntStateOf(original?.repeatMonths ?: 0) }
    var daysBefore by rememberSaveable { mutableIntStateOf(original?.daysBefore ?: 7) }
    var hasDistance by rememberSaveable { mutableStateOf(original?.odometerKm != null) }
    var odometer by rememberSaveable { mutableStateOf(numberText(original?.odometerKm, 0)) }
    var repeatKm by rememberSaveable { mutableStateOf(numberText(original?.repeatKm?.takeIf { it > 0.0 }, 0)) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }

    /** The reminder as entered, or null and a [problem]. */
    fun entered(): Reminder? {
        val dueKm = odometer.toNumber().takeIf { hasDistance }
        problem = when {
            note.isBlank() -> "Enter what is to be done."
            !hasDate && !hasDistance -> "Choose a date, a distance or both."
            hasDistance && dueKm == null -> "Enter the odometer at which it is due."
            else -> null
        }
        if (problem != null) return null
        return Reminder(
            id = id,
            vehicleId = vehicle.id,
            note = note.trim(),
            epochDay = epochDay.takeIf { hasDate },
            daysBefore = daysBefore,
            repeatMonths = if (hasDate) repeatMonths else 0,
            odometerKm = dueKm,
            repeatKm = repeatKm.toNumber()?.takeIf { hasDistance } ?: 0.0,
            doneEpochDay = original?.doneEpochDay,
            createdEpochDay = original?.createdEpochDay ?: today.toEpochDay(),
            createdKm = original?.createdKm ?: vehicle.odometerKm,
        )
    }

    WheelPage(
        header = {
            BackHeader(if (original == null) "Add a reminder" else "Reminder", onBack) {
                if (original != null) {
                    IconKeyTray { IconKey(WheelIcons.Trash, "Delete reminder", { showDelete = true }, contentColor = WheelColors.RedInk) }
                }
            }
        },
        footer = {
            Column {
                (error ?: problem)?.let { Caption(it, Modifier.padding(bottom = 8.dp), WheelColors.RedInk) }
                CancelAndSaveKeys("Save reminder", onBack, { entered()?.let(onSave) }, enabled = !busy, height = 60.dp)
            }
        },
        second = {
            Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
                Group {
                    val km = vehicle.odometerKm
                    val subtitle = if (km == null) "The odometer of this vehicle isn’t set" else "Now at ${km.toLong()} km"
                    SwitchRow("By distance", subtitle, WheelIcons.Dial, hasDistance, {
                        hasDistance = it
                        problem = null
                    }, divider = false)
                }
                if (hasDistance) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberField("Due at, km", odometer, {
                            odometer = it
                            problem = null
                        }, Modifier.weight(1f), "Odometer")
                        NumberField("Repeat every, km", repeatKm, { repeatKm = it }, Modifier.weight(1f), "Off")
                    }
                }
                if (hasDate && hasDistance) Caption("It is due at whichever comes first.")
            }
        },
    ) {
        Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
            WheelTextField("What is to be done", note, {
                note = it
                problem = null
            }, placeholder = "Oil change, inspection …", singleLine = false)
            Group {
                SwitchRow("By date", if (hasDate) formatDay(LocalDate.ofEpochDay(epochDay), today) else "Off", WheelIcons.Calendar, hasDate, {
                    hasDate = it
                    problem = null
                }, divider = false)
            }
            if (hasDate) {
                Choice("Due on") { DateWheels(LocalDate.ofEpochDay(epochDay), latest = null) { epochDay = it.toEpochDay() } }
                Choice("Repeats every … months") {
                    SelectorKeys(RepeatMonths.map { it to if (it == 0) "Off" else it.toString() }, repeatMonths, { repeatMonths = it }, Modifier.fillMaxWidth())
                }
                Choice("Reminds you … days before") {
                    SelectorKeys(DaysBefore.map { it to it.toString() }, daysBefore, { daysBefore = it }, Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (showDelete && original != null) {
        DeleteReminderDialog(
            original,
            onDelete = {
                showDelete = false
                onDelete(original.id)
            },
            onDismiss = { showDelete = false },
        )
    }
}
