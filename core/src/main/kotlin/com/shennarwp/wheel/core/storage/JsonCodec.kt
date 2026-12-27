package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.AppSettings
import com.shennarwp.wheel.core.model.Fueling
import com.shennarwp.wheel.core.model.Vehicle
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val wheelJson: Json = Json {
    prettyPrint = true
    encodeDefaults = true
    ignoreUnknownKeys = true
}

object JsonCodec {
    fun encodeVehicles(vehicles: List<Vehicle>): String = wheelJson.encodeToString(vehicles)

    fun decodeVehicles(text: String): List<Vehicle> = try {
        wheelJson.decodeFromString(text)
    } catch (error: Exception) {
        throw WheelFormatException("Invalid vehicles.json", error)
    }

    fun encodeFuelings(fuelings: List<Fueling>): String = wheelJson.encodeToString(fuelings)

    fun decodeFuelings(text: String): List<Fueling> = try {
        wheelJson.decodeFromString(text)
    } catch (error: Exception) {
        throw WheelFormatException("Invalid fuelings.json", error)
    }

    fun encodeSettings(settings: AppSettings): String = wheelJson.encodeToString(settings)

    fun decodeSettings(text: String): AppSettings = try {
        wheelJson.decodeFromString(text)
    } catch (error: Exception) {
        throw WheelFormatException("Invalid settings.json", error)
    }
}
