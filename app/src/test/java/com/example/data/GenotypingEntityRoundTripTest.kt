package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class GenotypingEntityRoundTripTest {

    @Test
    fun assayVersionPreservesNestedConfiguration() {
        val source = GeneAssayVersion(
            id = "assay-v1",
            geneId = "gene-erbb4",
            versionLabel = "v1.2",
            primers = listOf(PrimerSpec(id = "p1", name = "Erbb4-F", direction = "F", sequence = "ACGT", volumeUl = 0.8)),
            expectedBands = listOf(GeneBandSpec("flox", 500), GeneBandSpec("WT", 363)),
            genotypeRules = listOf(GenotypeComboRule("rule1", "F/F", mapOf("flox" to true, "WT" to false))),
            recipeItems = listOf(PcrRecipeIngredient("2× Taq Mix", 10.0, "μL", true)),
            totalVolumeUl = 20.0,
            autoCalcWater = true,
            pcrProgram = "95℃ 5 min",
            programStages = listOf(PcrProgramStage("stage1", "变性", PcrStageKind.INITIAL_DENATURE, 1, listOf(PcrTempStep("step1", 1, 95.0, 5, "min")))),
            controlPrimers = listOf(PrimerSpec(id = "cp1", name = "Control-R", systemTag = PcrSystemTag.CONTROL)),
            controlRecipeItems = listOf(PcrRecipeIngredient("Control Mix", 8.0)),
            controlTotalVolumeUl = 15.0,
            controlAutoCalcWater = true,
            controlProgramStages = listOf(PcrProgramStage("control-stage", "循环", PcrStageKind.CYCLING, 35)),
            notes = "完整快照"
        )

        val restored = GeneAssayVersionEntity.fromDomain(source).toDomain()
        assertEquals(source, restored)
    }

    @Test
    fun pcrTaskPreservesCalculationAndRecipeSnapshots() {
        val source = PCRTask(
            id = "task-1",
            batchId = "batch-1",
            name = "ErbB4 PCR",
            geneId = "gene-erbb4",
            geneName = "ErbB4-flox",
            assayVersionId = "assay-v1",
            sampleIds = listOf("sample-1", "sample-2"),
            calculation = PcrMixCalculation(2, 23, 1, 1, 1, 1, 5, true),
            recipeSnapshot = PcrRecipeSnapshot(
                listOf(PcrRecipeLine("Taq Mix", 10.0, 50.0, 52.0, 5, true, true, "预留损耗", "operator")),
                "flox 500 bp / WT 363 bp",
                listOf(PcrProgramStage("s1", "循环", PcrStageKind.CYCLING, 35))
            ),
            controlRecipeSnapshot = PcrRecipeSnapshot(listOf(PcrRecipeLine("Control Mix", 8.0))),
            status = "已完成",
            operator = "operator",
            experimentDate = "2026-12-18",
            notes = "task snapshot"
        )

        val restored = PcrTaskEntity.fromDomain(source).toDomain()
        assertEquals(source, restored)
    }

    @Test
    fun gelImagePreservesViewerState() {
        val source = PCRGelImage(
            id = "gel-1",
            taskId = "task-1",
            imagePath = "/tmp/gel.png",
            imageWidth = 1920,
            imageHeight = 1080,
            machinePreset = MachineGelPreset.LAB_27_WELL,
            lanesPerRow = 27,
            rowCount = 2,
            zoomScale = 1.65f,
            horizontalAdjust = 0.12f,
            verticalAdjust = -0.08f,
            overlayOffsetX = 14f,
            overlayOffsetY = -6f,
            showOverlay = false,
            notes = "viewer state"
        )

        val restored = PcrGelImageEntity.fromDomain(source).toDomain()
        assertEquals(source, restored)
    }

    @Test
    fun interpretationPreservesRevisionHistory() {
        val source = PCRInterpretation(
            id = "interpretation-1",
            taskId = "task-1",
            batchId = "batch-1",
            sampleId = "sample-1",
            sampleNumber = 1,
            mouseId = "M-2026-000001",
            geneId = "gene-erbb4",
            geneName = "ErbB4-flox",
            gelId = "gel-1",
            laneNumber = 4,
            resultValue = "F/+",
            version = 3,
            revisions = listOf(
                GelInterpretationRevision("F/F", 1),
                GelInterpretationRevision("F/F", 2)
            )
        )

        val restored = PcrInterpretationEntity.fromDomain(source).toDomain()
        assertEquals(source, restored)
    }
    @Test
    fun geneEntityPreservesDomainFields() {
        val source = Gene(
            id = "gene-1", name = "ErbB4-flox", shortName = "ErbB4",
            assayType = "TARGET_PLUS_CONTROL", customAssayTypeName = "",
            description = "conditional allele", species = "Mouse",
            isActive = true, currentVersionId = "assay-1"
        )
        assertEquals(source, GeneEntity.fromDomain(source).toDomain())
    }

    @Test
    fun genotypeTestEntityPreservesAllResultFields() {
        val source = GenotypeTest(
            id = "test-1", mouseId = "M-2026-000001", locus1 = "ErbB4",
            locus2 = "Villin-Cre", combinedGenotype = "F/F;Cre+",
            phase = "复核", samplingDate = "2026-12-01", testDate = "2026-12-03",
            recommendation = "保留", originalGenotype = "F/+",
            comparisonStatus = "已确认", operator = "实验员", notes = "repeat PCR"
        )
        assertEquals(source, GenotypeTestEntity.fromDomain(source).toDomain())
    }

    @Test
    fun genotypingSampleEntityPreservesGeneSelection() {
        val source = GenotypingSample(
            id = "sample-1", batchId = "batch-1", mouseId = "M-2026-000001",
            sampleNumber = 7, selectedGeneIds = listOf("gene-a", "gene-b"), clipStatus = "已取样"
        )
        assertEquals(source, GenotypingSampleEntity.fromDomain(source).toDomain())
    }

    @Test
    fun laneMappingEntityPreservesOptionalSampleAndConfirmationState() {
        val source = PCRLaneMapping(
            id = "lane-1", gelImageId = "gel-1", taskId = "task-1",
            laneNumber = 4, laneType = "sample", sampleId = "sample-1",
            sampleNumber = 7, isEnabled = true, confirmed = true
        )
        assertEquals(source, PcrLaneMappingEntity.fromDomain(source).toDomain())
    }


    @Test
    fun systemSettingsPreserveOrderedPreferencesAndSequence() {
        val source = ColonySettings(
            defaultZone = "104副楼二楼鼠房",
            defaultOperator = "实验员A",
            rackOrder = listOf("1A", "2B", "10C"),
            cageOrder = listOf("1A1", "1A2", "2B1"),
            pinnedMouseIds = listOf("M-2026-000001", "M-2026-000019"),
            nextMouseSeq = 23L
        )

        assertEquals(source, SystemSettingsEntity.fromDomain(source).toDomain())
    }

    @Test
    fun systemSettingsRecoverSafelyFromMalformedLegacyJson() {
        val restored = SystemSettingsEntity(
            rackOrderJson = "not-json",
            cageOrderJson = "[\"1A1\"]",
            pinnedMouseIdsJson = "{broken",
            nextMouseSeq = 0L
        ).toDomain()

        assertEquals(emptyList<String>(), restored.rackOrder)
        assertEquals(listOf("1A1"), restored.cageOrder)
        assertEquals(emptyList<String>(), restored.pinnedMouseIds)
        assertEquals(1L, restored.nextMouseSeq)
    }
}
