package com.example.ui.screens

import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.MainViewModel
import com.example.ui.components.CageTreePickerDialog

@Composable
internal fun WeaningPlan(colony: ColonySnapshot, pending: List<Litter>, vm: MainViewModel,
    map: Boolean, toggle: () -> Unit, enter: (Litter) -> Unit) {
    val context = LocalContext.current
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
            Text("当前分区选择 " + queue.size + " 窝 · 先出生先录入 · 计划仅本次会话有效")
            listOf("公" to vm.plannedMale, "母" to vm.plannedFemale).forEach { (sex, refs) ->
                OutlinedButton({ picker = sex }) { Text("添加" + sex + "鼠目标笼") }
                refs.toList().forEach { ref ->
                    TextButton({ refs.remove(ref) }) { Text(display(ref) + " ×") }
                }
            }
            Button({
                val rows = queue.map { l -> listOf(litterLabel(l.id), l.birthDate, source(l),
                    vm.plannedMale.joinToString(transform = ::display), vm.plannedFemale.joinToString(transform = ::display),
                    "", "", "", "", "") }
                val view = WebView(context)
                view.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        view.webViewClient = WebViewClient()
                        val title = "剪尾离乳-" + todayIso()
                        context.getSystemService(PrintManager::class.java)?.print(title, view.createPrintDocumentAdapter(title), null)
                    }
                }
                view.loadDataWithBaseURL(null, weaningHtml(rows), "text/html", "UTF-8", null)
            }) { Text("打印空白记录表 / 存为 PDF") }
            queue.forEach { l ->
                TextButton({ enter(l) }) { Text(l.birthDate + " · " + litterLabel(l.id) + " · " + source(l) + " 录入实数") }
            }
            TextButton({ ids.clear(); vm.plannedMale.clear(); vm.plannedFemale.clear() }) { Text("清空本次计划") }
        }
    }
    if (picker.isNotEmpty()) CageTreePickerDialog(cages = colony.cages, mice = colony.mice,
        zones = colony.zones, racks = colony.racks, currentCageId = "", onSelect = { ref ->
            val refs = if (picker == "公") vm.plannedMale else vm.plannedFemale
            if (ref !in refs) refs.add(ref)
            picker = ""
        }, onDismiss = { picker = "" })
}

internal fun weaningHtml(rows: List<List<String>>) = buildString {
    append("<meta charset=utf-8><style>table{border-collapse:collapse;width:100%}td,th{border:1px solid;padding:5px;font-size:11px}td{height:52px;min-width:30px}tr{break-inside:avoid}</style>")
    append("<h3>剪尾离乳记录　日期 __________　记录人 __________</h3><table><thead><tr>")
    listOf("窝号","出生","原笼","公目标","母目标","公数","母数","公编号范围","母编号范围","备注").forEach { append("<th>"+it+"</th>") }
    append("</tr></thead><tbody>")
    rows.forEach { row ->
        append("<tr>")
        row.forEach { append("<td>"+it.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")+"</td>") }
        append("</tr>")
    }
    append("</tbody></table>")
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
