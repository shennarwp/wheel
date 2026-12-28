package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.Reminder
import com.shennarwp.wheel.core.model.ReminderStatus
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.ConfirmDialog
import com.shennarwp.wheel.ui.components.DeleteDialog
import com.shennarwp.wheel.ui.components.EntryLine
import com.shennarwp.wheel.ui.components.EntryRow
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.LevelBar
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.MonthHeading
import com.shennarwp.wheel.ui.components.MonthList
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.SwipeKeys
import com.shennarwp.wheel.ui.components.monthListColumns
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatShortDay
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.launch

/** What is to be done for a vehicle. [onOpen] gets the id of a reminder, or null for a new one. */
@Composable
fun RemindersScreen(repository: WheelRepository, vehicleId: String, onOpen: (String?) -> Unit, onBack: () -> Unit) {
    val today = rememberToday()
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf<Pair<Vehicle, List<Reminder>>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val permissions = rememberPermissionRequests()
    LaunchedEffect(repository, vehicleId, dataVersion) {
        val vehicle = repository.listVehicles().firstOrNull { it.id == vehicleId }
        if (vehicle == null) onBack() else loaded = vehicle to repository.listReminders(vehicleId)
    }
    val (vehicle, reminders) = loaded ?: return

    fun change(action: suspend () -> Unit) {
        scope.launch {
            message = runCatching { action() }.exceptionOrNull()?.let { "Could not change the reminder: ${it.message}" }
        }
    }
    RemindersContent(
        vehicle = vehicle,
        reminders = reminders,
        message = message,
        onAdd = { onOpen(null) },
        onOpen = { onOpen(it.id) },
        onSave = { change { repository.saveReminder(it) } },
        onDelete = { change { repository.deleteReminder(it.id) } },
        onBack = onBack,
        today = today,
        onAllowNotifications = { permissions.request(PermissionLamp.Alerts) }.takeIf { PermissionLamp.Alerts in permissions.missing },
    )
}

@Composable
internal fun RemindersContent(
    vehicle: Vehicle,
    reminders: List<Reminder>,
    message: String?,
    onAdd: () -> Unit,
    onOpen: (Reminder) -> Unit,
    onSave: (Reminder) -> Unit,
    onDelete: (Reminder) -> Unit,
    onBack: () -> Unit,
    today: LocalDate = LocalDate.now(),
    onAllowNotifications: (() -> Unit)? = null,
) {
    val isViewer = LocalIsViewer.current
    var deleting by remember { mutableStateOf<Reminder?>(null) }
    var finishing by remember { mutableStateOf<Reminder?>(null) }
    val km = vehicle.odometerKm
    val (due, later) = remember(reminders, today, km) { ReminderStatus.of(reminders, today, km).partition { it.isDue } }
    val done = remember(reminders) { reminders.filter { it.isDone }.sortedByDescending { it.doneEpochDay } }

    Column(Modifier.fillMaxSize().then(rowBackground()).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
            BackHeader("Reminders", onBack) {
                if (!isViewer) IconKeyTray { IconKey(WheelIcons.Plus, "Add a reminder", onAdd) }
            }
        }
        message?.let { Caption(it, Modifier.padding(vertical = 6.dp), WheelColors.RedInk) }
        if (reminders.isEmpty()) {
            Caption(
                if (isViewer) "No reminders yet." else "No reminders yet. Add one with the plus, such as an oil change every 15000 km or the next inspection.",
                Modifier.padding(top = 12.dp),
            )
        } else if (onAllowNotifications != null && !isViewer) {
            Group(Modifier.padding(bottom = 8.dp)) {
                LinkRow("Notifications are off", "Tap to allow them", onAllowNotifications, divider = false, icon = WheelIcons.Bell)
            }
        }
        val columns = monthListColumns()

        fun <T> LazyGridScope.section(title: String, items: List<T>, reminderOf: (T) -> Reminder, row: @Composable (T, Modifier, Boolean) -> Unit) {
            if (items.isEmpty()) return
            stickyHeader(key = title) { MonthHeading(title, formatCount(items.size, "reminder")) }
            itemsIndexed(items, key = { _, item -> reminderOf(item).id }) { index, item ->
                val reminder = reminderOf(item)
                SwipeKeys("reminder", onEdit = { onOpen(reminder) }, onDelete = { deleting = reminder }) { modifier ->
                    row(item, modifier, index / columns < items.lastIndex / columns)
                }
            }
        }
        MonthList(rememberLazyGridState(), isEmpty = reminders.isEmpty()) {
            val open = @Composable { status: ReminderStatus, modifier: Modifier, divider: Boolean ->
                OpenReminderRow(status, today, { onOpen(status.reminder) }, { finishing = status.reminder }, modifier, divider)
            }
            section("Due", due, { it.reminder }, open)
            section("Later", later, { it.reminder }, open)
            section("Done", done, { it }) { reminder, modifier, divider ->
                EntryRow(
                    title = reminder.title,
                    lines = listOf("Done on ${formatDay(LocalDate.ofEpochDay(reminder.doneEpochDay ?: 0), today)}"),
                    onClick = { onOpen(reminder) },
                    modifier = modifier,
                    divider = divider,
                ) { if (!isViewer) SmallKey("Undo", { onSave(reminder.copy(doneEpochDay = null)) }) }
            }
        }
    }
    deleting?.let { reminder ->
        DeleteReminderDialog(
            reminder,
            onDelete = {
                deleting = null
                onDelete(reminder)
            },
            onDismiss = { deleting = null },
        )
    }
    finishing?.let { reminder ->
        val finished = reminder.done(today, km)
        ConfirmDialog(
            title = "Is this done?",
            text = if (finished.isDone) "${reminder.title} moves to the list of what is done." else "${reminder.title} is due again ${dueText(finished, today)}.",
            cancelLabel = "Not yet",
            confirmLabel = "Done",
            icon = WheelIcons.Check,
            tone = KeyTone.Primary,
            onConfirm = {
                finishing = null
                onSave(finished)
            },
            onDismiss = { finishing = null },
        )
    }
}

@Composable
internal fun DeleteReminderDialog(reminder: Reminder, onDelete: () -> Unit, onDismiss: () -> Unit) = DeleteDialog(
    title = "Delete this reminder?",
    text = "${reminder.title} will be deleted. This can’t be undone.",
    keepLabel = "Keep reminder",
    onDelete = onDelete,
    onDismiss = onDismiss,
)

@Composable
private fun OpenReminderRow(status: ReminderStatus, today: LocalDate, onClick: () -> Unit, onDone: () -> Unit, modifier: Modifier, divider: Boolean) {
    val reminder = status.reminder
    EntryRow(
        title = reminder.title,
        lines = emptyList(),
        onClick = onClick,
        modifier = modifier,
        divider = divider,
        titleLines = 2,
        below = {
            EntryLine(reminder.noteLines.drop(1).joinToString("\n"), maxLines = 8)
            val color = if (status.isReached) WheelColors.RedInk else if (status.isDue) WheelColors.Accent else null
            EntryLine(timeLeft(status).replaceFirstChar { it.uppercase() }, color)
            reminder.date?.let { date ->
                val repeat = reminder.repeatMonths.takeIf { it > 0 }?.let { if (it == 1) "month" else "$it months" }
                EntryLine(formatShortDay(date, today) + everyText(repeat), maxLines = 2)
            }
            reminder.odometerKm?.let { due ->
                val repeat = reminder.repeatKm.takeIf { it > 0.0 }?.let { "${it.toLong()} km" }
                EntryLine("${due.toLong()} km" + everyText(repeat), maxLines = 2)
            }
            if (!status.isDue) LevelBar(status.progress.toFloat(), Modifier.fillMaxWidth().padding(top = 6.dp))
        },
    ) { if (!LocalIsViewer.current) SmallKey("Done", onDone) }
}

private val Reminder.noteLines: List<String> get() = note.lines().map { it.trim() }.filter { it.isNotEmpty() }

/** The first line of the note. */
internal val Reminder.title: String get() = noteLines.firstOrNull() ?: "Reminder"

private fun everyText(interval: String?): String = if (interval == null) "" else ", every $interval"

/** "146 days overdue", "in 20 days or 1328 km". */
internal fun timeLeft(status: ReminderStatus): String {
    fun days(count: Long) = if (count == 1L) "1 day" else "$count days"
    val days = status.daysLeft
    val km = status.kmLeft
    if (status.isReached) {
        return listOfNotNull(
            days?.takeIf { it <= 0 }?.let { if (it == 0L) "due today" else "${days(-it)} overdue" },
            km?.takeIf { it <= 0.0 }?.let { if (it > -1.0) "due now" else "${abs(it).toLong()} km overdue" },
        ).joinToString(", ")
    }
    val left = listOfNotNull(days?.let(::days), km?.let { "${ceil(it).toLong()} km" })
    return if (left.isEmpty()) "odometer not set" else "in " + left.joinToString(" or ")
}

/** "on Tue 3 Aug or at 111000 km". */
internal fun dueText(reminder: Reminder, today: LocalDate): String = listOfNotNull(
    reminder.date?.let { "on ${formatDay(it, today)}" },
    reminder.odometerKm?.let { "at ${it.toLong()} km" },
).joinToString(" or ")

/** For the row on the page of the vehicle. */
internal fun reminderSummary(reminders: List<Reminder>, vehicle: Vehicle, today: LocalDate): String {
    val open = ReminderStatus.of(reminders, today, vehicle.odometerKm)
    val due = open.count { it.isDue }
    return when {
        due > 0 -> "$due due" + if (open.size > due) ", ${open.size - due} later" else ""
        open.isNotEmpty() -> "Next ${timeLeft(open.first())}"
        reminders.isNotEmpty() -> "All done"
        else -> "No reminders yet"
    }
}

/** For a notification: "Family car, 146 days overdue". */
internal fun reminderNotice(status: ReminderStatus, vehicle: Vehicle): String = "${formatVehicleName(vehicle)}, ${timeLeft(status)}"
