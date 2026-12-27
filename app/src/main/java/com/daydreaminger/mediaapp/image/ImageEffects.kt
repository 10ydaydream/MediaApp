package com.daydreaminger.mediaapp.image

/**
 * 归一化裁剪区域：源图坐标 `0..1`，原点左上（`left`/`top` 为左上角，`right`/`bottom` 为右下角）。
 *
 * 语义对应「裁剪 / 缩放」：取子区域后由 `Presentation` 适配回导出画布，
 * 所以取中心 `1/zoom` 区域就是「放大 zoom 倍」（见 [centered]）。
 */
data class CropRegion(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    init {
        require(left >= 0f && top >= 0f && right <= 1f && bottom <= 1f) {
            "裁剪区域必须在 0..1 内：left=$left top=$top right=$right bottom=$bottom"
        }
        require(right > left) { "right 必须 > left：left=$left right=$right" }
        require(bottom > top) { "bottom 必须 > top：top=$top bottom=$bottom" }
    }

    /** 是否等于整张图（不做裁剪）。 */
    val isFull: Boolean
        get() = left == 0f && top == 0f && right == 1f && bottom == 1f

    val widthFraction: Float
        get() = right - left

    val heightFraction: Float
        get() = bottom - top

    /**
     * 源图坐标 → Media3 `Crop` 的 NDC（-1..1，y 向上；`+1` 为顶边）。
     * 返回顺序 `[left, right, bottom, top]`，与 `Crop(left, right, bottom, top)` 构造参数一致。
     */
    fun toNdc(): FloatArray = floatArrayOf(
        2f * left - 1f,
        2f * right - 1f,
        1f - 2f * bottom,
        1f - 2f * top,
    )

    companion object {
        val FULL: CropRegion = CropRegion()

        /** 居中裁剪到 `1 / zoom`：`zoom = 2f` 表示只取中心 50% 区域（放大 2 倍）。 */
        fun centered(zoom: Float): CropRegion {
            require(zoom >= 1f) { "zoom 必须 >= 1，实际为 $zoom" }
            if (zoom == 1f) return FULL
            val half = 0.5f / zoom
            return CropRegion(
                left = 0.5f - half,
                top = 0.5f - half,
                right = 0.5f + half,
                bottom = 0.5f + half,
            )
        }
    }
}

/**
 * 三通道乘法着色（值域 0..1）：`redScale = 1.0` 表示红色通道不变，`0.0` 表示去掉红色。
 *
 * 例：`Tint(1f, 0.75f, 0.5f)` 得到偏暖的画面；`Tint(1f, 1f, 1f)` 等价于不变。
 */
data class Tint(
    val redScale: Float = 1f,
    val greenScale: Float = 1f,
    val blueScale: Float = 1f,
) {
    init {
        require(redScale in 0f..1f) { "redScale 必须在 0..1，实际为 $redScale" }
        require(greenScale in 0f..1f) { "greenScale 必须在 0..1，实际为 $greenScale" }
        require(blueScale in 0f..1f) { "blueScale 必须在 0..1，实际为 $blueScale" }
    }
}

/**
 * 单张图片的 M2 处理参数（纯数据，无 Android / Media3 依赖，可 JVM 单测）。
 *
 * 字段含义与渲染顺序（见 [EffectChainBuilder.build]）：
 * 1. [grayscale] 灰度（`RgbFilter.createGrayscaleFilter`）；
 * 2. [tint] 通道乘法着色（`RgbAdjustment`）；
 * 3. [crop] 裁剪/缩放（`Crop`）+ [rotationDegrees] 逆时针旋转（`ScaleAndRotateTransformation`）
 *    + 适配导出画布（`Presentation.LAYOUT_SCALE_TO_FIT`）；
 * 4. [overlayText] 文字叠加（`OverlayEffect` + `BitmapOverlay`）。
 *
 * 为什么缩放用 [crop] 而不是 `ScaleAndRotateTransformation.setScale`：后者只改中间帧的尺寸，
 * 随后 `Presentation` 按比例把它适配回同一画布时缩放会被抵消（等于原样重采样）；
 * 只有裁剪子区域再放大，才能在固定画布上得到可见的缩放。
 */
data class ImageEffects(
    val crop: CropRegion = CropRegion.FULL,
    val rotationDegrees: Float = 0f,
    val grayscale: Boolean = false,
    val tint: Tint? = null,
    val overlayText: String? = null,
    val overlayTextColorArgb: Int = WHITE,
) {
    /** 归一化到 `0..360` 的逆时针旋转角度（负值 / 360 的倍数都折进来）。 */
    val rotationNormalizedDegrees: Float
        get() = ((rotationDegrees % 360f) + 360f) % 360f

    /** 是否需要几何变换（裁剪 / 旋转）并适配到导出画布。 */
    val transformsGeometry: Boolean
        get() = !crop.isFull || rotationNormalizedDegrees != 0f

    /** 是否完全不改画面（导出可跳过 effect 链）。 */
    val isPassthrough: Boolean
        get() = !transformsGeometry && !grayscale && tint == null && overlayText.isNullOrEmpty()

    companion object {
        /** 不透明白色（文字默认色）。 */
        const val WHITE: Int = -1 // 0xFFFFFFFF.toInt()

        /** 无任何处理。 */
        val NONE: ImageEffects = ImageEffects()
    }
}
