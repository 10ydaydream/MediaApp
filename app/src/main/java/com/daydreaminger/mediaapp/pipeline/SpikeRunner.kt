package com.daydreaminger.mediaapp.pipeline

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.daydreaminger.mediaapp.library.DemoTrack
import com.daydreaminger.mediaapp.library.ToneLibrary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * M1 图片输入 spike 的场景编排（0.5 天 API 验证用；M1 正式阶段删除或收编）。
 *
 * 触发（真机）：
 * ```
 * adb shell am start -n com.daydreaminger.mediaapp/.MainActivity --es m1_spike_mode export
 * ```
 * `m1_spike_mode` ∈ `export`（主场景）/ `loop`（6s 音频 + `setIsLooping(true)`）/ `error`（不存在的输入）/
 * `cancel`（start 后 300ms `cancel()`）。
 *
 * 结果落两处：logcat（tag `M1Spike`）与 `filesDir/exports/spike-report.txt`（追加写，便于 adb 拉取）。
 */
@OptIn(UnstableApi::class)
object SpikeRunner {

    private const val TAG = "M1Spike"
    private const val MODE_EXPORT = "export"
    private const val MODE_LOOP = "loop"
    private const val MODE_ERROR = "error"
    private const val MODE_CANCEL = "cancel"
    private const val CANCEL_DELAY_MS = 300L

    suspend fun run(context: Context, mode: String) {
        val appContext = context.applicationContext
        val report = StringBuilder()
        report.appendLine("===== M1 spike ${timestamp()} mode=$mode =====")
        report.appendLine(
            "device=${Build.MANUFACTURER} ${Build.MODEL}, " +
                "Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}",
        )
        try {
            runScenario(appContext, mode, report)
        } catch (t: Throwable) {
            Log.e(TAG, "spike runner 异常", t)
            report.appendLine("runner 异常: ${t.javaClass.name}: ${t.message}")
        } finally {
            flushReport(appContext, report)
        }
    }

    private suspend fun runScenario(appContext: Context, mode: String, report: StringBuilder) {
        val tracks = withContext(Dispatchers.IO) { ToneLibrary.ensureDemoTracks(appContext) }
        val exportsDir = File(appContext.filesDir, EXPORTS_DIR).apply { mkdirs() }
        val request = buildRequest(appContext, mode, tracks, exportsDir)
        if (request == null) {
            report.appendLine("unknown mode=$mode（可用：$MODE_EXPORT / $MODE_LOOP / $MODE_ERROR / $MODE_CANCEL）")
            return
        }
        appendRequest(report, request)

        val exporter = ImageSequenceExporter(appContext)
        val outcome = exporter.export(request)
        appendOutcome(report, outcome)
        report.appendLine("outputExists=${request.outputFile.exists()} size=${request.outputFile.length()}")
        if (outcome is ExportOutcome.Completed && request.outputFile.exists()) {
            val probe = exporter.probe(request.outputFile, SpikeStills.midSampleTimesMs(request.specs))
            appendProbe(report, probe, request.specs.map { it.name })
        }
        val leftovers = exportsDir.listFiles()?.sortedBy { it.name }
            ?.joinToString { "${it.name}:${it.length()}" }
            .orEmpty()
        report.appendLine("exportsDir=[$leftovers]")
    }

    private fun buildRequest(
        appContext: Context,
        mode: String,
        tracks: List<DemoTrack>,
        exportsDir: File,
    ): ExportRequest? {
        val stamp = System.currentTimeMillis()
        val outputFile = File(exportsDir, "spike-$mode-$stamp.mp4")
        val mainAudio = tracks.firstOrNull { it.mediaId == "demo-e5" } ?: tracks.lastOrNull()
        val loopAudio = tracks.firstOrNull { it.mediaId == "demo-a4" }
        return when (mode) {
            MODE_EXPORT -> mainAudio?.let { ExportRequest(audioFile = it.file, outputFile = outputFile) }
            MODE_LOOP -> loopAudio?.let {
                ExportRequest(audioFile = it.file, outputFile = outputFile, audioLooping = true)
            }
            MODE_ERROR -> ExportRequest(
                audioFile = File(appContext.filesDir, "missing-audio.wav"),
                outputFile = outputFile,
            )
            MODE_CANCEL -> mainAudio?.let {
                ExportRequest(audioFile = it.file, outputFile = outputFile, cancelAfterMs = CANCEL_DELAY_MS)
            }
            else -> null
        }
    }

    private fun appendRequest(report: StringBuilder, request: ExportRequest) {
        val audio = "audio=${request.audioFile.name} exists=${request.audioFile.exists()}"
        report.appendLine("$audio looping=${request.audioLooping} cancelAfterMs=${request.cancelAfterMs}")
        report.appendLine("output=${request.outputFile.absolutePath}")
        val specs = request.specs.joinToString { "${it.name}:${it.durationMs}ms" }
        val totalMs = SpikeStills.totalDurationMs(request.specs)
        report.appendLine("specs=[$specs] totalMs=$totalMs frameRate=${request.frameRate}")
    }

    private fun appendOutcome(report: StringBuilder, outcome: ExportOutcome) {
        when (outcome) {
            is ExportOutcome.Completed -> appendCompleted(report, outcome)
            is ExportOutcome.Failed -> appendFailed(report, outcome)
            is ExportOutcome.NoCallback -> report.appendLine(
                "outcome=NoCallback elapsed=${outcome.elapsedMs}ms（超时内没有 onCompleted / onError）",
            )
        }
    }

    private fun appendCompleted(report: StringBuilder, outcome: ExportOutcome.Completed) {
        val result = outcome.result
        report.appendLine("outcome=Completed elapsed=${outcome.elapsedMs}ms")
        report.appendLine("  approxDurationMs=${result.approximateDurationMs}")
        report.appendLine("  fileSizeBytes=${result.fileSizeBytes}")
        report.appendLine("  video=${result.videoMimeType} ${result.width}x${result.height}")
        report.appendLine("  videoFrames=${result.videoFrameCount} encoder=${result.videoEncoderName}")
        report.appendLine("  audio=${result.audioMimeType} sampleRate=${result.sampleRate}")
        report.appendLine("  audioChannels=${result.channelCount} encoder=${result.audioEncoderName}")
    }

    private fun appendFailed(report: StringBuilder, outcome: ExportOutcome.Failed) {
        val exception = outcome.exception
        val code = "${exception.errorCode}/${exception.getErrorCodeName()}"
        report.appendLine("outcome=Failed elapsed=${outcome.elapsedMs}ms code=$code")
        report.appendLine("  message=${exception.message}")
        val partial = outcome.partialResult
        report.appendLine("  partialSize=${partial?.fileSizeBytes}")
        report.appendLine("  partialApproxMs=${partial?.approximateDurationMs}")
    }

    private fun appendProbe(report: StringBuilder, probe: MediaProbe, expectedOrder: List<String>) {
        report.appendLine("probe.containerDurationMs=${probe.containerDurationMs} tracks=${probe.tracks.size}")
        probe.tracks.forEach { track ->
            report.appendLine(
                "  track[${track.index}] mime=${track.mime} durationUs=${track.durationUs} " +
                    "${track.width}x${track.height} sampleRate=${track.sampleRate} channels=${track.channelCount}",
            )
        }
        probe.frames.forEach { frame ->
            val hex = Integer.toHexString(frame.argb)
            report.appendLine("  frame@${frame.atMs}ms argb=0x$hex color=${frame.colorName}")
        }
        val actualOrder = probe.frames.map { it.colorName }
        val match = expectedOrder == actualOrder
        report.appendLine("frameOrder expected=$expectedOrder actual=$actualOrder match=$match")
    }

    private fun flushReport(appContext: Context, report: StringBuilder) {
        val reportFile = File(appContext.filesDir, "$EXPORTS_DIR/spike-report.txt")
        reportFile.parentFile?.mkdirs()
        reportFile.appendText(report.toString())
        report.lineSequence()
            .filter { it.isNotBlank() }
            .forEach { Log.i(TAG, it) }
    }

    private fun timestamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    private const val EXPORTS_DIR = "exports"
}
