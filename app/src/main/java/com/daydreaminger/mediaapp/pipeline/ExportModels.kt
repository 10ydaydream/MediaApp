package com.daydreaminger.mediaapp.pipeline

import com.daydreaminger.mediaapp.image.ImageEffects
import java.io.File

/** 导出画布与帧率的默认值：640×360@30fps，与 `TestImageLibrary` 默认测试图一致。 */
const val DEFAULT_EXPORT_FRAME_RATE: Int = 30
const val DEFAULT_EXPORT_CANVAS_WIDTH: Int = 640
const val DEFAULT_EXPORT_CANVAS_HEIGHT: Int = 360

/** 导出的一段图片素材：[durationMs] 为它在成片中的显示时长，[effects] 为 M2 的可选处理。 */
data class ExportClip(
    val file: File,
    val durationMs: Long,
    val label: String,
    val effects: ImageEffects = ImageEffects.NONE,
) {
    init {
        require(durationMs > 0) { "durationMs 必须 > 0，实际为 $durationMs" }
    }
}

/** 一次导出请求：图片序列（按顺序）+ 一条音频 → 一个 MP4 输出文件。 */
data class ExportRequest(
    val clips: List<ExportClip>,
    val audioFile: File,
    val outputFile: File,
    val frameRate: Int = DEFAULT_EXPORT_FRAME_RATE,
    val audioLooping: Boolean = false,
    val canvasWidth: Int = DEFAULT_EXPORT_CANVAS_WIDTH,
    val canvasHeight: Int = DEFAULT_EXPORT_CANVAS_HEIGHT,
) {
    init {
        require(clips.isNotEmpty()) { "至少需要一张图片" }
        require(frameRate > 0) { "frameRate 必须 > 0，实际为 $frameRate" }
        require(canvasWidth > 0 && canvasHeight > 0) { "画布尺寸必须 > 0：${canvasWidth}x$canvasHeight" }
    }

    /** 图片序列合计时长（毫秒），也就是成片视频轨的期望时长。 */
    val totalDurationMs: Long
        get() = clips.sumOf { it.durationMs }
}

/** 成片的视频轨信息（取自 Media3 `ExportResult`）。 */
data class VideoInfo(
    val mimeType: String?,
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val encoderName: String?,
)

/** 成片的音频轨信息（取自 Media3 `ExportResult`）。 */
data class AudioInfo(
    val mimeType: String?,
    val sampleRate: Int,
    val channelCount: Int,
    val encoderName: String?,
)

/** 一次成功导出的摘要；`durationMs` 是 `ExportResult.approximateDurationMs`（约值，验收以容器/轨道为准）。 */
data class ExportSummary(
    val outputFile: File,
    val elapsedMs: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val video: VideoInfo,
    val audio: AudioInfo,
)

/** 导出结果：成功 / 明确失败（错误码）/ 超时无回调。用户取消走协程取消，不产生 [ExportOutcome]。 */
sealed interface ExportOutcome {
    data class Completed(val summary: ExportSummary) : ExportOutcome

    data class Failed(
        val code: Int,
        val codeName: String,
        val technicalMessage: String?,
        val elapsedMs: Long,
    ) : ExportOutcome

    data class NoCallback(val elapsedMs: Long) : ExportOutcome
}
