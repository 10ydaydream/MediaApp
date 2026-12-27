package com.daydreaminger.mediaapp.pipeline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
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
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * M1 图片输入 spike 的导出请求（spike 骨架；M1 正式阶段会演化成 `ExportConfig`）。
 *
 * - [audioFile] 可以是任意音频文件；`error` 场景故意指向不存在的文件来观察 `onError`。
 * - [cancelAfterMs] 非空时，`start` 之后延时若干毫秒调用 `Transformer.cancel()`（只用于取消场景）。
 */
data class ExportRequest(
    val audioFile: File,
    val outputFile: File,
    val specs: List<StillFrameSpec> = SpikeStills.DEFAULT,
    val frameRate: Int = SpikeStills.FRAME_RATE,
    val audioLooping: Boolean = false,
    val cancelAfterMs: Long? = null,
)

/** 导出结果：完成 / 失败 / 超时内没有任何回调（取消场景用它回答「到底有没有回调」）。 */
sealed interface ExportOutcome {
    val elapsedMs: Long

    data class Completed(val result: ExportResult, override val elapsedMs: Long) : ExportOutcome

    data class Failed(
        val exception: ExportException,
        val partialResult: ExportResult?,
        override val elapsedMs: Long,
    ) : ExportOutcome

    data class NoCallback(override val elapsedMs: Long) : ExportOutcome
}

/** `MediaExtractor` 读到的一条轨道（只取取证需要的字段）。 */
data class TrackInfo(
    val index: Int,
    val mime: String,
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val sampleRate: Int,
    val channelCount: Int,
)

/** 抽帧取中心像素的结果（用于确认图片顺序）。 */
data class SampledFrame(
    val atMs: Long,
    val argb: Int,
    val colorName: String,
)

/** 导出文件的取证结果：轨道 + 容器时长 + 抽帧颜色。 */
data class MediaProbe(
    val tracks: List<TrackInfo>,
    val containerDurationMs: Long,
    val frames: List<SampledFrame>,
)

/**
 * M1 spike 的导出骨架：3 张运行时生成的静帧 + 一段本地 WAV → `Composition` → `Transformer` → MP4。
 *
 * 设计边界：
 * - 所有 `@UnstableApi` 用法集中在本文件与 [SpikeRunner]，`ui/` / `playback/` 不接触 Media3 类型；
 * - 纯逻辑（规格、颜色分类）在 [StillFrameSpec] 里，可 JVM 单测；平台导出只能真机验证（见 `docs/notes/m1-transformer-spike.md`）；
 * - 签名均按 `media3-transformer:1.11.1` 的实际 AAR 核对（见 `design.md` §4）。
 */
@OptIn(UnstableApi::class)
class ImageSequenceExporter(context: Context) {

    private val appContext = context.applicationContext

    /** 跑一次导出。协程本身可在主线程直接 `await`（内部切到 `Dispatchers.Main.immediate` 构造 Transformer）。 */
    suspend fun export(request: ExportRequest): ExportOutcome {
        val stillFiles = withContext(Dispatchers.IO) { ensureStillFrames(request.specs) }
        val composition = buildComposition(stillFiles, request)
        return withContext(Dispatchers.Main.immediate) {
            runTransformer(composition, request)
        }
    }

    private suspend fun runTransformer(composition: Composition, request: ExportRequest): ExportOutcome {
        val startedAt = SystemClock.elapsedRealtime()
        val transformer = Transformer.Builder(appContext)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .build()
        return coroutineScope {
            val ticker = launch { logProgress(transformer) }
            val canceller = request.cancelAfterMs?.let { delayMs ->
                launch {
                    delay(delayMs)
                    Log.i(TAG, "cancel() 调用（start 后 ${delayMs}ms）")
                    transformer.cancel()
                }
            }
            val timeoutMs = if (request.cancelAfterMs != null) CANCEL_TIMEOUT_MS else EXPORT_TIMEOUT_MS
            val outcome = withTimeoutOrNull(timeoutMs) {
                awaitOutcome(transformer, composition, request.outputFile, startedAt)
            }
            ticker.cancel()
            canceller?.cancel()
            outcome ?: ExportOutcome.NoCallback(SystemClock.elapsedRealtime() - startedAt)
        }
    }

    private suspend fun awaitOutcome(
        transformer: Transformer,
        composition: Composition,
        outputFile: File,
        startedAt: Long,
    ): ExportOutcome = suspendCancellableCoroutine { cont ->
        transformer.addListener(
            object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                    val approxMs = exportResult.approximateDurationMs
                    val size = exportResult.fileSizeBytes
                    Log.i(TAG, "onCompleted elapsed=${elapsed}ms approxMs=$approxMs size=$size")
                    if (cont.isActive) cont.resume(ExportOutcome.Completed(exportResult, elapsed))
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    val elapsed = SystemClock.elapsedRealtime() - startedAt
                    Log.e(
                        TAG,
                        "onError elapsed=${elapsed}ms code=${exportException.errorCode} " +
                            "name=${exportException.getErrorCodeName()} message=${exportException.message}",
                    )
                    if (cont.isActive) cont.resume(ExportOutcome.Failed(exportException, exportResult, elapsed))
                }
            },
        )
        transformer.start(composition, outputFile.absolutePath)
    }

    private suspend fun logProgress(transformer: Transformer) {
        val holder = ProgressHolder()
        while (true) {
            delay(PROGRESS_POLL_MS)
            val state = transformer.getProgress(holder)
            Log.d(TAG, "progress state=${progressStateName(state)} value=${holder.progress}")
        }
    }

    private fun progressStateName(state: Int): String = when (state) {
        Transformer.PROGRESS_STATE_NOT_STARTED -> "NOT_STARTED"
        Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY -> "WAITING_FOR_AVAILABILITY"
        Transformer.PROGRESS_STATE_AVAILABLE -> "AVAILABLE"
        Transformer.PROGRESS_STATE_UNAVAILABLE -> "UNAVAILABLE"
        else -> "UNKNOWN($state)"
    }

    private fun ensureStillFrames(specs: List<StillFrameSpec>): List<File> {
        val dir = File(appContext.filesDir, STILLS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return specs.mapIndexed { index, spec -> ensureStillFrame(dir, index, spec) }
    }

    private fun ensureStillFrame(dir: File, index: Int, spec: StillFrameSpec): File {
        val file = File(dir, "still-$index-${spec.name}.png")
        if (file.exists() && file.length() > 0L) return file
        val bitmap = Bitmap.createBitmap(SpikeStills.WIDTH, SpikeStills.HEIGHT, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(spec.argb)
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    private fun buildComposition(stillFiles: List<File>, request: ExportRequest): Composition {
        val imageItems = stillFiles.zip(request.specs).map { (file, spec) ->
            buildStillItem(file, spec, request.frameRate)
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

    private fun buildStillItem(file: File, spec: StillFrameSpec, frameRate: Int): EditedMediaItem {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(file))
            .setImageDurationMs(spec.durationMs)
            .build()
        return EditedMediaItem.Builder(mediaItem)
            .setFrameRate(frameRate)
            .build()
    }

    /** 取证：读导出文件的轨道 / 时长，并在 [sampleTimesMs] 各时刻抽一帧取中心像素。 */
    suspend fun probe(file: File, sampleTimesMs: List<Long>): MediaProbe = withContext(Dispatchers.IO) {
        val (containerDurationMs, frames) = readMetadata(file, sampleTimesMs)
        MediaProbe(
            tracks = readTracks(file),
            containerDurationMs = containerDurationMs,
            frames = frames,
        )
    }

    private fun readTracks(file: File): List<TrackInfo> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            return (0 until extractor.trackCount).map { index -> readTrack(extractor, index) }
        } finally {
            extractor.release()
        }
    }

    private fun readTrack(extractor: MediaExtractor, index: Int): TrackInfo {
        val format = extractor.getTrackFormat(index)
        return TrackInfo(
            index = index,
            mime = format.getString(MediaFormat.KEY_MIME).orEmpty(),
            durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                -1L
            },
            width = format.optInt(MediaFormat.KEY_WIDTH),
            height = format.optInt(MediaFormat.KEY_HEIGHT),
            sampleRate = format.optInt(MediaFormat.KEY_SAMPLE_RATE),
            channelCount = format.optInt(MediaFormat.KEY_CHANNEL_COUNT),
        )
    }

    private fun MediaFormat.optInt(key: String): Int = if (containsKey(key)) getInteger(key) else 0

    private fun readMetadata(file: File, sampleTimesMs: List<Long>): Pair<Long, List<SampledFrame>> {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: -1L
            val frames = sampleTimesMs.map { atMs -> sampleFrame(retriever, atMs) }
            return durationMs to frames
        } finally {
            retriever.release()
        }
    }

    private fun sampleFrame(retriever: MediaMetadataRetriever, atMs: Long): SampledFrame {
        val bitmap = retriever.getFrameAtTime(atMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: return SampledFrame(atMs, 0, "no-frame")
        return try {
            val argb = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
            SampledFrame(atMs, argb, SpikeStills.dominantColorName(argb))
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val TAG = "M1Spike"
        const val STILLS_DIR = "spike-stills"
        const val PROGRESS_POLL_MS = 300L
        const val EXPORT_TIMEOUT_MS = 120_000L
        const val CANCEL_TIMEOUT_MS = 15_000L
    }
}
