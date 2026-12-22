package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.MainViewModel
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun StrainPicker(colony: ColonySnapshot, zones: List<FacilityZone>, value: String, id: String,
                 select: (String, String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var global by remember(zones) { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val linked = colony.strains.find { it.id == id }
    val scope = zones.joinToString("、") { it.name }.ifBlank { "未指定分区" }
    OutlinedButton({ expanded = true }, Modifier.fillMaxWidth()) {
        Text("品系 · $scope · " + value.ifBlank { "待选择" })
    }
    if (value.isNotBlank() && linked == null) Text("历史或自填文本，选择目录项可手动关联")
    if (linked != null && (!linked.enabled || linked.name != value))
        Text("关联档案 · " + linked.name + if (linked.enabled) "" else "（停用）")
    if (expanded) AlertDialog(
        onDismissRequest = { expanded = false },
        title = { Text(if (global) "全局目录与历史" else "$scope · 共同启用品系") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("名称、别名或自填文本") })
                TextButton({ global = !global }) { Text(if (global) "返回分区" else "查看全局及历史") }
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    colony.strains.filter { s ->
                        s.enabled && (global || zones.isNotEmpty() && zones.all { it.id in s.zones }) &&
                            listOf(s.name, s.category, s.aliases, s.notes).any { it.contains(query, true) }
                    }.forEach { s ->
                        TextButton({ select(s.name, s.id); expanded = false; query = ""; global = false }) { Text(s.name + " · " + s.category) }
                    }
                    if (global) colony.mice.map { it.strain }.distinct().filter { it.isNotBlank() && it.contains(query, true) }.forEach {
                        TextButton({ select(it, ""); expanded = false; query = ""; global = false }) { Text("仅文本 · $it") }
                    }
                }
            }
        },
        confirmButton = { TextButton({ select(query.trim(), ""); expanded = false; query = ""; global = false }) { Text(if (query.isBlank()) "清空" else "使用自填文本") } },
        dismissButton = { TextButton({ expanded = false }) { Text("取消") } }
    )
}

@Composable
fun GenotypePicker(colony: ColonySnapshot, id: String, value: String, change: (String) -> Unit) {
    val profile = colony.strains.find { it.id == id }
    val labels = listOf("待鉴定", "未测", "未知")
    val loci = profile?.genes.orEmpty()
    if (loci.size > 1) {
        val names = loci.associateWith { gene ->
            colony.genes.find { it.id == gene }?.let { it.shortName.ifBlank { it.name } } ?: gene
        }
        val parts = value.split("; ").associate { it.substringBefore(": ") to it.substringAfter(": ", "待鉴定") }
        val structured = names.values.distinct().size == names.size && parts.keys == names.values.toSet() &&
            value.split("; ").size == names.size && value.split("; ").all { ": " in it }
        if (structured || value in labels || value.isBlank()) loci.forEach { gene ->
            val name = names.getValue(gene)
            val choices = colony.strains.singleOrNull {
                it.enabled && it.genes == listOf(gene) && it.choices.isNotBlank()
            }?.choices.orEmpty()
            EntryChoice(parts[name] ?: "待鉴定", { choice ->
                change(loci.joinToString("; ") {
                    val key = names.getValue(it)
                    key + ": " + (if (it == gene) choice else parts[key] ?: "待鉴定")
                })
            }, name, labels + choices.split(","))
        }
    }
    EntryChoice(value, change, "基因型（人工录入）", labels + profile?.choices.orEmpty().split(","))
}

private fun List<String>.toggleId(id: String) = if (id in this) this - id else this + id

@Composable
fun StrainLibrary(colony: ColonySnapshot, vm: MainViewModel) {
    var open by remember { mutableStateOf(false) }
    var original by remember { mutableStateOf<Strain?>(null) }
    var draft by remember { mutableStateOf<Strain?>(null) }
    var search by remember { mutableStateOf("") }
    var zone by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    OutlinedButton({ open = true }, Modifier.fillMaxWidth()) { Text("管理分区品系库 · " + colony.strains.size) }
    if (!open) return
    val item = draft
    fun back() {
        if (busy) return
        error = ""
        if (item != null) draft = null else open = false
    }
    AlertDialog(onDismissRequest = { back() }, title = { Text(if (item == null) "分区品系库" else "品系档案") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item == null) {
                    OutlinedTextField(search, { search = it }, label = { Text("搜索名称、别名、分类或注释") })
                    colony.zones.forEach { z ->
                        FilterChip(zone == z.id, { zone = if (zone == z.id) "" else z.id }, { Text(z.name) })
                    }
                    colony.strains.filter { s -> (zone.isEmpty() || zone in s.zones) &&
                        listOf(s.name, s.aliases, s.category, s.notes).any { it.contains(search, true) }
                    }.forEach { s ->
                        TextButton({ original = s; draft = s }) {
                            Text(s.name + " · " + s.category + if (s.enabled) "" else "（已停用）")
                        }
                    }
                } else {
                    OutlinedTextField(item.name, { draft = item.copy(name = it) }, label = { Text("名称") })
                    OutlinedTextField(item.aliases, { draft = item.copy(aliases = it) }, label = { Text("别名") })
                    OutlinedTextField(item.category, { draft = item.copy(category = it) }, label = { Text("分类") })
                    OutlinedTextField(item.notes, { draft = item.copy(notes = it) }, label = { Text("备注、启动子、组织、用途") })
                    OutlinedTextField(item.choices, { draft = item.copy(choices = it.replace('，', ',')) }, label = { Text("人工候选，用逗号分隔") })
                    Row {
                        TextButton({ draft = item.copy(rank = item.rank - 1) }) { Text("提前") }
                        Text("排序 " + item.rank)
                        TextButton({ draft = item.copy(rank = item.rank + 1) }) { Text("延后") }
                    }
                    FilterChip(item.enabled, { draft = item.copy(enabled = !item.enabled) }, { Text(if (item.enabled) "已启用" else "已停用") })
                    Text("常用分区")
                    colony.zones.forEach { z ->
                        FilterChip(z.id in item.zones, { draft = item.copy(zones = item.zones.toggleId(z.id)) }, { Text(z.name) })
                    }
                    Text("关联位点（可多选，未配置可留空）")
                    colony.genes.forEach { g ->
                        FilterChip(g.id in item.genes, { draft = item.copy(genes = item.genes.toggleId(g.id)) }, { Text(g.shortName.ifBlank { g.name }) })
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (item == null) TextButton({
                original = null
                draft = Strain(UUID.randomUUID().toString(), "", zones = listOf(zone).filter { it.isNotBlank() })
            }) { Text("新增品系") }
            else Button(enabled = !busy && item.name.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    try {
                        vm.saveStrain(original, item.copy(name = item.name.trim()))
                        draft = null
                        error = ""
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = e.localizedMessage ?: "保存失败" }
                    finally { busy = false }
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton({ back() }) { Text(if (item == null) "关闭" else "返回") } }
    )
}
