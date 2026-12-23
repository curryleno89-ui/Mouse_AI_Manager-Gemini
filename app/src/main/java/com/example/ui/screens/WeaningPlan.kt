package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.MainViewModel
import com.example.ui.components.CageTreePickerDialog

@Composable
internal fun WeaningPlan(colony: ColonySnapshot, pending: List<Litter>, vm: MainViewModel,
    map: Boolean, toggle: () -> Unit, goToGenotyping: () -> Unit, enter: (Litter, String) -> Unit) {
    val saved = remember(colony.auditLogs) { weaningSheets(colony.auditLogs) }
    val ids = vm.plannedLitters
    val queue = pending.filter { it.id in ids }
    val cages = colony.cages.associateBy { it.id }
    fun source(l: Litter) = cages[l.cageId]?.let(CageIdentity::qualified) ?: l.cageId
    fun display(ref: String) = CageIdentity.referencePreview(colony.cages, ref)
    var picker by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(toggle) { Text(if (map) "切换窝列表" else "按笼架选窝") }
        if (map) {
            Text("按架查看 · 红色到龄或超龄 · 同笼可分窝选择")
            pending.groupBy { l -> cages[l.cageId]?.let { it.zone to CageIdentity.rack(it) } ?: (l.zone to "其他") }
                .forEach { (key, group) ->
                    val (zone, rack) = key
                    val grid = CageLayoutHelper.buildRackGrid(zone, rack)
                    val bySlot = group.groupBy { l ->
                        CageIdentity.slotKey(cages[l.cageId]?.let(CageIdentity::display) ?: l.cageId, rack)
                    }
                    Text(grid.title)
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
        }
        if (queue.isNotEmpty()) {
            Text("当前分区选择 " + queue.size + " 窝 · 先出生先录入 · 确认后保存到本机")
            listOf("公" to vm.plannedMale, "母" to vm.plannedFemale).forEach { (sex, refs) ->
                OutlinedButton({ picker = sex }) { Text("添加" + sex + "鼠目标笼") }
                refs.toList().forEach { ref ->
                    TextButton({ refs.remove(ref) }) { Text(display(ref) + " ×") }
                }
            }
            queue.forEach { l -> Text(l.birthDate + " · " + litterLabel(l.id) + " · " + source(l)) }
            val rows = sheetRows(queue, colony.cages, vm.plannedMale, vm.plannedFemale)
            Button({ vm.saveWeaningSheet(rows) }) { Text("确认并保存记录表，下一步打印或回填") }
            Text("保存后可导出 Excel 填写并整表建卡，也可打印或保存 PDF。")
            TextButton({ ids.clear(); vm.plannedMale.clear(); vm.plannedFemale.clear() }) { Text("清空本次计划") }
        }
        if (saved.isNotEmpty()) {
            Text("已保存记录表 · 点击切换，按纸表回填", style = MaterialTheme.typography.titleMedium)
            val sheet = saved.find { it.id == vm.selectedWeaningSheet } ?: saved.first()
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                saved.forEach { item ->
                    FilterChip(item.id == sheet.id, { vm.selectedWeaningSheet = item.id },
                        { Text(item.label + "  " + item.receipts.size + "/" + item.rows.size + "窝") })
                }
            }
            key(sheet.id) {
                WorkbookActions(sheet, colony, vm)
                SheetActions(sheet.rows) { vm.showNotice(it) }
            }
            sheet.rows.forEachIndexed { index, row ->
                val litter = pending.find { normalizeLitterId(it.id) == row.litterId }
                val receipt = sheet.receipts[index]
                val name = litterLabel(row.litterId) + " · " + row.position
                when {
                    receipt != null -> Text(name + " · 已建卡 " + receipt.size + " 只")
                    litter == null -> Text(name + " · 当前分区无待离乳记录")
                    else -> OutlinedButton({ enter(litter, sheet.id) }) { Text(name + " · 回填并建卡") }
                }
            }
            Button(enabled = sheet.mice.isNotEmpty(), onClick = {
                vm.selectedWeaningSheet = sheet.id
                vm.openWeanedSelection = true
                goToGenotyping()
            }) { Text("导入基因鉴定 · 本表已建卡 " + sheet.mice.size + " 只") }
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
