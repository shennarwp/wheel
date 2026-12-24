package com.shennarwp.wheel.core.recording

import com.shennarwp.wheel.core.TestTracks.point
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.provider.GeocodingProvider
import com.shennarwp.wheel.core.provider.ReverseGeocodeResult
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TripEnricherTest {
    private val trip = Trip(
        id = "a",
        startUtcMs = 0,
        segments = listOf(TrackSegment(listOf(point(0.0), point(100.0, eastMeters = 1_000.0)))),
    )

    private fun geocoder(answer: (GeoPoint) -> ReverseGeocodeResult?) = object : GeocodingProvider {
        override suspend fun reverseGeocode(point: GeoPoint) = answer(point)
    }

    @Test
    fun keepsWhatWasFoundBeforeARequestHangs() = runBlocking {
        val start = trip.startPoint!!.geoPoint
        val enricher = TripEnricher(
            geocodingProvider = geocoder {
                // Blocks like a socket that ignores cancellation.
                if (it != start) Thread.sleep(5_000)
                ReverseGeocodeResult("Start", "DE")
            },
            limitMs = 300,
        )
        val startedAt = System.nanoTime()
        val enriched = enricher.enrich(trip)
        assertTrue((System.nanoTime() - startedAt) / 1_000_000 < 3_000)
        assertEquals("Start", enriched.startAddress)
        assertNull(enriched.endAddress)
        assertEquals(listOf("DE"), enriched.countries)
    }

    @Test
    fun goesOnAfterAFailedRequest() = runBlocking {
        val start = trip.startPoint!!.geoPoint
        val enriched = TripEnricher(
            geocodingProvider = geocoder { if (it == start) error("No connection") else ReverseGeocodeResult("End", null) },
        ).enrich(trip)
        assertNull(enriched.startAddress)
        assertEquals("End", enriched.endAddress)
    }
}
