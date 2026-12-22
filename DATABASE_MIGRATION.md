# 当前数据库契约（2.2 开发分支，Room v6）
- 数据库 mouselab_ai.db。正式2.1 v5（21表，identityHash a1e243444ccd7a3421408c9faf335173）；开发基线 v6（21表，7d9866192fe08c1f123ca4505cebcbb9）。真实 schema 归档 app/schemas/com.example.data.MouseLabDatabase/5.json 与 6.json，实体和迁移以 RoomPersistence.kt、GenotypingPersistence.kt 为准。
- 保留 MIGRATION_1_2 到 MIGRATION_5_6。v3 双编号、v4鉴定表、v5补齐历史列、v6 cages.label TEXT NOT NULL DEFAULT '' 回填原笼 id；旧笼主键及引用不重写。旧 D' 不自动合并/改名。禁止 destructive migration 或删表/改列绕过测试。
- Mouse.id 稳定不可复用；toeId 非唯一，允许重复/空/前导零，关联及审计按内部ID。Cage.id 稳定独立，label 按分区+架区分，明确选择 @ID（存库无前缀）。窝关联与历史保留。流水号在删除/清空/恢复不回退。
- 高危写入保护快照+Room事务；ZIP全库备份含21表及胶图附件校验，旧JSON/ZIP兼容，v5 备份读取补 label。v6 备份不可假设旧版可读；升级前保留v5独立备份。新增任何配置或表时更新完整备份清单、导入校验、旧版本兼容、恢复测试；不使用未备份偏好作为权威数据源。
- 改 schema 时升版本，保留全部旧 schema，增加真实磁盘 Room 旧版迁移、数据关联与备份往返测试，按需更新 CI 校验；不得使用真实用户主库测试。当前实际验收 108/108，CI 51035318249。历史迁移报告可按需查 docs/archive/DATABASE_MIGRATION_historical.md；不能把旧报告逻辑当作当前实现。
