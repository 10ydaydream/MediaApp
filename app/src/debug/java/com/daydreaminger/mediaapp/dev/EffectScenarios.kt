package com.daydreaminger.mediaapp.dev

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.daydreaminger.mediaapp.image.CropRegion
import com.daydreaminger.mediaapp.image.DecodePath
import com.daydreaminger.mediaapp.image.DecodeRequest
import com.daydreaminger.mediaapp.image.ImageEffects
import com.daydreaminger.mediaapp.image.ImageSourceDecoder
import com.daydreaminger.mediaapp.image.Tint
import com.daydreaminger.mediaapp.library.TestImageLibrary
import com.daydreaminger.mediaapp.pipeline.DEFAULT_EXPORT_CANVAS_HEIGHT
import com.daydreaminger.mediaapp.pipeline.DEFAULT_EXPORT_CANVAS_WIDTH
import com.daydreaminger.mediaapp.pipeline.ExportClip
import com.daydreaminger.mediaapp.pipeline.ExportOutcome
import com.daydreaminger.mediaapp.pipeline.ExportRequest
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** M2 取证场景：效果链（分项 / 组合）、4K 解码与导出内存。 */
internal object EffectScenarios {

    private const val FULL_CLIP_MS = 12_000L

    /**
     * 四个 3 秒片段依次验证：着色 / 灰度 / 旋转 180° / 居中裁剪 2× + 文字叠加。
     */
    suspend fun effects(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val solid = assets.image("solid")
        val gradient = assets.image("gradient")
        val clips = listOf(
            ExportClip(
                file = solid.file,
                durationMs = TestImageLibrary.DURATION_MS,
                label = "着色",
                effects = ImageEffects(tint = Tint(1f, 0.5f, 0f)),
            ),
            ExportClip(
                file = gradient.file,
                durationMs = TestImageLibrary.DURATION_MS,
                label = "灰度",
                effects = ImageEffects(grayscale = true),
            ),
            ExportClip(
                file = gradient.file,
                durationMs = TestImageLibrary.DURATION_MS,
                label = "旋转180",
                effects = ImageEffects(rotationDegrees = 180f),
            ),
            ExportClip(
                file = gradient.file,
                durationMs = TestImageLibrary.DURATION_MS,
                label = "缩放2x+文字",
                effects = ImageEffects(
                    crop = CropRegion.centered(2f),
                    overlayText = "MediaApp M2",
                ),
            ),
        )
        val request = ExportRequest(
            clips = clips,
            audioFile = assets.audioFile,
            outputFile = File(exportsDir(context).apply { mkdirs() }, "m2-effects-${System.currentTimeMillis()}.mp4"),
        )
        report.appendLine(
            "clips=${clips.joinToString { "${it.label}:${it.durationMs}ms" }} total=${request.totalDurationMs}ms",
        )
        val sampled = runSampledExport(context, request)
        report.appendLine("progress=[${compressProgress(sampled.progress)}]")
        report.appendLine("memory: ${sampled.memory.summary()}")
        ExportScenarios.handleOutcome(request, sampled.outcome, report, checks)
        if (sampled.outcome !is ExportOutcome.Completed) return
        verifyClipFrames(request.outputFile, report, checks)
    }

    private suspend fun verifyClipFrames(file: File, report: StringBuilder, checks: Checks) {
        val labels = listOf("tint", "grayscale", "rotate180", "zoom+text")
        labels.forEachIndexed { index, label ->
            val atMs = 1_500L + index * TestImageLibrary.DURATION_MS
            val sampled = sampleFrame(file, atMs) { bitmap ->
                report.appendLine("frame@${atMs}ms ($label) ${bitmap.width}x${bitmap.height}")
                when (index) {
                    0 -> verifyTint(bitmap, report, checks)
                    1 -> verifyGrayscale(bitmap, report, checks)
                    2 -> verifyRotate180(bitmap, report, checks)
                    else -> verifyZoomAndText(bitmap, report, checks)
                }
            }
            if (!sampled) checks.check("抽帧 $label@${atMs}ms", false)
        }
    }

    /** solid + tint(1, 0.5, 0)：0xFF1E88E5 → (30, 68, 0)。 */
    private fun verifyTint(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val center = Pixels.sample(bitmap, bitmap.width / 2, bitmap.height / 2)
        report.appendLine("  tint center=${Pixels.hex(center)} ${Pixels.rgb(center)} expected≈(30,68,0)")
        val ok = Pixels.nearRgb(center, 30, 68, 0, DEFAULT_COLOR_TOLERANCE)
        checks.check("着色(G×0.5) 后中心约 (30,68,0)", ok, "${Pixels.rgb(center)}")
    }

    /** gradient + 灰度：左右取样 R≈G≈B，且蓝端（右）亮度高于红端（左）。 */
    private fun verifyGrayscale(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val left = Pixels.sample(bitmap, bitmap.width * 5 / 100, bitmap.height / 2)
        val right = Pixels.sample(bitmap, bitmap.width * 95 / 100, bitmap.height / 2)
        report.appendLine(
            "  gray left=${Pixels.hex(left)} ${Pixels.rgb(left)} right=${Pixels.hex(right)} " +
                "${Pixels.rgb(right)}",
        )
        val close = Pixels.channelsClose(left, 10) && Pixels.channelsClose(right, 10)
        checks.check("灰度后左右取样 R≈G≈B", close, "left=${Pixels.rgb(left)} right=${Pixels.rgb(right)}")
        checks.check(
            "灰度右端（原蓝）比左端（原红）亮",
            Pixels.red(right) > Pixels.red(left) + 8,
            "leftR=${Pixels.red(left)} rightR=${Pixels.red(right)}",
        )
    }

    /** gradient + 旋转 180°：左端变成原来的蓝端、右端变成原来的红端。 */
    private fun verifyRotate180(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val left = Pixels.sample(bitmap, bitmap.width * 5 / 100, bitmap.height / 2)
        val right = Pixels.sample(bitmap, bitmap.width * 95 / 100, bitmap.height / 2)
        report.appendLine("  rotate180 left=${Pixels.hex(left)} right=${Pixels.hex(right)}")
        checks.check("旋转 180 后左端偏蓝", Pixels.blue(left) > Pixels.red(left) + 40, "left=${Pixels.hex(left)}")
        checks.check("旋转 180 后右端偏红", Pixels.red(right) > Pixels.blue(right) + 40, "right=${Pixels.hex(right)}")
    }

    /**
     * gradient + 居中裁剪 2×（源图 x∈[0.25,0.75] 放大铺满画布）+ 底部白色文字。
     * 期望：中心 (130,97,141)、左端 (174,79,101)、右端 (85,114,180)，底部有白色像素。
     */
    private fun verifyZoomAndText(bitmap: Bitmap, report: StringBuilder, checks: Checks) {
        val left = Pixels.sample(bitmap, bitmap.width * 5 / 100, bitmap.height / 2)
        val center = Pixels.sample(bitmap, bitmap.width / 2, bitmap.height / 2)
        val right = Pixels.sample(bitmap, bitmap.width * 95 / 100, bitmap.height / 2)
        report.appendLine("  zoom left=${Pixels.rgb(left)} center=${Pixels.rgb(center)} right=${Pixels.rgb(right)}")
        checks.check("缩放中心 ≈ (130,97,141)", Pixels.nearRgb(center, 130, 97, 141, 35), "${Pixels.rgb(center)}")
        checks.check("缩放左端 ≈ (174,79,101)", Pixels.nearRgb(left, 174, 79, 101, 35), "${Pixels.rgb(left)}")
        checks.check("缩放右端 ≈ (85,114,180)", Pixels.nearRgb(right, 85, 114, 180, 35), "${Pixels.rgb(right)}")
        val brightBottom = countBright(bitmap, xRange = 120..520, yRange = 250..350, threshold = 190)
        val brightTopLeft = countBright(bitmap, xRange = 0..40, yRange = 0..40, threshold = 190)
        report.appendLine("  text brightBottom=$brightBottom brightTopLeft=$brightTopLeft")
        checks.check("底部出现白色叠加文字", brightBottom > 100, "brightBottom=$brightBottom")
        checks.check("顶部无叠加文字", brightTopLeft == 0, "brightTopLeft=$brightTopLeft")
    }

    /**
     * 同一张渐变图叠加全部效果：灰度 → 着色(1, 0.85, 0.6) → 居中裁剪 1.5× → 旋转 180° → 文字。
     * 期望：左端约 (115,98,69)、右端约 (99,84,59)，R>G>B 且 G/R≈0.85、B/R≈0.60，底部有白色文字。
     */
    suspend fun combo(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val gradient = assets.image("gradient")
        val effects = ImageEffects(
            crop = CropRegion.centered(1.5f),
            rotationDegrees = 180f,
            grayscale = true,
            tint = Tint(1f, 0.85f, 0.6f),
            overlayText = "MediaApp M2",
        )
        val request = ExportRequest(
            clips = listOf(ExportClip(gradient.file, FULL_CLIP_MS, "组合效果", effects)),
            audioFile = assets.audioFile,
            outputFile = File(exportsDir(context).apply { mkdirs() }, "m2-combo-${System.currentTimeMillis()}.mp4"),
        )
        val sampled = runSampledExport(context, request)
        report.appendLine("progress=[${compressProgress(sampled.progress)}]")
        report.appendLine("memory: ${sampled.memory.summary()}")
        ExportScenarios.handleOutcome(request, sampled.outcome, report, checks)
        if (sampled.outcome !is ExportOutcome.Completed) return
        val sampledFrame = sampleFrame(request.outputFile, 6_000L) { bitmap ->
            report.appendLine("frame@6000ms (combo) ${bitmap.width}x${bitmap.height}")
            val left = Pixels.sample(bitmap, bitmap.width * 5 / 100, bitmap.height / 2)
            val right = Pixels.sample(bitmap, bitmap.width * 95 / 100, bitmap.height / 2)
            report.appendLine(
                "  combo left=${Pixels.rgb(left)} right=${Pixels.rgb(right)} " +
                    "expected≈(115,98,69)/(99,84,59)",
            )
            val orderOk = Pixels.red(left) > Pixels.green(left) &&
                Pixels.green(left) > Pixels.blue(left) &&
                Pixels.red(right) > Pixels.green(right) &&
                Pixels.green(right) > Pixels.blue(right)
            checks.check("组合：左右都满足 R>G>B", orderOk, "left=${Pixels.rgb(left)} right=${Pixels.rgb(right)}")
            val ratioOk = tintRatiosOk(left) && tintRatiosOk(right)
            checks.check(
                "组合：着色比例 G/R≈0.85、B/R≈0.60",
                ratioOk,
                "left=${Pixels.rgb(left)} right=${Pixels.rgb(right)}",
            )
            checks.check(
                "组合：旋转 180 后左端比右端亮",
                Pixels.red(left) > Pixels.red(right) + 5,
                "leftR=${Pixels.red(left)} rightR=${Pixels.red(right)}",
            )
            val brightBottom = countBright(bitmap, xRange = 120..520, yRange = 250..350, threshold = 190)
            report.appendLine("  combo brightBottom=$brightBottom")
            checks.check("组合：底部出现白色叠加文字", brightBottom > 100, "brightBottom=$brightBottom")
        }
        if (!sampledFrame) checks.check("组合：抽帧 @6000ms", false)
    }

    private fun tintRatiosOk(argb: Int): Boolean {
        val red = Pixels.red(argb)
        val green = Pixels.green(argb)
        val blue = Pixels.blue(argb)
        if (red <= 20) return false
        val greenRatio = green.toFloat() / red
        val blueRatio = blue.toFloat() / red
        return abs(greenRatio - 0.85f) <= 0.12f && abs(blueRatio - 0.60f) <= 0.12f
    }

    /** 3840×2160 输入：解码就压到 640×360，导出 12s，记录峰值内存。 */
    suspend fun largeImage(context: Context, report: StringBuilder, checks: Checks) {
        val assets = ensureDefaultAssets(context, report)
        val large = withContext(Dispatchers.IO) { TestImageLibrary.ensureLargeTestImage(context) }
        val decoded = withContext(Dispatchers.IO) {
            ImageSourceDecoder.decode(
                DecodeRequest(large.file, DEFAULT_EXPORT_CANVAS_WIDTH, DEFAULT_EXPORT_CANVAS_HEIGHT),
            )
        }
        try {
            report.appendLine(
                "large file=${large.file.name} size=${large.file.length()}B " +
                    "declared=${large.width}x${large.height}",
            )
            report.appendLine(
                "decoded source=${decoded.sourceWidth}x${decoded.sourceHeight} " +
                    "target=${decoded.targetWidth}x${decoded.targetHeight} sampleSize=${decoded.sampleSize} " +
                    "rotation=${decoded.rotationDegrees} path=${decoded.path}",
            )
            checks.check(
                "4K 源尺寸为 3840x2160",
                decoded.sourceWidth == 3840 && decoded.sourceHeight == 2160,
                "${decoded.sourceWidth}x${decoded.sourceHeight}",
            )
            checks.check(
                "4K 解码目标压到 640x360",
                decoded.targetWidth == 640 && decoded.targetHeight == 360,
                "${decoded.targetWidth}x${decoded.targetHeight}",
            )
            checks.check("API 28+ 走 ImageDecoder", decoded.path == DecodePath.IMAGE_DECODER, "${decoded.path}")
        } finally {
            decoded.bitmap.recycle()
        }
        val request = ExportRequest(
            clips = listOf(
                ExportClip(
                    file = large.file,
                    durationMs = FULL_CLIP_MS,
                    label = "4K 水平渐变",
                    effects = ImageEffects.NONE,
                ),
            ),
            audioFile = assets.audioFile,
            outputFile = File(exportsDir(context).apply { mkdirs() }, "m2-4k-${System.currentTimeMillis()}.mp4"),
        )
        report.appendLine("4k export output=${request.outputFile.absolutePath}")
        val sampled = runSampledExport(context, request)
        report.appendLine("progress=[${compressProgress(sampled.progress)}]")
        report.appendLine("memory: ${sampled.memory.summary()}")
        ExportScenarios.handleOutcome(request, sampled.outcome, report, checks)
        val normalized = File(
            context.filesDir,
            "normalized/clip-0-${large.file.nameWithoutExtension}.png",
        )
        val bounds = withContext(Dispatchers.IO) {
            BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { options ->
                BitmapFactory.decodeFile(normalized.absolutePath, options)
            }
        }
        report.appendLine(
            "normalized=${normalized.name} exists=${normalized.exists()} " +
                "bounds=${bounds.outWidth}x${bounds.outHeight} size=${normalized.length()}B",
        )
        checks.check(
            "归一化中间图是 640x360",
            bounds.outWidth == 640 && bounds.outHeight == 360,
            "${bounds.outWidth}x${bounds.outHeight}",
        )
        checks.check(
            "4K 导出峰值 PSS < 300MB",
            sampled.memory.peakKb < 300L * 1024,
            "peakPssKb=${sampled.memory.peakKb}",
        )
    }

    private fun countBright(bitmap: Bitmap, xRange: IntRange, yRange: IntRange, threshold: Int): Int {
        var count = 0
        for (y in yRange step 2) {
            for (x in xRange step 2) {
                if (Pixels.luminance(Pixels.sample(bitmap, x, y)) > threshold) count++
            }
        }
        return count
    }
}
