# MediaApp

Android 音视频练手项目：**图像处理 + 音频 → 视频**（图片序列 / 视频片段 + 音频，经滤镜与时间线合成，导出可播放的 MP4）。

> 从 AndroidToolkit 的 `apps:music` 演进而来（2026-12-26 迁入本仓）：原「本地音乐播放器」M0 保留为音频基线，新目标见 [docs/practice-plan.md](docs/practice-plan.md)。
> 关联仓库：[AndroidToolkit](https://github.com/10ydaydream/AndroidToolkit)（能力母体 / 库与技术品牌）、DevNote（个人知识库，本仓作为其 `10_Projects/MediaApp` 子模块与 AndroidToolkit 同级）。

## 当前状态

| 里程碑 | 内容 | 状态 |
| --- | --- | --- |
| **M0** | 音频基线：Media3 ExoPlayer + MediaSessionService 本地播放（Compose，示例音轨运行时生成） | ✅ 已迁移完成 |
| **M1** | 最小合成导出：图片序列 + 音频 → MP4（Media3 Transformer `Composition`） | 计划中 |
| **M2** | 图像处理管线：解码 / 缩放 / 裁剪 / 旋转 / 滤镜 / 文字叠加 | 计划中 |
| **M3** | 时间线与多素材：裁剪 / 拼接 / 顺序与时长 / 预览 | 计划中 |
| **M4** | 音频处理：裁剪 / 淡入淡出 / 混音 / 音画同步 | 计划中 |
| **M5** | 相机与自定义渲染（CameraX、Media3Effect / GLSL） | 可选 |
| **M6** | 性能、稳定性与交付（R8、指标基线、证据表） | 计划中 |

**M0 证据**：`:app:assembleDebug` 通过（debug APK 13.1 MB）；16 个 JVM 单测全绿；`ktlintCheck` / `detekt` 0 问题。真机播放/后台/通知栏验收项沿用旧 M0 清单，待在真机确认。
逐项对照清单（自动门禁 + 静态核对 + 真机勾选 + 结果记录表）：[docs/m0-acceptance-checklist.md](docs/m0-acceptance-checklist.md)。

## 快速开始

环境：JDK 17+、Android SDK（compileSdk 36）、`local.properties` 指向 SDK 或设置 `ANDROID_HOME`。

```bash
./gradlew :app:assembleDebug          # 构建 debug APK
./gradlew :app:testDebugUnitTest      # JVM 单测
./gradlew :app:ktlintCheck            # 格式门禁
./gradlew :app:detekt                 # 静态分析门禁

./scripts/check.sh                    # 一键：debug 构建 + 单测 + ktlint + detekt
./scripts/check.sh --release          # 追加 assembleRelease（R8 验证）
```

## 仓库结构

```
app/                              单模块 Android 应用（包名 com.daydreaminger.mediaapp）
├── src/main/java/com/daydreaminger/mediaapp/
│   ├── MainActivity.kt           Compose 入口
│   ├── playback/                 M0 音频基线：PlaybackService / PlaybackConnection / QueueNavigator / MusicFormat
│   ├── library/                  M0 示例音轨（ToneLibrary，运行时生成 WAV）
│   └── ui/                       Compose 界面
├── src/test/                     16 个 JVM 单测
├── build.gradle.kts              独立构建配置 + ktlint/detekt 门禁
config/detekt/detekt.yml          detekt 白名单规则（与 AndroidToolkit 同源）
docs/practice-plan.md             实践计划（目标、岗位依据、里程碑、验收、排期）
docs/m0-acceptance-checklist.md   M0 验收对照清单（A 自动门禁 / B 静态核对 / C 真机勾选 / D 结果表）
```

**后续新增（按计划）**：`pipeline/`（M1 导出）、`image/`（M2）、`timeline/`（M3）、`audio/`（M4）、`camera/` 或 `render/`（M5）、`docs/evidence/`（各里程碑数据）。

## 依赖与版本

- 纯独立构建：不 `includeBuild` AndroidToolkit，不使用其 convention 插件；版本固定在 `gradle/libs.versions.toml`（AGP 8.11.1 / Kotlin 2.2.0 / compileSdk 36 / media3 1.11.x）。
- 如后续需要 AndroidToolkit 的门面能力（`KvStore` / `FeatureFlag` / `xlog` 等），按 AndroidToolkit ADR_002 通过 JitPack tag 引入，不复制源码。

## 许可证

[Apache-2.0](./LICENSE)
