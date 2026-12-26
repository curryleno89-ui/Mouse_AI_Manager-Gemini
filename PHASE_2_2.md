# MouseLab AI 2.2 — 当前开发路线
## 2.3 后修订 · Excel 建卡分笼和单鼠鉴定计划（本地交付 7）
- 应用提交 2950bef，[CI 51904869734](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51904869734) 专项、全量 156/156、Android 15 模拟器 6/6、Room v9 及 APK 构建通过。沿用已有 21 表与备份格式。
- [七列回填与验收清单](docs/DEVICE_FEEDBACK_2_2.md)取代下文的旧格式。现场按性别、按窝沿用目标笼，集中核实异常，最后一次提交建卡分笼。兼容历史模板。
- [鉴定计划与验收清单](docs/STRAIN_LIBRARY_DESIGN.md)按小鼠和独立位点计算。剪尾完成页带入原表，正常批次一次确认。推断不能免检，实际结果仍须人工确认。待真机核对移动 Excel/WPS、触控、百鼠批次、分批续做和重鉴。
- 原包名、正式证书、非调试标记与 2.3 基线 4→7 通过，离线检查 26/26。已连接平板只读检查 6→7 通过，未安装、未发 Release。更新前另存 24 小时内全量 ZIP，按[平板交付说明](docs/TABLET_UPDATE.md)操作。

## 2.3 后修订 · 剪尾离乳 Excel 每鼠一行（本地交付 6）
- 5478b5a [CI 51515535253](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51515535253) 专项、全量 146/146、Android 15 模拟器 4/4、Room v9、Debug 及独立包构建通过。参见[逐窝核对与验收](docs/DEVICE_FEEDBACK_2_2.md)。新版 Excel 取代下文的范围模板，保留 APP 手工入口和原 PDF。旧记录表需重新导出。
- 原正式签名、包名和版本代码 4→6、5→6 校验通过，离线更新检查 26/26，已连接平板只读核验 5→6 通过。未安装、未发 Release。下一步确认备份后真机验收文件选择、WPS/移动 Excel 往返、触控及部分离乳再导出。

## 2.3 后修订 · 本地平板覆盖交付
- [交付流程](docs/TABLET_UPDATE.md) 已写入 AGENTS.md。正式版 625f04a（2.3 / 4）→ dd20bfa（2.3 / 5，含地图选窝与回录）。[CI 51499140680](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51499140680) 专项、全量 138/138、Room v9、Debug 及独立包构建通过。Windows 原 JKS 签名，与 2.3 原包同包同证书。仅本地交付，未发布。
- Windows PowerShell 5.1 离线检查 26 项通过，使用模拟设备及合成 ZIP。真实 ADB 只读检查未发现平板，未安装。下一步由用户确认后用根目录一键脚本核验备份、覆盖及启动，实机核对原数据、胶图和设置。后续应用交付从当前 tablet-version.txt 自动递增。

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

原业务基线：第六阶段 51eb0cc，Room v9，CI 126/126。2.1 保留；[2.2 正式独立包](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/releases/tag/v2.2) 已发布，签名校验通过，发布 SHA 652c054。用户需求和验收记录以本文件及当前专项设计为准。
| 阶段 | 范围 | 状态 |
|---|---|---|
| 1 | 快捷录入、P日龄日期、未知默认、未编号窝、死亡恢复 | 代码 CI通过 |
| 2 | 笼位稳定 ID、同名跨架、架位编辑、旧备份兼容 | 代码 CI通过；自定义物理槽布局待完善 |
| 3 | 单击/双击、跨笼多选、批量预览、视图记忆 | 代码 CI通过；真机待验 |
| 4 | 分区品系/基因型库与建档联动 | Room v7，3bc1e7d CI 114/114，Debug APK 通过；集中真机待验 |
| 5 | AI助手：离线规则、源笼/分区候选、DeepSeek可选且安全配置 | [实现说明](docs/AI_ASSISTANT.md)，05e47a0 CI 119/119，Debug APK 通过；真机和在线联调待验 |
| 6 | 鼠群用途与阶段分类、集中验收 | [分类词表](docs/MOUSE_CLASSIFICATION.md)，51eb0cc CI 126/126，Debug APK 通过；[集中验收](docs/ACCEPTANCE_2_2.md)待执行，用户另行授权 2.2 独立包发布 |
第四阶段详细规则：[docs/STRAIN_LIBRARY_DESIGN.md](docs/STRAIN_LIBRARY_DESIGN.md)。本次按用户明确授权提前发布 2.2 独立包，保留集中验收清单；不扩展个人科研或跨平台模块。不得覆盖既有数据、默认猜测 PCR 参数或将品系归类等同实际鉴定结果。每阶段补相关回归、全量测试、APK、schema/备份兼容验证；记录真实 CI。统一真机待验项包含拖笼双击、小屏/大字体、保存后位置、数量控件、物理架列配置及旧版备份副本。不得使用真实主库测试，覆盖升级另验。

## 2.2 首轮实机反馈修订
开发提交 6f850ae，[CI 51242686412](https://github.com/curryleno89-ui/Mouse_AI_Manager-Gemini/actions/runs/51242686412) 专项通过，全量 130/130，零失败、错误或跳过。Debug APK、Room v9、独立包编译和清单检查通过。修订已纳入 v2.3。详见[修订及复验清单](docs/DEVICE_FEEDBACK_2_2.md)。
