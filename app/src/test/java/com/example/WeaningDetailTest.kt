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
    private val cages = sizes.indices.map { Cage(id = "demo-$it", label = "A" + (it+1), zone = "模拟区", rackCode = "1") }
    private val litters = sizes.mapIndexed { i, n ->
        Litter(id = "90" + (i+1), cageId = cages[i].id, birthCount = n, birthDate = "2026-11-01")
    }
    private val sheet = WeaningSheet("WS-DEMO-001", "2026-12-01 09:00", sheetRows(litters,cages), emptyMap())
    private val sources = detailSources(sheet,cages,litters,emptyList())
    private fun blank() = ByteArrayOutputStream().also { WeaningWorkbook.write(it,sheet,sources) }.toByteArray()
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

    private fun filled() = change(blank()) { original ->
        // Last group has four physical rows. Simulate an Excel insertion in the
        // middle with no hidden metadata on the new row, plus a quantity edit.
        val i = original.indexOf("""<row r="39" """)
        require(i > 0)
        val extra = """<row r="39" ht="32" customHeight="1"><c r="D39" s="6" t="inlineStr"><is><t>021</t></is></c><c r="E39" s="6" t="inlineStr"><is><t></t></is></c></row>"""
        var xml = original.take(i) + extra + original.drop(i).replace("39\"", "40\"")
        xml = xml.replace("""r="C37" s="8"><v>3""","""r="C37" s="8"><v>4""")
        val entries = mapOf(
            "D4" to "001", "E5" to "002", "E6" to "003", "D7" to "004",
            "D8" to "005", "D9" to "006", "D10" to "007",
            "E11" to "008", "E12" to "009", "E13" to "010",
            "D14" to "011", "E15" to "012", "D16" to "013", "F14" to "2 只暂未离乳",
            "F19" to "整窝死亡，待核实",
            "D27" to "014", "D28" to "015", "E29" to "016", "F27" to "原登记多记 1 只",
            "D31" to "017", "E32" to "018", "F31" to "死亡 1，多记 1，另 2 只未处理",
            "D37" to "019", "E38" to "020", "E40" to "022", "F37" to "原登记少记 1 只"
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
            assertTrue(xml.contains("""<mergeCell ref="F4:F7"/>"""))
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
        reject { it.fill("D4","001").fill("E4","002") }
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
                g.total,g.difference,g.note,when { g.blank -> "默认跳过"; r.needsReview -> "待核实"; else -> "正常" }).joinToString("\t")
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
            repo.ensureSeeded()
            val zone = dao.getSettings()!!.defaultZone
            val cage = repo.createCage(Cage(id="TX1",zone=zone,rackCode="1"))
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
            val groups = read(filled()).mapIndexed { i,g -> g.copy(source=template[i]) }
            suspend fun reviews() = reviewDetails(reload(),groups,listOf(cage),current(),pups())
            val rows = reviews()
            val normal = rows.take(3).map { DetailDecision(it) }
            val bad = DetailDecision(rows[4],Distribution(deaths=4),true)
            val before = pups()
            assertTrue(runCatching { repo.applyDetails(normal + bad) }.isFailure)
            assertEquals(before,pups())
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
            assertTrue(pups().filter { it.id in ids }.all { it.strain == strain.name && it.strainId == strain.id && it.cageId == cage.id })
            assertTrue(pups().any { it.toeId == "001" && it.litterId == "990" && it.gender == MouseGender.M })
            assertTrue(runCatching { repo.applyDetails(rest) }.isFailure)
            assertTrue(reviews()[4].blocked.isNotBlank())
            assertEquals(1,dao.getAuditLogs().count { "确认整窝死亡" in it.details })
            val next = detailSources(reload(),listOf(cage),current(),pups())
            assertEquals(listOf(2,4,2),next.map { it.pending })
            val finish = DetailGroup(next.first(),2,males=listOf("050","051"))
            val more = reviewDetails(reload(),listOf(finish),listOf(cage),current(),pups()).single()
            assertEquals(2,repo.applyDetails(listOf(DetailDecision(more))).size)
            assertEquals(24,reload().mice.size)
            assertEquals(4,dao.getLitterById("994")!!.deadCount)
        } finally { db.close(); dir.deleteRecursively() }
    }
}
