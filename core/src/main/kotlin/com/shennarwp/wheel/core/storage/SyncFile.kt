package com.shennarwp.wheel.core.storage

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** The backup that the main phone leaves in a folder for the other devices. */
class SyncFile private constructor(private val zip: ZipFile) : Closeable {
    fun bytes(name: String): ByteArray? = try {
        zip.getEntry(name)?.let { entry -> zip.getInputStream(entry).use { it.readBytes() } }
    } catch (error: IOException) {
        throw WheelFormatException(UNFINISHED, error)
    }

    fun text(name: String): String? = bytes(name)?.toString(Charsets.UTF_8)

    /** The checksums of each trip by its id, which are known without reading the trips. */
    internal fun tripMarks(): Map<String, String> {
        val checksums = checksums()
        return checksums.keys.mapNotNull { TripPattern.matchEntire(it)?.groupValues?.get(1) }
            .associateWith { "${checksums["trips/$it.json"]}-${checksums["trips/$it.gpx"]}" }
    }

    /** Changes with the content of the file, but not with the time at which it was made. */
    fun fingerprint(): String = checksums().filterKeys { it != "manifest.json" }.toSortedMap().toString().let {
        "${it.length}-${it.fold(0L) { hash, char -> hash * 31 + char.code }}"
    }

    private fun checksums(): Map<String, String> = zip.entries().asSequence().associate { it.name to "${it.crc}/${it.size}" }

    override fun close() = zip.close()

    companion object {
        const val NAME = "wheel-sync.zip"
        private const val UNFINISHED = "The file is not complete yet"
        private val TripPattern = Regex("""trips/([^/]+)\.json""")

        /** The list of contents is at the end of a ZIP, so a file that is only half there can't be opened. */
        fun open(file: File): SyncFile = try {
            SyncFile(ZipFile(file))
        } catch (error: IOException) {
            throw WheelFormatException(UNFINISHED, error)
        }
    }
}
