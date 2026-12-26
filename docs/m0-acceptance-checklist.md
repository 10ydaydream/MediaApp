# M0 验收对照清单（音频基线）

> 适用版本：MediaApp `7a8e346`（2026-12-26 迁移完成，versionName `0.1.0-m0`）。
> 来源：AndroidToolkit 旧 `docs/practice-e-music-app.md` 的 M0 验收项 + 本仓实际代码核对。
> 用法：A/B 可直接复跑命令核对（已通过）；**C 部分需真机逐项勾选**，把 `[ ]` 改成 `[x]` 并在 §D 填结果表即可。
> 判定原则：每条都有「怎么操作 → 预期行为」，`[x]` 只代表真机上**亲眼看到/亲耳听到**，代码写完不算。

---

## A. 自动化门禁（无设备，已通过，可复跑）

命令：在仓库根目录执行 `./scripts/check.sh`（等价于下面 4 条 Gradle 命令）。

| 编号 | 检查项 | 命令 / 位置 | 预期结果 | 状态 |
| --- | --- | --- | --- | --- |
| A1 | debug 构建 | `./gradlew :app:assembleDebug` | `BUILD SUCCESSFUL`；产物 `app/build/outputs/apk/debug/app-debug.apk`（约 13.1 MB） | ✅ 已通过 |
| A2 | JVM 单测 | `./gradlew :app:testDebugUnitTest` | **16 例全绿**：`QueueNavigatorTest` 10 + `MusicFormatTest` 6；结果在 `app/build/test-results/testDebugUnitTest/*.xml` | ✅ 已通过 |
| A3 | 格式门禁 | `./gradlew :app:ktlintCheck` | 0 问题（规则 `.editorconfig`，android_studio 风格） | ✅ 已通过 |
| A4 | 静态分析 | `./gradlew :app:detekt` | 0 问题（`config/detekt/detekt.yml` 白名单式，`maxIssues: 0`） | ✅ 已通过 |
| A5 | 一键脚本 | `./scripts/check.sh` | 串联 A1–A4，退出码 0（`--release` 追加 `assembleRelease`，M6 用） | ✅ 已通过 |

- [x] A1 debug 构建通过
- [x] A2 16 个单测全绿
- [x] A3 ktlint 0 问题
- [x] A4 detekt 0 问题
- [x] A5 `scripts/check.sh` 通过

> 复跑方式：`bash scripts/check.sh`（首次需要联网拉依赖；本机已验证约 9s、配置缓存命中）。

---

## B. 静态 / 配置核对（已验证，可用命令复查）

| 编号 | 检查项 | 预期（代码事实） | 复查方式 | 状态 |
| --- | --- | --- | --- | --- |
| B1 | 应用标识 | `namespace` / `applicationId` = `com.daydreaminger.mediaapp`；`versionName = "0.1.0-m0"`；应用名 `MediaApp` | `app/build.gradle.kts`、`res/values/strings.xml` | ✅ |
| B2 | 权限声明（3 项） | `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`POST_NOTIFICATIONS` | `app/src/main/AndroidManifest.xml` | ✅ |
| B3 | 播放服务声明 | `PlaybackService`：`exported="true"`、`foregroundServiceType="mediaPlayback"`、`intent-filter` action = `androidx.media3.session.MediaSessionService` | `AndroidManifest.xml`；合并后可查 `app/build/intermediates/merged_manifests/debug/**/AndroidManifest.xml` | ✅ |
| B4 | 入口 Activity | `MainActivity` 带 `MAIN` / `LAUNCHER`；`application android:theme="@style/Theme.MediaApp"` | `AndroidManifest.xml` | ✅ |
| B5 | 音频焦点与拔耳机 | `ExoPlayer`：`setAudioAttributes(..., handleAudioFocus = true)` + `setHandleAudioBecomingNoisy(true)` | `playback/PlaybackService.kt` | ✅ |
| B6 | 合并 manifest 附带权限 | Media3 自动并入 `WAKE_LOCK`、`ACCESS_NETWORK_STATE`（**不是手写**，排查后台耗电时记得它） | 合并 manifest 或 `adb shell dumpsys package com.daydreaminger.mediaapp \| grep permission` | ✅（构建期核对；真机复查可选） |
| B7 | 示例音轨不依赖权限 | 运行时在 `filesDir/demo-audio/` 生成 3 条 16bit 单声道 PCM WAV：`demo-a4` 440Hz / 6s、`demo-c5` 523.25Hz / 9s、`demo-e5` 659.25Hz / 12s；确定性命名，存在即复用 | `library/ToneLibrary.kt` | ✅ |
| B8 | 纯函数已单测 | `QueueNavigator`（上一首/下一首/循环模式）、`MusicFormat`（时长格式化/进度换算） | `app/src/test/**/playback/*Test.kt` | ✅ |

- [x] B1 应用标识与版本号
- [x] B2 三项权限声明
- [x] B3 `PlaybackService` 前台服务类型与 intent-filter
- [x] B4 `MainActivity` 启动入口
- [x] B5 音频焦点 + 拔耳机暂停配置
- [x] B6 Media3 自动并入的 `WAKE_LOCK` / `ACCESS_NETWORK_STATE`
- [x] B7 示例音轨（运行时生成，无存储权限）
- [x] B8 纯函数单测覆盖

---

## C. 真机验收（待对照勾选）

**前置**：

1. 准备一台 Android 真机（建议 API 33+；API 34+ 可同时验证 `foregroundServiceType`），开启 USB 调试；
2. 安装：`./gradlew :app:installDebug`，或 `adb install -r app/build/outputs/apk/debug/app-debug.apk`；
3. 打开 **MediaApp**，等副标题从「正在连接播放服务…」变为「M0 · 播放服务已连接，按 Home 键后应继续播放」；
4. 列表应出现 3 条：`示例音轨 1 · 440 Hz` / `示例音轨 2 · 523 Hz` / `示例音轨 3 · 659 Hz`（副标题：`本地生成 · 无需存储权限`）。

### C1–C6 界面与播放控制

- [ ] **C1 首屏加载**：标题 `MediaApp`；副标题显示「M0 · 播放服务已连接，按 Home 键后应继续播放」；3 条示例音轨可见，无「正在准备示例音轨…」卡住。
- [ ] **C2 点击曲目播放**：点第 1 条，**能听到 440Hz 纯音**；行首变为 `▶`，底部标题显示当前曲名，播放按钮变 `⏸`，进度条随时间前进。
- [ ] **C3 播放 / 暂停**：点 `⏸` → 声音停止、图标变 `▶`、进度停住；再点 `▶` → 从暂停位置继续出声。
- [ ] **C4 进度拖动**：拖动进度条到中间松手 → 从新位置继续播；**拖动过程中滑块不弹回**；左右时间文本与滑块位置一致。
- [ ] **C5 上一首 / 下一首**：`⏭` 切到第 2 条（9s）、再切到第 3 条（12s），列表高亮与底部标题跟随；`⏮` 能回到上一条。
- [ ] **C6 循环模式**：点「循环：列表」按钮依次切换三态（`循环：关` → `循环：列表` → `循环：单曲`）：
  - 列表模式下第 3 条播完应自动回到第 1 条；
  - 单曲模式下当前曲播完应重播当前曲；
  - 关闭模式下第 3 条播完应停止。

### C7–C12 系统集成（M0 重点）

- [ ] **C7 后台播放**：播放中按 Home 键回到桌面，**60 秒后仍能听到声音**；重新打开 App，当前曲目/进度/播放状态仍在。
- [ ] **C8 通知栏控制**：
  - 前置：Android 13+ 在 App 顶部点「开启通知栏控制（Android 13+ 需要授权）」并允许通知（**未授权时看不到通知是预期行为，不算 bug**）；
  - 播放中下拉通知栏，能看到媒体通知（曲名 + `本地生成 · 无需存储权限` + 播放/暂停按钮）；
  - 在通知上点暂停/播放，App 内状态同步变化。
- [ ] **C9 锁屏控制**：锁屏界面可见媒体控件并能控制播放/暂停；若机型不显示，记录机型 / ROM 版本 / 系统媒体控件设置（部分 ROM 默认关闭）。
- [ ] **C10 耳机拔出**：插有线耳机（或连蓝牙耳机）播放中拔出 / 断开 → **自动暂停**（不会切到外放继续响）。
- [ ] **C11 音频焦点**：播放中触发来电，或让另一个 App（音乐/导航/视频）出声 → 本 App 音乐被压低或暂停。
  - 说明：M0 只靠框架默认焦点处理；**通话结束后不自动恢复播放是已知行为**（M3 才做焦点策略）。
- [ ] **C12 最近任务划掉**：
  - 播放中从最近任务划掉 App → **继续播放**（`onTaskRemoved` 对播放中的策略是保留）；
  - 未播放时划掉 App → 服务停止（可选验证：`adb shell dumpsys activity services com.daydreaminger.mediaapp` 无前台服务记录）。

### C13–C14 稳定性与辅助核对（可选）

- [ ] **C13 旋转屏幕**：播放中旋转屏幕 / 切换深色模式，界面重建后播放不中断、状态（曲目/进度/循环模式）保持。
- [ ] **C14 ADB 辅助核对**（可选，任选其一）：
  - `adb shell dumpsys media_session | grep -i mediaapp` → 能看到 MediaApp 的 session；
  - `adb shell dumpsys activity services com.daydreaminger.mediaapp` → 播放时 `PlaybackService` 为前台服务（`isForeground=true`）。

---

## D. 验收结果记录表（测完填写）

| 项 | 内容 |
| --- | --- |
| 机型 / ROM |  |
| Android 版本 / API Level |  |
| 安装方式（installDebug / adb install） |  |
| 测试日期 |  |
| 通知权限是否已授予 |  |
| C 部分结果（通过 / 失败 / 未测 + 失败现象） |  |
| 日志或截图位置（可选） |  |

> 填完把本文件提交即可（`docs/m0-acceptance-checklist.md`）；有失败项时记下「C 编号 + 现象 + 机型/系统版本 + 复现步骤」。

---

## E. 已知限制（不是本轮缺陷，按计划后续处理）

| 现象 | 原因 / 计划 |
| --- | --- |
| Android 13+ 未授权通知时没有媒体通知 | 系统要求 `POST_NOTIFICATIONS`；首页已提供授权入口（M0 设计） |
| 无本地曲库扫描、封面、歌单、搜索 | 属于旧计划 M1/M2；新目标下由 MediaApp 计划 M2/M3 承接（图片/音频素材与时间线） |
| 来电/其他 App 打断后不自动恢复播放 | M0 用框架默认焦点行为；焦点策略与开关属 M3 |
| 通知栏使用应用图标、无独立小图标/封面 | M0 未定制 `MediaStyle` 通知外观，后续里程碑再做 |
| 只有 3 条示例音轨、无导入入口 | M0 用运行时生成 WAV 验证播放链路，不依赖权限与素材 |
| 无 R8 / 签名 release / baseline profile | 属于 M6 交付项 |
