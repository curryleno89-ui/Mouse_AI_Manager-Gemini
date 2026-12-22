package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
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
}
