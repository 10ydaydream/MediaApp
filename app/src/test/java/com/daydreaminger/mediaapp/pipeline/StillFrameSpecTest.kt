package com.daydreaminger.mediaapp.pipeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * `SpikeStills` 的纯逻辑单测：默认规格、采样时刻、颜色分类（含 H.264 色偏容差）。
 * 平台导出能力（Transformer / MediaExtractor）在真机验证，不在 JVM 单测里假装覆盖。
 */
class StillFrameSpecTest {

    @Test
    fun `default stills are three distinct colors of four seconds each`() {
        val specs = SpikeStills.DEFAULT
        assertEquals(3, specs.size)
        assertEquals(listOf("red", "green", "blue"), specs.map { it.name })
        assertEquals(3, specs.map { it.argb }.toSet().size)
        assertEquals(12_000L, SpikeStills.totalDurationMs())
    }

    @Test
    fun `duration must be positive`() {
        assertThrows(IllegalArgumentException::class.java) {
            StillFrameSpec(argb = 0xFF000000.toInt(), durationMs = 0L, name = "zero")
        }
        assertThrows(IllegalArgumentException::class.java) {
            StillFrameSpec(argb = 0xFF000000.toInt(), durationMs = -1L, name = "negative")
        }
    }

    @Test
    fun `mid sample times land in the middle of each still`() {
        assertEquals(listOf(2_000L, 6_000L, 10_000L), SpikeStills.midSampleTimesMs())
    }

    @Test
    fun `dominant color classifies pure colors`() {
        assertEquals("red", SpikeStills.dominantColorName(0xFFFF0000.toInt()))
        assertEquals("green", SpikeStills.dominantColorName(0xFF00FF00.toInt()))
        assertEquals("blue", SpikeStills.dominantColorName(0xFF0000FF.toInt()))
    }

    @Test
    fun `dominant color tolerates yuv round trip drift`() {
        // H.264 编码 / 解码后的典型漂移：主通道略降、其余通道略升
        assertEquals("red", SpikeStills.dominantColorName(0xFFF00A08.toInt()))
        assertEquals("green", SpikeStills.dominantColorName(0xFF0AF00A.toInt()))
        assertEquals("blue", SpikeStills.dominantColorName(0xFF0A08F0.toInt()))
    }

    @Test
    fun `dominant color reports other for unknown colors`() {
        assertEquals("other", SpikeStills.dominantColorName(0xFF000000.toInt()))
        assertEquals("other", SpikeStills.dominantColorName(0xFFFFFFFF.toInt()))
        assertEquals("other", SpikeStills.dominantColorName(0xFFFF00FF.toInt()))
    }
}
