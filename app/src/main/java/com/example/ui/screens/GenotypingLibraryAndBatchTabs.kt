package com.example.ui.screens
import androidx.compose.foundation.horizontalScroll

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.Switch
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
import com.example.data.BreedingGenotypeInference
import com.example.data.CageIdentity
import com.example.data.ColonySnapshot
import com.example.data.DataCenterExporter
import com.example.data.Gene
import com.example.data.linkedGenes
import com.example.data.GeneAssayVersion
import com.example.data.InferenceStatus
import com.example.data.Mouse
import com.example.data.ParentalInheritanceEngine
import com.example.data.PcrProgramFormatter
import com.example.data.computeZoneDuplicateMouseIds
import com.example.data.formatMouseDisambiguationHint
import com.example.data.isZoneDuplicateMouse
import com.example.data.isMouseAlive
import com.example.data.mousePrimaryLabel
import com.example.data.normalizeLitterId
import com.example.data.todayIso
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MonoFont
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

// ===== Tab 1: 基因库管理与方案版本控制 =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneLibraryTab(
    colony: ColonySnapshot,
    viewModel: MainViewModel
) {
    var editingPair by remember { mutableStateOf<Pair<Gene?, GeneAssayVersion?>?>(null) }
    var historyGene by remember { mutableStateOf<Gene?>(null) }
    var search by remember { mutableStateOf("") }

    val versionsById = remember(colony.geneAssayVersions) {
        colony.geneAssayVersions.associateBy { it.id }
    }
    val versionsByGene = remember(colony.geneAssayVersions) {
        colony.geneAssayVersions.groupBy { it.geneId }.mapValues { (_, list) ->
            list.sortedByDescending { it.versionNumber }
        }
    }
    val filteredGenes = remember(colony.genes, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) colony.genes
        else colony.genes.filter {
            it.name.lowercase().contains(q) ||
                it.shortName.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { com.example.ui.components.StrainLibrary(colony, viewModel) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("实验室基因库与 PCR 检测方案", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "共 ${colony.genes.size} 个基因 · 每次调整方案自动归档新版本，历史实验保留完整快照",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Button(
                    onClick = { editingPair = null to null },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_gene_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("新增基因")
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("搜索基因名称、简称或说明...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "搜索基因") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("gene_library_search_input")
            )
        }

        if (filteredGenes.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "暂无匹配基因项目",
                    subtitle = "可点击右上角「新增基因」配置预期条带、判读规则与 PCR 反应体系",
                    icon = Icons.Rounded.Science
                )
            }
        }

        items(filteredGenes, key = { it.id }) { gene ->
            val currentVer = versionsById[gene.currentVersionId] ?: versionsByGene[gene.id]?.firstOrNull()
            val allVers = versionsByGene[gene.id].orEmpty()

            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                modifier = Modifier.fillMaxWidth().testTag("gene_card_${gene.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    gene.shortName.ifBlank { gene.name },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = IndigoLight
                                )
                                StatusPill(gene.effectiveAssayTypeDisplay(), IndigoPrimary)
                                if (currentVer != null) {
                                    StatusPill(currentVer.versionLabel, EmeraldAccent)
                                }
                            }
                            if (gene.name != gene.shortName) {
                                Text(gene.name, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                        Row {
                            IconButton(
                                onClick = { historyGene = gene },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = "查看检测方案版本历史", tint = TextSecondary)
                            }
                            IconButton(
                                onClick = { editingPair = gene to currentVer },
                                modifier = Modifier.size(48.dp).testTag("edit_gene_${gene.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "编辑基因检测方案", tint = IndigoLight)
                            }
                        }
                    }

                    if (gene.description.isNotBlank()) {
                        Text(gene.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }

                    if (currentVer != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            currentVer.expectedBands.forEach { b ->
                                StatusPill(b.formattedLabel(), AmberAccent)
                            }
                            currentVer.allInterpretationOptions().forEach { opt ->
                                StatusPill("判读: $opt", EmeraldAccent)
                            }
                            if (currentVer.legacyProgramNeedsReview) {
                                StatusPill("旧程序文本待确认", AmberAccent)
                            }
                        }

                        Surface(
                            color = SlateSurfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, SlateBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val effectivePrimers = currentVer.effectivePrimers()
                                if (effectivePrimers.isNotEmpty()) {
                                    effectivePrimers.forEach { p ->
                                        Text(
                                            "引物 ${p.displaySummary()}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont)
                                        )
                                    }
                                }
                                val stagesText = PcrProgramFormatter.toReadableText(currentVer.effectiveProgramStages())
                                    .ifBlank { currentVer.pcrProgram }
                                Text(
                                    "Tm: ${currentVer.tm}℃ · 程序: ${stagesText.ifBlank { "未设置" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IndigoLight
                                )
                                val effItems = currentVer.effectiveRecipeItems()
                                val commonSum = effItems.filter { it.isCommonMasterMix }.sumOf { it.singleRxnVolumeUl }
                                val indepSum = effItems.filter { !it.isCommonMasterMix }.sumOf { it.singleRxnVolumeUl }
                                Text(
                                    "单反应体系(${currentVer.totalVolumeUl} μL${if (currentVer.autoCalcWater) " · 自动ddH₂O" else ""})：公共 Mix ${String.format("%.1f", commonSum)} μL + 独立模板 ${String.format("%.1f", indepSum)} μL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                if (gene.isDualSystem()) {
                                    val ctrlProgram = PcrProgramFormatter.toReadableText(currentVer.controlProgramStages)
                                        .ifBlank { currentVer.controlPcrProgram }
                                    val ctrlItems = currentVer.effectiveControlRecipeItems()
                                    Text(
                                        "WT 内参体系(${currentVer.controlTotalVolumeUl} μL · ${currentVer.controlPrimers.size}引物 · ${ctrlItems.size}组分)：${ctrlProgram.ifBlank { "未配置独立程序" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberAccent
                                    )
                                }
                                Text(
                                    "阳性对照：${currentVer.positiveControlInfo.ifBlank { "未填写" }} | 阴性对照：${currentVer.negativeControlInfo.ifBlank { "未填写" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("历史方案版本：${allVers.size} 版", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        if (gene.defaultNotes.isNotBlank()) {
                            Text("· ${gene.defaultNotes}", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    editingPair?.let { (gene, ver) ->
        GeneEditorDialog(
            existingGene = gene,
            existingVersion = ver,
            allGenes = colony.genes,
            allVersions = colony.geneAssayVersions,
            onDismiss = { editingPair = null },
            onSave = { g, v, createNewVer ->
                viewModel.saveGeneAndVersion(g, v, createNewVer)
                editingPair = null
            }
        )
    }

    historyGene?.let { gene ->
        val versions = versionsByGene[gene.id].orEmpty()
        AlertDialog(
            onDismissRequest = { historyGene = null },
            title = { Text("${gene.shortName} · 检测方案版本历史") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("修改检测方案会自动生成新版本，已完成的历史 PCR 任务仍保留原方案快照。", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    versions.forEach { v ->
                        val isCurrent = v.id == gene.currentVersionId
                        Card(
                            colors = CardDefaults.cardColors(containerColor = if (isCurrent) IndigoPrimary.copy(alpha = 0.16f) else SlateSurfaceContainer),
                            border = BorderStroke(1.dp, if (isCurrent) IndigoPrimary else SlateBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${v.versionLabel} (#${v.versionNumber})", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                                    if (isCurrent) {
                                        StatusPill("当前启用", EmeraldAccent)
                                    } else {
                                        TextButton(onClick = { viewModel.activateGeneVersion(gene.id, v.id); historyGene = null }) {
                                            Text("设为当前")
                                        }
                                    }
                                }
                                Text("条带：${v.bandsSummary()}", style = MaterialTheme.typography.labelSmall)
                                Text("判读选项：${v.allInterpretationOptions().joinToString(" / ")}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text("创建时间：${v.createdAt.take(16)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyGene = null }) { Text("关闭") } }
        )
    }
}

// ===== Tab 2: 新建鉴定批次 + 多维选鼠 + 亲本自动识别检测基因 =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewGenotypingBatchTab(
    colony: ColonySnapshot,
    selectedZone: String,
    viewModel: MainViewModel,
    onBatchCreated: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var batchCode by remember { mutableStateOf("") }
    var batchName by remember { mutableStateOf("") }
    var batchDate by remember { mutableStateOf(todayIso()) }
    var operator by remember { mutableStateOf(colony.settings.defaultOperator.ifBlank { "实验员" }) }
    var notes by remember { mutableStateOf("") }

    LaunchedEffect(colony.genotypingBatches.size) {
        if (batchCode.isBlank()) {
            batchCode = viewModel.allocateNextBatchCode()
        }
    }

    // Filters
    var searchQuery by remember { mutableStateOf("") }
    var rackFilter by remember { mutableStateOf("全部") }
    var cageFilter by remember { mutableStateOf("全部") }
    var litterFilter by remember { mutableStateOf("全部") }
    val entries = remember(colony.auditLogs) {
        colony.auditLogs.filter { it.eventType == com.example.data.ActionType.WEAN_LITTER && it.status == "SUCCESS" }
            .sortedByDescending { it.timestamp }
    }
    val sheets = remember(colony.auditLogs) { com.example.data.weaningSheets(colony.auditLogs) }
    var source by remember { mutableStateOf<String?>(if (viewModel.openWeanedSelection) viewModel.selectedWeaningSheet ?: "recent" else null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.openWeanedSelection = false }
    val sourceIds = when (source) {
        "recent" -> viewModel.weanedIds.toSet()
        "pool" -> entries.flatMap { it.targetMice }.toSet()
        else -> sheets.find { it.id == source }?.mice?.toSet() ?: entries.find { it.id == source }?.targetMice.orEmpty().toSet()
    }
    val usedIds = remember(colony.genotypingSamples) { colony.genotypingSamples.map { it.mouseId }.toSet() }
    var hideUsed by remember { mutableStateOf(false) }
    fun switchSource(id: String) {
        source = id
        litterFilter = "全部"
        cageFilter = "全部"
        rackFilter = "全部"
        searchQuery = ""
    }
    var onlyPendingGenotype by remember { mutableStateOf(true) }

    val selectedMouseIds = remember { mutableStateListOf<String>() }
    val manualGeneOverrides = remember { mutableStateMapOf<String, Boolean>() } // geneId -> forced selected
    val inferenceSelectionState = remember { mutableStateMapOf<String, Boolean>() } // "${mouseId}_${geneId}" -> checked

    val duplicateToeKeys = remember(colony.mice) { computeZoneDuplicateMouseIds(colony.mice) }
    val versionsById = remember(colony.geneAssayVersions) { colony.geneAssayVersions.associateBy { it.id } }
    val cagesById = remember(colony.cages) { colony.cages.associateBy { it.id.uppercase() } }
    val littersById = remember(colony.litters) { colony.litters.associateBy { normalizeLitterId(it.id).uppercase() } }
    val miceById = remember(colony.mice) { colony.mice.associateBy { it.id.uppercase() } }

    val aliveZoneMice = remember(colony.mice, selectedZone) {
        colony.mice.filter { m ->
            isMouseAlive(m.status) && (selectedZone == "全部分区" || m.zone == selectedZone)
        }
    }
    val rackOptions = remember(aliveZoneMice, cagesById) {
        listOf("全部") + aliveZoneMice.mapNotNull { m ->
            val cage = cagesById[m.cageId.uppercase()]
            val r = cage?.rackCode?.ifBlank { DataCenterExporter.resolveCagePlacement(cage).rackNo } ?: ""
            r.takeIf { it.isNotBlank() }
        }.distinct().sorted()
    }
    val cageOptions = remember(aliveZoneMice) {
        listOf("全部") + aliveZoneMice.map { it.cageId }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val litterOptions = remember(aliveZoneMice) {
        listOf("全部") + aliveZoneMice.map { normalizeLitterId(it.litterId) }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filteredMice = remember(source, sourceIds, hideUsed, usedIds, aliveZoneMice, searchQuery, rackFilter, cageFilter, litterFilter, onlyPendingGenotype, cagesById, littersById, miceById) {
        val q = searchQuery.trim().lowercase()
        aliveZoneMice.filter { m ->
            if (hideUsed && m.id in usedIds) return@filter false
            if (source != "*" && m.id !in sourceIds && !(source == null && (q.isNotEmpty() || litterFilter != "全部" || cageFilter != "全部" || rackFilter != "全部"))) return@filter false
            if (onlyPendingGenotype && m.genotype !in setOf("", "待鉴定", "待测", "未知")) return@filter false
            val cage = cagesById[m.cageId.uppercase()]
            val rack = cage?.rackCode?.ifBlank { DataCenterExporter.resolveCagePlacement(cage).rackNo } ?: ""
            if (rackFilter != "全部" && !rack.equals(rackFilter, true)) return@filter false
            if (cageFilter != "全部" && !m.cageId.equals(cageFilter, true)) return@filter false
            val normLitter = normalizeLitterId(m.litterId)
            if (litterFilter != "全部" && !normLitter.equals(litterFilter, true)) return@filter false
            if (q.isNotEmpty()) {
                val litter = littersById[normLitter.uppercase()]
                val sireToe = litter?.sireId?.let { miceById[it.uppercase()]?.toeId ?: it } ?: ""
                val damToe = litter?.damId?.let { miceById[it.uppercase()]?.toeId ?: it } ?: ""
                val hit = m.toeId.lowercase().contains(q) ||
                    m.id.lowercase().contains(q) ||
                    (m.cageId.lowercase().contains(q) || CageIdentity.labelFor(colony.cages, m.cageId).lowercase().contains(q)) ||
                    m.litterId.lowercase().contains(q) ||
                    m.strain.lowercase().contains(q) ||
                    sireToe.lowercase().contains(q) ||
                    damToe.lowercase().contains(q)
                if (!hit) return@filter false
            }
            true
        }
    }

    // Live parental inference for currently selected mice
    val inferences = remember(selectedMouseIds.toList(), colony.mice, colony.litters, colony.genes, versionsById) {
        selectedMouseIds.flatMap { mid ->
            val mouse = miceById[mid.uppercase()] ?: return@flatMap emptyList()
            ParentalInheritanceEngine.inferForMouse(mouse, colony.mice, colony.litters, colony.genes, versionsById)
        }
    }

    val effectiveInferences = remember(inferences, inferenceSelectionState.toMap()) {
        inferences.map { inf ->
            val key = "${inf.mouseId}_${inf.geneId}"
            val chosen = inferenceSelectionState[key] ?: false
            inf.copy(selectedForTest = chosen)
        }
    }

    val linkedGeneIds = remember(selectedMouseIds.toList(), colony) {
        colony.linkedGenes(selectedMouseIds.toSet())
    }
    val recommendedGeneIds = remember(effectiveInferences, manualGeneOverrides.toMap(), colony.genes) {
        val fromInferences = effectiveInferences.filter { it.selectedForTest && it.geneId.isNotBlank() }.map { it.geneId }
        val fromManual = colony.genes.filter { manualGeneOverrides[it.id] == true }.map { it.id }
        val excludedManual = manualGeneOverrides.filterValues { !it }.keys
        ((fromInferences + fromManual).distinct()).filter { it !in excludedManual }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("步骤 1 · 新建鉴定批次信息", style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batchCode,
                            onValueChange = { batchCode = it },
                            label = { Text("批次编号") },
                            modifier = Modifier.weight(1f).testTag("new_batch_code_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = batchDate,
                            onValueChange = { batchDate = it },
                            label = { Text("鉴定日期") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batchName,
                            onValueChange = { batchName = it },
                            label = { Text("批次名称（选填）") },
                            placeholder = { Text("如：240/241 窝断奶筛选") },
                            modifier = Modifier.weight(1.4f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = operator,
                            onValueChange = { operator = it },
                            label = { Text("操作人") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("批次备注") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }

        // Mouse filter & multi-select
        item {
            ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("步骤 2 · 选择需要鉴定的小鼠（已选 ${selectedMouseIds.size} 只）", style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = {
                                filteredMice.forEach { if (it.id !in selectedMouseIds) selectedMouseIds.add(it.id) }
                            }) { Text("全选当前") }
                            if (selectedMouseIds.isNotEmpty()) {
                                TextButton(onClick = { selectedMouseIds.clear() }) { Text("清空") }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("按剪趾号 / 内部ID / 笼号 / 窝号 / 亲本搜索...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("batch_mouse_search_input")
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = onlyPendingGenotype,
                            onClick = { onlyPendingGenotype = !onlyPendingGenotype },
                            label = { Text("仅看未鉴定小鼠") }
                        )
                        if (rackOptions.size > 1) {
                            rackOptions.forEach { r ->
                                FilterChip(
                                    selected = rackFilter == r,
                                    onClick = { rackFilter = r },
                                    label = { Text(if (r == "全部") "全部架" else "${r}架") }
                                )
                            }
                        }
                    }

                    Text("剪尾样本汇总 · 按实际已提取 DNA 的样本勾选，可跨表累加。建卡不代表已提取。")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(source == "pool", { switchSource("pool") }, { Text("全部离乳样本") })
                        FilterChip(hideUsed, { hideUsed = !hideUsed }, { Text("隐藏已入批") })
                        sheets.forEach { sheet ->
                            FilterChip(source == sheet.id, { switchSource(sheet.id) }, {
                                Text(sheet.label + " · 已建卡 " + sheet.mice.size + " 只")
                            })
                        }
                    }
                    Text("当前筛选 " + filteredMice.size + " 只 · 受分区和待鉴定筛选限制")
                    if (selectedMouseIds.isNotEmpty()) {
                        Text("已选（含其他表）：" + selectedMouseIds.joinToString { id ->
                            val m = miceById[id.uppercase()]
                            (m?.toeId?.ifBlank { "未编号" } ?: "缺失") + " [" + id + "]"
                        })
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (viewModel.weanedIds.isNotEmpty()) FilterChip(source == "recent", { source = "recent" }, { Text("本次离乳") })
                        FilterChip(source == "*", { source = if (source == "*") null else "*" }, { Text("全部小鼠") })
                        entries.forEach { log ->
                            FilterChip(source == log.id, {
                                source = if (source == log.id) null else log.id
                                litterFilter = "全部"
                                cageFilter = "全部"
                                rackFilter = "全部"
                                searchQuery = ""
                            }, { Text(log.timestamp.take(16) + " · 窝 " + log.targetLitter + " · " + log.targetMice.size + "只") })
                        }
                    }
                    if (cageOptions.size > 1 || litterOptions.size > 1) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            cageOptions.forEach { c ->
                                FilterChip(selected = cageFilter == c, onClick = { cageFilter = c }, label = { Text(if (c == "全部") "全部笼" else "笼:${CageIdentity.labelFor(colony.cages, c)}") })
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            litterOptions.forEach { l ->
                                FilterChip(selected = litterFilter == l, onClick = { source = null; litterFilter = l }, label = { Text(if (l == "全部") "全部窝" else "窝:$l") })
                            }
                        }
                    }
                }
            }
        }

        items(filteredMice, key = { it.id }) { mouse ->
            val checked = mouse.id in selectedMouseIds
            val isDup = isZoneDuplicateMouse(mouse, duplicateToeKeys)
            val litter = littersById[normalizeLitterId(mouse.litterId).uppercase()]
            val sireLabel = litter?.sireId?.let { sid -> miceById[sid.uppercase()]?.let { "${mousePrimaryLabel(it)}(${it.genotype})" } ?: sid } ?: "未关联"
            val damLabel = litter?.damId?.let { did -> miceById[did.uppercase()]?.let { "${mousePrimaryLabel(it)}(${it.genotype})" } ?: did } ?: "未关联"

            Surface(
                color = if (checked) IndigoPrimary.copy(alpha = 0.14f) else SlateSurfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, if (checked) IndigoPrimary else SlateBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (checked) selectedMouseIds.remove(mouse.id) else selectedMouseIds.add(mouse.id)
                    }
                    .testTag("select_mouse_row_${mouse.id}")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { if (it) { if (!checked) selectedMouseIds.add(mouse.id) } else selectedMouseIds.remove(mouse.id) }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(mousePrimaryLabel(mouse), style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                            if (isDup) StatusPill("重号需区分", AmberAccent)
                            StatusPill(CageIdentity.labelFor(colony.cages, mouse.cageId), EmeraldAccent)
                            if (mouse.litterId.isNotBlank()) StatusPill("窝:${mouse.litterId}", IndigoPrimary)
                        }
                        Text(
                            if (isDup) formatMouseDisambiguationHint(mouse) else "ID:${mouse.id} · ${mouse.gender} · 品系:${mouse.strain} · 现基因型:${mouse.genotype}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            "亲本：♂$sireLabel × ♀$damLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // Parental inference & gene confirmation section
        item {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = SlateSurfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = AmberAccent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("步骤 3 · 亲本推断仅供参考 · 逐只人工判定", style = MaterialTheme.typography.titleMedium)
                            Text("依据所选小鼠亲本独立推断每位点，绝不混杂 ErbB4-flox 与 Villin-Cre；理论已知结果不会篡改档案。", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }

                    if (selectedMouseIds.isEmpty()) {
                        Text("请先在上方勾选至少一只待鉴定小鼠，系统将自动分析其父母本基因型并推荐待测位点。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    } else {
                        val groupedByGene = effectiveInferences.groupBy { it.geneId.ifBlank { "UNDECIDED" } }
                        groupedByGene.forEach { (gid, list) ->
                            val sampleInf = list.first()
                            val hasRecommended = list.any { it.inferenceStatus == InferenceStatus.RECOMMENDED }
                            val hasUndetermined = list.any { it.inferenceStatus == InferenceStatus.UNDETERMINED }
                            val badgeColor = when {
                                hasRecommended -> IndigoPrimary
                                hasUndetermined -> AmberAccent
                                else -> EmeraldAccent
                            }
                            val badgeLabel = when {
                                hasRecommended -> "推荐检测 (${list.count { it.inferenceStatus == InferenceStatus.RECOMMENDED }} 只)"
                                hasUndetermined -> "无法自动判断 (${list.size} 只)"
                                else -> "理论已知 (${list.size} 只)"
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurfaceVariant),
                                border = BorderStroke(1.dp, SlateBorder)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(sampleInf.geneName, style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                                        StatusPill(badgeLabel, badgeColor)
                                    }
                                    list.forEach { inf ->
                                        val mouse = miceById[inf.mouseId.uppercase()]
                                        val label = mouse?.let { mousePrimaryLabel(it) } ?: inf.mouseId
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (inf.geneId.isNotBlank()) {
                                                Checkbox(
                                                    checked = inf.selectedForTest,
                                                    onCheckedChange = { inferenceSelectionState["${inf.mouseId}_${inf.geneId}"] = it }
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "$label (${inf.inferenceStatus.label})：${inf.theoreticalOutcomes.joinToString(" / ").ifBlank { "待人工定" }}",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                                Text(inf.reason, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                            }
                                        }
                                    }

                                }
                            }
                        }

                        HorizontalDivider(color = SlateBorder)
                        Text("步骤 4 · 人工确认本批次最终检测基因（可手动增减）", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            colony.genes.forEach { g ->
                                val linked = g.id in linkedGeneIds
                                val isSelected = g.id in recommendedGeneIds
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { manualGeneOverrides[g.id] = !isSelected },
                                    leadingIcon = if (isSelected) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else {
                                        { Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    },
                                    label = { Text(g.shortName.ifBlank { g.name } + if (linked) " · 品系推荐" else "") },
                                    modifier = Modifier.testTag("confirm_gene_chip_${g.id}")
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                val created = viewModel.createGenotypingBatch(
                                    batchCodeInput = batchCode,
                                    name = batchName,
                                    date = batchDate,
                                    operator = operator,
                                    notes = notes,
                                    selectedMouseIds = selectedMouseIds.toList(),
                                    selectedGeneIds = recommendedGeneIds,
                                    inferences = effectiveInferences
                                )
                                if (created != null) {
                                    viewModel.weanedIds.removeAll(selectedMouseIds.toSet())
                                    selectedMouseIds.clear()
                                    batchCode = ""
                                    batchName = ""
                                    onBatchCreated(created.id)
                                }
                            }
                        },
                        enabled = selectedMouseIds.isNotEmpty() && recommendedGeneIds.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("create_genotyping_batch_btn")
                    ) {
                        Text("确认已剪尾并生成批次（${selectedMouseIds.size} 只 · ${recommendedGeneIds.size} 个基因）")
                    }
                }
            }
        }
    }
}
