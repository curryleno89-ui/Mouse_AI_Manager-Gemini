package com.example.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object WeaningWorkbook {
    const val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val pkg = "http://schemas.openxmlformats.org/package/2006/relationships"

    fun write(out: OutputStream, sheet: WeaningSheet, headers: List<String>) {
        ZipOutputStream(out).use { zip ->
            fun part(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray())
                zip.closeEntry()
            }
            part("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                <Default Extension="xml" ContentType="application/xml"/>
                <Override PartName="/xl/workbook.xml" ContentType="$mime.main+xml"/>
                <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            part("_rels/.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            part("xl/workbook.xml", """<workbook xmlns="$ns" xmlns:r="$rel"><sheets><sheet name="剪尾离乳记录" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            part("xl/_rels/workbook.xml.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="$rel/styles" Target="styles.xml"/></Relationships>""")
            part("xl/styles.xml", """<styleSheet xmlns="$ns">
                <fonts count="2"><font><sz val="11"/><name val="Arial"/></font><font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Arial"/></font></fonts>
                <fills count="4"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF155E75"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFFFF4CE"/></patternFill></fill></fills>
                <borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
                <cellXfs count="3"><xf numFmtId="49" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
                <xf numFmtId="49" fontId="1" fillId="2" borderId="0" xfId="0" applyFill="1" applyFont="1"/>
                <xf numFmtId="49" fontId="0" fillId="3" borderId="0" xfId="0" applyFill="1" applyNumberFormat="1"/></cellXfs>
                <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")
            part("xl/worksheets/sheet1.xml", buildString {
                append("""<worksheet xmlns="$ns"><sheetViews><sheetView workbookViewId="0"><pane ySplit="3" topLeftCell="A4" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols><col min="1" max="6" width="23" customWidth="1"/></cols><sheetData>""")
                fun row(n: Int, cells: List<String>) {
                    append("""<row r="$n" ht="24" customHeight="1">""")
                    cells.forEachIndexed { i, text ->
                        val style = when { n == 3 -> 1; n > 3 && i >= 2 -> 2; else -> 0 }
                        val ref = ('A' + i).toString() + n
                        val value = text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
                        append("""<c r="$ref" s="$style" t="inlineStr"><is><t>$value</t></is></c>""")
                    }
                    append("</row>")
                }
                row(1, listOf("剪尾离乳记录", sheet.id))
                row(2, listOf("仅填黄色区域。笼位如 1-E-5，编号如 001-004,007。多笼与对应编号组均用分号分隔。"))
                row(3, headers)
                sheet.rows.forEachIndexed { i, r ->
                    row(i+4, listOf(litterLabel(r.litterId), r.position, "", "", "", ""))
                }
                append("</sheetData></worksheet>")
            })
        }
    }

    // Read only the worksheet and string table. Never follow workbook links.
    fun read(input: InputStream, sheet: WeaningSheet, headers: List<String>): List<List<String>> {
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var remaining = 8 * 1024 * 1024
            var count = 0
            val buffer = ByteArray(8192)
            while (true) {
                val name = zip.nextEntry?.name ?: break
                require(++count <= 128 && name !in files) { "工作簿结构异常" }
                val keep = name == "xl/worksheets/sheet1.xml" || name == "xl/sharedStrings.xml"
                val bytes = java.io.ByteArrayOutputStream()
                while (true) {
                    val size = zip.read(buffer)
                    if (size < 0) break
                    remaining -= size
                    require(remaining >= 0) { "工作簿过大，请使用原模板" }
                    if (keep) bytes.write(buffer, 0, size)
                }
                if (keep) files[name] = bytes.toByteArray()
            }
        }
        val strings = mutableListOf<String>()
        val cells = mutableMapOf<String, String>()
        fun parse(bytes: ByteArray, shared: Boolean) {
            val xml = Xml.newPullParser()
            xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            xml.setInput(bytes.inputStream(), null)
            var ref = ""
            var type = ""
            val value = StringBuilder()
            val element = if (shared) "si" else "c"
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.START_TAG) when (xml.name) {
                    element -> {
                        value.clear()
                        ref = xml.getAttributeValue(null, "r").orEmpty()
                        type = xml.getAttributeValue(null, "t").orEmpty()
                    }
                    "f" -> error("单元格 $ref 含公式，请填纯文本")
                    "v", "t" -> value.append(xml.nextText())
                } else if (xml.eventType == XmlPullParser.END_TAG && xml.name == element) {
                    require(value.length <= 2048) { "单元格内容过长" }
                    if (shared) strings.add(value.toString())
                    else if (value.isNotBlank()) {
                        require(ref.matches(Regex("[A-F][1-9][0-9]*")) && ref !in cells) { "请保持六列模板：$ref" }
                        cells[ref] = when (type) {
                            "s" -> strings[value.toString().toInt()]
                            "inlineStr", "str" -> value.toString()
                            else -> error("$ref 已变成数字或日期，请在原表中按文本格式重新输入")
                        }.trim()
                    }
                }
            }
        }
        files["xl/sharedStrings.xml"]?.let { parse(it, true) }
        parse(requireNotNull(files["xl/worksheets/sheet1.xml"]) { "请选择导出的 .xlsx 记录表" }, false)
        require(cells["B1"] == sheet.id) { "文件与当前记录表不符，请切换到对应原表" }
        fun row(n: Int) = ('A'..'F').map { cells["$it$n"].orEmpty() }
        require(row(3) == headers && cells.keys.none { it.drop(1).toInt() > sheet.rows.size + 3 }) { "请勿增删表格行列或修改列名" }
        return sheet.rows.indices.map { row(it + 4) }
    }
}
