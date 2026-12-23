package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.filter.GpsFilterConfig
import com.shennarwp.wheel.core.filter.TrackCleaner
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.SpeedThresholds
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.stats.StatsCalculator
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

data class FuelioBackupResult(
    val vehicles: List<Vehicle>,
    val trips: List<Trip>,
    val warnings: List<String> = emptyList(),
)

object FuelioImporter {
    fun parse(
        backupZip: File,
        gpsConfig: GpsFilterConfig = GpsFilterConfig(),
        thresholds: SpeedThresholds = SpeedThresholds(),
        offsetProvider: (Long) -> Int = { TimeZone.getDefault().getOffset(it) / 60_000 },
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): FuelioBackupResult {
        val warnings = mutableListOf<String>()
        val vehicleCsvs = mutableListOf<Pair<String, String>>()
        var routesDataBytes: ByteArray? = null

        try {
            ZipFile(backupZip).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val baseName = baseName(entry.name)
                    when {
                        baseName.equals("routes.data", ignoreCase = true) -> {
                            routesDataBytes = zip.getInputStream(entry).use { readAll(it) }
                        }

                        baseName.equals("routes.data.zip", ignoreCase = true) -> {
                            routesDataBytes = zip.getInputStream(entry).use { readAll(it) }
                        }

                        baseName.endsWith(".csv", ignoreCase = true) &&
                            baseName.startsWith("vehicle", ignoreCase = true) -> {
                            val text = zip.getInputStream(entry).use {
                                readAll(it).toString(Charsets.UTF_8)
                            }
                            vehicleCsvs.add(baseName to text)
                        }
                    }
                }
            }
        } catch (error: Exception) {
            return FuelioBackupResult(
                vehicles = emptyList(),
                trips = emptyList(),
                warnings = listOf("Could not read Fuelio backup ZIP: ${error.message}"),
            )
        }

        if (vehicleCsvs.isEmpty()) {
            warnings.add("No Fuelio vehicle CSV files found in backup")
        }

        val vehicles = mutableListOf<Vehicle>()
        val pendingTrips = mutableListOf<PendingTrip>()

        for ((fileName, csvText) in vehicleCsvs) {
            val parsedVehicleFile = parseVehicleFile(fileName, csvText, warnings)
            vehicles.addAll(parsedVehicleFile.vehicles)
            pendingTrips.addAll(parsedVehicleFile.trips)
        }

        if (pendingTrips.isEmpty()) {
            return FuelioBackupResult(vehicles, emptyList(), warnings)
        }

        if (routesDataBytes == null) {
            warnings.add("Fuelio backup does not contain routes.data; no trip tracks could be imported")
            return FuelioBackupResult(vehicles, emptyList(), warnings)
        }

        val pendingByRouteId = pendingTrips.groupBy { it.routeId }
        val trips = mutableListOf<Trip>()
        val processedRouteIds = mutableSetOf<String>()
        val routePolylines = mutableMapOf<String, String>()

        try {
            ZipInputStream(ByteArrayInputStream(routesDataBytes)).use { routesZip ->
                while (true) {
                    val entry = routesZip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val fileName = baseName(entry.name)
                    val routeId = normalizeRouteId(fileName) ?: continue
                    if (fileName.endsWith(".data", ignoreCase = true)) {
                        val bytes = readAll(routesZip)
                        val routePoints = parseRouteData(bytes)
                        if (routePoints.isEmpty()) {
                            warnings.add("Route $routeId contains no usable GPS points")
                            continue
                        }
                        val metas = pendingByRouteId[routeId].orEmpty()
                        if (metas.isEmpty()) continue
                        processedRouteIds.add(routeId)
                        for (meta in metas) {
                            buildTrip(meta, routePoints, gpsConfig, thresholds, offsetProvider)
                                ?.let { trips.add(it) }
                                ?: warnings.add("Fuelio trip '${meta.title}' has no usable track points")
                        }
                    } else if (fileName.endsWith(".route", ignoreCase = true)) {
                        val text = readAll(routesZip).toString(Charsets.UTF_8)
                        if (pendingByRouteId[routeId].orEmpty().isNotEmpty()) {
                            routePolylines[routeId] = text
                        }
                    }
                }
            }
        } catch (error: Exception) {
            warnings.add("Could not read routes.data: ${error.message}")
        }

        for ((routeId, metas) in pendingByRouteId) {
            if (routeId in processedRouteIds) continue
            val polyline = routePolylines[routeId]
            if (polyline == null) {
                for (meta in metas) {
                    warnings.add("Missing route data for Fuelio trip '${meta.title}' (route $routeId)")
                }
                continue
            }
            val polylinePoints = decodePolyline(polyline)
            if (polylinePoints.size < 2) {
                warnings.add("Route $routeId polyline contains no usable GPS points")
                continue
            }
            for (meta in metas) {
                val routePoints = buildPolylinePoints(polylinePoints, meta, zoneId)
                if (routePoints.isEmpty()) {
                    warnings.add("Fuelio trip '${meta.title}' has no usable timestamps")
                    continue
                }
                buildTrip(meta, routePoints, gpsConfig, thresholds, offsetProvider)
                    ?.let { trips.add(it) }
                    ?: warnings.add("Fuelio trip '${meta.title}' has no usable track points")
            }
        }

        return FuelioBackupResult(vehicles, trips, warnings)
    }

    private data class PendingTrip(
        val routeId: String,
        val vehicleId: String,
        val title: String,
        val notes: String,
        val tags: List<String>,
        val startAddress: String?,
        val endAddress: String?,
        val startDate: String?,
        val endDate: String?,
        val durationSeconds: Double?,
    )

    private data class ParsedVehicleFile(
        val vehicles: List<Vehicle>,
        val trips: List<PendingTrip>,
    )

    private fun parseVehicleFile(
        fileName: String,
        csvText: String,
        warnings: MutableList<String>,
    ): ParsedVehicleFile {
        val sections = splitSections(FuelioCsv.parse(csvText))
        val vehicleRows = sectionMaps(sections["vehicle"])
        val categoryRows = sectionMaps(sections["category"])
        val logRows = sectionMaps(sections["log"])
        val tripRows = sectionMaps(sections["triplog"])

        val categories = linkedMapOf<String, String>()
        for (row in categoryRows) {
            val id = row.value("IdCategory") ?: row.value("Id") ?: continue
            val name = row.value("Name") ?: continue
            categories[id] = name
        }

        if (vehicleRows.isEmpty()) {
            warnings.add("$fileName has no ## Vehicle data")
        }

        val vehicles = mutableListOf<Vehicle>()
        for (row in vehicleRows) {
            val guid = row.value("guid")?.takeIf { it.isNotBlank() }
            val notes = listOfNotNull(
                row.value("Description"),
                row.value("VIN")?.let { "VIN: $it" },
            ).joinToString(" · ")
            vehicles.add(
                Vehicle(
                    id = guid ?: UUID.randomUUID().toString(),
                    make = row.value("Make").orEmpty(),
                    model = row.value("Model").orEmpty(),
                    year = row.value("Year")?.toIntOrNull(),
                    plate = row.value("Plate").orEmpty(),
                    nickname = row.value("Name").orEmpty(),
                    fuelType = "",
                    odometerKm = null,
                    notes = notes,
                    guid = guid,
                ),
            )
        }
        val primaryVehicle = vehicles.firstOrNull()

        val tripList = mutableListOf<PendingTrip>()
        if (primaryVehicle != null) {
            for (row in tripRows) {
                val title = row.value("title")?.trim().orEmpty().ifEmpty { "Fuelio trip" }
                val routeId = normalizeRouteId(row.value("TripLogFile"))
                if (routeId == null) {
                    warnings.add("Fuelio trip '$title' has no TripLogFile route id")
                    continue
                }
                val categoryName = row.value("TripCategory")?.let { categories[it] }
                tripList.add(
                    PendingTrip(
                        routeId = routeId,
                        vehicleId = primaryVehicle.id,
                        title = title,
                        notes = row.value("TripNote").orEmpty(),
                        tags = listOfNotNull(categoryName?.takeIf { it.isNotBlank() }),
                        startAddress = cleanAddress(row.value("StartName")),
                        endAddress = cleanAddress(row.value("EndName")),
                        startDate = row.value("StartDate"),
                        endDate = row.value("EndDate"),
                        durationSeconds = row.value("TripDuration")?.toDoubleOrNull()
                            ?: row.value("TripDuration(s)")?.toDoubleOrNull(),
                    ),
                )
            }
        } else if (tripRows.isNotEmpty()) {
            warnings.add("$fileName has trips but no vehicle row; trips were skipped")
        }

        val latestOdometer = latestOdometer(logRows) ?: maxEndOdometer(tripRows)
        val finalVehicles = if (latestOdometer != null) {
            vehicles.map { if (it == primaryVehicle) it.copy(odometerKm = latestOdometer) else it }
        } else {
            vehicles
        }
        return ParsedVehicleFile(finalVehicles, tripList)
    }

    private fun latestOdometer(logRows: List<Map<String, String>>): Double? {
        val sorted = logRows.sortedByDescending { row ->
            row.value("lastupdated")?.toLongOrNull() ?: Long.MIN_VALUE
        }
        for (row in sorted) {
            val (key, value) = row.entries.firstOrNull { it.key.startsWith("Odo", ignoreCase = true) }
                ?: continue
            val number = value.trim().toDoubleOrNull() ?: continue
            if (number <= 0.0) continue
            val miles = key.contains("(mi", ignoreCase = true)
            return if (miles) number * 1.609344 else number
        }
        return null
    }

    private fun maxEndOdometer(tripRows: List<Map<String, String>>): Double? {
        val values = tripRows.mapNotNull { row ->
            row.value("EndOdo")?.toDoubleOrNull()?.takeIf { it > 0.0 }
        }
        return values.maxOrNull()
    }

    private fun buildTrip(
        meta: PendingTrip,
        rawPoints: List<TrackPoint>,
        gpsConfig: GpsFilterConfig,
        thresholds: SpeedThresholds,
        offsetProvider: (Long) -> Int,
    ): Trip? {
        val sortedPoints = rawPoints.sortedBy { it.timestampMs }
        if (sortedPoints.size < 2) return null
        val cleaned = TrackCleaner(gpsConfig).clean(sortedPoints)
        if (cleaned.segments.isEmpty()) return null
        val startUtcMs = sortedPoints.first().timestampMs
        val stats = StatsCalculator.compute(cleaned.segments, thresholds)
        return Trip(
            id = UUID.randomUUID().toString(),
            title = meta.title,
            notes = meta.notes,
            tags = meta.tags,
            vehicleId = meta.vehicleId,
            triggerSource = TriggerSource.IMPORT,
            startUtcMs = startUtcMs,
            startUtcOffsetMinutes = offsetProvider(startUtcMs),
            segments = cleaned.segments,
            startAddress = meta.startAddress,
            endAddress = meta.endAddress,
            stats = stats,
            anomalies = cleaned.anomalies,
            trackHash = TrackHash.compute(sortedPoints),
            schemaVersion = WheelFormat.SCHEMA_VERSION,
        )
    }

    private fun parseRouteData(bytes: ByteArray): List<TrackPoint> {
        val text = if (bytes.size >= 2 &&
            bytes[0] == 'P'.code.toByte() &&
            bytes[1] == 'K'.code.toByte()
        ) {
            extractNestedCsv(bytes)
        } else {
            bytes.toString(Charsets.UTF_8)
        }
        if (text.isBlank()) return emptyList()
        val points = mutableListOf<TrackPoint>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue
            val parts = line.split(',')
            if (parts.size < 3) continue
            val timestamp = parts[0].trim().toLongOrNull() ?: continue
            val lat = parts[1].trim().toDoubleOrNull() ?: continue
            val lng = parts[2].trim().toDoubleOrNull() ?: continue
            if (lat.isNaN() || lng.isNaN() || lat !in -90.0..90.0 || lng !in -180.0..180.0) continue
            val speed = parts.getOrNull(4)?.trim()?.toDoubleOrNull()
                ?.takeIf { it >= 0.0 }
                ?.toFloat()
            val altitude = parts.getOrNull(5)?.trim()?.toDoubleOrNull()
            val accuracy = parts.getOrNull(6)?.trim()?.toDoubleOrNull()
                ?.takeIf { it > 0.0 }
                ?.toFloat()
            points.add(
                TrackPoint(
                    timestampMs = timestamp,
                    lat = lat,
                    lng = lng,
                    eleMeters = altitude,
                    speedMetersPerSecond = speed,
                    bearingDegrees = null,
                    accuracyMeters = accuracy,
                    provider = null,
                    isMock = false,
                ),
            )
        }
        return points
    }

    private fun extractNestedCsv(bytes: ByteArray): String {
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory && entry.name.endsWith(".csv", ignoreCase = true)) {
                        return readAll(zip).toString(Charsets.UTF_8)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return ""
    }

    private fun buildPolylinePoints(
        polyline: List<GeoPoint>,
        meta: PendingTrip,
        zoneId: ZoneId,
    ): List<TrackPoint> {
        if (polyline.size < 2) return emptyList()
        val startMs = parseFuelioDate(meta.startDate, zoneId) ?: return emptyList()
        val durationMs = meta.durationSeconds
            ?.takeIf { it > 0.0 }
            ?.let { (it * 1000.0).toLong() }
            ?: 0L
        val endFromDate = parseFuelioDate(meta.endDate, zoneId)
        val endMs = when {
            durationMs > 0L -> startMs + durationMs
            endFromDate != null && endFromDate > startMs -> endFromDate
            else -> startMs + (polyline.size - 1).coerceAtLeast(1) * 1000L
        }
        val span = (endMs - startMs).coerceAtLeast(1L)
        return polyline.mapIndexed { index, point ->
            val fraction = if (polyline.size <= 1) 0.0 else index.toDouble() / (polyline.size - 1)
            TrackPoint(
                timestampMs = startMs + (span * fraction).toLong(),
                lat = point.lat,
                lng = point.lng,
            )
        }
    }

    private fun parseFuelioDate(text: String?, zoneId: ZoneId): Long? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()
        for (formatter in FUELIO_DATE_FORMATTERS) {
            try {
                return LocalDateTime.parse(trimmed, formatter).atZone(zoneId).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
            } catch (_: DateTimeException) {
            }
        }
        return null
    }

    private fun decodePolyline(encoded: String): List<GeoPoint> {
        val points = mutableListOf<GeoPoint>()
        val text = encoded.trim()
        var index = 0
        var lat = 0
        var lng = 0
        while (index < text.length) {
            var shift = 0
            var result = 0
            while (true) {
                if (index >= text.length) return points
                val value = text[index++].code - 63
                result = result or ((value and 0x1f) shl shift)
                shift += 5
                if (value < 0x20) break
            }
            lat += if ((result and 1) != 0) (result shr 1).inv() else result shr 1

            shift = 0
            result = 0
            while (true) {
                if (index >= text.length) return points
                val value = text[index++].code - 63
                result = result or ((value and 0x1f) shl shift)
                shift += 5
                if (value < 0x20) break
            }
            lng += if ((result and 1) != 0) (result shr 1).inv() else result shr 1
            points.add(GeoPoint(lat / 100_000.0, lng / 100_000.0))
        }
        return points
    }

    private fun splitSections(rows: List<List<String>>): Map<String, List<List<String>>> {
        val sections = linkedMapOf<String, MutableList<List<String>>>()
        var current: String? = null
        for (row in rows) {
            if (row.size == 1 && row[0].trim().startsWith("##")) {
                current = row[0].trim().removePrefix("##").trim().lowercase(Locale.ROOT)
                if (current !in sections) {
                    sections[current] = mutableListOf()
                }
                continue
            }
            if (current != null && row.any { it.isNotBlank() }) {
                sections[current]?.add(row)
            }
        }
        return sections
    }

    private fun sectionMaps(rows: List<List<String>>?): List<Map<String, String>> {
        if (rows.isNullOrEmpty()) return emptyList()
        val header = rows.first().map { it.trim() }
        return rows.drop(1).mapNotNull { row ->
            if (row.all { it.isBlank() }) {
                null
            } else {
                val values = LinkedHashMap<String, String>()
                header.forEachIndexed { index, name ->
                    if (name.isNotBlank()) {
                        values[name] = row.getOrNull(index)?.trim().orEmpty()
                    }
                }
                values
            }
        }
    }

    private fun Map<String, String>.value(name: String): String? =
        entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun cleanAddress(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("GPS", ignoreCase = true)) return null
        return trimmed
    }

    private fun normalizeRouteId(value: String?): String? {
        var id = value?.trim().orEmpty()
        if (id.isEmpty()) return null
        id = baseName(id)
        if (id.startsWith("route-", ignoreCase = true)) {
            id = id.substring(6)
        }
        if (id.endsWith(".data", ignoreCase = true) || id.endsWith(".route", ignoreCase = true)) {
            id = id.substringBeforeLast('.')
        }
        return id.takeIf { it.isNotBlank() }
    }

    private fun baseName(path: String): String =
        path.substringAfterLast('/').substringAfterLast('\\')

    private fun readAll(input: InputStream): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private val FUELIO_DATE_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
    )
}

private object FuelioCsv {
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        val source = text.removePrefix("\uFEFF")
        var index = 0
        while (index < source.length) {
            val char = source[index]
            if (inQuotes) {
                if (char == '"') {
                    if (index + 1 < source.length && source[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(char)
                }
            } else {
                when (char) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(field.toString())
                        field.clear()
                    }

                    '\r' -> Unit
                    '\n' -> {
                        row.add(field.toString())
                        field.clear()
                        rows.add(row)
                        row = mutableListOf()
                    }

                    else -> field.append(char)
                }
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }
        return rows
    }
}
