package com.shennarwp.wheel.core.provider

import com.shennarwp.wheel.core.geo.Geodesic
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.FuelPrice
import com.shennarwp.wheel.core.model.FuelStation
import com.shennarwp.wheel.core.model.GeoPoint
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * The maximum prices that the state sets for all of Luxembourg, from the page of the oil companies at petrol.lu, for the
 * stations of OpenStreetMap in [stationList]. The page is large, so its prices are kept in the [cache] until the next day.
 */
class LuxembourgFuelProvider(
    private val stationList: () -> String,
    private val cache: File? = null,
    private val transport: HttpTransport = UrlConnectionHttpTransport,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val stations by lazy { stationList().lines().filter { it.isNotBlank() && !it.startsWith("#") }.map(::ListedStation) }

    fun stationsAround(point: GeoPoint, radiusKm: Int): List<FuelStation> {
        val near = stations.filter { Geodesic.distanceMeters(point, it.point) <= radiusKm * 1_000.0 }
        if (near.isEmpty()) return emptyList()
        val now = Instant.ofEpochMilli(nowProvider()).atZone(Luxembourg)
        val prices = prices(now.toLocalDate())
        return near.map { FuelStation("lu-${it.id}", it.name, it.street, it.town, it.point, prices, it.isOpenAt(now)) }
    }

    private fun prices(today: LocalDate): Map<FuelGrade, FuelPrice> {
        // Its first line is the day it was loaded, and the second one the prices.
        val kept = runCatching { cache?.readLines() }.getOrNull()
        if (kept?.size == 2 && kept[0] == today.toString()) runCatching { MaximumPrices.parse(kept[1]) }.getOrNull()?.let { return it.byGrade() }
        val response = transport.execute(HttpRequest(ENDPOINT, "GET", mapOf("Accept" to "text/html"), null))
        if (response.statusCode !in 200..299) throw FuelPriceException("HTTP ${response.statusCode}")
        val prices = readPage(response.body, today) ?: throw FuelPriceException("The page with the maximum prices has changed.")
        runCatching { cache?.writeText("$today\n$prices") }
        return prices.byGrade()
    }

    private companion object {
        const val ENDPOINT = "https://www.petrol.lu/en/official-prices/"
    }
}

private val Luxembourg = ZoneId.of("Europe/Luxembourg")

private data class MaximumPrices(val since: LocalDate, val super98: Double, val super95: Double, val diesel: Double) {
    /** Super 95 is E10 there, and only Super 98 is E5. */
    fun byGrade(): Map<FuelGrade, FuelPrice> {
        val sinceUtcMs = since.atStartOfDay(Luxembourg).toInstant().toEpochMilli()
        return mapOf(FuelGrade.SUPER_98 to super98, FuelGrade.E10 to super95, FuelGrade.DIESEL to diesel).mapValues { FuelPrice(it.value, sinceUtcMs, isMaximum = true) }
    }

    override fun toString() = "$since $super98 $super95 $diesel"

    companion object {
        fun parse(line: String) = line.split(' ').let { MaximumPrices(LocalDate.parse(it[0]), it[1].toDouble(), it[2].toDouble(), it[3].toDouble()) }
    }
}

private val Columns = Regex("""<th class="prices__([a-z0-9-]+)"""")
private val Row = Regex("""<tr>\s*((?:<td>[^<]*</td>\s*)+)</tr>""")
private val Cell = Regex("""<td>([^<]*)</td>""")
private val Day = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** The latest prices with tax that apply [today], as new ones can be there the day before. Null if the page is not as expected. */
private fun readPage(page: String, today: LocalDate): MaximumPrices? {
    // The page has two tables with the same columns: the latest prices, and all of them with the latest first.
    val columns = Columns.findAll(page.substringBefore("</thead>")).map { it.groupValues[1] }.toList()
    return Row.findAll(page).take(LATEST_ROWS).mapNotNull { row ->
        val cells = columns.zip(Cell.findAll(row.value).map { it.groupValues[1].trim() }.toList()).toMap()
        if (cells["vat"] != "TVAC") return@mapNotNull null
        fun price(column: String) = cells[column]?.toDoubleOrNull()?.takeIf { it in PLAUSIBLE }
        val since = runCatching { LocalDate.parse(cells["date"].orEmpty(), Day) }.getOrNull()?.takeIf { it <= today }
        MaximumPrices(since ?: return@mapNotNull null, price("super-98") ?: return@mapNotNull null, price("super-95") ?: return@mapNotNull null, price("diesel") ?: return@mapNotNull null)
    }.maxByOrNull { it.since }
}

private const val LATEST_ROWS = 20

/** Euros per litre. Anything else would be another unit or column. */
private val PLAUSIBLE = 0.5..5.0

/** A line of the list, with its parts between tabs. */
private class ListedStation(line: String) {
    private val parts = line.split('\t')
    val id = parts[0]
    val point = GeoPoint(parts[1].toDouble(), parts[2].toDouble())
    val name = parts[3]
    val street = parts[4]
    val town = parts[5]

    /** The minutes of the day, for all days or for each from Monday. */
    private val hours = parts[6].split(',')

    /** Null without opening hours, which most stations do not have. */
    fun isOpenAt(now: ZonedDateTime): Boolean? {
        val today = (if (hours.size == 1) hours[0] else hours[now.dayOfWeek.value - 1]).ifEmpty { return null }
        if (today == "closed") return false
        val (from, to) = today.split('-').map { it.toInt() }
        return now.hour * 60 + now.minute in from until to
    }
}
