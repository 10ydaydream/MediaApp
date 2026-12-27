# Project Rules - MediaApp 项目特有规则层

本文件是 MediaApp 的项目规则真源，与内核规则（`.ai/rules/common-rules.md`）叠加生效。
`<出处>` 标注的是仓库内可以核对的位置；事实变化时同步更新本文件并改 `last_verified`。
接入日期 2026-12-27（源自 AIWorkflow `.ai/`，画像 `stacks: [android]`、`tools: [workbuddy]`）。

## Project Facts

- Project name: `MediaApp` <!-- 出处: settings.gradle.kts; app/src/main/res/values/strings.xml app_name -->
- Main package namespace: `com.daydreaminger.mediaapp`（`namespace` 与 `applicationId` 相同） <!-- 出处: app/build.gradle.kts namespace / defaultConfig -->
- Product type: Android 音视频练手作品——**图像处理 + 音频 → 视频**（M0 音频基线已完成；M1 起做图片/视频/音频合成导出 MP4）；面向音视频 / 影像方向求职的作品集项目 <!-- 出处: docs/practice-plan.md §1、§2 -->
- Min SDK / Target SDK: minSdk `23` / compileSdk 与 targetSdk `36` <!-- 出处: gradle/libs.versions.toml; app/build.gradle.kts -->
- UI stack: Jetpack Compose（Material 3，Compose BOM `2024.10.00`），单 Activity（`MainActivity`） <!-- 出处: gradle/libs.versions.toml; app/src/main/java/com/daydreaminger/mediaapp/MainActivity.kt -->
- Architecture style: `detected:MVVM`（2026-12-27 运行 `python .ai/scripts/detect_arch.py .`：MVVM 信号 4 个 StateFlow，MVI 信号 0；M0 形态是「状态持有者 + StateFlow + Composable 渲染 state」）。M3 时间线若采用 Intent/Reducer 契约，须先与用户确认后再改本字段。
- Dependency injection: 无 DI 框架。应用内对象在 `MainActivity` 用 `remember { PlaybackConnection(context) }` 创建并随 composition 释放；不擅自引入 Hilt / Koin。 <!-- 出处: MainActivity.kt -->
- Network stack: 无（离线工程，**不引入网络库**） <!-- 出处: gradle/libs.versions.toml 无网络依赖 -->
- Database / storage: 仅应用私有目录文件——`filesDir/demo-audio/*.wav`（`ToneLibrary`）；`filesDir/test-images/*.png`（`TestImageLibrary`）；`filesDir/exports/media-export-<ts>.mp4` + `filesDir/normalized/*.png`（M1/M2 导出产物与归一化中间图）；`filesDir/reports/<scenario>.txt`（仅 debug 取证）。对外分享只经 `FileProvider`（`${applicationId}.fileprovider`，`res/xml/file_paths.xml` 仅暴露 `exports/`）。无 Room / DataStore / 网络存储。
- Image loading: 无第三方图片库。`image/ImageSourceDecoder`：API 28+ `ImageDecoder`（`ALLOCATOR_SOFTWARE` + `setTargetSize`）/ API 23–27 `BitmapFactory` + `inSampleSize`；`image/ImageGeometry` 纯函数（`fitWithin` / `sampleSizeFor` / `exifRotationDegrees`）；M2 已落地（EXIF 镜像未处理、低版本分支未真机验证）。 <!-- 出处: docs/evidence/m2.md; image/ -->
- Analytics / logging facade: 无。用 `android.util.Log`；不引入埋点 SDK。
- Design system package or module: 无独立设计系统模块；`ui/` 内直接用 Material 3，主题为 `Theme.MediaApp`。 <!-- 出处: app/src/main/res/values/themes.xml; AndroidManifest.xml android:theme -->
- Feature flag provider: 无。
- Verification commands:
  - Unit tests: `./gradlew :app:testDebugUnitTest`（当前 49 例：`QueueNavigatorTest` 10 + `MusicFormatTest` 6 + `ImageGeometryTest` 11 + `TestImageLibraryTest` 4 + `ExportModelsTest` 8 + `ExportNamingTest` 4 + `ExportErrorMessagesTest` 2 + `ExportFormatTest` 4，全为 JVM 单测）
  - Android tests: 未接入 instrumentation 测试（无 `androidTest`）；真机验收按 `docs/m0-acceptance-checklist.md` 勾选；M1/M2 真机验证按 `docs/evidence/m1.md` §1 / `docs/evidence/m2.md`（debug-only `ScenarioActivity --es scenario <name>`，每场景前 `am force-stop`，设备需解锁亮屏）
  - Lint: `./gradlew :app:ktlintCheck` + `./gradlew :app:detekt`
  - Assemble: `./gradlew :app:assembleDebug`；release 为 `./gradlew :app:assembleRelease`（M6 起启用 R8）
  - 一键门禁: `bash scripts/check.sh`（`--release` 追加 `assembleRelease`）；CI 同口径见 `.github/workflows/ci.yml`
- Plan / evidence docs: 计划唯一真源 `docs/practice-plan.md`；验收证据 `docs/evidence/<里程碑>.md`；实验与限制 `docs/notes/`。 <!-- 出处: docs/practice-plan.md §8、§15 -->
- last_verified: `2026-12-27`（M1 正式 + M2 收尾后核对；事实变化时同步本文件并更新此日期） <!-- 出处: 本文件；.ai/project/references/module-map.md; .ai/project/project-profile.yml -->

## Baseline Module Boundary Policy

当前只有 **`:app` 一个 Gradle 模块**（`settings.gradle.kts` 仅 `include(":app")`），没有 `:core:*` / `:feature:*` / `:libs:*`。
包（package）是当前的模块替身边界；**2026-12-27 用户已明确指示按 [`docs/practice-plan.md`](../../../docs/practice-plan.md) §19 做模块解耦**：目标为 `build-logic` 约定插件 + `:core:*` 基础库 + `:feature:*` 能力模块 + `:app` 装配层（逐阶段：0 构建层 → 1 基础库 → 2 feature + 导航 → 3 audio/storage/testing → 4 lab/benchmark，详见 `module-map.md` 目标模块表与 `docs/notes/architecture-modularization.md`）。**方向已授权，但每个阶段开始前仍须在任务内说明方案并登记 `module-map.md`**；未到阶段的模块不得提前创建或提前 import。不拆 `feature:x:api` / `impl`、不拆动态特性、不引 Hilt / Koin / Metro（触发条件见 §19）。

包归属基线：

- `com.daydreaminger.mediaapp`（根）：`MainActivity`——应用入口、主题包裹、通知权限引导、`PlaybackConnection` 与 `ExportController` 生命周期、「打开成片」。
- `...playback`：播放侧状态与平台服务（`PlaybackService`、`PlaybackConnection`、`QueueNavigator`、`MusicFormat`）。
- `...library`：本地素材生成与模型（`ToneLibrary`、`DemoTrack`、`TestImageLibrary`、`TestImageSpec`、`TestImage`）。
- `...ui`：Compose 画面与组件（`MusicScreen`、`ExportPanel`）。
- `...pipeline`（**M1 正式 + M2 已完成**）：导出编排——`ExportModels`（`ExportClip`/`ExportRequest`/`ExportSummary`/`ExportOutcome`/`VideoInfo`/`AudioInfo`）、`ExportNaming`、`ExportErrorMessages`、`ExportFormat`、`ExportProbe`、`ImageSequenceExporter`、`ExportUiState`（+`ExportStatus`/`ExportOutput`）、`ExportController`、`ExportIntents`。
- `...image`（**M2 已存在**）：`ImageGeometry`、`ImageSourceDecoder`、`ImageEffects`（+`CropRegion`/`Tint`）、`EffectChainBuilder`。
- `...dev`（**仅 `app/src/debug/java`，release 不含**）：`ScenarioActivity` / `ScenarioRunner` / `ScenarioSupport` / `ExportScenarios` / `EffectScenarios` / `TransmuxScenario` 真机取证框架；`app/src/debug/AndroidManifest.xml` 注册 `ScenarioActivity` 并为 `MainActivity` 加 `showWhenLocked`/`turnScreenOn`（仅 debug）。
- 规划中（M3–M6 与 N 轨道）：`timeline/`（M3）、`audio/`（M4）、`camera/` 或 `render/`（M5）、`native/`（C++/JNI/CMake，N1–N2 起）。

通用默认规则（在单模块内同样成立）：

- UI 只渲染不可变 state 并发出事件回调，不承载业务规则。
- 纯函数（队列导航、时间/进度格式化、时间线 reducer、参数模型）不依赖 Android 框架，必须可在 JVM 单测。
- 副作用集中在一处：平台服务（`PlaybackService`）、状态持有者（`PlaybackConnection` / `ExportController`）、导出编排（`pipeline/ImageSequenceExporter`，`@UnstableApi` 只出现在 `pipeline/` 与 `image/EffectChainBuilder`）。
- 不新增 layer-first 顶层目录（不建 `util/`、`manager/`、`model/` 这类大杂烩包名；按媒体域分包）。
- 跨包复用前先评估：只有出现第二个真实调用方才抽出共享组件；否则留在原包并保持 `internal`。

## Architecture Style (MVI / MVVM)

- 落档值：`detected:MVVM`（检测命令与证据见 Project Facts）。据此生成代码时使用 **MVVM + UDF** 契约：状态持有者暴露 `StateFlow<XxxUiState>`，UI `collectAsState` 渲染，事件用回调 / lambda 上抛。
- 单模块内的 UDF 约定：`PlaybackUiState` 是**不可变 data class**，所有状态变更经 `MutableStateFlow.update`；UI 不持有可变的领域状态。 <!-- 出处: playback/PlaybackConnection.kt PlaybackUiState / _state -->
- 极致单一职责：
  - 纯函数对象只放无状态计算（`QueueNavigator`、`MusicFormat`）。
  - `PlaybackConnection` 只做「连接 MediaController + 把播放器事件映射成 StateFlow + 定时刷新位置」，不写队列规则（委托 `QueueNavigator`）。
  - `PlaybackService` 只做 Session 生命周期与通知 / 前台行为，不做 UI 状态拼装。
- **切换需确认（stop condition）**：已落档范式不得在未与用户确认时切换；M3 时间线若需要 Intent / Reducer 契约，先确认再落档。

## Package Structure Overlay

分包策略为按媒体域分包（Package By Feature 的单模块变体）；骨架与反模式见 `.ai/project/references/package-structure.md`。

- Packaging strategy: `Package By Feature`（顶层按媒体域：`playback/`、`library/`、`ui/`、`pipeline/`、`image/` 已存在；规划 `timeline/`、`audio/`、`camera|render/`、`native/`；取证 `app/src/debug/.../dev/` 仅 debug）；**不可改为 layer-first**
- Modularization stage: `single-module PBF`（仅 `:app`）；**规划中（2026-12-27）**：`build-logic` + `:core:*` + `:feature:*` 分阶段迁移（§19，阶段 0–4；当前尚未创建任何新模块）
- Feature root path pattern: `app/src/main/java/com/daydreaminger/mediaapp/<domain>/`（模块化后改为 `<module>/src/main/kotlin/com/daydreaminger/mediaapp/<domain>/`，以阶段落地为准）
- Feature api module pattern: 未拆模块、未拆 `api`/`impl`（规划决定：不拆，见 §19）；跨包只暴露必要 `public` 符号并登记到 `key-classes.md`
- Core module list: 当前无（没有 `:core:*`）；规划：`:core:model`（纯 JVM）/ `:core:sample` / `:core:image` / `:core:media` / `:core:designsystem` / `:core:storage` / `:core:audio` / `:core:testing`（阶段表见 `module-map.md`）
- Existing features: `playback`（M0 播放）、`library`（示例音轨 + 测试图生成）、`ui`（播放界面 + 导出卡片）、`pipeline`（M1/M2 导出编排）、`image`（M2 解码 + 效果链）；取证 `app/src/debug/java/com/daydreaminger/mediaapp/dev/`（仅 debug）；测试在 `app/src/test/java/com/daydreaminger/mediaapp/{playback,pipeline,image,library}/`
- Cross-feature communication mechanism: 同进程直接调用 + `StateFlow` 下发状态、回调上抛事件；不使用事件总线 / 路由库
- Route registry entry: 无导航库、无路由表；单 Activity，页面切换由 Compose 状态决定（M3 起如需导航，先确认）
- Feature DI binding location: 无 DI；`MainActivity` 内 `remember { PlaybackConnection(context) }`
- Resource prefix policy: 未启用 `resourcePrefix`；资源极少（`drawable/ic_music_note.xml`、`values/strings.xml`、`values/themes.xml`），新增资源沿用 `ic_` 前缀与现有命名
- Package boundary enforcement: 人工 review + ktlint / detekt 门禁（未接入 Konsist / ArchUnit；引入前先确认）

项目特化硬规则：

- 新代码必须落在某个媒体域包内；新增顶层包（如 `pipeline/`）前确认该里程碑在 `docs/practice-plan.md` 中已有定义。
- `ui/` 不得直接引用 `androidx.media3.*` 类型（`PlaybackUiState` 已把状态与 Media3 解耦）；新增 UI 状态字段进 `PlaybackUiState`，而不是在 Composable 里读播放器。
- `library/`（素材生成）与 `playback/`（播放）互不反向依赖：`PlaybackConnection` 可用 `ToneLibrary` 生成素材，`ToneLibrary` 不得引用播放类型。
- 纯函数与副作用分文件：`*Format` / `*Navigator` / reducer 归纯函数；`*Connection` / `*Service` / `*Exporter` 归副作用。
- 规划中的 `native/` 组件（N1–N2）按 `native/common`（C++ 核心）、`native/jni`（JNI 桥）划分；JNI 桥不写算法，算法层不引 `jni.h`。引入 CMake / NDK 前须先经用户确认。

## Naming Defaults

以项目现状为准（不要另起一套）：

- 屏幕：`ui/{Name}Screen.kt`，`@Composable fun {Name}Screen(...)`（如 `MusicScreen`）
- 连接 / 状态持有者：`{Domain}Connection`（如 `PlaybackConnection`），状态类 `{Domain}UiState`
- 平台服务：`{Domain}Service`（如 `PlaybackService`，`MediaSessionService` 子类）
- 纯函数工具对象：`{Domain}Navigator` / `{Domain}Format`（`object` + 无状态函数）
- 素材 / 库：`{Name}Library`（如 `ToneLibrary`）与模型 `DemoTrack`
- 测试：与生产类同名 + `Test` 后缀，位于 `app/src/test/java/com/daydreaminger/mediaapp/<domain>/`；测试方法用反引号描述行为（`` fun `next wraps to the first item when repeat is all`() ``）
- 导出器命名（2026-12-27 M1 正式已定）：`pipeline/` 下 `ImageSequenceExporter`（导出器）+ `ExportModels`（`ExportClip` / `ExportRequest` / `ExportSummary` / `ExportOutcome` / `VideoInfo` / `AudioInfo`）+ `ExportController`（状态机）+ `ExportUiState`（+`ExportStatus` / `ExportOutput`）+ `ExportIntents` + 纯函数对象 `ExportNaming` / `ExportErrorMessages` / `ExportFormat` + 验证工具 `ExportProbe`；M2 的 `image/` 为 `ImageGeometry` / `ImageSourceDecoder` / `ImageEffects`（+`CropRegion` / `Tint`）/ `EffectChainBuilder`。spike 的 `StillFrameSpec` / `SpikeRunner` 已删除（历史见 `docs/notes/m1-transformer-spike.md`）；再改这些公开符号名属 stop condition。
- 里程碑版本：`versionName` 形如 `0.1.0-m0`；M1 起按需 `v0.2.0-m1`
- 提交信息：Conventional Commits，`type(scope): subject`（`feat / fix / docs / refactor / perf / test / chore / ci / build`）

## Resource Policy

- 用户可见文案集中 `app/src/main/res/values/strings.xml`（当前仅 `app_name`）；不要在 Composable 里散落硬编码业务文案（示例音轨标题由 `ToneLibrary` 生成，属数据不属文案）。
- 不往仓库塞二进制素材：示例音频（WAV）与测试图片都在运行时生成（`ToneLibrary` 模式，M1 的 4 张测试图同理）。
- 复用已有资源，不重复创建等价的 string / color / icon。
- Compose 预览与示例数据不得依赖真实账号、私有文件或设备专有服务。
- 新增资源名前确认是否与现有命名冲突；`strings.xml` 保持单一文件（单模块无必要拆分）。

## Dependency Policy

- 依赖版本**只能改 `gradle/libs.versions.toml`**，不要在 `build.gradle.kts` 写死版本字符串；不擅自升级 AGP 8.11.1 / Kotlin 2.2.0 / Media3 1.11.x。
- 新增第三方库必须记录：版本、Android 支持范围、ABI、维护状态、许可证、选择理由，并写入 `docs/practice-plan.md` §4 的依赖说明表。
- 已加入（2026-12-27 M1 spike，经用户确认）：`androidx.media3:media3-transformer:1.11.1`（Apache-2.0、ABI 无关、仅 `version.ref = "media3"` 一行）。
- 已显式声明（2026-12-27 M2，按默认推荐方案执行，用户跳过确认）：`androidx.media3:media3-effect:1.11.1`（同 `version.ref = "media3"`；此前仅随 transformer 传递引入，显式声明后 `image/EffectChainBuilder` 直接依赖 `Crop` / `RgbFilter` / `RgbAdjustment` / `Presentation` / `OverlayEffect` / `BitmapOverlay` / `ScaleAndRotateTransformation`）。M6 前不引入 FFmpeg / OpenCV / libyuv（属 N 轨道或 §7 选修，引入前单独确认并做许可证审查）。
- 不引入 Toolkit 的 convention 插件或源码复制；需要 Toolkit 门面能力时按 AndroidToolkit ADR_002 通过 JitPack tag 引入（当前 M0 无此依赖）。**2026-12-27 起多模块构建用自写 `build-logic` 约定插件**（§19 阶段 0，非 Toolkit 插件）。
- 新增质量工具（Konsist / ArchUnit 等）同样按「新增依赖」处理。**规划但尚未引入**（状态见 `docs/practice-plan.md` §4 说明表）：Navigation 3（候选，需确认）、kotlinx-serialization（阶段 3，版本须与 Kotlin 2.2.0 兼容）、kotlinx-coroutines-test（阶段 3）、Konsist（阶段 1 后）、Roborazzi + Robolectric（阶段 2/3 后）、Turbine（可选）、media3-test-utils / inspector（可选）、Macrobenchmark（可选）。引入前仍须用户确认并按「新增依赖」登记（版本 / ABI / 许可证 / 理由 / 2026-12-27 核实结论见 `docs/notes/architecture-modularization.md` §6）。

## Verification Policy

1. 纯逻辑（`QueueNavigator`、`MusicFormat`、将来的时间线 reducer、参数校验）：必须补 JVM 单测，覆盖正常 / 边界 / 非法输入 / 重复调用。
2. 状态变化（`PlaybackConnection` / `PlaybackUiState`）：优先补状态映射的纯函数或状态机测试；无法单测的部分在结论里说明真机验证步骤。
3. Compose 行为：Compose UI 测试尚未接入，用真机 / 模拟器手工验证并在交付说明里给步骤；不得声称已自动化验证。
4. 媒体相关行为（通知、前台服务、后台播放、导出文件可播放、音画同步）：必须真机验证，按 `docs/m0-acceptance-checklist.md` / `docs/evidence/` 记录。
5. 构建脚本 / 依赖变更：跑 `bash scripts/check.sh`（涉及 release 时加 `--release`）并在结论中贴结果。
6. **性能结论只能来自真机同设备 / 同素材 / 同口径对比**；模拟器结果只能作趋势参考，不得当结论。
7. 没有设备时：明确写「未真机验证 + 剩余风险」，不得把「单测绿」当作里程碑验收通过。

门禁命令（提交前）：

```bash
bash scripts/check.sh            # assembleDebug + testDebugUnitTest + ktlintCheck + detekt
bash scripts/check.sh --release  # 追加 assembleRelease（M6 起）
```

## Project-Specific Hard Constraints

**Stop conditions（命中必须以书面方案上报用户，不得自行决定）**：

1. 新增或升级第三方依赖、新增 Gradle 插件。
2. 引入 NDK / CMake / `.so` / 新 ABI，或改动 `externalNativeBuild`（N1–N2 阶段）。
3. 新增 Gradle 模块、拆分 `api` / `impl`、跨包大迁移。（**例外**：§19 已授权阶段的模块拆分，见 Baseline Module Boundary Policy——按阶段执行并登记即可；阶段外的新模块、拆 `api`/`impl`、非 §19 范围的跨包大迁移仍属 stop condition）
4. 新增 Android 权限，或把读写位置从应用私有目录（`filesDir`）改为公共存储 / MediaStore / 相册写回。
5. 修改公开 API 签名：`PlaybackConnection`（含 `PlaybackUiState` 字段语义）、`PlaybackService`、`ToneLibrary.ensureDemoTracks`、`QueueNavigator`、`MusicFormat`、`TestImageLibrary`、`ExportController`（含 `ExportUiState` / `ExportStatus` / `ExportOutput` 字段语义）、`ImageSequenceExporter.export`（阶段 2 计划改名 `Media3Exporter` 并实现 `Exporter` 接口，已确认）、`ExportModels`（`ExportClip`/`ExportRequest`/`ExportOutcome`）、`ImageEffects`（含 `CropRegion`/`Tint`）。
6. 切换架构范式（`detected:MVVM` ↔ MVI）或引入 ViewModel / DI / 导航库。
7. 引入 FFmpeg / OpenCV / libyuv / Oboe 等原生依赖（许可证 + ABI 审查）。
8. 发布动作：改 `versionName` / `versionCode`、打 tag、启用 R8 / `minifyEnabled`、改签名配置。

**图像与相机（M2 / M5 / N3 起适用）**：

- 图像代码必须明确：`PixelFormat`、宽、高、`rowStride`、`pixelStride`、buffer capacity。
- 不得假定 YUV plane 紧密排列；plane offset 与裁剪区域按 stride 计算。
- `ImageProxy` 关闭后不得再使用其底层 `ByteBuffer`；`ImageReader` 图像同样要及时 close。
- 避免无意义的 YUV→RGB→YUV 往返；能 GPU 做的不要先转 CPU。
- 大图解码必须给采样 / 目标尺寸上限（`inSampleSize` / 目标分辨率），并记录峰值内存。
- 旋转 / 镜像 / 前后摄坐标变换必须有单测或对照用例。

**Native / JNI（N1–N2 起适用）**：

- Native 代码必须说明每块内存的所有权与释放位置（RAII / 智能指针优先，禁止无主 `new`）。
- JNI 方法必须说明：调用线程、引用类型（Local / Global / Weak）与释放点、异常检查（`ExceptionCheck`）。
- 线程 attach / detach 必须成对；不得把 `JNIEnv*` 跨线程缓存。
- `DirectByteBuffer` / `GetDirectBufferAddress` 需注明有效期与容量；回调回 Kotlin 时注意局部引用表上限。
- Native Crash 需给出可复现最小输入 + tombstone / 堆栈；不接受「猜测式修复」。

**音视频与时间戳（M1 / M4 / M6 / N4–N5 起适用）**：

- 媒体代码必须明确：时间戳单位（微秒）、TimeBase、PTS / DTS、EOS 处理、轨道写入顺序。
- MediaCodec 必须遵循状态机（configure → start → 输入/输出 → EOS → stop → release），说明输入/输出 Buffer 归属与释放，处理格式变化通知。
- `MediaExtractor` / `MediaMuxer` / `MediaCodec` 的异常路径与取消 / 重试必须成对清理资源。
- 实时链路（CameraX 帧、音频采集）必须说明生产者 / 消费者线程、有界队列容量与过载丢帧策略。
- 音画同步偏差必须可测量（抽帧 / 音频 RMS / 时间戳比对），验收 ≤ 1 帧。

**已知限制（写文档时不要假装已支持）**（详见 `docs/m0-acceptance-checklist.md` E）：

- Media3 `Composition` 不支持视频 / 音频轨道的交叉淡入淡出（官方限制，M3 用硬切或叠加过渡）。
- M0 仅 3 条运行时生成的示例音轨，无曲库 / 歌单 / 存储权限读取。
- 音频焦点被通话等打断后不自动恢复播放（已知行为，非缺陷）。
- 未授权通知权限（Android 13+）时无媒体通知，属预期。
- 未接入 R8 / release 签名（M6 前）。
- media3 1.11.1 实测（2026-12-27，`docs/notes/m1-transformer-spike.md` §6）：`Transformer.cancel()` 不回调 `onCompleted` / `onError`，且残留 0 字节输出文件、`getProgress` 返回 `NOT_STARTED`（值为陈旧值）→ 取消须调用方自管（停轮询、删输出、不等回调）；`ExportResult.approximateDurationMs` 是约值（实测比容器短 ~1 帧）；失败回调里的 `ExportResult` 是哨兵值（`-1` / `Long.MIN_VALUE`）。
- 本机 EMUI 真机取证前提：连续 `am start` 复用栈顶实例不回调 `onNewIntent`（每场景前 `am force-stop`）；锁屏 / 息屏时 `am start` 送不到前台；无线 adb 下 `svc power stayon usb` 不生效。
- M1/M2 实测（2026-12-27，`docs/evidence/m1.md`、`docs/evidence/m2.md`）：`videoFrameCount` 偶发少 1–3 帧（~1%，硬件编码器帧节拍抖动；容器/轨道时长不变）→ 断言用 ±1% 容差；`ExportResult.approximateDurationMs`（11966）比容器（12000ms）短约 1 帧，UI 时长取 `ExportProbe.containerDurationMs`；像素断言容差 28–35（YUV 4:2:0 + 量化）；转封装（770ms，无编码器）vs 重编码（4220ms，仅视频重编、音频透传）；`ScaleAndRotateTransformation.setScale` 会被 `Presentation` 抵消 → 缩放用 `Crop + Presentation`（`CropRegion.toNdc`）。
- M2 已知缺口：EXIF 镜像（2/4/5/7）未处理；`BitmapFactory`（API < 28）解码分支未真机验证；`EffectChainBuilder` / `ImageSourceDecoder` 的 Android 位无 JVM 单测（靠真机抽帧）；`normalized/` 中间 PNG 未清理；效果参数未进 UI（M3 随时间线暴露）。
- UI 走查（2026-12-27）：本机 `打开成片` 进入系统选择器（多个应用声明 `video/mp4`）；「取消导出」按钮在运行态约 1s 内可点（坐标按物理像素 1080×2310，(922,2201)）。

**不得改动**：不因「让构建变绿」而放宽 `.editorconfig`、`config/detekt/detekt.yml` 的门禁阈值（确需调整须单独说明理由并更新 `docs/practice-plan.md` §8）。
