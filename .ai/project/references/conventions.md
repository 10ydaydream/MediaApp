# Conventions and Anti-Patterns — MediaApp

本文件教 AI 项目偏好的写法，以及 Review 中必须挡住的错误。通用 Kotlin / Android 默认见 `.ai/project/references/android-kotlin-defaults.md`（按需加载），这里只写 MediaApp 的**项目特化约定**。

## Preferred Patterns

### UI State

- 单一不可变状态类：`data class PlaybackUiState(val ready: Boolean = false, val tracks: List<DemoTrack> = emptyList(), val currentIndex: Int = 0, val isPlaying: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, val repeat: QueueNavigator.RepeatMode = QueueNavigator.RepeatMode.ALL)`。
- 所有字段带默认值（便于测试构造与 `update { it.copy(...) }`）。
- 状态持有者内部 `private val _state = MutableStateFlow(PlaybackUiState())`，对外 `val state: StateFlow<PlaybackUiState> = _state.asStateFlow()`。
- 状态变更一律 `_state.update { it.copy(...) }`；不暴露 `MutableStateFlow`，不在外部 `value = ...`。
- 字段只放 UI 真正需要的值；不要把 `MediaController`、`Player`、`Bitmap`、`File`（可放，但注意语义）等重型/平台对象塞进 state（`DemoTrack.file` 是已存在的数据模型字段，新状态类避免再放大对象）。

### User Events

- UI 事件用**回调 lambda** 上抛（`onPlayClick`、`onSeek`、`onNext`、`onCycleRepeat` 等），由 `MainActivity` 转给 `PlaybackConnection` 方法。
- 状态持有者对外命令是显式方法（`play()`、`pause()`、`seekTo(ms)`、`playNext()`、`playPrevious()`、`cycleRepeat()`、`release()`），不做通用 `onEvent(Event)` 分发（除非 M3 确认采用 MVI）。
- 事件回调保持幂等、快速返回；重活交给协程 / 平台服务。

### One-Time Effects / 瞬时 UI 状态

- Compose 本地瞬时状态（拖动中的 Slider 值、权限弹窗状态）用 `remember { mutableStateOf(...) }` / `mutableFloatStateOf`，不要塞进 `PlaybackUiState`。
- 拖动进度：拖动中显示本地值，松手才 `onSeek(positionMs)`（与现有 `MusicScreen` 做法一致）；不要在 ticker 刷新时把拖动中的滑块弹回。
- 权限请求：`rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission())`（现有 `MainActivity` 做法）；Android 13+ 才请求 `POST_NOTIFICATIONS`，未授权时无通知属预期。

### 纯函数对象

- `object QueueNavigator` / `object MusicFormat`：无状态、无 Android 依赖、参数显式（不读全局）。
- 边界语义显式：越界返回 `null` 或钳制值，不用异常做常规控制流。
- KDoc 说明「边界/非法输入返回什么」。

### 素材生成（`ToneLibrary` 模式）

- 二进制素材运行时生成到 `context.filesDir/<子目录>/`；幂等（已存在则复用，不重复写）。
- 写盘放 `Dispatchers.IO`；文件格式自包含（WAV 头手写，不引第三方库）。
- 生成规则（频率、时长、采样率、淡入淡出）以常量表达并注释含义。

### Media3 用法

- `PlaybackService`：`ExoPlayer.Builder(this)` + `AudioAttributes`（`setAudioAttributes(..., /* handleAudioFocus = */ true)`）+ `setHandleAudioBecomingNoisy(true)`；`MediaSession.Builder(this, player)`；`onGetSession` 返回当前 session；`onTaskRemoved` 播放中保留、否则 `stopSelf()`；`onDestroy` 释放 session 与 player。
- `PlaybackConnection`：`SessionToken` + `MediaController.Builder` 连接；`Player.Listener` 里把事件映射成状态；位置刷新用协程 `delay(500)` ticker（`while (isActive)`），`release()` 取消 scope。
- M1 起的 `Transformer` / `Composition`：**按 1.11.x 实际签名写**，不确定的 API 先做 spike 写 `docs/notes/`，不要凭记忆猜；`with*` 可能是不可变方法需接收返回值。

### 测试

- 纯逻辑 JVM 单测优先（`app/src/test/java/...`）：JUnit 4（`org.junit.Test` + `org.junit.Assert.*`）。
- 命名：`class QueueNavigatorTest`，方法用反引号描述行为：`` fun `next wraps to the first item when repeat is all`() ``。
- 至少覆盖：正常路径、边界（空/单个/首尾/越界）、非法输入、重复调用、状态返回 null/钳制的语义。
- 不写「只读源码就能看懂」的测试；测试要么挡住回归，要么固定契约。
- 需要真机的验收：写入 `docs/m0-acceptance-checklist.md` 或 `docs/evidence/<里程碑>.md`，不写成假的「自动化通过」。

### 代码风格

- 格式真源 `.editorconfig`：`ktlint_code_style = android_studio`、`max_line_length = 120`、4 空格、**保留尾逗号**、`@Composable` 函数允许 PascalCase。
- 静态分析 `config/detekt/detekt.yml`：**白名单式**（`buildUponDefaultConfig = false`，只有显式 `active` 的规则跑），`maxIssues = 0`；阈值：圈复杂度 15、方法 80 行（`@Composable` 豁免）、参数 8（`@Composable` 豁免）、嵌套 4、单文件函数 30 / 单类 20。
- 中文注释鼓励写「为什么」；KDoc 用于公开符号与边界语义。
- 不为了让构建变绿去放宽阈值或加 `@Suppress`（确需豁免要在评审说明理由并走 `project-rules.md` 的「不得改动」约定）。

### 文档

- 计划真源：`docs/practice-plan.md`（章节号稳定，新增内容追加不重排历史编号）。
- 验收清单：`docs/m0-acceptance-checklist.md`（可勾选 `- [ ]`）；每个里程碑的证据表放 `docs/evidence/<里程碑>.md`，必须带「设备 / 系统版本 / 输入规格 / Debug|Release / 轮次 / 均值·P50·P95 / 内存峰值 / 备注」。
- 实验笔记与限制：`docs/notes/<主题>.md`。
- 结论必须带「口径 + 前提 + 同批对比」；跨批次绝对值不可比。
- 文档里写明已知限制，不假装支持（例如 `Composition` 不支持交叉淡化）。

### 提交信息

Conventional Commits：`<type>(<scope>): <subject>`；`type ∈ feat / fix / docs / refactor / perf / test / chore / ci / build`；subject 祈使句、不加句号；提交正文写「做了什么 + 证据在哪」。

## Anti-Patterns

### Calling Media3 From UI

`ui/` 中 `import androidx.media3.*` 或直接持有 `PlaybackConnection` —— 违反上表边界。正确做法：状态经 `PlaybackUiState`，命令经回调。

### Business Rules In Composable

队列推进、重复模式语义、时长换算写在 Composable 里 —— 应放 `QueueNavigator` / `MusicFormat` 并有单测。

### Holding Context In State Holder / 泄漏 Context

`PlaybackConnection` 只持 `context.applicationContext`；纯函数对象不接收 `Context`；`ToneLibrary` 只在方法参数接收 `Context` 且只用它取 `filesDir`。

### Inventing API

编造 Media3 / MediaCodec / CameraX 的类名、方法名、版本行为 —— 必须先核对官方文档或 `gradle/libs.versions.toml`，无法核对的标「待核实」并做 spike。已知易错点：`Composition` 不支持交叉淡化；`EditedMediaItem` 图片场景不硬设 duration；Media3 部分 `with*` 返回新实例；CameraX 的 `withAudioEnabled()` 返回新实例。

### Leaking Platform Types Into Pure Logic

纯函数（`QueueNavigator`、`MusicFormat`、future reducer）出现 `Uri` / `Context` / `File` / `MediaItem` 等类型 —— 破坏 JVM 可测性。

### Swallowing Errors / Silent Fail

空 `catch {}`、忽略 `MediaController` 连接失败、导出失败不给原因 —— 要么进状态给用户，要么 `Log` 带上下文后上抛。

### GlobalScope / Unstructured Concurrency

`GlobalScope.launch`、未取消的 ticker、`release()` 未取消 scope —— 用 `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` 并在 `release()` / `onDestroy()` 取消。

### Blocking The Main Thread

在 Composable / 主线程调 `ToneLibrary.ensureDemoTracks`（写盘）或以后在 UI 线程跑导出/解码 —— 用 `withContext(Dispatchers.IO)` / 后台。

### Wrong Time Unit / Timestamp Confusion

把毫秒当微秒喂给媒体层（或反之）；混用 `MediaFormat.KEY_*` 单位 —— 跨层一律微秒，`MusicFormat` 只服务 UI 显示。

### Unbounded Buffer / Queue

实时帧队列（M5/N3）或导出的输入缓冲无界增长 —— 必须说明容量与丢帧策略。

### Adding Dependencies / Modules For Convenience

为一个工具函数引依赖、为「看起来架构化」拆模块、未做许可证审查引 FFmpeg/OpenCV —— 见 `project-rules.md` 的 Dependency Policy 与 stop conditions。

### Fake Credibility（把单测绿当真机验收 / 编造数据）

未跑真机却在文档写「已验证后台播放」、没测就写性能数字 —— 证据纪律：Reasoning ≠ Evidence；未测就写「未测 + 剩余风险」。

### Duplicating Resources / Hard-Coded User Text

Composable 里硬编码业务文案（应进 `strings.xml`）；重复创建等价 drawable。

### TODO / Placeholder Left In Delivery

交付代码里留 `TODO`、`FIXME`、`TBD` 未说明 —— 要么删掉，要么在交付说明里明确标注为未完成项。

## 项目速查（写代码前先看）

- 包名：`com.daydreaminger.mediaapp`
- 状态类型：`PlaybackUiState`（只读）；状态持有者：`PlaybackConnection`
- 纯函数：`QueueNavigator`、`MusicFormat`
- 素材：`ToneLibrary.ensureDemoTracks(context)` → `filesDir/demo-audio/`
- 门禁：`bash scripts/check.sh`（debug）+ `--release`（M6 起）
- 计划：`docs/practice-plan.md`（§11–§18 为 20 周双轨与求职对照）
