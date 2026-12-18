# Android 原生应用 UI/UX 结构审计报告（Figma 改版基线）

> **审计范围**：只读检查现有 Kotlin + Jetpack Compose + Material 3 原生界面代码（未修改任何源码、Room 数据库结构、业务逻辑或构建配置）。  
> **技术栈现状**：Android 原生 Kotlin + Jetpack Compose + Material 3（`darkColorScheme`）+ Room SQLite（`MouseLabAppShell` 单 Activity 状态切换架构）。

---

## 1. Compose 页面与核心组件清单

### 1.1 页面级 Composable 清单

| 序号 | 页面 / 模块名称 | 路由枚举 / Tab 标识 | 对应 Kotlin 文件 | 核心 `@Composable` 函数名 |
|---|---|---|---|---|
| 0 | 应用全局壳层与导航容器 | `MouseLabAppShell` | `app/src/main/java/com/example/MainActivity.kt` | `MouseLabAppShell`, `routeIcon` |
| 1 | 科研工作台（首页） | `AppRoute.OVERVIEW` (`"overview"`) | `app/src/main/java/com/example/ui/screens/OverviewAndIncompleteScreens.kt` | `OverviewScreen`, `TodoChip` |
| 2 | 待补全档案 | `AppRoute.INCOMPLETE` (`"incomplete"`) | `app/src/main/java/com/example/ui/screens/OverviewAndIncompleteScreens.kt` | `IncompleteMiceScreen` |
| 3 | 小鼠群体大盘 | `AppRoute.DASHBOARD` (`"dashboard"`) | `app/src/main/java/com/example/ui/screens/MouseDashboardScreen.kt` | `MouseDashboardScreen` |
| 4 | 笼位管理（物理笼架看板） | `AppRoute.BOARD` (`"board"`) | `app/src/main/java/com/example/ui/screens/CageMapAndBoardScreens.kt` | `CageBoardScreen`, `PhotoZoomToolbar`, `PhotoZoomViewport`, `BoardMatrixCell` |
| 5 | 窝号管理（繁育台账） | `AppRoute.LITTERS` (`"litters"`) | `app/src/main/java/com/example/ui/screens/LitterAndWeaningScreens.kt` | `LitterManagerScreen` |
| 6 | 断奶助手（PND 21 分笼） | `AppRoute.WEANING` (`"weaning"`) | `app/src/main/java/com/example/ui/screens/LitterAndWeaningScreens.kt` | `WeaningAssistantScreen` |
| 7 | 基因鉴定流程工作台（容器） | `AppRoute.GENOTYPING` (`"genotyping"`) | `app/src/main/java/com/example/ui/screens/GenotypingScreen.kt` | `GenotypingScreen`, `BatchSheetImportTab`（内嵌旧版文本导入） |
| 7.1 | 基因鉴定 - 基因库 | `subTab = 0`（"基因库"） | `app/src/main/java/com/example/ui/screens/GenotypingLibraryAndBatchTabs.kt` | `GeneLibraryTab` |
| 7.2 | 基因鉴定 - 新建鉴定 | `subTab = 1`（"新建鉴定"） | `app/src/main/java/com/example/ui/screens/GenotypingLibraryAndBatchTabs.kt` | `NewGenotypingBatchTab` |
| 7.3 | 基因鉴定 - 鉴定批次/剪尾清单 | `subTab = 2`（"鉴定批次"） | `app/src/main/java/com/example/ui/screens/GenotypingClippingAndPcrTabs.kt` | `BatchClippingTab` |
| 7.4 | 基因鉴定 - PCR 检测与配液 | `subTab = 3`（"PCR检测"） | `app/src/main/java/com/example/ui/screens/GenotypingClippingAndPcrTabs.kt` | `PcrTasksTab`, `PcrSystemSnapshotAndMixSection`, `MixLineRow` |
| 7.5 | 基因鉴定 - 胶图判读工作台 | `subTab = 4`（"胶图判读"） | `app/src/main/java/com/example/ui/screens/GenotypingGelWorkbenchTab.kt` | `GelInterpretationWorkbenchTab`, `GelViewerAndLaneSection`, `InterpretationEntrySection` |
| 7.6 | 基因鉴定 - 鉴定历史与结果确认 | `subTab = 5`（"鉴定历史"） | `app/src/main/java/com/example/ui/screens/GenotypingConfirmationAndHistoryTabs.kt` | `GenotypingHistoryAndConfirmTab` |
| 8 | 每周换笼周单 | `AppRoute.CAGE_CHANGE` (`"cage_change"`) | `app/src/main/java/com/example/ui/screens/CageChangeSheetScreen.kt` | `CageChangeSheetScreen` |
| 9 | 园区屏障与笼架管理 | `AppRoute.ZONES` (`"zones"`) | `app/src/main/java/com/example/ui/screens/ZoneManagerAndAuditScreen.kt` | `ZoneManagerScreen` |
| 10 | 变动审计日志 | `AppRoute.AUDIT` (`"audit"`) | `app/src/main/java/com/example/ui/screens/ZoneManagerAndAuditScreen.kt` | `AuditLogScreen` |

### 1.2 共享可复用 UI 组件清单

| 组件名 | 所属文件 | 用途说明 |
|---|---|---|
| `StatusPill`, `GenderBadge`, `MouseStatusBadge` | `app/src/main/java/com/example/ui/components/CommonComponents.kt` | 胶囊标签（999dp 圆角 + 半透明底色 + 1dp 边框） |
| `MetricCard`, `EmptyStateCard` | `app/src/main/java/com/example/ui/components/CommonComponents.kt` | 首页 KPI 指标卡与空状态占位卡 |
| `ToeClippingCalculatorCard`, `ToeGroupRow` | `app/src/main/java/com/example/ui/components/CommonComponents.kt` | 剪脚趾/剪耳十进制编号推算器（四肢分组按键） |
| `AiCommandBar`, `ExecutionSuccessCard` | `app/src/main/java/com/example/ui/components/CommonComponents.kt` | 全局 AI 自然语言输入框、模板入口、失败降级规则引擎与执行反馈卡 |
| `FullscreenToggleButton` | `app/src/main/java/com/example/ui/components/CommonComponents.kt` | 各页面右上角统一全屏切换按钮 |
| `RichCageDetailCard`, `GenderMouseGroupSection` | `app/src/main/java/com/example/ui/components/CommonComponents.kt` | 物理笼架卡片与笼位详情弹窗内复用的高密度笼卡（含按性别分组鼠行 + 未编号窝） |
| `ExportActionCard` | `app/src/main/java/com/example/ui/components/Modals.kt` | 数据中心 CSV / JSON 导出动作卡 |
| `PcrProgramPreviewTableCard` | `app/src/main/java/com/example/ui/screens/GenotypingGeneEditorDialog.kt` | PCR 扩增程序结构化预览表格卡片（在基因编辑器与 PCR 任务页复用） |

---

## 2. Navigation 导航结构与页面跳转关系

### 2.1 导航实现机制

- **未启用 Jetpack Navigation Compose `NavHost`**：在 `MainActivity.kt` 的 `MouseLabAppShell` 中，通过 `var currentRoute by rememberSaveable { mutableStateOf(AppRoute.OVERVIEW) }` 和 `when (currentRoute)` 直接切换页面内容。
- **系统返回键行为**：通过 `BackHandler(enabled = isFullscreen || currentRoute != AppRoute.OVERVIEW)` 拦截返回；若处于全屏则退出全屏，否则直接跳回 `AppRoute.OVERVIEW`（**不存在多级栈历史回退**）。
- **自适应三套主导航入口（入口数量不一致）**：

| 导航容器 | 触发条件 | 包含路由 / 入口 | 源码位置 |
|---|---|---|---|
| `ModalNavigationDrawer` (`ModalDrawerSheet`, 290dp) | 点击 TopAppBar 左上角菜单图标或侧滑（非全屏） | **全量 10 个 `AppRoute`**（带 `INCOMPLETE` 未补全数量徽章）+「数据中心」+「系统设置与更新日志」 | `MainActivity.kt:207-276` |
| `NavigationRail`（左侧边栏） | `BoxWithConstraints` `maxWidth >= 840.dp && !isFullscreen` | **仅 7 个路由**：`OVERVIEW`, `DASHBOARD`, `BOARD`, `LITTERS`, `WEANING`, `GENOTYPING`, `CAGE_CHANGE`（缺失 `INCOMPLETE`, `ZONES`, `AUDIT`；代码中 `if (route == AppRoute.INCOMPLETE)` 徽章分支不可达） | `MainActivity.kt:282-320` |
| `NavigationBar`（底部栏） | `maxWidth < 840.dp && !isFullscreen` | **仅 5 个路由**：`OVERVIEW`, `DASHBOARD`, `BOARD`, `GENOTYPING`, `LITTERS`（其余 5 个页面必须从抽屉或首页卡片进入） | `MainActivity.kt:414-432` |

### 2.2 页面间跳转与功能触发流转表

| 来源页面 / 组件 | 触发交互 | 目标页面 / 子 Tab / 全局状态 | 源码位置 |
|---|---|---|---|
| `MouseLabAppShell` (TopAppBar) | 点击 `+` / `Storage` / `Settings` | 打开 `NewMouseDialog(mode=0)` / `DataCenterDialog` / `SettingsAndChangelogDialog` | `MainActivity.kt:387-409` |
| `MouseLabAppShell` (TopAppBar) | 点击分区分组胶囊 `"分区：$selectedZone ▾"` | 打开分区 `DropdownMenu`，全局切换 `selectedGlobalZone` | `MainActivity.kt:349-384` |
| `OverviewScreen` | 点击待办 `TodoChip`（待离乳 / 待剪尾 / 冲突 / 待补全） | 跳转 `WEANING` / `GENOTYPING` / `INCOMPLETE` | `OverviewAndIncompleteScreens.kt:198-213` |
| `OverviewScreen` | 点击 4 个 `MetricCard`（存活鼠 / 繁育笼 / 待离乳 / 待基因鉴定） | 跳转 `DASHBOARD` / `BOARD` / `WEANING` / `GENOTYPING` | `OverviewAndIncompleteScreens.kt:223-243` |
| `OverviewScreen` | 点击「核心功能模块直达」6 张卡片 | 跳转 `BOARD` / `INCOMPLETE` / `CAGE_CHANGE` / `LITTERS` 或打开 `NewMouseDialog` / `DataCenterDialog` | `OverviewAndIncompleteScreens.kt:256-283` |
| `OverviewScreen` | 点击「园区与屏障分布 -> 管理分区」 | 跳转 `AppRoute.ZONES` | `OverviewAndIncompleteScreens.kt:305` |
| `OverviewScreen` | 点击「一键试跑 AI 指令」Chip | 将指令文本填入顶部全局 `AiCommandBar` (`onFillAiPrompt`) | `OverviewAndIncompleteScreens.kt:339-344` |
| `IncompleteMiceScreen` / `MouseDashboardScreen` / `AuditLogScreen` | 点击小鼠卡片或鼠标签 | 设置 `selectedMouse`，打开全局 `MouseDetailDialog` | `MainActivity.kt:556-643` |
| `CageBoardScreen` | 点击 `RichCageDetailCard` 内 `+ 小鼠` / `+ 新增一窝` | 打开 `NewMouseDialog(initialMode=0或1, initialCageId=c.id)` | `MainActivity.kt:579-586` |
| `CageBoardScreen` | 点击 `RichCageDetailCard` 内小鼠行 / 笼位设置 / 矩阵单元 | 打开 `MouseDetailDialog` 或局部 `CageDetailDialog` | `CageMapAndBoardScreens.kt:1144-1152, 1355` |
| `LitterManagerScreen` | 点击右上角「离乳台」 /「+ 新窝」 | 跳转 `AppRoute.WEANING` / 打开 `NewMouseDialog(mode=1)` | `LitterAndWeaningScreens.kt:163-183` |
| `GenotypingScreen` | 点击 `PrimaryScrollableTabRow` (6 Tab) | 切换 `subTab` `0..5`（基因库→新建→批次→PCR→胶图→历史） | `GenotypingScreen.kt:101-114` |
| `NewGenotypingBatchTab` | 点击「生成批次并生成剪尾清单」 | 创建成功后切换至 `subTab = 2` (`BatchClippingTab`) 并选中新批次 | `GenotypingScreen.kt:145-148` |
| `BatchClippingTab` | 点击「创建 PCR 检测 ->」或空状态「前往新建鉴定批次」 | 切换至 `subTab = 3` (`PcrTasksTab`) 或 `subTab = 1` | `GenotypingScreen.kt:155-156` |
| `PcrTasksTab` | 点击某 PCR 任务卡片的「胶图判读 ->」 | 选中 `activePcrTaskId` 并切换至 `subTab = 4` (`GelInterpretationWorkbenchTab`) | `GenotypingScreen.kt:162-165` |
| `GelInterpretationWorkbenchTab` | 点击顶部「汇总与确认结果 ->」 | 切换至 `subTab = 5` (`GenotypingHistoryAndConfirmTab`) | `GenotypingScreen.kt:173` |
| `GenotypingHistoryAndConfirmTab` | 点击历史批次「设为当前工作批次」 | 选中批次并跳回 `subTab = 2` (`BatchClippingTab`) | `GenotypingScreen.kt:179-182` |

---

## 3. 弹窗、浮层与菜单梳理

> **组件类型统计**：全应用 **0 处使用 `ModalBottomSheet`**、**0 处使用 `Popup`**；除 1 处 `DropdownMenu` 外，其余浮层全部采用 **`Dialog(usePlatformDefaultWidth = false)`**（自定义宽度 0.92f~0.98f）或 **`AlertDialog`**，且存在多处 **2~3 层连续嵌套弹窗**。

### 3.1 全局壳层与通用弹窗（`MainActivity.kt` / `CommonComponents.kt` / `Modals.kt`）

| 弹窗 / 浮层名称 | 组件类型 | 触发来源 | 内部核心控件与子弹窗嵌套 | 源码位置 |
|---|---|---|---|---|
| 分区切换下拉 | `DropdownMenu` + `DropdownMenuItem` | TopAppBar 分区胶囊 | 全部分区 + `colony.zones` 列表项 | `MainActivity.kt:363-383` |
| AI 科研指令模板库 | `Dialog(0.94f, max 580dp)` | `AiCommandBar` 网格图标按钮 | `LazyColumn` 展示 9 条模板卡片，点击回填 `aiPrompt` | `CommonComponents.kt:688-739` |
| AI 指令二次复核弹窗 | `Dialog(0.95f, max 680dp)` | AI / 规则引擎解析返回 `PendingConfirmation` | 摘要卡 + `LazyColumn(actions)` + 重号消歧 `FlowRow` 选人标签 + **嵌套 `AlertDialog`（「微调操作参数」）** | `CommonComponents.kt:745-953` |
| 科研档案新建中心 | `Dialog(0.95f, max 680dp)` | TopAppBar `+`、工作台直达卡、笼卡 `+小鼠/+新窝`、窝管理「新窝」 | `PrimaryTabRow`(建卡建档/新窝登记/连号批录) + 可展开 `ToeClippingCalculatorCard` + **嵌套 `CageTreePickerDialog`** | `Modals.kt:100-338` |
| 小鼠详情与编辑弹窗 | `Dialog(0.95f, max 690dp)` | 任意页面点击小鼠行/卡片/芯片 | 重号提醒卡 + 剪趾号/性别/笼位/基因型/状态/关联鉴定记录 + **嵌套 `CageTreePickerDialog`** + **嵌套 `AlertDialog`（永久删档确认）** | `Modals.kt:344-543` |
| 数据中心弹窗 | `Dialog(0.95f, max 680dp)` | TopAppBar 存储图标 / Drawer / 工作台直达卡 | `PrimaryTabRow`(批量导入/CSV 导出/备份恢复) + 系统文件选择器 + **嵌套 `AlertDialog`（清空群体库确认）** | `Modals.kt:549-773` |
| 系统配置与版本日志 | `Dialog(0.92f, max 560dp)` | TopAppBar 设置图标 / Drawer | 只读 3 张说明卡片（Firebase AI Logic / 本地持久化 / v2.0 亮点） | `Modals.kt:796-837` |
| 3 级笼位树选择器 | `Dialog(0.94f, max 620dp)` | 被 `NewMouseDialog`、`MouseDetailDialog`、`MouseDashboardScreen`、`CageDetailDialog`、`WeanLitterDetailDialog` 5 处嵌套调用 | 搜索框 + 手输建笼框 + 可折叠区/架/笼 `LazyColumn` + `FlowRow(CageLeafChip)` | `CommonComponents.kt:362-550` |

### 3.2 各业务页面局部弹窗

| 所属页面 | 弹窗名称 / 用途 | 组件类型 | 触发方式 | 嵌套情况 | 源码位置 |
|---|---|---|---|---|---|
| `IncompleteMiceScreen` | 批量补齐属性弹窗 | `AlertDialog` | 勾选小鼠后点「批量补齐属性」 | 无嵌套 | `OverviewAndIncompleteScreens.kt:498-529` |
| `MouseDashboardScreen` | 批量换笼选择器 | `CageTreePickerDialog` | 多选后点「批量换笼」 | 无 | `MouseDashboardScreen.kt:324-338` |
| `MouseDashboardScreen` | 批量永久删除确认 | `AlertDialog` | 多选后点「删除」 | 无 | `MouseDashboardScreen.kt:340-357` |
| `CageBoardScreen` | 笼位详情浮层 (`CageDetailDialog`) | `Dialog(0.98f × 0.92f)` | 点击矩阵单元或笼卡「笼位设置」 | 内嵌 `RichCageDetailCard` + 折叠设置卡；**可再弹出 `CageTreePickerDialog`、`LitterQuickManageDialog`、`BatchNumberLitterDialog` 或关闭后打开 `MouseDetailDialog` / `NewMouseDialog`** | `CageMapAndBoardScreens.kt:1930-2178` |
| `CageBoardScreen` | 新建/修改架号弹窗 | `AlertDialog` | 点击横排芯片条「改架号」/「新架」 | 无 | `CageMapAndBoardScreens.kt:1471-1535` |
| `CageBoardScreen` | 未编号窝快速管理 (`LitterQuickManageDialog`) | `AlertDialog` | 点击笼卡内黄色未编号窝条目 | 点「一键连续编号建卡」**链式触发** `BatchNumberLitterDialog` | `CageMapAndBoardScreens.kt:2184-2222` |
| `CageBoardScreen` | 一键编号建卡 (`BatchNumberLitterDialog`) | `AlertDialog` | 从 `LitterQuickManageDialog` 跳转 | 无 | `CageMapAndBoardScreens.kt:2225-2294` |
| `CageBoardScreen` | 归档/死亡小鼠列表弹窗 | `Dialog(0.94f, max 580dp)` | 点击横排「归档 N」按钮 | 可点「恢复存活」 | `CageMapAndBoardScreens.kt:1561-1602` |
| `CageBoardScreen` | 新增笼位弹窗 | `AlertDialog` | 点击顶部「+ 笼位」、列头「+ 加笼」或空位槽 | 无 | `CageMapAndBoardScreens.kt:1632-1731` |
| `LitterManagerScreen` | 调整幼鼠计数弹窗 | `AlertDialog` | 窝卡片右上角调整图标 | 无 | `LitterAndWeaningScreens.kt:312-343` |
| `LitterManagerScreen` | 编辑窝记录弹窗 | `AlertDialog` | 窝卡片右上角编辑图标 | 无 | `LitterAndWeaningScreens.kt:355-393` |
| `LitterManagerScreen` | 删除窝确认弹窗 | `AlertDialog` | 窝卡片右上角删除图标 | 无 | `LitterAndWeaningScreens.kt:397-408` |
| `WeaningAssistantScreen` | 离乳分笼明细弹窗 (`WeanLitterDetailDialog`) | `Dialog(0.95f, max 680dp)` | 点击待离乳窝卡片「执行离乳建卡」 | **嵌套 `CageTreePickerDialog`**（公笼/母笼/单只目标笼） | `LitterAndWeaningScreens.kt:566-748` |
| `GeneLibraryTab` | 新增/编辑基因与方案 (`GeneEditorDialog`) | `Dialog(0.96f, max 760dp)` | 点击「新增基因」或基因卡编辑图标 | 内含 `ScrollableTabRow`(7 个 Tab) + **嵌套 `CopyProgramFromGeneDialog` (`AlertDialog`)** | `GenotypingGeneEditorDialog.kt:129-606, 1423-1459` |
| `GeneLibraryTab` | 检测方案版本历史弹窗 | `AlertDialog` | 点击基因卡历史图标 | 可直接切换启用旧版 | `GenotypingLibraryAndBatchTabs.kt:314-349` |
| `BatchClippingTab` | 追加小鼠到批次弹窗 | `AlertDialog` | 点击「追加小鼠」 | 无（上限截取前 40 只候选鼠） | `GenotypingClippingAndPcrTabs.kt:328-364` |
| `PcrTasksTab` | 微调实际配液量弹窗 | `AlertDialog` | 点击试剂行编辑图标 | 无 | `GenotypingClippingAndPcrTabs.kt:677-713` |
| `PcrTasksTab` | 调整任务上样样本弹窗 | `AlertDialog` | 点击「调整样本(N)」 | 无 | `GenotypingClippingAndPcrTabs.kt:718-750` |
| `GelInterpretationWorkbenchTab` | 新建排孔胶板弹窗 | `AlertDialog` | 点击「新建孔板」 | 无 | `GenotypingGelWorkbenchTab.kt:484-542` |
| `GelInterpretationWorkbenchTab` | 判读质控提醒确认弹窗 | `AlertDialog` | 存在警告时点「保存本轮人工判读」 | 无 | `GenotypingGelWorkbenchTab.kt:546-575` |
| `GenotypingHistoryAndConfirmTab` | 基因型冲突覆写确认弹窗 | `AlertDialog` | 提交确认存在冲突个体时 | 无 | `GenotypingConfirmationAndHistoryTabs.kt:392-434` |
| `GenotypingHistoryAndConfirmTab` | 旧版文本结果快速导入 | `Dialog(0.95f, max 680dp)` | 点击「文本结果导入」 | 内嵌完整 `BatchSheetImportTab` (`LazyColumn`) | `GenotypingConfirmationAndHistoryTabs.kt:438-453` |
| `CageChangeSheetScreen` | 核对单行编辑 (`CageChangeRowEditorDialog`) | `AlertDialog` | 点击某笼换笼记录卡片 | 无 | `CageChangeSheetScreen.kt:380-428` |
| `CageChangeSheetScreen` | 历史换笼记录单弹窗 | `Dialog(0.92f, max 560dp)` | 点击「历史(N)」 | 可载入或删除历史周单 | `CageChangeSheetScreen.kt:327-360` |
| `ZoneManagerScreen` | 新建/编辑分区弹窗 | `AlertDialog` | 点击「新建分区」或分区卡编辑图标 | 无 | `ZoneManagerAndAuditScreen.kt:229-263` |
| `ZoneManagerScreen` | 批量划归笼位至分区弹窗 | `AlertDialog` | 点击分区卡「批量划归笼位」 | 无 | `ZoneManagerAndAuditScreen.kt:269-304` |
| `ZoneManagerScreen` | 添加/编辑笼架弹窗 | `AlertDialog` | 点击「添加笼架」或笼架标签 | 内含删除按钮 | `ZoneManagerAndAuditScreen.kt:313-392` |

---

## 4. 页面主要组件结构拆解

### 4.1 全局壳层结构 (`MainActivity.kt` -> `MouseLabAppShell`)

```text
ModalNavigationDrawer (drawerContent: ModalDrawerSheet 290.dp -> verticalScroll Column -> 10 NavigationDrawerItem + Divider + 2 全局弹窗入口)
 └── BoxWithConstraints
      └── Row
           ├── [isExpanded >= 840.dp && !isFullscreen] NavigationRail (verticalScroll Column -> 7 NavigationRailItem)
           └── Scaffold (containerColor = SlateBg, safeDrawing insets)
                ├── topBar: [!isFullscreen] TopAppBar (Menu IconButton + Title/Zone Surface+DropdownMenu + 3 Action IconButtons)
                ├── bottomBar: [!isExpanded && !isFullscreen] NavigationBar (5 NavigationBarItem)
                └── body Column
                     ├── [!isFullscreen] 全局顶部持久容器: AiCommandBar(OutlinedTextField + IconButton + Button) / 折叠态 Surface + ExecutionSuccessCard + bannerNotice Card
                     └── Box(weight=1f) -> when(currentRoute) 渲染当前页面
```

### 4.2 各页面 / 子标签页组件结构表

| 页面 / 子页面 | 根容器 | 顶部区组件 | 筛选 / 控制区组件 | 主体内容区组件 |
|---|---|---|---|---|
| `OverviewScreen` | `LazyColumn` | Hero `Card`（背景图 `Image` + 渐变遮罩 + 2 `StatusPill` + `FullscreenToggleButton`） | `Card` 内 `FlowRow` 放置待办 `TodoChip` | `BoxWithConstraints` 自适应 2/4 列 `MetricCard` + 2/3 列直达 `Card` 网格 + 分区统计 `Card` + AI 快捷 `FilterChip` (`FlowRow`) |
| `IncompleteMiceScreen` | `Column` | `Row` (标题 + `FullscreenToggleButton`) | `LazyRow` 5 个 `FilterChip` + 条件显隐批量操作 `Card` (`TextButton`, `Button`) | `LazyColumn` (`Card` + 勾选 `Icon` + `FlowRow(GenderBadge, MouseStatusBadge, StatusPill)` + `OutlinedButton("补全")`) |
| `MouseDashboardScreen` | `Column` | `Row` (标题/分区副标 + `OutlinedButton("筛选")` + `FullscreenToggleButton`) | `LazyRow` 分区 `FilterChip` + `OutlinedTextField` 搜索框 + `AnimatedVisibility` 折叠两排筛选/排序 `FilterChip` + 批量操作条 `Card` | `LazyColumn` (`Card` + 勾选 `Icon` + `FlowRow` 徽章 + 置顶 `IconButton`) |
| `CageBoardScreen` | `Box` + `Column` | `Row` (标题 + 4 个按钮：`拖动`/`视图切换`/`+笼位`/`全屏`) | `LazyRow`（房间 Chip + 架号可拖放 Chip + `改架号`/`新架`/`归档`/`恢复默认`按钮）+ `PhotoZoomToolbar`（缩放与全览 4 按钮） | `PhotoZoomViewport`（自定义双指缩放/单指平移容器）：`cards` 模式用对齐行列 `Row`/`Column` 渲染 `RichCageDetailCard` 与空位 `Surface`；`grid`/`compact` 模式渲染 `BoardMatrixCell` + 额外笼位 `FlowRow`；顶层浮动拖拽 `Surface` |
| `LitterManagerScreen` | `LazyColumn` | `Row` (标题与三项计数 + `离乳台`/`全屏`/`+新窝`) | `OutlinedTextField` 搜索框 + `LazyRow` 4 个状态 `FilterChip` | `ElevatedCard` 列表（窝号/笼号/状态 `StatusPill` + 3 个操作 `IconButton` + 4 个数量标签 + `FlowRow` 已离乳鼠芯片） |
| `WeaningAssistantScreen` | `LazyColumn` | `Row` (标题 + `剪趾推算`开关 + `FullscreenToggleButton`) | 条件展开 `ToeClippingCalculatorCard` | `ElevatedCard` 列表（窝信息 `StatusPill` + `Button("执行离乳建卡")` + `LinearProgressIndicator` 日龄进度条） |
| `GenotypingScreen`（壳层） | `Column` | `Row` (标题 + `FullscreenToggleButton`) | `PrimaryScrollableTabRow` (6 个 `Tab`) + 条件显隐「当前批次」横向滚动 `Surface`(`FilterChip` 条) | `when (subTab)` 切换 6 个子页面 |
| `GeneLibraryTab` (`subTab=0`) | `LazyColumn` | `Row` (标题 + `Button("新增基因")`) | `OutlinedTextField` 搜索框 | `ElevatedCard` 列表（类型/版本 `StatusPill` + 历史/编辑 `IconButton` + `FlowRow` 条带与判读芯片 + `Surface` 展示引物/程序/单管体积/对照信息） |
| `NewGenotypingBatchTab` (`subTab=1`) | `LazyColumn` | — | 步骤 1 `ElevatedCard`(4 个 `OutlinedTextField`) + 步骤 2 `ElevatedCard`(搜索框 + 架/笼/窝 `FlowRow` 芯片) | 候选小鼠 `Surface` 多选列表(`Checkbox`) + 步骤 3 `ElevatedCard`(亲本推断结果 `Card` + 步骤 4 `FlowRow` 基因 `FilterChip` + 底部 `Button`) |
| `BatchClippingTab` (`subTab=2`) | `LazyColumn` | `ElevatedCard` (批次摘要 + 4 个样本统计 `StatusPill` + 4 个 `OutlinedButton`/`Button` 操作条) | — | 样本 `ElevatedCard` 列表（序号框 `#N` + 鼠摘要 + 删除 `IconButton` + `FlowRow` 剪尾状态 `FilterChip`） |
| `PcrTasksTab` (`subTab=3`) | `LazyColumn` | — | 新建任务 `ElevatedCard`（基因 `FilterChip`、名称/实验员输入、25/27 孔 `FilterChip`、样本 `FilterChip` 网格、实时公式 `Surface` 预览 + `Button`） | 已有 PCR 任务 `ElevatedCard` 列表（参数 `StatusPill` 组、规格切换 `FilterChip`、`PcrSystemSnapshotAndMixSection`(含 `PcrProgramPreviewTableCard` 与 `MixLineRow`)、双按钮导出/跳转胶图） |
| `GelInterpretationWorkbenchTab` (`subTab=4`) | `Column` + `BoxWithConstraints` | 顶部 `Surface`（任务提示 + `汇总与确认结果 ->` `Button` + 任务切换 `FilterChip` + 参考条带文本） | `>= 760.dp` 左右 `Row` 分栏（1.15 : 1）；`< 760.dp` 降级为 `LazyColumn` 垂直堆叠 | 左侧 `GelViewerAndLaneSection`（胶图芯片/相册/新建孔板 + 缩放工具条 + `270.dp` 高手势缩放 `Box` 含双行对齐泳道叠加层 + 对齐 `Slider` 卡 + 泳道类型与样本绑定卡）；右侧 `InterpretationEntrySection`（模式 A/B `FilterChip` + 基因型输入框或条带/选项卡片 + 全样本速览卡 + 校验卡 + `Button`） |
| `GenotypingHistoryAndConfirmTab` (`subTab=5`) | `LazyColumn` | — | 活跃批次确认 `ElevatedCard`（状态统计 `StatusPill` + 逐鼠对比 `Surface` + `Checkbox` + `Button`）+ 历史检索头（含 `文本结果导入` `OutlinedButton` + `OutlinedTextField`） | 历史批次 `ElevatedCard` 列表（可点击展开：任务快照文本 + 人工判读版本文本） |
| `GeneEditorDialog` | `Dialog` -> `Surface` -> `Column` | 标题 + 类型副标 + 关闭 `IconButton` | `ScrollableTabRow` (7 个 `Tab`) + 双体系时显示「目标基因/WT 内参」`FilterChip` 切换条 | `verticalScroll` 表单区（各 Tab 由 `OutlinedTextField`、`FilterChip`、`Switch`、`Card`、步骤/组分动态增删与上下移动按钮、`PcrProgramPreviewTableCard` 构成）+ 校验警告条 + 取消/保存双按钮 |
| `CageChangeSheetScreen` | `LazyColumn` | `Row` (标题 + `新建周单`/`历史`/`全屏`) | `AnimatedVisibility` 建单 `Card`（鼠房/架号芯片 + 4 `OutlinedTextField` + `Checkbox` + `Button`）+ 活跃周单操作 `Card`（筛选芯片 + 存草稿/导 CSV/确认入库） | 逐笼核对 `Card` 列表（笼号、参考鼠数、操作/状态 `StatusPill`、提示与新窝/死亡摘要） |
| `ZoneManagerScreen` | `LazyColumn` | `Row` (标题 + `FullscreenToggleButton` + `Button("新建分区")`) | — | 分区 `ElevatedCard` 列表（代号/默认 `StatusPill` + 编辑/删除 `IconButton` + 3 项统计芯片 + 笼架 `FlowRow` 标签 + `批量划归笼位`/`添加笼架`双按钮） |
| `AuditLogScreen` | `LazyColumn` | `Row` (标题 + `FullscreenToggleButton`) | `OutlinedTextField` 搜索框 + `LazyRow` 6 个分类 `FilterChip` | 审计日志 `Card` 列表（事件类型 `StatusPill` + 时间戳 + 详情 + 原始指令 + `FlowRow` 关联笼/鼠可点击芯片） |

---

## 5. 主要点击操作与触发功能映射

| 所在页面 / 组件 | 按钮 / 交互控件 | 触发回调 / ViewModel 方法 | 实现功能 |
|---|---|---|---|
| `MouseLabAppShell` | 「AI 解析」`Button` / 错误卡片「改用本地规则引擎」`Button` | `viewModel.parseCommand(prompt, forceRuleEngine)` | 调用 Gemini AI（或离线 22 类规则引擎）生成待确认操作单 `PendingConfirmation` |
| `ConfirmationReviewDialog` | 消歧候选标签 / `Button("确认写入")` / `IconButton(Edit/Delete)` | `resolveClarificationMouse` / `confirmPending` / `updatePendingAction` / `removePendingAction` | 人工解决重号小鼠消歧、修改或删除动作，批量事务写入数据库并输出 `ExecutionSuccessCard` |
| `NewMouseDialog` | 3 Tab 提交按钮 (`确认建档保存` / `登记新窝` / `一键连号批录`) | `saveMouse` / `upsertLitter` / `batchImportMice` | 新建单只（自动生成不可变 `mouseId`）、登记新窝、或批量生成未补全个体 |
| `MouseDetailDialog` | `保存更改` / `恢复存活` / `永久删除` | `updateMouseFields` / `restoreMiceAlive` / `deleteMicePermanently` | 更新小鼠全部业务字段（含 `toeId`）、恢复归档死亡鼠或物理删档 |
| `DataCenterDialog` | `确认导入` / 3 个导出卡 / `从 JSON 恢复` / `恢复示例` / `清空群体库` | `batchImportMice` / `DataCenterExporter.*` / `restoreFullBackupJson` / `clearAllData` | CSV/JSON 批量校验导入、UTF-8 BOM CSV 导出（SAF）、全量 JSON 备份恢复与清库 |
| `IncompleteMiceScreen` | `FilterChip` / 复选框 / 弹窗 `确认批量更新` | `viewModel.batchUpdateMice(...)` | 按缺失项筛选并批量补齐性别、笼号、基因型、窝号 |
| `MouseDashboardScreen` | 置顶图钉 `IconButton` / 批量换笼 / 批量删除 | `togglePinMouse` / `batchUpdateMice` / `deleteMicePermanently` | 置顶重点小鼠、通过笼位树批量调笼或批量永久删除 |
| `CageBoardScreen` | 长按或开启「拖动」后拖拽笼卡到空位/他笼/顶部架号芯片 | `viewModel.swapOrMoveCage` / `viewModel.moveCageToRack` | 物理笼位换位、移入空位或跨笼架迁移，并持久保存自定义顺序 |
| `CageBoardScreen` | 「视图切换」(`笼图/矩阵/紧凑`) / `+ 笼位` / `改架号` / `新架` / `归档` | 切换 `viewMode` / `upsertCage` / `upsertRack` / `restoreMiceAlive` | 切换看板密度、新增笼位、重命名笼架联动迁移笼位、复活归档小鼠 |
| `CageDetailDialog` | 鼠行右侧换笼图标 / 设置保存 / 删除笼位 / 窝管理弹窗 | `batchUpdateMice` / `upsertCage` / `deleteCage` / `adjustLitterCounts` / `weanLitterDetailed` | 单鼠快速换笼、修改笼属性、记幼鼠死亡 -1 或一键连续编号建卡 |
| `LitterManagerScreen` & `WeaningAssistantScreen` | 窝计数字调整 / 编辑 / 删除 / 「确认离乳并建档 N 只小鼠」 | `adjustLitterCounts` / `upsertLitter` / `deleteLitter` / `weanLitterDetailed` | 修正未编号与死亡数、按公母默认笼逐只核对剪趾号并批量离乳建卡 |
| `GeneLibraryTab` & `GeneEditorDialog` | 「保存基因与方案」/「设为当前」/「复制已有程序」 | `viewModel.saveGeneAndVersion` / `viewModel.activateGeneVersion` | 保存或迭代基因版本（含多体系引物、结构化 PCR 阶段、自动补水体系） |
| `NewGenotypingBatchTab` | 勾选小鼠 + 切换推荐/手动基因芯片 + 「生成批次」 | `viewModel.createGenotypingBatch` | 基于亲本基因型自动推断待测基因，创建批次并分配连续样本号 `#1..#N` |
| `BatchClippingTab` | 剪尾状态 `FilterChip` / `全部标已剪尾` / `追加小鼠` / `导出剪尾清单` | `updateSampleClipStatus` / `batchMarkSamplesClipped` / `addSamplesToBatch` | 跟踪样品剪尾状态、动态追加样本、导出剪尾 CSV |
| `PcrTasksTab` | 「创建 PCR 任务」/ 切换 25/27 孔 / 调整样本 / 微调实际配液量 | `createPcrTask` / `recalculateOrOverridePcrTask` | 实时计算 Master Mix 与对照孔数、记录手动微调理由并导出配液 CSV |
| `GelInterpretationWorkbenchTab` | `相册选胶图` / `新建孔板` / `按顺序预填` / `保存泳道映射` / `保存对齐参数` / `保存本轮人工判读` | `addGelImage` / `updateGelViewerState` / `saveLaneMappings` / `saveInterpretations` | 上传电泳图（Photo Picker）、校准叠加层位置、人工绑定泳道与判读结果（严格禁用 AI 自动判带） |
| `GenotypingHistoryAndConfirmTab` | 勾选确认项点「确认并更新选中基因型」/ 冲突弹窗「确认复核无误并覆盖」 | `viewModel.confirmBatchResults` | 显式确认后增量回写小鼠档案基因型，防止未测位点被误置阴性或静默覆写 |
| `CageChangeSheetScreen` | 「生成周换笼单快照」/「存草稿」/「确认入库」 | `createCageChangeSheet` / `saveCageChangeDraft` / `confirmCageChangeSheet` | 生成本周各笼清点快照、现场逐笼登记新窝/死亡并一键回写主库 |
| `ZoneManagerScreen` | 「保存分区」/「确认划归」/「保存笼架」 | `upsertZone` / `assignCagesToZone` / `upsertRack` / `deleteZone` / `deleteRack` | 管理动物房屏障分区、批量划归笼位及动态增删改架号 |

---

## 6. 当前 UI 设计规范与视觉令牌审计

### 6.1 色彩系统 (`ui/theme/Color.kt` & `Theme.kt`)

> **主题模式**：仅定义深色主题 `MouseLabDarkColors = darkColorScheme(...)`，**无浅色模式适配**，亦未开启系统动态取色 (`dynamicColor`)。

| 令牌名称 | Hex 色值 | M3 映射槽位 / 实际业务语义 |
|---|---|---|
| `SlateBg` | `#090E1A` | `background` / `onSecondary` / `onTertiary`（主画布深蓝黑背景） |
| `SlateSurface` | `#0F172A` | `surface` / `surfaceContainerLow`（TopAppBar、Drawer、NavigationBar、Dialog 底板） |
| `SlateSurfaceContainer` | `#162033` | `surfaceContainer`（绝大多数 Card、面板、折叠栏默认底色） |
| `SlateSurfaceVariant` | `#1E293B` | `surfaceVariant` / `surfaceContainerHigh`（次级内嵌块、未选按钮、表格区） |
| `SlateBorder` | `#2B394F` | `outline` / `outlineVariant`（全局高频使用的 `1.dp` 描边色） |
| `IndigoPrimary` | `#6366F1` | `primary`（主操作按钮、选中态高亮边框） |
| `IndigoLight` | `#A5B4FC` | `onPrimaryContainer`（标题强调、笼号、批次号、鼠编号主色） |
| `IndigoContainer` | `#282D6B` | `primaryContainer` |
| `EmeraldAccent` | `#10B981` | `secondary`（存活、已完成、理论已知、自动补水通过、拖放高亮） |
| `EmeraldContainer` | `#064E3B` | `secondaryContainer` |
| `AmberAccent` | `#F59E0B` | `tertiary`（警告、重号提示、未编号窝、待复核、置顶边框） |
| `AmberContainer` | `#78350F` | `tertiaryContainer` |
| `RoseError` | `#F43F5E` | `error`（危险删除、冲突阻断、死亡状态、配液超限） |
| `RoseContainer` | `#7F1D1D` | `errorContainer` |
| `FemalePink` | `#EC4899` | ♀ 母鼠专用标识色 |
| `MaleBlue` | `#38BDF8` | ♂ 公鼠专用标识色 |
| `VioletAccent` | `#A855F7` | 配繁状态、默认分区/未离乳状态点缀色 |
| `TextPrimary` | `#F8FAFC` | `onBackground` / `onSurface` / `onPrimary` |
| `TextSecondary` | `#94A3B8` | `onSurfaceVariant`（次级说明文本） |
| `TextMuted` | `#64748B` | 弱化辅助信息（未直接进入 `ColorScheme`，被各页面直接引用） |

### 6.2 字体与排版规范 (`ui/theme/Type.kt`)

| 字体家族 | 本地资源文件 | 应用的 Typography 样式 | 尺寸 / 行高 / 字重 |
|---|---|---|---|
| `DisplayFont` | `res/font/space_grotesk.ttf` | `displaySmall`, `headlineMedium`, `headlineSmall` | `28/34 Bold`, `22/28 Bold`, `18/24 SemiBold` |
| `BodyFont` | `res/font/plus_jakarta_sans.ttf` | `titleMedium`, `titleSmall`, `bodyLarge`, `bodyMedium`, `bodySmall`, `labelLarge` | `16/22 SemiBold`, `14/20 SemiBold`, `15/22`, `14/20`, `12/16`, `13/18 SemiBold` |
| `MonoFont` | `res/font/jetbrains_mono.ttf` | `labelMedium`, `labelSmall`（以及各页面内显式 `.copy(fontFamily = MonoFont)`） | `12/16 Medium`, `11/14 Medium` |

**字体使用偏差观察**：
1. `labelMedium` 和 `labelSmall` 在全局主题中直接绑定了等宽字体 `MonoFont`，导致大量纯中文提示、按钮文字（如 `OutlinedButton` 内文字、`StatusPill`、`FullscreenToggleButton`）渲染为等宽字体风格。
2. `RichCageDetailCard`、`BoardMatrixCell`、`GenotypingGelWorkbenchTab` 内大量使用内联硬编码 `fontSize = 7.sp / 9.sp / 9.5.sp / 10.sp / 10.5.sp / 11.5.sp / 18.sp`，脱离了 `MouseLabTypography` 体系（`7.sp` 泳道标签在手机高分屏上可读性极差）。

### 6.3 圆角、间距与触控尺寸规范 (`Theme.kt` 及各页面实现)

| 规范维度 | `Theme.kt` 定义值 | 各页面实际使用偏差 |
|---|---|---|
| **圆角 (`Shapes`)** | `small = 10.dp`, `medium = 16.dp`, `large = 22.dp`, `extraLarge = 28.dp` | 组件内大量硬编码圆角：`4.dp`, `5.dp`, `6.dp`, `7.dp`, `8.dp`, `10.dp`, `12.dp`, `14.dp`, `16.dp`, `999.dp`（`StatusPill`），缺乏统一层次 |
| **内边距与间距** | 无集中 Spacing 令牌 | 外层容器多用 `12.dp` 或 `16.dp`（全屏切至 `8.dp~10.dp`）；卡片内部多为 `10.dp~14.dp`；控件间距 `4.dp~12.dp` |
| **边框规范** | `SlateBorder` (`#2B394F`) | 几乎所有 `Card`、`Surface`、`OutlinedButton`、`FilterChip` 均使用 `BorderStroke(1.dp, SlateBorder)` 或高亮色 `1.dp` 边框，整体偏“网格线框风” |
| **触控目标尺寸** | Material 要求 `>= 48.dp` | 主按钮多数标注 `heightIn(min = 48.dp)` 或 `50.dp`；但高频次级交互存在低于 `48.dp` 的热区：`CageLeafChip (42.dp)`、`RichCageDetailCard` 内设置按钮 (`26.dp`) 与鼠行换笼圆钮 (`22.dp`)、`GenotypingGelWorkbenchTab` 上方 2 个按钮 (`42.dp`)、`WeanLitterDetailDialog` 加减按钮 (`40.dp`)、列表多选框 `Icon` (`30.dp~32.dp`) |

---

## 7. 现存 UI/UX 结构性问题诊断

| 问题类别 | 问题位置（文件 / 函数） | 具体现象描述 | 对体验与改版的影响 |
|---|---|---|---|
| **1. 顶部壳层垂直空间严重挤压** | `MainActivity.kt` (`MouseLabAppShell`) + 各页面标题栏 | 非全屏状态下，屏幕顶部同时堆叠：① `TopAppBar` (含标题+分区切换+3图标) → ② 全局持久 `AiCommandBar`（即使折叠仍占一整条横幅 + 下边距）→ ③ 页面内自建标题/操作栏 → ④ 页面筛选芯片条；移动竖屏下留给核心列表/画布的有效可视高度经常不足 50% | 用户在各业务页必须频繁滚动或手动点「全屏」才能正常操作，导致每个页面都不得不重复实现 `FullscreenToggleButton` 作为补丁 |
| **2. 三端导航结构割裂且存在死代码** | `MainActivity.kt:236-320, 414-432` | 抽屉有 10 个路由，平板 `NavigationRail` 仅展示 7 个，手机 `NavigationBar` 仅展示 5 个；`INCOMPLETE`（待补全）、`ZONES`（园区屏障）、`AUDIT`（变动审计）在平板侧栏也不可见；`NavigationRail` 中 `if (route == AppRoute.INCOMPLETE)` 的角标逻辑因列表未包含该路由而成为死代码 | 跨设备信息架构不对称；平板宽屏未利用侧边栏直达审计与分区管理；重要待办入口只能靠抽屉或首页跳板寻找 |
| **3. 零 BottomSheet + 弹窗套弹窗严重** | 全局 `Modals.kt`、`CageMapAndBoardScreens.kt`、`LitterAndWeaningScreens.kt`、`GenotypingGeneEditorDialog.kt` | 全应用完全未采用 `ModalBottomSheet`，所有表单与列表选择都做成 `0.94f~0.98f` 全屏感 `Dialog` 或 `AlertDialog`。典型套娃路径：`CageBoardScreen` → `CageDetailDialog` → `LitterQuickManageDialog` → `BatchNumberLitterDialog`（或 `CageTreePickerDialog`），深达 **3~4 层叠窗**；`GeneLibraryTab` → `GeneEditorDialog`（7 个滚动 Tab）→ `CopyProgramFromGeneDialog` | 模态上下文过重，无法使用系统手势/轻量抽屉顺滑完成表单编辑；退出任意一层都可能打断连续实验记录流 |
| **4. 基因鉴定模块层级过深与切换成本高** | `GenotypingScreen.kt` + `GenotypingGeneEditorDialog.kt` + `GenotypingGelWorkbenchTab.kt` | 外层已经位于 `Scaffold + AiCommandBar` 内，进入基因鉴定后再叠：`PrimaryScrollableTabRow` (6 Tab) → 批次横向芯片栏 → 任务横向芯片栏 → 左右/上下分栏；胶图判读页上方同时有「图缩放/重置」+「叠加层对齐双 Slider + 预设 Chip + 更换/保存/删除」+「手动泳道映射卡片(4~5步)」+「模式 A/B 切换与逐样本判读卡」，手机端需在 `LazyColumn` 内上下长距离滚动才能核对泳道图与底部样本卡 | 实验室拿平板/手机对照电泳胶图判读时，泳道图滑出屏幕后无法对照点选；`GeneEditorDialog` 在弹窗内塞了 7 个 Tab（部分 Tab 内部再套双体系切换 Chip），认知与导航负担极高 |
| **5. 笼位管理看板密度失衡与手势/触控冲突** | `CageMapAndBoardScreens.kt` (`CageBoardScreen`) + `CommonComponents.kt` (`RichCageDetailCard`) | ① 顶部同时有「标题+4按钮」+「长横向混合滚动栏（房间 Chip + 架号 Chip + 改架号 + 新架 + 归档 + 恢复默认）」+「`PhotoZoomToolbar`（4 按钮）」三层工具栏；② `PhotoZoomViewport` 单指平移/双指缩放与卡片内长按拖拽换位耦合，需依赖「拖动开关」切换状态；③ `RichCageDetailCard` 固定宽 `344.dp`、内部充斥 `9.5sp~12sp` 文字及 `22dp~26dp` 极小点击图标，且头部和底部同时出现「笼位设置」入口（重复入口） | 手机窄屏下需要大幅缩小画布才看清全架，缩小后字号过小、小图标极易误触；拖动换位与普通浏览心智模型冲突 |
| **6. 视觉层级扁平与色彩对比/标签过载** | 全应用页面（尤以 `Genotyping*`、`CageBoardScreen`、`MouseDashboardScreen` 为甚） | 几乎所有容器采用相同的 `SlateSurfaceContainer + 1dp SlateBorder`，且大量页面高频堆砌 `StatusPill` 与 `FilterChip`（单行/单卡片常同时出现 4~6 个带边框的彩色药丸），加上 `labelSmall/Medium` 全量使用 `MonoFont`，导致主信息（如小鼠剪趾号/核心状态）与次要元信息视觉权重接近 | 页面视觉噪音高，扫视关键异常（如重号、冲突、超载、待离乳）不够突出 |
| **7. 表单校验与多页重复入口** | `NewMouseDialog` / `BatchClippingTab` / `PcrTasksTab` / `ZoneManagerScreen` | 多个页面同时混杂着类似但略有不同的筛选条或建档入口（如 `NewMouseDialog` 内的「新窝登记/连号批录」与 `LitterManagerScreen`/`IncompleteMiceScreen`；`BatchSheetImportTab` 被藏在「鉴定历史 → 文本结果导入」弹窗内）；部分列表弹窗（如 `BatchClippingTab` 追加弹窗）硬编码 `take(40)` 截断且无搜索框 | 候选小鼠超过 40 只时无法选中后续小鼠；功能入口分散在全局顶栏、工作台和深层弹窗中 |

---

## 8. 最适合优先改版的 3 个页面及原因（Figma 设计优先级推荐）

### 优先级 1：基因鉴定流程工作台（`GenotypingScreen` 及其 6 个子页面 + `GeneEditorDialog`）
- **对应文件**：`GenotypingScreen.kt`、`GenotypingLibraryAndBatchTabs.kt`、`GenotypingGeneEditorDialog.kt`、`GenotypingClippingAndPcrTabs.kt`、`GenotypingGelWorkbenchTab.kt`、`GenotypingConfirmationAndHistoryTabs.kt`
- **优先改版原因**：
  1. **业务链路最长且当前层级最复杂**：承担从基因库配置、亲本推断建批、剪尾清单、PCR 配液计算、胶图泳道映射/判读到历史确认回库的 6 步核心闭环，当前在壳层下嵌套了「6 个顶部 Tab + 批次芯片条 + 任务芯片条」，而核心编辑能力又被塞进一个 7-Tab 巨型弹窗（`GeneEditorDialog`）中。
  2. **胶图判读体验受限于布局分割**：`GelInterpretationWorkbenchTab` 在移动端（`< 760dp`）将 270dp 胶图区与泳道配置卡、判读录入区垂直串联，导致看胶图时无法同时操作下方样本卡；同时叠加层（7sp~9sp）与微调 Slider、预设芯片混排，极需在 Figma 中重构为「顶部固定/吸顶胶图视口 + 底部可滑抽屉或紧凑步进判读区」。
  3. **组件标准化收益最大**：合并/简化 `GeneEditorDialog` 为独立二级页面或分步向导，统一 PCR 程序表、试剂配液表与状态反馈的排版规范后，可显著降低实验室日常录入失误率。

### 优先级 2：笼位管理看板（`CageBoardScreen` + `RichCageDetailCard` + `CageDetailDialog`）
- **对应文件**：`CageMapAndBoardScreens.kt`、`CommonComponents.kt` (`RichCageDetailCard`)
- **优先改版原因**：
  1. **使用频率最高但信息与控件最拥挤**：动物房日常查笼、增减鼠、调笼、管幼鼠均在此页完成，但当前顶部集成了 3 层工具栏（页头 4 按钮 + 房间/架号/管理动作混排滚动条 + 缩放工具条），画布内卡片固定 `344dp` 且单卡内信息高度密集（鼠行、重号标、日龄、基因型、未编号窝、历史清空窝、重复的设置按钮）。
  2. **移动端与平板端交互鸿沟明显**：`PhotoZoomViewport` 手势缩放与长按拖动换位存在手势冲突风险；笼卡内部触控目标（22dp 换笼钮、26dp 设置钮）未满足 48dp 无障碍规范。
  3. **多级弹窗套娃集中地**：点击笼位或未编号窝后会在 `CageDetailDialog` 上继续叠出 2~3 层弹窗。在 Figma 中将其重构为「双端自适应布局（平板主从分栏 / 手机缩略总览+BottomSheet 笼位抽屉）」，能立竿见影提升现场单手操作效率。

### 优先级 3：主壳层与科研工作台（`MouseLabAppShell` + `OverviewScreen`）
- **对应文件**：`MainActivity.kt`、`OverviewAndIncompleteScreens.kt`
- **优先改版原因**：
  1. **决定全应用视觉基调与可用垂直空间**：当前全局 `TopAppBar` + 常驻 `AiCommandBar` 消耗了全站每个页面的首屏顶部空间，使所有业务页面（尤其是 `MouseDashboardScreen`、`CageBoardScreen`、`GenotypingScreen`）都被迫加装「全屏按钮」逃逸壳层。改版将 AI 指令条重设计为悬浮胶囊/按需唤醒底部抽屉（BottomSheet），能直接为全应用 10 个页面释放 15%~25% 的黄金视口。
  2. **统一全站导航心智模型**：解决 Drawer（10项）、`NavigationRail`（7项，含 `INCOMPLETE` 死代码徽章）、`NavigationBar`（5项）之间的路由割裂问题，并为 `OverviewScreen` 重新划分清晰的视觉层级（将当前堆叠的 Hero Banner + 待办芯片 + KPI 卡 + 直达功能卡 + 分区统计 + AI 快捷语整合为更有主次节奏的控制台）。
  3. **建立 Figma 设计规范母版**：作为第一视觉入口，在此页面重新定义深色（及可选浅色）Surface 层级、禁用全局等宽字体滥用、收敛 `1dp` 边框与药丸标签用量，可直接作为后续所有二级页面与弹窗（统一改造 `ModalBottomSheet`）的 Design System 基准。
