# AGENT_HANDOFF.md — 当前交接（2.2 第六阶段 · 待集中验收）
## 2.3 后修订 · Excel 建卡分笼和单鼠鉴定计划（本地交付 7）
- 应用提交 2950bef，[CI 51904869734](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51904869734) 专项、全量 156/156、Android 15 模拟器 6/6、Room v9 及 APK 构建通过。沿用已有 21 表与备份格式。
- [七列回填与验收清单](docs/DEVICE_FEEDBACK_2_2.md)取代下文的旧格式。现场按性别、按窝沿用目标笼，集中核实异常，最后一次提交建卡分笼。兼容历史模板。
- [鉴定计划与验收清单](docs/STRAIN_LIBRARY_DESIGN.md)按小鼠和独立位点计算。剪尾完成页带入原表，正常批次一次确认。推断不能免检，实际结果仍须人工确认。待真机核对移动 Excel/WPS、触控、百鼠批次、分批续做和重鉴。
- 原包名、正式证书、非调试标记与 2.3 基线 4→7 通过，离线检查 26/26。已连接平板只读检查 6→7 通过，未安装、未发 Release。更新前另存 24 小时内全量 ZIP，按[平板交付说明](docs/TABLET_UPDATE.md)操作。
- 成品 .build-outputs\tablet\MouseLab-v22-7.apk，SHA-256 为 b98c43224090af115952e601818085f0c97453f5b15b97db401ece6ca757d974。验收样表、打印 PDF 与只读预览在 .build-outputs\outputs\weaning-7\集中验收。桌面 Excel 验证每份 2 页 A4，重复表头、目标笼下拉和另存后来源列、编号通过。样表仅供查看打印，勿导入实际批次。

## 2.3 后修订 · 剪尾离乳 Excel 每鼠一行（本地交付 6）
- 5478b5a [CI 51515535253](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51515535253) 专项、全量 146/146、Android 15 模拟器 4/4、Room v9、Debug 及独立包构建通过。参见[逐窝核对与验收](docs/DEVICE_FEEDBACK_2_2.md)。新版 Excel 取代下文的范围模板，保留 APP 手工入口和原 PDF。旧记录表需重新导出。
- 原正式签名、包名和版本代码 4→6、5→6 校验通过，离线更新检查 26/26，已连接平板只读核验 5→6 通过。未安装、未发 Release。下一步确认备份后真机验收文件选择、WPS/移动 Excel 往返、触控及部分离乳再导出。
- 本机 .build-outputs\tablet\MouseLab-v22-6.apk，SHA-256 为 876051259cf049069dc883f12ef686b327e8bf8da38d17a9154ad7eadaaaca24。模拟样表、两份 A4 打印预览及按窝核对预览在 .build-outputs\outputs\weaning-6\集中验收。Excel 桌面版验证每份 2 页、重复表头及另存后编号、来源标识一致。示例只供查看和打印，不能导入真实批次。

## 2.3 后修订 · 本地平板覆盖交付
- [交付流程](docs/TABLET_UPDATE.md) 已写入 AGENTS.md。正式版 625f04a（2.3 / 4）→ dd20bfa（2.3 / 5，含地图选窝与回录）。[CI 51499140680](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51499140680) 专项、全量 138/138、Room v9、Debug 及独立包构建通过。Windows 原 JKS 签名，与 2.3 原包同包同证书。仅本地交付，未发布。
- Windows PowerShell 5.1 离线检查 26 项通过，使用模拟设备及合成 ZIP。真实 ADB 只读检查未发现平板，未安装。下一步由用户确认后用根目录一键脚本核验备份、覆盖及启动，实机核对原数据、胶图和设置。后续应用交付从当前 tablet-version.txt 自动递增。
- 本地成品 .build-outputs\tablet\MouseLab-v22-5.apk，SHA-256 为 3abd55037041d73fe06170c69b5601f2b256984b914e9ea20ef0c5aca44806b0。安装不得改用下文的隔离试用包。本机缺完整 JDK/SDK 时继续用 CI 编译、本机签名。

## 2.3 后修订 · 笼位地图选窝与直接回录
- d20e939 [CI 51389461282](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51389461282) 专项、全量 138/138、Android 15 模拟器 3/3 通过。模拟器覆盖长列表位置保持、同笼单窝触控及回录建卡、原生 PDF 分页。Room v9、Debug、正式变体编译与清单检查通过，未发布。
- [复验说明](docs/DEVICE_FEEDBACK_2_2.md)包含窝号前缀修复、按日龄选窝、复用笼位管理地图、固定底栏及按公母回录。手机缩放与键盘布局待验。选窝实机测试包为 com.aistudio.mouselab.krxpzm.weaningtrial，数据与其他包隔离。复验构建可在提交信息中加入 [verify-weaning]。

## 2.3 后修订 · Excel 回填
- 655d582 [CI 51370463308](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51370463308) 专项及全量 134/134，Debug APK、Room v9、独立包编译与清单通过。未发布。
- [六列 Excel 整表建卡](docs/DEVICE_FEEDBACK_2_2.md)支持分号分笼、跨窝预览、事务建卡及按表鉴定选样。保留 PDF 和手工入口。下一步核对手机 Excel/WPS 实际文件往返。

## 2.3 后修订 · 12 月 23 日 20:35 反馈
- b1fdb55 [CI 51340191537](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51340191537) 专项及全量 133/133，另有 Android 15 模拟器 PDF 生成、选页并重开测试 1/1。Debug APK、Room v9、独立包编译及清单通过。未发布。
- [记录表流程与复验说明](docs/DEVICE_FEEDBACK_2_2.md)涵盖保存后重开、六列纸表、独立 PDF、编号回填及按表选样。仍需手机打印及隔离备份回放。原始反馈不入库。

## v2.3 正式发布
用户已授权发布首轮实机反馈修订。[Release v2.3](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/releases/tag/v2.3) 对应 625f04a，[CI 51246381030](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51246381030) 专项及全量 130/130 通过，Room v9、Debug、正式签名与发布校验通过。包名 com.aistudio.mouselab.krxpzm.v22 和签名沿用 2.2，versionCode 4。建议先完整备份再直接覆盖安装，真机升级仍待验证。
MouseLab-AI-2.3-standalone.apk SHA-256 为 80e852ad30239a73dc04981269b31ef94ac2cbb62d305b267cd22dcc7acba060。后续发布需另行授权。

## 首轮真机反馈修订
- 开发提交 6f850ae，[CI 51242686412](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51242686412) 专项通过，全量 130/130，零失败、错误或跳过。Debug APK、Room v9、独立包编译和清单检查通过。修订已纳入 v2.3。
- [问题整理及复验清单](docs/DEVICE_FEEDBACK_2_2.md)覆盖空笼确认替换、剪尾离乳计划、打印与回填、按离乳记录选样、人工鉴定、泳道编辑及记录导出。原始反馈不入库。未确认计划为会话状态，保存的表可重开，已建档鼠按内部 ID 关联。PNG 仅导出预览区域。
- 下一步使用隔离测试数据复验打印、手势、小屏标注和跨模块导航。保留集中验收任务。
## 已发布基线
- 已按用户授权发布 [GitHub 正式 Release v2.2](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/releases/tag/v2.2)，包名 com.aistudio.mouselab.krxpzm.v22，versionCode 3，与 2.1 隔离。默认离线，DeepSeek 可选，独立包不启用 Gemini。集中真机验收仍待执行。
- 发布提交 652c0545885f941c0bd79269d310a2d6fe83f869，[CI 51219883599](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51219883599) 全量 126/126，0 失败、错误或跳过。Debug、Room v9、独立 Release 构建、签名及清单校验和发布均通过。APK SHA-256 为 a98f50456813e16764298c210b25bf25fa4c2792f7a193ea93590fd9a9deb716。
- 本机未发现 Java / Android SDK36，Gradle 任务使用 Actions。本地 SQLite 3.49.1 内存库分别验证 v5/v6/v7/v8 到 v9 的列定义、旧值保留及新增字段默认值，未触碰真实数据。
- 当前平台仅 Android 单机离线优先；Kotlin/Compose/Material3、Room SQLite、Gradle 9.3.1/AGP 9.1.1、JDK21、SDK36。2.1 正式版本独立包，2.2 独立安装；真机、覆盖升级、真实数据副本与在线 AI 未验收。
## 已完成的业务（代码级 CI）
- 2.1 基础模块：小鼠档案/双编号、三视图笼位板、繁殖窝及离乳、周换笼单、六阶段基因鉴定、人工胶图、AI 确认写入、实验取材、数据中心及完整 ZIP 备份（21 表、附件 SHA256；旧 JSON 兼容）。真实数据不在 GitHub。
- 2.2 第一阶段：出生数量默认6、步进；快捷出生登记数量/P日龄/MMDD 或 ISO，P0 出生当日，出生日期预览，未知日期/性别，死亡增量或剩余数、撤销死亡；连号起止/数量，记忆录入。
- 第二阶段：Room v5→v6 新增 cages.label；旧主键不改，新笼独立 ID，跨架同名，移动重命名不丢关联。旧 D' 不盲改；架列布局仍待完善。
- 第三阶段：板图单击选中、双击详情、跨笼多选/整笼全选，调笼/性别/品系/死亡两步预览，事务内过期校验，保护快照，页面状态记忆。真机手势/小屏未验证。
- 第四阶段：基因库顶部“管理分区品系库”，Room v7（21 表），迁移保留历史文本，分区常用项、手工关联、批录记忆及多位点候选已接入。新批次显示已配置的关联项，仍需人工选择。缺失判读进入复核。详见专项文档。
- 第四阶段业务 SHA 9e3f043，含交接文档的 3bc1e7d 已通过 [CI 51072049349](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51072049349)。专项回归、全量 114/114（失败、错误、跳过均为 0）、Debug APK 及 Room v7 schema 校验通过，identityHash d1719977447998222842778db823e66a。正式构建跳过。
- 第五阶段：[AI 助手](docs/AI_ASSISTANT.md) 默认离线，源笼与同名跨架消歧，分区候选提示，确认事务复核，Gemini 和单次密钥 DeepSeek 可选。未更改数据库版本。
- 第五阶段业务 SHA 05e47a063d1f5c9f02db48b810b0cf15ffa99157，[CI 51081762229](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51081762229) 专项通过，全量 119/119，失败/错误/跳过均为 0；Debug APK、Room v7 校验成功，未构建正式版。Windows 无 Java/SDK36，使用 Actions。在线仅验证请求结构与模拟响应，未发送真实请求。
- 第六阶段：[分类词表](docs/MOUSE_CLASSIFICATION.md)。v8 存用途、生长阶段，v9 增繁殖分类、后续实验，基因型沿用原档案。建卡、连号、详情、大盘组合筛选、板图批改、平铺 CSV 和完整备份已接入。入口 data/MouseClassification.kt、ui/components/ClassificationFields.kt、ui/screens/MouseDashboardScreen.kt。
## 2.2 签名与升级
- 必须复用项目外 %USERPROFILE%\MouseLabSigning\v22\MouseLab-AI-2.2.jks 和别名 mouselab-v22，证书有效至 2066-12-23。保持独立包名不变，升级递增 versionCode。证书 SHA-256 及四个 MOUSELAB_V22_* Actions Secrets 名称见 AGENTS.md。
- STORE.dpapi、KEY.dpapi 仅供该 Windows 用户本机解密，需另做离线加密备份。严禁提交或输出私钥、Base64、密码。缺少配置或证书不符时停发，不降级到临时签名。
## 入口与工作方法
- MainActivity → ui/MainViewModel.kt → data/ColonyRepository.kt → RoomPersistence.kt、GenotypingPersistence.kt；Models.kt、GenotypingModels.kt 领域模型；GenotypingRepositorySupport.kt 鉴定服务；ColonyBackupStore.kt 备份。
- ui/components/Modals.kt（建卡及批录/详情），EntryFields.kt（通用录入），ui/screens/BoardBatchDialog.kt（批量预览），GenotypingLibraryAndBatchTabs.kt 等鉴定页面；遵循已有架构并先搜索实际签名。SeedData.kt 当前预置 ErbB4-flox、Villin-Cre，不猜测其他方案。
- Windows 本地先检查 JDK21、SDK36、JAVA_HOME/ANDROID_HOME、Gradle wrapper；仓库有 gradlew 和 wrapper JAR，如无 gradlew.bat 可 Git Bash ./gradlew 或 java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain。CI 已有离线占位配置；不提交真实 Firebase 配置/签名。执行 :app:testDebugUnitTest 和 :app:assembleDebug，先相关测试再全量。按当前分支 CI 核实真实结果。
- AI 入口 ui/components/AiAssistantComponents.kt，解析 ai/MouseAiParser.kt、ai/DeepSeek.kt，本地消歧 ai/AssistantScope.kt，确认 UI 在 ui/components/CommonComponents.kt，回归 AiAssistantRegressionTest。
## 下一步
涉及 PDF 输出的提交可加 [verify-pdf] 运行原生模拟器测试。
执行 [2.2 集中验收清单](docs/ACCEPTANCE_2_2.md)，记录真机、物理架列、跨区重号、在线服务和经授权的隔离旧备份副本验收结果。自动化测试不替代集中验收。已发布的 v2.3 不变，后续版本另行确认，不合并 main。
