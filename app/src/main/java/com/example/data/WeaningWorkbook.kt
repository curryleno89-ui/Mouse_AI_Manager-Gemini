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

    val headers = listOf("窝号", "原笼", "数量", "公编号", "公鼠目标笼", "母编号", "母鼠目标笼")
    private val previousHeaders = listOf("窝号", "原笼", "数量", "公编号", "母编号", "异常记录")
    private val rangeHeaders = listOf("窝号", "原笼", "公分笼暂存笼位", "公编号范围", "母分笼暂存笼位", "母编号范围")

    fun write(out: OutputStream, sheet: WeaningSheet, sources: List<DetailSource>, cages: List<Cage>) {
        val options = cageOptions(cages)
        require(options.isNotEmpty()) { "没有可用笼位清单" }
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
                <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            part("_rels/.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            val end = sources.sumOf { it.pending } + 3
            val dollar = '$'
            part("xl/workbook.xml", """<workbook xmlns="$ns" xmlns:r="$rel"><sheets><sheet name="剪尾离乳记录" sheetId="1" r:id="rId1"/><sheet name="笼位清单" sheetId="2" state="hidden" r:id="rId3"/></sheets>
                <definedNames><definedName name="CageOptions">'笼位清单'!${dollar}A${dollar}2:${dollar}A$dollar${options.size+1}</definedName>
                <definedName name="_xlnm.Print_Titles" localSheetId="0">'剪尾离乳记录'!${dollar}1:${dollar}3</definedName>
                <definedName name="_xlnm.Print_Area" localSheetId="0">'剪尾离乳记录'!${dollar}A${dollar}1:${dollar}G$dollar$end</definedName></definedNames>
                <calcPr calcMode="autoNoTable" iterate="1" iterateCount="100" iterateDelta="0.001"/></workbook>""")
            part("xl/_rels/workbook.xml.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="$rel/styles" Target="styles.xml"/><Relationship Id="rId3" Type="$rel/worksheet" Target="worksheets/sheet2.xml"/></Relationships>""")
            part("xl/styles.xml", styles())
            part("xl/worksheets/sheet1.xml", worksheet(sheet, sources, cages.associateBy { it.id }))
            part("xl/worksheets/sheet2.xml", buildString {
                append("""<worksheet xmlns="$ns"><cols><col min="1" max="2" width="42" customWidth="1"/><col min="3" max="4" hidden="1" width="12" customWidth="1"/></cols><sheetData>""")
                fun option(n: Int, title: String, location: String, key: String, label: String) {
                    append("""<row r="$n">""")
                    listOf(title, location, key, label).forEachIndexed { i, text ->
                        val ref = ('A'+i).toString() + n
                        append("""<c r="$ref" s="3" t="inlineStr"><is><t>${escape(text)}</t></is></c>""")
                    }
                    append("</row>")
                }
                option(1,"目标笼","完整位置","笼位标识","原始显示号")
                options.forEachIndexed { i, item -> option(i+2, item.text, CageIdentity.qualified(item.cage), item.cage.id, CageIdentity.display(item.cage)) }
                append("</sheetData></worksheet>")
            })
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

    private fun escape(text: String) = text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")

    private fun worksheet(sheet: WeaningSheet, sources: List<DetailSource>, cages: Map<String,Cage>) = buildString {
        append("""<worksheet xmlns="$ns"><sheetPr><pageSetUpPr fitToPage="0"/></sheetPr>
            <sheetViews><sheetView showGridLines="0" workbookViewId="0"><pane ySplit="3" topLeftCell="A4" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>""")
        listOf(12,12,7,13,20,13,20).forEachIndexed { i, width ->
            append("""<col min="${i+1}" max="${i+1}" width="$width" customWidth="1"/>""")
        }
        append("""<col min="8" max="11" hidden="1" width="12" customWidth="1"/></cols><sheetData>""")
        val merges = mutableListOf("A1:G1", "A2:G2")
        val breaks = mutableListOf<Int>()
        fun cell(ref: String, text: String, style: Int) {
            val value = escape(text)
            append("""<c r="$ref" s="$style" t="inlineStr"><is><t>$value</t></is></c>""")
        }
        append("""<row r="1" ht="29" customHeight="1">""")
        cell("A1","剪尾离乳记录    " + sheet.date.take(10),1)
        cell("H1",sheet.id,3)
        append("""</row><row r="2" ht="22" customHeight="1">""")
        cell("A2","每行只填一个编号。同窝公母分别沿用上方目标笼，换笼时再填。加行请在窝内插入。",0)
        append("""</row><row r="3" ht="24" customHeight="1">""")
        headers.forEachIndexed { i, name -> cell(('A'+i).toString()+"3",name,2) }
        append("</row>")
        val byKey = sheet.rows.associateBy { it.litterId }
        var n = 4
        var used = 0
        for (source in sources) {
            val row = byKey.getValue(source.key)
            if (used > 0 && used + source.pending > 20) {
                breaks.add(n-1)
                used = 0
            }
            if (source.pending > 1) for (c in "ABC") merges.add("$c$n:$c${n+source.pending-1}")
            repeat(source.pending) { i ->
                val first = i == 0
                val last = i == source.pending - 1
                val edges = (if (first) 1 else 0) + (if (last) 2 else 0)
                val style = 4 + 3 * edges
                append("""<row r="$n" ht="34" customHeight="1">""")
                cell("A$n",if (first) litterLabel(row.litterId) else "",style)
                cell("B$n",if (first) CageIdentity.display(cages.getValue(row.cageId)) else "",style)
                if (first) append("""<c r="C$n" s="${style+1}"><v>${source.pending}</v></c>""")
                else cell("C$n","",style+1)
                for (c in "DEFG") cell("$c$n","",style+2)
                cell("H$n",source.key,3)
                cell("I$n",source.pending.toString(),3)
                cell("J$n",source.stamp,3)
                cell("K$n",sheet.id,3)
                append("</row>")
                n++
                used++
                if (used == 20 && !last) { breaks.add(n-1); used = 0 }
            }
        }
        append("""</sheetData><mergeCells count="${merges.size}">""")
        merges.forEach { append("""<mergeCell ref="$it"/>""") }
        append("""</mergeCells><dataValidations count="1"><dataValidation type="list" allowBlank="1" showErrorMessage="0" showDropDown="0" sqref="E4:E${n-1} G4:G${n-1}"><formula1>CageOptions</formula1></dataValidation></dataValidations>""")
        append("""<printOptions horizontalCentered="1"/><pageMargins left="0.25" right="0.25" top="0.35" bottom="0.4" header="0.15" footer="0.15"/>
            <pageSetup paperSize="9" orientation="portrait" scale="92"/><headerFooter><oddFooter>&amp;C第 &amp;P / &amp;N 页</oddFooter></headerFooter>""")
        if (breaks.isNotEmpty()) {
            append("""<rowBreaks count="${breaks.size}" manualBreakCount="${breaks.size}">""")
            breaks.forEach { append("""<brk id="$it" max="16383" man="1"/>""") }
            append("</rowBreaks>")
        }
        append("</worksheet>")
    }

    // Read only the worksheet and string table. Never follow workbook links.
    fun read(input: InputStream, sheet: WeaningSheet, active: List<DetailSource> = emptyList()): List<DetailGroup> {
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var remaining = 16 * 1024 * 1024
            var count = 0
            val buffer = ByteArray(8192)
            while (true) {
                val name = zip.nextEntry?.name ?: break
                require(++count <= 128 && name !in files) { "工作簿结构异常" }
                val keep = name == "xl/worksheets/sheet1.xml" || name == "xl/worksheets/sheet2.xml" || name == "xl/sharedStrings.xml"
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
        fun parse(bytes: ByteArray, shared: Boolean, cells: MutableMap<String,String>) {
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
                        require(ref.matches(Regex("[A-K][1-9][0-9]{0,5}")) && ref !in cells) { "请保持原始模板：$ref" }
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
        files["xl/sharedStrings.xml"]?.let { parse(it, true, cells) }
        parse(requireNotNull(files["xl/worksheets/sheet1.xml"]) { "请选择导出的 .xlsx 记录表" }, false, cells)
        val titles = ('A'..'G').mapNotNull { cells["${it}3"] }
        if (titles == rangeHeaders && cells["B1"] == sheet.id) return rangeRows(sheet, cells, active)
        if (titles == previousHeaders && cells["G1"] == sheet.id) return parseRows(sheet, cells, true, emptyMap())
        require(cells["H1"] == sheet.id && titles == headers) { "请检查批次、原表及列标题" }
        val directory = mutableMapOf<String,String>()
        parse(requireNotNull(files["xl/worksheets/sheet2.xml"]) { "笼位清单缺失，请重新导出" }, false, directory)
        val targets = mutableMapOf<String, WorkbookTarget>()
        directory.keys.filter { it.startsWith("A") && it != "A1" }.forEach { ref ->
            val n = ref.drop(1)
            val target = WorkbookTarget(directory.getValue(ref), directory.getValue("C$n"), directory.getValue("B$n"))
            listOf(target.text, target.location, directory.getValue("D$n")).distinct().forEach { alias ->
                val key = CageIdentity.normalizeLabel(alias)
                val existing = targets[key]
                targets[key] = if (existing != null && existing.expectedId != target.expectedId)
                    WorkbookTarget(alias, ambiguous = true) else target
            }
        }
        return parseRows(sheet, cells, false, targets)
    }

    // Pre-detail templates carry a batch and a stable litter label, but no historical count stamp.
    private fun rangeRows(sheet: WeaningSheet, cells: Map<String,String>, active: List<DetailSource>): List<DetailGroup> {
        val rows = cells.keys.map { it.drop(1).toInt() }.filter { it >= 4 }.distinct().sorted()
        return rows.map { n ->
            val key = normalizeLitterId(cells["A$n"].orEmpty())
            val i = sheet.rows.indices.singleOrNull { sheet.rows[it].litterId == key } ?: error("第 ${n} 行来源窝无效")
            require(sheet.rows[i].position == cells["B$n"]) { "第 ${n} 行原笼不符" }
            val old = i in sheet.receipts
            val source = if (old) DetailSource(key,0,"processed") else active.singleOrNull { it.key == key }
                ?: error("L$key 已变化，请核查旧版表格")
            fun parseSex(cage: String, numbers: String): List<Pair<String,WorkbookTarget>> {
                if (numbers.isBlank()) return emptyList()
                val ranges = numbers.split(';','；')
                val labels = cage.split(';','；')
                require(labels.size == ranges.size) { "第 ${n} 行笼号和编号分组不符" }
                return ranges.flatMapIndexed { j, text ->
                    requireNotNull(sheetNumbers(text)) { "第 ${n} 行编号范围错误" }.map { it to WorkbookTarget(labels[j].trim()) }
                }
            }
            val m = parseSex(cells["C$n"].orEmpty(),cells["D$n"].orEmpty())
            val f = parseSex(cells["E$n"].orEmpty(),cells["F$n"].orEmpty())
            DetailGroup(source,source.pending,m.map { it.first },f.map { it.first },
                "早期范围表无导出数量快照，请核对当前数量",m.map { it.second },f.map { it.second })
        }
    }

    private fun parseRows(sheet: WeaningSheet, cells: Map<String,String>, legacy: Boolean,
                          targets: Map<String,WorkbookTarget>): List<DetailGroup> {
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
        val maleTargets = mutableListOf<WorkbookTarget>()
        val femaleTargets = mutableListOf<WorkbookTarget>()
        var maleTarget = WorkbookTarget("")
        var femaleTarget = WorkbookTarget("")
        var sourceLabel = ""
        fun target(text: String) = targets[CageIdentity.normalizeLabel(text)]?.copy(text = text) ?: WorkbookTarget(text)
        fun finish() {
            val current = source ?: return
            result.add(DetailGroup(current, reported, males.toList(), females.toList(), notes.distinct().joinToString(" / "),
                maleTargets.toList(), femaleTargets.toList(), sourceLabel))
            maleTargets.clear()
            femaleTargets.clear()
            maleTarget = WorkbookTarget("")
            femaleTarget = WorkbookTarget("")
            males.clear()
            females.clear()
            notes.clear()
        }
        var previous = 0
        for (n in rows) {
            fun get(c: Char) = cells["$c$n"].orEmpty()
            val name = get('A')
            val identity = (if (legacy) 'G'..'J' else 'H'..'K').map(::get)
            val marker = if (identity.all { it.isBlank() }) null else {
                require(identity[3] == sheet.id && identity[2].matches(Regex("[0-9a-f]{64}"))) { "第 ${n} 行批次或来源无效" }
                DetailSource(identity[0], identity[1].toInt(), identity[2])
            }
            if (name.isNotBlank()) {
                finish()
                val start = requireNotNull(marker) { "第 ${n} 行缺少窝来源" }
                source = start
                val row = requireNotNull(sources[start.key]) { "第 ${n} 行窝号不存在" }
                require(seen.add(start.key) && litterLabel(row.litterId) == name && (if (legacy) get('B') == row.position else get('B').isNotBlank())) {
                    "第 ${n} 行窝号或原笼与记录表不符"
                }
                sourceLabel = if (legacy) "" else get('B')
                reported = get('C').toIntOrNull()?.takeIf { it in 0..1000 } ?: error("C$n 请填整数数量")
            } else {
                require(source != null && (if (marker == null) n == previous + 1 else marker == source) &&
                    get('B').isBlank() && get('C').isBlank()) {
                    "第 ${n} 行无法匹配来源窝，请在窝内插入完整行"
                }
            }
            previous = n
            val male = get('D')
            val female = get(if (legacy) 'E' else 'F')
            if (!legacy) {
                if (get('E').isNotBlank()) maleTarget = target(get('E'))
                if (get('G').isNotBlank()) femaleTarget = target(get('G'))
            }
            require(male.isBlank() || female.isBlank()) { "第 ${n} 行不能同时填公和母" }
            if (male.isNotBlank() || female.isNotBlank()) {
                val number = male.ifBlank { female }
                require(singlePupNumber(number)) { "第 ${n} 行请填写一个编号，不能填写范围或列表" }
                if (male.isNotBlank()) {
                    males.add(number)
                    if (!legacy) maleTargets.add(maleTarget)
                } else {
                    females.add(number)
                    if (!legacy) femaleTargets.add(femaleTarget)
                }
            }
            if (legacy && get('F').isNotBlank()) notes.add(get('F'))
        }
        finish()
        return result
    }
}
