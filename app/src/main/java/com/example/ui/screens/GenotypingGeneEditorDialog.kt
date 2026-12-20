package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AssayTypeOption
import com.example.data.Gene
import com.example.data.GeneAssayVersion
import com.example.data.GeneBandSpec
import com.example.data.GenotypeComboRule
import com.example.data.GenotypingStatuses
import com.example.data.PcrDurationUnit
import com.example.data.PcrProgramFormatter
import com.example.data.PcrProgramPreviewRow
import com.example.data.PcrProgramStage
import com.example.data.PcrRecipeHelper
import com.example.data.PcrRecipeIngredient
import com.example.data.PcrStageKind
import com.example.data.PcrSystemTag
import com.example.data.PcrTempStep
import com.example.data.PrimerDirection
import com.example.data.PrimerSpec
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

private val EDITOR_TABS = listOf(
    "基本信息",
    "引物配置",
    "预期条带",
    "判读规则",
    "PCR 程序",
    "反应体系",
    "对照与备注"
)

private fun buildPrimerMirroredLabel(p: PrimerSpec): String =
    if (p.name.contains(p.direction, true)) p.name else "${p.name.ifBlank { "引物" }} (${p.direction})"

private fun extractEditableComponents(
    version: GeneAssayVersion?,
    primers: List<PrimerSpec>,
    isControl: Boolean,
    isNewGene: Boolean
): List<PcrRecipeIngredient> {
    if (isNewGene || version == null) {
        return if (isControl) {
            listOf(
                PcrRecipeIngredient("PCR Mix", 10.0, "μL", isCommonMasterMix = true),
                PcrRecipeIngredient("DNA 模板", 2.0, "μL", isCommonMasterMix = false, notes = "独立单管加入")
            )
        } else {
            PcrRecipeHelper.createDefaultNewGeneComponents()
        }
    }
    val rawItems = if (isControl) version.controlRecipeItems else version.recipeItems
    val autoWater = if (isControl) version.controlAutoCalcWater else version.autoCalcWater
    if (!autoWater) return rawItems
    val primerLabels = primers.map { buildPrimerMirroredLabel(it) }.toSet()
    return rawItems.filter { !PcrRecipeHelper.isWaterName(it.name) && it.name !in primerLabels }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneEditorDialog(
    existingGene: Gene?,
    existingVersion: GeneAssayVersion?,
    allGenes: List<Gene>,
    allVersions: List<GeneAssayVersion>,
    onDismiss: () -> Unit,
    onSave: (Gene, GeneAssayVersion, Boolean) -> Unit
) {
    val isNewGene = existingGene == null

    var activeTab by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(existingGene?.name ?: "") }
    var shortName by remember { mutableStateOf(existingGene?.shortName ?: "") }
    val normalizedAssay = remember(existingGene) {
        if (existingGene == null) AssayTypeOption.SINGLE_PCR.label to ""
        else AssayTypeOption.normalizeLegacy(existingGene.assayType, existingGene.customAssayTypeName)
    }
    var selectedAssayType by remember {
        mutableStateOf(
            if (isNewGene) AssayTypeOption.SINGLE_PCR
            else AssayTypeOption.fromLabel(normalizedAssay.first)
        )
    }
    var customAssayTypeName by remember { mutableStateOf(normalizedAssay.second) }
    var description by remember { mutableStateOf(existingGene?.description ?: "") }
    var defaultNotes by remember { mutableStateOf(existingGene?.defaultNotes ?: "") }

    var versionLabel by remember {
        mutableStateOf(
            if (existingVersion == null) "v1.0"
            else "v${existingVersion.versionNumber + 1}.0"
        )
    }
    var createNewVersion by remember { mutableStateOf(!isNewGene) }

    // Primers (Primary + WT Control)
    val initialPrimaryPrimers = remember(existingVersion, isNewGene) {
        if (isNewGene || existingVersion == null) PcrRecipeHelper.createDefaultNewGenePrimers()
        else existingVersion.effectivePrimers()
    }
    val primaryPrimers = remember {
        mutableStateListOf<PrimerSpec>().apply { addAll(initialPrimaryPrimers) }
    }
    val initialControlPrimers = remember(existingVersion, isNewGene) {
        if (isNewGene || existingVersion == null) emptyList()
        else existingVersion.controlPrimers
    }
    val controlPrimers = remember {
        mutableStateListOf<PrimerSpec>().apply { addAll(initialControlPrimers) }
    }

    // Expected Bands (optional sizeBp: Int?)
    val bands = remember {
        mutableStateListOf<GeneBandSpec>().apply {
            if (!isNewGene && existingVersion != null && existingVersion.expectedBands.isNotEmpty()) {
                addAll(existingVersion.expectedBands)
            } else if (isNewGene) {
                add(GeneBandSpec(label = "目标条带", sizeBp = null, shouldAppear = true))
            }
        }
    }

    // Genotype Rules + fallback options text
    val genotypeRules = remember {
        mutableStateListOf<GenotypeComboRule>().apply {
            if (existingVersion != null) addAll(existingVersion.genotypeRules)
        }
    }
    var extraOptionsText by remember {
        mutableStateOf(
            if (isNewGene) ""
            else existingVersion?.interpretationOptions?.joinToString(", ") ?: ""
        )
    }

    // Structured PCR Programs (Primary + Control)
    val primaryStages = remember {
        mutableStateListOf<PcrProgramStage>().apply {
            if (!isNewGene && existingVersion != null) {
                addAll(existingVersion.effectiveProgramStages())
            }
        }
    }
    val controlStages = remember {
        mutableStateListOf<PcrProgramStage>().apply {
            if (!isNewGene && existingVersion != null) {
                val parsedCtrl = if (existingVersion.controlProgramStages.isNotEmpty()) {
                    existingVersion.controlProgramStages
                } else {
                    PcrProgramFormatter.tryParseLegacyProgram(existingVersion.controlPcrProgram).first
                }
                addAll(parsedCtrl)
            }
        }
    }
    val legacyProgramText = existingVersion?.pcrProgram.orEmpty()
    val legacyNeedsReview = !isNewGene &&
        (existingVersion?.legacyProgramNeedsReview == true || (legacyProgramText.isNotBlank() && primaryStages.isEmpty()))

    // Reaction Systems (Primary + Control)
    var primaryTotalVolText by remember {
        mutableStateOf(
            (if (isNewGene) PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL
            else existingVersion?.totalVolumeUl ?: PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL).toString()
        )
    }
    var primaryAutoWater by remember {
        mutableStateOf(if (isNewGene) true else existingVersion?.autoCalcWater ?: false)
    }
    val primaryComponents = remember {
        mutableStateListOf<PcrRecipeIngredient>().apply {
            addAll(extractEditableComponents(existingVersion, initialPrimaryPrimers, isControl = false, isNewGene = isNewGene))
        }
    }

    var controlTotalVolText by remember {
        mutableStateOf(
            (if (isNewGene) PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL
            else existingVersion?.controlTotalVolumeUl ?: PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL).toString()
        )
    }
    var controlAutoWater by remember {
        mutableStateOf(if (isNewGene) true else existingVersion?.controlAutoCalcWater ?: true)
    }
    val controlComponents = remember {
        mutableStateListOf<PcrRecipeIngredient>().apply {
            addAll(extractEditableComponents(existingVersion, initialControlPrimers, isControl = true, isNewGene = isNewGene))
        }
    }

    // Controls & notes
    var tmText by remember { mutableStateOf((existingVersion?.tm ?: 60.0).toString()) }
    var posInfo by remember { mutableStateOf(existingVersion?.positiveControlInfo ?: "") }
    var negInfo by remember { mutableStateOf(existingVersion?.negativeControlInfo ?: "") }
    var verNotes by remember { mutableStateOf(existingVersion?.notes ?: "") }

    // Dual-system view switch state & Copy Program Dialog
    var editingSystemTab by remember { mutableStateOf(PcrSystemTag.PRIMARY) }
    var copyTargetSystem by remember { mutableStateOf<PcrSystemTag?>(null) }

    val isDualSystem = selectedAssayType == AssayTypeOption.TARGET_PLUS_CONTROL
    if (!isDualSystem && editingSystemTab != PcrSystemTag.PRIMARY) {
        editingSystemTab = PcrSystemTag.PRIMARY
    }

    // Live volume balance computations
    val primaryTotalVol = primaryTotalVolText.toDoubleOrNull() ?: 0.0
    val primaryBalance = PcrRecipeHelper.evaluateBalance(
        targetTotalUl = primaryTotalVol,
        components = primaryComponents.toList(),
        primers = if (primaryAutoWater) primaryPrimers.toList() else emptyList()
    )
    val controlTotalVol = controlTotalVolText.toDoubleOrNull() ?: 0.0
    val controlBalance = PcrRecipeHelper.evaluateBalance(
        targetTotalUl = controlTotalVol,
        components = controlComponents.toList(),
        primers = if (controlAutoWater) controlPrimers.toList() else emptyList()
    )

    val validationError = when {
        shortName.isBlank() && name.isBlank() -> "请至少填写基因简称或全称"
        selectedAssayType == AssayTypeOption.OTHER && customAssayTypeName.isBlank() -> "选择「其他」检测类型时请补充具体名称"
        primaryTotalVol <= 0.0 -> "主反应体系总反应体积必须大于 0 μL"
        primaryAutoWater && primaryBalance.isOverVolume -> primaryBalance.errorMessage
        isDualSystem && controlTotalVol <= 0.0 -> "WT 内参体系总反应体积必须大于 0 μL"
        isDualSystem && controlAutoWater && controlBalance.isOverVolume -> "WT 内参体系：${controlBalance.errorMessage}"
        else -> null
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.96f).heightIn(max = 760.dp),
            shape = MaterialTheme.shapes.large,
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isNewGene) "新增基因检测项目" else "编辑基因与检测方案",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            "${selectedAssayType.label} · ${selectedAssayType.systemCount} 套 PCR 体系",
                            style = MaterialTheme.typography.labelSmall,
                            color = IndigoLight
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "关闭") }
                }

                // 7-Tab Switcher
                ScrollableTabRow(
                    selectedTabIndex = activeTab,
                    containerColor = SlateSurfaceContainer,
                    contentColor = IndigoLight,
                    edgePadding = 4.dp
                ) {
                    EDITOR_TABS.forEachIndexed { idx, title ->
                        Tab(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            text = { Text(title, maxLines = 1) },
                            modifier = Modifier.testTag("gene_editor_tab_$idx")
                        )
                    }
                }

                // Dual-system quick switcher banner when on 引物/程序/体系 tabs
                if (isDualSystem && activeTab in setOf(1, 4, 5)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("当前配置体系：", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        FilterChip(
                            selected = editingSystemTab == PcrSystemTag.PRIMARY,
                            onClick = { editingSystemTab = PcrSystemTag.PRIMARY },
                            label = { Text("目标基因体系") },
                            modifier = Modifier.testTag("dual_sys_primary_chip")
                        )
                        FilterChip(
                            selected = editingSystemTab == PcrSystemTag.CONTROL,
                            onClick = {
                                editingSystemTab = PcrSystemTag.CONTROL
                                if (controlPrimers.isEmpty() && isNewGene) {
                                    controlPrimers.add(PrimerSpec("ctrl_f", "内参 F", "F", "", 1.0, PcrSystemTag.CONTROL))
                                    controlPrimers.add(PrimerSpec("ctrl_r", "内参 R", "R", "", 1.0, PcrSystemTag.CONTROL))
                                }
                            },
                            label = { Text("WT 内参体系") },
                            modifier = Modifier.testTag("dual_sys_control_chip")
                        )
                    }
                }

                // Active Tab Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        0 -> AssayBasicInfoSection(
                            isNewGene = isNewGene,
                            shortName = shortName,
                            onShortNameChange = { shortName = it },
                            name = name,
                            onNameChange = { name = it },
                            selectedAssayType = selectedAssayType,
                            onSelectAssayType = { selectedAssayType = it },
                            customAssayTypeName = customAssayTypeName,
                            onCustomAssayTypeChange = { customAssayTypeName = it },
                            description = description,
                            onDescriptionChange = { description = it },
                            createNewVersion = createNewVersion,
                            onCreateNewVersionChange = { createNewVersion = it },
                            versionLabel = versionLabel,
                            onVersionLabelChange = { versionLabel = it }
                        )

                        1 -> PrimersConfigSection(
                            systemTag = editingSystemTab,
                            primers = if (editingSystemTab == PcrSystemTag.CONTROL) controlPrimers else primaryPrimers
                        )

                        2 -> ExpectedBandsSection(
                            isDualSystem = isDualSystem,
                            bands = bands
                        )

                        3 -> GenotypeRulesSection(
                            bands = bands,
                            rules = genotypeRules,
                            extraOptionsText = extraOptionsText,
                            onExtraOptionsChange = { extraOptionsText = it }
                        )

                        4 -> PcrProgramEditorSection(
                            systemLabel = if (editingSystemTab == PcrSystemTag.CONTROL) "WT 内参 PCR 程序" else "目标基因 PCR 程序",
                            stages = if (editingSystemTab == PcrSystemTag.CONTROL) controlStages else primaryStages,
                            legacyRawText = if (editingSystemTab == PcrSystemTag.PRIMARY && legacyNeedsReview) legacyProgramText else null,
                            onRequestCopyFromGene = { copyTargetSystem = editingSystemTab }
                        )

                        5 -> ReactionSystemSection(
                            systemLabel = if (editingSystemTab == PcrSystemTag.CONTROL) "WT 内参单管体系" else "目标基因单管体系",
                            totalVolText = if (editingSystemTab == PcrSystemTag.CONTROL) controlTotalVolText else primaryTotalVolText,
                            onTotalVolChange = {
                                if (editingSystemTab == PcrSystemTag.CONTROL) controlTotalVolText = it
                                else primaryTotalVolText = it
                            },
                            autoCalcWater = if (editingSystemTab == PcrSystemTag.CONTROL) controlAutoWater else primaryAutoWater,
                            onAutoCalcWaterChange = { enabled ->
                                if (editingSystemTab == PcrSystemTag.CONTROL) controlAutoWater = enabled
                                else primaryAutoWater = enabled
                            },
                            primers = if (editingSystemTab == PcrSystemTag.CONTROL) controlPrimers else primaryPrimers,
                            components = if (editingSystemTab == PcrSystemTag.CONTROL) controlComponents else primaryComponents,
                            balance = if (editingSystemTab == PcrSystemTag.CONTROL) controlBalance else primaryBalance
                        )

                        6 -> ControlAndNotesSection(
                            tmText = tmText,
                            onTmChange = { tmText = it },
                            posInfo = posInfo,
                            onPosInfoChange = { posInfo = it },
                            negInfo = negInfo,
                            onNegInfoChange = { negInfo = it },
                            defaultNotes = defaultNotes,
                            onDefaultNotesChange = { defaultNotes = it },
                            verNotes = verNotes,
                            onVerNotesChange = { verNotes = it }
                        )
                    }
                }

                // Validation error banner
                if (validationError != null) {
                    Surface(
                        color = RoseError.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, RoseError)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = RoseError, modifier = Modifier.size(18.dp))
                            Text(validationError, style = MaterialTheme.typography.labelSmall, color = RoseError)
                        }
                    }
                }

                // Footer Buttons
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("取消")
                    }
                    Button(
                        onClick = {
                            if (validationError != null) return@Button
                            val cleanShort = shortName.trim().ifBlank { name.trim() }
                            val cleanPrimers = primaryPrimers.filter { it.name.isNotBlank() || it.sequence.isNotBlank() || it.volumeUl > 0.0 }
                            val cleanControlPrimers = if (isDualSystem) {
                                controlPrimers.filter { it.name.isNotBlank() || it.sequence.isNotBlank() || it.volumeUl > 0.0 }
                            } else emptyList()
                            val cleanBands = bands.filter { it.label.isNotBlank() }
                            val cleanRules = genotypeRules.filter { it.resultLabel.isNotBlank() }
                            val extraOptions = extraOptionsText
                                .split(Regex("""[,，;；]+"""))
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            val mergedOptions = (cleanRules.map { it.resultLabel.trim() } + extraOptions)
                                .distinct()
                                .ifEmpty { listOf("阳性", "阴性") }

                            val primaryStagesClean = primaryStages.mapIndexed { idx, st ->
                                st.copy(
                                    name = st.name.ifBlank { st.kind.label },
                                    cycles = st.cycles.coerceAtLeast(1),
                                    steps = st.steps.mapIndexed { sIdx, sp -> sp.copy(stepNumber = sIdx + 1) }
                                )
                            }
                            val primaryProgramText = if (primaryStagesClean.isNotEmpty()) {
                                PcrProgramFormatter.toReadableText(primaryStagesClean)
                            } else {
                                legacyProgramText.trim()
                            }

                            val controlStagesClean = if (isDualSystem) {
                                controlStages.mapIndexed { idx, st ->
                                    st.copy(
                                        name = st.name.ifBlank { st.kind.label },
                                        cycles = st.cycles.coerceAtLeast(1),
                                        steps = st.steps.mapIndexed { sIdx, sp -> sp.copy(stepNumber = sIdx + 1) }
                                    )
                                }
                            } else emptyList()
                            val controlProgramText = if (controlStagesClean.isNotEmpty()) {
                                PcrProgramFormatter.toReadableText(controlStagesClean)
                            } else {
                                existingVersion?.controlPcrProgram.orEmpty()
                            }

                            val assembledPrimaryItems = PcrRecipeHelper.assembleFullRecipeItems(
                                targetTotalUl = primaryTotalVol,
                                components = primaryComponents.filter { it.name.isNotBlank() },
                                primers = cleanPrimers,
                                autoCalcWater = primaryAutoWater
                            )
                            val assembledControlItems = if (isDualSystem) {
                                PcrRecipeHelper.assembleFullRecipeItems(
                                    targetTotalUl = controlTotalVol,
                                    components = controlComponents.filter { it.name.isNotBlank() },
                                    primers = cleanControlPrimers,
                                    autoCalcWater = controlAutoWater
                                )
                            } else emptyList()

                            // Sync legacy primerF / R1 / R2 fields for compatibility
                            val firstF = cleanPrimers.firstOrNull { it.direction.equals("F", true) }
                            val firstR1 = cleanPrimers.firstOrNull { it.direction.equals("R", true) || it.direction.equals("R1", true) }
                            val firstR2 = cleanPrimers.firstOrNull { it.direction.equals("R2", true) }
                                ?: cleanPrimers.filter { it.direction.startsWith("R", true) }.getOrNull(1)

                            val geneDraft = (existingGene ?: Gene(id = "", name = name.ifBlank { cleanShort }, shortName = cleanShort)).copy(
                                name = name.trim().ifBlank { cleanShort },
                                shortName = cleanShort,
                                assayType = selectedAssayType.label,
                                customAssayTypeName = if (selectedAssayType == AssayTypeOption.OTHER) customAssayTypeName.trim() else "",
                                description = description.trim(),
                                defaultNotes = defaultNotes.trim()
                            )
                            val verDraft = GeneAssayVersion(
                                id = existingVersion?.id ?: "",
                                geneId = geneDraft.id,
                                versionNumber = existingVersion?.versionNumber ?: 1,
                                versionLabel = versionLabel.trim().ifBlank { "v1.0" },
                                primerF = firstF?.let { "${it.name}:${it.sequence}".trim(':') } ?: existingVersion?.primerF.orEmpty(),
                                primerR1 = firstR1?.let { "${it.name}:${it.sequence}".trim(':') } ?: existingVersion?.primerR1.orEmpty(),
                                primerR2 = firstR2?.let { "${it.name}:${it.sequence}".trim(':') } ?: existingVersion?.primerR2.orEmpty(),
                                tm = tmText.toDoubleOrNull() ?: 60.0,
                                pcrProgram = primaryProgramText,
                                expectedBands = cleanBands,
                                interpretationOptions = mergedOptions,
                                recipeItems = assembledPrimaryItems,
                                positiveControlInfo = posInfo.trim(),
                                negativeControlInfo = negInfo.trim(),
                                notes = verNotes.trim(),
                                primers = cleanPrimers,
                                genotypeRules = cleanRules,
                                programStages = primaryStagesClean,
                                legacyProgramNeedsReview = legacyNeedsReview && primaryStagesClean.isEmpty(),
                                totalVolumeUl = primaryTotalVol,
                                autoCalcWater = primaryAutoWater,
                                controlPrimers = cleanControlPrimers,
                                controlPcrProgram = controlProgramText,
                                controlProgramStages = controlStagesClean,
                                controlTotalVolumeUl = controlTotalVol,
                                controlRecipeItems = assembledControlItems,
                                controlAutoCalcWater = controlAutoWater
                            )
                            onSave(geneDraft, verDraft, createNewVersion)
                        },
                        enabled = validationError == null,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_gene_dialog_btn")
                    ) {
                        Text("保存基因与方案")
                    }
                }
            }
        }
    }

    copyTargetSystem?.let { targetSys ->
        CopyProgramFromGeneDialog(
            genes = allGenes,
            versions = allVersions,
            onDismiss = { copyTargetSystem = null },
            onSelectStages = { copied ->
                val dest = if (targetSys == PcrSystemTag.CONTROL) controlStages else primaryStages
                dest.clear()
                dest.addAll(PcrProgramFormatter.duplicateWithFreshIds(copied))
                copyTargetSystem = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssayBasicInfoSection(
    isNewGene: Boolean,
    shortName: String,
    onShortNameChange: (String) -> Unit,
    name: String,
    onNameChange: (String) -> Unit,
    selectedAssayType: AssayTypeOption,
    onSelectAssayType: (AssayTypeOption) -> Unit,
    customAssayTypeName: String,
    onCustomAssayTypeChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    createNewVersion: Boolean,
    onCreateNewVersionChange: (Boolean) -> Unit,
    versionLabel: String,
    onVersionLabelChange: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = shortName,
            onValueChange = onShortNameChange,
            label = { Text("基因简称 *") },
            modifier = Modifier.weight(1f).testTag("gene_short_name_input"),
            singleLine = true
        )
        OutlinedTextField(
            value = versionLabel,
            onValueChange = onVersionLabelChange,
            label = { Text("方案版本标签") },
            modifier = Modifier.weight(0.75f),
            singleLine = true
        )
    }
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text("基因全称") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )

    Text("检测类型 *", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AssayTypeOption.entries.forEach { option ->
            FilterChip(
                selected = selectedAssayType == option,
                onClick = { onSelectAssayType(option) },
                label = { Text(option.label) },
                modifier = Modifier.testTag("assay_type_chip_${option.name}")
            )
        }
    }
    Surface(
        color = SlateSurfaceVariant,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Text(
            selectedAssayType.shortHint,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.fillMaxWidth().padding(8.dp)
        )
    }

    if (selectedAssayType == AssayTypeOption.OTHER) {
        OutlinedTextField(
            value = customAssayTypeName,
            onValueChange = onCustomAssayTypeChange,
            label = { Text("请补充具体检测类型名称 *") },
            placeholder = { Text("例如：高分辨熔解曲线 HRM / KASP") },
            modifier = Modifier.fillMaxWidth().testTag("custom_assay_type_input"),
            singleLine = true
        )
    }

    OutlinedTextField(
        value = description,
        onValueChange = onDescriptionChange,
        label = { Text("检测说明") },
        modifier = Modifier.fillMaxWidth()
    )

    if (!isNewGene) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("保存为新检测方案版本（推荐）", style = MaterialTheme.typography.labelLarge)
                Text("历史 PCR 任务不受影响，继续保留当时实际版本快照", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Switch(checked = createNewVersion, onCheckedChange = onCreateNewVersionChange)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrimersConfigSection(
    systemTag: PcrSystemTag,
    primers: SnapshotStateList<PrimerSpec>
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (systemTag == PcrSystemTag.CONTROL) "WT 内参引物组" else "目标基因引物组",
                style = MaterialTheme.typography.labelLarge,
                color = IndigoLight
            )
            Text("引物单管用量将自动计入 PCR 反应体系总体积（可配 1 组或多组）", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        OutlinedButton(
            onClick = {
                primers.add(
                    PrimerSpec(
                        id = "p_${System.nanoTime()}",
                        name = "引物 ${primers.size + 1}",
                        direction = if (primers.size % 2 == 0) PrimerDirection.F.code else PrimerDirection.R.code,
                        volumeUl = 1.0,
                        targetSystem = systemTag
                    )
                )
            },
            modifier = Modifier.testTag("add_primer_btn")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("添加引物")
        }
    }

    if (primers.isEmpty()) {
        Text("暂无引物，请点击上方「添加引物」", style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }

    primers.forEachIndexed { idx, p ->
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = p.name,
                        onValueChange = { primers[idx] = p.copy(name = it) },
                        label = { Text("引物名称") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = if (p.volumeUl == 0.0) "" else p.volumeUl.toString(),
                        onValueChange = { raw ->
                            val v = raw.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            primers[idx] = p.copy(volumeUl = v)
                        },
                        label = { Text("用量(μL)") },
                        modifier = Modifier.width(96.dp),
                        singleLine = true
                    )
                    IconButton(onClick = { primers.removeAt(idx) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除引物", tint = RoseError)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PrimerDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = p.direction.equals(dir.code, true),
                            onClick = { primers[idx] = p.copy(direction = dir.code) },
                            label = { Text(dir.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = p.sequence,
                    onValueChange = { primers[idx] = p.copy(sequence = it) },
                    label = { Text("引物序列 (5'->3', 选填)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpectedBandsSection(
    isDualSystem: Boolean,
    bands: SnapshotStateList<GeneBandSpec>
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("预期条带设置（长度 bp 可留空）", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
            Text("仅定义可能出现的条带名称、是否通常出现及大小（未填 bp 则仅显示条带名）", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        OutlinedButton(
            onClick = { bands.add(GeneBandSpec(label = "条带 ${bands.size + 1}", sizeBp = null, shouldAppear = true)) },
            modifier = Modifier.testTag("add_band_btn")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("添加条带")
        }
    }

    bands.forEachIndexed { idx, b ->
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = b.label,
                        onValueChange = { bands[idx] = b.copy(label = it) },
                        label = { Text("条带名称 *") },
                        placeholder = { Text("如 Flox / WT / Cre / 内参") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = b.sizeBp?.toString() ?: "",
                        onValueChange = { raw ->
                            val parsed = raw.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.takeIf { it > 0 }
                            bands[idx] = b.copy(sizeBp = parsed)
                        },
                        label = { Text("大小 (bp，可选)") },
                        modifier = Modifier.width(126.dp),
                        singleLine = true
                    )
                    IconButton(onClick = { bands.removeAt(idx) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除条带", tint = RoseError)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = b.shouldAppear,
                        onClick = { bands[idx] = b.copy(shouldAppear = true) },
                        label = { Text("阳性可出带") }
                    )
                    FilterChip(
                        selected = !b.shouldAppear,
                        onClick = { bands[idx] = b.copy(shouldAppear = false) },
                        label = { Text("对照/不出现") }
                    )
                    if (isDualSystem) {
                        FilterChip(
                            selected = b.targetSystem == PcrSystemTag.PRIMARY,
                            onClick = { bands[idx] = b.copy(targetSystem = PcrSystemTag.PRIMARY) },
                            label = { Text("目标基因体系") }
                        )
                        FilterChip(
                            selected = b.targetSystem == PcrSystemTag.CONTROL,
                            onClick = { bands[idx] = b.copy(targetSystem = PcrSystemTag.CONTROL) },
                            label = { Text("WT 内参体系") }
                        )
                    }
                }
                OutlinedTextField(
                    value = b.meaning,
                    onValueChange = { bands[idx] = b.copy(meaning = it) },
                    label = { Text("条带含义备注（选填）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenotypeRulesSection(
    bands: List<GeneBandSpec>,
    rules: SnapshotStateList<GenotypeComboRule>,
    extraOptionsText: String,
    onExtraOptionsChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("条带组合 → 判读结果映射规则", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
            Text("自定义结果名（如 F/F、Cre+/-），未匹配任何规则或全未出带将归为「${GenotypingStatuses.NON_GENO_ANOMALY_REVIEW}」", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        OutlinedButton(
            onClick = {
                val initStates = bands.filter { it.label.isNotBlank() }.associate { it.label.trim() to false }
                rules.add(
                    GenotypeComboRule(
                        id = "rule_${System.nanoTime()}",
                        resultLabel = "新判读结果",
                        bandStates = initStates
                    )
                )
            },
            modifier = Modifier.testTag("add_genotype_rule_btn")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("添加规则")
        }
    }

    val validBands = bands.map { it.label.trim() }.filter { it.isNotEmpty() }.distinct()
    if (rules.isEmpty()) {
        Surface(color = SlateSurfaceVariant, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, SlateBorder)) {
            Text(
                "尚未配置组合规则。点击「添加规则」可建立如「出 Cre 且出内参 → Cre+/-」或「仅出 Flox → F/F」等精准判读表。",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.fillMaxWidth().padding(10.dp)
            )
        }
    }

    rules.forEachIndexed { idx, rule ->
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = rule.resultLabel,
                        onValueChange = { rules[idx] = rule.copy(resultLabel = it) },
                        label = { Text("自定义基因型结果名 *") },
                        placeholder = { Text("例如：F/F 或 Cre+/- 或 野生型") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(onClick = { rules.removeAt(idx) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除规则", tint = RoseError)
                    }
                }
                if (validBands.isNotEmpty()) {
                    Text("勾选该结果对应的条带组合：", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        validBands.forEach { bName ->
                            val present = rule.bandStates[bName] == true
                            FilterChip(
                                selected = present,
                                onClick = {
                                    val updatedMap = rule.bandStates.toMutableMap().apply { put(bName, !present) }
                                    rules[idx] = rule.copy(bandStates = updatedMap)
                                },
                                label = { Text("$bName: ${if (present) "出现" else "无带"}") }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = rule.notes,
                    onValueChange = { rules[idx] = rule.copy(notes = it) },
                    label = { Text("规则备注（选填）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        }
    }

    HorizontalDivider(color = SlateBorder)
    OutlinedTextField(
        value = extraOptionsText,
        onValueChange = onExtraOptionsChange,
        label = { Text("补充可选判读标签（逗号分隔，将与上方规则合并）") },
        placeholder = { Text("例如：F/F, F/+, +/+") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PcrProgramEditorSection(
    systemLabel: String,
    stages: SnapshotStateList<PcrProgramStage>,
    legacyRawText: String?,
    onRequestCopyFromGene: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(systemLabel, style = MaterialTheme.typography.labelLarge, color = IndigoLight)
            Text("按 PCR 仪多阶段分步设置温度、时间与循环数（无全基因统一默认值）", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        OutlinedButton(
            onClick = onRequestCopyFromGene,
            modifier = Modifier.testTag("copy_program_from_gene_btn")
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("复制已有程序")
        }
    }

    if (!legacyRawText.isNullOrBlank()) {
        Surface(
            color = AmberAccent.copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, AmberAccent)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("保留的旧文本程序记录（未能完全自动拆分为阶段，请人工核对重构）：", style = MaterialTheme.typography.labelSmall, color = AmberAccent)
                Text(legacyRawText, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont))
            }
        }
    }

    // Add stage quick buttons
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PcrStageKind.entries.forEach { kind ->
            OutlinedButton(
                onClick = { stages.add(PcrProgramFormatter.createBlankStage(kind, stages.size)) },
                modifier = Modifier.testTag("add_stage_${kind.name}")
            ) {
                Text("+ ${kind.label}")
            }
        }
    }

    if (stages.isEmpty()) {
        Surface(color = SlateSurfaceVariant, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, SlateBorder)) {
            Text(
                "尚未设置扩增阶段。请点击上方按钮添加「预变性 / 循环扩增 / 终延伸 / 保温」或从已有基因复制程序。",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.fillMaxWidth().padding(12.dp)
            )
        }
    }

    stages.forEachIndexed { sIdx, stage ->
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = stage.name,
                        onValueChange = { stages[sIdx] = stage.copy(name = it) },
                        label = { Text("阶段 ${sIdx + 1} 名称") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = stage.cycles.toString(),
                        onValueChange = { raw ->
                            stages[sIdx] = stage.copy(cycles = (raw.toIntOrNull() ?: 1).coerceAtLeast(1))
                        },
                        label = { Text("循环次") },
                        modifier = Modifier.width(80.dp),
                        singleLine = true
                    )
                    IconButton(
                        enabled = sIdx > 0,
                        onClick = {
                            val item = stages.removeAt(sIdx)
                            stages.add(sIdx - 1, item)
                        }
                    ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移阶段") }
                    IconButton(
                        enabled = sIdx < stages.lastIndex,
                        onClick = {
                            val item = stages.removeAt(sIdx)
                            stages.add(sIdx + 1, item)
                        }
                    ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移阶段") }
                    IconButton(onClick = { stages.removeAt(sIdx) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除阶段", tint = RoseError)
                    }
                }

                // Steps in this stage
                stage.steps.forEachIndexed { stepIdx, step ->
                    Surface(
                        color = SlateSurfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("步骤 ${stepIdx + 1}", style = MaterialTheme.typography.labelMedium, color = IndigoLight)
                                OutlinedTextField(
                                    value = step.temperatureC.toString(),
                                    onValueChange = { raw ->
                                        val updated = stage.steps.toMutableList()
                                        updated[stepIdx] = step.copy(temperatureC = raw.toDoubleOrNull() ?: step.temperatureC)
                                        stages[sIdx] = stage.copy(steps = updated)
                                    },
                                    label = { Text("温度(℃)") },
                                    modifier = Modifier.width(96.dp),
                                    singleLine = true
                                )
                                if (step.durationUnit != PcrDurationUnit.INFINITE.symbol) {
                                    OutlinedTextField(
                                        value = step.durationValue.toString(),
                                        onValueChange = { raw ->
                                            val updated = stage.steps.toMutableList()
                                            updated[stepIdx] = step.copy(durationValue = (raw.toIntOrNull() ?: 0).coerceAtLeast(0))
                                            stages[sIdx] = stage.copy(steps = updated)
                                        },
                                        label = { Text("时长") },
                                        modifier = Modifier.width(80.dp),
                                        singleLine = true
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    enabled = stepIdx > 0,
                                    onClick = {
                                        val updated = stage.steps.toMutableList()
                                        val moved = updated.removeAt(stepIdx)
                                        updated.add(stepIdx - 1, moved)
                                        stages[sIdx] = stage.copy(steps = updated.mapIndexed { k, sp -> sp.copy(stepNumber = k + 1) })
                                    }
                                ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移步骤", modifier = Modifier.size(18.dp)) }
                                IconButton(
                                    enabled = stepIdx < stage.steps.lastIndex,
                                    onClick = {
                                        val updated = stage.steps.toMutableList()
                                        val moved = updated.removeAt(stepIdx)
                                        updated.add(stepIdx + 1, moved)
                                        stages[sIdx] = stage.copy(steps = updated.mapIndexed { k, sp -> sp.copy(stepNumber = k + 1) })
                                    }
                                ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移步骤", modifier = Modifier.size(18.dp)) }
                                IconButton(
                                    onClick = {
                                        val updated = stage.steps.toMutableList().apply { removeAt(stepIdx) }
                                        stages[sIdx] = stage.copy(steps = updated.mapIndexed { k, sp -> sp.copy(stepNumber = k + 1) })
                                    }
                                ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除步骤", tint = RoseError, modifier = Modifier.size(18.dp)) }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PcrDurationUnit.entries.forEach { u ->
                                    FilterChip(
                                        selected = step.durationUnit == u.symbol,
                                        onClick = {
                                            val updated = stage.steps.toMutableList()
                                            updated[stepIdx] = step.copy(
                                                durationUnit = u.symbol,
                                                durationValue = if (u == PcrDurationUnit.INFINITE) 0 else step.durationValue.coerceAtLeast(1)
                                            )
                                            stages[sIdx] = stage.copy(steps = updated)
                                        },
                                        label = { Text(if (u == PcrDurationUnit.INFINITE) "无限保温 (∞)" else u.symbol) }
                                    )
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = {
                        val updated = stage.steps + PcrTempStep(
                            id = "step_${System.nanoTime()}",
                            stepNumber = stage.steps.size + 1,
                            temperatureC = 60.0,
                            durationValue = 30,
                            durationUnit = "s"
                        )
                        stages[sIdx] = stage.copy(steps = updated)
                    }
                ) { Text("+ 添加温度步骤") }
            }
        }
    }

    // Live Program Preview Table
    val previewRows = PcrProgramFormatter.toPreviewRows(stages)
    if (previewRows.isNotEmpty()) {
        PcrProgramPreviewTableCard(
            title = "实时扩增程序预览表",
            rows = previewRows
        )
    }
}

@Composable
fun PcrProgramPreviewTableCard(
    title: String,
    rows: List<PcrProgramPreviewRow>
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
        border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = IndigoLight)
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("阶段", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(1.3f))
                Text("步骤", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.55f))
                Text("温度", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.8f))
                Text("时间", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.9f))
                Text("循环", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(0.7f))
            }
            HorizontalDivider(color = SlateBorder)
            rows.forEach { r ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.stageName, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.3f))
                    Text("${r.stepNumber}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont), modifier = Modifier.weight(0.55f))
                    Text(r.temperatureText, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont), color = AmberAccent, modifier = Modifier.weight(0.8f))
                    Text(r.durationText, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont), modifier = Modifier.weight(0.9f))
                    Text(r.cyclesText, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont), color = EmeraldAccent, modifier = Modifier.weight(0.7f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReactionSystemSection(
    systemLabel: String,
    totalVolText: String,
    onTotalVolChange: (String) -> Unit,
    autoCalcWater: Boolean,
    onAutoCalcWaterChange: (Boolean) -> Unit,
    primers: List<PrimerSpec>,
    components: SnapshotStateList<PcrRecipeIngredient>,
    balance: com.example.data.ReactionBalanceReport
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = totalVolText,
            onValueChange = onTotalVolChange,
            label = { Text("$systemLabel 总反应体积 (μL)") },
            modifier = Modifier.weight(1f).testTag("reaction_total_vol_input"),
            singleLine = true
        )
        Column(horizontalAlignment = Alignment.End) {
            Text("自动算 ddH₂O", style = MaterialTheme.typography.labelMedium)
            Switch(checked = autoCalcWater, onCheckedChange = onAutoCalcWaterChange)
        }
    }

    // Live Balance Indicator
    Surface(
        color = if (balance.isOverVolume) RoseError.copy(alpha = 0.14f) else EmeraldAccent.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, if (balance.isOverVolume) RoseError else EmeraldAccent)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("目标总体系：${balance.targetTotalUl} μL", style = MaterialTheme.typography.labelMedium)
                Text("非水组分合计：${balance.usedWithoutWaterUl} μL", style = MaterialTheme.typography.labelMedium)
            }
            if (autoCalcWater) {
                Text(
                    if (balance.isOverVolume) "⚠ 自动 ddH₂O = ${balance.autoWaterUl} μL（超限，禁止保存）"
                    else "✓ 自动补足 ddH₂O：${balance.autoWaterUl} μL（计入公共 Master Mix）",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFont),
                    color = if (balance.isOverVolume) RoseError else EmeraldAccent,
                    modifier = Modifier.testTag("auto_water_balance_text")
                )
            }
        }
    }

    if (autoCalcWater && primers.isNotEmpty()) {
        Surface(color = SlateSurfaceVariant, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, SlateBorder)) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("来自「引物配置」分页的自动联动用量（计入公共 Mix）：", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
                primers.forEach { p ->
                    Text(
                        "• ${buildPrimerMirroredLabel(p)}：${p.volumeUl} μL",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                        color = TextSecondary
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("反应体系组分", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
        TextButton(onClick = { components.add(PcrRecipeIngredient("新试剂", 1.0, "μL", true)) }) {
            Text("+ 添加组分")
        }
    }

    components.forEachIndexed { idx, item ->
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = item.name,
                        onValueChange = { components[idx] = item.copy(name = it) },
                        label = { Text("试剂名称") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = item.singleRxnVolumeUl.toString(),
                        onValueChange = { raw ->
                            components[idx] = item.copy(singleRxnVolumeUl = (raw.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0))
                        },
                        label = { Text("单管(μL)") },
                        modifier = Modifier.width(96.dp),
                        singleLine = true
                    )
                    IconButton(onClick = { components.removeAt(idx) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除组分", tint = RoseError)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = item.isCommonMasterMix,
                        onClick = { components[idx] = item.copy(isCommonMasterMix = true) },
                        label = { Text("公共 Mix (× N_total)") }
                    )
                    FilterChip(
                        selected = !item.isCommonMasterMix,
                        onClick = { components[idx] = item.copy(isCommonMasterMix = false) },
                        label = { Text("单管独立加（如 DNA 模板）") }
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlAndNotesSection(
    tmText: String,
    onTmChange: (String) -> Unit,
    posInfo: String,
    onPosInfoChange: (String) -> Unit,
    negInfo: String,
    onNegInfoChange: (String) -> Unit,
    defaultNotes: String,
    onDefaultNotesChange: (String) -> Unit,
    verNotes: String,
    onVerNotesChange: (String) -> Unit
) {
    OutlinedTextField(
        value = tmText,
        onValueChange = onTmChange,
        label = { Text("参考退火温度 Tm (℃)") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
    OutlinedTextField(
        value = posInfo,
        onValueChange = onPosInfoChange,
        label = { Text("阳性对照说明") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = negInfo,
        onValueChange = onNegInfoChange,
        label = { Text("阴性对照说明") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = defaultNotes,
        onValueChange = onDefaultNotesChange,
        label = { Text("基因默认备注") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = verNotes,
        onValueChange = onVerNotesChange,
        label = { Text("方案版本备注") },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CopyProgramFromGeneDialog(
    genes: List<Gene>,
    versions: List<GeneAssayVersion>,
    onDismiss: () -> Unit,
    onSelectStages: (List<PcrProgramStage>) -> Unit
) {
    val versionsById = remember(versions) { versions.associateBy { it.id } }
    val candidates = remember(genes, versionsById) {
        genes.mapNotNull { g ->
            val v = versionsById[g.currentVersionId] ?: return@mapNotNull null
            val stages = v.effectiveProgramStages()
            if (stages.isEmpty()) null else Triple(g, v, stages)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("从已有基因复制 PCR 扩增程序") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (candidates.isEmpty()) {
                    Text("当前基因库中暂无已结构化的 PCR 程序可供复制。", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    candidates.forEach { (gene, ver, stages) ->
                        Surface(
                            color = SlateSurfaceContainer,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth().clickable { onSelectStages(stages) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(gene.shortName.ifBlank { gene.name }, style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                                    StatusPill(ver.versionLabel, EmeraldAccent)
                                }
                                Text(
                                    PcrProgramFormatter.toReadableText(stages),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
