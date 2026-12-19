package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.AssignmentLate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.ChildFriendly
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.HomeTodoSummary
import com.example.data.LabAnomalyItem
import com.example.data.OverviewKpiSummary
import com.example.data.ZoneOverviewSummary
import com.example.ui.AppRoute
import com.example.ui.components.ALL_NAV_GROUPS
import com.example.ui.components.KpiCard
import com.example.ui.components.MouseLabStatusChip
import com.example.ui.components.MouseLabSurfaceCard
import com.example.ui.components.NavRouteSpec
import com.example.ui.components.QuickActionCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusTone
import com.example.ui.components.SurfaceCardLevel
import com.example.ui.components.TodoItemRow
import com.example.ui.components.ZoneSummaryCard
import com.example.ui.theme.MonoIdTextStyle
import com.example.ui.theme.MouseLabSpacing

data class OverviewQuickActionSpec(
    val route: AppRoute,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val testTag: String
)

private val NAV_SPEC_BY_ROUTE: Map<AppRoute, NavRouteSpec> by lazy {
    ALL_NAV_GROUPS.flatMap { it.items }.associateBy { it.route }
}

val OVERVIEW_QUICK_ACTIONS: List<OverviewQuickActionSpec> = listOf(
    OverviewQuickActionSpec(
        route = AppRoute.BOARD,
        title = NAV_SPEC_BY_ROUTE[AppRoute.BOARD]?.label ?: "笼位管理",
        description = "查看笼架与笼位",
        icon = NAV_SPEC_BY_ROUTE[AppRoute.BOARD]?.icon ?: Icons.Rounded.GridView,
        testTag = "overview_quick_board"
    ),
    OverviewQuickActionSpec(
        route = AppRoute.GENOTYPING,
        title = NAV_SPEC_BY_ROUTE[AppRoute.GENOTYPING]?.label ?: "基因鉴定",
        description = "批次、PCR 与结果判读",
        icon = NAV_SPEC_BY_ROUTE[AppRoute.GENOTYPING]?.icon ?: Icons.Rounded.Biotech,
        testTag = "overview_quick_genotyping"
    ),
    OverviewQuickActionSpec(
        route = AppRoute.LITTERS,
        title = NAV_SPEC_BY_ROUTE[AppRoute.LITTERS]?.label ?: "窝号管理",
        description = "繁育与幼鼠记录",
        icon = NAV_SPEC_BY_ROUTE[AppRoute.LITTERS]?.icon ?: Icons.Rounded.ChildCare,
        testTag = "overview_quick_litters"
    ),
    OverviewQuickActionSpec(
        route = AppRoute.CAGE_CHANGE,
        title = "每周换笼",
        description = "核对本周换笼工作",
        icon = NAV_SPEC_BY_ROUTE[AppRoute.CAGE_CHANGE]?.icon ?: Icons.AutoMirrored.Rounded.Assignment,
        testTag = "overview_quick_cage_change"
    )
)

@Composable
fun OverviewPageHeader(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "科研工作台",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "实验动物群体 · 工作状态概览",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun OverviewTodoSection(
    todoSummary: HomeTodoSummary,
    onNavigate: (AppRoute) -> Unit,
    onOpenTodoSheet: () -> Unit,
    onOpenAnomalySheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val anomalyDescription = when {
        todoSummary.anomalies.isEmpty() -> "当前无需要人工确认的数据冲突"
        todoSummary.anomalies.size == 1 -> todoSummary.anomalies.first().detailSummary
        else -> todoSummary.anomalies.joinToString(" · ") { "${it.title} ${it.count}" }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
    ) {
        SectionHeaderRow(
            title = "需要处理",
            actionLabel = "查看全部",
            onActionClick = onOpenTodoSheet,
            actionModifier = Modifier.testTag("overview_todo_view_all_btn")
        )
        MouseLabSurfaceCard(
            level = SurfaceCardLevel.Elevated,
            shape = MaterialTheme.shapes.large,
            contentPadding = PaddingValues(horizontal = MouseLabSpacing.xs, vertical = 6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            TodoItemRow(
                title = "待离乳",
                description = "有窝达到离乳处理条件",
                countText = "${todoSummary.dueWeaningCount} 窝",
                tone = if (todoSummary.dueWeaningCount > 0) StatusTone.Warning else StatusTone.Neutral,
                icon = Icons.Rounded.ChildFriendly,
                onClick = { onNavigate(AppRoute.WEANING) },
                modifier = Modifier.testTag("overview_todo_weaning")
            )
            Spacer(Modifier.height(MouseLabSpacing.xxs))
            TodoItemRow(
                title = "待剪尾",
                description = "等待取样或剪尾操作",
                countText = "${todoSummary.pendingClipCount} 只",
                tone = if (todoSummary.pendingClipCount > 0) StatusTone.Accent else StatusTone.Neutral,
                icon = Icons.Rounded.ContentCut,
                onClick = { onNavigate(AppRoute.GENOTYPING) },
                modifier = Modifier.testTag("overview_todo_clipping")
            )
            Spacer(Modifier.height(MouseLabSpacing.xxs))
            TodoItemRow(
                title = "档案待补全",
                description = "个体档案仍缺少必要信息",
                countText = "${todoSummary.incompleteCount} 只",
                tone = if (todoSummary.incompleteCount > 0) StatusTone.Warning else StatusTone.Neutral,
                icon = Icons.Rounded.AssignmentLate,
                onClick = { onNavigate(AppRoute.INCOMPLETE) },
                modifier = Modifier.testTag("overview_todo_incomplete")
            )
            Spacer(Modifier.height(MouseLabSpacing.xxs))
            TodoItemRow(
                title = "异常与冲突",
                description = anomalyDescription,
                countText = "${todoSummary.totalAnomalyCount} 项",
                tone = if (todoSummary.totalAnomalyCount > 0) StatusTone.Danger else StatusTone.Neutral,
                icon = Icons.Rounded.Warning,
                onClick = {
                    when (todoSummary.anomalies.size) {
                        1 -> onNavigate(todoSummary.anomalies.first().targetRoute)
                        else -> onOpenAnomalySheet()
                    }
                },
                modifier = Modifier.testTag("overview_todo_anomaly")
            )
        }
    }
}

@Composable
fun OverviewKpiSection(
    kpiSummary: OverviewKpiSummary,
    onNavigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
    ) {
        SectionHeaderRow(
            title = "群体概览",
            actionLabel = "查看全部",
            onActionClick = { onNavigate(AppRoute.DASHBOARD) },
            actionModifier = Modifier.testTag("overview_kpi_view_all_btn")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
        ) {
            KpiCard(
                label = "存活小鼠",
                value = "${kpiSummary.aliveMice}",
                unit = "只",
                icon = Icons.Rounded.Pets,
                accentColor = MaterialTheme.colorScheme.secondary,
                onClick = { onNavigate(AppRoute.DASHBOARD) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("overview_kpi_alive_mice")
            )
            KpiCard(
                label = "繁育笼",
                value = "${kpiSummary.breedingCages}",
                unit = "个",
                icon = Icons.Rounded.Favorite,
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onNavigate(AppRoute.BOARD) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("overview_kpi_breeding_cages")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
        ) {
            KpiCard(
                label = "待离乳",
                value = "${kpiSummary.unweanedLitters}",
                unit = "窝",
                icon = Icons.Rounded.ChildFriendly,
                accentColor = MaterialTheme.colorScheme.tertiary,
                onClick = { onNavigate(AppRoute.WEANING) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("overview_kpi_unweaned_litters")
            )
            KpiCard(
                label = "待基因鉴定",
                value = "${kpiSummary.pendingGenotypes}",
                unit = "只",
                icon = Icons.Rounded.Biotech,
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onNavigate(AppRoute.GENOTYPING) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("overview_kpi_pending_genotypes")
            )
        }
    }
}

@Composable
fun OverviewQuickActionsSection(
    singleRow: Boolean,
    onNavigate: (AppRoute) -> Unit,
    onOpenMorePanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
    ) {
        SectionHeaderRow(
            title = "常用功能",
            actionLabel = "查看全部",
            onActionClick = onOpenMorePanel,
            actionModifier = Modifier.testTag("overview_quick_actions_more_btn")
        )
        if (singleRow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
            ) {
                OVERVIEW_QUICK_ACTIONS.forEachIndexed { idx, spec ->
                    QuickActionCard(
                        title = spec.title,
                        description = spec.description,
                        icon = spec.icon,
                        iconColor = iconColors.getOrElse(idx) { MaterialTheme.colorScheme.primary },
                        onClick = { onNavigate(spec.route) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 130.dp)
                            .testTag(spec.testTag)
                    )
                }
            }
        } else {
            OVERVIEW_QUICK_ACTIONS.chunked(2).forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
                ) {
                    rowItems.forEachIndexed { colIdx, spec ->
                        val colorIdx = rowIdx * 2 + colIdx
                        QuickActionCard(
                            title = spec.title,
                            description = spec.description,
                            icon = spec.icon,
                            iconColor = iconColors.getOrElse(colorIdx) { MaterialTheme.colorScheme.primary },
                            onClick = { onNavigate(spec.route) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag(spec.testTag)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OverviewZoneSection(
    zoneSummary: ZoneOverviewSummary,
    onNavigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val cageUsageText = if (zoneSummary.totalCapacity > 0) {
        "${zoneSummary.usedCages} / ${zoneSummary.totalCapacity}"
    } else {
        "${zoneSummary.usedCages} 笼"
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
    ) {
        SectionHeaderRow(
            title = "分区概况",
            actionLabel = "查看全部",
            onActionClick = { onNavigate(AppRoute.ZONES) },
            actionModifier = Modifier.testTag("overview_zone_view_all_btn")
        )
        ZoneSummaryCard(
            zoneTitle = zoneSummary.selectedZoneLabel,
            badgeLabel = zoneSummary.badgeLabel,
            rackCountText = "${zoneSummary.rackCount} 个",
            cageUsageText = cageUsageText,
            miceCountText = "${zoneSummary.aliveMiceCount} 只",
            usageRatio = zoneSummary.usageRatio,
            capacityWarning = if (zoneSummary.capacityWarning) "笼位已满" else null,
            onManageZonesClick = { onNavigate(AppRoute.ZONES) },
            modifier = Modifier.testTag("overview_zone_summary_card"),
            manageActionModifier = Modifier.testTag("overview_enter_zone_btn")
        )
    }
}

@Composable
fun HomeAiEntryCard(
    onOpenAiAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onOpenAiAssistant,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primaryContainer),
        modifier = modifier
            .fillMaxWidth()
            .testTag("overview_ai_entry_card")
    ) {
        Column(
            modifier = Modifier.padding(MouseLabSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "AI 科研助手",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "输入指令,快速登记小鼠变动或查询档案",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "B6 笼新增一只雄鼠……",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "打开 AI 科研助手",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnomalyClassificationBottomSheet(
    anomalies: List<LabAnomalyItem>,
    totalCount: Int,
    onSelectAnomaly: (LabAnomalyItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("anomaly_classification_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = MouseLabSpacing.lg)
                .padding(bottom = MouseLabSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "异常与冲突分类 ($totalCount 项)",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "按实际异常来源定位，点击条目直达处理模块",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭异常分类弹窗")
                }
            }

            if (anomalies.isEmpty()) {
                MouseLabSurfaceCard(
                    level = SurfaceCardLevel.Secondary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "当前群体无未处理的基因型冲突、换笼异常或剪趾重号。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                anomalies.forEach { item ->
                    AnomalyItemCard(item = item, onClick = {
                        onDismiss()
                        onSelectAnomaly(item)
                    })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TodoOverviewBottomSheet(
    todoSummary: HomeTodoSummary,
    onNavigate: (AppRoute) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("todo_overview_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = MouseLabSpacing.lg)
                .padding(bottom = MouseLabSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "全部待办与异常明细",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭待办明细")
                }
            }

            MouseLabSurfaceCard(
                level = SurfaceCardLevel.Secondary,
                contentPadding = PaddingValues(MouseLabSpacing.xs),
                modifier = Modifier.fillMaxWidth()
            ) {
                TodoItemRow(
                    title = "待离乳",
                    description = "满 18 日龄且未完成离乳的幼鼠窝",
                    countText = "${todoSummary.dueWeaningCount} 窝",
                    tone = if (todoSummary.dueWeaningCount > 0) StatusTone.Warning else StatusTone.Neutral,
                    icon = Icons.Rounded.ChildFriendly,
                    onClick = {
                        onDismiss()
                        onNavigate(AppRoute.WEANING)
                    }
                )
                TodoItemRow(
                    title = "待剪尾",
                    description = "已登记待取样剪尾（新旧批次去重）",
                    countText = "${todoSummary.pendingClipCount} 只",
                    tone = if (todoSummary.pendingClipCount > 0) StatusTone.Accent else StatusTone.Neutral,
                    icon = Icons.Rounded.ContentCut,
                    onClick = {
                        onDismiss()
                        onNavigate(AppRoute.GENOTYPING)
                    }
                )
                TodoItemRow(
                    title = "档案待补全",
                    description = "缺少性别、基因型、窝号或笼位的小鼠",
                    countText = "${todoSummary.incompleteCount} 只",
                    tone = if (todoSummary.incompleteCount > 0) StatusTone.Warning else StatusTone.Neutral,
                    icon = Icons.Rounded.AssignmentLate,
                    onClick = {
                        onDismiss()
                        onNavigate(AppRoute.INCOMPLETE)
                    }
                )
            }

            if (todoSummary.anomalies.isNotEmpty()) {
                Text(
                    text = "异常分类 (${todoSummary.totalAnomalyCount} 项)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = MouseLabSpacing.xxs)
                )
                todoSummary.anomalies.forEach { item ->
                    AnomalyItemCard(item = item, onClick = {
                        onDismiss()
                        onNavigate(item.targetRoute)
                    })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnomalyItemCard(
    item: LabAnomalyItem,
    onClick: () -> Unit
) {
    MouseLabSurfaceCard(
        level = SurfaceCardLevel.Secondary,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(MouseLabSpacing.md),
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("anomaly_item_${item.type.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.xs),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                MouseLabStatusChip(
                    text = item.source,
                    tone = StatusTone.Neutral,
                    showDot = false
                )
            }
            MouseLabStatusChip(
                text = "${item.count}",
                tone = StatusTone.Danger,
                showDot = false
            )
        }
        Spacer(Modifier.height(MouseLabSpacing.xxs))
        Text(
            text = item.detailSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (item.duplicateToeIds.isNotEmpty()) {
            Spacer(Modifier.height(MouseLabSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item.duplicateToeIds.forEach { toe ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = toe,
                            style = MonoIdTextStyle,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(MouseLabSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "前往${item.targetRoute.title}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
