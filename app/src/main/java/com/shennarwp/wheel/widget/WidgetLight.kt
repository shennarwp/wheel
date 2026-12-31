package com.shennarwp.wheel.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.geo.Sun
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.screens.lastKnownPosition
import com.shennarwp.wheel.ui.theme.ClusterStyle
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Lights the widgets of the R50 design after sunset, like its dials. */
object WidgetLight {
    private const val TAG = "WidgetLight"
    private val lit = MutableStateFlow<Boolean?>(null)

    /** Null until it is known, and never true in the other designs. */
    val isLit: StateFlow<Boolean?> = lit

    /** Follows the design, the settings and the end of the latest trip. */
    suspend fun keepUpdated(context: Context, repository: WheelRepository) {
        combine(repository.dataVersion, ClusterStyle.designs.filterNotNull()) { _, design -> design }.collectLatest { update(context, repository, it) }
    }

    /** Looks where the sun is, and sets an alarm for when it next rises or sets. */
    internal suspend fun update(context: Context, repository: WheelRepository, design: ClusterDesign) {
        lit.value = try {
            val now = System.currentTimeMillis()
            // As on the pages of the app, it is day if the place is not known.
            val position = if (design == ClusterDesign.R50 && repository.loadSettings().nightDimming) lastKnownPosition(context) ?: repository.lastTripEnd() else null
            setAlarm(context, position?.let { Sun.nextTurn(now, it) ?: (now + TimeUnit.DAYS.toMillis(1)) })
            position != null && Sun.isDown(now, position)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not find out whether it is night", error)
            false
        }
    }

    /** It doesn't wake the phone, as nobody sees the widgets then. Ten minutes are the shortest window that Android allows. Without a time there is no alarm. */
    private fun setAlarm(context: Context, atUtcMs: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(context, 0, Intent(context, WidgetLightReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (atUtcMs == null) alarms.cancel(intent) else alarms.setWindow(AlarmManager.RTC, atUtcMs, TimeUnit.MINUTES.toMillis(10), intent)
    }
}

/** Called at sunrise and sunset. */
class WidgetLightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WheelApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetLight.update(app, app.repository, ClusterStyle.designs.filterNotNull().first())
                // The widgets follow the light on their own. Until they have, the app has to stay awake.
                delay(4_000)
            } finally {
                pending.finish()
            }
        }
    }
}
