# MediaApp

Android 音视频练手项目：**图像处理 + 音频 → 视频**（图片序列 / 视频片段 + 音频，经滤镜与时间线合成，导出可播放的 MP4）。

> 从 AndroidToolkit 的 `apps:music` 演进而来（2026-12-26 迁入本仓）：原「本地音乐播放器」M0 保留为音频基线，新目标见 [docs/practice-plan.md](docs/practice-plan.md)。
> 关联仓库：[AndroidToolkit](https://github.com/10ydaydream/AndroidToolkit)（能力母体 / 库与技术品牌）、DevNote（个人知识库，本仓作为其 `10_Projects/MediaApp` 子模块与 AndroidToolkit 同级）。

## 当前状态

| 里程碑 | 内容 | 状态 |
| --- | --- | --- |
| **M0** | 音频基线：Media3 ExoPlayer + MediaSessionService 本地播放（Compose，示例音轨运行时生成） | ✅ 已迁移完成 |
| **M1** | 最小合成导出：图片序列 + 音频 → MP4（Media3 Transformer `Composition`） | 🚧 进行中：0.5 天图片输入 spike 已完成（2026-12-27）；导出页 + 正式 4 张测试图待做 |
| **M2** | 图像处理管线：解码 / 缩放 / 裁剪 / 旋转 / 滤镜 / 文字叠加 | 计划中 |
| **M3** | 时间线与多素材：裁剪 / 拼接 / 顺序与时长 / 预览 | 计划中 |
| **M4** | 音频处理：裁剪 / 淡入淡出 / 混音 / 音画同步 | 计划中 |
| **M5** | 相机与自定义渲染（CameraX、Media3Effect / GLSL） | 可选 |
| **M6** | 性能、稳定性与交付（R8、指标基线、证据表） | 计划中 |

**M0 证据**：`:app:assembleDebug` 通过（debug APK 13.1 MB）；16 个 JVM 单测全绿；`ktlintCheck` / `detekt` 0 问题。真机播放/后台/通知栏验收项沿用旧 M0 清单，待在真机确认。
逐项对照清单（自动门禁 + 静态核对 + 真机勾选 + 结果记录表）：[docs/m0-acceptance-checklist.md](docs/m0-acceptance-checklist.md)。

**进阶补充（2026-12-27）**：[`docs/practice-plan.md`](docs/practice-plan.md) §11–§16 合入《Android 图像处理 + NDK + 音视频：AI 提效精简学习计划 v2.0》——P0/P1/P2 能力分级、三条底层数据链路（图像/相机、视频解编码封装、音频采集封装）、产品主线 M × 底层加练 N 的双轨 20 周排期、AI 提效工作流与验收补充；项目级规则见 [`AGENTS.md`](AGENTS.md)。

**M1 前置 spike（2026-12-27）**：真机（HUAWEI PCT-AL10 / Android 10 / API 29）跑通「3 张运行时静帧 + `ToneLibrary` WAV → `Composition` → `Transformer` → MP4」：H.264 320×240@30fps（360 帧）+ AAC 22050Hz 单声道，容器 12.000s，三色顺序正确，系统播放器可播；`setIsLooping(true)` 生效；记录错误码（`2005 / ERROR_CODE_IO_FILE_NOT_FOUND`）与「`cancel()` 无回调 + 留 0 字节文件 + 进度 `NOT_STARTED`」。结论与签名级核实见 [`docs/notes/m1-transformer-spike.md`](docs/notes/m1-transformer-spike.md)，文本证据 [`docs/evidence/m1-spike/`](docs/evidence/m1-spike/)，规格 `.ai/project/specs/m1-image-input/`；代码 `pipeline/{StillFrameSpec,ImageSequenceExporter,SpikeRunner}.kt`（保留为最小骨架，TBD-2）。门禁：22 单测 / ktlint 0 / detekt 0。

**快速复现（真机）**：`adb shell am force-stop com.daydreaminger.mediaapp` → `adb shell am start -n com.daydreaminger.mediaapp/.MainActivity --es m1_spike_mode export`（`loop` / `error` / `cancel` 同理）→ `adb logcat -d -s M1Spike`。每场景前须 force-stop（本机 EMUI 热启动不回调 `onNewIntent`）；设备需解锁亮屏。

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
│   ├── MainActivity.kt           Compose 入口
│   ├── playback/                 M0 音频基线：PlaybackService / PlaybackConnection / QueueNavigator / MusicFormat
│   ├── library/                  M0 示例音轨（ToneLibrary，运行时生成 WAV）
│   ├── pipeline/                 M1 spike 骨架：StillFrameSpec / ImageSequenceExporter / SpikeRunner（+ 计划中的 image/ timeline/ audio/）
│   └── ui/                       Compose 界面
├── src/test/                     22 个 JVM 单测（playback/ 16 + pipeline/ 6）
├── build.gradle.kts              独立构建配置 + ktlint/detekt 门禁
config/detekt/detekt.yml          detekt 白名单规则（与 AndroidToolkit 同源）
docs/practice-plan.md             实践计划（目标、岗位依据、里程碑、验收、排期；§11–§16 为 20 周底层/NDK/AI 提效补充；§18 为求职与面试对照）
docs/m0-acceptance-checklist.md   M0 验收对照清单（A 自动门禁 / B 静态核对 / C 真机勾选 / D 结果表）
docs/notes/m1-transformer-spike.md  M1 前置 spike 笔记（1.11.1 图片输入 / Composition / 回调进度取消 / 结论与修订建议）
docs/evidence/m1-spike/           spike 文本证据（设备报告 / logcat / 文件清单；成片与截图不入库）
AGENTS.md                         主规则入口（AIWorkflow 角色/门禁/任务分流 + MediaApp 工程与领域硬规则）
.ai/                              AIWorkflow 工作流包：project/（画像/规则/事实层/规格，硬隔离区）、rules/、references/、
                                  skills/{kernel,packs/android}/（技能真源）、openspec/template/、scripts/（detect_stack / detect_arch / gen_bridges / upgrade）
.workbuddy/skills/                WorkBuddy 技能桥接（23 个薄壳，由 python .ai/scripts/gen_bridges.py 生成，勿手改）
```

**维护工作流**：改技能只改 `.ai/skills/**`；改画像（`stacks` / `tools`）或技能后重跑 `python .ai/scripts/gen_bridges.py`；项目事实写 `.ai/project/**`（升级用 `python .ai/scripts/upgrade.py <AIWorkflow 路径>`，不会碰 `.ai/project/`）。详见 `.ai/README.md` 与 `AGENTS.md`。

**后续新增（按计划）**：M1 正式导出页与 `pipeline/` 扩写、`image/`（M2）、`timeline/`（M3）、`audio/`（M4）、`camera/` 或 `render/`（M5）、`docs/evidence/m1.md`（M1 验收表）。

## 依赖与版本

- 纯独立构建：不 `includeBuild` AndroidToolkit，不使用其 convention 插件；版本固定在 `gradle/libs.versions.toml`（AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / media3 1.11.x）。
- 如后续需要 AndroidToolkit 的门面能力（`KvStore` / `FeatureFlag` / `xlog` 等），按 AndroidToolkit ADR_002 通过 JitPack tag 引入，不复制源码。

## 许可证

[Apache-2.0](./LICENSE)
