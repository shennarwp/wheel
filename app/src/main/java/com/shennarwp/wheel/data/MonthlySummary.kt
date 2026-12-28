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
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shennarwp.wheel.R
import com.shennarwp.wheel.WheelActivity
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.stats.MonthSummary
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatMonth
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CancellationException

/** Sums up the last month in a notification on the first of the next one. */
object MonthlySummary {
    private const val WORK_NAME = "monthly-summary"
    private const val CHANNEL_ID = "wheel_monthly_summary"
    private const val NOTIFICATION_ID = 1002
    private const val LAST_MONTH = "lastMonth"

    fun schedule(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

    /** For the summary after the one that is being made. */
    internal fun scheduleNext(context: Context) = enqueue(context, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val delay = Duration.between(now.atZone(zone), MonthSummary.nextTime(now).atZone(zone))
        val request = OneTimeWorkRequestBuilder<MonthlySummaryWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
    }

    /** Shows the summary of the month before [today], once and only if there were trips. */
    @SuppressLint("MissingPermission")
    internal suspend fun show(context: Context, repository: WheelRepository, today: LocalDate = LocalDate.now()) {
        if (DeviceSync.isViewer) return
        if (!repository.loadSettings().monthlySummary || !WheelPermissions.hasNotificationPermission(context)) return
        val month = YearMonth.from(today).minusMonths(1)
        val preferences = context.getSharedPreferences(WORK_NAME, Context.MODE_PRIVATE)
        if (preferences.getString(LAST_MONTH, null) == month.toString()) return
        val summary = MonthSummary.of(month, repository.listTripSummaries()) ?: return

        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Monthly summary", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Distance, trips and driving time of the last month"
            },
        )
        val text = text(summary)
        val open = PendingIntent.getActivity(
            context,
            4,
            Intent(context, WheelActivity::class.java)
                .putExtra(WheelActivity.EXTRA_ACTION, WheelActivity.ACTION_TRIPS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_wheel_mono)
                .setContentTitle("${formatMonth(month, today)}: ${formatDistance(summary.meters)}")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        preferences.edit { putString(LAST_MONTH, month.toString()) }
    }

    private fun hours(seconds: Double): String {
        val minutes = (seconds / 60).toLong()
        return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
    }

    private fun text(summary: MonthSummary): String {
        val driven = "${formatCount(summary.tripCount, "trip")}, ${hours(summary.seconds)} driving."
        val previous = summary.previousMeters ?: return driven
        val before = formatMonth(summary.month.minusMonths(1), summary.month.atDay(1))
        val difference = summary.meters - previous
        return when {
            abs(difference) < 1_000 -> "$driven As far as in $before."
            difference > 0 -> "$driven ${formatDistance(difference)} more than in $before."
            else -> "$driven ${formatDistance(-difference)} less than in $before."
        }
    }
}

class MonthlySummaryWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        try {
            MonthlySummary.show(applicationContext, (applicationContext as WheelApplication).repository)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("MonthlySummary", "Could not sum up the month", error)
            if (runAttemptCount < 3) return Result.retry()
        }
        MonthlySummary.scheduleNext(applicationContext)
        return Result.success()
    }
}
