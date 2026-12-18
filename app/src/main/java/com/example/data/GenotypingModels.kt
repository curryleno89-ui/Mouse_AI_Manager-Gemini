package com.example.data

import java.util.UUID

enum class AssayTypeOption(val label: String, val systemCount: Int) {
    SINGLE_PCR("常规 PCR", 1),
    MULTIPLEX_PCR("多重 PCR", 1),
    TARGET_PLUS_CONTROL("目标基因 + 内参 PCR", 2),
    OTHER("其他", 1);

    companion object {
        fun normalizeLegacy(value: String): Pair<String, String> = when (value.trim()) {
            "常规PCR", "常规 PCR", "单重 PCR", "单条带 PCR" -> SINGLE_PCR.label to ""
            "三引物多重 PCR", "多重PCR", "多重 PCR", "双条带 PCR" -> MULTIPLEX_PCR.label to ""
            "内参双对引物PCR", "目标基因 + 内参 PCR", "目标基因+内参 PCR" -> TARGET_PLUS_CONTROL.label to ""
            else -> if (value.isBlank()) SINGLE_PCR.label to "" else OTHER.label to value.trim()
        }
    }
}

object InferenceStatus {
    const val RECOMMENDED = "RECOMMENDED"
    const val THEORETICAL_KNOWN = "THEORETICAL_KNOWN"
    const val UNDETERMINED = "UNDETERMINED"
}

object GenotypingStatuses {
    const val LANE_LADDER = "LADDER"
    const val LANE_SAMPLE = "SAMPLE"
    const val LANE_EMPTY = "EMPTY"
    const val LANE_POS_CTRL = "POS_CTRL"
    const val LANE_NEG_CTRL = "NEG_CTRL"
    const val NON_GENO_WEAK_REVIEW = "条带弱，待复核"
    const val NON_GENO_NOT_TESTED = "未检测"
    const val NON_GENO_ANOMALY_REVIEW = "异常组合/待复核"
    const val SUMMARY_PARTIAL = "部分完成"
    const val SUMMARY_COMPLETE = "已完成"
}

data class Gene(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val shortName: String = "",
    val assayType: String = AssayTypeOption.SINGLE_PCR.label,
    val customAssayTypeName: String = "",
    val description: String = "",
    val species: String = "Mouse",
    val isActive: Boolean = true,
    val currentVersionId: String = ""
) {
    fun effectiveAssayTypeOption(): AssayTypeOption =
        AssayTypeOption.entries.firstOrNull { it.label == assayType } ?: AssayTypeOption.OTHER
    fun effectiveAssayTypeDisplay(): String =
        if (effectiveAssayTypeOption() == AssayTypeOption.OTHER) customAssayTypeName.ifBlank { assayType } else assayType
    fun isDualSystem(): Boolean = effectiveAssayTypeOption().systemCount == 2
}

data class GeneBandSpec(
    val label: String,
    val sizeBp: Int? = null,
    val shouldAppear: Boolean = true
) {
    fun formattedLabel(): String = if (sizeBp == null) label else "$label: $sizeBp bp"
}

data class GenotypeComboRule(
    val id: String = UUID.randomUUID().toString(),
    val resultLabel: String = "",
    val requiredBands: Map<String, Boolean> = emptyMap()
)

data class PcrRecipeIngredient(
    val name: String,
    val singleRxnVolumeUl: Double,
    val unit: String = "μL",
    val isCommonMasterMix: Boolean = false
)

enum class PcrSystemTag { PRIMARY, CONTROL }

data class PrimerSpec(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val direction: String = "",
    val sequence: String = "",
    val volumeUl: Double = 0.0,
    val systemTag: PcrSystemTag = PcrSystemTag.PRIMARY
)

enum class PcrStageKind { INITIAL_DENATURE, CYCLING, FINAL_EXTENSION, HOLD, OTHER }

data class PcrTempStep(
    val id: String = UUID.randomUUID().toString(),
    val stepNumber: Int = 1,
    val temperatureC: Double = 0.0,
    val durationValue: Int = 0,
    val durationUnit: String = "s"
)

data class PcrProgramStage(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val kind: PcrStageKind = PcrStageKind.OTHER,
    val cycles: Int = 1,
    val steps: List<PcrTempStep> = emptyList()
)

data class GeneAssayVersion(
    val id: String = UUID.randomUUID().toString(),
    val geneId: String = "",
    val versionLabel: String = "v1.0",
    val primers: List<PrimerSpec> = emptyList(),
    val expectedBands: List<GeneBandSpec> = emptyList(),
    val genotypeRules: List<GenotypeComboRule> = emptyList(),
    val recipeItems: List<PcrRecipeIngredient> = emptyList(),
    val totalVolumeUl: Double = 20.0,
    val autoCalcWater: Boolean = false,
    val pcrProgram: String = "",
    val programStages: List<PcrProgramStage> = emptyList(),
    val controlPrimers: List<PrimerSpec> = emptyList(),
    val controlRecipeItems: List<PcrRecipeIngredient> = emptyList(),
    val controlTotalVolumeUl: Double = 20.0,
    val controlAutoCalcWater: Boolean = false,
    val controlProgramStages: List<PcrProgramStage> = emptyList(),
    val notes: String = ""
) {
    fun evaluateBandCombination(observed: Map<String, Boolean>): String {
        val matched = genotypeRules.firstOrNull { rule ->
            rule.requiredBands.all { (band, present) -> observed[band] == present }
        }
        if (matched != null) return matched.resultLabel
        return GenotypingStatuses.NON_GENO_ANOMALY_REVIEW
    }
    fun effectiveRecipeItems(): List<PcrRecipeIngredient> = recipeItems
}

data class InterpretationEntryInput(
    val sampleId: String,
    val sampleNumber: Int,
    val gelImageId: String,
    val laneNumber: Int?,
    val resultValue: String,
    val isNonGenotypeStatus: Boolean = false,
    val note: String = ""
)

data class MixOverrideInput(
    val actualVolumeUl: Double,
    val reason: String = "",
    val operator: String = ""
)

enum class MachineGelPreset { LAB_25_WELL, LAB_27_WELL, CUSTOM }

data class PCRLaneMapping(
    val id: String,
    val gelImageId: String,
    val taskId: String,
    val laneNumber: Int,
    val laneType: String,
    val sampleId: String?,
    val sampleNumber: Int?,
    val isEnabled: Boolean = true,
    val confirmed: Boolean = isEnabled
)

data class PcrPreviewRow(
    val stageName: String,
    val cyclesText: String,
    val temperatureText: String,
    val durationText: String
)

object PcrProgramFormatter {
    fun toPreviewRows(stages: List<PcrProgramStage>): List<PcrPreviewRow> =
        stages.flatMap { stage ->
            stage.steps.map { step ->
                val duration = when {
                    step.durationUnit == "∞" -> "无限保温"
                    else -> "${step.durationValue} ${step.durationUnit}"
                }
                PcrPreviewRow(
                    stage.name,
                    if (stage.kind == PcrStageKind.CYCLING) "${stage.cycles} 次" else "",
                    "${step.temperatureC} ℃",
                    duration
                )
            }
        }
    fun duplicateWithFreshIds(stages: List<PcrProgramStage>): List<PcrProgramStage> =
        stages.map { stage ->
            stage.copy(id = UUID.randomUUID().toString(), steps = stage.steps.map { it.copy(id = UUID.randomUUID().toString()) })
        }
    fun tryParseLegacyProgram(value: String): Pair<List<PcrProgramStage>, Boolean> =
        if (value.isBlank()) emptyList<PcrProgramStage>() to true else emptyList<PcrProgramStage>() to false
    fun toReadableText(stages: List<PcrProgramStage>): String =
        stages.joinToString("\n") { stage -> "${stage.name}（${stage.cycles}次）" }
}

data class RecipeBalance(
    val isOverVolume: Boolean,
    val autoWaterUl: Double,
    val errorMessage: String? = null
)

object PcrRecipeHelper {
    fun createDefaultNewGenePrimers(): List<PrimerSpec> = listOf(
        PrimerSpec(name = "Forward primer", direction = "F", volumeUl = 1.0),
        PrimerSpec(name = "Reverse primer", direction = "R", volumeUl = 1.0)
    )
    fun createDefaultNewGeneComponents(): List<PcrRecipeIngredient> = listOf(
        PcrRecipeIngredient("PCR Mix", 10.0, "μL", true),
        PcrRecipeIngredient("DNA 模板", 2.0, "μL", false)
    )
    fun evaluateBalance(totalVolumeUl: Double, components: List<PcrRecipeIngredient>, primers: List<PrimerSpec>): RecipeBalance {
        val used = components.sumOf { it.singleRxnVolumeUl } + primers.sumOf { it.volumeUl }
        val water = totalVolumeUl - used
        return RecipeBalance(water < 0.0, water, if (water < 0.0) "配方总体积超出反应体系" else null)
    }
    fun assembleFullRecipeItems(
        totalVolumeUl: Double,
        components: List<PcrRecipeIngredient>,
        primers: List<PrimerSpec>,
        autoCalcWater: Boolean
    ): List<PcrRecipeIngredient> {
        if (!autoCalcWater) return components + primers.map { PcrRecipeIngredient(it.name, it.volumeUl, "μL", false) }
        val balance = evaluateBalance(totalVolumeUl, components, primers)
        return components + primers.map { PcrRecipeIngredient(it.name, it.volumeUl, "μL", false) } +
            listOf(PcrRecipeIngredient("ddH2O", balance.autoWaterUl, "μL", true))
    }
    fun isWaterName(name: String): Boolean = name.contains("水") || name.contains("H2O", true)
}


data class GenotypingBatch(
    val id: String = UUID.randomUUID().toString(),
    val batchCode: String = "",
    val name: String = "",
    val date: String = "",
    val operator: String = "",
    val notes: String = "",
    val status: String = "进行中",
    val createdAt: String = nowIso()
)

data class PcrMixCalculation(
    val sampleCount: Int = 0,
    val samplesPerRow: Int = 23,
    val rowsNeeded: Int = 0,
    val positiveControls: Int = 0,
    val negativeControls: Int = 0,
    val ladderLanes: Int = 0,
    val totalReactions: Int = 0,
    val isValid: Boolean = sampleCount > 0
)

data class PcrRecipeLine(
    val name: String,
    val singleRxnVolumeUl: Double = 0.0,
    val calculatedVolumeUl: Double = 0.0,
    val actualVolumeUl: Double = calculatedVolumeUl,
    val reactionMultiplier: Int = 0,
    val isCommonMasterMix: Boolean = false,
    val isOverridden: Boolean = false,
    val overrideReason: String = "",
    val overrideOperator: String = ""
)

data class PcrRecipeSnapshot(
    val items: List<PcrRecipeLine> = emptyList(),
    val expectedBandsSummary: String = "",
    val programStages: List<PcrProgramStage> = emptyList()
)

data class PCRTask(
    val id: String = UUID.randomUUID().toString(),
    val batchId: String = "",
    val name: String = "",
    val geneId: String = "",
    val geneName: String = "",
    val assayVersionId: String = "",
    val sampleIds: List<String> = emptyList(),
    val calculation: PcrMixCalculation = PcrMixCalculation(),
    val recipeSnapshot: PcrRecipeSnapshot = PcrRecipeSnapshot(),
    val controlRecipeSnapshot: PcrRecipeSnapshot? = null,
    val status: String = "待实验",
    val operator: String = "",
    val experimentDate: String = "",
    val notes: String = ""
)

data class PCRGelImage(
    val id: String = UUID.randomUUID().toString(),
    val taskId: String = "",
    val imagePath: String = "",
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val machinePreset: MachineGelPreset = MachineGelPreset.CUSTOM,
    val lanesPerRow: Int = 25,
    val rowCount: Int = 1,
    val zoomScale: Float = 1f,
    val horizontalAdjust: Float = 0f,
    val verticalAdjust: Float = 0f,
    val overlayOffsetX: Float = 0f,
    val overlayOffsetY: Float = 0f,
    val showOverlay: Boolean = true,
    val notes: String = ""
)

data class GelInterpretationRevision(
    val resultValue: String,
    val version: Int
)

data class PCRInterpretation(
    val id: String,
    val taskId: String,
    val batchId: String,
    val sampleId: String,
    val sampleNumber: Int,
    val mouseId: String,
    val geneId: String,
    val geneName: String,
    val gelImageId: String,
    val laneNumber: Int,
    val resultValue: String,
    val version: Int = 1,
    val revisions: List<GelInterpretationRevision> = emptyList()
)

data class GenotypingSample(
    val id: String,
    val batchId: String,
    val mouseId: String,
    val sampleNumber: Int,
    val selectedGeneIds: List<String> = emptyList(),
    val clipStatus: String = "待采样"
)

object PcrMixCalculator {
    fun calculateSummary(sampleCount: Int, gelFormatWells: Int): PcrMixCalculation {
        if (sampleCount <= 0) return PcrMixCalculation(sampleCount = sampleCount, isValid = false)
        val capacity = if (gelFormatWells == 27) 25 else 23
        val rows = kotlin.math.ceil(sampleCount.toDouble() / capacity).toInt()
        val controls = rows
        val ladders = kotlin.math.ceil(sampleCount.toDouble() / 10.0).toInt()
        val total = sampleCount + controls * 2 + ladders
        return PcrMixCalculation(sampleCount, capacity, rows, controls, controls, ladders, total, true)
    }
}

object GelInterpretationValidator {
    fun validate(result: String): Boolean = result.isNotBlank()
}
