# Tasks — m1-image-input（M1 前置 · 0.5 天图片输入 API 验证 spike）

> 每个任务可独立验证，映射到 `requirements.md` 的 R 编号与 `traceability.md`。
> 状态（2026-12-27）：**Task 1–7 全部完成**（门禁绿；真机 4 场景取证；证据见 `docs/notes/m1-transformer-spike.md`、`docs/evidence/m1-spike/`、`traceability.md` §1）。
> 实施小偏差：Task 3 的 `ExportOutcome` 增加 `NoCallback` 分支、`ExportRequest` 增加 `cancelAfterMs`（design.md §6）；Task 6 每个场景前需 `am force-stop`（笔记 §7.5）。
> 角色：开发 Dev 实施；架构 Tech Lead 审依赖 / 包落位；测试 Test 签收真机导出证据。
> 前置：TBD-0（只加 `media3-transformer`）、TBD-2（保留为 `pipeline/` 骨架）、TBD-4（有真机）已确认（2026-12-27）。
> **后续（2026-12-27 M1 正式阶段）**：Task 2 的 `StillFrameSpec` 与 Task 4 的 `SpikeRunner` / `m1_spike_mode` 钩子已删除；正式导出见 `pipeline/`（`ExportModels` / `ImageSequenceExporter` / `ExportController` 等）与 `docs/evidence/m1.md`。本文件保留为 spike 历史记录。

## Task 1：加依赖与依赖表登记（R1.1）

- Description：`gradle/libs.versions.toml` 增 `androidx-media3-transformer`（`version.ref = "media3"`，1.11.1）；`app/build.gradle.kts` 加 `implementation(libs.androidx.media3.transformer)`；`docs/practice-plan.md` §4 依赖说明表登记（版本 / 许可证 Apache-2.0 / 理由 / effect 留 M2）。
- Dependencies：无
- Acceptance Criteria：`./gradlew :app:compileDebugKotlin` 通过；`gradle/libs.versions.toml` 只新增 1 个 library 条目，无版本升级。
- Test Requirement：构建证据（编译输出）。
- Suggested Role/Skill：Dev（`implementation`）

## Task 2：纯逻辑 `StillFrameSpec` + 单测（R2 / R3.1 的纯逻辑部分 / R6.2）

- Description：新增 `pipeline/StillFrameSpec.kt`：`StillFrameSpec(argb, durationMs, name)`、`SpikeStills`（默认 3 张：红/绿/蓝，各 4000ms，320×240，30fps）、`dominantColorName(argb)`（容差分类）。新增 `StillFrameSpecTest`。
- Dependencies：Task 1
- Acceptance Criteria：默认规格 3 张、颜色互异、时长合计 12000ms；`dominantColorName` 对纯色与偏移色正确分类、对未知色回 `other`；`durationMs <= 0` 抛 `IllegalArgumentException`。
- Test Requirement：JVM 单测（`./gradlew :app:testDebugUnitTest --tests "*StillFrameSpecTest"`）。
- Suggested Role/Skill：Dev（`implementation` / `android-test-gen`）

## Task 3：`ImageSequenceExporter`（静帧生成 → Composition → Transformer → probe）（R2 / R3 / R4 / R5）

- Description：新增 `pipeline/ImageSequenceExporter.kt`（文件级 `@OptIn(UnstableApi::class)`）：`ExportRequest`、`ExportOutcome`（`Completed(ExportResult)` / `Failed(ExportException)`）、`export(context, request)`（主线程构造 `Transformer` 并 `start(composition, path)`，回调经 `suspendCancellableCoroutine` 恢复）、`ensureStillFrames`（PNG 写 `filesDir/spike-stills/`）、`probe`（`MediaExtractor` 轨道 / MIME / `KEY_DURATION` + `MediaMetadataRetriever` 容器时长与 3 个采样时刻中心像素）。全部走 `javap` 已核实的签名（design §4），不自造 API。
- Dependencies：Task 1、Task 2
- Acceptance Criteria：编译通过（`compileDebugKotlin`）；无 `ui/` 或 `playback/` 依赖；`@UnstableApi` 用法只出现在 `pipeline/`。
- Test Requirement：编译证据 + Task 6 真机导出。
- Suggested Role/Skill：Dev（`implementation` / `android-feature-dev`）

## Task 4：`SpikeRunner` + MainActivity 触发钩子（R6.2 / R7.3）

- Description：新增 `pipeline/SpikeRunner.kt`：按 `mode` 跑 `export` / `loop` / `error` / `cancel`，写 Logcat（tag `M1Spike`）与 `filesDir/exports/spike-report.txt`；`MainActivity` 内容块内加约 5 行：读 `intent` 的 `m1_spike_mode` 非空时 `LaunchedEffect { SpikeRunner.run(context, mode) }`。不加任何 UI、不加权限、不改 manifest。
- Dependencies：Task 3
- Acceptance Criteria：`adb shell am start -n com.daydreaminger.mediaapp/.MainActivity --es m1_spike_mode export` 能触发导出；无 extra 时行为与现在完全一致（M0 界面不变）。
- Test Requirement：`bash scripts/check.sh` 通过（含既有 16 测 + 新单测）+ 真机触发验证。
- Suggested Role/Skill：Dev（`implementation`）

## Task 5：编译与门禁（R1.2）

- Description：跑 `bash scripts/check.sh`（assembleDebug + testDebugUnitTest + ktlint + detekt），处理格式 / 静态分析问题（kdoc、行长 120、detekt 圈复杂度 / 方法长度等）。
- Dependencies：Task 2–4
- Acceptance Criteria：`BUILD SUCCESSFUL`；`testDebugUnitTest` 例数 = 16 + 新增数；detekt `maxIssues = 0`。
- Test Requirement：门禁输出贴入笔记 §2 / §验证。
- Suggested Role/Skill：Dev（`testing` / `android-test-gen`）

## Task 6：真机跑 4 个场景并取证（R3.2–R3.4 / R4.2–R4.3 / R5.1–R5.3 / R6.1）

- Description：`adb -s 192.168.1.151:5555 install -r app/build/outputs/apk/debug/app-debug.apk`；依次 `am start ... --es m1_spike_mode {export|loop|error|cancel}`；采集：logcat（`adb logcat -d -s M1Spike`）、报告文件（`adb shell run-as com.daydreaminger.mediaapp cat files/exports/spike-report.txt`）、输出目录（`ls -l files/exports/`）。另用系统播放器人工确认 `export` 成片可播。
- Dependencies：Task 5
- Acceptance Criteria：`export`：2 轨（video/avc + audio/mp4a-latm）、容器时长 12000ms ± 33ms、采样帧中心色 = 红 / 绿 / 蓝；`loop` / `error` / `cancel` 结果被如实记录（含失败 / 意外也要记）；设备信息（型号 / Android 版本 / API）入报告。
- Test Requirement：真机运行证据（logcat + 报告 + 目录清单）；Test 签收（逐条对照 R4 / R5）。
- Suggested Role/Skill：Test（`android-e2e-acceptance`）

## Task 7：笔记、计划修订与规格回填（R7.1–R7.4）

- Description：写 `docs/notes/m1-transformer-spike.md` 七节（环境 / 依赖变更 / API 核实表 / 最小代码 / 导出结果 / 回调进度取消 / 结论与修订建议）；按结论修订 `docs/practice-plan.md` §3.1 / §5 M1（如有差异）；更新 `traceability.md`（证据位置 + 状态）、`requirements.md`（状态 → done / done-with-gaps）、`module-map.md` / `key-classes.md`（`pipeline/` 由规划改已存在 + 新公开符号）、`project-rules.md`（依赖事实）。
- Dependencies：Task 6
- Acceptance Criteria：笔记七节齐全、每条签名标来源；修改的 `.ai/project` 事实与代码一致；`bash scripts/check.sh` 仍绿。
- Test Requirement：review 证据（`git diff --stat` + 门禁输出）。
- Suggested Role/Skill：Dev（`review` / `android-quality-release`）
