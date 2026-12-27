# Module Map — MediaApp

保持本文件实时更新。AI 在修改包依赖、新增文件或新增模块前必须先读这里。
**当前真实状态（2026-12-27）**：只有一个 Gradle 模块 `:app`；**包（package）承担模块边界的职责**（媒体域分包，见 `package-structure.md`）。
**目标演进（2026-12-27 用户指示，规划中、尚未执行）**：M3 起按 [`docs/practice-plan.md`](../../../docs/practice-plan.md) **§19** 与 [`docs/notes/architecture-modularization.md`](../../../docs/notes/architecture-modularization.md) 分阶段拆模块——`build-logic` 约定插件（阶段 0）→ `:core:model`（纯 JVM）/ `:core:sample` / `:core:image` / `:core:media` / `:core:designsystem`（阶段 1）→ `:feature:playback` / `:feature:export` / `:feature:editor` + `:app` 收敛为装配层（阶段 2）→ `:core:audio` / `:core:storage` / `:core:testing`（阶段 3）→ `:lab:media` / `benchmark`（阶段 4）。**实际创建模块仍须逐阶段执行并在本文件登记**；当前未执行的阶段不得在代码里假定模块存在。

## Module Table

| Module | Responsibility | Allowed dependencies | Forbidden dependencies | Owner |
| --- | --- | --- | --- | --- |
| `:app`（当前唯一模块） | 应用装配（`MainActivity`）、全部业务代码（按媒体域分包）、资源、构建与质量门禁配置 | AndroidX / Compose / Media3 / Kotlin 协程 / JUnit（单测） | 无（单模块）；不得引入网络 / 数据库 / DI / 导航库（需先确认） | 项目作者 |

### 目标模块表（§19 规划，**尚未创建**，按阶段落地并登记）

| Module | 类型 | 职责 | 引入阶段 | 依赖规则 |
| --- | --- | --- | --- | --- |
| `build-logic` | composite build | 约定插件 `mediaapp.android.application` / `.library` / `.library.compose` / `.feature` / `mediaapp.jvm.library` | 阶段 0（M3 第 9 周） | 不被打包；`build-logic/settings.gradle.kts` 从 `../gradle/libs.versions.toml` 生成 `libs` |
| `:core:model` | JVM lib | `Clip` / `Timeline` / `TimelineReducer` / `ExportRequest` / `ExportOutcome` / `ExportNaming` / `ExportErrorMessages` / `ExportFormat`（纯 Kotlin） | 阶段 1 | 零 `android.*` / `androidx.*` import；被所有模块依赖 |
| `:core:sample` | android lib | `ToneLibrary` / `TestImageLibrary`（运行时素材，演示与测试共用） | 阶段 1 | 不依赖 feature / media3 |
| `:core:image` | android lib | `ImageSourceDecoder` / `ImageGeometry` / `ImageEffects` / `EffectChainBuilder` | 阶段 1 | `media3-effect` 只在此 `implementation` |
| `:core:media` | android lib | `Exporter` 接口 + `Media3Exporter`（现 `ImageSequenceExporter`）+ `ExportProbe` | 阶段 1 | 依赖 `core:image` / `core:model`；`media3-transformer` 只在此（适配点） |
| `:core:designsystem` | android lib | `MediaAppTheme` / 色板 / 图标 / 通用组件 | 阶段 1（可延后） | 不引 Media3；被 feature 依赖 |
| `:core:storage` | android lib | `DraftStore`（草稿 JSON）+ 目录契约 | 阶段 3 | 依赖 `core:model` + kotlinx-serialization |
| `:core:audio` | android lib | `AudioProcessor`（淡入淡出 / 混音）+ PCM 参数模型 | 阶段 3（M4） | 依赖 `core:model` + media3-common |
| `:core:testing` | lib | `FakeExporter` / `TestDispatcherRule` / 时钟抽象 / 断言辅助 | 阶段 3 | 只进 `testImplementation`；不依赖 feature |
| `:feature:playback` | android feature | `PlaybackService` / `PlaybackConnection` / `MusicScreen` / `QueueNavigator` / `MusicFormat` | 阶段 2 | 依赖 `core:designsystem` / `core:sample`（按需）+ media3 exoplayer / session；**不依赖**其他 feature |
| `:feature:export` | android feature | `ExportController` / `ExportPanel` / `ExportUiState` / `ExportIntents` | 阶段 2 | 依赖 `core:media`（经 `Exporter` 接口）/ `core:model` / `core:designsystem` |
| `:feature:editor` | android feature | `EditorStore` / `EditorScreen` / 时间线列表 / 效果参数面板 | 阶段 2（M3） | 依赖 `core:model` / `core:storage` / `core:designsystem`；不直接依赖 `core:media` |
| `:lab:media` | lab | 手写 MediaCodec / MediaMuxer 对照、GL 实验页、`cpp/`（CMake） | 阶段 4（M5） | **不得**依赖 `core:media`；只可借 `core:sample` / `core:model`；不进 `:app` 产品依赖 |
| `benchmark` | benchmark | Macrobenchmark（启动 / 页面切换） | 阶段 4（M6，可选） | 不引业务实现细节 |

> 全局规则：`app → feature:* → core:*` 单向；`core:* ↛ feature:*` / `feature:* ↛ app`；`feature:A ↛ feature:B`（跨能力经 `core:model` 契约 + `:app` 组合根回调）；Media3 类型只允许出现在 `core:media` / `core:image` / `core:audio` / `feature:playback`；不拆 `feature:x:api` / `impl`；不引 Hilt / Koin / Metro（触发条件见 §19）。

## Package Table（模块内的「子模块」）

| Package（`com.daydreaminger.mediaapp.` 下） | 职责 | 允许依赖 | 禁止依赖 | 状态 |
| --- | --- | --- | --- | --- |
| `.`（根） | `MainActivity`：入口、主题包裹、通知权限引导、创建 `PlaybackConnection` 与 `ExportController`（导出面板状态）、「打开成片」经 `ExportIntents.openVideo` | `playback`、`ui`、`pipeline`（`ExportController` / `ExportIntents` / `ExportUiState`）、AndroidX activity/compose、`Theme.MediaApp` | 业务规则、Media3 类型 | M0 已存在（2026-12-27 M1 正式接入导出卡片） |
| `.playback` | 播放侧：`PlaybackService`（Session/前台）、`PlaybackConnection`（MediaController 包装 + UiState）、`QueueNavigator`（纯函数）、`MusicFormat`（纯函数） | `library`、`androidx.media3.*`、kotlinx.coroutines、Android framework | `ui` 的 Composable；不反向依赖 `ui` | M0 已存在 |
| `.library` | 素材生成与模型：`ToneLibrary`（运行时 WAV）、`DemoTrack`；`TestImageLibrary`（M2：4 张 640×360 测试图 + 1 张 3840×2160 4K 测试图，运行时 PNG） | java.io、kotlin stdlib、Android graphics（Bitmap/Canvas/Paint）、`Context`（application） | `playback`、`ui`、`pipeline`、Media3 | M0 已存在（M2 增 `TestImageLibrary`） |
| `.ui` | Compose 画面与组件：`MusicScreen`、`ExportPanel`（idle/running/succeeded/failed/cancelled 五态卡片） | `playback` 的状态类型（`PlaybackUiState`）、`pipeline` 的状态与格式化（`ExportUiState` / `ExportStatus` / `ExportOutput` / `ExportFormat`）、`MusicFormat`、Compose/Material3 | `androidx.media3.*` 类型；不得直接操作控制器 / 导出器 | M0 已存在（M1 增 `ExportPanel`） |
| `.pipeline` | 导出编排（M1 正式 + M2）：`ExportModels`（`ExportClip` / `ExportRequest` / `ExportSummary` / `ExportOutcome` / `VideoInfo` / `AudioInfo`）、`ExportNaming`、`ExportErrorMessages`、`ExportFormat`、`ExportProbe`（轨道/时长/抽帧/帧间隔探测）、`ImageSequenceExporter`（归一化 → `Composition` → `Transformer`）、`ExportController`（StateFlow 状态机）、`ExportUiState`、`ExportIntents`（FileProvider + ACTION_VIEW） | `androidx.media3.transformer` / `androidx.media3.effect`（仅 `ImageSequenceExporter` 标注 `@UnstableApi`）、`library`（`ToneLibrary` WAV、`TestImageLibrary` PNG）、`image`（解码 + 效果链）、Android `MediaExtractor`/`MediaMetadataRetriever`/`FileProvider`、kotlinx.coroutines | `ui` 具体屏幕；`playback` | **M1 正式 + M2 已存在（2026-12-27）**（spike 的 `SpikeRunner`/`StillFrameSpec` 已删除） |
| `.image` | 图像解码与效果：`ImageGeometry`（`fitWithin` / `sampleSizeFor` / `exifRotationDegrees`）、`ImageSourceDecoder`（`ImageDecoder` API 28+ / `BitmapFactory` 回退 + `writePng`）、`ImageEffects`（`CropRegion` / `Tint` / `ImageEffects`，纯数据）、`EffectChainBuilder`（`ImageEffects` → `List<Effect>`） | Android graphics（Bitmap/Canvas/ImageDecoder/Matrix/ExifInterface）、`androidx.media3.effect`（仅 `EffectChainBuilder` 标注 `@UnstableApi`） | `ui`、`playback`、Android 播放类型 | **M2 已存在（2026-12-27）** |
| `.dev`（`app/src/debug/java/...`，**仅 debug source set**） | 真机取证框架（release 不含）：`ScenarioActivity`（`am start --es scenario <name>`）+ `ScenarioRunner` / `ExportScenarios`（M1 6 场景）/ `EffectScenarios` + `TransmuxScenario`（M2 4 场景）+ `ScenarioSupport`（Checks / MemorySampler / Pixels / 素材准备 / 报告落盘 `filesDir/reports/<scenario>.txt`）；debug-only `AndroidManifest.xml` 另注册 `ScenarioActivity` 并给 `MainActivity` 加 `showWhenLocked`/`turnScreenOn` | 上列所有业务包（仅读公开符号）+ Android framework + `androidx.media3.transformer`/`effect`（`TransmuxScenario` 直连 `Transformer`） | release 不得引用（物理隔离在 `src/debug`）；不得放业务规则 | **M1/M2 已存在（2026-12-27）** |
| `.timeline` | （规划 M3）时间线模型 `Clip` / `Timeline` + 纯函数 reducer + 草稿（JSON）持久化 | kotlin stdlib、kotlinx.serialization 或手写 JSON（需确认依赖） | `ui`、Media3 播放类型 | 计划中 |
| `.audio` | （规划 M4）`AudioProcessor`（淡入淡出 / 混音）、PCM/AAC 参数模型 | `androidx.media3.common`、kotlin stdlib | `ui` | 计划中 |
| `.camera` / `.render` | （规划 M5，可选）CameraX 录制 / 自定义 `GlEffect` 或手写 GL 实验页 | CameraX、Media3 Effect | `ui` 外的循环依赖 | 计划中 |
| `native/`（`app/src/main/cpp/`：`common/` + `jni/`） | （规划 N1–N2）C++ 核心（`ImageBuffer` / 格式转换 / 算法）与 JNI 桥；CMake 接入 | C++17 stdlib；`jni/` 可引 `jni.h`；`common/` 不可 | `common/` 引 `jni.h`；算法层依赖 Android UI | 计划中 |

## Dependency Rules

- 新增 Gradle 模块前先在这里登记并获用户确认；当前只允许 `:app`。**2026-12-27 用户已明确指示做模块解耦**：按 §19 的阶段表执行，每完成一个阶段在本文件「目标模块表」把对应模块标记为已创建并补实际依赖；未到阶段的模块不得提前创建或提前 import。
- 多模块落地后（阶段 1 起）：`scripts/check.sh` 聚合全部模块（JVM 模块 `test`、Android 模块 `testDebugUnitTest`）；新增 Konsist 架构测试把上表规则变成断言（规则清单见 `docs/notes/architecture-modularization.md` §7）。
- `ui → playback → library`；`ui → playback` 只允许依赖**数据类**（`PlaybackUiState`）与纯函数对象（`MusicFormat`、`QueueNavigator.NextMode` 等），不得依赖 `PlaybackConnection` 以外的 Media3 类型；`ui → pipeline` 只允许依赖 `ExportUiState` / `ExportStatus` / `ExportOutput` / `ExportFormat`（纯数据与格式化），不得依赖 `ExportController` / `ImageSequenceExporter`；`playback` 不依赖 `ui`；`library` 不被 `playback` 以外的包依赖时才可移动。
- `pipeline` 是导出编排层，可依赖 Media3 Transformer / `image` / `library`；不得依赖 `ui` 或 `playback`。`image` 只依赖 media3-effect（`EffectChainBuilder` 是 `@UnstableApi` 集中点），`ui` 不接触任何 Media3 类型。
- `dev/`（`app/src/debug/java`）是取证专用：可读 `pipeline`/`image`/`library` 的公开符号并直连 Transformer，**不进 `main` source set**，release 产物不含；业务代码不得反向依赖 `dev/`。
- 若 AI 需要一个未列出的依赖（包或库），必须停止并说明请求，不能直接编辑。
- 新增顶层包必须：① 在 `docs/practice-plan.md` 中已有对应里程碑定义；② 在本文件 Package Table 登记；③ 在 `key-classes.md` 补关键类。
- 测试代码（`app/src/test/java/com/daydreaminger/mediaapp/...`）与被测包同路径，只依赖 JUnit + 被测类。

## Feature Decoupling Rules（单模块下的等价约束）

- 顶层按**媒体域**分包（`playback/`、`library/`、`ui/`、`pipeline/`…），**禁止顶层 layer-first**（`ui/`+`domain/`+`data/` 式铺开、或 `util/`、`manager/`、`model/` 大杂烩包）。
- 包内类型默认 `internal`；对外 `public` 符号必须登记到下方 Public Surface Registry 并在 `key-classes.md` 说明。
- 跨包调用只允许通过：① 公开类/函数（已登记）；② 不可变数据结构（`PlaybackUiState`、`DemoTrack`、`Track` 等）。不引入事件总线、路由表或全局单例注册表。
- `ui/` 不持有任何 Media3 对象引用；如需要新能力，先在状态持有者上加方法 / 字段，不要在 UI 里 import `androidx.media3.*`。
- 包之间不共享可变全局状态（`object` 只允许无状态纯函数，如 `QueueNavigator`、`MusicFormat`、`ToneLibrary`（仅做文件生成 + 写盘，幂等））。

## Public Surface Registry

| Symbol | Package | Kind | Purpose | 变更风险 |
| --- | --- | --- | --- | --- |
| `MainActivity` | `.` | class（Activity） | LAUNCHER 入口；`setContent { MediaAppTheme + MusicScreen }`；`ExportController` 生命周期（`remember` + `DisposableEffect.release`）；`打开成片` 失败 Toast | 低（manifest 引用） |
| `PlaybackConnection` | `.playback` | class | MediaController 连接 + `StateFlow<PlaybackUiState>` + 播放命令（play/pause/seekTo/playNext/playPrevious/cycleRepeat/release） | **高**（UI 依赖） |
| `PlaybackUiState` | `.playback` | data class | `ready / tracks / currentIndex / isPlaying / positionMs / durationMs / repeat` | **高**（UI 与导出前试听共用） |
| `PlaybackService` | `.playback` | class（`MediaSessionService`） | 持有 ExoPlayer/Session；前台 `mediaPlayback`；`onTaskRemoved` 保留策略 | 高（manifest + Session 入口） |
| `QueueNavigator` | `.playback` | object（纯函数） | `next` / `previous` / `nextRepeatMode`；`RepeatMode`（OFF / ONE / ALL） | 中（有单测约束） |
| `MusicFormat` | `.playback` | object（纯函数） | `duration(millis)` / `progress(positionMs, durationMs)` / `positionFromProgress(progress, durationMs)` | 中（有单测约束） |
| `ToneLibrary` | `.library` | object | `ensureDemoTracks(context): List<DemoTrack>`；运行时写 `filesDir/demo-audio/*.wav` | 中（M1 导出音频输入） |
| `DemoTrack` | `.library` | data class | `mediaId / title / artist / file` | 中（UI 列表与播放队列共用） |
| `TestImageLibrary` | `.library` | object | `SPECS`（4 张 640×360×3s：solid / gradient / checkerboard / text）、`LARGE_SPEC`（3840×2160 4K gradient）、`ensureTestImages(context)` / `ensureLargeTestImage(context)`（幂等写 `filesDir/test-images/*.png`）、`totalDurationMs` | 中（M1/M2 输入素材；改尺寸/时长须同步导出预期与单测） |
| `TestImageSpec` / `TestImage` / `TestPattern` | `.library` | data class + enum | 测试图规格（`id/title/pattern/durationMs`）与实际文件（`file/width/height`）；`TestPattern` = SOLID / GRADIENT / CHECKERBOARD / TEXT | 低 |
| `MusicScreen` | `.ui` | @Composable | 播放页面 + 底部导出卡片（参数 `exportState` / `onExport` / `onCancelExport` / `onOpenExport`） | 低（仅 UI） |
| `ExportPanel` | `.ui` | @Composable | 导出卡片：idle（导出示例视频）/ running（进度 + 取消导出）/ succeeded（文件名 + 摘要 + 打开成片 + 再次导出）/ failed·cancelled（文案 + 重试/重新导出） | 低（只读 `ExportUiState`） |
| `ExportUiState` / `ExportStatus` / `ExportOutput` | `.pipeline` | data class + enum | 导出 UI 状态：`status`（IDLE/RUNNING/SUCCEEDED/FAILED/CANCELLED）、`progress`、`message`、`output`；`isRunning` / `canOpenOutput` | **高**（UI 契约） |
| `ExportController` | `.pipeline` | class | 导出状态机：`state: StateFlow<ExportUiState>`、`export()` / `cancel()` / `release()`；在 IO 准备素材、Main 起 Transformer、取消协程后删输出 | **高**（MainActivity 持有；UI 只读 state） |
| `ExportModels`（`ExportClip` / `ExportRequest` / `ExportSummary` / `ExportOutcome` / `VideoInfo` / `AudioInfo`） | `.pipeline` | data class + sealed interface | 导出请求（clips + audioFile + outputFile + frameRate + canvasWidth/Height）、摘要、结果（Completed / Failed(code, codeName, technicalMessage, elapsedMs) / NoCallback） | 中（有单测） |
| `ExportNaming` | `.pipeline` | object（纯函数） | `EXPORTS_DIR = "exports"`、`fileName(timestampMs, timeZone)` → `media-export-yyyyMMdd-HHmmss.mp4` | 中（有单测） |
| `ExportErrorMessages` | `.pipeline` | object（纯函数） | `CODE_FILE_NOT_FOUND = 2005`、`message(code, codeName)` 映射用户文案 | 中（有单测） |
| `ExportFormat` | `.pipeline` | object（纯函数） | `percent` / `duration` / `size` / `resolution` / `summary(ExportOutput)` | 中（有单测） |
| `ExportIntents` | `.pipeline` | object | `openVideo(context, file): Boolean`（`FileProvider` + `ACTION_VIEW` + 授权读） | 中（manifest provider 配合） |
| `ExportProbe` | `.pipeline` | object | `tracks(file)` / `containerDurationMs` / `videoSampleStats(file, frameIntervalUs)` / `frameAt(file, atMs)`（取证与验证用） | 低（验证工具，不进 UI 路径） |
| `ImageSequenceExporter` | `.pipeline` | class | `suspend export(request, onProgress)`：解码归一化 → `Composition` → `Transformer`（主线程 start / 300ms 轮询进度 / 取消删输出） | 中（唯一 `@UnstableApi` 导出封装点） |
| `ImageGeometry` | `.image` | object（纯函数） | `fitWithin` / `sampleSizeFor` / `exifRotationDegrees` | 中（有单测） |
| `ImageSourceDecoder` | `.image` | object | `decode(DecodeRequest)`（`ImageDecoder` API 28+ / `BitmapFactory` 回退）、`writePng(bitmap, output)`；返回 `DecodedImage` | 中（真机验证；Android 位无 JVM 单测） |
| `ImageEffects` / `CropRegion` / `Tint` | `.image` | data class（纯数据） | 效果参数：`crop`（`CropRegion`，0..1 源坐标 + `toNdc()`）、`rotationDegrees`（逆时针）、`grayscale`、`tint`、`overlayText` / `overlayTextColorArgb`；`isPassthrough` / `transformsGeometry` / `rotationNormalizedDegrees` | 中（有单测；改字段=管线语义变更） |
| `EffectChainBuilder` | `.image` | object | `build(effects, canvasWidth, canvasHeight): List<Effect>`（灰度 → 着色 → Crop → 旋转 → Presentation → Overlay） | 中（`@UnstableApi` 集中点；无 JVM 单测，靠真机抽帧） |

## Cross-Feature Dependency Log

当前无跨包依赖需要登记（单模块内仅 `ui → playback`、`playback → library` 两条方向内依赖）。

| Date | From | To | Reason | Owner |
| --- | --- | --- | --- | --- |
| — | — | — | 暂无 | — |

## Sink Log（共享下沉记录）

当前无下沉项。下沉规则（单模块版）：同一段逻辑出现**第二个真实调用方**时才下沉到公共 `object` / `library/`；下沉必须在 `key-classes.md` 记「何时别用」，并在本表记原因。

| Date | What moved | From → To | Trigger（第二调用方） | Owner |
| --- | --- | --- | --- | --- |
| — | — | — | 暂无 | — |

## Common Entry Points

1. **应用入口**：`com.daydreaminger.mediaapp.MainActivity`（`AndroidManifest.xml` MAIN/LAUNCHER；`@style/Theme.MediaApp`；`@string/app_name` = MediaApp）。
2. **后台媒体入口**：`com.daydreaminger.mediaapp.playback.PlaybackService`（`foregroundServiceType="mediaPlayback"`；intent-filter action `androidx.media3.session.MediaSessionService`；`exported=true`）。
3. **状态入口**：`PlaybackConnection.state: StateFlow<PlaybackUiState>`；`collectAsState()` 后传给 `MusicScreen`。
4. **素材落盘**：`context.filesDir/demo-audio/{demo-a4,demo-c5,demo-e5}.wav`（`ToneLibrary.ensureDemoTracks`）；`context.filesDir/test-images/test-image-<id>-<w>x<h>.png`（`TestImageLibrary.ensureTestImages` / `ensureLargeTestImage`）。
5. **导出落盘（M1 正式）**：`context.filesDir/exports/media-export-yyyyMMdd-HHmmss.mp4`（`ExportNaming`）；解码归一化中间图 `context.filesDir/normalized/clip-<i>-<name>.png`；取证报告 `context.filesDir/reports/<scenario>.txt`。对外分享只经 `FileProvider`（authority `${applicationId}.fileprovider`，`res/xml/file_paths.xml` 仅暴露 `exports/`）。
6. **权限**：`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`POST_NOTIFICATIONS`（运行时请求在 `MainActivity`，Android 13+ 才需要）；**无存储读写权限**（全部走应用私有目录 + FileProvider 授权读）。
7. **主题 / 资源**：`Theme.MediaApp`（`res/values/themes.xml`）、`ic_music_note.xml`、`strings.xml`、`xml/file_paths.xml`。
8. **真机取证入口（仅 debug）**：`am start -n com.daydreaminger.mediaapp/.dev.ScenarioActivity --es scenario <name>`（`m1_export` / `m1_controller` / `m1_export_3x` / `m1_cancel` / `m1_error` / `m1_open` / `m2_effects` / `m2_combo` / `m2_4k` / `m2_transmux`）。

## Project Build Commands

```bash
bash scripts/check.sh                     # 一键门禁：assembleDebug + testDebugUnitTest + ktlintCheck + detekt
bash scripts/check.sh --release           # 追加 assembleRelease（M6 起，当前未启用 R8）
./gradlew :app:assembleDebug              # debug APK
./gradlew :app:testDebugUnitTest          # JVM 单测（当前 49 例：playback 16 + image 11 + library 4 + pipeline 18）
./gradlew :app:ktlintCheck                # ktlint（.editorconfig，android_studio 风格，max_line_length=120）
./gradlew :app:detekt                     # detekt（config/detekt/detekt.yml 白名单，maxIssues=0）
./gradlew :app:ktlintFormat               # 自动修大部分 ktlint 问题（max-line-length 仍需手修）
./gradlew :app:assembleRelease            # release（M6 前未配置签名 / R8）
adb install -r app/build/outputs/apk/debug/app-debug.apk   # 真机安装
adb shell dumpsys media_session | grep -i mediaapp               # 媒体会话核对
adb shell dumpsys activity services com.daydreaminger.mediaapp   # 前台服务核对
# 真机取证场景（仅 debug 包；每场景前先 force-stop；设备需解锁亮屏）：
adb shell am force-stop com.daydreaminger.mediaapp
adb shell am start -n com.daydreaminger.mediaapp/.dev.ScenarioActivity --es scenario m1_export
adb exec-out run-as com.daydreaminger.mediaapp cat files/reports/m1_export.txt
```

- JDK 17+（本机为 21）；`local.properties` 的 `sdk.dir` 或 `ANDROID_HOME` 指向 SDK（compileSdk 36）。
- CI（`.github/workflows/ci.yml`）：JDK 17 + Gradle action，跑 `:app:testDebugUnitTest :app:ktlintCheck :app:detekt` 与 `:app:assembleDebug`（无设备步骤）。
- 版本来源：`gradle/libs.versions.toml`（AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / minSdk 23 / media3 1.11.1 / Compose BOM 2024.10.00 / JUnit 4.13.2 / ktlint-gradle 12.1.2 / detekt 1.23.8）。
- 若命令变更，同步更新本节与 `project-rules.md` 的 Verification commands。

## Change Log（module / package 结构变更）

| Date | Change | Reason | 同步更新 |
| --- | --- | --- | --- |
| 2026-12-27 | **模块化规划（未创建任何模块）**：记录 §19 目标模块表（`build-logic` + 8 个 `:core:*` + 3 个 `:feature:*` + `:lab:media` + `benchmark`）与依赖规则；当前仍只有 `:app` | 用户指示「基于学习路线做模块解耦、拆分能力与基础库、结合最新第三方库调整路线」 | `docs/practice-plan.md` §4/§5/§6/§8/§13/§19、`docs/notes/architecture-modularization.md`、`package-structure.md`、`architecture.md`、`project-rules.md`、`project.prompt.md` |
| 2026-12-27 | **M1 正式 + M2**：`.image` 正式存在（4 文件）；`.library` 增 `TestImageLibrary`；`.pipeline` 由 spike 骨架改为正式（`ExportModels/ExportNaming/ExportErrorMessages/ExportFormat/ExportProbe/ImageSequenceExporter/ExportUiState/ExportController/ExportIntents`，删 `SpikeRunner`/`StillFrameSpec`）；`.ui` 增 `ExportPanel`；新增 debug-only `.dev`（6 文件 + 独立 manifest）；manifest 增 `FileProvider` + `res/xml/file_paths.xml`；依赖显式加 `media3-effect`；单测 22 → 49 | 完成 M1 正式阶段与 M2（含真机取证与 UI 走查） | `key-classes.md`、`project-rules.md`、`docs/evidence/m1.md`、`docs/evidence/m2.md`、`docs/notes/m2-image-effects.md`、`docs/practice-plan.md` |
| 2026-12-27 | `.pipeline` 由规划变为已存在（M1 spike 骨架：`StillFrameSpec` / `ImageSequenceExporter` / `SpikeRunner`）；`MainActivity` 加 spike 钩子；登记 5 组新公开符号；单测 16 → 22 | M1 前置 0.5 天 spike（TBD-2 = 保留骨架） | `key-classes.md`、`project-rules.md`、`docs/notes/m1-transformer-spike.md`、`specs/m1-image-input/` |
| 2026-12-26 | 由 AndroidToolkit `apps:music` 迁入本仓为 `:app`（包 `com.daydreaminger.mediaapp`） | ADR_002 W1–W2 拆仓 | `docs/practice-plan.md`、`docs/m0-acceptance-checklist.md` |
