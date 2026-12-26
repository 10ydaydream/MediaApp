package com.daydreaminger.mediaapp.playback

/**
 * 队列导航的**纯函数**内核。
 *
 * 为什么要单独抽出来：播放器的 `next` / `previous` 是「用户按了按钮」与「曲播放完了」两个事件的共同出口，
 * 循环模式（关 / 单曲 / 列表）会改变它的结果。把这段判定写成纯函数，就能在 JVM 上穷举边界
 * （空列表、首曲按上一首、末曲按下一首），不必起模拟器点按钮——这是 M0 里唯一能自动化验证的行为。
 *
 * 与 ExoPlayer 的分工：ExoPlayer 自己负责「一曲播完自动进下一曲」（尊重它的 `repeatMode`），
 * 这里只负责**手动**上一首/下一首的落点，所以两者不会互相打架。
 */
object QueueNavigator {

    /** 循环模式。`OFF` = 到边界就停，`ONE` = 停在当前曲，`ALL` = 回到另一端。 */
    enum class RepeatMode {
        OFF,
        ONE,
        ALL,
    }

    /**
     * 下一首的落点。
     *
     * @return 目标下标；`null` 表示**没有下一首**（空队列，或循环关闭时已在末曲）。
     *   调用方拿到 `null` 应当不做任何操作，而不是自己猜一个下标。
     */
    fun next(currentIndex: Int, size: Int, repeat: RepeatMode): Int? {
        if (size <= 0) return null
        val current = currentIndex.coerceIn(0, size - 1)
        if (repeat == RepeatMode.ONE) return current
        return when {
            current + 1 < size -> current + 1
            repeat == RepeatMode.ALL -> 0
            else -> null
        }
    }

    /**
     * 上一首的落点。
     *
     * 注意与播放器的常见行为差异：**首曲按「上一首」不会回绕**（即使循环为 ALL 也会回到末曲——
     * 这是「列表循环」的常规语义，见 `docs/practice-e-music-app.md` §M0 验收）。
     * 单曲循环下按上一首仍停在当前曲，与 [next] 对称。
     */
    fun previous(currentIndex: Int, size: Int, repeat: RepeatMode): Int? {
        if (size <= 0) return null
        val current = currentIndex.coerceIn(0, size - 1)
        if (repeat == RepeatMode.ONE) return current
        return when {
            current - 1 >= 0 -> current - 1
            repeat == RepeatMode.ALL -> size - 1
            else -> null
        }
    }

    /** 循环模式的切换顺序：关 → 全体 → 单曲 → 关。 */
    fun nextRepeatMode(current: RepeatMode): RepeatMode = when (current) {
        RepeatMode.OFF -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.OFF
    }
}
