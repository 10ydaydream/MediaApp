package com.daydreaminger.mediaapp.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import java.io.File
import java.io.FileOutputStream

/** 一次解码请求：把 [file] 解到不超过 `maxWidth × maxHeight` 的位图（保持比例、不放大）。 */
data class DecodeRequest(val file: File, val maxWidth: Int, val maxHeight: Int) {
    init {
        require(maxWidth > 0 && maxHeight > 0) { "目标尺寸必须 > 0：${maxWidth}x$maxHeight" }
    }
}

/** 解码结果；[bitmap] 归调用方所有（用完 `recycle()`）。 */
data class DecodedImage(
    val bitmap: Bitmap,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val sampleSize: Int,
    val rotationDegrees: Int,
    val path: DecodePath,
)

/** 实际走的解码路径（证据/日志用）。 */
enum class DecodePath { IMAGE_DECODER, BITMAP_FACTORY }

/**
 * M2 解码策略：
 * - API 28+ 走 `ImageDecoder`：`setTargetSize` 直接在解码阶段缩到目标尺寸（4K 图不会先解出整张 Bitmap），
 *   并按 EXIF 自动定向；
 * - API 23–27 走 `BitmapFactory`：`inJustDecodeBounds` 读边界 → `inSampleSize`（2 的幂）→ 解码 →
 *   EXIF 旋转 → 精确缩放到目标框。
 *
 * 两条路径的输出都不超过 `maxWidth × maxHeight`，交给 Transformer 前落成 PNG（见 [writePng]）。
 */
object ImageSourceDecoder {

    fun decode(request: DecodeRequest): DecodedImage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        decodeWithImageDecoder(request)
    } else {
        decodeWithBitmapFactory(request)
    }

    private fun decodeWithImageDecoder(request: DecodeRequest): DecodedImage {
        var sourceWidth = 0
        var sourceHeight = 0
        val source = ImageDecoder.createSource(request.file)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            sourceWidth = info.size.width
            sourceHeight = info.size.height
            val target = ImageGeometry.fitWithin(sourceWidth, sourceHeight, request.maxWidth, request.maxHeight)
            decoder.setTargetSize(target.width, target.height)
        }
        return DecodedImage(
            bitmap = bitmap,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetWidth = bitmap.width,
            targetHeight = bitmap.height,
            sampleSize = 1,
            rotationDegrees = 0,
            path = DecodePath.IMAGE_DECODER,
        )
    }

    @Suppress("DEPRECATION")
    private fun decodeWithBitmapFactory(request: DecodeRequest): DecodedImage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(request.file.absolutePath, bounds)
        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        require(sourceWidth > 0 && sourceHeight > 0) { "无法读取图片尺寸：${request.file.name}" }

        val sample = ImageGeometry.sampleSizeFor(sourceWidth, sourceHeight, request.maxWidth, request.maxHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(request.file.absolutePath, options)
            ?: error("图片解码失败：${request.file.name}")

        val rotation = ImageGeometry.exifRotationDegrees(readOrientation(request.file))
        var bitmap = decoded
        if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            bitmap = rotated
        }
        val target = ImageGeometry.fitWithin(bitmap.width, bitmap.height, request.maxWidth, request.maxHeight)
        if (target.width != bitmap.width || target.height != bitmap.height) {
            val scaled = Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
            bitmap.recycle()
            bitmap = scaled
        }
        return DecodedImage(
            bitmap = bitmap,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetWidth = bitmap.width,
            targetHeight = bitmap.height,
            sampleSize = sample,
            rotationDegrees = rotation,
            path = DecodePath.BITMAP_FACTORY,
        )
    }

    @Suppress("DEPRECATION")
    private fun readOrientation(file: File): Int = runCatching {
        ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    /** 把解码后的位图写成 PNG（导出管线的中间素材；调用方负责 `recycle()` 位图）。 */
    fun writePng(bitmap: Bitmap, output: File): File {
        output.parentFile?.mkdirs()
        FileOutputStream(output).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        return output
    }
}
