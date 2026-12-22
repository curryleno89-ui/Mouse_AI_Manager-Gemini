# MouseLab AI（科研小鼠群体智能管理系统 · Android 原生版）

面向科研实验室与转基因小鼠群体的原生 Android 移动管理端（Kotlin + Jetpack Compose + Material 3 + Room SQLite v5）。

> **AI Agent 接手开发**：请先阅读根目录 [`AGENTS.md`](AGENTS.md) 与 [`AGENT_HANDOFF.md`](AGENT_HANDOFF.md)。

## 当前平台范围
- **已实现**：Android 原生应用（手机与平板自适应，`minSdk = 26`，`targetSdk = 36`，`versionName = 2.1`）。
- **尚未开发**：Windows 客户端、iOS APP、Web 管理端、自建后端服务、多设备云端同步。

## 核心特性
- **双编号体系（Dual-ID）**：
  - 内部唯一 ID `Mouse.id`（`M-YYYY-NNNNNN`）：不可变、永不复用，作为主键、外键与 AI 精确操作目标。
  - 业务剪趾号 `Mouse.toeId`：普通非唯一索引字段，允许为空、重复、前导零与修改；搜索返回全部匹配个体。
- **物理笼架对齐画布与周换笼核对单**：支持笼图/矩阵/紧凑三视图、双指缩放、拖笼换位、跨架迁移及快照单导出。
- **窝号繁育与断奶助手**：`Litter.weanedCount` 与 `Litter.count` 基于小鼠表动态派生，支持 PND21 倒计时与逐只离乳编号。
- **基因鉴定全流程（6 阶段工作流，Room v5）**：
  - 基因库与 7 分页结构化方案编辑器（预置 `ErbB4-flox`、`Villin-Cre` 2 个基因，支持 4 类检测类型、多引物、分阶段 PCR 程序、可选 bp 条带规则、20 μL `ddH₂O` 自动补齐及目标/WT 内参双体系）。
  - 独立遗传位点亲本推断、批次单调样本号、剪尾清单 CSV 导出。
  - 25/27 孔 PCR 配液自动计算与手工覆盖留痕（支持双体系 `CONTROL::` 隔离）。
  - **胶图人工判读工作台**（严禁 AI 自动识别条带）：零权限 Photo Picker 选图并存至应用私有目录，参数持久化、泳道映射、模式 A/B 同步与修订历史。
  - 汇总确认与冲突拦截：未确认不写档案，存在冲突整批拦截并需人工显式确认。
- **AI 自然语言辅助指令**：通过 Firebase AI Logic 调用 `gemini-4-hydrogen`（`ThinkingLevel.LOW`）与降级模型 `gemini-3.5-flash-lite`（`ThinkingLevel.MINIMAL`），附离线规则引擎兜底与重号消歧阻断，所有写操作均需人工确认（请参阅 `AGENT_HANDOFF.md` 的最新动作及验收记录）。
- **数据中心与本地安全**：支持 UTF-8 BOM CSV 导出/导入、全量 JSON 备份恢复与历史单编号备份迁移演练；仅申请 `INTERNET` 权限。

## 环境要求
- JDK 21
- Android SDK（`compileSdk 36`，`targetSdk 36`，`minSdk 26`）
- Gradle 9.3.1（使用项目内置 `./gradlew`，AGP 9.1.1）

## 构建与测试
```bash
# 运行全部本地单元测试（Robolectric SDK 36 + 磁盘 Room SQLite，实际结果见 CI）
./gradlew :app:testDebugUnitTest

# 构建 Debug APK（输出路径：app/build/outputs/apk/debug/app-debug.apk）
./gradlew :app:assembleDebug
```

## 安全与仓库注意
- `.gitignore` 使用锚定规则 `/data/`，不会误忽略 `app/src/main/java/com/example/data/` 源码，并排除了本地数据库文件（`*.db`、`*.sqlite*`）、构建产物与 `.env*`（保留 `.env.example`）。
- **切勿提交真实实验数据库或个人凭据**；公开托管前请自行评估 `app/google-services.json` 与 `debug.keystore*` 的托管策略。
- 详细数据库演进说明见 [`DATABASE_MIGRATION.md`](DATABASE_MIGRATION.md)，完整交接信息见 [`AGENT_HANDOFF.md`](AGENT_HANDOFF.md)。


### GitHub 自动测试及 APK

在维护分支及 main 的 GitHub Actions 中，Android CI 在单元测试和实际测试数检查通过后构建 Debug APK。进入 [Actions](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions)，选择成功运行，在 Artifacts 中下载 `android-ci-offline-debug-apk` ZIP（含 APK）。

**注意：** 当前仓库未保存真实 Firebase 配置与原调试签名；CI 会生成占位配置和临时调试签名，因此该 APK 仅供离线验证，不代表在线 AI 可用，也不保证能覆盖原有安装。若 Android 提示签名不一致，**不要卸载原 APP 或清空数据**；正式升级需使用原签名和合法 Firebase 配置。

### 2.1 独立安装版

在 GitHub Actions 成功运行后下载 `MouseLab-AI-2.1-standalone-offline`（非 debuggable 的签名 release APK）。独立包名 `.v21` 与旧 2.0 并存，全新安装不注入演示鼠群；通过数据中心备份迁移旧数据。详细安装、签名限制及离线能力见 [RELEASE_2.1.md](RELEASE_2.1.md)。


### 2.1 最终验收（2026-12-22）
- 构建提交 `e8afdaeddc60577d2fc8a0fbdd60a2c2283b5eba`，[CI 50965444696](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50965444696)：最终 success；94/94 单测通过（0 失败、0 错误、0 跳过），assembleDebug 与 assembleRelease 均成功。
- [独立离线 release APK](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/50965444696/artifacts/17509027297)，ZIP 约 16.4 MB，2027-01-21 到期。APK SHA256：`ff75d500daa5ff00bb5b6ef2f7f6091628033f5a7893220c5f9d587cf1092ad5`。apksigner v2 验证通过，非 debuggable，包名 `com.aistudio.mouselab.krxpzm.v21`，versionCode 2，versionName 2.1。
- Room schema v5（21 表、identity hash `a1e243444ccd7a3421408c9faf335173`）生成并核验，归档在 app/schemas/com.example.data.MouseLabDatabase/5.json。未改真实数据。
- CI 实际使用临时签名；只能保证该 APK 签名有效，不保证后续构建可覆盖升级。未配置线上 Firebase；真机交互/SAF、Android Lint、实际旧版私有数据迁移仍未实测。首次安装不生成演示鼠群；保留旧版并先备份，再导入。
