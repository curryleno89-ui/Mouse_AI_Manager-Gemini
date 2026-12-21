package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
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
class ColonyBackupTest {
    private lateinit var db: MouseLabDatabase
    private lateinit var root: File
    private lateinit var repo: ColonyRepository
    private lateinit var backup: ColonyBackupStore

    @Before fun open() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        root = File(context.filesDir, "backup_test_${UUID.randomUUID()}").apply { mkdirs() }
        db = Room.databaseBuilder(context, MouseLabDatabase::class.java, File(root, "test.db").absolutePath)
            .addMigrations(*MouseLabDatabase.ALL_MIGRATIONS).allowMainThreadQueries().build()
        backup = ColonyBackupStore(db, root)
        repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, backup)
        repo.ensureSeeded()
    }

    @After fun close() {
        db.close()
        root.deleteRecursively()
    }

    @Test fun allTablesAndGelBytesRoundTripAndSequenceNeverRewinds() = runBlocking {
        val original = repo.getMiceSnapshot().first()
        db.colonyDao().upsertGenotypeTest(GenotypeTestEntity.fromDomain(GenotypeTest(id = "test", mouseId = original.id)))
        db.colonyDao().upsertTissueSampling(TissueSamplingEntity.fromDomain(TissueSampling(id = "tissue", mouseIds = listOf(original.id), tissueSite = "colon")))
        val (batch, _) = repo.genotyping!!.createBatchWithSamples(name = "backup batch", selectedMouseIds = listOf(original.id), selectedGeneIds = listOf("gene_erbb4_flox"))
        val dir = File(root, "genotyping_gels").apply { mkdirs() }
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        val file = File(dir, "original.jpg").apply { writeBytes(bytes) }
        db.genotypingDao().upsertGelImage(PCRGelImageEntity.fromDomain(PCRGelImage(id = "gel", taskId = "task", batchId = batch.id, imagePath = file.path)))
        val json = backup.export()
        val tables = JSONObject(json).getJSONObject("tables")
        assertEquals(21, tables.length())
        assertEquals(1, tables.getJSONArray("genotype_tests").length())
        assertEquals(1, tables.getJSONArray("genotyping_samples").length())
        val later = repo.allocateNextMouseIds(10).last()
        val next = db.colonyDao().getSettings()!!.nextMouseSeq
        assertTrue(backup.preview(json).replacesDatabase)
        repo.restoreFullBackupJson(json)
        assertTrue(db.colonyDao().getSettings()!!.nextMouseSeq >= next)
        assertTrue(extractInternalMouseSeq(repo.allocateNextMouseIds(1).single()) > extractInternalMouseSeq(later))
        assertEquals("test", db.colonyDao().getGenotypeTests().single().id)
        assertEquals("colon", db.colonyDao().getTissueSamplings().single().tissueSite)
        assertEquals(batch.id, db.genotypingDao().getBatches().single().id)
        val gel = db.genotypingDao().getGelImagesForTask("task").single()
        assertNotEquals(file.path, gel.imagePath)
        assertArrayEquals(bytes, File(gel.imagePath).readBytes())
        assertArrayEquals(bytes, file.readBytes())
        assertEquals(1, backup.listProtectionSnapshots().size)
    }

    @Test fun invalidChecksumAndMissingTableRejectBeforeWrites() = runBlocking {
        val before = backup.export()
        val mice = db.colonyDao().getMice()
        val malformed = JSONObject(before)
        malformed.getJSONObject("tables").remove("mice")
        assertTrue(runCatching { repo.restoreFullBackupJson(malformed.toString()) }.isFailure)
        assertEquals(mice, db.colonyDao().getMice())
        assertTrue(backup.listProtectionSnapshots().isEmpty())
        val file = File(File(root, "genotyping_gels").apply { mkdirs() }, "g.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        db.genotypingDao().upsertGelImage(PCRGelImageEntity.fromDomain(PCRGelImage(id = "g", taskId = "t", imagePath = file.path)))
        val broken = JSONObject(backup.export())
        broken.getJSONObject("attachments").getJSONObject("g").put("base64", "AAAA")
        assertTrue(runCatching { repo.restoreFullBackupJson(broken.toString()) }.isFailure)
        assertEquals(file.path, db.genotypingDao().getGelImagesForTask("t").single().imagePath)
        assertTrue(backup.listProtectionSnapshots().isEmpty())
    }

    @Test fun legacyMergeRestoresOldGenotypeRecordsWithoutDiscardingOtherTables() = runBlocking {
        val mouse = repo.getMiceSnapshot().first()
        val tables = JSONObject(backup.export()).getJSONObject("tables")
        val legacy = JSONObject().put("schemaVersion", 5)
        mapOf("zones" to "facility_zones", "racks" to "facility_racks", "cages" to "cages",
            "mice" to "mice", "litters" to "litters", "genotypeTests" to "genotype_tests")
            .forEach { (old, table) -> legacy.put(old, tables.getJSONArray(table)) }
        val test = GenotypeTestEntity.fromDomain(GenotypeTest(id = "legacy-test", mouseId = mouse.id))
        db.colonyDao().upsertGenotypeTest(test)
        val row = JSONObject(backup.export()).getJSONObject("tables").getJSONArray("genotype_tests")
        legacy.put("genotypeTests", row)
        db.colonyDao().clearGenotypeTests()
        val genes = db.genotypingDao().getGenes()
        assertFalse(backup.preview(legacy.toString()).replacesDatabase)
        repo.restoreFullBackupJson(legacy.toString())
        assertEquals(listOf(test), db.colonyDao().getGenotypeTests())
        assertEquals(genes, db.genotypingDao().getGenes())
    }

    @Test fun legacyConflictRollsBackEarlierInsert() = runBlocking {
        val tables = JSONObject(backup.export()).getJSONObject("tables")
        val legacy = JSONObject().put("schemaVersion", 5)
        mapOf("zones" to "facility_zones", "racks" to "facility_racks", "cages" to "cages",
            "mice" to "mice", "litters" to "litters", "genotypeTests" to "genotype_tests")
            .forEach { (old, table) -> legacy.put(old, tables.getJSONArray(table)) }
        val zone = JSONObject(legacy.getJSONArray("zones").getJSONObject(0).toString()).put("id", "new-zone")
        legacy.getJSONArray("zones").put(zone)
        legacy.getJSONArray("mice").getJSONObject(0).put("notes", "conflict")
        val zones = db.colonyDao().getZones()
        assertTrue(runCatching { repo.restoreFullBackupJson(legacy.toString()) }.isFailure)
        assertEquals(zones, db.colonyDao().getZones())
        assertEquals(1, backup.listProtectionSnapshots().size)
    }

    @Test fun clearAndDemoResetPreserveHighWaterAndDoNotAutoSeedEmptyColony() = runBlocking {
        repo.allocateNextMouseIds(20)
        val high = db.colonyDao().getSettings()!!.nextMouseSeq
        repo.clearAllColonyData(false)
        assertTrue(repo.getMiceSnapshot().isEmpty())
        assertEquals(high, db.colonyDao().getSettings()!!.nextMouseSeq)
        repo.ensureSeeded()
        assertTrue(repo.getMiceSnapshot().isEmpty())
        repo.clearAllColonyData(true)
        val seeded = repo.getMiceSnapshot()
        assertTrue(seeded.isNotEmpty())
        assertTrue(seeded.all { extractInternalMouseSeq(it.id) >= high })
        val ids = seeded.map { it.id }.toSet()
        assertTrue(db.colonyDao().getLitters().all { it.sireId in ids && it.damId in ids })
        assertTrue(db.colonyDao().getSettings()!!.nextMouseSeq > high)
        assertEquals(2, backup.listProtectionSnapshots().size)
    }
}
