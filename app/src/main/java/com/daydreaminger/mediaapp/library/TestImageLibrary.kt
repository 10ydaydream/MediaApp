package com.daydreaminger.mediaapp.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream

/** M1 的四类运行时测试图（不往仓库塞二进制素材，沿用 `ToneLibrary` 的做法）。 */
enum class TestPattern { SOLID, GRADIENT, CHECKERBOARD, TEXT }

/** 测试图规格（纯数据，可 JVM 单测）。[durationMs] 是它在视频里的显示时长。 */
data class TestImageSpec(
    val id: String,
    val title: String,
    val pattern: TestPattern,
    val durationMs: Long,
) {
    init {
        require(durationMs > 0) { "durationMs 必须 > 0，实际为 $durationMs" }
    }
}

/** 生成好的测试图：文件 + 像素尺寸。 */
data class TestImage(
    val spec: TestImageSpec,
    val file: File,
    val width: Int,
    val height: Int,
)

/**
 * M1/M2 的测试图素材库（运行时生成 PNG 到 `filesDir/test-images/`，幂等）。
 *
 * 图案的特征色是**取证约定**（`docs/evidence/m1.md`、`docs/evidence/m2.md` 按这些值断言）：
 * - `solid-blue`：整张 `0xFF1E88E5`；
 * - `gradient`：左 `0xFFE53935` → 右 `0xFF1E88E5` 的水平线性渐变；
 * - `checkerboard`：16 列棋盘格（每格 `width / 16` 像素），左上角起 `(row + col) % 2 == 0` 为黑；
 * - `text`：底色 `0xFFF5F5F5`，居中深色文字 `MediaApp M1`（`0xFF212121`）。
 */
object TestImageLibrary {

    const val WIDTH = 640
    const val HEIGHT = 360
    const val DURATION_MS = 3_000L

    const val LARGE_WIDTH = 3840
    const val LARGE_HEIGHT = 2160

    val SOLID_ARGB: Int = 0xFF1E88E5.toInt()
    val GRADIENT_START_ARGB: Int = 0xFFE53935.toInt()
    val GRADIENT_END_ARGB: Int = 0xFF1E88E5.toInt()
    val CHECKER_LIGHT_ARGB: Int = 0xFFFFFFFF.toInt()
    val CHECKER_DARK_ARGB: Int = 0xFF000000.toInt()
    val TEXT_BG_ARGB: Int = 0xFFF5F5F5.toInt()
    val TEXT_FG_ARGB: Int = 0xFF212121.toInt()

    private const val DIR = "test-images"
    private const val CHECKER_COLUMNS = 16
    private const val TEXT_SAMPLE = "MediaApp M1"

    /** 默认 4 张：纯色 / 水平渐变 / 棋盘格 / 带文字，各 3 秒（合计 12 秒）。 */
    val SPECS: List<TestImageSpec> = listOf(
        TestImageSpec("solid", "纯色", TestPattern.SOLID, DURATION_MS),
        TestImageSpec("gradient", "水平渐变", TestPattern.GRADIENT, DURATION_MS),
        TestImageSpec("checkerboard", "棋盘格", TestPattern.CHECKERBOARD, DURATION_MS),
        TestImageSpec("text", "带文字", TestPattern.TEXT, DURATION_MS),
    )

    /** M2 的 4K 输入（3840×2160，水平渐变），不在默认导出素材里，仅 4K 解码/内存验证用。 */
    val LARGE_SPEC: TestImageSpec =
        TestImageSpec("large-gradient", "4K 水平渐变", TestPattern.GRADIENT, DURATION_MS)

    fun totalDurationMs(specs: List<TestImageSpec> = SPECS): Long = specs.sumOf { it.durationMs }

    fun ensureTestImages(context: Context): List<TestImage> =
        SPECS.map { spec -> ensureImage(context, spec, WIDTH, HEIGHT) }

    fun ensureLargeTestImage(context: Context): TestImage =
        ensureImage(context.applicationContext, LARGE_SPEC, LARGE_WIDTH, LARGE_HEIGHT)

    private fun ensureImage(context: Context, spec: TestImageSpec, width: Int, height: Int): TestImage {
        val dir = File(context.filesDir, DIR)
        val file = File(dir, "test-image-${spec.id}-${width}x$height.png")
        if (!file.exists() || file.length() == 0L) {
            if (!dir.exists()) dir.mkdirs()
            val bitmap = render(spec.pattern, width, height)
            try {
                FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            } finally {
                bitmap.recycle()
            }
        }
        return TestImage(spec, file, width, height)
    }

    private fun render(pattern: TestPattern, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        when (pattern) {
            TestPattern.SOLID -> canvas.drawColor(SOLID_ARGB)
            TestPattern.GRADIENT -> drawGradient(canvas, width, height)
            TestPattern.CHECKERBOARD -> drawCheckerboard(canvas, width, height)
            TestPattern.TEXT -> drawText(canvas, width, height)
        }
        return bitmap
    }

    private fun drawGradient(canvas: Canvas, width: Int, height: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                0f,
                GRADIENT_START_ARGB,
                GRADIENT_END_ARGB,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    private fun drawCheckerboard(canvas: Canvas, width: Int, height: Int) {
        canvas.drawColor(CHECKER_LIGHT_ARGB)
        val cell = (width / CHECKER_COLUMNS).coerceAtLeast(1)
        val paint = Paint().apply { color = CHECKER_DARK_ARGB }
        val rows = (height + cell - 1) / cell
        for (row in 0 until rows) {
            for (col in 0 until CHECKER_COLUMNS) {
                if ((row + col) % 2 == 0) {
                    val left = (col * cell).toFloat()
                    val top = (row * cell).toFloat()
                    canvas.drawRect(
                        left,
                        top,
                        minOf(left + cell, width.toFloat()),
                        minOf(top + cell, height.toFloat()),
                        paint,
                    )
                }
            }
        }
    }

    private fun drawText(canvas: Canvas, width: Int, height: Int) {
        canvas.drawColor(TEXT_BG_ARGB)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_FG_ARGB
            textSize = height * 0.18f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val baseline = height / 2f - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
        canvas.drawText(TEXT_SAMPLE, width / 2f, baseline, paint)
    }
}
