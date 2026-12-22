package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.example.data.MouseLabDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupTabletTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MouseLabDatabase.closeAndResetInstance()
        deleteDbFiles()
    }

    @After
    fun tearDown() {
        MouseLabDatabase.closeAndResetInstance()
        deleteDbFiles()
    }

    private fun deleteDbFiles() {
        val dbFile = context.getDatabasePath("mouselab_ai.db")
        dbFile.delete()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1280dp-h800dp-land")
    fun tabletLandscapeStartupDoesNotCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h1280dp-port")
    fun tabletPortraitStartupDoesNotCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1280dp-h800dp-land")
    fun legacyV4DatabaseWithoutNewColumnsMigratesToV9OnTabletLaunch(): Unit = runBlocking {
        val dbFile = context.getDatabasePath("mouselab_ai.db")
        dbFile.parentFile?.mkdirs()

        // Simulate an already-installed tablet database at Room v4 before customAssayTypeName & structuredConfigJson existed
        val helper = object : SQLiteOpenHelper(context, dbFile.absolutePath, null, 4) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE facility_zones (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, code TEXT NOT NULL, description TEXT NOT NULL, color TEXT NOT NULL, isDefault INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE facility_racks (id TEXT NOT NULL PRIMARY KEY, code TEXT NOT NULL, name TEXT NOT NULL, zone TEXT NOT NULL, type TEXT NOT NULL, capacity INTEGER NOT NULL, description TEXT NOT NULL, sortOrder INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE cages (id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, zone TEXT NOT NULL, capacity INTEGER NOT NULL, notes TEXT NOT NULL, rackCode TEXT NOT NULL)")
                db.execSQL("CREATE TABLE mice (id TEXT NOT NULL PRIMARY KEY, toeId TEXT NOT NULL, gender TEXT NOT NULL, strain TEXT NOT NULL, genotype TEXT NOT NULL, cageId TEXT NOT NULL, origin TEXT NOT NULL, birthDate TEXT NOT NULL, litterId TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
                db.execSQL("CREATE INDEX index_mice_toeId ON mice(toeId)")
                db.execSQL("CREATE TABLE litters (id TEXT NOT NULL PRIMARY KEY, cageId TEXT NOT NULL, birthCount INTEGER NOT NULL, birthDate TEXT NOT NULL, sireId TEXT NOT NULL, damId TEXT NOT NULL, deadCount INTEGER NOT NULL, notes TEXT NOT NULL)")
                db.execSQL("CREATE TABLE genotype_tests (id TEXT NOT NULL PRIMARY KEY, mouseId TEXT NOT NULL, locus1 TEXT NOT NULL, locus2 TEXT NOT NULL, combinedGenotype TEXT NOT NULL, phase TEXT NOT NULL, samplingDate TEXT NOT NULL, testDate TEXT NOT NULL, recommendation TEXT NOT NULL, originalGenotype TEXT NOT NULL, comparisonStatus TEXT NOT NULL, operator TEXT NOT NULL, notes TEXT NOT NULL)")
                db.execSQL("CREATE TABLE tissue_samplings (id TEXT NOT NULL PRIMARY KEY, mouseIdsJson TEXT NOT NULL, tissueSite TEXT NOT NULL, experimentName TEXT NOT NULL, samplingDate TEXT NOT NULL, operator TEXT NOT NULL, notes TEXT NOT NULL)")
                db.execSQL("CREATE TABLE cage_change_sheets (id TEXT NOT NULL PRIMARY KEY, rackCode TEXT NOT NULL, room TEXT NOT NULL, groupLabel TEXT NOT NULL, weekNo INTEGER NOT NULL, year INTEGER NOT NULL, dateStart TEXT NOT NULL, dateEnd TEXT NOT NULL, weekday TEXT NOT NULL, litterStart TEXT NOT NULL, operator TEXT NOT NULL, reviewer TEXT NOT NULL, notes TEXT NOT NULL, recordsJson TEXT NOT NULL, status TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL, changeLogJson TEXT NOT NULL)")
                db.execSQL("CREATE TABLE pending_confirmations (id TEXT NOT NULL PRIMARY KEY, originalPrompt TEXT NOT NULL, parsedSummary TEXT NOT NULL, actionsJson TEXT NOT NULL, hasClarificationNeeded INTEGER NOT NULL, status TEXT NOT NULL, createdAt TEXT NOT NULL, parseSource TEXT NOT NULL, modelUsed TEXT NOT NULL, fallbackReason TEXT NOT NULL)")
                db.execSQL("CREATE TABLE audit_logs (id TEXT NOT NULL PRIMARY KEY, timestamp TEXT NOT NULL, eventType TEXT NOT NULL, targetMiceJson TEXT NOT NULL, targetCage TEXT NOT NULL, targetLitter TEXT NOT NULL, details TEXT NOT NULL, operatorPrompt TEXT NOT NULL, status TEXT NOT NULL)")
                db.execSQL("CREATE TABLE primer_loci (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, description TEXT NOT NULL, systemType TEXT NOT NULL, forwardPrimer TEXT NOT NULL, reversePrimer TEXT NOT NULL, reversePrimer2 TEXT NOT NULL, tm REAL NOT NULL, wtBand TEXT NOT NULL, mutBand TEXT NOT NULL, creBand TEXT NOT NULL, isCustom INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE system_settings (id INTEGER NOT NULL PRIMARY KEY, defaultZone TEXT NOT NULL, defaultOperator TEXT NOT NULL, rackOrderJson TEXT NOT NULL, cageOrderJson TEXT NOT NULL, pinnedMouseIdsJson TEXT NOT NULL, nextMouseSeq INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE genes (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, shortName TEXT NOT NULL, assayType TEXT NOT NULL, description TEXT NOT NULL, defaultNotes TEXT NOT NULL, currentVersionId TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE gene_assay_versions (id TEXT NOT NULL PRIMARY KEY, geneId TEXT NOT NULL, versionNumber INTEGER NOT NULL, versionLabel TEXT NOT NULL, primerF TEXT NOT NULL, primerR1 TEXT NOT NULL, primerR2 TEXT NOT NULL, tm REAL NOT NULL, pcrProgram TEXT NOT NULL, expectedBandsJson TEXT NOT NULL, interpretationOptionsJson TEXT NOT NULL, recipeItemsJson TEXT NOT NULL, positiveControlInfo TEXT NOT NULL, negativeControlInfo TEXT NOT NULL, notes TEXT NOT NULL, isActive INTEGER NOT NULL, createdAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE genotyping_batches (id TEXT NOT NULL PRIMARY KEY, batchCode TEXT NOT NULL, name TEXT NOT NULL, date TEXT NOT NULL, operator TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, selectedGeneIdsJson TEXT NOT NULL, nextSampleNumber INTEGER NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE genotyping_samples (id TEXT NOT NULL PRIMARY KEY, batchId TEXT NOT NULL, sampleNumber INTEGER NOT NULL, mouseId TEXT NOT NULL, toeIdSnapshot TEXT NOT NULL, cageIdSnapshot TEXT NOT NULL, litterIdSnapshot TEXT NOT NULL, genderSnapshot TEXT NOT NULL, strainSnapshot TEXT NOT NULL, existingGenotypeSnapshot TEXT NOT NULL, recommendedGeneIdsJson TEXT NOT NULL, theoreticalHintsJson TEXT NOT NULL, clipStatus TEXT NOT NULL, clippedAt TEXT NOT NULL, notes TEXT NOT NULL)")
                db.execSQL("CREATE TABLE pcr_tasks (id TEXT NOT NULL PRIMARY KEY, batchId TEXT NOT NULL, name TEXT NOT NULL, geneId TEXT NOT NULL, geneName TEXT NOT NULL, assayVersionId TEXT NOT NULL, assayVersionLabel TEXT NOT NULL, sampleIdsJson TEXT NOT NULL, sampleNumbersJson TEXT NOT NULL, gelFormatWells INTEGER NOT NULL, calculationJson TEXT NOT NULL, recipeSnapshotJson TEXT NOT NULL, status TEXT NOT NULL, operator TEXT NOT NULL, experimentDate TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE pcr_gel_images (id TEXT NOT NULL PRIMARY KEY, taskId TEXT NOT NULL, batchId TEXT NOT NULL, imagePath TEXT NOT NULL, imageWidth INTEGER NOT NULL, imageHeight INTEGER NOT NULL, machinePreset TEXT NOT NULL, lanesPerRow INTEGER NOT NULL, rowCount INTEGER NOT NULL, zoomScale REAL NOT NULL, horizontalAdjust REAL NOT NULL, verticalAdjust REAL NOT NULL, overlayOffsetX REAL NOT NULL, overlayOffsetY REAL NOT NULL, showOverlay INTEGER NOT NULL, displayOrder INTEGER NOT NULL, notes TEXT NOT NULL, uploadedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE pcr_lane_mappings (id TEXT NOT NULL PRIMARY KEY, gelId TEXT NOT NULL, taskId TEXT NOT NULL, laneNumber INTEGER NOT NULL, laneType TEXT NOT NULL, sampleId TEXT, sampleNumber INTEGER, confirmed INTEGER NOT NULL, notes TEXT NOT NULL)")
                db.execSQL("CREATE TABLE pcr_interpretations (id TEXT NOT NULL PRIMARY KEY, taskId TEXT NOT NULL, batchId TEXT NOT NULL, sampleId TEXT NOT NULL, sampleNumber INTEGER NOT NULL, mouseId TEXT NOT NULL, geneId TEXT NOT NULL, geneName TEXT NOT NULL, gelImageId TEXT NOT NULL, laneNumber INTEGER, resultValue TEXT NOT NULL, isNonGenotype INTEGER NOT NULL, notes TEXT NOT NULL, version INTEGER NOT NULL, revisionsJson TEXT NOT NULL, interpretedBy TEXT NOT NULL, interpretedAt TEXT NOT NULL)")
                db.execSQL("CREATE TABLE genotype_confirmations (id TEXT NOT NULL PRIMARY KEY, batchId TEXT NOT NULL, mouseId TEXT NOT NULL, toeIdSnapshot TEXT NOT NULL, sampleNumber INTEGER NOT NULL, locusResultsJson TEXT NOT NULL, summaryStatus TEXT NOT NULL, beforeGenotype TEXT NOT NULL, afterGenotype TEXT NOT NULL, hasConflict INTEGER NOT NULL, conflictAccepted INTEGER NOT NULL, confirmed INTEGER NOT NULL, confirmedBy TEXT NOT NULL, confirmedAt TEXT NOT NULL, notes TEXT NOT NULL)")

                db.execSQL("INSERT INTO facility_zones VALUES ('z1', '104副楼二楼鼠房', '104F2', '', '#4F46E5', 1)")
                db.execSQL("INSERT INTO mice VALUES ('M-2026-000001', '0241', 'M', 'ErbB4-flox', 'F/F', 'E1', '本群繁育', '2026-01-12', '201', '配繁', '', '2026-01-12', '2026-01-12')")
                db.execSQL("INSERT INTO genes VALUES ('g1', 'ErbB4-flox', 'ErbB4', '多重 PCR', 'legacy', '', 'v1', '2026-01-12', '2026-01-12')")
                db.execSQL("INSERT INTO gene_assay_versions VALUES ('v1', 'g1', 1, 'v1.0', 'F', 'R1', 'R2', 58.5, '95℃ 3min; 35×(95℃ 30s, 58℃ 30s, 72℃ 40s)', '[]', '[\"F/F\",\"F/+\",\"+/+\"]', '[]', '', '', '', 1, '2026-01-12')")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase.close()

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotNull(controller.get())

        val migratedDb = MouseLabDatabase.getInstance(context)
        val mice = migratedDb.colonyDao().getMice()
        val genes = migratedDb.genotypingDao().getGenes()
        assertEquals(1, mice.size)
        assertEquals("0241", mice.first().toeId)
        assertTrue(genes.any { it.id == "g1" })
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-port")
    fun phonePortraitStartupDoesNotCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    fun productionFirstLaunchIsEmptyAndV9SchemaValid(): Unit = runBlocking {
        val db = MouseLabDatabase.getInstance(context)
        val repository = com.example.data.ColonyRepository(db.colonyDao(), db.genotypingDao(), db,
            com.example.data.ColonyBackupStore(db, context.filesDir))
        repository.ensureSeeded(demoOnFirstRun = false)
        assertTrue(db.colonyDao().getMice().isEmpty())
        assertTrue(db.colonyDao().getLitters().isEmpty())
        assertTrue(db.colonyDao().getCages().isEmpty())
        assertTrue(db.colonyDao().getZones().isNotEmpty())
        assertTrue(db.genotypingDao().getGenes().isNotEmpty())
        assertEquals(1L, db.colonyDao().getSettings()!!.nextMouseSeq)
        repository.ensureSeeded(demoOnFirstRun = false)
        assertTrue(db.colonyDao().getMice().isEmpty())
        db.openHelper.writableDatabase.query("SELECT identity_hash FROM room_master_table WHERE id=42").use {
            assertTrue(it.moveToFirst())
            assertTrue(it.getString(0).isNotBlank())
            assertTrue(it.getString(0) != "a1e243444ccd7a3421408c9faf335173")
        }
        assertEquals(9, db.openHelper.writableDatabase.version)
    }

    @Test fun v8OnDiskPreservesPurposeAndStage(): Unit = runBlocking {
        val db = MouseLabDatabase.getInstance(context)
        val original = com.example.data.MouseEntity.fromDomain(com.example.data.Mouse(
            id = "M-2026-000108", toeId = "008", purpose = "备用", lifeStage = "育成期"))
        db.colonyDao().upsertMouse(original)
        MouseLabDatabase.closeAndResetInstance()
        SQLiteDatabase.openDatabase(context.getDatabasePath("mouselab_ai.db").absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("ALTER TABLE mice DROP COLUMN breedingRole")
            raw.execSQL("ALTER TABLE mice DROP COLUMN plannedExperiment")
            raw.execSQL("UPDATE room_master_table SET identity_hash='c03a2981d628c8b90954e80830a3d45c' WHERE id=42")
            raw.version = 8
        }
        val upgraded = MouseLabDatabase.getInstance(context)
        assertEquals(original, upgraded.colonyDao().getMice().single())
        assertEquals(9, upgraded.openHelper.writableDatabase.version)
    }

    @Test fun v7OnDiskLeavesClassificationBlankAndKeepsHistoricalIdentity(): Unit = runBlocking {
        val db = MouseLabDatabase.getInstance(context)
        val original = com.example.data.MouseEntity.fromDomain(com.example.data.Mouse(
            id = "M-2026-000107", toeId = "007", strainId = "c57", strain = "C57", genotype = "未测",
            status = "配繁", notes = "历史记录"))
        db.colonyDao().upsertMouse(original)
        MouseLabDatabase.closeAndResetInstance()
        SQLiteDatabase.openDatabase(context.getDatabasePath("mouselab_ai.db").absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("ALTER TABLE mice DROP COLUMN breedingRole")
            raw.execSQL("ALTER TABLE mice DROP COLUMN plannedExperiment")
            raw.execSQL("ALTER TABLE mice DROP COLUMN purpose")
            raw.execSQL("ALTER TABLE mice DROP COLUMN lifeStage")
            raw.execSQL("UPDATE room_master_table SET identity_hash='d1719977447998222842778db823e66a' WHERE id=42")
            raw.version = 7
        }
        val upgraded = MouseLabDatabase.getInstance(context)
        assertEquals(original, upgraded.colonyDao().getMice().single())
        assertEquals(9, upgraded.openHelper.writableDatabase.version)
    }

    @Test fun v6OnDiskPreservesFreeText(): Unit = runBlocking {
        val db = MouseLabDatabase.getInstance(context)
        db.colonyDao().upsertMouse(com.example.data.MouseEntity.fromDomain(
            com.example.data.Mouse(id = "M000001", strain = "旧称", genotype = "未测")))
        MouseLabDatabase.closeAndResetInstance()
        SQLiteDatabase.openDatabase(context.getDatabasePath("mouselab_ai.db").absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("ALTER TABLE mice DROP COLUMN breedingRole")
            raw.execSQL("ALTER TABLE mice DROP COLUMN plannedExperiment")
            raw.execSQL("ALTER TABLE mice DROP COLUMN purpose")
            raw.execSQL("ALTER TABLE mice DROP COLUMN lifeStage")
            raw.execSQL("ALTER TABLE mice DROP COLUMN strainId")
            raw.execSQL("ALTER TABLE system_settings DROP COLUMN strainLibraryJson")
            raw.execSQL("UPDATE room_master_table SET identity_hash='7d9866192fe08c1f123ca4505cebcbb9' WHERE id=42")
            raw.version = 6
        }
        val upgraded = MouseLabDatabase.getInstance(context)
        val m = upgraded.colonyDao().getMice().single()
        assertEquals(9, upgraded.openHelper.writableDatabase.version)
        assertEquals(listOf("旧称", "未测", ""), listOf(m.strain, m.genotype, m.strainId))
    }

    @Test fun v5OnDiskMigratesWithoutChangingCageMouseOrLitterKeys(): Unit = runBlocking {
        val db = MouseLabDatabase.getInstance(context)
        val repo = com.example.data.ColonyRepository(db.colonyDao(), db.genotypingDao(), db,
            com.example.data.ColonyBackupStore(db, context.filesDir))
        repo.ensureSeeded(demoOnFirstRun = false)
        val zone = db.colonyDao().getSettings()!!.defaultZone
        repo.upsertCage(com.example.data.Cage(id = "D'1", zone = zone, rackCode = "2"))
        repo.upsertLitter(com.example.data.Litter(id = "9981", cageId = "D'1", birthCount = 3, zone = zone))
        val mouse = repo.saveMouse(com.example.data.Mouse(toeId = "migration", cageId = "D'1", litterId = "9981"), true)
        MouseLabDatabase.closeAndResetInstance()
        // Construct the exact v5 cages table from a disk database; the other 20 tables are unchanged.
        SQLiteDatabase.openDatabase(context.getDatabasePath("mouselab_ai.db").absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            raw.execSQL("ALTER TABLE cages RENAME TO cages_v6")
            raw.execSQL("CREATE TABLE cages (id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, zone TEXT NOT NULL, capacity INTEGER NOT NULL, notes TEXT NOT NULL, rackCode TEXT NOT NULL)")
            raw.execSQL("INSERT INTO cages SELECT id,type,zone,capacity,notes,rackCode FROM cages_v6")
            raw.execSQL("DROP TABLE cages_v6")
            raw.execSQL("UPDATE room_master_table SET identity_hash='a1e243444ccd7a3421408c9faf335173' WHERE id=42")
            raw.version = 5
        }
        val upgraded = MouseLabDatabase.getInstance(context)
        assertEquals(9, upgraded.openHelper.writableDatabase.version)
        assertEquals("D'1", upgraded.colonyDao().getCageById("D'1")?.label)
        assertEquals("D'1", upgraded.colonyDao().getMouseById(mouse.id)?.cageId)
        assertEquals("D'1", upgraded.colonyDao().getLitters().single().cageId)
    }

}
