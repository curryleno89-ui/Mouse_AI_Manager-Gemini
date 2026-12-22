# CHANGELOG.md — MouseLab AI 更新日志

> 仅记录当前代码库与验证记录中可核实的实际变更。

## [2.1] - 2026-12-22
### Release
- Android 独立离线 release 构建，包名 .v21，版本号 2，旧版可并存。
- 正式新安装不预置虚假鼠群；保留基础配置与基因库。
- Room v5 schema 导出与身份校验；保护快照数量及空间保留边界。
- 新增手机启动、空库初始化、快照保留回归覆盖。实际验收以本次 CI 记录为准。
- 离线构建明确禁用在线 Firebase 请求；在线模式须配置合法 Firebase 项目及签名。

## [2.0 开发阶段汇总] - 2026-12-22
### Added
- ZIP 流式全库及胶图库备份/保护快照，兼容旧 JSON；小鼠多选人工实验取材，判读及泳道事务（已通过 CI）。
- AI 确认单整单事务、执行前保护快照与失败反馈；实验取材独立存储及审计详情（已通过 CI）。
- 版本化全库备份、胶图校验、恢复预览、快照列表及高水位保护（已通过 CI 验收）。
- 接通五种 AI 动作、增加未编号窝操作入口与数量保护；第四批 68/68 测试、打包通过。
- 恢复 Android CI：全量单元测试通过后自动构建并上传离线验证 APK。
- AI 确认支持窝编号建档、离乳分笼与撤销未编号幼鼠死亡；新增 6 项回归测试。
### Fixed
- 直接高危写入事务及保护快照；整笼同步迁移窝、保护有关联的删除、阻止周单重复归档、拒绝内部 ID 复用；旧 JSON 非破坏性导入（已通过 CI）。
- 默认操作人及分区可编辑、流水号只读；复核冲突提供明确人工确认并防止过期写入；调整逐只建档数量不清除既有行。
- 未实现的 AI 动作不再写虚假成功审计；重复/已取消确认单不再重复执行；兼容窝数量更新字段。
- 修复 PCR 配液损耗：每 10 管反应增加 1 份公共 Mix，向上取整；Marker 不计入配液；保存历史计算快照与原始体积，非布局编辑不重算。
- CI 汇总真实测试数量并确保实际执行测试后才生成安装包。
- 严格按内部 ID 或真实剪趾号消歧，不再猜测不存在的 ID、不同状态的重复号或错误来源笼；拒绝无效候选与不完整批量目标。
- 接通窝号事务化重命名，保持小鼠内部 ID、关联及历史快照；新增 4 项回归测试。
### Verification
- 第九批 CI 50962220421：91 项全绿，0 失败、0 错误、0 跳过；APK 构建和报告上传成功。[CI](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50962220421) · [离线 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50962220421/artifacts/17505949053)。
- 第八批 CI 50959407869：86 项全绿，0 失败、0 错误、0 跳过；APK 构建和报告上传成功。[CI](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50959407869) · [离线 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50959407869/artifacts/17505816734)。
- 第七批 CI 50956640312：80 项全绿（0 失败、0 错误、0 跳过），APK 构建和报告上传成功。[CI](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50956640312) · [离线 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50956640312/artifacts/17504962597)。
- 第六批 CI 50848960009：74 项测试全部通过（0 失败、0 错误、0 跳过），APK 构建、报告上传成功。[CI](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50848960009) · [离线 APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50848960009/artifacts/17459930171)。
- 第四批 CI 50839937047：68 项全绿，APK 构建成功；第五批 CI 50840370784：69 项全绿，0 失败、0 错误、0 跳过，APK 上传成功。
- 基线 CI 测试、APK 构建及产物上传成功；AI 修复 CI 全量单元测试、打包及上传已成功；PCR 版本 CI 59 项全部通过（0 失败、0 错误、0 跳过），APK 上传成功，已同步 main；第三批代码 `3085e8a` 的 CI run 50833640260 全部成功：63 项测试，0 失败、0 错误、0 跳过，APK 构建与上传成功。离线验证 APK 不等同于正式升级包。
 
## [v2.0 - Handover & Data Recovery] - 2026-12-21
### Added
- 新增根目录 `AGENTS.md`（17 条跨 AI Agent 长期协作规范与项目红线）。
- 新增 `CHANGELOG.md`。

### Fixed & Verified
- 从现有 Debug APK 字节码完整重建此前因 `.gitignore` 误写 `data/` 而丢失的 `app/src/main/java/com/example/data/` 全部 8 个文件（`Models.kt`、`OverviewSummaryHelper.kt`、`SeedData.kt`、`GenotypingModels.kt`、`GenotypingPersistence.kt`、`GenotypingRepositorySupport.kt`、`RoomPersistence.kt`、`ColonyRepository.kt`）。
- 确认 Room v5 `MouseLabDatabase_Impl` 生成的 `identity_hash` 与原 APK 完全一致（`a1e243444ccd7a3421408c9faf335173`）。
- 修复恢复过程中暴露的接口与逻辑差异：
  - `GenotypingModels.kt`：补齐 `PrimerSpec.displaySummary`、`GeneBandSpec.formattedLabel`、`GeneAssayVersion` 辅助方法；`ALL_LANE_TYPES` 恢复为 `List<Pair<String, String>>`；`BatchConfirmationResult.conflictWarnings` 改为 `List<GenotypeConfirmation>`；`GenotypingSheetFormatter` 签名对齐 UI 调用；`PcrProgramFormatter.toPreviewRows` 与 `tryParseLegacyProgram` 严格匹配测试契约。
  - `GenotypingRepositorySupport.kt`：重命名非法 `$` 辅助函数；`addGelImage` 改为非空返回；`confirmBatchResults` 遇未接受冲突时整批拦截不写库，部分完成时同步递增 `confirmedCount` 与 `partialCount`。
  - `ColonyRepository.kt`：`restoreMiceAlive` 支持可空 `targetCage`；`executeConfirmation` 阻断待澄清指令并补齐 `BATCH_CAGE_ENTRY` 对 `toeIds`/`count` 的解析；`migrateLegacyJsonBackup` 在应用落库前替换现有 `mice`/`genotype_tests`。
  - `RoomPersistence.kt`：`MIGRATION_2_3` 从规范内部 ID 派生 4 位 `toeId` 并重映射 `pinnedMouseIdsJson`；补充 `closeAndResetInstance()` 供测试隔离。
  - `OverviewSummaryHelper.kt`：`capacityWarning` 改为可空 `String?`，容量完整时返回 `null`。
  - `Models.kt`：`DataCenterExporter.buildCageBlocks` 参数对齐 `includeEmptyCages: Boolean = true`。
  - `SeedData.kt`：修正 `MouseGender.MALE` 为 `MouseGender.M`。
- 验证结果：`./gradlew :app:testDebugUnitTest` 51/51 全部通过；`./gradlew :app:assembleDebug` 成功生成 24 MB `app-debug.apk`。

### Changed (Docs)
- 全面更新根目录 `AGENT_HANDOFF.md` 与 `README.md`，修正旧版过期数据（如 26→51 项测试、6→2 个实际预设基因、诚实列出 `executeConfirmation` 缺失分支与未开发平台）。
- 更新 `.gitignore`，保留 `/data/` 与敏感数据库忽略规则，补充本地缓存与构建目录忽略规则。

## [v2.0 - Android Native Baseline]（历史基线，对应 Room v1→v5）
- 原生 Android Jetpack Compose + Material 3 重构，内置 10 个路由页面。
- 实现双编号体系（Room `MIGRATION_2_3`）、基因鉴定 9 张表（`MIGRATION_3_4`）及结构化方案配置列幂等补齐（`MIGRATION_4_5`）。
- 接入 Firebase AI Logic（`gemini-4-hydrogen` / `gemini-3.5-flash-lite`）与离线规则引擎兜底、App Check、零权限 Photo Picker 胶图上传及 CSV/JSON 数据中心。


### 2.1 最终验收（2026-12-22）
- 构建提交 `e8afdaeddc60577d2fc8a0fbdd60a2c2283b5eba`，[CI 50965444696](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50965444696)：最终 success；94/94 单测通过（0 失败、0 错误、0 跳过），assembleDebug 与 assembleRelease 均成功。
- [独立离线 release APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50965444696/artifacts/17509027297)，ZIP 约 16.4 MB，2027-01-21 到期。APK SHA256：`ff75d500daa5ff00bb5b6ef2f7f6091628033f5a7893220c5f9d587cf1092ad5`。apksigner v2 验证通过，非 debuggable，包名 `com.aistudio.mouselab.krxpzm.v21`，versionCode 2，versionName 2.1。
- Room schema v5（21 表、identity hash `a1e243444ccd7a3421408c9faf335173`）生成并核验，归档在 app/schemas/com.example.data.MouseLabDatabase/5.json。未改真实数据。
- CI 实际使用临时签名；只能保证该 APK 签名有效，不保证后续构建可覆盖升级。未配置线上 Firebase；真机交互/SAF、Android Lint、实际旧版私有数据迁移仍未实测。首次安装不生成演示鼠群；保留旧版并先备份，再导入。
