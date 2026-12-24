# MouseLab AI 平板覆盖更新

## 在平板更新

1. 适用于主用户已装正式 2.3 或后续同签名单 APK 的平板。用数据线只连接这一台设备，解锁并允许此电脑 USB 调试。2.1、独立试用包和调试包的数据不会合并。
2. 停止录入。在平板「数据中心」选择「导出全量 ZIP 备份」，把原 ZIP 保存到电脑的项目目录外。保留平板和电脑上的备份。CSV、Excel 和旧 JSON 不能替代。
3. 双击根目录的 [一键更新到平板.bat](../一键更新到平板.bat)，选择刚导出的 ZIP。检查设备编号、版本和导出时间。仅当备份来自本台平板且导出后没有新录入时输入 YES。取消选择或输入其他内容会停止。
4. 更新后核对鼠群、笼位、附件、设置和近期记录。异常时保留备份、当前版本和报错，不要卸载、清数据、手动降级或直接导入旧库。安装中断或启动未确认时先做只读检查，核对当前版本。

~~~powershell
# 只检查，可选 -BackupZip 指定已导出的 ZIP
powershell.exe -NoProfile -STA -ExecutionPolicy Bypass -File "D:\MouseLab_AI_2.2\tools\tablet\Update-Tablet.ps1" -CheckOnly

# 安装入口，仍要求选择备份和人工确认
powershell.exe -NoProfile -STA -ExecutionPolicy Bypass -File "D:\MouseLab_AI_2.2\tools\tablet\Update-Tablet.ps1" -Install
~~~

检查只拉取应用安装包用于验签，不拉取应用私有目录。安装使用当前连接的 ADB transport ID，只允许同包同签名且版本更大的非调试 APK。安装后重新验签并比对 SHA-256，再启动应用。失败不会自动重试、回滚或清理用户数据。

备份预检在本机内存中核对 24 小时内的 ZIP v3、Room v9 的 21 表字段、设置流水号和胶图引用、大小及 SHA-256。备份时间按本地时钟，允许平板快 10 分钟。ZIP 无设备标识，必须人工核实来源。校验不能代替恢复演练，也不能证明应用私有偏好已包含在 ZIP 内。覆盖更新保留现有应用数据目录，不靠重新导入备份更新。

## 开发交付

从项目根目录使用 Windows PowerShell 5.1，签名和安装分开执行。安装端只需 ADB、Java 和 Android Build Tools（aapt、apksigner），不读取密钥。当前电脑工具可放在 %LOCALAPPDATA%\MouseLabTools 下的 runtime 和 build-tools 子目录。

- 先同步 feature/mouselab-v22-local，执行一次工具自动分配版本号。它取已提交版本、基线 4 和本地成品版本的最大值加一。将 tablet-version.txt 与应用改动一起提交，确认推送成功。不能在未同步的分支并行发号。
- 优先本地 JDK 21、SDK 36 和独立包配置。运行项目专项、全量测试及 CI。若本机环境不全，在推送提交信息使用 [tablet-build]，等对应 CI 全部通过，取 tablet-unsigned 的原始 ZIP 及 GitHub 提供的 SHA-256 摘要，去掉 sha256: 前缀。此路径不请求签名 Secrets、不创建公开 Release。
- 在原 Windows 账户使用已有签名库及 STORE.dpapi、KEY.dpapi。下列两种构建方式选一种。CI 模式下摘要应来自对应工作流的制品元数据，禁止以本地自行计算的摘要代替。不得接受外来 APK。
- 成品在被 Git 忽略的 .build-outputs\tablet\MouseLab-v22-版本号.apk，旁存 .sha256 和 .commit。安装只取 tablet-version.txt 对应的成品，缺失、摘要不符或版本不符时停止。保留原成品，禁止同号覆盖或回退到旧包。

~~~powershell
# 提交前分配一次
.\tools\tablet\Next-Version.ps1

# 推送及测试通过后，本地完整环境
.\tools\tablet\Build-Tablet.ps1

# 或使用对应 CI 制品，变量分别为原 ZIP 路径和 GitHub 提供的摘要
.\tools\tablet\Build-Tablet.ps1 -Archive $zip -ArchiveSha256 $sha256

# 原正式 v2.3 APK 离线回归。设备响应及备份均为模拟，不会调用真实 ADB
.\tools\tablet\Test-Tablet.ps1 -Baseline $official23Apk
.\tools\tablet\Update-Tablet.ps1 -CheckOnly
~~~

2.3 基准 APK 的 SHA-256 为 80e852ad30239a73dc04981269b31ef94ac2cbb62d305b267cd22dcc7acba060。证书指纹见 AGENTS.md。未来更新 Room 或 ZIP 格式时，保留旧版备份校验，先验证无损迁移再更新签名前置检查。
