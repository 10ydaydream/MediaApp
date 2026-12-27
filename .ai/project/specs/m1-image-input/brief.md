# Brief — m1-image-input（M1 前置 · 0.5 天图片输入 API 验证 spike）

> 规格类型：android-requirements 产物（brief + requirements + traceability）
> 里程碑：M1「最小合成导出：图片序列 + 音频 → MP4」的**第 0 步 spike**（docs/practice-plan.md §5 M1 第 3 条）
> 日期：2026-12-27 ｜ 角色：产品（需求定义）｜ 状态：**done**（TBD-0 = 只加 `media3-transformer`、TBD-2 = 保留 `pipeline/` 骨架、TBD-4 = 有真机，已由人类确认；实施与取证见 `requirements.md` / `traceability.md` / `docs/notes/m1-transformer-spike.md`；spike 代码已在 M1 正式阶段按正式需求重写）

## 1. 产品意图（Goal）

用 **0.5 天（≈ 4h）** 验证 Media3 Transformer 1.11.x 在本项目里最快能跑通的「**图片序列 + 音频 → MP4**」最小路径：确认真实 API 签名、最小可编译写法、真机导出结果与回调 / 取消语义，产出可复用的结论笔记，让正式 M1 实现不必边写边猜 API。

**一句话**：这不是做 M1 功能，是**把 M1 的 API 不确定性提前用 4 小时买掉**。

## 2. 问题（Problem）

- M1 主路径依赖 Media3 Transformer 的图片输入（`MediaItem.setImageDurationMs` + `EditedMediaItem.setFrameRate`）与 `Composition` 多序列；这些 API 中不少标注 `@UnstableApi`，且**本仓尚未引入 `media3-transformer` 依赖**，没有一行编译过的证据。
- 官方文档与 1.11.1 实际 API 可能有差异（已知识别点：`Composition` 不支持交叉淡化；部分 `with*` 是不可变方法返回新实例；图片项的 duration 由 `setImageDurationMs` 决定而非硬设 `EditedMediaItem`；`Media3` 1.11 的实际 `Transformer.start(...)` 重载与 `Transformer.Listener` 回调形态需核实）。
- 直接进 M1 实现会在 `pipeline/` 骨架、状态模型、UI 上堆很多**可能建在错误 API 上**的代码（风险表 §10 第一条）。

## 3. 目标与成功指标

| 项 | 目标 |
| --- | --- |
| 时间盒 | 0.5 天（≈ 4h；超时不扩范围，未验证项写进「缺口」交回计划） |
| 交付物 1 | 最小 spike 代码（3 张运行时生成纯色图 + 1 段 `ToneLibrary` WAV → 1 支可播 MP4） |
| 交付物 2 | `docs/notes/m1-transformer-spike.md`（核实后的签名、最小片段、导出结果、回调 / 取消观察、与文档差异、结论） |
| 交付物 3 | M1 计划修订建议（若与 §3.1 / §5 M1 的写法不一致，逐条列差异与建议改写） |
| 成功判定 | 真机能导出 1 支 MP4：含 H.264 视频轨 + AAC 音频轨、可被系统播放器播放、时长与「图片时长之和」一致（误差 ≤ 1 帧，30fps 下 ≈ 33ms）；并能在笔记里**用签名级精度**说明 M1 该怎么写 |

**不算成功**：只编译通过没真机导出（除非 TBD-4 被确认为「当前无设备」并显式标注未验证与剩余风险）。

## 4. 范围

### In scope

- 依赖：在 `gradle/libs.versions.toml` 加入 `androidx.media3:media3-transformer`（版本与现有 `media3 = 1.11.1` 同源）；**是否同时加 `media3-effect` 见 TBD-0**。
- 能力验证：
  1. 图片输入：`setImageDurationMs` / `setFrameRate` 是否必需、语义与单位；
  2. 多序列：`Composition` + `EditedMediaItemSequence` 把 3 张图 + 1 段音频拼起来（含音频序列构造方式与 `setIsLooping` 是否可用）；
  3. 导出：`Transformer` 输出 `VIDEO_H264` + `AUDIO_AAC` 到 `context.filesDir/exports/`；
  4. 回调语义：`Transformer.Listener` 的完成 / 错误回调、进度查询（若可用）、`cancel()` 后的行为与残留文件；
  5. 输出核对：`MediaExtractor` 读轨道数 / MIME / 时长（失败则退系统播放器 + `MediaMetadataRetriever`）。
- 素材：3 张运行时生成的可区分纯色位图（红 / 绿 / 蓝，各 320×240 即可）+ 复用 `ToneLibrary.ensureDemoTracks` 的第 1 条 WAV（或较长的那条，见 R3.3 说明）。不往仓库塞二进制素材，不申请存储权限。
- 文档：`docs/notes/m1-transformer-spike.md`；`docs/practice-plan.md` M1 / §3.1 的差异修订（如有）。

### Out of scope（明确不做）

- 不做 M1 的正式 UI（导出按钮 / 进度 / 结果页）、不建 `ExportUiState` / `ExportCoordinator` 完整状态机（只在 spike 里够用即可）。
- 不做 4 张正式测试图（纯色 / 渐变 / 棋盘格 / 带文字）的完整素材库（M1 正式阶段做；spike 只用 3 张纯色即可）。
- 不做图像处理（缩放 / 裁剪 / 滤镜 / 文字叠加，M2）、不做时间线 / 裁剪 / 转场（M3）、不做 `AudioProcessor`（M4）、不做相机 / 自定义 GL（M5）。
- 不做 `CompositionPlayer` 预览验证（M3 再看；若顺带看到结论记一句即可，不专门测）。
- 不做性能优化与性能结论（只记录 1 次参考值：导出耗时、文件大小；不写「优化前后对比」）。
- 不做多条音轨混音、不做多图片格式（JPEG / PNG / WebP 解码差异）、不做 EXIF 方向。

## 5. 约束（来自 AGENTS.md / project-rules.md / practice-plan）

- **stop condition #1：新增依赖必须先获确认**（→ TBD-0，阻塞项）。
- **stop condition #5：不改公开签名** —— `PlaybackConnection` / `PlaybackUiState` / `PlaybackService` / `ToneLibrary.ensureDemoTracks` / `QueueNavigator` / `MusicFormat` 不动。
- 版本只改 `gradle/libs.versions.toml`，不升级 AGP 8.11.1 / Kotlin 2.2.0 / media3 1.11.1；新增依赖写入 `docs/practice-plan.md` §4 依赖说明表（许可证 Apache-2.0、ABI 无关、理由）。
- 不新增权限、不改 `AndroidManifest.xml`、不新增 Gradle 模块 / NDK / CMake。
- 输出只写 `filesDir/exports/`；素材只写 `filesDir/demo-audio/`（沿用 `ToneLibrary`）。
- 门禁：`bash scripts/check.sh` 必须保持通过（assembleDebug + 现有 16 单测 + ktlint + detekt）。spike 若新增可在 JVM 测试的纯逻辑（如文件名 / 时长计算）必须补单测；**平台调用（Transformer / MediaExtractor）不得用假测试代替真机证据**。
- 证据纪律：真机导出结果是最低门槛证据；无设备时只能交「编译 + 文档核对」并显式声明证据等级低 + 剩余风险。
- 不编造 API：笔记里每条签名都标「本仓编译通过 / 官方文档 / 未验证」。

## 6. 相关方

| 角色 | 关心什么 | 在本 spike 的介入 |
| --- | --- | --- |
| 产品 | done 的定义（导出物 + 笔记 + 结论可用） | 本 requirements 已定义；验收时核对 |
| 架构 Tech Lead | 依赖选择、spike 代码去留（TBD-2）、pipeline 边界 | 审批 TBD-0 / TBD-2；看笔记结论决定 M1 design |
| 开发 Dev | 实施 spike | 执行 |
| 测试 Test | 导出物可播、轨道 / 时长可核对 | 签收导出证据（真机结果写进笔记） |
| 性能 / SRE | （本 spike 不设性能门禁） | 只记录参考值，不承诺指标 |

## 7. 关联

- 计划：`docs/practice-plan.md` §2（岗位方向）、§3.1（官方文档笔记与已知限制）、§4（技术选型与依赖说明）、§5 M1、§10（风险表：Transformer API 演进）、§13（双轨排期第 1–2 周）、§14.1（AI 7 步闭环）
- 事实层：`.ai/project/rules/project-rules.md`（stop conditions / Dependency Policy）、`.ai/project/references/architecture.md`（规划中的 `pipeline/`）、`.ai/project/references/module-map.md`（`:app` 包表）、`.ai/project/references/key-classes.md`（`ToneLibrary`）
- 下游：`design.md` / `tasks.md` / `traceability.md`（本步只出 brief + requirements + traceability；design 与 tasks 由 `android-architecture` / `task-breakdown` 在 TBD 确认后补）
- 求职 / 面试：本 spike 的结论 + 踩坑直接进 `docs/notes/interview-m1.md`（面试素材：Transformer 限制、图片输入 API、导出轨道核对）
