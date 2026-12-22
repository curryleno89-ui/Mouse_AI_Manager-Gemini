package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.MouseAiParser
import com.example.data.ColonyBackupStore
import com.example.data.ColonyRepository
import com.example.data.ImportRowLike
import com.example.data.ImportValidator
import com.example.data.Mouse
import com.example.data.MouseGender
import com.example.data.MouseLabDatabase
import com.example.data.MouseStatus
import com.example.data.isInternalMouseId
import com.example.data.toeKey
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DualIdSystemTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var db: MouseLabDatabase
    private lateinit var repo: ColonyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = File(context.filesDir, "dual_id_test_${UUID.randomUUID()}.db")
        db = openDb(dbFile)
        repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, ColonyBackupStore(db, File(dbFile.absolutePath + ".files")))
        runBlocking {
            repo.ensureSeeded()
        }
    }

    @After
    fun tearDown() {
        if (this::db.isInitialized) {
            db.close()
        }
        if (this::dbFile.isInitialized && dbFile.exists()) {
            dbFile.delete()
        }
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        File(dbFile.absolutePath + ".files").deleteRecursively()
    }

    private fun openDb(file: File): MouseLabDatabase {
        return Room.databaseBuilder(context, MouseLabDatabase::class.java, file.absolutePath)
            .addMigrations(*MouseLabDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun testA_createTwoMiceWithSameToeId653BothSaved() = runBlocking {
        val m1 = repo.saveMouse(
            Mouse(id = "", toeId = "653", gender = MouseGender.M, cageId = "A1", strain = "C57BL/6J", genotype = "WT"),
            isNew = true
        )
        val m2 = repo.saveMouse(
            Mouse(id = "", toeId = "653", gender = MouseGender.F, cageId = "A1", strain = "C57BL/6J", genotype = "F/+"),
            isNew = true
        )

        val matches = repo.searchMiceByToeId("653")
        assertEquals(2, matches.size)
        assertTrue(matches.any { it.id == m1.id && it.toeId == "653" })
        assertTrue(matches.any { it.id == m2.id && it.toeId == "653" })
    }

    @Test
    fun testB_duplicateToeIdMiceHaveDistinctImmutableInternalMouseIds() = runBlocking {
        val m1 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A1"), isNew = true)
        val m2 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "B1"), isNew = true)

        assertTrue(isInternalMouseId(m1.id))
        assertTrue(isInternalMouseId(m2.id))
        assertNotEquals(m1.id, m2.id)
        assertEquals("653", m1.toeId)
        assertEquals("653", m2.toeId)

        // Attempting to overwrite with a different ID when updating an existing mouse preserves immutable internal ID
        val updated = repo.saveMouse(m1.copy(toeId = "653-A", notes = "edited"), isNew = false)
        assertEquals(m1.id, updated.id)

        // Concurrent ID allocation stays strictly unique
        val concurrentIds = (1..12).map {
            async { repo.allocateNextMouseIds(1).first() }
        }.awaitAll()
        assertEquals(12, concurrentIds.toSet().size)
    }

    @Test
    fun testC_modifyOneToeIdDoesNotAffectDuplicatePeer() = runBlocking {
        val m1 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A1"), isNew = true)
        val m2 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A2"), isNew = true)

        repo.updateMouseFields(mouseId = m1.id, toeId = "777")

        val snapshot = repo.getMiceSnapshot()
        val after1 = snapshot.first { it.id == m1.id }
        val after2 = snapshot.first { it.id == m2.id }

        assertEquals("777", after1.toeId)
        assertEquals("653", after2.toeId)
        assertEquals(m1.id, after1.id)
        assertEquals(m2.id, after2.id)
    }

    @Test
    fun testD_deleteOneDuplicateMouseLeavesPeerIntactAndNeverReusesInternalId() = runBlocking {
        val m1 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A1"), isNew = true)
        val m2 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A2"), isNew = true)

        repo.deleteMicePermanently(listOf(m1.id))

        val snapshotAfterDelete = repo.getMiceSnapshot()
        assertFalse(snapshotAfterDelete.any { it.id == m1.id })
        assertTrue(snapshotAfterDelete.any { it.id == m2.id && it.toeId == "653" })

        val m3 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A3"), isNew = true)
        assertNotEquals(m1.id, m3.id)
        assertNotEquals(m2.id, m3.id)
    }

    @Test
    fun testE_transferOneDuplicateMouseLeavesPeerInOriginalCage() = runBlocking {
        val m1 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A1"), isNew = true)
        val m2 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A1"), isNew = true)

        repo.batchUpdateMice(mouseIds = listOf(m1.id), targetCage = "B1")

        val snapshot = repo.getMiceSnapshot()
        val after1 = snapshot.first { it.id == m1.id }
        val after2 = snapshot.first { it.id == m2.id }

        assertEquals("B1", after1.cageId)
        assertEquals("A1", after2.cageId)
    }

    @Test
    fun testF_emptyToeIdSavesSuccessfully() = runBlocking {
        val m1 = repo.saveMouse(Mouse(id = "", toeId = "", cageId = "A1", genotype = "待鉴定"), isNew = true)
        val m2 = repo.saveMouse(Mouse(id = "", toeId = "   ", cageId = "A1", genotype = "待鉴定"), isNew = true)

        assertTrue(isInternalMouseId(m1.id))
        assertTrue(isInternalMouseId(m2.id))
        assertNotEquals(m1.id, m2.id)
        assertEquals("", m1.toeId)
        assertEquals("", m2.toeId)

        val snapshot = repo.getMiceSnapshot()
        assertTrue(snapshot.any { it.id == m1.id && it.toeId == "" })
        assertTrue(snapshot.any { it.id == m2.id && it.toeId == "" })
    }

    @Test
    fun testG_searchByDuplicateToeIdReturnsAllMatches() = runBlocking {
        val m1 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A1", litterId = "101"), isNew = true)
        val m2 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "B2", litterId = "102"), isNew = true)
        val m3 = repo.saveMouse(Mouse(id = "", toeId = "0653", cageId = "C3", litterId = "103"), isNew = true)

        val byToe = repo.searchMiceByToeId("653")
        assertEquals(3, byToe.size)
        assertEquals(setOf(m1.id, m2.id, m3.id), byToe.map { it.id }.toSet())

        val general = repo.searchMice("653")
        assertEquals(3, general.size)
        assertEquals(setOf(m1.id, m2.id, m3.id), general.map { it.id }.toSet())
    }

    @Test
    fun testH_reopeningDatabasePreservesAndDistinguishesBothMice() = runBlocking {
        val m1 = repo.saveMouse(
            Mouse(id = "", toeId = "653", gender = MouseGender.M, cageId = "A1", litterId = "101", genotype = "WT"),
            isNew = true
        )
        val m2 = repo.saveMouse(
            Mouse(id = "", toeId = "653", gender = MouseGender.F, cageId = "B1", litterId = "205", genotype = "F/+"),
            isNew = true
        )

        // Simulate app restart by closing and reopening Room DB from disk
        db.close()
        db = openDb(dbFile)
        repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, ColonyBackupStore(db, File(dbFile.absolutePath + ".files")))

        val reloaded = repo.searchMiceByToeId("653")
        assertEquals(2, reloaded.size)

        val r1 = reloaded.first { it.id == m1.id }
        val r2 = reloaded.first { it.id == m2.id }
        assertEquals("A1", r1.cageId)
        assertEquals("101", r1.litterId)
        assertEquals("B1", r2.cageId)
        assertEquals("205", r2.litterId)

        // Allocate next internal ID after restart to confirm nextMouseSeq survived restart
        val m3 = repo.saveMouse(Mouse(id = "", toeId = "653", cageId = "C1"), isNew = true)
        assertNotEquals(m1.id, m3.id)
        assertNotEquals(m2.id, m3.id)
    }

    @Test
    fun testI_batchImportDuplicateToeIdsCreatesSeparateMiceWithoutMerging() = runBlocking {
        val existing = repo.getMiceSnapshot()
        val existingInternalIds = existing.map { it.id }
        val existingToeIds = existing.map { it.toeId }.filter { it.isNotBlank() }

        val rows = listOf(
            ImportRowLike(mouseId = "", toeId = "653", gender = "M", cageId = "A1", genotype = "WT"),
            ImportRowLike(mouseId = "", toeId = "653", gender = "F", cageId = "B1", genotype = "F/+"),
            ImportRowLike(mouseId = "", toeId = "", gender = "Unknown", cageId = "A1", genotype = "待鉴定")
        )

        val validation = ImportValidator.validateImportBatch(
            rows = rows,
            existingMouseIds = existingInternalIds,
            existingToeIds = existingToeIds,
            autoPrefixWithCage = false,
            overwriteByInternalId = false
        )
        assertEquals(0, validation.errorCount)
        assertEquals(listOf("653"), validation.duplicateToeIds)
        assertTrue(validation.rows.all { it.errors.isEmpty() })

        val summary = repo.batchImportMice(rows, autoPrefixWithCage = false, overwrite = false)
        assertEquals(3, summary.importedCount)
        assertEquals(0, summary.updatedCount)

        val matches653 = repo.searchMiceByToeId("653")
        assertEquals(2, matches653.size)
        assertNotEquals(matches653[0].id, matches653[1].id)
        assertEquals(setOf("A1", "B1"), matches653.map { it.cageId }.toSet())
    }

    @Test
    fun testJ_aiAgentRequiresDisambiguationForDuplicateToeIdAndResolvesByMouseId() = runBlocking {
        val m1 = repo.saveMouse(
            Mouse(id = "", toeId = "653", gender = MouseGender.M, cageId = "A1", litterId = "101"),
            isNew = true
        )
        val m2 = repo.saveMouse(
            Mouse(id = "", toeId = "653", gender = MouseGender.F, cageId = "A2", litterId = "202"),
            isNew = true
        )

        val parser = MouseAiParser()
        val snapshot = repo.getMiceSnapshot()

        val parsed = parser.parseWithRuleEngine("把653换到B1")
        val checked = parser.resolveActionAmbiguities(parsed, snapshot)

        // Must require clarification and block auto-execution
        assertTrue(checked.hasClarificationNeeded)
        assertTrue(checked.actions.single().needsClarification)
        assertTrue(checked.actions.single().clarificationPrompt.contains("653"))

        val blockedResult = repo.executeConfirmation(checked)
        assertTrue(blockedResult.summary.contains("待澄清") || blockedResult.summary.contains("未执行"))

        val afterBlocked = repo.getMiceSnapshot()
        assertEquals("A1", afterBlocked.first { it.id == m1.id }.cageId)
        assertEquals("A2", afterBlocked.first { it.id == m2.id }.cageId)

        // User disambiguates explicitly by selecting m1's internal mouseId
        val resolvedConf = parser.resolvePendingActionCandidate(
            conf = checked,
            actionId = checked.actions.single().id,
            queryRef = "653",
            chosenMouseId = m1.id,
            mice = afterBlocked
        )
        assertFalse(resolvedConf.hasClarificationNeeded)
        assertFalse(resolvedConf.actions.single().needsClarification)

        repo.executeConfirmation(resolvedConf)

        val afterResolved = repo.getMiceSnapshot()
        assertEquals("B1", afterResolved.first { it.id == m1.id }.cageId)
        assertEquals("A2", afterResolved.first { it.id == m2.id }.cageId)
    }

    @Test
    fun testK_roomMigration2To3PreservesDataAndRemapsForeignKeys() = runBlocking {
        val migFile = File(context.filesDir, "room_mig_v2_${UUID.randomUUID()}.db")
        try {
            // 1. Create an authentic Room v2 SQLite database with legacy IDs & canonical IDs
            val helper = object : SQLiteOpenHelper(context, migFile.absolutePath, null, 2) {
                override fun onCreate(sqldb: SQLiteDatabase) {
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS facility_zones (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, code TEXT NOT NULL, description TEXT NOT NULL, color TEXT NOT NULL, isDefault INTEGER NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS facility_racks (id TEXT NOT NULL PRIMARY KEY, code TEXT NOT NULL, name TEXT NOT NULL, zone TEXT NOT NULL, type TEXT NOT NULL, capacity INTEGER NOT NULL, description TEXT NOT NULL, sortOrder INTEGER NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS cages (id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, zone TEXT NOT NULL, capacity INTEGER NOT NULL, notes TEXT NOT NULL, rackCode TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS mice (id TEXT NOT NULL PRIMARY KEY, gender TEXT NOT NULL, strain TEXT NOT NULL, genotype TEXT NOT NULL, cageId TEXT NOT NULL, origin TEXT NOT NULL, birthDate TEXT NOT NULL, litterId TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS litters (id TEXT NOT NULL PRIMARY KEY, cageId TEXT NOT NULL, birthCount INTEGER NOT NULL, birthDate TEXT NOT NULL, sireId TEXT NOT NULL, damId TEXT NOT NULL, deadCount INTEGER NOT NULL, notes TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS genotype_tests (id TEXT NOT NULL PRIMARY KEY, mouseId TEXT NOT NULL, locus1 TEXT NOT NULL, locus2 TEXT NOT NULL, combinedGenotype TEXT NOT NULL, phase TEXT NOT NULL, samplingDate TEXT NOT NULL, testDate TEXT NOT NULL, recommendation TEXT NOT NULL, originalGenotype TEXT NOT NULL, comparisonStatus TEXT NOT NULL, operator TEXT NOT NULL, notes TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS tissue_samplings (id TEXT NOT NULL PRIMARY KEY, mouseIdsJson TEXT NOT NULL, tissueSite TEXT NOT NULL, experimentName TEXT NOT NULL, samplingDate TEXT NOT NULL, operator TEXT NOT NULL, notes TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS cage_change_sheets (id TEXT NOT NULL PRIMARY KEY, rackCode TEXT NOT NULL, room TEXT NOT NULL, groupLabel TEXT NOT NULL, weekNo INTEGER NOT NULL, year INTEGER NOT NULL, dateStart TEXT NOT NULL, dateEnd TEXT NOT NULL, weekday TEXT NOT NULL, litterStart TEXT NOT NULL, operator TEXT NOT NULL, reviewer TEXT NOT NULL, notes TEXT NOT NULL, recordsJson TEXT NOT NULL, status TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL, changeLogJson TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS pending_confirmations (id TEXT NOT NULL PRIMARY KEY, originalPrompt TEXT NOT NULL, parsedSummary TEXT NOT NULL, actionsJson TEXT NOT NULL, hasClarificationNeeded INTEGER NOT NULL, status TEXT NOT NULL, createdAt TEXT NOT NULL, parseSource TEXT NOT NULL, modelUsed TEXT NOT NULL, fallbackReason TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS audit_logs (id TEXT NOT NULL PRIMARY KEY, timestamp TEXT NOT NULL, eventType TEXT NOT NULL, targetMiceJson TEXT NOT NULL, targetCage TEXT NOT NULL, targetLitter TEXT NOT NULL, details TEXT NOT NULL, operatorPrompt TEXT NOT NULL, status TEXT NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS primer_loci (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, description TEXT NOT NULL, systemType TEXT NOT NULL, forwardPrimer TEXT NOT NULL, reversePrimer TEXT NOT NULL, reversePrimer2 TEXT NOT NULL, tm REAL NOT NULL, wtBand TEXT NOT NULL, mutBand TEXT NOT NULL, creBand TEXT NOT NULL, isCustom INTEGER NOT NULL)"
                    )
                    sqldb.execSQL(
                        "CREATE TABLE IF NOT EXISTS system_settings (id INTEGER NOT NULL PRIMARY KEY, defaultZone TEXT NOT NULL, defaultOperator TEXT NOT NULL, rackOrderJson TEXT NOT NULL, cageOrderJson TEXT NOT NULL, pinnedMouseIdsJson TEXT NOT NULL)"
                    )

                    sqldb.execSQL("INSERT INTO cages VALUES ('A1','普通笼','104副楼二楼鼠房',5,'','2')")
                    sqldb.execSQL("INSERT INTO system_settings VALUES (1,'104副楼二楼鼠房','实验员','[]','[]','[\"653\",\"M-2026-0241\"]')")
                    // Canonical internal ID in v2 + legacy raw toe ID in v2
                    sqldb.execSQL("INSERT INTO mice VALUES ('M-2026-0241','F','C57BL/6J','WT','A1','本所繁育','2026-01-01','10','存活','','2026-01-01','2026-01-01')")
                    sqldb.execSQL("INSERT INTO mice VALUES ('653','M','C57BL/6J','F/+','A1','本所繁育','2026-01-02','10','存活','','2026-01-02','2026-01-02')")
                    sqldb.execSQL("INSERT INTO litters VALUES ('10','A1',4,'2026-02-01','653','M-2026-0241',0,'')")
                    sqldb.execSQL("INSERT INTO genotype_tests VALUES ('GT-1','653','L1','','F/+','result_completed','2026-01-15','2026-01-16','keep','待鉴定','match','员','')")
                    sqldb.execSQL("INSERT INTO tissue_samplings VALUES ('TS-1','[\"653\",\"M-2026-0241\"]','tail','exp','2026-01-20','员','')")
                    sqldb.execSQL("INSERT INTO audit_logs VALUES ('LOG-1','2026-01-20T00:00:00','TEST','[\"653\"]','A1','10','legacy','','SUCCESS')")
                }

                override fun onUpgrade(sqldb: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }
            helper.writableDatabase.close()
            helper.close()

            // 2. Open via Room v3 running MIGRATION_2_3
            val migDb = openDb(migFile)
            try {
                val migDao = migDb.colonyDao()
                val migMice = migDao.getMice()
                assertEquals(2, migMice.size)

                val canonicalKept = migMice.first { it.id == "M-2026-0241" }
                assertEquals("0241", canonicalKept.toeId)

                val promoted = migMice.first { it.toeId == "653" }
                assertTrue(isInternalMouseId(promoted.id))
                assertNotEquals("653", promoted.id)

                val tests = migDao.getGenotypeTests()
                assertEquals(promoted.id, tests.single().mouseId)

                val litters = migDao.getLitters()
                assertEquals(promoted.id, litters.single().sireId)
                assertEquals("M-2026-0241", litters.single().damId)

                val samplings = migDao.getTissueSamplings()
                assertTrue(samplings.single().mouseIdsJson.contains(promoted.id))
                assertTrue(samplings.single().mouseIdsJson.contains("M-2026-0241"))

                val settings = migDao.getSettings()!!
                assertTrue(settings.nextMouseSeq >= 243L)
                assertTrue(settings.pinnedMouseIdsJson.contains(promoted.id))

                // Confirm duplicate toeId can now be saved alongside migrated mice (no UNIQUE index)
                val migRepo = ColonyRepository(migDao, migDb.genotypingDao(), migDb, ColonyBackupStore(migDb, File(migFile.absolutePath + ".files")))
                val dup653 = migRepo.saveMouse(Mouse(id = "", toeId = "653", cageId = "A1"), isNew = true)
                assertNotEquals(promoted.id, dup653.id)
                assertEquals(2, migRepo.searchMiceByToeId("653").size)
            } finally {
                migDb.close()
            }
        } finally {
            migFile.delete()
            File("${migFile.absolutePath}-wal").delete()
            File("${migFile.absolutePath}-shm").delete()
        }
    }

    @Test
    fun testL_legacyJsonBackupMigrationPreservesDuplicatesAndFlagsAmbiguousRefs() = runBlocking {
        val legacyJson = """
            {
              "cages": [
                { "id": "A1", "type": "普通笼", "zone": "104副楼二楼鼠房", "capacity": 5 },
                { "id": "B1", "type": "普通笼", "zone": "104副楼二楼鼠房", "capacity": 5 }
              ],
              "mice": [
                { "id": "653", "gender": "M", "cageId": "A1", "genotype": "WT" },
                { "id": "653", "toeId": "653", "gender": "F", "cageId": "B1", "genotype": "F/+" },
                { "id": "M-2026-000999", "toeId": "0999", "gender": "M", "cageId": "A1", "genotype": "Cre" }
              ],
              "genotypeTests": [
                { "id": "GT-AMB", "mouseId": "653", "combinedGenotype": "F/+" },
                { "id": "GT-OK", "mouseId": "M-2026-000999", "combinedGenotype": "Cre" }
              ]
            }
        """.trimIndent()

        // Dry run check
        val dryReport = repo.migrateLegacyJsonBackup(legacyJson, applyToDatabase = false)
        assertFalse(dryReport.validationPassed)
        assertEquals(3, dryReport.sourceMouseCount)
        assertEquals(3, dryReport.migratedMouseCount)
        assertEquals(1, dryReport.preservedInternalIds) // M-2026-000999 preserved
        assertEquals(2, dryReport.newlyAssignedInternalIds) // both "653" mice got distinct IDs
        assertTrue(dryReport.duplicateToeIdGroups.containsKey(toeKey("653")))
        assertEquals(2, dryReport.duplicateToeIdGroups[toeKey("653")]?.size)
        // Must NOT guess which 653 belongs to GT-AMB
        assertTrue(dryReport.anomalies.any { it.recordId == "GT-AMB" && it.candidateMouseIds.size == 2 })

        // Ambiguous references block the entire import; existing data stays intact.
        val before = repo.getMiceSnapshot()
        val beforeTests = db.colonyDao().getGenotypeTests()
        val rejected = repo.migrateLegacyJsonBackup(legacyJson, applyToDatabase = true)
        assertFalse(rejected.validationPassed)
        assertEquals(before, repo.getMiceSnapshot())
        assertEquals(beforeTests, db.colonyDao().getGenotypeTests())
        // Explicitly resolve the ambiguity in the fixture, then merge.
        val resolved = org.json.JSONObject(legacyJson)
        val tests = resolved.getJSONArray("genotypeTests")
        resolved.put("genotypeTests", org.json.JSONArray().put(tests.getJSONObject(1)))
        val priorToeCount = repo.searchMiceByToeId("653").size
        val applied = repo.migrateLegacyJsonBackup(resolved.toString(), applyToDatabase = true)
        assertTrue(applied.validationPassed)
        assertEquals(before.size + 3, repo.getMiceSnapshot().size)
        assertTrue(repo.getMiceSnapshot().containsAll(before))
        assertEquals(priorToeCount + 2, repo.searchMiceByToeId("653").size)
        assertTrue(db.colonyDao().getGenotypeTests().containsAll(beforeTests))
    }
}
