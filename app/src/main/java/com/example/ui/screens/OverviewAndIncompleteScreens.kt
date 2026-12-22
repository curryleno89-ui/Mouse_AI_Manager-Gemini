package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.CageIdentity
import com.example.data.ColonySnapshot
import com.example.data.Mouse
import com.example.data.MouseGender
import com.example.data.MouseIncompleteHelper
import com.example.data.OverviewSummaryHelper
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.isZoneDuplicateMouse
import com.example.data.mousePrimaryLabel
import com.example.ui.AppRoute
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullscreenToggleButton
import com.example.ui.components.GenderBadge
import com.example.ui.components.MouseStatusBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.WindowSizeTier
import com.example.ui.components.windowSizeTierForWidth
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MouseLabSpacing
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.TextSecondary

@Composable
fun OverviewScreen(
    colony: ColonySnapshot,
    selectedZone: String,
    onNavigate: (AppRoute) -> Unit,
    onFillAiPrompt: (String) -> Unit,
    onOpenNewMouse: () -> Unit,
    onOpenDataCenter: () -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    onOpenMorePanel: () -> Unit = {},
    onOpenAiAssistant: () -> Unit = { onFillAiPrompt("") }
) {
    val todoSummary = remember(
        colony.litters,
        colony.genotypingBatches,
        colony.genotypingSamples,
        colony.genotypeTests,
        colony.genotypeConfirmations,
        colony.cageChangeSheets,
        colony.mice
    ) {
        OverviewSummaryHelper.computeHomeTodoSummary(colony)
    }
    val kpiSummary = remember(colony.mice, colony.cages, colony.litters, colony.zones, selectedZone) {
        OverviewSummaryHelper.computeOverviewKpiSummary(colony, selectedZone)
    }
    val zoneSummary = remember(colony.racks, colony.cages, colony.mice, colony.zones, selectedZone) {
        OverviewSummaryHelper.computeZoneOverviewSummary(colony, selectedZone)
    }

    var showAnomalySheet by remember { mutableStateOf(false) }
    var showTodoSheet by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("overview_dashboard_root"),
        contentAlignment = Alignment.TopCenter
    ) {
        val sizeTier = windowSizeTierForWidth(maxWidth)
        val horizontalPadding: Dp
        val verticalPadding: Dp
        val sectionGap: Dp
        val contentMaxWidth: Dp
        when (sizeTier) {
            WindowSizeTier.Compact -> {
                horizontalPadding = MouseLabSpacing.md
                verticalPadding = MouseLabSpacing.md
                sectionGap = MouseLabSpacing.lg
                contentMaxWidth = Dp.Unspecified
            }
            WindowSizeTier.Medium -> {
                horizontalPadding = MouseLabSpacing.xxl
                verticalPadding = MouseLabSpacing.xl
                sectionGap = MouseLabSpacing.xl
                contentMaxWidth = 960.dp
            }
            WindowSizeTier.Expanded -> {
                horizontalPadding = MouseLabSpacing.xxxl
                verticalPadding = 28.dp
                sectionGap = 26.dp
                contentMaxWidth = 1192.dp
            }
        }

        val listModifier = if (contentMaxWidth != Dp.Unspecified) {
            Modifier
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
        } else {
            Modifier.fillMaxWidth()
        }

        LazyColumn(
            modifier = listModifier,
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalArrangement = Arrangement.spacedBy(sectionGap)
        ) {
            item {
                OverviewPageHeader()
            }

            if (sizeTier == WindowSizeTier.Compact) {
                item {
                    OverviewTodoSection(
                        todoSummary = todoSummary,
                        onNavigate = onNavigate,
                        onOpenTodoSheet = { showTodoSheet = true },
                        onOpenAnomalySheet = { showAnomalySheet = true }
                    )
                }
                item {
                    OverviewKpiSection(
                        kpiSummary = kpiSummary,
                        onNavigate = onNavigate
                    )
                }
                item {
                    OverviewQuickActionsSection(
                        singleRow = false,
                        onNavigate = onNavigate,
                        onOpenMorePanel = onOpenMorePanel
                    )
                }
                item {
                    OverviewZoneSection(
                        zoneSummary = zoneSummary,
                        onNavigate = onNavigate
                    )
                }
                item {
                    HomeAiEntryCard(onOpenAiAssistant = onOpenAiAssistant)
                }
            } else {
                val columnSpacing = if (sizeTier == WindowSizeTier.Expanded) MouseLabSpacing.xxl else MouseLabSpacing.xl
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(columnSpacing),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(sectionGap)
                        ) {
                            OverviewTodoSection(
                                todoSummary = todoSummary,
                                onNavigate = onNavigate,
                                onOpenTodoSheet = { showTodoSheet = true },
                                onOpenAnomalySheet = { showAnomalySheet = true }
                            )
                            OverviewQuickActionsSection(
                                singleRow = sizeTier == WindowSizeTier.Expanded,
                                onNavigate = onNavigate,
                                onOpenMorePanel = onOpenMorePanel
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(sectionGap)
                        ) {
                            OverviewKpiSection(
                                kpiSummary = kpiSummary,
                                onNavigate = onNavigate
                            )
                            OverviewZoneSection(
                                zoneSummary = zoneSummary,
                                onNavigate = onNavigate
                            )
                            if (sizeTier == WindowSizeTier.Expanded) {
                                HomeAiEntryCard(onOpenAiAssistant = onOpenAiAssistant)
                            }
                        }
                    }
                }
                if (sizeTier == WindowSizeTier.Medium) {
                    item {
                        HomeAiEntryCard(onOpenAiAssistant = onOpenAiAssistant)
                    }
                }
            }
        }
    }

    if (showAnomalySheet) {
        AnomalyClassificationBottomSheet(
            anomalies = todoSummary.anomalies,
            totalCount = todoSummary.totalAnomalyCount,
            onSelectAnomaly = { onNavigate(it.targetRoute) },
            onDismiss = { showAnomalySheet = false }
        )
    }

    if (showTodoSheet) {
        TodoOverviewBottomSheet(
            todoSummary = todoSummary,
            onNavigate = onNavigate,
            onDismiss = { showTodoSheet = false }
        )
    }
}

// ===== Incomplete Mice View (待补全档案) =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IncompleteMiceScreen(
    colony: ColonySnapshot,
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    val stats = remember(colony.mice) { MouseIncompleteHelper.getStats(colony.mice) }
    val duplicateToeKeys = remember(colony.mice) { computeZoneDuplicateMouseIds(colony.mice) }
    var filterKey by remember { mutableStateOf("ALL") } // ALL | gender | genotype | litterId | cageId
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var batchModalOpen by remember { mutableStateOf(false) }

    val filtered = remember(stats.incompleteMice, filterKey) {
        if (filterKey == "ALL") stats.incompleteMice
        else stats.incompleteMice.filter { m -> MouseIncompleteHelper.getIncompleteFields(m).any { it.key == filterKey } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (isFullscreen) 10.dp else 12.dp)
    ) {
        if (selectedIds.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = IndigoPrimary.copy(alpha = 0.16f)),
                border = BorderStroke(1.dp, IndigoPrimary),
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("已选 ${selectedIds.size} 只", style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selectedIds = emptySet() }) { Text("清空") }
                        Button(onClick = { batchModalOpen = true }, modifier = Modifier.testTag("incomplete_batch_btn")) {
                            Text("批量补齐属性")
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "incomplete_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("待补全小鼠档案 (${stats.totalIncomplete})", style = MaterialTheme.typography.titleMedium)
                    if (onToggleFullscreen != null) {
                        FullscreenToggleButton(
                            isFullscreen = isFullscreen,
                            onToggle = onToggleFullscreen,
                            testTag = "incomplete_fullscreen_btn"
                        )
                    }
                }
            }

            item(key = "incomplete_filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val chips = listOf(
                        "ALL" to "全部 (${stats.totalIncomplete})",
                        "gender" to "缺性别 (${stats.missingGender})",
                        "genotype" to "缺基因型 (${stats.missingGenotype})",
                        "litterId" to "缺窝号 (${stats.missingLitter})",
                        "cageId" to "待分笼 (${stats.unassignedCage})"
                    )
                    items(chips) { (k, lbl) ->
                        FilterChip(selected = filterKey == k, onClick = { filterKey = k }, label = { Text(lbl) })
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "incomplete_empty") {
                    EmptyStateCard("当前筛选下无待补全档案", "全部小鼠属性信息均已完整！", Icons.Rounded.Dashboard)
                }
            } else {
                items(filtered, key = { it.id }) { m ->
                    val missing = MouseIncompleteHelper.getIncompleteFields(m)
                    val checked = m.id in selectedIds
                    val isDup = isZoneDuplicateMouse(m, duplicateToeKeys)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                        border = BorderStroke(1.dp, if (checked) IndigoPrimary else if (isDup) AmberAccent.copy(alpha = 0.6f) else SlateBorder),
                        modifier = Modifier.fillMaxWidth().clickable { onSelectMouse(m) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = "选中 ${m.id}",
                                tint = if (checked) IndigoLight else TextSecondary,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(32.dp)
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - m.id else selectedIds + m.id
                                    }
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(mousePrimaryLabel(m), style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                                    if (isDup) StatusPill("重号", AmberAccent)
                                    GenderBadge(m.gender)
                                    MouseStatusBadge(m.status)
                                }
                                Text("ID:${m.id} · 笼位：${CageIdentity.labelFor(colony.cages, m.cageId)} · 品系：${m.strain} · 基因型：${m.genotype}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    missing.forEach { f ->
                                        StatusPill(f.label, AmberAccent)
                                    }
                                }
                            }
                            OutlinedButton(onClick = { onSelectMouse(m) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("补全")
                            }
                        }
                    }
                }
            }
        }
    }

    if (batchModalOpen) {
        var bGender by remember { mutableStateOf("") }
        var bCage by remember { mutableStateOf("") }
        var bGeno by remember { mutableStateOf("") }
        var bLitter by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { batchModalOpen = false },
            title = { Text("批量补齐 ${selectedIds.size} 只小鼠属性") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("留空字段保持原值不变", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("" to "不改性别", MouseGender.M to "♂ 公", MouseGender.F to "♀ 母").forEach { (g, lbl) ->
                            FilterChip(selected = bGender == g, onClick = { bGender = g }, label = { Text(lbl) })
                        }
                    }
                    OutlinedTextField(value = bCage, onValueChange = { bCage = it.uppercase() }, label = { Text("统一分配笼号") }, singleLine = true)
                    OutlinedTextField(value = bGeno, onValueChange = { bGeno = it }, label = { Text("统一基因型") }, singleLine = true)
                    OutlinedTextField(value = bLitter, onValueChange = { bLitter = it }, label = { Text("统一窝号") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.batchUpdateMice(
                        mouseIds = selectedIds.toList(),
                        targetCage = bCage.ifBlank { null },
                        gender = bGender.ifBlank { null },
                        genotype = bGeno.ifBlank { null },
                        litterId = bLitter.ifBlank { null }
                    )
                    selectedIds = emptySet()
                    batchModalOpen = false
                }) { Text("确认批量更新") }
            },
            dismissButton = { TextButton(onClick = { batchModalOpen = false }) { Text("取消") } }
        )
    }
}
