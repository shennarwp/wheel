package com.shennarwp.wheel.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

object SafFiles {
    private val counter = AtomicLong(0)

    fun copyToTempFile(context: Context, uri: Uri, tempRoot: File): File {
        val originalName = displayName(context, uri)
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.takeIf { it.isNotBlank() }
            ?: "import.bin"
        val itemDir = File(tempRoot, "item-${counter.incrementAndGet()}").apply { mkdirs() }
        val target = File(itemDir, originalName)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Cannot open selected file: $originalName")
        input.use { source ->
            target.outputStream().use { sink -> source.copyTo(sink) }
        }
        return target
    }

    fun writeFileToUri(context: Context, uri: Uri, file: File) {
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Cannot open destination file")
        output.use { sink ->
            file.inputStream().use { source -> source.copyTo(sink) }
        }
    }

    /** Replaces what is in the file at [uri], also if that was longer. */
    fun overwrite(context: Context, uri: Uri, file: File) {
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Cannot open destination file")
        output.use { sink ->
            file.inputStream().use { source -> source.copyTo(sink) }
        }
    }

    fun writeTextToUri(context: Context, uri: Uri, text: String) {
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Cannot open destination file")
        output.use { sink -> sink.write(text.toByteArray(Charsets.UTF_8)) }
    }

    fun displayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}
