# MouseLab AI 开发交接

本文件是唯一当前交接入口。先读 AGENTS.md，再核对本文件、PHASE_2_2.md、源码与远端。旧验收和实现背景按需查阅[历史记录](docs/history/AGENT_HANDOFF_through_2_2_stage3.md)，其中的旧任务与环境描述不再适用。

## 当前工作区

- 本地 Git 开发，GitHub curryleno89-ui/Mouse_AI_Manager-Gemini，分支 feature/chatgpt-v22-feedback-2026-12-22。每次接手先核对 git status -sb、git rev-parse HEAD、git ls-remote origin 对应分支。禁止直接合并 main 或发布。
- Android Kotlin / Compose，MainActivity → MainViewModel → ColonyRepository → Room。仅 Android 单机。开发基线为 2.2 第三阶段，[CI 51035318249](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51035318249) 成功，历史报告记录 108 项通过。
- 第四阶段变更与剩余验收见 [PHASE_2_2.md](PHASE_2_2.md)。验收以当前提交的 GitHub Actions 为准。真机、真实旧备份副本、原签名升级及联网服务未验收。

## 不可破坏的约束

- mouselab_ai.db，Room v6 共 21 表，identityHash 为 7d9866192fe08c1f123ca4505cebcbb9。保留 v1 到 v6 全部迁移及 v5/v6 schema。禁止破坏性迁移或接触真实鼠群。高危写入先做保护快照再事务提交，保留 ZIP 附件校验与旧备份兼容。
- Mouse.id 是不可复用的主外键，nextMouseSeq 只增不减。toeId 可空、可重复、保留前导零。重号要求消歧。Cage.id 是稳定键，label 是显示号，裸重名拒绝，明确选择使用 @ID。分区由笼派生。出生窝存出生与死亡数，离乳数由档案派生。
- AI 写入必须通过 PendingConfirmation 人工确认与整单事务。禁止 AI 判胶。按位点独立推断，推荐、品系编辑和判读草稿均不得回写基因型。人工确认时拦截冲突，未测位点不能视为阴性。鉴定样本号单调，保留原方案版本和任务快照，实验取材与鉴定分开。不得自动处置动物。
- 自定义品系按名称管理，分区关联用 ID，位点关联已有 Gene.id 或仅登记名称。基因型候选可跨品系复用。SharedPreferences 独立于 Room，换机须另行导出自定义库 JSON，相同名称导入会覆盖配置。历史档案仍存文本，不自动归类。分区记忆只在表单成功保存后写入，不迁移无法确定分区的旧全局默认值。

## 验证与交付

Windows 需要 JDK 21、Android SDK Platform 36，配置 JAVA_HOME、ANDROID_HOME。仓库有 Gradle 9.3.1 Wrapper JAR 和 gradlew，无 gradlew.bat。可用 Git Bash 运行以下命令，或用 java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain 代替 ./gradlew。离线调试配置见 .github/workflows/android-ci.yml，不提交密钥或签名材料。

```sh
./gradlew :app:testDebugUnitTest --tests '*StrainLibraryTest'
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

仅推送当前开发分支，核验 push 对应 SHA 的测试计数、构建、schema 与产物。不得将临时签名调试包用于覆盖正式安装。历史验收追加至 docs/history，避免把长日志堆回本文件。
