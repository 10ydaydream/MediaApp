# 面试卡 · M2（图像处理管线：解码、效果链、转封装 vs 重编码）

> 用法：脱稿自测；答不上的写进「缺口」并排进下周。证据：`docs/evidence/m2.md`、`docs/notes/m2-image-effects.md`、`docs/evidence/m2/*.txt`。
> 设备口径：HUAWEI PCT-AL10 / Android 10 / API 29；测试图 640×360 与 3840×2160。

## Q1 为什么缩放不用 `ScaleAndRotateTransformation.setScale`？`Crop + Presentation` 为什么能等价于缩放？

**回答骨架**

- 现象：`setScale` 只改**中间帧**尺寸，链尾的 `Presentation(LAYOUT_SCALE_TO_FIT)` 会把帧重新缩回同一画布 → 缩放看起来被抵消（读 1.11.1 源码确认，不是猜）。
- 替代：`Crop(left, right, bottom, top)` 按 NDC 裁剪子区域（`+1` 为顶边），再由链尾 `Presentation` 放大回画布，视觉上等价于「数字缩放」；业务侧用 `CropRegion`（0..1 源坐标、左上原点、y 向下）+ `toNdc()`，不把 NDC 泄漏到业务代码。
- 效果链顺序是语义的一部分：**灰度 → 着色 → 裁剪 → 旋转 → Presentation → 文字叠加**；`ImageEffects.isPassthrough` 时链为空（无效果 → 走转封装）。
- 其他 1.11.1 事实：`setRotationDegrees` 是**逆时针**；`RgbFilter.createGrayscaleFilter()` 用 BT.709 系数；`RgbAdjustment` 是通道独立乘法；`OverlayEffect` + `BitmapOverlay.createStaticBitmapOverlay` 锚点用 NDC（`overlayFrameAnchor(0,-1)` / `backgroundFrameAnchor(0,-0.88)`）。

**本仓证据**：`docs/notes/m2-image-effects.md` §3–§5；`image/ImageEffects.kt`、`image/EffectChainBuilder.kt`；`m2_effects` / `m2_combo` 抽帧像素断言。

**缺口**：`EffectChainBuilder` 无 JVM 单测（依赖 Bitmap/Canvas 与 media3-effect 对象），只靠真机抽帧；Roborazzi/Robolectric 未引。

## Q2 4K 图怎么防 OOM？实测内存是多少？

**回答骨架**

- 先降尺寸再解码：API 28+ 用 `ImageDecoder.ALLOCATOR_SOFTWARE` + `setTargetSize(w, h)`（`fitWithin`，只缩不放），直接解码到目标画布尺寸；4K 3840×2160 → 640×360 解码。
- 低版本回退：`BitmapFactory` + `inSampleSize`（`sampleSizeFor` 纯函数单测）+ EXIF 旋转 + 缩放；`exifRotationDegrees` 只处理旋转（3/4→180°，5/6→90°，7/8→270°），镜像 2/4/5/7 未处理。
- 归一化落盘：解码结果写 `filesDir/normalized/clip-<i>-<name>.png` 再进 Transformer，中间产物可查、可复用。
- 实测：4K 场景导出峰值 PSS **81,523 KB**，与普通素材（77.6–78.3 MB）基本持平——说明解码阶段就把内存压住了；基线 58,964 KB。
- 内存估算口径：W×H×4（ARGB_8888），先按目标尺寸算，再谈 inSampleSize；不要整段缓存多张大图。

**本仓证据**：`docs/evidence/m2.md` §4；`image/ImageGeometry.kt`（11 例 JVM 单测）；`m2_4k` 报告。

**缺口**：API 23–27 的 `BitmapFactory` 整条分支未在低版本真机跑过（仅 `ImageGeometryTest` 单测）；EXIF 镜像维度未实现。

## Q3 什么情况下 Transformer 走转封装？加了效果为什么变重编码，音频为什么没重编？

**回答骨架**

- 规则：输入与输出规格一致、且没有需要逐帧处理的效果时，Transformer 自动走**转封装（transmux）**，不调编码器。
- 实测对照（同一段 12s / 640×360@30 / H.264+AAC 源）：

| 场景 | 耗时 | 体积 | 编码器 |
| --- | --- | --- | --- |
| 无效果（`isPassthrough`，链为空） | 770ms | 628,310 B | `videoEncoderName=null`（无编码，画面与源逐像素一致） |
| 加 `setEffects`（裁剪/灰度等） | 4220ms（×5.5） | 647,979 B | 仅视频硬编；`audioEncoderName=null`（音频透传） |

- 结论：纯裁剪/拼接类操作尽量留在零重编码路径；一旦加滤镜就必然重编视频，耗时与画质/体积要重新权衡。
- 帧数观测：转封装 360 帧；重编码场景 356 帧（未被断言，与 M1 帧节拍抖动同源，待 M6 机型对照）。

**本仓证据**：`docs/evidence/m2.md` §5；`m2_transmux` 报告；`pipeline/ImageSequenceExporter.kt`（`isPassthrough` 决定是否 `setEffects`）。

**缺口**：只测了 640×360 小尺寸；4K 输出的重编码耗时未测；`videoFrameCount` 抖动根因未定。

## Q4（延伸）为什么像素断言必须带容差？

**回答骨架**：理论 RGB 与实测偏差 5–15，来源是 YUV 4:2:0 色度抽样 + BT.601/709 转换 + 编码量化 + 抽帧落在关键帧；断言容差设 28–35（留出编码器差异余量）。断言看的是**相对变化**（灰度后 R≈G≈B、着色后通道比例、裁剪后区域像素），不是绝对色值。`videoFrameCount` 用 ±1% 容差。

**本仓证据**：`docs/evidence/m2.md` §2 像素对照表；`notes/m2-image-effects.md` §6。

**缺口**：多机型/多编码器下容差是否仍成立未验证（M6）。

## 自评（2026-12-27）

| 问题 | 自评 | 下一步 |
| --- | --- | --- |
| Q1 缩放被抵消的原因 + 链顺序 | 能脱稿（有源码与像素证据） | 记住 `Crop` 的 NDC 坐标约定（`+1` 顶边）与 `CropRegion.toNdc()` 的换算方向 |
| Q2 解码内存 + 4K 数据 | 能脱稿 + 有数字 | 补一句话：为什么用 `ALLOCATOR_SOFTWARE`（避免硬件位图/显存路径与 Transformer 的兼容问题）——落地时再确认依据 |
| Q3 转封装 vs 重编码 | 能脱稿 + 有对照表 | 记住「音频透传」这个细节：`setEffects` 只让视频重编 |
| Q4 像素容差 | 能讲清 | — |
