package com.daydreaminger.mediaapp.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TestImageLibraryTest {

    @Test
    fun `default set has four distinct patterns in the documented order`() {
        assertEquals(
            listOf(TestPattern.SOLID, TestPattern.GRADIENT, TestPattern.CHECKERBOARD, TestPattern.TEXT),
            TestImageLibrary.SPECS.map { it.pattern },
        )
        assertEquals(4, TestImageLibrary.SPECS.map { it.id }.toSet().size)
    }

    @Test
    fun `default clips total 12 seconds`() {
        assertEquals(12_000L, TestImageLibrary.totalDurationMs())
        assertTrue(TestImageLibrary.SPECS.all { it.durationMs == TestImageLibrary.DURATION_MS })
    }

    @Test
    fun `large test image is 4K and not part of the default export set`() {
        assertEquals(3840, TestImageLibrary.LARGE_WIDTH)
        assertEquals(2160, TestImageLibrary.LARGE_HEIGHT)
        assertTrue(TestImageLibrary.SPECS.none { it.id == TestImageLibrary.LARGE_SPEC.id })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `spec rejects non positive duration`() {
        TestImageSpec("bad", "坏规格", TestPattern.SOLID, 0L)
    }
}
