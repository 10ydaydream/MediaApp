# AGENTS.md — MediaApp 项目主规则入口

> 本文件是 MediaApp 的 AI 协作主入口，融合两份真源：
> ① **AIWorkflow 工作流**（`.ai/`：内核规则 + android 能力包 + 项目画像，见 `.ai/README.md`）；
> ② **MediaApp 项目工程规则**（由《Android 图像处理 + NDK + 音视频：AI 提效精简学习计划 v2.0》§3.4 落地，并补第 14 节内容）。
> 项目事实与计划真源：`docs/practice-plan.md`（里程碑 / 能力分级 / 双轨排期 / 求职面试对照 §18）、`docs/m0-acceptance-checklist.md`、`.ai/project/**`。
> 接入时间 2026-12-27；工作流包版本来源 `10_Projects/AIWorkflow/.ai`（`upgrade.py` 可安全升级，`.ai/project/` 为硬隔离区）。

---

## 1. 项目速览

- 定位：Android 音视频练手项目——**图像处理 + 音频 → 视频**（M0 音频基线已完成；M1 起做图片 / 视频 / 音频合成并导出 MP4）。同时是求职作品集与面试知识底座。
- 技术栈：Kotlin 2.2.0 / Jetpack Compose（Material 3，BOM 2024.10.00）/ Media3 1.11.1（ExoPlayer、Session；M1 起 Transformer + Effect）/ AGP 8.11.1 / compileSdk 36 / minSdk 23 / JVM target 17。
- 结构：单模块 `:app`（`com.daydreaminger.mediaapp`）；包按媒体域分：`playback/`、`library/`、`ui/`、`pipeline/`（M1/M2 导出）、`image/`（M2 解码 + 效果链）；取证在 `src/debug/.../dev/`（仅 debug）；规划 `timeline/`（M3）、`audio/`（M4）、`camera|render/`（M5）、`native/`（N1–N2，CMake）。
- 版本纪律：依赖版本只改 `gradle/libs.versions.toml`；不擅自升级 AGP / Kotlin / Media3。
- 当前状态（2026-12-27）：M0 ✅ 已迁移；**M1 ✅ 已完成**（导出卡片 + 4 张测试图 + 真机 6 场景 + UI 走查，`docs/evidence/m1.md`）；**M2 ✅ 管线已完成**（`image/` 解码 + 效果链 + 4 场景，`docs/evidence/m2.md`、`docs/notes/m2-image-effects.md`；效果参数 UI 留 M3）；49 个 JVM 单测 + ktlint 0 + detekt 0；M3–M6 计划中；N1–N6 为底层加练轨道（见 `docs/practice-plan.md` §13）。

## 2. 语言

- 面向用户的回复**默认且强制使用中文**；仅保留必要的英文专业名词 / 技术术语（`MediaCodec`、`StateFlow`、`Compose`、`PTS/DTS`、`rowStride` 等），不得整段英文回复。
- 代码标识符、日志、提交 subject 用英文；注释用中文写「为什么」。

## 3. 加载范围：内核 + 已启用能力包 + 项目事实

- **内核**（`.ai/skills/kernel/` + `.ai/rules/` + `.ai/references/` + 本文件）**始终加载**。
- **能力包**按 `.ai/project/project-profile.yml` 的 `stacks: [android]` 加载（`.ai/skills/packs/android/` 13 个技能）；**未启用的 pack 不要加载**。
- **工具范围**：`tools: [workbuddy]` → 桥接产物为 `.workbuddy/skills/`（23 个技能薄壳，真源在 `.ai/skills/**`）。未列出的工具其配置不应存在，不要临时创建。
- 需要未声明的技术栈（例如将来加 `native` pack）：先上报人类改画像并更新 `last_verified`，再继续；**新增技术栈＝加能力包**，不是复制第二份工作流模板。
- 改动技能 / 画像（`stacks`、`tools`）后**必须重跑** `python .ai/scripts/gen_bridges.py`；`python .ai/scripts/detect_stack.py .` / `detect_arch.py .` 用于拿证据（只读脚本，不自动写画像）。
- 技能真源只改 `.ai/skills/**`；手写桥接只放 `.ai/bridges/`；不要直接编辑 `.workbuddy/skills/*/SKILL.md`（会被覆盖 / 剪除）。

优先阅读顺序（任务开始时）：

1. 本文件 `AGENTS.md`
2. `.ai/rules/common-rules.md`（内核通用规则）
3. `.ai/project/rules/project-rules.md`（MediaApp 项目事实与硬约束）
4. `.ai/project/references/module-map.md` → `architecture.md` → `package-structure.md`（新建文件 / 分包时）→ `api-contracts.md`（媒体 / 文件 / 权限 / 入口时）→ `conventions.md` → `key-classes.md`（涉及具体类时）
5. `docs/practice-plan.md` 当前里程碑章节
6. 目标源码、同包测试、`app/build.gradle.kts`、`gradle/libs.versions.toml`

按需加载（不整文件塞进每个会话）：

- `.ai/project/references/android-kotlin-defaults.md`、`obfuscation.md`、`role-first-example.md`
- `.ai/references/*`：`task-router.md`、`goal-brief.md`、`verification-standard.md`、`anti-patterns.md`、`model-capability.md`、`packs.md`、`handoff-template.md`、`prompt-templates.md`、`orchestration-contract.md`、`spec-inputs.md`、`tool-compatibility.md`、`enforcement-layer.md`
- `.ai/checklists/self-review.md`、`pr-review.md`；`.ai/openspec/template/*`（规格模板）
- `.ai/skills/kernel/*`（11 个：api-contract-first / debug / implementation / learning / openspec / release / requirement-analysis / review / task-breakdown / task-router / testing）
- `.ai/skills/packs/android/*`（13 个：android-architecture / android-bugfix / android-data-network / android-e2e-acceptance / android-feature-dev / android-orchestrator / android-performance / android-quality-release / android-refactor / android-requirements / android-security / android-test-gen / android-ui-platform）

## 4. 七类角色与门禁（AIWorkflow 工作流）

七类角色：产品 Product、架构 Tech Lead、开发 Dev、测试 Test、发布 DevOps、安全与隐私 Security、性能 / SRE。

| 角色 | 核心职责 | 产出 | 权威 |
| --- | --- | --- | --- |
| 产品 Product | 把模糊输入转成可测规格，定义「完成」 | `.ai/specs/<f>/requirements.md`（EARS 验收标准）、需求→模块→测试追溯矩阵 | **唯一可定义 done 的角色** |
| 架构 Tech Lead | 设计、包边界、技术选型、依赖方向 | `.ai/specs/<f>/design.md`、`module-map.md` 更新 | 包边界 / 跨包依赖最终裁决 |
| 开发 Dev | 按规格实现，遵循项目约定 | 代码、单测 | 实现方式自决，但须守 stop conditions |
| 测试 Test | 设计测试、执行验证、独立签收质量 | 测试套件、`test_signoff` | **质量否决权**：未签收不得视为 done |
| 发布 DevOps | 构建、CI、版本、回滚预案 | 可发布产物、流水线配置 | 发布节奏与回滚决策 |
| 安全与隐私 Security | 权限、数据、混淆、依赖许可证评审 | 安全评审结论、必须修复项 | **安全门禁**：高危一票否决 |
| 性能 / SRE | 性能预算、稳定性、资源占用 | 性能基线与测量结论 | **性能门禁**：超预算一票否决（本项目＝未测不得下性能结论） |

- 协作链不可颠倒：开发不得跳过产品规格自行定义「完成」；测试签收独立于开发，不被开发自验替代。
- 大任务 / 跨多阶段（例如「实现 M1 导出」整条线）用 `android-orchestrator` 按「先定角色、再定技能」拆解；工具支持子 agent 时真正派发子任务，不支持时单 agent 仍须按角色门禁自检（不得省略 Test sign-off / Security / Performance 门禁）。
- 每个子任务契约（brief / deliverable / `role` 字段）见 `.ai/references/orchestration-contract.md`。

## 5. 任务分流（Task Router，动手前第一步）

动手前先判断「本任务该用多强的流程」（判据与输出 schema 见 `.ai/references/task-router.md`；第 0A 步读画像，第 0B 步读 `.ai/project/model-profile.yml` 定监督级别）：

- **Simple**（单/少量文件、需求明确、不改架构、低风险）→ 直接执行：Inspect → Implement → Test → Verify。例：改一个纯函数 + 补单测、修文案、更新文档章节。
- **Normal**（多文件、需探索、需测试、可能有设计取舍）→ 按需选 1–3 个专家技能，歧义先澄清，必要时走 OpenSpec。例：新增 M1 导出器骨架 + 状态接口、修一个涉及 Service/Connection/UI 三层的 bug。
- **Complex**（跨阶段、架构变更、引入原生 / 新依赖、多角色协作、高风险）→ 交 `android-orchestrator` 走完整角色流水线 + 规格（`android-requirements` → design → tasks → 实现 → 测试签收 → 评审）。例：整个里程碑、引入 NDK / CMake、媒体管线重构。

- 输出 `task_router` YAML（`mode / risk / ambiguity / open_spec / verification_level / packs / profile / agent / trust / stressed_axes / oversight / human_gates / capability_reason / roles / required_skills / reason`）。
- 不确定的维度**往高一级估**；但**禁止「一切皆 Complex」**，也**禁止任何车道跳过验证**。
- 监督级别（OV0–OV3+）来自 `.ai/references/model-capability.md`：读 `.ai/project/model-profile.yml`，未登记 / `default_trust: low` 时保守处理；人工审批项与 stop condition 一律至少 OV2；不可逆操作须人类执行；**不得由模型自评能力强弱**，也不得为降低监督级别收窄 `stressed_axes`。

## 6. 默认工作流

0. 不确定流程强度 → 先按 Task Router 分流并定验证级别。
1. 用 1–2 句话复述任务、对应里程碑 / 能力域与验收标准。
2. 列出可能受影响的重叠包 / 文件（先读 `module-map.md` 与目标源码）。
3. **先设计再编码**：非简单任务先给方案——数据流与线程模型、缓冲区 / 对象的所有权与释放位置、是否发生复制及原因、异常与设备兼容风险、预计修改文件与验证命令。
4. 非简单任务先给简短计划；必要时走 OpenSpec 规格（`android-requirements` → `.ai/specs/<feature>/`）。
5. 实现最小可用改动（一次一个可编译、可验收的功能）。
6. 避免无关重构、格式化噪音与文件移动。
7. 行为变化必须新增 / 更新测试（正常 / 边界 / 非法 / 重复调用 / 资源释放）。
8. 运行验证命令（`bash scripts/check.sh`）并给出结果；无法运行时说明原因、手工验证步骤与剩余风险。
9. 更新文档与事实（`docs/practice-plan.md` 里程碑状态、`docs/evidence/`、`.ai/project/references/*`）。

## 7. 硬约束（内核纪律 + 项目红线）

- **不编造**：不编造 Media3 / MediaCodec / CameraX / JNI API、类名、方法、版本行为、文件路径、权限或资源名；不确定标「待核实」并做 spike（写 `docs/notes/`）。
- **不新增依赖 / 模块 / 权限 / 公共 API 变更**（未经确认）——见第 10 节 stop conditions。
- 未经明确要求：不跨包移动文件、不回滚用户改动、不执行破坏性操作（删除文件、重置分支、改写历史）。
- **不主动** stage / commit / 建分支 / push（除非用户要求）；提交用 Conventional Commits。
- 不记录或暴露密钥 / 令牌 / 隐私数据；本项目不接入网络与埋点。
- **类地图与模块地图按需加载**（`key-classes.md` / `module-map.md`），`AGENTS.md` 只留索引。
- **知识沉淀门禁**：新增顶层包 / 新公开符号 / 某类职责偏移时，必须同步更新 `module-map.md`（含 Public Surface Registry）与 `key-classes.md`；改了 `docs/practice-plan.md` 里程碑状态必须回写 `docs/m0-acceptance-checklist.md` / `docs/evidence/`；未更新不得视为 done。
- **目标准入纪律**：收到任务先按 `.ai/references/goal-brief.md` 检查字段完整性（Simple 只需「目标 + 一句 out of scope」）；**`边界` 或 `验收` 缺失时先追问（≤3 个问题），不得用假设补齐、不得直接动手**；字段齐全则直接执行，不做形式化确认。
- **证据纪律（Definition of Done）**：不得在没有执行证据时宣称完成（`Reasoning ≠ Evidence`）；证据优先级：实际测试 > 实际构建 > 运行时复现 > 静态分析 > 代码检查 > Agent 推理；只能给低等级证据时必须显式声明等级 + 未运行原因 + 剩余风险。详见 `.ai/references/verification-standard.md`。
- **最小变更纪律**：优先 smallest correct change；不因「更干净」重写模块；存量代码先做 archaeology（识别隐性依赖、遗留约定、隐式契约）再动手。
- **人工审批门禁**（运行环境层）：发布 / 发版、公开契约破坏性变更、涉及权限或存储位置变更、密钥 / 签名、不可逆操作——先 Prepare + Verify，再由人类 Approve 才执行。详见 `.ai/references/anti-patterns.md`。
- **交接纪律**：任务未完成 / 被阻塞 / 需换上下文时按 `.ai/references/handoff-template.md` 生成 Handoff，不得以「完成汇报」掩盖未完成状态。
- **扩展纪律**：支持新技术栈＝新增能力包；**禁止复制第二份工作流模板**；pack 只能依赖内核，pack 之间禁止互相依赖（`.ai/references/packs.md`）。
- **能力档案维护**：更换模型 / 工具 / harness，或发生 incident（门禁失败、回归、返工、幻觉、越界、假完成）时，更新 `.ai/project/model-profile.yml` 的轴评级或 `incidents` 并填 `last_verified`。
- 默认中文回复（第 2 节）。

## 8. 构建与验证（提交前必须跑）

```bash
bash scripts/check.sh              # assembleDebug + testDebugUnitTest + ktlintCheck + detekt
bash scripts/check.sh --release    # M6 起追加 assembleRelease（R8 验证）

./gradlew :app:testDebugUnitTest   # JVM 单测（当前 16 例）
./gradlew :app:ktlintCheck         # 格式门禁（.editorconfig：android_studio、max 120、允许尾逗号）
./gradlew :app:detekt              # 静态分析（config/detekt/detekt.yml 白名单，maxIssues=0）
```

- 新功能必须补测试（纯函数 / 状态类优先 host JVM 单测）；**没有设备时不得把「单测绿」当作真机验收**。
- 改动结束后给出可执行的构建与测试命令及其结果；失败日志完整贴出，不藏错。
- **不允许只凭模拟器结果给出性能结论**（性能必须真机、同设备 / 同素材 / 同口径前后对比，并记录设备 / 系统版本 / 输入规格 / Debug|Release / 轮次 / 均值·P50·P95 / 内存峰值）。
- 真机验收：按 `docs/m0-acceptance-checklist.md`（M0）或对应里程碑的验收项执行；结果落 `docs/evidence/<里程碑>.md`。
- 不因「让构建变绿」放宽 `.editorconfig` / `config/detekt/detekt.yml` 阈值或滥用 `@Suppress`。

## 9. 工程与领域硬规则

**通用**：改动范围最小；优先项目已有依赖与官方 API；新增第三方库必须记录版本、Android 支持范围、ABI、维护状态、许可证、选择理由（写 `docs/practice-plan.md` §4）；FFmpeg / OpenCV 等依赖需按**实际构建配置**做许可证审查；每个里程碑的结论带「口径 + 前提 + 同批对比」；文档真源 `docs/practice-plan.md`，验收证据 `docs/evidence/`，spike 与限制 `docs/notes/`；不往仓库塞二进制素材（素材运行时生成，`ToneLibrary` 模式）。

**图像与相机（M2 / M5 / N3 起适用）**

- 图像代码必须明确：`PixelFormat`、宽、高、`rowStride`、`pixelStride`、buffer capacity。
- 不得假定 YUV plane 紧密排列；plane offset 与裁剪区域按 stride 计算。
- `ImageProxy` 关闭后不得再使用其底层 `ByteBuffer`；`ImageReader` 图像同样要及时 close。
- 避免无意义的 YUV→RGB→YUV 往返；能 GPU 做的不要先转 CPU。
- 大图解码必须给采样 / 目标尺寸上限（`inSampleSize` / 目标分辨率），并记录峰值内存。
- 旋转 / 镜像 / 前后摄坐标变换必须有单测或对照用例。

**Native / JNI（N1–N2 起适用）**

- Native 代码必须说明每块内存的所有权与释放位置（RAII / 智能指针优先，禁止无主 `new`）。
- JNI 方法必须说明：调用线程、引用类型（Local / Global / Weak）与释放点、异常检查（`ExceptionCheck`）。
- 线程 attach / detach 必须成对；不得把 `JNIEnv*` 跨线程缓存。
- `DirectByteBuffer` / `GetDirectBufferAddress` 需注明有效期与容量；回调回 Kotlin 时注意局部引用表上限。
- Native Crash 需给出可复现最小输入 + tombstone / 堆栈；不接受「猜测式修复」。

**音视频与时间戳（M1 / M4 / M6 / N4–N5 起适用）**

- 媒体代码必须明确：时间戳单位（微秒）、TimeBase、PTS / DTS、EOS 处理、轨道写入顺序。
- MediaCodec 必须遵循状态机（configure → start → 输入/输出 → EOS → stop → release），说明输入/输出 Buffer 归属与释放，处理格式变化通知。
- `MediaExtractor` / `MediaMuxer` / `MediaCodec` 的异常路径与取消 / 重试必须成对清理资源。
- 实时链路（CameraX 帧、音频采集）必须说明生产者 / 消费者线程、有界队列容量与过载丢帧策略。
- 音画同步偏差必须可测量（抽帧 / 音频 RMS / 时间戳比对），验收 ≤ 1 帧。
- 已知限制写进文档、不假装支持（`Composition` 不支持交叉淡化；`Media3` 部分 `with*` 返回新实例；`EditedMediaItem` 图片场景不硬设 duration）。

**AI 协作要求（先设计再编码）**

一次只做一个可编译、可验收的功能；编码前先输出：数据流与线程模型、每个缓冲区的所有者 / 有效期 / 释放位置、是否发生复制及原因、异常与设备兼容风险、预计修改文件与验证命令。可复用提示词见 `docs/practice-plan.md` §14.3。

## 10. Stop Conditions（命中必须以书面方案上报用户）

1. 新增或升级第三方依赖、新增 Gradle 插件。
2. 引入 NDK / CMake / `.so` / 新 ABI，或改动 `externalNativeBuild`。
3. 新增 Gradle 模块、拆分 `api` / `impl`、跨包大迁移。
4. 新增 Android 权限，或把读写位置从应用私有目录（`filesDir`）改为公共存储 / MediaStore / 相册写回。
5. 修改公开 API 签名：`PlaybackConnection`（含 `PlaybackUiState` 字段语义）、`PlaybackService`、`ToneLibrary.ensureDemoTracks`、`QueueNavigator`、`MusicFormat`。
6. 切换架构范式（`detected:MVVM` ↔ MVI）或引入 ViewModel / DI / 导航库 / 图片加载库。
7. 引入 FFmpeg / OpenCV / libyuv / Oboe 等原生或大型依赖（许可证 + ABI 审查）。
8. 发布动作：改 `versionName` / `versionCode`、打 tag、启用 R8 / `minifyEnabled`、改签名配置。

## 11. 交付前自检

- [ ] `bash scripts/check.sh` 通过；新代码有测试（正常 / 边界 / 非法 / 重复调用 / 资源释放）
- [ ] 用到的 API 与版本已核对官方文档（不凭记忆）；不确定项已标「待核实」并给 spike 方式
- [ ] 数据所有权 / 线程 / 时间戳 / stride / 资源释放已自查
- [ ] 未命中 stop conditions（命中项已上报并获确认）
- [ ] 性能相关改动有同设备同素材前后数据，或明确说明「未测」；模拟器结果未被当作性能结论
- [ ] 文档与证据已更新（`docs/practice-plan.md` / `docs/evidence/` / `docs/notes/` / `docs/m0-acceptance-checklist.md`）
- [ ] 项目事实已同步（`.ai/project/references/module-map.md`、`key-classes.md`、`api-contracts.md`、`project-rules.md` 的 `last_verified`）
- [ ] 如改了技能或画像，已重跑 `python .ai/scripts/gen_bridges.py`
- [ ] 交付说明含：改动文件、执行的验证命令与结果、未验证项与剩余风险、下一步建议

## 12. 学习路线与求职 / 面试目标

- 学习路线 = `docs/practice-plan.md`：产品主线 M（M0–M6）× 底层加练 N（N1–N6，§12 三条数据链路、§13 双轨排期、§11 P0/P1/P2 能力分级）；**求职 / 面试对照见 §18**（职位基础技能、领域知识、工程规范、实测经验 → 作品集证据、自测题、JD 关键词对照）。
- 每个里程碑结束按「四件套」沉淀（面试可直接讲）：**能跑的作品 + 证据数据（`docs/evidence/`）+ 踩坑与取舍（`docs/notes/`）+ 可讲述的原理（`docs/practice-plan.md` §11–§12）**。
- 学习 / 复盘任务用内核技能 `learning`（`.ai/skills/kernel/learning/SKILL.md`）；需求整理用 `android-requirements` + OpenSpec 模板（`.ai/openspec/template/`）；设计与评审用 `android-architecture` / `review` / `android-performance`。
- 面试导向的产出要求：能解释「数据格式 / 所有权 / 线程 / 时间戳 / 测量」五件事，不背 API 名；P0 领域可脱稿讲清，P1 能说用途与取舍，P2 明确说暂缓理由。

## 13. 参考索引（`.ai/` 内）

- 规则层：`.ai/rules/common-rules.md`、`.ai/project/rules/project-rules.md`
- 事实层：`.ai/project/references/{architecture,package-structure,module-map,key-classes,api-contracts,conventions,android-kotlin-defaults,obfuscation,role-first-example}.md`
- 画像与模型：`.ai/project/project-profile.yml`（`stacks: [android]`、`tools: [workbuddy]`、`last_verified: 2026-12-27`）、`.ai/project/model-profile.yml`
- 内核规范：`.ai/references/*.md`（12 个）；检查表：`.ai/checklists/{self-review,pr-review}.md`；规格模板：`.ai/openspec/template/`
- 技能真源：`.ai/skills/kernel/*`、`.ai/skills/packs/android/*`；桥接产物：`.workbuddy/skills/*`
- 项目提示：`.ai/project/prompts/project.prompt.md`；规格（运行时生成）：`.ai/specs/<feature>/`
- 文档：`.ai/README.md`、`.ai/docs/使用教程.md`、`.ai/docs/AI-Native-Engineering-Workflow.md`
