package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.*
import com.example.ui.components.CageTreePickerDialog

@Composable
internal fun DetailReviewDialog(
    plan: List<DetailReview>, colony: ColonySnapshot, busy: Boolean, cancel: () -> Unit,
    submit: (List<DetailDecision>) -> Unit
) {
    var flow by remember(plan) { mutableStateOf(ReviewFlow(plan)) }
    val current = flow.current
    if (current != null) {
        key(current.index) {
            var editor by remember { mutableStateOf(false) }
            val previous = flow.answers[current.index]
            if (editor) {
                DetailEditor(previous ?: DetailDecision(current), { editor = false }) {
                    flow = flow.answer(it.distribution)
                }
            } else {
                QuickException(flow, cancel, { flow = it }, { editor = true })
            }
        }
        return
    }
    Summary(flow, colony, busy, cancel, { flow = it }, submit)
}

private fun sexLabel(sex: String) = if (sex == MouseGender.M) "公" else "母"

@Composable
private fun QuickException(flow: ReviewFlow, cancel: () -> Unit, update: (ReviewFlow) -> Unit, other: () -> Unit) {
    val row = requireNotNull(flow.current)
    val g = row.group
    val missing = -g.difference
    val heading = when {
        g.total == 0 -> "整窝无编号"
        missing > 0 -> "数量减少"
        missing < 0 -> "数量增加"
        else -> "核对记录"
    }
    var error by remember { mutableStateOf("") }
    fun choose(action: QuickAction) {
        try { update(flow.choose(action)) }
        catch (e: IllegalArgumentException) { error = e.message.orEmpty() }
    }
    AlertDialog(
        onDismissRequest = { if (flow.cursor > 0) update(flow.back()) else cancel() },
        title = { Text("$heading（${flow.cursor + 1}/${flow.exceptions.size}）") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("L${g.source.key}    原笼 ${CageIdentity.display(requireNotNull(row.origin))}", style = MaterialTheme.typography.titleMedium)
                DetailCounts(g)
                if (g.note.isNotBlank()) Text(g.note)
                if (row.repeated) {
                    Text("同窝重号，请通过其他处理核实不同个体。", color = MaterialTheme.colorScheme.error)
                    Text("公 " + g.males.joinToString() + "    母 " + g.females.joinToString())
                }
                if (row.index in flow.answers) {
                    Text("上次选择  " + (flow.answers[row.index]?.distribution?.summary()
                        ?: if (row.index in flow.kept) "暂未离乳" else "已跳过"))
                }
                val wide = Modifier.fillMaxWidth()
                if (!row.repeated) {
                    if (g.total == 0) {
                        Button({ choose(QuickAction.KEEP) }, wide) { Text("暂未离乳，保留原记录") }
                    } else if (missing > 0) {
                        Button({ choose(QuickAction.LATER) }, wide) { Text("剩余 ${missing} 只暂未离乳") }
                        OutlinedButton({ choose(QuickAction.CORRECT) }, wide) { Text("原登记错误，修正为 ${g.total} 只") }
                    } else if (missing < 0) {
                        Button({ choose(QuickAction.CORRECT) }, wide) { Text("确认修正为 ${g.total} 只") }
                    } else {
                        Button({ choose(QuickAction.ACCEPT) }, wide) { Text("按当前数量建卡") }
                    }
                    if (missing > 0) {
                        OutlinedButton({ choose(QuickAction.DEATH) }, wide.testTag("quick_death")) {
                            Text(when {
                                g.total != 0 -> "确认死亡 ${missing} 只"
                                row.litter?.weanedCount == 0 -> "确认整窝死亡（${missing} 只）"
                                else -> "确认剩余全部死亡（${missing} 只）"
                            }, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Row(wide, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ choose(QuickAction.SKIP) }) { Text("跳过该窝") }
                    TextButton(other) { Text("其他处理") }
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { if (flow.cursor > 0) TextButton({ update(flow.back()) }) { Text("上一条") } },
        dismissButton = { TextButton(cancel) { Text("取消导入") } }
    )
}

@Composable
private fun Summary(flow: ReviewFlow, colony: ColonySnapshot, busy: Boolean, cancel: () -> Unit,
                    update: (ReviewFlow) -> Unit, submit: (List<DetailDecision>) -> Unit) {
    val selected = remember(flow) { flow.selected }
    val check = remember(selected, colony.mice) { transferPlan(selected, colony.mice) }
    val conflicts = selected.filter { it.review.index in check.issues }
    val excluded = flow.rows.filter { row -> selected.none { it.review.index == row.index } }
    val blocked = excluded.filter { it.blocked.isNotEmpty() }
    val normal = selected.count { !it.review.needsReview }
    val pending = selected.sumOf { it.distribution.remaining } +
        excluded.filter { it.blocked.isBlank() }.sumOf { it.group.source.pending }
    var expanded by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Pair<DetailDecision,List<Int>>?>(null) }
    Dialog(onDismissRequest = { if (!busy) cancel() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(.96f).heightIn(max = 770.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("剪尾离乳导入确认", style = MaterialTheme.typography.titleLarge)
                Text("导入 ${flow.rows.size} 窝    正常 $normal    已核实异常 ${selected.size-normal + flow.kept.size}    跳过 ${excluded.size-flow.kept.size-blocked.size}")
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("建卡 ${selected.sumOf { it.review.group.total }} 只    公 ${selected.sumOf { it.review.group.males.size }}    母 ${selected.sumOf { it.review.group.females.size }}")
                        Text("登记死亡 ${selected.sumOf { it.distribution.deaths }}    剩余待离乳 $pending    目标笼 ${check.loads.size}")
                    }
                }
                LazyColumn(Modifier.weight(1f,fill=false), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(blocked) { row -> Text("L${row.group.source.key}  ${row.blocked}，未计入本次处理", color = MaterialTheme.colorScheme.error) }
                    if (conflicts.isNotEmpty()) item {
                        Text("请修正目标笼或跳过对应窝，其他已匹配的笼位会保留。", color = MaterialTheme.colorScheme.error)
                    }
                    items(conflicts, key = { it.review.index }) { decision ->
                        val index = decision.review.index
                        val issues = check.issues.getValue(index)
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("L${decision.review.group.source.key}  分笼冲突", color = MaterialTheme.colorScheme.error)
                                    TextButton({ update(flow.replace(index,null)) }) { Text("跳过该窝") }
                                }
                                issues.keys.groupBy { i ->
                                    val pup = decision.review.routes[i]
                                    pup.sex to (decision.destinations[i]?.id ?: pup.target.text)
                                }.values.forEach { indices ->
                                    val first = indices.first()
                                    val pup = decision.review.routes[first]
                                    val cage = decision.destinations[first]?.let(CageIdentity::qualified) ?: pup.target.text
                                    Text("${sexLabel(pup.sex)}  $cage  ${issues[first]}")
                                    if (indices.size > 1) OutlinedButton({ picker = decision to indices }) { Text("为这 ${indices.size} 只选笼") }
                                    indices.forEach { i ->
                                        TextButton({ picker = decision to listOf(i) }) { Text("${decision.review.routes[i].number}   选择目标笼") }
                                    }
                                }
                            }
                        }
                    }
                    items(selected.filter { it.review.group.reported != it.review.group.source.pending }) { choice ->
                        val g = choice.review.group
                        Text("L${g.source.key}  表填数量 ${g.reported}，按系统待处理 ${g.source.pending} 核对")
                    }
                    item { Text("笼位分配预览", style = MaterialTheme.typography.titleMedium) }
                    items(check.loads) { load ->
                        val sex = load.arrivals.map { sexLabel(it.sex) }.distinct().joinToString("/")
                        Text("${CageIdentity.qualified(load.cage)}    $sex +${load.arrivals.size}    合计 ${load.existing+load.arrivals.size}/${load.cage.capacity}")
                    }
                    items(selected.filter { it.review.needsReview }) { decision ->
                        Text("L${decision.review.group.source.key}  ${decision.distribution.summary()}", style = MaterialTheme.typography.bodySmall)
                    }
                    items(excluded.filter { it.blocked.isBlank() }) { row ->
                        Text("L${row.group.source.key}  " + (if (row.index in flow.kept) "暂未离乳，保持原记录" else "跳过该窝"))
                    }
                    item { TextButton({ expanded = !expanded }) { Text(if (expanded) "收起明细" else "展开全部明细") } }
                    if (expanded) items(selected) { choice ->
                        val row = choice.review
                        Text("L${row.group.source.key}    ${row.row.position}    ${row.strain}", style = MaterialTheme.typography.titleMedium)
                        DetailCounts(row.group)
                        row.routes.indices.groupBy { row.routes[it].sex to choice.destinations[it] }.forEach { (target, indices) ->
                            Text("${sexLabel(target.first)}    ${target.second?.let(CageIdentity::qualified) ?: "待修正"}")
                            Text(indices.joinToString { row.routes[it].number })
                            TextButton({ picker = choice to indices }, enabled = !busy) { Text("调整这 ${indices.size} 只的笼位") }
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(cancel,enabled = !busy) { Text("取消导入") }
                    if (flow.cursor > 0) TextButton({ update(flow.back()) },enabled = !busy) { Text("上一条") }
                }
                if (selected.isEmpty()) Button(cancel, Modifier.fillMaxWidth()) { Text("无待写入数据，关闭") }
                else Button({ submit(selected) }, Modifier.fillMaxWidth().testTag("submit_details"),
                    enabled = !busy && conflicts.isEmpty()) { Text(if (busy) "提交中…" else "确认并完成建卡分笼") }
            }
        }
    }
    picker?.let { (decision, positions) ->
        val local = colony.cages.filter { it.zone == decision.review.origin?.zone }
        CageTreePickerDialog(local, colony.mice, colony.zones, colony.racks, "", { ref ->
            val cage = runCatching { CageIdentity.resolve(local, ref) }.getOrNull()
            if (cage != null) {
                val changed = decision.destinations.toMutableList()
                positions.forEach { changed[it] = cage }
                update(flow.replace(decision.review.index,decision.copy(destinations = changed)))
                picker = null
            }
        }, { picker = null })
    }
}

@Composable
private fun DetailCounts(g: DetailGroup) {
    val diff = (if (g.difference > 0) "+" else "") + g.difference
    Text("原待处理 ${g.source.pending}    公 ${g.males.size}    母 ${g.females.size}    建卡 ${g.total}    差异 $diff")
    if (g.reported != g.source.pending) Text("表内数量已改为 ${g.reported}，需核对登记数")
}

@Composable
private fun DetailEditor(initial: DetailDecision, cancel: () -> Unit, done: (DetailDecision) -> Unit) {
    val review = initial.review
    val g = review.group
    val previous = initial.distribution
    var less by remember { mutableStateOf(previous.correction < 0) }
    var all by remember { mutableStateOf(previous.wholeDeath) }
    var distinct by remember { mutableStateOf(previous.separateIds) }
    var reason by remember { mutableStateOf(previous.explanation.ifBlank { g.note }) }
    val counts = remember {
        mutableStateListOf(*listOf(previous.deaths, kotlin.math.abs(previous.correction), previous.later, previous.unknown,
            previous.other).map { if (it == 0) "" else it.toString() }.toTypedArray())
    }
    fun number(i: Int) = counts[i].toIntOrNull() ?: 0
    val split = Distribution(number(0), number(1) * (if (less) -1 else 1), number(2), number(3), number(4),
        reason.trim(), all, distinct)
    val problem = split.problem(review)
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("核实 L${g.source.key}   ${review.row.position}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailCounts(g)
                if (g.note.isNotBlank()) Text("现场备注  ${g.note}")
                if (review.repeated) {
                    Row { Checkbox(distinct, { distinct = it }); Text("确认重号分别对应不同个体") }
                }
                if (review.needsReview) {
                    Text("逐项分配，空项按 0 计。暂未离乳、待核实和其他均保留。")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(!less, { less = false }, { Text("原登记少记 +") })
                        FilterChip(less, { less = true }, { Text("原登记多记 −") })
                    }
                    val labels = listOf("死亡", "登记修正", "暂未离乳", "待核实", "其他保留")
                    labels.indices.chunked(2).forEach { indices ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            indices.forEach { i ->
                                OutlinedTextField(counts[i], { value ->
                                    if (value.length <= 4 && value.all { it in '0'..'9' }) counts[i] = value
                                }, singleLine = true, label = { Text(labels[i]) }, modifier = Modifier.weight(1f).testTag("detail_reason_$i"),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            }
                        }
                    }
                    OutlinedTextField(reason, { reason = it }, label = { Text("核实原因（登记修正或其他必填）") })
                    if (g.total == 0) {
                        Row {
                            Checkbox(all, { all = it }, modifier = Modifier.testTag("detail_whole_death"))
                            Text(if (review.litter?.weanedCount == 0) "明确确认整窝死亡，不建卡" else "明确确认剩余幼鼠全部死亡，不建卡",
                                color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text("修正后 ${g.source.pending + split.correction} 只，建卡 ${g.total}，死亡 ${split.deaths}，保留 ${split.remaining}")
                }
                if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button({ done(initial.copy(distribution=split, confirmed=true)) }, enabled = problem == null) {
                Text(if (split.deaths > 0) "核实死亡 ${split.deaths} 只及本窝数量" else "核实本窝")
            }
        },
        dismissButton = { TextButton(cancel) { Text("取消") } }
    )
}
