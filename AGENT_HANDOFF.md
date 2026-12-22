# AGENT_HANDOFF.md — 当前交接（2.2 第四阶段）
## 现状
- GitHub curryleno89-ui/Mouse_AI_Manager-Gemini。新分支 feature/mouselab-v22-local 从第三阶段验收归档提交 a4d29d31068c5df7ad1ff2a3b58e09d037514d21 创建；老分支 feature/chatgpt-v22-feedback-2026-12-22 的后续第四阶段试做未纳入本分支，保留不改。
- 第三阶段业务代码验收 5601b0596ce4a34f82d04ccae55a494e0651deda；[CI 51035318249](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51035318249) 108/108，0 失败/错误/跳过，assembleDebug 成功，Room v6 identityHash 7d9866192fe08c1f123ca4505cebcbb9（21 表）。此为第三阶段基线。
- 当前平台仅 Android 单机离线优先；Kotlin/Compose/Material3、Room SQLite、Gradle 9.3.1/AGP 9.1.1、JDK21、SDK36。2.1 正式版本独立包，2.2 开发分支未发布；真机、正式签名/升级、真实数据副本与在线 AI 未验收。
## 已完成的业务（代码级 CI）
- 2.1 基础模块：小鼠档案/双编号、三视图笼位板、繁殖窝及离乳、周换笼单、六阶段基因鉴定、人工胶图、AI 确认写入、实验取材、数据中心及完整 ZIP 备份（21 表、附件 SHA256；旧 JSON 兼容）。真实数据不在 GitHub。
- 2.2 第一阶段：出生数量默认6、步进；快捷出生登记数量/P日龄/MMDD 或 ISO，P0 出生当日，出生日期预览，未知日期/性别，死亡增量或剩余数、撤销死亡；连号起止/数量，记忆录入。
- 第二阶段：Room v5→v6 新增 cages.label；旧主键不改，新笼独立 ID，跨架同名，移动重命名不丢关联。旧 D' 不盲改；架列布局仍待完善。
- 第三阶段：板图单击选中、双击详情、跨笼多选/整笼全选，调笼/性别/品系/死亡两步预览，事务内过期校验，保护快照，页面状态记忆。真机手势/小屏未验证。
- 第四阶段：基因库顶部“管理分区品系库”，Room v7（21 表），迁移保留历史文本，分区常用项、手工关联、批录记忆及多位点候选已接入。新批次显示已配置的关联项，仍需人工选择。缺失判读进入复核。详见专项文档。
- 数据层 f3d6163 [CI 51069847668](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51069847668) 111/111，Debug APK、v7 schema 通过，identityHash d1719977447998222842778db823e66a。Windows 未发现 Java / SDK36，Gradle 验证使用 Actions，本地 SQLite 3.49.1 内存库迁移后 21 表列定义与 v7 一致。
- 界面联动 42996d7 [CI 51070944543](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51070944543) 专项、全量 113/113，失败/错误/跳过均为 0，Debug APK 和 schema 通过。业务提交 9e3f043 补默认目录备份固化、失败记录防误确认及有效版本过滤，最终结果见本分支 Actions。
## 入口与工作方法
- MainActivity → ui/MainViewModel.kt → data/ColonyRepository.kt → RoomPersistence.kt、GenotypingPersistence.kt；Models.kt、GenotypingModels.kt 领域模型；GenotypingRepositorySupport.kt 鉴定服务；ColonyBackupStore.kt 备份。
- ui/components/Modals.kt（建卡及批录/详情），EntryFields.kt（通用录入），ui/screens/BoardBatchDialog.kt（批量预览），GenotypingLibraryAndBatchTabs.kt 等鉴定页面；遵循已有架构并先搜索实际签名。SeedData.kt 当前预置 ErbB4-flox、Villin-Cre，不猜测其他方案。
- Windows 本地先检查 JDK21、SDK36、JAVA_HOME/ANDROID_HOME、Gradle wrapper；仓库有 gradlew 和 wrapper JAR，如无 gradlew.bat 可 Git Bash ./gradlew 或 java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain。CI 已有离线占位配置；不提交真实 Firebase 配置/签名。执行 :app:testDebugUnitTest 和 :app:assembleDebug，先相关测试再全量。按当前分支 CI 核实真实结果。
## 下一步
集中验收 [第四阶段](docs/STRAIN_LIBRARY_DESIGN.md) 的小屏弹窗、跨区录入及手动关联。历史文本不自动映射，CKO 仅分类，不推断实际结果。后续第五阶段 AI（DeepSeek/离线/重号消歧），第六阶段用途分类/集中验收。详细范围 [PHASE_2_2.md](PHASE_2_2.md)。长期历史已归档，不作为现行需求。
