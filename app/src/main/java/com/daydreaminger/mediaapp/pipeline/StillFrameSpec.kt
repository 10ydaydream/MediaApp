package com.daydreaminger.mediaapp.pipeline

/**
 * M1 spike 的静帧规格（纯数据 + 纯函数，JVM 可直接单测）。
 *
 * 色值用 ARGB int 而不是 `android.graphics.Color`：纯逻辑不引 Android 框架类型，
 * 才能在 host 单测里跑（见 `StillFrameSpecTest`）。
 */
data class StillFrameSpec(
    val argb: Int,
    val durationMs: Long,
    val name: String,
) {
    init {
        require(durationMs > 0) { "durationMs 必须 > 0，实际为 $durationMs" }
    }
}

/**
 * 默认的 3 张运行时生成静帧 + 取证用的纯函数。
 *
 * 每张 4000ms、共 12000ms，和 `ToneLibrary` 里 12s 的 `demo-e5` 对齐——
 * 这样主场景（export）不需要靠音频循环去凑时长，`loop` 场景单独验证 `setIsLooping`。
 */
object SpikeStills {

    const val WIDTH = 320
    const val HEIGHT = 240
    const val FRAME_RATE = 30

    val DEFAULT: List<StillFrameSpec> = listOf(
        StillFrameSpec(argb = 0xFFFF0000.toInt(), durationMs = 4_000L, name = "red"),
        StillFrameSpec(argb = 0xFF00FF00.toInt(), durationMs = 4_000L, name = "green"),
        StillFrameSpec(argb = 0xFF0000FF.toInt(), durationMs = 4_000L, name = "blue"),
    )

    fun totalDurationMs(specs: List<StillFrameSpec> = DEFAULT): Long = specs.sumOf { it.durationMs }

    /** 每张静帧中点的采样时刻（ms），用于导出后抽帧核对顺序与颜色。 */
    fun midSampleTimesMs(specs: List<StillFrameSpec> = DEFAULT): List<Long> {
        var elapsed = 0L
        return specs.map { spec ->
            val mid = elapsed + spec.durationMs / 2
            elapsed += spec.durationMs
            mid
        }
    }

    /**
     * 把抽帧中心像素分类回预期颜色。
     *
     * H.264 的 YUV 往返会带来色偏（纯红解回来可能是 `0xFFFE0202` 这种），
     * 所以判据是「主通道 >= 160 且其余通道 <= 100」，而不是全等比较。
     */
    fun dominantColorName(argb: Int): String {
        val red = (argb shr 16) and 0xFF
        val green = (argb shr 8) and 0xFF
        val blue = argb and 0xFF
        return when {
            red >= 160 && green <= 100 && blue <= 100 -> "red"
            green >= 160 && red <= 100 && blue <= 100 -> "green"
            blue >= 160 && red <= 100 && green <= 100 -> "blue"
            else -> "other"
        }
    }
}
