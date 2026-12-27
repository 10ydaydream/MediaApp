# M1 前置 spike 笔记：图片序列 + 音频 → MP4（media3-transformer 1.11.1）

> 日期：2026-12-27 ｜ 规格：`.ai/project/specs/m1-image-input/`（`brief.md` / `requirements.md` / `design.md` / `tasks.md` / `traceability.md`）
> 目的：用 0.5 天买掉 M1 的 API 不确定性——确认 1.11.1 上「图片输入 + `Composition` + 导出 + 回调/进度/取消/错误码」的真实行为，反推修订 `docs/practice-plan.md` §3.1 / §4 / §5 M1。
> 证据目录：`docs/evidence/m1-spike/`（文本证据：`spike-report.txt`、`logcat-export-final.txt`、`device-files.txt`；成片 MP4 与播放器截图**不入库**——`R6.2` 二进制素材禁令，按 §1 命令可在真机复现，成片 md5 记在 §5.3）。

## 1. 环境

| 项 | 值 |
| --- | --- |
| 真机 | HUAWEI PCT-AL10（`PCT-AL10`，HarmonyOS/EMUI 14，arm64-v8a） |
| Android | 10（API 29） |
| 连接方式 | 无线 adb `192.168.1.151:5555`（无 USB 供电，息屏 30s 后自动锁屏） |
| 构建 | AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / minSdk 23 / Gradle 8.13 / JDK 17 target |
| media3 | 1.11.1（`media3-exoplayer` / `media3-session` 既有；本次只加 `media3-transformer`） |
| APK | debug，13,628,142 字节（final 构建） |
| 库路径 | `GRADLE_USER_HOME=D:\android\.gradle`（API 核实用的 AAR 从这里取） |

**取证命令**（每个场景都要先 `force-stop`，原因见 §7.6）：

```bash
adb -s 192.168.1.151:5555 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 192.168.1.151:5555 shell am force-stop com.daydreaminger.mediaapp
adb -s 192.168.1.151:5555 logcat -c
adb -s 192.168.1.151:5555 shell am start -n com.daydreaminger.mediaapp/.MainActivity --es m1_spike_mode export
adb -s 192.168.1.151:5555 logcat -d -s M1Spike
adb -s 192.168.1.151:5555 exec-out run-as com.daydreaminger.mediaapp cat files/exports/spike-report.txt
```

`m1_spike_mode` ∈ `export`（主场景）/ `loop` / `error` / `cancel`；结果同时写 logcat（tag `M1Spike`）与 `filesDir/exports/spike-report.txt`（追加写）。

## 2. 依赖变更与门禁

| 文件 | 变更 |
| --- | --- |
| `gradle/libs.versions.toml` | 新增 `androidx-media3-transformer = { group = "androidx.media3", name = "media3-transformer", version.ref = "media3" }`（仅 1 行；无版本升级） |
| `app/build.gradle.kts` | 新增 `implementation(libs.androidx.media3.transformer)`（1 行） |
| 传递依赖（解析结果） | `media3-common` / `media3-container` / `media3-database` / `media3-datasource` / `media3-decoder` / `media3-effect` / `media3-extractor` / `media3-muxer` 同 1.11.1；**未**显式声明 `media3-effect`（随 transformer 传递进来，M2 再按需直接引） |

**门禁**（`bash scripts/check.sh`，最终代码）：`BUILD SUCCESSFUL`（assembleDebug + testDebugUnitTest + ktlintCheck + detekt）

- 单测 22 例全绿：`QueueNavigatorTest` 10 + `MusicFormatTest` 6 + 新增 `StillFrameSpecTest` 6
- detekt：13 文件 / 0 code smell（`maxIssues = 0`）
- ktlint：0 违规（期间修过 25 处 `argument-list-wrapping` + 11 处 `max-line-length`，统一手法是拆局部变量 / 拆多行 `appendLine`）

**新增文件**：`pipeline/{StillFrameSpec.kt, ImageSequenceExporter.kt, SpikeRunner.kt}`、`pipeline/StillFrameSpecTest.kt`、`docs/notes/m1-transformer-spike.md`、`docs/evidence/m1-spike/*`；`MainActivity.kt` +13 行（钩子）；未改 manifest / 权限 / `ui/` / `playback/` / `library/`。

## 3. API 核实表（1.11.1 实际 AAR，`javap -public` + 编译 + 运行）

AAR：`D:/android/.gradle/caches/modules-2/files-2.1/androidx.media3/media3-transformer/1.11.1/f015a7ae76c006cb6503f98fcf67b57a79b072c7/media3-transformer-1.11.1.aar`、`…/media3-common/1.11.1/5ccaa47e41f5c71b38a2c69853f58cdc102b501c/media3-common-1.11.1.aar`（各取 `classes.jar` 后 `javap -classpath`）。

| API | 来源 | 本 spike 实际用法 | 结论 |
| --- | --- | --- | --- |
| `MediaItem.Builder.setImageDurationMs(long)` | media3-common（`javap`） | `setImageDurationMs(4000L)` 每张图 | 可用；单位毫秒；输出 360 帧 = 12s×30fps，与 3×4000ms 精确吻合 |
| `EditedMediaItem.Builder(MediaItem).setFrameRate(int)` | media3-transformer（`javap`） | `setFrameRate(30)` | 可用；`setDurationUs(long)` 也存在，图片路径不需要（用 `setImageDurationMs` 即可） |
| `EditedMediaItemSequence.withVideoFrom(List<EditedMediaItem>)` | 同上 | 3 张图的序列 | 可用；按列表顺序出片（红→绿→蓝，抽帧核对通过） |
| `EditedMediaItemSequence.withAudioFrom(List<EditedMediaItem>)` | 同上 | 1 段 WAV | 可用 |
| `EditedMediaItemSequence.Builder.setIsLooping(boolean)` | 同上（`buildUpon()` 取 Builder） | `audioBase.buildUpon().setIsLooping(true).build()` | **可用且语义成立**：6s 音频铺满 12s 视频（音轨 11.981s） |
| `Composition.Builder(EditedMediaItemSequence...)` / `(List<...>)` | 同上 | 2 个序列（视频 + 音频） | 可用 |
| `Transformer.Builder(context).setVideoMimeType(String).setAudioMimeType(String).addListener(Listener).build()` | 同上 | `MimeTypes.VIDEO_H264` / `MimeTypes.AUDIO_AAC` | 可用；常量在 media3-common |
| `Transformer.start(Composition, String)` | 同上 | 输出到 `filesDir/exports/spike-<mode>-<ts>.mp4` | 可用；必须在主线程构造与启动（本实现走 `Dispatchers.Main.immediate`） |
| `Transformer.Listener.onCompleted(Composition, ExportResult)` / `onError(Composition, ExportResult, ExportException)` | 同上（`default` 方法） | 回调里 `resume` 协程 | 可用；`onFallbackApplied` 在 4 个场景中**未观察到触发** |
| `Transformer.getProgress(ProgressHolder): Int` + `PROGRESS_STATE_*` | 同上 | 每 300ms 轮询 | 可用；导出期 `AVAILABLE`，取消后 `NOT_STARTED`（见 §6） |
| `Transformer.cancel()` | 同上 | `start` 后 300ms 调用 | 可调用，但**不触发任何回调**（见 §6.3） |
| `ExportResult`：`approximateDurationMs` / `fileSizeBytes` / `videoMimeType` / `audioMimeType` / `width` / `height` / `videoFrameCount` / `videoEncoderName` / `audioEncoderName` / `sampleRate` / `channelCount` | 同上 | 全量写入报告 | 可用；`durationMs` 字段在 1.11.1 已 `@Deprecated`（改用 `approximateDurationMs`）；**失败回调里的 `ExportResult` 是未初始化的哨兵值**（-1 / `Long.MIN_VALUE`） |
| `ExportException.errorCode` / `getErrorCodeName()` | 同上 | 失败场景记录 | 可用；文件不存在 → `2005` / `ERROR_CODE_IO_FILE_NOT_FOUND`，message `Asset loader error`；`ExportException` 常量里没有「取消」类错误码 |
| `MimeTypes.VIDEO_H264` / `MimeTypes.AUDIO_AAC` | media3-common（`javap`） | 设置输出 MIME | 可用；成片实际为 `video/avc` + `audio/mp4a-latm` |

备注：`@androidx.annotation.OptIn(UnstableApi::class)` 文件级标注通过；`pipeline/` 之外没有出现任何 Media3 类型（`StillFrameSpec` 纯 Kotlin，可 JVM 测）。

## 4. 最小代码

```text
app/src/main/java/com/daydreaminger/mediaapp/pipeline/
├── StillFrameSpec.kt          # 纯模型：StillFrameSpec(argb,durationMs,name) / SpikeStills（红绿蓝 3×4000ms,320×240,30fps）/ dominantColorName()
├── ImageSequenceExporter.kt   # ExportRequest → ensureStillFrames(IO) → buildComposition → Transformer(Main) → ExportOutcome；probe() 取证
└── SpikeRunner.kt             # 4 个 mode 的编排 + 报告落盘（M1 正式阶段删除或收编）
app/src/test/java/.../pipeline/StillFrameSpecTest.kt   # 6 例：默认规格 / durationMs<=0 / 采样点 / 颜色分类 / YUV 漂移容差 / 未知色
MainActivity.kt                 # +13 行：spikeMode = intent.getStringExtra("m1_spike_mode")，LaunchedEffect 里 SpikeRunner.run
```

导出核心（`ImageSequenceExporter.buildComposition` + `runTransformer` 摘录）：

```kotlin
val imageSequence = EditedMediaItemSequence.withVideoFrom(imageItems)   // 每项 setImageDurationMs + setFrameRate
val audioBase = EditedMediaItemSequence.withAudioFrom(listOf(audioItem))
val audioSequence = if (request.audioLooping) audioBase.buildUpon().setIsLooping(true).build() else audioBase
val composition = Composition.Builder(imageSequence, audioSequence).build()

val transformer = Transformer.Builder(appContext)
    .setVideoMimeType(MimeTypes.VIDEO_H264)
    .setAudioMimeType(MimeTypes.AUDIO_AAC)
    .build()
transformer.addListener(object : Transformer.Listener {
    override fun onCompleted(composition: Composition, exportResult: ExportResult) { /* resume(Completed) */ }
    override fun onError(composition: Composition, exportResult: ExportResult, e: ExportException) { /* resume(Failed) */ }
})
transformer.start(composition, outputFile.absolutePath)   // 主线程；外层 withTimeoutOrNull 兜底
```

线程模型：静帧 PNG 写盘与 `probe` 在 `Dispatchers.IO`；`Transformer` 构造 / `start` / `cancel` 与 `getProgress` 轮询在主线程；监听器回调经 `suspendCancellableCoroutine` 恢复协程。素材全运行时生成（3 张 320×240 纯色 PNG → `filesDir/spike-stills/`，各 895 字节；音频复用 `ToneLibrary.ensureDemoTracks` 的 WAV）。

## 5. 导出结果（真机实测）

### 5.1 `export`（主场景，`demo-e5` 12s 单声道 22050Hz WAV）

原文（`docs/evidence/m1-spike/spike-report.txt`，节选）：

```text
outcome=Completed elapsed=2778ms        （final 构建复跑为 elapsed=1703ms）
  approxDurationMs=11966
  fileSizeBytes=602405
  video=video/avc 320x240
  videoFrames=360 encoder=OMX.hisi.video.encoder.avc
  audio=audio/mp4a-latm sampleRate=22050
  audioChannels=1 encoder=c2.android.aac.encoder
probe.containerDurationMs=12000 tracks=2
  track[0] mime=audio/mp4a-latm durationUs=11981496 0x0 sampleRate=22050 channels=1
  track[1] mime=video/avc durationUs=12000000 320x240
  frame@2000ms argb=0xffe70000 color=red
  frame@6000ms argb=0xff10ff08 color=green
  frame@10000ms argb=0xff0000ef color=blue
frameOrder expected=[red, green, blue] actual=[red, green, blue] match=true
```

要点：

1. **2 条轨道**：`video/avc`（320×240、360 帧 = 12s×30fps、`durationUs=12,000,000`）+ `audio/mp4a-latm`（22050Hz 单声道、`durationUs=11,981,496`）。
2. **时长口径**（重要，§7.1 据此修订验收）：容器 12000ms、视频轨恰为 12000ms；**音频轨比视频轨短 18.5ms（≈0.55 帧）**；`ExportResult.approximateDurationMs=11966` 比容器短 34ms（≈1.02 帧）——它是「约值」，不能单独拿来卡「误差 ≤ 1 帧」。
3. **顺序正确**：2s/6s/10s 抽帧中心色 红/绿/蓝（`MediaMetadataRetriever.getFrameAtTime(us, OPTION_CLOSEST_SYNC)`），像素值因 YUV→RGB 有漂移（`0xffe70000` 等），`dominantColorName` 带容差判定通过。
4. **编码器**：H.264 走设备硬编 `OMX.hisi.video.encoder.avc`；AAC 走 `c2.android.aac.encoder`（设备差异，M6 多机型才有可比性）。
5. **耗时（参考值，不构成性能结论）**：12s/320×240@30fps 导出 2.8s（首跑）、1.7s（复跑）；文件 602,405 字节。
6. **可播**：把成片推到 `/sdcard/Download/` 用华为视频播放器（`com.huawei.himovie/...FullscreenActivity`）打开：播放器成为前台 Activity、SurfaceView 每 ~33ms 提交一帧、截图为纯红画面（黑边），播完自动回到本地视频列表；同时 `probe` 能解出 3 个采样帧 RGB 正确——两条独立证据都成立（截图属二进制，未入库）。

### 5.2 `loop`（`demo-a4` 6s + `setIsLooping(true)`）

`Completed elapsed=3073ms`；音轨 `durationUs=11981496`（11.981s）铺满 12s 视频，容器 12000ms、360 帧、三色顺序正确。**结论：`setIsLooping(true)` 生效**，M1 可用短音频铺满任意时长视频（R3.3 的「音频 ≥ 视频」兜底不再必需，但保留仍有价值）。

### 5.3 文件清单（设备端）

```text
files/exports/spike-export-1798351032423.mp4   602405   （export 成片；md5 d1f10c8105fcc5e3108dcb9edfa1cda4，已校验与设备一致；未入库）
files/exports/spike-loop-1798351184700.mp4     602405
files/exports/spike-cancel-1798355588421.mp4   0        （取消残留，见 §6.3）
files/exports/spike-report.txt                 4561
files/spike-stills/still-{0-red,1-green,2-blue}.png  各 895
```

注：三次成功导出（export 两次、loop 一次）文件大小**完全相同** 602,405 字节 → 当前编码器输出近似固定码率（未深究，M2 做码率/画质对照时要显式给编码器参数）。

## 6. 回调 / 进度 / 取消

### 6.1 成功路径回调与进度

- 回调只有 `onCompleted(composition, exportResult)`；未观察到 `onFallbackApplied`。
- `getProgress(ProgressHolder())` 每 300ms 轮询：导出期间 `state=AVAILABLE`，`holder.progress` 单调上升（实测 24 → 34 → 43 → 70 → 76 → 93 → 99）；**结束前停在 99**，完成时应由调用方直接置 100。未观察到 `WAITING_FOR_AVAILABILITY` / `UNAVAILABLE`。

### 6.2 错误路径（`error` 场景：音频文件不存在）

```text
E M1Spike: onError elapsed=231ms code=2005 name=ERROR_CODE_IO_FILE_NOT_FOUND message=Asset loader error
outcome=Failed elapsed=231ms code=2005/ERROR_CODE_IO_FILE_NOT_FOUND
  partialSize=-1
  partialApproxMs=-9223372036854775807
outputExists=false size=0
```

- 231ms 即回调，错误码 `2005` / `ERROR_CODE_IO_FILE_NOT_FOUND`（message 为底层 `Asset loader error`，不能直接给用户看，需按 `errorCode` 映射文案）。
- `Failed` 携带的 `ExportResult` 是 `ExportResult.DEFAULT` 之类哨兵：`fileSizeBytes=-1`、`approximateDurationMs=Long.MIN_VALUE` → **UI 必须判断有效性，不能直接展示**。
- 失败时没有生成输出文件（`exists=false`）。

### 6.3 取消路径（`cancel` 场景：`start` 后 300ms `transformer.cancel()`）

```text
D M1Spike: progress state=AVAILABLE value=32
I M1Spike: cancel() 调用（start 后 300ms）
D M1Spike: progress state=NOT_STARTED value=32   ← 之后每 300ms 重复同样输出
outcome=NoCallback elapsed=15014ms（超时内没有 onCompleted / onError）
outputExists=true size=0
```

结论（三条都要落到 M1 导出器设计里）：

1. **`cancel()` 不回调**：15s 超时窗口内 `onCompleted` / `onError` 都没来（`ExportException` 也没有取消类错误码）。→ 调用方自己维护「已取消」状态：调 `cancel()` 后立即结束 UI 状态、停轮询、删输出，不要等回调。
2. **取消后 `getProgress` 不可信**：返回 `PROGRESS_STATE_NOT_STARTED`，且 `holder.progress` 仍保留旧值 32（陈旧值）。→ 取消后停止轮询，不再拿进度做判断。
3. **取消会留下 0 字节输出文件**：`spike-cancel-*.mp4` 残留 0 字节且未被 `Transformer` 自动删除。→ M1 取消后由调用方删除（`outputFile.delete()`）。

## 7. 结论与修订建议

**结论：可行。** 1.11.1 上「多张静态图 + 音频 → 单 MP4」主路径全部成立：3 图×4s（红绿蓝）+ WAV → H.264 320×240@30fps 360 帧 + AAC 22050Hz 单声道，容器 12.000s，轨道与顺序正确，系统播放器可播；`setIsLooping` 生效；错误回调与错误码可用；进度查询可用。0.5 天时间盒内买掉了 M1 的 API 不确定性，**不需要换方案、不需要引别的库**。

**对 `docs/practice-plan.md` 的修订**（已同步改）：

1. **§5 M1 验收第 2 条的时长口径**：原「时长误差 ≤ 1 帧」→ 改为「成片容器时长与视频轨时长 = 各图时长之和（±1 帧），音频轨与视频轨差 ≤ 1 帧」；`ExportResult.approximateDurationMs` 只作参考（实测比容器短 34ms）。原口径用 `approximateDurationMs` 去卡会误判。
2. **§4 依赖表**：`media3-transformer` 标为「M1 前置 spike 已加入（2026-12-27）」，并注明 `media3-effect` 目前是 `media3-transformer` 的传递依赖（M2 需要浅层 API 时再显式声明）；许可证 Apache-2.0、ABI 无关（纯 Java/Kotlin + 设备硬编）。
3. **§5 M1 管线描述**：「失败/取消」需补上取消自管（不等回调、删 0 字节输出、停轮询）；进度完成时手动置 100；`Failed` 的 `ExportResult` 是哨兵值不可展示。
4. **§5 M1 「UI + 证据」**：spike 已留 `pipeline/` 最小骨架（TBD-2 = 保留）与 `docs/evidence/m1-spike/` 证据；M1 正式阶段把 `SpikeRunner` 及 `MainActivity` 钩子换成导出页 + 正式 4 张测试图。
5. **§3.1 / §5 M1 风险与提醒（adb 实操）**：
   - 同一个场景之前必须 `am force-stop`：在本机 EMUI 上，连续 `am start` 复用到栈顶实例时**不回调 `onNewIntent`**（加日志 + events 日志均无 `am_on_new_intent`），只读 `intent` 的钩子不会第二次触发；
   - 设备锁屏或息屏时 `am start` 送不到前台（`keyguardShowing=true`，API 29 安全锁），Compose 组合被挂起 → 取证前先解锁并保持亮屏；
   - 无线 adb 无法用 `svc power stayon usb` 保活（非 USB 供电），批量跑场景时注意息屏超时。
6. **§5 M1 性能/兼容性**：本次数据（12s/320×240 导出 1.7–2.8s、602KB）只记参考值；单设备（PCT-AL10 / API 29）结论不外推到多机型，多机型留 M6。
7. **遗留 / 未验证（写进 M1 待办）**：`onFallbackApplied` 未触发；`Transformer` 默认编码器参数（码率/GOP）未设置，三次导出字节数完全相同 → M2 做码率/画质对照时显式配置；`CompositionPlayer` 预览未验证（M3）；多音轨 / 转场 / `setDurationUs` 未测；`approximateDurationMs` 与容器差 34ms 的原因（音视频轨取整）待 M2 深究。

**回滚方案**：删除 `pipeline/` 两文件 + 测试文件、撤 `MainActivity` 钩子、回退 2 行依赖配置、删 `docs/evidence/m1-spike/`（TBD-2 = 保留骨架，故本 spike 只回滚文档以外的部分时才需要）。

**关联**：`traceability.md`（21 条状态已回填）、`.ai/project/references/{module-map,key-classes}.md`（`pipeline/` 已存在 + 新符号）、`docs/practice-plan.md` §4 / §5 M1 / §3.1。
