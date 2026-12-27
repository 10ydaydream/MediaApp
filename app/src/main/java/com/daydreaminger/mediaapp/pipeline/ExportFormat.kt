package com.daydreaminger.mediaapp.pipeline

import java.util.Locale

/** 导出结果的展示格式化（纯函数，可 JVM 单测）。 */
object ExportFormat {

    /** 进度百分比：`0..100` 之外的值夹住，避免 UI 出现 `-5%` / `109%`。 */
    fun percent(progress: Int): String = "${progress.coerceIn(0, 100)}%"

    /** 毫秒 → 秒（保留 1 位小数），例如 `12000 → "12.0 秒"`。 */
    fun duration(millis: Long): String {
        if (millis <= 0L) return "0.0 秒"
        return "%.1f 秒".format(Locale.ROOT, millis / 1000.0)
    }

    /** 字节 → 易读大小（`B` / `KB` / `MB`）；负数表示未知。 */
    fun size(bytes: Long): String = when {
        bytes < 0 -> "未知大小"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(Locale.ROOT, bytes / 1024.0)
        else -> "%.2f MB".format(Locale.ROOT, bytes / (1024.0 * 1024.0))
    }

    /** 分辨率：`640×360`。 */
    fun resolution(width: Int, height: Int): String = "$width×$height"

    /** 一行结果摘要：`时长 12.0 秒 · 640×360 · 588.3 KB`。 */
    fun summary(output: ExportOutput): String {
        val duration = duration(output.durationMs)
        val resolution = resolution(output.width, output.height)
        val size = size(output.sizeBytes)
        return "时长 $duration · $resolution · $size"
    }
}
