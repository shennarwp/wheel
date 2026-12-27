package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.core.model.TrackPoint
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.TripAnomalies
import com.shennarwp.wheel.core.model.TripGap
import com.shennarwp.wheel.core.model.TripOverspeed
import com.shennarwp.wheel.core.model.TripStats
import com.shennarwp.wheel.core.model.TripWeather
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

@Serializable
private data class GapDto(
    val fromUtc: String,
    val toUtc: String,
    val distM: Double,
)

@Serializable
private data class AnomaliesDto(
    val droppedOutliers: Int = 0,
    val gaps: List<GapDto> = emptyList(),
    @SerialName("maxImpliedRejected")
    val maxImpliedRejectedKmh: Double? = null,
    val mockRejected: Int = 0,
)

@Serializable
private data class TripSidecarDto(
    val schemaVersion: Int = WheelFormat.SCHEMA_VERSION,
    val id: String,
    val title: String = "",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val vehicleId: String? = null,
    val triggerSource: TriggerSource = TriggerSource.MANUAL,
    val startUtc: String,
    val startUtcOffsetMinutes: Int = 0,
    val endUtc: String? = null,
    val startAddress: String? = null,
    val endAddress: String? = null,
    val etaSeconds: Int? = null,
    val etaSource: String? = null,
    val countries: List<String> = emptyList(),
    val stats: TripStats? = null,
    val anomalies: AnomaliesDto = AnomaliesDto(),
    val overspeed: TripOverspeed? = null,
    val rawPoints: List<TrackPoint>? = null,
    val trackHash: String? = null,
    val starred: Boolean = false,
    val weather: TripWeather? = null,
)

object SidecarCodec {
    fun encode(trip: Trip): String {
        val dto = TripSidecarDto(
            schemaVersion = trip.schemaVersion,
            id = trip.id,
            title = trip.title,
            notes = trip.notes,
            tags = trip.tags,
            vehicleId = trip.vehicleId,
            triggerSource = trip.triggerSource,
            startUtc = TimeFormat.formatUtc(trip.startUtcMs),
            startUtcOffsetMinutes = trip.startUtcOffsetMinutes,
            endUtc = TimeFormat.formatUtc(trip.endUtcMs),
            startAddress = trip.startAddress,
            endAddress = trip.endAddress,
            etaSeconds = trip.etaSeconds,
            etaSource = trip.etaSource,
            countries = trip.countries,
            stats = trip.stats,
            anomalies = AnomaliesDto(
                droppedOutliers = trip.anomalies.droppedOutliers,
                gaps = trip.anomalies.gaps.map {
                    GapDto(
                        fromUtc = TimeFormat.formatUtc(it.fromUtcMs),
                        toUtc = TimeFormat.formatUtc(it.toUtcMs),
                        distM = it.distM,
                    )
                },
                maxImpliedRejectedKmh = trip.anomalies.maxImpliedRejectedKmh,
                mockRejected = trip.anomalies.mockRejected,
            ),
            overspeed = trip.overspeed,
            rawPoints = trip.rawPoints,
            trackHash = trip.trackHash,
            starred = trip.isStarred,
            weather = trip.weather,
        )
        return wheelJson.encodeToString(dto)
    }

    fun decode(json: String): Trip {
        val dto = try {
            wheelJson.decodeFromString<TripSidecarDto>(json)
        } catch (error: Exception) {
            throw WheelFormatException("Invalid trip sidecar JSON", error)
        }
        if (dto.schemaVersion > WheelFormat.SCHEMA_VERSION) {
            throw WheelFormatException(
                "Unsupported sidecar schemaVersion ${dto.schemaVersion} (supported ${WheelFormat.SCHEMA_VERSION})",
            )
        }
        if (dto.schemaVersion < 1) {
            throw WheelFormatException("Invalid sidecar schemaVersion ${dto.schemaVersion}")
        }
        return Trip(
            id = dto.id,
            title = dto.title,
            notes = dto.notes,
            tags = dto.tags,
            vehicleId = dto.vehicleId,
            triggerSource = dto.triggerSource,
            startUtcMs = TimeFormat.parseUtc(dto.startUtc),
            startUtcOffsetMinutes = dto.startUtcOffsetMinutes,
            segments = emptyList(),
            startAddress = dto.startAddress,
            endAddress = dto.endAddress,
            etaSeconds = dto.etaSeconds,
            etaSource = dto.etaSource,
            countries = dto.countries,
            stats = dto.stats,
            anomalies = TripAnomalies(
                droppedOutliers = dto.anomalies.droppedOutliers,
                gaps = dto.anomalies.gaps.map {
                    TripGap(
                        fromUtcMs = TimeFormat.parseUtc(it.fromUtc),
                        toUtcMs = TimeFormat.parseUtc(it.toUtc),
                        distM = it.distM,
                    )
                },
                maxImpliedRejectedKmh = dto.anomalies.maxImpliedRejectedKmh,
                mockRejected = dto.anomalies.mockRejected,
            ),
            overspeed = dto.overspeed,
            rawPoints = dto.rawPoints,
            trackHash = dto.trackHash,
            schemaVersion = dto.schemaVersion,
            isStarred = dto.starred,
            weather = dto.weather,
        )
    }
}
