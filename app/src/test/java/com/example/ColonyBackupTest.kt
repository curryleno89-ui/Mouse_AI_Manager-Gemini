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

    @Test fun zoneCatalogAndStableLinksSurviveZipAndMove(): Unit = runBlocking {
        val catalog = Strains.defaults
        assertEquals(31, catalog.count { "zone_ac" in it.zones })
        assertEquals(setOf("ErbB4-flox", "Villin-Cre"), catalog.filter { it.zones.size == 2 }.map { it.name }.toSet())
        assertFalse(catalog.single { it.name == "SKO" }.zones.contains("zone_ac"))
        val combo = catalog.single { it.name == "CKO" }
        assertEquals(2, combo.genes.distinct().size)
        val mouse = repo.saveMouse(Mouse(toeId = "002", strain = combo.name, strainId = combo.id, genotype = "原文"), true)
        val other = repo.saveMouse(Mouse(toeId = "002"), true)
        assertNotEquals(mouse.id, other.id)
        val target = db.colonyDao().getCages().first { it.zone == "动物中心" }
        repo.updateMouseFields(mouse.id, cageId = CageIdentity.explicit(target.id))
        val changed = combo.copy(enabled = false, name = "组合旧名")
        repo.saveStrain(combo, changed)
        val archive = File(root, "catalog.zip")
        backup.exportZip(archive)
        repo.saveStrain(changed, combo)
        repo.restoreFullBackupFile(archive)
        val saved = requireNotNull(db.colonyDao().getMouseById(mouse.id))
        assertEquals(listOf(combo.id, combo.name, "原文", target.id), listOf(saved.strainId, saved.strain, saved.genotype, saved.cageId))
        assertTrue(changed in Strains.decode(db.colonyDao().getSettings()!!.strainLibraryJson))
    }

    @Test fun recommendationsRequireExplicitLinksAndActiveVersions() {
        val combo = Strains.defaults.single { it.id == "cko" }
        val snapshot = ColonySnapshot(
            mice = listOf(Mouse(id = "one", strain = combo.name), Mouse(id = "two", strainId = combo.id)),
            genes = combo.genes.map { Gene(id = it, currentVersionId = "v-$it") },
            geneAssayVersions = combo.genes.map { GeneAssayVersion(id = "v-$it", geneId = it) }
        )
        assertTrue(snapshot.linkedGenes(setOf("one")).isEmpty())
        assertEquals(combo.genes.toSet(), snapshot.linkedGenes(setOf("two")))
        val inactive = snapshot.geneAssayVersions.map { it.copy(isActive = false) }
        assertTrue(snapshot.copy(geneAssayVersions = inactive).linkedGenes(setOf("two")).isEmpty())
    }

    @Test fun cageOverridesGlobalZoneAndMemoryIsSeparated() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val zones = SeedData.defaultZones()
        val cage = Cage(id = "C1", zone = zones.last().name)
        val snapshot = ColonySnapshot(zones = zones, cages = listOf(cage))
        val a = snapshot.entryZone("待分笼", zones.first().name)
        val b = snapshot.entryZone("@C1", zones.first().name)
        assertEquals(zones.first(), a)
        assertEquals(zones.last(), b)
        val one = com.example.ui.components.entryPreferences(context, a)
        val two = com.example.ui.components.entryPreferences(context, b)
        one.edit().putString("nextToe", EntryInput.nextToe("008")).apply()
        two.edit().putString("nextToe", EntryInput.nextToe("017")).apply()
        assertEquals("009", one.getString("nextToe", ""))
        assertEquals("018", two.getString("nextToe", ""))
    }

    @Test fun staleBoardLinkAndBrokenBackupAreRejected(): Unit = runBlocking {
        val mouse = repo.saveMouse(Mouse(toeId = "008", genotype = "历史"), true)
        val item = Strains.defaults.first()
        val edit = BoardBatchEdit(listOf(mouse), emptyList(), BoardBatchKind.STRAIN, value = item.name, strainId = item.id)
        repo.saveStrain(item, item.copy(enabled = false))
        assertTrue(runCatching { repo.applyBoardBatch(edit) }.isFailure)
        val broken = JSONObject(backup.export())
        broken.getJSONObject("tables").getJSONArray("mice").getJSONObject(0).put("strainId", "missing")
        assertTrue(runCatching { repo.restoreFullBackupJson(broken.toString()) }.isFailure)
        assertEquals("历史", db.colonyDao().getMouseById(mouse.id)?.genotype)
    }

    @Test fun classificationSurvivesJsonZipAndV7RestoresWithoutGuessing(): Unit = runBlocking {
        val m = repo.saveMouse(Mouse(toeId = "0007", purpose = "留种", lifeStage = "育成期", breedingRole = "候选种鼠", plannedExperiment = "项目甲",
            strain = "C57", strainId = "c57", genotype = "原始文本", cageId = "E1"), true)
        val json = backup.export()
        val zip = File(root, "classification.zip")
        backup.exportZip(zip)
        val old = JSONObject(json).put("schemaVersion", 7)
        old.getJSONObject("tables").getJSONArray("mice").let { rows ->
            repeat(rows.length()) { i ->
                rows.getJSONObject(i).remove("breedingRole")
                rows.getJSONObject(i).remove("plannedExperiment")
                rows.getJSONObject(i).remove("purpose")
                rows.getJSONObject(i).remove("lifeStage")
            }
        }
        repo.restoreFullBackupJson(old.toString())
        val migrated = requireNotNull(db.colonyDao().getMouseById(m.id))
        assertTrue(migrated.breedingRole.isEmpty() && migrated.plannedExperiment.isEmpty())
        assertEquals(listOf("", "", "c57", "原始文本", "0007"), listOf(migrated.purpose,
            migrated.lifeStage, migrated.strainId, migrated.genotype, migrated.toeId))
        repo.restoreFullBackupFile(zip)
        assertEquals(MouseEntity.fromDomain(m), db.colonyDao().getMouseById(m.id))
        repo.updateMouseFields(m.id, purpose = "", lifeStage = "")
        repo.restoreFullBackupJson(json)
        assertEquals(MouseEntity.fromDomain(m), db.colonyDao().getMouseById(m.id))
    }

    @Test fun importedClassificationIsOptionalAndRoundTripsFlatCsv() {
        val m = Mouse(toeId = "003", purpose = "项目甲", lifeStage = "观察期", breedingRole = "非繁殖", plannedExperiment = "项目乙")
        val csv = DataCenterExporter.buildFlatCsv(listOf(m), emptyList())
        val row = ImportValidator.parseCsvOrJsonImportRows(csv).single()
        assertEquals("项目甲", row.purpose)
        assertEquals("观察期", row.lifeStage)
        assertEquals("非繁殖", row.breedingRole)
        assertEquals("项目乙", row.plannedExperiment)
        assertEquals("", ImportValidator.parseCsvOrJsonImportRows("剪趾编号,性别\n003,M").single().purpose)
    }

    @Test fun v6JsonImportsUnmappedText(): Unit = runBlocking {
        val old = JSONObject(backup.export()).put("schemaVersion", 6)
        val tables = old.getJSONObject("tables")
        tables.getJSONArray("mice").let { a -> repeat(a.length()) { a.getJSONObject(it).remove("strainId") } }
        tables.getJSONArray("system_settings").getJSONObject(0).remove("strainLibraryJson")
        val before = db.colonyDao().getMice()
        repo.restoreFullBackupJson(old.toString())
        assertEquals(before, db.colonyDao().getMice())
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
        val frozen = tables.getJSONArray("system_settings").getJSONObject(0).getString("strainLibraryJson")
        assertTrue(frozen.isNotEmpty())
        assertEquals(Strains.defaults, Strains.decode(frozen))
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
        tables.getJSONArray("cages").let { arr -> repeat(arr.length()) { arr.getJSONObject(it).remove("label") } }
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
        tables.getJSONArray("cages").let { arr -> repeat(arr.length()) { arr.getJSONObject(it).remove("label") } }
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

    @Test fun v5FullBackupMigratesLabelsAndV6DuplicateCagesRoundTrip() = runBlocking {
        val dao = db.colonyDao()
        val old = JSONObject(backup.export()).put("schemaVersion", 5)
        old.getJSONObject("tables").getJSONArray("cages").let { arr -> repeat(arr.length()) { arr.getJSONObject(it).remove("label") } }
        val oldCages = dao.getCages()
        repo.restoreFullBackupJson(old.toString())
        assertEquals(oldCages, dao.getCages())
        val zone = dao.getSettings()!!.defaultZone
        val a = repo.createCage(Cage(id = "ZZ99", zone = zone, rackCode = "1"))
        val b = repo.createCage(Cage(id = "ZZ99", zone = zone, rackCode = "2"))
        val mouse = repo.saveMouse(Mouse(toeId = "scope", cageId = CageIdentity.explicit(b.id)), true)
        val json = backup.export()
        assertEquals(9, JSONObject(json).getInt("schemaVersion"))
        repo.restoreFullBackupJson(json)
        assertEquals(a.label, dao.getCageById(a.id)?.label)
        assertEquals(b.label, dao.getCageById(b.id)?.label)
        assertEquals(b.id, dao.getMouseById(mouse.id)?.cageId)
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

    @Test fun zipLargeGelRoundTripAndProtectionSnapshot() = runBlocking {
        val dir = File(root, "genotyping_gels").apply { mkdirs() }
        val source = File(dir, "large.jpg")
        // Larger than the old 24 MiB aggregate limit, created without a large byte allocation.
        source.outputStream().use { out ->
            val block = ByteArray(1024 * 1024) { (it % 251).toByte() }
            repeat(26) { out.write(block) }
        }
        db.genotypingDao().upsertGelImage(PCRGelImageEntity.fromDomain(
            PCRGelImage(id = "large", taskId = "task", imagePath = source.path)))
        val archive = File(root, "large.zip")
        assertTrue(runCatching { backup.export() }.isFailure)
        backup.exportZip(archive)
        assertTrue(backup.previewFile(archive).replacesDatabase)
        val snapshot = backup.saveProtectionSnapshot()
        assertTrue(snapshot.name.endsWith(".zip"))
        assertTrue(backup.previewFile(snapshot).replacesDatabase)
        val high = db.colonyDao().getSettings()!!.nextMouseSeq
        repo.restoreFullBackupFile(archive)
        val restored = File(db.genotypingDao().getGelImagesForTask("task").single().imagePath)
        assertNotEquals(source.path, restored.path)
        fun hash(file: File): List<Byte> {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(65536)
                while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
            }
            return digest.digest().toList()
        }
        assertEquals(source.length(), restored.length())
        assertEquals(hash(source), hash(restored))
        assertTrue(db.colonyDao().getSettings()!!.nextMouseSeq >= high)
        assertTrue(backup.listProtectionSnapshots().all { it.endsWith(".zip") })
    }

    @Test fun zipCorruptionAndUnknownEntryRejectBeforeSnapshotOrWrites() = runBlocking {
        val image = File(File(root, "genotyping_gels").apply { mkdirs() }, "small.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        db.genotypingDao().upsertGelImage(PCRGelImageEntity.fromDomain(PCRGelImage(id = "small", taskId = "task", imagePath = image.path)))
        val valid = File(root, "valid.zip")
        backup.exportZip(valid)
        val broken = File(root, "bad.zip")
        java.util.zip.ZipFile(valid).use { zip ->
            java.util.zip.ZipOutputStream(broken.outputStream()).use { out ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    out.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    if (entry.name.startsWith("images/")) out.write(byteArrayOf(4, 5, 6))
                    else zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
        val before = db.colonyDao().getMice()
        assertTrue(runCatching { backup.previewFile(broken) }.isFailure)
        assertTrue(runCatching { repo.restoreFullBackupFile(broken) }.isFailure)
        val unsafe = File(root, "unsafe.zip")
        java.util.zip.ZipOutputStream(unsafe.outputStream()).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("../escape"))
            zip.write(byteArrayOf(1)); zip.closeEntry()
        }
        assertTrue(runCatching { backup.previewFile(unsafe) }.isFailure)
        assertEquals(before, db.colonyDao().getMice())
        assertEquals(image.path, db.genotypingDao().getGelImagesForTask("task").single().imagePath)
        assertTrue(backup.listProtectionSnapshots().isEmpty())
        assertFalse(File(root.parentFile, "escape").exists())
    }

    @Test fun olderJsonSnapshotStillListedAndRestorableViaFile() = runBlocking {
        val old = File(File(root, "backup_snapshots").apply { mkdirs() }, "snapshot-legacy.json")
        old.writeText(backup.export())
        assertTrue(old.name in backup.listProtectionSnapshots())
        assertTrue(backup.previewFile(backup.protectionSnapshotFile(old.name)).replacesDatabase)
        repo.restoreFullBackupFile(old)
        assertTrue(old.exists())
        assertEquals(2, backup.listProtectionSnapshots().size)
    }

    @Test fun manualTissueSamplingUsesInternalIdsAndKeepsMouseAndGenotypesUnchanged() = runBlocking {
        val a = repo.saveMouse(Mouse(toeId = "same", cageId = "A1"), true)
        val b = repo.saveMouse(Mouse(toeId = "same", cageId = "A1"), true)
        val before = db.colonyDao().getMice()
        val tests = db.colonyDao().getGenotypeTests()
        val sampling = repo.registerTissueSampling(listOf(a.id, b.id), "结肠", "切片", "2026-12-22", "实验员", "记录")
        assertEquals(setOf(a.id, b.id), sampling.mouseIds.toSet())
        assertEquals(before, db.colonyDao().getMice())
        assertEquals(tests, db.colonyDao().getGenotypeTests())
        assertEquals("结肠", db.colonyDao().getTissueSamplings().single().tissueSite)
        assertTrue(runCatching { repo.registerTissueSampling(listOf(a.id, "missing"), "结肠", "", "2026-12-22", "", "") }.isFailure)
        assertTrue(runCatching { repo.registerTissueSampling(listOf(a.id), "结肠", "", "2026-02-30", "", "") }.isFailure)
        assertEquals(1, db.colonyDao().getTissueSamplings().size)
    }


    @Test fun snapshotRetentionKeepsNewestAndEnforcesCountAndByteBudget() {
        assertEquals(2, snapshotRetentionCount(listOf(4L, 3L, 3L, 1L), 30, 9L))
        assertEquals(1, snapshotRetentionCount(listOf(20L, 1L), 30, 9L))
        assertEquals(30, snapshotRetentionCount(List(50) { 1L }, 30, 100L))
        assertEquals(0, snapshotRetentionCount(emptyList(), 30, 100L))
    }

}
