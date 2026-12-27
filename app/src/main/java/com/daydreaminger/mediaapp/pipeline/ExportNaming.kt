package com.daydreaminger.mediaapp.pipeline

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 导出文件的命名规则：`exports/media-export-yyyyMMdd-HHmmss.mp4`（纯函数，可 JVM 单测）。 */
object ExportNaming {

    const val EXPORTS_DIR: String = "exports"

    private const val PREFIX = "media-export-"
    private const val EXTENSION = ".mp4"
    private const val PATTERN = "yyyyMMdd-HHmmss"

    fun fileName(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val formatter = SimpleDateFormat(PATTERN, Locale.US).apply { this.timeZone = timeZone }
        return PREFIX + formatter.format(Date(timestampMs)) + EXTENSION
    }
}
