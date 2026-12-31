package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import java.time.Instant
import org.junit.Test
import kotlin.test.assertEquals

class SunTest {
    /** Checks two minutes before and after a published sunrise or sunset. */
    private fun assertTurns(utc: String, position: GeoPoint, sunset: Boolean) {
        val ms = Instant.parse(utc).toEpochMilli()
        assertEquals(!sunset, Sun.isDown(ms - 120_000, position), "before $utc")
        assertEquals(sunset, Sun.isDown(ms + 120_000, position), "after $utc")
    }

    @Test
    fun matchesPublishedSunriseAndSunset() {
        val berlin = GeoPoint(52.52, 13.405)
        assertTurns("2026-12-21T14:54:00Z", berlin, sunset = true)
        assertTurns("2026-12-21T07:15:00Z", berlin, sunset = false)
        assertTurns("2026-06-21T19:33:00Z", berlin, sunset = true)
        assertTurns("2026-06-21T02:43:00Z", berlin, sunset = false)
    }

    @Test
    fun findsTheNextTurn() {
        val berlin = GeoPoint(52.52, 13.405)
        fun assertNext(expected: String, from: String) {
            val turn = Sun.nextTurn(Instant.parse(from).toEpochMilli(), berlin)!!
            assertEquals(0.0, (turn - Instant.parse(expected).toEpochMilli()) / 60_000.0, 2.0, "after $from")
        }
        assertNext("2026-12-21T14:54:00Z", from = "2026-12-21T12:00:00Z")
        assertNext("2026-12-21T07:15:00Z", from = "2026-12-20T18:00:00Z")
        assertEquals(null, Sun.nextTurn(Instant.parse("2026-06-21T12:00:00Z").toEpochMilli(), GeoPoint(69.65, 18.96)))
    }

    @Test
    fun handlesPolarDayAndTheEquator() {
        val tromso = GeoPoint(69.65, 18.96)
        for (hour in 0..23) {
            val stamp = "T%02d:00:00Z".format(hour)
            assertEquals(false, Sun.isDown(Instant.parse("2026-06-21$stamp").toEpochMilli(), tromso))
            assertEquals(true, Sun.isDown(Instant.parse("2026-12-21$stamp").toEpochMilli(), tromso))
        }
        val quito = GeoPoint(-0.18, -78.47)
        assertEquals(false, Sun.isDown(Instant.parse("2026-03-20T17:00:00Z").toEpochMilli(), quito))
        assertEquals(true, Sun.isDown(Instant.parse("2026-03-20T05:00:00Z").toEpochMilli(), quito))
    }
}
