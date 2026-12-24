package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.MainViewModel
import kotlinx.coroutines.*

@Composable
internal fun WorkbookActions(sheet: WeaningSheet, colony: ColonySnapshot, vm: MainViewModel) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<List<DetailReview>?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun perform(work: suspend () -> String) {
        scope.launch {
            busy = true
            try { message = work() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.localizedMessage ?: "无法处理文件，请核对 Excel 模板" }
            finally { busy = false }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(WeaningWorkbook.mime)) { uri ->
        if (uri != null) perform {
            withContext(Dispatchers.IO) {
                val pending = detailSources(sheet, colony.cages, colony.litters, colony.mice)
                requireNotNull(resolver.openOutputStream(uri)).use { WeaningWorkbook.write(it, sheet, pending, colony.cages) }
            }
            "已保存。请在 Excel 或 WPS 填写黄色区域，保存为原格式后导入。"
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) perform {
            preview = withContext(Dispatchers.IO) {
                val cells = requireNotNull(resolver.openInputStream(uri)).use {
                    WeaningWorkbook.read(it, sheet, runCatching {
                        detailSources(sheet, colony.cages, colony.litters, colony.mice)
                    }.getOrDefault(emptyList()))
                }
                reviewDetails(sheet, cells, colony.cages, colony.litters, colony.mice)
            }
            ""
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("先在 Excel 规划公母目标笼，同窝同性别向下沿用。每只一行，导入后只核实异常。")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton({ export.launch("剪尾离乳-" + sheet.id.takeLast(5) + ".xlsx") }, enabled = !busy) { Text("导出 Excel") }
            Button({ open.launch(arrayOf(WeaningWorkbook.mime, "application/octet-stream")) }, enabled = !busy) { Text("导入并预览分笼") }
        }
        if (message.isNotEmpty()) Text(message)
    }
    preview?.let { plan ->
        DetailReviewDialog(plan, colony, busy, { preview = null }) { selected ->
            busy = true
            vm.applyDetails(selected) { failure ->
                message = failure ?: "已处理 ${selected.size} 窝，建卡 ${selected.sumOf { it.review.group.total }} 只，死亡 ${selected.sumOf { it.distribution.deaths }} 只"
                busy = false
                preview = null
            }
        }
    }
}

@Composable
internal fun CardReview(plan: CardImport, busy: Boolean, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!busy) cancel() },
        title = { Text("核对建卡 · " + plan.rows.size + " 窝 " + plan.count + " 只") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("未填行跳过，提交后自动汇总至基因鉴定。")
                plan.rows.forEach { row ->
                    Text(litterLabel(row.litter.id), style = MaterialTheme.typography.titleMedium)
                    row.groups.forEach { group ->
                        Text((if (group.gender == MouseGender.M) "公 " else "母 ") +
                            group.numbers.size + " 只 · " + CageIdentity.qualified(group.cage))
                        Text(group.numbers.joinToString())
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = confirm) { Text("确认整批建卡") }
        },
        dismissButton = { TextButton(cancel, enabled = !busy) { Text("取消") } }
    )
}
