package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripGap
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TripEditorTest {
    private val thresholds = SpeedThresholds()

    /** 10 m every second, with [stop] seconds of standing still after half of the way. */
    private fun trip(id: String = "a", start: Int = 1_000, seconds: Int = 100, stop: Int = 0): Trip {
        val points = List(seconds + stop + 1) {
            val moved = if (it <= seconds / 2) it else maxOf(seconds / 2, it - stop)
            point((start + it).toDouble(), eastMeters = moved * 10.0)
        }
        return Trip(
            id = id, title = "Trip $id", startUtcMs = start * 1_000L - 500, startAddress = "From $id", endAddress = "To $id",
            etaSeconds = 90, countries = listOf("DE"), trackHash = "hash", segments = listOf(TrackSegment(points)),
        )
    }

    private val Trip.meters get() = stats!!.distanceMeters

    @Test
    fun trimsTheEndAndLooksUpOnlyWhatChanged() {
        val trimmed = assertNotNull(TripEditor.trim(trip(), 0, 1_040_000, thresholds))
        assertEquals(400.0, trimmed.meters, 2.0)
        assertEquals(40.0, trimmed.stats!!.durationSeconds)
        assertEquals(999_500, trimmed.startUtcMs)
        assertEquals("From a", trimmed.startAddress)
        assertNull(trimmed.endAddress)
        assertNull(trimmed.etaSeconds)
        assertNull(trimmed.trackHash)
        assertEquals(emptyList(), trimmed.countries)
    }

    @Test
    fun trimsTheStart() {
        val trimmed = assertNotNull(TripEditor.trim(trip(), 1_060_000, Long.MAX_VALUE, thresholds))
        assertEquals(1_060_000, trimmed.startUtcMs)
        assertNull(trimmed.startAddress)
        assertEquals("To a", trimmed.endAddress)
        assertNull(TripEditor.trim(trip(), 5_000_000, 6_000_000, thresholds))
    }

    @Test
    fun splittingKeepsTheWholeDistance() {
        val gaps = listOf(TripGap(1_010_000, 1_020_000, 5.0), TripGap(1_070_000, 1_080_000, 5.0))
        val whole = trip().let { it.copy(anomalies = it.anomalies.copy(droppedOutliers = 3, gaps = gaps)) }
        val (first, second) = assertNotNull(TripEditor.split(whole, 1_030_400, "b", thresholds))
        assertEquals(300.0, first.meters, 2.0)
        assertEquals(1_000.0, first.meters + second.meters, 4.0)
        assertEquals(listOf("a", "b"), listOf(first.id, second.id))
        assertEquals(1_030_000, second.startUtcMs)
        assertEquals(listOf(1, 1), listOf(first.anomalies.gaps.size, second.anomalies.gaps.size))
        assertEquals(listOf(3, 0), listOf(first.anomalies.droppedOutliers, second.anomalies.droppedOutliers))
        assertNull(TripEditor.split(whole, 1_000_000, "b", thresholds))
        assertNull(TripEditor.split(whole, 1_100_000, "b", thresholds))
    }

    @Test
    fun joinsTripsInOrderWithoutTheWayBetweenThem() {
        val first = trip("a").copy(notes = "One")
        val second = trip("b", start = 2_000).copy(notes = "Two", vehicleId = "car", isStarred = true)
        val joined = assertNotNull(TripEditor.join(first, second, thresholds))
        assertEquals(2_000.0, joined.meters, 8.0)
        assertEquals(200.0, joined.stats!!.durationSeconds)
        assertEquals(listOf("From a", "To b"), listOf(joined.startAddress, joined.endAddress))
        assertEquals("One\nTwo", joined.notes)
        assertEquals("car", joined.vehicleId)
        assertTrue(joined.isStarred)
        assertFalse(TripEditor.canJoin(second, first))
        assertNull(TripEditor.join(second, first, thresholds))
        assertTrue(TripEditor.canJoin(first, second))
    }

    @Test
    fun suggestsTheLongestStopOnTheWay() {
        val suggested = assertNotNull(TripEditor.longestStop(trip(stop = 300)))
        assertEquals(1_200_000.0, suggested.toDouble(), 6_000.0)
        assertNull(TripEditor.longestStop(trip().copy(segments = emptyList())))
    }
}
