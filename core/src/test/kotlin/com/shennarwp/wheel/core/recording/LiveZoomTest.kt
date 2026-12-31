package com.shennarwp.wheel.core.recording

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LiveZoomTest {
    @Test
    fun mapIsNearerAtLowSpeed() {
        val zooms = (0..160 step 5).map { LiveZoom.zoomAt(it.toDouble()) }
        assertEquals(18f, zooms.first())
        assertEquals(15.7f, zooms.last())
        assertTrue(zooms.zipWithNext().all { (slower, faster) -> faster <= slower })
        assertEquals(17.25f, LiveZoom.zoomAt(40.0), 0.001f)
    }

    @Test
    fun brakingZoomsInBeforeTheStop() {
        val zoom = LiveZoom()
        zoom.update(50.0, 1_000)
        assertEquals(LiveZoom.zoomAt(10.0), zoom.update(40.0, 2_000), 0.001f)
    }

    @Test
    fun steadySpeedAndSpeedingUpAndGapsUseTheSpeedItself() {
        val zoom = LiveZoom()
        zoom.update(50.0, 1_000)
        assertEquals(LiveZoom.zoomAt(48.0), zoom.update(48.0, 2_000), 0.001f)
        assertEquals(LiveZoom.zoomAt(60.0), zoom.update(60.0, 3_000), 0.001f)
        assertEquals(LiveZoom.zoomAt(30.0), zoom.update(30.0, 60_000), 0.001f)
    }
}
