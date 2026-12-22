# AGENTS.md — MouseLab AI（鼠房管理系统）跨 Agent 长期开发规范

本文件定义了所有接手本项目的 AI Agent（ChatGPT、Gemini、Claude 等）和人类开发者必须遵守的长期协作规范。

## 一、核心协作规则（17 条铁律）

1. **先读交接文档**：每次接手项目时，必须先完整阅读根目录 `AGENTS.md` 和 `AGENT_HANDOFF.md`。
2. **先核实版本状态**：开发前确认 GitHub 仓库、当前分支、最新 Commit SHA 及工作区状态（是否存在未提交改动或远程冲突）。
3. **以真实源码为准**：所有判断必须基于当前仓库内的真实源码、测试和构建结果，**不得**以历史聊天记录、过期报告或设计草案作为“已实现”的依据。
4. **优先复用现有代码**：先搜索和复用现有模型、Repository 方法、工具函数和 Compose 组件，禁止重复造轮子。
5. **严禁擅自更改已确认的业务规则**：尤其不得破坏双编号体系（`Mouse.id` vs `Mouse.toeId`）、禁止 AI 自动判读胶图、独立遗传位点推理、确认前不改写小鼠档案基因型等核心约束（详见 `AGENT_HANDOFF.md` 第 5、7 节）。
6. **严禁擅自删除功能与数据**：不得为了通过编译或简化实现而删除现有页面、功能模块、历史迁移代码、用户文件或测试。
7. **数据库兼容与迁移优先**：任何 Room Schema 变更必须提升 `version`、提供兼容且幂等的 `Migration`、保持已有历史数据可读，并用 Robolectric + 真实 SQLite 迁移测试验证。
8. **改后必测必构**：每次代码修改后，必须执行与改动相关的单元测试和构建命令（如 `./gradlew :app:testDebugUnitTest` 与 `./gradlew :app:assembleDebug`）。
9. **严禁虚报验证结果**：未实际运行的测试、构建、真机/模拟器校验或 Git 推送，不得描述为“已通过”或“已完成”。
10. **根因修复原则**：出现编译错误或测试失败时，先排查完整错误链与业务根因，禁止通过空实现、硬编码假数据、删除断言或禁用测试来掩盖问题。
11. **及时更新交接文档**：每完成一个实质性开发任务，必须同步更新根目录 `AGENT_HANDOFF.md`（以及必要时的 `CHANGELOG.md`）。
12. **清晰的 Git 提交**：每次正式提交使用规范且清晰的 Commit Message（如 `feat:`、`fix:`、`docs:`、`test:`、`chore:`），区分功能改动与文档改动。
13. **禁止提交秘密与真实实验数据**：不得新增提交 API Key、密码、App Check 调试令牌、个人凭据、真实科研小鼠实验数据库（`*.db`/`*.db-wal`/`*.db-shm`/`*.sqlite*`）或其他敏感信息。
14. **保护 Git 历史**：未经用户明确授权，不得执行 `git push --force`、重写 Git 历史或删除分支。
15. **避免无理由重构**：已经完成且验证通过的模块，在无明确缺陷或新需求前不要大范围重写或挪动文件。
16. **目标导向，安全兜底**：以产出实际可用的软件为目标，避免反复输出冗余计划书和审核报告，但绝对不能跳过数据保护、迁移兼容性、测试和构建验证。
17. **非重大决策自主推进**：用户未明确指定的非重大技术细节，由当前 Agent 自主选择合理方案并直接实现，同时将决策记录到 `AGENT_HANDOFF.md` 中，不必反复询问用户。

## 二、本项目专属工程红线

- **Room 数据库安全**：
  - 数据库文件名固定为 `mouselab_ai.db`，2.1 正式版为 **v5**，精确 `identity_hash = a1e243444ccd7a3421408c9faf335173`；2.2 开发分支通过 MIGRATION_5_6 增加 cages.label，v6 以 CI 生成的 schema 为准。
  - **严禁**随意修改现有实体表名、列名、默认值或删除 `MIGRATION_1_2`~`MIGRATION_4_5`。
  - 注意 `app/src/main/java/com/example/data/` 是核心 Kotlin 源码包；`.gitignore` 必须使用锚定规则 `/data/`，严禁写回无锚定的 `data/`。
- **双编号体系（Dual-ID）**：
  - `Mouse.id`（格式 `M-YYYY-NNNNNN`）是唯一主键、外键、Compose Key 和 AI 精确操作目标，由 `idAllocMutex` + `system_settings.nextMouseSeq` 分配，永不修改、永不复用。
  - `Mouse.toeId` 仅作普通非唯一索引字段（允许为空、重复、修改）。遇到重号时必须展示候选消歧或报告异常，**严禁猜测**。
- **AI 安全边界**：
  - **严禁 AI 自动识别或判读 PCR 胶图条带**。胶图判读结果必须完全由实验员人工录入与确认。
  - AI 自然语言写操作必须走 `PendingConfirmation` 人工二次确认链路（Human-in-the-loop）。
- **权限与构建约束**：
  - 不得申请 `READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO`；选图必须继续使用系统零权限 Photo Picker（`PickVisualMedia`）。
  - 不要随意改动 `debug.keystore`、`debug.keystore.base64`、`app/build.gradle.kts` 中的 `signingConfigs`，也不要移除 `metadata.json` 中的 `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`。
  - 本项目在无模拟器的云端环境测试时，Robolectric 测试类统一使用 `@Config(sdk = [36])`。
- **文档单一权威来源**：
  - 根目录 `AGENT_HANDOFF.md` 是唯一权威交接文档；`docs/AGENT_HANDOFF.md` 为历史副本（待后续 PR 统一清理或改为指引）。
