package com.shennarwp.wheel.core.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The photos of the vehicles, which are files in [dir]. */
internal class VehiclePhotos(private val dir: File) {
    /** The stored JPEG of a vehicle, or null when it has none. */
    fun of(vehicleId: String): File? = file(vehicleId)?.takeIf { it.isFile }

    private fun file(vehicleId: String): File? =
        if (isSafeId(vehicleId)) File(dir, "$vehicleId.jpg") else null

    /** Writes next to the target first, so an interrupted write never leaves half a photo. */
    private fun write(file: File, jpeg: ByteArray) {
        dir.mkdirs()
        val temp = File(dir, "${file.name}.tmp")
        temp.writeBytes(jpeg)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun writeAll(photos: Map<String, ByteArray>) {
        photos.forEach { (vehicleId, jpeg) -> file(vehicleId)?.let { write(it, jpeg) } }
    }

    fun save(vehicleId: String, jpeg: ByteArray) {
        val file = file(vehicleId) ?: throw WheelFormatException("Invalid vehicle id: $vehicleId")
        write(file, jpeg)
    }

    fun delete(vehicleId: String) {
        file(vehicleId)?.delete()
    }

    fun deleteAllBut(vehicleIds: Set<String>) {
        dir.listFiles()?.filter { it.nameWithoutExtension !in vehicleIds }?.forEach { it.delete() }
    }
}
