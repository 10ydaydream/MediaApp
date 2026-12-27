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
| `MainActivity` | `.` | 入口 Activity：设置 Compose 内容、主题、通知权限引导、创建并释放 `PlaybackConnection` | 启动器入口；`setContent { MediaAppTheme { ... MusicScreen(...) } }`；`DisposableEffect` 里 `connection.release()` | 不放业务规则；不在此处直接触碰 `MediaController` | `app/src/main/java/com/daydreaminger/mediaapp/MainActivity.kt` |
| `PlaybackConnection` | `.playback` | `MediaController` 包装 + 状态持有者：连接 `PlaybackService`、订阅 `Player.Listener`、500ms 位置 ticker、暴露 `state: StateFlow<PlaybackUiState>` 与播放命令 | `PlaybackConnection(context)` → `collectAsState()` → 把状态与回调传给 `MusicScreen`；结束时 `release()` | 不写队列规则（用 `QueueNavigator`）；不持 Activity；不把 `MediaController` 暴露出去；`release()` 后不得再调用命令 | `app/src/main/java/com/daydreaminger/mediaapp/playback/PlaybackConnection.kt` |
| `PlaybackUiState` | `.playback` | 不可变 UI 状态：`ready / tracks / currentIndex / isPlaying / positionMs / durationMs / repeat` | UI 只读；状态变更由 `PlaybackConnection` 内 `_state.update { }` 完成 | 不要在 UI 里 copy 后当作新状态源；字段语义变化属公共契约变更（stop condition） | 同上 |
| `PlaybackService` | `.playback` | `MediaSessionService`：持有 `ExoPlayer` + `MediaSession`；音频焦点与拔耳机处理；`onTaskRemoved` 播放中保留 | 由系统 / `MediaController` 通过 `SessionToken` 拉起；`onGetSession` 返回当前 session | 不做 UI 状态拼装、不做素材生成；改动 manifest / action / 前台类型属高风险 | `app/src/main/java/com/daydreaminger/mediaapp/playback/PlaybackService.kt` |
| `QueueNavigator` | `.playback` | 队列导航纯函数：`next(currentIndex, size, repeat)` / `previous(...)` / `nextRepeatMode(repeat)`；`RepeatMode` 枚举 OFF / ONE / ALL | 在 `PlaybackConnection` 的命令里调用；测试在 `QueueNavigatorTest` | 无状态、不引 Android 类型；新增队列语义先补单测（空队列 / 首尾 / 越界 / 三态循环） | `app/src/main/java/com/daydreaminger/mediaapp/playback/QueueNavigator.kt` |
| `MusicFormat` | `.playback` | 时间 / 进度纯函数：`duration(millis)`（`mm:ss` / `h:mm:ss`）、`progress(positionMs, durationMs)`、`positionFromProgress(progress, durationMs)` | UI 显示时长与进度换算；测试在 `MusicFormatTest` | 输入按 0 钳制；不要用它做时间戳协议换算（媒体层时间戳一律微秒） | `app/src/main/java/com/daydreaminger/mediaapp/playback/MusicFormat.kt` |
| `ToneLibrary` | `.library` | 运行时生成 3 条 16bit 单声道 PCM WAV（`demo-a4` 440Hz/6s、`demo-c5` 523.25Hz/9s、`demo-e5` 659.25Hz/12s；22050Hz，80ms 淡入淡出）到 `filesDir/demo-audio/` | `ToneLibrary.ensureDemoTracks(context)`（幂等，返回 `List<DemoTrack>`）；M1 的音频输入也复用其 WAV | 不要在 UI / 主线程调用（写盘）；不要塞二进制素材或申请存储权限；常量为 16bit/单声道，改格式需同步 M1 导出预期 | `app/src/main/java/com/daydreaminger/mediaapp/library/ToneLibrary.kt` |
| `DemoTrack` | `.library` | 示例音轨模型：`mediaId / title / artist / file` | 由 `ToneLibrary` 产出，进入 `PlaybackUiState.tracks` 与 `MusicItem` | 不是数据库实体，无持久化契约 | 同上 |
| `MusicScreen` | `.ui` | 播放界面：标题「MediaApp」、连接状态副标题、3 条示例音轨、进度条、⏮ ⏸ ▶ ⏭、循环按钮（循环：关 / 列表 / 单曲） | `MusicScreen(state, onPlayPause, onSeek, onNext, onPrevious, onSelectTrack, onCycleRepeat)`（以实际签名为准） | 不接收 `PlaybackConnection` 或 Media3 类型；不写业务规则；拖动 Slider 用本地瞬时状态，松手才回调 | `app/src/main/java/com/daydreaminger/mediaapp/ui/MusicScreen.kt` |
| `StillFrameSpec` / `SpikeStills` | `.pipeline` | 静帧规格纯模型：`StillFrameSpec(argb, durationMs, name)`；`SpikeStills.DEFAULT` = 红/绿/蓝各 4000ms（320×240、30fps）；`totalDurationMs` / `midSampleTimesMs` / `dominantColorName(argb)`（带容差） | 只在 `pipeline` 内与单测用；无 Android 依赖 | 不要塞 Bitmap / File；改默认规格必须同步 `StillFrameSpecTest` 与导出预期（12s / 360 帧） | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/StillFrameSpec.kt` |
| `ExportRequest` / `ExportOutcome` | `.pipeline` | 导出请求（`audioFile` / `outputFile` / `specs` / `frameRate` / `audioLooping` / `cancelAfterMs`）与结果（`Completed(ExportResult, elapsedMs)` / `Failed(ExportException, partialResult, elapsedMs)` / `NoCallback(elapsedMs)`） | `ImageSequenceExporter.export(request)` 的入参与返回 | `Failed.partialResult` 可为空、非空时字段是哨兵值（-1 / `Long.MIN_VALUE`）不得直接展示；`cancel()` 无回调 → 取消已由 `NoCallback` 表达 | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ImageSequenceExporter.kt` |
| `ImageSequenceExporter` | `.pipeline` | M1 spike 导出骨架：静帧 PNG（`filesDir/spike-stills/`）→ `EditedMediaItemSequence` 视频/音频序列 → `Composition` → `Transformer`（主线程 start）→ MP4（`filesDir/exports/`）；`probe(file, sampleTimesMs)` 读轨道 / 容器时长 / 抽帧中心色 | `ImageSequenceExporter(context).export(request)`（suspend）；`probe(...)` 仅验证用 | 唯一 `@UnstableApi` 封装点；不得引 `ui/` / `playback/`；M1 正式阶段在此扩写为导出器（不重命名为 `Exporter` 前先确认） | 同上 |
| `SpikeRunner` | `.pipeline` | **spike-only** 编排：按 `mode`（`export`/`loop`/`error`/`cancel`）跑场景并写 logcat `M1Spike` + `filesDir/exports/spike-report.txt` | 由 `MainActivity` 的 `m1_spike_mode` 钩子调用；**每场景前须 `am force-stop`**（EMUI 热启动不回调 `onNewIntent`） | 新功能不得依赖；M1 正式阶段删除或收编 | `app/src/main/java/com/daydreaminger/mediaapp/pipeline/SpikeRunner.kt` |

**规划中的关键类（尚未存在，勿在代码中假定已存在）**：

| Class（规划） | 计划位置 | 预计职责 | 落地里程碑 |
| --- | --- | --- | --- |
| `ExportConfig`（名称待定，M1 正式阶段） | `.pipeline` | 在现有 spike 骨架（`ExportRequest` / `ImageSequenceExporter`）上扩为正式导出器：4 张测试图、进度 / 取消 / 错误状态、输出命名规则 | M1 |
| `ImageDecoderStrategy` 等（名称待定） | `.image` | `ImageDecoder`/`BitmapFactory` 回退、`inSampleSize`、EXIF、串接 `GlEffect` | M2 |
| `Clip` / `Timeline` / `TimelineReducer`（名称待定） | `.timeline` | 时间线纯数据结构 + 纯函数 reducer + 草稿 JSON | M3 |
| `FadeAudioProcessor` 等（名称待定） | `.audio` | 淡入淡出 / 混音 `AudioProcessor`、RMS 能量测量 | M4 |
| `ImageBuffer` / JNI 桥（名称待定） | `native/`（`common/` + `jni/`） | C++ 图像缓冲、RAII、格式转换、JNI 注册与引用管理 | N1–N2 |

## 最后核对

- 2026-12-27：按 M0 迁移后源码（`MainActivity`、`playback/*`、`library/ToneLibrary`、`ui/MusicScreen`）逐类核对；接入 AIWorkflow `.ai/`。
- 2026-12-27：补 M1 spike 骨架（`pipeline/StillFrameSpec`、`ImageSequenceExporter`、`SpikeRunner`、`StillFrameSpecTest`）；`MainActivity` 加 spike 钩子；TBD-2 = 保留骨架，正式导出器命名留 M1 确认。
