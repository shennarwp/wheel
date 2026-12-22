package com.shennarwp.wheel.triggers

import android.content.Context
import android.util.Log
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.Observer
import com.shennarwp.wheel.core.model.TriggerSource

object AndroidAutoMonitor {
    private var appContext: Context? = null
    private var carConnection: CarConnection? = null
    private val observer = Observer<Int> { type -> handleType(type) }

    fun start(context: Context) {
        if (carConnection != null) return
        val app = context.applicationContext
        appContext = app
        try {
            val connection = CarConnection(app)
            connection.type.observeForever(observer)
            carConnection = connection
        } catch (error: Exception) {
            Log.w(TAG, "Android Auto monitor unavailable", error)
        }
    }

    fun refresh() {
        handleType(carConnection?.type?.value)
    }

    private fun handleType(type: Int?) {
        val context = appContext ?: return
        val connected = type != null && type != CarConnection.CONNECTION_TYPE_NOT_CONNECTED
        RecordingAutomation.onSourceConnectionChanged(context, TriggerSource.ANDROID_AUTO, connected)
    }

    private const val TAG = "AndroidAutoMonitor"
}
