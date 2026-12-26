package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun NewGenotypingBatchTab(
    colony: ColonySnapshot, selectedZone: String, viewModel: MainViewModel,
    onSelectMouse: (Mouse) -> Unit, onBatchCreated: (String) -> Unit
) {
    val initial = remember { if (viewModel.openWeanedSelection) viewModel.selectedWeaningSheet ?: "recent" else null }
    LaunchedEffect(Unit) { viewModel.openWeanedSelection = false }
    var code by remember { mutableStateOf("") }
    LaunchedEffect(colony.genotypingBatches.size) {
        if (code.isEmpty()) code = viewModel.allocateNextBatchCode()
    }
    BatchPlanner(colony, selectedZone, initial, viewModel.weanedIds.toList(), code, { code = it }, onSelectMouse) {
        name, date, operator, notes, source, plans, selection ->
        val batch = viewModel.createGenotypingBatch(code, name, date, operator, notes, source, plans, selection)
            ?: error("无法打开鉴定数据库")
        onBatchCreated(batch.id)
    }
}

private fun Set<String>.flip(value: String) = if (value in this) this - value else this + value
private fun List<Mouse>.litterCount() = map { normalizeLitterId(it.litterId) }.filter { it.isNotBlank() }.distinct().size
private fun Mouse.identity() = "${toeId.ifBlank { "未编号" }} ${genderSymbol(gender)} · ${litterLabel(litterId)} · $id"

@Composable
private fun Fold(label: String, expanded: Boolean, change: () -> Unit) {
    TextButton(change) { Text((if (expanded) "▾  " else "▸  ") + label) }
}

@Composable
private fun PlanRow(label: String, checked: Boolean, change: (Boolean) -> Unit, extra: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 44.dp).toggleable(checked, onValueChange = change),
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, null, Modifier.padding(horizontal = 8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        extra()
    }
}

@Composable
private fun PlanSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Options(options: List<String>, selected: String, change: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { value -> FilterChip(selected == value, { change(value) }, { Text(value) }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BatchPlanner(
    colony: ColonySnapshot, zone: String, initial: String?, recent: List<String>,
    code: String, editCode: (String) -> Unit, onSelectMouse: (Mouse) -> Unit,
    create: suspend (String, String, String, String, String, List<MousePlan>, PlanSelection) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayIso()) }
    var operator by remember { mutableStateOf(colony.settings.defaultOperator.ifBlank { "实验员" }) }
    var notes by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf("") }
    var sections by remember { mutableStateOf(emptySet<String>()) }
    fun toggle(key: String) { sections = sections.flip(key) }

    val sheets = remember(colony.auditLogs) { weaningSheets(colony.auditLogs).filter { it.mice.isNotEmpty() } }
    val logs = remember(colony.auditLogs) {
        colony.auditLogs.filter { it.eventType == ActionType.WEAN_LITTER && it.status == "SUCCESS" }
            .sortedByDescending { it.timestamp }
    }
    var sources by remember { mutableStateOf(setOfNotNull(initial)) }
    var combine by remember { mutableStateOf(false) }
    fun pick(key: String) {
        sources = if (combine && key != "*" && "*" !in sources) sources.flip(key) else setOf(key)
        sections = sections.intersect(setOf("sources", "info")) + if (key == "*") setOf("mice") else emptySet()
        failure = ""
    }
    val sourceNames = remember(sheets, logs, zone) {
        buildMap {
            put("*", "全部小鼠 · $zone")
            put("recent", "本次离乳")
            put("pool", "全部离乳样本")
            sheets.forEach { put(it.id, it.label) }
            logs.forEach { put(it.id, it.timestamp.take(16) + " · 窝 " + it.targetLitter + " · " + it.targetMice.size + " 只") }
        }
    }
    val sourceText = sources.joinToString("、") { sourceNames[it] ?: "等待载入" }.ifEmpty { "请选择剪尾批次" }
    val mice = remember(sources, sheets, logs, recent, colony.mice, zone) {
        val ids = sources.flatMap { key ->
            when (key) {
                "recent" -> recent
                "pool" -> logs.flatMap { it.targetMice } + sheets.flatMap { it.mice }
                else -> sheets.find { it.id == key }?.mice ?: logs.find { it.id == key }?.targetMice.orEmpty()
            }
        }.toSet()
        colony.mice.filter { isMouseAlive(it.status) &&
            (if ("*" in sources) zone == "全部分区" || it.zone == zone else it.id in ids) }
            .sortedWith(compareBy({ it.litterId }, { it.toeId }, { it.id }))
    }
    val byId = remember(mice) { mice.associateBy { it.id } }
    val plans = remember(colony, mice) { if (mice.isEmpty()) emptyList() else colony.planMice(byId.keys) }
    val index = remember(plans) { plans.associateBy { it.id } }
    var selection by remember(plans, sources) {
        mutableStateOf(if ("*" in sources) PlanSelection(emptySet()) else PlanSelection.defaults(plans))
    }
    val candidates = remember(plans, selection) { selection.candidates(plans) }
    val chosen = remember(candidates, selection) { candidates - selection.excluded }
    val groups = remember(candidates) { candidates.groupBy { it.gene } }
    val totals = remember(chosen) { chosen.groupingBy { it.gene }.eachCount() }
    val included = remember(chosen) { chosen.map { it.mouse }.toSet() }
    val genes = remember(colony.genes) { colony.genes.associateBy { it.id } }
    val projectLabels = remember(genes) {
        val labels = genes.mapValues { (_, gene) -> gene.shortName.ifBlank { gene.name }.ifBlank { gene.id } }
        val counts = labels.values.groupingBy { it }.eachCount()
        labels.mapValues { (id, name) -> if (counts[name] == 1) name else "$name [$id]" }
    }
    fun label(key: String) = projectLabels[key] ?: key
    val manualIds = (chosen intersect selection.explicit).map { it.mouse }.toSet()
    val exceptions = plans.filter { it.issues.isNotEmpty() && it.id !in manualIds }
    val busy = plans.sumOf { p -> p.states.count { it.value in setOf(LocusState.ACTIVE, LocusState.AWAITING) } }
    var query by remember(sources) { mutableStateOf("") }
    var rack by remember(sources) { mutableStateOf("全部架") }
    var cage by remember(sources) { mutableStateOf("全部笼") }
    var onlyPending by remember(sources) { mutableStateOf(false) }
    val cages = remember(colony.cages) { colony.cages.associateBy { it.id } }
    val racks = remember(cages) { cages.mapValues { (_, c) -> c.rackCode.ifBlank { DataCenterExporter.resolveCagePlacement(c).rackNo } } }
    val families = remember(colony.litters) { colony.litters.associateBy { normalizeLitterId(it.id) } }
    val all = remember(colony.mice) { colony.mice.associateBy { it.id } }
    val visible = remember(mice, query, rack, cage, onlyPending, index, families, all, cages) {
        mice.filter { m ->
            val litter = families[normalizeLitterId(m.litterId)]
            (rack == "全部架" || racks[m.cageId] == rack) && (cage == "全部笼" || m.cageId == cage) &&
                (!onlyPending || index[m.id]?.pending?.isNotEmpty() == true) &&
                (query.isBlank() || listOf(m.identity(), m.strain, m.cageId, cages[m.cageId]?.label,
                    all[litter?.damId]?.toeId, all[litter?.sireId]?.toeId).any { it?.contains(query.trim(), true) == true })
        }
    }
    var openFamilies by remember(sources) { mutableStateOf(emptySet<String>()) }
    val views = listOf("按项目", "按窝", "按小鼠")
    var view by remember { mutableStateOf(views.first()) }
    LazyColumn(Modifier.fillMaxSize().testTag("genotype_plan"), contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            PlanSection("剪尾批次及小鼠选择") {
                if (sheets.isNotEmpty()) {
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(sheets, key = { it.id }) { sheet ->
                            FilterChip(sheet.id in sources, { pick(sheet.id) }, { Text(sheet.label) })
                        }
                    }
                }
                Fold("其他来源与跨表选择", "sources" in sections) { toggle("sources") }
                if ("sources" in sections || sheets.isEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(combine, { combine = !combine }, { Text("跨表累加") })
                        listOf("recent", "pool", "*").filter { it != "recent" || recent.isNotEmpty() }.forEach { key ->
                            FilterChip(key in sources, { pick(key) }, { Text(sourceNames.getValue(key)) })
                        }
                    }
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(logs) { log -> FilterChip(log.id in sources, { pick(log.id) }, { Text(sourceNames.getValue(log.id)) }) }
                    }
                }
                Text(sourceText)
                Text("${mice.litterCount()} 窝 · ${mice.size} 只 · 公 ${mice.count { it.gender == MouseGender.M }} · 母 ${mice.count { it.gender == MouseGender.F }} · 已选 ${selection.mice.size}")
                if (mice.isNotEmpty()) Fold("查看及调整小鼠", "mice" in sections) { toggle("mice") }
            }
        }
        if ("mice" in sections) {
            item {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("batch_mouse_search_input"),
                    label = { Text("搜索编号、窝、笼、品系或亲本") }, singleLine = true)
                Fold("按架、笼或待鉴定筛选", "filters" in sections) { toggle("filters") }
                if ("filters" in sections) {
                    Options(listOf("全部架") + mice.mapNotNull { racks[it.cageId] }.filter { it.isNotBlank() }.distinct(), rack) { rack = it }
                    Options(listOf("全部笼") + mice.map { it.cageId }.distinct(), cage) { cage = it }
                    FilterChip(onlyPending, { onlyPending = !onlyPending }, { Text("仅有待测项目") })
                }
                val ids = visible.map { it.id }.toSet()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("筛选 ${ids.size} 只")
                    TextButton({ selection = selection.select(ids, true) }) { Text("全选") }
                    TextButton({ selection = selection.select(ids, false) }) { Text("全不选") }
                    TextButton({ selection = selection.invert(ids) }) { Text("反选") }
                }
            }
            visible.groupBy { it.litterId }.forEach { (family, members) ->
                val ids = members.map { it.id }.toSet()
                val count = ids.count { it in selection.mice }
                item {
                    PlanRow("${family.ifBlank { "无窝记录" }} · $count/${ids.size}", count == ids.size,
                        { selection = selection.select(ids, it) }) {
                        Fold("明细", family in openFamilies) { openFamilies = openFamilies.flip(family) }
                    }
                }
                if (family in openFamilies || query.isNotBlank()) items(members) { mouse ->
                    PlanRow(mouse.identity(), mouse.id in selection.mice, { selection = selection.select(setOf(mouse.id), it) }) {
                        TextButton({ onSelectMouse(mouse) }) { Text("档案") }
                    }
                }
            }
        }
        if (mice.isEmpty()) return@LazyColumn
        item {
            PlanSection("自动匹配检测计划") {
                if (busy > 0) Text("已在批次或待确认 $busy 项，已避免重复创建")
                if (exceptions.isNotEmpty()) Fold("需要核实 ${exceptions.size} 只 · 可单独补选或暂留", "issues" in sections) { toggle("issues") }
                Fold("查看遗传推断参考", "refs" in sections) { toggle("refs") }
                Fold("位点状态、手动补选及重新鉴定", "manual" in sections) { toggle("manual") }
                Options(views, view) { view = it }
            }
        }
        if ("refs" in sections) items(plans.filter { it.id in selection.mice }) { p ->
            Text(byId.getValue(p.id).identity() + "　" + p.references.joinToString("；") {
                it.geneName + " " + it.theoreticalOutcomes.joinToString("/") + " " + it.reason
            }.ifEmpty { "暂无推断参考" }, style = MaterialTheme.typography.bodySmall)
        }
        if ("manual" in sections || "issues" in sections) {
            items(if ("manual" in sections) plans else plans.filter { it.issues.isNotEmpty() }) { p ->
                val key = "manual-${p.id}"
                Column {
                    Fold(byId.getValue(p.id).identity() + " " + p.issues.joinToString(" · "), key in sections) { toggle(key) }
                    if (key in sections) {
                        TextButton({ onSelectMouse(byId.getValue(p.id)) }) { Text("查看档案及亲本") }
                        if (p.versions.isEmpty()) Text("请先在基因库配置有效方案")
                        (p.versions.keys + p.states.keys).forEach { gene ->
                            val pair = MouseLocus(p.id, gene)
                            val state = p.state(gene)
                            val text = "${label(gene)} · ${state.label}"
                            if (state in PlanSelection.manualStates && gene in p.versions) {
                                PlanRow(text + if (state == LocusState.NONE) " · 补选" else " · 重新鉴定",
                                    pair in chosen, { selection = selection.manual(pair, it) })
                            } else if (state == LocusState.PENDING) {
                                PlanRow(text, pair in chosen, {
                                    selection = selection.select(setOf(p.id), true).choose(setOf(pair), it)
                                })
                            } else Text(text)
                        }
                    }
                }
            }
        }
        when (view) {
            "按项目" -> groups.forEach { (gene, pairs) ->
                val key = "project-$gene"
                val selected = pairs.filter { it in chosen }
                item {
                    PlanRow("${label(gene)} · ${selected.size}/${pairs.size} 只 · ${selected.map { byId.getValue(it.mouse) }.litterCount()} 窝",
                        selected.size == pairs.size, { selection = selection.choose(pairs.toSet(), it) }) {
                        Fold("范围", key in sections) { toggle(key) }
                    }
                }
                if (key in sections) items(pairs) { pair ->
                    PlanRow(byId.getValue(pair.mouse).identity(), pair in chosen, { selection = selection.choose(setOf(pair), it) })
                }
            }
            else -> {
                val perMouse = candidates.groupBy { it.mouse }
                mice.filter { it.id in selection.mice }.groupBy { it.litterId }.forEach { (family, members) ->
                    val key = "family-$family"
                    if (view == "按窝") item {
                        Fold("${family.ifBlank { "无窝记录" }} · ${members.size} 只", key in sections) { toggle(key) }
                    }
                    if (view == "按小鼠" || key in sections) items(members) { m ->
                        Column {
                            Text(m.identity())
                            perMouse[m.id].orEmpty().forEach { pair ->
                                PlanRow(label(pair.gene), pair in chosen, { selection = selection.choose(setOf(pair), it) })
                            }
                            if (m.id !in perMouse) Text("暂无待测项目，请查看位点状态")
                        }
                    }
                }
            }
        }
        item {
            PlanSection("本次鉴定汇总") {
                Text(sourceText)
                Text("${included.map { byId.getValue(it) }.litterCount()} 窝 · ${included.size} 只 · ${totals.size} 个项目 · ${chosen.size} 个组合")
                if (totals.isNotEmpty()) Text(totals.entries.joinToString("　") { "${label(it.key)} ${it.value} 只" })
                if (exceptions.isNotEmpty()) Text("待核实 ${exceptions.size} 只 · 仅创建已选组合，未匹配项目保留待处理")
                else Text("待核实 0 只")
                if (manualIds.isNotEmpty()) Text("含手动补选或重新鉴定 ${manualIds.size} 只")
                if (included.size < selection.mice.size) Text("${selection.mice.size - included.size} 只没有选中项目，本次暂留")
                Fold("批次信息 · $code", "info" in sections) { toggle("info") }
                if ("info" in sections) {
                    OutlinedTextField(code, editCode, Modifier.testTag("new_batch_code_input"), label = { Text("批次编号") })
                    OutlinedTextField(date, { date = it }, label = { Text("鉴定日期") })
                    OutlinedTextField(name, { name = it }, label = { Text("批次名称") })
                    OutlinedTextField(operator, { operator = it }, label = { Text("实验员") })
                    OutlinedTextField(notes, { notes = it }, label = { Text("备注") })
                }
                Text("仅创建检测计划，实测结果需另行人工确认。", style = MaterialTheme.typography.bodySmall)
                if (failure.isNotEmpty()) Text(failure, color = MaterialTheme.colorScheme.error)
                Button({
                    if (!saving) {
                        saving = true
                        failure = ""
                        scope.launch {
                            try {
                                create(name, date, operator, notes, sources.joinToString(), plans, selection)
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { failure = e.localizedMessage ?: "未创建，请核对计划" }
                            finally { saving = false }
                        }
                    }
                }, Modifier.fillMaxWidth().testTag("create_genotyping_batch_btn"), enabled = chosen.isNotEmpty() && !saving) {
                    Text(if (saving) "正在创建…" else "确认并创建鉴定批次")
                }
            }
        }
    }
}
