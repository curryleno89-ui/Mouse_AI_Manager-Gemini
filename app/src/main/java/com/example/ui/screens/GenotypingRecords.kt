package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.*
import kotlinx.coroutines.*

internal fun laneDraft(gel: PCRGelImage, lane: Int, sample: GenotypingSample? = null) =
    PCRLaneMapping(id = "LM-" + gel.id + "-" + lane, gelId = gel.id, taskId = gel.taskId,
        laneNumber = lane, sampleId = sample?.id, sampleNumber = sample?.sampleNumber)

internal fun prefillLanes(gel: PCRGelImage, samples: List<GenotypingSample>, draft: MutableMap<Int, PCRLaneMapping>) {
    val ordered = samples.sortedBy { it.sampleNumber }
    val controls = listOf(GenotypingStatuses.LANE_LADDER, GenotypingStatuses.LANE_POS_CTRL, GenotypingStatuses.LANE_NEG_CTRL)
    for (lane in 1..gel.lanesPerRow * gel.rowCount) {
        val old = draft[lane]
        if (old?.confirmed == true || old?.sampleId != null || (old != null && old.laneType != GenotypingStatuses.LANE_SAMPLE)) continue
        if (lane <= 3) draft[lane] = laneDraft(gel, lane).copy(laneType = controls[lane - 1])
        else ordered.getOrNull(lane - 4)?.let { sample ->
            if (draft.values.none { it.sampleId == sample.id }) draft[lane] = laneDraft(gel, lane, sample)
        }
    }
}

@Composable
internal fun LaneGrid(gel: PCRGelImage, samples: List<GenotypingSample>, draft: MutableMap<Int, PCRLaneMapping>, invalid: MutableMap<Int, String>, select: (Int) -> Unit) {
    val byNumber = samples.associateBy { it.sampleNumber }
    Text("输入本任务样本号，向右拖动 ↦ 递增填充空格。预填后请逐项核对。")
    repeat(gel.rowCount) { row ->
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            repeat(gel.lanesPerRow) { col ->
                val lane = row * gel.lanesPerRow + col + 1
                val entry = draft[lane]
                val label = when (entry?.laneType) {
                    GenotypingStatuses.LANE_LADDER -> "M"
                    GenotypingStatuses.LANE_POS_CTRL -> "+"
                    GenotypingStatuses.LANE_NEG_CTRL -> "-"
                    else -> entry?.sampleNumber?.toString().orEmpty()
                }
                val value = invalid[lane] ?: label
                Column(Modifier.width(88.dp)) {
                    TextButton({ select(lane) }) { Text("L" + (col + 1)) }
                    OutlinedTextField(value, { raw ->
                        val input = raw.trim()
                        val sample = byNumber[input.toIntOrNull()]
                        if (input.isNotEmpty() && sample == null) {
                            invalid[lane] = input
                        } else {
                            invalid.remove(lane)
                            draft[lane] = laneDraft(gel, lane, sample)
                        }
                        select(lane)
                    }, singleLine = true, isError = lane in invalid)
                    Text(if (entry?.sampleId != null) "拖动 ↦" else "", Modifier.fillMaxWidth()
                        .pointerInput(gel.id, lane, entry?.sampleNumber, samples) {
                            val start = entry?.sampleNumber ?: return@pointerInput
                            var distance = 0f
                            detectHorizontalDragGestures(onDragStart = { distance = 0f }) { change, dx ->
                                change.consume()
                                distance += dx
                                val end = (distance / 88.dp.toPx()).toInt().coerceAtMost(gel.lanesPerRow - col - 1)
                                for (i in 1..end) {
                                    val sample = byNumber[start + i] ?: break
                                    if (lane+i in invalid) continue
                                    val old = draft[lane+i]
                                    if (old?.confirmed == true || old?.sampleId != null ||
                                        (old != null && old.laneType != GenotypingStatuses.LANE_SAMPLE)) continue
                                    if (draft.values.none { it.sampleId == sample.id }) draft[lane+i] = laneDraft(gel, lane+i, sample)
                                }
                            }
                        }.padding(vertical = 10.dp))
                }
            }
        }
    }
}

@Composable
internal fun GelExport(layer: GraphicsLayer, id: String, enabled: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(id) { mutableStateOf<Bitmap?>(null) }
    val save = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        val image = bitmap
        bitmap = null
        if (uri != null && image != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrNull()
            }
            Toast.makeText(context, if (result == true) "已保存标注图" else "保存失败", Toast.LENGTH_SHORT).show()
        }
    }
    TextButton(enabled = enabled, onClick = {
        scope.launch {
            bitmap = layer.toImageBitmap().asAndroidBitmap()
            save.launch("标注图-" + id + ".png")
        }
    }) { Text("导出标注 PNG") }
}

internal fun experimentRecord(colony: ColonySnapshot, batch: GenotypingBatch) = buildString {
    appendLine(listOf(batch.batchCode, batch.name, batch.date, batch.operator, batch.notes).joinToString(" · "))
    val results = colony.pcrInterpretations.filter { it.batchId == batch.id }.sortedBy { it.sampleNumber }
    appendLine("人工判读汇总（批内样本号，未判读不计入，非档案写回凭证）")
    results.groupBy { it.geneId to it.geneName }.forEach { (gene, records) ->
        appendLine(gene.second + " [" + gene.first + "]")
        records.groupBy { it.resultValue.ifBlank { "未判读" } }.forEach { (value, group) ->
            appendLine(value + "： " + group.joinToString("  ") { it.sampleNumber.toString() + if (it.notes.isBlank()) "" else "(" + it.notes + ")" })
        }
    }
    appendLine("样本索引 · 趾号 / 内部ID / 窝 / 状态")
    colony.genotypingSamples.filter { it.batchId == batch.id }.sortedBy { it.sampleNumber }.forEach {
        appendLine("#" + it.sampleNumber + " " + listOf(it.toeIdSnapshot, it.mouseId, it.litterIdSnapshot, it.clipStatus).joinToString(" / "))
    }
    colony.pcrTasks.filter { it.batchId == batch.id }.forEach { task ->
        appendLine(listOf(task.name, task.geneName, task.assayVersionLabel, task.experimentDate, task.operator, task.notes).joinToString(" · "))
        colony.pcrGelImages.filter { it.taskId == task.id }.forEach { appendLine("胶图 " + it.id) }
        results.filter { it.taskId == task.id }.forEach {
            appendLine("#" + it.sampleNumber + " " + it.gelId + " L" + (it.laneNumber ?: "?") + " " + it.resultValue + " " + it.interpretedBy + " " + it.interpretedAt)
        }
    }
}

@Composable
internal fun RecordExport(colony: ColonySnapshot, batch: GenotypingBatch) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val content = pending
            if (content.isNotBlank()) scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(content) } }.isSuccess
                }
                Toast.makeText(context, if (ok) "已导出记录" else "导出失败", Toast.LENGTH_SHORT).show()
            }
        }
    }
    OutlinedButton({ pending = experimentRecord(colony, batch); save.launch(batch.batchCode + "-汇总与实验记录.txt") }) {
        Text("导出人工判读汇总与实验记录")
    }
}
