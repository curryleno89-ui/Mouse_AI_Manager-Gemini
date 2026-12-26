package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ColonySnapshot
import com.example.data.GenotypeSheetParser
import com.example.data.Mouse
import com.example.data.isMouseAlive
import com.example.data.toeMatches
import com.example.ui.MainViewModel
import com.example.ui.components.FullscreenToggleButton
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.MonoFont
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GenotypingScreen(
    colony: ColonySnapshot,
    selectedZone: String,
    viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    // 0=基因库, 1=新建鉴定, 2=鉴定批次, 3=PCR检测, 4=胶图判读, 5=鉴定历史
    var subTab by remember { mutableIntStateOf(if (viewModel.openWeanedSelection || colony.genotypingBatches.isEmpty()) 1 else 2) }
    val activeBatchId by viewModel.activeGenotypingBatchId.collectAsStateWithLifecycle()
    val activeTaskId by viewModel.activePcrTaskId.collectAsStateWithLifecycle()

    val sortedBatches = remember(colony.genotypingBatches) {
        colony.genotypingBatches.sortedByDescending { it.createdAt }
    }
    val activeBatch = remember(sortedBatches, activeBatchId) {
        sortedBatches.find { it.id == activeBatchId } ?: sortedBatches.firstOrNull()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val ready = listOf(true, true, activeBatch != null,
            activeBatch != null && (colony.genotypingSamples.any { it.batchId == activeBatch.id && it.clipStatus == com.example.data.GenotypingStatuses.CLIP_CLIPPED } || colony.pcrTasks.any { it.batchId == activeBatch.id }),
            activeBatch != null && colony.pcrTasks.any { it.batchId == activeBatch.id }, true)
        val tabs = listOf("基因库", "新建鉴定", "鉴定批次", "PCR检测", "胶图判读", "鉴定历史")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = subTab,
                edgePadding = 8.dp,
                modifier = Modifier.weight(1f)
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        text = { Text(label, color = if (ready[idx]) androidx.compose.ui.graphics.Color.Unspecified else androidx.compose.ui.graphics.Color.Gray) },
                        modifier = Modifier.testTag("genotyping_tab_$idx")
                    )
                }
            }
            if (onToggleFullscreen != null) {
                FullscreenToggleButton(
                    isFullscreen = isFullscreen,
                    onToggle = onToggleFullscreen,
                    testTag = "genotyping_fullscreen_btn",
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }

        // Active batch quick switcher strip on workflow tabs 2..4
        if (sortedBatches.isNotEmpty() && subTab in 2..4) {
            Surface(color = SlateSurfaceContainer, border = BorderStroke(1.dp, SlateBorder)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("批次：", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    sortedBatches.take(8).forEach { b ->
                        FilterChip(
                            selected = b.id == activeBatch?.id,
                            onClick = { viewModel.selectActiveGenotypingBatch(b.id) },
                            label = { Text("${b.batchCode} (${b.status})") }
                        )
                    }
                }
            }
        }

        if (!ready[subTab]) {
            Text(listOf("", "", "新建批次后可核对样本、登记异常", "确认已剪尾样本后可查看和创建任务", "创建任务后可查看胶图、映射泳道并人工判读")[subTab], Modifier.padding(16.dp))
        } else when (subTab) {
            0 -> GeneLibraryTab(colony = colony, viewModel = viewModel)
            1 -> NewGenotypingBatchTab(
                colony = colony,
                selectedZone = selectedZone,
                viewModel = viewModel,
                onSelectMouse = onSelectMouse,
                onBatchCreated = { createdId ->
                    viewModel.selectActiveGenotypingBatch(createdId)
                    subTab = 2
                }
            )
            2 -> BatchClippingTab(
                colony = colony,
                activeBatch = activeBatch,
                viewModel = viewModel,
                onSelectMouse = onSelectMouse,
                onGoToPcr = { subTab = 3 },
                onGoToNewBatch = { subTab = 1 }
            )
            3 -> PcrTasksTab(
                colony = colony,
                activeBatch = activeBatch,
                viewModel = viewModel,
                onGoToGelWorkbench = { taskId ->
                    viewModel.selectActivePcrTask(taskId)
                    subTab = 4
                }
            )
            4 -> GelInterpretationWorkbenchTab(
                colony = colony,
                activeBatch = activeBatch,
                activeTaskId = activeTaskId,
                viewModel = viewModel,
                onSelectTask = { viewModel.selectActivePcrTask(it) },
                onGoToSummaryConfirm = { subTab = 5 }
            )
            else -> GenotypingHistoryAndConfirmTab(
                colony = colony,
                activeBatch = activeBatch,
                viewModel = viewModel,
                onSelectBatch = { batchId ->
                    viewModel.selectActiveGenotypingBatch(batchId)
                    subTab = 2
                },
                onSelectMouse = onSelectMouse
            )
        }
    }
}

@Composable
internal fun BatchSheetImportTab(colony: ColonySnapshot, viewModel: MainViewModel) {
    var rawText by remember { mutableStateOf("") }
    val detectedWidth = remember(colony.mice) { GenotypeSheetParser.detectToePadWidth(colony.mice.map { it.toeId }) }
    var toePadWidthInput by remember(detectedWidth) { mutableStateOf(detectedWidth.toString()) }
    val toePadWidth = (toePadWidthInput.toIntOrNull() ?: detectedWidth).coerceIn(0, 6)
    var markCullAsDead by remember { mutableStateOf(false) }

    val parsed = remember(rawText, toePadWidth) {
        if (rawText.isBlank()) null else GenotypeSheetParser.parseGenotypeSheet(rawText, toePadWidth)
    }
    val knownLoci = remember(colony.mice) { GenotypeSheetParser.extractKnownLoci(colony.mice.map { it.genotype }) }
    val geneMapping = remember { mutableStateMapOf<String, String>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("粘贴电泳跑胶分型块批量入库", style = MaterialTheme.typography.titleMedium)
            Text("自动识别多基因分段（如 *ErbB4 / +/+: 544-548 / 处死: 561），按剪趾编号匹配唯一在养个体，重号个体会自动跳过。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        item {
            OutlinedTextField(
                value = toePadWidthInput,
                onValueChange = { toePadWidthInput = it.filter { ch -> ch.isDigit() } },
                label = { Text("剪趾编号补零位数（如 4→0544，0→原样）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("粘贴鉴定结果文本") },
                placeholder = { Text("*ErbB4\n+/+: 544, 545\nF/+: 546-548\n处死: 561") },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth().testTag("genotype_sheet_input")
            )
        }

        if (parsed != null) {
            if (parsed.genes.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("基因位点名称校准", style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                            parsed.genes.forEach { g ->
                                val mapped = geneMapping[g.rawGene] ?: GenotypeSheetParser.suggestGeneName(g.rawGene, knownLoci)
                                OutlinedTextField(
                                    value = mapped,
                                    onValueChange = { geneMapping[g.rawGene] = it },
                                    label = { Text("原表头「${g.rawGene}」→ 映射到标准位点名") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = markCullAsDead, onCheckedChange = { markCullAsDead = it })
                                Text("将「处死/条带弱」组小鼠直接设为已处死（否则标为待处死）", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            if (parsed.warnings.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = AmberAccent.copy(alpha = 0.14f)), border = BorderStroke(1.dp, AmberAccent)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            parsed.warnings.forEach { w ->
                                Text("⚠ $w", style = MaterialTheme.typography.bodySmall, color = AmberAccent)
                            }
                        }
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.5f))) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("解析预览：共 ${parsed.mice.size} 只小鼠（含处死标记 ${parsed.cullIds.size} 只）", style = MaterialTheme.typography.titleSmall, color = EmeraldAccent)
                        parsed.mice.take(15).forEach { pm ->
                            val aliveHits = colony.mice.filter { toeMatches(it.toeId, pm.toeId) && isMouseAlive(it.status) }
                            val matchBadge = when {
                                aliveHits.size > 1 -> " [重号(${aliveHits.size}只)跳过]"
                                aliveHits.isEmpty() -> " [库内未匹配]"
                                else -> ""
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(pm.toeId + matchBadge, style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFont), color = if (aliveHits.size > 1) AmberAccent else IndigoLight)
                                Text(
                                    (if (pm.combinedGenotype.isBlank()) "无结果" else pm.combinedGenotype) + (if (pm.isCull) " [处死]" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (pm.isCull) RoseError else IndigoLight
                                )
                            }
                        }
                        if (parsed.mice.size > 15) Text("… 仅展示前15条", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        val finalMap = parsed.genes.associate { g ->
                            g.rawGene to (geneMapping[g.rawGene] ?: GenotypeSheetParser.suggestGeneName(g.rawGene, knownLoci))
                        }
                        viewModel.applyGenotypeSheetImport(parsed, finalMap, markCullAsDead)
                        rawText = ""
                    },
                    enabled = parsed.mice.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("apply_genotype_sheet_btn")
                ) {
                    Text("确认批量写入 ${parsed.mice.size} 只基因型与处置状态")
                }
            }
        }
    }
}
