# 面试卡 · M0（音频基线：Media3 播放 + MediaSession 服务）

> 用法：脱稿自测；答不上的写进「缺口」并排进下周。证据：`docs/m0-acceptance-checklist.md`、`playback/` 源码、16 个 JVM 单测。
> 状态：**M0 真机 C1–C14 尚未勾选**——本卡里「真机行为」部分如实标注未验证。

## Q1 为什么播放要放在 `MediaSessionService` 里，而不是 Activity 里持有一个 ExoPlayer？

**回答骨架**

- 生命周期：Activity 一退后台/被回收，持有的 `ExoPlayer` 就跟着断；把播放器放进 `MediaSessionService`，播放归服务管，界面只是遥控器（可重建、可旋转、退后台不中断）。
- 系统集成：`MediaSession` 把播放器能力暴露给系统——通知栏/锁屏/蓝牙/车机的媒体控件、外部控制器都经它下发命令；`MediaSessionService` 在开始播放时自动 `startForeground` 并挂媒体通知，自己手写很容易漏。
- 进程内解耦：UI 侧持有的是 `MediaController`（跨进程 Binder 代理）而不是 `ExoPlayer` 本体；`buildAsync()` 连接是异步的，连接前命令用空安全丢弃，避免「点太快崩溃」。
- 收尾顺序：`onDestroy` 必须先 `player.release()` 再 `session.release()`，反了会漏监听器回调；控制器也必须 `release()` 再丢弃，否则服务端一直挂着连接。

**本仓证据**：`playback/PlaybackService.kt`（`MediaSessionService`、`onGetSession`、`onTaskRemoved`、释放顺序）；`playback/PlaybackConnection.kt`（`MediaController` + `StateFlow<PlaybackUiState>`）；manifest 里 `PlaybackService` 的 `foregroundServiceType="mediaPlayback"` 与 `MediaSessionService` action。

**缺口**：后台播放/通知栏/锁屏/耳机拔出是**真机**行为，C7–C12 尚未勾选（只有静态核对 + 自动化门禁）。

## Q2 前台服务、通知权限、音频焦点、耳机拔出——各由谁负责，各自的坑是什么？

**回答骨架**

- 前台服务：`MediaSessionService` 自动 `startForeground`；权限声明 `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK`。
- 通知权限：Android 13+ 必须 `POST_NOTIFICATIONS` 运行时授权，未授权时**通知不显示是系统要求**（不是 bug），首页提供了授权入口。
- 音频焦点：`setAudioAttributes(attrs, handleAudioFocus = true)` 让来电/导航播报时框架自动压低或暂停；本仓 M0 用框架默认策略，**通话后不自动恢复**是已知行为（M3 才做焦点策略）。
- 耳机拔出：`setHandleAudioBecomingNoisy(true)`，否则拔耳机后音乐从外放继续放（尴尬且常见）。
- 隐藏项：Media3 会自动并入 `WAKE_LOCK` / `ACCESS_NETWORK_STATE`，不是手写的——排查后台耗电/权限时要知道它存在。

**本仓证据**：`PlaybackService.onCreate` 的两个 `set*` 调用；manifest 3 项权限；`m0-acceptance-checklist.md` B2 / B5 / B6。

**缺口**：C10 耳机拔出、C11 音频焦点均未真机验证。

## Q3 为什么把队列规则（上一首/下一首/循环三态）做成纯函数 `QueueNavigator`，而不是写在 Service 或 Composable 里？

**回答骨架**

- 可测：边界可枚举（首尾、单曲、空列表、三种循环模式），JVM 单测直接覆盖，不依赖播放器和设备；Service 只做「把播放器事件映射成状态」，不写规则。
- 单向数据流：UI 只渲染 `PlaybackUiState` 并回调命令；进度/时长格式化与拖动换算（`MusicFormat`）也是纯函数，避免在 Composable 里写业务规则。
- 代价与边界：`PlaybackConnection` 里的 `MutableStateFlow.update` 与 500ms 位置 ticker 是状态持有者的职责；服务、连接、纯函数三层各自单一职责。

**本仓证据**：`QueueNavigatorTest`（10）+ `MusicFormatTest`（6）；`QueueNavigator` 的 `RepeatMode` 三态。

**缺口**：循环与队列交互（播完最后一首在列表/单曲/关三种模式下的行为）只有单测，真机 C6 待勾。

## 自评（2026-12-27）

| 问题 | 自评 | 下一步 |
| --- | --- | --- |
| Q1 服务 / 控制器分工与生命周期 | 能讲清（有源码注释 + 结构） | 真机勾 C7 / C12，把「划掉任务卡后仍继续播」变成亲眼证据 |
| Q2 系统集成四项 + 隐藏权限 | 能讲清概念，缺真机 | 真机走一遍 C8 / C9 / C10 / C11，`dumpsys package` 核对权限并入 |
| Q3 纯函数与状态持有者边界 | 能讲清 | — |
