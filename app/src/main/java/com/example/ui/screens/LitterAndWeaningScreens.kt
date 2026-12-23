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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BabyChangingStation
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ColonyRepository
import com.example.data.CageIdentity
import com.example.data.ColonySnapshot
import com.example.data.Litter
import com.example.data.LitterStatus
import com.example.data.Mouse
import com.example.data.MouseGender
import com.example.data.ageInDays
import com.example.data.buildNumberedIds
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.isZoneDuplicateMouse
import com.example.data.litterLabel
import com.example.data.mousePrimaryLabel
import com.example.data.nextMouseSerial
import com.example.data.normalizeLitterId
import com.example.data.todayIso
import com.example.ui.MainViewModel
import com.example.ui.components.CageTreePickerDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullscreenToggleButton
import com.example.ui.components.GenderBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.ToeClippingCalculatorCard
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.FemalePink
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MaleBlue
import com.example.ui.theme.MonoFont
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAccent
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LitterManagerScreen(
    colony: ColonySnapshot,
    selectedZone: String,
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    onOpenRegisterLitter: () -> Unit,
    onNavigateToWeaning: () -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    var statusFilter by remember { mutableStateOf("进行中") }
    var search by remember { mutableStateOf("") }
    var editingLitter by remember { mutableStateOf<Litter?>(null) }
    var adjustLitter by remember { mutableStateOf<Litter?>(null) }
    var deletingLitter by remember { mutableStateOf<Litter?>(null) }

    val zoneLitters = remember(colony.litters, selectedZone) {
        if (selectedZone == "全部分区") colony.litters else colony.litters.filter { it.zone == selectedZone }
    }

    val filtered = remember(zoneLitters, statusFilter, search) {
        val q = search.trim().lowercase()
        zoneLitters.filter { l ->
            val matchStatus = when (statusFilter) {
                "进行中" -> l.status == LitterStatus.UNWEANED || l.status == LitterStatus.PARTIAL
                "已离乳" -> l.status == LitterStatus.COMPLETE
                "已终止" -> l.status == LitterStatus.TERMINATED
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                l.id.lowercase().contains(q) ||
                (l.cageId.lowercase().contains(q) || CageIdentity.labelFor(colony.cages, l.cageId).lowercase().contains(q)) ||
                l.sireId.lowercase().contains(q) ||
                l.damId.lowercase().contains(q)
            matchStatus && matchQuery
        }.sortedByDescending { it.birthDate }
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
                    Text("窝号与幼鼠繁育管理 (${filtered.size})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "未编(${zoneLitters.sumOf { it.count }}) · 离乳(${zoneLitters.sumOf { it.weanedCount }}) · 死亡(${zoneLitters.sumOf { it.deadCount }})",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onNavigateToWeaning,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("离乳台") }
                    if (onToggleFullscreen != null) {
                        FullscreenToggleButton(
                            isFullscreen = isFullscreen,
                            onToggle = onToggleFullscreen,
                            testTag = "litters_fullscreen_btn"
                        )
                    }
                    Button(
                        onClick = onOpenRegisterLitter,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("register_litter_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("新窝")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("搜索窝号 / 繁育笼号 / 父母本编号") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("进行中", "全部", "已离乳", "已终止")) { tab ->
                    FilterChip(selected = statusFilter == tab, onClick = { statusFilter = tab }, label = { Text(tab) })
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "暂无符合条件的窝记录",
                    subtitle = "点击右上角「新窝」登记新生幼鼠，或通过顶部 AI 指令登记新窝。",
                    icon = Icons.Rounded.ChildCare
                )
            }
        } else {
            items(filtered, key = { it.id }) { litter ->
                val age = ageInDays(litter.birthDate)
                val statusColor = when (litter.status) {
                    LitterStatus.COMPLETE -> EmeraldAccent
                    LitterStatus.TERMINATED -> RoseError
                    LitterStatus.PARTIAL -> IndigoLight
                    else -> if ((age ?: 0) >= 20) AmberAccent else VioletAccent
                }
                val weanedMice = colony.mice.filter { normalizeLitterId(it.litterId) == normalizeLitterId(litter.id) }

                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(litterLabel(litter.id), style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFont), color = IndigoLight)
                                StatusPill(CageIdentity.labelFor(colony.cages, litter.cageId), IndigoPrimary)
                                StatusPill(litter.status, statusColor)
                            }
                            Row {
                                IconButton(onClick = { adjustLitter = litter }) {
                                    Icon(Icons.Rounded.BabyChangingStation, contentDescription = "增减计数", tint = AmberAccent)
                                }
                                IconButton(onClick = { editingLitter = litter }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "编辑窝信息", tint = TextSecondary)
                                }
                                IconButton(onClick = { deletingLitter = litter }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除窝记录", tint = RoseError)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("出生:${litter.birthDate} (${age?.let { "${it}天" } ?: "未知"})", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text("分区:${litter.zone}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("出生 ${litter.birthCount}", IndigoLight)
                            StatusPill("未编 ${litter.count}", if (litter.count > 0) AmberAccent else TextMuted)
                            StatusPill("已离乳 ${litter.weanedCount}", EmeraldAccent)
                            if (litter.deadCount > 0) StatusPill("死亡 ${litter.deadCount}", RoseError)
                        }

                        if (litter.sireId.isNotBlank() || litter.damId.isNotBlank()) {
                            Text(
                                "亲本：♂ ${litter.sireId.ifBlank { "未知" }} × ♀ ${litter.damId.ifBlank { "未知" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        if (litter.notes.isNotBlank()) {
                            Text(litter.notes, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }

                        if (weanedMice.isNotEmpty()) {
                            val dupKeys = computeZoneDuplicateMouseIds(colony.mice)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                weanedMice.forEach { m ->
                                    val isDup = isZoneDuplicateMouse(m, dupKeys)
                                    Surface(
                                        onClick = { onSelectMouse(m) },
                                        shape = MaterialTheme.shapes.small,
                                        color = SlateSurfaceVariant,
                                        border = BorderStroke(1.dp, if (isDup) AmberAccent.copy(alpha = 0.6f) else SlateBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (isDup) "${mousePrimaryLabel(m)}#${m.id.takeLast(4)}" else mousePrimaryLabel(m),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont)
                                            )
                                            GenderBadge(m.gender)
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

    adjustLitter?.let { lit ->
        var remainingInput by remember(lit) { mutableStateOf(lit.count.toString()) }
        var deadDeltaInput by remember(lit) { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { adjustLitter = null },
            title = { Text("调整窝 ${litterLabel(lit.id)} 幼鼠计数") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("当前：出生 ${lit.birthCount}，已离乳 ${lit.weanedCount}，死亡 ${lit.deadCount}，未编号 ${lit.count}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = remainingInput,
                        onValueChange = { remainingInput = it },
                        label = { Text("当前仍存活未编号幼鼠数") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = deadDeltaInput,
                        onValueChange = { deadDeltaInput = it },
                        label = { Text("新增死亡只数（可为 0）") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.adjustLitterCounts(
                        lit.id,
                        newRemaining = remainingInput.toIntOrNull(),
                        deadDelta = deadDeltaInput.toIntOrNull() ?: 0
                    )
                    adjustLitter = null
                }) { Text("保存调整") }
            },
            dismissButton = { TextButton(onClick = { adjustLitter = null }) { Text("取消") } }
        )
    }

    editingLitter?.let { lit ->
        var cage by remember(lit) { mutableStateOf(CageIdentity.explicit(lit.cageId)) }
        var birthDate by remember(lit) { mutableStateOf(lit.birthDate) }
        var birthCount by remember(lit) { mutableStateOf(lit.birthCount.toString()) }
        var deadCount by remember(lit) { mutableStateOf(lit.deadCount.toString()) }
        var sire by remember(lit) { mutableStateOf(lit.sireId) }
        var dam by remember(lit) { mutableStateOf(lit.damId) }
        var notes by remember(lit) { mutableStateOf(lit.notes) }

        AlertDialog(
            onDismissRequest = { editingLitter = null },
            title = { Text("编辑窝记录 ${lit.id}") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(value = cage, onValueChange = { cage = it.uppercase() }, label = { Text("繁育笼号") }, singleLine = true)
                    OutlinedTextField(value = birthDate, onValueChange = { birthDate = it }, label = { Text("出生日期") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = birthCount, onValueChange = { birthCount = it }, label = { Text("出生总数") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = deadCount, onValueChange = { deadCount = it }, label = { Text("离乳前死亡") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = sire, onValueChange = { sire = it }, label = { Text("父本") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = dam, onValueChange = { dam = it }, label = { Text("母本") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.upsertLitter(
                        lit.copy(
                            cageId = cage,
                            birthDate = birthDate,
                            birthCount = birthCount.toIntOrNull() ?: lit.birthCount,
                            deadCount = deadCount.toIntOrNull() ?: lit.deadCount,
                            sireId = sire,
                            damId = dam,
                            notes = notes
                        )
                    )
                    editingLitter = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editingLitter = null }) { Text("取消") } }
        )
    }

    deletingLitter?.let { lit ->
        AlertDialog(
            onDismissRequest = { deletingLitter = null },
            title = { Text("删除窝号 ${litterLabel(lit.id)}？") },
            text = { Text("仅删除窝记录本身（不影响已离乳建卡的成年鼠）。") },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteLitter(lit.id); deletingLitter = null },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError)
                ) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { deletingLitter = null }) { Text("取消") } }
        )
    }
}

// ===== Weaning Assistant Screen =====

private data class PupDraftRow(
    val toeId: String,
    val gender: String,
    val targetCage: String,
    val strain: String,
    val genotype: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeaningAssistantScreen(
    onGenotyping: () -> Unit = {},
    colony: ColonySnapshot,
    selectedZone: String,
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    var showToeCalc by remember { mutableStateOf(false) }
    var activeWeanLitter by remember { mutableStateOf<Litter?>(null) }

    val outstanding = remember(colony.auditLogs) {
        com.example.data.weaningSheets(colony.auditLogs).flatMap { sheet ->
            sheet.rows.mapIndexedNotNull { index, row ->
                if (index in sheet.receipts) null else row.litterId to sheet.id
            }
        }.groupBy({ it.first }, { it.second })
    }
    var editingSheet by remember { mutableStateOf<String?>(null) }
    var mapMode by remember { mutableStateOf(false) }
    val selected = viewModel.plannedLitters
    val pendingLitters = remember(colony.litters, selectedZone) {
        colony.litters.filter {
            (selectedZone == "全部分区" || it.zone == selectedZone) &&
                it.status != LitterStatus.COMPLETE &&
                it.status != LitterStatus.TERMINATED &&
                it.count > 0
        }.sortedByDescending { ageInDays(it.birthDate) ?: 0 }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(if (isFullscreen) 10.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("剪尾离乳 (${pendingLitters.size}窝)", style = MaterialTheme.typography.titleMedium)
                    Text("PND 21天分笼窗口，支持逐只核对性别、笼位与基因型", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { showToeCalc = !showToeCalc },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_weaning_toe_calc")
                    ) {
                        Text(if (showToeCalc) "收起剪趾器" else "剪趾推算")
                    }
                    if (onToggleFullscreen != null) {
                        FullscreenToggleButton(
                            isFullscreen = isFullscreen,
                            onToggle = onToggleFullscreen,
                            testTag = "weaning_fullscreen_btn"
                        )
                    }
                }
            }
        }

        if (showToeCalc) {
            item {
                ToeClippingCalculatorCard(defaultPrefix = "", onApplyId = { calcId, code ->
                    viewModel.showNotice("剪趾编号已推算：$calcId（物理码 #$code）")
                })
            }
        }

        item {
            if (viewModel.weanedIds.isNotEmpty()) {
                Button(onClick = { viewModel.selectedWeaningSheet = null; viewModel.openWeanedSelection = true; onGenotyping() }) {
                    Text("带入本次离乳记录 · 前往新建鉴定")
                }
            }
            WeaningPlan(colony, pendingLitters, viewModel, mapMode, { mapMode = !mapMode }, onGenotyping) { l, id -> editingSheet = id; activeWeanLitter = l }
        }
        if (pendingLitters.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "当前没有待离乳的幼鼠窝",
                    subtitle = "所有存活窝均已完成离乳建档。",
                    icon = Icons.Rounded.CheckCircle
                )
            }
        } else if (!mapMode) {
            items(pendingLitters, key = { it.id }) { lit ->
                val knownAge = ageInDays(lit.birthDate)
                val age = knownAge ?: 0
                val progress = (age / 21f).coerceIn(0f, 1f)
                val urgencyColor = when {
                    age >= 21 -> RoseError
                    age >= 18 -> AmberAccent
                    else -> EmeraldAccent
                }
                val urgencyLabel = when {
                    knownAge == null -> "出生日期待核对"
                    age >= 21 -> "已满 ${age} 天 · 建议立即分笼"
                    age >= 18 -> "已达 ${age} 天 · 进入离乳窗口"
                    else -> "生后 ${age} 天（距21天还差 ${21 - age} 天）"
                }

                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(colony.cages.find { it.id == lit.cageId }?.let(CageIdentity::qualified) ?: lit.cageId)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(lit.id in selected, { if (it) selected.add(lit.id) else selected.remove(lit.id) })
                            Text(litterLabel(lit.id) + " · " + lit.count + "只", Modifier.weight(1f))
                            val matches = outstanding[com.example.data.normalizeLitterId(lit.id)].orEmpty()
                            Button(
                                onClick = {
                                    if (matches.size > 1) {
                                        viewModel.showNotice("此窝对应多张记录表，请在上方选择原表回填")
                                    } else {
                                        editingSheet = matches.singleOrNull()
                                        activeWeanLitter = lit
                                    }
                                },
                                modifier = Modifier.heightIn(min = 44.dp).testTag("wean_litter_${lit.id}")
                            ) {
                                Text(if (matches.isEmpty()) "执行离乳建卡" else "按表回填")
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            color = urgencyColor,
                            trackColor = SlateSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(urgencyLabel, style = MaterialTheme.typography.labelSmall, color = urgencyColor, fontWeight = FontWeight.SemiBold)
                            Text("出生 ${lit.birthDate} · ${lit.zone}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }

    activeWeanLitter?.let { lit ->
        val savedRow = editingSheet?.let { id ->
            com.example.data.weaningSheets(colony.auditLogs).find { it.id == id }?.rows
                ?.find { it.litterId == com.example.data.normalizeLitterId(lit.id) }
        }
        WeanLitterDetailDialog(
            litter = lit,
            colony = colony,
            males = savedRow?.males ?: if (lit.id in selected) viewModel.plannedMale else emptyList(),
            females = savedRow?.females ?: if (lit.id in selected) viewModel.plannedFemale else emptyList(),
            onConfirm = { specs ->
                viewModel.weanLitterDetailed(lit, specs, sheetId = editingSheet) { activeWeanLitter = null }
            },
            onDismiss = { activeWeanLitter = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeanLitterDetailDialog(
    litter: Litter,
    colony: ColonySnapshot,
    males: List<String> = emptyList(),
    females: List<String> = emptyList(),
    onConfirm: (List<ColonyRepository.PupWeanSpec>) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultStrain = remember(colony.mice, litter) {
        val parent = colony.mice.find { it.id == litter.damId || it.id == litter.sireId }
        parent?.strain.orEmpty()
    }
    var maleCage by remember { mutableStateOf(males.singleOrNull().orEmpty()) }
    var femaleCage by remember { mutableStateOf(females.singleOrNull().orEmpty()) }
    var showCagePickerTarget by remember { mutableStateOf<Int?>(null) }
    fun blankRow() = PupDraftRow(toeId = "", gender = MouseGender.UNKNOWN, targetCage = "", strain = defaultStrain, genotype = "待鉴定")
    var rows by remember(litter.id) { mutableStateOf(List(litter.count.coerceIn(1, 16)) { blankRow() }) }
    var showRanges by remember { mutableStateOf(false) }
    if (showRanges) {
        var male by remember { mutableStateOf("") }
        var female by remember { mutableStateOf("") }
        val m = com.example.data.sheetNumbers(male)
        val f = com.example.data.sheetNumbers(female)
        val total = m.orEmpty().size + f.orEmpty().size
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRanges = false },
            title = { Text("按纸表回填") },
            text = { Column {
                Text("可填 001-004,007，缺少该性别时留空。应用将替换当前明细，核对后再提交。")
                OutlinedTextField(male, { male = it }, label = { Text("公编号范围") }, isError = m == null)
                OutlinedTextField(female, { female = it }, label = { Text("母编号范围") }, isError = f == null)
                Text("合计 " + total + " 只，可离乳 " + litter.count + " 只")
            } },
            confirmButton = { TextButton(enabled = m != null && f != null && total in 1..litter.count, onClick = {
                rows = m.orEmpty().map { blankRow().copy(toeId = it, gender = MouseGender.M, targetCage = maleCage) } +
                    f.orEmpty().map { blankRow().copy(toeId = it, gender = MouseGender.F, targetCage = femaleCage) }
                showRanges = false
            }) { Text("应用到明细") } },
            dismissButton = { TextButton({ showRanges = false }) { Text("取消") } }
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("离乳分笼明细 · ${litterLabel(litter.id)}", style = MaterialTheme.typography.titleMedium)
                        Text("原笼 ${litter.cageId} · 出生 ${litter.birthDate} · 剩余可离乳 ${litter.count} 只", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "关闭离乳窗口") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = maleCage,
                        onValueChange = { v ->
                            maleCage = v.uppercase()
                            rows = rows.map { if (it.gender == MouseGender.M) it.copy(targetCage = maleCage) else it }
                        },
                        label = { Text("公鼠默认笼") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(onClick = { showCagePickerTarget = -1 }) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = "选公鼠笼", tint = MaleBlue)
                    }
                    OutlinedTextField(
                        value = femaleCage,
                        onValueChange = { v ->
                            femaleCage = v.uppercase()
                            rows = rows.map { if (it.gender == MouseGender.F) it.copy(targetCage = femaleCage) else it }
                        },
                        label = { Text("母鼠默认笼") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(onClick = { showCagePickerTarget = -2 }) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = "选母鼠笼", tint = FemalePink)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ showRanges = true }) { Text("按编号范围回填") }
                    OutlinedButton(onClick = { if (rows.size > 1) rows = rows.dropLast(1) }, modifier = Modifier.heightIn(min = 40.dp)) { Text("-") }
                    Text("${rows.size}", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = { if (rows.size < litter.count) rows = rows + blankRow() }, modifier = Modifier.heightIn(min = 40.dp)) { Text("+") }
                }

                HorizontalDivider(color = SlateBorder)

                LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rows.size) { idx ->
                        val row = rows[idx]
                        Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = row.toeId,
                                        onValueChange = { v -> rows = rows.toMutableList().also { it[idx] = row.copy(toeId = v) } },
                                        label = { Text("剪趾编号（可空/可重号）") },
                                        modifier = Modifier.weight(1.3f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = row.targetCage,
                                        onValueChange = { v -> rows = rows.toMutableList().also { it[idx] = row.copy(targetCage = v.uppercase()) } },
                                        label = { Text("目标笼") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    IconButton(onClick = { showCagePickerTarget = idx }) {
                                        Icon(Icons.Rounded.AccountTree, contentDescription = "选笼", tint = IndigoLight)
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                                    (when(row.gender) {
                                        MouseGender.M -> males
                                        MouseGender.F -> females
                                        else -> emptyList()
                                    }).forEach { ref ->
                                        FilterChip(row.targetCage == ref, {
                                            rows = rows.toMutableList().also { it[idx] = row.copy(targetCage = ref) }
                                        }, { Text(CageIdentity.referencePreview(colony.cages, ref)) })
                                    }
                                    listOf(MouseGender.M to "♂ 公", MouseGender.F to "♀ 母", MouseGender.UNKNOWN to "未定").forEach { (g, lbl) ->
                                        FilterChip(
                                            selected = row.gender == g,
                                            onClick = {
                                                val nextCage = when (g) { MouseGender.M -> maleCage; MouseGender.F -> femaleCage; else -> row.targetCage }
                                                rows = rows.toMutableList().also { it[idx] = row.copy(gender = g, targetCage = nextCage) }
                                            },
                                            label = { Text(lbl) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    enabled = rows.isNotEmpty() && rows.size <= litter.count && rows.all { it.targetCage.isNotBlank() },
                    onClick = {
                        onConfirm(
                            rows.map {
                                ColonyRepository.PupWeanSpec(
                                    toeId = it.toeId,
                                    gender = it.gender,
                                    targetCage = it.targetCage,
                                    genotype = it.genotype,
                                    strain = it.strain
                                )
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("confirm_weaning_submit")
                ) {
                    Text("确认建档 ${rows.size} 只 · 公 ${rows.count { it.gender == MouseGender.M }} 母 ${rows.count { it.gender == MouseGender.F }}")
                }
            }
        }
    }

    showCagePickerTarget?.let { target ->
        CageTreePickerDialog(
            cages = colony.cages,
            mice = colony.mice,
            zones = colony.zones,
            racks = colony.racks,
            currentCageId = when (target) {
                -1 -> maleCage
                -2 -> femaleCage
                else -> rows.getOrNull(target)?.targetCage ?: ""
            },
            onSelect = { cid ->
                when (target) {
                    -1 -> {
                        maleCage = cid
                        rows = rows.map { if (it.gender == MouseGender.M) it.copy(targetCage = cid) else it }
                    }
                    -2 -> {
                        femaleCage = cid
                        rows = rows.map { if (it.gender == MouseGender.F) it.copy(targetCage = cid) else it }
                    }
                    else -> {
                        rows = rows.toMutableList().also { list ->
                            list.getOrNull(target)?.let { list[target] = it.copy(targetCage = cid) }
                        }
                    }
                }
                showCagePickerTarget = null
            },
            onDismiss = { showCagePickerTarget = null }
        )
    }
}
