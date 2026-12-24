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

    val headers = listOf("窝号", "原笼", "数量", "公编号", "母编号", "异常记录")

    fun write(out: OutputStream, sheet: WeaningSheet, sources: List<DetailSource>) {
        require(sources.isNotEmpty() && sources.all { it.pending in 1..1000 } &&
            sources.sumOf { it.pending.toLong() } <= 6000) { "请按批次导出，每批最多 6000 只" }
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
            val end = sources.sumOf { it.pending } + 3
            val dollar = '$'
            part("xl/workbook.xml", """<workbook xmlns="$ns" xmlns:r="$rel"><sheets><sheet name="剪尾离乳记录" sheetId="1" r:id="rId1"/></sheets>
                <definedNames><definedName name="_xlnm.Print_Titles" localSheetId="0">'剪尾离乳记录'!${dollar}1:${dollar}3</definedName>
                <definedName name="_xlnm.Print_Area" localSheetId="0">'剪尾离乳记录'!${dollar}A${dollar}1:${dollar}F$dollar$end</definedName></definedNames>
                <calcPr calcMode="autoNoTable" iterate="1" iterateCount="100" iterateDelta="0.001"/></workbook>""")
            part("xl/_rels/workbook.xml.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="$rel/styles" Target="styles.xml"/></Relationships>""")
            part("xl/styles.xml", styles())
            part("xl/worksheets/sheet1.xml", worksheet(sheet, sources))
        }
    }

    private fun styles() = buildString {
        append("""<styleSheet xmlns="$ns"><fonts count="3">""")
        for (i in 0..2) {
            append("<font>")
            if (i > 0) append("<b/>")
            if (i == 1) append("""<color rgb="FFFFFFFF"/>""")
            append("""<sz val="${if (i == 2) 14 else 10}"/><name val="Microsoft YaHei"/></font>""")
        }
        append("""</fonts><fills count="4"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF233B50"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFFFF8DF"/></patternFill></fill></fills><borders count="5"><border/>""")
        for (edges in 0..3) {
            append("<border>")
            for (edge in listOf("left","right","top","bottom")) {
                val heavy = (edge == "top" && edges and 1 != 0) || (edge == "bottom" && edges and 2 != 0)
                val weight = if (heavy) "medium" else "thin"
                val color = if (heavy) "FF233B50" else "FFA2B4C1"
                append("""<$edge style="$weight"><color rgb="$color"/></$edge>""")
            }
            append("</border>")
        }
        append("""</borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="16">""")
        fun style(font: Int, fill: Int, border: Int, format: Int = 0) {
            append("""<xf numFmtId="$format" fontId="$font" fillId="$fill" borderId="$border" xfId="0" applyFill="1" applyFont="1" applyBorder="1" applyAlignment="1" applyNumberFormat="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>""")
        }
        style(0,0,0)
        style(2,0,0)
        style(1,2,1)
        style(0,0,0,49)
        for (edges in 1..4) {
            style(0,0,edges,49)
            style(0,0,edges,1)
            style(0,3,edges,49)
        }
        append("""</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")
    }

    private fun worksheet(sheet: WeaningSheet, sources: List<DetailSource>) = buildString {
        append("""<worksheet xmlns="$ns"><sheetPr><pageSetUpPr fitToPage="0"/></sheetPr>
            <sheetViews><sheetView showGridLines="0" workbookViewId="0"><pane ySplit="3" topLeftCell="A4" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>""")
        listOf(15,16,8,16,16,26).forEachIndexed { i, width ->
            append("""<col min="${i+1}" max="${i+1}" width="$width" customWidth="1"/>""")
        }
        append("""<col min="7" max="10" hidden="1" width="12" customWidth="1"/></cols><sheetData>""")
        val merges = mutableListOf("A1:F1", "A2:F2")
        val breaks = mutableListOf<Int>()
        fun cell(ref: String, text: String, style: Int) {
            val value = text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
            append("""<c r="$ref" s="$style" t="inlineStr"><is><t>$value</t></is></c>""")
        }
        append("""<row r="1" ht="29" customHeight="1">""")
        cell("A1","剪尾离乳记录    " + sheet.label,1)
        cell("G1",sheet.id,3)
        append("""</row><row r="2" ht="22" customHeight="1">""")
        cell("A2","每行只填公或母的一个编号。加行请在窝内插入整行。异常原因在导入后核实。",0)
        append("""</row><row r="3" ht="24" customHeight="1">""")
        headers.forEachIndexed { i, name -> cell(('A'+i).toString()+"3",name,2) }
        append("</row>")
        val byKey = sheet.rows.associateBy { it.litterId }
        var n = 4
        var used = 0
        for (source in sources) {
            val row = byKey.getValue(source.key)
            if (used > 0 && used + source.pending > 21) {
                breaks.add(n-1)
                used = 0
            }
            if (source.pending > 1) for (c in "ABCF") merges.add("$c$n:$c${n+source.pending-1}")
            repeat(source.pending) { i ->
                val first = i == 0
                val last = i == source.pending - 1
                val edges = (if (first) 1 else 0) + (if (last) 2 else 0)
                val style = 4 + 3 * edges
                append("""<row r="$n" ht="32" customHeight="1">""")
                cell("A$n",if (first) litterLabel(row.litterId) else "",style)
                cell("B$n",if (first) row.position else "",style)
                if (first) append("""<c r="C$n" s="${style+1}"><v>${source.pending}</v></c>""")
                else cell("C$n","",style+1)
                for (c in "DEF") cell("$c$n","",style+2)
                cell("G$n",source.key,3)
                cell("H$n",source.pending.toString(),3)
                cell("I$n",source.stamp,3)
                cell("J$n",sheet.id,3)
                append("</row>")
                n++
                used++
                if (used == 21 && !last) { breaks.add(n-1); used = 0 }
            }
        }
        append("""</sheetData><mergeCells count="${merges.size}">""")
        merges.forEach { append("""<mergeCell ref="$it"/>""") }
        append("""</mergeCells><printOptions horizontalCentered="1"/><pageMargins left="0.25" right="0.25" top="0.35" bottom="0.4" header="0.15" footer="0.15"/>
            <pageSetup paperSize="9" orientation="portrait" scale="92"/><headerFooter><oddFooter>&amp;C第 &amp;P / &amp;N 页</oddFooter></headerFooter>""")
        if (breaks.isNotEmpty()) {
            append("""<rowBreaks count="${breaks.size}" manualBreakCount="${breaks.size}">""")
            breaks.forEach { append("""<brk id="$it" max="16383" man="1"/>""") }
            append("</rowBreaks>")
        }
        append("</worksheet>")
    }

    // Read only the worksheet and string table. Never follow workbook links.
    fun read(input: InputStream, sheet: WeaningSheet): List<DetailGroup> {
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
                        require(ref.matches(Regex("[A-J][1-9][0-9]{0,5}")) && ref !in cells) { "请保持六列模板：$ref" }
                        cells[ref] = when (type) {
                            "s" -> strings[value.toString().toInt()]
                            "inlineStr", "str" -> value.toString()
                            "", "n" -> {
                                require(ref.startsWith("C")) { "$ref 已变成数字或日期，请按文本格式重新输入" }
                                value.toString().toBigDecimal().intValueExact().toString()
                            }
                            else -> error("$ref 请填写纯文本")
                        }.trim()
                    }
                }
            }
        }
        files["xl/sharedStrings.xml"]?.let { parse(it, true) }
        parse(requireNotNull(files["xl/worksheets/sheet1.xml"]) { "请选择导出的 .xlsx 记录表" }, false)
        require(cells["G1"] == sheet.id) { "表号不符或格式已更新，请从对应记录表重新导出逐鼠模板" }
        require(('A'..'F').map { cells["${it}3"] } == headers) { "请勿修改六列标题" }
        return parseRows(sheet, cells)
    }

    internal fun parseRows(sheet: WeaningSheet, cells: Map<String,String>): List<DetailGroup> {
        val rows = cells.keys.map { it.drop(1).toInt() }.filter { it >= 4 }.distinct().sorted()
        require(rows.size in 1..10000) { "明细为空或行数过多" }
        val sources = sheet.rows.associateBy { it.litterId }
        val result = mutableListOf<DetailGroup>()
        val seen = mutableSetOf<String>()
        var source: DetailSource? = null
        var reported = 0
        val males = mutableListOf<String>()
        val females = mutableListOf<String>()
        val notes = mutableListOf<String>()
        fun finish() {
            val current = source ?: return
            result.add(DetailGroup(current, reported, males.toList(), females.toList(), notes.distinct().joinToString(" / ")))
            males.clear()
            females.clear()
            notes.clear()
        }
        var previous = 0
        for (n in rows) {
            fun get(c: Char) = cells["$c$n"].orEmpty()
            val name = get('A')
            val identity = ('G'..'J').map(::get)
            val marker = if (identity.all { it.isBlank() }) null else {
                require(get('J') == sheet.id && get('I').matches(Regex("[0-9a-f]{64}"))) { "第 ${n} 行批次或来源无效" }
                DetailSource(get('G'), get('H').toInt(), get('I'))
            }
            if (name.isNotBlank()) {
                finish()
                val start = requireNotNull(marker) { "第 ${n} 行缺少窝来源" }
                source = start
                val row = requireNotNull(sources[start.key]) { "第 ${n} 行窝号不存在" }
                require(seen.add(start.key) && litterLabel(row.litterId) == name && get('B') == row.position) {
                    "第 ${n} 行窝号或原笼与记录表不符"
                }
                reported = get('C').toIntOrNull()?.takeIf { it in 0..1000 } ?: error("C$n 请填整数数量")
            } else {
                require(source != null && (if (marker == null) n == previous + 1 else marker == source) &&
                    get('B').isBlank() && get('C').isBlank()) {
                    "第 ${n} 行无法匹配来源窝，请在窝内插入完整行"
                }
            }
            previous = n
            val male = get('D')
            val female = get('E')
            require(male.isBlank() || female.isBlank()) { "第 ${n} 行不能同时填公和母" }
            if (male.isNotBlank() || female.isNotBlank()) {
                val number = male.ifBlank { female }
                require(singlePupNumber(number)) { "第 ${n} 行请填写一个编号，不能填写范围或列表" }
                (if (male.isNotBlank()) males else females).add(number)
            }
            if (get('F').isNotBlank()) notes.add(get('F'))
        }
        finish()
        return result
    }
}
