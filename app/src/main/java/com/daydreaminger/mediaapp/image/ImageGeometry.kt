package com.daydreaminger.mediaapp.image

import kotlin.math.roundToInt

/** 像素尺寸（纯数据）。 */
data class PixelSize(val width: Int, val height: Int) {
    init {
        require(width > 0) { "width 必须 > 0，实际为 $width" }
        require(height > 0) { "height 必须 > 0，实际为 $height" }
    }
}

/**
 * 图片尺寸 / EXIF 的纯计算（无 Android 依赖，可 JVM 单测）。
 *
 * 约定：输入宽高均为正数；[exifRotationDegrees] 的入参是 EXIF Orientation 常量值
 * （按 `android.media.ExifInterface` 的 1..8 定义，用字面量对齐以保持纯 Kotlin）。
 */
object ImageGeometry {

    /** 等比缩放到 `maxWidth × maxHeight` 框内的最大尺寸（不会放大）。 */
    fun fitWithin(sourceWidth: Int, sourceHeight: Int, maxWidth: Int, maxHeight: Int): PixelSize {
        require(sourceWidth > 0 && sourceHeight > 0) { "源尺寸必须 > 0：${sourceWidth}x$sourceHeight" }
        require(maxWidth > 0 && maxHeight > 0) { "目标框必须 > 0：${maxWidth}x$maxHeight" }
        val scale = minOf(maxWidth.toFloat() / sourceWidth, maxHeight.toFloat() / sourceHeight)
        if (scale >= 1f) return PixelSize(sourceWidth, sourceHeight)
        val width = (sourceWidth * scale).roundToInt().coerceIn(1, maxWidth)
        val height = (sourceHeight * scale).roundToInt().coerceIn(1, maxHeight)
        return PixelSize(width, height)
    }

    /**
     * `BitmapFactory` 回退路径的 2 的幂采样率：保证采样后的宽高仍 **≥** 目标尺寸，
     * 之后再用 [fitWithin] 做最终精确缩放（避免一次解码就解出 4K 全图）。
     */
    fun sampleSizeFor(sourceWidth: Int, sourceHeight: Int, targetWidth: Int, targetHeight: Int): Int {
        require(sourceWidth > 0 && sourceHeight > 0) { "源尺寸必须 > 0：${sourceWidth}x$sourceHeight" }
        require(targetWidth > 0 && targetHeight > 0) { "目标尺寸必须 > 0：${targetWidth}x$targetHeight" }
        var sample = 1
        while (sourceWidth / (sample * 2) >= targetWidth && sourceHeight / (sample * 2) >= targetHeight) {
            sample *= 2
        }
        return sample
    }

    /**
     * EXIF Orientation → 顺时针旋转角度（0 / 90 / 180 / 270）。
     *
     * 只处理旋转；镜像（2 / 4 / 5 / 7 的翻转分量）在 `BitmapFactory` 回退路径里不处理，
     * 属已知缺口（API 28+ 的 `ImageDecoder` 路径会自动处理完整方向）。
     */
    fun exifRotationDegrees(orientation: Int): Int = when (orientation) {
        3, 4 -> 180
        5, 6 -> 90
        7, 8 -> 270
        else -> 0
    }
}
