package com.shennarwp.wheel

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.WheelApp
import com.shennarwp.wheel.ui.theme.WheelTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val action = intent?.getStringExtra(EXTRA_ACTION)
        if (action == ACTION_STOP) {
            RecordingController.stop(this)
        }
        val initialAction = if (action == ACTION_START) ACTION_START else null
        val repository = (application as WheelApplication).repository
        setContent {
            WheelTheme {
                WheelApp(repository = repository, initialAction = initialAction)
            }
        }
    }

    companion object {
        const val EXTRA_ACTION = "wheel.action"
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
    }
}
