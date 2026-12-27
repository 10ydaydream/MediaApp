package com.daydreaminger.mediaapp.pipeline

import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportNamingTest {

    @Test
    fun `fileName formats timestamp in the given time zone`() {
        val timestamp = Instant.parse("2026-12-27T13:57:12Z").toEpochMilli()
        assertEquals(
            "media-export-20261227-135712.mp4",
            ExportNaming.fileName(timestamp, TimeZone.getTimeZone("UTC")),
        )
        assertEquals(
            "media-export-20261227-215712.mp4",
            ExportNaming.fileName(timestamp, TimeZone.getTimeZone("Asia/Shanghai")),
        )
    }

    @Test
    fun `epoch zero formats as a zero padded timestamp`() {
        assertEquals(
            "media-export-19700101-000000.mp4",
            ExportNaming.fileName(0L, TimeZone.getTimeZone("UTC")),
        )
    }

    @Test
    fun `default time zone produces the documented file name pattern`() {
        val name = ExportNaming.fileName(Instant.parse("2026-12-27T13:57:12Z").toEpochMilli())
        assertTrue(name, Regex("^media-export-\\d{8}-\\d{6}\\.mp4$").matches(name))
    }

    @Test
    fun `exports directory name matches file_paths xml`() {
        assertEquals("exports", ExportNaming.EXPORTS_DIR)
    }
}
