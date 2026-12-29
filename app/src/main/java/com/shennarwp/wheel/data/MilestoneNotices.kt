package com.shennarwp.wheel.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.shennarwp.wheel.R
import com.shennarwp.wheel.WheelActivity
import com.shennarwp.wheel.core.stats.Milestone
import com.shennarwp.wheel.core.stats.Milestones
import com.shennarwp.wheel.permissions.WheelPermissions
import com.shennarwp.wheel.ui.screens.title
import com.shennarwp.wheel.ui.tripTitle

/** A notification after the trip that reached a milestone. */
object MilestoneNotices {
    private const val PREFERENCES = "milestones"
    private const val CHANNEL_ID = "wheel_milestones"
    private const val NOTIFICATION_ID = 1004
    private const val SEEN = "seen"
    private const val TRIPS = "trips"

    /** After a change. What was reached before this was looked at for the first time, is not worth a notification. */
    suspend fun update(context: Context, repository: WheelRepository) {
        val trips = repository.listTripSummaries()
        val milestones = Milestones.of(trips)
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val seen = preferences.getStringSet(SEEN, null)
        val news = if (seen == null) emptyList() else Milestones.news(milestones, seen, trips.size - preferences.getInt(TRIPS, 0), System.currentTimeMillis())
        // Those of a viewer are shown by the main phone.
        val isWanted = !DeviceSync.isViewer && repository.loadSettings().milestones && WheelPermissions.hasNotificationPermission(context)
        if (isWanted && news.isNotEmpty()) show(context, news)
        val now = seen.orEmpty() + milestones.map { it.key }
        if (seen == now && preferences.getInt(TRIPS, 0) == trips.size) return
        preferences.edit {
            putStringSet(SEEN, now)
            putInt(TRIPS, trips.size)
        }
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, news: List<Milestone>) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Milestones", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Every 10,000 km and 100 trips, new countries and the longest trip"
            },
        )
        // A country is only known after the trip was looked up, and gets a notification of its own then.
        news.groupBy { it.trip.id }.values.forEach { reached ->
            val trip = reached.first().trip
            val text = (reached.drop(1).map { it.title } + tripTitle(trip)).joinToString("\n")
            val open = PendingIntent.getActivity(
                context,
                6,
                WheelActivity.intent(context, WheelActivity.ACTION_TRIP, trip = trip.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            manager.notify(
                reached.first().key,
                NOTIFICATION_ID,
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_wheel_mono)
                    .setContentTitle(reached.first().title)
                    .setContentText(text.replace("\n", ", "))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }
}
