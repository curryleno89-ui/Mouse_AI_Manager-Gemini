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
