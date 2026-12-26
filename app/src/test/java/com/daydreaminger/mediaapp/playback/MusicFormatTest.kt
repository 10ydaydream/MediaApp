package com.daydreaminger.mediaapp.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicFormatTest {

    @Test
    fun `unknown or non positive duration renders as zero`() {
        // ExoPlayer 在 prepare 之前会给 C.TIME_UNSET，换算成毫秒后是负数，不能显示成 -1:-59
        assertEquals("0:00", MusicFormat.duration(0L))
        assertEquals("0:00", MusicFormat.duration(-1L))
        assertEquals("0:00", MusicFormat.duration(Long.MIN_VALUE + 1))
    }

    @Test
    fun `durations render as minutes and seconds`() {
        assertEquals("0:01", MusicFormat.duration(1_000L))
        assertEquals("1:01", MusicFormat.duration(61_000L))
        assertEquals("59:59", MusicFormat.duration(3_599_000L))
    }

    @Test
    fun `durations over an hour keep an hour component`() {
        assertEquals("1:00:00", MusicFormat.duration(3_600_000L))
        assertEquals("1:01:01", MusicFormat.duration(3_661_000L))
    }

    @Test
    fun `progress is clamped into zero to one`() {
        assertEquals(0.5f, MusicFormat.progress(500L, 1_000L), 0.0001f)
        assertEquals(0f, MusicFormat.progress(-100L, 1_000L), 0.0001f)
        assertEquals(1f, MusicFormat.progress(2_000L, 1_000L), 0.0001f)
    }

    @Test
    fun `progress of unknown duration is zero instead of NaN`() {
        // Slider 收到 NaN 会直接抛 IllegalArgumentException，所以这条不是洁癖
        assertEquals(0f, MusicFormat.progress(500L, 0L), 0.0001f)
        assertEquals(0f, MusicFormat.progress(500L, -1L), 0.0001f)
    }

    @Test
    fun `position from progress round trips`() {
        assertEquals(500L, MusicFormat.positionFromProgress(0.5f, 1_000L))
        assertEquals(0L, MusicFormat.positionFromProgress(-1f, 1_000L))
        assertEquals(1_000L, MusicFormat.positionFromProgress(2f, 1_000L))
        assertEquals(0L, MusicFormat.positionFromProgress(0.5f, 0L))
    }
}
