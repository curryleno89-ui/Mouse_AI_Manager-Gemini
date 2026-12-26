package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CageIdentity
import com.example.data.ColonySnapshot
import com.example.data.Gene
import com.example.data.GenotypingBatch
import com.example.data.GenotypingSample
import com.example.data.GenotypingSheetFormatter
import com.example.data.GenotypingStatuses
import com.example.data.MixOverrideInput
import com.example.data.Mouse
import com.example.data.PCRTask
import com.example.data.PcrCalculationSummary
import com.example.data.PcrMixCalculator
import com.example.data.PcrMixLineSnapshot
import com.example.data.PcrProgramFormatter
import com.example.data.PcrRecipeSnapshot
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.isZoneDuplicateMouse
import com.example.data.isMouseAlive
import com.example.data.planMice
import com.example.data.mousePrimaryLabel
import com.example.data.todayIso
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

internal fun writeGenotypingTextToUri(context: Context, uri: Uri, content: String) {
    context.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(content.toByteArray(Charsets.UTF_8))
    }
}

// ===== Tab 3: 鉴定批次与剪尾清单 =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchClippingTab(
    colony: ColonySnapshot,
    activeBatch: GenotypingBatch?,
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    onGoToPcr: () -> Unit,
    onGoToNewBatch: () -> Unit
) {
    val context = LocalContext.current
    var showAppendDialog by remember { mutableStateOf(false) }
    var pendingCsvContent by remember { mutableStateOf<String?>(null) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingCsvContent
        if (uri != null && content != null) {
            writeGenotypingTextToUri(context, uri, content)
            viewModel.showNotice("剪尾清单 CSV 已导出")
        }
        pendingCsvContent = null
    }

    if (activeBatch == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EmptyStateCard(
                title = "尚未选择或创建鉴定批次",
                subtitle = "请先在「新建鉴定」创建批次，或在上方批次切换栏中选择已有批次",
                icon = Icons.Rounded.Biotech
            )
            Button(onClick = onGoToNewBatch, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("前往新建鉴定批次")
            }
        }
        return
    }

    val batchSamples = remember(colony.genotypingSamples, activeBatch.id) {
        colony.genotypingSamples.filter { it.batchId == activeBatch.id }.sortedBy { it.sampleNumber }
    }
    val genesById = remember(colony.genes) { colony.genes.associateBy { it.id } }
    val miceById = remember(colony.mice) { colony.mice.associateBy { it.id.uppercase() } }
    val duplicateToeKeys = remember(colony.mice) { computeZoneDuplicateMouseIds(colony.mice) }

    val clippedCount = batchSamples.count { it.clipStatus == GenotypingStatuses.CLIP_CLIPPED }
    val unclippedCount = batchSamples.count { it.clipStatus == GenotypingStatuses.CLIP_UNCLIPPED }
    val failedOrLostCount = batchSamples.count {
        it.clipStatus == GenotypingStatuses.CLIP_FAILED || it.clipStatus == GenotypingStatuses.CLIP_LOST
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${activeBatch.batchCode} · ${activeBatch.name}", style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                            Text("日期：${activeBatch.date} · 操作人：${activeBatch.operator} · 下一个样本号：#${activeBatch.nextSampleNumber}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        StatusPill(activeBatch.status, IndigoPrimary)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("总样本 ${batchSamples.size}", IndigoPrimary)
                        StatusPill("已剪尾 $clippedCount", EmeraldAccent)
                        StatusPill("未剪尾 $unclippedCount", AmberAccent)
                        if (failedOrLostCount > 0) StatusPill("失败/丢失 $failedOrLostCount", RoseError)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showAppendDialog = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("append_samples_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("追加小鼠")
                        }
                        OutlinedButton(
                            onClick = {
                                val unclippedIds = batchSamples.filter { it.clipStatus == GenotypingStatuses.CLIP_UNCLIPPED }.map { it.id }
                                if (unclippedIds.isNotEmpty()) {
                                    viewModel.batchMarkSamplesClipped(unclippedIds, GenotypingStatuses.CLIP_CLIPPED)
                                }
                            },
                            enabled = unclippedCount > 0,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("全部标已剪尾")
                        }
                        OutlinedButton(
                            onClick = {
                                pendingCsvContent = GenotypingSheetFormatter.buildTailClippingCsv(activeBatch, batchSamples, genesById)
                                csvExportLauncher.launch("${activeBatch.batchCode}_剪尾清单.csv")
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("导出剪尾清单")
                        }
                        Button(
                            onClick = onGoToPcr,
                            enabled = clippedCount > 0,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("go_to_pcr_tasks_btn")
                        ) {
                            Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("完成样本核对，进入 PCR 检测")
                        }
                    }
                }
            }
        }

        if (batchSamples.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "当前批次暂无样本",
                    subtitle = "点击上方「追加小鼠」向本批次分配独立顺序样本号",
                    icon = Icons.Rounded.ContentCut
                )
            }
        }

        items(batchSamples, key = { it.id }) { sample ->
            val mouse = miceById[sample.mouseId.uppercase()]
            val isDup = mouse != null && isZoneDuplicateMouse(mouse, duplicateToeKeys)
            val geneNames = sample.recommendedGeneIds.mapNotNull { genesById[it]?.shortName }

            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                modifier = Modifier.fillMaxWidth().testTag("clipping_sample_card_${sample.sampleNumber}")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).clickable { if (mouse != null) onSelectMouse(mouse) }
                        ) {
                            Surface(
                                color = IndigoPrimary.copy(alpha = 0.22f),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, IndigoPrimary)
                            ) {
                                Text(
                                    "#${sample.sampleNumber}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFont),
                                    color = IndigoLight,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Column {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        sample.toeIdSnapshot.ifBlank { "未编号" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = IndigoLight
                                    )
                                    if (isDup) StatusPill("重号", AmberAccent)
                                    StatusPill(sample.cageIdSnapshot, EmeraldAccent)
                                    if (sample.litterIdSnapshot.isNotBlank()) {
                                        StatusPill("窝:${sample.litterIdSnapshot}", IndigoPrimary)
                                    }
                                }
                                Text(
                                    "ID:${sample.mouseId} · ${sample.genderSnapshot} · 待测:${geneNames.joinToString("+").ifBlank { "未指定" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.removeSampleFromBatch(activeBatch.id, sample.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "从批次移除（不重排编号）", tint = TextMuted)
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        var editing by remember(sample.id) { mutableStateOf(false) }
                        TextButton({ editing = !editing }) { Text(sample.clipStatus + " · " + if (editing) "收起" else "登记异常") }
                        if (editing || sample.clipStatus != GenotypingStatuses.CLIP_CLIPPED) GenotypingStatuses.ALL_CLIP_STATUSES.forEach { st ->
                            val selected = sample.clipStatus == st
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.updateSampleClipStatus(sample.id, st) },
                                label = { Text(st) },
                                modifier = Modifier.testTag("clip_status_${sample.sampleNumber}_$st")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAppendDialog) {
        val existingSet = batchSamples.map { it.mouseId.uppercase() }.toSet()
        val candidates = remember(colony, activeBatch) {
            val alive = colony.mice.filter { isMouseAlive(it.status) && it.id.uppercase() !in existingSet }
            if (colony.auditLogs.none { it.id == "PLAN-${activeBatch.id}" }) alive else {
                val ids = colony.planMice(alive.map { it.id }.toSet()).filter { p ->
                    p.pending.any { it in activeBatch.selectedGeneIds }
                }.map { it.id }.toSet()
                alive.filter { it.id in ids }
            }
        }
        val toAdd = remember { mutableStateListOf<String>() }

        AlertDialog(
            onDismissRequest = { showAppendDialog = false },
            title = { Text("追加小鼠到 ${activeBatch.batchCode}（从 #${activeBatch.nextSampleNumber} 起顺延编号）") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (candidates.isEmpty()) {
                        Text("没有可追加的待测小鼠。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    } else {
                        candidates.take(40).forEach { m ->
                            val checked = m.id in toAdd
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (checked) toAdd.remove(m.id) else toAdd.add(m.id)
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { if (it) toAdd.add(m.id) else toAdd.remove(m.id) })
                                Text("${mousePrimaryLabel(m)} · ${CageIdentity.labelFor(colony.cages, m.cageId)} · ${m.genotype}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addSamplesToBatch(activeBatch.id, toAdd.toList(), activeBatch.selectedGeneIds)
                        showAppendDialog = false
                    },
                    enabled = toAdd.isNotEmpty()
                ) { Text("确认已剪尾并追加 (${toAdd.size})") }
            },
            dismissButton = { TextButton(onClick = { showAppendDialog = false }) { Text("取消") } }
        )
    }
}

// ===== Tab 4: PCR 检测任务与自动配液计算 =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PcrTasksTab(
    colony: ColonySnapshot,
    activeBatch: GenotypingBatch?,
    viewModel: MainViewModel,
    onGoToGelWorkbench: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingMixCsv by remember { mutableStateOf<Pair<String, String>?>(null) }

    val mixCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val payload = pendingMixCsv
        if (uri != null && payload != null) {
            writeGenotypingTextToUri(context, uri, payload.second)
            viewModel.showNotice("PCR 配液单 CSV 已导出")
        }
        pendingMixCsv = null
    }

    if (activeBatch == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                title = "请先选择鉴定批次",
                subtitle = "在顶部切换或新建鉴定批次后，即可创建分基因 PCR 检测任务",
                icon = Icons.Rounded.Science
            )
        }
        return
    }

    val batchSamples = remember(colony.genotypingSamples, activeBatch.id) {
        colony.genotypingSamples.filter { it.batchId == activeBatch.id }.sortedBy { it.sampleNumber }
    }
    val batchTasks = remember(colony.pcrTasks, activeBatch.id) {
        colony.pcrTasks.filter { it.batchId == activeBatch.id }.sortedByDescending { it.createdAt }
    }
    val genesById = remember(colony.genes) { colony.genes.associateBy { it.id } }
    val versionsById = remember(colony.geneAssayVersions) { colony.geneAssayVersions.associateBy { it.id } }

    // New task builder state
    var selectedGeneId by remember(activeBatch.id, colony.genes) {
        mutableStateOf(activeBatch.selectedGeneIds.firstOrNull() ?: colony.genes.firstOrNull()?.id.orEmpty())
    }
    var gelFormatWells by remember { mutableIntStateOf(25) }
    var taskName by remember { mutableStateOf("") }
    var operator by remember(activeBatch.id) { mutableStateOf(activeBatch.operator) }
    val pinned = remember(colony.auditLogs, activeBatch.id) {
        colony.auditLogs.firstOrNull { it.id == "PLAN-${activeBatch.id}" }?.let {
            runCatching { org.json.JSONObject(it.details).getJSONObject("versions") }.getOrElse { org.json.JSONObject() }
        }
    }
    val planned = pinned != null
    val eligible = remember(batchSamples, selectedGeneId, planned) {
        batchSamples.filter { !planned || selectedGeneId in it.recommendedGeneIds }
    }
    val chosenSampleIds = remember(activeBatch.id, eligible, selectedGeneId) {
        mutableStateListOf<String>().apply {
            addAll(eligible.filter { it.clipStatus == GenotypingStatuses.CLIP_CLIPPED }.map { it.id })
        }
    }

    // Override dialog state: Triple(task, line, isControlSystem)
    var overrideTarget by remember { mutableStateOf<Triple<PCRTask, PcrMixLineSnapshot, Boolean>?>(null) }
    // Edit task sample subset dialog
    var editingTaskSamples by remember { mutableStateOf<PCRTask?>(null) }

    val selectedGene = genesById[selectedGeneId] ?: colony.genes.firstOrNull()
    val selectedVersion = selectedGene?.let { versionsById[pinned?.optString(it.id) ?: it.currentVersionId] }
    val liveCalc = remember(chosenSampleIds.size, gelFormatWells) {
        PcrMixCalculator.calculateSummary(chosenSampleIds.size, gelFormatWells)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("创建 PCR 检测任务 · ${activeBatch.batchCode}", style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                    Text("支持多基因分批上样、单任务补测/重做及不同排胶规格（25 孔 / 27 孔）实时计算。", style = MaterialTheme.typography.labelSmall, color = TextSecondary)

                    Text("1. 选择目标基因", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val candidateGenes = (activeBatch.selectedGeneIds.mapNotNull { genesById[it] } + (if (planned) emptyList() else colony.genes)).distinctBy { it.id }
                        candidateGenes.forEach { g ->
                            FilterChip(
                                selected = selectedGeneId == g.id,
                                onClick = { selectedGeneId = g.id },
                                label = { Text(g.shortName.ifBlank { g.name }) },
                                modifier = Modifier.testTag("pcr_gene_chip_${g.id}")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = taskName,
                            onValueChange = { taskName = it },
                            label = { Text("任务名称（可选）") },
                            placeholder = { Text("${activeBatch.batchCode} · ${selectedGene?.shortName ?: ""}") },
                            modifier = Modifier.weight(1.4f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = operator,
                            onValueChange = { operator = it },
                            label = { Text("实验员") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    Text("2. 凝胶孔数规格（自动计算公式参数 H）", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PcrMixCalculator.SUPPORTED_GEL_FORMATS.sorted().forEach { wells ->
                            FilterChip(
                                selected = gelFormatWells == wells,
                                onClick = { gelFormatWells = wells },
                                label = { Text("$wells 孔/排 (每排最多 ${wells - 2} 样本)") },
                                modifier = Modifier.testTag("gel_format_${wells}_chip")
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("3. 选择本任务上样样本（S = ${chosenSampleIds.size}）", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                chosenSampleIds.clear()
                                chosenSampleIds.addAll(eligible.filter { it.clipStatus == GenotypingStatuses.CLIP_CLIPPED }.map { it.id })
                            }) { Text("仅已剪尾") }
                            TextButton(onClick = {
                                chosenSampleIds.clear()
                                chosenSampleIds.addAll(eligible.filter { it.clipStatus != GenotypingStatuses.CLIP_LOST }.map { it.id })
                            }) { Text("全选有效") }
                            TextButton(onClick = { chosenSampleIds.clear() }) { Text("清空") }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        eligible.forEach { s ->
                            val isChosen = s.id in chosenSampleIds
                            FilterChip(
                                selected = isChosen,
                                onClick = { if (isChosen) chosenSampleIds.remove(s.id) else chosenSampleIds.add(s.id) },
                                label = { Text("#${s.sampleNumber} ${s.toeIdSnapshot.ifBlank { s.mouseId.takeLast(4) }}") }
                            )
                        }
                    }

                    // Live formula preview
                    Surface(
                        color = if (liveCalc.isValid) SlateSurfaceVariant else RoseError.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, if (liveCalc.isValid) SlateBorder else RoseError)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!liveCalc.isValid) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = RoseError, modifier = Modifier.size(18.dp))
                                    Text(liveCalc.blockReason, style = MaterialTheme.typography.labelMedium, color = RoseError)
                                }
                            } else {
                                Text(
                                    "自动配液预览：S=${liveCalc.sampleCount} · H=${liveCalc.gelFormatWells} · 每排样本上限 P=${liveCalc.samplesPerRow}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IndigoLight
                                )
                                Text(
                                    "排数 ${liveCalc.rowsNeeded} | 阳性 ${liveCalc.positiveControls} | 阴性 ${liveCalc.negativeControls} | 损耗 ${liveCalc.lossReactions} | 总配液 ${liveCalc.totalReactions} 份",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                                    color = EmeraldAccent
                                )
                                if (selectedVersion != null) {
                                    Text("绑定方案版本：${selectedVersion.versionLabel}（${selectedVersion.bandsSummary()}）", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val g = selectedGene ?: return@Button
                            scope.launch {
                                viewModel.createPcrTask(
                                    batchId = activeBatch.id,
                                    name = taskName,
                                    geneId = g.id,
                                    sampleIds = chosenSampleIds.toList(),
                                    gelFormatWells = gelFormatWells,
                                    operator = operator,
                                    experimentDate = todayIso(),
                                    notes = ""
                                ).onSuccess { created ->
                                    taskName = ""
                                    if (activeBatch.selectedGeneIds.all { gene -> gene == created.geneId || batchTasks.any { it.geneId == gene } })
                                        onGoToGelWorkbench(created.id)
                                }
                            }
                        },
                        enabled = selectedGene != null && liveCalc.isValid,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("create_pcr_task_btn")
                    ) {
                        Text("创建 PCR 任务并生成配液体系")
                    }
                }
            }
        }

        if (batchTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "当前批次尚未创建 PCR 任务",
                    subtitle = "请在上方选择目标基因与待测样本后生成配液方案",
                    icon = Icons.Rounded.Science
                )
            }
        }

        items(batchTasks, key = { it.id }) { task ->
            val calc = task.calculation

            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                modifier = Modifier.fillMaxWidth().testTag("pcr_task_card_${task.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(task.name, style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                                StatusPill(task.assayVersionLabel, EmeraldAccent)
                            }
                            Text(
                                "基因:${task.geneName} · 类型:${task.assayType} · 日期:${task.experimentDate} · 操作人:${task.operator}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        StatusPill(task.status, IndigoPrimary)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("S=${calc.sampleCount}", IndigoPrimary)
                        StatusPill("${calc.gelFormatWells}孔·${calc.rowsNeeded}排", IndigoPrimary)
                        StatusPill("Pos=${calc.positiveControls} / Neg=${calc.negativeControls}", AmberAccent)
                        if (calc.formulaVersion >= 2) {
                            StatusPill("损耗=${calc.lossReactions}", AmberAccent)
                        } else {
                            StatusPill("历史公式 · Ladder=${calc.ladderLanes}", AmberAccent)
                        }
                        StatusPill("配液 ${calc.totalReactions} 份", EmeraldAccent)
                    }

                    if (calc.formulaVersion >= 2) {
                        Text("Marker 在胶图工作台手动设置，不计入 PCR 配液。", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    } else {
                        Text("历史任务保留原配液快照；修改样本或凝胶规格时才按新公式重算。", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }

                    // Toggle format or edit sample set live
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("切换规格：", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        PcrMixCalculator.SUPPORTED_GEL_FORMATS.sorted().forEach { w ->
                            FilterChip(
                                selected = task.gelFormatWells == w,
                                onClick = { if (task.gelFormatWells != w) viewModel.recalculateOrOverridePcrTask(task.id, gelFormatWells = w) },
                                label = { Text("${w}孔") }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { editingTaskSamples = task }) { Text("调整样本(${task.sampleIds.size})") }
                    }

                    // Primary system snapshot + structured program table + mix calculation
                    var expanded by remember(task.id) { mutableStateOf(false) }
                    TextButton({ expanded = !expanded }) { Text(if (expanded) "收起程序和配液体系" else "展开程序和配液体系") }
                    if (expanded) {
                    PcrSystemSnapshotAndMixSection(
                        snapshot = task.recipeSnapshot,
                        calc = calc,
                        isControlSystem = false,
                        onOverrideLine = { line -> overrideTarget = Triple(task, line, false) }
                    )

                    // Dual-system WT Internal Control snapshot + mix calculation (when present)
                    task.controlRecipeSnapshot?.let { ctrlSnap ->
                        HorizontalDivider(color = IndigoPrimary.copy(alpha = 0.4f))
                        PcrSystemSnapshotAndMixSection(
                            snapshot = ctrlSnap,
                            calc = calc,
                            isControlSystem = true,
                            onOverrideLine = { line -> overrideTarget = Triple(task, line, true) }
                        )
                    }

                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val csv = GenotypingSheetFormatter.batchMix(activeBatch, batchTasks, batchSamples)
                                pendingMixCsv = "${activeBatch.batchCode}_全部配液单.csv" to csv
                                mixCsvLauncher.launch("${activeBatch.batchCode}_全部配液单.csv")
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("导出全批配液单")
                        }
                        Button(
                            onClick = { onGoToGelWorkbench(task.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_gel_workbench_${task.id}")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("胶图判读 ->")
                        }
                    }
                }
            }
        }
    }

    overrideTarget?.let { (task, line, isControlSystem) ->
        var actualText by remember { mutableStateOf(line.actualVolumeUl.toString()) }
        var reasonText by remember { mutableStateOf(line.overrideReason) }
        AlertDialog(
            onDismissRequest = { overrideTarget = null },
            title = { Text("微调${if (isControlSystem) "[WT内参]" else ""}实际配液量 · ${line.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("自动计算基准值：${line.calculatedVolumeUl} ${line.unit}（将永久保留作对照）", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    OutlinedTextField(
                        value = actualText,
                        onValueChange = { actualText = it },
                        label = { Text("实际配置用量 (${line.unit})") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = reasonText,
                        onValueChange = { reasonText = it },
                        label = { Text("调整原因（如：补偿加样损耗 / 枪头挂壁）*") },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val v = actualText.toDoubleOrNull() ?: return@Button
                        val reason = reasonText.trim().ifBlank { "实验员手动微调" }
                        val key = if (isControlSystem) "CONTROL::${line.name}" else line.name
                        viewModel.recalculateOrOverridePcrTask(
                            taskId = task.id,
                            overrides = mapOf(key to MixOverrideInput(v, reason, task.operator))
                        )
                        overrideTarget = null
                    },
                    enabled = actualText.toDoubleOrNull() != null
                ) { Text("保存调整") }
            },
            dismissButton = { TextButton(onClick = { overrideTarget = null }) { Text("取消") } }
        )
    }

    editingTaskSamples?.let { task ->
        val tempIds = remember { mutableStateListOf<String>().apply { addAll(task.sampleIds) } }
        AlertDialog(
            onDismissRequest = { editingTaskSamples = null },
            title = { Text("调整任务上样样本 · ${task.name}") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    batchSamples.filter { !planned || task.geneId in it.recommendedGeneIds || it.id in task.sampleIds }.forEach { s ->
                        val checked = s.id in tempIds
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (checked) tempIds.remove(s.id) else tempIds.add(s.id)
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { if (it) tempIds.add(s.id) else tempIds.remove(s.id) })
                            Text("#${s.sampleNumber} ${s.toeIdSnapshot.ifBlank { "未编号" }} (${s.cageIdSnapshot}) · ${s.clipStatus}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.recalculateOrOverridePcrTask(taskId = task.id, sampleIds = tempIds.toList())
                        editingTaskSamples = null
                    },
                    enabled = tempIds.isNotEmpty()
                ) { Text("更新并重算 (${tempIds.size})") }
            },
            dismissButton = { TextButton(onClick = { editingTaskSamples = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun PcrSystemSnapshotAndMixSection(
    snapshot: PcrRecipeSnapshot,
    calc: PcrCalculationSummary,
    isControlSystem: Boolean,
    onOverrideLine: (PcrMixLineSnapshot) -> Unit
) {
    val commonItems = snapshot.items.filter { it.isCommonMasterMix }
    val independentItems = snapshot.items.filter { !it.isCommonMasterMix }
    val accentColor = if (isControlSystem) AmberAccent else IndigoLight

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusPill(
            "${snapshot.systemTitle}（单管 ${snapshot.totalVolumeUl} μL）",
            if (isControlSystem) AmberAccent else IndigoPrimary
        )

        Surface(color = SlateSurfaceVariant, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, SlateBorder)) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (snapshot.primerSummary.isNotBlank()) {
                    Text("引物：${snapshot.primerSummary}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont))
                }
                if (snapshot.programStages.isEmpty() && snapshot.pcrProgram.isNotBlank()) {
                    Text("PCR 程序：${snapshot.pcrProgram}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                if (!isControlSystem && snapshot.expectedBandsSummary.isNotBlank()) {
                    Text("预期条带：${snapshot.expectedBandsSummary}", style = MaterialTheme.typography.labelSmall, color = AmberAccent)
                }
            }
        }

        if (snapshot.programStages.isNotEmpty()) {
            PcrProgramPreviewTableCard(
                title = "${snapshot.systemTitle} · PCR 扩增程序",
                rows = PcrProgramFormatter.toPreviewRows(snapshot.programStages)
            )
        }

        Text("公共混合体系（Common Master Mix · × N_total = ${calc.totalReactions}）", style = MaterialTheme.typography.labelLarge, color = accentColor)
        commonItems.forEach { line ->
            MixLineRow(line = line, onOverride = { onOverrideLine(line) })
        }

        if (independentItems.isNotEmpty()) {
            Text("单管独立添加试剂（共 ${calc.sampleCount + calc.positiveControls + calc.negativeControls} 管）", style = MaterialTheme.typography.labelLarge, color = AmberAccent)
            independentItems.forEach { line ->
                MixLineRow(line = line, onOverride = { onOverrideLine(line) })
            }
        }
    }
}

@Composable
private fun MixLineRow(
    line: PcrMixLineSnapshot,
    onOverride: () -> Unit
) {
    Surface(
        color = SlateSurface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, if (line.isOverridden) AmberAccent.copy(alpha = 0.6f) else SlateBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(line.name, style = MaterialTheme.typography.bodySmall)
                Text(
                    "单管 ${line.singleRxnVolumeUl} ${line.unit} × ${line.reactionMultiplier} = 计算 ${line.calculatedVolumeUl} ${line.unit}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                    color = TextSecondary
                )
                if (line.isOverridden) {
                    Text(
                        "手动调整实配：${line.actualVolumeUl} ${line.unit}（原因：${line.overrideReason}）",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberAccent
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${line.actualVolumeUl} ${line.unit}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFont),
                    color = if (line.isOverridden) AmberAccent else EmeraldAccent
                )
                IconButton(onClick = onOverride, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "微调实际用量", tint = IndigoLight, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
