package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GpxCodecTest {
    @Test
    fun writesAndParsesSegmentsAndWheelExtensions() {
        val first = TrackSegment(
            listOf(
                point(
                    timeSeconds = 1_700_000_000.0,
                    eastMeters = 0.0,
                    eleMeters = 123.45,
                    speedMps = 12.345f,
                    bearingDegrees = 90.5f,
                    accuracyMeters = 5.25f,
                    provider = null,
                ),
                point(
                    timeSeconds = 1_700_000_001.5,
                    eastMeters = 10.0,
                    eleMeters = 120.0,
                    speedMps = 0.0f,
                    bearingDegrees = 180.0f,
                    accuracyMeters = 4.0f,
                    provider = null,
                ),
            ),
        )
        val second = TrackSegment(
            listOf(
                point(
                    timeSeconds = 1_700_000_030.0,
                    eastMeters = 500.0,
                    eleMeters = 100.0,
                    speedMps = 20.0f,
                    provider = null,
                ),
            ),
        )
        val trip = Trip(
            id = "trip-1",
            title = "Trip & <test> \"quoted\"",
            startUtcMs = 1_700_000_000_000L,
            startUtcOffsetMinutes = 120,
            segments = listOf(first, second),
        )

        val xml = GpxCodec.write(trip)
        assertTrue(xml.contains("xmlns:wheel=\"https://shennarwp.com/wheel/gpx\""))
        assertTrue(xml.contains("<wheel:speed>12.345</wheel:speed>"))
        assertTrue(xml.contains("<wheel:course>90.5</wheel:course>"))
        assertTrue(xml.contains("<wheel:accuracy>5.25</wheel:accuracy>"))

        val parsed = GpxCodec.parse(xml)

        assertEquals(trip.title, parsed.name)
        assertEquals(2, parsed.segments.size)
        val parsedFirst = parsed.segments[0].points
        assertEquals(2, parsedFirst.size)
        assertEquals(1_700_000_000_000L, parsedFirst[0].timestampMs)
        assertEquals(1_700_000_001_500L, parsedFirst[1].timestampMs)
        assertEquals(first.points[0].lat, parsedFirst[0].lat, 1e-7)
        assertEquals(first.points[0].lng, parsedFirst[0].lng, 1e-7)
        assertEquals(123.45, parsedFirst[0].eleMeters!!, 1e-6)
        assertEquals(12.345f, parsedFirst[0].speedMetersPerSecond!!, 1e-3f)
        assertEquals(90.5f, parsedFirst[0].bearingDegrees!!, 1e-3f)
        assertEquals(5.25f, parsedFirst[0].accuracyMeters!!, 1e-2f)
        assertEquals(0.0f, parsedFirst[1].speedMetersPerSecond!!, 1e-6f)
        assertNull(parsedFirst[0].provider)
        assertEquals(1, parsed.segments[1].points.size)
        assertEquals(second.points[0].lng, parsed.segments[1].points[0].lng, 1e-7)
    }

    @Test
    fun parsesStandardGpxWithMultipleTracksAndSkipsUntimedOrEmptySegments() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="Other" xmlns="http://www.topografix.com/GPX/1/1">
              <metadata><name>Metadata Name</name></metadata>
              <trk>
                <trkseg>
                  <trkpt lat="50.0" lon="8.0">
                    <ele>100.0</ele>
                    <time>2026-08-14T10:00:00Z</time>
                    <extensions><speed>5.5</speed><course>45.0</course></extensions>
                  </trkpt>
                  <trkpt lat="50.0001" lon="8.0001">
                    <time>2026-08-14T10:00:01.250+00:00</time>
                  </trkpt>
                  <trkpt lat="50.0002" lon="8.0002"/>
                </trkseg>
                <trkseg></trkseg>
              </trk>
              <trk>
                <trkseg>
                  <trkpt lat="50.1" lon="8.1">
                    <time>2026-08-14T10:01:00Z</time>
                  </trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val parsed = GpxCodec.parse(xml)

        assertEquals("Metadata Name", parsed.name)
        assertEquals(2, parsed.segments.size)
        assertEquals(2, parsed.segments[0].points.size)
        assertEquals(1_786_701_600_000L, parsed.segments[0].points[0].timestampMs)
        assertEquals(1_786_701_601_250L, parsed.segments[0].points[1].timestampMs)
        assertEquals(5.5f, parsed.segments[0].points[0].speedMetersPerSecond!!, 1e-6f)
        assertEquals(45.0f, parsed.segments[0].points[0].bearingDegrees!!, 1e-6f)
        assertEquals(1, parsed.segments[1].points.size)
    }

    @Test
    fun rejectsInvalidXmlAndInsecureDoctype() {
        assertFailsWith<WheelFormatException> { GpxCodec.parse("<gpx><trk>") }
        val xxe = """
            <?xml version="1.0"?>
            <!DOCTYPE gpx [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <gpx><metadata><name>&xxe;</name></metadata></gpx>
        """.trimIndent()
        assertFailsWith<WheelFormatException> { GpxCodec.parse(xxe) }
    }

    @Test
    fun rebuildsTimesFromSpeedsWhenOnlyTheFileHasATime() {
        // 0.0001° of latitude is about 11.1 m.
        val parsed = GpxCodec.parse(
            speedOnlyGpx("<time>2026-03-24T15:07:02Z</time>", 49.0 to 11.1, 49.0001 to 11.1, 49.0002 to 0.0, 49.0002 to 0.0, 49.0012 to 11.1),
        )

        val start = TimeFormat.parseUtcOrNull("2026-03-24T15:07:02Z")!!
        // One second a point, also while standing. The last one follows a gap of 111 m.
        assertEquals(listOf(0L, 1L, 2L, 3L, 13L), parsed.segments.single().points.map { (it.timestampMs - start) / 1_000 })
        assertEquals(11.1f, parsed.segments.single().points.first().speedMetersPerSecond)
        assertEquals(false, parsed.lacksTimes)
    }

    @Test
    fun leavesOutPointsWithoutTimesWhenTheyCannotBeRebuilt() {
        val withoutStart = GpxCodec.parse(speedOnlyGpx("", 49.0 to 11.1, 49.0001 to 11.1))
        assertTrue(withoutStart.segments.isEmpty())
        assertTrue(withoutStart.lacksTimes)

        // Real times are never mixed with rebuilt ones.
        val partlyTimed = GpxCodec.parse(
            """<gpx><metadata><time>2026-03-24T15:00:00Z</time></metadata><trk><trkseg>
            <trkpt lat="49.0" lon="7.0"><time>2026-03-24T15:07:02Z</time></trkpt>
            <trkpt lat="49.1" lon="7.0"><extensions><speed>5</speed></extensions></trkpt>
            </trkseg></trk></gpx>""",
        )
        assertEquals(49.0, partlyTimed.segments.single().points.single().lat)
    }

    private fun speedOnlyGpx(time: String, vararg points: Pair<Double, Double>) =
        """<gpx xmlns="http://www.topografix.com/GPX/1/1" xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v2">
        <metadata><name>24. March 2026</name>$time</metadata><trk><trkseg>""" +
            points.joinToString("") { (lat, speed) ->
                "<trkpt lat=\"$lat\" lon=\"7.0\"><extensions><gpxtpx:TrackPointExtension>" +
                    "<gpxtpx:speed>$speed</gpxtpx:speed></gpxtpx:TrackPointExtension></extensions></trkpt>"
            } + "</trkseg></trk></gpx>"
}
