# AGENT_HANDOFF.md — 当前交接（2.2 第六阶段 · 待集中验收）
## 现状
- 用户已单独授权从开发分支发布 GitHub 正式 Release v2.2，包名 com.aistudio.mouselab.krxpzm.v22，versionCode 3，与 2.1 隔离。默认离线，DeepSeek 可选，独立包不启用 Gemini。集中真机验收仍待执行。
- [CI 51101253717](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51101253717) 7e5e366 全量 126/126、Debug APK 与 Room v9 通过。原有密钥不可用后，按用户授权生成专用长期 JKS。以 GitHub Release 标签和附件核实正式发布状态。
- GitHub curryleno89-ui/Mouse_AI_Manager-Gemini。新分支 feature/mouselab-v22-local 从第三阶段验收归档提交 a4d29d31068c5df7ad1ff2a3b58e09d037514d21 创建；老分支 feature/chatgpt-v22-feedback-2026-12-22 的后续第四阶段试做未纳入本分支，保留不改。
- 最新业务 SHA 51eb0cca2ed3324ebc971dd479983caeed23a414，[CI 51086302132](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51086302132) 专项、全量 126/126，失败/错误/跳过均为 0，Debug APK 和 Room v9 校验通过，21 表，identityHash ebab454d2ce88a16bbb91122b2e56658。
- 本机未发现 Java / Android SDK36，Gradle 任务使用 Actions。本地 SQLite 3.49.1 内存库分别验证 v5/v6/v7/v8 到 v9 的列定义、旧值保留及新增字段默认值，未触碰真实数据。
- 当前平台仅 Android 单机离线优先；Kotlin/Compose/Material3、Room SQLite、Gradle 9.3.1/AGP 9.1.1、JDK21、SDK36。2.1 正式版本独立包，2.2 独立安装；真机、正式签名/升级、真实数据副本与在线 AI 未验收。
## 已完成的业务（代码级 CI）
- 2.1 基础模块：小鼠档案/双编号、三视图笼位板、繁殖窝及离乳、周换笼单、六阶段基因鉴定、人工胶图、AI 确认写入、实验取材、数据中心及完整 ZIP 备份（21 表、附件 SHA256；旧 JSON 兼容）。真实数据不在 GitHub。
- 2.2 第一阶段：出生数量默认6、步进；快捷出生登记数量/P日龄/MMDD 或 ISO，P0 出生当日，出生日期预览，未知日期/性别，死亡增量或剩余数、撤销死亡；连号起止/数量，记忆录入。
- 第二阶段：Room v5→v6 新增 cages.label；旧主键不改，新笼独立 ID，跨架同名，移动重命名不丢关联。旧 D' 不盲改；架列布局仍待完善。
- 第三阶段：板图单击选中、双击详情、跨笼多选/整笼全选，调笼/性别/品系/死亡两步预览，事务内过期校验，保护快照，页面状态记忆。真机手势/小屏未验证。
- 第四阶段：基因库顶部“管理分区品系库”，Room v7（21 表），迁移保留历史文本，分区常用项、手工关联、批录记忆及多位点候选已接入。新批次显示已配置的关联项，仍需人工选择。缺失判读进入复核。详见专项文档。
- 第四阶段业务 SHA 9e3f043，含交接文档的 3bc1e7d 已通过 [CI 51072049349](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51072049349)。专项回归、全量 114/114（失败、错误、跳过均为 0）、Debug APK 及 Room v7 schema 校验通过，identityHash d1719977447998222842778db823e66a。正式构建跳过。
- 第五阶段：[AI 助手](docs/AI_ASSISTANT.md) 默认离线，源笼与同名跨架消歧，分区候选提示，确认事务复核，Gemini 和单次密钥 DeepSeek 可选。未更改数据库版本。
- 第五阶段业务 SHA 05e47a063d1f5c9f02db48b810b0cf15ffa99157，[CI 51081762229](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51081762229) 专项通过，全量 119/119，失败/错误/跳过均为 0；Debug APK、Room v7 校验成功，未构建正式版。Windows 无 Java/SDK36，使用 Actions。在线仅验证请求结构与模拟响应，未发送真实请求。
- 第六阶段：[分类词表](docs/MOUSE_CLASSIFICATION.md)。v8 存用途、生长阶段，v9 增繁殖分类、后续实验，基因型沿用原档案。建卡、连号、详情、大盘组合筛选、板图批改、平铺 CSV 和完整备份已接入。入口 data/MouseClassification.kt、ui/components/ClassificationFields.kt、ui/screens/MouseDashboardScreen.kt。
## 2.2 签名与升级
- 必须复用项目外 %USERPROFILE%\MouseLabSigning\v22\MouseLab-AI-2.2.jks 和别名 mouselab-v22，证书有效至 2066-12-23。保持独立包名不变，升级递增 versionCode。证书 SHA-256 及四个 MOUSELAB_V22_* Actions Secrets 名称见 AGENTS.md。
- STORE.dpapi、KEY.dpapi 仅供该 Windows 用户本机解密，需另做离线加密备份。严禁提交或输出私钥、Base64、密码。缺少配置或证书不符时停发，不降级到临时签名。
## 入口与工作方法
- MainActivity → ui/MainViewModel.kt → data/ColonyRepository.kt → RoomPersistence.kt、GenotypingPersistence.kt；Models.kt、GenotypingModels.kt 领域模型；GenotypingRepositorySupport.kt 鉴定服务；ColonyBackupStore.kt 备份。
- ui/components/Modals.kt（建卡及批录/详情），EntryFields.kt（通用录入），ui/screens/BoardBatchDialog.kt（批量预览），GenotypingLibraryAndBatchTabs.kt 等鉴定页面；遵循已有架构并先搜索实际签名。SeedData.kt 当前预置 ErbB4-flox、Villin-Cre，不猜测其他方案。
- Windows 本地先检查 JDK21、SDK36、JAVA_HOME/ANDROID_HOME、Gradle wrapper；仓库有 gradlew 和 wrapper JAR，如无 gradlew.bat 可 Git Bash ./gradlew 或 java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain。CI 已有离线占位配置；不提交真实 Firebase 配置/签名。执行 :app:testDebugUnitTest 和 :app:assembleDebug，先相关测试再全量。按当前分支 CI 核实真实结果。
- AI 入口 ui/components/AiAssistantComponents.kt，解析 ai/MouseAiParser.kt、ai/DeepSeek.kt，本地消歧 ai/AssistantScope.kt，确认 UI 在 ui/components/CommonComponents.kt，回归 AiAssistantRegressionTest。
## 下一步
执行 [2.2 集中验收清单](docs/ACCEPTANCE_2_2.md)，记录真机、物理架列、跨区重号、在线服务和经授权的隔离旧备份副本验收结果。自动化测试不替代集中验收。仅按本次授权发布 2.2，后续版本另行确认，不合并 main。
