package com.shennarwp.wheel.core.model

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.filter.GpsFilterConfig
import kotlinx.serialization.Serializable

@Serializable
enum class GpsSensitivity {
    NORMAL,
    STRICT,
}

/** Look of the app, named after the Mercedes models whose instrument clusters it follows. */
@Serializable
enum class ClusterDesign {
    W201,
    W204,
}

@Serializable
enum class MapProvider {
    GOOGLE,
}

@Serializable
data class TriggerSettings(
    val carBluetoothEnabled: Boolean = false,
    val carBluetoothDeviceIds: List<String> = emptyList(),
    val androidAutoEnabled: Boolean = false,
    val autoStopDelaySeconds: Int = 30,
    val stationaryStopSeconds: Int? = null,
    val discardWindowSeconds: Int = 30,
)

@Serializable
data class GpsFilterSettings(
    val sensitivity: GpsSensitivity = GpsSensitivity.NORMAL,
    val accMaxMeters: Double = 50.0,
    val maxSpeedKmh: Double = 250.0,
    val gapSeconds: Double = 20.0,
    val corroborationK: Int = 3,
    val rejectMock: Boolean = true,
) {
    fun toConfig(): GpsFilterConfig = GpsFilterConfig(
        accMaxMeters = accMaxMeters,
        maxSpeedKmh = maxSpeedKmh,
        gapSeconds = gapSeconds,
        corroborationK = corroborationK,
        rejectMock = rejectMock,
    )

    fun withSensitivity(value: GpsSensitivity): GpsFilterSettings = when (value) {
        GpsSensitivity.NORMAL -> copy(
            sensitivity = GpsSensitivity.NORMAL,
            accMaxMeters = 50.0,
            maxSpeedKmh = 250.0,
            gapSeconds = 20.0,
            corroborationK = 3,
            rejectMock = true,
        )

        GpsSensitivity.STRICT -> copy(
            sensitivity = GpsSensitivity.STRICT,
            accMaxMeters = 25.0,
            maxSpeedKmh = 250.0,
            gapSeconds = 20.0,
            corroborationK = 4,
            rejectMock = true,
        )
    }

    companion object {
        val NORMAL = GpsFilterSettings()
        val STRICT = GpsFilterSettings().withSensitivity(GpsSensitivity.STRICT)
    }
}

@Serializable
data class AppSettings(
    val schemaVersion: Int = WheelFormat.SCHEMA_VERSION,
    val speedThresholds: SpeedThresholds = SpeedThresholds(),
    val triggers: TriggerSettings = TriggerSettings(),
    val defaultVehicleId: String? = null,
    val mapProvider: MapProvider = MapProvider.GOOGLE,
    val gpsFilter: GpsFilterSettings = GpsFilterSettings.NORMAL,
    val design: ClusterDesign = ClusterDesign.W201,
    /** Dims the recording page and lights its dials after sunset. */
    val nightDimming: Boolean = true,
    /** Whether the suggestion on Home to download speed limits was closed. */
    val speedLimitHintClosed: Boolean = false,
)
