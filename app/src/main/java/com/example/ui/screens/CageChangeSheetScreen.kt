package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.example.data.CAGE_CHANGE_CONFIRM_STATUSES
import com.example.data.CAGE_CHANGE_OPERATIONS
import com.example.data.CageChangeRecord
import com.example.data.CageChangeSheet
import com.example.data.ColonySnapshot
import com.example.data.DataCenterExporter
import com.example.data.todayIso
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
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CageChangeSheetScreen(
    colony: ColonySnapshot,
    viewModel: MainViewModel,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val litterStartInfo by viewModel.litterStartInfo.collectAsState()

    var activeSheet by remember { mutableStateOf<CageChangeSheet?>(colony.cageChangeSheets.firstOrNull()) }
    var showGenerator by remember { mutableStateOf(colony.cageChangeSheets.isEmpty()) }
    var room by remember { mutableStateOf("104副楼二楼鼠房") }
    var rackCode by remember { mutableStateOf("ALL") }
    var dateStart by remember { mutableStateOf(todayIso()) }
    var operator by remember { mutableStateOf(colony.settings.defaultOperator) }
    var reviewer by remember { mutableStateOf("") }
    var litterStart by remember(litterStartInfo) { mutableStateOf(litterStartInfo?.nextSuggestion ?: "242") }
    var prefillOps by remember { mutableStateOf(true) }
    var recordFilter by remember { mutableStateOf("有内容或提示") } // 全部 | 未完成 | 有内容或提示
    var editingRowIndex by remember { mutableStateOf<Int?>(null) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        val sheet = activeSheet ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            val csv = DataCenterExporter.buildCageChangeSheetCsv(sheet)
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            viewModel.showNotice("换笼周单 CSV 已导出")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(if (isFullscreen) 10.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("周换笼记录与核对单", style = MaterialTheme.typography.titleMedium)
                    Text("现场清点、登记新窝/死亡并一键回库", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { showGenerator = !showGenerator },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(if (showGenerator) "收起建单" else "+ 新建周单") }
                    OutlinedButton(
                        onClick = { showHistoryDialog = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("历史(${colony.cageChangeSheets.size})") }
                    if (onToggleFullscreen != null) {
                        FullscreenToggleButton(
                            isFullscreen = isFullscreen,
                            onToggle = onToggleFullscreen,
                            testTag = "cage_change_fullscreen_btn"
                        )
                    }
                }
            }
        }

        item {
            AnimatedVisibility(visible = showGenerator) {
                Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, SlateBorder)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("新建本周换笼核对单", style = MaterialTheme.typography.titleSmall, color = IndigoLight)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("104副楼二楼鼠房", "动物中心").forEach { r ->
                                FilterChip(selected = room == r, onClick = { room = r }, label = { Text(r) })
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ALL" to "全部笼架", "1" to "1号架", "2" to "2号架").forEach { (k, lbl) ->
                                FilterChip(selected = rackCode == k, onClick = { rackCode = k }, label = { Text(lbl) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = dateStart, onValueChange = { dateStart = it }, label = { Text("换笼日期") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = litterStart, onValueChange = { litterStart = it }, label = { Text("起始新窝号") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = operator, onValueChange = { operator = it }, label = { Text("换笼操作人") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = reviewer, onValueChange = { reviewer = it }, label = { Text("复核人（可选）") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = prefillOps, onCheckedChange = { prefillOps = it })
                            Text("自动预填常规换笼与待离乳提示", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    try {
                                        val created = viewModel.createCageChangeSheet(room, rackCode, dateStart, dateStart, operator, reviewer, litterStart, prefillOps)
                                        activeSheet = created
                                        showGenerator = false
                                        viewModel.showNotice("已生成第 ${created.weekNo} 周换笼核对单（共 ${created.records.size} 笼）")
                                    } catch (e: Exception) {
                                        viewModel.showNotice(e.localizedMessage ?: "生成换笼单失败")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("create_cage_change_sheet_btn")
                        ) {
                            Icon(Icons.Rounded.PostAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("生成周换笼单快照")
                        }
                    }
                }
            }
        }

        val currentSheet = activeSheet
        if (currentSheet == null) {
            item {
                EmptyStateCard("尚未打开换笼记录单", "上方选择鼠房和笼架点击生成，或从右上角「历史」载入过往周单。", Icons.Rounded.Assignment)
            }
        } else {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer), border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.5f))) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("${currentSheet.room} · 第${currentSheet.weekNo}周", style = MaterialTheme.typography.titleMedium, color = IndigoLight)
                                Text("${currentSheet.dateStart} · 换笼:${currentSheet.operator}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            StatusPill(
                                if (currentSheet.status == "confirmed") "已核对入库" else "草稿编辑中",
                                if (currentSheet.status == "confirmed") EmeraldAccent else AmberAccent
                            )
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("有内容或提示", "未完成", "全部").forEach { f ->
                                FilterChip(selected = recordFilter == f, onClick = { recordFilter = f }, label = { Text(f) })
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        try {
                                            activeSheet = viewModel.saveCageChangeDraft(currentSheet)
                                            viewModel.showNotice("换笼草稿已保存")
                                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                                            viewModel.showNotice("保存失败：${e.localizedMessage}")
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("存草稿")
                            }
                            OutlinedButton(
                                onClick = { exportCsvLauncher.launch("换笼周单_${currentSheet.room}_W${currentSheet.weekNo}.csv") },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("导CSV")
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        try {
                                            val (confirmed, msg) = viewModel.confirmCageChangeSheet(currentSheet)
                                            activeSheet = confirmed
                                            viewModel.showNotice(msg)
                                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                                            viewModel.showNotice("归档失败：${e.localizedMessage}")
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent, contentColor = SlateSurface),
                                modifier = Modifier.weight(1.2f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("确认入库")
                            }
                        }
                    }
                }
            }

            val indexedRecords = currentSheet.records.mapIndexed { idx, rec -> idx to rec }.filter { (_, rec) ->
                when (recordFilter) {
                    "未完成" -> rec.confirm != "已完成" && (rec.refNumberedCount > 0 || rec.refUnnumberedCount > 0 || rec.operation.isNotBlank())
                    "有内容或提示" -> rec.refNumberedCount > 0 || rec.refUnnumberedCount > 0 || rec.plannedHint.isNotBlank() || rec.operation.isNotBlank() || rec.newLitters.isNotBlank() || rec.deathMouseIds.isNotBlank()
                    else -> true
                }
            }

            itemsIndexed(indexedRecords, key = { _, pair -> "${currentSheet.id}_${pair.first}_${pair.second.cageId}" }) { _, (origIdx, rec) ->
                val done = rec.confirm == "已完成"
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                    border = BorderStroke(1.dp, if (done) EmeraldAccent.copy(alpha = 0.5f) else SlateBorder),
                    modifier = Modifier.fillMaxWidth().clickable { editingRowIndex = origIdx }
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(rec.cageLabelSnapshot.ifBlank { rec.cageId }, style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFont), color = IndigoLight)
                                Text("库内 ${rec.refNumberedCount}+${rec.refUnnumberedCount}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                if (rec.operation.isNotBlank()) StatusPill(rec.operation, IndigoLight)
                            }
                            StatusPill(rec.confirm, if (done) EmeraldAccent else if (rec.confirm.contains("异常")) RoseError else AmberAccent)
                        }
                        if (rec.plannedHint.isNotBlank()) Text("提示：${rec.plannedHint}", style = MaterialTheme.typography.labelSmall, color = AmberAccent)
                        val extras = listOfNotNull(
                            rec.newLitters.takeIf { it.isNotBlank() }?.let { "新窝:$it(${rec.birthCount}只)" },
                            rec.deathMouseIds.takeIf { it.isNotBlank() }?.let { "死亡:$it" }
                        ).joinToString(" · ")
                        if (extras.isNotBlank()) Text(extras, style = MaterialTheme.typography.bodySmall, color = EmeraldAccent)
                    }
                }
            }
        }
    }

    editingRowIndex?.let { idx ->
        val sheet = activeSheet ?: return@let
        val rec = sheet.records.getOrNull(idx) ?: return@let
        CageChangeRowEditorDialog(
            record = rec,
            onSave = { updated ->
                val nextRecords = sheet.records.toMutableList().also { it[idx] = updated }
                activeSheet = sheet.copy(records = nextRecords)
                editingRowIndex = null
            },
            onDismiss = { editingRowIndex = null }
        )
    }

    if (showHistoryDialog) {
        Dialog(onDismissRequest = { showHistoryDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.92f).heightIn(max = 560.dp),
                shape = MaterialTheme.shapes.large,
                color = SlateSurface,
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("历史换笼记录单", style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { showHistoryDialog = false }) { Icon(Icons.Rounded.Close, contentDescription = "关闭历史记录") }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(colony.cageChangeSheets, key = { _, s -> s.id }) { _, s ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SlateSurfaceContainer),
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier.fillMaxWidth().clickable { activeSheet = s; showHistoryDialog = false }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${s.room} · 第${s.weekNo}周 (${s.rackCode}架)", style = MaterialTheme.typography.titleSmall)
                                        Text("${s.dateStart} · 换笼人:${s.operator} · ${s.records.size} 笼", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    IconButton(onClick = { viewModel.deleteCageChangeSheet(s.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除历史周单", tint = RoseError)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CageChangeRowEditorDialog(
    record: CageChangeRecord,
    onSave: (CageChangeRecord) -> Unit,
    onDismiss: () -> Unit
) {
    var countedNum by remember(record) { mutableStateOf(record.countedNumbered) }
    var countedUnnum by remember(record) { mutableStateOf(record.countedUnnumbered) }
    var newLitters by remember(record) { mutableStateOf(record.newLitters) }
    var birthCount by remember(record) { mutableStateOf(record.birthCount) }
    var birthDate by remember(record) { mutableStateOf(record.birthDate) }
    var deathIds by remember(record) { mutableStateOf(record.deathMouseIds) }
    var operation by remember(record) { mutableStateOf(record.operation) }
    var confirm by remember(record) { mutableStateOf(record.confirm) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("核对笼位 ${record.cageLabelSnapshot.ifBlank { record.cageId }}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("库内参考：已编号 ${record.refNumberedCount} 只 + 未编号 ${record.refUnnumberedCount} 只", style = MaterialTheme.typography.labelSmall, color = IndigoLight)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = countedNum, onValueChange = { countedNum = it }, label = { Text("实清成鼠") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = countedUnnum, onValueChange = { countedUnnum = it }, label = { Text("实清幼鼠") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newLitters, onValueChange = { newLitters = it }, label = { Text("新产窝号") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = birthCount, onValueChange = { birthCount = it }, label = { Text("新生只数") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = birthDate, onValueChange = { birthDate = it }, label = { Text("新窝出生日期 (可空)") }, singleLine = true)
                OutlinedTextField(value = deathIds, onValueChange = { deathIds = it }, label = { Text("死亡鼠编号（空格/逗号分隔）") }, singleLine = true)

                Text("处理类型", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CAGE_CHANGE_OPERATIONS.forEach { op ->
                        FilterChip(selected = operation == op, onClick = { operation = op }, label = { Text(op) })
                    }
                }
                Text("确认状态", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CAGE_CHANGE_CONFIRM_STATUSES.forEach { st ->
                        FilterChip(selected = confirm == st, onClick = { confirm = st }, label = { Text(st) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    record.copy(
                        countedNumbered = countedNum,
                        countedUnnumbered = countedUnnum,
                        newLitters = newLitters,
                        birthCount = birthCount,
                        birthDate = birthDate,
                        deathMouseIds = deathIds,
                        operation = operation,
                        confirm = confirm
                    )
                )
            }) { Text("保存行记录") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
