package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.CageTreePickerDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardSelectionBar(
    count: Int,
    onClear: () -> Unit,
    onDetails: (() -> Unit)?,
    onBatch: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("已选 ${count} 只", modifier = Modifier.padding(top = 12.dp))
            if (onDetails != null) TextButton(onClick = onDetails) { Text("查看详情") }
            TextButton(onClick = onClear) { Text("清空") }
            Button(onClick = onBatch, enabled = count > 0) { Text("批量操作") }
        }
    }
}

/** Separate configuration and final confirmation; errors retain the preview for inspection. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardBatchDialog(
    mice: List<Mouse>,
    colony: ColonySnapshot,
    onApply: suspend (BoardBatchEdit) -> Unit,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val frozenCages = remember(mice) { colony.cages.filter { c -> mice.any { it.cageId == c.id } } }
    var field by remember { mutableStateOf(MouseField.STAGE) }
    var clearField by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(BoardBatchKind.MOVE) }
    var target by remember { mutableStateOf<Cage?>(null) }
    var value by remember { mutableStateOf("") }
    var strainId by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<BoardBatchEdit?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (preview == null) "批量操作 · ${mice.size} 只" else "核对并确认 · ${preview!!.kind.title}") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preview == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BoardBatchKind.entries.forEach { option ->
                            FilterChip(selected = kind == option, onClick = { kind = option; clearField = false; value = ""; strainId = ""; error = null },
                                label = { Text(option.title) })
                        }
                    }
                    when (kind) {
                        BoardBatchKind.MOVE -> OutlinedButton(onClick = { picking = true }) {
                            Text(target?.let(CageIdentity::qualified) ?: "选择现有目标笼位")
                        }
                        BoardBatchKind.GENDER -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(MouseGender.M, MouseGender.F, MouseGender.UNKNOWN).forEach { gender ->
                                FilterChip(selected = value == gender, onClick = { value = gender }, label = { Text(genderDisplay(gender)) })
                            }
                        }
                        BoardBatchKind.STRAIN -> {
                            val zones = colony.zones.filter { z -> frozenCages.any { it.zone == z.name } }
                            Text("仅修改品系，保留笼位及基因型 · " + mice.size + " 只")
                            com.example.ui.components.StrainPicker(colony, zones, value, strainId) { name, key ->
                                value = name
                                strainId = key
                            }
                        }
                        BoardBatchKind.CLASSIFY -> {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MouseField.editable.forEach { choice ->
                                    FilterChip(field == choice, {
                                        field = choice
                                        value = ""
                                        clearField = false
                                        error = null
                                    }, { Text(choice.title) })
                                }
                            }
                            if (!clearField) com.example.ui.components.ClassificationChoice(field, colony.mice, value) { value = it }
                            FilterChip(clearField, { clearField = !clearField; value = "" }, { Text("清空所选字段") })
                            Text("只修改所选字段，保留基因型和配繁状态")
                        }
                        BoardBatchKind.DEATH -> {
                            Text("仅登记已发生的死亡，可通过档案恢复。不删除小鼠记录。", color = MaterialTheme.colorScheme.error)
                            OutlinedTextField(value, { value = it }, label = { Text("原因（可选）") })
                        }
                    }
                } else {
                    val edit = preview!!
                    Text(when (edit.kind) {
                        BoardBatchKind.MOVE -> "目标：${CageIdentity.qualified(requireNotNull(edit.target))}"
                        BoardBatchKind.GENDER -> "性别 → ${genderDisplay(edit.value)}"
                        BoardBatchKind.STRAIN -> "品系 → ${edit.value}"
                        BoardBatchKind.CLASSIFY -> requireNotNull(edit.field).title + " → " + edit.value.trim().ifEmpty { "未分类" }
                        BoardBatchKind.DEATH -> "状态 → 死亡；原因：${edit.value.ifBlank { "未填写" }}"
                    }, style = MaterialTheme.typography.titleSmall)
                    edit.target?.let { dst ->
                        val occupied = colony.mice.count { it.cageId == dst.id && isMouseAlive(it.status) }
                        val arriving = mice.count { it.cageId != dst.id }
                        if (dst.capacity > 0 && occupied + arriving > dst.capacity) {
                            Text("容量提醒：预计 ${occupied + arriving}/${dst.capacity} 只，请核对后再确认。", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text("仅影响下面列出的已编号小鼠，不移动出生窝或修改其他档案。")
                }
                HorizontalDivider()
                mice.forEach { m ->
                    Column {
                        Text("${mouseToeDisplay(m)} · ${genderDisplay(m.gender)} · ${m.id}", style = MaterialTheme.typography.bodyMedium)
                        Text(frozenCages.find { it.id == m.cageId }?.let(CageIdentity::qualified) ?: m.cageId,
                            style = MaterialTheme.typography.bodySmall)
                        preview?.field?.let { f ->
                            Text("原" + f.title + " · " + f.value(m).ifBlank { "未分类" }, style = MaterialTheme.typography.bodySmall)
                        }
                        if (preview?.kind == BoardBatchKind.STRAIN) Text("原品系：${m.strain.ifBlank { "未填" }}", style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                val existing = preview
                if (existing == null) {
                    val draft = BoardBatchEdit(mice, frozenCages, kind, if (kind == BoardBatchKind.MOVE) target else null, value, strainId,
                        field.takeIf { kind == BoardBatchKind.CLASSIFY }, clearField)
                    try { draft.validate(); preview = draft; error = null }
                    catch (e: Exception) { error = e.message ?: "请核对输入" }
                } else {
                    busy = true
                    scope.launch {
                        try { onApply(existing); onSuccess() }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.localizedMessage ?: "操作未完成" }
                        finally { busy = false }
                    }
                }
            }) { Text(if (busy) "正在保存…" else if (preview == null) "预览" else "确认写入") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = {
                if (preview == null) onDismiss() else { preview = null; error = null }
            }) { Text(if (preview == null) "取消" else "返回修改") }
        }
    )
    if (picking) {
        CageTreePickerDialog(colony.cages, colony.mice, colony.zones, colony.racks,
            currentCageId = target?.let { CageIdentity.explicit(it.id) }.orEmpty(),
            onSelect = { ref ->
                target = runCatching { CageIdentity.resolve(colony.cages, ref) }.getOrNull()
                error = if (target == null) "批量调笼只允许选择现有笼位" else null
                picking = false
            }, onDismiss = { picking = false })
    }
}
