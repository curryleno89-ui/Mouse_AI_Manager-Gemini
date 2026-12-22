# MouseLab Round 02-01（笼位与笼架管理）UI/UX 只读审查与设计盘点报告

> **任务阶段**：审查意见修订确认 + Round 01 代码基线恢复 + Round 02-01 全量 UI 现状盘点（只读）
> **目标模块**：`02-01 笼位与笼架管理（Rack & Cage Management）`
> **基准 Figma**：`MouseLab — Round 01`（File ID: `oAMSYqo5IpebIKrvM0TDSa`）

---

## 1. 当前工作区与基线恢复结果

### 1.1 恢复前快照与核查
- **工作区根目录**：`/app/applet`（容器内无 `.git` 目录，严守要求未执行 `git init`）。
- **恢复前保护快照**：已在恢复前将当时工作区完整备份至 `/tmp/mouselab_pre_restore_20261216_095525`。
- **备份源核对**：核对 `/tmp/mouselab_round01_backup/`，确认其包含完整的 Round 01 验收源码、资源、Gradle 配置及测试用例，其中仅 `app/src/main/java/com/example/data/` 下的 8 个核心数据文件在当前工作区缺失。

### 1.2 精准基线恢复与一致性校验
仅从 `/tmp/mouselab_round01_backup/app/src/main/java/com/example/data/` 恢复了以下 8 个核心文件（未覆盖任何其他已有文件）：
1. `Models.kt`
2. `RoomPersistence.kt`
3. `ColonyRepository.kt`
4. `SeedData.kt`
5. `OverviewSummaryHelper.kt`
6. `GenotypingModels.kt`
7. `GenotypingPersistence.kt`
8. `GenotypingRepositorySupport.kt`

- **恢复后 Diff 验证**：执行全目录比对（排除编译缓存目录）显示，当前工作区与 `/tmp/mouselab_round01_backup` 在全部源码、资源与测试文件上 **差异数为 0**。
- **只读合规声明**：本轮**未执行** Room 数据库迁移（仍保持 `v5`，`MIGRATION_4_5`）、未修改任何 `.kt`/`.xml`/Gradle 文件、未修改或写入 Figma 云端。

---

## 2. 编译和测试结果

在 8 个核心数据文件恢复后，立即执行完整编译与全量本地单元测试验证：

### 2.1 Gradle 编译结果
- `compile_applet`：编译通过，无错误。

### 2.2 全量单元测试明细（`./gradlew :app:testDebugUnitTest`）
`BUILD SUCCESSFUL` —— 总计 **51 / 51 全部通过（0 失败，0 错误，0 跳过）**（结果取自 `app/build/test-results/testDebugUnitTest/`）：

| 测试套件 | 用例数 | 通过 | 失败 / 跳过 | 覆盖范围 |
| :--- | :---: | :---: | :---: | :--- |
| `AiAssistantRegressionTest` | 3 | 3 | 0 | AI 解析、模板引擎与审核链路回归 |
| `DualIdSystemTest` | 12 | 12 | 0 | 双轨 ID（内部 UUID/ID 与剪趾编号 `toeId`） |
| `GenotypingModuleTest` | 11 | 11 | 0 | 基因鉴定、剪尾样本与批次规则引擎 |
| `NavigationRouteTest` | 9 | 9 | 0 | 10 个 `AppRoute` 统一路由及跨端导航 |
| `OverviewCapacityTest` | 6 | 6 | 0 | 笼位占用率、容量与统计计算 |
| `OverviewExceptionTest` | 2 | 2 | 0 | 基因型冲突、换笼异常与重号检测 |
| `OverviewTodoTest` | 3 | 3 | 0 | 新旧数据源剪尾去重统计与待办事项 |
| `OverviewZoneTest` | 2 | 2 | 0 | 分区统计聚合 |
| `StartupTabletTest` | 3 | 3 | 0 | 平板冷启动与断点布局 |
| **合计** | **51** | **51** | **0** | **Round 01 基线 100% 绿色通过** |

---

## 3. Figma Round 01 设计系统盘点

`MouseLab — Round 01`（`oAMSYqo5IpebIKrvM0TDSa`）`2:58 Page 00 — Design System`（`3700 × 3400`）已固化了直接可用于 Round 02-01 的设计语言（完整令牌见《全应用 UI 审计报告》第二节，此处聚焦与笼架/笼位直接相关的要素）：

1. **视觉画布与表面层级**：
   - 画布底色 `bg/app (#090E1A)`、外层容器 `surface/primary (#0F172A)`、普通笼卡 `surface/secondary (#162033)`、选中/拖拽高亮浮卡 `surface/elevated (#202B42)`、格线与分隔描边 `border/subtle (#29364D)`。
2. **状态语义色（映射笼位与位置状态）**：
   - **正常/在养/可放置**：`status/success (#10B981)` / `success/container (#0E2F2B)`
   - **选中/默认繁育/主交互**：`accent/primary (#818CF8)` / `accent/container (#2B3163)`
   - **高占用/待补号/繁殖预警**：`status/warning (#F59E0B)` / `warning/container (#33270F)`
   - **超载/异常/测试禁用/冲突拦截**：`status/danger (#F43F5E)` / `danger/container (#3A1A2A)`
3. **已有可用原子组件（16 ComponentSets + 5 Components）**：
   - `Button` (2:222, 12 变体)、`Icon Button` (2:244, 4 变体)、`Status Chip` (2:266, 5 变体)、`Surface Card` (2:1558, 3 变体)、`Section Header` (2:998)、`Zone Menu` (2:990)、`2:64 Icon library`（含 Grid、Plus、Move/Swap、Alert、Close 等 26 图标）。
4. **字号与等宽编号规范**：
   - 笼位位置编码（如 `A1`、`2B3`）、小鼠展示号与剪趾号应严格遵循 `DM Mono / JetBrains Mono` 等宽字体体系（`14sp / 12sp`），正文说明使用 `Plus Jakarta Sans / Noto Sans SC`。

---

## 4. 现有 Figma 页面结构

在 Figma 文件 `oAMSYqo5IpebIKrvM0TDSa` 的 6 个 Section 中，与笼位管理相关的现状如下：
- `2:58 Page 00 — Design System` & `2:59 Page 01 — App Shell`：提供了外层 TopAppBar（含全局分区切换 `Zone Menu`）、底栏（含已选中的「笼位」Icon 态）、平板 Rail、桌面 Drawer 展开/收窄框架。
- `2:63 Page 05 — Prototype` 中的 **`Proto 06 — 笼位`（`393×852`）**：目前仅为灰色导航占位框架，提示「业务页面内容在此显示(此处为导航演示占位)」，**无任何笼架切换栏、笼格画布、笼卡内容、拖拽态、笼详情弹窗或平板/桌面端笼位画布设计**。

---

## 5. Compose 页面和组件映射

当前 Android 代码中涉及「笼架、笼位、位置与分区协同」的所有核心类与文件分布如下：

| 层次 | 精确位置（文件与行号） | 符号名 | 当前职责与设计特征 |
| :--- | :--- | :--- | :--- |
| **数据模型** | `data/Models.kt:315-359` | `FacilityZone`, `FacilityRack`, `Cage`, `Mouse`, `Litter` | `FacilityRack` 含 `code/name/zone/type/capacity/sortOrder`；`Cage` 含 `id/type/zone/capacity/notes/rackCode`；`Mouse` 含 `id/toeId/cageId/zone/status`；`Litter` 含 `id/cageId/birthCount/weanedCount/deadCount` |
| **布局计算** | `data/Models.kt:611-704` | `CageLayoutHelper` (`RoomLayout`, `RackGridData`) | **硬编码**了 `"104"`（不带前缀，但 1/2 号架均给 A..H×1..7，而 `resolvePhysicalRack` 又把 A-D 分到 2 架、E-H 分到 1 架，**与实际网格逻辑存在隐性冲突**）与 `"动物中心"`（前缀 1/2 + A..E × 1..8） |
| **仓储操作** | `data/ColonyRepository.kt:487-511` | `moveCageToRack`, `swapOrMoveCage` | `swapOrMoveCage` 当前仅修改两笼内 `Mouse.cageId` 并更新目标 `Cage` 的 zone/rackCode，**未搬迁 `Litter`、未搬迁 `Cage.type/capacity/notes`，且目标非空时不阻断而是静默互换** |
| **状态协调** | `ui/MainViewModel.kt:351` | `swapOrMoveCage(...)`, `moveCageToRack`, `upsertRack` | 连接 UI 手势与 Repository 动作 |
| **笼位主页面** | `ui/screens/CageMapAndBoardScreens.kt:538-2040` | `CageBoardScreen` | 含 3 种视图（`cards` 笼图 / `grid` 矩阵 / `compact` 紧凑）、顶部双层工具栏（693-901）、缩放画布 `PhotoZoomViewport`（328）、底部缩放浮层 `FloatingPhotoZoomOverlay`（219）、拖拽改笼与跨架 Chip 投递（659-680） |
| **笼卡详情** | `ui/components/CommonComponents.kt:1017` | `RichCageDetailCard` | 笼卡片完整视图：笼号、类型胶囊、容量比、快速加鼠/加窝、在养小鼠行（含 `22.dp` 转笼按钮）、未离乳窝信息、底部 `26.dp` 设置按钮 |
| **全屏按钮** | `ui/components/CommonComponents.kt:984` | `FullscreenToggleButton` | 所有业务页顶部右侧统一保留的紧凑按钮 |
| **笼详情弹窗** | `ui/screens/CageMapAndBoardScreens.kt:2044` | `CageDetailDialog` | 查看单笼成员、繁育窝、编辑容量/备注/类型、移动/删除笼位 |
| **选笼树弹窗** | `ui/components/CommonComponents.kt:363` | `CageTreePickerDialog` | 分区 -> 笼架 -> 笼位 三级树形选择器（供小鼠换笼、AI 复核、繁育等调用） |
| **分区&笼架管理** | `ui/screens/ZoneManagerAndAuditScreen.kt:81-260` | `ZoneManagerScreen` | **入口重叠点**：在分区卡片内嵌了 `zone_rack_chip_${r.code}` 与“添加笼架 / 批量划归笼位”功能 |

---

## 6. Round 02-01 新增 UI 需求清单（已融合修订后数据模型）

基于本轮确认的 **Section III 业务与模型修订意见**，Round 02-01 必须新增并承接以下可视化能力：

1. **通用位置模型与位置用途标记（`RackPosition`）**：
   - 将隐性字符编码（`A1` / `1A1`）升级为可可视化表达的**标准位置模型**（列×层、架归属、位置排序、物理位置主键）。
   - 支持**位置用途标记**视觉区分：
     - `NORMAL`（常规饲养位）
     - `BREEDING`（繁育位）
     - `TEST_ONLY`（测试/留样/禁用占位 —— **注：审查修订确认 `2号架 A1` 须在确认当前实际在养/实验使用情况后再决定是否标为 `TEST_ONLY`，不可盲目写死禁止存放**）
     - `UNAVAILABLE`（空置/损坏/消毒不可用位）
   - 空位槽点支持直接点击快速建笼、选定用途或放置移动中的笼位。
2. **多笼架同时同屏展示与横向对比（Multi-Rack Canvas）**：
   - 除单架聚焦外，支持**同一分区下多笼架并排展示 / 切换对比**（平板与桌面默认同屏并排 2 个以上笼架，手机端支持快速切换或横向连续对比视图），支撑**跨架直观拖放与移笼**，不再只能通过把笼卡硬拖到顶部细小的 Chip 上跨架。
3. **整笼原子移动 UI 与冲突阻断反馈（Atomic Whole-Cage Move）**：
   - 当移动一个笼子到新位置（含同架调位或跨架/跨区转移）时，UI 必须明确告知用户这是**整笼整体搬迁**（同步携带：笼本体属性/类型/容量/备注 + 在养小鼠 + 未离乳窝 `Litter` 记录，笼编号随新位置规范更新或保留展示映射）。
   - **强冲突保护与反馈**：目标位置已有非空笼位或标记为 `TEST_ONLY`/`UNAVAILABLE` 时，**禁止静默互换或覆盖**，必须弹出清晰的冲突提示与选择面板（例如「目标位置已有 B2 笼（3 只鼠），不可直接落位；可选择：取消 / 执行整笼互换确认 / 改选旁边空位」）。
4. **三层小鼠标识展示（兼容保留 `Mouse.id` 与 `toeId`）**：
   - 在笼卡与笼详情弹窗中，按修订后的三层标识规则清晰区分呈现（**绝不删除原有 `Mouse.id` 与 `toeId` 字段**）：
     1. **展示编码 `displayCode`**：主视觉醒目编码（如品系/实验号或组合标签）；
     2. **剪趾编号 `toeId`**：等宽徽章展示（无编号时明确标记「待补号」）；
     3. **系统内部 ID（`Mouse.id` / 未来 `internalUuid`）**：详情弹窗/次级信息中低噪展示，保障重号排查与审计可追溯性。
5. **三类数量精确计数徽章（Three-Way Count）**：
   - 在笼卡摘要与笼架顶栏区分展示三类统计（替代过去笼统的“在养 X 只 + 窝 Y 只”混算）：
     - **已编号成鼠/已剪趾**（Numbered）
     - **待补号在养鼠**（Pending Toe ID）
     - **未编号在窝幼鼠**（Unnumbered Pups in active `Litter`）
6. **笼位移动历史时间线（Structured Move & Swap Audit）**：
   - 在 `CageDetailDialog` 与笼位侧边检查器中新增紧凑「位置变更记录」区块，记录何时从哪个位置（如 `104-1架-A2`）原子移动/互换至何处及操作人。

---

## 7. 必须修改的设计内容（P0 问题）

1. **顶部常驻栏与悬浮控件过度遮挡画布（用户截图直接反馈）**：
   - **现状**：`CageBoardScreen`（`693-901` 行）顶部固定占用了「标题+展开箭头+拖动+模式+新增笼位+全屏」一行，加之默认展开的「分区 Chips + 架号 Chips + 改架号 + 新架 + 归档 + 恢复默认」第二行；同时左下角 `FloatingPhotoZoomOverlay`（`219-325` 行）常驻 4 个带文字按钮。在手机端上下挤压后，留给笼格的实际高度不足 60%。
   - **必改**：将顶栏收窄为单行紧凑工作栏（分区/架号用单芯片下拉呼出，次要动作收纳进更多菜单或折叠栏）；将 `FloatingPhotoZoomOverlay` 改造为半透明极简胶囊（仅显示当前百分比，点击展开或用 `- / 100% / 全览 / +` 微缩条），并把「新增/全屏」精简整合。
2. **`swapOrMoveCage` 隐性危险交互重写**：
   - 必须从 UI 交互层拦截「静默双笼对调」与「遗漏 `Litter` 导致子母分离」的旧行为，改为「目标空位确认直接整笼搬迁 + 目标占用位明确阻断或二次确认互换」。
3. **破除 `CageLayoutHelper` 逻辑自相矛盾与硬编码**：
   - 修复当前 `room104Layout`（`1架` 与 `2架` 均注册 `A..H`，但 `resolvePhysicalRack` 却按 `A-D -> 2架`、`E-H -> 1架` 拆分）导致的认知与落位错乱，改由 `FacilityRack` + `RackPosition` 动态驱动行列与编号前缀。
4. **`RichCageDetailCard` 等 `< 48.dp` 触控热区违规修复**：
   - `CommonComponents.kt:176`（设置图标 `26.dp`）、`CommonComponents.kt:477`（转笼圆形按钮 `22.dp`）、笼卡内快速“+鼠/+窝”小按钮均低于 Android 无障碍 `48.dp` 最低标准，且高密度下极易误触。改版时需增大交互命中区或合并为单手友好的操作栏/长按菜单。
5. **笼架管理入口双头分裂整合**：
   - 当前在 `CageBoardScreen`（「改架号」「新架」）和 `ZoneManagerScreen`（「笼架芯片」「添加笼架」）两处各自维护一套弹窗逻辑，体验割裂。必须确立主副关系（如 `CageBoardScreen` 侧重视觉排布、位置编辑与日常移动，`ZoneManagerScreen` 专注分区属性，或共用同一套标准的 `RackEditorSheet`）。
6. **宽屏 Dialog 拉伸缺陷**：
   - `CageDetailDialog`（`2044`）、`LitterQuickManageDialog`、`BatchNumberLitterDialog`、`CageTreePickerDialog` 均未限制 `widthIn(max = ...)`，在平板和桌面端横向铺满屏幕，必须规范为居中定宽模态（`560–640.dp`）或桌面右侧 Inspector 面板。

---

## 8. 可以改进的设计内容（P1 体验升级）

1. **视图模式收敛与信息分层**：当前 `cards` / `grid` / `compact` 三模式差异略碎，且在画布缩小时（如全览 45%）卡片内大量小字（`7.sp–9.5.sp`）完全不可读。建议引入 **语义化缩放分级（LOD / Level of Detail）**：缩小时自动收敛为「色块+笼号+三类数字徽章」，放大后渐显小鼠编号与窝详情，替代生硬的繁琐切换。
2. **手势冲突防误触优化**：目前 `PhotoZoomViewport` 单指平移画布、双指缩放与 `dragMode` 拖拽笼卡共用指针空间，开启拖拽后难以平滑微调画布边缘。建议在拖拽接近边缘时增加自动微滚动或采用「明确的长按拖拽触发 + 独立拖动手柄」方案。
3. **快速筛选与高亮定位**：在笼架画布顶栏增加轻量筛选胶囊（仅显示空位 / 仅显示繁殖窝 / 仅显示异常重号 / 按品系高亮），让研究者在 56 个笼位中 1 秒定位目标。
4. **鼠卡标识与状态降噪**：优化笼卡内雌（粉）/雄（蓝）/待定/未剪趾的色彩密度，避免整张卡片五颜六色分散焦点，只突出核心异常（超载、重号、临近离乳）。

---

## 9. 可以直接复用的现有组件

Round 02-01 设计与后续实现应最大化复用 Round 01 资产，避免另起炉灶：

- **设计令牌与主题**：`Color.kt`、`Theme.kt`、`Type.kt`（16 个主语义色 + 3 字体体系）。
- **App Shell 壳层**：`AdaptiveTopAppBar`（全局分区选择）、`MouseLabBottomNavigationBar`、`GroupedNavigationRail`（120dp）、`CollapsibleNavigationDrawer`（248/80dp）、`AiAssistantPanel`。
- **Design System 原子组件**（`DesignSystemComponents.kt`）：`SurfaceCard`、`StatusBadgeChip`、`SectionHeader`、`MouseLabFilledButton` / `TonalButton` / `TextButton`、`MouseLabIconButton`。
- **通用交互闭环**：`EmptyStateCard`、`ConfirmationReviewDialog`（复用其风格规范构造移笼二次确认）、`CageTreePickerDialog`（复用三级数据检索逻辑并补上 `widthIn` 约束）。

---

## 10. 新增组件建议

为高质量承接 Round 02-01 新需求，建议在 Figma `Page 00` 与 Compose 中新增以下标准组件：

1. **`CompactRackHeaderBar`（单行紧凑笼架顶栏）**：合并当前区/架下拉胶囊、并排视图开关、轻量化筛选与溢出菜单，高度严格控制在 `44–48.dp` 内，彻底解决双行臃肿。
2. **`RackSideBySideBoard`（多架并排画布容器）**：支持 1~N 个笼架按列矩阵并行渲染、架间分隔线、统一坐标标尺（行 A..H / 层 1..7/8）及架间跨架拖放高亮热区。
3. **`RackPositionSlot`（物理位置槽位组件）**：涵盖 6 种视觉状态变体 —— `Occupied（占用）`、`Empty（空位）`、`Breeding（繁育位）`、`TestOnly（实验占位）`、`Unavailable（禁用）`、`DropTargetValid / DropTargetBlocked（拖放可落/冲突阻断）`。
4. **`MouseThreeWayCountBadge`（三类数量统计徽章）**：以高对比紧凑胶囊形式稳定展示 `已编号 | 待补号 | 幼鼠`。
5. **`CageInspectionPanel`（自适应笼详情检验器）**：手机/窄平板用 `ModalBottomSheet`，桌面/宽平板可作为右侧 `360–400.dp` 常驻分栏面板，整合三层小鼠 ID 展示、窝管理、位置变更历史与整笼移位入口。
6. **`CageMoveConfirmDialog`（整笼原子移动与冲突确认框）**：清晰列出搬迁清单（原位置 -> 目标位置、涉及小鼠数、随迁繁育窝、目标冲突提示与不可放置原因）。
7. **`CompactFloatingZoomPill`（极简悬浮缩放胶囊）**：默认折叠为仅占 1 枚按钮大小的百分比胶囊，点击后才展开 `- / 100% / 全览 / +`，不遮挡底层笼格。

---

## 11. 手机、平板、桌面端的差异分析（聚焦笼位工作流）

| 维度 | 手机端 Compact (`<600dp`) | 平板端 Medium (`600–1199dp`) | 桌面端 Expanded (`>=1200dp`) |
| :--- | :--- | :--- | :--- |
| **顶栏与筛选** | 极简 1 行（分区+架下拉 + 模式/加笼菜单），无长串展开 Chip；滚动/画布交互时可自动半隐 | 单行展开架号切换胶囊 + 并排开关；左侧 `120dp Rail` | 顶部集成架号选项卡 + 并排勾选 + 品系/状态快捷过滤条；左侧 `248/80dp Drawer` |
| **同屏笼架数** | 默认聚焦 1 架（支持横向滑切或开启「迷你双架对比」）；竖向/网格手势缩放浏览 | 默认支持 **1~2 架同屏并排**（适配 A-H 列矩阵），无需频繁切换架号即可跨架 | **多架全量并排视图**（例如 1架与 2架同时左右平铺，一目了然全鼠房格局） |
| **笼位详情交互** | 点击笼格弹出 `ModalBottomSheet`（或居中定宽弹窗） | 点击弹出居中限制宽度 Sheet/Dialog（`maxWidth = 560.dp`），或右侧临时滑出面板 | **Canvas + Right Inspector（双栏主从）**：左侧画布随时可见，右侧 `380dp` 固定检验器实时切换选中笼位详情与操作 |
| **调笼与移位操作** | 默认点击查看，长按或切入「移笼模式」点击目标槽位完成整笼搬迁，避免单指滑动平移与拖动打架 | 支持长按拖拽跨架落位 + 点击「整笼移动到...」双通道 | 鼠标直接拖放支持悬停 Tooltip + 右键/工具栏“移动到目标位”精准选择 |
| **缩放浮层** | 极简折叠胶囊（右下/左下角），支持双指缩放为主 | 轻量底部居中胶囊，不遮挡侧边 Rail | 可停靠右上或底部窄条，支持快捷键/鼠标滚轮与一键「适配全览」 |

---

## 12. 需要用户确认的问题（进入设计前必须拍板）

1. **「2号架 A1」位置用途与真实业务核实**：
   - 在之前方案中曾提到将 `2号架 A1` 标为 `TEST_ONLY`，但在当前 Seed/业务数据中，该位置实际可能已有常规/在养使用。请确认：`2号架 A1` 是仅作“测试/示例保留位”（只有空置或专门实验时才标 `TEST_ONLY`），还是确实禁止存放普通鼠笼？
2. **各分区/笼架物理规格的默认定义**：
   - 当前代码中 `104 鼠房` 的 `room104Layout` 给 1架/2架都定义了 `A..H × 1..7`（56格），而 `resolvePhysicalRack` 却按 `A-D=2架 / E-H=1架` 拆分；`动物中心` 为 `A..E × 1..8`（40格，带架号前缀）。请确认实际鼠房 **104 1号架与 2号架各自真实的列字母与层数**（例如是否 1架=E..H、2架=A..D 各 4×7=28格，还是每架各 8×7=56格）。
3. **笼编号（`Cage.id`）在整笼移动时的规则**：
   - 当把 `1架-A1` 的笼子**整笼原子移动**到 `2架-B3` 时，笼子的展示编号是**跟随位置自动变更为 `2B3`（或 `B3`）**，还是笼子拥有独立固定编号（仅挂靠位置变更为 `2架-B3`）？这直接决定移动确认弹窗文案与卡片主键显示方式。
4. **多架并排时的手机端展示策略**：
   - 手机端宽度仅 `393dp`，并排渲染两个笼架会导致每格过窄。请确认手机端是「默认单架，跨架时用底部目标架抽屉/选单完成」，还是允许用户强行开启「缩略双架并排」？
5. **桌面端笼详情呈现方式**：
   - 桌面（`>=1200dp`）点击笼位时，是采用 **右侧固定分栏 Inspector**（画布不遮挡、可连续点选多笼查看），还是延续居中的 **模态弹窗**？
6. **笼架管理入口合并方式**：
   - 建议将「新建/编辑/排序笼架」统一收口至「笼位看板」内的管理抽屉或共享弹窗，`ZoneManagerScreen` 仅展示该分区下属笼架只读统计并提供跳转入口（或两者共用同一 `RackEditor` 弹窗）。您倾向哪种？
7. **历史已清空空笼 / 历史窝默认状态**：
   - 移动过或已全部离乳清空的笼位，是否在画布中默认保留空笼壳，还是自动释放回「空槽位（`Empty`）」状态？

---

## 13. 下一阶段设计工作建议

建议按以下有序节奏推进 Round 02-01，切忌边改代码边试错：

1. **Step 1 — 确认上述 7 个业务规则问题**：由用户与 ChatGPT 审阅本报告及《全应用 UI 审计报告》后拍板业务口径（尤其是 `104` 架列布局、`2号架 A1`、`Cage.id` 随位置变更策略）。
2. **Step 2 — 一次性产出 Round 02-01 Figma 完整设计稿**：
   - 基于 `oAMSYqo5IpebIKrvM0TDSa` 现有 Design System 扩展 Round 02-01 专用组件（槽位状态、紧凑顶栏、三类计数徽章、极简缩放条、移笼冲突确认弹层）。
   - 输出 **手机（393×852）/ 平板（1024×1366）/ 桌面（1440×900）** 三端主画布及完整交互状态（单架/多架并排、拖拽中、冲突阻断、空位建笼、整笼移动确认、笼详情与位置历史）。
3. **Step 3 — Figma 设计稿验收后再开启代码与迁移实施**：
   - 设计验收后，再分两小步推进工程落地：① Room 数据库 `v5 -> v6` 迁移（引入 `RackPosition` 通用位置与用途字段、三层 ID `displayCode`/`internalUuid` 兼容映射、结构化移动历史）；② Compose UI 改造与全量回归测试扩容。
