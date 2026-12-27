# API Contracts — MediaApp

本文件用于防止 AI 凭空创造 API、文件格式、权限、入口或组件契约。
MediaApp 是离线工程：**没有 HTTP API、没有数据库、没有埋点、没有 Deep Link**；对外契约集中在「平台 API 用法 + 本地文件落盘 + Manifest 入口 + 公共 Kotlin 符号」四类。

## HTTP APIs

无。项目不含网络能力，不引入 Retrofit / OkHttp / Ktor / 任何网络库（引入属 stop condition）。

## Local Files（替代原 Database 一节）

| Location | Producer | Format | 生命周期 / 说明 |
| --- | --- | --- | --- |
| `filesDir/demo-audio/demo-a4.wav` | `ToneLibrary.ensureDemoTracks` | 16bit PCM 单声道 WAV，22050Hz，440Hz，6s，80ms 淡入淡出 | 应用私有；首次调用生成，存在则复用（幂等）；可被清除缓存/卸载删除 |
| `filesDir/demo-audio/demo-c5.wav` | 同上 | 同上，523.25Hz，9s | 同上 |
| `filesDir/demo-audio/demo-e5.wav` | 同上 | 同上，659.25Hz，12s | 同上 |
| `filesDir/test-images/test-image-<id>-<w>x<h>.png` | `TestImageLibrary.ensureTestImages` / `ensureLargeTestImage`（M1/M2） | PNG：4 张 640×360×3s（solid/gradient/checkerboard/text）+ 1 张 3840×2160 4K gradient | 应用私有；幂等，存在则复用 |
| `filesDir/exports/media-export-yyyyMMdd-HHmmss.mp4` | `ExportController` → `ImageSequenceExporter`（M1） | MP4：H.264（`video/avc`）+ AAC（`audio/mp4a-latm`），640×360@30fps，时长 = 各 clip 之和 | 应用私有；每次导出新文件（不覆盖）；命名规则 `ExportNaming.fileName(ts, tz)`；失败/取消后不留文件（含 0 字节） |
| `filesDir/exports/<场景前缀>-<ts>.mp4` | debug-only `dev/` 取证场景 | 同上 | **仅 debug 包**；场景产物（`m1-*` / `m2-*`），不进 release 路径 |
| `filesDir/normalized/clip-<i>-<name>.png` | `ImageSequenceExporter.prepareClips`（M1/M2） | PNG：每 clip 解码后按画布等比装入的中间图（不放大） | 导出前覆盖写；当前不清理（M6 定磁盘策略） |
| `filesDir/reports/<scenario>.txt` | debug-only `dev/ScenarioRunner` | UTF-8 文本：`[PASS]/[FAIL]` + `result=PASS` | **仅 debug 包**；每场景覆盖写；用 `adb exec-out run-as … cat` 拉取 |
| `filesDir/*.json`（草稿） | （规划 M3）`timeline/` | 时间线草稿 JSON | 尚未实现；schema 在 M3 落地时写入本表 |

Rules:
- 只写 `context.filesDir` 下自有子目录；不写外部存储、不写公共媒体库（除非经用户确认并更新权限契约）。
- 文件写入必须幂等或可覆盖（重复调用不产生半截文件）；写失败要有明确状态/异常处理。
- 不往仓库提交二进制素材（测试音频/图片运行时生成）。
- 落盘路径或文件名变化 → 同步更新本表与 `project-rules.md`。

## SDKs / Platform APIs

| SDK / API | 使用位置 | 允许调用点 | 版本 / 约束 |
| --- | --- | --- | --- |
| Media3 ExoPlayer（`androidx.media3:media3-exoplayer` 1.11.1） | `playback/PlaybackService` | 仅 `PlaybackService` 内创建/释放 | 版本在 `gradle/libs.versions.toml` 固定 |
| Media3 Session（`media3-session` 1.11.1） | `PlaybackService`、`PlaybackConnection` | Service 建 `MediaSession`；Connection 用 `MediaController` 连接 | `SessionToken(context, ComponentName(context, PlaybackService::class.java))`（以实际实现为准） |
| Media3 Transformer（`media3-transformer` 1.11.1，**已加入** 2026-12-27） | `pipeline/ImageSequenceExporter`（`@UnstableApi` 集中点） | 只允许在 `pipeline/` 内构造 / 启动 / 取消 `Transformer` | 主线程构造与 `start`；`cancel()` 不回调，取消由调用方删输出并置状态；`onError` 的 `errorCode` 用 `ExportErrorMessages` 映射（`2005 / ERROR_CODE_IO_FILE_NOT_FOUND` 等） |
| Media3 Effect（`media3-effect` 1.11.1，**显式声明** 2026-12-27） | `image/EffectChainBuilder`（`@UnstableApi`） | 只允许在 `image/` 内 | 链顺序固定：灰度 → 着色 → `Crop` → 旋转 → `Presentation` → 文字（`OverlayEffect`）；缩放语义 = `Crop + Presentation`（`setScale` 会被 `Presentation` 抵消）；详见 `docs/notes/m2-image-effects.md` |
| `ImageDecoder`（API 28+）/ `BitmapFactory` + `ExifInterface` | `image/ImageSourceDecoder`（M2 已落地） | 解码策略内部（`ImageSourceDecoder`） | API 28+ `ALLOCATOR_SOFTWARE` + `setTargetSize`；< 28 走 `BitmapFactory` + `inSampleSize` + EXIF 旋转（低版本分支未真机验证；EXIF 镜像未处理） |
| `MediaExtractor` / `MediaMetadataRetriever` | `pipeline/ExportProbe`（验证工具）、`dev/` 场景 | 只读探测（轨道 / 容器时长 / 抽帧 / 帧间隔） | 不进 UI 导出主路径 |
| `FileProvider`（`androidx.core.content.FileProvider`） | `pipeline/ExportIntents` + manifest `provider` | 仅暴露 `filesDir/exports/`（`res/xml/file_paths.xml`） | 只授予一次性读权限（`FLAG_GRANT_READ_URI_PERMISSION`）；不申请存储权限 |
| `MediaExtractor` / `MediaCodec` / `MediaMuxer` | （规划 N4）对照实验 | `native/` 或 lab 页，不进产品主路径 | 状态机与 Buffer 归属必须按 `project-rules.md` 说明 |
| CameraX（规划 M5，可选） | `camera/` | 仅 M5 录制链路 | 新增依赖需确认；注意不可变 API（`withAudioEnabled()` 等）返回新实例 |
| Android `Log` | 全项目 | 任意类 | 不引入日志门面 |
| `java.io` / `kotlin.math` / `kotlinx.coroutines` | `library/`、`playback/` | 任意非纯逻辑位置 | 纯函数不依赖 Android 类型 |

Rules:
- 使用平台 / 第三方 API 前核对官方文档与 `gradle/libs.versions.toml`，不凭记忆造方法名与参数。
- Media3 对象（`ExoPlayer`、`MediaController`、`Transformer`、`MediaSession`）不得进入 `ui/`；导出器不得进入 Composable 状态。
- 测试中用纯函数替代或隔离平台调用；不引入 MockK / Robolectric（引入属新增依赖，先确认）。

## Manifest 契约（入口 / 权限 / 服务）

| 项 | 值 | 位置 | 说明 |
| --- | --- | --- | --- |
| `applicationId` / `namespace` | `com.daydreaminger.mediaapp` | `app/build.gradle.kts` | 两者一致 |
| 应用名 | `MediaApp`（`@string/app_name`） | `res/values/strings.xml` | |
| 主题 | `@style/Theme.MediaApp` | `res/values/themes.xml` | Material 3 DayNight 风格 |
| 图标 | `@drawable/ic_music_note` | `res/drawable/ic_music_note.xml` | 矢量 |
| 权限 | `FOREGROUND_SERVICE` | manifest | 前台服务基础前提 |
| 权限 | `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | manifest | API 34+ 按类型申请，`mediaPlayback` 必需 |
| 权限 | `POST_NOTIFICATIONS` | manifest | API 33+ 运行时请求；未授权时无媒体通知属预期 |
| 入口 Activity | `.MainActivity`（`exported=true`，MAIN/LAUNCHER） | manifest | 唯一产品 Activity |
| Provider | `androidx.core.content.FileProvider`，`authorities="${applicationId}.fileprovider"`（实际 `com.daydreaminger.mediaapp.fileprovider`），`exported=false`，`grantUriPermissions=true` | `app/src/main/AndroidManifest.xml` + `res/xml/file_paths.xml` | 只映射 `files-path name="exports" path="exports/"`；供 `ExportIntents.openVideo` 生成 `content://` URI |
| 取证 Activity（**仅 debug**） | `.dev.ScenarioActivity`（`exported=true`，`showWhenLocked`，`turnScreenOn`）+ debug manifest 给 `MainActivity` 加同两属性 | `app/src/debug/AndroidManifest.xml` | **release 产物不含**；`am start --es scenario <name>` 触发 |
| 服务 | `.playback.PlaybackService`（`exported=true`，`foregroundServiceType="mediaPlayback"`，intent-filter action `androidx.media3.session.MediaSessionService`） | manifest | 改这些属性属高风险，需真机回归 |
| 隐式系统权限（随 Media3 合并） | `WAKE_LOCK`、`ACCESS_NETWORK_STATE` | 合并后的 manifest | Media3 传递引入，本项目代码不直接使用 |

Rules:
- 新增权限 / 改 Activity 或 Service 声明 / 改 `exported` / 改 intent-filter → stop condition。
- 不新增 Activity 除非有明确页面需求（当前单 Activity + Compose 状态）；引入导航库属 stop condition。

## 公共 Kotlin 符号契约

以下为跨包使用的公开签名，修改需走 stop condition（并同步 `key-classes.md` / `module-map.md`）：

| Symbol | 签名 / 形状 | 说明 |
| --- | --- | --- |
| `PlaybackConnection` | `class PlaybackConnection(context: Context)`；`val state: StateFlow<PlaybackUiState>`；方法 `play()` / `pause()` / `seekTo(positionMs: Long)` / `playNext()` / `playPrevious()` / `cycleRepeat()` / `release()`（以源码为准） | MediaController 连接 + 状态持有者；`release()` 后不可再用 |
| `PlaybackUiState` | `data class PlaybackUiState(ready: Boolean, tracks: List<DemoTrack>, currentIndex: Int, isPlaying: Boolean, positionMs: Long, durationMs: Long, repeat: QueueNavigator.RepeatMode)`，全字段带默认值 | UI 状态；字段语义变化属契约变更 |
| `QueueNavigator` | `enum class RepeatMode { OFF, ONE, ALL }`；`next(currentIndex: Int, size: Int, repeat: RepeatMode): Int?`；`previous(currentIndex: Int, size: Int, repeat: RepeatMode): Int?`；`nextRepeatMode(current: RepeatMode): RepeatMode` | 纯函数；`null` 表示不移动 |
| `MusicFormat` | `duration(millis: Long): String`；`progress(positionMs: Long, durationMs: Long): Float`；`positionFromProgress(progress: Float, durationMs: Long): Long` | 纯函数；输入按 0 钳制 |
| `ToneLibrary` | `ensureDemoTracks(context: Context): List<DemoTrack>` | 幂等生成示例 WAV |
| `DemoTrack` | `data class DemoTrack(mediaId: String, title: String, artist: String, file: File)` | 示例音轨模型 |
| `TestImageLibrary` | `SPECS` / `LARGE_SPEC`；`ensureTestImages(context): List<TestImage>`；`ensureLargeTestImage(context): TestImage`；`totalDurationMs(specs = SPECS): Long` | 幂等生成测试图（M2） |
| `MusicScreen` | `@Composable fun MusicScreen(state, onPlayPause, onSeek, onNext, onPrevious, onSelectTrack, onCycleRepeat, exportState, onExport, onCancelExport, onOpenExport)` | UI 入口；只接状态与回调 |
| `ExportController` | `class ExportController(context: Context)`；`val state: StateFlow<ExportUiState>`；`fun export()` / `fun cancel()` / `fun release()` | 导出状态机；`MainActivity` 持有；UI 只读 `state` |
| `ExportUiState` / `ExportStatus` / `ExportOutput` | `ExportUiState(status, progress, message, output)`；`ExportStatus { IDLE, RUNNING, SUCCEEDED, FAILED, CANCELLED }`；`ExportOutput(file, fileName, sizeBytes, durationMs, width, height, videoMimeType, audioMimeType)` | UI 契约 |
| `ExportModels` | `ExportClip(file, durationMs, label, effects = ImageEffects.NONE)`；`ExportRequest(clips, audioFile, outputFile, frameRate = 30, audioLooping = false, canvasWidth = 640, canvasHeight = 360)`；`ExportSummary` / `ExportOutcome`（`Completed` / `Failed` / `NoCallback`） | 导出请求与结果 |
| `ImageSequenceExporter` | `class ImageSequenceExporter(context: Context)`；`suspend fun export(request: ExportRequest, onProgress: (Int) -> Unit = {}): ExportOutcome` | 唯一 `@UnstableApi` 导出封装点 |
| `ExportIntents` | `openVideo(context: Context, file: File): Boolean` | `FileProvider` + `ACTION_VIEW` 打开成片 |
| `ExportFormat` | `percent(Int)` / `duration(Long)` / `size(Long)` / `resolution(Int, Int)` / `summary(ExportOutput)` | 纯函数（UI 展示） |
| `ImageEffects` / `CropRegion` / `Tint` | `ImageEffects(crop, rotationDegrees, grayscale, tint, overlayText, overlayTextColorArgb)`；`CropRegion(left, top, right, bottom)` + `centered(zoom)` + `toNdc()`；`Tint(redScale, greenScale, blueScale)` | 效果参数（纯数据，M2） |
| `EffectChainBuilder` | `build(effects: ImageEffects, canvasWidth: Int, canvasHeight: Int): List<Effect>` | `@UnstableApi`；效果链构建 |

Rules:
- 不新增 public 顶层符号而不登记；不在未说明的情况下改参数顺序 / 类型 / 可空性。
- `PlaybackConnection` 命令都应在主线程调用（`Dispatchers.Main`）；内部需要异步时由它自己切协程。

## Analytics / 遥测

无。不引入埋点 SDK、不上报任何数据。

## Deep Links / Routes

无。单 Activity、无导航库、无路由表、无对外 Deep Link（`MainActivity` 是唯一 LAUNCHER 入口，未声明其他 intent-filter 接收外部 URI）。新增 Deep Link / 可被外部拉起的入口 → stop condition。

## 变更纪律

- 任何契约变化（文件路径 / 权限 / 入口 / 公共签名 / 新增依赖）→ 更新本文件 + `module-map.md` + `project-rules.md`，并在交付说明写明影响面。
- 未落地（规划中）的契约标「尚未实现」，不写成本文档已生效的事实。
