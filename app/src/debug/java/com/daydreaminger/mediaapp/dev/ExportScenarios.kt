package com.daydreaminger.mediaapp.dev

import android.content.Context
import android.graphics.Bitmap
import android.os.Debug
import androidx.core.content.FileProvider
import androidx.media3.common.MimeTypes
import com.daydreaminger.mediaapp.library.TestImageLibrary
import com.daydreaminger.mediaapp.pipeline.ExportClip
import com.daydreaminger.mediaapp.pipeline.ExportController
import com.daydreaminger.mediaapp.pipeline.ExportErrorMessages
import com.daydreaminger.mediaapp.pipeline.ExportIntents
import com.daydreaminger.mediaapp.pipeline.ExportOutcome
import com.daydreaminger.mediaapp.pipeline.ExportProbe
import com.daydreaminger.mediaapp.pipeline.ExportRequest
import com.daydreaminger.mediaapp.pipeline.ExportStatus
import com.daydreaminger.mediaapp.pipeline.ExportUiState
import com.daydreaminger.mediaapp.pipeline.ImageSequenceExporter
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** M1 取证场景：导出 / 状态机 / 连续 3 次 / 取消重试 / 失败路径 / 打开成片。 */
internal object ExportScenarios {

    private const val SAMPLED_FRAMES_MS = 1_500L

    suspend fun export(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val request = ExportRequest(
            clips = assets.clips,
            audioFile = assets.audioFile,
            outputFile = File(exportsDir(context).apply { mkdirs() }, "m1-export-${System.currentTimeMillis()}.mp4"),
        )
        logRequest(request, report)
        val sampled = runSampledExport(context, request)
        report.appendLine("progress=[${compressProgress(sampled.progress)}]")
        report.appendLine("memory: ${sampled.memory.summary()}")
        handleOutcome(request, sampled.outcome, report, checks)
        if (sampled.outcome is ExportOutcome.Completed) {
            verifyDefaultSequence(request.outputFile, report, checks)
        }
    }

    suspend fun controller(context: Context, report: StringBuilder, checks: Checks) {
        val controller = ExportController(context)
        val states = mutableListOf<ExportUiState>()
        val collector = CoroutineScope(Dispatchers.Main.immediate).launch {
            controller.state.collect { state -> states += state }
        }
        try {
            controller.export()
            val terminal = withTimeout(SCENARIO_TIMEOUT_MS) {
                controller.state.first { state ->
                    state.status == ExportStatus.SUCCEEDED ||
                        state.status == ExportStatus.FAILED ||
                        state.status == ExportStatus.CANCELLED
                }
            }
            val runningProgress = states.filter { it.status == ExportStatus.RUNNING }.map { it.progress }
            val monotonic = runningProgress.zipWithNext().all { (previous, next) -> next >= previous }
            report.appendLine("progress=[${compressProgress(runningProgress)}]")
            report.appendLine("states=${compressStates(states)}")
            checks.check("终态为 SUCCEEDED", terminal.status == ExportStatus.SUCCEEDED, "status=${terminal.status}")
            checks.check("完成时进度为 100", terminal.progress == 100, "progress=${terminal.progress}")
            checks.check("完成文案", terminal.message == "导出成功", "message=${terminal.message}")
            checks.check("进度出现中间值 1..99", runningProgress.any { it in 1..99 }, "samples=$runningProgress")
            checks.check("进度单调不减", monotonic, "samples=$runningProgress")
            verifyControllerOutput(terminal, report, checks)
        } finally {
            collector.cancel()
            controller.release()
        }
    }

    private fun verifyControllerOutput(terminal: ExportUiState, report: StringBuilder, checks: Checks) {
        val output = terminal.output
        if (output == null) {
            checks.check("状态包含导出结果 output", false)
            return
        }
        val namePattern = Regex("^media-export-\\d{8}-\\d{6}\\.mp4$")
        report.appendLine("output=${output.fileName} size=${output.sizeBytes}B durationMs=${output.durationMs}")
        report.appendLine(
            "  resolution=${output.width}x${output.height} " +
                "video=${output.videoMimeType} audio=${output.audioMimeType}",
        )
        checks.check("文件命名符合约定", namePattern.matches(output.fileName), "fileName=${output.fileName}")
        checks.check(
            "文件位于 exports 目录",
            output.file.parentFile?.name == "exports",
            "dir=${output.file.parentFile?.name}",
        )
        checks.check(
            "输出文件存在且大小一致",
            output.file.exists() && output.file.length() == output.sizeBytes,
            "exists=${output.file.exists()} length=${output.file.length()} size=${output.sizeBytes}",
        )
        checks.check("容器时长 12s（±1 帧）", abs(output.durationMs - 12_000L) <= 34, "durationMs=${output.durationMs}")
        checks.check("分辨率 640x360", output.width == 640 && output.height == 360, "${output.width}x${output.height}")
        checks.check("视频编码 video/avc", output.videoMimeType == MimeTypes.VIDEO_H264, "${output.videoMimeType}")
        checks.check("音频编码 audio/mp4a-latm", output.audioMimeType == MimeTypes.AUDIO_AAC, "${output.audioMimeType}")
    }

    suspend fun exportThreeTimes(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val dir = exportsDir(context).apply { mkdirs() }
        val baselinePss = Debug.getPss()
        report.appendLine("baselinePssKb=$baselinePss")
        repeat(RUNS) { index ->
            val request = ExportRequest(
                clips = assets.clips,
                audioFile = assets.audioFile,
                outputFile = File(dir, "m1-3x-${index + 1}-${System.currentTimeMillis()}.mp4"),
            )
            report.appendLine("--- run=${index + 1} ---")
            val sampled = runSampledExport(context, request)
            report.appendLine("progress=[${compressProgress(sampled.progress)}]")
            report.appendLine("memory: ${sampled.memory.summary()}")
            handleOutcome(request, sampled.outcome, report, checks)
        }
        val finalPss = Debug.getPss()
        report.appendLine("finalPssKb=$finalPss")
        checks.check("3 次连续导出后 PSS 未失控（<400MB）", finalPss < 400L * 1024, "finalPssKb=$finalPss")
        report.appendLine("exportsDir=${formatFiles(snapshotDir(dir))}")
    }

    suspend fun cancelAndRetry(context: Context, report: StringBuilder, checks: Checks) {
        val controller = ExportController(context)
        val dir = exportsDir(context).apply { mkdirs() }
        val before = snapshotDir(dir)
        try {
            controller.export()
            val running = withTimeout(SCENARIO_TIMEOUT_MS) {
                controller.state.first { it.status == ExportStatus.RUNNING && it.progress > 0 }
            }
            report.appendLine("cancelAt progress=${running.progress} message=${running.message}")
            val midFiles = snapshotDir(dir).filterKeys { it !in before.keys }
            report.appendLine("filesAtCancel=${formatFiles(midFiles)}")
            controller.cancel()
            val cancelled = withTimeout(CANCEL_TIMEOUT_MS) {
                controller.state.first { it.status == ExportStatus.CANCELLED }
            }
            delay(SETTLE_MS)
            val leftovers = snapshotDir(dir).filterKeys { it !in before.keys }
            report.appendLine(
                "cancelled state=${cancelled.status} progress=${cancelled.progress} " +
                    "message=${cancelled.message}",
            )
            report.appendLine("newFilesAfterCancel=${formatFiles(leftovers)}")
            checks.check(
                "取消后状态为 CANCELLED",
                cancelled.status == ExportStatus.CANCELLED,
                "status=${cancelled.status}",
            )
            checks.check("取消后进度归零", cancelled.progress == 0, "progress=${cancelled.progress}")
            checks.check("取消后无残留文件（含 0 字节）", leftovers.isEmpty(), "leftovers=${formatFiles(leftovers)}")

            controller.export()
            val retried = withTimeout(SCENARIO_TIMEOUT_MS) {
                controller.state.first { state ->
                    state.status == ExportStatus.SUCCEEDED ||
                        state.status == ExportStatus.FAILED ||
                        state.status == ExportStatus.CANCELLED
                }
            }
            report.appendLine(
                "retry status=${retried.status} progress=${retried.progress} " +
                    "message=${retried.message} file=${retried.output?.fileName}",
            )
            checks.check(
                "取消后可重试成功",
                retried.status == ExportStatus.SUCCEEDED,
                "status=${retried.status} message=${retried.message}",
            )
            val output = retried.output
            if (output != null) {
                checks.check(
                    "重试产物存在且大小一致",
                    output.file.exists() && output.file.length() == output.sizeBytes,
                    "length=${output.file.length()} size=${output.sizeBytes}",
                )
            } else {
                checks.check("重试产物存在且大小一致", false, "output=null")
            }
        } finally {
            controller.release()
        }
    }

    suspend fun failurePaths(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val dir = exportsDir(context).apply { mkdirs() }

        // 路径 1：音频文件不存在 → Transformer 回调 onError（实测 2005 / ERROR_CODE_IO_FILE_NOT_FOUND）
        val missingAudio = File(context.filesDir, "missing-audio.wav")
        val audioRequest = ExportRequest(
            clips = assets.clips,
            audioFile = missingAudio,
            outputFile = File(dir, "m1-error-audio-${System.currentTimeMillis()}.mp4"),
        )
        val audioOutcome = ImageSequenceExporter(context).export(audioRequest)
        if (audioOutcome is ExportOutcome.Failed) {
            val userMessage = ExportErrorMessages.message(audioOutcome.code, audioOutcome.codeName)
            report.appendLine(
                "missingAudio outcome=Failed code=${audioOutcome.code}/${audioOutcome.codeName} " +
                    "elapsed=${audioOutcome.elapsedMs}ms technical=${audioOutcome.technicalMessage}",
            )
            report.appendLine("missingAudio userMessage=$userMessage")
            checks.check(
                "缺失音频 → 错误码 2005",
                audioOutcome.code == ExportErrorMessages.CODE_FILE_NOT_FOUND,
                "code=${audioOutcome.code} name=${audioOutcome.codeName}",
            )
            checks.check("缺失音频 → 用户文案含「找不到输入素材」", userMessage.contains("找不到输入素材"), userMessage)
            checks.check(
                "缺失音频 → 无输出文件",
                !audioRequest.outputFile.exists(),
                "exists=${audioRequest.outputFile.exists()}",
            )
        } else {
            checks.check("缺失音频应返回 Failed", false, "outcome=$audioOutcome")
        }

        // 路径 2：图片素材不存在 → 导出器前置校验抛 IllegalArgumentException（UI 层 catch 后给文案）
        val missingClip = File(context.filesDir, "missing-clip.png")
        val clipRequest = ExportRequest(
            clips = listOf(ExportClip(missingClip, 3_000, "缺失素材")),
            audioFile = assets.audioFile,
            outputFile = File(dir, "m1-error-clip-${System.currentTimeMillis()}.mp4"),
        )
        val thrown = runCatching { ImageSequenceExporter(context).export(clipRequest) }.exceptionOrNull()
        val userMessage = "导出失败：${thrown?.message}"
        report.appendLine("missingClip thrown=${thrown?.javaClass?.name}: ${thrown?.message}")
        report.appendLine("missingClip userMessage=$userMessage")
        checks.check(
            "缺失图片 → 前置校验直接失败",
            thrown is IllegalArgumentException,
            "thrown=${thrown?.javaClass?.simpleName}",
        )
        checks.check(
            "缺失图片 → 无输出文件",
            !clipRequest.outputFile.exists(),
            "exists=${clipRequest.outputFile.exists()}",
        )
        checks.check("缺失图片 → 文案可读", userMessage.contains("素材文件不存在"), userMessage)
    }

    suspend fun openOutput(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val request = ExportRequest(
            clips = assets.clips,
            audioFile = assets.audioFile,
            outputFile = File(exportsDir(context).apply { mkdirs() }, "m1-open-${System.currentTimeMillis()}.mp4"),
        )
        val outcome = ImageSequenceExporter(context).export(request)
        val file = (outcome as? ExportOutcome.Completed)?.summary?.outputFile
        checks.check("打开前导出成功", file != null && file.exists(), "outcome=$outcome")
        if (file == null) return
        val authority = ExportIntents.authority(context)
        val uri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
        report.appendLine("authority=$authority uri=$uri")
        checks.check(
            "FileProvider 生成 content:// URI",
            uri != null && uri.toString().startsWith("content://"),
            "uri=$uri",
        )
        val opened = ExportIntents.openVideo(context, file)
        report.appendLine("openVideo=$opened")
        checks.check("系统播放器 Intent 已发出", opened, "openVideo=$opened")
    }

    /** 处理导出结果并核对摘要与轨道（各导出场景共用）。 */
    internal suspend fun handleOutcome(
        request: ExportRequest,
        outcome: ExportOutcome,
        report: StringBuilder,
        checks: Checks,
    ) {
        when (outcome) {
            is ExportOutcome.Completed -> verifyCompleted(request, outcome, report, checks)
            is ExportOutcome.Failed -> {
                report.appendLine(
                    "outcome=Failed code=${outcome.code}/${outcome.codeName} " +
                        "elapsed=${outcome.elapsedMs}ms technical=${outcome.technicalMessage}",
                )
                checks.check("导出成功回调", false, "Failed code=${outcome.code}")
                checks.check(
                    "失败时无输出文件",
                    !request.outputFile.exists(),
                    "exists=${request.outputFile.exists()}",
                )
            }
            is ExportOutcome.NoCallback -> {
                report.appendLine("outcome=NoCallback elapsed=${outcome.elapsedMs}ms")
                checks.check("导出在超时内回调", false, "NoCallback ${outcome.elapsedMs}ms")
            }
        }
    }

    internal suspend fun verifyCompleted(
        request: ExportRequest,
        outcome: ExportOutcome.Completed,
        report: StringBuilder,
        checks: Checks,
    ) {
        val summary = outcome.summary
        val file = summary.outputFile
        report.appendLine(
            "outcome=Completed elapsed=${summary.elapsedMs}ms size=${summary.sizeBytes}B " +
                "approxDurationMs=${summary.durationMs}",
        )
        report.appendLine(
            "  video=${summary.video.mimeType} ${summary.video.width}x${summary.video.height} " +
                "frames=${summary.video.frameCount} encoder=${summary.video.encoderName}",
        )
        report.appendLine(
            "  audio=${summary.audio.mimeType} sampleRate=${summary.audio.sampleRate} " +
                "channels=${summary.audio.channelCount} encoder=${summary.audio.encoderName}",
        )
        report.appendLine("  output=${file.absolutePath} exists=${file.exists()} length=${file.length()}")
        checks.check(
            "输出文件存在且大小一致",
            file.exists() && file.length() == summary.sizeBytes,
            "exists=${file.exists()} length=${file.length()} size=${summary.sizeBytes}",
        )
        checks.check("视频编码 H.264", summary.video.mimeType == MimeTypes.VIDEO_H264, "${summary.video.mimeType}")
        checks.check(
            "视频尺寸 ${request.canvasWidth}x${request.canvasHeight}",
            summary.video.width == request.canvasWidth && summary.video.height == request.canvasHeight,
            "${summary.video.width}x${summary.video.height}",
        )
        val expectedFrames = request.totalDurationMs * request.frameRate / 1000
        val frameIntervalUs = 1_000_000L / request.frameRate
        val sampleStats = ExportProbe.videoSampleStats(file, frameIntervalUs)
        report.appendLine(
            "videoSamples count=${sampleStats.sampleCount} keyFrames=${sampleStats.keyFrameCount} " +
                "maxGapUs=${sampleStats.maxGapUs} gaps=${sampleStats.gapsOverOneFrame}",
        )
        // 实测（HUAWEI OMX.hisi 编码器 + Media3 1.11.1）偶发丢 1–3 帧：轨/容器时长仍为 12.000s 不变，
        // 只是个别 33ms 帧间隔变成 66ms（gaps 里可见）。按验收口径（时长 ±1 帧）之外的 1% 容差记录。
        val frameTolerance = maxOf(1L, expectedFrames / 100)
        checks.check(
            "视频采样帧数接近 $expectedFrames（±$frameTolerance 帧）",
            abs(sampleStats.sampleCount - expectedFrames) <= frameTolerance &&
                sampleStats.sampleCount == summary.video.frameCount,
            "samples=${sampleStats.sampleCount} resultFrames=${summary.video.frameCount}",
        )
        checks.check("音频编码 AAC", summary.audio.mimeType == MimeTypes.AUDIO_AAC, "${summary.audio.mimeType}")

        val tracks = ExportProbe.tracks(file)
        val containerMs = ExportProbe.containerDurationMs(file)
        report.appendLine("probe.containerDurationMs=$containerMs tracks=${tracks.size}")
        tracks.forEach { track ->
            report.appendLine(
                "  track[${track.index}] mime=${track.mime} durationUs=${track.durationUs} " +
                    "${track.width}x${track.height} sampleRate=${track.sampleRate} channels=${track.channelCount}",
            )
        }
        val videoTrack = tracks.firstOrNull { it.mime == MimeTypes.VIDEO_H264 }
        val audioTrack = tracks.firstOrNull { it.mime == MimeTypes.AUDIO_AAC }
        checks.check(
            "轨道为 H.264 视频 + AAC 音频",
            videoTrack != null && audioTrack != null && tracks.size == 2,
            "tracks=${tracks.size}",
        )
        checks.check(
            "容器时长 = 合计时长（±1 帧）",
            abs(containerMs - request.totalDurationMs) <= FRAME_MS,
            "container=$containerMs expected=${request.totalDurationMs}",
        )
        if (videoTrack != null && audioTrack != null) {
            val expectedUs = request.totalDurationMs * 1000
            checks.check(
                "视频轨时长 = 合计时长（±1 帧）",
                abs(videoTrack.durationUs - expectedUs) <= FRAME_US,
                "trackUs=${videoTrack.durationUs} expectedUs=$expectedUs",
            )
            checks.check(
                "音频轨与视频轨差 ≤ 1 帧",
                abs(audioTrack.durationUs - videoTrack.durationUs) <= FRAME_US,
                "audioUs=${audioTrack.durationUs} videoUs=${videoTrack.durationUs}",
            )
        }
    }

    private fun logRequest(request: ExportRequest, report: StringBuilder) {
        report.appendLine(
            "output=${request.outputFile.absolutePath} totalDurationMs=${request.totalDurationMs} " +
                "frameRate=${request.frameRate} canvas=${request.canvasWidth}x${request.canvasHeight}",
        )
    }

    private fun compressStates(states: List<ExportUiState>): String {
        val transitions = mutableListOf<String>()
        states.forEach { state ->
            val label = "${state.status}:${state.progress}"
            if (transitions.lastOrNull() != label) transitions += label
        }
        return transitions.joinToString(" -> ")
    }

    /** 默认 4 张图的抽帧核对：纯色 / 水平渐变 / 棋盘格 / 带文字。 */
    private suspend fun verifyDefaultSequence(file: File, report: StringBuilder, checks: Checks) {
        val names = listOf("solid", "gradient", "checkerboard", "text")
        names.forEachIndexed { index, name ->
            val atMs = SAMPLED_FRAMES_MS + index * TestImageLibrary.DURATION_MS
            val sampled = sampleFrame(file, atMs) { bitmap ->
                report.appendLine("frame@${atMs}ms ($name) ${bitmap.width}x${bitmap.height}")
                when (index) {
                    0 -> verifySolid(bitmap, report, checks)
                    1 -> verifyGradient(bitmap, report, checks)
                    2 -> verifyCheckerboard(bitmap, report, checks)
                    else -> verifyTextImage(bitmap, report, checks)
                }
            }
            if (!sampled) checks.check("抽帧 $name@${atMs}ms", false)
        }
    }

    private fun verifySolid(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val center = Pixels.sample(bitmap, bitmap.width / 2, bitmap.height / 2)
        val corner = Pixels.sample(bitmap, 16, 16)
        report.appendLine(
            "  solid center=${Pixels.hex(center)} corner=${Pixels.hex(corner)} " +
                "expected=${Pixels.hex(TestImageLibrary.SOLID_ARGB)}",
        )
        val ok = Pixels.near(center, TestImageLibrary.SOLID_ARGB, DEFAULT_COLOR_TOLERANCE) &&
            Pixels.near(corner, TestImageLibrary.SOLID_ARGB, DEFAULT_COLOR_TOLERANCE)
        checks.check("纯色图约等于 0xFF1E88E5", ok, "center=${Pixels.hex(center)} corner=${Pixels.hex(corner)}")
    }

    private fun verifyGradient(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val left = Pixels.sample(bitmap, bitmap.width * 5 / 100, bitmap.height / 2)
        val mid = Pixels.sample(bitmap, bitmap.width / 2, bitmap.height / 2)
        val right = Pixels.sample(bitmap, bitmap.width * 95 / 100, bitmap.height / 2)
        report.appendLine("  gradient left=${Pixels.hex(left)} mid=${Pixels.hex(mid)} right=${Pixels.hex(right)}")
        checks.check("渐变左端偏红", Pixels.red(left) > Pixels.blue(left) + 40, "left=${Pixels.hex(left)}")
        checks.check("渐变右端偏蓝", Pixels.blue(right) > Pixels.red(right) + 40, "right=${Pixels.hex(right)}")
    }

    private fun verifyCheckerboard(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val y = 20
        var dark = 0
        var bright = 0
        for (x in 0 until bitmap.width step 4) {
            val luminance = Pixels.luminance(Pixels.sample(bitmap, x, y))
            if (luminance < 80) dark++ else if (luminance > 180) bright++
        }
        report.appendLine("  checkerboard rowY=$y darkSamples=$dark brightSamples=$bright")
        checks.check("棋盘格同时含黑白格", dark > 20 && bright > 20, "dark=$dark bright=$bright")
    }

    private fun verifyTextImage(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val background = Pixels.sample(bitmap, 16, 16)
        var dark = 0
        for (y in bitmap.height * 35 / 100 until bitmap.height * 65 / 100 step 2) {
            for (x in bitmap.width * 20 / 100 until bitmap.width * 80 / 100 step 2) {
                if (Pixels.luminance(Pixels.sample(bitmap, x, y)) < 120) dark++
            }
        }
        report.appendLine("  text background=${Pixels.hex(background)} darkSamples=$dark")
        val ok = Pixels.near(background, TestImageLibrary.TEXT_BG_ARGB, DEFAULT_COLOR_TOLERANCE) && dark > 150
        checks.check(
            "带文字图背景 0xFFF5F5F5 且中央有深色文字",
            ok,
            "bg=${Pixels.hex(background)} dark=$dark",
        )
    }

    private const val RUNS = 3
    private const val FRAME_MS = 34L
    private const val FRAME_US = 33_334L
    private const val CANCEL_TIMEOUT_MS = 15_000L
    private const val SETTLE_MS = 300L
}
