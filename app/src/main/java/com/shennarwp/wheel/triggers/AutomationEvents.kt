package com.shennarwp.wheel.triggers

import android.content.Context
import androidx.core.content.edit
import com.shennarwp.wheel.core.recording.AutomationEvent
import com.shennarwp.wheel.core.recording.AutomationLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet

/** What automatic recording did lately, for the setup check. It stays on this phone and out of backups. */
object AutomationEvents {
    private const val KEY_EVENTS = "events"
    private val _events = MutableStateFlow(emptyList<AutomationEvent>())
    val events: StateFlow<List<AutomationEvent>> = _events.asStateFlow()

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences("automation_events", Context.MODE_PRIVATE)

    fun load(context: Context) {
        _events.value = AutomationLog.decode(preferences(context).getString(KEY_EVENTS, null))
    }

    fun add(context: Context, text: String, isProblem: Boolean = false) {
        val events = _events.updateAndGet { AutomationLog.add(it, AutomationEvent(System.currentTimeMillis(), text, isProblem)) }
        preferences(context).edit { putString(KEY_EVENTS, AutomationLog.encode(events)) }
    }
}
