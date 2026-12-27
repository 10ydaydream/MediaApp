package com.daydreaminger.mediaapp.pipeline

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 成片取证工具：读轨道、容器时长、抽帧（M1 验收与 M2 像素核对共用）。
 *
 * 只依赖平台 `MediaExtractor` / `MediaMetadataRetriever`，不依赖 Media3 Transformer。
 * 抽帧返回的 [Bitmap] 归调用方所有，用完 `recycle()`。
 */
object ExportProbe {

    data class TrackSummary(
        val index: Int,
        val mime: String,
        val durationUs: Long,
        val width: Int,
        val height: Int,
        val sampleRate: Int,
        val channelCount: Int,
    )

    suspend fun tracks(file: File): List<TrackSummary> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            (0 until extractor.trackCount).map { index -> readTrack(extractor, index) }
        } finally {
            extractor.release()
        }
    }

    private fun readTrack(extractor: MediaExtractor, index: Int): TrackSummary {
        val format = extractor.getTrackFormat(index)
        return TrackSummary(
            index = index,
            mime = format.getString(MediaFormat.KEY_MIME).orEmpty(),
            durationUs = format.optLong(MediaFormat.KEY_DURATION, -1L),
            width = format.optInt(MediaFormat.KEY_WIDTH),
            height = format.optInt(MediaFormat.KEY_HEIGHT),
            sampleRate = format.optInt(MediaFormat.KEY_SAMPLE_RATE),
            channelCount = format.optInt(MediaFormat.KEY_CHANNEL_COUNT),
        )
    }

    /** 容器总时长（毫秒，`MediaMetadataRetriever.METADATA_KEY_DURATION`）；读不到返回 -1。 */
    suspend fun containerDurationMs(file: File): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
        } finally {
            retriever.release()
        }
    }

    /** 视频轨实际写入的样本统计（独立核对 `ExportResult.videoFrameCount`，并定位时间戳空档）。 */
    data class VideoSampleStats(
        val sampleCount: Int,
        val keyFrameCount: Int,
        val maxGapUs: Long,
        val gapsOverOneFrame: String,
    )

    suspend fun videoSampleStats(file: File, frameIntervalUs: Long): VideoSampleStats = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return@withContext VideoSampleStats(0, 0, 0L, "")
            extractor.selectTrack(trackIndex)
            collectSamples(extractor, frameIntervalUs)
        } finally {
            extractor.release()
        }
    }

    private fun collectSamples(extractor: MediaExtractor, frameIntervalUs: Long): VideoSampleStats {
        val buffer = ByteBuffer.allocateDirect(SAMPLE_BUFFER_BYTES)
        var count = 0
        var keyFrames = 0
        var previousTimeUs = -1L
        var maxGapUs = 0L
        val gaps = mutableListOf<String>()
        while (true) {
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            val timeUs = extractor.sampleTime
            if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) keyFrames++
            if (previousTimeUs >= 0) {
                val gap = timeUs - previousTimeUs
                if (gap > maxGapUs) maxGapUs = gap
                if (gap > frameIntervalUs * 3 / 2 || gap <= 0) {
                    gaps += "$previousTimeUs->$timeUs"
                }
            }
            previousTimeUs = timeUs
            count++
            if (!extractor.advance()) break
        }
        return VideoSampleStats(count, keyFrames, maxGapUs, gaps.joinToString(","))
    }

    /** 取 [atMs] 附近的关键帧（`OPTION_CLOSEST_SYNC`）；解不出来返回 `null`。 */
    suspend fun frameAt(file: File, atMs: Long): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(atMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } finally {
            retriever.release()
        }
    }

    private fun MediaFormat.optInt(key: String): Int = if (containsKey(key)) getInteger(key) else 0

    private fun MediaFormat.optLong(key: String, fallback: Long): Long =
        if (containsKey(key)) getLong(key) else fallback

    private const val SAMPLE_BUFFER_BYTES: Int = 2 * 1024 * 1024
}
