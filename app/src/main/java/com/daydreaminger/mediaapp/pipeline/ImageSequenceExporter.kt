package com.daydreaminger.mediaapp.pipeline

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.daydreaminger.mediaapp.image.DecodeRequest
import com.daydreaminger.mediaapp.image.EffectChainBuilder
import com.daydreaminger.mediaapp.image.ImageSourceDecoder
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * M1/M2 的导出核心：图片序列（可带 M2 effect 链）+ 音频 → `Composition` → `Transformer` → MP4。
 *
 * 流程：
 * 1. IO 线程把每张源图**解码归一**（`ImageSourceDecoder`：4K 也按目标尺寸解码，避免整张大图）成 PNG；
 * 2. 按 [ExportClip.effects] 构建 effect 链（`EffectChainBuilder`，纯透传则不加 effects）；
 * 3. 主线程构造 `Transformer` 并 `start`；进度每 300ms 轮询一次（`getProgress` 到 99，完成置 100）；
 * 4. 用户取消 = 协程取消：捕获 [CancellationException] 后 `transformer.cancel()` 并删除未完成的输出文件
 *    （实测 `cancel()` 本身不回调，旧实现会留下 0 字节文件，见 `docs/notes/m1-transformer-spike.md` §6.3）；
 * 5. 失败回调映射为 [ExportOutcome.Failed]（错误码 + 技术消息，文案由 `ExportErrorMessages` 负责）。
 *
 * `@UnstableApi` 用法只出现在本文件与 `image/EffectChainBuilder`，`ui/` 不接触 Media3 类型。
 */
@OptIn(UnstableApi::class)
class ImageSequenceExporter(context: Context) {

    private val appContext = context.applicationContext

    /**
     * 执行一次导出。[onProgress] 在主线程回调：0..99 为进行中进度，100 表示完成。
     * 协程被取消时抛出 [CancellationException]，并已清理半成品输出文件。
     */
    suspend fun export(request: ExportRequest, onProgress: (Int) -> Unit = {}): ExportOutcome {
        val startedAt = SystemClock.elapsedRealtime()
        val prepared = withContext(Dispatchers.IO) { prepareClips(request) }
        val composition = buildComposition(prepared, request)
        return withContext(Dispatchers.Main.immediate) {
            runTransformer(composition, request.outputFile, startedAt, onProgress)
        }
    }

    /** 解码归一每张源图并构建 effect 链（IO 线程）。 */
    private fun prepareClips(request: ExportRequest): List<PreparedClip> {
        val missing = request.clips.firstOrNull { !it.file.exists() }
        require(missing == null) { "素材文件不存在：${missing?.label}" }
        val normalizedDir = File(appContext.filesDir, NORMALIZED_DIR)
        if (!normalizedDir.exists()) normalizedDir.mkdirs()
        return request.clips.mapIndexed { index, clip ->
            val decoded = ImageSourceDecoder.decode(DecodeRequest(clip.file, request.canvasWidth, request.canvasHeight))
            val normalized = try {
                ImageSourceDecoder.writePng(
                    decoded.bitmap,
                    File(normalizedDir, "clip-$index-${clip.file.nameWithoutExtension}.png"),
                )
            } finally {
                decoded.bitmap.recycle()
            }
            val effects = if (clip.effects.isPassthrough) {
                emptyList()
            } else {
                EffectChainBuilder.build(clip.effects, request.canvasWidth, request.canvasHeight)
            }
            PreparedClip(file = normalized, clip = clip, effects = effects)
        }
    }

    private fun buildComposition(prepared: List<PreparedClip>, request: ExportRequest): Composition {
        val imageItems = prepared.map { preparedClip ->
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(preparedClip.file))
                .setImageDurationMs(preparedClip.clip.durationMs)
                .build()
            val builder = EditedMediaItem.Builder(mediaItem).setFrameRate(request.frameRate)
            if (preparedClip.effects.isNotEmpty()) {
                builder.setEffects(Effects(emptyList(), preparedClip.effects))
            }
            builder.build()
        }
        val imageSequence = EditedMediaItemSequence.withVideoFrom(imageItems)

        val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(request.audioFile))).build()
        val audioBase = EditedMediaItemSequence.withAudioFrom(listOf(audioItem))
        val audioSequence = if (request.audioLooping) {
            audioBase.buildUpon().setIsLooping(true).build()
        } else {
            audioBase
        }
        return Composition.Builder(imageSequence, audioSequence).build()
    }

    private suspend fun runTransformer(
        composition: Composition,
        outputFile: File,
        startedAt: Long,
        onProgress: (Int) -> Unit,
    ): ExportOutcome {
        val transformer = Transformer.Builder(appContext)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .build()
        return try {
            coroutineScope {
                val ticker = launch { pollProgress(transformer, onProgress) }
                try {
                    withTimeoutOrNull(EXPORT_TIMEOUT_MS) {
                        awaitOutcome(transformer, composition, outputFile, startedAt, onProgress)
                    } ?: ExportOutcome.NoCallback(SystemClock.elapsedRealtime() - startedAt)
                } finally {
                    ticker.cancel()
                }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                runCatching { transformer.cancel() }
                outputFile.delete()
            }
            throw e
        }
    }

    private suspend fun awaitOutcome(
        transformer: Transformer,
        composition: Composition,
        outputFile: File,
        startedAt: Long,
        onProgress: (Int) -> Unit,
    ): ExportOutcome = suspendCancellableCoroutine { cont ->
        transformer.addListener(
            object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                    onProgress(PROGRESS_COMPLETE)
                    Log.i(TAG, "onCompleted elapsed=${elapsed}ms size=${exportResult.fileSizeBytes}")
                    if (cont.isActive) {
                        cont.resume(
                            ExportOutcome.Completed(buildSummary(outputFile, exportResult, elapsed)),
                        )
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                    Log.w(
                        TAG,
                        "onError elapsed=${elapsed}ms code=${exportException.errorCode} " +
                            "name=${exportException.getErrorCodeName()} message=${exportException.message}",
                    )
                    if (cont.isActive) {
                        cont.resume(
                            ExportOutcome.Failed(
                                code = exportException.errorCode,
                                codeName = exportException.getErrorCodeName(),
                                technicalMessage = exportException.message,
                                elapsedMs = elapsed,
                            ),
                        )
                    }
                }
            },
        )
        transformer.start(composition, outputFile.absolutePath)
    }

    private suspend fun pollProgress(transformer: Transformer, onProgress: (Int) -> Unit) {
        val holder = ProgressHolder()
        while (true) {
            delay(PROGRESS_POLL_MS)
            val state = transformer.getProgress(holder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                onProgress(holder.progress.coerceIn(0, MAX_POLLED_PROGRESS))
            }
        }
    }

    private fun buildSummary(outputFile: File, result: ExportResult, elapsedMs: Long): ExportSummary = ExportSummary(
        outputFile = outputFile,
        elapsedMs = elapsedMs,
        durationMs = result.approximateDurationMs,
        sizeBytes = result.fileSizeBytes,
        video = VideoInfo(
            mimeType = result.videoMimeType,
            width = result.width,
            height = result.height,
            frameCount = result.videoFrameCount,
            encoderName = result.videoEncoderName,
        ),
        audio = AudioInfo(
            mimeType = result.audioMimeType,
            sampleRate = result.sampleRate,
            channelCount = result.channelCount,
            encoderName = result.audioEncoderName,
        ),
    )

    private data class PreparedClip(
        val file: File,
        val clip: ExportClip,
        val effects: List<androidx.media3.common.Effect>,
    )

    private companion object {
        const val TAG = "MediaAppExport"
        const val NORMALIZED_DIR = "normalized"
        const val PROGRESS_POLL_MS = 300L
        const val EXPORT_TIMEOUT_MS = 120_000L
        const val MAX_POLLED_PROGRESS = 99
        const val PROGRESS_COMPLETE = 100
    }
}
