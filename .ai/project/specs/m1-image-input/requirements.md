# Requirements — m1-image-input（M1 前置 · 0.5 天图片输入 API 验证 spike）

> 规格 ID：`m1-image-input` ｜ 里程碑：M1 第 0 步（0.5 天 spike）｜ 版本：`v1`（2026-12-27，TBD 已确认 + 已实施完成）
> 状态：**done**（TBD-0 = A / TBD-2 = A / TBD-4 = A 已由人类确认；TBD-3 按实测口径修订，见笔记 §7.1；traceability：20 通过 + 1 N/A）
> 上游：`brief.md` ｜ 下游：`design.md`（v1.1）、`tasks.md`、`traceability.md`（v1 已回填）
> 来源标注：`〔计划〕` = `docs/practice-plan.md`；`〔官方文档笔记〕` = §3.1 2026-12-27 核对（**本仓尚未编译验证，标注为候选写法**）；`〔事实〕` = `.ai/project/**` / 源码。

## 0. 任务分流（Task Router，动手前第一步）

```yaml
task_router:
  mode: normal                         # 多文件（libs.versions.toml + pipeline/ spike + docs/notes/），需探索与真机验证；单阶段 0.5 天、不改架构 → 非 Complex
  risk: medium                         # 新增依赖 + 真机导出；只写 filesDir，无权限 / 隐私风险
  ambiguity: low                       # 范围与验收由 M1 计划给定；TBD-0/2/4 已确认（A），TBD-3 按实测口径修订（见笔记 §7.1）
  architecture_impact: low             # 新增计划中的 pipeline/ 包（首个文件）；不改已有包边界与公开签名
  open_spec: optional                  # 0.5 天 spike，本 requirements 留档即可；不需要完整 OpenSpec 套件
  verification_level: standard         # 单测（若有纯逻辑）+ 构建门禁 + 真机导出证据（Standard 下媒体行为必须真机）
  packs: [android]
  tools: [workbuddy]
  profile: ok
  agent: agent_workbuddy_default       # .ai/project/model-profile.yml 中唯一 agent 块
  trust: low                           # rating_source: none → default_trust: low
  stressed_axes: [instruction_adherence, long_context_topology, tool_loop, stack_correctness, verification_rigor, change_minimality]
  oversight: OV3                       # 暴露度 medium × trust low；硬地板 ≥ OV2
  human_gates:
    - "TBD-0 新增依赖（media3-transformer / media3-effect）——stop condition #1，动手前确认"
    - "TBD-2 spike 代码去留（保留为 pipeline/ 骨架 vs 只留笔记）——动手前确认"
    - "TBD-4 无真机时的处理（是否接受仅编译验证）——若当前无设备，导出验收前确认"
  roles: [产品, 架构, 开发, 测试]
  required_skills: [android-requirements, implementation, testing]
  recommended_workflow: "Normal 车道：本 requirements → 人类确认 TBD-0/2/4 → 加依赖 + 最小 spike → 真机导出 → 写 docs/notes/m1-transformer-spike.md → Test 签收导出证据 → 回填 M1 计划差异"
  reason: "命中维度：多文件 + 新增依赖（Dependency Impact）+ 真机导出（Test Complexity）+ 依赖探索（需要 codebase exploration 与 API 验证）→ Normal；不命中跨模块 / 架构变更 / 迁移 / 多阶段 → 不升 Complex"
  open_questions:
    - "TBD-0：是否批准引入 media3-transformer 1.11.1？是否同时引入 media3-effect 1.11.1？"
    - "TBD-2：spike 代码保留为 pipeline/ 最小骨架，还是只保留笔记并删除代码？"
    - "TBD-4：当前是否有可用真机？无设备时是否接受「仅编译 + 文档结论（标注低等级证据）」？"
```

## 1. 术语

| 术语 | 含义 |
| --- | --- |
| spike | 0.5 天限时技术验证：目标是**拿到结论**（可用 API / 写法 / 行为），不是交付功能 |
| 候选写法 | 来自 `docs/practice-plan.md` §3.1 的官方文档笔记，**尚未在本仓 1.11.1 依赖下编译验证**，必须由本 spike 证实或证伪 |
| EARS | 验收标准句式：Ubiquitous / Event-driven / State-driven / Optional / Unwanted |
| 证据等级 | 实际测试 > 实际构建 > 运行时复现 > 静态分析 > 代码检查 > 推理（`.ai/references/verification-standard.md` §3） |

## 2. 需求与验收标准（EARS）

### R1 依赖与构建基线

- **R1.1（Ubiquitous）** THE SYSTEM SHALL 通过 `gradle/libs.versions.toml` 引入 `androidx.media3:media3-transformer`，版本引用现有 `media3 = "1.11.1"`，不得升级 exoplayer / session 等既有 media3 组件版本；`media3-effect` 是否同时引入由 TBD-0 决定。
  - 验收：`git diff gradle/libs.versions.toml` 仅新增需要的条目；`docs/practice-plan.md` §4 依赖说明表有对应记录（版本 / Android 支持范围 / ABI / 维护状态 / 许可证 / 理由）。
- **R1.2（Event-driven）** WHEN `bash scripts/check.sh` 执行，THE SYSTEM SHALL 保持 `assembleDebug`、现有 16 个 JVM 单测、`ktlintCheck`、`detekt`（`maxIssues = 0`）全部通过。
  - 验收：命令输出 `BUILD SUCCESSFUL`，贴进笔记「验证」节（含耗时）。

### R2 图片输入 API（`MediaItem` / `EditedMediaItem`）

- **R2.1（Ubiquitous）** THE SYSTEM SHALL 在 1.11.1 下核实静态图片输入写法：`MediaItem.Builder().setImageDurationMs(ms)`（〔官方文档笔记〕候选写法）是否存在于 1.11.1、单位是否为毫秒、语义是否为「该图片在成片中的显示时长」；若不存在或行为不同，SHALL 记录实际可用的替代写法。
- **R2.2（Ubiquitous）** THE SYSTEM SHALL 核实 `EditedMediaItem.Builder(...)` 对图片项需要的设置：`setFrameRate(fps)` 是否必需 / 可选、是否需显式设置 `durationUs` 或 `setDurationUs`；记录实际签名与验证结果（通过 / 不等价 / 不可用 + 替代）。
  - 验收（R2.1 + R2.2）：`docs/notes/m1-transformer-spike.md` 「API 核实」节逐条列出：候选写法 → 本仓编译结果（通过 / 报错原文）→ 实际可用写法（含参数单位）→ 来源标注（本仓编译 / 官方文档 / 未验证）。

### R3 多序列合成（`Composition` + `EditedMediaItemSequence`）

- **R3.1（Event-driven）** WHEN spike 构造导出输入，THE SYSTEM SHALL 用 `Composition` 至少包含 2 个序列：图片序列（3 张可区分纯色位图：红 / 绿 / 蓝，各带时长）与音频序列（1 段 `ToneLibrary` WAV）。
- **R3.2（Ubiquitous）** THE SYSTEM SHALL 核实音频序列的实际构造方式（〔官方文档笔记〕候选：`EditedMediaItemSequence.Builder.withAudioFrom(...)` 或等价写法）与 `setIsLooping` 在 1.11.1 是否存在及其语义（音频短于视频时是否循环铺满）。
- **R3.3（Optional）** IF 1.11.1 不支持音频循环（`setIsLooping` 不可用或语义不同），THEN THE SYSTEM SHALL 采用「音频时长 ≥ 视频时长」的素材（例如 `ToneLibrary` 的 `demo-e5` 12s）完成导出，并在笔记记录该限制与 M1 正式阶段的对策建议。
- **R3.4（Event-driven）** WHEN 成片被检查，THE SYSTEM SHALL 能确认 3 张图片按添加顺序出现（抽帧或逐帧色值 / 总时长 + 首尾帧色判定任一可行方式，记录所用方法）。
  - 验收（R3.1–R3.4）：笔记「导出结果」节给出每张图片设定时长、序列顺序、实际观测到的顺序证据（方法 + 结果）。

### R4 导出产物（MP4：H.264 + AAC）

- **R4.1（Ubiquitous）** THE SYSTEM SHALL 使用 `Transformer` 以 `VIDEO_H264` + `AUDIO_AAC`（〔官方文档笔记〕候选：`Transformer.Builder(context).setVideoMimeType(...) / setAudioMimeType(...)`，具体重载以编译为准）导出到 `context.filesDir/exports/` 下独立文件（文件名含时间戳或序号，避免覆盖上次结果）。
- **R4.2（Event-driven）** WHEN 导出完成，THE SYSTEM SHALL 产生的 MP4 满足：文件大小 > 0；`MediaExtractor` 能读到 2 条轨道（1 video / H.264，1 audio / AAC）；总时长与「3 张图片时长之和」一致（误差 ≤ 1 帧，30fps 下 ≈ 33ms）；可被系统播放器播放。
- **R4.3（Unwanted）** IF 上述任一条件不满足（缺轨、时长超差、无法播放），THEN THE SYSTEM SHALL 在笔记记录实测值与偏差现象（轨道列表 / MIME / KEY_DURATION / 播放器表现），并判定 M1 主路径「可用 / 需调整 / 阻塞」。
  - 验收证据：真机导出的文件（`adb shell run-as com.daydreaminger.mediaapp ls -l files/exports/` + 可拉取则 `adb exec-out run-as ... cat` 留档大小与哈希），日志输出轨道 / MIME / 时长原文。

### R5 回调、进度与取消语义

- **R5.1（Ubiquitous）** THE SYSTEM SHALL 记录 `Transformer.Listener` 在 1.11.1 的完成 / 错误回调签名与一次成功导出的实际回调序列（含 `ExportResult` 可读到的字段，如时长 / 文件大小 / 码流类型，若字段存在）。
- **R5.2（Ubiquitous）** THE SYSTEM SHALL 核实进度查询方式是否存在（〔官方文档笔记〕候选：`Transformer.getProgress(ProgressHolder)` 与 `PROGRESS_STATE_*` 常量），并在导出过程中至少取到 1 次中间进度或明确说明不可用。
- **R5.3（Unwanted）** IF 在导出进行中调用 `cancel()`，THEN THE SYSTEM SHALL 记录：回调是否触发 / 触发哪一个、错误码或异常类型、`filesDir/exports/` 下是否留下半截文件（有则记录文件名与大小，并在笔记写明 M1 正式阶段由谁清理）。
  - 验收：笔记「回调 / 进度 / 取消」节给出成功、失败（至少 1 例，如传入不存在的输入 URI 或用不可编码的非法参数）、取消（若时间盒允许）三类观察结果；未做项标注「未验证 + 原因」。

### R6 设备、素材与环境约束

- **R6.1（Ubiquitous）** THE SYSTEM SHALL 在 ≥ 1 台真机上完成导出，并在笔记记录：机型 / 品牌、Android 版本 / API 级别、构建类型（debug）、日期。
- **R6.2（Ubiquitous）** THE SYSTEM SHALL 仅使用运行时生成素材：3 张纯色 `Bitmap`（`Bitmap.createBitmap` + `Canvas`，320×240 即可，红 / 绿 / 蓝）+ `ToneLibrary.ensureDemoTracks(context)` 生成的 WAV；不向 `app/src/main/res/` 或仓库添加任何二进制素材，不申请存储权限。
- **R6.3（State-driven）** WHILE 无真机可用，THE SYSTEM SHALL 把结果标注为「仅编译验证（低等级证据：Actual Build Result）」，并列出未验证项与剩余风险，不得声称导出已验证（依 TBD-4 的结论处理）。

### R7 产出物与回写（spike 的 Done 定义）

- **R7.1（Ubiquitous）** THE SYSTEM SHALL 产出 `docs/notes/m1-transformer-spike.md`，且至少包含 7 节：
  1. 目标与环境（设备 / 系统 / 依赖版本 / 时间盒）；
  2. 依赖变更（`libs.versions.toml` 增量 + `practice-plan §4` 登记）；
  3. API 核实表（每条：候选写法 → 编译结果 → 实际写法 → 来源标注 → 备注）；
  4. 最小可编译代码片段（构造图片项 / 序列 / Composition / Transformer / 导出，可直接被 M1 复用）；
  5. 导出结果（文件路径、大小、轨道 / MIME / 时长、播放能力、耗时参考值）；
  6. 回调 / 进度 / 取消观察记录（含失败码枚举值与残留文件情况）；
  7. 结论与对 M1 的修订建议（**可用 / 需调整 / 阻塞** + `practice-plan` 需改的条目清单）。
- **R7.2（Optional）** IF 结论与 `docs/practice-plan.md` §3.1（已知限制 / 候选写法）或 §5 M1（导出管线写法）不一致，THEN THE SYSTEM SHALL 在 `docs/notes/m1-transformer-spike.md` 列出差异条目，并同步修订 `docs/practice-plan.md` 对应段落（标注修订日期，保持既有章节编号不变）。
- **R7.3（Ubiquitous）** THE SYSTEM SHALL 明确 spike 临时代码的去留（按 TBD-2 结论）：保留为 `pipeline/` 最小骨架（符合 `package-structure.md`：文件落位 / 命名 / 无 UI 依赖）或删除并在笔记保留完整片段；**不得以注释掉、`TODO` 或未引用文件的形式留在主分支**。
- **R7.4（Ubiquitous）** THE SYSTEM SHALL 回填规格：`traceability.md` 标注每条验收的验证方式与证据位置；完成后把本文件状态改为 `done`（或 `done-with-gaps` + 缺口清单），并更新 `last_verified` 相关文件（`project-rules.md` 仅当依赖 / 契约事实变化时）。
  - 验收：属于本 spike 的所有 EARS 条目在 `traceability.md` 有对应证据；`bash scripts/check.sh` 绿；笔记中的结论可被未参与者复现（命令 + 文件路径齐全）。

## 3. 非目标（Non-Goals）

- 不做 M1 正式功能（UI / 进度条 / 错误重试 / 状态机 `ExportCoordinator` / `ExportUiState`）——只做够验证 API 的最小代码。
- 不做 4 张正式测试图（渐变 / 棋盘格 / 带文字）、不做 `image/` 包（M2）。
- 不做预览（`CompositionPlayer`）、不做时间线（M3）、不做音频处理（M4）、不做性能基准与优化结论。
- 不做 `ffprobe` 接入 / 不引 FFmpeg（N4 / §7 选修才涉及）。
- 不改公开签名、不改 manifest、不加权限、不拆模块。

## 4. 约束与红线（约束清单）

| # | 约束 | 类型 | 来源 |
| --- | --- | --- | --- |
| C1 | 新增依赖须先获人类确认（TBD-0）；版本只写 `libs.versions.toml`，等于现有 media3 1.11.1 | 必须 | stop condition #1；project-rules Dependency Policy |
| C2 | 不改 `PlaybackConnection` / `PlaybackUiState` / `PlaybackService` / `ToneLibrary.ensureDemoTracks` / `QueueNavigator` / `MusicFormat` 的公开签名 | 禁止 | stop condition #5 |
| C3 | 不改 `AndroidManifest.xml`、不新增权限、不写公共存储（只写 `filesDir`） | 禁止 | stop condition #4；project-rules |
| C4 | 不往仓库添加二进制素材；图片与音频运行时生成 | 必须 | `AGENTS.md` §9 通用；R6.2 |
| C5 | 不编造 API：笔记中每条签名标来源（本仓编译 / 官方文档 / 未验证） | 必须 | `AGENTS.md` §7 硬约束 |
| C6 | 不得用模拟器结果下性能结论；只记录 1 次参考值 | 禁止 | `AGENTS.md` §8；R6.3 |
| C7 | 无真机时不得声称导出已验证；必须标注低等级证据 + 剩余风险 | 禁止 | verification-standard §3；R6.3 |
| C8 | 代码符合 `package-structure.md` / `conventions.md`：新文件落 `pipeline/`（或按 TBD-2），命名 `PascalCase.kt`，纯计算可 JVM 单测 | 必须 | `conventions.md` |
| C9 | `bash scripts/check.sh` 保持通过（含 16 个既有单测） | 必须 | `project-rules.md` Verification Policy |
| C10 | 时间盒 0.5 天；超时不扩范围，剩余项写入笔记「缺口」 | 必须 | `brief.md` §3 |

## 5. 待确认问题（TBD — 交人类决策，AI 不臆测）

| ID | 问题 | 选项（我的建议） | 是否阻塞 | 影响 |
| --- | --- | --- | --- | --- |
| **TBD-0** | 是否批准在 `gradle/libs.versions.toml` 新增 `media3-transformer`？是否同时加 `media3-effect`？ | **A（推荐）**：只加 `media3-transformer:1.11.1`（spike 只用图片 + 音频，不需要 effect 类型；`media3-effect` 留到 M2 再加）；**B**：两个一起加；**C**：暂不批准 → spike 只能做文档核对，无法编译 | **是**（stop condition #1） | 决定 spike 能否编译与真机导出；决定 `libs.versions.toml` 与 `practice-plan §4` 的改动范围 |
| **TBD-2** | spike 代码的去留？ | **A（推荐）**：保留为 `pipeline/` 最小骨架（`ExportSpike`/`ImageSequenceExport` 之类 + 纯函数可测部分，无 UI 依赖），后续 M1 在此扩写；**B**：只保留笔记代码片段，删除代码（保持仓库零试验代码） | 是（影响 `R7.3` 与文件改动清单） | 决定提交里是否出现 `pipeline/` 目录与 `key-classes.md` 是否要登记 |
| **TBD-3** | 时长容差口径：以 `MediaExtractor` 的 `KEY_DURATION` 为准、容差 ≤ 1 帧（30fps 下 33ms）是否接受？ | **A（推荐）**：接受；若设备实测超差，记录实测值并将该条标「未达标（实测 X ms）」交回 M1 计划；**B**：放宽到 ≤ 100ms（对 10–15s 成片更宽松） | 否（可在笔记里先按 A 记，超差再升级确认） | 决定 R4.2 / R3.4 的通过判定 |
| **TBD-4** | 当前是否有可用真机（机型 / API）？无设备时是否接受「仅编译 + 文档结论」？ | **A（推荐）**：有真机则按 R6.1 记录并导出；**B**：无设备 → 接受仅编译验证，标低等级证据 + 剩余风险，真机导出留待有设备时补测 | 是（若无设备则阻塞 R4 / R6.1 的验收方式） | 决定 spike 的完成度与「Done 还是 done-with-gaps」 |

> 以上 TBD 在人类回答前，本 spec 停留在 **draft**；实现阶段不得替人类选定（`AGENTS.md` §7 目标准入纪律 / `requirement-analysis` 硬约束）。

**TBD 结论（2026-12-27，人类确认，已落实施）**：

| ID | 结论 | 落地结果 |
| --- | --- | --- |
| TBD-0 | **A**：只加 `media3-transformer:1.11.1`；`media3-effect` 留到 M2（目前随 transformer 传递引入） | `gradle/libs.versions.toml` +1 行、`app/build.gradle.kts` +1 行；`practice-plan` §4 已登记状态 |
| TBD-2 | **A**：保留为 `pipeline/` 最小骨架（`StillFrameSpec` / `ImageSequenceExporter` / `SpikeRunner` + 单测） | 门禁绿；`SpikeRunner` 注释标明 spike-only；`module-map` / `key-classes` 已登记 |
| TBD-3 | 实测后按 **A** 的口径修订：时长以容器 + 视频轨为准（±1 帧），音轨与视频轨差 ≤ 1 帧；`approximateDurationMs` 只作参考 | 实测：容器/视频轨 12000ms，音频轨 11981.5ms（差 0.55 帧），`approx=11966`；偏差与决策记 notes §7.1 / traceability §4 |
| TBD-4 | **A**：有真机（HUAWEI PCT-AL10 / Android 10 / API 29） | 4 场景真机实跑 + 复跑 export；证据 `docs/evidence/m1-spike/*`（文本）；R6.3 记 N/A |

## 6. 验收场景（Given / When / Then 摘要，便于 Test 签收）

| 场景 | Given | When | Then |
| --- | --- | --- | --- |
| S1 真机导出成功 | spike 代码可编译；真机已装 debug APK；`ToneLibrary` 已生成 WAV | 触发一次导出（3 图 + 1 音频，时长如 10s） | `filesDir/exports/` 出现 ≥ 1 个新 MP4；`MediaExtractor` 读到 video(H.264) + audio(AAC)；总时长与设定差 ≤ 33ms；系统播放器能播 |
| S2 API 核实完成 | 已获 TBD-0 批准并加依赖 | 逐条编译 R2 / R3 的候选写法 | 笔记「API 核实表」每行有结论与来源标注；与 §3.1 不一致处列为差异条目 |
| S3 回调与失败路径 | 同上 | 触发一次成功 + 一次失败（非法输入） | 笔记记录回调序列与错误码；无未捕获异常导致进程崩溃（或记录崩溃即判定阻塞） |
| S4 取消（时间盒允许） | 导出进行中 | 调用 `cancel()` | 记录回调 / 是否抛异常 / 是否有残留文件与后续清理责任 |
| S5 门禁与产物 | 改动完成 | 跑 `bash scripts/check.sh` 并检查工作区 | BUILD SUCCESSFUL；改动文件清单与 TBD-2 结论一致；无注释掉的死代码 / 无 `TODO` 遗留 |
| S6 无设备兜底 | 无真机（TBD-4 = B） | 跑编译 + 文档核对 | 笔记显式标注「仅编译验证（低等级证据）」+ 未验证项 + 剩余风险；状态为 `done-with-gaps` |

## 7. Definition of Done（本 spike）

- [x] R1–R7 的验收标准逐条满足（或在 `traceability.md` 中标明未达标项及原因）——20 通过 + 1 N/A（R6.3）
- [x] `bash scripts/check.sh` 通过，且结果贴入笔记（§2；22 单测 / ktlint 0 / detekt 0）
- [x] `docs/notes/m1-transformer-spike.md` 七节齐全，签名级精度可复现
- [x] TBD-0 / TBD-2 / TBD-4 已由人类确认，结论落在笔记与提交说明里（并记入 §5 结论表）
- [x] `docs/practice-plan.md` 差异修订完成（若有）且章节号未变（§3.1 / §4 / §5 M1）
- [x] `traceability.md` 已回填证据；本文件状态更新为 `done`
- [x] 改动文件清单与 `project-rules.md` 事实一致（`module-map.md`、`key-classes.md`、`project-rules.md` 已同步）
- [x] 交付说明含：改动文件、验证命令与输出、未验证项与剩余风险、下一步（M1 正式 design / tasks 入口）

## 8. 变更记录

| 日期 | 版本 | 变更 |
| --- | --- | --- |
| 2026-12-27 | v1-draft | 初版：brief + requirements + traceability 初始化；TBD-0/2/4 待人类确认 |
| 2026-12-27 | v1 | TBD-0/2/4 人类确认（均取推荐项 A）、TBD-3 按实测口径修订；spike 实施 + 真机 4 场景取证完成；状态 → `done`；DoD 全部勾选 |
