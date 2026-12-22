package com.example.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ColonySnapshot
import com.example.data.GelInterpretationValidator
import com.example.data.GeneAssayVersion
import com.example.data.GenotypingBatch
import com.example.data.GenotypingSample
import com.example.data.GenotypingStatuses
import com.example.data.InterpretationEntryInput
import com.example.data.MachineGelPreset
import com.example.data.PCRGelImage
import com.example.data.PCRInterpretation
import com.example.data.PCRLaneMapping
import com.example.data.PCRTask
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.IndigoLight
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.MonoFont
import com.example.ui.theme.RoseError
import com.example.ui.theme.SlateBg
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private fun copyGelImageToInternalFiles(context: Context, uri: Uri): Triple<String, Int, Int>? {
    return try {
        val dir = File(context.filesDir, "genotyping_gels")
        if (!dir.exists()) dir.mkdirs()
        val dest = File(dir, "gel_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        } ?: return null

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(dest.absolutePath, opts)
        Triple(dest.absolutePath, max(0, opts.outWidth), max(0, opts.outHeight))
    } catch (_: Exception) {
        null
    }
}

private fun decodeSampledGelBitmap(path: String, maxDim: Int = 1600): ImageBitmap? {
    if (path.isBlank()) return null
    val f = File(path)
    if (!f.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
}

// ===== Tab 5: 胶图人工判读工作台（禁止 AI 自动判带） =====

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GelInterpretationWorkbenchTab(
    colony: ColonySnapshot,
    activeBatch: GenotypingBatch?,
    activeTaskId: String?,
    viewModel: MainViewModel,
    onSelectTask: (String) -> Unit,
    onGoToSummaryConfirm: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (activeBatch == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                title = "请先选择鉴定批次",
                subtitle = "在顶部切换批次并创建 PCR 检测任务后即可进入胶图判读",
                icon = Icons.Rounded.PhotoLibrary
            )
        }
        return
    }

    val batchTasks = remember(colony.pcrTasks, activeBatch.id) {
        colony.pcrTasks.filter { it.batchId == activeBatch.id }.sortedByDescending { it.createdAt }
    }
    val currentTask = remember(batchTasks, activeTaskId) {
        batchTasks.find { it.id == activeTaskId } ?: batchTasks.firstOrNull()
    }

    if (currentTask == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                title = "当前批次暂无 PCR 任务",
                subtitle = "请先前往「PCR检测」为该批次创建检测任务与反应体系",
                icon = Icons.Rounded.PhotoLibrary
            )
        }
        return
    }

    val batchSamples = remember(colony.genotypingSamples, activeBatch.id) {
        colony.genotypingSamples.filter { it.batchId == activeBatch.id }.sortedBy { it.sampleNumber }
    }
    val taskSamples = remember(batchSamples, currentTask.sampleIds, currentTask.sampleNumbers) {
        batchSamples.filter { it.id in currentTask.sampleIds || it.sampleNumber in currentTask.sampleNumbers }
            .sortedBy { it.sampleNumber }
    }
    val taskGels = remember(colony.pcrGelImages, currentTask.id) {
        colony.pcrGelImages.filter { it.taskId == currentTask.id }.sortedBy { it.displayOrder }
    }
    var selectedGelId by remember(currentTask.id, taskGels) {
        mutableStateOf(taskGels.firstOrNull()?.id)
    }
    val currentGel = remember(taskGels, selectedGelId) {
        taskGels.find { it.id == selectedGelId } ?: taskGels.firstOrNull()
    }
    val persistedMappings = remember(colony.pcrLaneMappings, currentGel?.id) {
        if (currentGel == null) emptyList()
        else colony.pcrLaneMappings.filter { it.gelId == currentGel.id }.sortedBy { it.laneNumber }
    }
    val taskAllMappings = remember(colony.pcrLaneMappings, currentTask.id) {
        colony.pcrLaneMappings.filter { it.taskId == currentTask.id }
    }
    val persistedInterps = remember(colony.pcrInterpretations, currentTask.id) {
        colony.pcrInterpretations.filter { it.taskId == currentTask.id }.sortedBy { it.sampleNumber }
    }

    // Upload dialog state
    var showAddGelDialog by remember { mutableStateOf(false) }
    var replaceImageTargetGel by remember { mutableStateOf<PCRGelImage?>(null) }

    val pickGelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { copyGelImageToInternalFiles(context, uri) }
                if (saved == null) {
                    viewModel.showNotice("胶图读取失败，请重新选择图片")
                    return@launch
                }
                val (path, w, h) = saved
                val target = replaceImageTargetGel
                if (target != null) {
                    viewModel.updateGelViewerState(target.copy(imagePath = path, imageWidth = w, imageHeight = h))
                    replaceImageTargetGel = null
                    viewModel.showNotice("已更新胶图原图（${w}×${h} px）")
                } else {
                    val preset = if (currentTask.gelFormatWells == 27) MachineGelPreset.LAB_27_WELL else MachineGelPreset.LAB_25_WELL
                    val created = viewModel.addGelImage(
                        taskId = currentTask.id,
                        imagePath = path,
                        imageWidth = w,
                        imageHeight = h,
                        machinePreset = preset,
                        lanesPerRow = currentTask.gelFormatWells,
                        rowCount = max(1, currentTask.calculation.rowsNeeded)
                    )
                    if (created != null) selectedGelId = created.id
                }
            }
        }
    }

    // Mutable interactive lane mappings for currentGel
    val draftMappings = remember(currentGel?.id, persistedMappings) {
        mutableStateMapOf<Int, PCRLaneMapping>().apply {
            persistedMappings.forEach { put(it.laneNumber, it) }
        }
    }
    var selectedLaneNum by remember(currentGel?.id) { mutableIntStateOf(1) }

    // Synchronized shared interpretation state: sampleNumber -> resultValue, and sampleNumber -> notes
    val draftResults = remember(currentTask.id, persistedInterps) {
        mutableStateMapOf<Int, String>().apply {
            persistedInterps.forEach { if (it.resultValue.isNotBlank()) put(it.sampleNumber, it.resultValue) }
        }
    }
    val draftNotes = remember(currentTask.id, persistedInterps) {
        mutableStateMapOf<Int, String>().apply {
            persistedInterps.forEach { if (it.notes.isNotBlank()) put(it.sampleNumber, it.notes) }
        }
    }

    // Mode switch: 0 = Mode A (by genotype bucket), 1 = Mode B (by lane click)
    var entryMode by remember { mutableIntStateOf(1) }
    var showWarningsConfirmDialog by remember { mutableStateOf(false) }

    val genotypeOptions = remember(currentTask.recipeSnapshot.interpretationOptions) {
        currentTask.recipeSnapshot.interpretationOptions.ifEmpty { listOf("阳性", "阴性") }
    }
    val allInterpretOptions = remember(genotypeOptions) {
        genotypeOptions + GenotypingStatuses.NON_GENOTYPE_OPTIONS
    }

    val draftInterpretationsList = remember(draftResults.toMap(), draftNotes.toMap(), taskSamples, currentTask.id) {
        val sampleByNum = taskSamples.associateBy { it.sampleNumber }
        val laneBySampleNum = draftMappings.values
            .filter { it.laneType == GenotypingStatuses.LANE_SAMPLE && it.sampleNumber != null }
            .associateBy { it.sampleNumber!! }
        draftResults.entries.mapNotNull { (sNum, res) ->
            val clean = res.trim()
            if (clean.isBlank()) return@mapNotNull null
            val s = sampleByNum[sNum]
            PCRInterpretation(
                id = "draft-$sNum",
                taskId = currentTask.id,
                batchId = currentTask.batchId,
                sampleId = s?.id ?: "",
                sampleNumber = sNum,
                mouseId = s?.mouseId ?: "",
                geneId = currentTask.geneId,
                geneName = currentTask.geneName,
                gelId = currentGel?.id ?: "",
                laneNumber = laneBySampleNum[sNum]?.laneNumber,
                resultValue = clean,
                isNonGenotypeStatus = clean in GenotypingStatuses.NON_GENOTYPE_OPTIONS,
                notes = draftNotes[sNum].orEmpty()
            )
        }
    }

    val liveValidation = remember(currentTask, taskSamples, taskGels, draftMappings.toMap(), taskAllMappings, draftInterpretationsList) {
        val effectiveTaskMappings = if (currentGel == null) {
            taskAllMappings
        } else {
            taskAllMappings.filter { it.gelId != currentGel.id } + draftMappings.values
        }
        GelInterpretationValidator.validateTask(
            task = currentTask,
            samples = taskSamples,
            gels = taskGels,
            laneMappings = effectiveTaskMappings,
            interpretations = draftInterpretationsList
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Task selector + quick status bar
        Surface(color = SlateSurfaceContainer, border = BorderStroke(1.dp, SlateBorder)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "人工胶图判读（纯手动匹配，不启用 AI 自动判带）",
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberAccent
                    )
                    Button(
                        onClick = onGoToSummaryConfirm,
                        modifier = Modifier.heightIn(min = 40.dp).testTag("go_to_confirm_summary_btn")
                    ) {
                        Text("汇总与确认结果 ->")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    batchTasks.forEach { t ->
                        FilterChip(
                            selected = t.id == currentTask.id,
                            onClick = { onSelectTask(t.id) },
                            label = { Text("${t.geneName} (${t.calculation.sampleCount}样本 · ${t.status})") }
                        )
                    }
                }
                Text(
                    "预期条带参考：${currentTask.recipeSnapshot.expectedBandsSummary.ifBlank { "见基因库" }} | 阳性对照：${currentTask.recipeSnapshot.positiveControlInfo.ifBlank { "自备" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 760.dp

            val gelViewerSection: @Composable (Modifier) -> Unit = { mod ->
                GelViewerAndLaneSection(
                    modifier = mod,
                    task = currentTask,
                    taskSamples = taskSamples,
                    taskGels = taskGels,
                    currentGel = currentGel,
                    draftMappings = draftMappings,
                    selectedLaneNum = selectedLaneNum,
                    onSelectGel = { selectedGelId = it },
                    onSelectLane = { selectedLaneNum = it },
                    onPickNewImage = {
                        replaceImageTargetGel = null
                        pickGelLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onReplaceImage = { gel ->
                        replaceImageTargetGel = gel
                        pickGelLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onCreateBlankPlate = { showAddGelDialog = true },
                    onSaveGelState = { viewModel.updateGelViewerState(it) },
                    onSaveMappings = { gelId, list -> viewModel.saveLaneMappings(gelId, list) },
                    onDeleteGel = { viewModel.deleteGelImage(it) }
                )
            }

            val assayVersion = remember(colony.geneAssayVersions, currentTask.assayVersionId) {
                colony.geneAssayVersions.find { it.id == currentTask.assayVersionId }
            }

            val interpPanelSection: @Composable (Modifier) -> Unit = { mod ->
                InterpretationEntrySection(
                    modifier = mod,
                    task = currentTask,
                    assayVersion = assayVersion,
                    taskSamples = taskSamples,
                    currentGel = currentGel,
                    draftMappings = draftMappings,
                    selectedLaneNum = selectedLaneNum,
                    onSelectLane = { selectedLaneNum = it },
                    entryMode = entryMode,
                    onSwitchMode = { entryMode = it },
                    allInterpretOptions = allInterpretOptions,
                    draftResults = draftResults,
                    draftNotes = draftNotes,
                    draftCount = draftInterpretationsList.size,
                    persistedInterps = persistedInterps,
                    validationReport = liveValidation,
                    onSaveInterpretations = {
                        if (liveValidation.hasBlockingErrors) {
                            viewModel.showNotice("存在阻断性冲突或越界样本号，请先修正后再保存")
                        } else if (liveValidation.hasWarnings) {
                            showWarningsConfirmDialog = true
                        } else {
                            val inputs = draftInterpretationsList.map {
                                InterpretationEntryInput(
                                    sampleId = it.sampleId,
                                    sampleNumber = it.sampleNumber,
                                    gelId = it.gelId,
                                    laneNumber = it.laneNumber,
                                    resultValue = it.resultValue,
                                    isNonGenotypeStatus = it.isNonGenotypeStatus,
                                    notes = it.notes
                                )
                            }
                            viewModel.saveInterpretations(currentTask.id, inputs, currentTask.operator)
                        }
                    }
                )
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    gelViewerSection(Modifier.weight(1.15f).fillMaxHeight())
                    Spacer(Modifier.width(1.dp).fillMaxHeight().background(SlateBorder))
                    interpPanelSection(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item { gelViewerSection(Modifier.fillMaxWidth()) }
                    item { HorizontalDivider(color = SlateBorder) }
                    item { interpPanelSection(Modifier.fillMaxWidth()) }
                }
            }
        }
    }

    if (showAddGelDialog) {
        var preset by remember {
            mutableStateOf(if (currentTask.gelFormatWells == 27) MachineGelPreset.LAB_27_WELL else MachineGelPreset.LAB_25_WELL)
        }
        var lanesPerRowText by remember { mutableStateOf(preset.defaultWellsPerRow.toString()) }
        var rowCountText by remember { mutableStateOf(max(1, currentTask.calculation.rowsNeeded).toString()) }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddGelDialog = false },
            title = { Text("新建排孔胶板（可先映射泳道后传图）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("设备/凝胶预设", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MachineGelPreset.entries.forEach { p ->
                            FilterChip(
                                selected = preset == p,
                                onClick = {
                                    preset = p
                                    lanesPerRowText = p.defaultWellsPerRow.toString()
                                },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lanesPerRowText,
                            onValueChange = { lanesPerRowText = it },
                            label = { Text("每排孔数") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = rowCountText,
                            onValueChange = { rowCountText = it },
                            label = { Text("排数") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val lpr = (lanesPerRowText.toIntOrNull() ?: 25).coerceIn(1, 50)
                    val rows = (rowCountText.toIntOrNull() ?: 1).coerceIn(1, 6)
                    scope.launch {
                        val created = viewModel.addGelImage(
                            taskId = currentTask.id,
                            imagePath = "",
                            imageWidth = 0,
                            imageHeight = 0,
                            machinePreset = preset,
                            lanesPerRow = lpr,
                            rowCount = rows,
                            notes = notes
                        )
                        if (created != null) selectedGelId = created.id
                        showAddGelDialog = false
                    }
                }) { Text("创建胶板") }
            },
            dismissButton = { TextButton(onClick = { showAddGelDialog = false }) { Text("取消") } }
        )
    }

    if (showWarningsConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showWarningsConfirmDialog = false },
            title = { Text("存在判读提醒事项，确认保存？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    liveValidation.warnings.forEach { w ->
                        Text("• ${w.title}：${w.detail}", style = MaterialTheme.typography.bodySmall, color = AmberAccent)
                    }
                    Text("保存仅记录本任务人工判读版本，不会立即覆盖小鼠档案基因型。", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val inputs = draftInterpretationsList.map {
                        InterpretationEntryInput(
                            sampleId = it.sampleId,
                            sampleNumber = it.sampleNumber,
                            gelId = it.gelId,
                            laneNumber = it.laneNumber,
                            resultValue = it.resultValue,
                            isNonGenotypeStatus = it.isNonGenotypeStatus,
                            notes = it.notes
                        )
                    }
                    viewModel.saveInterpretations(currentTask.id, inputs, currentTask.operator)
                    showWarningsConfirmDialog = false
                }) { Text("确认保存判读") }
            },
            dismissButton = { TextButton(onClick = { showWarningsConfirmDialog = false }) { Text("返回检查") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GelViewerAndLaneSection(
    modifier: Modifier,
    task: PCRTask,
    taskSamples: List<GenotypingSample>,
    taskGels: List<PCRGelImage>,
    currentGel: PCRGelImage?,
    draftMappings: MutableMap<Int, PCRLaneMapping>,
    selectedLaneNum: Int,
    onSelectGel: (String) -> Unit,
    onSelectLane: (Int) -> Unit,
    onPickNewImage: () -> Unit,
    onReplaceImage: (PCRGelImage) -> Unit,
    onCreateBlankPlate: () -> Unit,
    onSaveGelState: (PCRGelImage) -> Unit,
    onSaveMappings: (String, List<PCRLaneMapping>) -> Unit,
    onDeleteGel: (String) -> Unit
) {
    val samplesById = remember(taskSamples) { taskSamples.associateBy { it.id } }
    val samplesByNum = remember(taskSamples) { taskSamples.associateBy { it.sampleNumber } }

    Column(
        modifier = modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Gel selector & upload actions
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            taskGels.forEachIndexed { idx, g ->
                FilterChip(
                    selected = g.id == currentGel?.id,
                    onClick = { onSelectGel(g.id) },
                    label = { Text("胶图 #${idx + 1} (${g.lanesPerRow}孔×${g.rowCount}排)") }
                )
            }
            OutlinedButton(
                onClick = onPickNewImage,
                modifier = Modifier.heightIn(min = 42.dp).testTag("upload_gel_image_btn")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("相册选胶图")
            }
            OutlinedButton(
                onClick = onCreateBlankPlate,
                modifier = Modifier.heightIn(min = 42.dp).testTag("create_gel_plate_btn")
            ) {
                Icon(Icons.Rounded.GridOn, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("新建孔板")
            }
        }

        if (currentGel == null) {
            EmptyStateCard(
                title = "尚未添加凝胶电泳图像或孔板",
                subtitle = "点击上方「相册选胶图」通过系统照片选择器载入原图，或点击「新建孔板」先编排泳道后传图",
                icon = Icons.Rounded.PhotoLibrary
            )
            return
        }

        // Local viewer alignment states bound to currentGel
        var zoom by remember(currentGel.id) { mutableFloatStateOf(currentGel.zoomScale) }
        var offsetX by remember(currentGel.id) { mutableFloatStateOf(currentGel.offsetX) }
        var offsetY by remember(currentGel.id) { mutableFloatStateOf(currentGel.offsetY) }
        var hAdjust by remember(currentGel.id) { mutableFloatStateOf(currentGel.horizontalAdjust) }
        var vAdjust by remember(currentGel.id) { mutableFloatStateOf(currentGel.verticalAdjust) }
        var ovX by remember(currentGel.id) { mutableFloatStateOf(currentGel.overlayOffsetX) }
        var ovY by remember(currentGel.id) { mutableFloatStateOf(currentGel.overlayOffsetY) }
        var showOverlay by remember(currentGel.id) { mutableStateOf(currentGel.showOverlay) }
        var selectedPreset by remember(currentGel.id) { mutableStateOf(currentGel.machinePreset) }

        val loadedBitmap by produceState<ImageBitmap?>(initialValue = null, currentGel.imagePath) {
            value = withContext(Dispatchers.IO) { decodeSampledGelBitmap(currentGel.imagePath) }
        }

        // Viewer toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (currentGel.imageWidth > 0) "${currentGel.imageWidth}×${currentGel.imageHeight}px" else "纯孔板模式",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                color = TextSecondary
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { zoom = (zoom - 0.15f).coerceIn(0.5f, 4f) }) {
                Icon(Icons.Rounded.ZoomOut, contentDescription = "缩小胶图")
            }
            Text("${(zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont))
            IconButton(onClick = { zoom = (zoom + 0.15f).coerceIn(0.5f, 4f) }) {
                Icon(Icons.Rounded.ZoomIn, contentDescription = "放大胶图")
            }
            IconButton(onClick = { showOverlay = !showOverlay }, modifier = Modifier.testTag("toggle_gel_overlay_btn")) {
                Icon(
                    if (showOverlay) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = "显隐编号叠加层",
                    tint = if (showOverlay) EmeraldAccent else TextMuted
                )
            }
            IconButton(onClick = {
                val preset = selectedPreset
                zoom = preset.defaultZoom
                offsetX = 0f; offsetY = 0f
                hAdjust = preset.defaultHorizontalAdjust
                vAdjust = preset.defaultVerticalAdjust
                ovX = 0f; ovY = 0f
            }, modifier = Modifier.testTag("reset_gel_alignment_btn")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "恢复默认对齐")
            }
        }

        // Gel image + Unified Dual-Row Overlay Layer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .background(SlateBg, MaterialTheme.shapes.medium)
                .border(1.dp, SlateBorder, MaterialTheme.shapes.medium)
                .clipToBounds()
                .pointerInput(currentGel.id) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.5f, 4.0f)
                        offsetX += pan.x
                        offsetY += pan.y
                    }
                }
        ) {
            if (loadedBitmap != null) {
                Image(
                    bitmap = loadedBitmap!!,
                    contentDescription = "PCR 电泳凝胶图像",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = offsetX
                            translationY = offsetY
                        }
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = TextMuted, modifier = Modifier.size(32.dp))
                    Text("尚未绑定电泳照片（可直接标定泳道，或点击下方「替换/上传胶图」）", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }

            // Unified Dual-Row Overlay Layer (Top = SampleNumber / Control, Bottom = ToeId, locked together!)
            if (showOverlay) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .offset {
                            IntOffset(
                                x = (ovX + hAdjust * 220f).roundToInt(),
                                y = (ovY + vAdjust * 140f + 8f).roundToInt()
                            )
                        }
                        .padding(horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (rowIdx in 0 until currentGel.rowCount) {
                        val startLane = rowIdx * currentGel.lanesPerRow + 1
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xB30F172A), MaterialTheme.shapes.small)
                                .border(1.dp, IndigoPrimary.copy(alpha = 0.65f), MaterialTheme.shapes.small)
                                .padding(vertical = 3.dp, horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            for (col in 0 until currentGel.lanesPerRow) {
                                val laneNo = startLane + col
                                val mapping = draftMappings[laneNo]
                                val sample = mapping?.sampleId?.let { samplesById[it] }
                                    ?: mapping?.sampleNumber?.let { samplesByNum[it] }
                                val topText = when (mapping?.laneType) {
                                    GenotypingStatuses.LANE_SAMPLE -> mapping.sampleNumber?.toString() ?: "?"
                                    GenotypingStatuses.LANE_POS_CTRL -> "+"
                                    GenotypingStatuses.LANE_NEG_CTRL -> "-"
                                    GenotypingStatuses.LANE_LADDER -> "M"
                                    GenotypingStatuses.LANE_UNLOADED -> "×"
                                    else -> "·"
                                }
                                val bottomText = when (mapping?.laneType) {
                                    GenotypingStatuses.LANE_SAMPLE -> sample?.toeIdSnapshot?.take(4)?.ifBlank { "无" } ?: ""
                                    GenotypingStatuses.LANE_POS_CTRL -> "阳"
                                    GenotypingStatuses.LANE_NEG_CTRL -> "阴"
                                    GenotypingStatuses.LANE_LADDER -> "Mk"
                                    else -> ""
                                }
                                val isSel = laneNo == selectedLaneNum
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(if (isSel) IndigoPrimary.copy(alpha = 0.7f) else Color.Transparent)
                                        .clickable { onSelectLane(laneNo) }
                                        .padding(vertical = 1.dp)
                                        .testTag("overlay_lane_$laneNo"),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        topText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (mapping?.confirmed == true) EmeraldAccent else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip
                                    )
                                    Text(
                                        bottomText,
                                        fontSize = 7.sp,
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fine adjustment sliders + Save alignment + Replace image
        Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("编号叠加层整体对齐微调（样本号+剪趾号同步移动）", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("左右", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(34.dp))
                    Slider(
                        value = hAdjust,
                        onValueChange = { hAdjust = it },
                        valueRange = -0.5f..0.5f,
                        colors = SliderDefaults.colors(thumbColor = IndigoLight),
                        modifier = Modifier.weight(1f)
                    )
                    Text("上下", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(34.dp))
                    Slider(
                        value = vAdjust,
                        onValueChange = { vAdjust = it },
                        valueRange = -0.5f..0.5f,
                        colors = SliderDefaults.colors(thumbColor = IndigoLight),
                        modifier = Modifier.weight(1f)
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MachineGelPreset.entries.forEach { p ->
                        FilterChip(
                            selected = selectedPreset == p,
                            onClick = {
                                selectedPreset = p
                                zoom = p.defaultZoom
                                hAdjust = p.defaultHorizontalAdjust
                                vAdjust = p.defaultVerticalAdjust
                            },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onReplaceImage(currentGel) }, modifier = Modifier.weight(1f)) {
                        Text(if (currentGel.imagePath.isBlank()) "上传胶图" else "更换胶图")
                    }
                    Button(
                        onClick = {
                            onSaveGelState(
                                currentGel.copy(
                                    machinePreset = selectedPreset,
                                    zoomScale = zoom,
                                    offsetX = offsetX,
                                    offsetY = offsetY,
                                    horizontalAdjust = hAdjust,
                                    verticalAdjust = vAdjust,
                                    overlayOffsetX = ovX,
                                    overlayOffsetY = ovY,
                                    showOverlay = showOverlay
                                )
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("save_gel_alignment_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("保存对齐参数")
                    }
                    IconButton(onClick = { onDeleteGel(currentGel.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除胶图", tint = RoseError)
                    }
                }
            }
        }

        // Manual Lane Mapping Editor for selectedLaneNum
        val activeLane = draftMappings[selectedLaneNum] ?: PCRLaneMapping(
            id = "LM-${currentGel.id.takeLast(6)}-$selectedLaneNum",
            gelId = currentGel.id,
            taskId = task.id,
            laneNumber = selectedLaneNum
        )

        Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.5f))) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("手动泳道映射 · 当前选中 L$selectedLaneNum", style = MaterialTheme.typography.labelLarge, color = IndigoLight)
                    TextButton(onClick = {
                        // Explicit user-triggered helper: populates unconfirmed sequential draft for review (never auto-confirmed!)
                        var laneCursor = 1
                        val totalLanes = currentGel.lanesPerRow * currentGel.rowCount
                        if (totalLanes >= 1) {
                            draftMappings[laneCursor] = PCRLaneMapping(
                                id = "LM-${currentGel.id.takeLast(6)}-$laneCursor",
                                gelId = currentGel.id,
                                taskId = task.id,
                                laneNumber = laneCursor++,
                                laneType = GenotypingStatuses.LANE_LADDER,
                                confirmed = false
                            )
                        }
                        taskSamples.forEach { s ->
                            if (laneCursor <= totalLanes) {
                                draftMappings[laneCursor] = PCRLaneMapping(
                                    id = "LM-${currentGel.id.takeLast(6)}-$laneCursor",
                                    gelId = currentGel.id,
                                    taskId = task.id,
                                    laneNumber = laneCursor++,
                                    laneType = GenotypingStatuses.LANE_SAMPLE,
                                    sampleId = s.id,
                                    sampleNumber = s.sampleNumber,
                                    confirmed = false
                                )
                            }
                        }
                        if (laneCursor <= totalLanes) {
                            draftMappings[laneCursor] = PCRLaneMapping(
                                id = "LM-${currentGel.id.takeLast(6)}-$laneCursor",
                                gelId = currentGel.id,
                                taskId = task.id,
                                laneNumber = laneCursor++,
                                laneType = GenotypingStatuses.LANE_POS_CTRL,
                                confirmed = false
                            )
                        }
                        if (laneCursor <= totalLanes) {
                            draftMappings[laneCursor] = PCRLaneMapping(
                                id = "LM-${currentGel.id.takeLast(6)}-$laneCursor",
                                gelId = currentGel.id,
                                taskId = task.id,
                                laneNumber = laneCursor,
                                laneType = GenotypingStatuses.LANE_NEG_CTRL,
                                confirmed = false
                            )
                        }
                    }) {
                        Text("按顺序预填(待确认)")
                    }
                }

                // Lane type picker
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GenotypingStatuses.ALL_LANE_TYPES.forEach { (typeKey, typeLabel) ->
                        FilterChip(
                            selected = activeLane.laneType == typeKey,
                            onClick = {
                                draftMappings[selectedLaneNum] = activeLane.copy(
                                    laneType = typeKey,
                                    sampleId = if (typeKey == GenotypingStatuses.LANE_SAMPLE) activeLane.sampleId else null,
                                    sampleNumber = if (typeKey == GenotypingStatuses.LANE_SAMPLE) activeLane.sampleNumber else null,
                                    confirmed = typeKey != GenotypingStatuses.LANE_SAMPLE
                                )
                            },
                            label = { Text(typeLabel) }
                        )
                    }
                }

                if (activeLane.laneType == GenotypingStatuses.LANE_SAMPLE) {
                    Text("点击绑定至 L$selectedLaneNum 的样本：", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        taskSamples.forEach { s ->
                            val isThisSample = activeLane.sampleNumber == s.sampleNumber
                            FilterChip(
                                selected = isThisSample,
                                onClick = {
                                    draftMappings[selectedLaneNum] = activeLane.copy(
                                        laneType = GenotypingStatuses.LANE_SAMPLE,
                                        sampleId = s.id,
                                        sampleNumber = s.sampleNumber,
                                        confirmed = true
                                    )
                                },
                                label = { Text("#${s.sampleNumber} ${s.toeIdSnapshot.ifBlank { s.mouseId.takeLast(4) }}") }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = activeLane.confirmed,
                            onCheckedChange = { draftMappings[selectedLaneNum] = activeLane.copy(confirmed = it) }
                        )
                        Text("确认 L$selectedLaneNum 映射无误", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val confirmedAll = draftMappings.mapValues { (_, v) -> v.copy(confirmed = true) }
                            draftMappings.putAll(confirmedAll)
                        }) { Text("全部标已确认") }
                        Button(
                            onClick = {
                                val ordered = (1..(currentGel.lanesPerRow * currentGel.rowCount)).map { lNo ->
                                    draftMappings[lNo] ?: PCRLaneMapping(
                                        id = "LM-${currentGel.id.takeLast(6)}-$lNo",
                                        gelId = currentGel.id,
                                        taskId = task.id,
                                        laneNumber = lNo
                                    )
                                }
                                onSaveMappings(currentGel.id, ordered)
                            },
                            modifier = Modifier.testTag("save_lane_mappings_btn")
                        ) { Text("保存泳道映射") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterpretationEntrySection(
    modifier: Modifier,
    task: PCRTask,
    assayVersion: GeneAssayVersion?,
    taskSamples: List<GenotypingSample>,
    currentGel: PCRGelImage?,
    draftMappings: Map<Int, PCRLaneMapping>,
    selectedLaneNum: Int,
    onSelectLane: (Int) -> Unit,
    entryMode: Int,
    onSwitchMode: (Int) -> Unit,
    allInterpretOptions: List<String>,
    draftResults: MutableMap<Int, String>,
    draftNotes: MutableMap<Int, String>,
    draftCount: Int,
    persistedInterps: List<PCRInterpretation>,
    validationReport: com.example.data.GelValidationReport,
    onSaveInterpretations: () -> Unit
) {
    val samplesByNum = remember(taskSamples) { taskSamples.associateBy { it.sampleNumber } }
    val persistedBySample = remember(persistedInterps) { persistedInterps.associateBy { it.sampleNumber } }
    val bandPresenceDraft = remember(task.id) { mutableStateMapOf<Int, Map<String, Boolean>>() }

    Column(
        modifier = modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Synchronized mode switcher
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = entryMode == 0,
                onClick = { onSwitchMode(0) },
                label = { Text("模式 A：按基因型填样本号") },
                modifier = Modifier.weight(1f).testTag("interp_mode_a_chip")
            )
            FilterChip(
                selected = entryMode == 1,
                onClick = { onSwitchMode(1) },
                label = { Text("模式 B：点泳道/样本判读") },
                modifier = Modifier.weight(1f).testTag("interp_mode_b_chip")
            )
        }

        if (entryMode == 0) {
            // Mode A: Group by Genotype / Non-genotype bucket
            Text("在对应基因型栏输入批次内样本号（空格或逗号分隔），与模式 B 实时同步：", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            allInterpretOptions.forEach { option ->
                val isNonGeno = option in GenotypingStatuses.NON_GENOTYPE_OPTIONS
                val expectedSet = remember(draftResults.toMap(), option) {
                    draftResults.entries
                        .filter { it.value == option }
                        .map { it.key }
                        .toSet()
                }
                var bucketInput by remember(task.id, option) {
                    mutableStateOf(expectedSet.sorted().joinToString(", "))
                }
                LaunchedEffect(expectedSet) {
                    val (parsedCur, _) = GelInterpretationValidator.parseBucketSampleNumbers(bucketInput)
                    if (parsedCur.toSet() != expectedSet) {
                        bucketInput = expectedSet.sorted().joinToString(", ")
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                    border = BorderStroke(1.dp, if (isNonGeno) AmberAccent.copy(alpha = 0.5f) else IndigoPrimary.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(option, style = MaterialTheme.typography.labelLarge, color = if (isNonGeno) AmberAccent else IndigoLight)
                            Text("${expectedSet.size} 只", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        OutlinedTextField(
                            value = bucketInput,
                            onValueChange = { raw ->
                                bucketInput = raw
                                val (nums, _) = GelInterpretationValidator.parseBucketSampleNumbers(raw)
                                val prevForThis = draftResults.filterValues { it == option }.keys.toList()
                                prevForThis.forEach { n -> if (n !in nums) draftResults.remove(n) }
                                nums.forEach { n -> draftResults[n] = option }
                            },
                            placeholder = { Text("如：1, 3, 5") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("bucket_input_$option")
                        )
                    }
                }
            }
        } else {
            // Mode B: Click lane / sample and assign genotype
            val activeLane = draftMappings[selectedLaneNum]
            val mappedSample = activeLane?.sampleNumber?.let { samplesByNum[it] }

            Card(
                colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                border = BorderStroke(1.dp, IndigoPrimary)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (mappedSample != null) {
                            "当前泳道 L$selectedLaneNum -> 样本 #${mappedSample.sampleNumber}（剪趾号：${mappedSample.toeIdSnapshot.ifBlank { "未编号" }} · ID:${mappedSample.mouseId}）"
                        } else {
                            "当前泳道 L$selectedLaneNum：${activeLane?.laneType ?: "未映射样本"}（请先映射样本或直接点选下方样本卡片）"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = IndigoLight
                    )

                    if (mappedSample != null) {
                        val curRes = draftResults[mappedSample.sampleNumber].orEmpty()
                        if (assayVersion != null && assayVersion.expectedBands.isNotEmpty() && assayVersion.genotypeRules.isNotEmpty()) {
                            val curBands = bandPresenceDraft[mappedSample.sampleNumber].orEmpty()
                            Text("人工条带勾选辅助（点选观察到的可见条带，自动映射判读规则）：", style = MaterialTheme.typography.labelSmall, color = AmberAccent)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                assayVersion.expectedBands.forEach { b ->
                                    val bandKey = b.label.trim()
                                    val observed = curBands[bandKey] == true
                                    FilterChip(
                                        selected = observed,
                                        onClick = {
                                            val updated = curBands.toMutableMap().apply { put(bandKey, !observed) }
                                            bandPresenceDraft[mappedSample.sampleNumber] = updated
                                            draftResults[mappedSample.sampleNumber] = assayVersion.evaluateBandCombination(updated)
                                        },
                                        label = { Text("${b.formattedLabel()}: ${if (bandKey !in curBands) "未判读" else if (observed) "有带" else "无带"}") }
                                    )
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            allInterpretOptions.forEach { opt ->
                                val isNonGeno = opt in GenotypingStatuses.NON_GENOTYPE_OPTIONS
                                FilterChip(
                                    selected = curRes == opt,
                                    onClick = {
                                        if (curRes == opt) draftResults.remove(mappedSample.sampleNumber)
                                        else draftResults[mappedSample.sampleNumber] = opt
                                    },
                                    label = { Text(opt) },
                                    modifier = Modifier.testTag("mode_b_opt_${mappedSample.sampleNumber}_$opt")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = draftNotes[mappedSample.sampleNumber].orEmpty(),
                            onValueChange = { draftNotes[mappedSample.sampleNumber] = it },
                            label = { Text("该样本条带备注") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Sample-level quick grid (always accessible even before gel mapping or for direct click)
            Text("任务内全样本判读速览（点击选项立即同步）：", style = MaterialTheme.typography.labelLarge)
            taskSamples.forEach { s ->
                val cur = draftResults[s.sampleNumber].orEmpty()
                val laneOfSample = draftMappings.values.find { it.laneType == GenotypingStatuses.LANE_SAMPLE && it.sampleNumber == s.sampleNumber }?.laneNumber
                val revCount = persistedBySample[s.sampleNumber]?.version ?: 0

                Surface(
                    color = SlateSurfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, if (cur.isNotBlank()) EmeraldAccent.copy(alpha = 0.5f) else SlateBorder),
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (laneOfSample != null) onSelectLane(laneOfSample)
                    }
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "#${s.sampleNumber} · ${s.toeIdSnapshot.ifBlank { "未编号" }} (${s.cageIdSnapshot})" +
                                    (if (laneOfSample != null) " · L$laneOfSample" else ""),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (revCount > 0) StatusPill("v$revCount", IndigoPrimary)
                                if (cur.isNotBlank()) {
                                    StatusPill(cur, if (cur in GenotypingStatuses.NON_GENOTYPE_OPTIONS) AmberAccent else EmeraldAccent)
                                } else {
                                    StatusPill("待判读", TextMuted)
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            allInterpretOptions.forEach { opt ->
                                FilterChip(
                                    selected = cur == opt,
                                    onClick = {
                                        if (cur == opt) draftResults.remove(s.sampleNumber)
                                        else draftResults[s.sampleNumber] = opt
                                    },
                                    label = { Text(opt) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pre-save Validation Panel
        if (validationReport.issues.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (validationReport.hasBlockingErrors) RoseError.copy(alpha = 0.14f) else AmberAccent.copy(alpha = 0.12f)
                ),
                border = BorderStroke(1.dp, if (validationReport.hasBlockingErrors) RoseError else AmberAccent)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (validationReport.hasBlockingErrors) RoseError else AmberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            if (validationReport.hasBlockingErrors) "保存前校验发现阻断错误" else "保存前质控提醒",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (validationReport.hasBlockingErrors) RoseError else AmberAccent
                        )
                    }
                    validationReport.issues.forEach { issue ->
                        Text(
                            "• [${if (issue.isBlockingError) "错误" else "提醒"}] ${issue.title}：${issue.detail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            Surface(color = EmeraldAccent.copy(alpha = 0.12f), shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.5f))) {
                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(18.dp))
                    Text("判读完整且质控泳道齐备，可直接保存版本记录", style = MaterialTheme.typography.labelSmall, color = EmeraldAccent)
                }
            }
        }

        Button(
            onClick = onSaveInterpretations,
            enabled = draftCount > 0 && !validationReport.hasBlockingErrors,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_interpretations_btn")
        ) {
            Text("保存本轮人工判读 ($draftCount 只 · 不直接改写小鼠档案)")
        }

        // Revision History preview if any persisted revisions exist
        val withHistory = persistedInterps.filter { it.revisions.size > 1 }
        if (withHistory.isNotEmpty()) {
            Text("已保存修改历史 (${withHistory.size} 只曾修订)", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
            withHistory.forEach { interp ->
                Text(
                    "#${interp.sampleNumber}: " + interp.revisions.joinToString(" -> ") { "v${it.version}:${it.resultValue}" },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                    color = TextMuted
                )
            }
        }
    }
}
