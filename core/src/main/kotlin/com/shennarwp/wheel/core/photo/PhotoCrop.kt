package com.shennarwp.wheel.core.photo

import kotlin.math.min

/**
 * The part of a photo to keep, always [ASPECT_RATIO] wide. At a [zoom] of 1 it is as large as the photo allows.
 * [centerX] and [centerY] are shares of the photo's size, and never let the part leave the photo.
 */
class PhotoCrop private constructor(
    val photoWidth: Int,
    val photoHeight: Int,
    val zoom: Float,
    val centerX: Float,
    val centerY: Float,
) {
    /** All in pixels of the photo. */
    val width: Float get() = fullWidth(photoWidth, photoHeight) / zoom
    val height: Float get() = width / ASPECT_RATIO
    val left: Float get() = centerX * photoWidth - width / 2f
    val top: Float get() = centerY * photoHeight - height / 2f

    val canZoomIn: Boolean get() = zoom < maxZoom(photoWidth, photoHeight)
    val canZoomOut: Boolean get() = zoom > 1f

    /** Moves the part over the photo by a distance in pixels of the photo. */
    fun movedBy(x: Float, y: Float): PhotoCrop =
        of(photoWidth, photoHeight, zoom, centerX + x / photoWidth, centerY + y / photoHeight)

    /** Zooms so that the point ([focusX], [focusY]) of the photo stays in place. */
    fun zoomedBy(factor: Float, focusX: Float = left + width / 2f, focusY: Float = top + height / 2f): PhotoCrop {
        val target = (zoom * factor).coerceIn(1f, maxZoom(photoWidth, photoHeight))
        val shrink = zoom / target
        return of(
            photoWidth,
            photoHeight,
            target,
            (focusX + (centerX * photoWidth - focusX) * shrink) / photoWidth,
            (focusY + (centerY * photoHeight - focusY) * shrink) / photoHeight,
        )
    }

    companion object {
        /** Width by height of vehicle photos. */
        const val ASPECT_RATIO = 1.5f

        /** Zooming in further would leave too few pixels to look sharp. */
        private const val MIN_WIDTH = 480f
        private const val MAX_ZOOM = 5f

        fun of(photoWidth: Int, photoHeight: Int, zoom: Float = 1f, centerX: Float = 0.5f, centerY: Float = 0.5f): PhotoCrop {
            val safeZoom = zoom.coerceIn(1f, maxZoom(photoWidth, photoHeight))
            val width = fullWidth(photoWidth, photoHeight) / safeZoom
            val marginX = min(width / photoWidth / 2f, 0.5f)
            val marginY = min(width / ASPECT_RATIO / photoHeight / 2f, 0.5f)
            return PhotoCrop(
                photoWidth,
                photoHeight,
                safeZoom,
                centerX.coerceIn(marginX, 1f - marginX),
                centerY.coerceIn(marginY, 1f - marginY),
            )
        }

        private fun fullWidth(width: Int, height: Int): Float = min(width.toFloat(), height * ASPECT_RATIO)

        private fun maxZoom(width: Int, height: Int): Float = (fullWidth(width, height) / MIN_WIDTH).coerceIn(1f, MAX_ZOOM)
    }
}
