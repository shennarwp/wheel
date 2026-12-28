package com.shennarwp.wheel.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Files in the cache that other apps may open through a temporary content link. */
object SharedFiles {
    private fun directory(context: Context) = File(context.cacheDir, "shared").apply { mkdirs() }

    private fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun cameraUri(context: Context): Uri = uriFor(context, File(directory(context), "camera.jpg"))

    fun shareGpx(context: Context, fileName: String, gpx: String) = share(context, fileName, "application/gpx+xml") { it.writeText(gpx) }

    fun sharePicture(context: Context, fileName: String, picture: Bitmap) = share(context, fileName, "image/png") { file ->
        file.outputStream().use { check(picture.compress(Bitmap.CompressFormat.PNG, 100, it)) { "the picture could not be written" } }
    }

    private fun share(context: Context, fileName: String, type: String, write: (File) -> Unit) {
        val ending = fileName.substringAfterLast('.')
        directory(context).listFiles { file -> file.extension == ending }?.forEach { it.delete() }
        val file = File(directory(context), fileName).also(write)
        val uri = uriFor(context, file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(type)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(fileName, uri)
        context.startActivity(Intent.createChooser(send, null))
    }
}
