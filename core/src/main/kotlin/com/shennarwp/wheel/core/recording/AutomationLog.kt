package com.shennarwp.wheel.core.recording

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Something automatic recording noticed or did. A [isProblem] event kept a trip from starting. */
@Serializable
data class AutomationEvent(
    val atUtcMs: Long,
    val text: String,
    val isProblem: Boolean = false,
)

/** The latest events of automatic recording, newest first. */
object AutomationLog {
    const val MAX_EVENTS = 40
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(AutomationEvent.serializer())

    fun add(events: List<AutomationEvent>, event: AutomationEvent): List<AutomationEvent> =
        (listOf(event) + events).take(MAX_EVENTS)

    fun encode(events: List<AutomationEvent>): String = json.encodeToString(serializer, events)

    fun decode(text: String?): List<AutomationEvent> =
        text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()
}
