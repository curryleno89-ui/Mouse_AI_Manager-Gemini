# MouseLab AI 2.1 独立离线发行版

- Android 8.0+，新包名 `com.aistudio.mouselab.krxpzm.v21`，versionCode 2，versionName 2.1。
- 旧 2.0 与新 2.1 可同时安装，数据库彼此独立。不要卸载旧版。
- GitHub Actions 成功后，从对应运行 Artifacts 下载 MouseLab-AI-2.1-standalone-offline，解压并安装 APK。SHA256SUMS.txt 可用于核验下载。
- 新安装不会生成虚假鼠群。先在旧版数据中心导出完整备份（ZIP 优先，旧 JSON 其次），将备份传至新机/应用，使用恢复预览验证数量、笼窝关联及胶图后确认导入。实际旧版支持格式须以旧应用为准；CSV 不能代替完整备份。导入前保留原应用及独立备份。
- 本发行包提供本地操作和离线规则 AI；未配置真实 Firebase，不能调用在线 Gemini；没有 PC/iOS/Web、云同步功能。
- CI 如没有 MOUSELAB_V21_KEYSTORE_BASE64、MOUSELAB_V21_KEYSTORE_PASSWORD、MOUSELAB_V21_KEY_ALIAS、MOUSELAB_V21_KEY_PASSWORD 四个秘密，会使用临时签名。此 APK 仍可安装，但重新构建可能不能覆盖它。要获得长期可覆盖更新，必须固定并安全保管同一个独立签名密钥；不要把签名密钥提交仓库、上传公开 artifact。签名不同不得卸载旧应用来强制更新，先做备份。
- 原包名的升级构建保留，需要原签名和兼容的 Firebase 配置。独立在线版需注册自己的 Firebase Android 应用及 App Check。
- 本次不改 Room schema 版本；CI 核对 v5 实际 identity hash。真实鼠群不上传 GitHub。
