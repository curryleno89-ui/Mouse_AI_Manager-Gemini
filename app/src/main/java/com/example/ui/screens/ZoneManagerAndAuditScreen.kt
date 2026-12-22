package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Domain
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ColonySnapshot
import com.example.data.FacilityRack
import com.example.data.FacilityZone
import com.example.data.Mouse
import com.example.data.mousePrimaryLabel
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullscreenToggleButton
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MonoFont
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAccent

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoneManagerScreen(
    colony: ColonySnapshot,
    viewModel: MainViewModel,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    var editingZone by remember { mutableStateOf<FacilityZone?>(null) }
    var showNewZone by remember { mutableStateOf(false) }
    var assignTargetZone by remember { mutableStateOf<String?>(null) }
    var showNewRackForZone by remember { mutableStateOf<String?>(null) }
    var editingRack by remember { mutableStateOf<FacilityRack?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(if (isFullscreen) 10.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("设施分区、屏障与笼架管理", style = MaterialTheme.typography.titleMedium)
                    Text("基于 Cage.zone 单点事实源，修改笼位归属后同步更新", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onToggleFullscreen != null) {
                        FullscreenToggleButton(
                            isFullscreen = isFullscreen,
                            onToggle = onToggleFullscreen,
                            testTag = "zones_fullscreen_btn"
                        )
                    }
                    Button(
                        onClick = { showNewZone = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("add_zone_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("新建分区")
                    }
                }
            }
        }

        if (colony.zones.isEmpty()) {
            item { EmptyStateCard("暂无实验分区", "点击右上角新增实验动物房或隔离观察区。", Icons.Rounded.Domain) }
        } else {
            items(colony.zones, key = { it.id }) { zone ->
                val zStat = colony.stats.zoneStats[zone.name]
                val zoneRacks = colony.racks.filter { it.zone == zone.name }.sortedBy { it.sortOrder }

                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(zone.name, style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                                StatusPill(zone.code, EmeraldAccent)
                                if (zone.isDefault) StatusPill("默认", VioletAccent)
                            }
                            Row {
                                IconButton(onClick = { editingZone = zone }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "编辑分区", tint = TextSecondary)
                                }
                                if (!zone.isDefault && colony.zones.size > 1) {
                                    IconButton(onClick = { viewModel.deleteZone(zone.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除分区", tint = RoseError)
                                    }
                                }
                            }
                        }

                        if (zone.description.isNotBlank()) {
                            Text(zone.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("在养 ${zStat?.miceCount ?: 0} 只", EmeraldAccent)
                            StatusPill("${zStat?.cageCount ?: 0} 笼", IndigoLight)
                            StatusPill("${zoneRacks.size} 个笼架", AmberAccent)
                        }

                        if (zoneRacks.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                zoneRacks.forEach { r ->
                                    Surface(
                                        onClick = { editingRack = r },
                                        shape = MaterialTheme.shapes.small,
                                        color = IndigoPrimary.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.45f)),
                                        modifier = Modifier.testTag("zone_rack_chip_${r.code}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${r.code}架: ${r.name} (${r.capacity}笼)",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = IndigoLight
                                            )
                                            Icon(
                                                Icons.Rounded.Edit,
                                                contentDescription = "编辑笼架 ${r.code}",
                                                tint = IndigoLight,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { assignTargetZone = zone.name },
                                modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("批量划归笼位")
                            }
                            OutlinedButton(
                                onClick = { showNewRackForZone = zone.name },
                                modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加笼架")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewZone || editingZone != null) {
        val target = editingZone
        var name by remember(target) { mutableStateOf(target?.name ?: "") }
        var code by remember(target) { mutableStateOf(target?.code ?: "Z${colony.zones.size + 1}") }
        var desc by remember(target) { mutableStateOf(target?.description ?: "") }
        var isDef by remember(target) { mutableStateOf(target?.isDefault ?: false) }

        AlertDialog(
            onDismissRequest = { showNewZone = false; editingZone = null },
            title = { Text(if (target == null) "新建屏障分区" else "编辑分区 ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("分区名称") }, singleLine = true)
                    OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("代号（如 104F2 / AC）") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("屏障说明") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isDef, onCheckedChange = { isDef = it })
                        Text("设为默认新建笼位归属区", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.upsertZone(
                            FacilityZone(
                                id = target?.id ?: "",
                                name = name.trim(),
                                code = code.trim(),
                                description = desc.trim(),
                                isDefault = isDef
                            ),
                            previousName = target?.name
                        )
                        showNewZone = false
                        editingZone = null
                    },
                    enabled = name.isNotBlank()
                ) { Text("保存分区") }
            },
            dismissButton = { TextButton(onClick = { showNewZone = false; editingZone = null }) { Text("取消") } }
        )
    }

    assignTargetZone?.let { targetZone ->
        var selectedCages by remember { mutableStateOf(emptySet<String>()) }
        val candidates = remember(colony.cages, targetZone) { colony.cages.filter { it.zone != targetZone } }
        AlertDialog(
            onDismissRequest = { assignTargetZone = null },
            title = { Text("划归笼位至「$targetZone」") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (candidates.isEmpty()) {
                        Text("当前所有笼位均已属于该分区。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        candidates.forEach { c ->
                            val checked = c.id in selectedCages
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedCages = if (checked) selectedCages - c.id else selectedCages + c.id
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selectedCages = if (it) selectedCages + c.id else selectedCages - c.id
                                })
                                Text("${c.id}（原属：${c.zone}）", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.assignCagesToZone(selectedCages.toList(), targetZone)
                        assignTargetZone = null
                    },
                    enabled = selectedCages.isNotEmpty()
                ) { Text("确认划归 (${selectedCages.size})") }
            },
            dismissButton = { TextButton(onClick = { assignTargetZone = null }) { Text("取消") } }
        )
    }

    if (showNewRackForZone != null || editingRack != null) {
        val targetRack = editingRack
        val zName = targetRack?.zone ?: showNewRackForZone.orEmpty()
        var code by remember(targetRack, zName) { mutableStateOf(targetRack?.code ?: "") }
        var name by remember(targetRack, zName) { mutableStateOf(targetRack?.name ?: "") }
        var capacity by remember(targetRack, zName) { mutableStateOf((targetRack?.capacity ?: 32).toString()) }
        AlertDialog(
            onDismissRequest = { showNewRackForZone = null; editingRack = null },
            title = {
                Text(
                    if (targetRack == null) "为「$zName」添加笼架"
                    else "编辑笼架「${targetRack.code}号架」（可自由改号）"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase() },
                        label = { Text("架号（支持数字或字母，如 1 / 3 / H / K）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("rack_code_input")
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("笼架名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = capacity,
                        onValueChange = { capacity = it },
                        label = { Text("设计容量（笼数）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (targetRack != null) {
                        Text(
                            "修改架号后，本分区原属「${targetRack.code}」的笼位将自动联动迁移至新架号。",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldAccent
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanCode = code.trim().uppercase()
                        viewModel.upsertRack(
                            FacilityRack(
                                id = targetRack?.id ?: "",
                                code = cleanCode,
                                name = name.trim().ifBlank { "$cleanCode 号笼架" },
                                zone = zName,
                                type = targetRack?.type ?: "general",
                                capacity = capacity.toIntOrNull() ?: 32,
                                description = targetRack?.description ?: "",
                                sortOrder = targetRack?.sortOrder ?: 99
                            ),
                            previousCode = targetRack?.code
                        )
                        showNewRackForZone = null
                        editingRack = null
                    },
                    enabled = code.isNotBlank(),
                    modifier = Modifier.testTag("save_rack_btn")
                ) { Text("保存笼架") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (targetRack != null) {
                        TextButton(
                            onClick = {
                                viewModel.deleteRack(targetRack.id)
                                editingRack = null
                            }
                        ) {
                            Text("删除", color = RoseError)
                        }
                    }
                    TextButton(onClick = { showNewRackForZone = null; editingRack = null }) { Text("取消") }
                }
            }
        )
    }
}

// ===== Audit Log Screen =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuditLogScreen(
    colony: ColonySnapshot,
    onSelectMouse: (Mouse) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("全部") }

    val mouseById = remember(colony.mice) { colony.mice.associateBy { it.id.uppercase() } }
    val filtered = remember(colony.auditLogs, mouseById, search, category) {
        val q = search.trim().lowercase()
        colony.auditLogs.filter { log ->
            val matchCat = when (category) {
                "AI执行" -> log.eventType.startsWith("AI_")
                "笼位变动" -> log.eventType.contains("CAGE") || log.eventType.contains("ZONE")
                "基因鉴定" -> log.eventType.contains("GENOTYPE")
                "繁育离乳" -> log.eventType.contains("LITTER") || log.eventType.contains("WEAN") || log.eventType.contains("BREEDING")
                "死亡处死" -> log.eventType.contains("DEATH") || log.eventType.contains("DELETE")
                else -> true
            }
            val matchQ = q.isEmpty() ||
                log.details.lowercase().contains(q) ||
                log.operatorPrompt.lowercase().contains(q) ||
                log.targetCage.lowercase().contains(q) ||
                log.targetMice.any { mid ->
                    mid.lowercase().contains(q) ||
                        (mouseById[mid.uppercase()]?.toeId?.lowercase()?.contains(q) == true)
                }
            matchCat && matchQ
        }
    }

    val tissueRecords = remember(colony.tissueSamplings, mouseById, search) {
        val q = search.trim().lowercase()
        colony.tissueSamplings.filter { record ->
            q.isEmpty() || listOf(record.tissueSite, record.experimentName, record.samplingDate, record.operator, record.notes)
                .any { it.lowercase().contains(q) } || record.mouseIds.any { mid ->
                mid.lowercase().contains(q) || mouseById[mid.uppercase()]?.toeId?.lowercase()?.contains(q) == true
            }
        }.sortedByDescending { it.samplingDate }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(if (isFullscreen) 10.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (category == "实验取材") "实验取材记录 (${tissueRecords.size})" else "安全变动追溯与操作审计 (${filtered.size})", style = MaterialTheme.typography.titleMedium)
                    Text("每条 AI 写入与人工修改均带原始指令与时间戳", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                if (onToggleFullscreen != null) {
                    FullscreenToggleButton(
                        isFullscreen = isFullscreen,
                        onToggle = onToggleFullscreen,
                        testTag = "audit_fullscreen_btn"
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("检索鼠编号、笼号、指令关键词或操作内容") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("全部", "AI执行", "笼位变动", "基因鉴定", "实验取材", "繁育离乳", "死亡处死")) { cat ->
                    FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                }
            }
        }

        if (category == "实验取材") {
            if (tissueRecords.isEmpty()) {
                item { EmptyStateCard("没有匹配的实验取材记录", "可通过 AI 指令登记明确的小鼠及取材部位。", Icons.Rounded.History) }
            }
            items(tissueRecords, key = { "tissue-${it.id}" }) { record ->
                Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(record.tissueSite, style = MaterialTheme.typography.titleMedium)
                        Text("${record.samplingDate} · ${record.operator} · ${record.mouseIds.size} 只", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        if (record.experimentName.isNotBlank()) Text("实验：${record.experimentName}", style = MaterialTheme.typography.bodyMedium)
                        if (record.notes.isNotBlank()) Text(record.notes, style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            record.mouseIds.forEach { mid ->
                                val mouse = mouseById[mid.uppercase()]
                                Surface(onClick = { mouse?.let(onSelectMouse) }, shape = MaterialTheme.shapes.small, color = SlateSurfaceVariant) {
                                    Text(mouse?.let { "${mousePrimaryLabel(it)} (${it.id})" } ?: mid,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            item { EmptyStateCard("没有匹配的审计记录", "尝试切换筛选分类或清空搜索关键字。", Icons.Rounded.History) }
        } else {
            items(filtered, key = { it.id }) { log ->
                Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(log.eventType, IndigoLight)
                            Text(log.timestamp, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont), color = TextMuted)
                        }
                        Text(log.details, style = MaterialTheme.typography.bodyMedium)
                        if (log.operatorPrompt.isNotBlank()) {
                            Text("来源指令：${log.operatorPrompt}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        if (log.targetMice.isNotEmpty() || log.targetCage.isNotBlank()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (log.targetCage.isNotBlank()) StatusPill("笼:${log.targetCage}", AmberAccent)
                                log.targetMice.take(10).forEach { mid ->
                                    val mouse = mouseById[mid.uppercase()]
                                    val chipText = mouse?.let { "${mousePrimaryLabel(it)} (${it.id})" } ?: mid
                                    Surface(
                                        onClick = { mouse?.let(onSelectMouse) },
                                        shape = MaterialTheme.shapes.small,
                                        color = SlateSurfaceVariant,
                                        border = BorderStroke(1.dp, SlateBorder)
                                    ) {
                                        Text(
                                            chipText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                                            color = if (mouse != null) IndigoLight else TextMuted,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
