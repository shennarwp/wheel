package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import kotlinx.serialization.Serializable

@Serializable
data class ManifestCounts(
    val trips: Int = 0,
    val vehicles: Int = 0,
)

@Serializable
data class Manifest(
    val schemaVersion: Int = WheelFormat.SCHEMA_VERSION,
    val appVersion: String = WheelFormat.APP_VERSION,
    val exportedAt: String = "",
    val counts: ManifestCounts = ManifestCounts(),
)

object ManifestCodec {
    fun encode(manifest: Manifest): String = wheelJson.encodeToString(Manifest.serializer(), manifest)

    fun decode(text: String): Manifest = try {
        wheelJson.decodeFromString(Manifest.serializer(), text)
    } catch (error: Exception) {
        throw WheelFormatException("Invalid manifest.json", error)
    }
}
