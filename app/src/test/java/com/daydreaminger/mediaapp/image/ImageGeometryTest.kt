package com.daydreaminger.mediaapp.image

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageGeometryTest {

    @Test
    fun `fitWithin keeps aspect ratio and fits inside the box`() {
        val fitted = ImageGeometry.fitWithin(3840, 2160, 640, 360)
        assertEquals(640, fitted.width)
        assertEquals(360, fitted.height)
    }

    @Test
    fun `fitWithin letterboxes a wide image inside a square box`() {
        val fitted = ImageGeometry.fitWithin(1000, 500, 500, 500)
        assertEquals(500, fitted.width)
        assertEquals(250, fitted.height)
    }

    @Test
    fun `fitWithin never upscales a small image`() {
        val fitted = ImageGeometry.fitWithin(320, 180, 640, 360)
        assertEquals(320, fitted.width)
        assertEquals(180, fitted.height)
    }

    @Test
    fun `sampleSizeFor returns a power of two that keeps the decoded image at least the target size`() {
        assertEquals(1, ImageGeometry.sampleSizeFor(640, 360, 640, 360))
        assertEquals(2, ImageGeometry.sampleSizeFor(1280, 720, 640, 360))
        assertEquals(4, ImageGeometry.sampleSizeFor(3840, 2160, 640, 360))
        val sample = ImageGeometry.sampleSizeFor(1000, 1000, 300, 300)
        assertTrue(sample > 0 && sample and (sample - 1) == 0)
        assertTrue(1000 / sample >= 300)
    }

    @Test
    fun `exifRotationDegrees maps orientation constants to rotation angles`() {
        assertEquals(0, ImageGeometry.exifRotationDegrees(1))
        assertEquals(180, ImageGeometry.exifRotationDegrees(3))
        assertEquals(90, ImageGeometry.exifRotationDegrees(6))
        assertEquals(270, ImageGeometry.exifRotationDegrees(8))
        assertEquals(0, ImageGeometry.exifRotationDegrees(99))
    }

    @Test
    fun `effects with only geometry changes are not passthrough while default effects are`() {
        assertTrue(ImageEffects.NONE.isPassthrough)
        assertFalse(ImageEffects(rotationDegrees = 90f).isPassthrough)
        assertFalse(ImageEffects(crop = CropRegion.centered(2f)).isPassthrough)
        assertTrue(ImageEffects(rotationDegrees = 360f).isPassthrough)
        assertTrue(ImageEffects(rotationDegrees = -360f).isPassthrough)
        assertFalse(ImageEffects(grayscale = true).isPassthrough)
        assertFalse(ImageEffects(tint = Tint(1f, 0.8f, 0.6f)).isPassthrough)
        assertFalse(ImageEffects(overlayText = "hi").isPassthrough)
        assertTrue(ImageEffects(overlayText = "").isPassthrough)
    }

    @Test
    fun `rotation degrees are normalized into 0 until 360`() {
        assertEquals(270f, ImageEffects(rotationDegrees = -90f).rotationNormalizedDegrees, 0f)
        assertEquals(180f, ImageEffects(rotationDegrees = 540f).rotationNormalizedDegrees, 0f)
        assertEquals(0f, ImageEffects(rotationDegrees = 360f).rotationNormalizedDegrees, 0f)
    }

    @Test
    fun `centered crop zooms around the middle and keeps a square window`() {
        val half = CropRegion.centered(2f)
        assertEquals(0.25f, half.left, 0f)
        assertEquals(0.25f, half.top, 0f)
        assertEquals(0.75f, half.right, 0f)
        assertEquals(0.75f, half.bottom, 0f)
        assertEquals(0.5f, half.widthFraction, 0f)
        assertEquals(0.5f, half.heightFraction, 0f)
        assertTrue(CropRegion.centered(1f).isFull)
        assertTrue(CropRegion.FULL.isFull)
    }

    @Test
    fun `crop region converts to Media3 normalized device coordinates with y flipped`() {
        assertArrayEquals(floatArrayOf(-1f, 1f, -1f, 1f), CropRegion.FULL.toNdc(), 0f)
        assertArrayEquals(
            floatArrayOf(-0.5f, 0.5f, -0.5f, 0.5f),
            CropRegion.centered(2f).toNdc(),
            0f,
        )
        // 左上四分之一：源坐标 y∈[0,0.5] → NDC top=+1, bottom=0
        assertArrayEquals(
            floatArrayOf(-1f, 0f, 0f, 1f),
            CropRegion(left = 0f, top = 0f, right = 0.5f, bottom = 0.5f).toNdc(),
            0f,
        )
        // 右下四分之一：源坐标 y∈[0.5,1] → NDC bottom=-1, top=0
        assertArrayEquals(
            floatArrayOf(0f, 1f, -1f, 0f),
            CropRegion(left = 0.5f, top = 0.5f, right = 1f, bottom = 1f).toNdc(),
            0f,
        )
    }

    @Test
    fun `crop region rejects out of range or empty windows`() {
        assertThrows { CropRegion(left = -0.1f) }
        assertThrows { CropRegion(right = 1.2f) }
        assertThrows { CropRegion(left = 0.5f, right = 0.5f) }
        assertThrows { CropRegion(top = 0.8f, bottom = 0.2f) }
        assertThrows { CropRegion.centered(0.5f) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `tint rejects out of range channel scales`() {
        Tint(redScale = 1.2f)
    }

    private fun assertThrows(block: () -> Unit) {
        var thrown = false
        try {
            block()
        } catch (expected: IllegalArgumentException) {
            thrown = true
        }
        assertTrue("应当抛出 IllegalArgumentException", thrown)
    }
}
