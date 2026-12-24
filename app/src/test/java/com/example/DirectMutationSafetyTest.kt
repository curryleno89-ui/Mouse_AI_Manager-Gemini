package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.screens.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DirectMutationSafetyTest {
    private lateinit var root: File
    private lateinit var db: MouseLabDatabase
    private lateinit var repo: ColonyRepository

    @Before fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        root = File(context.filesDir, "direct_test_${UUID.randomUUID()}").apply { mkdirs() }
        db = Room.databaseBuilder(context, MouseLabDatabase::class.java, File(root, "test.db").absolutePath)
            .addMigrations(*MouseLabDatabase.ALL_MIGRATIONS).allowMainThreadQueries().build()
        repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, ColonyBackupStore(db, root))
        runBlocking { repo.ensureSeeded() }
    }

    @After fun cleanup() {
        db.close()
        root.deleteRecursively()
    }

    @Test fun deletedInternalIdCannotBeReimported() = runBlocking {
        val mouse = repo.saveMouse(Mouse(toeId = "direct-delete", cageId = "A1"), true)
        repo.deleteMicePermanently(listOf(mouse.id))
        val before = db.colonyDao().getMice()
        val settings = db.colonyDao().getSettings()
        assertTrue(runCatching {
            repo.batchImportMice(listOf(ImportRowLike(mouseId = mouse.id, toeId = "direct-delete", cageId = "A1")))
        }.isFailure)
        assertEquals(before, db.colonyDao().getMice())
        assertEquals(settings, db.colonyDao().getSettings())
        repo.batchImportMice(List(2) { ImportRowLike(toeId = "direct-duplicate", cageId = "A1") })
        val matches = repo.searchMiceByToeId("direct-duplicate")
        assertEquals(2, matches.size)
        assertEquals(2, matches.map { it.id }.distinct().size)
    }

    @Test fun batchSqlFailureRollsBackMiceCagesAndCounter() = runBlocking {
        val dao = db.colonyDao()
        val before = dao.getMice()
        val cages = dao.getCages()
        val settings = dao.getSettings()
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_import BEFORE INSERT ON mice WHEN NEW.toeId = 'fail-import' BEGIN SELECT RAISE(ABORT, 'test failure'); END")
        assertTrue(runCatching {
            repo.batchImportMice(listOf(ImportRowLike(toeId = "first-import", cageId = "ZZ1"), ImportRowLike(toeId = "fail-import", cageId = "ZZ2")))
        }.isFailure)
        assertEquals(before, dao.getMice())
        assertEquals(cages, dao.getCages())
        assertEquals(settings, dao.getSettings())
        assertTrue(File(root, "backup_snapshots").listFiles()?.isNotEmpty() == true)
    }

    @Test fun wholeCageMovesKeepLittersWithMice() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        repo.upsertCage(Cage(id = "ZZ1", zone = zone, rackCode = "1"))
        repo.upsertCage(Cage(id = "ZZ2", zone = zone, rackCode = "1"))
        repo.upsertLitter(Litter(id = "L9871", cageId = "ZZ1", birthCount = 2, zone = zone))
        repo.upsertLitter(Litter(id = "L9872", cageId = "ZZ2", birthCount = 3, zone = zone))
        val mouse = repo.saveMouse(Mouse(toeId = "moving-mouse", cageId = "ZZ1", litterId = "L9871"), true)
        repo.swapOrMoveCage("ZZ1", "ZZ2", zone, "1")
        assertEquals("ZZ1", dao.getMouseById(mouse.id)?.cageId)
        assertEquals("ZZ1", dao.getLitters().single { it.id == "9871" }.cageId)
        assertEquals("ZZ2", dao.getLitters().single { it.id == "9872" }.cageId)
        assertEquals("ZZ2", dao.getCageById("ZZ1")?.label)
        assertEquals("ZZ1", dao.getCageById("ZZ2")?.label)
        repo.swapOrMoveCage("ZZ1", "ZZ3", zone, "1")
        assertEquals("ZZ1", dao.getMouseById(mouse.id)?.cageId)
        assertEquals("ZZ1", dao.getLitters().single { it.id == "9871" }.cageId)
        assertEquals("ZZ3", dao.getCageById("ZZ1")?.label)
        assertNotNull(dao.getCageById("ZZ2"))
    }

    @Test fun cannotRemoveOccupiedCageOrReferencedGeneAndSample() = runBlocking {
        val mouse = repo.saveMouse(Mouse(toeId = "linked-mouse", cageId = "A1"), true)
        val g = requireNotNull(repo.genotyping)
        val (batch, samples) = g.createBatchWithSamples(name = "direct gene test", selectedMouseIds = listOf(mouse.id), selectedGeneIds = listOf("gene_erbb4_flox"))
        g.createPcrTask(batch.id, "PCR", "gene_erbb4_flox", samples.map { it.id }, 25)
        assertTrue(runCatching { g.removeSampleFromBatch(batch.id, samples.single().id) }.isFailure)
        assertTrue(runCatching { g.deleteGene("gene_erbb4_flox") }.isFailure)
        assertTrue(runCatching { repo.deleteMicePermanently(listOf(mouse.id)) }.isFailure)
        assertTrue(runCatching { repo.deleteCage("A1") }.isFailure)
        assertNotNull(db.colonyDao().getMouseById(mouse.id))
        assertNotNull(db.genotypingDao().getSampleById(samples.single().id))
    }

    @Test fun archivedWeeklySheetCannotBeReconfirmedOrOverwritten() = runBlocking {
        val sheet = CageChangeSheet(id = "direct-sheet", records = listOf(CageChangeRecord(cageId = "A1")))
        repo.saveCageChangeSheetDraft(sheet)
        repo.confirmCageChangeSheet(sheet)
        assertTrue(runCatching { repo.confirmCageChangeSheet(sheet) }.isFailure)
        assertTrue(runCatching { repo.saveCageChangeSheetDraft(sheet) }.isFailure)
        assertEquals("confirmed", db.colonyDao().getCageChangeSheets().single { it.id == sheet.id }.status)
    }

    @Test fun snapshotFailureBlocksDirectWrite() = runBlocking {
        val before = db.colonyDao().getMice()
        File(root, "backup_snapshots").writeText("not a directory")
        assertTrue(runCatching {
            repo.batchImportMice(listOf(ImportRowLike(toeId = "blocked", cageId = "A1")))
        }.isFailure)
        assertEquals(before, db.colonyDao().getMice())
    }

    @Test fun cageCreationAndCrossRackCollisionNeverOverwrite() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        val a = repo.createCage(Cage(id = "ZZ1", zone = zone, rackCode = "1"))
        val b = repo.createCage(Cage(id = "ZZ1", zone = zone, rackCode = "2"))
        assertNotEquals(a.id, b.id)
        assertEquals(a.label, b.label)
        val before = dao.getCages()
        assertTrue(runCatching { repo.createCage(Cage(id = "zz1", zone = zone, rackCode = "2")) }.isFailure)
        assertTrue(runCatching { repo.createCage(Cage(id = "1ZZ01", zone = zone, rackCode = "1")) }.isFailure)
        assertTrue(runCatching { repo.moveCageToRack(a.id, zone, "2") }.isFailure)
        assertTrue(runCatching { repo.swapOrMoveCage(b.id, CageIdentity.explicit(a.id), zone, "2") }.isFailure)
        assertEquals(before, dao.getCages())
        val mouse = repo.saveMouse(Mouse(toeId = "same-slot-a", cageId = CageIdentity.explicit(a.id)), true)
        val other = repo.saveMouse(Mouse(toeId = "same-slot-b", cageId = CageIdentity.explicit(b.id)), true)
        assertEquals(a.id, mouse.cageId)
        assertEquals(b.id, other.cageId)
        val beforeMice = dao.getMice()
        assertTrue(runCatching { repo.batchUpdateMice(listOf(mouse.id), targetCage = "ZZ1") }.isFailure)
        assertEquals(beforeMice, dao.getMice())
        repo.upsertCage(a.copy(label = "ZZ4"))
        assertEquals("ZZ4", dao.getCageById(a.id)?.label)
        assertEquals(a.id, dao.getMouseById(mouse.id)?.cageId)
        assertEquals(b.id, dao.getMouseById(other.id)?.cageId)
    }

    @Test fun legacyIdCannotOverrideAmbiguousDisplayLabel() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        repo.upsertCage(Cage(id = "ZZ8", zone = zone, rackCode = "1"))
        val b = repo.createCage(Cage(id = "ZZ8", zone = zone, rackCode = "2"))
        assertTrue(runCatching { repo.saveMouse(Mouse(toeId = "ambiguous", cageId = "ZZ8"), true) }.isFailure)
        val aMouse = repo.saveMouse(Mouse(toeId = "explicit-a", cageId = "@ZZ8"), true)
        val bMouse = repo.saveMouse(Mouse(toeId = "explicit-b", cageId = CageIdentity.explicit(b.id)), true)
        assertEquals("ZZ8", dao.getMouseById(aMouse.id)?.cageId)
        assertEquals(b.id, dao.getMouseById(bMouse.id)?.cageId)
    }

    @Test fun renamedLegacyCageRequiresExplicitKeyAndCsvPreservesBothIdentities() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        repo.upsertCage(Cage(id = "ZZ7", zone = zone, rackCode = "1"))
        repo.upsertCage(Cage(id = "ZZ7", label = "ZZ9", zone = zone, rackCode = "1"))
        assertTrue(runCatching { repo.saveMouse(Mouse(toeId = "old-label", cageId = "ZZ7"), true) }.isFailure)
        val mouse = repo.saveMouse(Mouse(toeId = "current-label", cageId = "ZZ9"), true)
        assertEquals("ZZ7", mouse.cageId)
        val csv = DataCenterExporter.buildFlatCsv(listOf(mouse), dao.getCages().map { it.toDomain() })
        val parsed = ImportValidator.parseCsvOrJsonImportRows(csv).single()
        assertEquals("@ZZ7", parsed.cageId)
        assertTrue(csv.contains("ZZ9"))
        assertEquals(mouse.id, parsed.mouseId)
    }

    @Test fun newLitterCannotOverwriteExisting() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        repo.createLitter(Litter(id = "9999", cageId = "A1", birthCount = 6, zone = zone))
        val before = dao.getLitters()
        assertTrue(runCatching {
            repo.createLitter(Litter(id = "L9999", cageId = "A1", birthCount = 7, zone = zone))
        }.isFailure)
        assertEquals(before, dao.getLitters())
    }
    @Test fun boardSelectionKeepsDuplicateToeIdsIndependentAndTogglesGroups() = runBlocking {
        val m1 = repo.saveMouse(Mouse(toeId = "board-duplicate", cageId = "A1"), true)
        val m2 = repo.saveMouse(Mouse(toeId = "board-duplicate", cageId = "A2"), true)
        val a = BoardMouseSelection.toggle(emptyList(), m1.id)
        val both = BoardMouseSelection.toggleGroup(a, listOf(m1.id, m2.id))
        assertEquals(listOf(m1.id, m2.id), both)
        assertEquals(listOf(m2.id), BoardMouseSelection.toggle(both, m1.id))
        assertTrue(BoardMouseSelection.toggleGroup(both, listOf(m1.id, m2.id)).isEmpty())
        assertEquals(listOf(m1.id), BoardMouseSelection.activeIds(both + "missing", listOf(m1, m2.copy(status = MouseStatus.DEAD))))
    }

    @Test fun classificationFiltersKeepRealGenotypesAndUnknownValuesSeparate() {
        val m = Mouse(toeId = "009", genotype = "位点甲 A；位点乙 未测", lifeStage = "育成期",
            breedingRole = "候选种鼠", plannedExperiment = "项目一", purpose = "留种")
        val filters = mapOf(MouseField.STAGE to "育成期", MouseField.BREEDING to "候选种鼠",
            MouseField.GENOTYPE to "位点乙 未测", MouseField.EXPERIMENT to "项目一")
        assertTrue(m.matchesCategories(filters))
        assertTrue(m.matchesCategories(mapOf(MouseField.GENOTYPE to m.genotype)))
        assertFalse(m.matchesCategories(filters + (MouseField.GENOTYPE to "位点乙 阴性")))
        assertFalse(m.copy(plannedExperiment = "项目二").matchesCategories(filters))
        assertTrue(Mouse(status = MouseStatus.BREEDING).matchesCategories(mapOf(MouseField.BREEDING to "")))
        assertFalse(Mouse().matchesCategories(mapOf(MouseField.GENOTYPE to "阴性")))
    }

    @Test fun boardClassificationIsExplicitAtomicAndCannotWriteGenotype(): Unit = runBlocking {
        val dao = db.colonyDao()
        val a = repo.saveMouse(Mouse(toeId = "0007", genotype = "待鉴定", cageId = "E1", lifeStage = "成年期"), true)
        val b = repo.saveMouse(Mouse(toeId = "0007", cageId = "1A1"), true)
        val cages = repo.getAssistantCages().filter { it.id in listOf(a.cageId, b.cageId) }
        val edit = BoardBatchEdit(listOf(a), cages.filter { it.id == a.cageId }, BoardBatchKind.CLASSIFY,
            value = "候选种鼠", field = MouseField.BREEDING)
        assertTrue(runCatching { repo.applyBoardBatch(edit.copy(field = MouseField.GENOTYPE)) }.isFailure)
        assertTrue(runCatching { repo.applyBoardBatch(edit.copy(value = "")) }.isFailure)
        repo.applyBoardBatch(edit)
        val updated = requireNotNull(dao.getMouseById(a.id))
        assertEquals(MouseEntity.fromDomain(a).copy(breedingRole = "候选种鼠", updatedAt = updated.updatedAt), updated)
        assertEquals(MouseEntity.fromDomain(b), dao.getMouseById(b.id))
        val both = edit.copy(mice = listOf(updated.toDomain(), b), sourceCages = cages,
            field = MouseField.EXPERIMENT, value = "观察项目")
        repo.updateMouseFields(b.id, purpose = "备用")
        assertTrue(runCatching { repo.applyBoardBatch(both) }.isFailure)
        assertEquals(updated, dao.getMouseById(a.id))
        repo.applyBoardBatch(edit.copy(mice = listOf(updated.toDomain()), value = "", clearField = true))
        assertEquals("", dao.getMouseById(a.id)?.breedingRole)
        assertTrue(dao.getAuditLogs().any { it.details.contains("繁殖分类") })
    }

    @Test fun classificationImportAndMovePreserveIndependentFields(): Unit = runBlocking {
        val row = ImportRowLike(toeId = "tag-007", cageId = "E1", purpose = "留种", lifeStage = "育成期",
            breedingRole = "候选种鼠", plannedExperiment = "项目 A")
        repo.batchImportMice(listOf(row))
        val m = db.colonyDao().getMice().single { it.toeId == row.toeId }
        repo.updateMouseFields(m.id, cageId = "1A1", lifeStage = "成年期")
        val moved = requireNotNull(db.colonyDao().getMouseById(m.id))
        assertEquals(listOf("1A1", "留种", "成年期", "候选种鼠", "项目 A"),
            listOf(moved.cageId, moved.purpose, moved.lifeStage, moved.breedingRole, moved.plannedExperiment))
        repo.batchImportMice(listOf(ImportRowLike(mouseId = m.id, toeId = m.toeId, cageId = "1A1")), overwrite = true)
        assertEquals("项目 A", db.colonyDao().getMouseById(m.id)?.plannedExperiment)
    }

    @Test fun boardBatchMovesOnlyExplicitIdsAndRejectsStalePreview() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        val a = repo.createCage(Cage(id = "BQ1", zone = zone, rackCode = "1"))
        val b = repo.createCage(Cage(id = "BQ1", zone = zone, rackCode = "2"))
        val m1 = repo.saveMouse(Mouse(toeId = "board-same", cageId = CageIdentity.explicit(a.id)), true)
        val m2 = repo.saveMouse(Mouse(toeId = "board-same", cageId = CageIdentity.explicit(a.id)), true)
        val edit = BoardBatchEdit(listOf(m1), listOf(a), BoardBatchKind.MOVE, b)
        repo.applyBoardBatch(edit)
        assertEquals(b.id, dao.getMouseById(m1.id)!!.cageId)
        assertEquals(a.id, dao.getMouseById(m2.id)!!.cageId)
        val before = dao.getMice()
        val audits = dao.getAuditLogs()
        assertTrue(runCatching { repo.applyBoardBatch(edit) }.isFailure)
        assertEquals(before, dao.getMice())
        assertEquals(audits, dao.getAuditLogs())
    }

    @Test fun boardBatchRejectsRenamedTargetAndNoPartialWrites() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        val a = repo.createCage(Cage(id = "BR1", zone = zone, rackCode = "1"))
        val b = repo.createCage(Cage(id = "BR2", zone = zone, rackCode = "1"))
        val m1 = repo.saveMouse(Mouse(toeId = "board-a", cageId = CageIdentity.explicit(a.id)), true)
        val m2 = repo.saveMouse(Mouse(toeId = "board-b", cageId = CageIdentity.explicit(a.id)), true)
        repo.upsertCage(b.copy(label = "BR3"))
        val before = dao.getMice()
        assertTrue(runCatching { repo.applyBoardBatch(BoardBatchEdit(listOf(m1, m2), listOf(a), BoardBatchKind.MOVE, b)) }.isFailure)
        assertEquals(before, dao.getMice())
        repo.updateMouseFields(m2.id, notes = "changed")
        val edited = dao.getMice()
        assertTrue(runCatching { repo.applyBoardBatch(BoardBatchEdit(listOf(m1, m2), listOf(a), BoardBatchKind.DEATH)) }.isFailure)
        assertEquals(edited, dao.getMice())
    }

    @Test fun boardBatchEditsPreserveIdsAndRecordsAndDeathCanBeUndone() = runBlocking {
        val dao = db.colonyDao()
        val m = repo.saveMouse(Mouse(toeId = "board-edit", cageId = "A1"), true)
        val sources = listOf(dao.getCageById(m.cageId)!!.toDomain())
        repo.applyBoardBatch(BoardBatchEdit(listOf(m), sources, BoardBatchKind.STRAIN, value = "test strain"))
        val afterStrain = dao.getMouseById(m.id)!!.toDomain()
        assertEquals("test strain", afterStrain.strain)
        assertEquals(m.genotype, afterStrain.genotype)
        repo.applyBoardBatch(BoardBatchEdit(listOf(afterStrain), sources, BoardBatchKind.GENDER, value = MouseGender.F))
        val afterGender = dao.getMouseById(m.id)!!.toDomain()
        assertEquals(MouseGender.F, afterGender.gender)
        repo.applyBoardBatch(BoardBatchEdit(listOf(afterGender), sources, BoardBatchKind.DEATH, value = "test reason"))
        assertEquals(MouseStatus.DEAD, dao.getMouseById(m.id)!!.status)
        assertTrue(dao.getMouseById(m.id)!!.notes.contains("test reason"))
        repo.restoreMiceAlive(listOf(m.id))
        assertEquals(MouseStatus.ALIVE, dao.getMouseById(m.id)!!.status)
        assertEquals(m.toeId, dao.getMouseById(m.id)!!.toeId)
    }

    @Test fun replaceOnlyUnchangedEmptyCage() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        val a = repo.createCage(Cage(id = "ZX1", zone = zone, rackCode = "1"))
        val b = repo.createCage(Cage(id = "ZX2", zone = zone, rackCode = "1"))
        val change = a.copy(label = b.label)
        assertTrue(runCatching { repo.upsertCage(change) }.isFailure)
        assertTrue(runCatching { repo.upsertCage(change, b.copy(notes = "stale")) }.isFailure)
        repo.upsertCage(change, b)
        assertNull(dao.getCageById(b.id))
        assertEquals(b.label, dao.getCageById(a.id)?.label)
        val c = repo.createCage(Cage(id = "ZX3", zone = zone, rackCode = "1"))
        repo.saveMouse(Mouse(toeId = "001", cageId = CageIdentity.explicit(c.id)), true)
        assertTrue(runCatching { repo.upsertCage(change.copy(label = c.label), c) }.isFailure)
        assertNotNull(dao.getCageById(c.id))
    }

    @Test fun lanePrefillKeepsManualEdits() {
        for (size in listOf(25,27)) {
            val gel = PCRGelImage(id = "gel", taskId = "task", lanesPerRow = size, rowCount = 1)
            val samples = (1..30).map { GenotypingSample(id = "s" + it, sampleNumber = it) }
            val draft = mutableMapOf(5 to laneDraft(gel, 5, samples.last()).copy(confirmed = true))
            prefillLanes(gel, samples, draft)
            assertEquals(GenotypingStatuses.LANE_LADDER, draft[1]?.laneType)
            assertEquals(GenotypingStatuses.LANE_POS_CTRL, draft[2]?.laneType)
            assertEquals(GenotypingStatuses.LANE_NEG_CTRL, draft[3]?.laneType)
            assertEquals(1, draft[4]?.sampleNumber)
            assertFalse(draft.getValue(4).confirmed)
            assertEquals(30, draft[5]?.sampleNumber)
            assertEquals(size, draft.size)
        }
    }

    @Test fun batchExportScopesTasksAndUsesSixPrintColumns() {
        val tasks = listOf(PCRTask(name = "TaskA", batchId = "b"), PCRTask(name = "TaskB", batchId = "b"), PCRTask(name = "TaskC", batchId = "other"))
        val csv = GenotypingSheetFormatter.batchMix(GenotypingBatch(id = "b"), tasks, emptyList())
        assertTrue("TaskA" in csv && "TaskB" in csv && "TaskC" !in csv)
        assertEquals(1, csv.count { it == '\uFEFF' })
        assertEquals(listOf("窝号", "原笼", "公分笼暂存笼位", "公编号范围", "母分笼暂存笼位", "母编号范围"), sheetColumns)
    }

    @Test fun clippedSelectionAndSummaryKeepDistinctIdentities() = runBlocking {
        val service = requireNotNull(repo.genotyping)
        val a = repo.saveMouse(Mouse(toeId = "007", cageId = "A1"), true)
        val b = repo.saveMouse(Mouse(toeId = "007", cageId = "A2"), true)
        val (batch, samples) = service.createBatchWithSamples(name = "session", selectedMouseIds = listOf(a.id),
            selectedGeneIds = listOf("gene_erbb4_flox"), alreadyClipped = true)
        val all = samples + service.addSamplesToBatch(batch.id, listOf(b.id), alreadyClipped = true)
        assertEquals(2, all.size)
        assertTrue(all.all { it.clipStatus == GenotypingStatuses.CLIP_CLIPPED && it.clippedAt.isNotBlank() })
        val result = PCRInterpretation(batchId = batch.id, geneName = "fixture", sampleNumber = 1, resultValue = "manual", notes = "weak")
        val report = experimentRecord(ColonySnapshot(genotypingSamples = all, pcrInterpretations = listOf(
            result, result.copy(batchId = "another", resultValue = "outside"))), batch)
        assertTrue(a.id in report && b.id in report && "007" in report)
        assertTrue("1(weak)" in report && "outside" !in report)
        assertEquals(a.genotype, db.colonyDao().getMouseById(a.id)?.genotype)
    }

    @Test fun sheetSurvivesReloadAndOnlyLinksItsOwnCards() = runBlocking {
        val dao = db.colonyDao()
        val litter = Litter(id = "9847", cageId = "E1", birthCount = 4, birthDate = "2026-12-01")
        repo.upsertLitter(litter)
        val rows = sheetRows(listOf(litter), dao.getCages().map { it.toDomain() })
        val id = repo.saveWeaningSheet(rows)
        assertEquals(id, repo.saveWeaningSheet(rows))
        suspend fun reload() = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).single { it.id == id }
        assertEquals(rows, reload().rows)
        assertTrue(reload().mice.isEmpty())
        val spec = ColonyRepository.PupWeanSpec("001", MouseGender.M, "E1")
        val unrelated = repo.weanLitterDetailed(litter, listOf(spec))!!
        val actual = repo.weanLitterDetailed(litter, listOf(spec, spec.copy(gender = MouseGender.F)), sheetId = id)!!
        assertEquals(actual.targetMice, reload().mice)
        assertTrue(unrelated.targetMice.none { it in reload().mice })
        assertTrue(runCatching { repo.weanLitterDetailed(litter, listOf(spec), sheetId = id) }.isFailure)
        assertEquals(2, reload().mice.size)
    }

    @Test fun paperPositionsAndNumbersAreUnambiguous() {
        assertEquals("1-E-5", sheetPosition(Cage(id = "internal", label = "1E05", rackCode = "1")))
        assertEquals(listOf("001","002","003","009"), sheetNumbers("001-003，009"))
        assertNull(sheetNumbers("009-001"))
        assertNull(sheetNumbers("1-5-6"))
        assertTrue(sheetNumbers("").orEmpty().isEmpty())
    }

    @Test
    fun printPageSelectionPreservesPaperOrder() {
        val rows = List(29) { SheetRow(it.toString(), "C", "1-E-5", "") }
        assertEquals(listOf(14,14,1), sheetPages(rows) { true }.map { it.value.size })
        assertEquals(rows.subList(14,28), sheetPages(rows) { it == 1 }.single().value)
        assertEquals(rows, sheetPages(rows) { true }.flatMap { it.value })
    }

    @Test fun workbookRoundTripAndAtomicCardImport() = runBlocking {
        val dao = db.colonyDao()
        val zone = dao.getSettings()!!.defaultZone
        val origin = repo.createCage(Cage(id = "WX1", zone = zone, rackCode = "1"))
        val target = repo.createCage(Cage(id = "WX2", zone = zone, rackCode = "1"))
        val litters = listOf("9831", "9832").map {
            Litter(id = it, cageId = origin.id, birthCount = 5, birthDate = "2026-12-01").also { l -> repo.upsertLitter(l) }
        }
        val cages = dao.getCages().map { it.toDomain() }
        val id = repo.saveWeaningSheet(sheetRows(litters, cages))
        suspend fun reload() = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).single { it.id == id }
        val sheet = reload()
        val bytes = java.io.ByteArrayOutputStream()
        val sources = detailSources(sheet, cages, litters, emptyList())
        WeaningWorkbook.write(bytes, sheet, sources, cages)
        val groups = WeaningWorkbook.read(bytes.toByteArray().inputStream(), sheet)
        assertEquals(sources.map { DetailGroup(it, 5, sourceLabel = CageIdentity.display(origin)) }, groups)
        assertTrue(runCatching { WeaningWorkbook.read(bytes.toByteArray().inputStream(), sheet.copy(id = "other")) }.isFailure)
        // The separate in-app quick entry still accepts grouped ranges and explicit cages.
        val template = sheet.rows.map { listOf(litterLabel(it.litterId), it.position, "", "", "", "") }
        assertEquals(listOf("L9831","1-WX-1","","","",""), template.first())
        val cells = template.map { it.take(2) + listOf("1-WX-2;1-WX-1","001-002;008","WX2","001") }
        fun preview(lines: List<List<String>>) = prepareCards(sheet, lines, cages, litters, emptyList())
        assertTrue(runCatching { preview(template) }.isFailure)
        assertTrue(runCatching { preview(cells.reversed()) }.isFailure)
        assertTrue(runCatching { preview(cells.map { it.take(5) + "001-010" }) }.isFailure)
        assertEquals(4, preview(listOf(template.first(),cells.last())).count)
        val plan = preview(cells)
        val before = dao.getMice()
        assertTrue(runCatching { repo.importWeaningCards(plan.copy(rows = plan.rows.take(1))) }.isFailure)
        assertEquals(before, dao.getMice())
        val ids = repo.importWeaningCards(plan)
        assertEquals(8, ids.distinct().size)
        assertEquals(ids, reload().mice)
        assertEquals("001", dao.getMouseById(ids.first())?.toeId)
        assertEquals(target.id, dao.getMouseById(ids.first())?.cageId)
        assertTrue(runCatching { repo.importWeaningCards(plan) }.isFailure)
        assertEquals(before.size + 8, dao.getMice().size)
    }

    @Test fun prefixedLitterKeysWorkAcrossSelectionImportAndManualEntry() = runBlocking {
        val dao = db.colonyDao()
        val cage = repo.createCage(Cage(id = "QX5", rackCode = "1", zone = dao.getSettings()!!.defaultZone))
        val legacy = Litter(id = "L0019", cageId = cage.id, birthCount = 3, birthDate = "2026-12-01")
        val other = legacy.copy(id = "LITTER-0020")
        listOf(legacy, other).forEach { dao.upsertLitter(LitterEntity.fromDomain(it)) }
        val rows = sheetRows(listOf(legacy, other), listOf(cage))
        val id = repo.saveWeaningSheet(rows)
        suspend fun sheet() = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).single { it.id == id }
        val spec = ColonyRepository.PupWeanSpec("01", MouseGender.F, CageIdentity.explicit(cage.id))
        assertNotNull(repo.weanLitterDetailed(legacy, listOf(spec), sheetId = id))
        val cells = listOf(listOf("L0019", "1-QX-5", "", "", "", ""),
            listOf("L0020", "1-QX-5", "1-QX-5", "007-008", "", ""))
        val plan = prepareCards(sheet(), cells, listOf(cage), listOf(legacy, other), emptyList())
        assertEquals(2, repo.importWeaningCards(plan).size)
        assertEquals(3, sheet().mice.size)
        assertNotNull(dao.getLitterById("LITTER-0020"))
        assertNull(dao.getLitterById("0020"))
        assertNull(repo.weanLitterDetailed(other, listOf(spec, spec)))
    }

    @Test fun conflictsIdentifyTheAffectedLitterWithoutWritingPartialSheets() = runBlocking {
        val dao = db.colonyDao()
        val cage = repo.createCage(Cage(id = "QT3", rackCode = "1", zone = dao.getSettings()!!.defaultZone))
        val lit = Litter(id = "L0008", cageId = cage.id, birthCount = 3, birthDate = "2026-12-01")
        dao.upsertLitter(LitterEntity.fromDomain(lit))
        val row = sheetRows(listOf(lit), listOf(cage)).single()
        suspend fun rejected(r: SheetRow, reason: String) {
            val message = runCatching { repo.saveWeaningSheet(listOf(r)) }.exceptionOrNull()?.message.orEmpty()
            assertTrue(message, "L0008" in message && reason in message)
        }
        rejected(row.copy(birth = ""), "出生日期")
        rejected(row.copy(position = "1-QT-4"), "原笼位置")
        rejected(row.copy(zone = "其他"), "分区")
        rejected(row.copy(cageId = "other"), "移至")
        dao.upsertLitter(LitterEntity.fromDomain(lit.copy(id = "0008")))
        rejected(row, "多条")
        assertTrue(weaningSheets(dao.getAuditLogs().map { it.toDomain() }).isEmpty())
    }

    @Test fun sameRackNumbersInDifferentZonesRemainSeparate() {
        val cages = listOf(Cage("C1", rackCode = "2", zone = "东"), Cage("C2", rackCode = "2", zone = "西"))
        val groups = groupedLitters(listOf(Litter("005", "C1"), Litter("006", "C2"), Litter("003", "C1")), cages.associateBy { it.id })
        assertEquals(2, groups.size)
        assertEquals(listOf("005", "003"), groups.first { it.first.zone == "东" }.second.map { it.id })
    }

    @Test fun sortByAgeAcrossRacksWithUnknownDatesLast() {
        val sorted = oldestFirst(listOf(Litter("4","A1"), Litter("3","A1",birthDate = "2025-12-09"),
            Litter("1","E5",birthDate = "2025-11-30"), Litter("2","E7",birthDate = "2025-12-01")))
        assertEquals(listOf("1","2","3","4"), sorted.map { it.id })
    }
}
