# Android Architecture Reference — MediaApp

本文件记录 MediaApp 当前真实架构、演进路线与不可违背的边界。默认模板的通用 Android 分层规则在此按本项目事实收窄：**MediaApp 当前是单模块 `:app` 的媒体工具工程，不是「UI → ViewModel → Repository → API/DB」的标准业务 App**；它没有网络与数据库，核心复杂度在媒体管线与状态/线程/生命周期。**2026-12-27 起目标架构为分阶段模块化（§19 规划、尚未执行）**：`build-logic` 约定插件 + `:core:*` 基础库 + `:feature:*` 能力模块 + `:app` 装配层，见本文末「模块化目标架构」与 [`docs/notes/architecture-modularization.md`](../../../docs/notes/architecture-modularization.md)。

## Default Architecture

```text
Composable（ui/）
   ↓ 渲染 StateFlow<PlaybackUiState>        ↑ 用户事件回调（onPlay / onNext / onSeek …）
状态持有者（playback/PlaybackConnection）—— MediaController 连接层
   ↓ MediaController（Media3 Session）
前台服务（playback/PlaybackService : MediaSessionService）→ ExoPlayer
   ↓ 媒体条目 URI
素材层（library/ToneLibrary 运行时生成 WAV → filesDir/demo-audio/）
```

导出链路（M1 正式 + M2，已落地）：

```text
Composable（ui/MusicScreen 底部 ExportPanel）
   ↓ 渲染 StateFlow<ExportUiState>          ↑ 回调 onExport / onCancelExport / onOpenExport
状态持有者（pipeline/ExportController，MainActivity 持有并 release）
   ↓ ExportRequest（clips + audioFile + outputFile）
导出编排（pipeline/ImageSequenceExporter，@UnstableApi 集中点）
   ├─ image/ImageSourceDecoder 解码归一化 → filesDir/normalized/*.png（4K 图先降尺寸）
   ├─ image/EffectChainBuilder + image/ImageEffects → List<Effect>（灰度→着色→裁剪→旋转→画布→文字）
   ├─ library/ToneLibrary WAV + library/TestImageLibrary 测试图
   └─ Media3 Composition → Transformer（H.264/AAC）
   ↓
filesDir/exports/media-export-yyyyMMdd-HHmmss.mp4 ──FileProvider──► 系统播放器（ExportIntents）
```

纯逻辑旁路（不依赖 Android 框架，JVM 单测）：

```text
playback/QueueNavigator（队列 next / previous / repeat）
playback/MusicFormat（时长 / 进度格式化与换算）
pipeline/ExportNaming · ExportErrorMessages · ExportFormat（命名 / 错误码文案 / 展示格式）
image/ImageGeometry（fitWithin / sampleSizeFor / exifRotationDegrees）
image/ImageEffects · CropRegion · Tint（效果参数纯数据 + toNdc）
```

规划中的主线（M3–M6，产品路径继续走 Media3）：

```text
ui/ 时间线编辑页（效果参数 / 每段时长 / 预览）
   ↓
timeline/（Clip/Timeline + 纯函数 reducer + 草稿 JSON）→ pipeline/（复用现有导出器）
image/（M2 已有）   timeline/（M3）   audio/（M4 AudioProcessor）
```

底层加练轨道（N1–N6，与主线并存放 `native/` 与实验页，用于原理对照）：

```text
native/common（C++ 核心：ImageBuffer / 格式转换 / 算法，不引 jni.h）
native/jni（JNI 桥：注册、引用管理、异常检查）
image/ 或 pipeline/ 的 lab 页（手写 MediaCodec / MediaMuxer 对照）
```

## UI Layer

职责：

- 渲染不可变 UI state（`PlaybackUiState`），发出用户事件回调（播放 / 暂停 / 下一首 / 进度拖动 / 切换循环）。
- 管理自身瞬时 UI 状态（如 Slider 拖动中的本地 `Float`），在拖动结束后再回写真实状态。
- 展示 loading / empty / error / ready 态（当前 `ready=false` 时显示加载指示；`tracks.isEmpty()` 时显示空提示）。

避免：

- 在 Composable 中直接引用 `androidx.media3.*` 类型（`PlaybackUiState` 已解耦；M1 导出状态同理应落成 `ExportUiState`）。
- 在 Composable 中写业务规则（队列推进、循环语义在 `QueueNavigator`；时间换算在 `MusicFormat`）。
- 把长时任务绑在 composition 生命周期上（导出走 `pipeline/` 的协程/后台，不让 UI 持有 `Transformer`）。

现状入口：`MainActivity`（`setContent` + 权限引导 + `remember { PlaybackConnection(context) }` + `remember { ExportController(context) }`，`DisposableEffect` 释放）→ `MusicScreen`（含 `ExportPanel`）。 <!-- 出处: MainActivity.kt; ui/MusicScreen.kt; ui/ExportPanel.kt -->

`ui/` 只接收 `ExportUiState` / `ExportStatus` / `ExportOutput` 与 `ExportFormat` 的纯函数，不接触 `ExportController` / `ImageSequenceExporter` / Media3 类型。

## State Holder

本项目当前的状态持有者不是 `ViewModel`，而是**连接型状态持有者 `PlaybackConnection`**（`MediaController` 包装）：

- 暴露 `StateFlow<PlaybackUiState>`（`ready / tracks / currentIndex / isPlaying / positionMs / durationMs / repeat`）。
- 通过 `Player.Listener` 把播放器事件映射为状态更新；内部 `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` 负责连接与 500ms 位置刷新 ticker，`release()` 时取消。
- 生命周期与 composition 绑定（`DisposableEffect` 释放）；不持有 Activity / View 引用，只持 `applicationContext`。
- 所有命令（play / pause / seek / next / previous / cycleRepeat）都是显式方法，内部委托 `MediaController` 或 `QueueNavigator`。

明确定位：

- 状态变更只经 `_state.update { ... }`；不在外部暴露 `MutableStateFlow`。
- 队列规则不写进 `PlaybackConnection`，一律走 `QueueNavigator`（纯函数，可单测）。
- 状态类字段语义变化（如把 `repeat: QueueNavigator.RepeatMode` 改为 `Int`）属公共契约变更 → stop condition。
- 导出状态持有者为 `pipeline/ExportController`（**M1 已落地**，命名确认）：暴露 `StateFlow<ExportUiState>`，`export()` / `cancel()` / `release()`；进度 / 结果 / 错误进 state，`Transformer` 不暴露给 UI；成功时用 `ExportProbe.containerDurationMs` 兜底时长；取消由协程 + `NonCancellable` 删输出，不等 `Transformer` 回调（`cancel()` 不回调，见 `docs/notes/m1-transformer-spike.md` §6.3）。 <!-- 出处: pipeline/ExportController.kt -->

ViewModel 引入策略：当前不引入 `ViewModel` / `Hilt` / `Lifecycle` 体系（`PlaybackConnection` 已满足 UDF 需要）。当出现「配置变更需保留状态 / 多屏共享状态」的真实需求时，先与用户确认再引入（stop condition）。

## Domain / Pure Logic Layer

- 纯函数对象（`object`，无状态）：`QueueNavigator`（`next` / `previous` / `nextRepeatMode`，处理空队列、越界、重复模式）、`MusicFormat`（`duration` / `progress` / `positionFromProgress`，含边界钳制）。 <!-- 出处: playback/QueueNavigator.kt; playback/MusicFormat.kt -->
- 约束：不依赖 Android 框架类型（无 `Context` / `Uri` / `Log`）；输入非法时返回值有确定语义（`null` 或钳制值），而不是抛异常或静默错误。
- 已落地（M1/M2）：`ExportNaming`（文件名）、`ExportErrorMessages`（错误码文案）、`ExportFormat`（展示格式）、`ImageGeometry`（解码尺寸 / EXIF 旋转）、`ImageEffects` / `CropRegion` / `Tint`（效果参数纯数据，`CropRegion.toNdc()` 转换到 Media3 NDC）。 <!-- 出处: pipeline/Export{Naming,ErrorMessages,Format}.kt; image/Image{Geometry,Effects}.kt -->
- 规划：M3 的时间线模型 `Clip` / `Timeline` + 纯函数 reducer 放 `timeline/`，必须纯 Kotlin `data class` + 纯函数，单测覆盖增删改排序。
- 禁止：把领域计算写进 `PlaybackService` / `PlaybackConnection` / Composable。

## Data / Media Layer

- **素材**：`library/ToneLibrary` 运行时在 `filesDir/demo-audio/` 生成 3 条 16bit 单声道 PCM WAV（`demo-a4` 440Hz/6s、`demo-c5` 523.25Hz/9s、`demo-e5` 659.25Hz/12s，采样率 22050，80ms 淡入淡出），返回 `List<DemoTrack>`；`library/TestImageLibrary` 在 `filesDir/test-images/` 生成 4 张 640×360×3s 测试图（solid/gradient/checkerboard/text）与 1 张 3840×2160 4K gradient。不申请存储权限、仓库无二进制素材。
- **播放**：Media3 ExoPlayer 在 `PlaybackService` 内持有；`setAudioAttributes(..., handleAudioFocus = true)`、`setHandleAudioBecomingNoisy(true)`；`onTaskRemoved` 时若正在播放则保留服务（继续后台播放），否则停止。
- **导出（M1/M2 已落地）**：`ImageSequenceExporter`：IO 解码归一化（`ImageSourceDecoder` → `filesDir/normalized/`）+ `EffectChainBuilder.build` → `MediaItem.setImageDurationMs(ms)` + `EditedMediaItem.setFrameRate(fps)` + `EditedMediaItemSequence` + `Composition` → `Transformer`（主线程，`VIDEO_H264` + `AUDIO_AAC`，300ms 轮询进度到 99、`onCompleted` 置 100）→ `filesDir/exports/media-export-<ts>.mp4`；打开成片走 `ExportIntents`（`FileProvider` + `ACTION_VIEW`）。
- **效果链（M2）**：固定顺序 灰度（`RgbFilter` BT.709）→ 着色（`RgbAdjustment`）→ 裁剪（`Crop`，NDC）→ 旋转（`ScaleAndRotateTransformation`，逆时针）→ `Presentation(LAYOUT_SCALE_TO_FIT)` 固定画布 → 文字（`OverlayEffect` + `BitmapOverlay`）；`isPassthrough` 时链为空（Transformer 自动转封装）。详见 `docs/notes/m2-image-effects.md`。
- **数据源规则**：无网络、无数据库；所有输入在本地生成或由用户显式选择（M5 录制 / 未来选图时再引入 `MediaStore` / Photo Picker，属权限相关 stop condition）。

## Concurrency & Threading

- 主线程：Compose、`PlaybackConnection` 的 `StateFlow` 更新与 `MediaController` 调用（`Dispatchers.Main.immediate`）。
- 文件生成（`ToneLibrary.ensureDemoTracks`）与将来的导出 / 解码 / 编码：不得阻塞主线程；进入 IO / Default 调度，Android 侧用 `withContext(Dispatchers.IO)` / `Dispatchers.Default`。
- `PlaybackConnection` 的 scope 必须随 `release()` 取消；不得使用 `GlobalScope`。
- 播放器回调线程不假定为主线程语义：状态更新保持幂等，避免在回调里做重计算。
- Native（N1–N2 起）：线程 attach / detach 成对；`JNIEnv*` 不跨线程缓存；回调线程与 Kotlin 侧生命周期约定写入 `docs/notes/`。

## Media Pipeline Rules（项目特有）

- 媒体代码必须能说清四件事：**数据格式**（容器 / 编码 / 像素格式 / 采样率 / 声道）、**Buffer 所有权与有效期**、**时间戳**（单位微秒、TimeBase、PTS/DTS、EOS）、**线程模型**（生产者 / 消费者 / 队列容量 / 丢帧策略）。
- 时间戳一律以**微秒**为跨层单位，只有 UI 层展示时才转毫秒 / 字符串（`MusicFormat`）。
- 产品路径（Media3 Transformer / Effect / ExoPlayer）与对照实验路径（手写 MediaCodec / MediaMuxer / JNI）**物理分文件分包**，不互相混写；对照结论写 `docs/notes/`。
- 能力限制写进文档而不是绕开（例如 `Composition` 不支持交叉淡化）。

## Architecture Auto-Detection

- 2026-12-27 运行 `python .ai/scripts/detect_arch.py .`：`detected:MVVM`（扫描 12 个 Kotlin 文件，MVVM 信号 4：`PlaybackConnection.kt` 的 `StateFlow`；MVI 信号 0）。
- 落档值写入 `.ai/project/rules/project-rules.md` 的 `Architecture style` 字段；后续会话直接读取，不再重复扫描。
- 范式的实际含义是 **MVVM + UDF**（不可变 state + StateFlow + 回调上抛事件），不是「ViewModel 类」的字面要求。
- 范式切换（MVVM ↔ MVI）必须先与用户确认并同步更新 `project-rules.md` 与 `project.prompt.md`。

## MVI Contract Skeleton（备选，仅在确认切换后使用）

若某功能（例如 M3 时间线编辑页）确认采用 MVI，契约形态如下（与现有 UDF 状态并存，不改造已有 `PlaybackConnection`）：

```kotlin
sealed interface TimelineIntent { /* 增删片段、调整时长、排序、导出 */ }
data class TimelineState(val clips: List<Clip> = emptyList(), val exporting: Boolean = false)
sealed interface TimelineEffect { /* 一次性：Toast、跳转、打开分享 */ }
// 纯函数：fun reduce(state: TimelineState, intent: TimelineIntent): TimelineState
```

## Architecture Pattern Selection

| 场景 | 采用 | 理由 |
| --- | --- | --- |
| M0 播放状态（现状） | 状态持有者 `*Connection` + `StateFlow` + `object` 纯函数 | 单屏、单状态源、已足够 |
| M1–M2 导出与图像处理 | 同上形态（`pipeline/` 状态持有者 + `StateHolder` 类） | 无多屏共享状态；不引入 ViewModel 体系 |
| M3 时间线编辑 | 默认延续 UDF（state + reducer 纯函数）；如需 MVI 先确认 | 时间线是典型不可变状态 + 事件，reducer 可单测 |
| 跨包 / 跨屏共享数据 | 暂不需要；出现时先设计再确认 | 当前无多层数据源 |

## Package Defaults

（详见 `package-structure.md`；这里只列架构级依赖方向）

```text
ui/          → 可依赖 playback/ 的状态类型（PlaybackUiState）；不得依赖 androidx.media3.*
playback/    → 可用 library/ 的素材模型、androidx.media3.*、纯函数对象；不得依赖 ui/
library/     → 只用 java.io / kotlin stdlib + Context；不得依赖 playback/ 或 ui/
pipeline/    → （M1）编排层：可用 Media3 Transformer/Effect、image/、audio/；不依赖 ui/ 具体屏幕
image/ audio/ timeline/ → （M2–M4）纯逻辑优先；不依赖 ui/
native/      → （N1+）common 不引 jni.h；jni 只做桥接
```

## Resource Defaults

- `strings.xml` 仅 `app_name`；示例音轨标题由 `ToneLibrary` 生成（数据）。
- 图标仅 `drawable/ic_music_note.xml`（矢量）。
- 主题：`Theme.MediaApp`（`values/themes.xml`），Compose 侧用 `MaterialTheme(colorScheme = darkColorScheme()/lightColorScheme())` 跟随 `isSystemInDarkTheme()`。
- 新增颜色 / 尺寸优先用 Compose 默认 `MaterialTheme` 与 `dp`/`sp` 字面量（与现有 `MusicScreen` 风格一致），不新建 `colors.xml` / `dimens.xml` 牛刀小试。

## Cross-Cutting Concerns

- **日志**：`android.util.Log`（tag 用类名或 `MediaApp`）；不引入日志门面；不打印用户敏感路径以外的东西（本工程无个人数据）。
- **错误处理**：可恢复错误进 `UiState`（如 M1 导出失败状态 + 可读消息）；不可恢复（如 Media3 连接失败）记录日志并在 UI 给出状态。禁止空 `catch`。
- **存储**：只写 `filesDir` 下自有子目录；不写公共存储（直到显式确认需求）。
- **配置变更 / 进程重建**：M0 播放由 `MediaSessionService` 保活，UI 重建通过 `MediaController` 重新连接；M3 草稿持久化到 `filesDir` JSON（进程重建恢复）。
- **无障碍 / 国际化**：当前仅中文文案（`hardcode` 于示例音轨标题与 UI 常量）；新增用户可见文案尽量进 `strings.xml`，不引入多语言资源除非确认。

## Non-Goals（架构上不做）

- 不引入网络层、数据库、DI 框架、图片加载库（无真实需求）；导航库在 §19 未决 #1 拍板前不引（M3 多屏默认 `enum + when`）。
- 不把 Media3 类型泄漏到 `ui/` / `designsystem` / `feature:editor`。
- 不为「看起来更工程化」拆多模块或 `api`/`impl`：**只按 §19 的阶段表拆**（有事实依据：≥2 消费方 / 强制边界 / 独立构建），不提前、不拆 `api`+`impl`、不拆动态特性。
- 不把 `native/` 算法层与 JNI 桥混写。

## 模块化目标架构（2026-12-27 规划，§19，**尚未执行**）

| 层 | 模块 | 职责 / 边界 |
| --- | --- | --- |
| 构建期 | `build-logic` | 约定插件（application / library / library.compose / feature / jvm.library），统一 SDK 与 ktlint/detekt |
| 装配 | `:app` | `MainActivity`、`MediaAppNavHost`、组合根、manifest/res、debug `dev/` 取证框架；不含业务规则 |
| 能力 | `:feature:playback` / `:feature:export` / `:feature:editor` | 各自页面 + 状态持有者；**feature 互不依赖**，跨能力经 `core:model` 契约 + `:app` 回调 |
| 基础库 | `:core:model`（纯 JVM）/ `:core:image` / `:core:media`（`Exporter` 接口 + `Media3Exporter`）/ `:core:designsystem` / `:core:sample` / `:core:storage` / `:core:audio` | core 不得依赖 feature / app；`core:model` 零 Android 依赖；Media3 只出现在 `core:media` / `core:image` / `core:audio`（与 `feature:playback`） |
| 测试 | `:core:testing` | `FakeExporter` / `TestDispatcherRule` / 时钟抽象；只进 `testImplementation` |
| 隔离 | `:lab:media`、`benchmark` | N 轨对照（手写 MediaCodec / GL、`cpp/`）与 Macrobenchmark；不进产品依赖 |

- **迁移阶段**：0 构建层（M3 第 9 周）→ 1 基础库（第 9 周）→ 2 feature + 导航（第 10 周）→ 3 audio / storage / testing（M4）→ 4 lab / benchmark / Konsist（M5–M6）。每阶段验收：`check.sh` 全模块绿、单测不降、M1/M2 真机场景冒烟。
- **状态持有者归属**：`PlaybackConnection` → `feature:playback`；`ExportController` → `feature:export`（依赖 `Exporter` 接口，可注入 `FakeExporter`）；`EditorStore`（M3）→ `feature:editor`。
- **跨模块契约**：`Exporter` 接口（`core:media`）+ `ExportRequest` / `ExportOutcome` / `Clip` / `Timeline`（`core:model`）；`ExportUiState` 属 `feature:export` 内部契约。
- **规则自动化**：阶段 1 后引入 Konsist 架构测试（core ↛ feature、feature 互不依赖、`core:model` 无 android import、Media3 不越界、lab ↛ core:media），进 `check.sh`。
- 完整模块职责、代码映射与未决项：`docs/notes/architecture-modularization.md`；排期与决策：`docs/practice-plan.md` §19。
