package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.TrackPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class LiveTrackTest {
    private fun point(index: Int, bearing: Float? = null) =
        TrackPoint(timestampMs = index * 1_000L, lat = 48.0 + index * 0.0001, lng = 9.0, bearingDegrees = bearing)

    @Test
    fun stretchesJoinAndKeepAllPoints() {
        val points = List(25) { point(it) }
        val builder = LiveTrackBuilder(stretchPoints = 10).apply { points.forEach(::add) }
        val stretches = builder.build().segments.single()
        assertEquals(listOf(10, 10, 7), stretches.map { it.size })
        stretches.zipWithNext { a, b -> assertSame(a.last(), b.first()) }
        assertEquals(points, stretches.first() + stretches.drop(1).flatMap { it.drop(1) })
    }

    @Test
    fun finishedStretchesStayTheSameObjects() {
        val builder = LiveTrackBuilder(stretchPoints = 10).apply { repeat(15) { add(point(it)) } }
        val before = builder.build().segments.single()
        builder.add(point(15))
        val after = builder.build().segments.single()
        assertSame(before.first(), after.first())
        assertEquals(before.last().size + 1, after.last().size)
    }

    @Test
    fun metersLeaveOutTheGapBetweenSegments() {
        val builder = LiveTrackBuilder(stretchPoints = 3)
        listOf(0, 1, 2, 3, 4).forEach { builder.add(point(it)) }
        builder.startSegment()
        listOf(100, 101).forEach { builder.add(point(it)) }
        val step = { a: Int, b: Int -> Geodesic.distanceMeters(point(a).geoPoint, point(b).geoPoint) }
        val track = builder.build()
        assertEquals(step(0, 1) + step(1, 2) + step(2, 3) + step(3, 4) + step(100, 101), track.meters, 1e-9)
        assertEquals(point(0), track.first)
        assertEquals(point(101), track.latest)
    }

    @Test
    fun bearingIsTheLatestKnownOneOfTheSegment() {
        val builder = LiveTrackBuilder(stretchPoints = 3).apply { add(point(0, 90f)) }
        (1..7).forEach { builder.add(point(it)) }
        assertEquals(90f, builder.build().bearingDegrees)
        builder.startSegment()
        builder.add(point(20))
        assertNull(builder.build().bearingDegrees)
        assertNull(LiveTrack.EMPTY.latest)
    }
}
