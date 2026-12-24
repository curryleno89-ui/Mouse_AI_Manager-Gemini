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
import androidx.compose.ui.graphics.Color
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
    val accepted = remember(plan) {
        mutableStateMapOf<Int, DetailDecision>().apply {
            plan.filter { it.blocked.isEmpty() && !it.needsReview }.forEach { put(it.index, DetailDecision(it)) }
        }
    }
    val skipped = remember(plan) { mutableStateMapOf<Int, Boolean>() }
    var editing by remember(plan) { mutableStateOf<DetailReview?>(null) }
    val selected = plan.mapNotNull { accepted[it.index] }
    val outstanding = plan.count { it.blocked.isEmpty() && !it.group.blank && it.index !in accepted && it.index !in skipped }
    Dialog(onDismissRequest = { if (!busy) cancel() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(.96f).heightIn(max = 780.dp).imePadding(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("按窝核对  ${plan.size} 窝", style = MaterialTheme.typography.titleLarge)
                Text("默认建在原笼，可按公母改选暂存笼。待核实和已跳过的窝不提交。", style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(plan, key = { it.index }) { review ->
                        val row = review.group
                        val choice = accepted[review.index]
                        val status = when {
                            review.blocked.isNotEmpty() -> review.blocked
                            review.index in skipped -> "已跳过"
                            choice != null -> if (choice.confirmed) "已核实" else "正常，待提交"
                            row.blank -> "空白跳过，保留待处理"
                            else -> "待逐窝核实"
                        }
                        val color = when {
                            review.blocked.isNotEmpty() -> Color(0xffeef1f4)
                            (choice?.distribution?.deaths ?: 0) > 0 || (row.total == 0 && !row.blank) -> Color(0xffffe4e1)
                            review.needsReview -> Color(0xffffefbd)
                            else -> Color(0xffdcf5e5)
                        }
                        Surface(color = color, contentColor = Color(0xff1c3042), shape = MaterialTheme.shapes.medium) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("L${row.source.key}   原笼 ${review.row.position}    $status", style = MaterialTheme.typography.titleSmall)
                                DetailCounts(row)
                                if (review.strain.isNotBlank() && row.total > 0) Text("品系  " + review.strain)
                                if (row.note.isNotBlank()) Text("现场备注  ${row.note}")
                                if (review.repeated) Text("同窝有重号，须确认是不同个体")
                                if (row.males.isNotEmpty()) Text("公  " + row.males.joinToString() +
                                    (choice?.maleCage?.let { "   → " + CageIdentity.qualified(it) } ?: ""))
                                if (row.females.isNotEmpty()) Text("母  " + row.females.joinToString() +
                                    (choice?.femaleCage?.let { "   → " + CageIdentity.qualified(it) } ?: ""))
                                if (choice?.confirmed == true) {
                                    Text(choice.distribution.summary())
                                    if (choice.distribution.explanation.isNotBlank()) Text(choice.distribution.explanation)
                                }
                                if (review.blocked.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton({ editing = review }, enabled = !busy) {
                                        Text(if (review.needsReview) "核实本窝" else "调整笼位")
                                    }
                                    if (choice != null || (!row.blank && review.index !in skipped)) {
                                        TextButton({
                                            accepted.remove(review.index)
                                            skipped[review.index] = true
                                        }, enabled = !busy) { Text("跳过") }
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text("本次 ${selected.size} 窝，建卡 ${selected.sumOf { it.review.group.total }} 只，死亡 ${selected.sumOf { it.distribution.deaths }} 只")
                if (outstanding > 0) Text("另有 ${outstanding} 窝尚未核实，本次不处理。", color = MaterialTheme.colorScheme.error)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(cancel, enabled = !busy) { Text("取消") }
                    Button({ submit(selected) }, enabled = selected.isNotEmpty() && !busy) {
                        Text(if (busy) "提交中…" else "仅提交已核对的 ${selected.size} 窝")
                    }
                }
            }
        }
    }
    editing?.let { review ->
        key(review.index) {
            DetailEditor(accepted[review.index] ?: DetailDecision(review), colony, { editing = null }) {
                accepted[review.index] = it
                skipped.remove(review.index)
                editing = null
            }
        }
    }
}

@Composable
private fun DetailCounts(g: DetailGroup) {
    val diff = (if (g.difference > 0) "+" else "") + g.difference
    Text("原待处理 ${g.source.pending}    公 ${g.males.size}    母 ${g.females.size}    建卡 ${g.total}    差异 $diff")
    if (g.reported != g.source.pending) Text("表内数量已改为 ${g.reported}，需核对登记数")
}

@Composable
private fun DetailEditor(initial: DetailDecision, colony: ColonySnapshot, cancel: () -> Unit, done: (DetailDecision) -> Unit) {
    val review = initial.review
    val g = review.group
    val previous = initial.distribution
    var male by remember { mutableStateOf(initial.maleCage) }
    var female by remember { mutableStateOf(initial.femaleCage) }
    var picker by remember { mutableStateOf("") }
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
    val local = colony.cages.filter { it.zone == review.origin?.zone }
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("核实 L${g.source.key}   ${review.row.position}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailCounts(g)
                if (g.note.isNotBlank()) Text("现场备注  ${g.note}")
                listOf("公" to male, "母" to female).forEach { (sex, cage) ->
                    val numbers = if (sex == "公") g.males else g.females
                    if (numbers.isNotEmpty()) {
                        Text("$sex  " + numbers.joinToString())
                        OutlinedButton({ picker = sex }) { Text("$sex 鼠笼位  " + CageIdentity.qualified(requireNotNull(cage))) }
                    }
                }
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
            Button({ done(DetailDecision(review, split, true, male, female)) }, enabled = problem == null) {
                Text(if (split.deaths > 0) "核实死亡 ${split.deaths} 只及本窝数量" else "核实本窝")
            }
        },
        dismissButton = { TextButton(cancel) { Text("取消") } }
    )
    if (picker.isNotEmpty()) CageTreePickerDialog(local, colony.mice, colony.zones, colony.racks, "", { ref ->
        val cage = runCatching { CageIdentity.resolve(local, ref) }.getOrNull()
        if (cage != null) {
            if (picker == "公") male = cage else female = cage
            picker = ""
        }
    }, { picker = "" })
}
