package com.daydreaminger.mediaapp.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings

/**
 * 把纯数据 [ImageEffects] 翻译成 Media3 的 effect 链（`media3-effect` 1.11.1）。
 *
 * 链顺序（与 [ImageEffects] 文档一致）：灰度 → 着色 → 裁剪/旋转 → 适配画布 → 文字叠加。
 * 几何变换的语义（已对照 1.11.1 源码 `Crop` / `ScaleAndRotateTransformation` / `Presentation`）：
 * - `Crop` 取归一化子区域并输出裁剪后的帧尺寸；
 * - `ScaleAndRotateTransformation` 只负责旋转（旋转后帧尺寸互换，保留全部像素）；
 * - `Presentation.createForWidthAndHeight(..., LAYOUT_SCALE_TO_FIT)` 把帧等比缩放进固定画布（不足处留黑边）。
 *
 * 所有 `@UnstableApi` 用法集中在本文件与 `pipeline/ImageSequenceExporter`，`ui/` 不接触。
 */
@OptIn(UnstableApi::class)
object EffectChainBuilder {

    /** 文字叠加在画布上的锚点（NDC，`+1` 为画布顶边，`-1` 为底边）。 */
    private const val OVERLAY_ANCHOR_Y = -0.88f

    /** 文字字号占画布宽度的比例。 */
    private const val TEXT_SIZE_RATIO = 0.08f

    /** 文字位图宽度上限占画布宽度的比例。 */
    private const val TEXT_MAX_WIDTH_RATIO = 0.9f

    fun build(effects: ImageEffects, canvasWidth: Int, canvasHeight: Int): List<Effect> {
        require(canvasWidth > 0 && canvasHeight > 0) { "画布尺寸必须 > 0：${canvasWidth}x$canvasHeight" }
        if (effects.isPassthrough) return emptyList()
        val chain = mutableListOf<Effect>()
        if (effects.grayscale) {
            chain += RgbFilter.createGrayscaleFilter()
        }
        effects.tint?.let { tint ->
            chain += RgbAdjustment.Builder()
                .setRedScale(tint.redScale)
                .setGreenScale(tint.greenScale)
                .setBlueScale(tint.blueScale)
                .build()
        }
        if (effects.transformsGeometry) {
            addGeometryEffects(chain, effects, canvasWidth, canvasHeight)
        }
        effects.overlayText?.takeIf { it.isNotEmpty() }?.let { text ->
            chain += OverlayEffect(
                listOf(createTextOverlay(text, effects.overlayTextColorArgb, canvasWidth, canvasHeight)),
            )
        }
        return chain
    }

    /** 裁剪 → 旋转 → 适配画布。 */
    private fun addGeometryEffects(
        chain: MutableList<Effect>,
        effects: ImageEffects,
        canvasWidth: Int,
        canvasHeight: Int,
    ) {
        if (!effects.crop.isFull) {
            chain += toMedia3Crop(effects.crop)
        }
        if (effects.rotationNormalizedDegrees != 0f) {
            chain += ScaleAndRotateTransformation.Builder()
                .setRotationDegrees(effects.rotationNormalizedDegrees)
                .build()
        }
        chain += Presentation.createForWidthAndHeight(
            canvasWidth,
            canvasHeight,
            Presentation.LAYOUT_SCALE_TO_FIT,
        )
    }

    private fun toMedia3Crop(crop: CropRegion): Crop {
        val ndc = crop.toNdc()
        return Crop(ndc[0], ndc[1], ndc[2], ndc[3])
    }

    /**
     * 文字叠加用「先画到位图再贴上去」的方式（`BitmapOverlay`）：字号、颜色、位置完全可控，
     * 不依赖 `TextOverlay` 内部对 `SpannableString` 的字号推断。
     */
    private fun createTextOverlay(text: String, colorArgb: Int, canvasWidth: Int, canvasHeight: Int): BitmapOverlay {
        val bitmap = renderTextBitmap(text, colorArgb, canvasWidth, canvasHeight)
        val settings = StaticOverlaySettings.Builder()
            .setOverlayFrameAnchor(0f, -1f) // 文字位图的下边中点作为锚点
            .setBackgroundFrameAnchor(0f, OVERLAY_ANCHOR_Y)
            .build()
        return BitmapOverlay.createStaticBitmapOverlay(bitmap, settings)
    }

    /** 把文字画成透明底位图（宽度上限为画布宽度的 90%）；Internal 供单测断言尺寸。 */
    internal fun renderTextBitmap(text: String, colorArgb: Int, canvasWidth: Int, canvasHeight: Int): Bitmap {
        val textSize = (canvasWidth * TEXT_SIZE_RATIO).coerceAtLeast(24f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSize
            color = colorArgb
            typeface = Typeface.DEFAULT_BOLD
        }
        val padding = (textSize * 0.25f).toInt()
        val metrics = paint.fontMetrics
        val measuredWidth = paint.measureText(text).toInt() + padding * 2
        val maxWidth = (canvasWidth * TEXT_MAX_WIDTH_RATIO).toInt().coerceAtLeast(1)
        val width = measuredWidth.coerceIn(1, maxWidth)
        val measuredHeight = (metrics.descent - metrics.ascent).toInt() + padding * 2
        val height = measuredHeight.coerceIn(1, canvasHeight.coerceAtLeast(1))
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawText(text, padding.toFloat(), padding - metrics.ascent, paint)
        return bitmap
    }
}
