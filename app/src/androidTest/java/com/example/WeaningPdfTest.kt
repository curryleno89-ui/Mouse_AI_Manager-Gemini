package com.example

import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.SheetRow
import com.example.ui.screens.writeWeaningPdf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WeaningPdfTest {
    @Test
    fun pdfIncludesOnlyRequestedPages() {
        val rows = List(29) { SheetRow(it.toString(), "C", "1-E-5", "") }
        val file = File.createTempFile("paper", ".pdf", InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        file.outputStream().use { writeWeaningPdf(rows, it) }
        fun count() = android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(file,
            android.os.ParcelFileDescriptor.MODE_READ_ONLY)).use { it.pageCount }
        assertEquals(3, count())
        file.outputStream().use { writeWeaningPdf(rows, it) { page -> page == 1 } }
        assertEquals(1, count())
        file.delete()
    }
}
