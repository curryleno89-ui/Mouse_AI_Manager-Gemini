package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import com.example.data.todayIso
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CageIdentity
import com.example.data.ColonySnapshot
import com.example.data.Mouse
import com.example.data.MouseField
import com.example.data.matchesCategories
import com.example.data.categorySummary
import com.example.ui.components.ClassificationFilters
import com.example.data.MouseGender
import com.example.data.MouseIncompleteHelper
import com.example.data.ageInDays
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.isZoneDuplicateMouse
import com.example.data.isMouseAlive
import com.example.data.mousePrimaryLabel
import com.example.data.naturalCompare
import com.example.data.toeMatches
import com.example.ui.MainViewModel
import com.example.ui.components.CageTreePickerDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullscreenToggleButton
import com.example.ui.components.GenderBadge
import com.example.ui.components.MouseStatusBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MouseDashboardScreen(
    colony: ColonySnapshot,
    selectedZone: String,
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    onSelectZone: (String) -> Unit = { viewModel.setGlobalZone(it) },
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    var search by remember { mutableStateOf("") }
    var genderFilter by remember { mutableStateOf("ALL") } // ALL | M | F | Unknown
    var statusFilter by remember { mutableStateOf("ALIVE") } // ALIVE | ALL | BREEDING | ARCHIVE
    var incompleteOnly by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf("id") } // id | cage | birth
    var showMoreFilters by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showBatchCagePicker by remember { mutableStateOf(false) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    var showTissueSampling by remember { mutableStateOf(false) }

    val pinnedSet = remember(colony.settings.pinnedMouseIds) { colony.settings.pinnedMouseIds.toSet() }
    val duplicateToeKeys = remember(colony.mice) { computeZoneDuplicateMouseIds(colony.mice) }
    val zoneChips = remember(colony.zones) {
        listOf("全部分区") + colony.zones.map { it.name }.distinct()
    }

    var categories by remember { mutableStateOf(emptyMap<MouseField, String>()) }
    val baseMice = remember(colony.mice, colony.cages, selectedZone, search, genderFilter, statusFilter, incompleteOnly, sortBy, pinnedSet) {
        val q = search.trim().lowercase()
        colony.mice.filter { m ->
            (selectedZone == "全部分区" || m.zone == selectedZone) &&
                (genderFilter == "ALL" || m.gender == genderFilter) &&
                when (statusFilter) {
                    "ALIVE" -> isMouseAlive(m.status)
                    "BREEDING" -> m.status == "配繁"
                    "ARCHIVE" -> !isMouseAlive(m.status)
                    else -> true
                } &&
                (!incompleteOnly || MouseIncompleteHelper.isIncomplete(m)) &&
                (q.isEmpty() || m.id.lowercase().contains(q) || m.toeId.lowercase().contains(q) ||
                    toeMatches(m.toeId, q) || (m.cageId.lowercase().contains(q) || CageIdentity.labelFor(colony.cages, m.cageId).lowercase().contains(q)) ||
                    m.categorySummary().contains(q, true) || m.genotype.lowercase().contains(q) || m.strain.lowercase().contains(q) || m.litterId.lowercase().contains(q))
        }.sortedWith { a, b ->
            val pinCmp = (b.id in pinnedSet).compareTo(a.id in pinnedSet)
            if (pinCmp != 0) pinCmp
            else when (sortBy) {
                "cage" -> naturalCompare(a.cageId, b.cageId)
                "birth" -> b.birthDate.compareTo(a.birthDate)
                else -> {
                    val tCmp = naturalCompare(a.toeId.ifBlank { "zzzz" }, b.toeId.ifBlank { "zzzz" })
                    if (tCmp != 0) tCmp else naturalCompare(a.id, b.id)
                }
            }
        }
    }

    val filtered = remember(baseMice, categories) { baseMice.filter { it.matchesCategories(categories) } }
    val hasExtraFilter = categories.isNotEmpty() || genderFilter != "ALL" || statusFilter != "ALIVE" || incompleteOnly || sortBy != "id"

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectedIds.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = IndigoPrimary.copy(alpha = 0.16f)),
                border = BorderStroke(1.dp, IndigoPrimary),
                modifier = Modifier.padding(horizontal = if (isFullscreen) 10.dp else 12.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("已选中 ${selectedIds.size} 只", style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { showTissueSampling = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("实验取材")
                        }
                        OutlinedButton(onClick = { showBatchCagePicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("批量换笼")
                        }
                        OutlinedButton(
                            onClick = { confirmBatchDelete = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("删除")
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = if (isFullscreen) 10.dp else 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "dashboard_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "小鼠群体大盘 (${filtered.size} 只)",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SlateSurfaceContainer,
                            border = BorderStroke(1.dp, SlateBorder)
                        ) {
                            Text(
                                text = if (selectedZone == "全部分区") "全园区" else selectedZone,
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoLight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { showMoreFilters = !showMoreFilters },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, if (hasExtraFilter || showMoreFilters) IndigoPrimary else SlateBorder),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.FilterList, contentDescription = "筛选条件", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (hasExtraFilter) "已筛选" else "筛选", style = MaterialTheme.typography.labelMedium)
                        }
                        if (onToggleFullscreen != null) {
                            FullscreenToggleButton(
                                isFullscreen = isFullscreen,
                                onToggle = onToggleFullscreen,
                                testTag = "dashboard_fullscreen_btn"
                            )
                        }
                    }
                }
            }

            item(key = "dashboard_zones_and_search") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(zoneChips) { z ->
                            FilterChip(
                                selected = selectedZone == z,
                                onClick = { onSelectZone(z) },
                                label = { Text(z, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("dashboard_zone_chip_$z")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = {
                            Text(
                                "搜索编号、笼位、品系、基因型、用途或实验",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (search.isNotEmpty()) {
                            {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清空搜索", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("dashboard_search_input")
                    )

                    if (!showMoreFilters && categories.isNotEmpty()) {
                        Text(categories.entries.joinToString(" · ") { (field, value) ->
                            field.title + " " + value.ifBlank { "未分类" }
                        }, style = MaterialTheme.typography.labelMedium)
                    }
                    AnimatedVisibility(visible = showMoreFilters) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ClassificationFilters(baseMice, categories) { categories = it }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val statusItems = listOf("ALIVE" to "在笼存活", "ALL" to "全部", "BREEDING" to "配繁种鼠", "ARCHIVE" to "已死亡/取材")
                                items(statusItems) { (k, lbl) ->
                                    FilterChip(selected = statusFilter == k, onClick = { statusFilter = k }, label = { Text(lbl) })
                                }
                                val genderItems = listOf("ALL" to "全性别", MouseGender.M to "♂ 公", MouseGender.F to "♀ 母")
                                items(genderItems) { (g, lbl) ->
                                    FilterChip(selected = genderFilter == g, onClick = { genderFilter = g }, label = { Text(lbl) })
                                }
                                item {
                                    FilterChip(selected = incompleteOnly, onClick = { incompleteOnly = !incompleteOnly }, label = { Text("仅待补全") })
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("排序方式", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("id" to "编号序", "cage" to "笼号序", "birth" to "出生日期").forEach { (k, lbl) ->
                                        FilterChip(selected = sortBy == k, onClick = { sortBy = k }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "dashboard_empty") {
                    EmptyStateCard("没有匹配的小鼠档案", "请尝试放宽筛选或更改搜索条件", Icons.Rounded.Pets)
                }
            } else {
                items(filtered, key = { it.id }) { m ->
                    val isPinned = m.id in pinnedSet
                    val isSelected = m.id in selectedIds
                    val isDupToe = isZoneDuplicateMouse(m, duplicateToeKeys)
                    val age = ageInDays(m.birthDate)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                        border = BorderStroke(
                            1.dp,
                            when {
                                isSelected -> IndigoPrimary
                                isDupToe -> AmberAccent.copy(alpha = 0.65f)
                                isPinned -> AmberAccent.copy(alpha = 0.6f)
                                else -> SlateBorder
                            }
                        ),
                        modifier = Modifier.fillMaxWidth().clickable { onSelectMouse(m) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = "多选 ${m.id}",
                                tint = if (isSelected) IndigoLight else TextMuted,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable { selectedIds = if (isSelected) selectedIds - m.id else selectedIds + m.id }
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(mousePrimaryLabel(m), style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                                    if (isDupToe) StatusPill("重号", AmberAccent)
                                    GenderBadge(m.gender)
                                    MouseStatusBadge(m.status)
                                    StatusPill(CageIdentity.labelFor(colony.cages, m.cageId), EmeraldAccent)
                                }
                                Text(m.strain + " · " + m.genotype, style = MaterialTheme.typography.bodySmall)
                                Text(m.categorySummary().ifEmpty { "用途与阶段 · 未分类" },
                                    style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text(
                                    buildString {
                                        append("ID:${m.id}")
                                        append(" · ${m.zone}")
                                        if (m.litterId.isNotBlank()) append(" · 窝:${m.litterId}")
                                        if (age != null) append(" · ${age}日龄")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            IconButton(onClick = { viewModel.togglePinMouse(m.id) }) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = if (isPinned) "取消置顶" else "置顶小鼠",
                                    tint = if (isPinned) AmberAccent else TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchCagePicker) {
        CageTreePickerDialog(
            cages = colony.cages,
            mice = colony.mice,
            zones = colony.zones,
            racks = colony.racks,
            currentCageId = "",
            onSelect = { target ->
                viewModel.batchUpdateMice(selectedIds.toList(), targetCage = target)
                selectedIds = emptySet()
                showBatchCagePicker = false
            },
            onDismiss = { showBatchCagePicker = false }
        )
    }

    if (showTissueSampling) {
        TissueSamplingDialog(
            mice = colony.mice.filter { it.id in selectedIds },
            expectedCount = selectedIds.size,
            defaultOperator = colony.settings.defaultOperator,
            viewModel = viewModel,
            onDismiss = { showTissueSampling = false },
            onSaved = { showTissueSampling = false; selectedIds = emptySet() }
        )
    }

    if (confirmBatchDelete) {
        AlertDialog(
            onDismissRequest = { confirmBatchDelete = false },
            title = { Text("批量删除确认") },
            text = { Text("确定永久删除选中的 ${selectedIds.size} 条小鼠记录吗？") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMicePermanently(selectedIds.toList())
                        selectedIds = emptySet()
                        confirmBatchDelete = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError)
                ) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { confirmBatchDelete = false }) { Text("取消") } }
        )
    }
}


@Composable
private fun TissueSamplingDialog(
    mice: List<Mouse>, expectedCount: Int, defaultOperator: String, viewModel: MainViewModel,
    onDismiss: () -> Unit, onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var site by remember { mutableStateOf("") }
    var experiment by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayIso()) }
    var operator by remember { mutableStateOf(defaultOperator) }
    var notes by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("登记实验取材") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("已选择 ${mice.size} 只 · 不自动改变存活状态、笼位或基因型")
                mice.forEach { mouse ->
                    Text("${mouse.toeId.ifBlank { "未编号" }} · ${mouse.cageId} · ${mouse.id}",
                        style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(site, { site = it }, label = { Text("取材部位（必填）") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(experiment, { experiment = it }, label = { Text("实验名称") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(date, { date = it }, label = { Text("取材日期 YYYY-MM-DD") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(operator, { operator = it }, label = { Text("操作人") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("备注") }, enabled = !busy, modifier = Modifier.fillMaxWidth())
                if (error.isNotBlank()) Text(error, color = RoseError)
                if (mice.size != expectedCount) Text("部分选中小鼠不存在，请取消后重新选择", color = RoseError)
            }
        },
        confirmButton = {
            Button(enabled = !busy && site.isNotBlank() && mice.isNotEmpty() && mice.size == expectedCount,
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            viewModel.registerTissueSampling(mice.map { it.id }, site, experiment, date, operator, notes)
                            onSaved()
                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                            error = e.localizedMessage ?: "取材登记失败"
                        } finally { busy = false }
                    }
                }) { Text(if (busy) "保存中" else "确认登记") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") } }
    )
}
