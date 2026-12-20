# AGENT_HANDOFF.md — MouseLab AI（双编号体系、笼位管理 & 基因鉴定模块正式交接文档）

## 1. 当前交付状态总览
已完成：
1. **小鼠内部唯一 ID (`mouseId`) 与业务剪趾编号 (`toeId`) 双编号体系**；
2. **笼位管理物理行列对齐与照片式自由缩放拖笼**；
3. **基因鉴定模块完整重构与结构化方案编辑器升级（Room SQLite v5 `MIGRATION_4_5`，6 阶段连续工作流）**；
4. **全量本地自动化测试（26/26 通过）**。

- **编译验证**：`compile_applet` 通过。
- **单元测试验证**：`./gradlew :app:testDebugUnitTest` 共 26 项测试全部通过（`DualIdSystemTest` 12 项 + `GenotypingModuleTest` 11 项 + `StartupTabletTest` 3 项，Robolectric SDK 36 + 磁盘 SQLite 实例）。
- **主入口与核心包**：`com.example`（`data/`、`ai/`、`ui/`）。

## 2. 双编号体系核心约束（后续开发必须遵守）

1. **`Mouse.id`（内部唯一 ID）**：
   - 格式：`M-YYYY-NNNNNN`（例如 `M-2026-000001`）。
   - 生成：`ColonyRepository.allocateNextMouseIds()` 使用 `idAllocMutex` + `system_settings.nextMouseSeq` 并发安全生成。
   - 不可变性与不复用：`saveMouse(isNew = false)` 强制保持原有 `id`；`deleteMicePermanently` 与 `clearAllColonyData` 绝不回退 `nextMouseSeq`。
   - 所有数据库主键、外键（`GenotypingSample.mouseId`、`GenotypeTest.mouseId`、`TissueSampling.mouseIds`、`Litter.sireId`/`damId`、`AuditLog.targetMice`）、Compose `LazyColumn key`、编辑/删除/调笼动作均必须使用 `Mouse.id`。
2. **`Mouse.toeId`（业务剪趾编号）**：
   - 数据库 `mice.toeId` 为普通索引列（`Index(value = ["toeId"])`，**无 `UNIQUE` 约束**）。
   - 允许为空 `""`、允许同笼/同窝/跨笼重号、允许随时修改。
   - UI 主展示优先显示 `mousePrimaryLabel(mouse)` / `mouseToeDisplay(mouse)`，并在存在重号时自动渲染「重号」徽标及窝号/笼号/内部 ID 尾号辅助区分；详单弹窗提供只读内部 ID 展示与独立可编辑剪趾号输入框。
3. **搜索与导入兼容**：
   - `ColonyRepository.searchMiceByToeId` 与前端搜索均返回全部匹配 `toeId` 的个体，绝不默认截断为第一只。
   - `ImportValidator.validateImportBatch` 允许同批次及跨库剪趾号重复，`batchImportMice` 仅为缺失/未指定内部 ID 的记录自动分配新内部 ID。
   - 历史批量分型块导入（`applyGenotypeSheetImport`）和手工取样登记使用 `resolveMouseReferencesFromList`：唯一匹配才落库，遇到重号直接跳过并上报到 `ambiguousToeIds`，禁止猜测。
4. **AI Agent 重号消歧机制**：
   - `MouseAiParser` 解析阶段不再把裸数字补全为 `M-YYYY-` 伪造 ID，创建操作优先写入 `toeIds`/`toeId`。
   - 命中多只小鼠时置 `needsClarification = true` 并阻断自动执行，人工点选具体 `mouseId` 候选后精确执行。

## 3. 基因鉴定模块架构与核心红线

1. **严格禁止 AI 自动识别/判读胶图条带**：条带与基因型判读必须完全由实验员在工作台人工确认，系统仅负责批次编号匹配、配液计算、泳道映射、校验提示与结果归档。
2. **双基因遗传位点独立隔离**：`ParentalInheritanceEngine` 对每只小鼠逐位点独立推理，纯 `Villin-Cre` 亲本绝不会错误混入或推断 `ErbB4-flox`，理论预期结果也绝不自动篡改 `Mouse.genotype`。
3. **批次单调样本号**：`GenotypingSample.sampleNumber`（`1..N`）仅在单批次内唯一且单调递增；删除样本不重排已有序号，追加沿用 `nextSampleNumber`。
4. **25/27 孔配液精确计算与双体系留痕**：`PcrMixCalculator`（$P = H - 2$，$R = \lceil S / P \rceil$，$N_{pos}=R$，$N_{neg}=R$，$L=\lceil (S+2R)/12 \rceil$，$N_{total}=S+2R+L$）区分公共混合体系与单管独立添加试剂（如 `DNA 模板`），手工调整实际用量时永久保留原 `calculatedVolumeUl` 与调整原因；针对「目标基因 + 内参 PCR」自动生成目标基因体系与 WT 内参体系两套独立配液与 `CONTROL::` 前缀独立微调。
5. **结构化检测方案编辑护栏**：支持 4 类检测类型选择及旧类型兼容迁移、PCR 仪器式多阶段/多步骤/循环程序编辑器及从已有基因复制程序（旧程序无法解析时保留原文并标注待补充，不强制套用通用默认实验程序）、可选 bp 条带与自定义组合规则映射（未命中组合归为 `异常组合/待复核`）、仅在新建基因（或新体系）提供 20 μL 总体系（10 μL Mix + 正反引物各 1 μL + 2 μL DNA + 自动补齐 6 μL `ddH₂O`）及体积守恒拦截，绝不覆盖既有已保存基因的实验配方。
6. **非基因型异常状态不自动淘汰**：`条带弱/待复核`、`未检测`、`检测失败` 绝不自动淘汰/死亡小鼠。
7. **确认安全拦截**：未确认判读结果不写入 `Mouse.genotype`；部分完成仅更新已测位点；与原 `Mouse.genotype` 存在冲突时强制触发提醒并拦截静默覆盖，必须经实验员显式确认。
8. **零权限胶图上传**：通过 Android `PickVisualMedia` 选图并拷贝至 `filesDir/genotyping_gels/` 私有存储，不申请 `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`。

## 4. 关键文件索引
- `app/src/main/java/com/example/data/Models.kt`：`Mouse` 双编号字段、格式化与判重工具、`ImportValidator`、`GenotypeSheetParser`、`DataCenterExporter`、`LegacyMigrationReport`。
- `app/src/main/java/com/example/data/GenotypingModels.kt`：基因库/版本、批次/样本、PCR 任务/配液计算引擎（`PcrMixCalculator`）、亲本独立推断引擎（`ParentalInheritanceEngine`）、胶图校验引擎（`GelInterpretationValidator`）、CSV/基因型合并工具（`GenotypingSheetFormatter`）。
- `app/src/main/java/com/example/data/GenotypingPersistence.kt`：9 张基因鉴定 Room 实体表与 `GenotypingDao`。
- `app/src/main/java/com/example/data/GenotypingRepositorySupport.kt`：`GenotypingWorkflowService`（版本化基因库、单调取样号、配液调整与方案快照、胶图参数持久化、版本化判读修订、冲突拦截确认与审计同步）。
- `app/src/main/java/com/example/data/RoomPersistence.kt`：Room v5 数据库定义、`MIGRATION_1_2`、`MIGRATION_2_3`、`MIGRATION_3_4`、`MIGRATION_4_5`（`ALL_MIGRATIONS`）。
- `app/src/main/java/com/example/data/ColonyRepository.kt`：聚合 `GenotypingWorkflowService`、并发安全 ID 分配、检索/消歧解析、CRUD、CSV 导入、`migrateLegacyJsonBackup`。
- `app/src/main/java/com/example/data/SeedData.kt`：初始化演示群体与预设基因库（`ErbB4-flox`、`Villin-Cre` 等 6 个检测项目）。
- `app/src/main/java/com/example/ai/MouseAiParser.kt`：双编号 Prompt、规则引擎、重号消歧与候选绑定。
- `app/src/main/java/com/example/ui/MainViewModel.kt`：主状态流与全量基因鉴定异步动作方法。
- `app/src/main/java/com/example/ui/screens/GenotypingScreen.kt` 及拆分组件（`GenotypingLibraryAndBatchTabs.kt`、`GenotypingGeneEditorDialog.kt`、`GenotypingClippingAndPcrTabs.kt`、`GenotypingGelWorkbenchTab.kt`、`GenotypingConfirmationAndHistoryTabs.kt`）：6 阶段连续工作台 UI 与 7 分页结构化基因方案编辑器。
- `app/src/test/java/com/example/DualIdSystemTest.kt`（12 项）、`GenotypingModuleTest.kt`（11 项）& `StartupTabletTest.kt`（3 项）：本地 Robolectric + Room SQLite 测试集。
- `DATABASE_MIGRATION.md`：v1→v2→v3→v4→v5 数据库结构、升级与历史迁移细则。

## 5. 注意事项与环境限制
- 本环境无真机/ADB 权限，UI 交互需通过 Streaming Emulator 人工验证或 Robolectric/Compose 单元测试覆盖；所有测试类使用 `@Config(sdk = [36])` 以兼容 Robolectric 4.16.1。`app/build.gradle.kts` 已在 `unitTests.all` 自动检测并指向本地 `/home/appuser/.m2/repository` 离线依赖缓存。
- 请勿改动 `debug.keystore`、`debug.keystore.base64`、`build.gradle.kts` 中的签名配置，也不要移除 `metadata.json` 中的 `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`。
