# AGENTS.md — 当前有效开发规则（MouseLab AI 2.2）
适用分支：feature/mouselab-v22-local；本地工作区建议 D:\MouseLab_AI_2.2。只开发原生 Android Kotlin/Compose/Room，不实施已废弃的 FastAPI、NocoDB、Flutter、网页重构方案。

## 开工顺序与上下文预算
1. 执行 git status -sb、git branch --show-current、git log -1 --oneline；核对 origin 和远端是否有新提交。保护用户已有修改，不自动重置。
2. 只读根目录 AGENTS.md、AGENT_HANDOFF.md、PHASE_2_2.md；第四阶段再读 docs/STRAIN_LIBRARY_DESIGN.md。新任务只读取对应专项文档和必要源码。用户最新明确确认的业务要求优先；实际能力以当前源码、测试及构建为准。
3. docs/archive/ 内所有内容和 CHANGELOG.md 旧记录均为历史；默认禁止读、遍历、索引或用于提出需求，除非用户要求或具体回归需要。当必须检查历史时只读对应文件/段落。不要全仓扫所有文档或输出完整大文件。git grep/rg、函数定位、局部编辑、git diff 优先。
4. 不把网上或旧报告中的设计实现成当前需求。已验收功能不得无故重写、删除或降级；非重大技术决定自主推进，记录依据；确实缺少关键业务信息才询问。
5. 本地执行相关测试、全量测试、APK 构建；缺工具时报告并使用现有 GitHub Actions。核实真实测试计数与失败；不通过则修因并复验，绝不禁用测试掩盖错误。Robolectric SDK 36。禁止声明未实际验证的结果。
6. 每批结束更新简洁 AGENT_HANDOFF.md（当前实际状态、验收 SHA/CI、残留与下一步）、PHASE_2_2.md；历史过程放 docs/archive/DEVELOPMENT_HISTORY.md（仅按需读）。专项决策写专项文档，避免重复粘贴整个历史。使用清晰 feat/fix/test/docs 提交，推送当前开发分支、核验 CI；不合并 main、不发布正式版、不强推、不删除分支。
7. 不接触真实数据（测试只用独立临时数据库）、不提交凭据/API key/签名材料/真实科研文件与数据库。保留 .gitignore 的锚定 /data/，绝不可忽略源码 com.example.data。

## 数据与业务红线
- Mouse.id 是不可变、不可复用的内部主外键，流水号单调；toeId 可重复、可空、保留前导零。任何重号操作必须消歧或拒绝。Cage.id 稳定，label 是可编辑显示号；按分区+架号定位同名笼，选择器 @ID 精确引用，存库不含 @。
- Room 数据库 mouselab_ai.db。2.1 为 v5，2.2 基线 v6（21 表）。任何 schema 修改必须升级版本、保留 v1→v6 迁移、验证真实 SQLite 旧版迁移及生成 schema；禁止 destructive migration。保护性高危写入先快照再事务，保留 ZIP 附件校验、旧 JSON/ZIP 兼容、流水号及审计。
- AI 写操作必须通过 PendingConfirmation 及人工确认链路；禁止猜测、自动判读胶图或自动处置动物。鉴定结果独立位点、版本快照，人工确认前不得改写基因型；冲突须拦截并人工选择；未测不得当阴性。
- 保留现有 Android 权限边界：Photo Picker 零权限，不新增 READ_EXTERNAL_STORAGE/READ_MEDIA_*。保留 metadata.json 的 MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API；不擅自改签名配置。
- 持久化品系库必须纳入备份/恢复范围，不能仅靠临时 UI 状态或未备份的独立偏好作为唯一数据来源。详细第四阶段规则见专项文档。若方案涉及数据库 schema，按迁移红线验收。

## 2.2 正式签名管理
- 用户已单独授权 GitHub Release v2.2。独立包 com.aistudio.mouselab.krxpzm.v22 从 versionCode 3 起，后续覆盖升级必须保留包名、同一私钥并递增 versionCode。不得重建、替换签名或使用临时/调试密钥发布。后续发布需另行授权。
- Windows 签名库位于项目外 %USERPROFILE%\MouseLabSigning\v22\MouseLab-AI-2.2.jks，别名 mouselab-v22。证书有效至 2066-12-23，公开证书 SHA-256 为 a610652eef8c43c24b7f43290bb33afb51126e19d95778f6dca5903149614bd2。签名库和两项密码需另做受控的离线加密备份，不能仅依赖当前账户 DPAPI 文件。
- CI 只通过 GitHub Actions 仓库 Secrets 管理 MOUSELAB_V22_KEYSTORE_BASE64、MOUSELAB_V22_KEYSTORE_PASSWORD、MOUSELAB_V22_KEY_ALIAS、MOUSELAB_V22_KEY_PASSWORD。禁止将密钥文件、Base64、密码或 DPAPI 文件写入仓库、聊天、构建日志和制品。CI 在临时目录解码、结束清理，签名、包名、版本、证书指纹及非调试标记全部通过方可发布。不得影响 2.1。

## 每次开发后的本地平板交付（固定流程）
1. 正式 2.3（625f04a，versionCode 4）是覆盖基线。每次有应用变更需交付时，先同步开发分支，在 Windows PowerShell 5.1 运行一次 tools/tablet/Next-Version.ps1，将自动递增的 tablet-version.txt 随代码提交并推送，禁止复用、手改回退或并行抢号。失败重试沿用未交付的预留号。复检、安装入口和纯文档变更不占新号。以后公开发布也从同一序列预留更大号，单独授权后才更新发布版本、工作流校验及标签，不复用 2.3 发布流程。
2. 按 [本地交付说明](docs/TABLET_UPDATE.md) 跑专项、全量、Room 迁移和构建，核验 GitHub CI。本地缺少完整 JDK/SDK 时使用提交标记 [tablet-build] 获取未签名独立包，验证 GitHub 制品 SHA-256 和来源。只用本机原 JKS、当前 Windows 账户项目外 DPAPI 凭据及 tools/tablet/Build-Tablet.ps1 签名，不更换密钥，不把密码写入命令行、日志或文件。日常测试不发 Release。
3. 交付仅限 com.aistudio.mouselab.krxpzm.v22、原正式证书、非调试包。核对同包、同证书、严格递增和 Room 全迁移，保障数据库、附件、配置及全部用户数据。禁止卸载、清除数据、降级、破坏性迁移及自动恢复。数据库或备份格式变化时同步更新校验器、迁移和回归测试，仍要接受受支持旧版本的备份。
4. 运行 tools/tablet/Test-Tablet.ps1 和 Update-Tablet.ps1 -CheckOnly。默认不安装，不读取真实实验数据，未获明确确认不代用户安装。由用户从平板导出全量 ZIP 到项目外，安装入口检查最新交付 APK、唯一授权设备、已装包和备份，人工确认后仅 adb install -r，复核成功后启动。失败停下并保留备份。
5. 每次交付最终回复须包含根目录 [一键更新到平板.bat](一键更新到平板.bat) 的绝对路径链接、已验证 APK 的绝对路径及可复制的 PowerShell 安装命令，注明版本号、检查结果、是否真机验证和仍需确认事项。未生成有效包时说明阻塞，禁止以旧包或调试包代替。
