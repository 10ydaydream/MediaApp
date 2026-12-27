package com.daydreaminger.mediaapp.pipeline

import com.daydreaminger.mediaapp.image.ImageEffects
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportModelsTest {

    private val clipA = ExportClip(File("a.png"), durationMs = 3_000, label = "A")
    private val clipB = ExportClip(File("b.png"), durationMs = 4_500, label = "B")

    @Test
    fun `request defaults match the M1 canvas and frame rate`() {
        val request = ExportRequest(listOf(clipA), File("audio.wav"), File("out.mp4"))
        assertEquals(30, request.frameRate)
        assertEquals(640, request.canvasWidth)
        assertEquals(360, request.canvasHeight)
        assertFalse(request.audioLooping)
        assertEquals(ImageEffects.NONE, clipA.effects)
    }

    @Test
    fun `request total duration sums clip durations in order`() {
        val request = ExportRequest(listOf(clipA, clipB), File("audio.wav"), File("out.mp4"))
        assertEquals(7_500L, request.totalDurationMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects empty clips`() {
        ExportRequest(emptyList(), File("audio.wav"), File("out.mp4"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects non positive frame rate`() {
        ExportRequest(listOf(clipA), File("audio.wav"), File("out.mp4"), frameRate = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects non positive canvas`() {
        ExportRequest(listOf(clipA), File("audio.wav"), File("out.mp4"), canvasWidth = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `clip rejects non positive duration`() {
        ExportClip(File("a.png"), durationMs = 0, label = "A")
    }

    @Test
    fun `outcome variants carry their payload`() {
        val summary = ExportSummary(
            outputFile = File("out.mp4"),
            elapsedMs = 2_800,
            durationMs = 11_966,
            sizeBytes = 602_405,
            video = VideoInfo("video/avc", 640, 360, 360, "encoder"),
            audio = AudioInfo("audio/mp4a-latm", 22_050, 1, "aac"),
        )
        val completed = ExportOutcome.Completed(summary)
        assertEquals(602_405L, completed.summary.sizeBytes)
        val failed = ExportOutcome.Failed(2005, "ERROR_CODE_IO_FILE_NOT_FOUND", "Asset loader error", 231)
        assertEquals(2005, failed.code)
        assertEquals(231L, failed.elapsedMs)
        assertEquals(15_000L, ExportOutcome.NoCallback(15_000).elapsedMs)
    }

    @Test
    fun `ui state only allows opening output outside of running exports`() {
        val idle = ExportUiState()
        assertEquals(ExportStatus.IDLE, idle.status)
        assertFalse(idle.isRunning)
        assertFalse(idle.canOpenOutput)

        val output = ExportOutput(
            file = File("out.mp4"),
            fileName = "out.mp4",
            sizeBytes = 1_000,
            durationMs = 12_000,
            width = 640,
            height = 360,
            videoMimeType = "video/avc",
            audioMimeType = "audio/mp4a-latm",
        )
        assertTrue(ExportUiState(ExportStatus.SUCCEEDED, 100, "导出成功", output).canOpenOutput)
        assertFalse(ExportUiState(ExportStatus.RUNNING, 30, "正在导出视频…", output).canOpenOutput)
        assertTrue(ExportUiState(ExportStatus.RUNNING, 30, "正在导出视频…").isRunning)
    }
}
