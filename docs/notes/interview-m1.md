# 面试卡 · M1（最小合成导出：图片序列 + 音频 → MP4）

> 用法：脱稿自测；答不上的写进「缺口」并排进下周。证据：`docs/evidence/m1.md`、`docs/notes/m1-transformer-spike.md`、`docs/evidence/m1/ui-walkthrough.txt`。
> 设备口径：HUAWEI PCT-AL10 / Android 10 / API 29；12s、640×360@30、4 图×3s + 12s WAV。

## Q1 `ExportResult` 的时长口径怎么定？为什么不能用 `approximateDurationMs` 当验收依据？

**回答骨架**

- 验收看**容器时长与两条轨道的实际时长**（`MediaExtractor` 读 track duration），不看回调里的约值：`approximateDurationMs` 实测 11966，而容器/视频轨是 12000（短约 1 帧），只能作参考。
- 预期口径：容器/视频轨 = 各图时长之和（±1 帧）；音频轨与视频轨差 ≤ 1 帧（实测音频轨 11.981s，差 18.5ms ≈ 0.55 帧，来自 AAC encoder delay/primer）。
- 拿不到轨道的场景（失败回调）更不能用：失败时回调里的 `ExportResult` 是哨兵值（`-1` / `Long.MIN_VALUE`），直接展示会出错。
- 图片项时长与帧率由谁决定：`MediaItem.Builder().setImageDurationMs(ms)` + `EditedMediaItem.Builder(item).setFrameRate(fps)`；不要另行硬设 `EditedMediaItem` 的 duration。3 图×4s@30fps → 恰 360 帧。

**本仓证据**：`docs/evidence/m1.md` §2 / §4（`ExportProbe.tracks` / `containerDurationMs` 核对）；`m1-transformer-spike.md` §5.1。

**缺口**：`videoFrameCount` 偶发少 1–3 帧（~1%，帧间隔 33.3→66.7ms，容器/轨道时长不变）根因未定，断言用 ±1% 容差；待 M6 多机型对照。

## Q2 `Transformer.cancel()` 的真实语义是什么？为什么取消必须由调用方自己收尾？

**回答骨架**

- 实测：`cancel()` **不回调** `onCompleted` / `onError`；`getProgress()` 之后返回 `PROGRESS_STATE_NOT_STARTED`，`holder.progress` 是陈旧值；输出目录会留下 0 字节文件。
- 所以取消语义必须自管：停轮询 → `transformer.cancel()` → 删 0 字节输出 → 状态直接置 `CANCELLED`，不等回调；本仓放在协程取消的 `NonCancellable` 块里完成，保证删文件不被取消打断。
- 进度同理：导出期 `getProgress` 停在 99，完成由调用方置 100；轮询间隔约 300ms。
- 错误路径：输入文件不存在 → 231ms 回调 `errorCode=2005 / ERROR_CODE_IO_FILE_NOT_FOUND`；`ExportException.message` 是底层英文，必须经 `ExportErrorMessages` 映射成用户文案，且不生成输出文件。
- 补充：`Listener` 用 `addListener`；本仓场景未观察到 `onFallbackApplied`。

**本仓证据**：`m1-transformer-spike.md` §6 / §7；`docs/evidence/m1.md` §2（`m1_cancel` / `m1_error` 场景）；`pipeline/ExportController.kt`、`pipeline/ExportErrorMessages.kt`。

**缺口**：错误码只实测了 2005（文件不存在）与前置参数校验失败；其他 `ExportException` 错误码未逐一映射验证。

## Q3 图片 + 音频怎么组成一次导出？音频比视频短怎么办？失败/取消时 UI 怎么保证可重试？

**回答骨架**

- 结构：图片项用 `MediaItem.setImageDurationMs` + `EditedMediaItem.setFrameRate` 构造；`EditedMediaItemSequence.withVideoFrom(图片列表)` 串图片，另一条 `withAudioFrom(audio)` 配音频；`Composition` 交给 `Transformer`，`setVideoMimeType(VIDEO_H264)` + `setAudioMimeType(AUDIO_AAC)` 输出到 `filesDir/exports/`。
- 音频短于视频：`EditedMediaItemSequence.Builder.buildUpon().setIsLooping(true)` 实测能把 6s 音频铺满 12s 视频。
- 编码器：H.264 走设备硬编（`OMX.hisi.video.encoder.avc`），AAC 走 `c2.android.aac.encoder`。
- UI 状态机：`ExportController` 暴露 `StateFlow<ExportUiState>`（IDLE / RUNNING / SUCCEEDED / FAILED / CANCELLED），`ExportPanel` 只渲染状态；取消后删残留、状态回 `CANCELLED` 可重试；失败给映射后的中文文案。
- 文件外发：`FileProvider` + `ACTION_VIEW` 授权读，只暴露 `exports/`，不申请存储权限；实测进系统选择器（`HwResolverActivity`）。
- 工程：纯逻辑（命名 / 错误文案 / 格式化 / 模型）18 个 JVM 单测，`scripts/check.sh` 全绿；真机取证走 debug-only `ScenarioActivity`（6 场景）。

**本仓证据**：`docs/evidence/m1.md` §2–§3；`docs/evidence/m1/ui-walkthrough.txt`；`pipeline/ImageSequenceExporter.kt`、`pipeline/ExportController.kt`、`pipeline/ExportIntents.kt`。

**缺口**：UI 五态无自动化（Compose 测试 / Roborazzi 未引）；`onFallbackApplied` 未触发过；单机型数据。

## 自评（2026-12-27）

| 问题 | 自评 | 下一步 |
| --- | --- | --- |
| Q1 时长口径 + 图片项时长/帧率 | 能脱稿 + 有数字 | 记住「为什么剪不掉那 18.5ms」：AAC priming / 编码延迟，在容差内 |
| Q2 取消 / 进度 / 错误码语义 | 能讲清 + 有场景证据 | 补 1–2 个其他错误码的映射验证（如编解码器不支持） |
| Q3 合成装配 + UI 状态机 + 文件外发 | 能讲清 | Roborazzi 截图基线（§19 阶段 2/3 后）补 UI 自动化 |
