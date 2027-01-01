package com.shennarwp.wheel

import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.SystemBarIcons
import androidx.core.graphics.drawable.toDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.LaunchedEffect
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.WheelApp
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelTheme

class WheelActivity : ComponentActivity() {
    private val app get() = application as WheelApplication

    override fun onResume() {
        super.onResume()
        app.isOtherPageOpen = false
    }

    /** Every page of another app is opened through here, such as the file picker. */
    @Suppress("OVERRIDE_DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        app.isOtherPageOpen = true
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val barStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        val actionFromExtra = intent?.getStringExtra(EXTRA_ACTION)
        val actionFromLink = if (intent?.data?.scheme == "wheel") {
            when (intent.data?.path?.trim('/')) {
                "start" -> ACTION_START
                "stop" -> ACTION_STOP
                else -> null
            }
        } else {
            null
        }
        // Android hands over the same intent again after a rotation, and when the app is reopened from the
        // recent apps. The action must not run a second time then.
        val isRestored = savedInstanceState != null
        val isFromHistory = (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val action = (actionFromExtra ?: actionFromLink).takeIf { isRestored || !isFromHistory }
        if (action == ACTION_STOP && !isRestored) {
            RecordingController.stop(this)
        }
        // The pages remember across a rotation that this was already done.
        val initialAction = action.takeIf { it != ACTION_STOP }
        val initialVehicle = intent?.getStringExtra(EXTRA_VEHICLE)
        val initialTrip = intent?.getStringExtra(EXTRA_TRIP)
        val repository = app.repository
        setContent {
            WheelTheme {
                SystemBarIcons(window)
                val page = WheelColors.Background.toArgb()
                // Shows while the keyboard or the phone's rotation resizes the page.
                LaunchedEffect(page) { window.setBackgroundDrawable(page.toDrawable()) }
                if (ClusterStyle.isLoaded) WheelApp(repository, initialAction, initialVehicle, initialTrip)
            }
        }
    }

    companion object {
        const val EXTRA_ACTION = "wheel.action"
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"

        /** Opens the list of all trips. */
        const val ACTION_TRIPS = "trips"

        /** Opens the statistics. */
        const val ACTION_STATS = "stats"

        /** Opens the vehicle with the id in [EXTRA_VEHICLE]. */
        const val ACTION_VEHICLE = "vehicle"

        /** Opens the reminders of the vehicle with the id in [EXTRA_VEHICLE]. */
        const val ACTION_REMINDERS = "reminders"
        const val EXTRA_VEHICLE = "wheel.vehicle"

        /** Opens the trip with the id in [EXTRA_TRIP]. */
        const val ACTION_TRIP = "trip"
        const val EXTRA_TRIP = "wheel.trip"
        const val ACTION_PARKED_CAR = "parked-car"

        /** Opens the page of the recording that is running. */
        const val ACTION_RECORDING = "recording"

        /** The same, with the map. */
        const val ACTION_RECORDING_MAP = "recording-map"

        /** Starts the app on another page. A page that is still open from before goes away. */
        fun intent(context: Context, action: String, vehicle: String? = null, trip: String? = null): Intent =
            Intent(context, WheelActivity::class.java)
                // Android tells intents apart by this, but not by their extras.
                .setAction(listOfNotNull(action, vehicle, trip).joinToString(":"))
                .putExtra(EXTRA_ACTION, action)
                .putExtra(EXTRA_VEHICLE, vehicle)
                .putExtra(EXTRA_TRIP, trip)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
