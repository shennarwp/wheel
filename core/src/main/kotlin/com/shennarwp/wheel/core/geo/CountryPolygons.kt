package com.shennarwp.wheel.core.geo

import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.storage.WheelFormatException
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.util.Locale
import kotlin.math.cos

@Serializable
private data class CountryAssetDto(
    val countries: List<CountryDto> = emptyList(),
)

@Serializable
private data class CountryDto(
    val code: String = "",
    val polygons: List<List<List<Double>>> = emptyList(),
)

private class PolygonShape(
    val outer: DoubleArray,
    val holes: List<DoubleArray>,
    val minLat: Double,
    val maxLat: Double,
    val minLng: Double,
    val maxLng: Double,
) {
    /** In degrees of latitude. */
    val height: Double get() = maxLat - minLat
    val width: Double get() = (maxLng - minLng) * cos(Math.toRadians((minLat + maxLat) / 2))
}

private class CountryShape(
    val code: String,
    val polygons: List<PolygonShape>,
    val minLat: Double,
    val maxLat: Double,
    val minLng: Double,
    val maxLng: Double,
)

/** A connected part of a country, such as its mainland or an island. */
data class CountryArea(val border: List<GeoPoint>, val holes: List<List<GeoPoint>> = emptyList())

/** A country to draw on a map. The largest of its [areas] is the first. */
data class CountryOutline(val code: String, val areas: List<CountryArea>)

class CountryPolygons private constructor(
    private val countries: List<CountryShape>,
) {
    val countryCount: Int get() = countries.size

    fun lookup(lat: Double, lng: Double): String? {
        for (country in countries) {
            if (lat !in country.minLat..country.maxLat || lng !in country.minLng..country.maxLng) continue
            for (polygon in country.polygons) {
                if (lat !in polygon.minLat..polygon.maxLat || lng !in polygon.minLng..polygon.maxLng) continue
                if (!pointInRing(polygon.outer, lat, lng)) continue
                var inHole = false
                for (hole in polygon.holes) {
                    if (pointInRing(hole, lat, lng)) {
                        inHole = true
                        break
                    }
                }
                if (!inHole) return country.code
            }
        }
        return null
    }

    /** The country with this [code], with fewer points than are needed to look something up, and without its smallest islands. */
    fun outline(code: String): CountryOutline? {
        val polygons = countries.firstOrNull { it.code == code }?.polygons ?: return null
        val sorted = polygons.sortedByDescending { it.width * it.height }
        val shown = sorted.filterIndexed { index, polygon -> index == 0 || maxOf(polygon.width, polygon.height) >= SMALLEST_ISLAND }
        return CountryOutline(
            code,
            shown.map { polygon ->
                // Small countries keep more of their shape.
                val tolerance = (maxOf(polygon.width, polygon.height) * 80.0).coerceIn(20.0, 400.0)
                CountryArea(simplify(points(polygon.outer), tolerance), polygon.holes.map { simplify(points(it), tolerance) }.filter { it.size > 3 })
            },
        )
    }

    private fun points(ring: DoubleArray) = List(ring.size / 2) { GeoPoint(ring[it * 2 + 1], ring[it * 2]) }

    private fun pointInRing(ring: DoubleArray, lat: Double, lng: Double): Boolean {
        var inside = false
        val count = ring.size / 2
        var j = count - 1
        for (i in 0 until count) {
            val xi = ring[i * 2]
            val yi = ring[i * 2 + 1]
            val xj = ring[j * 2]
            val yj = ring[j * 2 + 1]
            if (((yi > lat) != (yj > lat)) &&
                (lng < (xj - xi) * (lat - yi) / (yj - yi) + xi)
            ) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    companion object {
        /** In degrees. */
        private const val SMALLEST_ISLAND = 0.05
        private val assetJson = Json { ignoreUnknownKeys = true }

        fun load(file: File): CountryPolygons = file.inputStream().use { load(it) }

        fun load(inputStream: InputStream): CountryPolygons {
            val dto = try {
                val text = inputStream.readBytes().toString(Charsets.UTF_8)
                assetJson.decodeFromString<CountryAssetDto>(text)
            } catch (error: Exception) {
                throw WheelFormatException("Invalid country polygons asset", error)
            }
            val grouped = linkedMapOf<String, MutableList<PolygonShape>>()
            for (country in dto.countries) {
                val code = country.code.trim().uppercase(Locale.ROOT)
                if (code.isEmpty()) continue
                for (polygon in country.polygons) {
                    if (polygon.isEmpty()) continue
                    val outer = polygon.first().toDoubleArray()
                    if (outer.size < 6 || outer.size % 2 != 0) continue
                    val holes = polygon.drop(1)
                        .map { it.toDoubleArray() }
                        .filter { it.size >= 6 && it.size % 2 == 0 }
                    grouped.getOrPut(code) { mutableListOf() }.add(buildPolygon(outer, holes))
                }
            }
            val shapes = grouped.map { (code, polygons) ->
                CountryShape(
                    code = code,
                    polygons = polygons,
                    minLat = polygons.minOf { it.minLat },
                    maxLat = polygons.maxOf { it.maxLat },
                    minLng = polygons.minOf { it.minLng },
                    maxLng = polygons.maxOf { it.maxLng },
                )
            }
            if (shapes.isEmpty()) throw WheelFormatException("Country polygons asset contains no polygons")
            return CountryPolygons(shapes)
        }

        private fun buildPolygon(outer: DoubleArray, holes: List<DoubleArray>): PolygonShape {
            var minLat = Double.MAX_VALUE
            var maxLat = -Double.MAX_VALUE
            var minLng = Double.MAX_VALUE
            var maxLng = -Double.MAX_VALUE
            var index = 0
            while (index < outer.size) {
                val lng = outer[index]
                val lat = outer[index + 1]
                if (lat < minLat) minLat = lat
                if (lat > maxLat) maxLat = lat
                if (lng < minLng) minLng = lng
                if (lng > maxLng) maxLng = lng
                index += 2
            }
            return PolygonShape(outer, holes, minLat, maxLat, minLng, maxLng)
        }
    }
}
