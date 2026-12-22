# MouseLab AI — Android 原生鼠房管理
Android Kotlin + Jetpack Compose + Room SQLite。当前 2.2 开发分支从第三阶段 CI 验收基线接续，独立于 2.1 正式版。本地开发建议 D:\MouseLab_AI_2.2，以 GitHub 版本管理与 CI 为验收依据。

## 当前入口
- [开发规则](AGENTS.md) · [最新交接](AGENT_HANDOFF.md) · [2.2计划](PHASE_2_2.md) · [第四阶段品系库设计](docs/STRAIN_LIBRARY_DESIGN.md)
- [数据库迁移约束](DATABASE_MIGRATION.md)（改数据层时阅读）。历史文件位于 docs/archive/，默认不扫描。

## 架构及构建
Kotlin/Compose/Material3，Room v6（21表），JDK21、Android SDK36、minSdk26、Gradle 9.3.1（wrapper）。Android 单机，不含 Windows/iOS/Web 客户端、实时云同步或自建后端。真实实验数据及密钥不得上传。
Git Bash 或 Linux 执行 ./gradlew :app:testDebugUnitTest 与 ./gradlew :app:assembleDebug；Windows 无 gradlew.bat 时可用 java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain 加相同 task。CI 离线占位配置见 .github/workflows/android-ci.yml。第三阶段108项测试通过，尚未真机/正式签名验收；新开发分支不得发行2.1包。
