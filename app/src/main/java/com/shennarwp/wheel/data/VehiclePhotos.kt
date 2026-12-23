package com.shennarwp.wheel.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.shennarwp.wheel.core.photo.PhotoCrop
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

object VehiclePhotos {
    private const val MAX_EDGE = 1600

    /** Large enough to stay sharp when only a part is kept. */
    private const val MAX_SOURCE_EDGE = 2400

    /** Reads a picked or captured image, turns it upright and keeps it in [target] to be cropped. */
    fun readSource(context: Context, uri: Uri, target: File) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Cannot open the photo")
        val decoded = decode(bytes, MAX_SOURCE_EDGE) ?: throw IOException("This file is not a supported image")
        val degrees = when (
            ExifInterface(bytes.inputStream())
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = (MAX_SOURCE_EDGE.toFloat() / max(decoded.width, decoded.height)).coerceAtMost(1f)
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(degrees)
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        target.writeBytes(upright.toJpeg(95))
    }

    /** The image kept by [readSource]. */
    fun decodeSource(source: File): Bitmap =
        decode(source, MAX_SOURCE_EDGE) ?: throw IOException("This file is not a supported image")

    /** Cuts out the chosen part and shrinks it to a JPEG worth storing. */
    fun crop(photo: Bitmap, crop: PhotoCrop): ByteArray {
        val left = crop.left.roundToInt().coerceIn(0, photo.width - 1)
        val top = crop.top.roundToInt().coerceIn(0, photo.height - 1)
        val width = crop.width.roundToInt().coerceIn(1, photo.width - left)
        val height = crop.height.roundToInt().coerceIn(1, photo.height - top)
        val scale = (MAX_EDGE.toFloat() / width).coerceAtMost(1f)
        val matrix = Matrix().apply { postScale(scale, scale) }
        return Bitmap.createBitmap(photo, left, top, width, height, matrix, true).toJpeg(88)
    }

    private fun Bitmap.toJpeg(quality: Int): ByteArray =
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    fun decode(file: File, maxEdge: Int): Bitmap? = decode(file.readBytes(), maxEdge)

    /** Decodes to at least [maxEdge] pixels on the long side, where the image has that many. */
    fun decode(bytes: ByteArray, maxEdge: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (max(options.outWidth, options.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }
}
