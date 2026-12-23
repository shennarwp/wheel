package com.shennarwp.wheel.core.photo

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoCropTest {
    private fun assertInside(crop: PhotoCrop) {
        assertEquals(PhotoCrop.ASPECT_RATIO, crop.width / crop.height, 0.001f)
        assertTrue(crop.left >= -0.5f && crop.left + crop.width <= crop.photoWidth + 0.5f, "x of $crop")
        assertTrue(crop.top >= -0.5f && crop.top + crop.height <= crop.photoHeight + 0.5f, "y of $crop")
    }

    @Test
    fun startsWithAsMuchOfThePhotoAsFits() {
        val upright = PhotoCrop.of(1800, 2400)
        assertEquals(1800f, upright.width)
        assertEquals(600f, upright.top)
        val wide = PhotoCrop.of(2400, 1000)
        assertEquals(1000f, wide.height)
        assertEquals(450f, wide.left)
    }

    @Test
    fun neverLeavesThePhoto() {
        for ((width, height) in listOf(1800 to 2400, 2400 to 1000, 1500 to 1000, 90 to 60, 1 to 1)) {
            for (zoom in listOf(0.2f, 1f, 3f, 50f)) {
                for (move in listOf(-9_000f, 0f, 9_000f)) {
                    val crop = PhotoCrop.of(width, height).zoomedBy(zoom, 10f, 10f).movedBy(move, -move)
                    assertInside(crop)
                    assertInside(crop.zoomedBy(1 / zoom))
                }
            }
        }
    }

    @Test
    fun zoomKeepsThePointUnderTheFingers() {
        val before = PhotoCrop.of(2400, 1600)
        val after = before.zoomedBy(2f, 1000f, 700f)
        assertEquals((1000f - before.left) / before.width, (1000f - after.left) / after.width, 0.001f)
        assertEquals((700f - before.top) / before.height, (700f - after.top) / after.height, 0.001f)
    }

    @Test
    fun smallPhotosCannotBeZoomed() {
        val small = PhotoCrop.of(300, 200)
        assertFalse(small.canZoomIn || small.canZoomOut)
        assertTrue(PhotoCrop.of(2400, 1600).canZoomIn)
    }
}
