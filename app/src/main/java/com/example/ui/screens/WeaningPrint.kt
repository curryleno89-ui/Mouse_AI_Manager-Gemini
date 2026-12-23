package com.example.ui.screens

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.data.*
import kotlinx.coroutines.*
import java.io.OutputStream

internal val sheetColumns = listOf("窝号", "原笼", "公分笼暂存笼位", "公编号范围", "母分笼暂存笼位", "母编号范围")
private const val PAGE_ROWS = 14

internal fun sheetPages(rows: List<SheetRow>, include: (Int) -> Boolean) =
    rows.chunked(PAGE_ROWS).withIndex().filter { include(it.index) }

internal fun writeWeaningPdf(rows: List<SheetRow>, out: OutputStream, include: (Int) -> Boolean = { true }) {
    require(rows.isNotEmpty())
    val pdf = PdfDocument()
    try {
        val pageCount = (rows.size + PAGE_ROWS - 1) / PAGE_ROWS
        sheetPages(rows, include).forEach { (n, group) ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, n + 1).create())
            val canvas = page.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.textSize = 19f
            canvas.drawText("剪尾离乳记录", 240f, 48f, paint)
            paint.textSize = 12f
            canvas.drawText("日期：________________", 40f, 82f, paint)
            canvas.drawText("屏障分区：________________", 305f, 82f, paint)
            val edges = listOf(33f, 94f, 154f, 265f, 358f, 469f, 562f)
            fun line(y: Float, cells: List<String>) {
                canvas.drawLine(edges.first(), y, edges.last(), y, paint)
                cells.forEachIndexed { i, cell ->
                    paint.textSize = 11f
                    val width = edges[i+1] - edges[i]
                    paint.textSize *= minOf(1f, (width-5f) / paint.measureText(cell).coerceAtLeast(1f))
                    canvas.drawText(cell, edges[i] + (width-paint.measureText(cell))/2, y+26f, paint)
                }
            }
            line(100f, sheetColumns)
            group.forEachIndexed { i, row -> line(145f + 45*i, listOf(litterLabel(row.litterId), row.position)) }
            val bottom = 145f + 45*group.size
            edges.forEach { canvas.drawLine(it, 100f, it, bottom, paint) }
            canvas.drawLine(edges.first(), bottom, edges.last(), bottom, paint)
            paint.textSize = 10f
            canvas.drawText((n+1).toString() + " / " + pageCount, 285f, 805f, paint)
            pdf.finishPage(page)
        }
        pdf.writeTo(out)
    } finally {
        pdf.close()
    }
}

private class SheetPrinter(val rows: List<SheetRow>) : PrintDocumentAdapter() {
    override fun onLayout(oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal,
                          callback: LayoutResultCallback, extras: Bundle?) {
        if (cancellationSignal.isCanceled) return callback.onLayoutCancelled()
        callback.onLayoutFinished(PrintDocumentInfo.Builder("剪尾离乳记录.pdf")
            .setPageCount((rows.size + PAGE_ROWS - 1) / PAGE_ROWS)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), oldAttributes != newAttributes)
    }

    override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal,
                         callback: WriteResultCallback) {
        if (cancellationSignal.isCanceled) return callback.onWriteCancelled()
        runCatching {
            ParcelFileDescriptor.AutoCloseOutputStream(destination).use { out ->
                writeWeaningPdf(rows, out) { page -> pages.any { page in it.start..it.end } }
            }
        }.onFailure { return callback.onWriteFailed("无法生成打印文件") }
        if (cancellationSignal.isCanceled) callback.onWriteCancelled() else callback.onWriteFinished(pages)
    }
}

@Composable
internal fun SheetActions(rows: List<SheetRow>, notice: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<SheetRow>>(emptyList()) }
    val save = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { uri ->
        val snapshot = pending
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    require(snapshot.isNotEmpty())
                    requireNotNull(context.contentResolver.openOutputStream(uri)).use { writeWeaningPdf(snapshot, it) }
                }.isSuccess
            }
            notice(if (ok) "PDF 已保存" else "保存失败，请重新选择文件位置")
        }
    }
    Row {
        OutlinedButton({ pending = rows; save.launch("剪尾离乳记录-" + todayIso() + ".pdf") }) { Text("保存 PDF") }
        OutlinedButton({
            runCatching {
                requireNotNull(context.getSystemService(PrintManager::class.java)).print("剪尾离乳记录", SheetPrinter(rows),
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
            }.onFailure { notice("系统打印不可用，请先保存 PDF") }
        }) { Text("打印") }
    }
}
