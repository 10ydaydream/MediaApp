# Design — m1-image-input（M1 前置 · 0.5 天图片输入 API 验证 spike）

> 版本：`v1.1`（2026-12-27，TBD-0/2/4 已由人类确认：**只加 `media3-transformer:1.11.1`**、**spike 代码保留为 `pipeline/` 最小骨架**、**有真机**；同日完成实施与真机取证，实施偏差见 §6）
> 上游：`brief.md`、`requirements.md` ｜ 下游：`tasks.md`、`traceability.md`
> API 事实来源：本机 Gradle 缓存中 `media3-transformer-1.11.1.aar` / `media3-common-1.11.1.aar` 的 `javap -public` 输出（见 `docs/notes/m1-transformer-spike.md` §3）；官方文档笔记见 `docs/practice-plan.md` §3.1。

## 1. Architecture / 架构

新增 `pipeline/` 包（规划中的第一个文件落位），只依赖 Media3 Transformer + `library/ToneLibrary`：

```text
pipeline/
├── StillFrameSpec.kt          # 纯数据 + 纯函数（无 Android 依赖，JVM 单测）
├── ImageSequenceExporter.kt   # Android / Media3 编排：生成静帧 → Composition → Transformer → 取证 probe
└── SpikeRunner.kt             # spike 专用：按 mode 跑场景 + 写 logcat / 报告文件（M1 正式阶段删除或收编）
MainActivity.kt                # +约 5 行 spike 触发钩子（intent extra；M1 正式阶段由导出页替换）
```

- `StillFrameSpec`：`data class StillFrameSpec(argb: Int, durationMs: Long, name: String)` + `SpikeStills`（默认 3 张：红 / 绿 / 蓝，各 4000ms，320×240，30fps）+ 纯函数 `dominantColorName(argb)`（取证用：把抽帧像素分类回 red/green/blue/other，带 H.264 色偏容差）。
- `ImageSequenceExporter`：`suspend fun export(context, request): ExportOutcome`；`ExportRequest`（audioFile、outputFile、specs、frameRate、audioLooping）；`ExportOutcome`（`Completed(ExportResult)` / `Failed(ExportException)`）；同文件内 `probe(context, file): MediaProbe`（`MediaExtractor` 读轨道 / MIME / 时长 + `MediaMetadataRetriever` 读容器时长与关键帧中心像素）。
- `SpikeRunner`：按 `mode`（`export` / `loop` / `error` / `cancel`）组织场景、写日志（tag `M1Spike`）与 `filesDir/exports/spike-report.txt`。

## 2. Data Flow / 数据流

```text
adb shell am start -n com.daydreaminger.mediaapp/.MainActivity --es m1_spike_mode export
（每个场景前先 adb shell am force-stop com.daydreaminger.mediaapp，原因见笔记 §7.5）
        ↓
MainActivity（Compose LaunchedEffect，spikeMode != null 时）
        ↓
SpikeRunner.run(context, mode)                      [Dispatchers.IO]
        ├─ ToneLibrary.ensureDemoTracks(context)   → filesDir/demo-audio/*.wav（既有）
        ├─ ImageSequenceExporter.export(...)
        │     ├─ ensureStillFrames()               → filesDir/spike-stills/still-0..2.png（运行时生成）
        │     ├─ buildComposition()                → EditedMediaItemSequence.withVideoFrom(images)
        │     │                                        + withAudioFrom(audio)[.buildUpon().setIsLooping(loop)]
        │     │                                     → Composition(sequences)
        │     ├─ Transformer.Builder(context)
        │     │     .setVideoMimeType(VIDEO_H264).setAudioMimeType(AUDIO_AAC).addListener(...)
        │     │     .build() → start(composition, outputPath)   [主线程构造 + start]
        │     │     ├─ 进度轮询（可选，仅日志）：transformer.getProgress(ProgressHolder())
        │     │     └─ onCompleted / onError → resume 协程（ExportOutcome）
        │     └─ outputFile = filesDir/exports/spike-<mode>-<ts>.mp4
        ├─ probe(outputFile)                       → 轨道 / MIME / 时长 / 抽帧中心色（3 个采样点）
        └─ 写 logcat + filesDir/exports/spike-report.txt
```

线程模型：`Transformer` 在**主线程**（`Dispatchers.Main.immediate`）构造并 `start`；慢操作（静帧 PNG 写盘、probe）在 `Dispatchers.IO`；监听器回调在主 looper，`suspendCancellableCoroutine` 恢复协程。取消场景在 `start` 后 `delay(300ms)` 调 `transformer.cancel()`，观察回调并记录 `onError` 的错误码 / 是否触发。

## 3. Module Changes / 模块变更

| 文件 | 变更 | 说明 |
| --- | --- | --- |
| `gradle/libs.versions.toml` | add | `androidx-media3-transformer = { group = "androidx.media3", name = "media3-transformer", version.ref = "media3" }`（只加 transformer，TBD-0） |
| `app/build.gradle.kts` | modify | `implementation(libs.androidx.media3.transformer)` |
| `app/src/main/java/com/daydreaminger/mediaapp/pipeline/StillFrameSpec.kt` | add | 纯模型 + 默认规格 + `dominantColorName`（JVM 可测） |
| `app/src/main/java/com/daydreaminger/mediaapp/pipeline/ImageSequenceExporter.kt` | add | 导出编排（静帧生成 → Composition → Transformer）+ `probe` 取证 |
| `app/src/main/java/com/daydreaminger/mediaapp/pipeline/SpikeRunner.kt` | add | spike 场景编排（export / loop / error / cancel）+ 报告落盘 |
| `app/src/main/java/com/daydreaminger/mediaapp/MainActivity.kt` | modify | spike 触发钩子（intent extra `m1_spike` / `m1_spike_mode`），约 5 行 |
| `app/src/test/java/com/daydreaminger/mediaapp/pipeline/StillFrameSpecTest.kt` | add | 纯函数单测（默认规格、时长合计、颜色分类含容差） |
| `docs/notes/m1-transformer-spike.md` | add | 七节结论笔记 |
| `docs/practice-plan.md` | modify | §4 依赖表登记 transformer；§3.1 / §5 M1 按实测修订（如有差异） |
| `.ai/project/references/{module-map,key-classes}.md` | modify | `pipeline/` 由「规划」改「已存在（spike 骨架）」，登记新公开符号 |
| `.ai/project/specs/m1-image-input/{requirements,traceability}.md` | modify | 状态 / 证据回填 |

不改：`AndroidManifest.xml`、权限、`playback/**`、`library/**`、`ui/**` 与所有既有公开签名。

## 4. API Design / 接口设计（媒体 1.11.1 实际签名，均经 `javap` 核实）

```kotlin
// media3-common 1.11.1
MediaItem.Builder().setUri(uri).setImageDurationMs(4000L)          // 存在（long，毫秒）

// media3-transformer 1.11.1（@UnstableApi）
EditedMediaItem.Builder(mediaItem).setFrameRate(30).build()        // setFrameRate(int) 存在；setDurationUs(long) 也存在（本 spike 不设）
EditedMediaItemSequence.withVideoFrom(List<EditedMediaItem>)       // 静态工厂（3 张图）
EditedMediaItemSequence.withAudioFrom(List<EditedMediaItem>)       // 静态工厂
EditedMediaItemSequence.withAudioFrom(items).buildUpon().setIsLooping(true).build()  // Builder 有 setIsLooping(boolean) / addGap(long)
Composition.Builder(imageSequence, audioSequence).build()          // 或 Composition.Builder(List<EditedMediaItemSequence>)

Transformer.Builder(context)
    .setVideoMimeType(MimeTypes.VIDEO_H264)                        // 常量存在（media3-common MimeTypes）
    .setAudioMimeType(MimeTypes.AUDIO_AAC)
    .addListener(listener)                                         // Listener: onCompleted(Composition, ExportResult) / onError(Composition, ExportResult, ExportException) / onFallbackApplied(...)
    .build()
transformer.start(composition, outputPath /* String */)            // 重载：start(Composition|EditedMediaItem|MediaItem, String)
transformer.getProgress(ProgressHolder())                          // 返回 PROGRESS_STATE_*（NOT_STARTED/WAITING_FOR_AVAILABILITY/AVAILABLE/UNAVAILABLE）
transformer.cancel()
// ExportResult：durationMs / approximateDurationMs / fileSizeBytes / videoMimeType / audioMimeType / width / height / videoFrameCount / ...
// ExportException：errorCode + getErrorCodeName()；常量中无 CANCELLED（取消时回调待真机实测记录）
```

**约定**：所有 `@UnstableApi` 用法集中在这两个 `pipeline/` 文件，文件级加 `@androidx.annotation.OptIn(UnstableApi::class)`；`ui/` 不接触任何 Media3 类型。

**场景参数（`SpikeRunner`）**：

| mode | 图片序列 | 音频 | 预期 / 目的 |
| --- | --- | --- | --- |
| `export`（主） | 3 图 × 4000ms = 12s，红/绿/蓝 320×240 @30fps | `demo-e5` 12s（不循环） | 2 轨（H.264 + AAC）、时长 ≈ 12s（≤ 33ms）、抽帧 2s/6s/10s 中心色 = 红 / 绿 / 蓝 |
| `loop` | 同上 | `demo-a4` 6s + `setIsLooping(true)` | 验证 `setIsLooping` 语义：音频循环铺满 12s 是否成立 |
| `error` | 输入指向不存在的文件 | — | 观察 `onError` 的 `errorCode` / 名称（R5.3 / S3） |
| `cancel` | 同 `export`，`start` 后 300ms `cancel()` | — | 观察回调 / 异常 / 输出目录是否残留半截文件 |

## 5. Cross-cutting / 横切

- **权限 / 存储**：只写 `filesDir/spike-stills/`、`filesDir/exports/`；不新增权限、不写公共存储。
- **性能**：只记录一次耗时参考值（`SystemClock.elapsedRealtime` 包裹 `start`→回调），**不写性能结论**；真机单设备（TBD-4 = 有真机）。
- **错误处理**：`ExportOutcome.Failed` 携带 `ExportException.errorCode` + `getErrorCodeName()`；`SpikeRunner` 捕获其他异常写入报告（不吞：logcat + 报告文件都写）。
- **可观测**：Logcat tag `M1Spike`；报告文件 `filesDir/exports/spike-report.txt`（`adb shell run-as com.daydreaminger.mediaapp cat files/exports/spike-report.txt`）。
- **兼容性**：minSdk 23 无变化；Transformer 走设备硬编码器（H.264 / AAC），编码器能力由设备决定（记录设备 `Build.MANUFACTURER / MODEL / VERSION.SDK_INT`）。
- **测试策略**：`StillFrameSpecTest` 覆盖纯函数（JVM，无需设备）；平台导出用真机 `adb` 验证（证据写 `docs/notes/m1-transformer-spike.md`）。
- **回滚**：仅新增文件 + 2 行构建配置 + MainActivity 钩子；回滚 = 删除 `pipeline/` 两文件、撤钩子、回退依赖行。

## 6. 实施校准（2026-12-27，实测 vs v1）

依据 `docs/notes/m1-transformer-spike.md`（真机 HUAWEI PCT-AL10 / Android 10 / API 29）：

| 项 | v1 写法 | 实际落地 | 原因 / 证据 |
| --- | --- | --- | --- |
| `ExportOutcome` | `Completed` / `Failed` | 增加 `NoCallback(elapsedMs)` | `cancel()` 后 15s 内无 `onCompleted` / `onError`（笔记 §6.3）；异步边界需要「无回调」结果 |
| `ExportRequest` | `audioFile / outputFile / specs / frameRate / audioLooping` | 增加 `cancelAfterMs: Long?` | `cancel` 场景需要在 `start` 后定时 `cancel()`（笔记 §6.3） |
| 触发命令 | `--ez m1_spike true --es m1_spike_mode export` | 只需 `--es m1_spike_mode <mode>`，且每场景前 `am force-stop` | EMUI 热启动不回调 `onNewIntent`（笔记 §7.5） |
| `ExportResult` 字段 | 列了 `durationMs` | 用 `approximateDurationMs` | `durationMs` 在 1.11.1 已 `@Deprecated`（编译告警），且是约值（11966 vs 容器 12000） |
| 失败路径 `ExportResult` | 未约定 | `Failed.partialResult` 可为 `null`，非空时字段是哨兵（-1 / `Long.MIN_VALUE`） | 笔记 §6.2；UI 不得直接展示 |
| 导出时长口径 | 「时长误差 ≤ 1 帧」 | 容器 + 视频轨 = 各图时长之和 ±1 帧；音轨与视频轨差 ≤ 1 帧 | 音频轨 11981.5ms（差 0.55 帧），视频轨与容器精确 12000ms（笔记 §7.1） |
| `probe` 抽帧 | `MediaMetadataRetriever` 中心像素 | 实际生效：2s/6s/10s 得红/绿/蓝（YUV→RGB 漂移由 `dominantColorName` 容差吸收） | 笔记 §5.1 |
| 线程模型 | `Transformer` 主线程构造 + `start` | 维持（`Dispatchers.Main.immediate`）；轮询 / 取消协程同作用域；静帧与 `probe` 在 IO | 笔记 §4 |
| 门禁 | 16 单测 + ktlint + detekt | 22 单测（+`StillFrameSpecTest` 6）+ ktlint 0 + detekt 0 | 笔记 §2 |
