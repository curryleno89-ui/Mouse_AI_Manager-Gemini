# 数据库架构与历史数据迁移文档（Room SQLite v4 · 双编号体系 & 基因鉴定模块）

## 1. 版本演进与 Schema 设计

### 版本历史
- **v1**：基础 SQLite Schema（单编号体系，`mice.id` 直接存储业务鼠号）。
- **v2**：`cages` 新增 `rackCode TEXT NOT NULL DEFAULT ''`（`MIGRATION_1_2`）。
- **v3**：引入**双编号体系（Dual-ID Architecture）**（`MIGRATION_2_3`）：
  1. `mice` 表：
     - `id TEXT NOT NULL PRIMARY KEY`：系统自动生成的不可变内部唯一 ID（`M-YYYY-NNNNNN`）。
     - `toeId TEXT NOT NULL DEFAULT ''`：普通业务剪趾编号字段，**无 `UNIQUE` 约束**。
     - 索引：`CREATE INDEX IF NOT EXISTS index_mice_toeId ON mice(toeId)`（非唯一索引，加速按剪趾号检索全量匹配小鼠）。
  2. `system_settings` 表：
     - 新增 `nextMouseSeq INTEGER NOT NULL DEFAULT 1`，持久化内部 ID 单调递增序列，保证应用重启、清理数据或删除小鼠后**永不复用已分配过的内部 ID**。
  3. 关联关系表外键口径统一为 `mouseId`（即 `mice.id`）：
     - `genotype_tests.mouseId`、`litters.sireId`/`damId`、`tissue_samplings.mouseIdsJson`、`audit_logs.targetMiceJson`、`system_settings.pinnedMouseIdsJson`。
- **v4**：引入**基因鉴定全流程持久化 Schema**（`MIGRATION_3_4`，共新增 9 张表及对应非唯一外键索引，完全增量创建，不破坏任何既有小鼠、笼位、窝号及历史事件）：
  1. `genes` & `gene_assay_versions`：基因检测试剂项目（含可选检测类型 `assayType` 与自定义补充名称 `customAssayTypeName`）与不可变检测方案版本历史（`currentVersionId` + `versionNumber`；并通过 `structuredConfigJson` 向后兼容存储多组引物、结构化 PCR 分阶段程序、自定义条带组合判读规则、`ddH₂O` 自动补齐参数以及「目标基因 + WT 内参」双体系配置，旧版纯文本 PCR 程序无法结构化解析时自动保留原文并标记 `legacyProgramNeedsReview`）。
  2. `genotyping_batches` & `genotyping_samples`：鉴定批次（`batchCode` 如 `PCR-2026-001`、`nextSampleNumber`）与批次样本（强制通过 `mouseId` 关联小鼠；`sampleNumber` 仅在本批内唯一且单调递增；允许重号 `toeId` 同时入组）。
  3. `pcr_tasks`：PCR 检测任务（保存当时 `assayVersionSnapshotJson` 方案快照、`calculationJson`、主/内参双体系配液快照 `recipeSnapshotJson` 与 `CONTROL::` 独立手工调整留痕）。
  4. `pcr_gel_images` & `pcr_lane_mappings`：胶图文件路径（私有目录拷贝）与缩放/微调/叠层参数持久化、多排泳道映射（`POS_CTRL`/`NEG_CTRL`/`LADDER`/`SAMPLE`/`EMPTY`）。
  5. `pcr_interpretations` & `genotype_confirmations`：人工条带判读（带版本化修订数组 `revisionsJson`）及最终人工确认归档快照（`beforeGenotype` / `afterGenotype` / `hasConflict`）。
- **v5（当前正式版）**：引入幂等安全的 **`MIGRATION_4_5`**，基于 `PRAGMA table_info` 自动检测并按需补齐历史设备旧版 v4 数据库可能缺失的 `genes.customAssayTypeName`、`gene_assay_versions.structuredConfigJson`、`cages.rackCode`、`facility_racks.sortOrder` 及 `index_mice_toeId`，彻底消除旧版升级启动闪退风险。

## 2. 并发安全的内部 ID 生成机制

在 `ColonyRepository.allocateNextMouseIds(count, year)` 中：
1. 使用协程 `Mutex`（`idAllocMutex`）串行化 ID 分配临界区，防止并发创建小鼠或批量建卡时产生竞争。
2. 在临界区内读取 `system_settings.nextMouseSeq` 与现有 `mice` 表中最大流水号 `maxSerial`，取 `max(settings.nextMouseSeq, maxSerial + 1)` 作为起跳值。
3. 连续生成 `M-<YEAR>-<6位补零流水号>`，校验不与现存主键冲突后，立即写回更新后的 `nextMouseSeq` 到 SQLite。
4. `deleteMicePermanently` 与 `clearAllColonyData` 均**不回退 `nextMouseSeq`**，彻底杜绝历史 ID 复用。

## 3. Room 原地无损迁移

### `MIGRATION_2_3`（v2 → v3）
1. 为 `mice` 添加 `toeId` 列及非唯一索引 `index_mice_toeId`，为 `system_settings` 添加 `nextMouseSeq` 列。
2. 扫描 `mice` 表原有主键：规范内部 ID（`^M-(\d{4})-(\d{1,6})$`）完整保留；旧版裸剪趾号主键逐只分配 `M-YYYY-NNNNNN` 并将原值保留至 `toeId` 列。
3. 基于 1:1 映射同步更新所有关联外键引用，并将 `nextMouseSeq` 设为 `maxSerial + 1`。

### `MIGRATION_3_4`（v3 → v4）
1. 在独立事务中执行 `CREATE TABLE IF NOT EXISTS` 与 `CREATE INDEX IF NOT EXISTS`，建立上述 9 张基因鉴定业务表。
2. 全程不修改、不覆盖 v3 已有的 `mice`、`cages`、`litters`、`genotype_tests`、`audit_logs` 等数据。
3. 升级后由 `ColonyRepository.ensureSeeded()`（幂等 `INSERT OR IGNORE` / 空表检测）自动补齐预设基因项目及初始方案版本（`ErbB4-flox`、`Villin-Cre`、`F5-KO`、`Bmal1-KO`、`Rosa26-tdTomato`、`Lgr5-CreERT2`）。

## 4. 历史 JSON 备份迁移与演练校验 (`ColonyRepository.migrateLegacyJsonBackup`)

针对数据中心导入的历史 JSON 备份（含 v1/v2 单编号备份或存在重复剪趾号的历史记录），提供支持演练模式（`applyToDatabase = false`）与正式落库（`applyToDatabase = true`）的迁移引擎：
1. **迁移前强制快照**：正式写入前通过 `exportFullBackupJson()` 保存完整回滚快照至 `LegacyMigrationReport.backupSnapshotJson`。
2. **禁止合并且禁止覆盖重号小鼠**：
   - 每条历史小鼠记录均作为独立个体保留。
   - 已有合法唯一内部 ID 者保留原内部 ID；缺失或碰撞者按单调序号分配新内部 ID 并记录 `MigrationAnomaly`。
   - 完整保留所有剪趾编号、笼号、窝号、基因型、出生日期、性别、状态与备注。
3. **关联重建与歧义阻断（不猜测原则）**：
   - 使用 `linkedSetOf` 聚合旧标识候选集合，避免同一小鼠因 `id` 与 `toeId` 同值被误判为多候选。
   - 仅当历史引用能唯一映射到 1 只小鼠时自动重连外键并计数 `relinkedReferences`。
   - 若历史外键引用对应到多只重号小鼠或缺失目标，**严禁猜测关联**，保留原引用值并输出结构化 `MigrationAnomaly`。
4. **全量校验**：输出 `LegacyMigrationReport`（含 `sourceMouseCount`、`migratedMouseCount`、`preservedInternalIds`、`newlyAssignedInternalIds`、`duplicateToeIdGroups`、`validationPassed`）。

## 5. 测试验证清单

通过 `./gradlew :app:testDebugUnitTest` 在 Robolectric SDK 36 + 真实磁盘 SQLite 下验证通过（**26/26**）：
- **`DualIdSystemTest.kt`（12/12）**：
  - 同剪趾号双鼠同存、并发安全分配、单鼠改号/删除/换笼互不干扰、空剪趾号保存、重号全量检索、重启持久化、Excel/CSV 重号导入、AI 重号消歧阻断、Room v2→v3 迁移、JSON 历史备份迁移异常报告。
- **`GenotypingModuleTest.kt`（11/11）**：
  - 亲本位点独立推断与纯 `Villin-Cre` 不串用 `ErbB4-flox`、批次内单调样本号及同 `toeId` 双鼠独立追踪、25/27 孔 PCR 配液计算/调整留痕与基因方案版本快照隔离、胶图缩放微调参数/泳道映射重启持久化与判读冲突校验/版本修订、未确认不改档案/部分完成不误标阴性/基因型冲突强制拦截与显式确认、Room v3→v4 迁移全量数据保留；以及检测类型向后兼容映射、结构化 PCR 阶段/步骤序列化与复制、可选 bp 条带与自定义判读组合、新建基因 20 μL 自动补齐 `ddH₂O` 与既有配方保护、双体系目标/WT 内参独立计算。
- **`StartupTabletTest.kt`（3/3）**：
  - 平板横屏 (`w1280dp-h800dp-land`) 启动、平板竖屏 (`w840dp-h1280dp-port`) 启动、以及模拟旧版 v4 数据库（缺失新增列）在平板启动时无损迁移至 v5 验证。

## 2.2 Room v5 → v6（开发分支）
仅增加 cages.label，定义 TEXT NOT NULL DEFAULT ''；迁移回填空 label 为原 id，原 id、其他表和所有引用不重写。v5 的 JSON/ZIP 备份读取时补同一字段，v6 输出 schemaVersion=6；v5 软件不会接受 v6 备份，升级前请保留 v5 独立备份。v6 不使用破坏性回退。旧 D' 记录不会自动合并或改名。同名笼必须按架选择；旧 schema 哈希仍由 CI 校验，新 schema 由 Room 生成校验。
