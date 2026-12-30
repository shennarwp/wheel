package com.shennarwp.wheel.recording

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.shennarwp.wheel.R
import com.shennarwp.wheel.WheelActivity
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatDuration
import com.shennarwp.wheel.ui.screens.triggerTellTale
import com.shennarwp.wheel.ui.theme.WheelColors
import kotlin.math.roundToInt

/**
 * The notification of a running trip. Android 16 and later show it live on the lock screen and in the status bar, on Samsung
 * phones in the Now Bar. That works only with Android's own layout. Older versions get a card with large figures.
 */
internal object TripNotification {
    /** [canDiscard] adds a key to throw the trip away. [isPinned] is off once the user has dismissed the live one. */
    fun build(context: Context, channelId: String, status: RecordingStatus, canDiscard: Boolean, isPinned: Boolean): Notification {
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_wheel_mono)
            .setColor(WheelColors.Accent.toArgb())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            // Says nothing about where the car is, so it may be on the lock screen.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context))
        if (status.isFinalizing) return builder.setContentTitle("Saving trip").build()

        val hasPosition = status.liveTrack.latest != null
        val speed = if (hasPosition) "${status.liveSpeedKmh.roundToInt()} km/h" else "–"
        val distance = formatDistance(status.liveTrack.meters)
        val seconds = status.startedAtUtcMs?.let { (System.currentTimeMillis() - it) / 1_000.0 } ?: 0.0
        val elapsed = formatDuration(seconds)
        builder
            .setContentTitle(if (hasPosition) speed else "Waiting for GPS")
            .setContentText("$distance · $elapsed")
            .setSubText(triggerTellTale(status.triggerSource).first)
            .addAction(0, "Stop trip", service(context, RecordingService.ACTION_STOP, 1))
        if (canDiscard) builder.addAction(0, "Discard", service(context, RecordingService.ACTION_DISCARD, 3))
        builder.addAction(0, "Show map", openMap(context))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && NotificationManagerCompat.from(context).canPostPromotedNotifications()) {
            builder
                .setRequestPromotedOngoing(isPinned)
                .setDeleteIntent(service(context, RecordingService.ACTION_UNPIN, 4))
            if (hasPosition) builder.setShortCriticalText(speed)
        } else {
            builder
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(figures(context, speed, distance, elapsed, isLow = true))
                .setCustomBigContentView(figures(context, speed, distance, elapsed, isLow = false))
        }
        return builder.build()
    }

    /** The closed card has a fixed height, so there the text does not grow with the text size of the phone. */
    private fun figures(context: Context, speed: String, distance: String, elapsed: String, isLow: Boolean): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_trip)
        views.setTextViewText(R.id.speed, withSmallUnit(speed))
        views.setTextViewText(R.id.distance, withSmallUnit(distance))
        views.setTextViewText(R.id.elapsed, elapsed)
        if (isLow) {
            listOf(R.id.speed_label, R.id.distance_label, R.id.elapsed_label).forEach { views.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_DIP, 12f) }
            listOf(R.id.speed, R.id.distance, R.id.elapsed).forEach { views.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_DIP, 20f) }
        }
        return views
    }

    private fun withSmallUnit(figure: String): CharSequence {
        val space = figure.indexOf(' ')
        if (space < 0) return figure
        return SpannableString(figure).apply { setSpan(RelativeSizeSpan(0.65f), space, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun service(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getService(context, code, Intent(context, RecordingService::class.java).setAction(action), FLAGS)

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 2, Intent(context, WheelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), FLAGS)

    private fun openMap(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 6, WheelActivity.intent(context, WheelActivity.ACTION_RECORDING_MAP), FLAGS)
}
