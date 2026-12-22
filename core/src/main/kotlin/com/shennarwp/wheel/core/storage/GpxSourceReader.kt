package com.shennarwp.wheel.core.storage

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream

internal data class GpxSourceCandidate(
    val title: String,
    val parsed: ParsedGpx,
)

internal data class GpxSourceReadResult(
    val candidates: List<GpxSourceCandidate>,
    val errors: List<String>,
)

internal object GpxSourceReader {
    fun read(files: List<File>): GpxSourceReadResult {
        val candidates = mutableListOf<GpxSourceCandidate>()
        val errors = mutableListOf<String>()

        for (file in files) {
            if (!file.exists() || !file.isFile) {
                errors.add("${file.name}: file not found")
                continue
            }
            if (isZip(file)) {
                readZip(file, candidates, errors)
            } else {
                readSingleGpx(file, file.name, candidates, errors)
            }
        }
        return GpxSourceReadResult(candidates, errors)
    }

    private fun readZip(file: File, candidates: MutableList<GpxSourceCandidate>, errors: MutableList<String>) {
        try {
            ZipInputStream(BufferedInputStream(FileInputStream(file))).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val entryName = entry.name
                    if (entryName.startsWith("__MACOSX/") || !entryName.endsWith(".gpx", ignoreCase = true)) {
                        continue
                    }
                    val bytes = zip.readBytesLimited()
                    val displayName = baseFileName(entryName)
                    try {
                        val parsed = GpxCodec.parse(bytes)
                        val title = parsed.name?.takeIf { it.isNotBlank() } ?: displayName.removeSuffixIgnoreCase(".gpx")
                        candidates.add(GpxSourceCandidate(title = title, parsed = parsed))
                    } catch (error: Exception) {
                        errors.add("${file.name}:$entryName: ${error.message}")
                    }
                }
            }
        } catch (error: Exception) {
            errors.add("${file.name}: ${error.message}")
        }
    }

    private fun readSingleGpx(
        file: File,
        displayName: String,
        candidates: MutableList<GpxSourceCandidate>,
        errors: MutableList<String>,
    ) {
        try {
            val parsed = GpxCodec.parse(file.inputStream())
            val title = parsed.name?.takeIf { it.isNotBlank() } ?: displayName.removeSuffixIgnoreCase(".gpx")
            candidates.add(GpxSourceCandidate(title = title, parsed = parsed))
        } catch (error: Exception) {
            errors.add("$displayName: ${error.message}")
        }
    }

    private fun isZip(file: File): Boolean {
        if (file.name.endsWith(".zip", ignoreCase = true)) return true
        val header = ByteArray(4)
        val count = FileInputStream(file).use { it.read(header) }
        return count >= 4 &&
            header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() &&
            header[2] == 3.toByte() && header[3] == 4.toByte()
    }

    private fun ZipInputStream.readBytesLimited(): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val read = read(chunk)
            if (read < 0) break
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private fun baseFileName(path: String): String = path.substringAfterLast('/').substringAfterLast('\\')

    private fun String.removeSuffixIgnoreCase(suffix: String): String =
        if (endsWith(suffix, ignoreCase = true)) substring(0, length - suffix.length) else this
}
