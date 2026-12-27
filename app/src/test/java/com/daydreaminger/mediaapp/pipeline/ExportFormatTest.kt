package com.daydreaminger.mediaapp.pipeline

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportFormatTest {

    @Test
    fun `percent clamps values into zero through one hundred`() {
        assertEquals("0%", ExportFormat.percent(-5))
        assertEquals("42%", ExportFormat.percent(42))
        assertEquals("100%", ExportFormat.percent(120))
    }

    @Test
    fun `duration keeps one decimal and handles non positive values`() {
        assertEquals("12.0 秒", ExportFormat.duration(12_000))
        assertEquals("11.9 秒", ExportFormat.duration(11_940))
        assertEquals("0.0 秒", ExportFormat.duration(0))
        assertEquals("0.0 秒", ExportFormat.duration(-1))
    }

    @Test
    fun `size picks a readable unit`() {
        assertEquals("未知大小", ExportFormat.size(-1))
        assertEquals("512 B", ExportFormat.size(512))
        assertEquals("1.0 KB", ExportFormat.size(1_024))
        assertEquals("588.3 KB", ExportFormat.size(602_405))
        assertEquals("2.38 MB", ExportFormat.size(2_500_000))
    }

    @Test
    fun `summary joins duration resolution and size`() {
        val output = ExportOutput(
            file = File("out.mp4"),
            fileName = "media-export-20261227-135712.mp4",
            sizeBytes = 602_405,
            durationMs = 12_000,
            width = 640,
            height = 360,
            videoMimeType = "video/avc",
            audioMimeType = "audio/mp4a-latm",
        )
        assertEquals("640×360", ExportFormat.resolution(640, 360))
        assertEquals("时长 12.0 秒 · 640×360 · 588.3 KB", ExportFormat.summary(output))
    }
}
