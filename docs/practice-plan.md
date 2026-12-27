# MediaApp 实践计划：图像处理 + 音频 → 视频

> 状态：计划定稿（2026-12-26）；**M0 音频基线已完成并迁入本仓**（由 AndroidToolkit `apps:music` 迁出，包名改为 `com.daydreaminger.mediaapp`，16 个 JVM 单测 + ktlint/detekt 全绿，debug APK 13.1 MB）。
> 前身文档：AndroidToolkit `docs/practice-e-music-app.md`（旧目标「本地音乐播放器」已废止，该文保留为迁移记录）。
> 仓库：<https://github.com/10ydaydream/MediaApp>（在 DevNote 中作为子模块位于 `10_Projects/MediaApp`，与 AndroidToolkit 同级）。
> 2026-12-27 补充：合入《Android 图像处理 + NDK + 音视频：AI 提效精简学习计划 v2.0》——新增 §11–§16（能力分级 P0/P1/P2、三条底层数据链路、双轨 20 周排期、AI 提效工作流、正确性与性能验收补充、优先级取舍），项目级 AI 规则见 [`AGENTS.md`](../AGENTS.md)。
> 2026-12-27 补充②：接入 AIWorkflow 工作流包（`.ai/`，画像 `stacks: [android]`、`tools: [workbuddy]`；`AGENTS.md` 已融合工作流角色/门禁/任务分流）；新增 **§18 求职与面试对照**（能力 → 面试题 → 证据 → 简历/演示表达）。
> 2026-12-27 补充③：**M1 正式阶段与 M2 已在真机（HUAWEI PCT-AL10 / Android 10 / API 29）完成**：导出卡片（进度/取消/结果/打开成片）、`docs/evidence/m1.md`；`image/` 解码策略 + 效果链（裁剪缩放/旋转/灰度/着色/文字叠加）、`docs/evidence/m2.md`、`docs/notes/m2-image-effects.md`。
> 2026-12-27 补充④：**模块解耦与架构演进（§19）**——M3 起从单模块 `:app` 分阶段拆为 `build-logic` 约定插件 + `:core:*` 基础库（model / image / media / sample / designsystem / storage / audio / testing）+ `:feature:*` 能力模块（playback / editor / export）+ `:lab:media` + `benchmark`；同步调整 §4 技术选型、§5 M3–M6 工程动作、§6 周节奏注记、§8 门禁、§13 排期与模块策略；详细设计见 [`docs/notes/architecture-modularization.md`](./notes/architecture-modularization.md)。
> 2026-12-27 补充⑤：**知识资产沉淀（§20）**——核对 M0 / M1 / M2 已落地资产，补齐 M0–M2 面试卡（`docs/notes/interview-m0|m1|m2.md`）；DevNote 新建 `20_Areas/Android/AVMedia/MediaApp实践经验验证记录.md`（分阶段 → 知识点 → 资产 → 验证）；§20 定义「规格 → 笔记 → 证据 → 面试卡 → 知识库回写 → 事实层同步」六件套收口清单。

---

## 1. 目标调整：从「本地播放器」到「图像 + 音频 → 视频」

| | 旧目标（`apps:music`，2026-11） | 新目标（MediaApp，2026-12 起） |
| --- | --- | --- |
| 定位 | 本地音乐播放器（完整 App 形态练习） | **图像处理 + 音频 → 视频**：把图片序列与音频合成为可播放的 MP4（相册 MV / 短视频合成 / 剪辑方向） |
| 核心能力 | Media3 播放 + MediaSession + 前台服务 | 图像管线（解码 / 缩放 / 裁剪 / 滤镜 / 动效 / 叠加）+ 合成导出（Composition / 编码 / 封装）+ 音频处理（裁剪 / 淡入淡出 / 混音） |
| 与岗位的关系 | 偏「后台服务 + 媒体播放」 | 对准 2026-12 招聘中「Android 音视频 / 视频编辑 / 影像相册」三类岗位的交集（§2） |

**一句话产品形态（MVP）**：选 N 张图片 + 1 段音频 → 每张设定时长 / 转场 / 滤镜 / 文字 → 预览 → 导出 MP4（H.264 + AAC），保存到 App 导出目录并可被系统播放器播放。

**为什么仍算「练手项目」而不是玩具 demo**：它同时压到 Android 媒体栈的四层——容器 / 封装（MP4）、编解码（MediaCodec 原理）、渲染（OpenGL ES / Media3 Effect）、合成（Media3 Transformer `Composition`）——且每层都有可量化的验收（导出耗时、内存峰值、音画同步、首帧）。这正好补上知识库原本空缺的一层（§3.2）。

**非目标（明确不做）**：在线曲库 / 音乐流媒体、社交与云分享、上架应用商店、商业授权素材、跨端；不做直播推流（RTMP / HLS / RTP）——那是另一个岗位簇，列入 §7 选修。

---

## 2. 岗位需求整合（2026-12 招聘信息观察）

> 口径：2026-12 对公开招聘信息（智联招聘、BOSS 直聘、优普、OPPO / 腾讯等官网招聘页）里「Android 音视频开发」「Android 视频编辑 / 剪辑」「影像 / 相册 / 相机」三类岗位的职责与要求做关键词归纳。**这是方向性观察，不是精确统计**；不同城市与业务差异大，建议每季度复核一次。

| 需求簇 | 高频要求（JD 原词归纳） | 本计划落点 |
| --- | --- | --- |
| 播放与录制底层 | MediaCodec、MediaMuxer、MediaRecorder、MediaExtractor、H.264 / H.265 / AV1、AAC / Opus、MP4 / MOV / FLV / TS | M1（导出 MP4）、M2（编码参数与 MediaCodec 原理对照）、§7 选修（FFmpeg） |
| 剪辑与特效 | 裁剪 / 拼接 / 转场 / 滤镜 / 贴纸 / 文字、多轨道合成、渲染导出、画质与性能平衡、音画同步、首帧时间、花屏 / 卡顿 | M1（最小合成导出）、M3（时间线 / 裁剪 / 拼接 / 转场）、M4（音频）、M6（性能与稳定性） |
| 渲染与图形 | OpenGL ES / EGL / SurfaceView / SurfaceTexture / Shader、YUV ↔ RGB、GPU 纹理 | M2（色彩空间 + 滤镜入门）、M5（自定义 shader 走 Media3Effect） |
| 影像 / 相机 / 相册 | CameraX、多摄切换、美颜滤镜、相册架构、图片视频剪辑、OpenGL ES / Vulkan / Metal | M5（CameraX 拍摄素材，可选）；相册 / 图片处理在 M2–M3 |
| 性能与稳定性 | 延迟 / 内存 / 功耗优化、多机型兼容、音画同步、首帧、卡顿 | M2 起每次导出记录指标，M6 形成基线报告 |
| 端侧 AI / 影像算法（选修） | NCNN / MNN / TNN / SNPE 推理、ISP、HDR、多帧降噪、超分、语义分割、3A、NEON / OpenCL / GPU 加速 | 不在主线；M5 后若投影像算法岗再按 R6 路线补（§7） |
| 通用音视频工程（选修） | NDK / JNI / C++、FFmpeg、GStreamer | 知识库已有 NDK/JNI 路线；M5 后用一次 FFmpeg 对照 spike 补齐 |

**与 26 周计划的衔接**：本仓属于「用真实作品说话」的资产，按 `40_Career/需求上升方向_学习路线.md` §0.5 的上下班双场景执行——上班时间份额留给本职工作（音视频/媒体相关的业务问题也可回写到本仓的 issues 与笔记，但**不带出公司代码**），下班 1–2h 与周末投入本仓；不挤占 P1 交付窗口（W3–W10）。

---

## 3. 现网学习路线整合

### 3.1 现网 / 官方资料（Android Developers，2026-12 核对）

| 主题 | 官方入口 | 本项目用在 |
| --- | --- | --- |
| Media3 Transformer 总览 / 转换 | <https://developer.android.com/media/media3/transformer> · `/transformations` | M1–M3、M6 |
| 图片输入（静态图 → 视频片段） | `/transformations`：`MediaItem.Builder().setImageDurationMs(ms)` + `EditedMediaItem.Builder(item).setFrameRate(fps)` | M1 核心路径 |
| 多素材组合（`Composition`） | <https://developer.android.com/media/media3/transformer/composition>：`Composition` / `EditedMediaItemSequence`（`withAudioAndVideoFrom` / `withAudioFrom` + `setIsLooping`） | M1、M3、M4 |
| 效果（`media3-effect`） | `/transformer/effects`：缩放 / 旋转 / 裁剪 / 叠加，自定义 `GlEffect` 与音频 `AudioProcessor` | M2、M4、M5 |
| 预览（`CompositionPlayer`） | `/transformer/preview`（随版本演进，按 1.11.x 实际 API 为准） | M3 |
| MediaCodec / MediaMuxer（底层原理） | <https://developer.android.com/media/platform/media-codec> · `/media/muxer` | M2 对照、M6 |
| OpenGL ES 与 SurfaceTexture | <https://developer.android.com/develop/ui/views/graphics/opengl> | M2 原理、M5 自定义 shader |
| CameraX（`VideoCapture` / `ImageCapture` / `ImageAnalysis`） | <https://developer.android.com/media/camera/camerax> | M5（可选） |

**已知官方限制（写进计划而不是绕开）**：

- `Composition` 目前**不支持视频/音频轨道的交叉淡入淡出**（官方文档「当前限制」）→ M3 转场先用「叠加层 + 遮罩/短叠化素材」或仅支持硬切，并在文档里标明，不假装支持。
- 输入格式与目标格式一致时 Transformer 自动走转封装（transmux），不重新编码 → M2 对比「转封装 vs 重编码」的耗时与画质。

**1.11.1 实测校准（2026-12-27，spike 结论，详见 [`docs/notes/m1-transformer-spike.md`](./notes/m1-transformer-spike.md)）**：

- 图片项 = `MediaItem.Builder().setImageDurationMs(ms)` + `EditedMediaItem.Builder(item).setFrameRate(fps)`；`EditedMediaItemSequence.withVideoFrom(List)` 串图片、`withAudioFrom(List)` 配音频（`buildUpon().setIsLooping(true)` **实测生效**：6s 音频铺满 12s 视频）。
- 导出为 `video/avc` + `audio/mp4a-latm`（`Transformer.Builder(...).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)`）；`Transformer` 在主线程构造与 `start`。
- `ExportResult.approximateDurationMs` 是**约值**（实测 11966，容器/视频轨 12000）；`durationMs` 已 `@Deprecated`；失败回调里的 `ExportResult` 是未初始化值（-1 / `Long.MIN_VALUE`），不可直接展示。
- `cancel()` **不触发** `onCompleted` / `onError`，且会留下 0 字节输出文件；`getProgress` 在取消后返回 `NOT_STARTED` 且 `holder.progress` 是陈旧值。
- 图片输入的时长与帧率由 `setImageDurationMs` / `setFrameRate` 决定，`EditedMediaItem` 的 duration 不要另行硬设（图片场景由 MediaItem 图像时长决定）。
- Media3 部分 `with*` 是不可变方法（返回新实例，原对象不变）→ 编码时以 1.11.x 实际签名为准，设置后做一次导出冒烟验证。

**M2 实测校准（2026-12-27，详见 [`docs/notes/m2-image-effects.md`](./notes/m2-image-effects.md) / [`docs/evidence/m2.md`](./evidence/m2.md)）**：

- **缩放不用 `ScaleAndRotateTransformation.setScale`**：它只改中间帧尺寸，链尾 `Presentation(LAYOUT_SCALE_TO_FIT)` 会把帧缩回同一画布 → 缩放被抵消。改用 `Crop(left, right, bottom, top)`（NDC，`+1` 顶边）裁剪子区域 + `Presentation` 放大；业务侧用 `CropRegion`（0..1 源坐标、左上原点、y 向下）+ `toNdc()`。
- `ScaleAndRotateTransformation.setRotationDegrees` 是**逆时针**角度；`RgbFilter.createGrayscaleFilter()` 用 BT.709 系数；`RgbAdjustment` 是通道独立乘法；`Presentation.createForWidthAndHeight(w, h, LAYOUT_SCALE_TO_FIT)` 输出固定画布；`OverlayEffect` + `BitmapOverlay.createStaticBitmapOverlay(bitmap, StaticOverlaySettings)` 的锚点是 NDC（`+1` 顶边，`-1` 底边），`backgroundFrameAnchor` 定位、`overlayFrameAnchor` 对齐锚点。
- 效果链固定顺序：**灰度 → 着色 → 裁剪 → 旋转 → Presentation → 文字叠加**；`ImageEffects.isPassthrough` 时链为空（无效果走转封装）。
- 解码：API 28+ `ImageDecoder.ALLOCATOR_SOFTWARE` + `setTargetSize`（`fitWithin`，不放大）；API 23–27 `BitmapFactory` + `inSampleSize` + EXIF 旋转（镜像 2/4/5/7 未处理）；解码结果按画布尺寸写 `filesDir/normalized/*.png` 再进 Transformer（4K 峰值 PSS 81.5 MB，与普通素材持平）。
- **转封装 vs 重编码实测**（12s、640×360@30、H.264+AAC 源）：无效果 → 转封装 770ms / 体积与画面同源（`videoEncoderName=null`）；加 `setEffects` → 重编码 4220ms（×5.5）/ 视频走硬编、**音频不重编**（`audioEncoderName=null`）。→ M3 做 trim 等纯裁剪操作尽量留在零重编码路径。
- 像素断言必须带容差（实测相对理论 RGB 偏差 5–15，来源 YUV 4:2:0 + 量化 + 关键帧抽帧）；`videoFrameCount` 偶发少 1–3 帧（~1%，硬件编码器帧节拍抖动，容器/轨道时长不变）→ 断言用 ±1% 容差。

### 3.2 知识库与仓库现状（2026-12-26 检索）

| 已有资产 | 位置 | 与本计划的关系 |
| --- | --- | --- |
| 图形 / 图片加载 / 内存笔记 | DevNote `20_Areas/Android/UI/Graphics`、`UI/ImageLoading`、`Performance/Memory` | M2 图像解码与内存策略的直接输入 |
| NDK / JNI / CMake 路线 | DevNote `20_Areas/Android/NDK-JNI/` | §7 选修（FFmpeg / C++ 音视频）的前置 |
| 性能 / 稳定性方法 | DevNote `20_Areas/Android/Performance/*`、AndroidToolkit `tools/perfetto`、`tools/ci` | M6 的指标口径与工具链 |
| 演示页 `feature:av` | AndroidToolkit `feature/av/.../learning/av/`（AudioDemoKit / VideoDemoKit） | M0 之前的旧演示，保留为「平台 API 入门」，不迁移进本仓 |
| **缺口：音视频 / 图像处理专门路线** | 无目录、无台账 | **本次新建** DevNote `20_Areas/Android/AVMedia/音视频与图像处理知识体系与学习路线.md` |

---

## 4. 技术选型

| 选择 | 理由 | 替代方案与为什么不选 |
| --- | --- | --- |
| **Media3 Transformer + Effect + Common（1.11.x）** | 官方现网主推的编辑/导出栈：图片输入、`Composition` 多序列、`EditedMediaItemSequence`、音频 `AudioProcessor`、`ScaleAndRotateTransformation` / `OverlayEffect` 等内置效果；能最快做出「图片 + 音频 → MP4」的可用产物 | 纯手写 `MediaCodec` + `MediaMuxer`：能理解原理但工作量数倍，先作为 M2/M6 的原理对照实验，不作为主路径 |
| **Media3 ExoPlayer + Session（已在 M0）** | 音频基线已跑通（`PlaybackService` + `PlaybackConnection` + 16 单测）；后续导出前的试听也用它 | 平台 `MediaPlayer`：无 Composition/预览能力 |
| **Kotlin + Compose + 单向数据流** | 与既有仓库风格一致；时间线/参数面板是典型状态驱动 UI | View 体系：无收益 |
| **单模块 `:app` → 分阶段模块化（§19）** | M1/M2 阶段单模块避免 Gradle 噪音（包即边界）；M3 起播放 / 编辑 / 导出三能力并存、包边界被跨能力调用穿过，此时按 §19 分阶段拆 `build-logic` 约定插件 + `:core:*` 基础库 + `:feature:*` 能力模块，每步可回归 | 一步铺开 15 个模块 / 提前拆 `feature:x:api+impl`：先制造构建噪音与空模块；仅在「≥2 消费方 / 强制边界 / 独立构建（`:lab:media`）」三条之一成立时才拆（YAGNI） |
| **Media3Effect / SurfaceProcessor 优先于手写 GL** | M5 自定义 shader 先走 Media3 官方封装，少踩 EGL/Surface 生命周期坑 | 直接写 `GLSurfaceView` + `SurfaceTexture`：作为 M5 的原理实验页（可选） |
| **CameraX（M5 可选）** | `VideoCapture` + `Recorder` 是最短的「拍摄素材进时间线」路径；`ImageCapture` 拍图同理 | `Camera2`：仅 M5 需要多摄/手动控制时再对照 |
| **FFmpeg**：暂不引入 | NDK 构建、体积与合规评估成本高；先官方栈保交付 | 岗位要求明确时（§7）用命令行/NDK spike 对照，不进入主线依赖 |
| **build-logic 约定插件（自写，NiA 范式）** | 多模块后避免每个 `build.gradle.kts` 复制 android/compose/ktlint/detekt 配置；模块脚本只剩依赖声明（官方大型项目指南 + Now in Android 做法） | 各模块自写配置（重复且阈值会漂移）/ 用 AndroidToolkit 的 convention 插件（ADR_002 不混用）；阶段 0 落地 |
| **包先行、模块随后；不拆 `api` / `impl`** | 单团队单 App，无独立发布 / 跨 feature 导航 key 需求；边界以现有包为事实依据再物理化 | 立即拆 `feature:x:api` + `impl`（NiA 为多团队 / 多 App 复用准备）：本项目无此需求 |
| **手工 DI 组合根（不上 Hilt / Metro / Koin）** | 模块约 15 个但装配单层（`:app` 构造依赖下传），无全局作用域需求 | Hilt（KSP；KSP 2.3.15 要求 KGP 2.2.10+，本仓 2.2.0 不满足）/ Metro（Kotlin-first，本轮未核实）/ Koin：等出现全局作用域或跨模块装配重复 ≥3 处再评估（§19 触发条件） |
| **测试：test-double（fake 实现接口）+ 可选 Roborazzi / Konsist** | NiA 不引 mock 库（fake 实现接口，配合状态机单测）；Roborazzi 做 JVM 截图回归（替掉手点 UI 走查）；Konsist 把依赖规则写成架构测试 | MockK / Mockito（不引）；Paparazzi（与 Robolectric 生态不兼容，不选） |
| **导航：M3 前不引库；多屏后再评估 Navigation 3** | 现状单屏；Navigation 3 已稳定（1.2.x，2026-11）但依赖 Compose 1.10+，本仓 Compose BOM 2024.10.00 需一并升级（stop condition） | 立即引入 Navigation Compose 2.10.x / Navigation 3：**2026-12-27 已决定暂不引入**——M3 用 `enum + when` 切换（§19.7 #1）；Navigation 3 留作后续可选（需先完成 Compose 升级评估） |

**新增依赖说明**（`media3-transformer` 已于 2026-12-27 spike 加入 `gradle/libs.versions.toml`，见 [`docs/notes/m1-transformer-spike.md`](./notes/m1-transformer-spike.md) §2）：

| 依赖 | 现有为什么不够 | 收益 | 状态（2026-12-27） |
| --- | --- | --- | --- |
| `androidx.media3:media3-transformer` | M0 只有 ExoPlayer + Session，只能播放不能编辑/导出 | 图片输入、`Composition` 合成、`Transformer.start()` 导出、进度与 `ExportResult` | **已加入**（1.11.1，Apache-2.0，ABI 无关）；仅 1 行 `version.ref = "media3"`，未升级既有组件 |
| `androidx.media3:media3-effect` | 无图像滤镜/变换/叠加能力 | 裁剪/缩放/旋转、灰度/着色、文字叠加、自定义 `GlEffect`、音频处理 | **已显式声明**（1.11.1，2026-12-27 M2 加入 `libs.versions.toml`；此前仅随 transformer 传递引入；Apache-2.0，ABI 无关） |
| （M4 按需）`media3-common` 已在传递依赖 | — | `AudioProcessor`、`ColorInfo` 等基础类型 | 传递依赖，M1 已用到 `MediaItem` / `MimeTypes` |
| `androidx.navigation3:navigation3-runtime` + `navigation3-ui` | 单 Activity 单屏，无导航 | M3 多屏（播放 / 编辑 / 导出）的 Compose-first 导航（`NavDisplay` + `NavKey`） | **暂不引入（2026-12-27 决定，§19.7 #1）**：M3 阶段 2 用 `enum + when`；Navigation 3（稳定 1.2.2，Apache-2.0）留作后续可选，届时需先评估 Compose BOM 升级（现 2024.10.00 → 需 Compose ≥1.10） |
| `kotlinx-serialization-json` + `org.jetbrains.kotlin.plugin.serialization` | 草稿 JSON 手写易错、无 schema | 时间线 / 草稿持久化（`:core:storage`） | **计划（M3 阶段 3）**：最新 1.13.0（2026-11-11，基于 Kotlin 2.4.10）**不可直接用**，须选与 Kotlin 2.2.0 metadata 兼容的旧代版本；Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | 现有单测只覆盖纯函数，状态机难测 | `ExportController` / `EditorStore` 状态机单测（`runTest` + 注入 `TestDispatcher`） | **计划（阶段 3）**：同 `kotlinx-coroutines` 1.9.0（不顺手升协程）；Apache-2.0 |
| `app.cash.turbine:turbine` | 同上 | `StateFlow` 状态序列断言 | **可选（阶段 3）**：手写 `take(n).toList()` 够用则不引；Apache-2.0；版本引入时登记 |
| `com.lemonappdev:konsist` | 依赖方向靠人工 review | 架构测试进 `check.sh`（core ↛ feature、ui 不引 media3、`core:model` 无 android import 等） | **计划（阶段 1 后）**：Apache-2.0（引入时复核）；版本引入时登记 |
| `io.github.takahirom.roborazzi:roborazzi` / `roborazzi-compose` + Robolectric | UI 走查靠真机手点，不可回归 | `ExportPanel` 五态、编辑页、design system 的 JVM 截图基线 | **计划（阶段 2/3 后）**：1.82.0（2026-12-13）；Apache-2.0；需 Robolectric 4.10+ 与 `@GraphicsMode(NATIVE)`；golden PNG 入库为规则例外（§19 未决 #4） |
| `androidx.media3:media3-test-utils` / `-robolectric` / `media3-inspector` | 缺播放器测试工具与轨道检查 | 播放器测试 / 导出文件轨道检查（与 `ExportProbe` 对照） | **可选（M6）**：随 media3 1.11.x（1.11 新增模块，坐标以 1.11.1 实际发布为准）；Apache-2.0 |
| `androidx.benchmark`（Macrobenchmark） | 启动 / 滑动基线无工具 | M6 基线 profile 与 UI 基准 | **可选（M6）**：Apache-2.0；测不到后台导出（导出基准仍走 `ScenarioRunner`） |

**版本纪律**：与 Toolkit v0.1.0 基线同代（AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / media3 1.11.x）；依赖只在本仓 `gradle/libs.versions.toml` 固定，不跟 Toolkit main 漂移；如需 Toolkit 能力（`KvStore` / `FeatureFlag` / `xlog` 等），按 AndroidToolkit ADR_002 D3 通过 JitPack tag 引入，当前 M0 无此依赖。

---

## 5. 里程碑（M0–M6）

每个里程碑结束时，**装到真机上的可观察行为**必须成立，而不是「代码写完」。

### M0 · 音频基线（已完成，2026-12-26 迁入本仓）

- 由 AndroidToolkit `apps:music` 迁出：`MainActivity`（Compose）+ `MusicScreen` + `PlaybackConnection`（`MediaController`）+ `PlaybackService`（`MediaSessionService`）+ `QueueNavigator`（纯函数队列）+ `MusicFormat`（纯函数格式化）+ `ToneLibrary`（运行时生成 WAV）。
- 包名 `com.daydreaminger.mediaapp`，应用名 `MediaApp`；独立构建配置（不依赖 Toolkit convention 插件）；`ktlint` + `detekt` 从第一天接入。
- **证据**：`:app:assembleDebug` 通过（debug APK 13.1 MB）；16 个 JVM 单测全绿（`QueueNavigatorTest` 10 + `MusicFormatTest` 6）；`ktlintCheck` / `detekt` 0 问题。
- **待真机确认（沿用旧 M0 未完成项）**：实际出声、切后台持续播放、通知栏/锁屏控制、耳机拔出暂停。
- **对照清单**：[`docs/m0-acceptance-checklist.md`](./m0-acceptance-checklist.md)（A 自动门禁已勾、B 静态核对已勾、C 真机待逐项勾选）。

### M1 · 最小合成导出：图片序列 + 音频 → MP4（1–2 周，约 6–8h）——**已完成（2026-12-27）**

> 证据：[`docs/evidence/m1.md`](./evidence/m1.md)（5 条验收对照 + 耗时/内存 + UI 走查 `docs/evidence/m1/ui-walkthrough.txt`；场景原文 `docs/evidence/m1/*.txt`，6 个场景 PASS）。

**目标**：App 内一键把「3–5 张运行时生成的图片 + 一段示例 WAV」导出成 MP4，能播、能存。

- 输入素材：运行时生成 4 张测试图（纯色 / 水平渐变 / 棋盘格 / 带文字的图），沿用 M0 `ToneLibrary` 思路——不往仓库塞二进制素材，也不申请存储权限；音频复用 `ToneLibrary` 生成的 WAV。
- 导出管线（主路径）：`MediaItem.Builder().setImageDurationMs(ms)` + `EditedMediaItem.Builder(...).setFrameRate(30)` 构造图片项；`EditedMediaItemSequence` 串起图片序列，另加 `withAudioFrom(...)` 的音频序列；`Composition` 交给 `Transformer`（`setVideoMimeType(VIDEO_H264)` + `setAudioMimeType(AUDIO_AAC)`）导出到 `filesDir/exports/`。
- 先做 **0.5 天 API 验证 spike**（记录到 `docs/notes/m1-transformer-spike.md`）：确认 1.11.x 图片输入 + Composition 的最小可编译写法、导出回调/进度、取消语义、失败码；验证结果反过来修订本节 API 细节。
  - **已完成（2026-12-27，真机 HUAWEI PCT-AL10 / Android 10 / API 29）**：3 图（红绿蓝各 4s，320×240@30fps）+ 12s WAV → 360 帧 H.264 + AAC，容器 12.000s，三色顺序正确，系统播放器可播（证据 `docs/evidence/m1-spike/`）；`setIsLooping(true)` 生效；错误码 `2005 / ERROR_CODE_IO_FILE_NOT_FOUND`；**取消无回调 + 留 0 字节文件 + 进度返回 `NOT_STARTED`（陈旧值）**；`SpikeRunner` + `MainActivity` 钩子留作 `pipeline/` 最小骨架。
- UI：导出按钮 + 进度 + 成功/失败状态；导出文件可被系统播放器/相册目录访问。
  - 进度：`getProgress` 结束前停在 99，完成时由调用方置 100；`cancel()` 后**自己**结束状态、停轮询、删 0 字节输出（不要等回调）；失败文案按 `ExportException.errorCode` 映射（`message` 是底层英文，不能直接给用户看）。
  - 真机取证注意：同一场景前 `am force-stop`（本机 EMUI 上连续 `am start` 复用到栈顶实例**不回调 `onNewIntent`**）；锁屏 / 息屏时 `am start` 送不到前台（先解锁保持亮屏）；无线 adb 下 `svc power stayon usb` 不生效。
- **验收（真机，可观察）**：
  1. 导出 10–15 秒 MP4，用系统播放器播放，画面按图顺序切换、音频完整；
  2. 用 `MediaExtractor`（或 `ffprobe`）核对轨道为 H.264 视频 + AAC 音频；**时长口径**：容器时长与视频轨时长 = 各图时长之和（±1 帧），音频轨与视频轨差 ≤ 1 帧（`ExportResult.approximateDurationMs` 是约值，仅作参考，不用于卡阈值）；
  3. 连续导出 3 次无 OOM、无 crash；
  4. 取消与失败路径各走一遍：取消后无残留 0 字节文件、状态回到可重试；不存在输入 → 有明确错误文案且无输出文件；
  5. 导出耗时、峰值内存记录到 `docs/evidence/m1.md`。
- **产出**：`pipeline/` 包（导出器 + 纯函数参数模型 + 单测）、导出页、spike 笔记、证据表。

### M2 · 图像处理管线（2 周，约 8–10h）——**已完成（2026-12-27）**

> 证据：[`docs/evidence/m2.md`](./evidence/m2.md)（3 条验收对照 + 像素对照表 + 4K 内存 + 转封装 vs 重编码；场景原文 `docs/evidence/m2/*.txt`，4 个场景 PASS）；设计依据与 API 核实：[`docs/notes/m2-image-effects.md`](./notes/m2-image-effects.md)。
> 范围说明：效果链已在导出管线（`image/` + `ExportClip.effects`）可用并由真机场景验证；**效果参数 UI 未做**（随 M3 时间线一起暴露）；EXIF 镜像与 API 23–27 的 `BitmapFactory` 分支属已知缺口（未真机验证）。

**目标**：图像不再是「原样塞进视频」，而是可缩放 / 裁剪 / 旋转 / 滤镜 / 叠加文字。

- 解码：`ImageDecoder`（API 28+）/ `BitmapFactory` 回退，`inSampleSize` / 目标尺寸约束、EXIF 方向处理、内存上限策略（4K 图不 OOM）。
- 处理：内置效果（`ScaleAndRotateTransformation`、`Presentation` 缩放、`OverlayEffect` 文字/贴图）与自定义 `GlEffect` / `MatrixTransformation` 的最小实现；滤镜入门可先 `RgbMatrix` / `RgbFilter` 类（按 1.11.x 可用 API 选择）。
- 原理：YUV420 ↔ RGB、`ColorInfo`（色彩空间/范围）、bilinear vs bicubic 缩放对比——用一张测试图做客观对比。
- 验收：
  1. 同一张测试图应用「缩放 + 旋转 + 灰度/着色 + 文字叠加」后的导出帧与预期一致（可抽帧对比/像素统计单测）；
  2. 4K 图输入导出不 OOM（记录峰值内存）；
  3. 「转封装 vs 重编码」耗时对比 1 组数据（输入已是 H.264/AAC 的样本）。
- **产出**：`image/` 包（解码策略 + 效果链构建 + 单测）、对比数据。

### M3 · 时间线与多素材编辑（2 周，约 8–10h）

**目标**：从「固定图片序列」演进为「可编辑时间线」：素材增删、顺序、每段时长、裁剪与拼接。

- 时间线模型：纯 Kotlin `data class` + 纯函数 reducer（`Clip(id, uri, type, trimStartMs, trimEndMs, durationMs, effects, overlay)` → `Timeline`），单测覆盖增删改排序；UI 只渲染 state、发 intent。
- 裁剪：`ClippingConfiguration.Builder().setStartPositionMs / setEndPositionMs`；拼接：`EditedMediaItemSequence`；图片段时长调节。
- 转场：`Composition` 不支持交叉淡化（官方限制）→ 先支持硬切 + 轻量「遮罩 / 叠加素材」过渡，并在文档里标注限制。
- 预览：优先 `CompositionPlayer`（按 1.11.x 实际 API），不可用则退化为低码率预览导出。
- 验收：
  1. `3 图 + 2 段视频 + 1 音频` 的 Composition 导出成功且顺序/时长正确；
  2. 调整任意片段顺序/时长后重新导出，结果与时间线一致；
  3. 草稿可持久化（`filesDir` JSON 即可），杀进程重进可恢复。
- **产出**：`timeline/` 包（模型 + reducer + 单测）、编辑页、`docs/notes/m3-transitions.md`（限制与替代方案）。
- **工程（§19 阶段 0–2）**：`build-logic` 约定插件；拆 `:core:model`（`Clip/Timeline/TimelineReducer` + 迁 `ExportNaming/ExportErrorMessages/ExportFormat` + `ExportModels` 纯数据）/ `:core:sample` / `:core:image` / `:core:media`（`ImageSequenceExporter` → `Media3Exporter` 实现 `Exporter` 接口）/ `:core:designsystem`（`MediaAppTheme`）与 `:feature:playback` / `:feature:export` / `:feature:editor`，`:app` 收敛为装配层（导航 + 组合根）；`:core:storage` 草稿 JSON（依赖版本见 §4 说明表）。**模块化不替代 M3 验收**：功能验收与迁移冲突时先保验收，迁移顺延到缓冲周（§19.4）。

### M4 · 音频处理（1–2 周，约 5–6h）

**目标**：音频不再是「整段贴上去」，而是可裁剪 / 淡入淡出 / 混音。

- 基础：采样率 / 声道 / 位深概念（44.1k vs 48k）；裁剪（同 `ClippingConfiguration`）；淡入淡出（自定义 `AudioProcessor`，如 `FadeAudioProcessor`）；音量包络；`ChannelMixingAudioProcessor` 混音（BGM + 原声）。
- 验收：
  1. 淡入淡出在导出音频里可测（抽段计算 RMS 能量趋势，单测验证）；
  2. 双轨混音后峰值 ≤ 0 dBFS、不削波；
  3. 音画同步偏差 ≤ 1 帧（记录测量方法）。
- **产出**：`audio/` 包、能量对比数据、`docs/evidence/m4.md`。
- **工程（§19 阶段 3）**：`:core:audio`（`FadeAudioProcessor` 等）；`:core:storage` 草稿落盘收尾；`:core:testing`（`FakeExporter` / `TestDispatcherRule` / 时钟抽象）+ `kotlinx-coroutines-test`（可选 Turbine），把 `ExportController` / `EditorStore` 状态机单测补齐。

### M5 · 相机与自定义渲染（2 周，可选）

**目标**：素材来源扩展到「拍一段」，渲染管线下探到自定义 shader。

- CameraX：`VideoCapture` + `Recorder`（`QualitySelector`、`MediaStoreOutputOptions`）录制短视频进时间线；可选 `ImageCapture` 拍照。注意 CameraX 的不可变 API（如 `withAudioEnabled()` 返回新实例，必须重新赋值）。
- 自定义渲染：走 `Media3Effect` / `SurfaceProcessor` 封装自定义 GLSL 滤镜（优先），或手写 `GLSurfaceView` + `SurfaceTexture` 的最小实验页（原理对照）；实现一个「亮度/对比度/着色」自定义滤镜（YUV → RGB → 变换 → 输出）。
- 验收：
  1. 自定义滤镜在预览与导出中效果一致（导出帧对比）；
  2. 录制的视频可进入时间线并参与导出；
  3. 若实现手写 GL 实验页：记录 EGL 初始化 / 纹理上传 / 帧率数值。
- **产出**：`camera/` 或 `render/` 包、GL 实验页（可选）、`docs/notes/m5-shader.md`。
- **工程（§19 阶段 4）**：手写编解码 / GL 对照进 `:lab:media`（不依赖 `core:media`，只借 `core:sample` 素材）；可选 Roborazzi 截图基线（`ExportPanel` 五态 + 编辑页）。

### M6 · 性能、稳定性与交付（1–2 周）

**目标**：把「能导」变成「导得稳、可度量、可复现」。

- 指标口径：导出耗时（秒 / 每秒成片）、峰值内存（`dumpsys meminfo`）、CPU / 温度、耗电（`dumpsys batterystats`）、预览首帧时间、音画同步偏差；每个里程碑的导出都记录同类指标，禁止跨批次直接比绝对值（需同机型、同素材、同口径）。
- 稳定性：多机型（至少 2 台真机 / 不同 API 级别）、异常素材（超大图 / 损坏音频 / 0 字节文件）、连续导出压力；release 构建 `R8`（`minifyEnabled` + proguard 规则），验证功能不残。
- 工程：`scripts/check.sh`（或 GitHub Actions，已预置基础版）跑 `assembleDebug` + `testDebugUnitTest` + `ktlintCheck` + `detekt`，M6 追加 `assembleRelease`；可选 baseline profile（参考 Toolkit `tools/startup` 的做法，但本仓自带最小实现）。
- 文档：README 补齐截图/GIF、已知限制、`docs/evidence/m6.md`（基线表 + 对比）。
- **验收**：release APK 可安装并走通 M1–M4 验收清单；证据表齐全；无 crash / ANR；按 §15 的正确性与性能验收表（Buffer 安全 / 内存趋势 / P50·P95 / 稳定性）逐项核对。
- **产出**：release APK、性能基线报告、README 终版。
- **工程（§19 阶段 4 收尾）**：`benchmark` 模块（Macrobenchmark，可选）；Konsist 架构测试全量接入 `check.sh`；模块依赖图与构建命令文档化（`module-map.md`）；Roborazzi golden 基线入库（若已引入）。

---

## 6. 周节奏（下班场景，10–12 周）

> 原则：工作日下班 1–2h 做「能在一晚内收口」的小任务（写一个纯函数 + 单测 / 跑一次实验）；周末 2–4h 做「需要真机 / 长耗时导出」的集成验收。P1 上线窗口（W3–W10）降速，只保 M1/M2 的轻量推进；宁可延后，不挤占交付。
> **2026-12-27 调整**：下表是 2026-12-26 版（M1 起点的 10–12 周节奏），第 1–8 周已随 M0–M2 完成而过去，保留作历史口径；**M3 起的周节奏以 §13（20 周双轨第 9–20 周）与 §19.4（模块化阶段时间线）为准**。

| 周 | 主线 | 下班动作 | 周末 | 产出 |
| --- | --- | --- | --- | --- |
| 第 1 周 | M1 spike + 管线骨架 | 读官方 `/transformations` 图片输入与 `/composition`；写 `pipeline/` 纯函数模型 + 单测 | 真机导出第一支 MP4 并写 spike 笔记 | 可导出 demo + 笔记 |
| 第 2 周 | M1 UI + 证据 | 导出进度/错误状态；MediaExtractor 轨道校验（单测或脚本） | 连导 3 次 + 记录耗时/内存 | `docs/evidence/m1.md` |
| 第 3 周 | M2 解码 | `ImageDecoder`/`BitmapFactory` 策略 + inSampleSize 单测/实验 | 4K 图导出压测 | 解码策略 + 内存数据 |
| 第 4 周 | M2 效果链 | 缩放/旋转/裁剪/文字叠加；颜色对比实验 | 导出帧对比与「转封装 vs 重编码」 | 滤镜 demo + 对比表 |
| 第 5 周 | M3 时间线模型 | `Clip`/`Timeline` pure reducer + 单测（增删改排序） | 时间线 UI（LazyRow）+ 编辑面板 | 模型 + UI |
| 第 6 周 | M3 裁剪/拼接 | `ClippingConfiguration` 接入；多序列构建 | 3 图 + 2 视频 + 1 音频 导出验收 | `docs/notes/m3-transitions.md` |
| 第 7 周 | M4 音频 | `AudioProcessor` 淡入淡出 + RMS 能量单测 | 混音 + 音画同步测量 | `docs/evidence/m4.md` |
| 第 8 周 | 缓冲 / 补验收 | 补 M2–M4 遗留；更新 DevNote 回写 | 真机长导出 + 内存/耗电 | 回写记录 |
| 第 9 周 | M5（可选） | CameraX `VideoCapture`/`Recorder` 最小录制 | 录视频进时间线导出 | 录制素材链路 |
| 第 10 周 | M5（可选） | `Media3Effect` 自定义 shader；GL 实验页（可选） | 预览/导出一致性对比 | `docs/notes/m5-shader.md` |
| 第 11–12 周 | M6 交付 | R8/proguard、`scripts/check.sh`、README | release APK 全量回归 + 基线报告 | release + `docs/evidence/m6.md` |

**最小可交付线**：M0 → M1 → M2 → M3 → M4（核心「图像处理 + 音频 → 视频」闭环）；M5 与 M6 的 baseline profile 为可选加项，时间不够时先保证 M1–M4 验收通过再补。

---

## 7. 选修方向（主线完成后，按目标岗位取舍，**选 1 个**）

| 方向 | 适合的岗位 | 最小动作 | 产出 |
| --- | --- | --- | --- |
| A. FFmpeg / NDK | 音视频开发工程师（要求 FFmpeg/C++） | 在 `labs/`（或独立分支）编译一个最小 FFmpeg 命令行/NDK 封装，完成同一段素材的「裁剪 + 拼接 + 转码」，与 Media3 方案做体积/性能/耗时对比 | 对比报告 + 否决/采纳结论（写回本仓 `docs/notes/`） |
| B. CameraX 影像 | 影像 / 相机 / 相册岗位 | 多摄切换、`ImageAnalysis` 实时滤镜（ML Kit / 简单图像算法）、拍照 → 相册 → 编辑闭环 | 影像链路 demo + 性能数据 |
| C. 端侧 AI 影像 | 端侧 AI / 影像算法岗位 | 接入一个端侧模型（超分 / 抠图 / 降噪，NCNN/MNN/TFLite 任一），对比端侧耗时/内存与云端 | 端侧推理 POC + 对比表 |
| D. 流媒体（不推荐主线） | 直播 / 推流岗位 | 仅在岗位明确要求时做 RTMP/HLS 的最小推拉流实验；否则不做 | 实验记录 |

---

## 8. 质量门禁与工程纪律

- **本仓自带**：`ktlint`（`.editorconfig`，android_studio 风格、max_line_length=120、允许尾逗号）+ `detekt`（`config/detekt/detekt.yml` 白名单式，阈值与 Toolkit 同源）；`testDebugUnitTest`；`assembleDebug`（M6 起加 `assembleRelease` / R8）。
- **一键检查**：`./scripts/check.sh`（debug 构建 + 单测 + ktlint + detekt；`--release` 追加 `assembleRelease`），已随 M0 预置；GitHub Actions `.github/workflows/ci.yml` 同口径（无设备步骤）。
- **不依赖 Toolkit 的 convention 插件**（ADR_002 D3.5）：M1/M2 单模块期构建配置自持（几十行可见）；M3 起按 §19 引入**自写** `build-logic` 约定插件（仍不依赖 Toolkit 的 convention 插件），规则文件（`.editorconfig` / `config/detekt/detekt.yml`）仍直接复制同源（单份），避免「规则在 A 仓、代码在 B 仓」的漂移。
- **多模块后（§19 阶段 1 起）**：每个模块由约定插件统一挂 `ktlintCheck` / `detekt`（阈值只有一份，`maxIssues = 0` 不放宽）；`scripts/check.sh` 聚合全部模块——JVM 模块跑 `test`、Android 模块跑 `testDebugUnitTest`（不用 Android 模块的 `test`，它会同时跑 debug/release 变体），聚合写法在阶段 0 确定并写入 `module-map.md` 构建命令；Konsist 架构测试（阶段 1 后）进 `check.sh`，规则不通过等同门禁失败。
- **提交纪律**：小步提交，消息说明「做了什么 + 证据在哪」；每个里程碑有对应 commit 或 tag（`v0.2.0-m1` 等，按需）。
- **文档真源**：本文件是 MediaApp 实践计划的唯一真源；AndroidToolkit 的 `docs/practice-e-music-app.md` 只保留迁移说明，不再更新。

---

## 9. 知识节点覆盖与回写清单

| 知识节点 | 本项目落点 |
| --- | --- |
| 容器格式 / 封装（MP4、轨道、时间戳） | M1（导出 MP4）、M2（转封装 vs 重编码） |
| 视频编码（H.264 / H.265、码率、关键帧） | M1–M2、M6（编码参数实验） |
| 音频编码与处理（AAC、采样率、AudioProcessor） | M1、M4 |
| 图像解码与内存（Bitmap、inSampleSize、EXIF、色彩空间） | M2、M6 |
| 渲染（OpenGL ES / EGL / Shader / YUV ↔ RGB） | M2 原理、M5 自定义效果 |
| 音画同步 / 首帧 / 导出稳定性 | M4、M6 |
| CameraX（拍摄与录制） | M5（可选） |
| 性能与稳定性方法（Perfetto / 内存 / 耗电） | M6（沿用 DevNote `Performance/*` 与 Toolkit `tools/*` 口径） |
| MediaSession / 前台服务（已有 M0） | M0 基线保留 |

**回写**：

- `20_Areas/Android/AVMedia/音视频与图像处理知识体系与学习路线.md`（本次新建，学习路线 + 岗位需求整合）
- 每个里程碑完成后在 `docs/evidence/` 落数据表；把可复用结论回写到 DevNote 知识库对应节点（实践验证记录）
- 仓库互链：AndroidToolkit README / ADR_002 ↔ 本仓 README；DevNote `40_Career` 路线在涉及音视频时指向本仓

---

## 10. 风险与缓解

| 风险 | 表现 | 缓解 |
| --- | --- | --- |
| Media3 Transformer API 演进（部分 `@UnstableApi`） | 升级后编译失败或行为变化 | 固定 1.11.x；每次升级先跑 M1 冒烟；spike 结论写进 `docs/notes/` |
| 图片 / 大图内存压力 | 4K 图 OOM、导出慢 | `inSampleSize` / 目标分辨率上限；导出分辨率与预览分离；记录峰值内存 |
| Composition 能力限制 | 交叉淡化不支持、序列约束 | 先硬切/叠加过渡，文档写明限制；不硬造不存在的 API |
| 真机导出耗时长、发热 | 验收成本高、指标波动 | 用短素材（10–15s）做验收；固定机型/温度/口径再对比；必要时放后台导出并显示进度 |
| 下班时间被 P1 挤占 | 里程碑拖延 | 设「最小可交付线」（M1–M4）；P1 窗口降速；宁可延后不欠债 |
| 范围膨胀（社交、直播、上架） | 做不完 | §1 非目标 + §7 选修单选；每季度复核一次岗位需求再调整 |

---

## 11. 能力分级：P0 必须掌握 / P1 会用即可 / P2 暂缓

> 来源：附件《Android 图像处理 + NDK + 音视频：AI 提效精简学习计划 v2.0》（2026-12-27 合入）。
> 原则：**不为「学完所有 C++ / OpenCV / FFmpeg API」而学**；把时间集中在无法靠生成代码替代的工程判断上——数据格式、内存所有权、线程模型、时间戳、真机测量。

### 11.1 P0 必须掌握（按领域）

| 领域 | 只保留这些核心 | MediaApp 落点 / 达标表现 |
| --- | --- | --- |
| C++ | 指针/引用、对象生命周期、RAII、智能指针、`vector`、移动语义基础、线程/锁 | N1–N2；能写安全的 Native 数据处理模块，`ImageBuffer` 所有权可解释 |
| 构建 | CMake、静态库/动态库、ABI、Debug/Release、Gradle NDK 集成 | N2；能构建并集成 `.so`，真机 `arm64-v8a` 跑通 |
| JNI | `JNIEnv`/`JavaVM`、动态注册、引用管理、异常、线程 attach/detach、DirectByteBuffer | N2；能解释对象与缓冲区生命周期，不跨线程误用 |
| 图像数据 | RGB/RGBA、YUV420、NV12/NV21/I420、Plane、`rowStride`、`pixelStride` | M2 / N3；能正确读取、转换并处理相机帧 |
| 图像处理 | 缩放、裁剪、旋转、灰度、阈值、滤波、边缘/轮廓、透视变换 | M2 / N3；能完成文档扫描核心流程或等效滤镜链 |
| Android 相机 | CameraX `ImageAnalysis`、`ImageProxy` 生命周期、背压、旋转/坐标变换 | M5 / N4（选修）；实时帧不堆积、不泄漏 |
| 音频基础 | PCM、采样率、位深、声道、缓冲区 | M4 / N5；能采集、播放并正确解释 PCM |
| 视频基础 | H.264/H.265 基础、帧率、GOP、关键帧、容器、编解码/封装 | M1–M2 / N4；能读懂媒体处理链路 |
| 时间同步 | PTS、DTS、TimeBase、音视频同步 | M4 / M6；能定位时间戳错误与音画不同步 |
| Android 媒体 | Media3、MediaCodec、MediaExtractor、MediaMuxer、Surface | M1–M6 / N4；能完成基础播放、解码、编码和封装 |
| GPU 基础 | Texture、Shader、EGL、Surface/SurfaceTexture | M2 原理 / M5 / N6；能完成基础滤镜和编码器 Surface 对接 |
| 工程验证 | 日志、单测、真机、性能基准、Native 崩溃定位 | M2 起逐里程碑记录；M6 形成基线 |

### 11.2 P1 会用即可（到瓶颈/需求出现再深入）

| 技术 | 学习深度 | 何时深入 |
| --- | --- | --- |
| OpenCV | `Mat`、常用 `imgproc` API、内存复用 | 算法复杂或性能成为瓶颈时（N3 可选） |
| libyuv | 常见格式转换、缩放、旋转 API | YUV 转换成为性能瓶颈时（N3） |
| FFmpeg | `ffprobe` / 命令行分析与转码；libavformat / libavcodec 概念 | 需要多格式兼容、复杂滤镜或跨平台处理时（§7 选修 A） |
| Oboe | 低延迟音频用途；能跑通采集/播放示例 | 做实时音频、语音或低延迟产品时 |
| NEON | 理解 SIMD 价值；用已有优化实现并做基准 | CPU 图像算法确有性能瓶颈时 |
| OCR / 端侧推理 | 先接成熟 SDK；掌握输入预处理、模型输入输出与耗时评估 | 需要离线、定制模型或端侧产品化时 |

### 11.3 P2 暂缓（没有明确业务需求不投主线时间）

- C++ 模板元编程、复杂协程、大型设计模式体系；
- 从零实现图像库、H.264/H.265 编码器或完整解码器；
- Vulkan、复杂 GPU Compute、图形引擎架构；
- 从零训练 OCR/目标检测模型；
- 完整 WebRTC、直播服务端和信令系统；
- 通读 OpenCV、FFmpeg 全部源码。

**取舍原则**：优先掌握数据格式、生命周期、线程、时间戳和性能测量；具体算法/API 尽量借助成熟库和 AI 辅助完成。

---

## 12. 三条底层数据链路（手写对照，服务于 M1–M5）

> 与现有主线的分工：**产品路径仍走 Media3（Transformer / Effect / ExoPlayer）保交付**；三条手写链路放进 `native/` 与 `lab/`（或单独分支）做原理对照，目的是能解释、能排查、能测量——不是取代 Media3。

### 12.1 图片 / 相机图像处理

```text
CameraX ImageAnalysis / Bitmap
        ↓
ImageProxy Plane / ByteBuffer
        ↓
Kotlin Adapter（格式、宽高、stride）
        ↓ JNI
C++ ImageBuffer
        ↓
libyuv（按需格式转换）
        ↓
OpenCV / 自定义轻量算法
        ↓
结果 Buffer / GPU Texture / OCR 输入
```

- 关键检查：`ImageProxy` 关闭后不得再用其底层 Buffer；不得假定 YUV plane 紧密排列；避免无意义的 YUV→RGB→YUV 往返。
- 本项目落点：M2 用 Media3 Effect 做产品路径；N1–N3 在 `native/` 用同一张测试图手写实现，输出像素结果与耗时对照。

### 12.2 视频解码与导出

```text
MediaExtractor
    ↓ compressed sample + PTS
MediaCodec Decoder
    ↓ Surface / decoded frame
OpenGL ES（可选滤镜）
    ↓
MediaCodec Encoder
    ↓ encoded sample + PTS
MediaMuxer
    ↓
MP4
```

- 关键检查：Codec 状态变化、输入/输出 Buffer 释放、格式变化通知、EOS、时间戳单位、轨道写入顺序。
- 本项目落点：M1 用 Transformer 出可用 MP4；N4 在同一素材上手写一遍「解码 → 编码 → 封装」，与 Transformer 输出做轨道/时长/耗时对照，结论写 `docs/notes/`（也能解释 Transformer 内部的失败模式）。

### 12.3 音频采集与封装

```text
AudioRecord / Oboe（选修）
        ↓ PCM
音量 / 重采样 / 简单 DSP（按需）
        ↓
MediaCodec AAC Encoder
        ↓ encoded audio + PTS
MediaMuxer（与视频轨道合并）
        ↓
MP4
```

- 关键检查：采样率与声道配置、PCM 数据长度、音频时间戳连续性、编码器 EOS 与释放。
- 本项目落点：M4 用 Media3 `AudioProcessor` 做产品路径；N5 用 `AudioRecord → AudioTrack` 对拍 + AAC 编码 + 与视频轨道合并，M0 的 `ToneLibrary` WAV 作为现成测试输入。

---

## 13. 双轨 20 周排期（产品主线 M × 底层加练 N）

> 口径：按附件计划的 20 周 × 8–10h/周 编排；若按上班族「下班 4–6h/周」，日历周期约 ×1.5（≈30 周），与 26 周计划错峰——P1 上线窗口只保留产品主线的小任务。**表内「产品主线」是 Must，「底层加练」可按 §16 优先级裁剪。**

| 周 | 产品主线（M，Must） | 底层加练（N，对应附件 A–E 阶段） | 本周证据 |
| --- | --- | --- | --- |
| 1–2 | M0 真机验收（`m0-acceptance-checklist.md` C 部分）+ M1 API 验证与最小导出 | **N1**：C++ `ImageBuffer`（宽高/格式/stride/容量/所有权）+ RAII / 边界测试（阶段 A 第 1–2 周） | M0 勾选结果；M1 可播 MP4 + spike 笔记；N1 边界用例 |
| 3–4 | M1 UI + 轨道校验 + 证据表 | **N2**：CMake / `.so` / ABI + JNI 动态注册、引用管理、DirectByteBuffer（阶段 A 第 3–4 周） | `docs/evidence/m1.md`；真机 `arm64-v8a` 调通 `.so` |
| 5–6 | M2 解码策略（`ImageDecoder`/`inSampleSize`/EXIF）+ 效果链 | **N3**：RGB/YUV420/NV12/I420、stride/pixelStride、libyuv 转换（阶段 B 第 5、7 周） | 4K 图不 OOM；YUV 转换与参考结果一致 |
| 7–8 | M2 收口（滤镜/叠加导出帧对比、转封装 vs 重编码） | **N3 续**：OpenCV 基础（缩放/裁剪/滤波/阈值/轮廓）或轻量 C++ 实现；CameraX `ImageAnalysis` 帧接入（阶段 B 第 6、8 周） | 导出帧对比报告；实时帧队列有界不堆积 |
| 9–10 | M3 时间线模型 + 裁剪/拼接；**模块化阶段 0–1**：`build-logic` 约定插件 + `:core:model` / `:core:sample` / `:core:image` / `:core:media`（§19.4） | **N3 收尾（可选：透视矫正 / OCR 接 SDK）**；开始 **N4 媒体探测**：用 `MediaExtractor`/`MediaMetadataRetriever` 读自己导出的文件（阶段 B 第 9 周 + 阶段 C 第 11 周概念） | M3 导出正确；媒体探测报告（容器/轨道/时间戳）；模块依赖图 + `check.sh` 全模块绿 + 单测不降 |
| 11–12 | M3 UI + 转场限制记录 + 草稿持久化；**模块化阶段 2–3 起步**：`:feature:playback` / `:export` / `:editor` + 导航（方案 A：`enum + when`，默认）+ `:core:designsystem` + `:core:storage`；Konsist 起步（§19.4） | **N4**：手写解码链路 `MediaExtractor → MediaCodec Decoder → Surface`（阶段 C 第 13 周） | 能解释输入/输出 Buffer、格式变化、EOS；解码帧与 Transformer 一致；`:app` 只剩装配层 |
| 13–14 | M4 音频处理（裁剪/淡入淡出/混音）；**模块化阶段 3**：`:core:audio` + `:core:testing`（`FakeExporter` / `TestDispatcherRule`） | **N4 续**：手写编码导出 `MediaCodec Encoder → MediaMuxer`（阶段 C 第 14 周） | 手写 MP4 可播放；M4 的 RMS/同步数据；状态机单测（fake 替身） |
| 15–16 | M4 证据 + 缓冲/回写；M5 起步（可选）；可选 Roborazzi 截图基线（§19 阶段 4） | **N5**：`AudioRecord` PCM → `AudioTrack` 对拍 → AAC 编码 → 与视频轨道合并（阶段 C 第 10、15 周） | PCM 无变速/错声道；AAC 轨道与时长正确 |
| 17–18 | M5：Media3Effect 自定义滤镜 / CameraX 录制；**模块化阶段 4**：`:lab:media`（对照实验与 `cpp/` 隔离） | **N6**：OpenGL ES 纹理 / Shader / FBO + EGL / SurfaceTexture → 编码器输入 Surface 实时滤镜（阶段 D 第 16–17 周，可裁） | 滤镜进入导出文件；EGL 流程可解释；lab 不进产品依赖 |
| 19–20 | M6：性能 / 稳定性 / 交付（R8、`scripts/check.sh --release`、基线表）；`benchmark`（可选）+ Konsist 全量 + 模块依赖图收尾 | **E 阶段**：整合、基准（Perfetto / 耗时 / 内存 / 帧率）、异常恢复、文档与演示（第 18–20 周） | 基线报告 + §15 验收表 + 最终验收清单勾选 |

**阶段交付对应**：

| 附件阶段 | 周次 | 交付物 | 在 MediaApp 里的形态 |
| --- | --- | --- | --- |
| A C++ 与 NDK 最小必需 | 1–4 | 最小 Native Image SDK（Kotlin 经 JNI 调用，带测试与 Native 日志） | `native/common`、`native/jni` + `ImageBuffer` 单测 |
| B 图像处理与实时视觉 | 5–9 | CameraX + Native + OpenCV/libyuv 的扫描/滤镜 Demo（OCR 接 SDK，不训练模型） | `image/` 的 `lab/` 对照页 |
| C 音视频基础与媒体 API | 10–15 | MediaLab：探测、播放、解码、编码、PCM 录制、音视频封装 | `pipeline/` 的对照实验（M1–M4 并存） |
| D GPU 与实时滤镜 | 16–17 | 实时 GPU 滤镜录制 Demo | `render/` 或 GL 实验页（M5） |
| E 整合、性能与工程化 | 18–20 | 可复现构建的 Demo 工程 + 基线 + 文档 | M6 交付物 + `docs/evidence/` |

> 模块策略（**2026-12-27 调整 → 详见 §19 与 [`docs/notes/architecture-modularization.md`](./notes/architecture-modularization.md)**）：原「继续单模块 `:app` 起步、等边界稳定再拆 `:lab` / AAR」已由用户指示升级为**分阶段模块化**——阶段 0 `build-logic` 约定插件 → 阶段 1 `:core:*` 基础库（`model` / `sample` / `image` / `media` / `designsystem`）→ 阶段 2 `:feature:*` 能力模块（`playback` / `export` / `editor`）+ 导航 → 阶段 3 `:core:audio` / `:core:storage` / `:core:testing` → 阶段 4 `:lab:media`（`cpp/` 用 CMake `externalNativeBuild` 接入）与 `benchmark`。每阶段须 `scripts/check.sh` 全模块绿、单测不降、M1/M2 真机场景回归；不拆 `api`/`impl`、不拆动态特性。`native/`（N1–N2）随 `:lab:media` 落地，不再单独拆 `:lab` 模块。

---

## 14. AI 提效工作流与项目规则

> AI 的定位是**实现加速器和代码审查助手**，不是 Native 正确性的最终裁判。项目级规则写入 [`AGENTS.md`](../AGENTS.md)；工作流包（角色 / 门禁 / 任务分流 / OpenSpec 规格 / 技能）在 `.ai/`（接入自 `10_Projects/AIWorkflow`，技能桥接 `.workbuddy/skills/`）。本节是理念与 7 步闭环，`.ai/` 是可执行的规则载体，两者配合使用。

### 14.1 固定闭环（每个任务按 7 步走）

1. **先让 AI 读上下文**：项目结构、相关源码、依赖版本（`gradle/libs.versions.toml`）、targetSdk / minSdk、NDK / CMake 版本。
2. **先设计再编码**：要求先给数据流、线程模型、内存所有权、错误处理、文件改动计划。
3. **小步生成**：一次只做一个可编译功能，不让 Agent 一次生成整个引擎。
4. **要求测试**：正常输入、边界输入、非法输入、重复调用、并发、资源释放。
5. **本地构建 + 真机验证**：跑 Gradle / CMake / 单测 / 设备验证，把完整日志交回 AI 分析。
6. **人工审查高风险**：JNI 引用、Native 内存释放、stride 计算、线程同步、时间戳、MediaCodec 状态机、许可证。
7. **记录基准**：设备、系统版本、输入规格、轮次、均值 / P50 / P95、内存、帧率（落 `docs/evidence/`）。

### 14.2 适合交给 AI / 不要无条件相信 AI

| 适合交给 AI | 人工验收重点 |
| --- | --- |
| API 用法总结、脚手架（CMake / JNI 壳 / Gradle）、格式转换样板、测试生成、崩溃与日志分析、基准数据整理、文档初稿 | 核对当前依赖版本与官方文档；本地构建 / ABI / 链接结果；测试是否覆盖真实风险；复现并验证根因，不接受猜测式修复；优化前后同设备同条件复测 |

**不要无条件相信的部分**：

- JNI 引用是否跨方法 / 跨线程有效、是否正确释放；
- `ByteBuffer` / `ImageProxy` / `MediaCodec` Buffer 的有效期与所有权；
- YUV plane 的 offset、`rowStride`、`pixelStride` 与裁剪区域计算；
- PTS / DTS、TimeBase、轨道写入顺序、EOS 处理；
- 多线程队列、锁、回调线程与资源关闭顺序；
- 设备是否支持某编码格式、分辨率、Profile / Level 与硬件能力；
- Native 性能是否真的提升（是否引入额外复制 / 内存峰值 / 功耗）；
- FFmpeg / OpenCV 等依赖的许可证、编译配置与分发义务。

### 14.3 可复用任务提示词

```text
你是 Android NDK/C++ 多媒体工程助手。请先检查我提供的项目文件和依赖版本，不要假设 API 版本。

目标：<描述一个单一、可验收的功能>
输入与输出：<数据格式、尺寸、线程、结果>
约束：<Android minSdk、NDK/CMake、ABI、现有架构、性能要求>

开始编码前，请先输出：
1. 数据流和线程模型；
2. 每个缓冲区/对象的所有者、有效期和释放位置；
3. 是否发生数据复制及原因；
4. 可能的异常和设备兼容性风险；
5. 预计修改的文件和验证命令。

实现要求：
- 优先使用项目已有依赖和官方 API，不擅自升级版本；
- 保持改动范围最小，禁止无关重构；
- 补充正常、边界、非法输入和资源释放测试；
- 对不确定的 API 或行为标注待核实项，不要编造；
- 完成后列出变更文件、构建/测试结果和未验证风险。
```

### 14.4 项目级规则（已落地 `AGENTS.md`）

要点：Native 必须说明内存所有权与释放位置；JNI 必须说明线程上下文、引用类型与异常处理；图像代码必须写明 PixelFormat / 宽高 / stride / pixelStride / buffer capacity；实时链路必须写明生产者-消费者、队列容量与丢帧策略；媒体代码必须明确时间戳单位、TimeBase、EOS、资源释放顺序；不允许只凭模拟器结果下性能结论；新增第三方库必须记录版本 / ABI / 许可证 / 理由；代码产出必须附可执行的构建与测试命令。

---

## 15. 正确性与性能验收补充（M2 / M4 / M6 必测）

> 不预设所有设备达到同一绝对数值：先在同一设备、同一输入、同一构建条件下建立基线，再做优化对比。每项基准至少多轮，Debug / Release 分别记录；持续相机 / 音视频任务必须在真机测，并观察温升与降频影响。

| 维度 | 必测内容 | 最低验收 | 本项目何时验 |
| --- | --- | --- | --- |
| 图像正确性 | RGB/YUV 转换、旋转、裁剪、边界像素 | 与参考结果对比无明显错色 / 错位 | M2、N3 |
| Buffer 安全 | 空 Buffer、小容量、非紧密 stride、重复调用 | 不越界、不使用已释放内存 | N1–N4 单测 |
| JNI | 高频调用、异常返回、线程切换 | 无引用泄漏、无跨线程 JNIEnv 误用 | N2 |
| 实时处理 | 输入 FPS、处理 FPS、队列长度、丢帧 | 队列有界，负载过高时按策略丢帧 | M5、N3（CameraX） |
| 视频处理 | 解码/编码结果、PTS、EOS、音画同步 | 输出可播放，时间戳合理 | M1、M4、N4 |
| 音频处理 | 采样率、声道、录制与播放时长 | 无明显变速、错声道或持续断音 | M4、N5 |
| 内存 | Java Heap、Native Heap、峰值内存 | 多次运行后无持续增长趋势 | M2、M6 |
| 性能 | 平均值、P50、P95、CPU/GPU、耗时 | 优化前后可重复测量 | M6 |
| 稳定性 | 前后台切换、旋转、打断、取消、重复开始/停止 | 资源能正确释放，失败后可恢复 | M0 清单 + M6 |

落表格式：每个维度在 `docs/evidence/<里程碑>.md` 写清「设备 / 系统版本 / 输入规格 / 构建类型（Debug|Release）/ 轮次 / 平均·P50·P95 / 内存峰值 / 备注」。

---

## 16. 时间有限时的优先级

> 附件 §10 的优先级 + 本项目「产品闭环」目标的折中：**两条路线按目标选，别互相拉扯**。

| 目标 | 执行顺序 |
| --- | --- |
| **先要作品 / 交付**（演示、作品集、能导出成片） | M1 → M2 → M3 → M4 → M6 → N4（对照实验）→ N1–N2 → N3 → N6 |
| **补底层岗硬要求**（JD 写 NDK / JNI / C++ / MediaCodec） | N1 → N2 → M1（保底交付）→ N4 → N3 → M2 → M3 → M4 → N6 |

通用原则（与附件一致）：

1. 先完成 C++/JNI/数据生命周期（N1–N2）——图像与音视频共用的基础；
2. 优先图像 + CameraX（N3 + M2/M3）——边界清晰，容易形成可展示成果；
3. 再 Media3 + MediaCodec 基础流程（M1–M4 + N4）——先能播、解、编、封，不急于深入 FFmpeg；
4. 最后 OpenGL / EGL 实时滤镜（N6 + M5）——只有产品确实需要处理后录制才投入；
5. 按需加 FFmpeg、Oboe、NEON、Vulkan 或 WebRTC——不要为了覆盖技术栈而学。

**最小可交付线不变**：M1–M4（图像处理 + 音频 → 视频闭环）；N1–N2 是底层最低配（面试/排障能讲清数据与生命周期），其余 N 项按 §16 表裁剪。

---

## 17. 来源

- Android Developers：Media3 Transformer（`/media/media3/transformer`、`/transformations`、`/composition`、`/effects`、`/preview`）、MediaCodec（`/media/platform/media-codec`）、MediaMuxer（`/media/muxer`）、CameraX（`/media/camera/camerax`）、OpenGL ES（`/develop/ui/views/graphics/opengl`）——2026-12 检索。
- 2026-12 公开招聘信息关键词归纳（智联招聘、BOSS 直聘、优普、OPPO / 腾讯招聘官网等）——方向性观察，非精确统计。
- 知识库现状：DevNote `20_Areas/Android` 目录检索（2026-12-26）；AndroidToolkit `docs/practice-e-music-app.md`、`docs/adr/ADR_002-repo-split-strategy.md`。
- 附件《Android 图像处理 + NDK + 音视频：AI 提效精简学习计划 v2.0》（20 周，2026-12-27 合入）：其 §2 知识分级、§3 AI 工作流、§6 三条数据链路、§7 验收、§10 优先级分别对应本文 §11–§16；其 §8 资料清单（NDK/JNI、CMake、OpenCV、libyuv、CameraX、Media3、MediaCodec、FFmpeg、OpenGL ES、Oboe、Perfetto、cppreference）并入 DevNote `20_Areas/Android/AVMedia/音视频与图像处理知识体系与学习路线.md` 的现网资源。
- AIWorkflow 工作流包（2026-12-27 接入）：`10_Projects/AIWorkflow/.ai/`（内核规范 12 个、内核技能 11 个、android 能力包 13 个、OpenSpec 模板 8 个）；本仓落地为 `.ai/`（项目事实层在 `.ai/project/`，硬隔离区）+ `AGENTS.md` + `.workbuddy/skills/`（23 个技能薄壳）。§18 的能力→面试对照沿用同一份能力分级与证据表。
- 模块化与第三方库（2026-12-27 检索，详见 `docs/notes/architecture-modularization.md` §9）：Now in Android（`docs/ModularizationLearningJourney.md`、`build-logic/convention`、`core:testing`、`benchmarks`）；Android Developers《大型项目构建指南》（`/build/large-projects`）与《Android build 结构》；Navigation 3 发布页（1.0.0 2025-11-19、1.2.0 2026-09-23、1.2.2 2026-11/12）；Roborazzi 1.82.0（2026-12-13，1.56.0 起兼容 AGP 9）；kotlinx.serialization 1.13.0（2026-11-11）与 kotlinx.coroutines 1.11.0 / 1.12.0-rc01；Media3 1.11.2（2026-12-21）与 1.12.0-rc01（2026-11-25，minSdk 24）。

---

## 18. 求职与面试对照（2026-12-27 新增）

> 目的：把「学什么 / 做什么」翻译成「面试能答什么 / 简历能写什么 / 作品能演示什么」。
> 口径：**不背 API 名**，要能讲清五件事——数据格式、所有权、线程、时间戳、测量；没做过的不装会，只说「没做过 + 我的思路 / 取舍」。
> 用法：每完成一个里程碑，回到本节对应行自测；把不会的写成 `docs/notes/interview-<里程碑>.md` 的「面试卡」（3 个问题 + 我的回答 + 缺口），再排进下周任务。（M0–M2 面试卡已于 2026-12-27 补齐：`interview-m0.md` / `interview-m1.md` / `interview-m2.md`。）

### 18.1 面试考察的四类资产与本仓证据

| 资产 | 面试怎么考 | 本仓对应 | 证据位置 |
| --- | --- | --- | --- |
| 基础技能 | 手写 / 口述：Kotlin、协程、数据结构、JNI 基础、Gradle、CMake | §11.1 P0 十二域 | 源码 + 单测（`app/src/test/`） |
| 领域知识 | 「MP4 里有什么」「YUV420 三种排布」「PTS 和 DTS 区别」「为什么音画不同步」 | §11 P0 领域 + §12 三条数据链路 | `docs/notes/` 原理笔记 + §18.3 速答卡 |
| 工程规范 | 「怎么保证质量」「怎么定位线上问题」「怎么和 AI 协作」 | ktlint / detekt 门禁 + `scripts/check.sh` + CI + `.ai/` 工作流 | `AGENTS.md`、`.ai/project/**`、提交历史 |
| 实测经验 | 「优化了多少 / 怎么测的 / 什么机型」 | 里程碑测量与失败复盘 | `docs/evidence/<里程碑>.md`、`docs/notes/` |

### 18.2 能力 → 面试题 → 证据 → 达标（P0 领域）

| 领域 | 典型面试题（示例） | 回答要点（骨架） | 本仓落点 / 证据 | 达标判据 |
| --- | --- | --- | --- | --- |
| 图像数据 | YUV420 的 I420 / NV12 / NV21 有什么区别？`rowStride` 与 `pixelStride` 是什么？拷贝图像为什么会错位/绿边？ | Y/U/V 分 plane vs UV 交错；stride 含行尾 padding；按行 + stride 拷贝，不能整块 `arraycopy` | M2 / N3；YUV 转换对照用例 | 能画内存布局，能说出 stride 写错时的现象与修法 |
| 图像处理 | 双线性 / 双三次差在哪？大图如何防 OOM？EXIF 方向怎么处理？ | `inSampleSize` / 目标分辨率先降尺寸再解码；EXIF Orientation 读后旋转或矩阵；GPU 缩放 | M2；4K 图导出压测记录 | 能说出内存估算公式与实测峰值 |
| Android 相机 | `ImageAnalysis` 怎么不丢帧不卡顿？`ImageProxy` 何时 close？前后摄镜像怎么算？ | 分析器内拷贝后立即 close；单帧/有界队列背压；坐标变换矩阵 | M5 / N3（可选） | 能解释「拷贝一次」的时机与代价 |
| 音频基础 | 采样率 / 位深 / 声道含义？44.1k ↔ 48k 怎么处理？AAC 编码为什么有编码延迟？ | 采样定理；重采样；AAC priming / encoder delay；PCM 帧与时间戳对应 | M4 / N5；`ToneLibrary` PCM 生成 | 能解释时长 = 采样数 / 采样率 与实际偏差来源 |
| 视频基础 | I / P / B 帧与 GOP？码率控制 CBR / VBR / CRF？MP4 里有哪些关键 box？ | 关键帧与随机访问；GOP 越长压缩越好、seek 越贵；`ftyp/moov/mdat` 与 faststart | M1 导出 + N4 媒体探测 | 能用 `MediaExtractor` / `ffprobe` 读轨道并解释 |
| 时间同步 | PTS 与 DTS 区别？为什么音画不同步？TimeBase 是什么？ | 显示时间 vs 解码时间（B 帧重排）；统一微秒 / TimeBase；比对音视频 PTS 与首尾帧 | M4 音画同步测量（≤ 1 帧）+ N4 | 能给出测量方法与一次真实偏差的定位过程 |
| Android 媒体 | MediaCodec 状态机与常见坑？MediaExtractor / MediaMuxer 使用顺序？Media3 Transformer 有什么限制？ | configure→start→输入/输出→EOS→stop→release；格式变化通知；Buffer 归属；轨道先 add 再 start；`Composition` 不支持交叉淡化 | M1–M4 + N4 / N5 | 能定位一次花屏 / 卡顿 / 导出失败属于哪一层 |
| GPU 基础 | Surface 与 SurfaceTexture 的关系？EGL 做什么？YUV→RGB 放 shader 还是 CPU？ | 生产者-消费者 buffer 队列；EGL 管理上下文与 surface；shader 3×3 矩阵 + 偏移 | M2 原理 / M5 / N6 | 能画出纹理上传与渲染一帧的流程 |
| C++ / 内存 | RAII 如何保证异常安全？`unique_ptr` / `shared_ptr` 怎么选？`vector` 扩容与 move？ | 析构保证释放；所有权语义；避免无主 `new`；预 reserve 防重分配 | N1 `ImageBuffer` + 边界单测 | 能解释 `ImageBuffer` 每块内存的所有者与释放点 |
| JNI | `JNIEnv` 能跨线程缓存吗？局部 / 全局引用区别？循环里创建引用会怎样？异常怎么处理？ | `JNIEnv` 线程绑定（attach / detach 成对）；局部引用作用域结束释放但循环里要 `DeleteLocalRef`；`ExceptionCheck` | N2 动态注册 + `DirectByteBuffer` | 能写出一个无泄漏的 JNI 调用并说明线程上下文 |
| 构建 | CMake 如何接进 Android？ABI 是什么？Debug / Release 差异？ | `externalNativeBuild` + `abiFilters`；`CMAKE_BUILD_TYPE`；so 打包到 APK `lib/<abi>/` | N2 真机 `arm64-v8a` 跑通 | 能复现构建并解释 `.so` 被谁加载 |
| 性能与稳定性 | 怎么测导出耗时与内存？为什么不能拿模拟器下性能结论？P50 / P95 怎么取？ | 同设备 / 同素材 / 同口径多轮；Debug 与 Release 分开；`dumpsys meminfo` / Perfetto；模拟器只做趋势 | M6 + `docs/evidence/` | 能拿出基线与优化前后两组数据并解释波动 |

### 18.3 口述速答卡（八股 → 实作对照）

| 主题 | 一句话答案 | 本仓验证点 |
| --- | --- | --- |
| YUV420 三种排布 | I420 = Y + U + V 三 plane；NV12 = Y + 交错 UV；NV21 = Y + 交错 VU | N3 转换对照 |
| stride / pixelStride | `rowStride` 是行首到下一行首的字节数（含 padding），`pixelStride` 是相邻采样间距 | N3、M2 解码 |
| PTS / DTS | PTS 是显示时间，DTS 是解码时间；有 B 帧时二者不同，解码器按 DTS 输入、按 PTS 输出 | N4 解码链路 |
| TimeBase / 单位 | 媒体层时间戳以「微秒 + 轨道 TimeBase」表示；跨层换算统一到微秒 | M4、N4 |
| MediaCodec 状态机 | configure → start → 输入/输出队列 → 输入 EOS → 输出 EOS → stop → release；不可跳步、不可重复 configure | N4 / N5 |
| Buffer 归属 | `dequeueInputBuffer` 写完后 `queueInputBuffer`；`dequeueOutputBuffer` 用完后必须 `releaseOutputBuffer` | N4 / N5 |
| MP4 封装 | `ftyp` 声明品牌、`moov` 存轨道与索引、`mdat` 存样本；`moov` 在前才支持边下边播 | N4 手写导出 |
| 音画同步 | 音视频各自时间戳对齐显示时间轴，偏差 ≤ 1 帧；测量用抽帧 / 音频 RMS 对位或 PTS 比对 | M4 |
| 内存峰值 | 解码先采样、逐帧释放、避免整段缓存；峰值用 `dumpsys meminfo` 观察 | M2 / M6 |
| JNI 引用 | 局部引用随 native 方法返回回收，循环里大量创建要 `DeleteLocalRef`；跨线程 / 长期持有用全局引用 + 显式释放 | N2 |
| 主线程与 ANR | 写盘、解码、导出都不得在主线程；UI 只做渲染与轻量状态更新 | M0 起沿用、M1 导出 |
| Media3 限制 | `Composition` 不支持交叉淡化；图片项时长由 `setImageDurationMs` 决定；部分 `with*` 返回新实例 | M1 / M3 文档记录 |

### 18.4 规范与协作经验（面试怎么讲）

- **工程规范**：一句话是「质量靠门禁，不靠自觉」。可讲：ktlint（`.editorconfig` 与 IDE 共用）+ detekt 白名单式规则（阈值有理由，`maxIssues = 0`）+ `scripts/check.sh` 一键门禁 + CI 同口径；不为了变绿放宽阈值。
- **证据纪律**：一句话是「没有执行证据就不说完成」。可讲：`Reasoning ≠ Evidence`，证据优先级（实际测试 > 构建 > 运行时复现 > 静态分析 > 推理）；未真机就写「未真机验证 + 剩余风险」；性能只认同设备同素材同口径。
- **AI 协作**：一句话是「把上下文、流程、验证三件事制度化」。可讲：`.ai/` 工作流——项目画像（`project-profile.yml`）+ 项目事实层（`module-map` / `key-classes` / `api-contracts` / `conventions`）+ 任务分流（Simple / Normal / Complex）+ 角色门禁（测试签收 / 安全 / 性能）+ OpenSpec 规格（requirements → design → tasks → test-plan → review）+ stop conditions（新依赖 / 新权限 / 公共契约变更先上报）。
- **架构与模块化**：一句话是「先包后模块，边界有事实依据再物理化」。可讲：M1/M2 单模块按媒体域分包（包即边界）→ M3 边界稳定后 build-logic 约定插件 + `:core:*` 基础库 + `:feature:*` 能力模块（依赖单向 `app → feature → core`，feature 互不依赖，`core:model` 纯 JVM）；为什么暂不上 Hilt（手工组合根够用）；为什么不拆 `api`/`impl`（无独立发布需求）；用 Konsist 把依赖规则变成测试；迁移分阶段、每阶段门禁不降（§19）。
- **AI 不可信清单**（能主动说出这些，面试里是加分项）：JNI 引用跨线程有效性、Buffer 有效期与所有权、YUV stride 计算、PTS / DTS 与 EOS、锁与回调顺序、设备编解码能力、Native 是否真的更快、第三方库许可证。
- **排障方法**：定现象与口径 → 定位层级（容器 → 编解码 → 时间戳 → 渲染 / UI）→ 最小复现 → 修复 + 回归测试 → 写 `docs/notes/` 留档（可复述的案例 = 面试素材）。

### 18.5 作品集与简历表达

**三句话项目介绍（骨架，数字待里程碑补齐）**

> MediaApp 是一个 Android 端「图片 + 音频 → 视频」的合成导出工具，用 Media3 Transformer / Effect 做图片序列、滤镜、时间线与音频处理，导出 H.264 + AAC 的 MP4。我负责从零搭建：独立 Gradle 工程、播放基线（MediaSessionService + Compose + StateFlow，16 个 JVM 单测）、ktlint/detekt 门禁与 CI。导出耗时 / 峰值内存 / 音画同步偏差等基线与优化对比记录在仓库 `docs/evidence/`。

**简历 bullet 模板（每条一个证据，数字填空）**

- 基于 Media3 Transformer + `Composition` 实现图片序列 + 音频合成导出 MP4（H.264 / AAC），在 `<机型>` 上 `<N>` 秒素材导出耗时 `<X>` 秒、峰值内存 `<Y>` MB。
- 实现图片解码与效果管线（`ImageDecoder` / `inSampleSize` / EXIF / 自定义 `GlEffect`），4K 图输入峰值内存 `<Z>` MB 且无 OOM。
- 设计时间线模型 `Clip` / `Timeline` + 纯函数 reducer，覆盖增删改排序与草稿恢复，单测 `<n>` 例。
- 建立工程质量门禁：ktlint + detekt（白名单阈值）+ 一键 `check.sh` + GitHub Actions，主分支 0 告警；引入 AI 协作规范（`.ai/` 工作流 + stop conditions + 证据纪律）。
- 按媒体域解耦为多模块：`build-logic` 约定插件 + `core:*` 基础库（纯 JVM 模型 `core:model`、图像 `core:image`、导出引擎 `core:media` 等）+ `feature:*` 能力模块，依赖单向 `app → feature → core`，以 Konsist 架构测试固化规则；单元测试 `<n>` 例，Roborazzi 截图基线 `<m>` 张。

**演示脚本（M1–M4 完成后，5 步 2 分钟）**

1. 打开 App → 查看示例素材 / 生成的测试图（说明不申请存储权限、素材运行时生成）。
2. 选图 / 设每张时长 / 加滤镜与文字 → 预览。
3. 导出 → 展示进度与结果状态 → 系统播放器播放成片。
4. 用 `adb` + `MediaExtractor` 展示轨道（H.264 + AAC）与时长误差。
5. 打开 `docs/evidence/` 展示耗时 / 内存 / 同步偏差数据与一次优化前后对比。

**仓库可读性清单**：README 有状态表 + 运行方式；`docs/` 有证据与笔记；提交是小步且有意义的 message；`AGENTS.md` / `.ai/` 展示工程规范与 AI 协作能力。

### 18.6 JD 关键词对照（依据 §2 的招聘观察）

| JD 关键词 | 岗位类型 | 本仓对应 | 当前准备度（2026-12-27） | 补强动作 |
| --- | --- | --- | --- | --- |
| Media3 / ExoPlayer / MediaSession | 音视频 / 播放 | M0 | ✅ 已有代码与单测，真机待勾选 | 勾 `m0-acceptance-checklist.md` C 部分 |
| Media3 Transformer / Composition | 视频编辑 | M1 / M3 | 计划中 | 0.5 天 spike + M1 落地 |
| MediaCodec / MediaMuxer / MediaExtractor | 音视频底层 | N4 / N5 | 计划中 | N4 手写解码 → 编码 → 封装对照 |
| H.264 / H.265 / AAC / MP4 | 音视频底层 | M1–M2 / N4 | 计划中 | 导出后用 `MediaExtractor` / `ffprobe` 核对 |
| OpenGL ES / Shader / EGL | 渲染 / 编辑 | M2 原理 / M5 / N6 | 计划中 | 先用 Media3 Effect，再补 GL 实验页 |
| CameraX | 影像 / 相机 | M5 / N3 | 可选 | 仅在投影像岗时补 |
| 音画同步 / 性能 / 内存 / 稳定性 | 全部 | M4 / M6 | 计划中 | 每里程碑记录 `docs/evidence/` |
| NDK / JNI / C++ / CMake | 音视频 / Native | N1–N2 | 计划中 | 底层岗优先做（§16 第二行路线） |
| FFmpeg | 音视频底层 | §7 选修 A | 未开始（诚实说未做） | 仅 JD 明确要求时做对照 spike |
| 端侧 AI / OCR | 影像算法 | §7 选修 C | 未开始 | 非主线，不写进简历 |
| Gradle 多模块 / 构建体系 / 架构设计 | 客户端架构 / 基础架构（兼有加分项） | §19（模块解耦 + 约定插件 + 架构测试） | 计划中（M3 阶段 0–2 落地） | 阶段 0–2：`build-logic` + `core:*` + `feature:*` + 依赖方向测试 |

### 18.7 面试前自检清单

- [ ] 能脱稿画出 §12 三条数据链路（图片 / 相机、视频解码导出、音频采集封装），并标出所有权与时间戳
- [ ] §18.2 P0 十二域中至少 8 个能答出「原理 + 本仓怎么做的 + 踩过的坑」
- [ ] 能讲 2 个完整案例：现象 → 定位层级 → 最小复现 → 修复 → 回归与证据
- [ ] 能拿出至少 1 组真实性能 / 内存 / 同步数据（含设备、口径、Debug|Release）
- [ ] 能讲清 AI 协作流程与「AI 不可信清单」
- [ ] 能演示一个 APK（M1–M4 任一阶段）并解释导出文件的轨道与时长
- [ ] 简历上的每个数字都能在 `docs/evidence/` 找到出处
- [ ] 对不会的（FFmpeg / Vulkan / 端侧 AI）直接说没做过，并给出「如果要做我会怎么切入」
- [ ] 能解释选型取舍：为什么主路径用 Media3 而不是手写 MediaCodec；什么时候才引入 FFmpeg
- [ ] 能画出 §19 的目标模块图，讲清依赖方向、每个模块的拆分依据（≥2 消费方 / 强制边界 / 独立构建）以及为什么不拆 `api`/`impl`、为什么暂不上 Hilt

### 18.8 时间窗口与投递节奏

- **最小可投线**：M1–M2 完成（能演示「图片 + 音频 → MP4 + 滤镜」并有一组耗时 / 内存数据）——可投「Android 音视频 / 视频编辑」初级岗。
- **覆盖剪辑类岗位**：M3–M4 完成（时间线、裁剪拼接、音频处理、音画同步数据）。
- **覆盖要求 NDK / JNI 的岗位**：N1–N2 完成（`ImageBuffer` + `.so` + JNI 动态注册，能在真机讲清内存与引用）。
- 投入节奏沿用 §6 / §13（下班 4–6h / 周）；求职期每周固定 30–60 分钟做「证据 → 口述 / 简历句」的改写，不额外加学新东西。

### 18.9 与 AIWorkflow 技能的衔接

| 阶段 | 使用技能（`.workbuddy/skills/` 薄壳 → `.ai/skills/` 真源） | 产出 |
| --- | --- | --- |
| 需求 / 规格 | `android-requirements`（+ `openspec` 模板） | `.ai/project/specs/<feature>/requirements.md`（EARS 验收 + 追溯矩阵） |
| 方案设计 | `android-architecture` | `design.md`、`.ai/project/references/architecture.md` / `module-map.md` 更新 |
| 任务拆分 | `task-breakdown` | `tasks.md`（子任务 + 角色 + 验收） |
| 实现 | `implementation` / `android-feature-dev` | 代码 + 单测（符合 `conventions.md`） |
| 测试 | `android-test-gen` / `testing` / `android-e2e-acceptance` | 单测 + 真机验收记录 |
| 评审与收口 | `review` / `android-quality-release` / `android-performance` | 评审结论、`docs/evidence/<里程碑>.md`、`scripts/check.sh` 结果 |
| 学习与面试复盘 | `learning` | `docs/notes/interview-<里程碑>.md`（3 个问题 + 我的回答 + 缺口） |
| 画像 / 桥接维护 | `python .ai/scripts/detect_stack.py .`、`gen_bridges.py` | `project-profile.yml`、`.workbuddy/skills/` |

> 说明：`.ai/project/specs/` 是运行时生成目录（当前为空）；**每完成一个里程碑，至少留一份规格 + 一份证据 + 一张面试卡**，这就是求职时能直接拿出来的「规范 + 经验」材料。

---

## 19. 模块解耦与架构演进（2026-12-27 调整）

> 来源：用户指示「基于 MediaApp 的学习路线，划分对应的模块解耦，拆分不同能力和基础库功能，从架构设计的方向，结合 GitHub 上最新有更新和流程的第三方开源库，进行学习路线的调整」。
> 详细设计（模块职责表、代码映射、依赖规则、迁移步骤、库选型核实出处、未决项）：[`docs/notes/architecture-modularization.md`](./notes/architecture-modularization.md)。本节是摘要 + 对 §4/§5/§6/§8/§13/§18 的调整口径。

### 19.1 判断：为什么从 M3 开始拆、拆到什么程度

- **时机**：M1/M2 只有播放 + 导出两块，单模块按媒体域分包够用；M3 起 **播放 / 编辑 / 导出** 三能力并存、包边界被跨能力调用穿过——此时拆模块有事实依据。
- **原则**：**包先行、模块随后**。每拆一个 Gradle 模块必须满足其一：① ≥2 个真实消费方；② 强制边界 / 依赖方向（如 `core:model` 纯 JVM、Media3 不外泄）；③ 独立构建或隔离（`:lab:media`、`build-logic`）。否则不拆（YAGNI）。
- **不做**：不拆 `feature:x:api`/`impl`（无多团队 / 独立发布需求）；不拆动态特性；不上 Hilt/Metro/Koin（单层装配，手工组合根够用）；不引 MockK/Mockito（fake 实现接口）。

### 19.2 目标模块（分阶段到达，不是一次铺开）

| 模块 | 类型 | 职责（一句话） | 引入阶段 |
| --- | --- | --- | --- |
| `build-logic` | composite build | 约定插件：`mediaapp.android.application` / `.library` / `.library.compose` / `.feature` / `mediaapp.jvm.library`（统一 SDK、JVM 17、ktlint、detekt） | 阶段 0 |
| `:app` | application | 装配层：`MainActivity`、`MediaAppNavHost`、组合根、manifest / res、`src/debug/.../dev` 取证框架 | 阶段 2 收敛 |
| `:feature:playback` | android feature | 播放：`PlaybackService` / `PlaybackConnection` / `MusicScreen` / `QueueNavigator` / `MusicFormat` | 阶段 2 |
| `:feature:export` | android feature | 导出 UI 与状态机：`ExportController` / `ExportPanel` / `ExportUiState` / `ExportIntents` | 阶段 2 |
| `:feature:editor` | android feature | 编辑：`EditorStore` / `EditorScreen` / 时间线列表 / 效果参数面板 | 阶段 2（M3） |
| `:core:designsystem` | android lib | `MediaAppTheme` / 色板 / 图标 / 通用组件 | 阶段 1（可延后） |
| `:core:model` | **JVM lib** | 纯 Kotlin：`Clip` / `Timeline` / `TimelineReducer` / `ExportRequest` / `ExportOutcome` / `ExportNaming` / `ExportErrorMessages` / `ExportFormat`（零 Android 依赖） | 阶段 1 |
| `:core:image` | android lib | 图像解码与效果链：`ImageSourceDecoder` / `ImageGeometry` / `ImageEffects` / `EffectChainBuilder` | 阶段 1 |
| `:core:media` | android lib | 导出引擎：`Exporter` 接口 + `Media3Exporter`（现 `ImageSequenceExporter`）+ `ExportProbe`；唯一 Transformer 适配点 | 阶段 1 |
| `:core:sample` | android lib | 运行时示例素材：`ToneLibrary` / `TestImageLibrary`（演示与测试共用） | 阶段 1 |
| `:core:storage` | android lib | 草稿 JSON 持久化 `DraftStore` + 目录契约（`drafts/`） | 阶段 3（M3 末–M4） |
| `:core:audio` | android lib | `AudioProcessor`（淡入淡出 / 混音）+ PCM 参数模型 | 阶段 3（M4） |
| `:core:testing` | lib | `FakeExporter` / `TestDispatcherRule` / 时钟抽象 / 断言辅助 | 阶段 3（M4） |
| `:lab:media` | lab | N 轨对照（手写 MediaCodec / MediaMuxer、GL 实验页、`cpp/`）；不参与产品依赖 | 阶段 4（M5） |
| `benchmark` | benchmark | Macrobenchmark（启动 / 页面切换）；导出基准仍走 `ScenarioRunner` | 阶段 4（M6，可选） |

### 19.3 依赖方向（硬规则，由 Konsist 架构测试固化）

```text
:app → :feature:* → :core:*（model / image / media / designsystem / sample / storage / audio）
禁止：core ↛ feature / app；feature:A ↛ feature:B；core:model 出现 android.* / androidx.*；
      Media3 类型出现在 core:media / core:image / core:audio / feature:playback 之外；lab ↛ core:media
跨能力协作：经 core:model 的数据契约 + :app 组合根回调，不引入事件总线 / 服务定位器。
```

### 19.4 迁移阶段时间线（与 §13 对齐）

| 阶段 | 周次 | 动作 | 验收 | 可裁剪 |
| --- | --- | --- | --- | --- |
| 0 构建层 | 第 9 周（0.5–1 天） | `build-logic` 约定插件 + settings `includeBuild` + `:app` 切换；配置缓存 `problems=fail` 仍过 | `check.sh` 绿；APK 行为/大小不变 | 否 |
| 1 基础库 | 第 9 周（1–2 天） | `:core:model`（纯 JVM，先迁纯函数 + 单测）→ `:core:sample` → `:core:image` → `:core:media` → `:core:designsystem` | 模块 `test`/`testDebugUnitTest` 全绿；单测 49 不降；`core:model` 无 `android.` import | 否（`designsystem` 可延后） |
| 2 能力模块 + 导航 | 第 10 周（2–3 天） | `:feature:playback` / `:export` / `:editor` + 导航（默认方案 A：`enum + when`；方案 B Navigation 3 需确认）+ `:app` 只留装配 | M1/M2 场景冒烟 + M3 三屏可切换 | 否 |
| 3 音频 / 草稿 / 测试 | 第 13–14 周（M4） | `:core:audio`、`:core:storage`、`:core:testing` + `kotlinx-coroutines-test`（可选 Turbine） | 状态机单测（fake 替身）+ M4 验收 | `core:testing`/Turbine 可裁 |
| 4 实验 / 基准 / 架构测试 | 第 17–20 周（M5–M6） | `:lab:media`、`benchmark`（可选）、Konsist 全量接入 `check.sh`、Roborazzi 基线（可选） | 依赖规则自动挡回归；lab 不进产品 | 可裁（面试加分） |

**裁剪规则**：模块化是可维护性投资、不是里程碑验收项；功能验收与迁移冲突时先保功能验收，迁移顺延到缓冲周（第 12、16 周）；但阶段 0/1/2 不允许半途停（半模块化的构建最糟）。

### 19.5 第三方库选型（2026-12-27 核实，完整版见笔记 §6）

| 库 / 工具 | 状态 | 最新核实（2026-12-27） | 引入时机 | 一句话理由 |
| --- | --- | --- | --- | --- |
| `build-logic` 约定插件（自写） | 必做 | 随 AGP API（无独立版本） | 阶段 0 | NiA 范式；模块脚本只剩依赖声明 |
| Navigation 3 | 暂不引入（已决定，§19.7 #1） | 稳定 1.2.2（2026-11/12）；1.0.0 稳定于 2025-11-19 | 后续可选（M3 用 `enum + when`） | Compose-first；但需 Compose 1.10+（现 BOM 2024.10.00），升级要单独立项 |
| kotlinx-serialization | 计划 | 1.13.0（2026-11-11，基于 Kotlin 2.4.10） | 阶段 3（`:core:storage`） | 草稿 JSON；**须选与 Kotlin 2.2.0 兼容的旧代版本** |
| kotlinx-coroutines-test | 计划 | 同 coroutines 1.9.0（最新稳定 1.11.0，2026-05-08） | 阶段 3 | 状态机单测（注入 TestDispatcher） |
| Turbine | 可选 | 本轮未核实版本 | 阶段 3 | `StateFlow` 序列断言；手写够用则不引 |
| Konsist | 计划 | 未核实直接版本（第三方规则库引 0.17.3） | 阶段 1 之后 | 把依赖规则写成测试进 `check.sh` |
| Roborazzi（+ Robolectric） | 计划 | 1.82.0（2026-12-13）；1.56.0 起兼容 AGP 9 | 阶段 2/3 后 | JVM 截图回归（`ExportPanel` 五态、编辑页）；golden PNG 入库已获例外（<10 张，§19.7 #4） |
| Media3 `test-utils` / `inspector` | 可选 | 1.11 新增模块（1.11.2 于 2026-12-21） | M6 | 播放器测试与轨道检查 |
| Macrobenchmark | 可选 | 未核实版本 | M6 | 启动 / 滑动基线（测不到后台导出） |
| Hilt / Metro / Koin | 暂不选 | KSP 2.3.15 要求 KGP 2.2.10+（本仓 2.2.0）；Metro 未核实 | 触发条件满足再评估 | 单层装配手工组合根够用 |
| Media3 1.11.1 → 1.11.2 / 1.12 | 另立项 | 1.11.2（2026-12-21）；1.12.0-rc01（2026-11-25）将 minSdk 提至 24 | 需确认 | 现有 `addListener` + `onCompleted/onError` 已在新 API 上；升 1.12 要先定 minSdk 23→24 |

### 19.6 学习路线调整对照（改了什么 + 新增学什么）

| 位置 | 调整 |
| --- | --- |
| §4 技术选型 | 「单模块 `:app` 起步」→「单模块 → 分阶段模块化」；新增 5 行选型（约定插件 / 包先行不拆 api-impl / 手工 DI / test-double + Roborazzi + Konsist / 导航暂不引）；新增依赖说明表追加 8 行（状态：候选 / 计划 / 可选） |
| §5 M3–M6 | 每个里程碑追加「工程（§19 阶段 x）」条目：M3 = 阶段 0–2（+ 草稿），M4 = 阶段 3，M5 = 阶段 4（lab），M6 = 阶段 4 收尾（benchmark / Konsist / 依赖图） |
| §6 周节奏 | 顶部注记：第 1–8 周已过去，M3 起以 §13 第 9–20 周 + §19.4 为准 |
| §8 门禁 | convention 插件说明 + 多模块聚合规则（JVM `test` / Android `testDebugUnitTest`）、Konsist 进 `check.sh` |
| §13 双轨排期 | 第 9–20 周「产品主线」列插入模块化阶段动作；模块策略一段改写为分阶段方案 |
| §18 求职 | §18.4 增「架构与模块化」讲法；§18.5 增 1 条简历 bullet；§18.6 增 Gradle 多模块 / 架构设计行；§18.7 增 1 条自检 |

**新增学习知识点**（原 §9 / §11 未覆盖的工程向内容）：

1. **Gradle 多模块与约定插件**：composite build（`includeBuild`）、独立 version catalog、convention plugin（`java-gradle-plugin` + `gradlePlugin {}`）、配置缓存与 Isolated Projects（禁 `allprojects/subprojects`）、AGP 9 前向注意（去掉 `kotlin.android`、`BaseExtension` → `ApplicationExtension/LibraryExtension`、`kotlinOptions` → `kotlin { compilerOptions }`、kapt → KSP）。
2. **模块边界与架构测试**：依赖规则可执行化（Konsist），`internal` 优先与 Public Surface Registry，`api` vs `implementation`。
3. **测试策略升级**：test-double（fake 实现 `Exporter` 接口）替代 mock；`TestDispatcher` 注入；Roborazzi + Robolectric `@GraphicsMode(NATIVE)` 的 JVM 截图回归；golden 基线的版本化。
4. **Compose 导航**：Navigation 3（`NavKey` + `NavDisplay` + 状态驱动）与「不引导航库先枚举切换」的取舍——先理解数据流再决定是否引入。
5. **第三方库调研方法**：版本节奏（Media3 1.11.2 / 1.12-rc、Navigation 3 1.2.x、Roborazzi 1.82、serialization 1.13）、许可证、ABI、Kotlin metadata 兼容、AGP 9 兼容，落到 §4 说明表并标注「已核实 / 未核实」。

### 19.7 未决项（**2026-12-27 用户已确认第 1 / 4 / 5 项；其余待对应时点决定**）

1. **导航**：**【已确认】采用方案 A**——阶段 2 用 `enum + when` 切换，不引入导航库；Navigation 3 仅在后续页面数增加 / 需要深链时另立项，且须先完成 Compose BOM 升级评估（2024.10.00 → 2026 稳定线）。
2. **kotlinx-serialization 版本**（待阶段 3 引入时确认）：选与 Kotlin 2.2.0 metadata 兼容的旧代；或先做 Kotlin 2.2.0 → 2.2.10+ 小升级（同时满足将来 KSP 最低要求）。
3. **Media3 1.12 的 minSdk 24**（待 1.12 stable 时确认）：暂锁 1.11.x，到 1.12 stable 再决策是否放弃 API 23。
4. **Roborazzi golden PNG 入库**：**【已确认】接受例外**——仅测试断言基线 PNG 可入库，限定关键屏（预计 < 10 张）；媒体素材仍运行时生成。
5. **公开 API 变更**：**【已确认】阶段 2 执行**——`ImageSequenceExporter` 改名 `Media3Exporter` 并实现 `Exporter` 接口；`ExportController` 改构造注入 `Exporter`；同步 `api-contracts.md` / `key-classes.md`。
6. **M5 模块归属**（待 M5 立项）：相机 / 自定义渲染是否新开 `feature:capture`（默认先并入 `feature:editor`，自定义 `GlEffect` 放 `core:media`）。
7. **`:core:sample` 长期定位**（待真实素材接入）：真实图库 / 相机输入落地后降为测试 / debug 专用（或并入 `core:testing`）。
8. **`dev/` 中 `TransmuxScenario` 直连 `media3-transformer`**（阶段 1 落地时决定）：`:app` debug 保留依赖，或 `core:media` 暴露 `TransmuxProbe` 封装。

---

## 20. 知识资产沉淀与索引（2026-12-27）

> 目的：每个阶段的实践都沉淀成「可复核、可复用、可面试」的资产，并落进对应结构，而不是散在对话或临时文件里。
> 跨仓库台账：DevNote [`20_Areas/Android/AVMedia/MediaApp实践经验验证记录.md`](../../../20_Areas/Android/AVMedia/MediaApp实践经验验证记录.md)（分阶段 → 知识点 → 代码 → 验证 → 资产）；知识地图：[`20_Areas/Android/AVMedia/音视频与图像处理知识体系与学习路线.md`](../../../20_Areas/Android/AVMedia/音视频与图像处理知识体系与学习路线.md)。

### 20.1 当前已落地资产核对（2026-12-27）

| 阶段 | 状态 | 规格（`specs/`） | 原理笔记（`docs/notes/`） | 实测证据（`docs/evidence/`） | 面试卡 | 知识库落点 |
| --- | --- | --- | --- | --- | --- | --- |
| **M0** 音频基线 | 代码 / 16 单测 ✅；真机 C 项 🟡 | —（迁入项目，以验收清单代替） | —（设计理由写在 `PlaybackService` / `PlaybackConnection` KDoc） | `docs/m0-acceptance-checklist.md`（A/B ✅、C1–C14 待勾、D 表空） | `interview-m0.md` | DevNote 记录 §2.1 |
| **M1** 最小合成导出 | ✅ | `.ai/project/specs/m1-image-input/`（brief / requirements / design / tasks / traceability，状态 done） | `m1-transformer-spike.md` | `m1.md` + `m1/*.txt`（6 场景 + UI 走查）+ `m1-spike/*`（3 文件） | `interview-m1.md` | 记录 §2.2；AVMedia 路线「M1 正式 + M2 实测补充」段 |
| **M2** 图像处理管线 | ✅ 管线（效果 UI 留 M3） | —（**缺口**：无独立规格） | `m2-image-effects.md` | `m2.md` + `m2/*.txt`（4 场景） | `interview-m2.md` | 记录 §2.3；AVMedia 路线同上 |
| **架构 §19** 模块化 | 规划（未落地） | — | `architecture-modularization.md` | — | — | 记录 §2.4 |
| **M3–M6 / N 轨** | 未开始 | — | — | — | — | 记录 §2.5（计划产出的资产清单） |

其他已有：`docs/practice-plan.md`（计划 / §11 能力分级 / §12 数据链路 / §13 排期 / §18 面试对照 / §19 模块化 / 本节）、`.ai/project/**`（事实层与规则）、`README.md`、`docs/evidence/m1/ui-walkthrough.txt`。

### 20.2 六件套结构（资产放哪）

| 层 | 载体 | 回答什么 | 命名规则 |
| --- | --- | --- | --- |
| 计划 / 决策 | `docs/practice-plan.md` | 为什么做、做到什么程度 | 唯一真源（§4 选型 / §5 里程碑 / §18 面试 / §19 模块化 / §20 索引） |
| 规格 | `.ai/project/specs/<feature>/` | 需求与验收怎么定义、可追溯 | 5 件：brief / requirements / design / tasks / traceability |
| 原理笔记 | `docs/notes/<主题>.md` | API 事实、踩坑、设计依据 | `m<里程碑>-<主题>.md`（架构类可不带里程碑） |
| 实测证据 | `docs/evidence/m<N>.md` + `docs/evidence/m<N>/*.txt` | 数字从哪来、怎么复现 | 场景报告 + UI 走查；每场景前 `am force-stop` |
| 面试卡 | `docs/notes/interview-m<N>.md` | 能脱稿讲清什么、缺口在哪 | 3 问 + 回答骨架 + 本仓证据 + 缺口 + 自评 |
| 知识库 | DevNote `AVMedia/` 记录（本项主台账）+ 路线文档 + `知识体系/` | 跨项目复用 | 每阶段收口在记录加行并回写路线 §3 / §6 |

### 20.3 当前缺口（沉淀视角）

1. **M0 真机 C1–C14 未勾、D 结果表空**（后台播放 / 通知栏 / 锁屏 / 耳机拔出 / 焦点无真机证据）。
2. **M2 无独立规格**：M2 直接按 §5 实施；后续 M3 起按 `m1-image-input` 样式建规格。
3. **缺自动化**：UI 走查靠手点 + `uiautomator dump`；效果依赖真机抽帧；Roborazzi / Compose 测试未引（§19 阶段 2/3 后）。
4. **技术缺口**（已写入 M1/M2 证据 §7）：EXIF 镜像未处理、API 23–27 分支未真机、`EffectChainBuilder` 无 JVM 单测、`videoFrameCount` 偶发抖动未定根因、`onFallbackApplied` 未观察到。
5. **N 轨（C++ / JNI / 手写 MediaCodec·Muxer / AudioRecord / GL）未开始**，对应能力节点暂无实践资产。

### 20.4 里程碑收口清单（每阶段照做）

1. **规格**：`.ai/project/specs/<feature>/`（5 件）；确无独立规格时在该里程碑证据里写明原因。
2. **笔记**：`docs/notes/m<N>-<主题>.md`——API 事实（版本 + 签名级）、踩坑、设计依据、与官方文档差异。
3. **证据**：`docs/evidence/m<N>.md` + 原文 `docs/evidence/m<N>/*.txt`；真机数据带设备 / 口径 / 轮次；UI 走查带坐标与文本。
4. **面试卡**：`docs/notes/interview-m<N>.md`（3 问 + 回答骨架 + 证据 + 缺口 + 自评）。
5. **知识库回写**：DevNote `MediaApp实践经验验证记录.md` 对应阶段表加行；AVMedia 路线 §3 状态、§6 勾选；必要时补 `知识体系/` 对应 L 级行。
6. **事实层与索引同步**：`docs/practice-plan.md` §5 状态 + 本节表；`.ai/project/**` 事实层；`README.md`；提交信息写「做了什么 + 证据在哪」。
