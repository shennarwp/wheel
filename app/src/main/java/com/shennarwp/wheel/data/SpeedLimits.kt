package com.shennarwp.wheel.data

import android.util.Log
import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.overspeed.LiveSpeedLimit
import com.shennarwp.wheel.core.overspeed.OverspeedAnalyzer
import com.shennarwp.wheel.core.overspeed.RoadSpeedIndex
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The speed limits of German roads, which the user can download once. */
class SpeedLimits(rootDir: File) {
    private val file = File(rootDir, "maxspeed/wheel_maxspeed_de.idx.gz")
    private val mutex = Mutex()
    private var cachedIndex: RoadSpeedIndex? = null
    private var indexLoaded = false

    fun isDownloaded(): Boolean = file.exists() && file.length() > 0L

    fun sizeBytes(): Long = if (file.exists()) file.length() else 0L

    private suspend fun index(): RoadSpeedIndex? {
        if (!isDownloaded()) return null
        return mutex.withLock {
            if (!indexLoaded) {
                cachedIndex = withContext(Dispatchers.IO) {
                    runCatching { RoadSpeedIndex.load(file) }
                        .onFailure { Log.w(TAG, "Could not load offline maxspeed index", it) }
                        .getOrNull()
                }
                indexLoaded = true
            }
            cachedIndex
        }
    }

    /** The speed limits for a drive, or null without downloaded data. */
    suspend fun live(): LiveSpeedLimit? = index()?.let(::LiveSpeedLimit)

    private suspend fun invalidateIndexCache() {
        mutex.withLock {
            cachedIndex = null
            indexLoaded = false
        }
    }

    suspend fun download(onProgress: (Float?) -> Unit = {}): Long = withContext(Dispatchers.IO) {
        val directory = file.parentFile ?: throw IOException("Invalid maxspeed directory")
        directory.mkdirs()
        val tempFile = File(directory, "${file.name}.part")
        tempFile.delete()
        val digest = MessageDigest.getInstance("SHA-256")

        var redirects = 0
        var currentUrl = URL
        var connection: HttpURLConnection? = null
        while (connection == null) {
            if (redirects++ >= 6) throw IOException("Too many redirects while downloading maxspeed data")
            val candidate = URI(currentUrl).toURL().openConnection() as HttpURLConnection
            candidate.instanceFollowRedirects = false
            candidate.connectTimeout = 20_000
            candidate.readTimeout = 60_000
            candidate.setRequestProperty("Accept", "application/octet-stream")
            candidate.setRequestProperty("User-Agent", "Wheel-Android")
            val status = candidate.responseCode
            if (status in 300..399) {
                val location = candidate.getHeaderField("Location")
                candidate.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Maxspeed download redirect missing Location header")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
            } else {
                if (status !in 200..299) {
                    candidate.disconnect()
                    throw IOException("Maxspeed download failed: HTTP $status")
                }
                connection = candidate
            }
        }

        try {
            val activeConnection = connection
            val totalBytes = activeConnection.contentLengthLong
            activeConnection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReported = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 256 * 1024 ||
                            (totalBytes > 0 && downloaded >= totalBytes)
                        ) {
                            lastReported = downloaded
                            onProgress(
                                if (totalBytes > 0) {
                                    (downloaded.toDouble() / totalBytes).toFloat()
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    if (totalBytes > 0 && downloaded != totalBytes) {
                        throw IOException("Incomplete maxspeed download ($downloaded of $totalBytes bytes)")
                    }
                }
            }
        } catch (error: Exception) {
            tempFile.delete()
            throw error
        } finally {
            connection.disconnect()
        }

        val actualHash = digest.digest().joinToString("") { byte ->
            String.format(Locale.ROOT, "%02x", byte)
        }
        if (!actualHash.equals(SHA256, ignoreCase = true)) {
            tempFile.delete()
            throw IOException("Maxspeed data checksum mismatch (got $actualHash)")
        }
        try {
            Files.move(
                tempFile.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        invalidateIndexCache()
        onProgress(1f)
        file.length()
    }

    suspend fun delete() = withContext(Dispatchers.IO) {
        file.delete()
        file.parentFile?.let { dir ->
            File(dir, "${file.name}.part").delete()
        }
        invalidateIndexCache()
    }

    /** Adds to [trip] where it was too fast, if that isn't known yet and there is data. */
    suspend fun analyze(trip: Trip): Trip {
        if (trip.segments.isEmpty() || trip.overspeed != null) return trip
        val index = index() ?: return trip
        return withContext(Dispatchers.Default) {
            trip.copy(overspeed = OverspeedAnalyzer.analyze(trip.segments, index))
        }
    }

    private companion object {
        const val TAG = "SpeedLimits"
        const val URL = "https://github.com/shennarwp/wheel/releases/download/maxspeed-de-v1/wheel_maxspeed_de.idx.gz"
        const val SHA256 = "e9d2b557a28924aa91ff0072f3b7fd7017d7115b3964be751399950c99ef7707"
    }
}
