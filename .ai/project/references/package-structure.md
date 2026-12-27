# Package Structure — MediaApp（单模块，按媒体域分包）

本文件规定「文件放在哪里、能被谁看见、何时共享」。它是 `architecture.md` 的落地骨架。
策略：**Package By Feature 的单模块变体**——顶层按**媒体域**（playback / library / ui / pipeline / image / timeline / audio / camera|render / native）分包，**不是** layer-first。
**演进（2026-12-27 规划、未执行）**：M3 起按 [`docs/practice-plan.md`](../../../docs/practice-plan.md) §19 分阶段把媒体域物理化成 Gradle 模块（`build-logic` 约定插件 → `:core:*` 基础库 → `:feature:*` 能力模块）；映射关系（哪个包去哪个模块）见 [`docs/notes/architecture-modularization.md`](../../../docs/notes/architecture-modularization.md) §4 与 `module-map.md` 的目标模块表。在阶段落地前，**本文件的分包规则仍是唯一生效口径**。

## 标准骨架（现状 + 规划）

```text
app/src/main/java/com/daydreaminger/mediaapp/
├── MainActivity.kt              # 入口：主题、权限引导、创建/释放 PlaybackConnection 与 ExportController
├── playback/                    # 【M0 已存在】播放域
│   ├── PlaybackService.kt       #   MediaSessionService + ExoPlayer + 通知/前台
│   ├── PlaybackConnection.kt    #   MediaController 包装 + StateFlow<PlaybackUiState>（含 PlaybackUiState）
│   ├── QueueNavigator.kt        #   纯函数：队列 next/previous/repeat
│   └── MusicFormat.kt           #   纯函数：时长/进度格式化
├── library/                     # 【M0/M2 已存在】素材域
│   ├── ToneLibrary.kt           #   运行时生成示例 WAV + DemoTrack
│   └── TestImageLibrary.kt      #   运行时生成 4 张 640×360 测试图 + 4K 测试图（M1/M2）
├── ui/                          # 【M0/M1 已存在】界面域
│   ├── MusicScreen.kt           #   Compose 播放界面（+ 导出卡片参数）
│   └── ExportPanel.kt           #   导出卡片五态（M1）
├── pipeline/                    # 【M1 已存在】导出编排
│   ├── ExportModels.kt          #   ExportClip/Request/Summary/Outcome/VideoInfo/AudioInfo
│   ├── ExportNaming.kt          #   纯函数：media-export-yyyyMMdd-HHmmss.mp4
│   ├── ExportErrorMessages.kt   #   纯函数：错误码 → 用户文案
│   ├── ExportFormat.kt          #   纯函数：percent/duration/size/resolution/summary
│   ├── ExportProbe.kt           #   验证工具：tracks/containerDurationMs/videoSampleStats/frameAt
│   ├── ImageSequenceExporter.kt #   导出器（@UnstableApi 集中点）
│   ├── ExportUiState.kt         #   ExportStatus / ExportOutput / ExportUiState
│   ├── ExportController.kt      #   状态机 StateFlow<ExportUiState>
│   └── ExportIntents.kt         #   FileProvider + ACTION_VIEW
├── image/                       # 【M2 已存在】解码与效果
│   ├── ImageGeometry.kt         #   纯函数：fitWithin / sampleSizeFor / exifRotationDegrees
│   ├── ImageSourceDecoder.kt    #   ImageDecoder（API 28+）/ BitmapFactory 回退 + writePng
│   ├── ImageEffects.kt          #   ImageEffects / CropRegion / Tint（纯数据）
│   └── EffectChainBuilder.kt    #   ImageEffects → List<Effect>（@UnstableApi）
├── timeline/                    # 【规划 M3】Clip/Timeline + 纯函数 reducer + 草稿
├── audio/                       # 【规划 M4】AudioProcessor（淡入淡出/混音）
├── camera/ 或 render/           # 【规划 M5·可选】CameraX 录制 / 自定义 GL 效果
└── (app/src/main/cpp/)          # 【规划 N1–N2】native/common（C++ 核心）+ native/jni（JNI 桥）+ CMakeLists.txt

app/src/debug/java/com/daydreaminger/mediaapp/dev/   # 【仅 debug】真机取证框架（release 不含）
├── ScenarioActivity.kt / ScenarioRunner.kt / ScenarioSupport.kt
├── ExportScenarios.kt / EffectScenarios.kt / TransmuxScenario.kt
（+ app/src/debug/AndroidManifest.xml：ScenarioActivity + showWhenLocked/turnScreenOn）

app/src/test/java/com/daydreaminger/mediaapp/
├── playback/   QueueNavigatorTest（10）· MusicFormatTest（6）
├── image/      ImageGeometryTest（11）
├── library/    TestImageLibraryTest（4）
└── pipeline/   ExportModelsTest（8）· ExportNamingTest（4）· ExportErrorMessagesTest（2）· ExportFormatTest（4）
```

约束：

- 顶层包 = 媒体域（业务能力），不是技术层（不要 `data/`、`domain/`、`util/`、`manager/`、`model/` 这类顶层包）。
- 新增顶层包前：① `docs/practice-plan.md` 已有对应里程碑；② `.ai/project/references/module-map.md` 已登记；③ 是否属于现有域（例如「淡入淡出」属 `audio/` 而非新建 `effect/`）。
- 模块（Gradle）：当前只有 `:app`。2026-12-27 用户已指示按 §19 分阶段拆模块；新建模块属 stop condition 的**已授权方向**，但必须按阶段执行、在 `module-map.md` 登记后再动；不拆 `api`/`impl`、不提前创建未到阶段的模块。

## 域内组织结构

不同域按自身复杂度组织，不强求统一的 `ui/state/domain/data` 四层：

| 域 | 典型文件构成 | 说明 |
| --- | --- | --- |
| `playback` | `XxxService`（平台服务）+ `XxxConnection`（状态持有者）+ 纯函数 `object`（`QueueNavigator`、`MusicFormat`） | 状态类可与 Connection 同文件（现状），拆出单独文件需有第二使用方 |
| `library` | `XxxLibrary`（object，生成/读取素材）+ 数据模型（`DemoTrack`） | 只面向前置的素材需求，不依赖播放 |
| `ui` | `XxxScreen.kt`（Compose）+ 私有子 Composable（`@Composable private fun ...`） | 只读 state 类型 + 回调；可复用 Compose 组件出现第二调用方再抽 `ui/component/` |
| `pipeline`（M1 已存在） | `XxxExporter`（副作用编排）+ `XxxModels`（纯数据）+ `XxxUiState` / `XxxController`（状态机）+ 纯函数对象（`ExportNaming` / `ExportErrorMessages` / `ExportFormat`） | 与 UI 解耦：导出器不引 Compose；`@UnstableApi` 只在 `ImageSequenceExporter` |
| `image`（M2 已存在） | 解码策略（`ImageSourceDecoder`）+ 纯函数（`ImageGeometry`）+ 纯数据（`ImageEffects` / `CropRegion` / `Tint`）+ 效果链构建器（`EffectChainBuilder`） | 测试图生成放 `library/TestImageLibrary`（与 `ToneLibrary` 同域）；Media3 Effect 类型只在构建器内出现 |
| `timeline`（规划） | `Clip` / `Timeline`（data class）+ `TimelineReducer`（纯函数）+ `DraftStore`（JSON 读写） | 模型与持久化分离，reducer 可单测 |
| `audio`（规划） | `FadeAudioProcessor` 等 `AudioProcessor` 实现 + 纯函数参数/曲线计算 | 曲线计算纯函数可单测，`AudioProcessor` 本身真机验收 |
| `native/`（规划） | `cpp/common/`（`ImageBuffer`、格式转换、算法，不引 `jni.h`）+ `cpp/jni/`（注册与桥接） | 算法层与 JNI 层物理分开 |

## 可见性与 Public Surface

- 默认 `internal`：域内类型只在域内可见，无需暴露时一律 `internal`（`PlaybackUiState`、`MusicScreen` 等因跨包被 UI/根使用，故为 `public`，已登记）。
- 跨包 `public` 符号必须同时登记到 `module-map.md` 的 Public Surface Registry 与 `key-classes.md`。
- `ui/` 只依赖 `playback` 的**数据类**与**纯函数对象**，不依赖 `PlaybackConnection`（由 `MainActivity` 持有并转成回调传入）。
- `library/` 不依赖 `playback` / `ui`；`playback` 可依赖 `library`。
- 测试与被测类同包路径（`src/test/java/com/daydreaminger/mediaapp/<domain>/`），可访问 `internal`。

## 纯函数与副作用的边界

- **纯函数**（无 Android 框架类型、无 I/O、无全局可变状态）：`QueueNavigator`、`MusicFormat`、`ExportNaming`、`ExportErrorMessages`、`ExportFormat`、`ImageGeometry`、`ImageEffects`/`CropRegion`/`Tint`（纯数据 + `toNdc`），将来的 reducer、音频包络计算、`ImageBuffer` 布局计算。必须 JVM 单测。
- **副作用**（I/O、平台服务、Media3 对象、线程/协程）：`PlaybackService`、`PlaybackConnection`、`ExportController`、`ImageSequenceExporter`、`ImageSourceDecoder`、`EffectChainBuilder`、`ToneLibrary` / `TestImageLibrary`（写盘）、`ExportIntents`（FileProvider/Intent）、将来的 `DraftStore`、`*AudioProcessor`。用真机 / Android 测试或手工步骤验证。
- 一个文件只承担一类职责：不要在同一文件里既写纯函数又写 `MediaController` 调用（除非类本身就是状态持有者）。
- 状态持有者（Connection）不包含算法；算法放纯函数对象，状态持有者只做映射。

## 命名与映射

- 文件 = 顶层声明名（Kotlin 惯例，允许 `PlaybackUiState` 与 `PlaybackConnection` 同文件，但新增跨包类型优先独立文件）。
- 包名全小写、单数、业务语义：`playback` / `library` / `ui` / `pipeline` / `image` / `timeline` / `audio`。
- 测试文件：`{Class}Test.kt`；测试方法用反引号描述行为。
- 资源：`ic_*.xml`、`strings.xml`、`themes.xml`（单模块不拆资源模块）。

## 反模式（本项目内）

| 反模式 | 为什么不行 | 正确做法 |
| --- | --- | --- |
| 顶层 `util/` / `common/` 大杂烩 | 变成无主代码堆放区，职责不可追溯 | 放进所属媒体域；确需共享时按下沉规则单独确认 |
| `ui/` 直接 `import androidx.media3.*` | UI 与播放器实现强耦合，难测试、难替换 | 经 `PlaybackUiState` + 回调；需要什么就加到状态持有者 |
| Composable 里写业务规则（队列推进、时长换算） | 不可单测、不可复用 | 下沉到 `QueueNavigator` / `MusicFormat` 等纯函数 |
| 在 `PlaybackService` 里做状态拼装 / 生成素材 | Service 只应管 Session 生命周期与通知 | 状态归 Connection，素材归 `ToneLibrary` |
| `object` 持有可变全局状态（缓存、单例连接） | 测试污染、生命周期不可控 | `object` 只做无状态纯函数；有状态对象由调用方创建并释放 |
| 把 `MediaController` / `ExoPlayer` 传到 UI 或纯函数 | 泄漏平台类型、破坏纯函数可测性 | 只传不可变状态与回调 |
| 把手写 MediaCodec 对照代码塞进产品路径 | 两套实现相互牵连，回归风险高 | 对照实验放同域 lab 页 / 独立分支，结论写 `docs/notes/` |
| 提前抽 `:core:*` / `api`+`impl` | 单模块下只增加成本 | 等边界稳定、需要复用或独立构建再评估（YAGNI） |
| 往仓库塞测试素材（mp3/图片） | 体积、版权、来源不明 | 运行时生成（`ToneLibrary` 模式） |

## 新建文件决策树

1. 属于哪个媒体域？→ 放进对应顶层包（`playback` / `library` / `ui` / `pipeline` / `image` / `timeline` / `audio` …）。
2. 是纯逻辑还是副作用？→ 纯逻辑写成无 Android 类型的函数/对象，配 JVM 单测；副作用集中在 Service / Connection / Exporter。
3. 跨包被引用？→ 先考虑能否不暴露（`internal`）；必须暴露则登记到 Public Surface Registry + `key-classes.md`。
4. 是新顶层包？→ 先确认里程碑与 `module-map.md` 登记。
5. 会改动包依赖方向？→ 命中 stop condition，先上报。

## 自动化校验

当前：无 Konsist / ArchUnit / 自定义 lint；由 **人工 review + ktlint + detekt** 把关。
引入结构校验工具属新增依赖（stop condition）；**2026-12-27 规划（阶段 1 后引入 Konsist，见 §19）**，规则至少覆盖：`core:*` 不依赖 `feature:*` / `:app`；`feature:*` 互不依赖；`core:model` 无 `android.*` / `androidx.*` import；Media3 只出现在 `core:media` / `core:image` / `core:audio` / `feature:playback`；`lab:*` 不依赖 `core:media`；UI 不引 `androidx.media3.*`；测试与被测包同路径。

## AI 执行契约

- 改代码前读 `module-map.md` 与 `key-classes.md`，在计划里写出「文件路径 + 所在域 + 可见性 + 依赖方向 + 测试位置」。
- 不新建未登记的顶层包或模块；不把代码放到与其职责不符的域。
- 新增 / 变更 `public` 符号时同步更新 `module-map.md`、`key-classes.md` 与（若属接口/落盘/入口）`api-contracts.md`。
