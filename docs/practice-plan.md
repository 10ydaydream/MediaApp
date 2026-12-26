# MediaApp 实践计划：图像处理 + 音频 → 视频

> 状态：计划定稿（2026-12-26）；**M0 音频基线已完成并迁入本仓**（由 AndroidToolkit `apps:music` 迁出，包名改为 `com.daydreaminger.mediaapp`，16 个 JVM 单测 + ktlint/detekt 全绿，debug APK 13.1 MB）。
> 前身文档：AndroidToolkit `docs/practice-e-music-app.md`（旧目标「本地音乐播放器」已废止，该文保留为迁移记录）。
> 仓库：<https://github.com/10ydaydream/MediaApp>（在 DevNote 中作为子模块位于 `10_Projects/MediaApp`，与 AndroidToolkit 同级）。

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
- 图片输入的时长与帧率由 `setImageDurationMs` / `setFrameRate` 决定，`EditedMediaItem` 的 duration 不要另行硬设（图片场景由 MediaItem 图像时长决定）。
- Media3 部分 `with*` 是不可变方法（返回新实例，原对象不变）→ 编码时以 1.11.x 实际签名为准，设置后做一次导出冒烟验证。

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
| **单模块 `:app` 起步** | 当前只有 UI + pipeline 两类代码，拆模块会先制造 Gradle 噪音 | 立即拆 `:core:media` / `:feature:editor`：等 M3 时间线模型稳定后再评估（YAGNI） |
| **Media3Effect / SurfaceProcessor 优先于手写 GL** | M5 自定义 shader 先走 Media3 官方封装，少踩 EGL/Surface 生命周期坑 | 直接写 `GLSurfaceView` + `SurfaceTexture`：作为 M5 的原理实验页（可选） |
| **CameraX（M5 可选）** | `VideoCapture` + `Recorder` 是最短的「拍摄素材进时间线」路径；`ImageCapture` 拍图同理 | `Camera2`：仅 M5 需要多摄/手动控制时再对照 |
| **FFmpeg**：暂不引入 | NDK 构建、体积与合规评估成本高；先官方栈保交付 | 岗位要求明确时（§7）用命令行/NDK spike 对照，不进入主线依赖 |

**新增依赖说明**（M1 时加入 `gradle/libs.versions.toml`）：

| 依赖 | 现有为什么不够 | 收益 |
| --- | --- | --- |
| `androidx.media3:media3-transformer` | M0 只有 ExoPlayer + Session，只能播放不能编辑/导出 | 图片输入、`Composition` 合成、`Transformer.start()` 导出、进度与 `ExportResult` |
| `androidx.media3:media3-effect` | 无图像滤镜/变换/叠加能力 | 缩放旋转、裁剪、文字/贴图叠加、自定义 `GlEffect`、音频处理 |
| （M4 按需）`media3-common` 已在传递依赖 | — | `AudioProcessor`、`ColorInfo` 等基础类型 |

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

### M1 · 最小合成导出：图片序列 + 音频 → MP4（1–2 周，约 6–8h）

**目标**：App 内一键把「3–5 张运行时生成的图片 + 一段示例 WAV」导出成 MP4，能播、能存。

- 输入素材：运行时生成 4 张测试图（纯色 / 水平渐变 / 棋盘格 / 带文字的图），沿用 M0 `ToneLibrary` 思路——不往仓库塞二进制素材，也不申请存储权限；音频复用 `ToneLibrary` 生成的 WAV。
- 导出管线（主路径）：`MediaItem.Builder().setImageDurationMs(ms)` + `EditedMediaItem.Builder(...).setFrameRate(30)` 构造图片项；`EditedMediaItemSequence` 串起图片序列，另加 `withAudioFrom(...)` 的音频序列；`Composition` 交给 `Transformer`（`setVideoMimeType(VIDEO_H264)` + `setAudioMimeType(AUDIO_AAC)`）导出到 `filesDir/exports/`。
- 先做 **0.5 天 API 验证 spike**（记录到 `docs/notes/m1-transformer-spike.md`）：确认 1.11.x 图片输入 + Composition 的最小可编译写法、导出回调/进度、取消语义、失败码；验证结果反过来修订本节 API 细节。
- UI：导出按钮 + 进度 + 成功/失败状态；导出文件可被系统播放器/相册目录访问。
- **验收（真机，可观察）**：
  1. 导出 10–15 秒 MP4，用系统播放器播放，画面按图顺序切换、音频完整；
  2. 用 `MediaExtractor`（或 `ffprobe`）核对轨道为 H.264 视频 + AAC 音频、时长误差 ≤ 1 帧；
  3. 连续导出 3 次无 OOM、无 crash；
  4. 导出耗时、峰值内存记录到 `docs/evidence/m1.md`。
- **产出**：`pipeline/` 包（导出器 + 纯函数参数模型 + 单测）、导出页、spike 笔记、证据表。

### M2 · 图像处理管线（2 周，约 8–10h）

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

### M4 · 音频处理（1–2 周，约 5–6h）

**目标**：音频不再是「整段贴上去」，而是可裁剪 / 淡入淡出 / 混音。

- 基础：采样率 / 声道 / 位深概念（44.1k vs 48k）；裁剪（同 `ClippingConfiguration`）；淡入淡出（自定义 `AudioProcessor`，如 `FadeAudioProcessor`）；音量包络；`ChannelMixingAudioProcessor` 混音（BGM + 原声）。
- 验收：
  1. 淡入淡出在导出音频里可测（抽段计算 RMS 能量趋势，单测验证）；
  2. 双轨混音后峰值 ≤ 0 dBFS、不削波；
  3. 音画同步偏差 ≤ 1 帧（记录测量方法）。
- **产出**：`audio/` 包、能量对比数据、`docs/evidence/m4.md`。

### M5 · 相机与自定义渲染（2 周，可选）

**目标**：素材来源扩展到「拍一段」，渲染管线下探到自定义 shader。

- CameraX：`VideoCapture` + `Recorder`（`QualitySelector`、`MediaStoreOutputOptions`）录制短视频进时间线；可选 `ImageCapture` 拍照。注意 CameraX 的不可变 API（如 `withAudioEnabled()` 返回新实例，必须重新赋值）。
- 自定义渲染：走 `Media3Effect` / `SurfaceProcessor` 封装自定义 GLSL 滤镜（优先），或手写 `GLSurfaceView` + `SurfaceTexture` 的最小实验页（原理对照）；实现一个「亮度/对比度/着色」自定义滤镜（YUV → RGB → 变换 → 输出）。
- 验收：
  1. 自定义滤镜在预览与导出中效果一致（导出帧对比）；
  2. 录制的视频可进入时间线并参与导出；
  3. 若实现手写 GL 实验页：记录 EGL 初始化 / 纹理上传 / 帧率数值。
- **产出**：`camera/` 或 `render/` 包、GL 实验页（可选）、`docs/notes/m5-shader.md`。

### M6 · 性能、稳定性与交付（1–2 周）

**目标**：把「能导」变成「导得稳、可度量、可复现」。

- 指标口径：导出耗时（秒 / 每秒成片）、峰值内存（`dumpsys meminfo`）、CPU / 温度、耗电（`dumpsys batterystats`）、预览首帧时间、音画同步偏差；每个里程碑的导出都记录同类指标，禁止跨批次直接比绝对值（需同机型、同素材、同口径）。
- 稳定性：多机型（至少 2 台真机 / 不同 API 级别）、异常素材（超大图 / 损坏音频 / 0 字节文件）、连续导出压力；release 构建 `R8`（`minifyEnabled` + proguard 规则），验证功能不残。
- 工程：`scripts/check.sh`（或 GitHub Actions，已预置基础版）跑 `assembleDebug` + `testDebugUnitTest` + `ktlintCheck` + `detekt`，M6 追加 `assembleRelease`；可选 baseline profile（参考 Toolkit `tools/startup` 的做法，但本仓自带最小实现）。
- 文档：README 补齐截图/GIF、已知限制、`docs/evidence/m6.md`（基线表 + 对比）。
- **验收**：release APK 可安装并走通 M1–M4 验收清单；证据表齐全；无 crash / ANR。
- **产出**：release APK、性能基线报告、README 终版。

---

## 6. 周节奏（下班场景，10–12 周）

> 原则：工作日下班 1–2h 做「能在一晚内收口」的小任务（写一个纯函数 + 单测 / 跑一次实验）；周末 2–4h 做「需要真机 / 长耗时导出」的集成验收。P1 上线窗口（W3–W10）降速，只保 M1/M2 的轻量推进；宁可延后，不挤占交付。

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
- **不依赖 Toolkit 的 convention 插件**（ADR_002 D3.5）：构建配置自持，几十行可见；规则文件直接复制同源，避免「规则在 A 仓、代码在 B 仓」的漂移。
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

## 11. 来源

- Android Developers：Media3 Transformer（`/media/media3/transformer`、`/transformations`、`/composition`、`/effects`、`/preview`）、MediaCodec（`/media/platform/media-codec`）、MediaMuxer（`/media/muxer`）、CameraX（`/media/camera/camerax`）、OpenGL ES（`/develop/ui/views/graphics/opengl`）——2026-12 检索。
- 2026-12 公开招聘信息关键词归纳（智联招聘、BOSS 直聘、优普、OPPO / 腾讯招聘官网等）——方向性观察，非精确统计。
- 知识库现状：DevNote `20_Areas/Android` 目录检索（2026-12-26）；AndroidToolkit `docs/practice-e-music-app.md`、`docs/adr/ADR_002-repo-split-strategy.md`。
