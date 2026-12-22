package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.WheelFormat
import com.shennarwp.wheel.core.model.ActiveRecording
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class RecordingCheckpointStore(rootDir: File) {
    private val file = File(rootDir, "recording/active.json")

    fun load(): ActiveRecording? {
        if (!file.exists()) return null
        val recording = try {
            wheelJson.decodeFromString<ActiveRecording>(file.readText(Charsets.UTF_8))
        } catch (error: Exception) {
            throw WheelFormatException("Invalid recording checkpoint", error)
        }
        if (recording.schemaVersion > WheelFormat.SCHEMA_VERSION) {
            throw WheelFormatException(
                "Unsupported recording checkpoint schemaVersion ${recording.schemaVersion} " +
                    "(supported ${WheelFormat.SCHEMA_VERSION})",
            )
        }
        if (recording.schemaVersion < 1) {
            throw WheelFormatException("Invalid recording checkpoint schemaVersion ${recording.schemaVersion}")
        }
        return recording
    }

    fun save(recording: ActiveRecording) {
        val bytes = wheelJson.encodeToString(recording).toByteArray(Charsets.UTF_8)
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeBytes(bytes)
        try {
            Files.move(
                temp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    fun clear() {
        file.delete()
    }
}
