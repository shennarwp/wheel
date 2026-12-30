package com.shennarwp.wheel.core.stats

import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.FuelOffer
import com.shennarwp.wheel.core.model.FuelPrice
import com.shennarwp.wheel.core.model.FuelStation
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.GeoPoint
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

class FuelDetourTest {
    private val use = FuelUse(liters = 40.0, litersPer100Km = 10.0)

    private fun offer(id: String, km: Double, price: Double, isOpen: Boolean? = true) = FuelOffer(
        FuelStation(id, id, "", "", GeoPoint(49.0, 7.0), emptyMap(), isOpen), FuelGrade.E10, FuelPrice(price), km * 1_000, null,
    )

    private val nearest = offer("near", 1.0, 1.80)

    @Test
    fun takesTheWayThereAndBackOffTheSaving() {
        val detour = assertNotNull(offer("a", 6.0, 1.70).detourFrom(nearest, use))
        assertEquals(4.0, detour.less, 1e-9)
        assertEquals(13.0, detour.extraKm, 1e-9)
        assertEquals(2.21, detour.driving, 1e-9)
        assertEquals(1.79, detour.saving, 1e-9)
    }

    @Test
    fun takesTheRealWayIfItIsKnown() {
        val offer = offer("a", 6.0, 1.70)
        assertEquals(4.0 - 1.7, offer.detourFrom(nearest, use, fartherByRoad = 5_000.0)!!.saving, 1e-9)
        assertEquals(4.0 + 0.34, offer.detourFrom(nearest, use, fartherByRoad = -1_000.0)!!.saving, 1e-9)
    }

    @Test
    fun aFarStationCanCostMoreInAll() {
        assertEquals(0.4 - 2.327, offer("a", 6.0, 1.79).detourFrom(nearest, use)!!.saving, 1e-9)
        assertEquals(-4.0, offer("a", 1.0, 1.90).detourFrom(nearest, use)!!.saving, 1e-9)
    }

    @Test
    fun sortsByTheSaving() {
        val far = offer("far", 20.0, 1.69)
        val good = offer("good", 3.0, 1.70)
        val dear = offer("dear", 1.5, 1.90)
        val closed = offer("closed", 1.0, 1.50, isOpen = false)
        assertEquals(listOf("good", "near", "far", "dear", "closed"), listOf(closed, dear, far, nearest, good).bestFirst(nearest, use).map { it.station.id })
    }

    @Test
    fun leavesOutTheNearestAndClosedStations() {
        assertNull(nearest.detourFrom(nearest, use))
        assertNull(offer("a", 2.0, 1.5, isOpen = false).detourFrom(nearest, use))
        assertNotNull(offer("a", 2.0, 1.5, isOpen = null).detourFrom(nearest, use))
    }

    @Test
    fun theUsualFillUpIsTheMiddleOfTheFullTanks() {
        fun fill(day: Long, liters: Double, full: Boolean = true) = Fueling("f$day", "car", day, liters, tripKm = 500.0, isFull = full)
        val log = FuelLog(listOf(fill(1, 60.0), fill(2, 40.0), fill(3, 5.0, full = false), fill(4, 45.0), fill(5, 20.0)))
        assertEquals(40.0, log.usualUse()!!.liters)
        assertEquals(110.0 / 2_000 * 100, log.usualUse()!!.litersPer100Km, 1e-9)
        assertNull(FuelLog(listOf(fill(1, 60.0), fill(2, 40.0))).usualUse())
    }
}
