package com.shennarwp.wheel.core.recording

import org.junit.Test
import kotlin.test.assertEquals

class AutomationLogTest {
    @Test
    fun keepsTheNewestEventsAndSurvivesDamage() {
        val events = (1L..60L).fold(emptyList<AutomationEvent>()) { all, at -> AutomationLog.add(all, AutomationEvent(at, "Event $at", at == 60L)) }
        assertEquals(AutomationLog.MAX_EVENTS, events.size)
        assertEquals(60L, events.first().atUtcMs)
        assertEquals(events, AutomationLog.decode(AutomationLog.encode(events)))
        assertEquals(emptyList(), AutomationLog.decode(null))
        assertEquals(emptyList(), AutomationLog.decode("[{broken"))
    }
}
