package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.*
import org.json.JSONArray
import org.json.JSONObject

internal data class StrainRecord(
    val name: String,
    val rooms: Set<String>,
    val info: String = "",
    val loci: Set<String> = emptySet(),
    val genotypes: Set<String> = emptySet()
)

internal fun ColonySnapshot.roomKey(name: String) =
    (zones + SeedData.defaultZones()).firstOrNull { it.name == name }?.id ?: "name:$name"

internal fun ColonySnapshot.entryRoom(cage: String, fallback: String): String =
    runCatching { CageIdentity.resolve(cages, cage)?.zone }.getOrNull()?.ifBlank { fallback } ?: fallback

internal fun List<StrainRecord>.enabledIn(rooms: Set<String>) =
    filter { rooms.isNotEmpty() && it.rooms.containsAll(rooms) }.map { it.name }.sorted()

internal fun ColonySnapshot.locusSummary(id: String): String {
    if (id.startsWith("label:")) return id.removePrefix("label:") + " · 未关联方案"
    val gene = genes.find { it.id == id } ?: return "位点关联失效，请核对基因库"
    val version = geneAssayVersions.find { it.id == gene.currentVersionId && it.geneId == id }
        ?: return gene.name + " · 未配置方案"
    return gene.name + " · " + gene.assayType + " " + version.versionLabel
}

internal fun ColonySnapshot.entryDefaults(context: Context, room: String) =
    context.getSharedPreferences("entry_form_" + roomKey(room), Context.MODE_PRIVATE)

internal class StrainLibrary(private val context: Context) {
    private val prefs = context.getSharedPreferences("strain_library_v1", Context.MODE_PRIVATE)
    var records by mutableStateOf(load(context))
        private set

    private fun load(context: Context): List<StrainRecord> {
        val center = JSONObject(context.assets.open("center_strains.json").bufferedReader().use { it.readText() })
        val local = setOf("Ai14-flox", "ErbB4-flox", "Villin-Cre", "SKO", "C57")
        val genes = mapOf("ErbB4-flox" to "gene_erbb4_flox", "Villin-Cre" to "gene_villin_cre")
        return (local + center.keys().asSequence().toSet() + prefs.all.keys).sorted().map { name ->
            val saved = prefs.getString(name, null)?.let { JSONObject(it) }
            fun values(key: String): Set<String> {
                val a = saved?.optJSONArray(key) ?: return emptySet()
                return (0 until a.length()).map { a.getString(it) }.toSet()
            }
            val rooms = buildSet {
                if (name in local) add("zone_104")
                if (center.has(name)) add("zone_ac")
            }
            StrainRecord(name, if (saved == null) rooms else values("rooms"), center.optString(name, ""),
                if (saved == null) setOfNotNull(genes[name]) else values("loci"), values("genotypes"))
        }
    }

    fun exportText(): String {
        val entries = JSONObject()
        prefs.all.forEach { (name, raw) -> entries.put(name, JSONObject(raw as String)) }
        return JSONObject().put("strainOverridesV1", entries).toString()
    }

    fun merge(text: String): Int {
        require(text.length <= 500000)
        val entries = JSONObject(text).getJSONObject("strainOverridesV1")
        val edit = prefs.edit()
        for (name in entries.keys()) {
            require(name.isNotBlank() && name == name.trim())
            val item = entries.getJSONObject(name)
            for (field in listOf("rooms", "loci", "genotypes")) {
                val array = item.getJSONArray(field)
                for (i in 0 until array.length()) require(array.get(i) is String && array.getString(i).isNotBlank())
            }
            edit.putString(name, item.toString())
        }
        edit.apply()
        records = load(context)
        return entries.length()
    }

    fun save(record: StrainRecord) {
        require(record.name.isNotBlank() && record.name == record.name.trim())
        val json = JSONObject().put("rooms", JSONArray(record.rooms.toList()))
            .put("loci", JSONArray(record.loci.toList()))
            .put("genotypes", JSONArray(record.genotypes.toList()))
        prefs.edit().putString(record.name, json.toString()).apply()
        records = (records.filterNot { it.name == record.name } + record).sortedBy { it.name }
    }
}

@Composable
internal fun rememberLibrary(): StrainLibrary {
    val context = LocalContext.current.applicationContext
    return remember(context) { StrainLibrary(context) }
}

@Composable
internal fun LibraryManagerButton(colony: ColonySnapshot, room: String) {
    val library = rememberLibrary()
    var open by remember { mutableStateOf(false) }
    val id = colony.roomKey(room)
    OutlinedButton(onClick = { open = true }) { Text("全局品系与基因型库") }
    if (open) LibraryEditor(colony, library, StrainRecord("", setOf(id)), id) { open = false }
}

@Composable
internal fun LibraryFields(
    colony: ColonySnapshot, room: String, strain: String, change: (String) -> Unit,
    genotype: String, setType: (String) -> Unit
) {
    val library = rememberLibrary()
    val key = colony.roomKey(room)
    val enabled = library.records.enabledIn(setOf(key))
    val current = library.records.find { it.name == strain }
    var manage by remember { mutableStateOf(false) }
    TextButton(onClick = { manage = true }) { Text("$room · 管理品系与基因型") }
    EntryChoice(strain, change, "品系", enabled)
    if (strain.isNotBlank() && strain !in enabled) Text("本区未启用，保留手填或历史值")
    current?.loci?.forEach { id ->
        Text(colony.locusSummary(id), style = MaterialTheme.typography.bodySmall)
    }
    EntryChoice(genotype, setType, "基因型", listOf("待鉴定") + current?.genotypes.orEmpty())
    if (manage) LibraryEditor(colony, library, current ?: StrainRecord(strain.trim(), setOf(key)), key) { manage = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryEditor(
    colony: ColonySnapshot, library: StrainLibrary, initial: StrainRecord, room: String, close: () -> Unit
) {
    var draft by remember { mutableStateOf(initial) }
    var locus by remember(draft.name) { mutableStateOf("") }
    var types by remember(draft.name) { mutableStateOf(draft.genotypes.joinToString("\n")) }
    val existing = library.records.any { it.name == draft.name }
    var creating by remember { mutableStateOf(!existing) }
    fun Set<String>.toggle(id: String) = if (id in this) this - id else this + id
    AlertDialog(onDismissRequest = close, title = { Text("全局品系库") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            var transfer by remember { mutableStateOf<String?>(null) }
            var error by remember { mutableStateOf(false) }
            TextButton(onClick = { transfer = library.exportText(); error = false }) { Text("导出 / 导入自定义库") }
            if (transfer != null) {
                Text("复制下方 JSON 备份，或粘贴配置后确认合并。同名配置将覆盖，分区与位点按原 ID 关联。")
                OutlinedTextField(transfer.orEmpty(), { transfer = it; error = false }, maxLines = 4, isError = error)
                if (error) Text("配置无效，未导入")
                TextButton(onClick = {
                    runCatching { library.merge(transfer.orEmpty()) }.onSuccess { close() }.onFailure { error = true }
                }) { Text("确认合并并关闭") }
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { menu = true }) { Text("选择已有品系 ▾") }
                DropdownMenu(menu, { menu = false }, Modifier.heightIn(max = 300.dp)) {
                    library.records.forEach { item ->
                        DropdownMenuItem(text = { Text(item.name) }, onClick = {
                            draft = item
                            types = item.genotypes.joinToString("\n")
                            creating = false
                            menu = false
                        })
                    }
                }
            }
            TextButton(onClick = { creating = true; draft = StrainRecord("", setOf(room)); types = "" }) {
                Text("新增品系 / CKO / 报告基因组合")
            }
            if (creating) {
                OutlinedTextField(draft.name, { draft = draft.copy(name = it.trimStart()) }, singleLine = true, label = { Text("品系名称") })
                if (existing) Text("已有同名品系，请从列表选择")
            } else Text(draft.name, style = MaterialTheme.typography.titleMedium)
            if (draft.info.isNotBlank()) Text(draft.info)
            Text("启用分区（可多选）")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                colony.zones.ifEmpty { SeedData.defaultZones() }.forEach { zone ->
                    FilterChip(zone.id in draft.rooms, { draft = draft.copy(rooms = draft.rooms.toggle(zone.id)) }, { Text(zone.name) })
                }
            }
            Text("关联位点（可多选）· 检测方案在基因库维护")
            colony.genes.forEach { gene ->
                FilterChip(gene.id in draft.loci, { draft = draft.copy(loci = draft.loci.toggle(gene.id)) },
                    { Text(colony.locusSummary(gene.id)) })
            }

            val labels = (library.records.flatMap { it.loci } + draft.loci).filter { it.startsWith("label:") }.distinct()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                labels.forEach { id ->
                    FilterChip(id in draft.loci, { draft = draft.copy(loci = draft.loci.toggle(id)) },
                        { Text(id.removePrefix("label:") + " · 未关联方案") })
                }
            }
            OutlinedTextField(locus, { locus = it }, label = { Text("仅登记位点名称，暂不配置 PCR") }, singleLine = true)
            TextButton(enabled = locus.isNotBlank() && colony.genes.none { it.name == locus.trim() }, onClick = {
                draft = draft.copy(loci = draft.loci + ("label:" + locus.trim()))
                locus = ""
            }) { Text("添加位点") }
            Text("复用已登记的基因型")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                library.records.flatMap { it.genotypes }.distinct().sorted().forEach { option ->
                    val selected = types.lines().map { it.trim() }.filter { it.isNotBlank() }.toSet()
                    FilterChip(option in selected, { types = selected.toggle(option).joinToString("\n") }, { Text(option) })
                }
            }
            OutlinedTextField(types, { types = it }, label = { Text("基因型候选，每行一种") }, minLines = 2)
            Text("修改仅影响候选，不改写档案。鼠群备份不含自定义库，请单独导出。", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        Button(enabled = locus.isBlank() && draft.name.isNotBlank() && draft.name == draft.name.trim() && !(creating && existing),
            onClick = {
                library.save(draft.copy(genotypes = types.lines().map { it.trim() }.filter { it.isNotBlank() }.toSet()))
                close()
            }) { Text("保存") }
    }, dismissButton = { TextButton(onClick = close) { Text("取消") } })
}
