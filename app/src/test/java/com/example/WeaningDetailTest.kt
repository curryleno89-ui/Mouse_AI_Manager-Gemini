package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeaningDetailTest {
    private val sizes = listOf(4,3,3,5,4,4,4,6,3)
    private val labels = listOf("B01","B02","B03","C01","C02")
    private val cages = sizes.indices.map { Cage(id = "demo-$it", label = "A0" + (it+1), zone = "模拟区", rackCode = "1") } +
        labels.map { Cage(id = "to-$it",label = it,zone = "模拟区",rackCode = "1") }
    private val litters = sizes.mapIndexed { i, n ->
        Litter(id = "90" + (i+1), cageId = cages[i].id, birthCount = n, birthDate = "2026-11-01")
    }
    private val sheet = WeaningSheet("WS-DEMO-001", "2026-12-01 09:00", sheetRows(litters,cages), emptyMap())
    private val sources = detailSources(sheet,cages,litters,emptyList())
    private fun blank() = ByteArrayOutputStream().also { WeaningWorkbook.write(it,sheet,sources,cages) }.toByteArray()
    private fun change(bytes: ByteArray, replace: (String) -> String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { output ->
            ZipInputStream(bytes.inputStream()).use { zip ->
                while (true) {
                    val name = zip.nextEntry?.name ?: break
                    val data = zip.readBytes()
                    output.putNextEntry(ZipEntry(name))
                    output.write(when {
                        name.endsWith("sheet1.xml") -> replace(String(data,Charsets.UTF_8)).toByteArray()
                        name == "xl/workbook.xml" -> String(data,Charsets.UTF_8).replace("39</definedName>", "40</definedName>").toByteArray()
                        else -> data
                    })
                    output.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }
    private fun String.fill(ref: String, text: String): String {
        val start = indexOf("""<c r="$ref" """)
        require(start >= 0)
        val tag = indexOf("<t></t>",start)
        require(tag in start until indexOf("</c>",start))
        return replaceRange(tag,tag+7,"<t>$text</t>")
    }

    private fun filled(template: ByteArray = blank()) = change(template) { original ->
        // Last group has four physical rows. Simulate an Excel insertion in the
        // middle with no hidden metadata on the new row, plus a quantity edit.
        val i = original.indexOf("""<row r="39" """)
        require(i > 0)
        val extra = """<row r="39" ht="34" customHeight="1"><c r="A39" s="4"/><c r="B39" s="4"/><c r="C39" s="5"/><c r="D39" s="6" t="inlineStr"><is><t>021</t></is></c><c r="E39" s="6"/><c r="F39" s="6"/><c r="G39" s="6"/></row>"""
        var xml = original.take(i) + extra + original.drop(i).replace("39\"", "40\"").replace("E39 G4:", "E40 G4:")
        xml = xml.replace("""r="C37" s="8"><v>3""","""r="C37" s="8"><v>4""")
        val entries = mapOf(
            "D4" to "001", "E4" to "B01", "G4" to "C01", "F5" to "002", "F6" to "003", "D7" to "004", "E7" to "B02",
            "D8" to "005", "E8" to "B01", "D9" to "006", "D10" to "007",
            "F11" to "008", "G11" to "C01", "F12" to "009", "F13" to "010",
            "D14" to "011", "E14" to "B02", "G14" to "C02", "F15" to "012", "D16" to "013",
            "E19" to "B03", "G19" to "C02",
            "D27" to "014", "E27" to "B03", "F29" to "016", "G27" to "C02", "D28" to "015",
            "D31" to "017", "E31" to "B03", "F32" to "018", "G31" to "C02",
            "D37" to "019", "E37" to "B03", "F38" to "020", "F40" to "022", "G37" to "C02"
        )
        entries.forEach { (cell, text) -> xml = xml.fill(cell,text) }
        xml
    }

    private fun read(bytes: ByteArray) = WeaningWorkbook.read(bytes.inputStream(),sheet)
    private fun preview() = reviewDetails(sheet,read(filled()),cages,litters,emptyList())

    @Test fun exportedTemplateIsPrintableAndBlank() {
        val bytes = blank()
        change(bytes) { xml ->
            assertEquals(39, Regex("<row ").findAll(xml).count())
            for (c in "ABC") assertTrue(xml.contains("""<mergeCell ref="${c}4:${c}7"/>"""))
            assertFalse(xml.contains("""<mergeCell ref="F"""))
            assertTrue(xml.contains("""sqref="E4:E39 G4:G39""""))
            assertTrue(xml.contains("<formula1>CageOptions</formula1>"))
            assertTrue(xml.contains("""showErrorMessage="0""""))
            assertEquals(1,Regex("WS-DEMO-001").findAll(xml.substringBefore("</row>")).count())
            assertFalse(xml.contains("""<mergeCell ref="D"""))
            assertTrue(xml.contains("""<brk id="22""""))
            assertTrue(xml.contains("""paperSize="9""""))
            xml
        }
        assertEquals(sizes,read(bytes).map { it.source.pending })
        assertTrue(read(bytes).all { it.blank })
    }

    @Test fun insertedRowAndEditedQuantityDoNotChangeSource() {
        val groups = read(filled())
        assertEquals(sources, groups.map { it.source })
        assertEquals(4, groups.last().reported)
        assertEquals(listOf("019","021"), groups.last().males)
        assertEquals(listOf("020","022"), groups.last().females)
        assertEquals(1, groups.last().difference)
        assertEquals("001",groups.first().males.first())
        assertEquals(3, groups[1].males.size)
        assertEquals(3, groups[2].females.size)
    }

    @Test fun rejectDoubleSexRangeFormulaAndMismatchedSources() {
        val bytes = blank()
        fun reject(block: (String) -> String) = assertTrue(runCatching { read(change(bytes,block)) }.isFailure)
        reject { it.fill("D4","001").fill("F4","002") }
        reject { it.fill("D4","001-003") }
        reject { it.replace("</sheetData>", """<row r="999"><c r="D999" t="inlineStr"><is><t>001</t></is></c></row></sheetData>""") }
        reject { it.replaceFirst("<t></t>", "<f>2+2</f>") }
        reject { it.replaceFirst("L901","L902") }
        reject { it.replaceFirst(sources[0].stamp,sources[1].stamp) }
        reject { it.replaceFirst("WS-DEMO-001","wrong") }
    }

    @Test fun mixedCausesBalanceAndRequireExplicitConfirmation() {
        val rows = preview()
        assertTrue(rows.take(3).none { it.needsReview })
        assertTrue(rows[4].needsReview)
        assertTrue(rows[5].group.blank)
        assertTrue(rows[4].group.blank)
        fun reject(i: Int, split: Distribution, confirmed: Boolean = true) =
            assertTrue(runCatching { DetailDecision(rows[i],split,confirmed).check(cages) }.isFailure)
        reject(3,Distribution(later=2),false)
        reject(4,Distribution(deaths=4))
        reject(5,Distribution())
        reject(6,Distribution(correction= -1))
        reject(7,Distribution(deaths=2,unknown=3))
        reject(8,Distribution(correction=1,explanation="原登记少记"),false)
        DetailDecision(rows[4],Distribution(deaths=4,wholeDeath=true),true).check(cages)
        DetailDecision(rows[7],Distribution(deaths=1,correction= -1,later=1,unknown=1,explanation="多记"),true).check(cages)
        DetailDecision(rows[7],Distribution(other=4,explanation="另行复查"),true).check(cages)
        DetailDecision(rows[8],Distribution(correction=1,explanation="原登记少记"),true).check(cages)
    }

    @Test fun changedQuantityAloneDoesNotCorrectCountsOrAuthorizeDeaths() {
        val groups = read(change(blank()) { it.replaceFirst("""r="C4" s="8"><v>4""","""r="C4" s="8"><v>0""") })
        val row = reviewDetails(sheet,groups,cages,litters,emptyList()).first()
        assertEquals(4,row.group.source.pending)
        assertEquals(0,row.group.reported)
        assertTrue(row.group.blank)
        assertTrue(row.needsReview)
        assertNotNull(Distribution().problem(row))
        assertNotNull(Distribution(deaths=4).problem(row))
        val changed = litters.toMutableList().apply { this[0] = first().copy(deadCount=1) }
        val rechecked = reviewDetails(sheet,groups,cages,changed,emptyList())
        assertTrue(rechecked.first().blocked.isNotBlank())
        assertTrue(rechecked[1].blocked.isEmpty())
    }

    @Test fun reorderedSourcesAndRepeatedNumbersRequireDisambiguation() {
        val groups = read(filled()).reversed()
        val first = groups.first().copy(males=listOf("001","01"))
        val row = reviewDetails(sheet,listOf(first),cages,litters,emptyList()).single()
        assertEquals(8,row.index)
        assertTrue(row.repeated)
        assertNotNull(Distribution(correction=1,explanation="少记").problem(row))
        assertNull(Distribution(correction=1,explanation="少记",separateIds=true).problem(row))
    }

    @Test fun plansCarryPerSexWithinLitterAndAllowSeveralDestinations() {
        val rows = preview()
        assertEquals(listOf("B01","B02","C01","C01"),rows[0].routes.map { it.cage?.label })
        assertEquals(listOf("B01","B01","B01"),rows[1].routes.map { it.cage?.label })
        assertTrue(rows[4].routes.isEmpty())
        val groups = read(change(blank()) {
            it.fill("E4","B01").fill("D5","01").fill("F6","02").fill("D7","03").fill("D8","04")
        })
        val parsed = reviewDetails(sheet,groups,cages,litters,emptyList())
        assertEquals(listOf("B01","B01",null),parsed[0].routes.map { it.cage?.label })
        assertNull(parsed[1].routes.single().cage)
        assertTrue(transferPlan(listOf(DetailDecision(parsed[1])),emptyList()).issues.isNotEmpty())
    }

    @Test fun ambiguousCagesReplacementAndForeignZonesCannotBeSilentlyMatched() {
        val cage = cages.first { it.label == "B01" }
        val another = cage.copy(id="other", rackCode="2")
        val outside = cage.copy(id="outside", zone="外区")
        val list = cages + another + outside
        assertEquals(3,cageOptions(list).filter { it.cage.label == "B01" }.map { it.text }.distinct().size)
        fun resolve(text:String) = resolveRoutes(DetailGroup(sources.first(),4,males=listOf("001"),
            maleTargets=listOf(WorkbookTarget(text))),cages.first(),TargetIndex(list)).single().cage
        assertNull(resolve("B01"))
        val file = ByteArrayOutputStream()
        WeaningWorkbook.write(file,sheet,sources,list)
        val manual = read(change(file.toByteArray()) { it.fill("E4","B01").fill("D4","01") })
        // The ambiguous short label stays unsafe even if one cage is removed after export.
        assertNull(reviewDetails(sheet,manual,cages,litters,emptyList()).first().routes.first().cage)
        assertEquals(another,resolve(CageIdentity.qualified(another)))
        assertEquals(another,resolve("@other"))
        assertNull(resolve("@outside"))
        assertNull(resolve("not-a-cage"))
        val changed = cages - cage + cage.copy(id="replacement")
        assertNull(reviewDetails(sheet,read(filled()),changed,litters,emptyList()).first().routes.first().cage)
    }

    @Test fun validatesAggregateCapacityAndSexIncludingResidents() {
        val normal = preview().take(3).map { DetailDecision(it) }
        val plan = transferPlan(normal,emptyList())
        assertTrue(plan.issues.isEmpty())
        assertEquals(4,plan.loads.single { it.cage.label=="B01" }.arrivals.size)
        val male = cages.first { it.label=="B01" }
        val resident = Mouse(cageId=male.id, gender=MouseGender.F)
        assertEquals(2,transferPlan(normal,listOf(resident)).issues.size)
        assertTrue(transferPlan(normal,listOf(resident.copy(status=MouseStatus.DEAD))).issues.isEmpty())
        assertTrue(transferPlan(normal,List(2) { resident.copy(gender=MouseGender.M) }).issues.isNotEmpty())
        val mixed = normal[0].copy(destinations=List(4) { male })
        assertTrue(transferPlan(listOf(mixed),emptyList()).issues.isNotEmpty())
        val forbidden = normal[1].copy(destinations=List(3) { male.copy(type=CageType.ISOLATION) })
        assertTrue(transferPlan(listOf(forbidden),emptyList()).issues.isNotEmpty())
    }

    @Test fun quickDecisionsAreOrderedReversibleAndOnlySelectedRowsReachCommit() {
        var flow = ReviewFlow(preview())
        assertEquals(listOf(3,4,5,6,7,8),flow.exceptions.map { it.index })
        flow = flow.choose(QuickAction.DEATH)
        assertEquals(2,flow.answers[3]!!.distribution.deaths)
        flow = flow.back().choose(QuickAction.LATER)
        assertEquals(2,flow.answers[3]!!.distribution.later)
        assertEquals(0,flow.answers[3]!!.distribution.deaths)
        flow = flow.choose(QuickAction.DEATH).choose(QuickAction.KEEP)
        assertTrue(flow.answers[4]!!.distribution.wholeDeath)
        assertTrue(5 in flow.kept)
        flow = flow.choose(QuickAction.CORRECT).choose(QuickAction.SKIP).choose(QuickAction.CORRECT)
        assertNull(flow.current)
        assertEquals(-1,flow.answers[6]!!.distribution.correction)
        assertEquals(1,flow.answers[8]!!.distribution.correction)
        assertEquals(7,flow.selected.size)
        val revised = flow.back().back().back().choose(QuickAction.LATER)
        assertNull(revised.current)
        assertEquals(1,revised.answers[6]!!.distribution.later)
        assertNull(revised.answers[7])
        assertEquals(1,revised.answers[8]!!.distribution.correction)
        assertTrue(transferPlan(flow.selected,emptyList()).issues.isEmpty())
        for (count in listOf(0,1,3,5)) {
            val slots = List(20) { i -> Cage(id="slot$i",label="X$i",rackCode="1") }
            val lots = List(20) { i -> Litter("60$i",slots[i].id, birthCount=2) }
            val record = WeaningSheet("WS-20","",sheetRows(lots,slots),emptyMap())
            val batch = detailSources(record,slots,lots,emptyList()).mapIndexed { i, source ->
                val numbers = if (i < count) listOf("01") else listOf("01","02")
                DetailGroup(source,2,males=numbers,maleTargets=numbers.map { WorkbookTarget("X$i") })
            }
            var queue = ReviewFlow(reviewDetails(record,batch,slots,lots,emptyList()))
            var clicks = 1
            while (queue.current != null) { queue = queue.choose(QuickAction.LATER); clicks++ }
            assertEquals(count+1,clicks)
            assertEquals(20,queue.selected.size)
            assertTrue(transferPlan(queue.selected, emptyList()).issues.isEmpty())
            queue.selected.forEach { it.check(slots) }
        }
    }

    @Test fun oldSixColumnsStillReadTextNumbersAndNotes() {
        val src = sources.first()
        val data = change(blank()) {
            val cells = mapOf("G1" to sheet.id, "A3" to "窝号", "B3" to "原笼", "C3" to "数量",
                "D3" to "公编号", "E3" to "母编号", "F3" to "异常记录", "A4" to "L901",
                "B4" to sheet.rows.first().position, "C4" to "4", "E4" to "001", "F4" to "待核实",
                "G4" to src.key, "H4" to "4", "I4" to src.stamp, "J4" to sheet.id)
            "<worksheet><sheetData>" + cells.entries.joinToString("") { (ref,value) ->
                """<c r="$ref" t="inlineStr"><is><t>$value</t></is></c>"""
            } + "</sheetData></worksheet>"
        }
        assertEquals(DetailGroup(src,4,females=listOf("001"),note="待核实"),read(data).single())
    }

    @Test fun oldRangeTemplateStillMatchesByBatchAndLitter() {
        val data = change(blank()) {
            val row = listOf("L901",sheet.rows.first().position,"B01;B02","001-002;003","C01","004")
            val titles = listOf("窝号","原笼","公分笼暂存笼位","公编号范围","母分笼暂存笼位","母编号范围")
            fun line(n: Int, values: List<String>) = values.mapIndexed { i, value ->
                """<c r="${'A'+i}$n" t="inlineStr"><is><t>$value</t></is></c>"""
            }.joinToString("")
            """<worksheet><sheetData><c r="B1" t="inlineStr"><is><t>${sheet.id}</t></is></c>""" +
                line(3,titles) + line(4,row) + "</sheetData></worksheet>"
        }
        val groups = WeaningWorkbook.read(data.inputStream(),sheet,sources)
        val review = reviewDetails(sheet,groups,cages,litters,emptyList()).single()
        assertEquals(listOf("001","002","003"),review.group.males)
        assertEquals(listOf("B01","B01","B02","C01"),review.routes.map { it.cage?.label })
        assertTrue(review.needsReview)
        assertTrue(runCatching { WeaningWorkbook.read(data.inputStream(),sheet.copy(id="other"),sources) }.isFailure)
    }

    @Test fun createPrintableExamplesAndPreviewFromRealParser() {
        val rows = preview()
        assertEquals(22, rows.sumOf { it.group.total })
        assertEquals(36, rows.sumOf { it.group.source.pending })
        val dir = File("build/weaning-samples").apply { mkdirs() }
        File(dir,"blank.xlsx").writeBytes(blank())
        File(dir,"filled.xlsx").writeBytes(filled())
        File(dir,"preview.tsv").writeText(rows.joinToString("\n") { r ->
            val g = r.group
            listOf(litterLabel(g.source.key),r.row.position,g.source.pending,g.reported,g.males.size,g.females.size,
                g.total,g.difference,g.note,when { g.blank -> "整窝无编号"; r.needsReview -> "待核实"; else -> "正常" }).joinToString("\t")
        })
    }

    @Test fun transactionPersistsOutcomesAndReplaySkipsOnlyCompletedGroups() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = File(context.filesDir,"detail-" + UUID.randomUUID()).apply { mkdirs() }
        val db = Room.databaseBuilder(context,MouseLabDatabase::class.java,File(dir,"test.db").absolutePath)
            .addMigrations(*MouseLabDatabase.ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            val dao = db.colonyDao()
            val repo = ColonyRepository(dao,db.genotypingDao(),db,ColonyBackupStore(db,dir))
            repo.ensureSeeded(demoOnFirstRun = false)
            val zone = dao.getSettings()!!.defaultZone
            val cage = repo.createCage(Cage(id="TX1",zone=zone,rackCode="1"))
            val targets = labels.map { repo.createCage(Cage(id=it,zone=zone,rackCode="1")) }
            val available = targets + cage
            val strain = Strains.defaults.first()
            val mother = repo.saveMouse(Mouse(toeId="dam",strain=strain.name,strainId=strain.id,cageId=cage.id),true)
            val father = repo.saveMouse(Mouse(toeId="sire",strain="demo",cageId=cage.id),true)
            val batch = litters.mapIndexed { i, l ->
                l.copy(id="99$i",cageId=cage.id,damId=mother.id,sireId=father.id).also { repo.upsertLitter(it) }
            }
            val id = repo.saveWeaningSheet(sheetRows(batch,listOf(cage)))
            suspend fun reload() = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).single { it.id == id }
            suspend fun pups() = dao.getMice().map { it.toDomain() }
            suspend fun current() = dao.getLitters().map { it.toDomain() }
            val template = detailSources(reload(),listOf(cage),current(),pups())
            val exported = ByteArrayOutputStream()
            WeaningWorkbook.write(exported,reload(),template,available)
            val groups = WeaningWorkbook.read(filled(exported.toByteArray()).inputStream(),reload())
            suspend fun reviews() = reviewDetails(reload(),groups,available,current(),pups())
            val rows = reviews()
            val normal = rows.take(3).map { DetailDecision(it) }
            val bad = DetailDecision(rows[4],Distribution(deaths=4),true)
            val before = pups()
            assertTrue(runCatching { repo.applyDetails(normal + bad) }.isFailure)
            assertEquals(before,pups())
            val full = repo.saveMouse(Mouse(toeId="extra",gender=MouseGender.F,cageId=targets[3].id),true)
            assertTrue(runCatching { repo.applyDetails(normal) }.isFailure)
            assertEquals(before.size+1,pups().size)
            repo.deleteMicePermanently(listOf(full.id))
            assertEquals(10,repo.applyDetails(normal).size)
            assertTrue(reviews().take(3).all { it.blocked.isNotBlank() })
            assertTrue(reviews().drop(3).all { it.blocked.isBlank() })
            val rest = listOf(
                DetailDecision(rows[3],Distribution(later=2),true),
                DetailDecision(rows[4],Distribution(deaths=4,wholeDeath=true),true),
                DetailDecision(rows[6],Distribution(correction= -1,explanation="多记"),true),
                DetailDecision(rows[7],Distribution(deaths=1,correction= -1,later=1,unknown=1,explanation="多记"),true),
                DetailDecision(rows[8],Distribution(correction=1,explanation="少记"),true)
            )
            // Force a late write failure after earlier cards and death changes in the same transaction.
            val sqlite = db.openHelper.writableDatabase
            val originalLogs = dao.getAuditLogs().map { it.id }.toSet()
            val originalSeq = dao.getSettings()!!.nextMouseSeq
            val originalLitters = current()
            val originalCards = pups()
            sqlite.execSQL("""CREATE TRIGGER reject_final BEFORE INSERT ON mice WHEN NEW.toeId='022'
                BEGIN SELECT RAISE(ABORT, 'simulated late failure'); END""")
            try {
                assertTrue(runCatching { repo.applyDetails(rest) }.isFailure)
                assertEquals(originalLogs,dao.getAuditLogs().map { it.id }.toSet())
                assertEquals(originalSeq,dao.getSettings()!!.nextMouseSeq)
                assertEquals(originalLitters,current())
                assertEquals(originalCards,pups())
            } finally { sqlite.execSQL("DROP TRIGGER reject_final") }
            assertEquals(12,repo.applyDetails(rest).size)
            val after = current().associateBy { it.id }
            assertEquals(LitterStatus.TERMINATED,after.getValue("994").status)
            assertEquals(4,after.getValue("995").count)
            assertEquals(0,after.getValue("996").deadCount)
            assertEquals(3,after.getValue("996").birthCount)
            assertEquals(1,after.getValue("997").deadCount)
            assertEquals(4,after.getValue("998").birthCount)
            assertEquals(mother.id,after.getValue("998").damId)
            assertEquals(father.id,after.getValue("998").sireId)
            val ids = reload().mice
            assertEquals(22,ids.size)
            assertTrue(pups().filter { it.id in ids }.all { it.strain == strain.name && it.strainId == strain.id && it.cageId in targets.map { c -> c.id } })
            assertEquals(targets[0].id,pups().single { it.id in ids && it.toeId == "001" }.cageId)
            assertEquals(targets[1].id,pups().single { it.id in ids && it.toeId == "004" }.cageId)
            assertEquals(5,pups().count { it.cageId == targets[3].id })
            assertTrue(pups().any { it.toeId == "001" && it.litterId == "990" && it.gender == MouseGender.M })
            assertTrue(runCatching { repo.applyDetails(rest) }.isFailure)
            assertTrue(reviews()[4].blocked.isNotBlank())
            assertEquals(1,dao.getAuditLogs().count { "确认整窝死亡" in it.details })
            val next = detailSources(reload(),listOf(cage),current(),pups())
            assertEquals(listOf(2,4,2),next.map { it.pending })
            val finish = DetailGroup(next.first(),2,males=listOf("050","051"),maleTargets=List(2) { WorkbookTarget("B02") })
            val more = reviewDetails(reload(),listOf(finish),available,current(),pups()).single()
            assertEquals(2,repo.applyDetails(listOf(DetailDecision(more))).size)
            assertEquals(24,reload().mice.size)
            assertEquals(4,dao.getLitterById("994")!!.deadCount)
        } finally { db.close(); dir.deleteRecursively() }
    }
}
