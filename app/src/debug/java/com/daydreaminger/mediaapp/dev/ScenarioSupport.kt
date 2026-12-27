package com.daydreaminger.mediaapp.dev

import android.content.Context
import android.graphics.Bitmap
import android.os.Debug
import android.util.Log
import com.daydreaminger.mediaapp.library.TestImage
import com.daydreaminger.mediaapp.library.TestImageLibrary
import com.daydreaminger.mediaapp.library.ToneLibrary
import com.daydreaminger.mediaapp.pipeline.ExportClip
import com.daydreaminger.mediaapp.pipeline.ExportNaming
import com.daydreaminger.mediaapp.pipeline.ExportOutcome
import com.daydreaminger.mediaapp.pipeline.ExportProbe
import com.daydreaminger.mediaapp.pipeline.ExportRequest
import com.daydreaminger.mediaapp.pipeline.ImageSequenceExporter
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val TAG_SCENARIO = "MediaAppScenario"
internal const val AUDIO_ID = "demo-e5"
internal const val SCENARIO_TIMEOUT_MS = 120_000L
internal const val DEFAULT_COLOR_TOLERANCE = 28

/** 场景断言收集器：逐条记录 `[PASS]` / `[FAIL]`，最后统计失败数。 */
internal class Checks(private val report: StringBuilder) {

    var failures: Int = 0
        private set

    fun check(name: String, condition: Boolean, detail: String = "") {
        if (!condition) failures++
        val tag = if (condition) "PASS" else "FAIL"
        val suffix = if (detail.isEmpty()) "" else " — $detail"
        report.appendLine("[$tag] $name$suffix")
    }

    fun note(text: String) {
        report.appendLine("       $text")
    }
}

/** 轮询 `Debug.getPss()` 记录导出期间的内存（KB，PSS 为整进程口径）。 */
internal class MemorySampler {

    private var job: Job? = null

    var startKb: Long = 0
        private set

    var peakKb: Long = 0
        private set

    var endKb: Long = 0
        private set

    fun start(scope: CoroutineScope) {
        startKb = Debug.getPss()
        peakKb = startKb
        job = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val pss = Debug.getPss()
                if (pss > peakKb) peakKb = pss
                delay(POLL_MS)
            }
        }
    }

    suspend fun stop() {
        job?.cancel()
        job?.join()
        endKb = Debug.getPss()
    }

    fun summary(): String {
        val runtime = Runtime.getRuntime()
        val javaUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / MB
        val javaMaxMb = runtime.maxMemory() / MB
        val nativeMb = Debug.getNativeHeapAllocatedSize() / MB
        return "pssKb start=$startKb peak=$peakKb end=$endKb; " +
            "javaUsedMb=$javaUsedMb javaMaxMb=$javaMaxMb nativeAllocMb=$nativeMb"
    }

    private companion object {
        const val POLL_MS = 100L
        const val MB = 1024L * 1024L
    }
}

/** 一次带内存采样的导出结果。 */
internal class SampledExport(
    val outcome: ExportOutcome,
    val memory: MemorySampler,
    val progress: List<Int>,
)

/** 导出期像素采样与颜色比较。 */
internal object Pixels {

    fun red(argb: Int): Int = (argb shr 16) and 0xFF

    fun green(argb: Int): Int = (argb shr 8) and 0xFF

    fun blue(argb: Int): Int = argb and 0xFF

    fun hex(argb: Int): String = "0x%08X".format(argb)

    fun rgb(argb: Int): String = "(${red(argb)},${green(argb)},${blue(argb)})"

    fun luminance(argb: Int): Int = (red(argb) * 299 + green(argb) * 587 + blue(argb) * 114) / 1000

    fun near(actual: Int, expected: Int, tolerance: Int): Boolean = abs(red(actual) - red(expected)) <= tolerance &&
        abs(green(actual) - green(expected)) <= tolerance &&
        abs(blue(actual) - blue(expected)) <= tolerance

    fun nearRgb(actual: Int, red: Int, green: Int, blue: Int, tolerance: Int): Boolean =
        abs(red(actual) - red) <= tolerance &&
            abs(green(actual) - green) <= tolerance &&
            abs(blue(actual) - blue) <= tolerance

    /** R/G/B 三通道是否基本相等（灰度判据）。 */
    fun channelsClose(actual: Int, tolerance: Int): Boolean = abs(red(actual) - green(actual)) <= tolerance &&
        abs(green(actual) - blue(actual)) <= tolerance

    fun sample(bitmap: Bitmap, x: Int, y: Int): Int = bitmap.getPixel(
        x.coerceIn(0, bitmap.width - 1),
        y.coerceIn(0, bitmap.height - 1),
    )
}

/** 默认素材：4 张测试图（3s×4）+ `demo-e5` 12s 音轨。 */
internal data class ExportAssets(
    val images: List<TestImage>,
    val audioFile: File,
    val clips: List<ExportClip>,
) {
    fun image(id: String): TestImage = images.first { it.spec.id == id }
}

internal suspend fun ensureDefaultAssets(context: Context, report: StringBuilder): ExportAssets =
    withContext(Dispatchers.IO) {
        val images = TestImageLibrary.ensureTestImages(context)
        val tracks = ToneLibrary.ensureDemoTracks(context)
        val audio = tracks.firstOrNull { it.mediaId == AUDIO_ID } ?: tracks.lastOrNull()
            ?: error("示例音轨生成失败")
        val clips = images.map { ExportClip(it.file, it.spec.durationMs, it.spec.title) }
        report.appendLine("audio=${audio.file.name} size=${audio.file.length()}B exists=${audio.file.exists()}")
        val imageSummary = images.joinToString { "${it.spec.id}:${it.width}x${it.height}:${it.file.length()}B" }
        report.appendLine("images=[$imageSummary] totalDurationMs=${TestImageLibrary.totalDurationMs()}")
        ExportAssets(images, audio.file, clips)
    }

internal fun exportsDir(context: Context): File = File(context.filesDir, ExportNaming.EXPORTS_DIR)

/** 目录快照：文件名 → 字节数（按文件名排序，便于报告比对）。 */
internal fun snapshotDir(dir: File): Map<String, Long> = dir.listFiles().orEmpty()
    .sortedBy { it.name }
    .associate { it.name to it.length() }

internal fun formatFiles(files: Map<String, Long>): String =
    if (files.isEmpty()) "[]" else files.entries.joinToString(prefix = "[", postfix = "]") { "${it.key}:${it.value}" }

/** 连续重复的进度只保留一次：`24,24,24,45` → `24,45`。 */
internal fun compressProgress(values: List<Int>): String {
    if (values.isEmpty()) return "(none)"
    val distinct = mutableListOf<Int>()
    values.forEach { value -> if (distinct.lastOrNull() != value) distinct += value }
    return distinct.joinToString(",")
}

/** 带内存采样的导出（进度回调整理成压缩序列）。 */
internal suspend fun runSampledExport(context: Context, request: ExportRequest): SampledExport = coroutineScope {
    val memory = MemorySampler()
    memory.start(this)
    val progress = mutableListOf<Int>()
    val outcome = try {
        ImageSequenceExporter(context).export(request) { percent -> progress += percent }
    } finally {
        memory.stop()
    }
    SampledExport(outcome, memory, progress)
}

/**
 * 抽一帧（`OPTION_CLOSEST_SYNC`）交给 [block] 处理，用完释放位图；抽帧失败返回 `false`。
 */
internal suspend fun sampleFrame(file: File, atMs: Long, block: (Bitmap) -> Unit): Boolean {
    val bitmap = ExportProbe.frameAt(file, atMs) ?: return false
    return try {
        block(bitmap)
        true
    } finally {
        bitmap.recycle()
    }
}

/** 写报告文件并逐行打 logcat。 */
internal fun flushReport(context: Context, scenario: String, report: StringBuilder) {
    val dir = File(context.filesDir, "reports").apply { mkdirs() }
    File(dir, "$scenario.txt").writeText(report.toString())
    report.lineSequence().filter { it.isNotBlank() }.forEach { Log.i(TAG_SCENARIO, it) }
}
