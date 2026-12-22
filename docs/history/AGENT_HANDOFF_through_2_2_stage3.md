> 历史存档，仅供追溯。当前交接请读根目录 AGENT_HANDOFF.md。

# AGENT_HANDOFF.md — MouseLab AI（鼠房管理系统）长期开发交接文档

> **文档状态**：唯一权威交接文档（更新日期：`2026-12-22`，基于当前工作区真实源码与实测结果核实）。
> **注意**：`docs/AGENT_HANDOFF.md` 已替换为指向本文件的说明；本文件为唯一权威交接文档。

---

## 1. 项目简介

- **项目名称**：MouseLab AI（科研小鼠群体智能管理系统，`com.aistudio.mouselab.krxpzm`）
- **项目用途**：面向科研实验室（尤其是神经科学与转基因小鼠课题组）的本地离线优先小鼠群体全生命周期管理系统，覆盖小鼠档案、物理笼架可视化、窝号繁育与断奶、基因库/PCR 配液/胶图人工判读、周换笼核对单、数据导入导出/备份以及 AI 自然语言指令辅助录入。
- **最终开发目标**：构建稳定、安全、零数据丢失、可追溯的科研小鼠管理平台，并长期逐步扩展为多端协同系统（**目前仅实现了 Android 原生单机应用**）。
- **目标使用平台**：
  - 当前已实现：Android 原生（手机与平板自适应，`minSdk = 26`，`targetSdk = 36`，`compileSdk = 36`）
  - 未来规划（尚未开发）：Windows 客户端、iOS APP、Web 管理端、独立后端服务与多设备云端同步。
- **典型使用场景**：实验员在屏障鼠房内或实验台旁，使用平板/手机进行建档、查重号、拖笼换位、登记出生窝与 PND21 离乳、生成剪尾清单与 25/27 孔 PCR 配液单、拍摄并人工判读电泳胶图、审核并回写小鼠基因型、导出 UTF-8 BOM CSV 或 JSON 全量备份。

---

## 2. 当前开发状态

- **当前版本**：`versionName = "2.1"`，`versionCode = 2`；Room SQLite Schema **v5**
- **当前开发阶段**：ChatGPT 已接管，基于 Gemini 同步到 `main` 的提交 `03676c6` 建立 `maintenance/chatgpt-stable-2026-12-21`。已恢复自动化测试和离线验证 APK 构建，分批改进 AI 确认链路与基因鉴定。旧 `fix/phase1-data-layer-recovery-2026-12-18` 分支保留历史参考，不直接合并。
- **平台/端侧真实完成度**：

| 维度 | 当前状态 | 真实情况说明（基于源码核实） |
| --- | --- | --- |
| **Android APP** | **已实现（核心可用）** | Kotlin + Jetpack Compose + Material 3，10 个路由页面，35 个主源码文件（24,600+ 行），已通过 `compileDebugKotlin`、`testDebugUnitTest`与 `assembleDebug`（最新实测见第 17 节）。 |
| **Windows 客户端** | 未开始 | 仓库中无任何桌面端代码或工程文件。 |
| **iOS APP** | 未开始 | 仓库中无任何 Swift/iOS 或跨平台 KMP/Flutter 代码。 |
| **Web 管理端** | 未开始 | 仓库中无任何 Web 前端代码。 |
| **后端服务** | 未开始（仅客户端直连 Firebase AI Logic） | 无自建 REST/gRPC/Cloud Functions 后端；仅 AI 解析直接通过 `Firebase.ai` SDK 调用 Gemini（离线可降级到本地规则引擎）。 |
| **数据库** | **已实现（Room SQLite v5）** | 本地 SQLite 文件 `mouselab_ai.db`，21 张业务表 + `index_mice_toeId` 非唯一索引，`MIGRATION_1_2`~`MIGRATION_4_5` 齐全，`identity_hash = a1e243444ccd7a3421408c9faf335173`。 |
| **多设备数据同步** | 未开始 | 无 Firestore/Cloud DB/WebDAV/自建同步代码；仅支持手动导出/导入 ZIP、旧 JSON 备份与 CSV 表格。 |
| **云服务器部署** | 未开始 | 无 Dockerfile、部署脚本或云服务配置。 |
| **GitHub Actions CI** | **已恢复并验证** | `.github/workflows/android-ci.yml` 使用 JDK 21、SDK 36，全部单元测试通过后才打包并上传离线验证 APK。基线提交 `391b3a7` 的测试及构建步骤已成功（run `50828402410`）。AI 确认链路补丁 `dacc992` 的 CI 全量单测、APK 构建及产物上传均成功；PCR 补丁 `d2be2da`（run 50831551544）59 项测试全部通过、APK 上传成功，已安全快进 `main`；第三批 `3085e8a` 的 CI 63 项全部通过，打包及上传成功。 |

- **最近实际完成的任务**：
  1. 从现有 APK 字节码（`.build-outputs/app-debug.apk`）完整重建了此前因 `.gitignore` 误配置 `data/` 而丢失的 `app/src/main/java/com/example/data/` 全部 **8 个 Kotlin 文件**。
  2. 验证 Room v5 生成的 `MouseLabDatabase_Impl.kt` 中 `identity_hash` 与原 APK 完全一致（`a1e243444ccd7a3421408c9faf335173`）。
  3. 修复了恢复过程中发现的签名与语义偏差（`BATCH_CAGE_ENTRY` 的 `toeIds`/`count` 处理、`confirmBatchResults` 原子冲突拦截、`MIGRATION_2_3` 的 `toeId` 提取与 `pinnedMouseIdsJson` 重映射、`migrateLegacyJsonBackup` 替换逻辑、`PcrProgramFormatter.tryParseLegacyProgram` 严格校验、`OverviewSummaryHelper.capacityWarning` 可空返回、`GenotypingSheetFormatter` CSV 签名等）。
  4. 本轮重新执行 `./gradlew :app:testDebugUnitTest`（51/51 通过）和 `./gradlew :app:assembleDebug`（成功产出 24 MB `app-debug.apk`）。
  5. 确认 `.gitignore` 已将 `data/` 改为 `/data/`，并补齐了构建/IDE 缓存忽略项；新建 `AGENTS.md` 与 `CHANGELOG.md`，更新 `AGENT_HANDOFF.md` 与 `README.md`。
- **当前正在处理的任务**：已完成 GitHub 同步及接管。正在 `maintenance/chatgpt-stable-2026-12-21` 修复核心业务；构建验证通过后再合入 `main`。
- **尚未完成的任务**：详见第 10 节 P0–P3 任务清单。
- **已知缺陷与技术债务（全部基于真实源码与构建日志）**：
  1. **AI 确认链路修复中**：本次代码增加未实现动作整单预检、已处理确认单防重放、非法/空确认单阻断、部分执行状态及明确的失败状态；接通 `NUMBER_LITTER`、`WEAN_LITTER`、`UNMARK_LITTER_DEATH`，修正 `UPDATE_LITTER` 对 `remaining/newCount/count` 的兼容。新增 6 项回归测试，维护分支 CI 全量单测、构建和产物上传均已通过。五种此前缺失的操作已在第四批实现并通过 CI。第七批已经实现 AI 整单事务并通过 CI；历史部分提交单仍需人工核对，禁止自动重放。鼠目标消歧和无效批量目标校验已在第三批完成。
  2. **种子基因数量与旧文档不一致**：`SeedData.kt` 当前实际只预置了 **2 个基因**（`gene_erbb4_flox` / `ErbB4-flox` 与 `gene_villin_cre` / `Villin-Cre`），并非旧版文档所写的 6 个（`F5-KO`、`Bmal1-KO`、`Rosa26-tdTomato`、`Lgr5-CreERT2` 当前源码中并不存在）。
  3. **签名与真实 Firebase 配置待正式交付时确认**：Gemini 本地工作区曾有 Firebase 配置与调试签名文件。核查 `main@03676c6` 的完整 Git 树，`app/google-services.json`、`debug.keystore`、`debug.keystore.base64` 均未纳入仓库；当前 CI 使用临时签名和占位配置，仅用于离线测试，不可替代原签名的升级包。正式安装更新需取得原签名/合法 Firebase 配置，使用 CI Secrets 或本地安全构建，严禁提交真实秘密。
  4. **历史遗留冗余文件**：`docs/AGENT_HANDOFF.md` 已重定向到根目录；`MouseLab_Full_UI_Audit_Report.md`、`MouseLab_Round02-01_UI_Audit_Report.md`、`UI_UX_AUDIT.md`、`UI_UX_ROUND01_IMPLEMENTATION_PLAN.md` 为历史审计文档；`DATABASE_MIGRATION.md` 标题仍写着 `v4`（正文包含 v5）。
  5. **编译警告（非阻断）**：`compileDebugKotlin` 当前存在 9 条警告（集中在 `MouseAiParser.kt:794` 冗余 Elvis、`CommonComponents.kt:663` 与 `CageChangeSheetScreen.kt:211` 废弃图标 API、`CageMapAndBoardScreens.kt` 第 704/904/935/945/1500/1781 行的冗余判空/恒假条件/冗余 Elvis）。
  6. **个人实验资料与物资管理模块不存在**：当前仓库中无任何试剂库存、抗体台账、个人样本盒或耗材管理的代码/表结构（与部分历史需求描述不同，需按新功能排期）。
  7. **大文件偏多**：`CageMapAndBoardScreens.kt`（2408 行）、`CommonComponents.kt`（1459 行）、`GenotypingGeneEditorDialog.kt`（1460 行）、`ColonyRepository.kt`（1431 行）、`MouseAiParser.kt`（1397 行）等文件超过 1000 行，后续新增功能时建议逐步拆分。
  8. **无真机/模拟器端到端验证**：本云端构建环境无 ADB/Emulator，仅执行了 Robolectric SDK 36 单元测试与 APK 打包，尚未记录真机实测结果。
  9. **历史 AI Studio 工作区无 Git**：已通过 GitHub 接管并恢复 CI，不需再次手动同步。
  10. **旧版 `Room` 迁移 `exportSchema = false`**：`MouseLabDatabase` 未导出 Room schema JSON 到仓库，未来版本演进建议开启 schema 导出并纳入版本控制以便做严格的 `MigrationTestHelper` 校验。

---

## 3. 技术架构

- **语言与构建**：Kotlin + Gradle Kotlin DSL（Gradle `9.3.1`），AGP `9.1.1`，Compose Compiler `2.4.21`，KSP `2.3.14`，Google Services `4.5.0`，Java `21`。
- **UI 层（Jetpack Compose + Material 3）**：
  - `MainActivity.kt`：单 Activity 入口，基于 `AppRoute` 枚举（10 个路由）与 `rememberSaveable` 管理导航，含 `BackHandler` 与平板/手机自适应布局（`AppShellComponents` / `AppShellSidebars` / `AppShellTopBar`）。
  - `MainViewModel.kt`：统一持有 `StateFlow` 状态（`colony`、`pendingConfirmation`、`aiState`、`executionResult`、`bannerNotice`、`selectedZone`、`activeGenotypingBatchId`、`activePcrTaskId` 等）及所有异步动作方法。
  - `androidx.navigation:navigation-compose` 已声明在依赖中，但当前主界面采用 `AppRoute` 状态切换（由 `NavigationRouteTest` 覆盖）。
- **AI 层**：
  - `AppCheckHelper.kt`：Debug 模式安装 `DebugAppCheckProviderFactory`（可选 Intent Extra 注入调试 token）；Release 模式读取 `recaptcha_site_key` 字符串资源安装 `RecaptchaAppCheckProviderFactory`。
  - `MouseAiParser.kt`：通过 Firebase AI Logic（`Firebase.ai(backend = GenerativeBackend.googleAI())`）调用主模型 `gemini-4-hydrogen`（`ThinkingLevel.LOW`）与自动降级模型 `gemini-3.5-flash-lite`（`ThinkingLevel.MINIMAL`）进行流式结构化解析，并内置离线规则引擎兜底（`fallbackRuleBasedParser`）与双编号重号消歧（`resolveActionAmbiguities` / `resolvePendingActionCandidate`）。
- **数据与持久化层（纯本地 Room SQLite v5）**：
  - `MouseLabDatabase`（`mouselab_ai.db`，`version = 5`，`exportSchema = false`）包含 **21 张表** + `index_mice_toeId` 非唯一索引：
    - 核心 12 张表（`RoomPersistence.kt`）：`facility_zones`、`facility_racks`、`cages`、`mice`、`litters`、`genotype_tests`、`tissue_samplings`、`cage_change_sheets`、`pending_confirmations`、`audit_logs`、`primer_loci`、`system_settings`
    - 基因鉴定 9 张表（`GenotypingPersistence.kt`）：`genes`、`gene_assay_versions`、`genotyping_batches`、`genotyping_samples`、`pcr_tasks`、`pcr_gel_images`、`pcr_lane_mappings`、`pcr_interpretations`、`genotype_confirmations`
  - 数据流：`ColonyDao` 与 `GenotypingDao` 暴露 Room `Flow` → `ColonyRepository` 通过 `combine(...)` 实时计算派生字段（如 `Mouse.zone`、`Litter.weanedCount`）并输出单一快照 `Flow<ColonySnapshot>` → `MainViewModel` → Compose UI。
  - 基因鉴定业务服务：`GenotypingWorkflowService`（位于 `GenotypingRepositorySupport.kt`）负责版本化基因库、单调样本号、PCR 配液与覆盖、胶图参数持久化、版本化判读修订及冲突拦截确认。
- **后端与同步机制**：无自建后端、无云端数据库、无实时多端同步。数据导出/迁移通过 Android 系统 SAF（文件选择器）读写 UTF-8 BOM CSV、ZIP 和旧 JSON 文件。
- **权限清单（`AndroidManifest.xml`）**：仅申请 `android.permission.INTERNET`（用于 Firebase AI Logic），无任何存储/媒体/相机危险权限。选图采用零权限 Android Photo Picker。

---

## 4. 核心文件索引

### 数据层 (`app/src/main/java/com/example/data/`，8 个文件，2026-12-20 恢复)

| 文件路径 | 行数 | 职责与核心类/函数 | 修改注意事项 |
| --- | --- | --- | --- |
| `Models.kt` | 1380 | 常量（`MouseGender`、`MouseStatus`、`MouseOrigin`、`CageType`、`LitterStatus`、`ActionType` 23 个值）、领域模型（`Mouse`、`Cage`、`FacilityZone`、`FacilityRack`、`Litter`、`GenotypeTest`、`TissueSampling`、`CageChangeSheet`、`PendingConfirmation`、`AuditLog`、`ColonySnapshot`）、双编号工具（`isInternalMouseId`、`formatInternalMouseId`、`toeKey`、`mousePrimaryLabel`）、`ImportValidator`、`GenotypeSheetParser`、`DataCenterExporter`（含 `buildCageBlocks(includeEmptyCages)`）、`LegacyMigrationReport`。 | 严禁把 `Mouse.id` 和 `Mouse.toeId` 混用；`Litter.count` 与 `Litter.status` 是派生属性。 |
| `GenotypingModels.kt` | 1362 | `GenotypingStatuses`（含 `ALL_LANE_TYPES: List<Pair<String, String>>`）、`AssayTypeOption`、`PrimerSpec.displaySummary()`、`GeneBandSpec.formattedLabel()`、`GeneAssayVersion`（`bandsSummary`、`allInterpretationOptions`、`effectivePrimers`、`effectiveProgramStages`、`effectiveRecipeItems`、`effectiveControlRecipeItems`、`evaluateBandCombination`）、`PcrProgramFormatter`（`toPreviewRows`、`toReadableText`、`tryParseLegacyProgram`）、`PcrRecipeHelper`、`PcrMixCalculator`、`ParentalInheritanceEngine`、`GelInterpretationValidator`、`GenotypingSheetFormatter`（`buildTailClippingCsv`、`buildPcrMixCsv`）。 | `PcrMixCalculator.buildMixLines` 对公共 Mix 用 `totalReactions`，对单管独立试剂用 `sampleCount + pos + neg`；`tryParseLegacyProgram` 返回 `(stages, parsedOk)`，失败时必须返回 `(emptyList(), false)`。 |
| `GenotypingPersistence.kt` | 1064 | 基因鉴定 9 张 Room `@Entity` 与 `GenotypingDao`。`GeneAssayVersionEntity` 将扩展结构化配置打包在 `structuredConfigJson`；`PCRTaskEntity` 将 `assayType` 与 `controlRecipeSnapshot` 打包在 `recipeSnapshotJson`；`PCRInterpretationEntity` 使用列名 `gelImageId` / `isNonGenotype`。 | **严禁随意改列名或拆列**，否则破坏 Room v5 `identity_hash`。 |
| `GenotypingRepositorySupport.kt` | 671 | `GenotypingWorkflowService`（基因/版本保存、批次单调样本号、PCR 任务快照、双体系 `CONTROL::` 覆盖、胶图参数持久化、版本化判读修订、`buildConfirmationPreviews`、`confirmBatchResults` 原子冲突拦截）。 | `addGelImage` 必须返回非空 `PCRGelImage`；`confirmBatchResults` 在 `!acceptConflicts` 且存在冲突时必须整批拦截不写库；部分完成时 `confirmedCount` 与 `partialCount` 须同时递增。 |
| `RoomPersistence.kt` | 1218 | 核心 12 张 Room `@Entity`、`ColonyDao`、`MouseLabDatabase`（v5，`MIGRATION_1_2`~`MIGRATION_4_5`、`getInstance`、`closeAndResetInstance`）。 | 改表必须新增 Migration 并核对 `identity_hash`；`MIGRATION_2_3` 已对 `pinnedMouseIdsJson` 做 `idMap` 重映射。 |
| `ColonyRepository.kt` | 1431 | 核心数据仓库：`colonyFlow` 聚合、并发安全 `allocateNextMouseIds`（`idAllocMutex`）、CRUD、重号检索与消歧、`executeConfirmation`、CSV 批量导入、`applyGenotypeSheetImport`、`exportFullBackupJson` / `restoreFromBackupJson`、`migrateLegacyJsonBackup`、`clearAllColonyData`。 | `nextMouseSeq` 严禁在删除或清空后回退；AI 确认业务分支已扩展；详见最新第 12–13 节。 |
| `OverviewSummaryHelper.kt` | 329 | 工作台汇总纯函数（`computeOverviewKpiSummary`、`computeZoneOverviewSummary`、`computePendingClipCount`、`computeAnomalies`、`computeHomeTodoSummary`）。 | `ZoneOverviewSummary.capacityWarning` 为 `String?`，容量完整时必须返回 `null`。 |
| `SeedData.kt` | 486 | 初始分区（2 个）、笼架（4 个）、演示小鼠/笼位/窝记录、以及 **2 个预设基因**（`ErbB4-flox`、`Villin-Cre` 及其 `v1.0` 结构化方案与双体系配置）。 | 使用 `MouseGender.M`/`F`、`MouseOrigin.BORN_HERE`。 |

### AI 与入口层

| 文件路径 | 行数 | 职责 |
| --- | --- | --- |
| `app/src/main/java/com/example/MainActivity.kt` | 443 | 单 Activity、初始化 `configureAppCheck`、实例化 DB/Repo/Parser/ViewModel、10 个 `AppRoute` 切换、`BackHandler`、全局弹窗挂载。 |
| `app/src/main/java/com/example/ai/AppCheckHelper.kt` | 69 | Firebase App Check Debug / Release 初始化。 |
| `app/src/main/java/com/example/ai/MouseAiParser.kt` | 1397 | Firebase AI Logic（`gemini-4-hydrogen` / `gemini-3.5-flash-lite`）调用、离线规则引擎、重号消歧与候选绑定。 |
| `app/src/main/java/com/example/ui/MainViewModel.kt` | 657 | 全局状态流管理与所有 UI 操作的协程入口。 |

### 主要 UI 页面与组件 (`app/src/main/java/com/example/ui/`)

- `screens/OverviewAndIncompleteScreens.kt` (431)、`OverviewDashboardComponents.kt` (734)：工作台与待补全清单
- `screens/MouseDashboardScreen.kt` (404)：群体大盘与多维筛选/批处理
- `screens/CageMapAndBoardScreens.kt` (2408)：物理笼架对齐画布、三视图、缩放与拖笼（**体量最大，后续宜拆分**）
- `screens/LitterAndWeaningScreens.kt` (748)：窝号管理与 PND21 断奶助手
- `screens/GenotypingScreen.kt` (305) 及拆分文件：`GenotypingLibraryAndBatchTabs.kt` (739)、`GenotypingGeneEditorDialog.kt` (1460，7 分页结构化方案编辑器)、`GenotypingClippingAndPcrTabs.kt` (848)、`GenotypingGelWorkbenchTab.kt` (1286)、`GenotypingConfirmationAndHistoryTabs.kt` (455)
- `screens/CageChangeSheetScreen.kt` (429)：每周换笼记录快照单
- `screens/ZoneManagerAndAuditScreen.kt` (516)：园区屏障管理与变动审计日志
- `components/Modals.kt` (847)：新建中心（建卡/新窝/连号批录）、小鼠详单编辑（含重号提示）、数据中心（CSV/JSON 导入导出/迁移）、系统配置与版本日志弹窗
- `components/AiAssistantComponents.kt` (379)、`AppShellComponents.kt` (290)、`AppShellSidebars.kt` (271)、`AppShellTopBar.kt` (300)、`CommonComponents.kt` (1459)、`DesignSystemComponents.kt` (575)
- `theme/Color.kt` (43)、`Theme.kt` (67)、`Type.kt` (98)

### 自动化测试 (`app/src/test/java/com/example/`，9 个文件，51 项测试)

- `AiAssistantRegressionTest.kt` (3)：路由上下文、Gemini 失败降级规则引擎、确认写入与拒绝不写入
- `DualIdSystemTest.kt` (12)：双编号存储、并发分配、改号/删除/换笼隔离、空剪趾号、重号全量检索、重启持久化、CSV 重号导入、AI 消歧、Room v2→v3 迁移、JSON 历史迁移
- `GenotypingModuleTest.kt` (11)：亲本独立位点推断、批次单调样本号、25/27 孔配液与快照、胶图参数持久化与校验、冲突拦截与部分完成、Room v3→v4 迁移、4 类检测类型、结构化 PCR 程序、可选 bp 条带组合、20 μL `ddH₂O` 守恒、双体系计算
- `NavigationRouteTest.kt` (9)、`OverviewCapacityTest.kt` (6)、`OverviewExceptionTest.kt` (2)、`OverviewTodoTest.kt` (3)、`OverviewZoneTest.kt` (2)、`StartupTabletTest.kt` (3)

---

## 5. 数据模型及业务规则（原始数据 vs 派生数据）

### 5.1 核心双编号规则
- **`Mouse.id`（原始主键，不可变、不复用）**：格式 `M-YYYY-NNNNNN`，由 `ColonyRepository.allocateNextMouseIds()` 在 `idAllocMutex` 保护下读取 `max(system_settings.nextMouseSeq, maxSerial + 1)` 分配并立即持久化；删除/清空绝不回退 `nextMouseSeq`。所有外键（`GenotypingSample.mouseId`、`GenotypeTest.mouseId`、`TissueSampling.mouseIdsJson`、`Litter.sireId`/`damId`、`AuditLog.targetMiceJson`、`pinnedMouseIdsJson`）与 Compose `key` 必须使用 `Mouse.id`。
- **`Mouse.toeId`（原始业务字段，非唯一索引）**：`mice.toeId` 无 `UNIQUE` 约束，允许空字符串、允许同笼/同窝/跨笼重号、允许保留前导零、允许随时修改。搜索返回全部匹配项；导入/历史关联/AI 目标涉及重号时严禁猜测。

### 5.2 关联关系与事实源（SSOT）

| 数据概念 | 原始持久化字段（SSOT） | 派生字段（禁止单独落库形成双权威） | 业务规则 |
| --- | --- | --- | --- |
| **小鼠与笼位** | `mice.cageId` | `CageBlock.mice` | 空笼号默认归一为 `"待分笼"`。 |
| **笼位与鼠房分区** | `cages.zone`（唯一权威来源） | `Mouse.zone`、`Litter.zone` | 在 `ColonyRepository.corePartAFlow` 中通过 `cageId -> cage.zone` 动态解析，**不存冗余 `zone` 列**。 |
| **小鼠与出生窝** | `mice.litterId` | `Litter.weanedCount` | 按 `normalizeLitterId(litterId)` 统计已有小鼠档案数得到已离乳数。 |
| **亲本关系** | `litters.sireId` / `litters.damId` | 推荐检测基因（`ParentalInheritanceEngine`） | 仅作推荐与理论预期提示，绝不自动覆盖 `Mouse.genotype`；各位点独立推理，不混淆 `Villin-Cre` 与 `ErbB4-flox`。 |
| **未编号幼鼠数量** | `litters.birthCount`、`litters.deadCount` + 派生 `weanedCount` | `Litter.count`、`Litter.status` | `count = (birthCount - weanedCount - deadCount).coerceAtLeast(0)`；状态据此派生为 `全窝死亡` / `已离乳` / `部分离乳` / `待离乳`。 |
| **园区容量与待办** | `facility_racks.capacity`、`cages.rackCode`、`cages.zone` | `ZoneOverviewSummary`、`HomeTodoSummary`、`LabAnomalyItem` | 任一活跃分区缺架、容量 `<= 0` 或存在孤立笼时，`isCapacityComplete = false`、`usageRatio = null` 并展示 `capacityWarning`；完整时 `capacityWarning = null`。 |

### 5.3 核心业务操作的数据变化
- **死亡 / 处死 / 恢复存活**：修改 `mice.status`（`死亡`/`已处死`/`存活`），死亡原因追加到 `mice.notes`，记录 `AuditLog`；恢复存活时可选指定新 `targetCage`。**非基因型异常（`未检测`/`扩增失败`/`条带模糊/待复核`/`异常组合/待复核`）绝不自动淘汰或标死小鼠**。
- **离乳与编号（`weanLitterDetailed`）**：为每只幼鼠调用 `saveMouse(isNew = true)` 分配唯一 `Mouse.id`，写入 `litterId` 与可选 `toeId`（允许留空或重号）；随着 `mice` 表中同 `litterId` 计数增加，`Litter.weanedCount` 自动增加、`Litter.count` 自动减少。
- **转笼（`batchUpdateMice` / `swapOrMoveCage` / `moveCageToRack`）**：更新 `mice.cageId` 或 `cages.rackCode`/`cages.zone`，写入 `AuditLog`；因 `Mouse.zone` 动态派生自 `Cage.zone`，跨区转笼自动生效。

### 5.4 基因鉴定数据模型与规则
- **批次单调样本号**：`GenotypingSample.sampleNumber`（`1..N`）仅在本批次内唯一且单调递增，删除样本不重排，追加沿用 `GenotypingBatch.nextSampleNumber`。
- **PCR 25/27 孔配液公式（`PcrMixCalculator`）**：
  - `samplesPerRow (P) = gelFormatWells - 2`（25 孔→23，27 孔→25）
  - `rowsNeeded (R) = ceil(S / P)`（至少 1）
  - `positiveControls = R`，`negativeControls = R`
  - 新公式 v2：`T = S + 2R`（真实反应管数，含阳性/阴性对照）
  - `lossReactions = ceil(T / 10)`（每 10 管反应增加 1 份公共混合液损耗，向上取整）
  - `totalReactions = T + lossReactions`；Marker 泳道手动配置，默认不预留或计入配液。
  - 公共 Master Mix 乘数为 `totalReactions`，单管独立添加试剂（如 `DNA 模板`）乘数为 `T`。手工覆盖实配量时保留 `calculatedVolumeUl` 与覆盖原因；双体系（目标基因 + WT 内参）使用 `"CONTROL::"` 前缀隔离覆盖键。
  - 历史 v1 使用 Marker 估算量作为额外配液份数，保留原 JSON 快照与数值；仅在实验员明确更改样本或凝胶规格时重算为 v2，编辑备注、状态、实际配液量不会自动重算。新增的 `formulaVersion` 与 `lossReactions` 是计算 JSON 字段，不变更 Room v5 表结构。
- **确认回写安全门**：`saveInterpretations` 仅存版本化判读记录，**绝不修改 `Mouse.genotype`**；只有 `confirmBatchResults` 在人工确认后才回写 `Mouse.genotype`；若 `!acceptConflicts` 且选中小鼠中存在任意冲突，则整批拦截不写库并返回 `conflictWarnings: List<GenotypeConfirmation>`；部分完成仅写入已测位点，不把未测位点误标为阴性。

### 5.5 数据库版本与迁移规则
- `v1 → v2`（`MIGRATION_1_2`）：确保 `facility_racks.sortOrder`、`cages.rackCode`。
- `v2 → v3`（`MIGRATION_2_3`）：重建 `mice` 增加 `toeId` 与非唯一索引 `index_mice_toeId`；规范内部 ID 保留并从流水号补齐 4 位 `toeId`，旧裸编号晋升为新内部 ID 并保留原值作 `toeId`；同步重映射 `genotype_tests`、`litters`、`tissue_samplings`、`audit_logs` 及 `system_settings.pinnedMouseIdsJson`，并持久化 `nextMouseSeq`。
- `v3 → v4`（`MIGRATION_3_4`）：增量创建 9 张基因鉴定表（不触碰核心业务数据）。
- `v4 → v5`（`MIGRATION_4_5`）：幂等使用 `PRAGMA table_info` 检查并补齐 `facility_racks.sortOrder`、`cages.rackCode`、`genes.customAssayTypeName`、`gene_assay_versions.structuredConfigJson` 及 `index_mice_toeId`。
- **v5 `identity_hash`**：`a1e243444ccd7a3421408c9faf335173`。详见 `DATABASE_MIGRATION.md`（注意其标题仍写 v4）。

---

## 6. 功能模块清单

| 模块 | 状态 | 核心文件 | 剩余问题 / 说明 |
| --- | --- | --- | --- |
| 总览工作台 | 已实现 | `OverviewAndIncompleteScreens.kt`, `OverviewDashboardComponents.kt`, `OverviewSummaryHelper.kt` | 完整容量/异常/待办测试全部通过。 |
| 小鼠管理 | 已实现 | `MouseDashboardScreen.kt`, `Modals.kt`, `ColonyRepository.kt` | 支持双编号、重号全量检索、批处理与详单编辑。 |
| 笼位管理 | 已实现 | `CageMapAndBoardScreens.kt`, `Models.kt` | 支持三视图、缩放与拖笼；单文件 2408 行且含 6 条编译警告，后续建议拆分。 |
| 配繁管理 | 部分实现 | `LitterAndWeaningScreens.kt`, `CageMapAndBoardScreens.kt`, `ColonyRepository.kt` | 笼型/状态支持配繁标记与父母本记录；但 AI `START_BREEDING`/`END_BREEDING` 已实现现有笼的状态变更，不自动调笼。 |
| 出生窝管理 | 已实现 | `LitterAndWeaningScreens.kt`, `ColonyRepository.kt` | 支持出生/死亡调整与衍生统计；AI `UNMARK_LITTER_DEATH` 已通过复验；`RENAME_LITTER` 已接通事务化重命名待复验。 |
| 未编号幼鼠管理 | 已实现 | `Models.kt`, `LitterAndWeaningScreens.kt`, `ColonyRepository.kt` | 通过 `Litter.count` 衍生计算与逐只离乳编号管理；AI `NUMBER_LITTER`/`WEAN_LITTER` 已接通实质写库，CI 单元测试已通过。 |
| 每周换笼记录 | 已实现 | `CageChangeSheetScreen.kt`, `ColonyRepository.kt` | 支持生成快照单、草稿保存与提交。 |
| 基因库 | 已实现 | `GenotypingLibraryAndBatchTabs.kt`, `GenotypingGeneEditorDialog.kt`, `GenotypingModels.kt` | 支持 4 类检测类型、多引物、结构化 PCR 程序、可选 bp 规则、双体系与不可变版本；但 `SeedData.kt` 当前仅预置 2 个基因（非旧文档所述 6 个）。 |
| 基因鉴定 | 已实现 | `GenotypingScreen.kt`, `GenotypingClippingAndPcrTabs.kt`, `GenotypingConfirmationAndHistoryTabs.kt`, `GenotypingRepositorySupport.kt` | 6 阶段流程齐全，含冲突拦截与部分完成保护；AI 人工结果、复核取样与结果已接通旧鉴定记录表；胶图工作流独立，仍需人工确认。 |
| PCR 实验记录 | 已实现 | `GenotypingClippingAndPcrTabs.kt`, `GenotypingModels.kt`, `GenotypingRepositorySupport.kt` | 支持 25/27 孔计算、双体系 `CONTROL::` 独立覆盖、配液单 CSV 导出与历史快照。 |
| 胶图判读工作台 | 已实现（本地人工判读） | `GenotypingGelWorkbenchTab.kt`, `GenotypingRepositorySupport.kt` | 零权限选图存私有目录、缩放/微调/叠层持久化、泳道映射、模式 A/B 双向同步与修订历史；严禁 AI 自动识带。 |
| 数据导入导出 | 已实现 | `Models.kt` (`DataCenterExporter`, `ImportValidator`, `GenotypeSheetParser`), `Modals.kt`, `ColonyRepository.kt` | 支持平铺/分块/鉴定 CSV 导出、双编号导入与歧义上报。 |
| 个人实验资料与物资管理 | **未开始** | 无 | 当前仓库无任何试剂/抗体/样本盒/耗材库存相关表与页面（历史交接需求中曾提及，但从未在当前 Android 代码中落地）。 |
| 数据备份恢复 | 已实现（局部待加强） | `ColonyRepository.kt`, `Modals.kt` | 支持 ZIP 完整备份与保护快照、旧 JSON 恢复；`migrateLegacyJsonBackup` 仅合并小鼠与旧鉴定记录，有歧义或冲突整批拒绝，不清空原库。 |
| AI 辅助操作 | 部分实现 | `MouseAiParser.kt`, `AppCheckHelper.kt`, `AiAssistantComponents.kt`, `ColonyRepository.kt` | Gemini 流式解析、离线规则兜底、重号消歧阻断已实测通过；此前缺失的五个动作已接通，第四批 CI 全绿；第七批整单事务、实验取材动作及独立记录已通过 CI；真机和在线 AI 验证待完成。 |
| 用户设置 | 已实现（常用设置） | `Modals.kt` (`SettingsAndChangelogDialog`), `RoomPersistence.kt` (`SystemSettingsEntity`) | 默认操作人和现有分区可编辑，内部流水号只读；外观等更多偏好尚未开发。 |
| 多端同步 | **未开始** | 无 | 无云数据库、账号系统或跨设备同步实现。 |

---

## 7. 用户已经确认的需求与设计决策

### 7.1 用户明确确认的需求（不可擅自违背）
- 鼠房管理是正在持续开发的真实科研业务系统，禁止为了通过编译删除功能或使用假数据/空类掩盖错误。
- **双编号体系**：内部唯一 `Mouse.id` 与允许重复/为空/修改的业务剪趾号 `Mouse.toeId` 严格分离，搜索、导入、AI 操作遇重号不得猜测。
- **严禁 AI 自动判读 PCR 胶图条带**；基因型更新必须经实验员人工确认，且冲突时必须显式拦截确认。
- **严格保持 Room v5 数据库结构与迁移兼容**，不得重置、清空或破坏历史数据。
- **GitHub 作为跨 AI Agent 唯一的代码中转与版本管理平台**，长期协作遵循 `AGENTS.md`（17 条规则）。
- `.gitignore` 必须区分项目源码与本地运行数据（使用 `/data/`，不误忽略 `com.example.data`）。
- 本项目长期希望拓展多端协同与个人实验试剂/抗体/样本/耗材管理（**目前均尚未开始开发**）。

### 7.2 AI 自行作出的技术决定（可按需调整）
- 2026-12-20 从 `.build-outputs/app-debug.apk` 字节码重建缺失的 8 个 `data/*.kt` 文件，并严格对齐 Room v5 `identity_hash`。
- 在 `GenotypingModels.kt` 的 `PcrProgramFormatter.tryParseLegacyProgram` 中收紧单步匹配正则并返回 `(stages, parsedOk)`。
- 在 `RoomPersistence.kt` 增加 `MouseLabDatabase.closeAndResetInstance()` 专供 Robolectric 测试隔离使用。
- 沿用 `MainActivity` 中的 `AppRoute` 状态切换导航（而非强行迁移为 `NavHost` 字符串路由）。
- 在 `AGENTS.md` 中明确根目录 `AGENT_HANDOFF.md` 为唯一权威文档。

### 7.3 尚未确认的设计建议（需后续与用户拍板）
- `app/google-services.json`、`debug.keystore`、`debug.keystore.base64` 是否迁出公开仓库改用 GitHub Actions Secrets 注入。
- 个人实验物资管理模块与多端云同步方案（Firebase Firestore vs 自建后端）的架构选型。
- 是否补齐 `SeedData.kt` 中旧文档提到但实际缺失的 4 个基因预设（`F5-KO`、`Bmal1-KO`、`Rosa26-tdTomato`、`Lgr5-CreERT2`）。
- GitHub 标准 Android CI 工作流已恢复（`.github/workflows/android-ci.yml`）。

> *注：更早期的历史对话已不可访问，上述分类严格基于本轮可访问的文档、源码与近期对话记录，绝无编造。*

---

## 8. 开发环境与启动方法

- **必需工具与版本**：
  - JDK **21**
  - Android SDK（`compileSdk = 36`，`targetSdk = 36`，`minSdk = 26`）
  - Gradle **9.3.1**（通过 `./gradlew` 使用；AGP `9.1.1`）
- **依赖安装**：Gradle 自动解析 `gradle/libs.versions.toml`（无需单独 `npm install`）。若在离线容器运行，`app/build.gradle.kts` 已自动探测 `/home/appuser/.m2/repository`。
- **环境变量说明**：
  - `.env.example` 仅含占位符 `BIND_HOST=`、`PERSISTENCE=`（当前 Android 原生端未引用）。
  - AI 功能依赖 `app/google-services.json`（Firebase AI Logic），**无需手填 `GEMINI_API_KEY`**；Release 版 App Check 需配置字符串资源 `recaptcha_site_key`。
  - **不要创建 `local.properties`** 污染容器环境（如在本机 Android Studio 打开则由 IDE 自行管理且已被 `.gitignore` 忽略）。
- **常用命令**：
  - 运行全部本地单元测试（Robolectric SDK 36 + 磁盘 SQLite）：
    ```bash
    ./gradlew :app:testDebugUnitTest
    ```
  - 构建 Debug APK（产物：`app/build/outputs/apk/debug/app-debug.apk`）：
    ```bash
    ./gradlew :app:assembleDebug
    ```
  - （仅本机连有设备/模拟器时）安装启动：
    ```bash
    ./gradlew :app:installDebug
    ```
- **GitHub Actions 状态**：维护分支已恢复 `.github/workflows/android-ci.yml`。CI 使用临时调试签名与 Firebase 占位配置；离线验证 APK 不具有真实在线 AI 配置，也不能作为原已安装 APP 的直接升级包（签名可能不同）。正式升级包需原签名和合法 Firebase 配置，保留本地数据库，严禁通过卸载应用解决签名冲突。
- **已知环境限制**：
  - AI Studio 云端容器无 Android 模拟器与 ADB，无法跑 `androidTest/`。
  - 当前 AI Studio 工作区不是 Git 仓库（无 `.git`），无法直接执行 `git status` / `git commit` / `git push`。

---

## 9. Gemini 交接基线测试与构建状态（2026-12-21，最新远端验证见第 11 节）

- **Room v5 Schema 校验**：`app/build/generated/ksp/debug/kotlin/com/example/data/MouseLabDatabase_Impl.kt` 中 `identity_hash` = `a1e243444ccd7a3421408c9faf335173`（与原 APK 字节码 **100% 匹配**）。
- **单元测试命令**：`./gradlew :app:testDebugUnitTest` → **`BUILD SUCCESSFUL in 1m 13s`**
  - `com.example.AiAssistantRegressionTest`：3/3 通过
  - `com.example.DualIdSystemTest`：12/12 通过
  - `com.example.GenotypingModuleTest`：11/11 通过
  - `com.example.NavigationRouteTest`：9/9 通过
  - `com.example.OverviewCapacityTest`：6/6 通过
  - `com.example.OverviewExceptionTest`：2/2 通过
  - `com.example.OverviewTodoTest`：3/3 通过
  - `com.example.OverviewZoneTest`：2/2 通过
  - `com.example.StartupTabletTest`：3/3 通过
  - **总计：51 tests, 0 failed, 0 errors, 0 skipped**
- **Debug APK 构建命令**：`./gradlew :app:assembleDebug` → **`BUILD SUCCESSFUL in 4s`**
  - 产物：`app/build/outputs/apk/debug/app-debug.apk`（**24 MB**，`Dec 21 14:44`）
- **未运行的验证项目及原因**：
  - 真机/模拟器 UI 交互与 Firebase 在线 Gemini 调用（云端容器无 ADB/模拟器且离线单元测试未初始化 Firebase App）。
  - Android Lint（未在本次交接中执行）。
  - GitHub Actions 远端构建结果（当前容器无 Git/GitHub API 权限）。

---

## 10. 下一步开发任务（按优先级）

### P0（影响核心正确性与 CI/安全）
1. **同步本工作区到 GitHub 并核查/修复 CI（已完成）**：GitHub 同步已完成，CI 已恢复且已实测通过单元测试、APK 构建、上传。
2. **正式签名与在线 AI 配置**：仓库已核实为私有，真实 Firebase 配置与签名文件未提交；离线 CI 使用占位配置/临时签名。正式升级时需安全提供原签名和合法 Firebase 配置（无需上传数据库、无需卸载旧 APP）。

### P1（核心功能缺失或不完善）
3. **补齐 `ColonyRepository.executeConfirmation` 剩余动作的真实写库逻辑（第四批已验收）**：`BATCH_GENOTYPE`、`REGENOTYPE_SAMPLE`、`REGENOTYPE_RESULT`、`START_BREEDING`、`END_BREEDING`，并补充对应回归测试；窝号重命名已新增并通过远端全量测试与 APK 构建。涉及：`ColonyRepository.kt`、`AiAssistantRegressionTest.kt`。验收标准：AI 确认后真实更新 DB 而非仅记审计日志。
4. **开启 Room `exportSchema = true` 并导出 v5 schema JSON**：用于后续版本升级的自动化迁移校验。涉及：`RoomPersistence.kt`、`app/build.gradle.kts`（KSP schema 目录）、`app/schemas/`。
5. **完善 `SettingsAndChangelogDialog` 为真实可编辑设置（第五批已验收）**：允许修改并持久化 `defaultOperator`、`defaultZone`、`nextMouseSeq` 只读展示等。涉及：`Modals.kt`、`MainViewModel.kt`、`ColonyRepository.kt`。
6. **清理过期标题**：`docs/AGENT_HANDOFF.md` 已重定向；更新 `DATABASE_MIGRATION.md` 标题为 v5。

### P2（体验与代码健康优化）
7. **消除 `compileDebugKotlin` 9 条警告**：处理 `MouseAiParser.kt`、`CommonComponents.kt`、`CageChangeSheetScreen.kt`、`CageMapAndBoardScreens.kt` 中的废弃图标、冗余 Elvis 与恒假条件。
8. **拆分超大源码文件**：优先拆分 `CageMapAndBoardScreens.kt`（2408 行）、`GenotypingGeneEditorDialog.kt`（1460 行）、`CommonComponents.kt`（1459 行），保持单文件 < 600 行。
9. **确认是否补充 `SeedData.kt` 预设基因**（`F5-KO`、`Bmal1-KO`、`Rosa26-tdTomato`、`Lgr5-CreERT2`）及 `migrateLegacyJsonBackup` UI 覆盖前二次确认提示。

### P3（长期扩展功能）
10. **个人实验资料与物资管理模块**（试剂、抗体、样本盒、耗材库存及到期提醒）。
11. **多端数据同步与后端方案设计**（在保护本地离线优先体验的前提下引入云同步与账号体系）。
12. **跨平台客户端规划**（Windows / Web / iOS）。


---

## 11. ChatGPT 接管后的增量进度（2026-12-21）

- 开发基线：`main@03676c6`；维护分支：`maintenance/chatgpt-stable-2026-12-21`。
- 基线 CI：`391b3a7`（[run 50828402410](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50828402410)），已确认最终结论 success；单元测试、assembleDebug、测试报告及离线 APK 上传全部成功。本次未使用真实 Firebase 配置或原签名。
- 本次业务修改：`ColonyRepository.kt`、`RoomPersistence.kt`（仅增加 DAO 查询，**未改变 v5 schema**）、`AiAssistantRegressionTest.kt`。实现编号建档、离乳分笼、撤销整窝死亡/明确数量死亡；检查幼鼠可用数量，保持内部唯一 ID 与重复剪趾号规则。修复数量指令字段兼容，阻止未实现操作产生虚假成功记录；已处理确认单防重复执行。
- 新增 6 项测试（预计总数 57，须以 CI 报告为准）。补丁 `dacc992` 的 [GitHub CI run 50829813021](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50829813021) 最终成功，测试、构建、产物上传通过。若中途出现数据库异常，标为 failed 或保留 executing，禁止重复执行；当前并非整单数据库事务，可能部分提交，需要后续完善原子性及恢复 UI。
- PCR 配液修复：按用户确认的 25/27 孔、每排正负各 1、每十管反应损耗一份（包含对照、向上取整）的口径，Marker 与配液分离；旧计算快照不自动重写，调整样本或规格才升级算法。新增 2 项回归测试并更新旧公式断言；[CI run 50831551544](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50831551544) 最终 success：59 项、0 失败、0 错误、0 跳过，APK 上传成功；已同步到 main。
- 优先下一步：接通剩余 5 个 AI 动作及继续完善整单原子性 → 完善未编号窝管理 → 设置与个人实验资料模块。非重大技术细节自主推进，不再反复要求阶段审批。

- PCR 第二批提交同时增强 CI：输出 XML 汇总的真实测试数、失败数、错误数、跳过数；没有执行测试则阻止构建产物上传。PCR 批实际 CI 汇总为 59 项全部通过；上一已验收离线 APK 见 https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50831551544/artifacts/17452585300 。

- 第三批修改：去除 AI 找不到内部 ID 时截取数字猜测剪趾号的回退；重号保持所有状态的候选、指定源笼不匹配时禁止猜测；选定的内部 ID 必须在真实候选内；批量鼠操作存在任一无效目标时整个操作不写入，成功时可真正执行多鼠更新/删除/恢复。新增 `RENAME_LITTER` 的 DAO 事务：拒绝目标窝号冲突和孤儿引用误归并，更新当前窝和关联小鼠的 `litterId`，保留全部内部 ID 和历史快照。新增 4 项回归测试。Room v5 实体表/字段/迁移保持不变。

- 第三批代码验收：`3085e8a`，[GitHub Actions run 50833640260](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50833640260) 最终 success；实际单元测试 **63 项、0 失败、0 错误、0 跳过**，`assembleDebug` 成功，测试报告与 [离线验证 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50833640260/artifacts/17451928412) 上传成功。下一步安全快进 main 时只纳入此已测试代码和本验收文档（文档提交不改变生产源码）。主分支更新以 GitHub 当前 ref 为准。
- 开发边界：本次没有修改真实小鼠数据、Room v5 表结构或迁移；未验证真机操作、Android Lint 或在线 Firebase。离线 APK 采用临时签名，不能冒险覆盖既有应用签名；正式升级应保留现有 App 数据，使用原签名与合法 Firebase 配置。剩余 5 个 AI 写库动作、确认单整单事务、未编号窝体验、可编辑设置、物资管理及多端云同步均未完成。


## 12. 第四批开发（已验收）
- 接通剩余五种 AI 动作：批量人工基因型、复核取样、复核结果、开始/结束配繁。直接结果有已知基因型冲突则整项拒绝；复核记录可记录冲突、保留原档案；取样与结果对应现有遗传鉴定记录，不自动判读胶图，也不依据处置建议改变生存状态。配繁仅完整现有笼位的状态标记，开始要求已知性别且至少一公一母；结束只恢复配繁状态，不移动小鼠。
- 新增 DAO 原子提交单项基因型记录、配繁状态与审计；编号建档重新核对剩余数量，禁止自动增大出生总数，主记录与审计原子写入（内部流水号可能有间隙）。整体多动作确认单仍可能部分完成。
- 未编号窝在笼位入口支持批量死亡/撤销、独立盘点修正、连续编号与逐只录入；不默认猜测公母或剪趾号。新增五项回归测试，实际 CI 68/68 项全部通过，0 失败、0 错误、0 跳过。Room v5 表结构不变。

## 13. 第五批开发（已验收）
- 可编辑默认操作人/分区，分区须存在；内部流水号只读，设置更新共享 ID 分配互斥锁，不回退编号。复核冲突提供人工二次确认入口，核对实际当前基因型及持久化鉴定记录，结果、档案、审计同一事务提交；拒绝过期/非冲突记录。逐只录入调整数量时保留此前行数据。新增 1 项设置回归测试并增强复核冲突测试。实际远端 69/69 项测试通过，0 失败、0 错误、0 跳过。
- 第五批分支：`feature/chatgpt-settings-review-2026-12-21`；在第四批基础上独立进行 CI，未通过前不合入主分支。本次测试同时覆盖冲突拒绝过期值、人工确认成功和防重放。

- 第四批验收：`af669eb`， [CI 50839937047](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50839937047) 成功；68 项测试全部通过，APK 构建与上传成功，已同步 main。离线 APK：https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50839937047/artifacts/17454803246 。
- 新发现的优先数据保护任务：`exportFullBackupJson` 实际仅导出 zones/racks/cages/mice/litters/genotypeTests，`restoreFullBackupJson` 未恢复 genotypeTests，只做 upsert 合并且非整单事务，未覆盖基因鉴定工作流 9 表及图片、设置、审计等；旧 UI 的“全量”名称不准确。`clearAllColonyData` 还会重置 nextMouseSeq。正式迁移/覆盖恢复前必须修复并加回归测试，暂勿以当前 JSON 作为完整灾备，勿用真实数据验证清空或恢复。另需校正 `TISSUE_SAMPLING` 旧路径把实验取材写成基因鉴定取样的问题。上述均是源码核实的既有问题，本批未改动相关逻辑。

- 第五批验收代码 `75ee9b4`，[CI 50840370784](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50840370784) 最终 success，69 项全部通过，0 失败、0 错误、0 跳过；APK 构建、报告上传、离线安装包上传均成功。[最新离线验证包](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50840370784/artifacts/17455252892)。本轮仅测试数据库，无真实数据库写入；Room v5 schema 未变。主分支将仅纳入成功验收代码与文档。仍未实测真机、在线 Firebase 或原签名升级；不可卸载原 App 来安装临时签名包。


## 14. 2026-12-22 鼠房正式版优先：数据保护第六批（已通过 CI）
- 用户批准优先落地 2.0 Android 鼠房管理；个人科研 2.1（物资、Zotero 文献索引、参考图像、实验方法与专题、AI 结果、PPT 导出）与跨平台暂缓。
- 新增版本化 JSON 备份服务，覆盖 Room v5 21 张业务表及私有胶图原件（Base64 + SHA-256，合计 24 MiB，JSON 48 Mi 字符上限；大库需后续流式 ZIP）。校验格式、表/列/主键与附件后预览；新格式明确确认替换，历史 v5 六表 JSON 仅合并不存在的记录，主键冲突整单回滚，补回原鉴定记录。新格式恢复取消待执行确认单，流水号保持原库和备份高水位。恢复和清空前保存私有保护快照，保留30份且 UI 可选恢复；新图片用唯一文件名，旧文件不删除。失败时可能留下未引用附件，避免取消提交时误删已引用文件。无真实数据操作。
- 清空/重建示例数据走 Room 事务与快照；保留流水号，示例小鼠重新分配内部 ID 并重映射亲本和审计；空库不再自动种入示例小鼠。旧版迁移 CLI 路径与定时备份、其他危险批量操作快照仍待继续完善。真机 SAF 和原签名尚待验证。Room v5 表结构/迁移不变。
- 新增 5 项专项测试：21 表与胶图回读、损坏拒绝、旧版鉴定记录恢复、冲突回滚、流水号与重启/示例行为。实测 74 项，0 失败、0 错误、0 跳过。

- 第六批验收：代码 `794fa90`，[CI 50848960009](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50848960009) 最终 success；74/74 单元测试全部通过，assembleDebug 成功，测试报告与 [离线验证 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50848960009/artifacts/17459930171) 上传成功。本次不改 Room v5 schema，不操作真实数据。主分支仅同步已测试的代码及此验收记录。
- 下一批：优先处理实验取材与基因鉴定取样的语义拆分、AI 确认单整单事务及其他危险写入快照，并完善大胶图库流式备份。正式使用前还需真机 UI、备份恢复操作与原签名升级验证；离线 CI APK 使用临时签名和离线配置，不能替换既有正式签名 App。

## 15. 2026-12-22 第七批：AI 整单事务与实验取材（已通过 CI）
- 明确区分实验取材（tissue_samplings，部位、实验名称、日期、操作人、备注、内部 ID）与基因鉴定/复核取样（genotype_tests）。取材不自动改变生命状态、基因型或笼位；审计记录新增“实验取材”筛选和结构化详情。离线引擎明确剪尾/基因鉴定/复核取样走复核取样，在线提示同样区分。
- AI 确认单统一 Room withTransaction；确认单状态、所有动作、审计和计数器一起提交或回滚；失败保持待确认（新临时单回滚后不存在），不再生成 partial。历史 partial/executing/failed 不自动重放。确认单的保存、编辑、取消与执行使用同一 mutex，已处理的单不能被重新置为 pending。ID 分配遵循 confirmationMutex → idMutex → Room 事务，事务内复用持锁分配函数，避免重入死锁。未提交的编号不对外返回。回滚反馈使用红色错误样式，成功使用明确 committed 字段。
- 高危 AI 动作在发生任何写入前生成一份完整私有快照（一次确认单一份），快照失败阻断执行；保留第六批胶图容量限制。拒绝未知动作、无效目标、部分无效批次、新窝覆盖已有窝及有关联记录的笼删除；其他直接 UI 操作及旧版迁移的快照/事务留下一批。当前不改 Room v5 schema、历史数据、签名或 AI 在线配置。
- 新增 6 项回归测试：多动作逻辑回滚、成功与防重放、SQLite 触发器故障回滚、实验取材数据隔离、离线解析、快照失败阻断。实测 80 项，0 失败、0 错误、0 跳过。

- 第七批代码 `2f9330f`，[CI 50956640312](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50956640312) 最终 success；80/80 单测通过，0 失败、0 错误、0 跳过；assembleDebug 成功，报告与[离线 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50956640312/artifacts/17504962597)已上传。Room v5 schema 不变，未触碰真实数据。正式签名升级及真机体验未验证。
- 下一批优先：直接界面高危写入快照与事务（批量导入/删除、笼与分区管理、周换笼确认、旧 JSON 迁移等），避免直接删除分区却提示“已重新归属”；分析并防止笼位/窝/基因鉴定样本孤儿引用。大型胶图库改流式 ZIP，继续完成正式版验收。实验取材当前通过 AI 写入、审计页面查看，尚无独立人工编辑表单；个人科研 2.1 延后。


## 16. 2026-12-22 第八批：直接操作安全与历史导入（已通过 CI）
- 手动高危写入统一保护快照和 Room 事务，写入失败整批回滚。AI 整单仍使用已有外层事务，内部调用不重复加锁。批量导入只允许更新现存内部 ID 或分配新 ID；不允许复用删除编号，剪趾编号可重复。
- 整笼移动/互换同步更新窝记录；分区、架、笼、小鼠、窝和基因鉴定记录删除时保护关联。周单归档禁止重复确认或被旧草稿覆盖。
- 旧 JSON 迁移只合并小鼠和旧鉴定结果，先预检；有歧义、主键冲突或缺失出生窝时整批不写，保留原数据库。其他旧数据仍不能通过此入口完整迁移。
- 新增 DirectMutationSafetyTest 6 个回归用例并更新旧迁移合同测试；GitHub CI 实测 86/86 通过，0 失败、0 错误、0 跳过。
- 不改变 Room v5 数据库结构，不触碰真实用户文件。仍需大胶图库流式备份及真机验证。

- 第八批验收代码 `c68cd0b`，[CI 50959407869](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50959407869) 最终 success；测试 2m21s，assembleDebug 成功（59s），[离线 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50959407869/artifacts/17505816734) 和[测试报告](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50959407869/artifacts/17504414506) 上传成功。正式签名升级和真机 UI 未验证。下一批优先移除胶图总量 24 MiB 限制的流式 ZIP 备份/快照，再完成实验取材人工入口与真机验收。历史 JSON 合并不迁移其余旧表；此前直接 UI 尚存未覆盖的普通鉴定编辑写入。


## 17. 2026-12-22 第九批：ZIP 流式备份与人工取材（已通过 CI）
- 全量备份/保护快照切换为 v3 ZIP：21 张表及 manifest.json，胶图按独立 ZIP entry 分块流式写入与恢复，SHA-256/长度校验，拒绝未知、重复、路径穿越附件；不将胶图整体加载内存。新 ZIP 胶图合计 2 GiB、单张 256 MiB、最多 19999 附件，元数据仍限制 48 Mi 字符。磁盘不足、缺失胶图或验证不通过阻断写入。快照先写临时再同步重命名，共保留最近 30 份 JSON/ZIP；恢复不删除旧胶图，失败可能留孤立文件。旧 JSON v2/六表仍可恢复，旧 JSON 导出 API 保留。SAF 先生成/复制私有缓存文件以避免持有整包内存。大量快照仍占磁盘，去重/外部备份及真机 SAF 未验证。
- 小鼠大盘多选 → 实验取材：展示内部 ID/剪趾号/笼号、部位/实验名称/日期/操作人/备注，整单写入 tissue_samplings 与审计，保护快照及事务，不改鼠状态、笼位、基因型或 genotype_tests。历史在审计中浏览，暂不提供编辑删除。
- 人工判读、泳道映射、批量剪尾状态增加事务及样本/任务/胶图归属预校验、UI 异常反馈；未改 AI 自动判读禁令。暂不全面改造其他普通鉴定编辑。
- 新增 5 个回归测试；真实 CI 91/91 项全部通过，0 失败、0 错误、0 跳过。Room v5 schema 不变，不触碰正式数据。

- 验收代码 `1e4dc5e`，[CI 50962220421](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50962220421) 最终 success；测试 2m13s，assembleDebug 54s；[离线 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50962220421/artifacts/17505949053)、[测试报告](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50962220421/artifacts/17507136476) 均上传成功。26 MiB 合成胶图备份、快照、恢复后 SHA-256 一致性实际通过。本批未验证接近 2 GiB 的真实手机磁盘压力、真机 SAF/UI 或正式签名升级；旧 JSON 导出 API 仍有 24 MiB 限制，UI 已改用 ZIP。下一批集中正式版验收、存储空间及快照优化、剩余业务入口与真机操作；个人科研管理延后。


## 2.1 发行收尾（2026-12-22）
- 本次目标为 Android 独立离线 release；`-PmouselabStandalone=true -PmouselabOffline=true`，包名 `com.aistudio.mouselab.krxpzm.v21`，保留旧包名的默认构建入口。
- 新安装只初始化基础设置和基因库，不注入演示鼠群；Room 仍为 v5。签名与数据迁移规则见 `RELEASE_2.1.md`。
- CI 必须验证测试、schema 身份、release 签名、包名、版本与非 debuggable 状态；实际结果以 CI 为准。尚无真机测试、联网 Firebase 验证，不宣称跨平台同步。
- 后续任务：固定用户控制的独立签名密钥、真机迁移与功能验证、配置 Firebase（可选）；个人科研管理模块待鼠房核心实际落地后再开工。


### 2.1 最终验收（2026-12-22）
- 构建提交 `e8afdaeddc60577d2fc8a0fbdd60a2c2283b5eba`，[CI 50965444696](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50965444696)：最终 success；94/94 单测通过（0 失败、0 错误、0 跳过），assembleDebug 与 assembleRelease 均成功。
- [独立离线 release APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50965444696/artifacts/17509027297)，ZIP 约 16.4 MB，2027-01-21 到期。APK SHA256：`ff75d500daa5ff00bb5b6ef2f7f6091628033f5a7893220c5f9d587cf1092ad5`。apksigner v2 验证通过，非 debuggable，包名 `com.aistudio.mouselab.krxpzm.v21`，versionCode 2，versionName 2.1。
- Room schema v5（21 表、identity hash `a1e243444ccd7a3421408c9faf335173`）生成并核验，归档在 app/schemas/com.example.data.MouseLabDatabase/5.json。未改真实数据。
- CI 实际使用临时签名；只能保证该 APK 签名有效，不保证后续构建可覆盖升级。未配置线上 Firebase；真机交互/SAF、Android Lint、实际旧版私有数据迁移仍未实测。首次安装不生成演示鼠群；保留旧版并先备份，再导入。

## 2.2 集中修订（2026-12-22，开发分支）
用户确认集中完成实际鼠房录入反馈，不拆成多个正式小版本。任务、首批范围及遗留见 PHASE_2_2.md。第一批保留 Room v5；新建笼位阻止同名覆盖，不代表已实现跨架同名 ID。快速登记三个独立输入，预览后保存。新增 EntryInputTest 和 DirectMutationSafetyTest 回归。此次仅开发验证，CI 尚待运行；主分支及已安装 2.1 不应受影响。下一批优先笼身份 Room 迁移与历史备份，随后选择操作、AI、群体用途、正式发行。维持本交接文档唯一权威入口，完成每批更新测试实际结果与遗留，禁止将真实数据、密钥或 APK 签名材料提交仓库。

## 2.2 第二批：笼位身份拆分（CI 已通过）
- 基线 ea17454 的 CI 51028825490 已最终 success（测试、assembleDebug、v5 schema）。本批升级开发分支 Room v6：仅 cages 新增 label（NOT NULL DEFAULT ''），MIGRATION_5_6 回填旧 ID 为显示笼号；旧主键与小鼠/窝/历史记录引用逐字保持。既有 v1–v5 迁移保留，新 schema 经 CI 验证，待按构建产物提交 6.json。
- 新建笼位独立 CAGE-UUID，显示编号按分区+架号唯一，允许跨架相同编号；旧隐式创建/历史导入路径保留旧编号主键兼容。修改笼号、移动/互换笼位时只修改位置/显示编号，关联个体及出生窝继续引用原稳定 ID。旧 D' 不自动改，104 第二架可新建 D；历史冲突不自动修复。
- 笼位树按分区/架显示，明确选择通过 @ID，手输同名笼号拒绝并要求选择；数据库只保存真实 ID（不保存 @ 前缀）。板图卡片/矩阵按显示编号定位，已占用目标通过 @ID，空槽按本架名。旧历史 AI 确认单中的普通笼号若歧义，在仓库执行边界报错，禁止猜测；AI 端自然语言完整分区/架解析及候选界面稍后完善。
- v5 JSON/ZIP/六表备份升级补 label；v6 备份覆盖仍为21表，保留附件校验、保护快照与原流水号。平铺 CSV 增加笼位内部ID，明确 ID 导入要求已存在；旧裸笼号仍可按唯一名称导入。笼架 CSV 保留 ID，周换笼单新记录存显示编号快照，鉴定的新样本保留采样时位置/ID文本，旧历史不重写。
- 新增及调整测试：真实磁盘 v5→v6、v5 全量备份恢复/v6同名往返、跨架同名/同架拒绝、旧 ID 同名拒绝、移动笼身份与鼠/窝引用稳定。测试与 APK 构建结果等待 CI；未触碰真实数据、未合并 main、未发 2.2 release。
- 待做：真机全流程（特别是拖笼、架位编辑、不同房间同名、旧备份副本）；所有历史/查询页面位置标签美化、独立可配置物理槽位/架列布局及架号身份进一步细分、普通文本输入的完整 AI 消歧、第三阶段单击/双击与批选。此前临时签名问题仍存在。
- 同阶段补强：旧内部键改名后，裸旧键不再自动定位；明确 @ID 仍可选择。匹配架前缀及前导零的等价槽位（如架1的 1D01 与 D1）不可重复新建；矩阵显示保留历史碰撞额外行。笼位选择器显示歧义错误，快捷录入记忆解析为稳定键；周单 CSV 补内部ID，手工导入的剪趾前缀使用显示笼号。新增旧键和 CSV 回读回归测试。

- 首次 CI 51031033149（103 项，5 项失败）发现旧 AI 回归测试在空库直接录入时缺分区；仅在空分区库且属于已知模板时初始化基础鼠房/笼架，不产生演示鼠、不放宽任意未知分区校验。等待补强版重新验收。

- 最终验收：代码 `aaf4035d7e6111606af4b140865862682eac114c`，[CI 51032145249](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51032145249) success；104/104 测试通过（0 failed/error/skipped），测试 2m57s、assembleDebug 1m10s；Room v5 历史 hash 校验及 v6（21表，identityHash `7d9866192fe08c1f123ca4505cebcbb9`）成功。真实生成的 6.json 已归档。[调试 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51032145249/artifacts/17536815341)、[测试报告](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51032145249/artifacts/17534648954) 上传成功。阶段二代码 CI 通过，尚未真机/真实备份副本验收。未发 release、未合并 main。下一批为批量选择/双击详情/视图状态与批操作预览。

## 2.2 第三批：笼位选择交互与批量预览（CI 已通过）
- 笼图、矩阵、紧凑图内鼠行单击切换内部 ID 多选、双击打开详情；本笼全选/清空，跨架跨分区保留选择，已死亡或消失的记录不进入选集。详情提供单只查看按钮，无需依赖双击。拖笼模式禁用鼠行选择。大盘等非笼位板既有交互暂不改变。
- 批量调笼（现有稳定笼 ID）、性别、品系、死亡登记两步录入/预览，逐只显示内部 ID、剪趾号和来源位置；容量超限提示但沿用既有人工决定规则。死亡记录可恢复、不永久删除。基因型批改继续走既有人工鉴定/大盘路径，品系权威库及用途下一批。确认时冻结数据重读所有小鼠/来源笼/目标笼，过期整单拒绝，复用保护快照+事务；错误保留预览，成功移除已操作选集。单鼠快捷转笼也进入预览。
- SaveableStateHolder 保留笼位页面分区/架/视图/手动缩放平移和选集，新增笼容量/架容量步进及有效范围校验，单鼠档案普通保存等待实际写入再关闭。未全面改造其他页面的数量输入、所有异步弹窗；双击/拖动共存、屏幕小或大字体下布局、真机返回位置待验收。
- 无 Room schema 变化；新增 4 个回归测试覆盖重号 ID 选集、明确跨架调笼、过期目标/鼠档拒绝、性别/品系与死亡恢复。CI 待验，不发布正式包、不触碰真实数据。
- 首次 CI 51034788762 编译失败：BoardMatrixCell 重复 @OptIn；合并为单条注解，待重新执行完整测试和构建。

- 第三批验收代码 `5601b0596ce4a34f82d04ccae55a494e0651deda`，[CI 51035318249](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51035318249) 最终 success：108/108 单测，0 failures/errors/skipped；testDebugUnitTest 2m20s，assembleDebug 56s。Room v6 21 表 identityHash `7d9866192fe08c1f123ca4505cebcbb9` 与上一批一致。[离线调试 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51035318249/artifacts/17537591048)、[测试报告](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51035318249/artifacts/17536584755) 上传成功；真机手势/小屏与真实备份仍未验收。下一批：独立品系与基因型字典、历史值兼容、新建表单默认值，用户实际品系不猜测。未合并 main、不发布正式包、不触碰真实数据。
