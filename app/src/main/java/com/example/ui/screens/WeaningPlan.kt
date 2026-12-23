package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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

internal fun groupedLitters(pending: List<Litter>, cages: Map<String, Cage>) =
    pending.groupBy { l ->
        val cage = cages[l.cageId]
        WeaningRack(cage?.zone ?: l.zone, cage?.let(CageIdentity::rack) ?: "其他")
    }.toList().sortedWith(compareBy({ it.first.zone }, { it.first.name.toIntOrNull() ?: Int.MAX_VALUE }, { it.first.name }))

@Composable
internal fun WeaningRackMap(key: WeaningRack, group: List<Litter>, cages: Map<String, Cage>,
                           colony: ColonySnapshot, ids: MutableList<String>) {
    val (zone, rack) = key
    val grid = CageLayoutHelper.buildRackGrid(zone, rack)
    val bySlot = group.groupBy { l ->
        CageIdentity.slotKey(cages[l.cageId]?.let(CageIdentity::display) ?: l.cageId, rack)
    }
    val slots = grid.rows.indices.map { r -> grid.columns.indices.map { c -> grid.slotLabel(c, r) } }
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        slots.forEach { row ->
            Row {
                row.forEach { slot ->
                    val litters = bySlot[CageIdentity.slotKey(slot, rack)].orEmpty()
                    Column(Modifier.width(108.dp).padding(2.dp)) {
                        if (litters.isEmpty()) Text(slot, Modifier.padding(10.dp), color = MaterialTheme.colorScheme.outline)
                        litters.forEach { l -> PlanChip(l, slot, ids) }
                    }
                }
            }
        }
    }
    val placed = slots.flatten().map { CageIdentity.slotKey(it, rack) }.toSet()
    bySlot.filterKeys { it !in placed }.values.flatten().forEach { l ->
        PlanChip(l, CageIdentity.labelFor(colony.cages, l.cageId), ids)
    }
}

@Composable
internal fun PlanReview(colony: ColonySnapshot, queue: List<Litter>, vm: MainViewModel,
                        back: () -> Unit, saved: () -> Unit) {
    var picker by remember { mutableStateOf("") }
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
                Text("可选分笼计划 · 也可以稍后在 Excel 填写", style = MaterialTheme.typography.bodySmall)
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
            Text(if (busy) "正在保存…" else "保存记录表并进入导出")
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
            TextButton({ vm.selectedWeaningSheet = null; vm.openWeanedSelection = true; goToGenotyping() }) {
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
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    WorkbookActions(sheet, colony, vm)
                    SheetActions(sheet.rows) { vm.showNotice(it) }
                    HorizontalDivider()
                    Text("逐窝回填 · 也可在 Excel 填好后整表导入")
                }
                itemsIndexed(sheet.rows) { index, row ->
                    val litter = pending.singleOrNull { normalizeLitterId(it.id) == row.litterId }
                    val receipt = sheet.receipts[index]
                    val name = litterLabel(row.litterId) + " · " + row.position
                    when {
                        receipt != null -> Text(name + " · 已建卡 " + receipt.size + " 只")
                        litter == null -> Text(name + " · 当前分区无唯一待离乳记录")
                        else -> OutlinedButton({ enter(litter, sheet.id) }) { Text(name + " · 回填并建卡") }
                    }
                }
            }
        }
        Button(enabled = sheet.mice.isNotEmpty(), onClick = {
            vm.selectedWeaningSheet = sheet.id
            vm.openWeanedSelection = true
            goToGenotyping()
        }, modifier = Modifier.fillMaxWidth()) { Text("导入基因鉴定 · 本表已建卡 " + sheet.mice.size + " 只") }
    }
}

@Composable
private fun PlanChip(l: Litter, slot: String, ids: MutableList<String>) {
    val days = ageInDays(l.birthDate)
    val status = when {
        days == null -> "待核对"
        days > 21 -> "超龄"
        days == 21 -> "到龄"
        else -> "未到龄"
    }
    FilterChip(l.id in ids, { if (!ids.remove(l.id)) ids.add(l.id) }, {
        Text(slot + " · " + litterLabel(l.id) + "\n" + status + " P" + (days ?: "?"),
            color = if ((days ?: 0) >= 21) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    })
}
