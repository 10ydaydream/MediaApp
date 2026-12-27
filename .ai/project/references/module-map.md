# Module Map — MediaApp

保持本文件实时更新。AI 在修改包依赖、新增文件或新增模块前必须先读这里。
当前只有一个 Gradle 模块 `:app`；**包（package）承担模块边界的职责**（媒体域分包，见 `package-structure.md`）。

## Module Table

| Module | Responsibility | Allowed dependencies | Forbidden dependencies | Owner |
| --- | --- | --- | --- | --- |
| `:app`（唯一模块） | 应用装配（`MainActivity`）、全部业务代码（按媒体域分包）、资源、构建与质量门禁配置 | AndroidX / Compose / Media3 / Kotlin 协程 / JUnit（单测） | 无（单模块）；不得引入网络 / 数据库 / DI / 导航库（需先确认） | 项目作者 |

> 规划但**尚未创建**（创建前须经用户确认，属 stop condition）：`:lab`（对照实验页 / 手写管线）、`:core:media`（若 M3 后边界稳定再评估拆分）。

## Package Table（模块内的「子模块」）

| Package（`com.daydreaminger.mediaapp.` 下） | 职责 | 允许依赖 | 禁止依赖 | 状态 |
| --- | --- | --- | --- | --- |
| `.`（根） | `MainActivity`：入口、主题包裹、通知权限引导、创建 `PlaybackConnection`；M1 spike 临时钩子（intent extra `m1_spike_mode` → `SpikeRunner`，M1 正式阶段由导出页替换） | `playback`、`ui`、`pipeline`（仅 spike 钩子，临时）、AndroidX activity/compose、`Theme.MediaApp` | 业务规则、Media3 类型 | M0 已存在（2026-12-27 起含 spike 钩子） |
| `.playback` | 播放侧：`PlaybackService`（Session/前台）、`PlaybackConnection`（MediaController 包装 + UiState）、`QueueNavigator`（纯函数）、`MusicFormat`（纯函数） | `library`、`androidx.media3.*`、kotlinx.coroutines、Android framework | `ui` 的 Composable；不反向依赖 `ui` | M0 已存在 |
| `.library` | 素材生成与模型：`ToneLibrary`（运行时 WAV）、`DemoTrack` | java.io、kotlin stdlib、`Context`（application） | `playback`、`ui`、Media3 | M0 已存在 |
| `.ui` | Compose 画面与组件：`MusicScreen` | `playback` 的状态类型（`PlaybackUiState`）、`MusicFormat`、Compose/Material3 | `androidx.media3.*` 类型；不得直接操作控制器 | M0 已存在 |
| `.pipeline` | 导出编排（M1 spike 骨架，TBD-2 = 保留）：`StillFrameSpec` / `SpikeStills`（纯模型）、`ImageSequenceExporter`（静帧 → `Composition` → `Transformer` → `ExportOutcome`，`probe` 取证）、`SpikeRunner`（4 场景 spike 编排，spike-only） | `androidx.media3.transformer`（+ 传递 `common`/`effect`）、`library`（`ToneLibrary` WAV）、Android `MediaExtractor`/`MediaMetadataRetriever`、kotlinx.coroutines | `ui` 具体屏幕；`playback` | **M1 spike 骨架已存在（2026-12-27）** |
| `.image` | （规划 M2）解码策略（`ImageDecoder`/`BitmapFactory`、`inSampleSize`）、效果链构建、测试图生成 | Android graphics、`androidx.media3.effect` | `ui`、`playback` | 计划中 |
| `.timeline` | （规划 M3）时间线模型 `Clip` / `Timeline` + 纯函数 reducer + 草稿（JSON）持久化 | kotlin stdlib、kotlinx.serialization 或手写 JSON（需确认依赖） | `ui`、Media3 播放类型 | 计划中 |
| `.audio` | （规划 M4）`AudioProcessor`（淡入淡出 / 混音）、PCM/AAC 参数模型 | `androidx.media3.common`、kotlin stdlib | `ui` | 计划中 |
| `.camera` / `.render` | （规划 M5，可选）CameraX 录制 / 自定义 `GlEffect` 或手写 GL 实验页 | CameraX、Media3 Effect | `ui` 外的循环依赖 | 计划中 |
| `native/`（`app/src/main/cpp/`：`common/` + `jni/`） | （规划 N1–N2）C++ 核心（`ImageBuffer` / 格式转换 / 算法）与 JNI 桥；CMake 接入 | C++17 stdlib；`jni/` 可引 `jni.h`；`common/` 不可 | `common/` 引 `jni.h`；算法层依赖 Android UI | 计划中 |

## Dependency Rules

- 新增 Gradle 模块前先在这里登记并获用户确认；当前只允许 `:app`。
- 包级依赖方向：`ui → playback → library`；`ui → playback` 只允许依赖**数据类**（`PlaybackUiState`）与纯函数对象（`MusicFormat`、`QueueNavigator.NextMode` 等），不得依赖 `PlaybackConnection` 以外的 Media3 类型；`playback` 不依赖 `ui`；`library` 不被 `playback` 以外的包依赖时才可移动。
- `pipeline`（M1）是导出编排层，可依赖 Media3 Transformer/Effect 与 `library`（以及将来的 `image`/`audio`）；不得依赖 `ui` 或 `playback`。`pipeline` 内所有 `@UnstableApi` 用法集中并用 `@androidx.annotation.OptIn(UnstableApi::class)` 标注；`ui/` 不接触任何 Media3 类型。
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
| `MainActivity` | `.` | class（Activity） | LAUNCHER 入口；`setContent { MediaAppTheme + MusicScreen + 权限引导 }` | 低（manifest 引用） |
| `PlaybackConnection` | `.playback` | class | MediaController 连接 + `StateFlow<PlaybackUiState>` + 播放命令（play/pause/seekTo/playNext/playPrevious/cycleRepeat/release） | **高**（UI 依赖） |
| `PlaybackUiState` | `.playback` | data class | `ready / tracks / currentIndex / isPlaying / positionMs / durationMs / repeat` | **高**（UI 与将来导出前试听共用） |
| `PlaybackService` | `.playback` | class（`MediaSessionService`） | 持有 ExoPlayer/Session；前台 `mediaPlayback`；`onTaskRemoved` 保留策略 | 高（manifest + Session 入口） |
| `QueueNavigator` | `.playback` | object（纯函数） | `next` / `previous` / `nextRepeatMode`；`RepeatMode`（OFF / ONE / ALL） | 中（有单测约束） |
| `MusicFormat` | `.playback` | object（纯函数） | `duration(millis)` / `progress(positionMs, durationMs)` / `positionFromProgress(progress, durationMs)` | 中（有单测约束） |
| `ToneLibrary` | `.library` | object | `ensureDemoTracks(context): List<DemoTrack>`；运行时写 `filesDir/demo-audio/*.wav` | 中（M1 复用为音频输入） |
| `DemoTrack` | `.library` | data class | `mediaId / title / artist / file` | 中（UI 列表与播放队列共用） |
| `MusicScreen` | `.ui` | @Composable | 播放页面（标题、示例音轨列表、进度与传输控制、循环按钮） | 低（仅 UI） |
| `StillFrameSpec` / `SpikeStills` | `.pipeline` | data class + object（纯 Kotlin，可 JVM 单测） | 静帧规格（`argb` / `durationMs` / `name`）；默认 3 张（红/绿/蓝 4000ms，320×240，30fps）；`totalDurationMs` / `midSampleTimesMs` / `dominantColorName` | 低（M1 正式阶段可能改名/扩为参数模型） |
| `ExportRequest` | `.pipeline` | data class | 导出请求：`audioFile` / `outputFile` / `specs` / `frameRate` / `audioLooping` / `cancelAfterMs` | 中（M1 导出页将复用或改名 `ExportConfig`） |
| `ExportOutcome` | `.pipeline` | sealed interface | `Completed(ExportResult, elapsedMs)` / `Failed(ExportException, partialResult, elapsedMs)` / `NoCallback(elapsedMs)` | 中（取消无回调，见笔记 §6.3） |
| `ImageSequenceExporter` | `.pipeline` | class | `suspend export(request)`（静帧 → Composition → Transformer，主线程 start）；`suspend probe(file, sampleTimesMs)`（轨道 / 容器时长 / 抽帧中心色） | 中（唯一 `@UnstableApi` 封装点，M1 正式导出器在其上扩写） |
| `SpikeRunner` | `.pipeline` | object（spike-only） | 按 `mode`（`export`/`loop`/`error`/`cancel`）跑场景，写 logcat `M1Spike` + `filesDir/exports/spike-report.txt` | 低（M1 正式阶段删除或收编，勿在新功能里引用） |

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
4. **素材落盘**：`context.filesDir/demo-audio/{demo-a4,demo-c5,demo-e5}.wav`（由 `ToneLibrary.ensureDemoTracks` 生成）。
5. **导出落盘（M1 spike 已落地）**：`context.filesDir/exports/spike-<mode>-<ts>.mp4`（`ImageSequenceExporter`）；静帧 `context.filesDir/spike-stills/still-<i>-<name>.png`；报告 `context.filesDir/exports/spike-report.txt`。正式命名规则 M1 落地时确定。
6. **权限**：`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`POST_NOTIFICATIONS`（运行时请求在 `MainActivity`，Android 13+ 才需要）。
7. **主题 / 资源**：`Theme.MediaApp`（`res/values/themes.xml`）、`ic_music_note.xml`、`strings.xml`。

## Project Build Commands

```bash
bash scripts/check.sh                     # 一键门禁：assembleDebug + testDebugUnitTest + ktlintCheck + detekt
bash scripts/check.sh --release           # 追加 assembleRelease（M6 起，当前未启用 R8）
./gradlew :app:assembleDebug              # debug APK
./gradlew :app:testDebugUnitTest          # JVM 单测（当前 22 例：10 + 6 + 6）
./gradlew :app:ktlintCheck                # ktlint（.editorconfig，android_studio 风格，max_line_length=120）
./gradlew :app:detekt                     # detekt（config/detekt/detekt.yml 白名单，maxIssues=0）
./gradlew :app:assembleRelease            # release（M6 前未配置签名 / R8）
adb install -r app/build/outputs/apk/debug/app-debug.apk   # 真机安装
adb shell dumpsys media_session | grep -i mediaapp               # 媒体会话核对
adb shell dumpsys activity services com.daydreaminger.mediaapp   # 前台服务核对
# M1 spike（每场景前先 force-stop；设备需解锁亮屏）：
adb shell am force-stop com.daydreaminger.mediaapp
adb shell am start -n com.daydreaminger.mediaapp/.MainActivity --es m1_spike_mode export  # loop|error|cancel
adb logcat -d -s M1Spike
adb exec-out run-as com.daydreaminger.mediaapp cat files/exports/spike-report.txt
```

- JDK 17+（本机为 21）；`local.properties` 的 `sdk.dir` 或 `ANDROID_HOME` 指向 SDK（compileSdk 36）。
- CI（`.github/workflows/ci.yml`）：JDK 17 + Gradle action，跑 `:app:testDebugUnitTest :app:ktlintCheck :app:detekt` 与 `:app:assembleDebug`（无设备步骤）。
- 版本来源：`gradle/libs.versions.toml`（AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / minSdk 23 / media3 1.11.1 / Compose BOM 2024.10.00 / JUnit 4.13.2 / ktlint-gradle 12.1.2 / detekt 1.23.8）。
- 若命令变更，同步更新本节与 `project-rules.md` 的 Verification commands。

## Change Log（module / package 结构变更）

| Date | Change | Reason | 同步更新 |
| --- | --- | --- | --- |
| 2026-12-27 | `.pipeline` 由规划变为已存在（M1 spike 骨架：`StillFrameSpec` / `ImageSequenceExporter` / `SpikeRunner`）；`MainActivity` 加 spike 钩子；登记 5 组新公开符号；单测 16 → 22 | M1 前置 0.5 天 spike（TBD-2 = 保留骨架） | `key-classes.md`、`project-rules.md`、`docs/notes/m1-transformer-spike.md`、`specs/m1-image-input/` |
| 2026-12-26 | 由 AndroidToolkit `apps:music` 迁入本仓为 `:app`（包 `com.daydreaminger.mediaapp`） | ADR_002 W1–W2 拆仓 | `docs/practice-plan.md`、`docs/m0-acceptance-checklist.md` |
