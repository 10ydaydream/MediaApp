# 模块化与依赖解耦设计（2026-12-27）

> 状态：**设计定稿、尚未执行**（用户 2026-12-27 指示「基于学习路线划分模块解耦、拆分能力与基础库、结合 GitHub 最新第三方库调整路线」）。
> 本文是目标架构与迁移方案的详细设计；摘要与排期调整见 [`docs/practice-plan.md`](../practice-plan.md) **§19**。
> 事实基线：单模块 `:app`（AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / minSdk 23 / media3 1.11.1 / Compose BOM 2024.10.00 / Gradle 8.13），5 个主包 + debug-only `dev/`，49 个 JVM 单测，M0–M2 已完成。
> 第三方库信息均为 **2026-12-27 检索**，标注了「已核实」与「未核实」；引入前一律按 stop condition 走确认与登记（`project-rules.md`）。

---

## 1. 为什么现在拆、拆到什么程度

### 1.1 时机判断

- M0–M2 只有「播放」与「导出（含图像）」两块，单模块 `:app` 按媒体域分包（包即边界）已经够用——那时拆模块只会制造 Gradle 噪音（§4 旧结论仍成立）。
- M3 起要同时承载 **播放 / 编辑（时间线）/ 导出** 三条能力：编辑页要读时间线并触发导出、导出要消费时间线模型、播放要试听同一批素材。包级边界开始被跨能力调用穿过，**此时拆模块有事实依据**，不是提前预测。
- 结论：**包先行、模块随后**。先让包边界在 M2 的事实上稳定，再在 M3 用 Gradle 模块把边界物理化。

### 1.2 判定规则（什么才配一个模块）

每拆一个 Gradle 模块，至少满足一条，否则不拆（YAGNI）：

1. **≥2 个真实消费方**（真正共享：`core:model`、`core:image`、`core:media`、`core:designsystem`）；
2. **强制边界 / 依赖方向保护**（纯 JVM 模型禁止混入 Android；Media3 只出现在 `core:media` / `feature:playback`）；
3. **独立构建 / 测试 / 隔离**（`:lab:media` 的手写编解码对照不得进入产品依赖；`build-logic` 属于构建期 composite build）。

### 1.3 明确不做（本轮）

- **不拆 `api` / `impl`**：Now in Android 拆 `feature:x:api` 是为了多团队 / 多 App 复用与跨 feature 导航 key；本项目单团队单 App，feature 之间用回调 + 组合根，等出现第二个独立的消费者或独立发布需求再说。
- **不拆动态特性（dynamic feature）**、不做多 App 变体。
- **不上 Hilt / Metro / Koin**：模块数约 13 但装配关系是单层的（`:app` 构造依赖下传），手工组合根足够；触发条件见 §6。
- **不引入 MockK / Mockito**：测试替身用 fake 实现接口（NiA 做法），与「纯函数 + 状态持有者」结构兼容。

---

## 2. 目标模块图

```text
build-logic/                       构建约定（composite build，不打包进 APK）
├── settings.gradle.kts            独立 version catalog：from(files("../gradle/libs.versions.toml"))
└── convention/
    └── src/main/kotlin/
        ├── MediaAppAndroidApplicationPlugin.kt    mediaapp.android.application
        ├── MediaAppAndroidLibraryPlugin.kt        mediaapp.android.library
        ├── MediaAppAndroidLibraryComposePlugin.kt mediaapp.android.library.compose
        ├── MediaAppAndroidFeaturePlugin.kt        mediaapp.android.feature（compose + 通用测试依赖）
        ├── MediaAppJvmLibraryPlugin.kt            mediaapp.jvm.library（纯 Kotlin/JVM）
        └── 共享配置：compileSdk/minSdk/JVM 17/ktlint/detekt（规则文件仍只有一份）

:app                               装配层（唯一 application 模块）
  MainActivity · MediaAppNavHost（导航） · 组合根（构造 PlaybackConnection / ExportController /
  EditorStore） · AndroidManifest（FileProvider 声明留这里） · res/ · src/debug/.../dev 取证框架

:feature:playback                  播放能力：PlaybackService / PlaybackConnection / MusicScreen / QueueNavigator / MusicFormat
:feature:editor          （M3）    编辑能力：EditorStore（状态持有者）/ EditorScreen / 时间线列表 / 效果参数面板
:feature:export          （M3 中）  导出能力：ExportController / ExportPanel / ExportUiState / ExportIntents

:core:designsystem       （M3）    Compose 主题 MediaAppTheme / 色板 / 图标 / 通用组件（ExportStatusChip 等）
:core:model              （M3）    纯 Kotlin(JVM)：Clip / Timeline / ExportRequest / ExportOutcome / VideoInfo /
                                   ExportNaming / ExportErrorMessages / ExportFormat / TimelineReducer（无 android.*）
:core:image              （M3）    图像解码与效果链：ImageSourceDecoder / ImageGeometry / ImageEffects / EffectChainBuilder
:core:media              （M3）    导出引擎：ExportEngine（现 ImageSequenceExporter）/ ExportProbe；唯一的 Media3 Transformer 适配点
:core:sample             （M3）    运行时示例素材：ToneLibrary / TestImageLibrary（App 演示与测试共用）
:core:storage            （M3 末） 草稿 JSON 持久化 DraftStore + 目录契约（exports/ normalized/ drafts/）
:core:audio              （M4）    AudioProcessor（淡入淡出 / 混音）+ PCM / 采样参数模型
:core:testing            （M4）    共享测试支撑：FakeExporter / FakeClock / 测试 dispatcher / 断言辅助

:lab:media               （M5/N）  N 轨对照实验（手写 MediaCodec / MediaMuxer、GL 实验页），不参与产品依赖
benchmark                （M6）    Macrobenchmark（启动 / 滑动基线；导出基准仍走 ScenarioRunner 真机场景）
```

模块数：构建期 1 + `:app` 1 + `:core` 8 + `:feature` 3 + `:lab` 1 + `benchmark` 1 ≈ 15 个 Gradle 工程；**分阶段到达，不是一次铺开**（§5）。

---

## 3. 依赖方向与边界规则

```text
层级（只允许向下依赖，不允许反向或同层环）：

L5  :app
      ├── feature:playback
      ├── feature:editor
      └── feature:export
L4  :feature:*
      ├── core:designsystem / core:model / core:sample（按需）
      ├── core:media / core:image（导出、图像相关 feature 才依赖）
      ├── core:storage（editor 才依赖）
      └── media3（feature:playback 直接依赖 exoplayer / session；feature:export 只经 core:media）
L3  :core:media → core:image → core:model / core:designsystem（独立）
                   core:storage → core:model
                   core:audio   → core:model
                   core:sample  → core:sample / core:model（若需要）
L2  :core:designsystem · core:image · core:storage · core:audio · core:sample
L1  :core:testing → core:model（测试支撑只依赖下位）
L0  :core:model（纯 JVM，零 Android 依赖）
```

硬规则（目标：由 Konsist 架构测试自动挡，见 §7）：

| 规则 | 含义 |
| --- | --- |
| `core ↛ feature` / `feature ↛ app` | 基础库不得知道任何能力模块；能力模块不得知道装配层 |
| `feature:A ↛ feature:B` | 能力模块互不直接依赖；跨能力协作经 `core:model` 数据契约 + `:app` 组合根（回调） |
| `core:model` 无 `android.*` / `androidx.*` import | 纯 JVM 模块，所有纯数据与纯函数都在此并能被 JVM 单测直接覆盖 |
| Media3 类型只出现在 `core:media`、`core:image`（Effect 构建）、`core:audio`（AudioProcessor）、`feature:playback` | 其他模块（含 `core:designsystem`、`feature:editor`、`app`）不得 import `androidx.media3.*` |
| `lab:* ↛ core:media` | 对照实验只借用 `core:sample` / `core:model` 的素材与数据模型，不依赖产品导出引擎 |
| 模块内 `internal` 优先 | 跨模块可见的都是公开契约；`public` 符号仍须登记到 `module-map.md` Public Surface Registry |
| `api` 与 `implementation` 区分 | `core:model` 对下游用 `api` 暴露数据类；Media3 等实现依赖在 `core:media` 用 `implementation`，不向下游泄漏 |

`core:media` 对外契约（迁移时落地）：

```kotlin
// core:media
interface Exporter {                       // 便于 feature 层单测用 FakeExporter 替换
    suspend fun export(request: ExportRequest, onProgress: (Float) -> Unit): ExportOutcome
}
class Media3Exporter : Exporter { ... }    // 现 ImageSequenceExporter 改名并实现接口；@UnstableApi 集中在此
```

---

## 4. 现有代码 → 目标模块映射

| 现状（`com.daydreaminger.mediaapp.`） | 去向 | 迁移注意 |
| --- | --- | --- |
| `MainActivity.kt` | `:app` | 拆出导航与组合根后，Activity 只剩 `setContent { MediaAppTheme { MediaAppNavHost(...) } }` |
| `playback/*`（Service / Connection / QueueNavigator / MusicFormat） | `:feature:playback` | `PlaybackService` 的 manifest 声明随库模块合并（library manifest）；`FOREGROUND_SERVICE_MEDIA_PLAYBACK` 权限仍留在 `:app` |
| `ui/MusicScreen.kt` | `:feature:playback` | 导出卡片参数改为经 `:app` 传入的槽位/回调，或拆到 `feature:export` 的 `ExportPanel` 组合函数由 app 拼接 |
| `ui/ExportPanel.kt` | `:feature:export` | 只依赖 `core:designsystem` + `core:model` 的纯数据 |
| `library/ToneLibrary.kt`、`library/TestImageLibrary.kt` | `:core:sample` | 文件写盘仍走 `filesDir`，测试与演示共用；真实图库/相机输入接入后再迁出产品路径 |
| `image/*`（Geometry / SourceDecoder / ImageEffects / EffectChainBuilder） | `:core:image` | `androidx.media3.effect` 依赖只在此模块 `implementation` |
| `pipeline/ExportModels.kt` | 拆：纯数据 → `:core:model`；与 Media3 相关的 `ExportSummary` 读取字段保持纯数据 | `ExportClip` / `ExportRequest` / `ExportOutcome` / `VideoInfo` / `AudioInfo` 无 Android 类型，可整组迁入 `core:model` |
| `pipeline/ExportNaming / ExportErrorMessages / ExportFormat` | `:core:model` | 纯函数，现有 10 个单测随迁 |
| `pipeline/ImageSequenceExporter.kt` | `:core:media` → `Media3Exporter`（实现 `Exporter` 接口） | 改名 + 抽接口属公开 API 变更，迁移任务内同步 `api-contracts.md` / `key-classes.md` |
| `pipeline/ExportProbe.kt` | `:core:media` | 供 dev 场景与 M6 校验用；若最终只给取证用可再降为 `:app` debug |
| `pipeline/ExportUiState.kt`、`ExportController.kt` | `:feature:export` | `ExportController` 依赖 `Exporter` 接口（不依赖 `Media3Exporter` 具体类）→ 可注入 `FakeExporter` 做状态机单测 |
| `pipeline/ExportIntents.kt` | `:feature:export` | FileProvider 的 `<provider>` 声明留在 `:app` manifest；authority 用 `context.packageName + ".fileprovider"`，feature 不写死 applicationId |
| `app/src/debug/java/.../dev/*`（6 文件 + debug manifest） | `:app/src/debug` 保留 | 只读各 `core` 模块公开符号；不迁出，避免把取证框架带进产品模块 |
| 规划 `timeline/`（M3） | `Clip/Timeline/TimelineReducer` → `:core:model`；`DraftStore` → `:core:storage`；`EditorStore` + 界面 → `:feature:editor` | 模型与 UI 分属「纯 JVM 库」与「feature」两层，正好对应「模型可单测 / UI 只渲染」 |
| 规划 `audio/`（M4） | `:core:audio` | `FadeAudioProcessor` 等实现依赖 `media3-common` 的 `AudioProcessor` |
| 规划 `camera/` 或 `render/`（M5） | 候选：`feature:capture`（拍摄 UI）或并入 `feature:editor`；自定义 `GlEffect` → `core:media` | 待 M5 立项时定（见 §8 未决 #6） |
| 规划 `native/`（N1–N2） | `:lab:media`（或其内 `cpp/`，`externalNativeBuild`） | 只被 lab 页面加载；`.so` 不进 `:app` |
| 资源（`res/`） | 主题/图标/字符串按归属下沉到 `core:designsystem` 与各 feature；`AndroidManifest`、`file_paths.xml`、权限留在 `:app` | `android.nonTransitiveRClass=true` 已开启，资源名冲突在编译期即会暴露 |

---

## 5. 分阶段迁移（每阶段可单独提交、可回归）

> 原则：**先拆「没 UI、没 Android」的库**（验证成本最低）→ 再拆 feature → 最后做实验与基准模块。
> 每阶段验收一致：① `scripts/check.sh` 全模块绿；② 单测总数不降（迁移不删断言）；③ M1/M2 真机场景回归（`m1_export` / `m2_effects` 冒烟）；④ APK 可观察行为不变。

### 阶段 0 · 构建层解耦（M3 第 9 周前，0.5–1 天）

- 新建 `build-logic/`（`settings.gradle.kts` 里 `includeBuild("build-logic")`，`build-logic/settings.gradle.kts` 内 `from(files("../gradle/libs.versions.toml"))` 生成 `libs`）。
- 5 个约定插件：`mediaapp.android.application` / `.library` / `.library.compose` / `.feature` / `mediaapp.jvm.library`；共享配置含 compileSdk 36 / minSdk 23 / JVM 17 / ktlint / detekt。
- `:app/build.gradle.kts` 收敛为 `plugins { alias(libs.plugins.mediaapp.android.application) }` + `dependencies {}`；根 `build.gradle.kts` 只留 `apply false` 的插件声明。
- 写入规范：convention plugin 只用 `ApplicationExtension` / `LibraryExtension` 等稳定 API，不用 `BaseExtension`、`BaseVariant`、`kotlinOptions {}`（`kotlin { compilerOptions {} }`），为将来 AGP 9 迁移留路；不用 `subprojects {}` / `allprojects {}`（会破坏配置缓存与 Isolated Projects）。
- 验收：`org.gradle.configuration-cache=true` + `problems=fail` 仍生效；`bash scripts/check.sh` 通过；APK 大小与行为不变。
- 回滚：删除 `build-logic/` 与 settings 的一行即可回到阶段 0 之前。

### 阶段 1 · 基础库（M3 第 9 周，1–2 天）

按由里到外顺序：

1. `:core:model`（`mediaapp.jvm.library`，纯 Kotlin）：从 `pipeline/` 迁 `ExportModels` / `ExportNaming` / `ExportErrorMessages` / `ExportFormat` 及其单测；新建 `Clip` / `Timeline` / `TimelineReducer`（M3 一起写）。**这一步不动 UI**。
2. `:core:sample`：`ToneLibrary` / `TestImageLibrary`（+ `TestImageLibraryTest`）。
3. `:core:image`：`image/*`（+ `ImageGeometryTest`）。
4. `:core:media`：`ImageSequenceExporter` → `ImageSequenceExporter` / `Media3Exporter`（改名建议在阶段 2 一起做，避免两处改 API）；`ExportProbe`。
5. `:core:designsystem`：把 XML 主题 `Theme.MediaApp` 迁为 Compose `MediaAppTheme`（`core:designsystem` 内 `res/values` + `MediaAppTheme.kt`）；`ExportPanel` 里可复用的状态标签、按钮样式先留，出现第二消费方再下沉。
6. `:app` 依赖以上模块；删掉原包内已迁走的文件与对应空目录。

验收：`:app` 仍能跑通 M1/M2 场景；`:core:model` 的 `test` 与 `:core:image` 的 `testDebugUnitTest` 单测全绿；`:core:model` 中 `grep -r "android\."` 为空。

> 注意：`androidx.media3.transformer` / `effect` 只由 `core:media` / `core:image` 以 `implementation` 引入，`:app` 不再直接依赖它们（`dev/` 的 `TransmuxScenario` 需直连 Transformer，可让 `:app` 的 debug 依赖保留 `media3-transformer`，或给 `:core:media` 暴露一个 `TransmuxProbe` 封装 —— 阶段 1 落地时二选一并在 `module-map.md` 记决定）。

### 阶段 2 · 能力模块 + 导航（M3 第 10 周，2–3 天）

1. `:feature:playback`：`playback/*` + `MusicScreen`；manifest 里声明 `PlaybackService`（库 manifest 合并）。
2. `:feature:export`：`ExportController` / `ExportUiState` / `ExportPanel` / `ExportIntents`；`ExportController` 改为接收 `Exporter` 接口（构造注入）。
3. `:feature:editor`：M3 的编辑页与 `EditorStore`。
4. `:app`：`MainActivity` + `MediaAppNavHost` + 组合根 + `buildFeatures { compose = true }` 只用于把各 screen 组合起来。
5. **导航决策（2026-12-27 已确认）**：采用方案 A（不引新依赖）：
   - 方案 A（**已选**）：`:app` 内 `enum class Screen { Player, Editor, Export }` + `when` 切换（单 Activity 状态机）；
   - 方案 B（后续可选，需另立项）：`androidx.navigation3:navigation3-runtime` + `navigation3-ui`（稳定 1.2.x），`NavKey` 表示屏、`NavDisplay` 渲染；**前置**：Navigation 3 1.2 依赖 Compose 1.10+，本仓 Compose BOM 2024.10.00 需先升级到 2026 年稳定线（compose 1.12.x / material3 1.4.x）——属「升级依赖」stop condition。

### 阶段 3 · 音频 / 草稿 / 测试支撑（M4，1–2 天）

- `:core:audio`：`FadeAudioProcessor` 等 `AudioProcessor`（M4 内容一起写）。
- `:core:storage`：`DraftStore`（JSON 读写，目录契约 `filesDir/drafts/`），引入 `kotlinx-serialization`（版本对齐见 §6）。
- `:core:testing`：`FakeExporter`（立即完成/挂起/失败三种替身）+ `TestDispatcherRule` + 时钟抽象；把 `:core:model` / `:feature:export` 状态机单测迁过去用。
- 可选：Turbine（若手写 `take(n).toList()` 已够用就不引）。

### 阶段 4 · 对照实验与基准（M5–M6，按需）

- `:lab:media`：N 轨手写 MediaCodec / MediaMuxer 对照页 +（N1–N2）`cpp/` + `externalNativeBuild`；只 debug / 手动安装，不参与 `:app` 依赖。
- `benchmark`：Macrobenchmark（启动、页面切换）；导出耗时/内存基线继续用真机 `ScenarioRunner`（后台任务，benchmark 模块不覆盖）。
- Konsist 架构测试全量（放 `:app` 的 test 或独立 `arch-test` JVM 模块，规则见 §7）并接入 `check.sh`。

### 阶段时间线一览

| 阶段 | 周次（20 周双轨表） | 产出 | 可否裁剪 |
| --- | --- | --- | --- |
| 0 构建层 | 第 9 周 | `build-logic/**`、settings/根 build 收敛 | 不可（多模块前置） |
| 1 基础库 | 第 9 周 | `:core:model` / `:core:sample` / `:core:image` / `:core:media`（`core:designsystem` 可延后） | 不可（M3 依赖 `core:model`） |
| 2 能力模块 | 第 10 周 | `:feature:playback` / `:export` / `:editor` + 导航 | 不可（M3 多屏必需） |
| 3 音频 / 草稿 / 测试 | 第 13–14 周（M4） | `:core:audio` / `:core:storage` / `:core:testing` | `core:testing`、Turbine 可裁 |
| 4 实验 / 基准 / 架构测试 | 第 17–20 周（M5–M6） | `:lab:media`、`benchmark`、Konsist、Roborazzi 基线 | 可裁（面试加分项，非交付必需） |

> 裁剪规则：模块化是**可维护性投资**，不是 M3–M6 验收项。若某周功能验收（时间线导出正确 / 草稿恢复）与模块迁移冲突，**先保功能验收**，把迁移顺延到原本的缓冲周（第 12、16 周）；阶段 0/1/2 不允许半途停下（一半模块化的构建是最糟状态）。

---

## 6. 第三方库与工具选型（2026-12-27 核实）

> 口径：状态列区分「已用」「计划」「候选（需确认）」「评估后不选」。版本号均为检索所得，**引入时以 `gradle/libs.versions.toml` 登记为准**并重新核对。新增依赖仍属 stop condition。

| 候选 | 用途 / 为什么不自己写 | 版本与更新时间（已核实） | 许可证 | 引入时机 / 结论 | 风险与注意 |
| --- | --- | --- | --- | --- | --- |
| **build-logic 约定插件**（自写，非第三方库） | 多模块后统一 android/compose/ktlint/detekt 配置，模块脚本只剩依赖声明 | 无独立版本（随 AGP API） | 项目自有代码 | 阶段 0 必做；范式取自 [Now in Android](https://github.com/android/nowinandroid) `build-logic/convention` 与官方 [大型项目构建指南](https://developer.android.com/build/large-projects) | 只用 `ApplicationExtension` / `LibraryExtension`；不用 `subprojects{}`；配置缓存 `problems=fail` 必须继续通过 |
| **Navigation 3**（`androidx.navigation3:navigation3-runtime/ui`） | Compose-first 导航；`NavDisplay` + `NavKey` 状态驱动，比 Navigation 2 的 graph DSL 更贴合 UDF | 稳定 **1.2.2**（2026-11/12；1.0.0 稳定于 2025-11-19；1.2.0 于 2026-09-23） | Apache-2.0 | **候选（阶段 2，需确认）**；若不引则 `:app` 内 `enum + when` 切换 | 1.2 依赖 Compose 1.10+，本仓 BOM 2024.10.00 不满足 → 需伴随 Compose 工具链升级（1.3.0-alpha06 已把 compileSdk 降回 36，与本仓 compileSdk 36 对齐）；升级 Compose BOM 会牵动 Media3 兼容性，需单独验证 |
| **kotlinx-serialization**（`kotlinx-serialization-json` + 编译器插件） | 草稿 / 时间线 JSON 序列化，避免手写解析 | 最新 **1.13.0**（2026-11-11，基于 Kotlin 2.4.10）；1.12.0（2026-10-19）有破坏性异常行为、已在 1.13.0 回滚 | Apache-2.0 | **计划（阶段 3，`core:storage`）**；版本必须选与 Kotlin 2.2.0 metadata 兼容的旧代（不能直接用 1.13.0），引入时核对 Kotlin/JVM 兼容表 | 运行时库与 `org.jetbrains.kotlin.plugin.serialization`（= Kotlin 版本）必须同代；若先升级 Kotlin（2.2.0 → 2.2.10+）再引入更顺 |
| **kotlinx-coroutines-test** | `runTest` + 注入 `TestDispatcher`，让 `ExportController` / `EditorStore` 状态机可单测 | 与 `kotlinx-coroutines` 同版本：本仓 1.9.0（最新稳定 1.11.0，2026-05-08；1.12.0-rc01，2026-12-18） | Apache-2.0 | **计划（阶段 3）**：同 1.9.0 引入，避免顺手升协程 | 需把状态持有者的 `Dispatchers.Main/IO` 改成可注入参数（小重构，行为不变） |
| **Turbine**（`app.cash.turbine:turbine`） | `StateFlow` 状态序列断言（`IDLE → RUNNING → SUCCEEDED`） | 本轮**未核实版本** | Apache-2.0 | **可选（阶段 3）**；手写 `take(n).toList()` 够用就不引 | 引入时登记版本；只进 `testImplementation` |
| **Konsist**（`com.lemonappdev:konsist`） | 把「core ↛ feature、ui 不引 media3、model 无 android import」写成 JUnit 测试，进 `check.sh` 自动挡回归 | 本轮未核实直接版本（第三方规则库引用 0.17.3） | Apache-2.0（引入时复核） | **计划（阶段 1 之后）**，有了 2 个以上模块才有意义 | 扫描所有模块源码，测试耗时增加；规则先从 4–6 条硬规则开始，不追求全量覆盖 |
| **Roborazzi**（`io.github.takahirom.roborazzi:roborazzi` / `roborazzi-compose` + Robolectric） | JVM 上做 Compose 截图回归（`recordRoborImage` / `verifyRoborImage`），替掉「每次手点 UI 走查」 | **1.82.0**（2026-12-13）；1.56.0（2026-01-09）起兼容 AGP 9 | Apache-2.0 | **计划（阶段 2/3 之后）**：`ExportPanel` 五态、编辑页、design system 组件；NiA 采用 | 需 Robolectric 4.10+ 与 `@GraphicsMode(NATIVE)`、`testOptions.unitTests.isIncludeAndroidResources = true`；golden PNG 入库（与「仓库不塞二进制素材」规则的例外边界，见 §8 未决 #4）；1.82 的视频比对是实验特性，不用 |
| **Paparazzi** | 另一套 JVM 截图测试 | 未核实 | Apache-2.0 | **不选**：基于 layoutlib，不跑 Robolectric，无法覆盖本仓依赖的 Robolectric/系统模拟场景 | — |
| **Media3 运维模块**：`media3-test-utils` / `media3-test-utils-robolectric` / `media3-inspector` | 播放器测试工具；`inspector` 直读媒体文件轨道（可与自写 `ExportProbe` 对照） | 均属 Media3 1.11 起新增模块，随 media3 版本（本仓 1.11.1；稳定 1.11.2 于 2026-12-21） | Apache-2.0 | **可选（M6）**；坐标以 1.11.1 实际发布为准 | 以 1.11.1 检出坐标再引入；若 `ExportProbe` 已够用可不引 |
| **Media3 新模块（学习/评估）**：`media3-ui-compose` / `media3-ui-compose-material3` / `media3-effect-lottie` / `media3-muxer` | `Player` 可组合项、手势快进、`PlayerPool`；Lottie 叠层；音频封装工具 | 1.11 起（2026-08） | Apache-2.0 | **只登记为学习项，不引入**（除非 M5 预览页确需） | `ui-compose` 会与自写控制栏重叠；引入前先评估是否替代 `MusicScreen` 的手写控件 |
| **Macrobenchmark**（`androidx.benchmark`） | 启动 / 滑动 / 基线 profile 的官方基准框架（NiA `benchmarks` 模块） | 未核实具体版本 | Apache-2.0 | **可选（M6）** | 测不到后台导出；导出耗时仍用 `ScenarioRunner` 真机场景 |
| **DI：Hilt（KSP）/ Metro / Koin** | 跨模块装配与作用域管理 | Hilt 需 KSP（KSP 2.3.15 要求 Gradle 8.13+ 与 KGP 2.2.10+，本仓 Kotlin 2.2.0 不满足）；Metro 本轮**未核实** | Apache-2.0 | **评估后暂不选**：单层装配，`:app` 手工组合根足够。触发条件：① 出现全局作用域（全局导出队列 / 后台任务）② 跨模块装配重复 ≥3 处 ③ 模块数 > 15 | 若将来引入，优先 Metro（Kotlin-first、无 kapt）或 Hilt（KSP，资料多）；引入前需先升级 Kotlin/Gradle |
| **Mock 库（MockK / Mockito）** | 状态机单测替身 | — | — | **不选**：fake 实现 `Exporter` 等接口更可控（NiA 做法） | — |
| **detekt 2.x** | 静态分析 | 2.0.0-alpha.8（2026-12-11，预览） | Apache-2.0 | **暂不升**（现 1.23.8） | alpha 阶段不引入主线 |
| **ktlint** | 格式门禁 | 现 12.1.2 | Apache-2.0 | 保持；阶段 0 把配置搬进约定插件（规则 `.editorconfig` 不动） | 社区出现 `ktfmt` / 原生 ktlint 替代（`ktrs`）但非必要，不换 |

### 媒体依赖的升级评估（与模块化并行，但独立立项）

| 话题 | 现状 | 选项与影响 |
| --- | --- | --- |
| Media3 1.11.1 → 1.11.2（2026-12-21 stable patch） | 1.11.1 | 补丁升级风险低，但属「升级依赖」→ 需确认 + M1/M2 场景冒烟 |
| Media3 1.12（1.12.0-rc01，2026-11-25） | — | 1.12 在 Gradle 侧把 **minSdk 提到 24**；本仓 minSdk 23 → 升 1.12 必须先决定「minSdk 23 → 24（放弃 Android 6.0）」或锁在 1.11.x。另注意 1.12 前已废弃/移除 `Transformer.Listener.onTransformationCompleted/onTransformationError`、`setListener`、`setFlattenForSlowMotion`（本仓现用 `addListener` + `onCompleted`/`onError`，已在新 API 上） |
| Compose BOM 2024.10.00 → 2026 稳定（compose 1.12.1 / material3 1.4.0，2026-09） | BOM 2024.10.00 | 跨两年的大版本升级，与 Navigation 3 引入强相关；需单独验证（Compose 1.10+ 的 API 变化、Material3 1.4 的组件行为） |

---

## 7. 测试与门禁的多模块化

1. **单测跟着模块走**：纯 JVM 模块（`core:model`、`core:testing`、capstone 架构测试）用 `./gradlew :core:model:test`；Android 库模块用 `./gradlew :core:image:testDebugUnitTest`。`:app` 保留集成级单测（如有）。
2. **`scripts/check.sh` 聚合**：阶段 0 落地时改为「按模块类型分别跑」——JVM 模块 `test`，Android 模块 `testDebugUnitTest`（不要用 Android 模块的 `test`，它会同时跑 debug/release 变体造成双倍耗时），再统一 `ktlintCheck` / `detekt` / `assembleDebug`。聚合写法（根项目自定义 `verifyAll` 任务或脚本内枚举）在阶段 0 确定并写入 `module-map.md` 构建命令一节。当前 49 例的分布（playback 16 / image 11 / library 4 / pipeline 18）随迁移变成 `feature:playback` 16、`core:image` 11、`core:sample` 4、`core:model` 18（预期，迁移后核对）。
3. **测试替身优先于 mock**：`:core:testing` 提供 `FakeExporter`（三种行为：立即成功 / 挂起直到取消 / 失败码 2005）、`TestDispatcherRule`；`feature` 层状态机单测用它们，不启真 `Transformer`（真机场景仍由 `:app/src/debug` 的 `ScenarioActivity` 覆盖）。
4. **Konsist 架构规则**（阶段 1 后，4–6 条起步）：
   - `core:*` 不得依赖 `feature:*` / `:app`；
   - `feature:*` 之间不得互相依赖；
   - `core:model` 不得出现 `android.*` / `androidx.*` import；
   - `core:designsystem` 与 `feature:editor` 不得出现 `androidx.media3.*` import；
   - `lab:*` 不得依赖 `core:media`；
   - 测试类与被测类同包。
5. **Roborazzi 截图测试**（可选，阶段 2/3 后）：`ExportPanel` 五态（idle / running 63% / succeeded / failed / cancelled）+ 编辑页空/有素材两态 + `MediaAppTheme` 色板页；golden 存 `src/test/resources/roborazzi/`；仅关键屏，不做全量截图。
6. **门禁不降级**：多模块后 detekt 规则文件仍只有 `config/detekt/detekt.yml` 一份（约定插件统一 `config.setFrom(rootProject.files(...))`），`maxIssues = 0` 不变；ktlint 的 `.editorconfig` 不变。

---

## 8. 风险与未决项（**2026-12-27 用户已确认 #1（导航）/ #4（Roborazzi 例外）；#5（改名 + 抽接口）同意在阶段 2 执行**；其余落地时决定）

| # | 事项 | 影响 | 结论 / 建议 |
| --- | --- | --- | --- |
| 1 | 是否引入 Navigation 3 + 同步升级 Compose 工具链（BOM 2024.10.00 → 2026 稳定线） | 阶段 2 导航方案 A/B；Compose 大版本升级风险 | **已确认：方案 A**——`enum + when`，不引依赖；Navigation 3 仅在后续需要时另立项，且先做 Compose 升级评估 |
| 2 | `kotlinx-serialization` 版本与 Kotlin 2.2.0 对齐 | `core:storage` 引入时间 | 选与 2.2.0 metadata 兼容的旧代版本；或先做 Kotlin 2.2.0 → 2.2.10+ 小升级（同时满足 KSP 最低要求）。待阶段 3 定 |
| 3 | Media3 1.12 的 minSdk 24：是否放弃 API 23 | 下次 Media3 大版本升级 | 暂锁 1.11.x；到 1.12 stable 再决策（需产品侧确认是否保留 Android 6.0） |
| 4 | Roborazzi golden PNG 入库的例外边界 | 仓库「不塞二进制素材」规则的适用范围 | **已确认接受例外**：仅测试断言基线 PNG 可入库，限定关键屏（< 10 张）；媒体素材仍运行时生成 |
| 5 | `ImageSequenceExporter` 改名 `Media3Exporter` + 抽 `Exporter` 接口 | 公开 API 变更 | **已确认：阶段 2 执行**；`ExportController` 改构造注入 `Exporter`；同步 `api-contracts.md` / `key-classes.md` |
| 6 | M5「相机 / 自定义渲染」的模块归属 | 是否新增 `feature:capture` | 到 M5 立项再定；默认先并入 `feature:editor`，自定义 `GlEffect` 放 `core:media` |
| 7 | `:core:sample` 的长期定位 | 真实图库 / 相机输入接入后素材生成是否仍属产品路径 | 真实素材入口落地后，`:core:sample` 降为 debug / 测试专用（或并入 `core:testing`） |
| 8 | `dev/` 取证框架中 `TransmuxScenario` 直连 `media3-transformer` | `:app` 是否保留 media3 编译依赖 | 二选一：`:app` debug 依赖保留 `media3-transformer`（简单），或 `core:media` 暴露 `TransmuxProbe`（干净但多一层封装）；阶段 1 落地时定 |

---

## 9. 参考来源（2026-12-27 检索）

- **Now in Android**（`android/nowinandroid`，Apache-2.0）：`docs/ModularizationLearningJourney.md`（`app` / `feature:*:api+impl` / `core:*` 分层、`core:testing`、无 mock 库）、`build-logic/convention`（composite build + 约定插件）、`benchmarks`（Macrobenchmark + baseline profile）、Roborazzi 截图测试、`gradle/libs.versions.toml`。
- **Android Developers · 大型项目构建指南**（<https://developer.android.com/build/large-projects>）：`build-logic` 约定插件、BasePlugin 抽取、避免 `allprojects/subprojects`（Isolated Projects）、配置缓存。
- **Android Developers · Android build 结构**（<https://developer.android.com/build/android-build-structure>）：子项目、版本目录、settings 的职责。
- **Media3 版本**：1.11.0（2026-08-05）→ 1.11.1（2026-09-10）→ 1.11.2（2026-12-21）；1.12.0-alpha02（2026-10-26）→ beta01（2026-11-11）→ rc01（2026-11-25）；1.11 新增 `media3-ui-compose(-material3)` / `media3-inspector(-frame)` / `media3-effect-lottie` / `media3-muxer` / `media3-test-utils(-robolectric)` 等模块；1.12 将 Gradle minSdk 提至 24。
- **Navigation 3 发布页**（<https://developer.android.com/jetpack/androidx/releases/navigation3>）：1.0.0 稳定（2025-11-19）、1.2.0 稳定（2026-09-23）、1.2.2（2026-11/12）、1.3.0-alpha07（2026-12-16）。
- **Roborazzi**（<https://github.com/takahirom/roborazzi>）：1.82.0（2026-12-13）；1.56.0（2026-01-09）起兼容 AGP 9；`roborazzi-compose`、`@GraphicsMode(NATIVE)`；1.82 实验性视频比对。
- **kotlinx.serialization**：1.13.0（2026-11-11，基于 Kotlin 2.4.10）、1.12.0（2026-10-19，异常行为破坏性变更已回滚）。
- **kotlinx.coroutines**：1.11.0（2026-05-08）、1.12.0-rc01（2026-12-18）。
- **Konsist**：第三方规则库 `konsist-rules` 引用 Konsist 0.17.3（2026 年仓库活跃）。
- **未核实项**（引入前必须再查）：Turbine 版本、Konsist 直接版本与许可证、Metro DI、Macrobenchmark 版本、Paparazzi 版本。
