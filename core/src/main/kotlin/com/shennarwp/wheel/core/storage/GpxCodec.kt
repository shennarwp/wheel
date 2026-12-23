package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.filter.PointMath
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.TrackSegment
import com.shennarwp.wheel.core.model.Trip
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringReader
import java.util.Locale
import javax.xml.parsers.SAXParserFactory
import kotlin.math.roundToLong

data class ParsedGpx(
    val name: String?,
    val segments: List<TrackSegment>,
    /** Whether the points had to be left out because neither they nor the file say when they were recorded. */
    val lacksTimes: Boolean = false,
)

object GpxCodec {
    private const val NO_TIME = Long.MIN_VALUE

    fun write(trip: Trip): String = write(trip.segments, trip.title, trip.startUtcMs)

    fun write(
        segments: List<TrackSegment>,
        title: String = "",
        startUtcMs: Long? = null,
        creator: String = "Wheel",
    ): String {
        val builder = StringBuilder()
        builder.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        builder.append("<gpx version=\"1.1\" creator=\"").append(escapeXml(creator)).append('"')
        builder.append(" xmlns=\"http://www.topografix.com/GPX/1/1\"")
        builder.append(" xmlns:wheel=\"").append(escapeXml(WheelFormat.GPX_EXTENSION_NAMESPACE)).append("\">\n")
        builder.append("  <metadata>\n")
        if (title.isNotBlank()) {
            builder.append("    <name>").append(escapeXml(title)).append("</name>\n")
        }
        if (startUtcMs != null) {
            builder.append("    <time>").append(TimeFormat.formatUtc(startUtcMs)).append("</time>\n")
        }
        builder.append("  </metadata>\n")
        builder.append("  <trk>\n")
        if (title.isNotBlank()) {
            builder.append("    <name>").append(escapeXml(title)).append("</name>\n")
        }
        for (segment in segments) {
            builder.append("    <trkseg>\n")
            for (point in segment.points) {
                appendPoint(builder, point)
            }
            builder.append("    </trkseg>\n")
        }
        builder.append("  </trk>\n")
        builder.append("</gpx>\n")
        return builder.toString()
    }

    fun parse(xml: String): ParsedGpx = parse(InputSource(StringReader(xml)))

    fun parse(stream: InputStream): ParsedGpx = parse(InputSource(stream))

    fun parse(bytes: ByteArray): ParsedGpx = parse(InputSource(ByteArrayInputStream(bytes)))

    private fun parse(source: InputSource): ParsedGpx {
        val handler = GpxSaxHandler()
        try {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = true
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: Exception) {
            }
            try {
                factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
            } catch (_: Exception) {
            }
            try {
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            } catch (_: Exception) {
            }
            try {
                factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
            } catch (_: Exception) {
            }
            val reader = factory.newSAXParser().xmlReader
            reader.contentHandler = handler
            reader.entityResolver = org.xml.sax.EntityResolver { _, _ ->
                InputSource(StringReader(""))
            }
            reader.parse(source)
        } catch (error: Exception) {
            throw WheelFormatException("Invalid GPX XML", error)
        }
        val result = handler.result() ?: throw WheelFormatException("Root element is not <gpx>")
        return result
    }

    private class GpxSaxHandler : DefaultHandler() {
        private var rootSeen = false
        private var rootValid = false
        private var inMetadata = false
        private var inTrack = false
        private var currentSegment: MutableList<TrackPoint>? = null
        private var metadataName: String? = null
        private var trackName: String? = null
        private var fileTime: Long? = null
        private val segments = mutableListOf<TrackSegment>()
        private val text = StringBuilder()

        private var inPoint = false
        private var inExtensions = false
        private var extensionDepth = 0
        private var lat: Double? = null
        private var lon: Double? = null
        private var ele: Double? = null
        private var time: Long? = null
        private var speed: Float? = null
        private var bearing: Float? = null
        private var accuracy: Float? = null
        private var speedAccuracy: Float? = null

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            val name = elementName(localName, qName)
            if (!rootSeen) {
                rootSeen = true
                rootValid = name == "gpx"
            }
            text.setLength(0)
            when (name) {
                "metadata" -> inMetadata = true
                "trk" -> inTrack = true
                "trkseg" -> currentSegment = mutableListOf()
                "trkpt" -> {
                    inPoint = true
                    lat = pointAttribute(attributes, "lat")
                    lon = pointAttribute(attributes, "lon")
                    ele = null
                    time = null
                    speed = null
                    bearing = null
                    accuracy = null
                    speedAccuracy = null
                    inExtensions = false
                    extensionDepth = 0
                }
                "extensions" -> {
                    if (inPoint) {
                        extensionDepth++
                        inExtensions = true
                    }
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val name = elementName(localName, qName)
            val value = text.toString().trim()
            when (name) {
                "ele" -> if (inPoint && !inExtensions) {
                    ele = value.toDoubleOrNull()
                }
                "time" -> if (inPoint) {
                    if (!inExtensions) time = TimeFormat.parseUtcOrNull(value)
                } else if (fileTime == null) {
                    fileTime = TimeFormat.parseUtcOrNull(value)
                }
                "extensions" -> if (inPoint) {
                    extensionDepth--
                    if (extensionDepth <= 0) {
                        extensionDepth = 0
                        inExtensions = false
                    }
                }
                "speed", "course", "bearing", "heading", "accuracy", "hacc", "speedaccuracy", "speedaccuracymps" -> {
                    if (inPoint && inExtensions) {
                        val key = name.lowercase(Locale.ROOT)
                        when (key) {
                            "speed" -> if (speed == null) speed = value.toFloatOrNull()?.takeIf { it >= 0f }
                            "course", "bearing", "heading" -> if (bearing == null) bearing = value.toFloatOrNull()
                            "accuracy", "hacc" -> if (accuracy == null) {
                                accuracy = value.toFloatOrNull()?.takeIf { it >= 0f }
                            }
                            "speedaccuracy", "speedaccuracymps" -> if (speedAccuracy == null) {
                                speedAccuracy = value.toFloatOrNull()
                            }
                        }
                    }
                }
                "name" -> if (!inPoint) {
                    if (inMetadata) {
                        if (metadataName == null) metadataName = value.takeIf { it.isNotBlank() }
                    } else if (inTrack && currentSegment == null) {
                        if (trackName == null) trackName = value.takeIf { it.isNotBlank() }
                    }
                }
                "trkpt" -> {
                    if (inPoint) {
                        val pointLat = lat
                        val pointLon = lon
                        if (pointLat != null && pointLon != null &&
                            !pointLat.isNaN() && !pointLon.isNaN() &&
                            pointLat in -90.0..90.0 && pointLon in -180.0..180.0
                        ) {
                            currentSegment?.add(
                                TrackPoint(
                                    timestampMs = time ?: NO_TIME,
                                    lat = pointLat,
                                    lng = pointLon,
                                    eleMeters = ele,
                                    speedMetersPerSecond = speed,
                                    bearingDegrees = bearing,
                                    accuracyMeters = accuracy,
                                    speedAccuracyMps = speedAccuracy,
                                    provider = null,
                                    isMock = false,
                                ),
                            )
                        }
                    }
                    inPoint = false
                    inExtensions = false
                    extensionDepth = 0
                }
                "trkseg" -> {
                    currentSegment?.let { if (it.isNotEmpty()) segments.add(TrackSegment(it)) }
                    currentSegment = null
                }
                "trk" -> {
                    inTrack = false
                    currentSegment = null
                }
                "metadata" -> inMetadata = false
            }
            text.setLength(0)
        }

        fun result(): ParsedGpx? {
            if (!rootValid) return null
            val name = (trackName ?: metadataName)?.takeIf { it.isNotBlank() }
            val points = segments.flatMap { it.points }
            val start = fileTime
            return when {
                points.isEmpty() -> ParsedGpx(name, emptyList())
                points.any { it.timestampMs != NO_TIME } -> ParsedGpx(
                    name,
                    segments.map { segment -> TrackSegment(segment.points.filter { it.timestampMs != NO_TIME }) }
                        .filter { it.points.isNotEmpty() },
                )
                start != null && points.any { it.speedMetersPerSecond != null } -> ParsedGpx(name, timesFromSpeeds(segments, start))
                else -> ParsedGpx(name, emptyList(), lacksTimes = true)
            }
        }

        private fun elementName(localName: String?, qName: String?): String =
            localName?.takeIf { it.isNotEmpty() } ?: qName?.substringAfter(':').orEmpty()

        private fun pointAttribute(attributes: Attributes?, name: String): Double? =
            attributes?.getValue(name)?.trim()?.toDoubleOrNull()
    }

    /**
     * Some apps only write when a trip started and the speed at each point. The way to the next point at that speed
     * then gives the time between them, in whole seconds because such noisy speeds don't allow more.
     */
    private fun timesFromSpeeds(segments: List<TrackSegment>, startMs: Long): List<TrackSegment> {
        var previous: TrackPoint? = null
        return segments.map { segment ->
            TrackSegment(
                segment.points.map { point ->
                    val timeMs = previous?.let { it.timestampMs + secondsBetween(it, point) * 1_000 } ?: startMs
                    point.copy(timestampMs = timeMs).also { previous = it }
                },
            )
        }
    }

    private fun secondsBetween(from: TrackPoint, to: TrackPoint): Long {
        // Close to standstill, the speed says little about the time.
        val speed = maxOf(from.speedMetersPerSecond ?: 0f, to.speedMetersPerSecond ?: 0f, 1f)
        return (PointMath.distanceMeters(from, to) / speed).roundToLong().coerceAtLeast(1)
    }

    private fun appendPoint(builder: StringBuilder, point: TrackPoint) {
        builder.append("      <trkpt lat=\"")
            .append(format(point.lat, 7))
            .append("\" lon=\"")
            .append(format(point.lng, 7))
            .append("\">\n")
        point.eleMeters?.let {
            builder.append("        <ele>").append(format(it, 2)).append("</ele>\n")
        }
        builder.append("        <time>").append(TimeFormat.formatUtc(point.timestampMs)).append("</time>\n")
        val speed = point.speedMetersPerSecond?.takeIf { it >= 0f }
        val course = point.bearingDegrees
        val accuracy = point.accuracyMeters?.takeIf { it >= 0f }
        if (speed != null || course != null || accuracy != null) {
            builder.append("        <extensions>\n")
            speed?.let { builder.append("          <wheel:speed>").append(format(it, 3)).append("</wheel:speed>\n") }
            course?.let { builder.append("          <wheel:course>").append(format(it, 1)).append("</wheel:course>\n") }
            accuracy?.let { builder.append("          <wheel:accuracy>").append(format(it, 2)).append("</wheel:accuracy>\n") }
            builder.append("        </extensions>\n")
        }
        builder.append("      </trkpt>\n")
    }

    private fun format(value: Double, decimals: Int): String =
        String.format(Locale.ROOT, "%.${decimals}f", value)

    private fun format(value: Float, decimals: Int): String =
        String.format(Locale.ROOT, "%.${decimals}f", value)

    private fun escapeXml(value: String): String = buildString(value.length) {
        for (char in value) {
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(char)
            }
        }
    }
}
