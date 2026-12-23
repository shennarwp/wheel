package com.shennarwp.wheel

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

class MainActivity : ComponentActivity() {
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
        val action = actionFromExtra ?: actionFromLink
        if (action == ACTION_STOP) {
            RecordingController.stop(this)
        }
        val initialAction = if (action == ACTION_START) ACTION_START else null
        val repository = (application as WheelApplication).repository
        setContent {
            WheelTheme {
                if (ClusterStyle.isLoaded) WheelApp(repository = repository, initialAction = initialAction)
            }
        }
    }

    companion object {
        const val EXTRA_ACTION = "wheel.action"
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
    }
}
