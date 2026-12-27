# M2 笔记：图像解码与效果链（media3-effect 1.11.1 实测）

> 日期：2026-12-27 ｜ 设备：HUAWEI PCT-AL10 / Android 10 / API 29（H.264 `OMX.hisi.video.encoder.avc`）
> 验证方式：读 `media3-effect-1.11.1` / `media3-transformer-1.11.1` 源码（`javap` + 解压 AAR 读实现）+ 真机导出抽帧像素断言
> 证据：[`docs/evidence/m2.md`](../evidence/m2.md)、`docs/evidence/m2/*.txt`；代码：`image/`、`pipeline/ImageSequenceExporter`、`app/src/debug/.../dev/EffectScenarios.kt`
> 一句话：**解码先降尺寸再进管线，效果链用 `Crop + Presentation` 做缩放、`ScaleAndRotateTransformation` 只做旋转、`RgbFilter/RgbAdjustment` 做灰度与着色、`OverlayEffect` 做文字**；全部在链尾由 `Presentation` 固定输出 640×360。

## 1. 数据流

```text
ExportClip(file, effects)
  │
  ├─ ImageSourceDecoder.decode(DecodeRequest(file, canvasW, canvasH))
  │     API 28+  : ImageDecoder.createSource → decodeBitmap(ALLOCATOR_SOFTWARE, setTargetSize)
  │     若 not  : BitmapFactory(inJustDecodeBounds → inSampleSize) → decodeFile → EXIF 旋转 → createScaledBitmap
  │     → DecodedImage(bitmap, sourceW/H, targetW/H, sampleSize, rotationDegrees, path)
  │
  ├─ ImageSourceDecoder.writePng(bitmap, filesDir/normalized/clip-<i>-<name>.png)   // 归一化：等比装入画布尺寸（不放大）
  │
  └─ EffectChainBuilder.build(effects, canvasW, canvasH) : List<Effect>
        灰度 → 着色 → 裁剪 → 旋转 → Presentation → 文字叠加
  │
  └─ Transformer: MediaItem(file).setImageDurationMs(ms) + EditedMediaItem.setFrameRate(30)
                  + Effects(emptyList(), chain) → Composition → MP4
```

**为什么先归一化再进 Transformer**：Transformer 图片项会把原图纹理上传到 GL，若原图 3840×2160 才在链里缩到 640×360，峰值显存/内存由原图尺寸决定；先解码到目标尺寸再写 640×360 PNG，管线里始终只有画布大小的纹理（实测 4K 峰值 PSS 81.5 MB，与普通素材 81.7 MB 持平）。代价：每张图多一次 PNG 编码 + 写盘 + 读盘（`normalized/` 目录，导出前创建，不清理，M6 再决定保留策略）。

## 2. 解码策略（`image/ImageSourceDecoder.kt`、`image/ImageGeometry.kt`）

| 项 | 实现 | 说明 |
| --- | --- | --- |
| API 28+ | `ImageDecoder.createSource(file)` → `decodeBitmap(source) { decoder, info, _ -> decoder.allocator = ALLOCATOR_SOFTWARE; decoder.setTargetSize(tw, th) }` | 直接按目标尺寸解码，无需手动采样；`sourceWidth/Height` 来自 `info.size`；本机 `path=IMAGE_DECODER`、`sampleSize=1` |
| API < 28 | `BitmapFactory.Options(inJustDecodeBounds)` → `ImageGeometry.sampleSizeFor(sw, sh, tw, th)`（2 的幂）→ `inSampleSize` 解码 → EXIF 旋转 → `createScaledBitmap` | 未在真机验证（设备 API 29）；纯函数有单测 |
| 尺寸约束 | `ImageGeometry.fitWithin(sw, sh, maxW, maxH)`：等比、**不放大**、至少 1×1 | 两条解码路径都用它算目标尺寸（小图不放大）；「铺满 640×360」由 `Presentation(LAYOUT_SCALE_TO_FIT)` 负责 |
| EXIF | `exifRotationDegrees(orientation)`：3/4→180，5/6→90，7/8→270，其余 0 | **只处理旋转，不处理镜像**（2/4/5/7 的 flip 未做）→ 已知缺口 |
| 写盘 | `writePng(bitmap, output)`（`Bitmap.CompressFormat.PNG`，quality 100） | PNG 无损，但导出时 Transformer 仍会解一次编码；中间图 2–9.5 KB/张 |

`DecodedImage` 记录 `sourceWidth/Height`、`targetWidth/Height`、`sampleSize`、`rotationDegrees`、`path`，出问题时能区分「解码错了」还是「效果链错了」。

## 3. 关键设计：缩放为什么不用 `ScaleAndRotateTransformation.setScale`

`ScaleAndRotateTransformation.configure()` 里 `setScale(sx, sy)` 只影响**该效果输出帧的尺寸**（宽高 × 缩放），它自己不裁剪/重采样画布内容；而链尾的 `Presentation.createForWidthAndHeight(w, h, LAYOUT_SCALE_TO_FIT)` 在 `configure()` 中直接 `outputWidth = requestedWidth; outputHeight = requestedHeight` 并把输入按 fit 缩放回该画布 → 前面放大 2× 的中间帧又被缩回 640×360，**缩放被抵消**。

因此 M2 的「缩放」= **裁剪窗口 + 画布**：

- `Crop(left, right, bottom, top)`：media3-effect 的 `Crop` 参数是 **NDC**（-1..1，`+1` 是顶边，y 向上）。`Crop.configure()` 只改可见区域（`setCrop`），输出尺寸变为裁剪区域尺寸；随后 `Presentation` 把它放回 640×360。
- `image/ImageEffects.kt` 里用面向业务的 `CropRegion(left, top, right, bottom)`：**0..1 源坐标、左上原点、y 向下**；`toNdc()` 转换：
  - `ndc.left = 2*left - 1`，`ndc.right = 2*right - 1`
  - `ndc.bottom = 1 - 2*bottom`，`ndc.top = 1 - 2*top`（y 翻转）
  - `CropRegion.FULL.toNdc()` = `[-1, 1, -1, 1]`（有单测）
- `CropRegion.centered(zoom)`：`half = 0.5 / zoom` → `(0.5-half, 0.5-half, 0.5+half, 0.5+half)`；`zoom=2` 取中心 1/2 宽高，再被 `Presentation` 放大回画布 → 视觉 2× 放大。
- 几何效果只在 `!crop.isFull || rotationNormalizedDegrees != 0` 时入链（`ImageEffects.transformsGeometry`）；`isPassthrough` 为真时整条效果链为空。

## 4. 效果链顺序与各效果 API（1.11.1）

`EffectChainBuilder.build(effects, canvasWidth, canvasHeight)` 的固定顺序：

1. **灰度** `RgbFilter.createGrayscaleFilter()`
   - 使用 **BT.709** 系数 (0.2126, 0.7152, 0.0722) 的 SDR 矩阵（`RgbFilter.createGrayscaleFilter()` 内部 `RgbMatrix` 常量；对 SDR 输入按亮度）
2. **着色** `RgbAdjustment.Builder().setRedScale(r).setGreenScale(g).setBlueScale(b).build()`
   - 通道独立乘法（不是混合/叠加）；`Tint` 要求 0..1（`init` 校验）
3. **裁剪** `Crop(ndcLeft, ndcRight, ndcBottom, ndcTop)`（仅 `!crop.isFull`）
4. **旋转** `ScaleAndRotateTransformation.Builder().setRotationDegrees(deg).build()`
   - **逆时针**为正方向（`rotationDegrees = 180f` 时顺/逆等价；90/270 时注意符号）
5. **画布适配** `Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT)`
   - 输出固定 w×h，输入等比缩放到画布内（不足处黑边）；同时把前两步的几何变化落回固定画布
6. **文字叠加** `OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(bitmap, settings)))`
   - 放在最后：文字不被裁剪/旋转/缩放影响，始终按画布坐标定位

颜色处理放在几何之前：灰度/着色的矩阵作用在整幅源图上，与源图分辨率无关；若放在裁剪之后，虽然结果近似，但会让「着色系数」的验证与裁剪区域耦合，不便于推导预期（抽帧预期值按整图计算）。

## 5. 文字叠加（`OverlayEffect` + `BitmapOverlay`）

```kotlin
val settings = StaticOverlaySettings.Builder()
    .setOverlayFrameAnchor(0f, -1f)          // 叠加图锚点：底部中点（NDC，-1 = 底边）
    .setBackgroundFrameAnchor(0f, OVERLAY_ANCHOR_Y)  // 背景帧上的锚点位置：y = -0.88
    .build()
BitmapOverlay.createStaticBitmapOverlay(bitmap, settings)
```

- 锚点是 NDC（`+1` 顶边、`-1` 底边）。`OverlayMatrixProvider` 的做法是：先把背景平移到目标位置（`backgroundFrameAnchor`），再把叠加图反向平移（`overlayFrameAnchor`）使两者锚点对齐；`BitmapOverlay` 内部还有 `flipVerticallyMatrix` 处理 GL 纹理与 Bitmap 的 y 方向差异。
- `renderTextBitmap(text, colorArgb, canvasW, canvasH)`：`Paint` 抗锯齿 + `Typeface.DEFAULT_BOLD`，`textSize = max(24f, canvasW * 0.08f)`（640 画布 → 51.2px），padding = `textSize * 0.25`；位图宽 = `min(实测文字宽 + 2*padding, 90% 画布宽)`、高 = `min(字体行高 + 2*padding, 画布高)`，透明底，单行 `canvas.drawText`（**不自动换行**：超长文案会被宽度上限截断，当前测试文案「MediaApp M2」远短于上限）。`backgroundFrameAnchor.y = -0.88` 让文字带落在画布底部附近（不贴死底边）。
- 实测：`m2_effects` 底部亮像素（亮度 >190）`1173`、顶部 `0`；`m2_combo` 底部 `1170`；文字「MediaApp M2」。

## 6. 像素预期怎么推（单测/断言用）

- **着色**（solid 30,136,229，`Tint(1, 0.5, 0)`）：(30, 68, 0) → 实测 (33, 77, 0)（容差 28）。
- **灰度**（BT.709）：gradient 左 (229,57,53) → Y = 0.2126·229 + 0.7152·57 + 0.0722·53 ≈ 93 → (93,93,93)；右 (30,136,229) → Y ≈ 120 → (120,120,120)；实测左 (90,93,90)、右 (115,117,115)。
- **旋转 180**：gradient 左右对调 → 左蓝右红（实测 `0xFF3186D6` / `0xFFCE2C42`）。
- **缩放 2×**（`CropRegion.centered(2f)`）：可见区间 t∈[0.25, 0.75]；渐变左端颜色 = 源 t=0.25 处 (179, 77, 97)，中心 t=0.5 (130, 97, 141)，右 t=0.75 (80, 116, 185)；实测 (165,65,99) / (123,89,140) / (90,109,181)，偏差 ≤ 13。
- **组合**（灰度→着色(1,0.85,0.6)→裁剪 1.5×→旋转 180→文字）：可见 t∈[1/3, 2/3]；旋转后左=原 t=2/3（Y≈111 → (111, 94, 67)），右=原 t=1/3（Y≈102 → (102, 87, 61)）；实测左 (115,97,66)、右 (99,85,57)。
- 偏差来源：YUV 4:2:0 色度下采样、RGB↔YUV 矩阵与 range（BT.601/709 的取舍）、H.264 量化、`getFrameAtTime(OPTION_CLOSEST_SYNC)` 取到关键帧邻域。**所以断言用容差（28–35）而不是相等**；预期公式写在 `EffectScenarios.kt` 注释里。

## 7. 转封装 vs 重编码（实测）

| | 转封装 | 重编码 |
| --- | --- | --- |
| 触发条件 | 输入编码/容器/分辨率与目标一致、**无 effects** | 加了 `setEffects`（本例只有 `RgbAdjustment(blue×0.9)`） |
| elapsed | 770 ms | 4220 ms |
| 输出 | 628,310 B（= 源） | 647,979 B |
| 编码器 | 未调用（`videoEncoderName=null`、`audioEncoderName=null`） | 仅视频重编（`OMX.hisi.video.encoder.avc`），**音频透传**（`audioEncoderName=null`） |
| 画面 | 与源逐像素一致（中心 ±2） | 色彩矩阵生效（中心蓝通道 222→206） |

结论：**能转封装就别加效果**；「只改容器/裁剪时长」的编辑（M3 的 trim）可留在零重编码路径，一旦有滤镜/缩放就必须重编码，耗时高一个量级——M3 设计时间线时要区分这两类操作。

## 8. 真机踩坑记录

1. **息屏/锁屏会把导出挂住**：早先一次 `m2_transmux` 重编码 `timedOut=true elapsed=348227ms`、输出轨 8.7s，原因设备进入 `Asleep`（`isAllowKeyguardShowing false`），`svc power stayon true` 实测 `mStayOn=false` 不生效（无线 adb 非 USB 供电）。
   - 处理：`app/src/debug/AndroidManifest.xml` 给 `ScenarioActivity` 和 `MainActivity` 加 `android:showWhenLocked="true"` + `android:turnScreenOn="true"`（**仅 debug**，release 不含），场景前 `input keyevent KEYCODE_WAKEUP`。之后 10 场景全部 PASS。
   - 锁屏仍无法做 UI 走查（`uiautomator dump` 只拿到 `com.android.systemui`）。
2. **`uiautomator dump` 路径被 MSYS 转换**：Git Bash 下 `/sdcard/ui.xml` 被转成 `C:/Program Files/.../sdcard/ui.xml` → 需 `export MSYS_NO_PATHCONV=1`。
3. **`adb shell cat` 把行尾变 `\r\n`**：拉文本/二进制用 `adb exec-out cat ... | tr -d '\r'`。
4. **按钮坐标按物理像素**（1080×2310），不是 dp；按截图换算比例 ≈ 2.134。
5. **无 `ffmpeg/ffprobe`、无 python**：轨道/时长/抽帧依赖 `ExportProbe`（`MediaExtractor` + `MediaMetadataRetriever`），文本证据设备端写文件拉回。

## 9. 测试与门禁

- JVM 单测（本里程碑新增 33 例，总计 49）：
  - `image/ImageGeometryTest`（11）：`fitWithin`、`sampleSizeFor`、`exifRotationDegrees`、`ImageEffects` 默认/透传/几何判定、旋转归一化、`centered`、`toNdc`、越界与空窗口校验、`Tint` 越界校验
  - `library/TestImageLibraryTest`（4）：4 个 pattern 顺序与 id、总时长 12000ms、4K 规格不在默认集合、`durationMs=0` 抛
  - `pipeline/ExportModelsTest`（8）、`ExportNamingTest`（4）、`ExportErrorMessagesTest`（2）、`ExportFormatTest`（4）
- `bash scripts/check.sh` 全绿（detekt 0 smells，ktlint 0 violations，assembleDebug OK）。
- `EffectChainBuilder`、`ImageSourceDecoder` 的 Android 位（Bitmap/Canvas/ImageDecoder）**未做 JVM 单测**（未接 Robolectric）→ 靠真机抽帧证据。

## 10. 已知缺口与下一步

- EXIF 镜像（2/4/5/7）未处理；`BitmapFactory` 分支未真机验证。
- 旋转 90°/270° 的行为：当前 640×360 画布下旋转 90° 会被 fit 进画布（左右留黑边），本次只验了 180°。
- 效果参数（裁剪/旋转/着色/文字）未进 UI，随 M3 时间线一起暴露。
- `Presentation` 下 `Crop` 的放大插值方式未对比（bilinear vs bicubic 属 M6 画质对照项）。
- 导出后的 `normalized/` 中间 PNG 未清理（M6 磁盘策略）。
