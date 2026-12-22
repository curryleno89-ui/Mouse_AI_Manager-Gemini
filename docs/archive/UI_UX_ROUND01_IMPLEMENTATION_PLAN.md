# MouseLab UI/UX 第一轮改版实施计划（Round 01）

> **设计基线**：Figma 文件《MouseLab — Round 01》（`oAMSYqo5IpebIKrvM0TDSa`，`Page 00` ~ `Page 05`）  
> **实施范围**：Design System 令牌统一、App Shell 三端自适应导航与 AI 助手重构、`OverviewScreen`（科研工作台首页）三端响应式改版。  
> **原则声明**：本次仅做 UI/UX 层面重构与视觉升级，**不修改 Room 数据库结构、Entity/DAO、Repository 持久化逻辑与既有业务规则**；保留全部 10 个 `AppRoute` 与现有业务页面功能。

---

## 一、已确认的核心产品与交互规格

### 1. 首页「需要处理」待办数据来源与跳转规则

| 待办项 | 真实数据来源（禁止占位数据） | 点击跳转逻辑 |
|---|---|---|
| **待离乳** | `colony.litters` 中未完成/未终止、存活数 `> 0` 且日龄 `>= 18` 天（与现 `OverviewScreen` 一致） | `AppRoute.WEANING`（断奶助手） |
| **待剪尾** | **新旧兼容 + 去重口径**：<br>1. **优先读取新版 `genotypingSamples`**：仅统计所属批次 `GenotypingBatch` 未确认归档/未取消（`status != GenotypingStatuses.BATCH_CONFIRMED && !status.contains("取消")`）、且在养小鼠未死亡，且 `clipStatus == GenotypingStatuses.CLIP_UNCLIPPED`（`"未剪尾"`）的样本；同一小鼠在同一批次内或新旧记录间按 `(batchId, mouseId)` / `mouseId` 去重，不重复计数。<br>2. **旧表 `genotypeTests` 仅作补充**：仅当 `phase == "sampling_registered"` 且该 `mouseId` 尚未被 `genotypingSamples` 覆盖（既无未剪尾也无已归档/已采样新版记录）时才计入，避免同一小鼠重复统计。 | `AppRoute.GENOTYPING`（基因鉴定） |
| **档案待补全** | `MouseIncompleteHelper.getStats(colony.mice).totalIncomplete` | `AppRoute.INCOMPLETE`（待补全档案） |
| **异常与冲突** | 使用可扩展结构 `LabAnomalyItem(type, source, count, detailSummary, targetRoute)` 分类汇总：<br>1. **基因型冲突** (`source = "基因鉴定"`, `targetRoute = GENOTYPING`)：`colony.genotypeTests.count { it.comparisonStatus == "conflict" }` + 未接受覆写的 `colony.genotypeConfirmations.count { it.hasConflict && !it.conflictAccepted }`（按 `mouseId` 避免同只重叠）。<br>2. **每周换笼异常** (`source = "换笼周单"`, `targetRoute = CAGE_CHANGE`)：`colony.cageChangeSheets.flatMap { it.records }.count { it.confirm.contains("异常") }`。<br>3. **在养剪趾重号** (`source = "群体档案"`, `targetRoute = DASHBOARD`)：基于 `computeDuplicateToeKeys(colony.mice, aliveOnly = true)` 不仅统计重号小鼠/组数，同时提取**具体重复的 `toeId` 编号列表**（如 `0542 (2只)、0618 (2只)`）用于异常分类清单展示与定位。<br>（预留新增其他 `AnomalyType` 的枚举/列表扩展接口） | **按实际异常类型精确跳转**（不强制全部跳 `GENOTYPING`）：<br>- 仅存在单一异常类型时：直接跳转对应 `targetRoute`（`GENOTYPING` / `CAGE_CHANGE` / `DASHBOARD`）。<br>- 存在多种异常类型（或点击需要逐项查看明细）时：弹出异常分类 `ModalBottomSheet`，逐行展示异常类型、来源、数量、具体定位信息（如重号 `toeId` 明细）与目标路由跳转。 |
| **「查看全部」按钮** | — | 打开待办与异常分类汇总 `ModalBottomSheet`，可一键查看并跳转到对应模块（`WEANING`/`GENOTYPING`/`INCOMPLETE`/`CAGE_CHANGE`/`DASHBOARD`） |

### 2. 「常用功能」与「查看全部」

- 首页「常用功能」卡片保留 4 个核心高频入口，全部保留原真实业务导航：
  1. **笼位管理** → `AppRoute.BOARD`
  2. **基因鉴定** → `AppRoute.GENOTYPING`
  3. **窝号管理** → `AppRoute.LITTERS`
  4. **每周换笼** → `AppRoute.CAGE_CHANGE`
- 点击「常用功能」区块右上角 **「查看全部」**：**直接打开全局 `More Panel`（`ModalBottomSheet`）**，展示完整分组后的 10 个 `AppRoute` 模块入口，不额外创建重复导航页面。

### 3. 「分区概况」统计与真实容量口径

基于 `selectedGlobalZone` 作用域实时计算，**严禁伪造容量或虚假使用率**：

- **范围切换**：
  - 当选择**具体分区**（如 `"104副楼二楼鼠房"`）时：仅统计 `zone == selectedZone` 的 `colony.racks`、`colony.cages` 与在养 `colony.mice`。
  - 当选择 **「全部分区」** 时：汇总全部有效分区下的 `racks`、`cages` 与在养 `mice`。
- **真实指标计算**：
  - **笼架数量**：`scopedRacks.size`
  - **小鼠数量**：`scopedAliveMice.size`
  - **笼位使用量**：`usedCages = scopedCages.size`
  - **容量完整性校验**：
    - 当且仅当 `scopedRacks.isNotEmpty()`、所有 `scopedRacks` 的 `capacity > 0`，且所有 `scopedCages` 均归属于已配置正数容量的笼架（`scopedRacks.any { it.code == cage.rackCode && it.zone == cage.zone && it.capacity > 0 }`）时，视为**容量数据完整**：
      - 计算 `totalCapacity = scopedRacks.sumOf { it.capacity }`
      - 展示 `"$usedCages / $totalCapacity"` 与真实进度条 `(usedCages.toFloat() / totalCapacity).coerceIn(0f, 1f)`。
    - 若存在**无笼架、部分笼架 `capacity <= 0`、或存在未归入已配容量笼架的笼位**：
      - **不把当前笼位数伪装成容量，不计算虚假的总体使用率百分比**。
      - 笼位使用量展示为 `"$usedCages 笼"` + 明确提示文案（例如 `"容量数据不完整（含未配容量笼架或未归架笼位），暂不计算总体使用率"`），进度条以中性未量化轨道或隐藏处理，引导点击「进入分区管理」前往 `AppRoute.ZONES` 完善配置。

### 4. 三端响应式断点与全局 AI 交互架构

#### 4.1 响应式断点（统一基于 `BoxWithConstraints` 的 `maxWidth`）
- **统一路由配置（Single Source of Truth）**：
  - 手机、平板、桌面三端导航共享同一套 `AppRoute` 枚举与分组配置（`工作台`、`小鼠管理`、`繁育管理`、`实验与系统`，共 10 个业务路由）。
  - 保留全部 10 个原有业务页面与路由；手机端底部「更多」仅用于拉起分组导航 `ModalBottomSheet`，**不新增第 11 个业务页面或 `AppRoute`**。

- **Compact（`< 600.dp`，手机端）**：
  - 顶部：`Mobile Top App Bar`（`56.dp` 高，品牌标识 `MouseLab` + 分区切换胶囊 + 新建/数据中心/设置图标按钮，移除左上角汉堡抽屉按钮）。
  - 底部：`Bottom Navigation` 5 个入口：`首页` (`OVERVIEW`)、`小鼠` (`DASHBOARD`)、`笼位` (`BOARD`)、`鉴定` (`GENOTYPING`)、`更多`（打开分组 `More Panel` `ModalBottomSheet`，完整覆盖全部 10 个页面）。
  - 首页正文：单列纵向滚动（`16.dp` 水平内边距），`KPI` 2×2、`常用功能` 2×2、底部内嵌 `AI 科研助手` 入口卡。
- **Medium（`600.dp..1199.dp`，平板端）**：
  - 顶部：`Wide Top App Bar`（`64.dp` 高，右侧「新建」升级为 Tonal 胶囊按钮）。
  - 左侧：`NavigationRail`（`120.dp` 宽，分组展示**全部 10 个 `AppRoute`**，修复原 `INCOMPLETE` 徽章死代码）。
  - 首页正文：页头下分双列（左：`需要处理` + `常用功能` 2×2；右：`群体概览` 2×2 + `分区概况`），底部全宽 `AI 科研助手` 入口卡。
- **Expanded（`>= 1200.dp`，桌面/大平板横屏）**：
  - 顶部：`Wide Top App Bar`（`64.dp` 高）。
  - 左侧：常驻可折叠 `NavigationDrawer`（展开 `248.dp` 分组列表 / 收窄 `80.dp` 图标+分隔线，顶部/尾部提供展开收起切换按钮，完整展示全部 10 个 `AppRoute`）。
  - 首页正文：内容区限宽居中，双列布局（左：`需要处理` + `常用功能` **1×4 单行横排**；右：`群体概览` 2×2 + `分区概况` + `AI 科研助手` 入口卡）。

#### 4.2 AI 科研助手与执行反馈
- **移除全局顶部持久占屏的 `AiCommandBar` 折叠栏**（仅在全屏模式下隐藏壳层），为所有业务页面释放顶部可视空间。
- **唤起方式**：
  - 首页：通过内嵌的 `AI 科研助手` Prompt 入口卡点击打开面板。
  - 子页面（`INCOMPLETE` / `DASHBOARD` / `BOARD` / `LITTERS` / `WEANING` / `GENOTYPING` / `CAGE_CHANGE` / `ZONES` / `AUDIT`）：右下角悬浮胶囊入口 `AI Assistant Launcher`（`113×48.dp`，避免遮挡底部导航栏）。
- **AI 助手面板 (`AI Assistant Panel`)**：
  - `Compact` 断点使用 `ModalBottomSheet`；`Medium` / `Expanded` 使用右侧浮动/侧边面板（宽 `400.dp`）。
  - 面板内部完整接入既有 `viewModel.parseCommand`（Gemini AI + 本地 22 类规则引擎错误降级）、`AiUiState.Loading`/`Streaming`/`Error`、示例提示点击回填、`AI_INSTRUCTION_TEMPLATES`（指令模板库）及 `ConfirmationReviewDialog`（二次确认与重号消歧弹窗），确保 AI 全链路 100% 保留。
- **反馈机制**：
  - 简短成功或失败提示（如 `bannerNotice`、简单操作提示）迁移至 `Scaffold` 的 `SnackbarHost`（`Snackbar` 展示，保持现有提示信息完整）。
  - 详细执行结果（多条写入明细）继续保留 `ExecutionSuccessCard` 展示与关闭交互。

---

## 二、分阶段实施计划与验证方案

每个阶段独立完成后，执行：
1. `./gradlew compileDebugKotlin` / `compile_applet` 编译校验；
2. `./gradlew :app:testDebugUnitTest`（含 `StartupTabletTest`、`DualIdSystemTest`、`GenotypingModuleTest` 及新增 UI/统计单元测试）；
3. `git status` 与 `git diff` 逐行核对，确保无无关改动、无逻辑破坏。

### Phase 1：Design System 令牌与主题基础设施统一
- **目标**：在不破坏现有业务页面引用的前提下，建立与 Figma `Page 00` 对齐的色彩、字体、形状、间距令牌与基础组件。
- **具体内容**：
  1. 更新 `Color.kt`：补充/对齐 Figma 令牌（`SurfaceElevated #202B42`、`AccentPrimary #818CF8`、`AccentContainer #2B3163`、`OnAccent #0B1020`、`SuccessContainer #0E2F2B`、`WarningContainer #33270F`、`DangerContainer #3A1A2A`、`BorderSubtle #29364D`），保留旧常量兼容引用（如 `IndigoPrimary`、`SlateBorder` 等避免破坏未改版页面）。
  2. 更新 `Type.kt`：解除 `labelMedium`/`labelSmall` 对 `MonoFont` 的全局绑定，按 Figma 字号/行高/字重阶梯重构 `MouseLabTypography`，新增专用 `MonoIdTextStyle` 供编号显示。
  3. 更新 `Theme.kt`：新增 `MouseLabSpacing`（`4/8/12/16/20/24/32/40 dp`），更新 `MouseLabShapes`（`8/12/16/20/28 dp`）与 `MouseLabDarkColors`。
  4. 在独立新建的设计系统组件文件（如 `ui/components/DesignSystemComponents.kt`）中抽离 Figma 通用组件：`MouseLabSurfaceCard`、`MouseLabStatusChip`、`MouseLabPrimaryButton` / `TonalButton` / `TextButton`，同时**保留** `CommonComponents.kt` 中仍被其他 9 个页面使用的 `StatusPill`、`GenderBadge`、`MouseStatusBadge`、`MetricCard`、`RichCageDetailCard` 等组件。
- **验证**：编译 + 全量单元测试 + `git diff`。

### Phase 2：App Shell 全局壳层、三端导航与 AI 助手重构
- **目标**：实现 `Page 01` 的 TopAppBar、三端自适应导航（`<600dp` BottomNav+MoreSheet、`600–1199dp` 10项分组 Rail、`>=1200dp` 可折叠 Drawer）、Zone 选择菜单与悬浮/面板式 AI 助手。
- **具体内容**：
  1. 抽取导航分组配置（4 组 10 项 `AppRoute`），保证 `More Panel`、`NavigationRail`、`NavigationDrawer` 共享同一套路由元数据与待补全徽章逻辑。
  2. 重构 `MainActivity.kt` 中 `MouseLabAppShell`：
     - 引入 `WindowWidthClass`（`Compact < 600.dp` / `Medium 600..1199.dp` / `Expanded >= 1200.dp`）。
     - 升级 `TopAppBar`（Mobile `56.dp` 无汉堡按钮 + Wide `64.dp` Tonal 新建按钮）及 `ZoneMenuDialog/Sheet`（`#202B42` 卡片式分区选择菜单，保留「全部分区」与动态 `colony.zones`）。
     - 实现 Mobile `BottomNavigation`（含「更多」）+ `MorePanelBottomSheet`；Tablet `NavigationRail`（10 项分组）；Desktop 常驻可折叠 `NavigationDrawer`（`248.dp` ↔ `80.dp`）。
     - 移除顶部常驻 `AiCommandBar`，改为子页面右下角 `AiAssistantLauncher` + 自适应 `AiAssistantPanel`（手机 `ModalBottomSheet` / 平板桌面侧边浮层面板），复用全部 `MainViewModel` AI 解析与确认流。
     - 接入 `SnackbarHostState` 处理 `bannerNotice` 简短反馈，保留 `ExecutionSuccessCard` 详细结果卡（不丢失 `BackHandler` 与既有 `testTag` 兼容性）。
- **验证**：编译 + `StartupTabletTest`（横竖屏/v4→v5 迁移）+ `git diff`。

### Phase 3：科研工作台首页（`OverviewScreen`）三端响应式重构
- **目标**：按 Figma `Page 02 / 03 / 04` 与修订要求落地真实数据驱动的首页。
- **具体内容**：
  1. 新增领域统计纯函数 helper（便于单元测试）：
     - `computeZoneOverviewSummary(colony, selectedZone)`：严格区分「具体分区」与「全部分区」，并校验笼架与笼位容量完整性（缺容量时不计算虚假使用率）。
     - `computeHomeTodoSummary(colony)`：分别计算待离乳、待剪尾、档案待补全及分类异常清单（基因型冲突 / 换笼异常 / 剪趾重号）。
  2. 重构 `OverviewScreen`（`OverviewAndIncompleteScreens.kt`）：
     - 轻量化页头（「科研工作台」+「实验动物群体 · 工作状态概览」）。
     - `需要处理` 分组容器 + 4 个 `TodoItem`（精确业务跳转 + 多类异常分类 Sheet）。
     - `群体概览` 2×2 `KpiCard`（真实 `ColonyStats` 数据 + 原路由跳转）。
     - `常用功能` 4 个 `QuickActionCard`（Compact/Medium 2×2，Expanded 1×4，「查看全部」触发全局 `More Panel`）。
     - `分区概况` `ZoneSummaryCard`（真实数据与容量完整性校验 + 「进入分区管理」跳 `AppRoute.ZONES`）。
     - `AI 科研助手` Prompt 入口卡（点击直接唤起全局 `AiAssistantPanel`）。
  3. 保留 `OverviewAndIncompleteScreens.kt` 下半部分的 `IncompleteMiceScreen` 完整功能与交互不变。
- **验证**：编译 + 新增首页统计/容量完整性/异常分类单元测试 + 全量 Robolectric 测试 + `git diff`。

### Phase 4：全面回归测试与 Figma 视觉验收
- **目标**：在原有 `StartupTabletTest`、`DualIdSystemTest`、`GenotypingModuleTest` 基础上，补齐 6 个专项回归测试类并完成三端视觉与功能验收。
- **专项回归测试清单**：
  1. `OverviewTodoTest`：验证待离乳、待剪尾（新旧数据源兼容、去重、排除已归档/取消批次）、待补全统计准确性。
  2. `OverviewExceptionTest`：验证基因型冲突、换笼异常、在养剪趾重号（含具体重复 `toeId` 列表）提取与按类型/分类 Sheet 跳转。
  3. `OverviewZoneTest`：验证「全部分区」汇总与单分区切换时的笼架数、笼位数、小鼠数计算。
  4. `OverviewCapacityTest`：验证容量完整时计算真实使用率，部分笼架无容量/未归架时不计算虚假使用率且不伪装容量。
  5. `NavigationRouteTest`：验证三端断点（`<600` / `600–1199` / `>=1200 dp`）均共享同一 10 个 `AppRoute` 入口且手机「更多」不新增业务路由。
  6. `AiAssistantRegressionTest`：验证入口与面板仅改变 UI 表现，Gemini/本地规则引擎切换、模板回填、`ConfirmationReviewDialog` 及执行链路完整有效。
- **验证**：编译 + 全量单元测试 + 差异基线核查。

---

## 三、预计新增与修改文件清单

| 操作类型 | 文件路径 | 修改 / 新增内容说明 |
|---|---|---|
| **修改** | `app/src/main/java/com/example/ui/theme/Color.kt` | 对齐 Figma 16 个色彩令牌，补充 `SurfaceElevated`、`AccentPrimary`、`AccentContainer`、`OnAccent`、语义 container 色与 `BorderSubtle`，保留既有颜色常量兼容未改版页面 |
| **修改** | `app/src/main/java/com/example/ui/theme/Type.kt` | 解除 `labelMedium`/`labelSmall` 强制 `MonoFont`，对齐 Figma 10 级排版阶梯并新增 `MonoIdTextStyle` |
| **修改** | `app/src/main/java/com/example/ui/theme/Theme.kt` | 对齐 `MouseLabDarkColors`、`MouseLabShapes`，新增 `MouseLabSpacing` 间距令牌 |
| **新增** | `app/src/main/java/com/example/ui/components/DesignSystemComponents.kt` | 封装 Figma `Page 00` 公共组件：`MouseLabSurfaceCard`、`MouseLabStatusChip`、`MouseLabPrimaryButton` / `TonalButton` / `TextButton`、`KpiCard`、`TodoItemRow`、`QuickActionCard`、`SectionHeaderRow`、`ZoneSummaryCard` |
| **新增** | `app/src/main/java/com/example/ui/components/AppShellComponents.kt` | 拆分壳层 UI 组件：`AdaptiveTopAppBar`、`ZoneSelectorMenu`、`MoreRoutesBottomSheet`、`GroupedNavigationRail`、`CollapsibleNavigationDrawer`、`AiAssistantLauncher`、`AiAssistantPanel`（控制文件规模，共享统一 `AppRoute` 配置） |
| **修改** | `app/src/main/java/com/example/ui/components/CommonComponents.kt` | 仅做最小必要适配，保留仍被其他页面调用的 `StatusPill`、`MetricCard`、`RichCageDetailCard` 等组件与 AI 确认弹窗 |
| **修改** | `app/src/main/java/com/example/MainActivity.kt` | 接入三端断点（`<600 / 600–1199 / >=1200 dp`）、新壳层导航、`SnackbarHost`、`MorePanel` 开关与 `AiAssistantPanel` 状态协调，保留全部 10 个路由及现有弹窗 |
| **新增** | `app/src/main/java/com/example/data/OverviewSummaryHelper.kt` | 纯函数实现：`computeZoneOverviewSummary`、`computeHomeTodoSummary`（含待剪尾新旧去重兼容与带具体重号 `toeId` 的异常定位模型） |
| **修改** | `app/src/main/java/com/example/ui/screens/OverviewAndIncompleteScreens.kt` | 按 Figma `Page 02/03/04` 重构 `OverviewScreen` 与三端响应式布局、待办精确跳转与异常分类 Sheet、分区概况真实容量显示；保留 `IncompleteMiceScreen` 不变 |
| **新增** | `app/src/test/java/com/example/OverviewTodoTest.kt` 等 6 个回归测试文件 | 覆盖 `OverviewTodoTest`、`OverviewExceptionTest`、`OverviewZoneTest`、`OverviewCapacityTest`、`NavigationRouteTest`、`AiAssistantRegressionTest` |

> **说明**：本次改版**不涉及** `MouseLabDatabase.kt`、`RoomPersistence.kt`、`GenotypingPersistence.kt`、`ColonyRepository.kt`、`AndroidManifest.xml`、`build.gradle.kts` 等数据库、持久化及构建配置文件的修改。
