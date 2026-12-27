package com.daydreaminger.mediaapp.pipeline

import android.content.Context
import android.util.Log
import com.daydreaminger.mediaapp.library.TestImageLibrary
import com.daydreaminger.mediaapp.library.ToneLibrary
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * M1 导出的状态持有者（对齐 M0 的 `PlaybackConnection` 风格）：暴露 `StateFlow<ExportUiState>`，
 * UI 只读状态、把按钮事件回调到 [export] / [cancel]。
 *
 * 素材：4 张运行时测试图（`TestImageLibrary`）+ `ToneLibrary` 的 12s WAV（`demo-e5`），各图 3s 合计 12s；
 * 输出：`filesDir/exports/media-export-yyyyMMdd-HHmmss.mp4`。
 *
 * 取消语义（按 1.11.1 实测，见 `docs/notes/m1-transformer-spike.md` §6.3）：`Transformer.cancel()` 不回调，
 * 所以取消 = 取消协程；导出器负责 `cancel()` 并删掉半成品，这里只把状态置为 [ExportStatus.CANCELLED]。
 */
class ExportController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(ExportUiState())
    val state: StateFlow<ExportUiState> = _state.asStateFlow()

    private var job: Job? = null

    /** 开始一次导出；正在导出时忽略重复点击。 */
    fun export() {
        if (job?.isActive == true) return
        job = scope.launch { runExport() }
    }

    /** 取消当前导出（幂等）。 */
    fun cancel() {
        job?.cancel()
    }

    /** 页面销毁时释放协程作用域。 */
    fun release() {
        scope.cancel()
    }

    private suspend fun runExport() {
        // 新一次导出从干净状态开始：不沿用上一次的结果，避免 UI 在导出中/失败后还挂着旧成片。
        _state.value = ExportUiState(status = ExportStatus.RUNNING, progress = 0, message = MSG_PREPARING)
        var outputFile: File? = null
        try {
            val inputs = withContext(Dispatchers.IO) { buildInputs() }
            val exportsDir = File(appContext.filesDir, ExportNaming.EXPORTS_DIR)
            if (!exportsDir.exists()) exportsDir.mkdirs()
            val target = File(exportsDir, ExportNaming.fileName(System.currentTimeMillis()))
            outputFile = target
            val request = ExportRequest(
                clips = inputs.clips,
                audioFile = inputs.audioFile,
                outputFile = target,
            )
            _state.update { it.copy(message = MSG_RUNNING) }
            val outcome = ImageSequenceExporter(appContext).export(request) { percent ->
                _state.update { current ->
                    if (current.status == ExportStatus.RUNNING) current.copy(progress = percent) else current
                }
            }
            when (outcome) {
                is ExportOutcome.Completed -> publishSuccess(outcome.summary)
                is ExportOutcome.Failed -> _state.update { state ->
                    state.copy(
                        status = ExportStatus.FAILED,
                        progress = 0,
                        message = ExportErrorMessages.message(outcome.code, outcome.codeName),
                    )
                }
                is ExportOutcome.NoCallback -> _state.update { state ->
                    state.copy(status = ExportStatus.FAILED, progress = 0, message = MSG_TIMEOUT)
                }
            }
        } catch (expected: CancellationException) {
            outputFile?.delete()
            _state.update { it.copy(status = ExportStatus.CANCELLED, progress = 0, message = MSG_CANCELLED) }
        } catch (t: Throwable) {
            Log.e(TAG, "导出异常", t)
            outputFile?.delete()
            _state.update { state ->
                state.copy(
                    status = ExportStatus.FAILED,
                    progress = 0,
                    message = "导出失败：${t.message ?: t.javaClass.simpleName}",
                )
            }
        }
    }

    private suspend fun publishSuccess(summary: ExportSummary) {
        val containerMs = runCatching { ExportProbe.containerDurationMs(summary.outputFile) }
            .getOrDefault(summary.durationMs)
        val output = ExportOutput(
            file = summary.outputFile,
            fileName = summary.outputFile.name,
            sizeBytes = summary.sizeBytes,
            durationMs = containerMs,
            width = summary.video.width,
            height = summary.video.height,
            videoMimeType = summary.video.mimeType,
            audioMimeType = summary.audio.mimeType,
        )
        _state.update {
            ExportUiState(status = ExportStatus.SUCCEEDED, progress = 100, message = MSG_SUCCEEDED, output = output)
        }
    }

    private fun buildInputs(): ExportInputs {
        val tracks = ToneLibrary.ensureDemoTracks(appContext)
        val audio = tracks.firstOrNull { it.mediaId == AUDIO_ID } ?: tracks.lastOrNull()
        check(audio != null) { "示例音轨生成失败" }
        val images = TestImageLibrary.ensureTestImages(appContext)
        val clips = images.map { image ->
            ExportClip(file = image.file, durationMs = image.spec.durationMs, label = image.spec.title)
        }
        return ExportInputs(clips = clips, audioFile = audio.file)
    }

    private data class ExportInputs(val clips: List<ExportClip>, val audioFile: File)

    private companion object {
        const val TAG = "MediaAppExport"
        const val AUDIO_ID = "demo-e5"
        const val MSG_PREPARING = "正在准备素材…"
        const val MSG_RUNNING = "正在导出视频…"
        const val MSG_SUCCEEDED = "导出成功"
        const val MSG_CANCELLED = "已取消导出，未留下残留文件"
        const val MSG_TIMEOUT = "导出超时（超过 120 秒），请重试"
    }
}
