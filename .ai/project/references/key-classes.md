# Key Classes / 关键类地图 — MediaApp

本文件是 `module-map.md` 的**类粒度补充**，承接「包对应关系」之下的「关键类说明」。
模块层解决「东西在哪」，本文件解决「哪个类负责什么、怎么用、何时别用」。

## 加载方式（重要）

- **按需加载**：`AGENTS.md` 仅保留索引要点，不把整文件塞进每个会话的上下文。
- 只在任务涉及对应包 / 类时才读取本文件。
- 文件保持精简才能长期**净省 token**；膨胀后每个会话白读一大坨会翻转成净亏。

## 范围规则（Scope）

- **只记**：对外 public 符号对应的类、跨包协作的关键类、易被误用或职责不直观的类。
- **不记**：`private` 辅助函数、纯样板类、命名已自解释的类（如 `DemoTrack` 只列一行引用即可）。
- 与 `module-map.md` 的 Public Surface Registry 互补：那里登记「暴露了什么」，这里登记「它是什么、怎么用、何时别用」。

## 记录纪律（Discipline）

- 新增 / 改职责 / 删掉关键类时，同步更新本文件与 `module-map.md`；结尾「最后核对」日期随之更新。
- 每条记录三件套：**职责**（一句话）、**怎么用**、**何时别用 / 边界**，并标 `<出处>`。
- 规划中的类用 `（规划 M?）` 标注，不冒充已存在。

## Key Classes Table

| Class | Package | 职责 | 怎么用 | 何时别用 / 边界 | 出处 |
| --- | --- | --- | --- | --- | --- |
| `MainActivity` | `.` | 入口 Activity：设置 Compose 内容、主题、通知权限引导、创建并释放 `PlaybackConnection` 与 `ExportController`；「打开成片」调用 `ExportIntents.openVideo`（失败 Toast） | 启动器入口；`setContent { MediaAppTheme { ... MusicScreen(..., exportState, onExport = controller::export, onCancelExport = controller::cancel, onOpenExport = { ... }) } }`；`DisposableEffect` 里 `release()` | 不放业务规则；不在此处直接触碰 `MediaController` / `Transformer` | `app/src/main/java/com/daydreaminger/mediaapp/MainActivity.kt` |
| `PlaybackConnection` | `.playback` | `MediaController` 包装 + 状态持有者：连接 `PlaybackService`、订阅 `Player.Listener`、500ms 位置 ticker、暴露 `state: StateFlow<PlaybackUiState>` 与播放命令 | `PlaybackConnection(context)` → `collectAsState()` → 把状态与回调传给 `MusicScreen`；结束时 `release()` | 不写队列规则（用 `QueueNavigator`）；不持 Activity；不把 `MediaController` 暴露出去；`release()` 后不得再调用命令 | `app/src/main/java/com/daydreaminger/mediaapp/playback/PlaybackConnection.kt` |
| `PlaybackUiState` | `.playback` | 不可变 UI 状态：`ready / tracks / currentIndex / isPlaying / positionMs / durationMs / repeat` | UI 只读；状态变更由 `PlaybackConnection` 内 `_state.update { }` 完成 | 不要在 UI 里 copy 后当作新状态源；字段语义变化属公共契约变更（stop condition） | 同上 |
| `PlaybackService` | `.playback` | `MediaSessionService`：持有 `ExoPlayer` + `MediaSession`；音频焦点与拔耳机处理；`onTaskRemoved` 播放中保留 | 由系统 / `MediaController` 通过 `SessionToken` 拉起；`onGetSession` 返回当前 session | 不做 UI 状态拼装、不做素材生成；改动 manifest / action / 前台类型属高风险 | `app/src/main/java/com/daydreaminger/mediaapp/playback/PlaybackService.kt` |
| `QueueNavigator` | `.playback` | 队列导航纯函数：`next(currentIndex, size, repeat)` / `previous(...)` / `nextRepeatMode(repeat)`；`RepeatMode` 枚举 OFF / ONE / ALL | 在 `PlaybackConnection` 的命令里调用；测试在 `QueueNavigatorTest` | 无状态、不引 Android 类型；新增队列语义先补单测（空队列 / 首尾 / 越界 / 三态循环） | `app/src/main/java/com/daydreaminger/mediaapp/playback/QueueNavigator.kt` |
| `MusicFormat` | `.playback` | 时间 / 进度纯函数：`duration(millis)`（`mm:ss` / `h:mm:ss`）、`progress(positionMs, durationMs)`、`positionFromProgress(progress, durationMs)` | UI 显示时长与进度换算；测试在 `MusicFormatTest` | 输入按 0 钳制；不要用它做时间戳协议换算（媒体层时间戳一律微秒） | `app/src/main/java/com/daydreaminger/mediaapp/playback/MusicFormat.kt` |
| `ToneLibrary` | `.library` | 运行时生成 3 条 16bit 单声道 PCM WAV（`demo-a4` 440Hz/6s、`demo-c5` 523.25Hz/9s、`demo-e5` 659.25Hz/12s；22050Hz，80ms 淡入淡出）到 `filesDir/demo-audio/` | `ToneLibrary.ensureDemoTracks(context)`（幂等，返回 `List<DemoTrack>`）；M1 的音频输入也复用其 WAV | 不要在 UI / 主线程调用（写盘）；不要塞二进制素材或申请存储权限；常量为 16bit/单声道，改格式需同步 M1 导出预期 | `app/src/main/java/com/daydreaminger/mediaapp/library/ToneLibrary.kt` |
| `DemoTrack` | `.library` | 示例音轨模型：`mediaId / title / artist / file` | 由 `ToneLibrary` 产出，进入 `PlaybackUiState.tracks` 与 `MusicItem` | 不是数据库实体，无持久化契约 | 同上 |
| `TestImageLibrary` / `TestImageSpec` / `TestImage` | `.library` | 运行时生成测试图：`SPECS` 4 张 640×360 ×3s（solid `0xFF1E88E5` / gradient `0xFFE53935→0xFF1E88E5` / checkerboard 16 列 / text「MediaApp M1」）+ `LARGE_SPEC` 3840×2160 4K gradient；幂等写 `filesDir/test-images/test-image-<id>-<w>x<h>.png` | `ensureTestImages(context)` / `ensureLargeTestImage(context)`（在 IO 调用）；`totalDurationMs()` | 不要在 UI/主线程调用；改尺寸/时长必须同步 `TestImageLibraryTest` 与 `ExportScenarios`/`EffectScenarios` 的抽帧预期 | `app/src/main/java/com/daydreaminger/mediaapp/library/TestImageLibrary.kt` |
| `MusicScreen` | `.ui` | 播放界面 + 导出卡片：标题、连接状态副标题（M1 · 可播放并导出示例视频）、3 条示例音轨、进度与控制、循环按钮、`ExportPanel` | `MusicScreen(state, onPlayPause, onSeek, onNext, onPrevious, onSelectTrack, onCycleRepeat, exportState, onExport, onCancelExport, onOpenExport)` | 不接收 `PlaybackConnection` / `ExportController` / Media3 类型；不写业务规则；拖动 Slider 用本地瞬时状态，松手才回调 | `app/src/main/java/com/daydreaminger/mediaapp/ui/MusicScreen.kt` |
| `ExportPanel` | `.ui` | 导出卡片五态渲染：IDLE（说明 + 导出按钮）/ RUNNING（进度 + 取消导出）/ SUCCEEDED（文案 + 文件名 + 摘要 + 打开成片 + 再次导出）/ FAILED·CANCELLED（文案 + 重试/重新导出） | `ExportPanel(state, onExport, onCancel, onOpen)`；只读 `ExportUiState` | 不在内部调导出器或判错误码（文案由 `ExportController` 给出）；不引 `androidx.media3.*` | `app/src/main/java/com/daydreaminger/mediaapp/ui/ExportPanel.kt` |
| `ExportController` | `.pipeline` | 导出状态机（StateFlow）：`export()` 防重入（job active 则忽略）→ IO 准备素材（`ToneLibrary` 取 `demo-e5`、`TestImageLibrary` 4 图）→ `filesDir/exports/media-export-<ts>.mp4` → `ImageSequenceExporter.export` → 成功用 `ExportProbe.containerDurationMs` 兜底时长 → `publishSuccess`；`cancel()` 取消协程（导出器负责删输出）；`release()` 取消 scope | `MainActivity` 里 `remember { ExportController(context) }`，`collectAsState()` 传 `MusicScreen`；回调 `::export` / `::cancel` | 不直接持有 Transformer / 不接触 UI；生命周期归 Activity；改状态语义属公共契约变更（stop condition） | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ExportController.kt` |
| `ExportUiState` / `ExportStatus` / `ExportOutput` | `.pipeline` | 导出 UI 不可变状态（`status` / `progress` 0..100 / `message` / `output`）；`ExportOutput(file, fileName, sizeBytes, durationMs, width, height, videoMimeType, audioMimeType)`；`isRunning`、`canOpenOutput` | UI 只读；由 `ExportController` `_state.update` 写 | 不要在 UI 里 copy 后当新状态源；`canOpenOutput` 只在非 RUNNING 且有输出时为真 | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ExportUiState.kt` |
| `ExportModels` | `.pipeline` | 纯数据：`ExportClip(file, durationMs, label, effects)`、`ExportRequest(clips, audioFile, outputFile, frameRate=30, audioLooping=false, canvasWidth=640, canvasHeight=360)`、`ExportSummary`、`VideoInfo`、`AudioInfo`、`ExportOutcome`（`Completed` / `Failed(code, codeName, technicalMessage, elapsedMs)` / `NoCallback(elapsedMs)`） | 构造 `ExportRequest` 交给 `ImageSequenceExporter`；`ExportSummary` 进 UI 结果 | `Failed` 的 `technicalMessage` 是底层英文（不能直接给用户看），用户文案走 `ExportErrorMessages` | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ExportModels.kt` |
| `ImageSequenceExporter` | `.pipeline` | 正式导出器：`export(request, onProgress)`——IO 校验素材 + 解码归一化（`ImageSourceDecoder` → `normalized/clip-<i>-<name>.png`）+ `EffectChainBuilder.build` → `Composition`（图片序列 + 音频序列，`audioLooping` 时 `setIsLooping(true)`）→ `Transformer`（Main.immediate，H.264/AAC，`EXPORT_TIMEOUT_MS=120_000` 兜底，300ms 轮询进度到 99）→ `ExportSummary`；取消时 `NonCancellable` 里 `transformer.cancel()` + 删输出 | `ImageSequenceExporter(context).export(request) { percent -> ... }` | 唯一 `@UnstableApi` 导出封装点；不得引 `ui/` / `playback/`；缺失素材抛 `IllegalArgumentException`（「素材文件不存在：<label>」）由 `ExportController` 兜住 | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ImageSequenceExporter.kt` |
| `ExportProbe` | `.pipeline` | 导出验证工具：`tracks(file)`（MediaExtractor 轨道）、`containerDurationMs(file)`、`videoSampleStats(file, frameIntervalUs)`（采样数 / 关键帧数 / 最大间隔 / 超 1.5 帧间隔列表）、`frameAt(file, atMs)`（`OPTION_CLOSEST_SYNC` 抽帧） | 取证场景与 `ExportController` 取时长；不参与导出本身 | 不放在 UI 路径；`tracks`/`containerDurationMs` 是 `suspend`（IO），不要在主线程调用 | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ExportProbe.kt` |
| `ExportNaming` / `ExportErrorMessages` / `ExportFormat` | `.pipeline` | 纯函数对象：命名（`media-export-yyyyMMdd-HHmmss.mp4`，`EXPORTS_DIR="exports"`）；错误码 → 用户文案（`2005` 专属文案 + 通用兜底）；格式化（`percent` / `duration` / `size` / `resolution` / `summary`） | 由 `ExportController` / `ExportPanel` 调用；各自有单测 | 不要在这里读 `Context` / 系统时间（时间戳由调用方传入 `fileName(ts, tz)`） | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/Export{Naming,ErrorMessages,Format}.kt` |
| `ExportIntents` | `.pipeline` | 「打开成片」：`FileProvider.getUriForFile`（authority `<package>.fileprovider`）→ `ACTION_VIEW` + `video/mp4` + `FLAG_GRANT_READ_URI_PERMISSION` + `FLAG_ACTIVITY_NEW_TASK` → `startActivity`；无可用播放器返回 `false` | `MainActivity` 的 `onOpenExport` 调用，`false` 时 Toast「无法打开成片：没有可用的视频播放器」 | 不申请存储权限；manifest 的 `provider` 与 `res/xml/file_paths.xml` 必须同步（只暴露 `exports/`） | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ExportIntents.kt` |
| `ImageGeometry` | `.image` | 纯函数：`fitWithin(sw, sh, maxW, maxH)`（等比不放大）、`sampleSizeFor`（2 的幂）、`exifRotationDegrees`（3/4→180，5/6→90，7/8→270；**不处理镜像**） | `ImageSourceDecoder` 与单测调用 | 不处理 EXIF 镜像（2/4/5/7）；改公式会同时改解码尺寸与抽帧预期 | `app/src/main/java/com/daydreaminger/mediaapp/image/ImageGeometry.kt` |
| `ImageSourceDecoder` | `.image` | 解码策略：API 28+ `ImageDecoder`（`ALLOCATOR_SOFTWARE` + `setTargetSize`）；否则 `BitmapFactory`（`inJustDecodeBounds` → `inSampleSize` → EXIF 旋转 → `createScaledBitmap`）；`writePng` 落中间图；`DecodedImage` 记录 `path` / `sampleSize` / 源尺寸 | `ImageSourceDecoder.decode(DecodeRequest(file, w, h))`（IO）→ `writePng` → `bitmap.recycle()` | 返回的 Bitmap 归调用方（记得 recycle）；Android 位无 JVM 单测（未接 Robolectric），低版本分支未真机验证 | `app/src/main/java/com/daydreaminger/mediaapp/image/ImageSourceDecoder.kt` |
| `ImageEffects` / `CropRegion` / `Tint` | `.image` | 效果参数纯数据：`crop`（`CropRegion(left, top, right, bottom)` 0..1 源坐标、左上原点、y 向下；`centered(zoom)`；`toNdc()`：`[2l-1, 2r-1, 1-2b, 1-2t]`）、`rotationDegrees`（**逆时针**，`rotationNormalizedDegrees` 归一化）、`grayscale`、`tint`（0..1 通道乘法）、`overlayText` / `overlayTextColorArgb`；`isPassthrough` / `transformsGeometry` | `ExportClip(..., effects = ImageEffects(...))`；单测在 `ImageGeometryTest` | 不要加回 `scaleX/scaleY`（会被 `Presentation` 抵消，缩放语义 = `CropRegion`）；改字段 = 导出语义变更，同步 `m2.md` 抽帧预期 | `app/src/main/java/com/daydreaminger/mediaapp/image/ImageEffects.kt` |
| `EffectChainBuilder` | `.image` | `build(effects, canvasWidth, canvasHeight): List<Effect>`：灰度（`RgbFilter.createGrayscaleFilter` BT.709）→ 着色（`RgbAdjustment`）→ `Crop` → `ScaleAndRotateTransformation`（旋转）→ `Presentation(LAYOUT_SCALE_TO_FIT)` → `OverlayEffect(BitmapOverlay)` 文字（锚点 `overlay(0,-1)` / `background(0,-0.88)`，`renderTextBitmap` 单行不换行） | 由 `ImageSequenceExporter.prepareClips` 调用（每 clip 一次） | `@UnstableApi` 集中点；无 JVM 单测（Bitmap/Canvas/GL），靠真机 `m2_effects`/`m2_combo` 抽帧断言；顺序改动会改变像素预期 | `app/src/main/java/com/daydreaminger/mediaapp/image/EffectChainBuilder.kt` |
| `dev/ScenarioActivity` + `ScenarioRunner` + `ScenarioSupport` | `.dev`（debug-only） | 真机取证框架：`ScenarioActivity` 读 `--es scenario` → `ScenarioRunner.run(context, name)` → `filesDir/reports/<name>.txt`（逐行 `[PASS]/[FAIL]` + `result=PASS`）；`ScenarioSupport` 提供 `Checks` / `MemorySampler`（100ms `Debug.getPss()`）/ `Pixels` / 素材准备 / `runSampledExport` | `adb shell am start -n com.daydreaminger.mediaapp/.dev.ScenarioActivity --es scenario m1_export`（每场景前 `force-stop`） | 仅 debug source set；release 不含；不得被 `main` 引用；新场景必须断言可复核（数值 + 容差） | `app/src/debug/java/com/daydreaminger/mediaapp/dev/` |

**规划中的关键类（尚未存在，勿在代码中假定已存在）**：

| Class（规划） | 计划位置 | 预计职责 | 落地里程碑 |
| --- | --- | --- | --- |
| `Clip` / `Timeline` / `TimelineReducer`（名称待定） | `.timeline` | 时间线纯数据结构 + 纯函数 reducer + 草稿 JSON | M3 |
| 效果参数 UI / 时间线编辑页（名称待定） | `.ui` | 暴露裁剪/旋转/着色/文字与每段时长（M2 已有数据模型与管线） | M3 |
| `FadeAudioProcessor` 等（名称待定） | `.audio` | 淡入淡出 / 混音 `AudioProcessor`、RMS 能量测量 | M4 |
| `ImageBuffer` / JNI 桥（名称待定） | `native/`（`common/` + `jni/`） | C++ 图像缓冲、RAII、格式转换、JNI 注册与引用管理 | N1–N2 |

## 最后核对

- 2026-12-27：按 M0 迁移后源码（`MainActivity`、`playback/*`、`library/ToneLibrary`、`ui/MusicScreen`）逐类核对；接入 AIWorkflow `.ai/`。
- 2026-12-27：补 M1 spike 骨架（`pipeline/StillFrameSpec`、`ImageSequenceExporter`、`SpikeRunner`、`StillFrameSpecTest`）；`MainActivity` 加 spike 钩子；TBD-2 = 保留骨架，正式导出器命名留 M1 确认。
- 2026-12-27（M1 正式 + M2 收尾）：删除 `StillFrameSpec`/`SpikeRunner`（spike-only）；按源码核对 `image/*`、`library/TestImageLibrary`、`pipeline/*`（9 文件）、`ui/ExportPanel`、`ui/MusicScreen`、`MainActivity`、`dev/*` 并更新本表。
