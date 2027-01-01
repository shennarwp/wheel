package com.shennarwp.wheel.core.model

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.filter.GpsFilterConfig
import kotlinx.serialization.Serializable

@Serializable
enum class GpsSensitivity {
    NORMAL,
    STRICT,
}

/** Look of the app: the instrument clusters of five Mercedes models and a Mini, a flat modern look in two palettes, or that of the apps on a Samsung phone. */
@Serializable
enum class ClusterDesign {
    W201,
    W204,
    W206,
    W212,
    W220,
    R50,
    LIGHT_BLUE,
    DARK_GREEN,
    ONE_UI_DARK,
}

@Serializable
enum class MapProvider {
    GOOGLE,
}

/** What is known about a linked Bluetooth device. Its trips go to [vehicleId], or to the default vehicle. */
@Serializable
data class LinkedCar(
    val name: String? = null,
    val vehicleId: String? = null,
)

@Serializable
data class TriggerSettings(
    val carBluetoothEnabled: Boolean = false,
    val carBluetoothDeviceIds: List<String> = emptyList(),
    val androidAutoEnabled: Boolean = false,
    val autoStopDelaySeconds: Int = 30,
    val stationaryStopSeconds: Int? = null,
    val discardWindowSeconds: Int = 30,
    /** Details by the addresses in [carBluetoothDeviceIds]. Older versions stored only the addresses. */
    val carBluetoothCars: Map<String, LinkedCar> = emptyMap(),
) {
    fun isLinked(address: String): Boolean = carBluetoothDeviceIds.any { it.equals(address, ignoreCase = true) }

    fun car(address: String): LinkedCar =
        carBluetoothCars.entries.firstOrNull { it.key.equals(address, ignoreCase = true) }?.value ?: LinkedCar()

    fun withCar(address: String, car: LinkedCar): TriggerSettings = copy(
        carBluetoothDeviceIds = if (isLinked(address)) carBluetoothDeviceIds else carBluetoothDeviceIds + address,
        carBluetoothCars = carBluetoothCars.filterKeys { !it.equals(address, ignoreCase = true) } + (address to car),
    )

    fun withoutCar(address: String): TriggerSettings = copy(
        carBluetoothDeviceIds = carBluetoothDeviceIds.filterNot { it.equals(address, ignoreCase = true) },
        carBluetoothCars = carBluetoothCars.filterKeys { !it.equals(address, ignoreCase = true) },
    )

    /** Unlinks a deleted vehicle from its Bluetooth devices, which then use the default vehicle. */
    fun withoutVehicle(vehicleId: String): TriggerSettings = copy(
        carBluetoothCars = carBluetoothCars.mapValues { (_, car) -> if (car.vehicleId == vehicleId) car.copy(vehicleId = null) else car },
    )
}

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
    /** Dims the recording page and lights its dials after sunset. The W212 and R50 designs light the dials of all pages. */
    val nightDimming: Boolean = true,
    /** Draws without glow, soft shadows and moving needles. */
    val simpleGraphics: Boolean = false,
    /** Whether the app icon on the home screen changes with the [design]. */
    val iconFollowsDesign: Boolean = false,
    /** What the middle of the overview widget shows. */
    val widgetHighlight: WidgetHighlight = WidgetHighlight.DEFAULT,
    /** Whether a notification sums up each month. */
    val monthlySummary: Boolean = true,
    /** Whether a notification tells about milestones, such as every 100 trips. */
    val milestones: Boolean = true,
    /** Whether the suggestion on Home to download speed limits was closed. */
    val speedLimitHintClosed: Boolean = false,
    val places: List<NamedPlace> = emptyList(),
    /** Whether the weather of trips is looked up. */
    val weather: Boolean = false,
    val fuelSearch: FuelSearch = FuelSearch(),
) {
    /** The vehicle for a new trip while the Bluetooth devices with these addresses are connected. */
    fun vehicleFor(connectedDevices: Set<String>): String? =
        connectedDevices.firstNotNullOfOrNull { triggers.car(it).vehicleId } ?: defaultVehicleId
}
