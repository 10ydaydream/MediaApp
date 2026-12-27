# Traceability — m1-image-input（需求 → 落点 → 验证 → 证据）

> 规格：`m1-image-input` ｜ 版本：`v1`（2026-12-27 回填：spike 已实施，真机实测完成）
> 状态说明：`待验证` = 尚未执行；`已通过` = 证据已落文件；`未达标` = 实测不符合，需记录偏差与决策；`N/A` = 按 TBD 结论裁剪。
> 每条最终须在「证据位置」给出**可复现路径**（笔记章节 / 命令 / 文件），不得只写「已验证」。
> 证据目录：`docs/evidence/m1-spike/`（`spike-report.txt` 五次运行报告 / `logcat-export-final.txt` / `device-files.txt`）+ `docs/notes/m1-transformer-spike.md`。
> **后续（2026-12-27 M1 正式阶段）**：本规格只覆盖 0.5 天 spike；spike 的 `StillFrameSpec` / `SpikeRunner` 已在正式阶段删除，`ImageSequenceExporter` / `ExportRequest` / `ExportOutcome` 已按正式需求重写（见 `docs/evidence/m1.md`、`docs/notes/m2-image-effects.md`）；本文件保留为 spike 的历史证据索引，不回填正式阶段需求。

## 1. 需求 → 落点 → 验证矩阵

| 需求 ID | 验收摘要 | 落点模块 / 文件 | 验证方式 | 证据位置 | 状态 |
| --- | --- | --- | --- | --- | --- |
| R1.1 | 仅经 `libs.versions.toml` 加 `media3-transformer`（1.11.1），不升级既有组件；§4 依赖表登记 | `gradle/libs.versions.toml`（+1 行）；`docs/practice-plan.md` §4 依赖表 | `git diff gradle/libs.versions.toml` + 人工 review 依赖表 | 笔记 §2；`practice-plan.md` §4 依赖表（已标状态） | 已通过 |
| R1.2 | `check.sh` 全绿（assembleDebug + 单测 + ktlint + detekt） | 全仓 | `bash scripts/check.sh` | 笔记 §2（22 例单测 = 10+6+6；ktlint 0；detekt 0 code smell） | 已通过 |
| R2.1 | `MediaItem.setImageDurationMs` 在 1.11.1 的存在性 / 单位 / 语义 | `pipeline/ImageSequenceExporter.buildStillItem` | `javap` + 编译 + 真机导出行为 | 笔记 §3 第 1 行；§5.1（360 帧 = 3×4000ms×30fps） | 已通过 |
| R2.2 | `EditedMediaItem.setFrameRate` 是否必需；`durationUs` 设置方式 | 同上 | 编译 + 导出结果核对 | 笔记 §3 第 2 行（`setFrameRate(30)` 可用；`setDurationUs` 存在但图片路径不需要） | 已通过 |
| R3.1 | `Composition` 含 2 个 `EditedMediaItemSequence`（3 图 + 1 音频） | `pipeline/ImageSequenceExporter.buildComposition` | 编译 + 真机导出 | 笔记 §4 代码片段；§5.1 `tracks=2` | 已通过 |
| R3.2 | 音频序列构造方式 + `setIsLooping` 是否存在 / 语义 | 同上（`buildUpon().setIsLooping(true)`） | 编译 + 导出行为（`loop` 场景） | 笔记 §3 第 5 行；§5.2（6s 音频铺满 11.981s） | 已通过 |
| R3.3 | 无循环时改用「音频 ≥ 视频时长」素材（`demo-e5` 12s） | `pipeline/SpikeRunner.buildRequest`（`export` 用 `demo-e5`） | 真机导出时长核对 | 笔记 §5.1（容器 12000ms / 视频轨 12000ms / 音轨 11981.5ms） | 已通过 |
| R3.4 | 成片中 3 张图顺序正确（红→绿→蓝） | 导出 MP4 | 2s/6s/10s 抽帧中心像素分类 | 笔记 §5.1（`frameOrder ... match=true`，`spike-report.txt`） | 已通过 |
| R4.1 | `Transformer` 以 H.264 + AAC 导出到 `filesDir/exports/` 独立文件 | `pipeline/ImageSequenceExporter.runTransformer` | 编译 + `run-as ls -l files/exports/` | 笔记 §5.1 输出路径 / §5.3 文件清单（`device-files.txt`） | 已通过 |
| R4.2 | 导出文件：大小 > 0、2 条轨道（H.264 / AAC）、总时长误差 ≤ 1 帧、系统播放器可播 | 导出 MP4（真机） | `MediaExtractor` 读轨道 / `KEY_DURATION` + `MediaMetadataRetriever` 容器时长 + 播放器手播 | 笔记 §5.1（602,405 字节；`video/avc`+`audio/mp4a-latm`；容器 12000 / 视频轨 12000 / 音轨 11981.5ms ±≤0.56 帧；§5.1⑥ 可播）；**口径按笔记 §7.1 修订**：`approximateDurationMs=11966`（比容器短 34ms）仅作参考，不用于卡阈值 | 已通过（口径修订，见 §4） |
| R4.3 | 不满足上述条件时记录实测值与偏差并判定「可用 / 需调整 / 阻塞」 | 笔记 §5、§7 | 人工核对笔记内容 | 笔记 §7 结论「可行（可用）」+ §7.1 偏差条目 | 已通过 |
| R5.1 | `Transformer.Listener` 回调签名 + 成功路径回调序列 + `ExportResult` 字段 | `pipeline/ImageSequenceExporter.awaitOutcome` | 真机运行日志 | 笔记 §6.1（仅 `onCompleted`；`onFallbackApplied` 未触发）；§3 `ExportResult` 行 | 已通过 |
| R5.2 | 进度查询（`getProgress` / `PROGRESS_STATE_*`）可用性或明确说明不可用 | `pipeline/ImageSequenceExporter.logProgress` | 日志 / 编译证据 | 笔记 §6.1（`AVAILABLE` 24→99，300ms 轮询；结束停在 99） | 已通过 |
| R5.3 | `cancel()` 行为：回调 / 异常 / 残留文件 | 同上（`cancelAfterMs`） | 真机运行 + 目录检查 | 笔记 §6.3（无回调→15s 超时 `NoCallback`；`getProgress` 返回 `NOT_STARTED` 且值为陈旧 32；残留 0 字节文件） | 已通过 |
| R6.1 | 真机机型 / Android 版本 / API / 构建类型 / 日期 | 笔记 §1 | 人工核对记录 | 笔记 §1（HUAWEI PCT-AL10 / Android 10 / API 29 / arm64-v8a / debug / 2026-12-27） | 已通过 |
| R6.2 | 仅运行时生成素材（3 张纯色 Bitmap + `ToneLibrary` WAV），无二进制入库、无新权限 | `pipeline/*`；`git status` | 代码走查 + `git diff --stat` 无二进制 | 笔记 §4（PNG 在 `filesDir/spike-stills/` 运行时生成）；`docs/evidence/m1-spike/` 仅 3 个文本文件（成片 MP4 与截图按 R6.2 未入库） | 已通过 |
| R6.3 | 无真机时标注「仅编译验证（低等级证据）+ 剩余风险」，不得声称导出已验证 | — | 文字核对 | TBD-4 = A（有真机），条件未触发；真机导出已验证（笔记 §5 / §6） | N/A |
| R7.1 | `docs/notes/m1-transformer-spike.md` 七节齐全 | `docs/notes/m1-transformer-spike.md` | 人工 checklist（七节逐项） | 笔记全文（§1 环境 / §2 依赖与门禁 / §3 API 核实表 / §4 最小代码 / §5 导出结果 / §6 回调进度取消 / §7 结论与修订建议） | 已通过 |
| R7.2 | 与 §3.1 / §5 M1 不一致处列差异并修订 `practice-plan`（章节号不变） | `docs/practice-plan.md` §3.1、§4、§5 M1 | `git diff docs/practice-plan.md` | 笔记 §7.1–§7.6 差异条目；practice-plan §3.1「1.11.1 实测校准」、§4 依赖表状态列、§5 M1 验收口径与取证注意 | 已通过 |
| R7.3 | spike 代码按 TBD-2 处理：保留为 `pipeline/` 最小骨架或删除；无死代码 / `TODO` 遗留 | `pipeline/{StillFrameSpec,ImageSequenceExporter,SpikeRunner}.kt` + `StillFrameSpecTest.kt`；`MainActivity` 钩子 | 提交 diff + 走查 | 笔记 §4 文件清单；TBD-2 = A（保留骨架）；`SpikeRunner` 注释标明 spike-only、M1 正式阶段删除或收编；无 `TODO` | 已通过 |
| R7.4 | 回填本表 + 更新 requirements 状态；门禁绿；`module-map` / `key-classes` 若事实变化同步 | `traceability.md`、`requirements.md`、`.ai/project/references/*`、`project-rules.md` | 文件核对 + `bash scripts/check.sh` | 本表「状态」列；requirements 状态 `done`；`module-map` `.pipeline` 已存在 + 公开符号登记；`key-classes` 已补；`project-rules` 依赖/单测数/已知限制已改；check.sh 绿 | 已通过 |

**统计**：共 21 条验收项（R1: 2｜R2: 2｜R3: 4｜R4: 3｜R5: 3｜R6: 3｜R7: 4）；**20 条已通过 + 1 条 N/A（R6.3，TBD-4 = 有真机）**；其中 R4.2 附「口径修订」（见 §4）。

## 2. 下游映射（design / tasks 已产出）

| 项目 | 负责技能 | 产出 | 状态 |
| --- | --- | --- | --- |
| 设计：`pipeline/` 内文件落位、类名与职责、依赖方向 | `android-architecture` | `.ai/project/specs/m1-image-input/design.md`（v1） | 已产出（落位与 v1 一致，实施中无偏差，仅 `ExportOutcome` 增加 `NoCallback` 分支） |
| 任务拆分：≤ 0.5 天的原子任务 + 验收 + 建议技能 | `task-breakdown` | `.ai/project/specs/m1-image-input/tasks.md`（Task 1–7） | 已产出并全部执行（见 tasks.md 勾选） |
| 测试计划：真机步骤 + 命令 + 证据表模板 | `testing` / `android-test-gen` | 本文件 §1 证据列 + 笔记 §1 取证命令 + tasks Task 6 | 已产出（无独立 `test-plan` 文件；证据为文本文件 + 笔记） |

## 3. 覆盖缺口与风险

| 缺口 | 说明 | 处置 |
| --- | --- | --- |
| 无自动化测试覆盖导出行为 | Transformer / MediaExtractor 为平台 API，JVM 单测无法覆盖；无 instrumentation 环境（未接入 `androidTest`） | 以真机日志 + 报告文件为证据（R4 / R5）；`StillFrameSpecTest` 只覆盖纯函数；不写「自动化已验证」 |
| 单设备结论 | 只在 1 台真机（HUAWEI PCT-AL10 / Android 10 / API 29）验证 | 笔记 §1 记录设备；编码器为 `OMX.hisi.video.encoder.avc` / `c2.android.aac.encoder`；多机型兼容性留给 M6 |
| `cancel()` 无回调（1.11.1 实测） | `cancel()` 后 `onCompleted` / `onError` 均不来，且残留 0 字节输出、`getProgress` 返回 `NOT_STARTED` + 陈旧值 | M1 导出器自管取消状态（不等回调、停轮询、删输出）；已写进 practice-plan §5 M1 与笔记 §6.3 / §7.2 |
| `approximateDurationMs` 偏差 34ms | 比容器短约 1 帧；原验收口径（≤1 帧）用它卡会误判 | 口径改为「容器 + 视频轨 = 各图时长之和 ±1 帧，音轨与视频轨差 ≤ 1 帧」；笔记 §7.1 |
| 编码器参数未显式配置 | 三次成功导出字节数完全相同（602,405）→ 近似固定码率 | 记为 M2 待办（码率 / 画质对照时显式配置）；本次不外推 |
| 真机 adb 取证前提 | 本机 EMUI：连续 `am start` 复用栈顶实例不回调 `onNewIntent`；锁屏 / 息屏时 `am start` 送不到前台；无线 adb 下 `stayon usb` 无效 | 每次场景前 `am force-stop` + 解锁亮屏；写进笔记 §1 / §7.5 与 practice-plan §5 M1 |
| 性能仅参考值 | 只记录 3 次耗时（1.7–3.1s）与文件大小，不足以构成性能结论 | 笔记标「参考值」；性能基线与 P50/P95 留 M6 |
| 预览（`CompositionPlayer`）未验证 | 属 M3 范围 | 明确 out of scope |

## 4. 偏差与决策记录（实测 vs 规格）

| 项 | 规格原写法 | 实测 | 决策 |
| --- | --- | --- | --- |
| R4.2 时长口径（TBD-3） | 「总时长误差 ≤ 1 帧（33ms）」，以 `KEY_DURATION` 为准 | 容器 12000ms、视频轨 12000ms（精确）；音频轨 11981.5ms（差 18.5ms ≈ 0.55 帧）；`ExportResult.approximateDurationMs=11966`（差 34ms ≈ 1.02 帧） | 通过；按轨道口径验收，`approximateDurationMs` 仅作参考（笔记 §7.1，practice-plan §5 M1 已改） |
| `ExportOutcome` 分支 | design v1 只列 `Completed` / `Failed` | `cancel()` 无回调，需要「超时无回调」结果 | 增加 `NoCallback(elapsedMs)` 分支（实施期小偏差，design 记录于此） |
| spike 触发方式 | design v1 提到 `--ez m1_spike true --es m1_spike_mode` | 实际只需 `--es m1_spike_mode <mode>`；且需先 `am force-stop` | 以实际命令为准（笔记 §1） |
| `ExportResult.durationMs` | design v1 列出该字段 | 1.11.1 已 `@Deprecated`，编译告警 | 改用 `approximateDurationMs`，代码零告警 |

## 5. 更新记录

| 日期 | 变更 |
| --- | --- |
| 2026-12-27 | 初始化：21 条验收项映射到预期落点 / 验证方式 / 证据位置（全部待验证）；列出下游待补 3 项与 5 个缺口 |
| 2026-12-27 | v1 回填：TBD-0/2/4 确认；design/tasks 产出并执行；真机 4 场景取证（export / loop / error / cancel + 复跑 export）；20 条已通过 + 1 条 N/A；新增偏差记录（时长口径、`NoCallback`、触发命令、`durationMs` deprecated） |
