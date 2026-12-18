# MouseLab 全应用 UI 设计与实现只读审查报告

> **审查基线**：MouseLab Round 01 已恢复基线（Room 数据库 v5，Kotlin + Jetpack Compose + Material 3）
> **对照 Figma 文件**：`MouseLab — Round 01`（File ID: `oAMSYqo5IpebIKrvM0TDSa`，Canvas `0:1`，2026-12-15）
> **审查性质**：纯只读现状盘点（未修改任何 Kotlin、XML、Gradle、数据库迁移或 Figma 文件）

---

## 一、项目当前 UI 总体情况

MouseLab 目前已完成 **Round 01** 的设计系统建设、全局跨设备导航壳层（App Shell）以及首页概览大盘（Overview Dashboard）改造，并通过全量编译与 51 项本地单元测试。整体呈现为**深色实验室控制面板风格（Dark-only Material 3）**：

1. **已完成 Round 01 对齐的部分**：
   - `ui/theme/` 建立了围绕深海石板色阶（`#090E1A` 至 `#202B42`）、靛蓝主色（`#818CF8`）及三套捆绑字体（Space Grotesk / Plus Jakarta Sans / JetBrains Mono）的设计令牌。
   - `AppShell`（`MouseLabAppShell`）与 `AppRoute.OVERVIEW`（`OverviewScreen`）在手机（Compact `< 600dp`）、平板（Medium `600–1199dp`）、桌面（Expanded `>= 1200dp`）三端均与 Figma Round 01 保持高一致性。
2. **尚未进入 UI/UX 精细改版的部分（Round 02 及后续范围）**：
   - 其余 **9 个核心业务路由**（小鼠群体大盘、笼位看板、未完成小鼠、繁育窝管、基因鉴定 6 个子标签、每周换笼表、分区管理、事件审计）及全部全局业务弹窗仍沿用 Round 01 之前的紧凑/高密度原生 Compose 形态。
   - 这些页面普遍存在：Figma 仅有占位框而无正式设计稿、顶部标题/常驻工具栏占比过大、平板与桌面端未做多栏自适应、弹窗在宽屏全宽拉伸、局部 `< 48.dp` 触控热区、硬编码样式与色值绕过 `MaterialTheme.colorScheme` 等问题。
3. **数据层已存在但 UI 尚未接通的功能**：
   - `TissueSampling`（组织取样）在领域模型、Room 表、Repository、AI Action 中完整存在，但无任何 UI 界面。
   - `SystemSettings` 仅在设置弹窗中只读展示，无配置保存表单。

---

## 二、Figma 现有设计系统完整盘点

来源：`MouseLab — Round 01`（`oAMSYqo5IpebIKrvM0TDSa`）`2:58 Page 00 — Design System`（画布尺寸 `3700 × 3400`）及文档节点 `2:1560 Design tokens documentation`（`620 × 1838`）。注：Figma Variables REST API 返回 `403 Forbidden`（受方案权限限制），当前颜色与排版令牌以样式及节点 `2:1560` 文档规范承载。

### 2.1 色彩与语义色令牌

| 令牌名称（Figma `2:1560`） | Hex 色值 | Compose `Color.kt` / `Theme.kt` 映射 | 用途说明 |
| :--- | :--- | :--- | :--- |
| `bg/app` | `#090E1A` | `SlateBg` -> `background` | 应用最底层背景 |
| `surface/primary` | `#0F172A` | `SlateSurface` -> `surface` | 顶栏、底栏、侧栏、弹层主容器 |
| `surface/secondary` | `#162033` | `SlateSurfaceContainer` -> `surfaceContainer` | 常规卡片、列表容器 |
| `surface/elevated` | `#202B42` | `SurfaceElevated` (`SlateSurfaceVariant`) -> `surfaceVariant` | 悬浮卡片、高亮模块、弹窗底色 |
| `border/subtle` | `#29364D` | `BorderSubtle` (`SlateBorder`) -> `outline` / `outlineVariant` | 卡片描边、分割线 |
| `accent/primary` | `#818CF8` | `AccentPrimary` -> `primary` | 主操作、选中激活态、AI 重点 |
| `accent/container` | `#2B3163` | `AccentContainer` -> `primaryContainer` | 选中胶囊背景、主色浅容器 |
| `on-accent` | `#0B1020` | `OnAccent` -> `onPrimary` | 主色按钮/徽章前景色 |
| `status/success` | `#10B981` | `StatusSuccess` (`EmeraldAccent`) | 正常/通过/达标/在养 |
| `success/container` | `#0E2F2B` | `SuccessContainer` | 成功态胶囊底色 |
| `status/warning` | `#F59E0B` | `StatusWarning` (`AmberAccent`) | 预警/待处理/高占用/待定 |
| `warning/container` | `#33270F` | `WarningContainer` | 警告态胶囊底色 |
| `status/danger` | `#F43F5E` | `StatusDanger` (`RoseError`) -> `error` | 异常/冲突/超载/删除 |
| `danger/container` | `#3A1A2A` | `DangerContainer` -> `errorContainer` | 危险态胶囊底色 |
| `text/primary` | `#F8FAFC` | `TextPrimary` -> `onBackground` / `onSurface` | 主文本、标题 |
| `text/secondary` | `#94A3B8` | `TextSecondary` -> `onSurfaceVariant` | 辅助文案、元信息 |

**代码侧独有但未纳入 Figma Design Tokens 文档的颜色**（`Color.kt:23-39`）：
- 业务性别/标签色：`FemalePink (#EC4899)`、`MaleBlue (#38BDF8)`、`VioletAccent (#A855F7)`、`TextMuted (#64748B)`。
- 遗留主色：`IndigoPrimary (#6366F1)`、`IndigoLight (#A5B4FC)`（旧页面仍大量直接引用）。

### 2.2 字体、字号与字重（10 个 Figma Text Styles：`2:48`–`2:57`）

- **Figma 文档 `2:1560` 声明字体**：`Noto Sans SC`（正文与标题）+ `DM Mono`（数字/等宽编号）。
- **Android 实际捆绑字体**（`Type.kt:12-23`）：`space_grotesk.ttf`（Display/Headline）、`plus_jakarta_sans.ttf`（Title/Body/Label）、`jetbrains_mono.ttf`（`MonoIdTextStyle` 14sp、局部等宽编号）。
- **核心排版规范**：
  - `Display Large`（32sp Bold）：首页 KPI 巨字数字（Compose `DisplayNumberTextStyle`）。
  - `Headline Medium`（22sp SemiBold）：页面大标题/问候头（Compose `headlineMedium`）。
  - `Title Large / Medium / Small`（18sp / 16sp / 14sp）：卡片与区块标题。
  - `Body Medium / Small`（14sp / 12sp）：正文与列表副标题。
  - `Label Large / Medium / Small`（14sp / 12sp / 11sp）：按钮、Chip、导航标签（Round 01 已将 `labelSmall/Medium` 从早期的等宽体修正为可读的 `PlusJakartaSansFont`）。

### 2.3 间距、圆角、边框与阴影

- **间距体系（Spacing）**：核心采用 `4dp / 8dp / 12dp / 16dp / 20dp / 24dp`；卡片内边距常规 `16.dp`（高密度列表偶用 `12.dp`）；区块间距 `16.dp`（桌面 `20.dp`）。
- **圆角体系（Radius / `Shapes.kt` / `Theme.kt`）**：
  - `extraSmall = 6.dp`（微小徽章）、`small = 10.dp`（Chip、输入槽位）、`medium = 16.dp`（标准卡片）、`large = 20.dp`（大容器/Sheet）、`extraLarge = 24.dp`（底部 Sheet 顶部圆角）。
- **边框与阴影**：以 `1.dp` `border/subtle (#29364D)` 扁平描边为主，极少依赖重阴影（仅 `FloatingPhotoZoomOverlay` 使用 `shadowElevation = 4.dp`，`Surface` 弹层使用轻度 tonal/shadow 分层）。

### 2.4 组件集（16 `COMPONENT_SET`）与独立组件（5 `COMPONENT`）及图标库（26 图标）

- **图标库**：`2:64 Icon library`（`620 × 92`，包含 26 个线性/圆角矢量图标：Home、Mice、Grid/Cage、DNA/Genotyping、Clock/Todo、Breeding/Litter、Weaning、CageChange、Zone、Audit、Sparkles/AI、Search、Plus、Chevron 等）。
- **16 个 ComponentSet（共 104 个变体组件定义）**：
  1. `Button` (`2:222`, 12 variants: Filled / Tonal / Text × 状态)
  2. `Icon Button` (`2:244`, 4 variants)
  3. `Status Chip` (`2:266`, 5 variants: Neutral / Accent / Success / Warning / Danger)
  4. `KPI Card` (`2:286`, 3 variants)
  5. `Todo Item` (`2:396`, 8 variants)
  6. `Quick Action Card` (`2:430`, 4 variants)
  7. `Nav Item` (`2:483`, 5 variants — 手机底栏项)
  8. `Rail Item` (`2:520`, 5 variants — 平板 Rail 项)
  9. `Drawer Item` (`2:566`, 8 variants — 桌面 Drawer 展开/收起项)
  10. `More Item` (`2:592`, 3 variants — 手机「更多」面板项)
  11. `Top App Bar` (`2:667`, 2 variants: Mobile 393 / Wide 1024)
  12. `Bottom Navigation` (`2:969`, 5 variants: 5 个 Tab 选中态)
  13. `Navigation Drawer` (`2:1438`, 2 variants: Expanded 248dp / Collapsed 80dp)
  14. `AI Assistant Launcher` (`2:1458`, 2 variants)
  15. `AI Assistant Panel` (`2:1518`, 2 variants: Mobile BottomSheet `393×418` / Side Panel `400×378`)
  16. `Surface Card` (`2:1558`, 3 variants)
- **5 个独立 Component**：
  1. `Status Bar` (`2:600`, `393×28`)
  2. `Zone Menu` (`2:990`, `260×184`)
  3. `Section Header` (`2:998`, `361×32`)
  4. `Navigation Rail` (`2:1216`, `120×810`)
  5. `Zone Summary Card` (`2:1544`, `361×193`)

---

## 三、全部 Figma 页面和组件清单

Figma Canvas `0:1`（`"MouseLab — Round 01"`）包含以下 6 个 Section（当前无原生 Figma Prototype 连线 `reactions = 0`）：

| Section ID & 名称 | 尺寸 | 包含的 Frame / 核心内容 |
| :--- | :--- | :--- |
| `2:58 Page 00 — Design System` | `3700 × 3400` | `2:64 Icon library` (26 icons)、16 个 ComponentSet、5 个独立 Component、`2:1560 Design tokens documentation` |
| `2:59 Page 01 — App Shell` | `3200 × 2100` | 共 8 个 Frame：`Mobile top bar preview` (`393×84`)、`Bottom navigation states` (`393×569`)、`More panel — mobile` (`393×852`)、`AI assistant — mobile default` (`393×852`)、`AI assistant — mobile expanded` (`393×852`)、`NavigationRail — tablet preview` (`900×920`)、`NavigationDrawer — desktop expanded` (`1000×860`)、`Desktop — collapsed drawer + AI side panel` (`1000×860`) |
| `2:60 Page 02 — Home Mobile` | `1500 × 1060` | 共 3 个 Frame（均 `393×852`）：`Home — mobile`、`Home — mobile (scrolled)`、`Home — mobile (AI expanded)` |
| `2:61 Page 03 — Home Tablet` | `1120 × 1560` | 共 1 个 Frame：`Home — tablet` (`1024×1366`) |
| `2:62 Page 04 — Home Desktop` | `1560 × 1060` | 共 1 个 Frame：`Home — desktop` (`1440×900`) |
| `2:63 Page 05 — Prototype` | `4800 × 1060` | 共 9 个手机端 `393×852` Frame：`Proto 01 — Home`、`Proto 02 — Zone selector open`、`Proto 03 — AI assistant expanded`、`Proto 04 — More panel`，以及 **5 个占位框**（`Proto 05 — 小鼠`、`Proto 06 — 笼位`、`Proto 07 — 鉴定`、`Proto 08 — 待处理`、`Proto 09 — 繁育`，内部仅提示「业务页面内容在此显示(此处为导航演示占位)」）。平板与桌面端暂无 Prototype Frame。 |

---

## 四、Compose 页面和组件清单

全部 26 个 Kotlin 源文件分布如下（`app/src/main/java/com/example/`）：

### 4.1 入口与全局状态
- `MainActivity.kt`（444 行）：`MainActivity`、`MouseLabAppShell`（响应式断点分发、顶部栏/底栏/Rail/Drawer、SnackbarHost、单级 `BackHandler` 退回首页、5 个全局弹窗入口协调）
- `ui/MainViewModel.kt`（658 行）：`MainViewModel`、`MainViewModelFactory`、`ColonySnapshot`（`initialValue` 空快照起步）、全局分区/AI/笼位/小鼠/繁育/鉴定/换笼/导入导出状态与动作

### 4.2 主题与设计系统基础组件
- `ui/theme/Color.kt`（44 行）、`Theme.kt`（68 行）、`Type.kt`（99 行）
- `ui/components/DesignSystemComponents.kt`（576 行）：`SectionHeader`、`SurfaceCard`、`KpiStatCard`、`QuickActionTile`、`TodoActionRow`、`StatusBadgeChip`、`ZoneSummaryCard`、`MouseLabFilledButton` / `TonalButton` / `TextButton`、`MouseLabIconButton`
- `ui/components/AppShellTopBar.kt`（301 行）：`AdaptiveTopAppBar`（Compact `56dp` / Wide `64dp`）、`ZoneDropdownSelector`、AI 启动按钮与新小鼠快捷入口
- `ui/components/AppShellComponents.kt`（291 行）：`MouseLabBottomNavigationBar`（5 项：首页/小鼠/笼位/鉴定/更多）、`MoreRoutesBottomSheet`（4 组 10 入口映射 `AppRoute`）
- `ui/components/AppShellSidebars.kt`（272 行）：`GroupedNavigationRail`（`120.dp` 固定宽度）、`CollapsibleNavigationDrawer`（`248.dp` 展开 / `80.dp` 收窄）
- `ui/components/AiAssistantComponents.kt`（380 行）：`AiAssistantLauncher`、`AiAssistantMobileBottomSheet`、`AiAssistantSidePanel`（`400.dp` 侧边停靠面板）

### 4.3 通用复用组件与全局弹窗（BottomSheet / Dialog）
- `ui/components/CommonComponents.kt`（1460 行）：`StrainChip`、`StatusPill`、`GenderBadge`、`EmptyStateCard`、`CageTreePickerDialog`、`AiCommandBar`（遗留组件，已被新 AI Panel 替代）、`ConfirmationReviewDialog`、`ExecutionSuccessCard`、`FullscreenToggleButton`、`RichCageDetailCard`
- `ui/components/Modals.kt`（848 行）：`NewMouseDialog`、`MouseDetailDialog`、`DataCenterDialog`、`SettingsAndChangelogDialog`、`AiTemplatesSheetDialog`

### 4.4 业务页面与局部弹窗（按 `AppRoute` 10 个路由对照）
1. `OVERVIEW` -> `OverviewAndIncompleteScreens.kt` + `OverviewDashboardComponents.kt`：`OverviewScreen`、`TodoOverviewBottomSheet`、`AnomalyClassificationBottomSheet`、`HomeAiEntryCard`
2. `DASHBOARD` -> `MouseDashboardScreen.kt`（405 行）：`MouseDashboardScreen`（顶部标题+分区+搜索+性别/品系筛选+批量工具栏+小鼠卡片）
3. `BOARD` -> `CageMapAndBoardScreens.kt`（2409 行）：`CageBoardScreen`、`FloatingPhotoZoomOverlay`、`PhotoZoomViewport`、`CageDetailDialog`、`LitterQuickManageDialog`、`BatchNumberLitterDialog`、新笼位/编辑笼架/归档复活弹窗
4. `INCOMPLETE` -> `OverviewAndIncompleteScreens.kt`（432 行）：`IncompleteMiceScreen`（分流待分笼与待补号小鼠）
5. `LITTERS` -> `LitterAndWeaningScreens.kt`（749 行）：`LitterManagerScreen`（产仔记录、窝详情/状态筛选与分批操作）
6. `WEANING` -> `LitterAndWeaningScreens.kt`：`WeaningAssistantScreen`、`WeanLitterDetailDialog`（21 日龄离乳倒计时、一键转入离乳向导）
7. `GENOTYPING` -> 6 个文件合计约 5100 行：`GenotypingScreen.kt`（顶栏与 6 Tab 容器）、`GenotypingLibraryAndBatchTabs.kt`（品系基因库 + 文本批次导入 `BatchSheetImportTab`）、`GenotypingClippingAndPcrTabs.kt`（批量剪尾 `BatchClippingTab` + PCR 任务 `PcrTasksTab`）、`GenotypingGelWorkbenchTab.kt`（胶图判读工作台 `GelInterpretationWorkbenchTab`）、`GenotypingConfirmationAndHistoryTabs.kt`（冲突复核 + 历史档案 + 内嵌文本导入弹窗）、`GenotypingGeneEditorDialog.kt`（7 Tab 基因型规则编辑器弹窗）
8. `CAGE_CHANGE` -> `CageChangeSheetScreen.kt`（430 行）：`CageChangeSheetScreen`、`CageChangeRowEditorDialog`、历史记录与导出弹窗
9. `ZONES` -> `ZoneManagerAndAuditScreen.kt`（517 行）：`ZoneManagerScreen`（分区 CRUD + 笼架芯片 CRUD + 批量划归笼位弹窗）
10. `AUDIT` -> `ZoneManagerAndAuditScreen.kt`：`AuditLogScreen`（事件流水检索、撤销回滚）

---

## 五、全部业务模块页面矩阵

按审査要求将所有模块逐一归类为：
- **A**：Figma 已有设计 + 代码已实现
- **B**：Figma 已有设计 + 代码未实现
- **C**：代码已实现 + 缺 Figma 正式设计
- **D**：数据模型/逻辑已有 + UI 未实现（或下一轮计划新增）
- **E**：现有实现存在明显体验/架构/规范问题

| 业务模块 | 路由 / 代码承载 | Figma 现状 | 分类 | 核心现状与结论 |
| :--- | :--- | :--- | :--- | :--- |
| **App Shell（全局导航壳层）** | `MouseLabAppShell` / `AppShell*` | `Page 01` (8 Frames) | **A**（局部 E） | 手机 56dp 顶栏+底栏+More Sheet、平板 120dp Rail、桌面 248/80dp Drawer 均已对齐；但 `FullscreenToggleButton`、5 个全局弹窗与 `ExecutionSuccessCard` 无 Figma 稿，9 个业务页全屏切换仅局部有效 |
| **首页概览（Overview）** | `OVERVIEW` (`OverviewScreen`) | `Page 02/03/04` + `Page 05` (Proto 01-04) | **A** | 手机/平板/桌面三端布局、2×2 / 1×4 快捷入口、待办/异常分类 BottomSheet、嵌入式 AI 卡已完整交付；仅缺平板/桌面 Prototype 框 |
| **小鼠群体大盘** | `DASHBOARD` (`MouseDashboardScreen`) | `Page 05 Proto 05`（仅占位） | **C + E** | 顶部标题+分区+搜索+筛选占用过大垂向空间；多选复选框 `30.dp` 未加 `minimumInteractiveComponentSize()`；无平板/桌面双栏列表详情 |
| **笼架与笼位看板** | `BOARD` (`CageBoardScreen`) | `Page 05 Proto 06`（仅占位） | **C + D + E** | **Round 02-01 主战场**：双层常驻工具栏+底部缩放浮层遮挡画布；笼架管理分散在 `CageBoard` 与 `ZoneManager`；缺多架并排、位置用途模型、原子整笼移动与冲突阻断；`RichCageDetailCard` 存在 `<48dp` 按钮 |
| **未完成 / 待处理小鼠** | `INCOMPLETE` (`IncompleteMiceScreen`) | `Page 05 Proto 08`（仅占位） | **C + E** | 合并展示了未分笼/未补号/待剪尾提示，但缺三端宽屏排版且跳转返回不保留定位 |
| **繁育窝管** | `LITTERS` (`LitterManagerScreen`) | `Page 05 Proto 09`（仅占位） | **C + E** | 支持窝记录增改与快速分笼/补号，但已清空/完结历史窝未默认折叠，列表较长时信噪比下降 |
| **离乳助手** | `WEANING` (`WeaningAssistantScreen`) | 无（仅在 More 入口出现） | **C + E** | `WeanLitterDetailDialog` `+`/`-` 按钮最小高度为 `40.dp`（不足 48dp）且弹窗宽屏全宽 |
| **基因鉴定（6 Tab）** | `GENOTYPING` (`Genotyping*`) | `Page 05 Proto 07`（仅占位） | **C + E** | 唯一除首页外有 `760.dp` 双栏的页面（胶图工作台），但断点与 AppShell 600/1200 不一致；7 Tab 弹窗、7–10.5sp 极小字体、剪尾候选硬截断 40 条无搜索 |
| **每周换笼表** | `CAGE_CHANGE` (`CageChangeSheetScreen`) | 无 | **C + E** | **硬编码漏洞**：房间和架号筛选 Chip 硬编码 `"104副楼二楼鼠房"/"动物中心"` 及 `ALL/1/2`，与动态 `colony.zones`/`racks` 脱节 |
| **设施分区与笼架设置** | `ZONES` (`ZoneManagerScreen`) | 无 | **C + E** | 当前实际承担了部分笼架编辑与新建，与 `CageBoardScreen` 笼架编辑能力重叠、入口割裂 |
| **组织取样（TissueSampling）** | `Models.kt:402` / `RoomPersistence.kt:181` / `MouseAiParser.kt` | 无 | **D** | 数据模型、Room 表、AI Action 已定义，**完全无 UI 页面、列表、弹窗与导出入口** |
| **事件审计与撤回** | `AUDIT` (`AuditLogScreen`) | 无 | **C + E** | 支持检索与一键撤回，但 `targetMice.take(10)` 截断且无展开全部，单据详情不可折叠 |
| **AI 助手与审核流** | `AiAssistantPanel` + `ConfirmationReviewDialog` | `Page 01`（Launcher & Panel 已画） | **A + C** | 入口与聊天面板在 Figma 已定义，但关键风控弹窗 `ConfirmationReviewDialog` 和 `AiTemplatesSheetDialog` 缺 Figma 设计稿，候选笼位芯片高度 `40.dp` 不足 48dp |
| **系统设置与数据中心** | `SettingsAndChangelogDialog` / `DataCenterDialog` | 无 | **C + D + E** | `DataCenterDialog` 功能完整但弹窗未限宽；`SettingsAndChangelogDialog` 仅只读展示，`SystemSettings` 字段（默认操作员/分区/规则）**无法在 UI 中编辑保存** |

---

## 六、手机、平板、桌面端适配情况与三端设计分析

项目在 `MainActivity.kt` 中已正确基于 `BoxWithConstraints` 划分 `WindowSizeTier`：
- **Compact（`< 600dp`）**：手机竖屏（参考 `393×852`）
- **Medium（`600–1199dp`）**：平板/折叠屏展开（参考 `1024×1366`）
- **Expanded（`>= 1200dp`）**：桌面/平板横屏（参考 `1440×900`）

然而三端适配呈现明显的**「壳层与首页先行，业务内页断层」**：

1. **已适配端（App Shell + Overview）**：
   - 手机：56dp 紧凑顶栏 + 5 项底栏 + ModalBottomSheet 更多菜单 & AI 弹窗；首页单列滚动、2×2 KPI、2×2 快捷入口。
   - 平板：64dp 顶栏 + 120dp 分组 `NavigationRail`；首页双列展示 + 右侧或底部协同。
   - 桌面：248dp/80dp 可折叠 `NavigationDrawer` + 400dp 侧边停靠 AI 面板；首页最大内容宽度约束 + 1×4 横向快捷入口。
2. **未适配端（其余 9 个业务路由 + 全部弹窗）**：
   - **平板/桌面空旷拉伸**：`MouseDashboardScreen`、`LitterManagerScreen`、`WeaningAssistantScreen`、`CageChangeSheetScreen`、`ZoneManagerScreen`、`AuditLogScreen` 均使用无最大宽度限制的全宽单列 `LazyColumn`，在 1440dp 桌面屏上一张卡片横跨 1100+dp，阅读动线极差，浪费左右分栏（List-Detail）优势。
   - **断点不统一**：`GelInterpretationWorkbenchTab` 自行使用 `maxWidth >= 760.dp` 判断双栏，与系统统一的 `600 / 1200` 断点不一致。
   - **弹窗宽屏变形（严重）**：以下自定义弹窗均设置了 `DialogProperties(usePlatformDefaultWidth = false)` 并使用 `fillMaxWidth(0.92f..0.98f)` 且**缺少 `widthIn(max = 560.dp..720.dp)` 约束**：
     - `NewMouseDialog`、`MouseDetailDialog`、`DataCenterDialog`、`SettingsAndChangelogDialog`、`CageTreePickerDialog`、`ConfirmationReviewDialog`、`AiTemplatesSheetDialog`（`CommonComponents.kt` / `Modals.kt`）
     - `CageDetailDialog`（`CageMapAndBoardScreens.kt:2044`）、`LitterQuickManageDialog`、`WeanLitterDetailDialog`、`GeneEditorDialog`、`CageChangeRowEditorDialog`、`GenotypingConfirmationAndHistoryTabs:440`
     - 在桌面 1440dp 屏幕上，这些弹窗会拉宽至 `1300dp+`，表单输入框横跨整屏。
   - **鼠标准星与悬停**：桌面端/外接键鼠未补充卡片 Hover 高亮及右键/快捷键操作提示；画布缩放缺少滚轮缩放或明确点击按钮微调规范。

---

## 七、交互流程完整性分析

### 7.1 闭环检查明细
- **增删改与归档**：小鼠、窝、笼位、分区、笼架、基因库、换笼记录均具备基础 CRUD；小鼠死亡归档与“归档复活”闭环完整。
- **搜索、筛选与排序**：`MouseDashboardScreen` 支持关键词/品系/性别/状态筛选；`AuditLogScreen` 支持事件类型与关键词检索。**缺口**：`BatchClippingTab` 批量追加弹窗硬截断 `candidates.take(40)` 且无搜索框；`CageBoardScreen` 缺乏按笼主/品系/基因型高亮或快速定位空笼。
- **批量操作**：`MouseDashboardScreen` 支持多选批量移动、标记基因型、死亡归档；`ZoneManagerScreen` 支持批量划归笼位。**缺口**：笼位面板尚无多笼批量操作或整笼原子迁移动作。
- **详情与编辑**：`MouseDetailDialog`、`CageDetailDialog`、`LitterQuickManageDialog` 可查看与编辑；**缺口**：`CageDetailDialog` 对无小鼠的繁育窝/空笼操作路径偏深，且多处弹窗嵌套弹窗（如 笼详情 -> 鼠详情 -> 选笼树）。
- **确认与取消**：物理删笼/删分区/AI 执行均带有确认；**缺口**：表单弹窗（如新建小鼠、编辑基因规则）在点击空白遮罩关闭或返回时无“未保存变更提示”。
- **反馈与加载/空/错误态**：
  - **Cold-start 空态闪烁**：`MainViewModel.kt:78` `colony` StateFlow 以空 `ColonySnapshot()` 作为 `initialValue`，Room 数据库首次加载完成前界面会短暂闪现「暂无数据」空态，缺少 `Loading` 骨架或过渡态。
  - **错误与冲突语义弱**：`swapOrMoveCage` 在目标笼已有小鼠时悄然互换或覆盖归属，未弹出明确冲突阻断或二选一确认提示；部分异步错误仅打印或弱 Toast。
- **AI 人工审核与二次确认**：`AiAssistantPanel` -> `MouseAiParser` -> `ConfirmationReviewDialog` -> `ExecutionSuccessCard` 链路完整，风控隔离严谨。
- **BackHandler 导航栈**：`MainActivity.kt:137` 仅实现“任意非首页路由按返回键直接跳回 `OVERVIEW`”，缺少“从大盘/窝管进入笼位后按返回键回原页”的多级返回栈。

### 7.2 「有页面无闭环」与「有数据无页面」汇总
- **有数据无页面（D 类）**：
  1. `TissueSampling`（组织取样全套模型、DAO、AI 解析均有，无 UI 列表/录入/详情/导出）。
  2. `SystemSettings` 可编辑配置（仅只读展示，无法修改保存默认操作员与默认分区）。
  3. `ColonySnapshot` 数据加载态（仅有终态空值默认态，无 Loading 态）。
- **有页面无完整闭环（E 类）**：
  1. `CageBoardScreen` 的 `swapOrMoveCage` 无目标占用冲突拦截与整笼（笼+鼠+窝+备注）原子移动闭环。
  2. `CageChangeSheetScreen` 房间/架号硬编码，用户新建第 3 分区或第 3 架后无法在换笼页按新架筛选。
  3. `BatchClippingTab` 候选小鼠截断 40 条无搜索，超出 40 只无法被手动补录。
  4. `AuditLogScreen` `targetMice.take(10)` 截断后无“查看全部”入口。

---

## 八、已有设计与代码实现的差距

1. **视觉页面覆盖差距**：Figma 仅覆盖 **10%（1/10 业务页：仅首页）**，剩余 9 个路由和所有全局业务弹窗在 Figma 中完全缺失或仅为 `Page 05` 灰色占位框。
2. **令牌引用不彻底**：代码虽然定义了 `Theme.kt` 与 `DesignSystemComponents.kt`，但旧屏幕（`CageMapAndBoardScreens`、`MouseDashboardScreen`、`Genotyping*`、`CommonComponents`）仍广泛直接引用 `SlateSurfaceContainer`、`IndigoPrimary`、`IndigoLight`、`TextSecondary` 及硬编码 `7.sp`、`9.sp`、`9.5.sp`、`10.5.sp` 极小字号，未统一收口到 `MaterialTheme.colorScheme` 与 `Typography`。
3. **Figma 字体标注与实际字体不一致**：Figma 文档 `2:1560` 写 `Noto Sans SC / DM Mono`，Android 代码实际使用捆绑的 `Space Grotesk + Plus Jakarta Sans + JetBrains Mono`。应在后续 Figma 维护中统一修正文档说明。
4. **常驻顶部与悬浮空间失衡（用户实测截图反馈）**：
   - `MouseDashboardScreen` 将“小鼠群体大盘”大标题、分区芯片、搜索框放入 `LazyColumn` 首屏并叠加各种筛选标签，占据近 40% 首屏纵向可视高度。
   - `CageBoardScreen` 顶部固定 `Column` 同时堆叠「标题+折畳+4个动作按钮」和「分区芯片+架号芯片+改架号+新架+归档+恢复默认」，且底部悬浮 `FloatingPhotoZoomOverlay` 占用左下角视野，导致真正留给笼格画布的面积被大幅压缩。
   - 所有业务页均带有的 `FullscreenToggleButton` 与全局 `AdaptiveTopAppBar` 在顶部再次产生层级叠加。

---

## 九、必须修改 / 可以改进 / 缺失的页面与组件

### 9.1 必须修改（高优先级）
1. **顶部与常驻控件瘦身**：压缩 `MouseDashboardScreen` 顶部筛选搜索区；重构 `CageBoardScreen` 顶部双层常驻工具栏与 `FloatingPhotoZoomOverlay` 为紧凑胶囊/按需展开条，释放画布视野。
2. **全应用 `< 48.dp` 触控热区合规修复**：
   - `RichCageDetailCard` (`CommonComponents.kt:176, 477`) 的 `26.dp` 设置按钮与 `22.dp` 转笼图标；
   - `MouseDashboardScreen.kt:332` 的 `30.dp` 多选 `Icon`；
   - `WeanLitterDetailDialog` (`646, 648`) 的 `40.dp` 步进按钮；
   - `PcrTasksTab` (`842`) 的 `40.dp` `IconButton`；
   - `ConfirmationReviewDialog` (`858`) 的 `40.dp` 候选芯片。
3. **所有宽屏弹窗最大宽度约束**：为 10+ 个使用 `usePlatformDefaultWidth = false` 的自定义 `Dialog` 统一补充 `widthIn(max = 560.dp..720.dp)`。
4. **移除换笼页与笼架布局的硬编码**：`CageChangeSheetScreen.kt:163, 168` 改为动态读取 `colony.zones` 与 `colony.racks`；同步为 Round 02-01 解耦 `CageLayoutHelper` 硬编码。
5. **统一颜色与字体调用**：清除 `7.sp–10.5.sp` 过小字号，逐步清理旧页面对裸色常量和 `MonoFont` 滥用的引用。

### 9.2 可以改进（体验升级）
1. **平板与桌面双栏升级**：为小鼠大盘（左列表+右详情）、繁育窝（左窝列表+右谱系/子鼠）、笼位看板（左多架画布+右选中笼详情检验器）设计真正的 `Medium / Expanded` 双栏布局。
2. **数据加载骨架屏与返回栈**：`MainViewModel` 区分 `Loading` 与真实空数据；引入多级页面返回栈及表单未保存拦截。
3. **遗留死代码清理**：评估清理 `CommonComponents.kt:556` 中已被 `AiAssistantPanel` 取代的 `AiCommandBar`。

### 9.3 缺失的 Figma 设计与功能模块
1. **Round 02 及后续待补齐 Figma 设计**：笼位与笼架（02-01 首期）、小鼠大盘、繁育与离乳、基因鉴定 6 子页及胶图工作台、每周换笼、组织取样、分区与设置、审计与弹窗组件库。
2. **缺失业务 UI**：`TissueSampling`（组织取样管理页）、`SystemSettings` 编辑页、`ConfirmationReviewDialog` & `MouseDetailDialog` 正式设计稿。

---

## 十、建议的完整 Figma 信息架构与后续整体 UI 设计建议

建议在现有 `MouseLab — Round 01`（或演进为 `MouseLab — Master Design`）基础上按 Round 迭代扩展，不另起视觉系统：

1. **Page 00 — Design System**（保留并扩展）：补充业务语义色（性别粉/蓝、品系标签）、Modal Dialog 宽度规范（Mobile 92% / Tablet 560dp / Desktop 640–720dp）、紧凑悬浮缩放胶囊、三类小鼠计数徽章、可拖拽笼位槽位组件、列表-详情分栏容器规范。
2. **Page 01 — App Shell & Global Modals**（保留并补齐）：补齐 `ConfirmationReviewDialog`、`MouseDetailDialog`、`NewMouseDialog`、`CageTreePickerDialog`、`Fullscreen` 状态规范。
3. **Page 02–04 — Home Overview**（已验收冻结，仅按需同步 Prototype 连线）。
4. **Page 05 — Round 02-01：Rack & Cage Management（当前下一阶段重点）**：独立拆分手机（Compact）、平板（Medium 双列/抽屉）、桌面（Expanded 画布+右侧 Inspector）三端及全态（多架并排、空位/繁殖/测试禁用/异常、拖动悬停、原子移笼确认、位置记录、历史审计）。
5. **Page 06 — Colony & Litters（Round 02-02 建议）**：小鼠大盘、未完成分流、繁育窝管与离乳向导。
6. **Page 07 — Genotyping & Tissue Sampling（Round 02-03 建议）**：剪尾、PCR、胶图判读、冲突复核、品系规则与新增「组织取样」UI。
7. **Page 08 — Operations, Zones & Settings（Round 02-04 建议）**：每周换笼、分区设置、可编辑 `SystemSettings`、数据中心与审计撤回。
8. **Page 09 — Interactive Prototype**：打通手机/平板/桌面关键操作主流程连线，替换旧 `Page 05` 的 5 个灰框占位。

---

## 十一、需要用户确认的问题

在进入 Round 02-01 及后续全局设计前，建议确认以下跨模块规划问题：

1. **全屏模式（`FullscreenToggleButton`）定位**：在 Round 01 已提供「桌面侧栏收窄至 80dp」和「平板 120dp Rail」之后，各业务页右上角保留的「全屏」按钮（隐藏顶栏和侧边栏）是否仅保留在 **笼位画布 & 胶图判读** 两个重画布页面，其余表单/列表页直接取消，以减少顶部常驻按钮拥挤？
2. **组织取样（`TissueSampling`）入口归属**：模型与 AI 解析已具备，后续是作为独立第 11 个业务入口放进手机「更多」/侧栏「实验鉴定」分组，还是作为「基因与实验采样」模块的标签页之一？
3. **系统设置（`SystemSettings`）优先级**：是否需要在后续某轮补充「默认操作员、默认实验区、默认剪趾起始号、离乳天数阈值（如21天）」的可编辑表单？
4. **Figma 文件组织方式**：Round 02-01 的新设计稿是直接追加到现有文件 `MouseLab — Round 01`（`oAMSYqo5IpebIKrvM0TDSa`）的新 Section 中，还是以该文件为基准复制/衍生新章节同时保持 Design System 引用同一套令牌？
