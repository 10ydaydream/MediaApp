package com.daydreaminger.mediaapp.library

import android.content.Context
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

/**
 * 一条可播放的曲目。
 *
 * M0 阶段只有「运行时生成的示例音轨」，所以字段刻意保持极简；
 * M1 接入 MediaStore 后会换成带 `albumId` / `duration` / `uri` 的更完整模型。
 */
data class DemoTrack(
    val mediaId: String,
    val title: String,
    val artist: String,
    val file: File,
)

/**
 * 示例音轨库：**在运行时生成** WAV，不往仓库里塞二进制音频。
 *
 * 这么做的两个目的：
 * 1. 仓库不该为了「能出声」提交一段 500KB 的 mp3 —— 二进制在 Git 里既不可 diff 也不可审查；
 * 2. 生成的文件落在 `filesDir`，**不需要任何存储权限**，M0 因此能独立验证
 *    「播放 → 后台 → 通知栏」这条链路，把权限问题留给 M1 单独处理（一次只验一件事）。
 *
 * 生成规则是确定性的（同名文件存在即复用），所以重装应用前不会每次都重算。
 */
object ToneLibrary {

    private const val SAMPLE_RATE = 22_050
    private const val FADE_MS = 80
    private const val AMPLITUDE = 0.32

    /**
     * 三条音高不同的示例音轨，时长各不相同——这样「切下一首」时进度条长度变化可见，
     * 能顺带验证 UI 是否跟随实际时长（固定时长会让这类 bug 藏起来）。
     */
    private val specimens = listOf(
        Triple("demo-a4", 440.00, 6_000),
        Triple("demo-c5", 523.25, 9_000),
        Triple("demo-e5", 659.25, 12_000),
    )

    fun ensureDemoTracks(context: Context): List<DemoTrack> {
        val dir = File(context.filesDir, "demo-audio")
        if (!dir.exists()) dir.mkdirs()
        return specimens.mapIndexed { index, (id, frequency, durationMs) ->
            val file = File(dir, "$id.wav")
            if (!file.exists() || file.length() == 0L) {
                writeToneWav(file, frequency, durationMs)
            }
            DemoTrack(
                mediaId = id,
                title = "示例音轨 ${index + 1} · ${frequency.toInt()} Hz",
                artist = "本地生成 · 无需存储权限",
                file = file,
            )
        }
    }

    /**
     * 写一个 16bit 单声道 PCM WAV。
     *
     * 头 44 字节手写而不是用 `MediaMuxer`：WAV 的 RIFF 结构是固定的，手写能让「音频文件到底是
     * 什么结构」这件事变得可见——这正是 L3「音视频框架原理」要建立的那层认识。
     * 首尾各加 [FADE_MS] 的淡入淡出，否则波形突然截断会产生爆音（听感上是「咔」一声）。
     */
    private fun writeToneWav(file: File, frequencyHz: Double, durationMs: Int) {
        val totalSamples = SAMPLE_RATE * durationMs / 1000
        val dataSize = totalSamples * BYTES_PER_SAMPLE
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun ascii(text: String) = out.write(text.toByteArray(Charsets.US_ASCII))
            fun le32(value: Int) {
                out.write(value and 0xFF)
                out.write((value shr 8) and 0xFF)
                out.write((value shr 16) and 0xFF)
                out.write((value shr 24) and 0xFF)
            }
            fun le16(value: Int) {
                out.write(value and 0xFF)
                out.write((value shr 8) and 0xFF)
            }

            ascii("RIFF")
            le32(36 + dataSize)
            ascii("WAVE")
            // fmt 块：PCM(1) / 单声道(1) / 采样率 / 字节率 / 块对齐 / 位深
            ascii("fmt ")
            le32(16)
            le16(1)
            le16(1)
            le32(SAMPLE_RATE)
            le32(SAMPLE_RATE * BYTES_PER_SAMPLE)
            le16(BYTES_PER_SAMPLE)
            le16(16)
            ascii("data")
            le32(dataSize)

            val fadeSamples = SAMPLE_RATE * FADE_MS / 1000
            for (i in 0 until totalSamples) {
                val envelope = when {
                    i < fadeSamples -> i.toDouble() / fadeSamples
                    i > totalSamples - fadeSamples -> (totalSamples - i).toDouble() / fadeSamples
                    else -> 1.0
                }
                val sample = sin(2 * PI * frequencyHz * i / SAMPLE_RATE) * AMPLITUDE * envelope
                le16((sample * Short.MAX_VALUE).toInt())
            }
        }
    }

    private const val BYTES_PER_SAMPLE = 2
}
