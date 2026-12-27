# Project Prompt - MediaApp 项目 Overlay

本文件是 MediaApp 的项目级任务入口提示。稳定技术标识保留英文，业务背景 / 决策用中文。
项目事实以 `.ai/project/rules/project-rules.md` 与 `docs/practice-plan.md` 为准；未知信息必须从仓库确认，不得凭空补全。

## Project Overlay

- Project name: `MediaApp`
- Repository path: `D:\dev\note\DevNote\10_Projects\MediaApp`（GitHub: <https://github.com/10ydaydream/MediaApp>；DevNote 的子模块，与 AndroidToolkit 同级）
- Product / business context: Android 音视频练手作品，目标「**图像处理 + 音频 → 视频**」——选图片 / 视频片段 + 音频，按时长 / 转场 / 滤镜 / 文字合成并导出可播放 MP4；同时是求职作品集与面试知识底座（基础技能 / 领域知识 / 工程规范 / 实测经验）。
- Main package namespace: `com.daydreaminger.mediaapp`
- Minimum supported API: `23`（compileSdk / targetSdk `36`）
- Primary UI stack: `Compose`（Material 3，Compose BOM 2024.10.00）
- Architecture style: `detected:MVVM`（`detect_arch.py` 2026-12-27；UDF：StateFlow + 不可变 UiState + 回调上抛事件）；M3 若改 MVI 须先确认
- Dependency management: `gradle/libs.versions.toml` + 独立 `app/build.gradle.kts`（不使用 AndroidToolkit convention 插件；AGP 8.11.1 / Kotlin 2.2.0 / media3 1.11.1 / JVM target 17）；**2026-12-27 规划**：M3 起自写 `build-logic` 约定插件 + 分阶段模块化（`docs/practice-plan.md` §19，当前仍为单模块 `:app`，未创建任何新模块）
- Verification commands:
  - Unit tests: `./gradlew :app:testDebugUnitTest`
  - Lint: `./gradlew :app:ktlintCheck` + `./gradlew :app:detekt`
  - Assemble: `./gradlew :app:assembleDebug`（release：`./gradlew :app:assembleRelease`，M6 起）
  - 一键门禁: `bash scripts/check.sh`（`--release` 追加 release）
- Important entry points:
  - App entry: `com.daydreaminger.mediaapp.MainActivity`（MAIN / LAUNCHER，Compose + `Theme.MediaApp`）
  - Navigation graph / routes: 无导航库、无路由表；单 Activity + Compose 状态切换
  - DI entry: 无 DI；`MainActivity` 内 `remember { PlaybackConnection(context) }` 与 `remember { ExportController(context) }`（`DisposableEffect` 释放）
  - Background entry: `com.daydreaminger.mediaapp.playback.PlaybackService`（`MediaSessionService`，`foregroundServiceType="mediaPlayback"`，action `androidx.media3.session.MediaSessionService`）
  - 数据落盘: `filesDir/demo-audio/*.wav`（`ToneLibrary`）；`filesDir/test-images/*.png`（`TestImageLibrary`）；`filesDir/exports/media-export-<ts>.mp4` + `filesDir/normalized/*.png`（导出与归一化中间图）；`filesDir/reports/<scenario>.txt`（仅 debug 取证）；对外分享只经 `FileProvider`（`${applicationId}.fileprovider`，仅暴露 `exports/`）
- Project-specific hard constraints（详见 `project-rules.md`）:
  - 单模块 `:app`；不擅自新增 Gradle 模块 / NDK / 依赖 / 权限 / 公共 API 变更（均为 stop condition）。**例外**：§19 已授权的分阶段模块拆分（阶段 0–4）按方案执行并登记 `module-map.md`；阶段外模块 / 拆 `api`+`impl` 仍需确认
  - 模块化阶段规则：`app → feature → core` 单向；`core:model` 零 Android 依赖；Media3 只出现在 `core:media` / `core:image` / `core:audio` / `feature:playback`；feature 互不依赖；不提前创建未到阶段的模块
  - 示例素材运行时生成，不往仓库塞二进制；不申请存储权限
  - 没有设备不得把「单测绿」当里程碑验收；性能结论只来自真机同设备同口径
  - 媒体 / 图像 / Native 代码必须写明所有权、线程、时间戳、stride（见 `project-rules.md` 硬约束节）

## Context Loading Order

每次开始项目任务前，AI 必须按顺序读取：

1. `AGENTS.md`
2. `.ai/rules/common-rules.md`
3. `.ai/project/rules/project-rules.md`
4. `.ai/project/references/module-map.md`
5. `.ai/project/references/architecture.md`
6. `.ai/project/references/package-structure.md`（涉及新建文件、分包、可见性时）
7. `.ai/project/references/api-contracts.md`（涉及 Media3 / MediaSession / 文件落盘 / 权限 / 入口时）
8. `.ai/project/references/conventions.md`
9. `docs/practice-plan.md` 当前里程碑章节（M1–M6 的目标、验收、产出）
10. 目标包源码（`app/src/main/java/com/daydreaminger/mediaapp/...`）、同包测试、相关 `build.gradle.kts`

如果上述文件缺失或仍为模板占位（`TBD`），先根据仓库事实生成「待确认项目事实清单」，再继续实现。

`Architecture style` 已落档为 `detected:MVVM`；若要改为 MVI 或引入 ViewModel / DI / 导航库，先与用户确认。

## Default Task Prompt

将下面模板作为大多数 MediaApp 开发任务的起点。可删无关字段，但不要删验收标准与验证要求。

```md
Task:
{用 1-3 句话描述需求、bug、重构或测试目标}

Business context:
{对应 docs/practice-plan.md 哪个里程碑 / 哪条数据链路（§12）/ 哪个能力域（§11）；未知写 TBD}

Target scope:
- Module / package: `:app` / com.daydreaminger.mediaapp.{playback|library|ui|pipeline|image|timeline|audio|...}
- Entry point(s): {MainActivity / PlaybackService / Composables / 新增类名}
- Related files:
  - UI: {app/src/main/java/com/daydreaminger/mediaapp/ui/... 或 TBD}
  - State holder: {PlaybackConnection 或 TBD}
  - Pure logic: {QueueNavigator / MusicFormat / 新 reducer 或 TBD}
  - Data / 落盘: {ToneLibrary / filesDir/... 或 TBD}
  - Tests: {app/src/test/java/... 或 TBD}

Acceptance criteria:
- {可观察行为 1，例如：导出 MP4 可被系统播放器播放、轨道为 H.264 + AAC}
- {边界 / 错误态 / 兼容性：API 23 vs 33+ 权限、损坏输入、重复导出}
- {真机验收步骤 + 证据落点 docs/evidence/<里程碑>.md}

Constraints:
- Follow `AGENTS.md`, `.ai/project/rules/project-rules.md`.
- 不编造 Media3 / MediaCodec / CameraX API 与版本；先核对官方文档与 `gradle/libs.versions.toml`。
- 复用现有模式（ToneLibrary 生成素材、StateFlow 状态、JVM 单测）。
- 命中 stop condition（新依赖 / 新模块 / 新权限 / 改公共 API …）先停下并说明方案。
- 事实变化时同步更新 `.ai/project/references/*`。

Verification:
- Run or explain: `bash scripts/check.sh`（或单跑 `./gradlew :app:testDebugUnitTest`）
- 真机步骤：{安装、操作、预期}；无法真机时说明「未真机验证 + 剩余风险」
```

## Feature Development Prompt

```md
实现功能：{功能名}（对应 docs/practice-plan.md {M?} 里程碑）

编码前：
1. 在 `.ai/project/references/module-map.md` 确认归属包（当前只有 `:app`，按媒体域分包；2026-12-27 起有 §19 分阶段模块化规划——未到阶段不建模块，已到阶段按目标模块表落地并登记）。
2. 声明目标包路径；新文件必须落在既有或计划中的域包内（`pipeline/`、`image/`、`timeline/`、`audio/`、`camera|render/`、`native/`）。
3. 找到同域最接近的现有实现（如 `playback/` 的 Connection / pure object / 单测结构）。
4. 给出短计划：文件清单（路径 + 职责 + 类型是否 `internal`）、依赖方向、测试策略；媒体 / JNI 任务先输出数据流与所有权。

实现偏好：
- 纯函数与副作用分离：pure object（`*Navigator` / `*Format` / reducer）可 JVM 单测；副作用集中在 Connection / Service / Exporter。
- UI 只渲染不可变 state 并上抛事件；不在 Composable 里写业务规则或调 Media3 类型。
- 示例素材运行时生成（沿用 `ToneLibrary` 模式），不引入二进制素材、不申请存储权限。
- 为正常 / 边界 / 非法输入 / 重复调用 / 资源释放补测试。
- 文档：里程碑产出落 `docs/notes/<主题>.md` 与 `docs/evidence/<里程碑>.md`。

遇到以下情况先停下确认：
- 新增依赖（如 `media3-transformer` / `media3-effect` 之外的库）、升级 AGP / Kotlin / Media3。
- 引入 NDK / CMake / `.so`、新增 Gradle 模块。
- 新增权限或改成公共存储。
- 修改 `PlaybackConnection` / `PlaybackService` / `ToneLibrary` / `TestImageLibrary` / `QueueNavigator` / `MusicFormat` / `ExportController`（含 `ExportUiState`）/ `ImageSequenceExporter.export` / `ImageEffects` 的公开签名或字段语义。
```

## Bugfix Prompt

```md
修复 bug：{bug 描述}

必须流程：
1. 复现或从代码 / 单测 / logcat / 真机步骤推断失败路径（给出证据，不猜）。
2. 找到根因再改（区分为纯逻辑错误、状态映射错误、线程/生命周期、平台/设备差异）。
3. 最小改动修复；不做顺手重构。
4. 纯逻辑加回归单测（`app/src/test/java/...`）；需要真机的写明复现步骤与预期。
5. 报告：改动文件、执行的验证命令与结果、未验证项与剩余风险。

排查提示：
- 播放侧先看 `PlaybackConnection` 的事件映射与 500ms 位置 ticker、`QueueNavigator` 的边界、`PlaybackService` 的前台/通知行为。
- 媒体链路问题必须先定位层级：容器（轨道/时长）→ 编解码（状态机/格式变化）→ 时间戳（PTS/DTS/TimeBase）→ 渲染（Surface/GL）。
```

## Review Prompt

```md
以 Android 音视频工程 reviewer 身份审查本次改动。

重点：
- 行为回归：M0 播放链路（progress 拖动、循环三态、后台播放）是否被破坏
- 包边界与可见性：是否新增 layer-first 顶层包；`ui/` 是否直接引用 Media3 类型
- 生命周期 / 协程 / 线程：`PlaybackConnection` 的 scope 与释放、回调线程、资源关闭顺序
- 媒体正确性：Buffer 所有权与有效期、stride/pixelStride、PTS/DTS/TimeBase/EOS、MediaCodec 状态机、MediaMuxer 轨道顺序
- 图像正确性：采样上限、旋转/镜像坐标、YUV↔RGB 是否多余往返
- 权限 / 隐私 / 存储：是否新增权限或写公共存储；示例素材是否仍运行时生成
- 验证质量：是否只靠「单测绿」宣称真机行为；是否缺少边界/非法输入/重复调用/资源释放测试
- 文档与事实：`docs/practice-plan.md` / `docs/evidence/` / `.ai/project/references/*` 是否同步

先列 findings（按严重度排序，带文件与行号），再列开放问题。
```

## Project Knowledge Update Rule

任务中确认了新的项目事实（包职责、入口、公共符号、落盘路径、权限、依赖策略、构建命令、里程碑状态、验收数据）时，同步更新：

- `.ai/project/rules/project-rules.md`：事实字段与项目硬规则（改后更新 `last_verified`）
- `.ai/project/references/module-map.md`：包职责、Public Surface Registry、入口、构建命令
- `.ai/project/references/architecture.md`：架构决策与理由
- `.ai/project/references/package-structure.md`：包布局与可见性
- `.ai/project/references/api-contracts.md`：平台 API / 文件落盘 / 权限 / 入口契约
- `.ai/project/references/conventions.md`：命名、资源、测试、风格约定
- `.ai/project/references/key-classes.md`：新增关键类或职责变化
- `docs/practice-plan.md`：里程碑状态、依赖说明、验收结论
- 若「技能 / 画像（`stacks`、`tools`）」有变：改 `.ai/project/project-profile.yml` 后重跑 `python .ai/scripts/gen_bridges.py`
