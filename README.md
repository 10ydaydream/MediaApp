# MediaApp

Android 音视频练手项目：**图像处理 + 音频 → 视频**（图片序列 / 视频片段 + 音频，经滤镜与时间线合成，导出可播放的 MP4）。

> 从 AndroidToolkit 的 `apps:music` 演进而来（2026-12-26 迁入本仓）：原「本地音乐播放器」M0 保留为音频基线，新目标见 [docs/practice-plan.md](docs/practice-plan.md)。
> 关联仓库：[AndroidToolkit](https://github.com/10ydaydream/AndroidToolkit)（能力母体 / 库与技术品牌）、DevNote（个人知识库，本仓作为其 `10_Projects/MediaApp` 子模块与 AndroidToolkit 同级）。

## 当前状态

| 里程碑 | 内容 | 状态 |
| --- | --- | --- |
| **M0** | 音频基线：Media3 ExoPlayer + MediaSessionService 本地播放（Compose，示例音轨运行时生成） | ✅ 已迁移完成 |
| **M1** | 最小合成导出：图片序列 + 音频 → MP4（Media3 Transformer `Composition`） | ✅ 已完成（2026-12-27）：导出卡片（进度 / 取消 / 结果 / 打开成片）+ 4 张测试图 + 真机 6 场景 + UI 走查 |
| **M2** | 图像处理管线：解码 / 缩放 / 裁剪 / 旋转 / 滤镜 / 文字叠加 | ✅ 管线已完成（2026-12-27）：`image/` 解码 + 效果链（裁剪缩放 / 旋转 / 灰度 / 着色 / 文字）+ 4 场景真机验证；效果参数 UI 留 M3 |
| **M3** | 时间线与多素材：裁剪 / 拼接 / 顺序与时长 / 预览 | 计划中 |
| **M4** | 音频处理：裁剪 / 淡入淡出 / 混音 / 音画同步 | 计划中 |
| **M5** | 相机与自定义渲染（CameraX、Media3Effect / GLSL） | 可选 |
| **M6** | 性能、稳定性与交付（R8、指标基线、证据表） | 计划中 |

**M0 证据**：`:app:assembleDebug` 通过（debug APK 13.1 MB）；16 个 JVM 单测全绿；`ktlintCheck` / `detekt` 0 问题。真机播放/后台/通知栏验收项沿用旧 M0 清单，待在真机确认。
逐项对照清单（自动门禁 + 静态核对 + 真机勾选 + 结果记录表）：[docs/m0-acceptance-checklist.md](docs/m0-acceptance-checklist.md)。

**进阶补充（2026-12-27）**：[`docs/practice-plan.md`](docs/practice-plan.md) §11–§16 合入《Android 图像处理 + NDK + 音视频：AI 提效精简学习计划 v2.0》——P0/P1/P2 能力分级、三条底层数据链路（图像/相机、视频解编码封装、音频采集封装）、产品主线 M × 底层加练 N 的双轨 20 周排期、AI 提效工作流与验收补充；项目级规则见 [`AGENTS.md`](AGENTS.md)。

**模块解耦与架构演进（2026-12-27，规划中）**：[`docs/practice-plan.md`](docs/practice-plan.md) **§19** + 设计笔记 [`docs/notes/architecture-modularization.md`](docs/notes/architecture-modularization.md)——M3 起从单模块 `:app` 分阶段拆为 `build-logic` 约定插件 + `:core:*` 基础库（`model` 纯 JVM / `image` / `media` / `sample` / `designsystem` / `storage` / `audio` / `testing`）+ `:feature:*` 能力模块（`playback` / `editor` / `export`）+ `:lab:media` + `benchmark`；依赖单向 `app → feature → core`（feature 互不依赖，`core:model` 零 Android 依赖），不拆 `api`/`impl`、暂不上 Hilt；第三方库（Navigation 3 / kotlinx-serialization / Konsist / Roborazzi / Turbine / Media3 新模块等）按 2026-12-27 核实的版本、许可证与引入阶段列入选型表。**当前代码仍是单模块 `:app`，尚未创建任何新模块。**

**知识资产沉淀（2026-12-27）**：[`docs/practice-plan.md`](docs/practice-plan.md) **§20** 定义六件套（计划 → 规格 → 原理笔记 → 实测证据 → 面试卡 → 知识库），核对 M0 / M1 / M2 已落地资产并补齐 **面试卡** [`interview-m0.md`](docs/notes/interview-m0.md) / [`interview-m1.md`](docs/notes/interview-m1.md) / [`interview-m2.md`](docs/notes/interview-m2.md)；跨仓库台账在 DevNote `20_Areas/Android/AVMedia/MediaApp实践经验验证记录.md`（分阶段 → 知识点 → 代码 → 验证）。

**M1 / M2 验收证据（2026-12-27，真机 HUAWEI PCT-AL10 / Android 10 / API 29）**：

- **[docs/evidence/m1.md](docs/evidence/m1.md)**：4 张测试图 × 3s + 12s 示例音轨 → 640×360@30fps H.264 + AAC MP4（12.000s / 360 帧 / 628,310 B）；连续 3 次导出耗时 2.5–3.7s、峰值 PSS 77.6–78.3 MB、无 OOM；取消无残留 0 字节文件且可重试；缺音频 `2005 / ERROR_CODE_IO_FILE_NOT_FOUND`、缺图片前置校验失败均有可读文案且无输出；FileProvider + `ACTION_VIEW` 打开成片；UI 走查（idle → 进度 → 成功 → 打开成片 → 再次导出 → 取消 → 重新导出）记录在 [`docs/evidence/m1/ui-walkthrough.txt`](docs/evidence/m1/ui-walkthrough.txt)。
- **[docs/evidence/m2.md](docs/evidence/m2.md)** + **[docs/notes/m2-image-effects.md](docs/notes/m2-image-effects.md)**：解码（API 28+ `ImageDecoder.setTargetSize` / 低版本 `BitmapFactory` 回退 + EXIF 旋转）、效果链（`Crop` 裁剪 + `Presentation` 画布、`ScaleAndRotateTransformation` 旋转、`RgbFilter` 灰度、`RgbAdjustment` 着色、`OverlayEffect` 文字）；4 个子效果 + 1 个组合效果抽帧像素断言全 PASS；4K 图导出峰值 PSS 81.5 MB 无 OOM；转封装 770ms（不调编码器）vs 重编码 4220ms（仅视频重编）。
- 前置 0.5 天 spike（API 不确定性核实：`setIsLooping` / 取消无回调 / 错误码 / `approximateDurationMs` 口径）保留在 [`docs/notes/m1-transformer-spike.md](docs/notes/m1-transformer-spike.md)，其 `SpikeRunner` / `StillFrameSpec` 代码已在 M1 正式阶段删除。
- 门禁：49 个 JVM 单测全绿、ktlint 0 违规、detekt 0 code smell、`assembleDebug` 通过。

**快速复现（真机）**：`adb shell am force-stop com.daydreaminger.mediaapp` → `adb shell am start -n com.daydreaminger.mediaapp/.dev.ScenarioActivity --es scenario m1_export`（`m1_controller` / `m1_export_3x` / `m1_cancel` / `m1_error` / `m1_open` / `m2_effects` / `m2_combo` / `m2_4k` / `m2_transmux`）→ `adb exec-out run-as com.daydreaminger.mediaapp cat files/reports/<scenario>.txt`。取证入口**仅 debug 包**（`src/debug`），release 不含；每场景前须 force-stop（本机 EMUI 热启动不回调 `onNewIntent`）；设备需解锁亮屏。

**AI 工作流 + 求职导向（2026-12-27）**：接入 [AIWorkflow](../AIWorkflow) 工作流包（`.ai/`：内核规范 + android 能力包 13 技能 + 内核技能 11 个 + OpenSpec 模板；画像 `stacks: [android]`、`tools: [workbuddy]`，桥接产物 `.workbuddy/skills/`）。`AGENTS.md` 已融合七角色与门禁、任务分流（Simple / Normal / Complex）、加载范围、stop conditions 与 MediaApp 的媒体 / Native / 图像硬规则。学习路线新增 **§18 求职与面试对照**（能力 → 面试题 → 证据 → 简历 / 演示表达，含 P0 十二域自测题、口述速答卡、JD 关键词对照、面试前自检清单）。

## 快速开始

环境：JDK 17+、Android SDK（compileSdk 36）、`local.properties` 指向 SDK 或设置 `ANDROID_HOME`。

```bash
./gradlew :app:assembleDebug          # 构建 debug APK
./gradlew :app:testDebugUnitTest      # JVM 单测
./gradlew :app:ktlintCheck            # 格式门禁
./gradlew :app:detekt                 # 静态分析门禁

./scripts/check.sh                    # 一键：debug 构建 + 单测 + ktlint + detekt
./scripts/check.sh --release          # 追加 assembleRelease（R8 验证）
```

## 仓库结构

```
app/                              单模块 Android 应用（包名 com.daydreaminger.mediaapp）
├── src/main/java/com/daydreaminger/mediaapp/
│   ├── MainActivity.kt           Compose 入口（PlaybackConnection + ExportController）
│   ├── playback/                 M0 音频基线：PlaybackService / PlaybackConnection / QueueNavigator / MusicFormat
│   ├── library/                  ToneLibrary（运行时 WAV）+ TestImageLibrary（运行时测试图）
│   ├── image/                    M2：ImageGeometry / ImageSourceDecoder / ImageEffects（CropRegion / Tint）/ EffectChainBuilder
│   ├── pipeline/                 M1/M2 导出：ExportModels / ExportNaming / ExportErrorMessages / ExportFormat / ExportProbe /
│   │                             ImageSequenceExporter / ExportUiState / ExportController / ExportIntents
│   └── ui/                       Compose 界面：MusicScreen / ExportPanel
├── src/debug/java/.../dev/       真机取证场景（仅 debug，release 不含）：ScenarioActivity / ScenarioRunner / ExportScenarios / EffectScenarios / TransmuxScenario
├── src/test/                     49 个 JVM 单测（playback 16 + image 11 + library 4 + pipeline 18）
├── build.gradle.kts              独立构建配置 + ktlint/detekt 门禁
config/detekt/detekt.yml          detekt 白名单规则（与 AndroidToolkit 同源）
docs/practice-plan.md             实践计划（目标、岗位依据、里程碑、验收、排期；§11–§16 为 20 周底层/NDK/AI 提效补充；§18 为求职与面试对照）
docs/m0-acceptance-checklist.md   M0 验收对照清单（A 自动门禁 / B 静态核对 / C 真机勾选 / D 结果表）
docs/evidence/m1.md               M1 验收证据（5 条验收对照 + 3 次导出耗时/内存 + UI 走查；原文 docs/evidence/m1/*.txt）
docs/evidence/m2.md               M2 验收证据（像素对照表 + 4K 内存 + 转封装 vs 重编码；原文 docs/evidence/m2/*.txt）
docs/notes/m1-transformer-spike.md  M1 前置 spike 笔记（1.11.1 图片输入 / Composition / 回调进度取消 / 结论与修订建议）
docs/notes/m2-image-effects.md    M2 笔记（解码策略 / Crop 替代 setScale 的依据 / 效果链顺序 / 文字叠加 / 已知缺口）
docs/notes/architecture-modularization.md  模块化与依赖解耦设计（目标模块图 / 依赖规则 / 迁移阶段 / 2026-12-27 第三方库选型核实 / 未决项）
docs/notes/interview-m0.md        M0 面试卡（MediaSessionService / 前台服务与系统集成 / 纯函数队列）
docs/notes/interview-m1.md        M1 面试卡（时长口径 / 取消语义与错误码 / 合成装配与 UI 状态机）
docs/notes/interview-m2.md        M2 面试卡（Crop+Presentation / 4K 解码内存 / 转封装 vs 重编码 / 像素容差）
docs/evidence/m1-spike/           spike 文本证据（设备报告 / logcat / 文件清单；成片与截图不入库）
AGENTS.md                         主规则入口（AIWorkflow 角色/门禁/任务分流 + MediaApp 工程与领域硬规则）
.ai/                              AIWorkflow 工作流包：project/（画像/规则/事实层/规格，硬隔离区）、rules/、references/、
                                  skills/{kernel,packs/android}/（技能真源）、openspec/template/、scripts/（detect_stack / detect_arch / gen_bridges / upgrade）
.workbuddy/skills/                WorkBuddy 技能桥接（23 个薄壳，由 python .ai/scripts/gen_bridges.py 生成，勿手改）
```

**维护工作流**：改技能只改 `.ai/skills/**`；改画像（`stacks` / `tools`）或技能后重跑 `python .ai/scripts/gen_bridges.py`；项目事实写 `.ai/project/**`（升级用 `python .ai/scripts/upgrade.py <AIWorkflow 路径>`，不会碰 `.ai/project/`）。详见 `.ai/README.md` 与 `AGENTS.md`。

**后续新增（按计划）**：M3 时间线与多素材编辑（`timeline/` + 效果/时长 UI + 预览）、`audio/`（M4）、`camera/` 或 `render/`（M5）、`docs/evidence/m4.md` / `m6.md`。

## 依赖与版本

- 纯独立构建：不 `includeBuild` AndroidToolkit，不使用其 convention 插件；版本固定在 `gradle/libs.versions.toml`（AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / media3 1.11.x）。
- 如后续需要 AndroidToolkit 的门面能力（`KvStore` / `FeatureFlag` / `xlog` 等），按 AndroidToolkit ADR_002 通过 JitPack tag 引入，不复制源码。

## 许可证

[Apache-2.0](./LICENSE)
