package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.MainViewModel
import com.example.ui.components.CageTreePickerDialog

internal data class WeaningRack(val zone: String, val name: String) {
    val title get() = zone.ifBlank { "未分区" } + " · " + name + "号架"
}

internal fun oldestFirst(litters: List<Litter>) = litters.sortedByDescending { ageInDays(it.birthDate) ?: Int.MIN_VALUE }

internal fun groupedLitters(pending: List<Litter>, cages: Map<String, Cage>) =
    pending.groupBy { l ->
        val cage = cages[l.cageId]
        WeaningRack(cage?.zone ?: l.zone, cage?.let(CageIdentity::rack) ?: "其他")
    }.toList().sortedWith(compareBy({ it.first.zone }, { it.first.name.toIntOrNull() ?: Int.MAX_VALUE }, { it.first.name }))

@Composable
internal fun PlanReview(colony: ColonySnapshot, queue: List<Litter>, vm: MainViewModel,
                        back: () -> Unit, saved: () -> Unit) {
    var picker by remember { mutableStateOf("") }
    var planCages by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    val cages = remember(colony.cages) { colony.cages.associateBy { it.id } }
    fun clearSelection() {
        vm.plannedLitters.removeAll(queue.map { it.id }.toSet())
        if (vm.plannedLitters.isEmpty()) {
            vm.plannedMale.clear()
            vm.plannedFemale.clear()
        }
        back()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(back, enabled = !busy) { Text("返回选窝") }
            Text("核对 " + queue.size + " 窝 · 按出生先后", Modifier.weight(1f))
            TextButton({ clearSelection() }, enabled = !busy) { Text("清空") }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                TextButton({ planCages = !planCages }) { Text(if (planCages) "收起预选笼位" else "预选公母暂存笼位（可跳过）") }
                if (planCages) {
                    Row {
                        OutlinedButton({ picker = "公" }, enabled = !busy) { Text("＋公鼠目标笼") }
                        OutlinedButton({ picker = "母" }, enabled = !busy) { Text("＋母鼠目标笼") }
                    }
                    listOf("公" to vm.plannedMale, "母" to vm.plannedFemale).forEach { (sex, refs) ->
                        refs.toList().forEach { ref ->
                            TextButton({ refs.remove(ref) }, enabled = !busy) {
                                Text(sex + " · " + CageIdentity.referencePreview(colony.cages, ref) + " ×")
                            }
                        }
                    }
                }
            }
            items(queue, key = { it.id }) { l ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(litterLabel(l.id) + " · " + l.birthDate + " · " + l.count + "只")
                        Text(cages[l.cageId]?.let(CageIdentity::qualified) ?: l.cageId, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton({
                        if (queue.size == 1) clearSelection() else vm.plannedLitters.remove(l.id)
                        problem = ""
                    }, enabled = !busy) { Text("移除") }
                }
                HorizontalDivider()
            }
        }
        if (problem.isNotBlank()) Text(problem, color = MaterialTheme.colorScheme.error)
        Button({
            busy = true
            vm.saveWeaningSheet(sheetRows(queue, colony.cages, vm.plannedMale, vm.plannedFemale)) { error ->
                busy = false
                if (error == null) saved() else problem = error
            }
        }, enabled = !busy && queue.isNotEmpty(), modifier = Modifier.fillMaxWidth().testTag("save_weaning_sheet")) {
            Text(if (busy) "正在保存…" else "保存并进入回录 / 打印")
        }
    }
    if (picker.isNotEmpty()) CageTreePickerDialog(cages = colony.cages, mice = colony.mice,
        zones = colony.zones, racks = colony.racks, currentCageId = "", onSelect = { ref ->
            val refs = if (picker == "公") vm.plannedMale else vm.plannedFemale
            if (ref !in refs) refs.add(ref)
            picker = ""
        }, onDismiss = { picker = "" })
}

@Composable
internal fun SavedWeaningSheets(colony: ColonySnapshot, pending: List<Litter>, vm: MainViewModel,
    saved: List<WeaningSheet>, goToGenotyping: () -> Unit, enter: (Litter, String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (vm.weanedIds.isNotEmpty()) {
            TextButton({ vm.selectedWeaningSheet = vm.lastCardSheet; vm.openWeanedSelection = true; goToGenotyping() }) {
                Text("带入本次离乳记录 · 前往新建鉴定")
            }
        }
        if (saved.isEmpty()) {
            Text("此分区暂无记录表，请先选窝并保存。")
            return
        }
        val sheet = saved.find { it.id == vm.selectedWeaningSheet } ?: saved.first()
        val pickerState = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(sheet.id) { pickerState.scrollToItem(saved.indexOf(sheet)) }
        LazyRow(state = pickerState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(saved, key = { it.id }) { item ->
                FilterChip(item.id == sheet.id, { vm.selectedWeaningSheet = item.id }, {
                    Text(item.label + "  " + item.receipts.size + "/" + item.rows.size + "窝")
                })
            }
        }
        key(sheet.id) {
            var preview by remember { mutableStateOf<CardImport?>(null) }
            var busy by remember { mutableStateOf(false) }
            var message by remember { mutableStateOf("") }
            val draft = vm.weaningDraft
            fun field(index: Int, col: Int) = sheet.receiptId(index) + "/" + col
            fun values(index: Int) = List(4) { draft[field(index, it)].orEmpty() }
            val hasInput = sheet.rows.indices.any { it !in sheet.receipts && values(it).any(String::isNotBlank) }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    WorkbookActions(sheet, colony, vm)
                    SheetActions(sheet.rows) { vm.showNotice(it) }
                    HorizontalDivider()
                    Text("直接回录 · 按公母分行，空窝跳过", style = MaterialTheme.typography.titleSmall)
                    Text("编号如 001-004,007，暂存笼如 1-E-5。多笼用分号对应分组。", style = MaterialTheme.typography.bodySmall)
                }
                itemsIndexed(sheet.rows, key = { i, _ -> sheet.receiptId(i) }) { index, row ->
                    val litter = pending.singleOrNull { normalizeLitterId(it.id) == row.litterId }
                    val receipt = sheet.receipts[index]
                    val name = litterLabel(row.litterId) + " · " + row.position
                    when {
                        receipt != null -> Text(name + " · 已核对，建卡 " + receipt.size + " 只" +
                            (litter?.let { "，剩余 " + it.count + " 只可重新导出" } ?: ""))
                        litter == null -> Text(name + " · 当前分区无唯一待离乳记录")
                        else -> Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(name + " · P" + (ageInDays(row.birth) ?: "?"), Modifier.weight(1f))
                                    TextButton(onClick = { enter(litter, sheet.id) },
                                        enabled = !busy && values(index).all(String::isBlank)) { Text("逐只录入") }
                                }
                                listOf("公", "母").forEachIndexed { sex, label ->
                                    val number = field(index, sex * 2 + 1)
                                    val cage = field(index, sex * 2)
                                    val count = sheetNumbers(draft[number].orEmpty())?.size
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(draft[number].orEmpty(), { draft[number] = it },
                                            label = { Text(label + "编号 · " + (count ?: "?") + "只") },
                                            singleLine = true, enabled = !busy, isError = count == null,
                                            modifier = Modifier.weight(1.25f).testTag("numbers_" + index + "_" + sex))
                                        OutlinedTextField(draft[cage].orEmpty(), { draft[cage] = it },
                                            label = { Text(label + "暂存笼") }, singleLine = true, enabled = !busy,
                                            modifier = Modifier.weight(1f).testTag("cage_" + index + "_" + sex))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
            if (hasInput) {
                Button(enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("preview_direct_cards"), onClick = {
                    val cells = sheet.rows.mapIndexed { index, row ->
                        listOf(litterLabel(row.litterId), row.position) + values(index)
                    }
                    try {
                        preview = prepareCards(sheet, cells, colony.cages, colony.litters, colony.mice)
                        message = ""
                    } catch (e: IllegalArgumentException) {
                        message = e.message ?: "请核对回录内容"
                    }
                }) { Text("核对并整批建卡") }
            } else if (sheet.mice.isNotEmpty()) {
                Button(onClick = {
                    vm.selectedWeaningSheet = sheet.id
                    vm.openWeanedSelection = true
                    goToGenotyping()
                }, modifier = Modifier.fillMaxWidth()) { Text("前往鉴定选样 · 本表已建卡 " + sheet.mice.size + " 只") }
            }
            preview?.let { plan ->
                CardReview(plan, busy, { preview = null }) {
                    busy = true
                    vm.importCards(plan) { error ->
                        message = error.orEmpty()
                        busy = false
                        preview = null
                    }
                }
            }
        }
    }
}
