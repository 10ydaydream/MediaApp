# Traceability — m1-image-input（需求 → 落点 → 验证 → 证据）

> 规格：`m1-image-input` ｜ 版本：`v1-draft`（2026-12-27，随 requirements 初始化）
> 状态说明：`待验证` = 尚未执行；`已通过` = 证据已落文件；`未达标` = 实测不符合，需记录偏差与决策；`N/A` = 按 TBD 结论裁剪。
> 每条最终须在「证据位置」给出**可复现路径**（笔记章节 / 命令 / 文件），不得只写「已验证」。

## 1. 需求 → 落点 → 验证矩阵

| 需求 ID | 验收摘要 | 落点模块 / 文件（预期） | 验证方式 | 证据位置（待填） | 状态 |
| --- | --- | --- | --- | --- | --- |
| R1.1 | 仅经 `libs.versions.toml` 加 `media3-transformer`（1.11.1），不升级既有组件；§4 依赖表登记 | `gradle/libs.versions.toml`；`docs/practice-plan.md` §4 | `git diff gradle/libs.versions.toml` + 人工 review 依赖表 | — | 待验证 |
| R1.2 | `check.sh` 全绿（assembleDebug + 16 单测 + ktlint + detekt） | 全仓 | `bash scripts/check.sh` | `docs/notes/m1-transformer-spike.md` §2 / §「验证」 | 待验证 |
| R2.1 | `MediaItem.setImageDurationMs` 在 1.11.1 的存在性 / 单位 / 语义 | `docs/notes/m1-transformer-spike.md` §3；spike 代码（TBD-2 去留） | 编译（实际构建证据）+ 真机导出行为 | 笔记 §3 API 核实表（含编译输出片段） | 待验证 |
| R2.2 | `EditedMediaItem.setFrameRate` 是否必需；`durationUs` 设置方式 | 同 R2.1 | 编译 + 导出结果核对 | 笔记 §3、§4 | 待验证 |
| R3.1 | `Composition` 含 2 个 `EditedMediaItemSequence`（3 图 + 1 音频） | spike 代码（`pipeline/` 或临时文件，见 TBD-2） | 编译 + 真机导出 | 笔记 §4 代码片段、§5 导出结果 | 待验证 |
| R3.2 | 音频序列构造方式 + `setIsLooping` 是否存在 / 语义 | 笔记 §3、spike 代码 | 编译 + 导出行为 | 笔记 §3 | 待验证 |
| R3.3 | 无循环时改用「音频 ≥ 视频时长」素材（如 `demo-e5` 12s） | spike 代码；复用 `playback/../library/ToneLibrary.kt`（不改其签名） | 真机导出时长核对 | 笔记 §3 / §5 | 待验证（依赖 R3.2 结论） |
| R3.4 | 成片中 3 张图顺序正确（红→绿→蓝） | 导出 MP4 | 抽帧色值 / 首尾帧色判定（记录方法） | 笔记 §5 顺序证据 | 待验证 |
| R4.1 | `Transformer` 以 H.264 + AAC 导出到 `filesDir/exports/` 独立文件 | spike 代码 | 编译 + `adb shell run-as com.daydreaminger.mediaapp ls -l files/exports/` | 笔记 §5（文件路径 / 大小） | 待验证 |
| R4.2 | 导出文件：大小 > 0、2 条轨道（H.264 / AAC）、总时长误差 ≤ 1 帧、系统播放器可播 | 导出 MP4（真机） | `MediaExtractor` 读轨道与 `KEY_DURATION`（app 内日志或 adb）+ 真机播放器手播 | 笔记 §5（轨道 / MIME / 时长原文）+ 真机播放记录 | 待验证 |
| R4.3 | 不满足上述条件时记录实测值与偏差并判定「可用 / 需调整 / 阻塞」 | 笔记 §5、§7 | 人工核对笔记内容 | 笔记 §5 / §7 | 待验证（仅失败时触发） |
| R5.1 | `Transformer.Listener` 回调签名 + 成功路径回调序列 + `ExportResult` 字段 | 笔记 §6；spike 代码日志 | 真机运行日志（`adb logcat`） | 笔记 §6 回调记录 | 待验证 |
| R5.2 | 进度查询（`getProgress` / `PROGRESS_STATE_*`）可用性或明确说明不可用 | 笔记 §6 | 日志 / 编译证据 | 笔记 §6 | 待验证 |
| R5.3 | `cancel()` 行为：回调 / 异常 / 残留文件 | 笔记 §6 | 真机运行 + 目录检查 | 笔记 §6、§5 残留记录 | 待验证（时间盒允许时） |
| R6.1 | 真机机型 / Android 版本 / API / 构建类型 / 日期 | 笔记 §1 | 人工核对记录 | 笔记 §1 | 待验证 |
| R6.2 | 仅运行时生成素材（3 张纯色 Bitmap + `ToneLibrary` WAV），无二进制入库、无新权限 | spike 代码；`git status` | 代码走查 + `git status` / `git diff --stat` 无二进制 | 笔记 §4 + 提交 diff | 待验证 |
| R6.3 | 无真机时标注「仅编译验证（低等级证据）+ 剩余风险」，不得声称导出已验证 | 笔记 §1 / §6 / §7 | 文字核对（对照 verification-standard §3） | 笔记 §1 / §7 | 待验证（仅 TBD-4=B 时触发） |
| R7.1 | `docs/notes/m1-transformer-spike.md` 七节齐全 | `docs/notes/m1-transformer-spike.md` | 人工 checklist（七节逐项） | 笔记全文 | 待验证 |
| R7.2 | 与 §3.1 / §5 M1 不一致处列差异并修订 `practice-plan`（章节号不变） | `docs/practice-plan.md` §3.1 / §5 M1 | `git diff docs/practice-plan.md` | 提交 diff + 笔记 §7 差异条目 | 待验证（条件触发） |
| R7.3 | spike 代码按 TBD-2 处理：保留为 `pipeline/` 最小骨架或删除；无死代码 / `TODO` 遗留 | `pipeline/`（若 A）或仅笔记（若 B） | `git show --stat` + 走查提交内容 | 提交 diff | 待验证 |
| R7.4 | 回填本表 + 更新 requirements 状态；门禁绿；`module-map` / `key-classes` 若事实变化同步 | `traceability.md`、`requirements.md`、`.ai/project/references/*` | 文件核对 + `bash scripts/check.sh` | 本文件「状态」列 + 提交 | 待验证 |

**统计**：共 21 条验收项（R1: 2｜R2: 2｜R3: 4｜R4: 3｜R5: 3｜R6: 3｜R7: 4）；当前全部为「待验证」，其中 5 条为条件触发（R3.3 依赖 R3.2 结论、R4.3 仅失败时、R5.3 时间盒允许时、R6.3 仅 TBD-4=B 时、R7.2 与计划不一致时）。

## 2. 待下游补充的映射（design / tasks 产出后回填）

| 项目 | 负责技能 | 产出 | 状态 |
| --- | --- | --- | --- |
| 设计：`pipeline/` 内文件落位、类名与职责、依赖方向 | `android-architecture` | `.ai/project/specs/m1-image-input/design.md` | 待 TBD-0/2 确认后补 |
| 任务拆分：≤ 0.5 天的原子任务 + 验收 + 建议技能 | `task-breakdown` | `.ai/project/specs/m1-image-input/tasks.md` | 待 design 后补 |
| 测试计划：真机步骤 + 命令 + 证据表模板 | `testing` / `android-test-gen` | 本文件 §1 证据列 / `test-plan`（可选） | 实施阶段补 |

## 3. 覆盖缺口与风险

| 缺口 | 说明 | 处置 |
| --- | --- | --- |
| 无自动化测试覆盖导出行为 | Transformer / MediaExtractor 为平台 API，JVM 单测无法覆盖；无 instrumentation 环境（未接入 `androidTest`） | 以真机日志 + 导出文件为证据（R4 / R5）；如实标注证据等级；不写「自动化已验证」 |
| `setIsLooping` 行为未知 | 1.11.1 是否存在 / 是否循环铺满尚未验证 | R3.2 / R3.3 兜底：改用 12s 音频 `demo-e5` |
| 单设备结论 | 只在 1 台真机验证（时间盒 0.5 天） | 笔记标注设备；多机型兼容性留给 M6（§15 表） |
| 性能仅参考值 | 只记录 1 次耗时 / 文件大小，不足以构成性能结论 | 笔记标「参考值」；性能基线与 P50/P95 留 M6 |
| 预览（`CompositionPlayer`）未验证 | 属 M3 范围 | 明确 out of scope；若编译时顺手看到 API 变化，记一句不算验收 |

## 4. 更新记录

| 日期 | 变更 |
| --- | --- |
| 2026-12-27 | 初始化：21 条验收项映射到预期落点 / 验证方式 / 证据位置（全部待验证）；列出下游待补 3 项与 5 个缺口 |
