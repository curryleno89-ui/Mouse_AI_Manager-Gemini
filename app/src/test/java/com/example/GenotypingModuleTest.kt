package com.example

import android.content.Context
import com.example.data.*
import kotlinx.coroutines.flow.first
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AssayTypeOption
import com.example.data.ColonyBackupStore
import com.example.data.ColonyRepository
import com.example.data.GelInterpretationValidator
import com.example.data.Gene
import com.example.data.GeneAssayVersion
import com.example.data.GeneBandSpec
import com.example.data.GenotypeComboRule
import com.example.data.GenotypingStatuses
import com.example.data.InferenceStatus
import com.example.data.InterpretationEntryInput
import com.example.data.Litter
import com.example.data.MachineGelPreset
import com.example.data.MixOverrideInput
import com.example.data.Mouse
import com.example.data.MouseGender
import com.example.data.MouseLabDatabase
import com.example.data.MouseStatus
import com.example.data.PCRLaneMapping
import com.example.data.PCRTaskEntity
import com.example.data.parseCalcJson
import com.example.data.calcToJson
import com.example.data.GenotypingSheetFormatter
import com.example.data.ParentalInheritanceEngine
import com.example.data.PcrMixCalculator
import com.example.data.PcrProgramFormatter
import com.example.data.PcrProgramStage
import com.example.data.PcrRecipeHelper
import com.example.data.PcrRecipeIngredient
import com.example.data.PcrStageKind
import com.example.data.PcrSystemTag
import com.example.data.PcrTempStep
import com.example.data.PrimerSpec
import com.example.data.SeedData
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
class GenotypingModuleTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var db: MouseLabDatabase
    private lateinit var repo: ColonyRepository

    @Test fun hundredMiceGroupedSelectionAndIndependentProjects() {
        val genes = listOf("A", "B", "C").map { Gene(it, it, currentVersionId = "v$it") }
        val mice = (1..100).map { Mouse("M$it", "001", litterId = "L${(it - 1) / 10}", strainId = "abc") }
        val colony = ColonySnapshot(mice = mice, genes = genes,
            geneAssayVersions = genes.map { GeneAssayVersion(it.currentVersionId, it.id) },
            settings = SystemSettings(strainLibraryJson = Strains.encode(listOf(Strain("abc", "ABC", genes = genes.map { it.id })))))
        val ids = mice.map { it.id }.toSet()
        val plans = colony.planMice(ids)
        val all = PlanSelection.defaults(plans)
        assertEquals(100, all.mice.size)
        assertEquals(300, all.candidates(plans).size)
        val four = plans.groupBy { it.litter }.values.take(4).flatten().map { it.id }.toSet()
        val forty = all.select(ids, false).select(four, true)
        assertEquals(120, forty.candidates(plans).size)
        assertEquals(60, forty.invert(ids).mice.size)
        val two = forty.choose(four.map { MouseLocus(it, "B") }.toSet(), false)
        val oneLess = two.choose(setOf(MouseLocus("M1", "C")), false)
        val actual = oneLess.candidates(plans) - oneLess.excluded
        assertEquals(79, actual.size)
        assertTrue(MouseLocus("M1", "A") in actual)
        assertFalse(MouseLocus("M1", "C") in actual)
        assertEquals(300, PlanSelection.defaults(plans).candidates(plans).size)
    }

    @Test fun configuredParentsAndExceptionsRemainIndependent() {
        val (genes, versions) = SeedData.defaultGenesAndVersions()
        val parents = listOf("s", "d").map { Mouse(it, genotype = "Villin-Cre -/-") }
        val colony = ColonySnapshot(genes = genes, geneAssayVersions = versions,
            mice = parents + listOf(Mouse("a", litterId = "L1"), Mouse("b", strainId = "ac-24"),
                Mouse("c"), Mouse("d1", strainId = "ac-16", strain = "ErbB4-flox")),
            litters = listOf(Litter("L1", sireId = "s", damId = "d")))
        val ids = setOf("a", "b", "c", "d1")
        val plans = colony.planMice(ids)
        assertEquals(InferenceStatus.THEORETICAL_KNOWN, plans.first().references.single().inferenceStatus)
        assertEquals(setOf(MouseLocus("a", "gene_villin_cre"), MouseLocus("b", "gene_erbb4_flox")),
            PlanSelection.defaults(plans).candidates(plans))
        assertTrue(plans.takeLast(2).all { it.issues.isNotEmpty() })
        assertEquals(LocusState.NONE, plans[1].state("gene_villin_cre"))
        val manual = PlanSelection.defaults(plans).manual(MouseLocus("c", "gene_villin_cre"), true)
        assertEquals(3, manual.candidates(plans).size)
        assertTrue(colony.copy(geneAssayVersions = emptyList()).planMice(ids).all { it.pending.isEmpty() })
    }

    @Test fun planPersistsOnlyChosenPairsAndRechecksBeforeWrite() = runBlocking {
        val g = repo.genotyping!!
        val a = repo.saveMouse(Mouse("", "001", MouseGender.M, "CKO", cageId = "E1"), isNew = true)
        val b = repo.saveMouse(Mouse("", "001", MouseGender.F, "Villin-Cre", cageId = "E2"), isNew = true)
        val ids = setOf(a.id, b.id)
        val plans = repo.colonyFlow.first().planMice(ids)
        val erb = "gene_erbb4_flox"
        val cre = "gene_villin_cre"
        val selection = PlanSelection.defaults(plans).choose(setOf(MouseLocus(a.id, cre)), false)
        suspend fun submit() = g.createPlannedBatch("", "", "", "tester", "", "synthetic", plans, selection)
        val (batch, samples) = submit()
        assertEquals(listOf(listOf(erb), listOf(cre)), samples.map { it.recommendedGeneIds })
        assertTrue(runCatching { submit() }.isFailure)
        assertEquals(1, db.genotypingDao().getBatches().size)
        assertTrue(runCatching { g.createPcrTask(batch.id, "", erb, samples.map { it.id }, 25) }.isFailure)
        val remaining = repo.colonyFlow.first().planMice(ids)
        assertEquals(setOf(MouseLocus(a.id, cre)), PlanSelection.defaults(remaining).candidates(remaining))
        assertEquals(LocusState.ACTIVE, remaining.first().state(erb))
        val beforeChange = repo.colonyFlow.first()
        val original = beforeChange.genes.first { it.id == erb }
        val pinned = beforeChange.geneAssayVersions.first { it.id == original.currentVersionId }
        g.saveGeneAndVersion(original, pinned.copy(versionLabel = "updated"))
        val task = g.createPcrTask(batch.id, "", erb, listOf(samples.first().id), 25)
        assertEquals(pinned.id, task.assayVersionId)
        g.saveInterpretations(task.id, listOf(InterpretationEntryInput(samples.first().id, 1, resultValue = "F/+")))
        assertEquals(LocusState.AWAITING, repo.colonyFlow.first().planMice(ids).first().state(erb))
        assertEquals("待鉴定", repo.getMiceSnapshot().first { it.id == a.id }.genotype)
        assertEquals(1, g.confirmBatchResults(batch.id, acceptConflicts = false).confirmedCount)
        assertEquals(GenotypingStatuses.SUMMARY_PARTIAL,
            db.genotypingDao().getConfirmationsForBatch(batch.id).first { it.mouseId == a.id }.summaryStatus)
        val after = repo.colonyFlow.first().planMice(ids)
        assertEquals(LocusState.DONE, after.first().state(erb))
        assertEquals(setOf(cre), after.first().pending)
        val repeat = PlanSelection(emptySet()).manual(MouseLocus(a.id, erb), true)
        g.createPlannedBatch("", "", "", "tester", "", "repeat", after, repeat)
        assertEquals(LocusState.ACTIVE, repo.colonyFlow.first().planMice(ids).first().state(erb))
        assertTrue(db.genotypingDao().getConfirmationsForBatch(batch.id).any { it.confirmed })
        assertTrue(db.colonyDao().getAuditLogs().any { it.id == "PLAN-${batch.id}" })
    }

    @Test fun customParentProjectAndNonResultsDoNotBecomeConfirmed() {
        val gene = Gene("x", "Marker-X", currentVersionId = "vx")
        val m = Mouse("m", litterId = "L5")
        val sample = GenotypingSample(id = "sample", batchId = "b", mouseId = m.id, recommendedGeneIds = listOf("x"))
        val data = ColonySnapshot(mice = listOf(m, Mouse("s", genotype = "Marker-X value")),
            genes = listOf(gene), geneAssayVersions = listOf(GeneAssayVersion("vx", "x")),
            litters = listOf(Litter("L5", sireId = "s")))
        val ids = setOf(m.id)
        assertEquals(setOf("x"), data.planMice(ids).single().pending)
        fun state(value: String): LocusState {
            val record = PCRInterpretation(batchId = "b", sampleId = sample.id, mouseId = m.id,
                geneName = gene.name, geneId = gene.id, resultValue = value)
            return data.copy(genotypingSamples = listOf(sample), genotypingBatches = listOf(GenotypingBatch("b")),
                pcrInterpretations = listOf(record)).planMice(ids).single().state("x")
        }
        assertEquals(LocusState.REVIEW, state("待复核"))
        assertEquals(LocusState.PENDING, state("未检测"))
        assertEquals(LocusState.AWAITING, state("阴性"))
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = File(context.filesDir, "genotyping_test_${UUID.randomUUID()}.db")
        db = openDb(dbFile)
        repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, ColonyBackupStore(db, File(dbFile.absolutePath + ".files")))
        runBlocking {
            repo.ensureSeeded()
        }
    }

    @After
    fun tearDown() {
        if (this::db.isInitialized) db.close()
        if (this::dbFile.isInitialized && dbFile.exists()) dbFile.delete()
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
    fun test01_parentalInheritanceInferenceIndependentAndDeterministic() = runBlocking {
        val (genes, versions) = SeedData.defaultGenesAndVersions()
        val versionsById = versions.associateBy { it.id }

        // Case A: ErbB4-flox F/+; Villin-Cre -/- x ErbB4-flox F/F; Villin-Cre -/-
        val sireA = repo.saveMouse(Mouse("", "A1", MouseGender.M, "ErbB4-flox", "ErbB4-flox F/F; Villin-Cre -/-", "E1"), isNew = true)
        val damA = repo.saveMouse(Mouse("", "A2", MouseGender.F, "ErbB4-flox", "ErbB4-flox F/+; Villin-Cre -/-", "E1"), isNew = true)
        repo.upsertLitter(Litter(id = "L900", cageId = "E1", birthCount = 3, birthDate = "2026-03-01", sireId = sireA.id, damId = damA.id))
        val pupA = repo.saveMouse(Mouse("", "9001", MouseGender.M, "ErbB4-flox", "待鉴定", "E3", litterId = "L900"), isNew = true)

        val allMice = repo.getMiceSnapshot()
        val litters = db.colonyDao().getLitters().map { it.toDomain({ "" }, 0) }

        val inferA = ParentalInheritanceEngine.inferForMouse(pupA, allMice, litters, genes, versionsById)
        val erbb4A = inferA.first { it.geneId == "gene_erbb4_flox" }
        val villinA = inferA.first { it.geneId == "gene_villin_cre" }

        assertEquals(InferenceStatus.RECOMMENDED, erbb4A.inferenceStatus)
        assertTrue(erbb4A.requiresPcr)
        assertEquals(listOf("F/F", "F/+"), erbb4A.theoreticalOutcomes)

        assertEquals(InferenceStatus.THEORETICAL_KNOWN, villinA.inferenceStatus)
        assertTrue(villinA.requiresPcr)
        assertTrue(villinA.selectedForTest)
        assertEquals(listOf("Cre-/-"), villinA.theoreticalOutcomes)

        // Case B: Pure Villin-Cre cross MUST NOT recommend or mix ErbB4-flox
        val sireB = repo.saveMouse(Mouse("", "B1", MouseGender.M, "Villin-Cre", "Villin-Cre +/-", "B2"), isNew = true)
        val damB = repo.saveMouse(Mouse("", "B2", MouseGender.F, "Villin-Cre", "Villin-Cre -/-", "B2"), isNew = true)
        repo.upsertLitter(Litter(id = "L901", cageId = "B2", birthCount = 4, birthDate = "2026-03-02", sireId = sireB.id, damId = damB.id))
        val pupB = repo.saveMouse(Mouse("", "9002", MouseGender.F, "Villin-Cre", "待鉴定", "B2", litterId = "L901"), isNew = true)

        val allMice2 = repo.getMiceSnapshot()
        val litters2 = db.colonyDao().getLitters().map { it.toDomain({ "" }, 0) }
        val inferB = ParentalInheritanceEngine.inferForMouse(pupB, allMice2, litters2, genes, versionsById)
        assertTrue(inferB.any { it.geneId == "gene_villin_cre" && it.inferenceStatus == InferenceStatus.RECOMMENDED })
        assertTrue(inferB.none { it.geneId == "gene_erbb4_flox" })

        // Case C: Missing parental info -> UNDETERMINED, never mutates Mouse.genotype
        val pupC = repo.saveMouse(Mouse("", "9003", MouseGender.M, "ErbB4-flox", "待鉴定", "E3", litterId = ""), isNew = true)
        val inferC = ParentalInheritanceEngine.inferForMouse(pupC, repo.getMiceSnapshot(), litters2, genes, versionsById)
        assertTrue(inferC.any { it.inferenceStatus == InferenceStatus.UNDETERMINED })
        assertEquals("待鉴定", repo.getMiceSnapshot().first { it.id == pupC.id }.genotype)
    }

    @Test
    fun test02_sampleNumberingMonotonicPerBatchAndDuplicateToeIdIsolation() = runBlocking {
        val g = repo.genotyping!!
        // Two mice sharing identical toeId "653"
        val m1 = repo.saveMouse(Mouse("", "653", MouseGender.M, "ErbB4-flox", "待鉴定", "E1"), isNew = true)
        val m2 = repo.saveMouse(Mouse("", "653", MouseGender.F, "ErbB4-flox", "待鉴定", "E2"), isNew = true)
        val m3 = repo.saveMouse(Mouse("", "654", MouseGender.M, "ErbB4-flox", "待鉴定", "E3"), isNew = true)
        val m4 = repo.saveMouse(Mouse("", "655", MouseGender.F, "ErbB4-flox", "待鉴定", "E3"), isNew = true)

        val (batch1, samples1) = g.createBatchWithSamples(
            name = "Batch 1",
            selectedMouseIds = listOf(m1.id, m2.id, m3.id),
            selectedGeneIds = listOf("gene_erbb4_flox"),
            inferences = emptyList()
        )
        assertEquals(listOf(1, 2, 3), samples1.map { it.sampleNumber })
        assertEquals(m1.id, samples1[0].mouseId)
        assertEquals(m2.id, samples1[1].mouseId)
        assertNotEquals(samples1[0].mouseId, samples1[1].mouseId)

        // Batch 2 also starts from sampleNumber = 1
        val (_, samples2) = g.createBatchWithSamples(
            name = "Batch 2",
            selectedMouseIds = listOf(m1.id, m4.id),
            selectedGeneIds = listOf("gene_villin_cre"),
            inferences = emptyList()
        )
        assertEquals(listOf(1, 2), samples2.map { it.sampleNumber })

        // Removing sample #2 in batch 1 MUST NOT renumber #1 or #3
        g.removeSampleFromBatch(batch1.id, samples1[1].id)
        val afterRemove = db.genotypingDao().getSamplesForBatch(batch1.id).map { it.toDomain() }
        assertEquals(listOf(1, 3), afterRemove.map { it.sampleNumber })

        // Appending m4 to batch 1 allocates #4 (never reuses #2)
        val appended = g.addSamplesToBatch(batch1.id, listOf(m4.id))
        assertEquals(4, appended.single().sampleNumber)
    }

    @Test
    fun test03_pcrMixCalculations25And27WellsWithOverridesAndVersionSnapshots() = runBlocking {
        // S = 0 blocked
        val zero = PcrMixCalculator.calculateSummary(0, 25)
        assertFalse(zero.isValid)

        // Exact formula verification table for 25-well (P=23) and 27-well (P=25)
        val expected25 = listOf(
            1 to listOf(1, 1, 1, 1, 4),
            10 to listOf(1, 1, 1, 2, 14),
            20 to listOf(1, 1, 1, 3, 25),
            23 to listOf(1, 1, 1, 3, 28),
            24 to listOf(2, 2, 2, 3, 31),
            25 to listOf(2, 2, 2, 3, 32),
            30 to listOf(2, 2, 2, 4, 38),
            50 to listOf(3, 3, 3, 6, 62)
        )
        expected25.forEach { (s, tuple) ->
            val c = PcrMixCalculator.calculateSummary(s, 25)
            assertTrue("S=$s should be valid", c.isValid)
            assertEquals(23, c.samplesPerRow)
            assertEquals(tuple[0], c.rowsNeeded)
            assertEquals(tuple[1], c.positiveControls)
            assertEquals(tuple[2], c.negativeControls)
            assertEquals(tuple[3], c.lossReactions)
            assertEquals(0, c.ladderLanes)
            assertEquals(2, c.formulaVersion)
            assertEquals(tuple[4], c.totalReactions)
        }

        val expected27 = listOf(
            1 to listOf(1, 1, 1, 1, 4),
            24 to listOf(1, 1, 1, 3, 29),
            25 to listOf(1, 1, 1, 3, 30),
            30 to listOf(2, 2, 2, 4, 38),
            50 to listOf(2, 2, 2, 6, 60)
        )
        expected27.forEach { (s, tuple) ->
            val c = PcrMixCalculator.calculateSummary(s, 27)
            assertTrue(c.isValid)
            assertEquals(25, c.samplesPerRow)
            assertEquals(tuple[0], c.rowsNeeded)
            assertEquals(tuple[1], c.positiveControls)
            assertEquals(tuple[2], c.negativeControls)
            assertEquals(tuple[3], c.lossReactions)
            assertEquals(0, c.ladderLanes)
            assertEquals(tuple[4], c.totalReactions)
        }

        // Common Master Mix vs Independent separation + manual override + immutable gene version snapshot
        val g = repo.genotyping!!
        val mice = (1..24).map { idx ->
            repo.saveMouse(Mouse("", "T$idx", MouseGender.M, "ErbB4-flox", "待鉴定", "E1"), isNew = true)
        }
        val (batch, samples) = g.createBatchWithSamples(
            name = "PCR Mix Test",
            selectedMouseIds = mice.map { it.id },
            selectedGeneIds = listOf("gene_erbb4_flox"),
            inferences = emptyList()
        )
        val task = g.createPcrTask(
            batchId = batch.id,
            name = "ErbB4 24 samples",
            geneId = "gene_erbb4_flox",
            sampleIds = samples.map { it.id },
            gelFormatWells = 25
        )
        // S=24, H=25 -> R=2, Pos=2, Neg=2, loss=3, N_total=31
        assertEquals(31, task.calculation.totalReactions)
        val taqLine = task.recipeSnapshot.items.first { it.name.contains("Taq") }
        val dnaLine = task.recipeSnapshot.items.first { it.name.contains("DNA") }
        assertTrue(taqLine.isCommonMasterMix)
        assertEquals(310.0, taqLine.calculatedVolumeUl, 0.01) // 10 * 31
        assertFalse(dnaLine.isCommonMasterMix)
        assertEquals(28, dnaLine.reactionMultiplier) // 24 + 2 + 2 independent tubes

        // Override actual volume without overwriting calculatedVolumeUl
        val overridden = g.recalculateOrOverridePcrTask(
            taskId = task.id,
            overrides = mapOf(taqLine.name to MixOverrideInput(325.0, "多配 1.5 管防挂壁", "陈博士"))
        )!!
        val ovTaq = overridden.recipeSnapshot.items.first { it.name == taqLine.name }
        assertEquals(310.0, ovTaq.calculatedVolumeUl, 0.01)
        assertEquals(325.0, ovTaq.actualVolumeUl, 0.01)
        assertEquals("多配 1.5 管防挂壁", ovTaq.overrideReason)

        // Edit gene in library -> creates v2, historical task retains v1 snapshot
        val oldGene = db.genotypingDao().getGenes().first { it.id == "gene_erbb4_flox" }.toDomain()
        val oldVer = db.genotypingDao().getVersionsForGene(oldGene.id).first().toDomain()
        g.saveGeneAndVersion(
            oldGene,
            oldVer.copy(
                versionLabel = "v2.0 新引物",
                expectedBands = listOf(GeneBandSpec("flox", 510), GeneBandSpec("WT", 363)),
                recipeItems = listOf(PcrRecipeIngredient("2× Taq Master Mix", 12.5, "μL", true))
            ),
            createNewVersion = true
        )
        val reloadedTask = db.genotypingDao().getTaskById(task.id)!!.toDomain()
        assertEquals(oldVer.id, reloadedTask.assayVersionId)
        assertTrue(reloadedTask.recipeSnapshot.expectedBandsSummary.contains("500 bp"))
    }

    @Test
    fun test04_gelInterpretationValidationRevisionsAndAlignmentPersistence() = runBlocking {
        val g = repo.genotyping!!
        val m1 = repo.saveMouse(Mouse("", "101", MouseGender.M, "ErbB4-flox", "待鉴定", "E1"), isNew = true)
        val m2 = repo.saveMouse(Mouse("", "102", MouseGender.F, "ErbB4-flox", "待鉴定", "E1"), isNew = true)
        val m3 = repo.saveMouse(Mouse("", "103", MouseGender.M, "ErbB4-flox", "待鉴定", "E1"), isNew = true)

        val (batch, samples) = g.createBatchWithSamples(
            name = "Gel Test",
            selectedMouseIds = listOf(m1.id, m2.id, m3.id),
            selectedGeneIds = listOf("gene_erbb4_flox"),
            inferences = emptyList()
        )
        val task = g.createPcrTask(batch.id, "ErbB4 Run", "gene_erbb4_flox", samples.map { it.id }, 25)

        // Add two multi-row gels with custom alignment parameters
        val gel1 = g.addGelImage(task.id, "/tmp/gel1.jpg", 1920, 1080, MachineGelPreset.LAB_25_WELL, lanesPerRow = 25, rowCount = 2)
        g.addGelImage(task.id, "/tmp/gel2.jpg", 1280, 720, MachineGelPreset.LAB_27_WELL, lanesPerRow = 27, rowCount = 1)
        g.updateGelViewerState(gel1.copy(zoomScale = 1.65f, horizontalAdjust = 0.12f, verticalAdjust = -0.08f, overlayOffsetX = 14f, overlayOffsetY = -6f, showOverlay = false))

        // Custom non-sequential lane order + control + empty lanes
        val customMappings = listOf(
            PCRLaneMapping("lm1", gel1.id, task.id, 1, GenotypingStatuses.LANE_LADDER, null, null, true),
            PCRLaneMapping("lm2", gel1.id, task.id, 2, GenotypingStatuses.LANE_SAMPLE, samples[2].id, 3, true),
            PCRLaneMapping("lm3", gel1.id, task.id, 3, GenotypingStatuses.LANE_EMPTY, null, null, true),
            PCRLaneMapping("lm4", gel1.id, task.id, 4, GenotypingStatuses.LANE_SAMPLE, samples[0].id, 1, true),
            PCRLaneMapping("lm5", gel1.id, task.id, 5, GenotypingStatuses.LANE_POS_CTRL, null, null, true),
            PCRLaneMapping("lm6", gel1.id, task.id, 6, GenotypingStatuses.LANE_NEG_CTRL, null, null, true)
        )
        g.saveLaneMappings(gel1.id, customMappings)

        // Validator catches missing sample (#2) and conflicting/out-of-range sample
        val parsedBucket = GelInterpretationValidator.parseBucketSampleNumbers("1, 3, 99")
        assertEquals(listOf(1, 3, 99), parsedBucket.first)
        val conflictReport = GelInterpretationValidator.validateTask(
            task = task,
            samples = samples,
            gels = listOf(gel1),
            laneMappings = customMappings,
            interpretations = listOf(
                com.example.data.PCRInterpretation("i1", task.id, batch.id, samples[0].id, 1, m1.id, task.geneId, task.geneName, gel1.id, 4, "F/F"),
                com.example.data.PCRInterpretation("i2", task.id, batch.id, samples[0].id, 1, m1.id, task.geneId, task.geneName, gel1.id, 4, "F/+")
            )
        )
        assertTrue(conflictReport.hasBlockingErrors)

        // Save valid interpretation v1 (including non-genotype status for #3) -> v2 edit preserves history
        g.saveInterpretations(
            task.id,
            listOf(
                InterpretationEntryInput(samples[0].id, 1, gel1.id, 4, "F/F", false),
                InterpretationEntryInput(samples[1].id, 2, gel1.id, null, "F/+", false),
                InterpretationEntryInput(samples[2].id, 3, gel1.id, 2, GenotypingStatuses.NON_GENO_WEAK_REVIEW, true, "需补跑")
            )
        )
        // Before confirmation, Mouse.genotype & status must stay untouched!
        assertEquals("待鉴定", repo.getMiceSnapshot().first { it.id == m1.id }.genotype)
        assertEquals(MouseStatus.ALIVE, repo.getMiceSnapshot().first { it.id == m3.id }.status)

        // Edit #1 from F/F to F/+ -> creates v2 while preserving v1 in revisions
        g.saveInterpretations(
            task.id,
            listOf(InterpretationEntryInput(samples[0].id, 1, gel1.id, 4, "F/+", false, "复看修正"))
        )
        val savedInterp1 = db.genotypingDao().getInterpretationsForTask(task.id).first { it.sampleNumber == 1 }.toDomain()
        assertEquals(2, savedInterp1.version)
        assertEquals(listOf("F/F", "F/+"), savedInterp1.revisions.map { it.resultValue })

        // Close & reopen DB -> verify alignment & mappings persist
        db.close()
        db = openDb(dbFile)
        val reopenedGel = db.genotypingDao().getGelImagesForTask(task.id).first { it.id == gel1.id }.toDomain()
        assertEquals(1.65f, reopenedGel.zoomScale, 0.001f)
        assertEquals(0.12f, reopenedGel.horizontalAdjust, 0.001f)
        assertEquals(14f, reopenedGel.overlayOffsetX, 0.001f)
        assertFalse(reopenedGel.showOverlay)
        assertEquals(2, reopenedGel.rowCount)
        val reopenedMappings = db.genotypingDao().getLaneMappingsForGel(gel1.id).map { it.toDomain() }
        assertEquals(3, reopenedMappings.first { it.laneNumber == 2 }.sampleNumber)
    }

    @Test
    fun test05_confirmationPartialCompletionConflictWarningAndDualIdSafety() = runBlocking {
        val g = repo.genotyping!!
        // Two mice with same toeId "653", one already has conflicting ErbB4-flox genotype
        val mDup1 = repo.saveMouse(Mouse("", "653", MouseGender.M, "ErbB4-flox", "待鉴定", "E1"), isNew = true)
        val mDup2 = repo.saveMouse(Mouse("", "653", MouseGender.F, "ErbB4-flox", "ErbB4-flox F/F; Villin-Cre -/-", "E2"), isNew = true)

        val (batch, samples) = g.createBatchWithSamples(
            name = "Dual Locus Batch",
            selectedMouseIds = listOf(mDup1.id, mDup2.id),
            selectedGeneIds = listOf("gene_erbb4_flox", "gene_villin_cre"),
            inferences = emptyList()
        )
        val taskErb = g.createPcrTask(batch.id, "ErbB4", "gene_erbb4_flox", samples.map { it.id }, 25)
        val taskCre = g.createPcrTask(batch.id, "VillinCre", "gene_villin_cre", samples.map { it.id }, 25)

        // A non-result cannot confirm or rewrite a previous genotype, even if the flag is absent.
        val unchanged = repo.getMiceSnapshot().first { it.id == mDup2.id }
        g.saveInterpretations(taskErb.id, listOf(
            InterpretationEntryInput(samples[1].id, 2, "", null, GenotypingStatuses.NON_GENO_FAILED, false)))
        assertEquals(0, g.confirmBatchResults(batch.id, acceptConflicts = true).confirmedCount)
        assertEquals(unchanged, repo.getMiceSnapshot().first { it.id == mDup2.id })

        // mDup1 only completed ErbB4-flox (Villin-Cre is 未检测) -> partial completion!
        // mDup2 gets ErbB4-flox F/+ -> conflicts with existing ErbB4-flox F/F!
        g.saveInterpretations(
            taskErb.id,
            listOf(
                InterpretationEntryInput(samples[0].id, 1, "", null, "F/+", false),
                InterpretationEntryInput(samples[1].id, 2, "", null, "F/+", false)
            )
        )
        g.saveInterpretations(
            taskCre.id,
            listOf(
                InterpretationEntryInput(samples[0].id, 1, "", null, GenotypingStatuses.NON_GENO_NOT_TESTED, true),
                InterpretationEntryInput(samples[1].id, 2, "", null, "Cre+/-", false)
            )
        )

        val previews = g.buildConfirmationPreviews(batch.id)
        val prev1 = previews.first { it.mouseId == mDup1.id }
        val prev2 = previews.first { it.mouseId == mDup2.id }

        assertEquals(GenotypingStatuses.SUMMARY_PARTIAL, prev1.summaryStatus)
        assertEquals("ErbB4-flox F/+", prev1.afterGenotype) // Must NOT label Villin-Cre as negative!
        assertFalse(prev1.hasConflict)

        assertEquals(GenotypingStatuses.SUMMARY_COMPLETE, prev2.summaryStatus)
        assertTrue(prev2.hasConflict)

        // Confirming without acceptConflicts MUST stop and report conflict warning for mDup2
        val blocked = g.confirmBatchResults(batch.id, acceptConflicts = false)
        assertEquals(1, blocked.conflictWarnings.size)
        assertEquals(mDup2.id, blocked.conflictWarnings.single().mouseId)
        assertEquals("待鉴定", repo.getMiceSnapshot().first { it.id == mDup1.id }.genotype)

        // Confirm only mDup1 -> partial completion writes ErbB4-flox F/+ cleanly without touching mDup2
        val res1 = g.confirmBatchResults(batch.id, targetMouseIds = setOf(mDup1.id), acceptConflicts = false)
        assertEquals(1, res1.confirmedCount)
        assertEquals(1, res1.partialCount)
        assertEquals("ErbB4-flox F/+", repo.getMiceSnapshot().first { it.id == mDup1.id }.genotype)
        assertEquals("ErbB4-flox F/F; Villin-Cre -/-", repo.getMiceSnapshot().first { it.id == mDup2.id }.genotype)

        // Explicit conflict acceptance updates mDup2 accurately without cross-contamination
        val res2 = g.confirmBatchResults(batch.id, targetMouseIds = setOf(mDup2.id), acceptConflicts = true)
        assertEquals(1, res2.confirmedCount)
        assertEquals("ErbB4-flox F/+; Villin-Cre +/-", repo.getMiceSnapshot().first { it.id == mDup2.id }.genotype)
    }

    @Test
    fun test06_roomMigration3To4PreservesExistingDataAndEnablesGenotypingTables() = runBlocking {
        db.close()
        val migFile = File(context.filesDir, "mig_v3_v4_${UUID.randomUUID()}.db")
        try {
            val helper = object : SQLiteOpenHelper(context, migFile.absolutePath, null, 3) {
                override fun onCreate(sqldb: SQLiteDatabase) {
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS facility_zones (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, code TEXT NOT NULL, description TEXT NOT NULL, color TEXT NOT NULL, isDefault INTEGER NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS facility_racks (id TEXT NOT NULL PRIMARY KEY, code TEXT NOT NULL, name TEXT NOT NULL, zone TEXT NOT NULL, type TEXT NOT NULL, capacity INTEGER NOT NULL, description TEXT NOT NULL, sortOrder INTEGER NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS cages (id TEXT NOT NULL PRIMARY KEY, type TEXT NOT NULL, zone TEXT NOT NULL, capacity INTEGER NOT NULL, notes TEXT NOT NULL, rackCode TEXT NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS mice (id TEXT NOT NULL PRIMARY KEY, toeId TEXT NOT NULL, gender TEXT NOT NULL, strain TEXT NOT NULL, genotype TEXT NOT NULL, cageId TEXT NOT NULL, origin TEXT NOT NULL, birthDate TEXT NOT NULL, litterId TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL)")
                    sqldb.execSQL("CREATE INDEX IF NOT EXISTS index_mice_toeId ON mice(toeId)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS litters (id TEXT NOT NULL PRIMARY KEY, cageId TEXT NOT NULL, birthCount INTEGER NOT NULL, birthDate TEXT NOT NULL, sireId TEXT NOT NULL, damId TEXT NOT NULL, deadCount INTEGER NOT NULL, notes TEXT NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS genotype_tests (id TEXT NOT NULL PRIMARY KEY, mouseId TEXT NOT NULL, locus1 TEXT NOT NULL, locus2 TEXT NOT NULL, combinedGenotype TEXT NOT NULL, phase TEXT NOT NULL, samplingDate TEXT NOT NULL, testDate TEXT NOT NULL, recommendation TEXT NOT NULL, originalGenotype TEXT NOT NULL, comparisonStatus TEXT NOT NULL, operator TEXT NOT NULL, notes TEXT NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS tissue_samplings (id TEXT NOT NULL PRIMARY KEY, mouseIdsJson TEXT NOT NULL, tissueSite TEXT NOT NULL, experimentName TEXT NOT NULL, samplingDate TEXT NOT NULL, operator TEXT NOT NULL, notes TEXT NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS cage_change_sheets (id TEXT NOT NULL PRIMARY KEY, rackCode TEXT NOT NULL, room TEXT NOT NULL, groupLabel TEXT NOT NULL, weekNo INTEGER NOT NULL, year INTEGER NOT NULL, dateStart TEXT NOT NULL, dateEnd TEXT NOT NULL, weekday TEXT NOT NULL, litterStart TEXT NOT NULL, operator TEXT NOT NULL, reviewer TEXT NOT NULL, notes TEXT NOT NULL, recordsJson TEXT NOT NULL, status TEXT NOT NULL, createdAt TEXT NOT NULL, updatedAt TEXT NOT NULL, changeLogJson TEXT NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS pending_confirmations (id TEXT NOT NULL PRIMARY KEY, originalPrompt TEXT NOT NULL, parsedSummary TEXT NOT NULL, actionsJson TEXT NOT NULL, hasClarificationNeeded INTEGER NOT NULL, status TEXT NOT NULL, createdAt TEXT NOT NULL, parseSource TEXT NOT NULL, modelUsed TEXT NOT NULL, fallbackReason TEXT NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS audit_logs (id TEXT NOT NULL PRIMARY KEY, timestamp TEXT NOT NULL, eventType TEXT NOT NULL, targetMiceJson TEXT NOT NULL, targetCage TEXT NOT NULL, targetLitter TEXT NOT NULL, details TEXT NOT NULL, operatorPrompt TEXT NOT NULL, status TEXT NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS primer_loci (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, description TEXT NOT NULL, systemType TEXT NOT NULL, forwardPrimer TEXT NOT NULL, reversePrimer TEXT NOT NULL, reversePrimer2 TEXT NOT NULL, tm REAL NOT NULL, wtBand TEXT NOT NULL, mutBand TEXT NOT NULL, creBand TEXT NOT NULL, isCustom INTEGER NOT NULL)")
                    sqldb.execSQL("CREATE TABLE IF NOT EXISTS system_settings (id INTEGER NOT NULL PRIMARY KEY, defaultZone TEXT NOT NULL, defaultOperator TEXT NOT NULL, rackOrderJson TEXT NOT NULL, cageOrderJson TEXT NOT NULL, pinnedMouseIdsJson TEXT NOT NULL, nextMouseSeq INTEGER NOT NULL)")

                    sqldb.execSQL("INSERT INTO cages VALUES ('E1','繁育笼','104副楼二楼鼠房',5,'','1')")
                    sqldb.execSQL("INSERT INTO mice VALUES ('M-2026-000101','0101','公','ErbB4-flox','待鉴定','E1','本所繁育','2026-01-10','240','存活','','2026-01-10','2026-01-10')")
                    sqldb.execSQL("INSERT INTO system_settings VALUES (1,'104副楼二楼鼠房','实验员','[]','[]','[]',102)")
                }

                override fun onUpgrade(sqldb: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }
            helper.writableDatabase.close()
            helper.close()

            val migDb = openDb(migFile)
            try {
                val migRepo = ColonyRepository(migDb.colonyDao(), migDb.genotypingDao(), migDb, ColonyBackupStore(migDb, File(migFile.absolutePath + ".files")))
                migRepo.ensureSeeded()
                val preserved = migRepo.getMiceSnapshot().single()
                assertEquals("M-2026-000101", preserved.id)
                assertEquals("0101", preserved.toeId)
                assertTrue(migDb.genotypingDao().getGenes().any { it.shortName == "ErbB4-flox" })
                assertTrue(migDb.genotypingDao().getGenes().any { it.shortName == "Villin-Cre" })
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
    fun test07_assayTypeOptionsCustomOtherAndLegacyNormalizationPersistence() = runBlocking {
        assertEquals(AssayTypeOption.MULTIPLEX_PCR.label to "", AssayTypeOption.normalizeLegacy("三引物多重 PCR"))
        assertEquals(AssayTypeOption.TARGET_PLUS_CONTROL.label to "", AssayTypeOption.normalizeLegacy("内参双对引物PCR"))
        assertEquals(AssayTypeOption.SINGLE_PCR.label to "", AssayTypeOption.normalizeLegacy("常规 PCR"))
        assertEquals(AssayTypeOption.OTHER.label to "HRM高分辨熔解", AssayTypeOption.normalizeLegacy("HRM高分辨熔解"))

        val g = repo.genotyping!!
        val (savedOther, _) = g.saveGeneAndVersion(
            gene = Gene(
                name = "Test-HRM",
                shortName = "Test-HRM",
                assayType = AssayTypeOption.OTHER.label,
                customAssayTypeName = "HRM 熔解曲线"
            ),
            versionDraft = GeneAssayVersion(versionLabel = "v1.0"),
            createNewVersion = true
        )
        val (savedDual, _) = g.saveGeneAndVersion(
            gene = Gene(
                name = "Dual-Target",
                shortName = "Dual-Target",
                assayType = AssayTypeOption.TARGET_PLUS_CONTROL.label
            ),
            versionDraft = GeneAssayVersion(versionLabel = "v1.0"),
            createNewVersion = true
        )

        val reloaded = db.genotypingDao().getGenes().map { it.toDomain() }
        val otherReloaded = reloaded.first { it.id == savedOther.id }
        val dualReloaded = reloaded.first { it.id == savedDual.id }

        assertEquals("HRM 熔解曲线", otherReloaded.effectiveAssayTypeDisplay())
        assertFalse(otherReloaded.isDualSystem())
        assertTrue(dualReloaded.isDualSystem())
        assertEquals(2, dualReloaded.effectiveAssayTypeOption().systemCount)
    }

    @Test
    fun test08_structuredPcrProgramStagesCopyAndLegacyPreservation() = runBlocking {
        val stages = listOf(
            PcrProgramStage("st1", "预变性", PcrStageKind.INITIAL_DENATURE, 1, listOf(PcrTempStep("sp1", 1, 95.0, 3, "min"))),
            PcrProgramStage(
                "st2",
                "循环扩增",
                PcrStageKind.CYCLING,
                35,
                listOf(
                    PcrTempStep("sp2", 1, 95.0, 30, "s"),
                    PcrTempStep("sp3", 2, 60.0, 30, "s"),
                    PcrTempStep("sp4", 3, 72.0, 30, "s")
                )
            ),
            PcrProgramStage("st3", "终延伸", PcrStageKind.FINAL_EXTENSION, 1, listOf(PcrTempStep("sp5", 1, 72.0, 5, "min"))),
            PcrProgramStage("st4", "保温", PcrStageKind.HOLD, 1, listOf(PcrTempStep("sp6", 1, 4.0, 0, "∞")))
        )
        val preview = PcrProgramFormatter.toPreviewRows(stages)
        assertEquals(6, preview.size)
        assertEquals("35 次", preview[1].cyclesText)
        assertEquals("无限保温", preview[5].durationText)

        val copied = PcrProgramFormatter.duplicateWithFreshIds(stages)
        assertEquals(4, copied.size)
        assertNotEquals(stages[0].id, copied[0].id)
        assertEquals(35, copied[1].cycles)

        val (parsedBad, okBad) = PcrProgramFormatter.tryParseLegacyProgram("非标准升降温梯度曲线 98C->55C")
        assertFalse(okBad)
        assertTrue(parsedBad.isEmpty())

        val g = repo.genotyping!!
        val (savedGene, savedVer) = g.saveGeneAndVersion(
            gene = Gene(name = "Custom-Prog", shortName = "Custom-Prog", assayType = AssayTypeOption.SINGLE_PCR.label),
            versionDraft = GeneAssayVersion(
                versionLabel = "v1.0",
                pcrProgram = PcrProgramFormatter.toReadableText(stages),
                programStages = stages,
                recipeItems = listOf(PcrRecipeIngredient("PCR Mix", 10.0, "μL", true))
            ),
            createNewVersion = true
        )
        val mouse = repo.saveMouse(Mouse("", "801", MouseGender.M, "Custom-Prog", "待鉴定", "E1"), isNew = true)
        val (batch, samples) = g.createBatchWithSamples(
            name = "Prog Snapshot Batch",
            selectedMouseIds = listOf(mouse.id),
            selectedGeneIds = listOf(savedGene.id),
            inferences = emptyList()
        )
        val task = g.createPcrTask(batch.id, "Custom Run", savedGene.id, samples.map { it.id }, 25)
        assertEquals(4, task.recipeSnapshot.programStages.size)

        // Update gene program to v2 -> historical task snapshot keeps v1 stages
        g.saveGeneAndVersion(
            gene = savedGene,
            versionDraft = savedVer.copy(
                versionLabel = "v2.0",
                programStages = listOf(PcrProgramStage("st_v2", "预变性", PcrStageKind.INITIAL_DENATURE, 1, listOf(PcrTempStep("sp_v2", 1, 98.0, 2, "min"))))
            ),
            createNewVersion = true
        )
        val reloadedTask = db.genotypingDao().getTaskById(task.id)!!.toDomain()
        assertEquals(4, reloadedTask.recipeSnapshot.programStages.size)
        assertEquals(35, reloadedTask.recipeSnapshot.programStages[1].cycles)
    }

    @Test
    fun test09_expectedBandsOptionalBpAndComboRulesEvaluation() {
        val optionalBand = GeneBandSpec(label = "Cre", sizeBp = null, shouldAppear = true)
        val sizedBand = GeneBandSpec(label = "内参", sizeBp = 324, shouldAppear = true)
        assertEquals("Cre", optionalBand.formattedLabel())
        assertEquals("内参: 324 bp", sizedBand.formattedLabel())

        val version = GeneAssayVersion(
            expectedBands = listOf(optionalBand, sizedBand),
            genotypeRules = listOf(
                GenotypeComboRule("r1", "转基因阳性(Cre+/-)", mapOf("Cre" to true, "内参" to true)),
                GenotypeComboRule("r2", "野生型阴性(Cre-/-)", mapOf("Cre" to false, "内参" to true))
            )
        )

        assertEquals(GenotypingStatuses.NON_GENO_ANOMALY_REVIEW, version.evaluateBandCombination(mapOf("内参" to true)))
        assertEquals(GenotypingStatuses.NON_GENO_ANOMALY_REVIEW, version.evaluateBandCombination(emptyMap()))
        val single = version.copy(expectedBands = listOf(optionalBand),
            genotypeRules = listOf(GenotypeComboRule("missing", "阴性", mapOf("Cre" to false))))
        assertEquals(GenotypingStatuses.NON_GENO_ANOMALY_REVIEW, single.evaluateBandCombination(emptyMap()))
        assertEquals(GenotypingStatuses.NON_GENO_ANOMALY_REVIEW, single.evaluateBandCombination(mapOf("Cre" to false)))
        assertEquals("转基因阳性(Cre+/-)", version.evaluateBandCombination(mapOf("Cre" to true, "内参" to true)))
        assertEquals("野生型阴性(Cre-/-)", version.evaluateBandCombination(mapOf("Cre" to false, "内参" to true)))
        // Cre band present without internal control -> anomaly/review
        assertEquals(GenotypingStatuses.NON_GENO_ANOMALY_REVIEW, version.evaluateBandCombination(mapOf("Cre" to true, "内参" to false)))
        // All bands absent -> NEVER infer negative automatically! Must return 异常组合/待复核
        assertEquals(GenotypingStatuses.NON_GENO_ANOMALY_REVIEW, version.evaluateBandCombination(mapOf("Cre" to false, "内参" to false)))
    }

    @Test
    fun test10_reactionBalance20UlAutoWaterAndExistingRecipePreservation() = runBlocking {
        val primers = PcrRecipeHelper.createDefaultNewGenePrimers() // F=1.0, R=1.0
        val components = PcrRecipeHelper.createDefaultNewGeneComponents() // Mix=10.0, DNA=2.0
        val okBalance = PcrRecipeHelper.evaluateBalance(20.0, components, primers)
        assertFalse(okBalance.isOverVolume)
        assertEquals(6.0, okBalance.autoWaterUl, 0.01)

        val assembled = PcrRecipeHelper.assembleFullRecipeItems(20.0, components, primers, autoCalcWater = true)
        val waterLine = assembled.first { PcrRecipeHelper.isWaterName(it.name) }
        val dnaLine = assembled.first { it.name.contains("DNA") }
        assertEquals(6.0, waterLine.singleRxnVolumeUl, 0.01)
        assertTrue(waterLine.isCommonMasterMix)
        assertFalse(dnaLine.isCommonMasterMix)

        // Over-volume check: sum = 14.0 uL in a 12.0 uL system -> negative ddH2O -> error
        val badBalance = PcrRecipeHelper.evaluateBalance(12.0, components, primers)
        assertTrue(badBalance.isOverVolume)
        assertTrue(badBalance.autoWaterUl < 0.0)
        assertTrue(!badBalance.errorMessage.isNullOrBlank())

        // Existing saved gene with autoCalcWater = false preserves its custom recipe untouched
        val erbb4Ver = db.genotypingDao().getVersionsForGene("gene_erbb4_flox").first().toDomain()
        assertFalse(erbb4Ver.autoCalcWater)
        assertEquals(erbb4Ver.recipeItems, erbb4Ver.effectiveRecipeItems())
    }

    @Test
    fun test11_dualSystemPcrTaskMasterMixAndControlOverrides() = runBlocking {
        val g = repo.genotyping!!
        val primaryPrimers = listOf(
            PrimerSpec("p1", "Target-F", "F", "", 1.0, PcrSystemTag.PRIMARY),
            PrimerSpec("p2", "Target-R", "R", "", 1.0, PcrSystemTag.PRIMARY)
        )
        val controlPrimers = listOf(
            PrimerSpec("c1", "Ctrl-F", "F", "", 0.8, PcrSystemTag.CONTROL),
            PrimerSpec("c2", "Ctrl-R", "R", "", 0.8, PcrSystemTag.CONTROL)
        )
        val primaryItems = PcrRecipeHelper.assembleFullRecipeItems(
            20.0,
            listOf(
                PcrRecipeIngredient("PCR Mix", 10.0, "μL", true),
                PcrRecipeIngredient("DNA 模板", 2.0, "μL", false)
            ),
            primaryPrimers,
            autoCalcWater = true
        )
        val controlItems = PcrRecipeHelper.assembleFullRecipeItems(
            20.0,
            listOf(
                PcrRecipeIngredient("WT 内参 Mix", 10.0, "μL", true),
                PcrRecipeIngredient("DNA 模板", 2.0, "μL", false)
            ),
            controlPrimers,
            autoCalcWater = true
        )
        val (dualGene, _) = g.saveGeneAndVersion(
            gene = Gene(name = "Cre-Dual", shortName = "Cre-Dual", assayType = AssayTypeOption.TARGET_PLUS_CONTROL.label),
            versionDraft = GeneAssayVersion(
                versionLabel = "v1.0",
                primers = primaryPrimers,
                recipeItems = primaryItems,
                totalVolumeUl = 20.0,
                autoCalcWater = true,
                controlPrimers = controlPrimers,
                controlRecipeItems = controlItems,
                controlTotalVolumeUl = 20.0,
                controlAutoCalcWater = true,
                controlProgramStages = listOf(
                    PcrProgramStage("cs1", "预变性", PcrStageKind.INITIAL_DENATURE, 1, listOf(PcrTempStep("csp1", 1, 94.0, 3, "min")))
                )
            ),
            createNewVersion = true
        )

        val mice = (1..10).map { idx ->
            repo.saveMouse(Mouse("", "D$idx", MouseGender.M, "Cre-Dual", "待鉴定", "E1"), isNew = true)
        }
        val (batch, samples) = g.createBatchWithSamples(
            name = "Dual System Batch",
            selectedMouseIds = mice.map { it.id },
            selectedGeneIds = listOf(dualGene.id),
            inferences = emptyList()
        )
        val task = g.createPcrTask(batch.id, "Dual Task", dualGene.id, samples.map { it.id }, 25)
        // S=10, H=25 -> Pos=1, Neg=1, loss=2, N_total=14, indep tubes=12
        assertEquals(14, task.calculation.totalReactions)
        val ctrlSnap = task.controlRecipeSnapshot!!
        assertEquals(1, ctrlSnap.programStages.size)
        val ctrlMix = ctrlSnap.items.first { it.name == "WT 内参 Mix" }
        val ctrlWater = ctrlSnap.items.first { PcrRecipeHelper.isWaterName(it.name) }
        val ctrlDna = ctrlSnap.items.first { it.name == "DNA 模板" }
        assertEquals(140.0, ctrlMix.calculatedVolumeUl, 0.01) // 10.0 * 14
        assertEquals(89.6, ctrlWater.calculatedVolumeUl, 0.01) // 6.4 * 14
        assertEquals(24.0, ctrlDna.calculatedVolumeUl, 0.01) // 2.0 * 12

        // Override only WT Control mix using "CONTROL::" prefix
        val updated = g.recalculateOrOverridePcrTask(
            taskId = task.id,
            overrides = mapOf("CONTROL::WT 内参 Mix" to MixOverrideInput(136.0, "内参补半管防损耗", "实验员"))
        )!!
        val primaryMix = updated.recipeSnapshot.items.first { it.name == "PCR Mix" }
        val updatedCtrlMix = updated.controlRecipeSnapshot!!.items.first { it.name == "WT 内参 Mix" }
        assertFalse(primaryMix.isOverridden)
        assertTrue(updatedCtrlMix.isOverridden)
        assertEquals(140.0, updatedCtrlMix.calculatedVolumeUl, 0.01)
        assertEquals(136.0, updatedCtrlMix.actualVolumeUl, 0.01)
    }

    @Test
    fun pcrLossRoundingBoundaryAndVersionedSnapshotRoundTrip() {
        val exactlyTen = PcrMixCalculator.calculateSummary(8, 25)
        val eleven = PcrMixCalculator.calculateSummary(9, 25)
        assertEquals(1, exactlyTen.lossReactions)
        assertEquals(11, exactlyTen.totalReactions)
        assertEquals(2, eleven.lossReactions)
        assertEquals(13, eleven.totalReactions)
        assertEquals(eleven, parseCalcJson(calcToJson(eleven)))
        val legacy = parseCalcJson("""{"gelFormatWells":25,"sampleCount":10,"rowsNeeded":1,"positiveControls":1,"negativeControls":1,"ladderLanes":1,"totalReactions":13,"isValid":true}""")
        assertEquals(1, legacy.formulaVersion)
        assertEquals(13, legacy.totalReactions)
        assertEquals(1, legacy.ladderLanes)
        assertEquals(0, legacy.lossReactions)
        assertEquals(legacy, parseCalcJson(calcToJson(legacy)))
    }

    @Test
    fun historicalPcrTaskIsNotRecalculatedWhenEditingNotesOrOverride() = runBlocking {
        val g = repo.genotyping!!
        val mice = (1..10).map { idx ->
            repo.saveMouse(Mouse("", "H$idx", MouseGender.M, "ErbB4-flox", "待鉴定", "E1"), isNew = true)
        }
        val (batch, samples) = g.createBatchWithSamples(
            name = "Historical PCR", selectedMouseIds = mice.map { it.id },
            selectedGeneIds = listOf("gene_erbb4_flox"), inferences = emptyList()
        )
        val task = g.createPcrTask(batch.id, "Historical task", "gene_erbb4_flox", samples.map { it.id }, 25)
        val legacyCalc = task.calculation.copy(formulaVersion = 1, lossReactions = 0, ladderLanes = 1, totalReactions = 13)
        val oldItems = task.recipeSnapshot.items.map { line ->
            val mult = if (line.isCommonMasterMix) 13 else 12
            val vol = line.singleRxnVolumeUl * mult
            line.copy(reactionMultiplier = mult, calculatedVolumeUl = vol, actualVolumeUl = vol)
        }
        val legacy = task.copy(calculation = legacyCalc, recipeSnapshot = task.recipeSnapshot.copy(items = oldItems))
        db.genotypingDao().upsertTask(PCRTaskEntity.fromDomain(legacy))
        val after = g.recalculateOrOverridePcrTask(legacy.id, notes = "保存历史记录")!!
        assertEquals(legacyCalc, after.calculation)
        assertEquals(oldItems, after.recipeSnapshot.items)
        val line = oldItems.first { it.isCommonMasterMix }
        val overridden = g.recalculateOrOverridePcrTask(legacy.id,
            overrides = mapOf(line.name to MixOverrideInput(line.calculatedVolumeUl + 2, "手工补量", "实验员")))!!
        assertEquals(1, overridden.calculation.formulaVersion)
        assertEquals(13, overridden.calculation.totalReactions)
        assertEquals(line.calculatedVolumeUl, overridden.recipeSnapshot.items.first { it.name == line.name }.calculatedVolumeUl, 0.001)
        assertTrue(GenotypingSheetFormatter.buildPcrMixCsv(batch, overridden, samples).contains("历史公式v1"))
        // Explicitly changing the layout upgrades the calculation to the new formula.
        val recalculated = g.recalculateOrOverridePcrTask(legacy.id, gelFormatWells = 27)!!
        assertEquals(2, recalculated.calculation.formulaVersion)
        assertEquals(14, recalculated.calculation.totalReactions)
        assertEquals(2, recalculated.calculation.lossReactions)
    }

    @Test fun invalidManualInterpretationCannotPartiallyWriteOrChangeMouse() = runBlocking {
        val service = repo.genotyping!!
        val first = repo.saveMouse(Mouse(toeId = "r1", cageId = "A1"), true)
        val second = repo.saveMouse(Mouse(toeId = "r2", cageId = "A1"), true)
        val (batch, samples) = service.createBatchWithSamples(name = "validation", selectedMouseIds = listOf(first.id, second.id),
            selectedGeneIds = listOf("gene_erbb4_flox"))
        val task = service.createPcrTask(batch.id, "subset", "gene_erbb4_flox", listOf(samples.first().id), 25)
        val before = db.colonyDao().getMice()
        assertTrue(runCatching {
            service.saveInterpretations(task.id, listOf(
                InterpretationEntryInput(samples[0].id, samples[0].sampleNumber, "", null, "F/F", false),
                InterpretationEntryInput(samples[1].id, samples[1].sampleNumber, "", null, "F/+", false)
            ))
        }.isFailure)
        assertTrue(db.genotypingDao().getInterpretationsForTask(task.id).isEmpty())
        assertEquals(before, db.colonyDao().getMice())
        assertTrue(runCatching { service.batchMarkSamplesClipped(listOf(samples.first().id, "missing"), GenotypingStatuses.CLIP_CLIPPED) }.isFailure)
        assertEquals(GenotypingStatuses.CLIP_UNCLIPPED, db.genotypingDao().getSampleById(samples.first().id)?.clipStatus)
    }

}
