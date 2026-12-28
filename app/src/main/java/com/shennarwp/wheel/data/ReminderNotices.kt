package com.shennarwp.wheel.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shennarwp.wheel.R
import com.shennarwp.wheel.WheelActivity
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.model.ReminderStatus
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.ui.screens.reminderNotice
import com.shennarwp.wheel.ui.screens.title
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Notifications of what is due for a vehicle: one when it gets close, and one when its date or distance is reached. */
object ReminderNotices {
    private const val WORK_NAME = "reminders"
    private const val CHANNEL_ID = "wheel_reminders"
    private const val NOTIFICATION_ID = 1003
    private const val SHOWN = "shown"
    private const val HOUR = 9
    private val mutex = Mutex()

    /** Looks once a day, in the morning. Trips are looked at when they are saved. */
    private fun schedule(context: Context, isNeeded: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (!isNeeded) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val now = LocalDateTime.now()
        val morning = now.toLocalDate().atTime(HOUR, 0).let { if (it.isAfter(now)) it else it.plusDays(1) }
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, morning).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** After a change, or when the app starts. Someone who [isLooking] at the app needs no notification, only the old ones go away. */
    suspend fun update(context: Context, repository: WheelRepository, isLooking: Boolean) {
        val hasReminders = show(context, repository, isLooking)
        schedule(context, hasReminders)
    }

    /** Shows what has become due, once. Returns whether there is anything to wait for. */
    @SuppressLint("MissingPermission")
    internal suspend fun show(
        context: Context,
        repository: WheelRepository,
        isLooking: Boolean = false,
        today: LocalDate = LocalDate.now(),
    ): Boolean = mutex.withLock {
        // Those of a viewer are shown by the main phone.
        val vehicles = if (DeviceSync.isViewer) emptyList() else repository.listVehicles()
        val open = vehicles.flatMap { vehicle ->
            ReminderStatus.of(repository.listReminders(vehicle.id), today, vehicle.odometerKm).map { vehicle to it }
        }
        val due = open.filter { (_, status) -> status.isDue }
        val preferences = context.getSharedPreferences(WORK_NAME, Context.MODE_PRIVATE)
        val before = preferences.getStringSet(SHOWN, null).orEmpty()
        val manager = NotificationManagerCompat.from(context)

        // Those that were done, deleted or put off since.
        val dueIds = due.mapTo(mutableSetOf()) { (_, status) -> status.reminder.id }
        before.map { it.substringBefore('|') }.filter { it !in dueIds }.forEach { manager.cancel(it, NOTIFICATION_ID) }

        val shown = due.map { (_, status) -> key(status) }.filterTo(mutableSetOf()) { it in before }
        if (!isLooking && WheelPermissions.hasNotificationPermission(context)) {
            val new = due.filter { (_, status) -> key(status) !in before }
            if (new.isNotEmpty()) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "What is due for your vehicles"
                    },
                )
            }
            new.forEach { (vehicle, status) ->
                manager.notify(
                    status.reminder.id,
                    NOTIFICATION_ID,
                    NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_wheel_mono)
                        .setContentTitle(status.reminder.title)
                        .setContentText(reminderNotice(status, vehicle))
                        .setContentIntent(open(context, vehicle.id))
                        .setAutoCancel(true)
                        .build(),
                )
                shown += key(status)
            }
        }
        if (shown != before) preferences.edit { putStringSet(SHOWN, shown) }
        open.isNotEmpty()
    }

    /** Changes when a reminder is reached, and when it moves on to its next date or distance. */
    private fun key(status: ReminderStatus): String = with(status.reminder) { "$id|$epochDay|$odometerKm|${status.isReached}" }

    private fun open(context: Context, vehicleId: String): PendingIntent = PendingIntent.getActivity(
        context,
        5,
        Intent(context, WheelActivity::class.java)
            // Android tells the intents for different vehicles apart by this, but not by their extras.
            .setAction("reminders:$vehicleId")
            .putExtra(WheelActivity.EXTRA_ACTION, WheelActivity.ACTION_REMINDERS)
            .putExtra(WheelActivity.EXTRA_VEHICLE, vehicleId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class ReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        try {
            ReminderNotices.show(applicationContext, (applicationContext as WheelApplication).repository)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("ReminderNotices", "Could not look for due reminders", error)
            if (runAttemptCount < 3) return Result.retry()
        }
        return Result.success()
    }
}
