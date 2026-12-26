package com.daydreaminger.mediaapp.playback

import kotlin.math.roundToLong

/** 时间格式化与进度换算（纯函数，可 JVM 单测）。 */
object MusicFormat {

    /**
     * 毫秒 → `m:ss`（超过 1 小时则 `h:mm:ss`）。
     *
     * 为什么不用 `SimpleDateFormat`：它按本地时区解释毫秒偏移，东八区会多出 8 小时；
     * 播放进度是**时长**不是时刻，只能做除法拼字符串。
     */
    fun duration(millis: Long): String {
        if (millis <= 0L) return "0:00"
        val totalSeconds = millis / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    /**
     * 进度占比，落在 `0f..1f`。
     *
     * `durationMs <= 0`（未知时长 / 尚未 prepare）返回 0，避免除零与 Slider 收到 NaN。
     */
    fun progress(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toDouble() / durationMs).coerceIn(0.0, 1.0).toFloat()
    }

    /** 进度占比 → 毫秒，供 Slider 回写。 */
    fun positionFromProgress(progress: Float, durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        return (progress.coerceIn(0f, 1f) * durationMs).roundToLong()
    }
}
