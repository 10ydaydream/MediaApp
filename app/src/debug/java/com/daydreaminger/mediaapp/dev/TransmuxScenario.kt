package com.daydreaminger.mediaapp.dev

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbAdjustment
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.daydreaminger.mediaapp.pipeline.ExportOutcome
import com.daydreaminger.mediaapp.pipeline.ExportProbe
import com.daydreaminger.mediaapp.pipeline.ExportRequest
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * M2 验收：「转封装 vs 重编码」对比。
 *
 * 先导出一段 12s 的 H.264/AAC 成片作为输入，再用裸 `Transformer` 对它做两次导出：
 * - 转封装：不设 mime、不加 effect → Transformer 直接 remux（不调用编解码器）；
 * - 重编码：加一个蓝色 ×0.9 的 `RgbAdjustment` → 必须走 GL 处理与编码器。
 * 对比耗时、体积、编码器名、抽样像素与轨道。
 */
@OptIn(UnstableApi::class)
internal object TransmuxScenario {

    private const val TIMEOUT_MS = 120_000L
    private const val SAMPLE_AT_MS = 1_500L

    suspend fun run(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val dir = exportsDir(context).apply { mkdirs() }
        val source = File(dir, "m2-transmux-source-${System.currentTimeMillis()}.mp4")
        val sourceRequest = ExportRequest(assets.clips, assets.audioFile, source)
        val sampled = runSampledExport(context, sourceRequest)
        ExportScenarios.handleOutcome(sourceRequest, sampled.outcome, report, checks)
        if (sampled.outcome !is ExportOutcome.Completed) return
        val sourceBytes = source.length()
        val sourceCenter = centerColorAt(source, SAMPLE_AT_MS)
        report.appendLine("source size=${sourceBytes}B center=${Pixels.rgb(sourceCenter)}")

        val copyFile = File(dir, "m2-transmux-copy-${System.currentTimeMillis()}.mp4")
        val copy = runExport(context, source, copyFile, effects = null)
        logRun("transmux", copy, copyFile, report)

        val reencodeFile = File(dir, "m2-transmux-reencode-${System.currentTimeMillis()}.mp4")
        val effects = listOf<Effect>(RgbAdjustment.Builder().setBlueScale(0.9f).build())
        val reencode = runExport(context, source, reencodeFile, effects = effects)
        logRun("reencode", reencode, reencodeFile, report)

        checks.check("转封装完成", copy.ok && copyFile.length() > 0, "ok=${copy.ok} size=${copyFile.length()}")
        checks.check(
            "重编码完成",
            reencode.ok && reencodeFile.length() > 0,
            "ok=${reencode.ok} error=${reencode.exception?.errorCode}",
        )
        checks.check(
            "转封装未调用编码器",
            copy.result?.videoEncoderName == null && copy.result?.audioEncoderName == null,
            "videoEncoder=${copy.result?.videoEncoderName} audioEncoder=${copy.result?.audioEncoderName}",
        )
        checks.check(
            "重编码调用了视频编码器",
            reencode.result?.videoEncoderName != null,
            "videoEncoder=${reencode.result?.videoEncoderName}",
        )
        checks.check(
            "转封装耗时 < 重编码耗时",
            copy.ok && reencode.ok && copy.elapsedMs < reencode.elapsedMs,
            "transmux=${copy.elapsedMs}ms reencode=${reencode.elapsedMs}ms",
        )
        checks.check(
            "转封装体积与源成片接近（±10%）",
            abs(copyFile.length() - sourceBytes) <= sourceBytes / 10,
            "source=$sourceBytes copy=${copyFile.length()}",
        )

        val copyCenter = centerColorAt(copyFile, SAMPLE_AT_MS)
        val reencodeCenter = centerColorAt(reencodeFile, SAMPLE_AT_MS)
        report.appendLine(
            "samples source=${Pixels.rgb(sourceCenter)} copy=${Pixels.rgb(copyCenter)} " +
                "reencode=${Pixels.rgb(reencodeCenter)}",
        )
        checks.check(
            "转封装画面与源一致（±2）",
            Pixels.near(copyCenter, sourceCenter, 2),
            "copy=${Pixels.rgb(copyCenter)} source=${Pixels.rgb(sourceCenter)}",
        )
        checks.check(
            "重编码蓝通道按 ×0.9 下降",
            Pixels.blue(reencodeCenter) <= Pixels.blue(sourceCenter) - 10,
            "reencodeB=${Pixels.blue(reencodeCenter)} sourceB=${Pixels.blue(sourceCenter)}",
        )

        val reencodeTracks = ExportProbe.tracks(reencodeFile)
        val trackSummary = reencodeTracks.joinToString { "${it.mime}:${it.durationUs}us:${it.width}x${it.height}" }
        report.appendLine("reencode tracks=[$trackSummary]")
        val videoTrack = reencodeTracks.firstOrNull { it.mime == "video/avc" }
        val audioTrack = reencodeTracks.firstOrNull { it.mime == "audio/mp4a-latm" }
        checks.check("重编码仍为 H.264 + AAC 双轨", videoTrack != null && audioTrack != null)
        if (videoTrack != null) {
            checks.check(
                "重编码视频轨仍为 12s（±1 帧）",
                abs(videoTrack.durationUs - 12_000_000L) <= 33_334L,
                "durationUs=${videoTrack.durationUs}",
            )
        }
    }

    private suspend fun runExport(context: Context, input: File, output: File, effects: List<Effect>?): VideoRun {
        val startedAt = SystemClock.elapsedRealtime()
        val transformer = Transformer.Builder(context).build()
        val callback = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine<CallbackOutcome> { continuation ->
                transformer.addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) {
                                continuation.resume(CallbackOutcome(completed = true, result = exportResult))
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            if (continuation.isActive) {
                                continuation.resume(
                                    CallbackOutcome(
                                        completed = false,
                                        result = exportResult,
                                        exception = exportException,
                                    ),
                                )
                            }
                        }
                    },
                )
                startExport(transformer, input, output, effects)
            }
        }
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        if (callback == null) {
            runCatching { transformer.cancel() }
            return VideoRun(
                ok = false,
                timedOut = true,
                elapsedMs = elapsed,
                result = null,
                exception = null,
                output = output,
            )
        }
        return VideoRun(
            ok = callback.completed,
            timedOut = false,
            elapsedMs = elapsed,
            result = callback.result,
            exception = callback.exception,
            output = output,
        )
    }

    private fun startExport(transformer: Transformer, input: File, output: File, effects: List<Effect>?) {
        val uri = Uri.fromFile(input)
        if (effects == null) {
            transformer.start(MediaItem.fromUri(uri), output.absolutePath)
        } else {
            val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(Effects(emptyList(), effects))
                .build()
            transformer.start(item, output.absolutePath)
        }
    }

    private fun logRun(name: String, run: VideoRun, output: File, report: StringBuilder) {
        report.appendLine(
            "$name ok=${run.ok} timedOut=${run.timedOut} elapsed=${run.elapsedMs}ms " +
                "size=${output.length()}B exists=${output.exists()}",
        )
        run.result?.let { result ->
            report.appendLine(
                "  result video=${result.videoMimeType} ${result.width}x${result.height} " +
                    "frames=${result.videoFrameCount} videoEncoder=${result.videoEncoderName} " +
                    "audio=${result.audioMimeType} audioEncoder=${result.audioEncoderName} " +
                    "approxDurationMs=${result.approximateDurationMs}",
            )
        }
        run.exception?.let { error ->
            report.appendLine("  error code=${error.errorCode}/${error.getErrorCodeName()} message=${error.message}")
        }
    }

    private suspend fun centerColorAt(file: File, atMs: Long): Int {
        var argb = 0
        val ok = sampleFrame(file, atMs) { bitmap ->
            argb = Pixels.sample(bitmap, bitmap.width / 2, bitmap.height / 2)
        }
        return if (ok) argb else 0
    }

    private data class CallbackOutcome(
        val completed: Boolean,
        val result: ExportResult?,
        val exception: ExportException? = null,
    )

    private data class VideoRun(
        val ok: Boolean,
        val timedOut: Boolean,
        val elapsedMs: Long,
        val result: ExportResult?,
        val exception: ExportException?,
        val output: File,
    )
}
