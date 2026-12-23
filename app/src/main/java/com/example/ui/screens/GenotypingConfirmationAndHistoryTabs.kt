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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ColonySnapshot
import com.example.data.GenotypeConfirmation
import com.example.data.GenotypingBatch
import com.example.data.GenotypingStatuses
import com.example.data.Mouse
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.isZoneDuplicateMouse
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MonoFont
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

// ===== Tab 6: 结果汇总确认 & 全量鉴定历史 =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenotypingHistoryAndConfirmTab(
    colony: ColonySnapshot,
    activeBatch: GenotypingBatch?,
    viewModel: MainViewModel,
    onSelectBatch: (String) -> Unit,
    onSelectMouse: (Mouse) -> Unit
) {
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var previews by remember { mutableStateOf<List<GenotypeConfirmation>>(emptyList()) }
    var conflictDialogItems by remember { mutableStateOf<List<GenotypeConfirmation>>(emptyList()) }
    var showLegacyImportDialog by remember { mutableStateOf(false) }
    val selectedConfirmMouseIds = remember(activeBatch?.id) { mutableStateListOf<String>() }
    val expandedBatchIds = remember { mutableStateMapOf<String, Boolean>() }

    val miceById = remember(colony.mice) { colony.mice.associateBy { it.id.uppercase() } }
    val duplicateToeKeys = remember(colony.mice) { computeZoneDuplicateMouseIds(colony.mice) }

    LaunchedEffect(
        activeBatch?.id,
        colony.pcrInterpretations,
        colony.genotypingSamples,
        colony.genotypeConfirmations,
        colony.mice
    ) {
        if (activeBatch != null) {
            val loaded = viewModel.buildConfirmationPreviews(activeBatch.id)
            previews = loaded
            selectedConfirmMouseIds.clear()
            loaded.filter { !it.confirmed && it.locusResults.any { e -> e.value !in GenotypingStatuses.NON_GENOTYPE_OPTIONS } }
                .forEach { selectedConfirmMouseIds.add(it.mouseId) }
        } else {
            previews = emptyList()
        }
    }

    val filteredBatches = remember(colony.genotypingBatches, colony.genotypingSamples, colony.pcrTasks, search) {
        val q = search.trim().lowercase()
        val batches = colony.genotypingBatches.sortedByDescending { it.createdAt }
        if (q.isEmpty()) batches
        else batches.filter { b ->
            val samples = colony.genotypingSamples.filter { it.batchId == b.id }
            val tasks = colony.pcrTasks.filter { it.batchId == b.id }
            b.batchCode.lowercase().contains(q) ||
                b.name.lowercase().contains(q) ||
                b.operator.lowercase().contains(q) ||
                b.status.lowercase().contains(q) ||
                tasks.any { it.geneName.lowercase().contains(q) } ||
                samples.any {
                    it.toeIdSnapshot.lowercase().contains(q) ||
                        it.mouseId.lowercase().contains(q) ||
                        it.cageIdSnapshot.lowercase().contains(q) ||
                        it.sampleNumber.toString() == q
                }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeBatch != null) item { RecordExport(colony, activeBatch) }
        // 1. Active Batch Summary & Explicit Confirmation Card
        if (activeBatch != null) {
            item {
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                    modifier = Modifier.fillMaxWidth().testTag("batch_confirmation_panel")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("结果汇总与人工确认 · ${activeBatch.batchCode}", style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                                Text(
                                    "确认前不会改动小鼠档案；部分基因完成会按已测位点增量更新，绝不将未测位点误判为阴性。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(activeBatch.status, IndigoPrimary)
                        }

                        if (previews.isEmpty()) {
                            Text("当前批次暂无样本或判读数据。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        } else {
                            val completeCount = previews.count { it.summaryStatus == GenotypingStatuses.SUMMARY_COMPLETE }
                            val partialCount = previews.count { it.summaryStatus == GenotypingStatuses.SUMMARY_PARTIAL }
                            val reviewCount = previews.count { it.summaryStatus == GenotypingStatuses.SUMMARY_PENDING_REVIEW }
                            val conflictCount = previews.count { it.hasConflict }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPill("完成 $completeCount", EmeraldAccent)
                                if (partialCount > 0) StatusPill("部分完成 $partialCount", IndigoPrimary)
                                if (reviewCount > 0) StatusPill("待复核 $reviewCount", AmberAccent)
                                if (conflictCount > 0) StatusPill("冲突提醒 $conflictCount", RoseError)
                            }

                            previews.forEach { conf ->
                                val mouse = miceById[conf.mouseId.uppercase()]
                                val isDup = mouse != null && isZoneDuplicateMouse(mouse, duplicateToeKeys)
                                val hasValid = conf.locusResults.any { it.value !in GenotypingStatuses.NON_GENOTYPE_OPTIONS && it.value.isNotBlank() }
                                val isChecked = conf.mouseId in selectedConfirmMouseIds
                                val statusColor = when (conf.summaryStatus) {
                                    GenotypingStatuses.SUMMARY_COMPLETE -> EmeraldAccent
                                    GenotypingStatuses.SUMMARY_PARTIAL -> IndigoPrimary
                                    else -> AmberAccent
                                }

                                Surface(
                                    color = SlateSurfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            conf.hasConflict -> RoseError
                                            conf.confirmed -> EmeraldAccent.copy(alpha = 0.55f)
                                            else -> SlateBorder
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = hasValid && !conf.confirmed) {
                                        if (isChecked) selectedConfirmMouseIds.remove(conf.mouseId)
                                        else selectedConfirmMouseIds.add(conf.mouseId)
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Checkbox(
                                            checked = conf.confirmed || isChecked,
                                            enabled = hasValid && !conf.confirmed,
                                            onCheckedChange = {
                                                if (it) selectedConfirmMouseIds.add(conf.mouseId)
                                                else selectedConfirmMouseIds.remove(conf.mouseId)
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    "#${conf.sampleNumber} · ${conf.toeIdSnapshot.ifBlank { "未编号" }}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = IndigoLight,
                                                    modifier = Modifier.clickable { if (mouse != null) onSelectMouse(mouse) }
                                                )
                                                if (isDup) StatusPill("重号", AmberAccent)
                                                StatusPill(conf.summaryStatus, statusColor)
                                                if (conf.confirmed) StatusPill("已写档", EmeraldAccent)
                                                if (conf.hasConflict) StatusPill("与原基因型冲突", RoseError)
                                            }
                                            Text(
                                                "小鼠ID:${conf.mouseId} · 位点结果：" +
                                                    conf.locusResults.entries.joinToString("; ") { "${it.key}=${it.value}" }.ifBlank { "暂无判读" },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                            Text(
                                                "更新前：${conf.beforeGenotype.ifBlank { "待鉴定" }}  ->  更新后：${conf.afterGenotype}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                                                color = if (conf.hasConflict) RoseError else EmeraldAccent
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        val res = viewModel.confirmBatchResults(
                                            batchId = activeBatch.id,
                                            targetMouseIds = selectedConfirmMouseIds.toSet(),
                                            acceptConflicts = false,
                                            operator = activeBatch.operator
                                        )
                                        if (res != null && res.conflictWarnings.isNotEmpty()) {
                                            conflictDialogItems = res.conflictWarnings
                                        } else {
                                            previews = viewModel.buildConfirmationPreviews(activeBatch.id)
                                        }
                                    }
                                },
                                enabled = selectedConfirmMouseIds.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("confirm_update_mouse_genotypes_btn")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("确认并更新选中 ${selectedConfirmMouseIds.size} 只小鼠基因型")
                            }
                        }
                    }
                }
            }
        }

        // 2. Search & Legacy Sheet Import Hook
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = IndigoLight)
                    Text("历史鉴定批次与完整档案 (${filteredBatches.size})", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(onClick = { showLegacyImportDialog = true }) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("文本结果导入")
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("按批次号 / 基因 / 剪趾号 / 小鼠ID / 笼号 / 样本号搜索...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("genotyping_history_search_input")
            )
        }

        if (filteredBatches.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "暂无鉴定批次历史",
                    subtitle = "请在「新建鉴定」发起首个标准流程；历史旧版记录仍可在上方「文本结果导入」中查阅",
                    icon = Icons.Rounded.History
                )
            }
        }

        items(filteredBatches, key = { it.id }) { batch ->
            val samples = colony.genotypingSamples.filter { it.batchId == batch.id }.sortedBy { it.sampleNumber }
            val tasks = colony.pcrTasks.filter { it.batchId == batch.id }
            val interps = colony.pcrInterpretations.filter { it.batchId == batch.id }
            val confs = colony.genotypeConfirmations.filter { it.batchId == batch.id }
            val isExpanded = expandedBatchIds[batch.id] ?: false
            val isActive = activeBatch?.id == batch.id

            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                modifier = Modifier.fillMaxWidth().testTag("history_batch_card_${batch.batchCode}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { expandedBatchIds[batch.id] = !isExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(batch.batchCode, style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFont), color = IndigoLight)
                                StatusPill(batch.status, if (batch.status == GenotypingStatuses.BATCH_CONFIRMED) EmeraldAccent else IndigoPrimary)
                                if (isActive) StatusPill("当前", AmberAccent)
                            }
                            Text(batch.name, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "日期:${batch.date} · 操作人:${batch.operator} · 样本:${samples.size}只 · PCR任务:${tasks.size}个 · 已确认:${confs.count { it.confirmed }}只",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Icon(if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = "展开详情")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isActive) {
                            OutlinedButton(onClick = { onSelectBatch(batch.id) }) { Text("设为当前工作批次") }
                        }
                        TextButton(onClick = { expandedBatchIds[batch.id] = !isExpanded }) {
                            Text(if (isExpanded) "收起明细" else "查看配液/判读/确认快照")
                        }
                    }

                    if (isExpanded) {
                        HorizontalDivider(color = SlateBorder)
                        if (tasks.isNotEmpty()) {
                            Text("PCR 任务与配液方案快照", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                            tasks.forEach { t ->
                                Text(
                                    "• ${t.name} [${t.assayVersionLabel}] · ${t.gelFormatWells}孔 · S=${t.calculation.sampleCount}, N_total=${t.calculation.totalReactions}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        if (interps.isNotEmpty()) {
                            Text("人工判读版本记录 (${interps.size})", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                            interps.take(12).forEach { i ->
                                val conf = confs.find { it.mouseId.equals(i.mouseId, true) }
                                Text(
                                    "• #${i.sampleNumber} (${i.mouseId}): ${i.geneName}=${i.resultValue} (v${i.version})" +
                                        (if (conf?.confirmed == true) " · 已确认写档:${conf.afterGenotype}" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Conflict Warning & Explicit Override Confirmation Dialog
    if (conflictDialogItems.isNotEmpty() && activeBatch != null) {
        AlertDialog(
            onDismissRequest = { conflictDialogItems = emptyList() },
            title = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = RoseError)
                    Text("检测到基因型冲突（禁止静默覆盖）")
                }
            },
            text = {
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("以下小鼠新判读基因型与档案现有基因型不一致，请核对后决定是否覆盖：", style = MaterialTheme.typography.bodySmall)
                    conflictDialogItems.forEach { c ->
                        Card(colors = CardDefaults.cardColors(containerColor = RoseError.copy(alpha = 0.12f)), border = BorderStroke(1.dp, RoseError)) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("#${c.sampleNumber} · 剪趾:${c.toeIdSnapshot.ifBlank { "未编号" }} (${c.mouseId})", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                                Text("原档案：${c.beforeGenotype}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text("新判读：${c.afterGenotype}", style = MaterialTheme.typography.labelSmall, color = RoseError)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.confirmBatchResults(
                                batchId = activeBatch.id,
                                targetMouseIds = selectedConfirmMouseIds.toSet(),
                                acceptConflicts = true,
                                operator = activeBatch.operator
                            )
                            previews = viewModel.buildConfirmationPreviews(activeBatch.id)
                            conflictDialogItems = emptyList()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError)
                ) { Text("确认复核无误并覆盖") }
            },
            dismissButton = {
                TextButton(onClick = { conflictDialogItems = emptyList() }) { Text("取消，暂不覆盖") }
            }
        )
    }

    if (showLegacyImportDialog) {
        Dialog(onDismissRequest = { showLegacyImportDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.95f).heightIn(max = 680.dp),
                shape = MaterialTheme.shapes.large,
                color = SlateSurface,
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("旧版文本结果表快速导入", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { showLegacyImportDialog = false }) { Icon(Icons.Rounded.Close, contentDescription = "关闭") }
                    }
                    BatchSheetImportTab(colony = colony, viewModel = viewModel)
                }
            }
        }
    }
}
