package com.example.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToLong

// ==================== Genotyping Constants & Enums ====================

object PcrSystemTag {
    const val PRIMARY = "PRIMARY"
    const val CONTROL = "CONTROL"
}

object GenotypingStatuses {
    const val BATCH_DRAFT = "草稿"
    const val BATCH_CLIPPING = "待剪尾/已剪尾"
    const val BATCH_PCR_RUNNING = "PCR 检测中"
    const val BATCH_INTERPRETING = "判读中"
    const val BATCH_CONFIRMED = "已确认归档"

    const val CLIP_UNCLIPPED = "未剪尾"
    const val CLIP_CLIPPED = "已剪尾"
    const val CLIP_FAILED = "采样失败"
    const val CLIP_LOST = "样本丢失"

    val ALL_CLIP_STATUSES: List<String> = listOf(
        CLIP_UNCLIPPED,
        CLIP_CLIPPED,
        CLIP_FAILED,
        CLIP_LOST
    )

    const val TASK_PLANNED = "待配液"
    const val TASK_IN_PROGRESS = "扩增跑胶中"
    const val TASK_COMPLETED = "已判读"

    const val LANE_SAMPLE = "样本"
    const val LANE_POS_CTRL = "阳性对照"
    const val LANE_NEG_CTRL = "阴性对照"
    const val LANE_LADDER = "Ladder"
    const val LANE_EMPTY = "空孔"
    const val LANE_UNLOADED = "未上样"

    val ALL_LANE_TYPES: List<Pair<String, String>> = listOf(
        LANE_SAMPLE to "样本孔",
        LANE_POS_CTRL to LANE_POS_CTRL,
        LANE_NEG_CTRL to LANE_NEG_CTRL,
        LANE_LADDER to LANE_LADDER,
        LANE_EMPTY to LANE_EMPTY
    )

    const val NON_GENO_NOT_TESTED = "未检测"
    const val NON_GENO_FAILED = "扩增失败"
    const val NON_GENO_WEAK_REVIEW = "条带模糊/待复核"
    const val NON_GENO_ANOMALY_REVIEW = "异常组合/待复核"

    val NON_GENOTYPE_OPTIONS: List<String> = listOf(
        NON_GENO_NOT_TESTED,
        NON_GENO_FAILED,
        NON_GENO_WEAK_REVIEW,
        NON_GENO_ANOMALY_REVIEW
    )

    const val SUMMARY_COMPLETE = "全部完成"
    const val SUMMARY_PARTIAL = "部分完成"
    const val SUMMARY_PENDING_REVIEW = "待复核"
}

enum class AssayTypeOption(
    val label: String,
    val systemCount: Int,
    val shortHint: String
) {
    SINGLE_PCR(
        label = "常规 PCR（单条带）",
        systemCount = 1,
        shortHint = "1 套 PCR 体系 · 1 组引物 · 独立扩增程序 · 条带可选填"
    ),
    MULTIPLEX_PCR(
        label = "多重 PCR（双条带）",
        systemCount = 1,
        shortHint = "1 套 PCR 体系 · 可配多组引物（常见 2 组）· 共用程序 · 分别填条带"
    ),
    TARGET_PLUS_CONTROL(
        label = "目标基因 + 内参 PCR",
        systemCount = 2,
        shortHint = "2 套独立体系（目标基因体系 + WT 内参体系）· 分别配液与设置 PCR 程序"
    ),
    OTHER(
        label = "其他",
        systemCount = 1,
        shortHint = "自定义检测类型（请补充具体名称）"
    );

    companion object {
        fun fromLabel(raw: String): AssayTypeOption {
            return when {
                raw == SINGLE_PCR.label -> SINGLE_PCR
                raw == MULTIPLEX_PCR.label -> MULTIPLEX_PCR
                raw == TARGET_PLUS_CONTROL.label -> TARGET_PLUS_CONTROL
                raw == OTHER.label -> OTHER
                raw.contains("内参", ignoreCase = true) || raw.contains("双体系", ignoreCase = true) -> TARGET_PLUS_CONTROL
                raw.contains("多重", ignoreCase = true) || raw.contains("双条带", ignoreCase = true) || raw.contains("三引物", ignoreCase = true) -> MULTIPLEX_PCR
                raw.contains("常规", ignoreCase = true) || raw.contains("单条带", ignoreCase = true) || raw.contains("单对引物", ignoreCase = true) -> SINGLE_PCR
                else -> OTHER
            }
        }

        fun normalizeLegacy(rawAssayType: String, customTypeName: String = ""): Pair<String, String> {
            val trimmed = rawAssayType.trim()
            val customTrim = customTypeName.trim()
            val option = fromLabel(trimmed)
            return if (option == OTHER) {
                if (customTrim.isNotEmpty()) {
                    OTHER.label to customTrim
                } else {
                    OTHER.label to if (trimmed == OTHER.label) "" else trimmed
                }
            } else {
                option.label to ""
            }
        }
    }
}

enum class PrimerDirection(val code: String, val label: String) {
    F("F", "正向 F"),
    R("R", "反向 R"),
    F2("F2", "正向 F2"),
    R2("R2", "反向 R2"),
    PROBE("PROBE", "探针 Probe"),
    OTHER("OTHER", "其他");

    companion object {
        fun fromCode(raw: String): PrimerDirection {
            val upper = raw.trim().uppercase(Locale.ROOT)
            return entries.firstOrNull { it.code.equals(upper, ignoreCase = true) || it.label == raw.trim() } ?: OTHER
        }
    }
}

enum class PcrStageKind(val label: String) {
    INITIAL_DENATURE("预变性"),
    CYCLING("循环扩增"),
    FINAL_EXTENSION("终延伸"),
    HOLD("保温"),
    CUSTOM("自定义阶段");

    companion object {
        fun fromName(raw: String): PcrStageKind {
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) || it.label == raw.trim() } ?: CUSTOM
        }
    }
}

enum class PcrDurationUnit(val symbol: String) {
    SECONDS("s"),
    MINUTES("min"),
    INFINITE("∞");

    companion object {
        fun fromSymbol(raw: String): PcrDurationUnit {
            return entries.firstOrNull { it.symbol.equals(raw.trim(), ignoreCase = true) || it.name.equals(raw.trim(), ignoreCase = true) } ?: SECONDS
        }
    }
}

enum class InferenceStatus(val label: String) {
    RECOMMENDED("推荐检测"),
    THEORETICAL_KNOWN("理论已知"),
    UNDETERMINED("无法自动判断")
}

enum class MachineGelPreset(
    val id: String,
    val label: String,
    val defaultLanesPerRow: Int,
    val defaultZoom: Float,
    val defaultHorizontalAdjust: Float,
    val defaultVerticalAdjust: Float
) {
    LAB_25_WELL("lab_25_well", "25 孔胶梳", 25, 1.0f, 0f, 0f),
    LAB_27_WELL("lab_27_well", "27 孔胶梳", 27, 1.0f, 0f, 0f),
    CUSTOM("custom", "自定义排孔", 25, 1.0f, 0f, 0f);

    val defaultWellsPerRow: Int get() = defaultLanesPerRow

    companion object {
        fun fromId(raw: String): MachineGelPreset {
            return entries.firstOrNull { it.id.equals(raw.trim(), ignoreCase = true) || it.name.equals(raw.trim(), ignoreCase = true) } ?: LAB_25_WELL
        }
    }
}

// ==================== Gene & Assay Version Models ====================

@Immutable
data class PrimerSpec(
    val id: String = "",
    val name: String = "",
    val direction: String = PrimerDirection.F.code,
    val sequence: String = "",
    val volumeUl: Double = 0.0,
    val targetSystem: String = PcrSystemTag.PRIMARY,
    val notes: String = ""
) {
    fun displaySummary(): String {
        val vol = "${round2(volumeUl)} μL"
        val seq = if (sequence.isNotBlank()) " $sequence" else ""
        val label = name.ifBlank { direction }
        return "$label($direction, $vol)$seq"
    }
}

@Immutable
data class GeneBandSpec(
    val label: String = "",
    val sizeBp: Int? = null,
    val shouldAppear: Boolean = true,
    val meaning: String = "",
    val notes: String = "",
    val targetSystem: String = PcrSystemTag.PRIMARY
) {
    fun formattedLabel(): String {
        val validBp = sizeBp?.takeIf { it > 0 }
        return if (validBp != null) "$label: $validBp bp" else label
    }
}

@Immutable
data class GenotypeComboRule(
    val id: String = "",
    val resultLabel: String = "",
    val bandStates: Map<String, Boolean> = emptyMap(),
    val notes: String = ""
)

@Immutable
data class PcrTempStep(
    val id: String = "",
    val stepNumber: Int = 1,
    val temperatureC: Double = 95.0,
    val durationValue: Int = 30,
    val durationUnit: String = PcrDurationUnit.SECONDS.symbol,
    val notes: String = ""
)

@Immutable
data class PcrProgramStage(
    val id: String = "",
    val name: String = "",
    val kind: PcrStageKind = PcrStageKind.CYCLING,
    val cycles: Int = 1,
    val steps: List<PcrTempStep> = emptyList()
)

@Immutable
data class PcrProgramPreviewRow(
    val stageName: String,
    val stageKind: PcrStageKind,
    val stepNumber: Int,
    val temperatureText: String,
    val durationText: String,
    val cyclesText: String
)

@Immutable
data class PcrRecipeIngredient(
    val name: String = "",
    val singleRxnVolumeUl: Double = 0.0,
    val unit: String = "μL",
    val isCommonMasterMix: Boolean = true,
    val notes: String = ""
)

@Immutable
data class ReactionBalanceReport(
    val targetTotalUl: Double,
    val usedWithoutWaterUl: Double,
    val autoWaterUl: Double,
    val isOverVolume: Boolean,
    val errorMessage: String? = null
)

@Immutable
data class Gene(
    val id: String = "",
    val name: String = "",
    val shortName: String = "",
    val assayType: String = AssayTypeOption.SINGLE_PCR.label,
    val customAssayTypeName: String = "",
    val description: String = "",
    val defaultNotes: String = "",
    val currentVersionId: String = "",
    val createdAt: String = nowIso(),
    val updatedAt: String = nowIso()
) {
    fun effectiveAssayTypeOption(): AssayTypeOption = AssayTypeOption.fromLabel(assayType)

    fun effectiveAssayTypeDisplay(): String {
        val option = effectiveAssayTypeOption()
        return if (option == AssayTypeOption.OTHER && customAssayTypeName.isNotBlank()) {
            customAssayTypeName.trim()
        } else {
            option.label
        }
    }

    fun isDualSystem(): Boolean = effectiveAssayTypeOption() == AssayTypeOption.TARGET_PLUS_CONTROL
}

@Immutable
data class GeneAssayVersion(
    val id: String = "",
    val geneId: String = "",
    val versionNumber: Int = 1,
    val versionLabel: String = "v1.0",
    val primerF: String = "",
    val primerR1: String = "",
    val primerR2: String = "",
    val tm: Double = 58.0,
    val pcrProgram: String = "",
    val expectedBands: List<GeneBandSpec> = emptyList(),
    val interpretationOptions: List<String> = emptyList(),
    val recipeItems: List<PcrRecipeIngredient> = emptyList(),
    val positiveControlInfo: String = "",
    val negativeControlInfo: String = "",
    val notes: String = "",
    val isActive: Boolean = true,
    val createdAt: String = nowIso(),
    val primers: List<PrimerSpec> = emptyList(),
    val genotypeRules: List<GenotypeComboRule> = emptyList(),
    val programStages: List<PcrProgramStage> = emptyList(),
    val legacyProgramNeedsReview: Boolean = false,
    val totalVolumeUl: Double = PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL,
    val autoCalcWater: Boolean = true,
    val controlPrimers: List<PrimerSpec> = emptyList(),
    val controlPcrProgram: String = "",
    val controlProgramStages: List<PcrProgramStage> = emptyList(),
    val controlTotalVolumeUl: Double = PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL,
    val controlRecipeItems: List<PcrRecipeIngredient> = emptyList(),
    val controlAutoCalcWater: Boolean = true
) {
    fun bandsSummary(): String {
        val joined = expectedBands.joinToString(" / ") { it.formattedLabel() }
        return if (joined.isBlank()) "未设定预期条带" else joined
    }

    fun allInterpretationOptions(): List<String> {
        val fromRules = genotypeRules.map { it.resultLabel.trim() }.filter { it.isNotEmpty() }
        return (fromRules + interpretationOptions).distinct()
    }

    fun effectivePrimers(): List<PrimerSpec> {
        if (primers.isNotEmpty()) return primers
        val legacy = mutableListOf<PrimerSpec>()
        if (primerF.isNotBlank()) {
            legacy += PrimerSpec(id = "legacy_f", name = "引物 F", direction = PrimerDirection.F.code, sequence = primerF)
        }
        if (primerR1.isNotBlank()) {
            legacy += PrimerSpec(id = "legacy_r1", name = "引物 R1", direction = PrimerDirection.R.code, sequence = primerR1)
        }
        if (primerR2.isNotBlank()) {
            legacy += PrimerSpec(id = "legacy_r2", name = "引物 R2", direction = PrimerDirection.R.code, sequence = primerR2)
        }
        return legacy
    }

    fun effectiveProgramStages(): List<PcrProgramStage> {
        if (programStages.isNotEmpty()) return programStages
        return PcrProgramFormatter.tryParseLegacyProgram(pcrProgram).first
    }

    fun effectiveRecipeItems(): List<PcrRecipeIngredient> {
        if (!autoCalcWater) return recipeItems
        if (recipeItems.any { PcrRecipeHelper.isWaterName(it.name) }) return recipeItems
        return PcrRecipeHelper.assembleFullRecipeItems(
            targetTotalUl = totalVolumeUl,
            components = recipeItems,
            primers = effectivePrimers(),
            autoCalcWater = true
        )
    }

    fun effectiveControlRecipeItems(): List<PcrRecipeIngredient> {
        if (!controlAutoCalcWater) return controlRecipeItems
        if (controlRecipeItems.any { PcrRecipeHelper.isWaterName(it.name) }) return controlRecipeItems
        return PcrRecipeHelper.assembleFullRecipeItems(
            targetTotalUl = controlTotalVolumeUl,
            components = controlRecipeItems,
            primers = controlPrimers,
            autoCalcWater = true
        )
    }

    fun evaluateBandCombination(presentMap: Map<String, Boolean>): String {
        if (genotypeRules.isEmpty()) return GenotypingStatuses.NON_GENO_ANOMALY_REVIEW
        val bandLabels = expectedBands.map { it.label.trim() }.filter { it.isNotEmpty() }
        if (bandLabels.isEmpty() || !presentMap.keys.containsAll(bandLabels)) return GenotypingStatuses.NON_GENO_ANOMALY_REVIEW
        // A lone absent observation cannot establish a valid reaction.
        if (bandLabels.size == 1 && presentMap[bandLabels.single()] != true)
            return GenotypingStatuses.NON_GENO_ANOMALY_REVIEW
        val matched = genotypeRules.firstOrNull { rule ->
            bandLabels.all { label ->
                val expected = rule.bandStates[label] ?: return@all false
                val actual = presentMap.getValue(label)
                expected == actual
            }
        }
        return matched?.resultLabel?.takeIf { it.isNotBlank() } ?: GenotypingStatuses.NON_GENO_ANOMALY_REVIEW
    }
}

// ==================== Batch, Sample, Task, Gel, Interpretation Models ====================

@Immutable
data class GenotypingBatch(
    val id: String = "",
    val batchCode: String = "",
    val name: String = "",
    val date: String = todayIso(),
    val operator: String = "实验员",
    val status: String = GenotypingStatuses.BATCH_DRAFT,
    val notes: String = "",
    val selectedGeneIds: List<String> = emptyList(),
    val nextSampleNumber: Int = 1,
    val createdAt: String = nowIso(),
    val updatedAt: String = nowIso()
)

@Immutable
data class GenotypingSample(
    val id: String = "",
    val batchId: String = "",
    val sampleNumber: Int = 0,
    val mouseId: String = "",
    val toeIdSnapshot: String = "",
    val cageIdSnapshot: String = "",
    val litterIdSnapshot: String = "",
    val genderSnapshot: String = MouseGender.UNKNOWN,
    val strainSnapshot: String = "",
    val existingGenotypeSnapshot: String = "",
    val recommendedGeneIds: List<String> = emptyList(),
    val theoreticalHints: Map<String, String> = emptyMap(),
    val clipStatus: String = GenotypingStatuses.CLIP_UNCLIPPED,
    val clippedAt: String = "",
    val notes: String = ""
)

@Immutable
data class PcrCalculationSummary(
    val gelFormatWells: Int = 25,
    val sampleCount: Int = 0,
    val samplesPerRow: Int = 23,
    val rowsNeeded: Int = 0,
    val positiveControls: Int = 0,
    val negativeControls: Int = 0,
    val ladderLanes: Int = 0,
    val totalReactions: Int = 0,
    val isValid: Boolean = false,
    val blockReason: String = "",
    // v1 historical snapshots treated Marker lanes as extra reaction portions.
    // v2 uses independent loss compensation; Marker positions are manual.
    val formulaVersion: Int = 1,
    val lossReactions: Int = 0
)

@Immutable
data class PcrMixLineSnapshot(
    val name: String = "",
    val singleRxnVolumeUl: Double = 0.0,
    val unit: String = "μL",
    val isCommonMasterMix: Boolean = true,
    val reactionMultiplier: Int = 0,
    val calculatedVolumeUl: Double = 0.0,
    val actualVolumeUl: Double = 0.0,
    val isOverridden: Boolean = false,
    val overrideReason: String = "",
    val overriddenBy: String = "",
    val overriddenAt: String = ""
)

@Immutable
data class MixOverrideInput(
    val actualVolumeUl: Double,
    val reason: String = "",
    val overriddenBy: String = ""
)

@Immutable
data class PcrRecipeSnapshot(
    val geneName: String = "",
    val versionLabel: String = "",
    val primerSummary: String = "",
    val pcrProgram: String = "",
    val expectedBandsSummary: String = "",
    val positiveControlInfo: String = "",
    val negativeControlInfo: String = "",
    val interpretationOptions: List<String> = emptyList(),
    val items: List<PcrMixLineSnapshot> = emptyList(),
    val programStages: List<PcrProgramStage> = emptyList(),
    val totalVolumeUl: Double = PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL,
    val systemTitle: String = ""
)

@Immutable
data class PCRTask(
    val id: String = "",
    val batchId: String = "",
    val name: String = "",
    val geneId: String = "",
    val geneName: String = "",
    val assayType: String = AssayTypeOption.SINGLE_PCR.label,
    val assayVersionId: String = "",
    val assayVersionLabel: String = "",
    val sampleIds: List<String> = emptyList(),
    val sampleNumbers: List<Int> = emptyList(),
    val gelFormatWells: Int = 25,
    val calculation: PcrCalculationSummary = PcrCalculationSummary(),
    val recipeSnapshot: PcrRecipeSnapshot = PcrRecipeSnapshot(),
    val controlRecipeSnapshot: PcrRecipeSnapshot? = null,
    val status: String = GenotypingStatuses.TASK_PLANNED,
    val operator: String = "实验员",
    val experimentDate: String = todayIso(),
    val notes: String = "",
    val createdAt: String = nowIso(),
    val updatedAt: String = nowIso()
)

@Immutable
data class PCRGelImage(
    val id: String = "",
    val taskId: String = "",
    val batchId: String = "",
    val imagePath: String = "",
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val machinePreset: MachineGelPreset = MachineGelPreset.LAB_25_WELL,
    val lanesPerRow: Int = 25,
    val rowCount: Int = 1,
    val zoomScale: Float = 1.0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val horizontalAdjust: Float = 0f,
    val verticalAdjust: Float = 0f,
    val overlayOffsetX: Float = 0f,
    val overlayOffsetY: Float = 0f,
    val showOverlay: Boolean = true,
    val displayOrder: Int = 0,
    val notes: String = "",
    val uploadedAt: String = nowIso()
)

@Immutable
data class PCRLaneMapping(
    val id: String = "",
    val gelId: String = "",
    val taskId: String = "",
    val laneNumber: Int = 1,
    val laneType: String = GenotypingStatuses.LANE_SAMPLE,
    val sampleId: String? = null,
    val sampleNumber: Int? = null,
    val confirmed: Boolean = false,
    val notes: String = ""
)

@Immutable
data class InterpretationRevision(
    val version: Int = 1,
    val resultValue: String = "",
    val isNonGenotypeStatus: Boolean = false,
    val operator: String = "实验员",
    val timestamp: String = nowIso(),
    val notes: String = ""
)

@Immutable
data class PCRInterpretation(
    val id: String = "",
    val taskId: String = "",
    val batchId: String = "",
    val sampleId: String = "",
    val sampleNumber: Int = 0,
    val mouseId: String = "",
    val geneId: String = "",
    val geneName: String = "",
    val gelId: String = "",
    val laneNumber: Int? = null,
    val resultValue: String = "",
    val isNonGenotypeStatus: Boolean = false,
    val notes: String = "",
    val version: Int = 1,
    val revisions: List<InterpretationRevision> = emptyList(),
    val interpretedBy: String = "实验员",
    val interpretedAt: String = nowIso()
)

@Immutable
data class InterpretationEntryInput(
    val sampleId: String,
    val sampleNumber: Int,
    val gelId: String = "",
    val laneNumber: Int? = null,
    val resultValue: String,
    val isNonGenotypeStatus: Boolean = false,
    val notes: String = ""
)

@Immutable
data class GenotypeConfirmation(
    val id: String = "",
    val batchId: String = "",
    val mouseId: String = "",
    val toeIdSnapshot: String = "",
    val sampleNumber: Int = 0,
    val locusResults: Map<String, String> = emptyMap(),
    val summaryStatus: String = GenotypingStatuses.SUMMARY_PENDING_REVIEW,
    val beforeGenotype: String = "",
    val afterGenotype: String = "",
    val hasConflict: Boolean = false,
    val conflictAccepted: Boolean = false,
    val confirmed: Boolean = false,
    val confirmedBy: String = "",
    val confirmedAt: String = "",
    val notes: String = ""
)

@Immutable
data class BatchConfirmationResult(
    val confirmedCount: Int,
    val partialCount: Int,
    val skippedCount: Int,
    val conflictWarnings: List<GenotypeConfirmation> = emptyList()
)

@Immutable
data class BreedingGenotypeInference(
    val mouseId: String,
    val geneId: String,
    val geneName: String,
    val inferenceStatus: InferenceStatus,
    val requiresPcr: Boolean,
    val theoreticalOutcomes: List<String> = emptyList(),
    val reason: String = "",
    val selectedForTest: Boolean = requiresPcr
)

@Immutable
data class GelValidationIssue(
    val isBlockingError: Boolean,
    val title: String,
    val detail: String
)

@Immutable
data class GelValidationReport(
    val issues: List<GelValidationIssue> = emptyList()
) {
    val hasBlockingErrors: Boolean get() = issues.any { it.isBlockingError }
    val warnings: List<GelValidationIssue> get() = issues.filter { !it.isBlockingError }
    val hasWarnings: Boolean get() = warnings.isNotEmpty()
}

// ==================== Helpers & Calculators ====================

fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

object PcrRecipeHelper {
    const val DEFAULT_TOTAL_VOLUME_UL: Double = 20.0
    const val WATER_NAME: String = "ddH2O"

    fun isWaterName(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        return lower == "ddh2o" || lower == "h2o" || lower == "水" || lower == "超纯水" || lower == "灭菌水"
    }

    fun createDefaultNewGeneComponents(): List<PcrRecipeIngredient> = listOf(
        PcrRecipeIngredient(name = "PCR Mix", singleRxnVolumeUl = 10.0, unit = "μL", isCommonMasterMix = true),
        PcrRecipeIngredient(name = "DNA 模板", singleRxnVolumeUl = 2.0, unit = "μL", isCommonMasterMix = false, notes = "独立单管加入")
    )

    fun createDefaultNewGenePrimers(): List<PrimerSpec> = listOf(
        PrimerSpec(id = "p_f_default", name = "正向引物", direction = PrimerDirection.F.code, sequence = "", volumeUl = 1.0),
        PrimerSpec(id = "p_r_default", name = "反向引物", direction = PrimerDirection.R.code, sequence = "", volumeUl = 1.0)
    )

    fun evaluateBalance(
        targetTotalUl: Double,
        components: List<PcrRecipeIngredient>,
        primers: List<PrimerSpec>
    ): ReactionBalanceReport {
        val compSum = components
            .filter { !isWaterName(it.name) }
            .sumOf { it.singleRxnVolumeUl }
        val primerSum = primers.sumOf { it.volumeUl }
        val used = round2(compSum + primerSum)
        val water = round2(targetTotalUl - used)
        val isOver = water < -0.001
        val err = if (isOver) {
            "反应总体系设置为 $targetTotalUl μL，但当前试剂与引物总量已达 $used μL，超出 ${round2(-water)} μL（ddH₂O 为负值），请调小成分体积或增大总反应体积后再保存。"
        } else null
        return ReactionBalanceReport(
            targetTotalUl = targetTotalUl,
            usedWithoutWaterUl = used,
            autoWaterUl = water,
            isOverVolume = isOver,
            errorMessage = err
        )
    }

    fun assembleFullRecipeItems(
        targetTotalUl: Double,
        components: List<PcrRecipeIngredient>,
        primers: List<PrimerSpec>,
        autoCalcWater: Boolean
    ): List<PcrRecipeIngredient> {
        if (!autoCalcWater) return components
        val masterComponents = components.filter { it.isCommonMasterMix && !isWaterName(it.name) }
        val perTubeComponents = components.filter { !it.isCommonMasterMix && !isWaterName(it.name) }
        val primerItems = primers.filter { it.volumeUl > 0.0 }.map { p ->
            val label = if (p.name.contains(p.direction, ignoreCase = true)) {
                p.name
            } else {
                "${p.name.ifBlank { "引物" }} (${p.direction})"
            }
            PcrRecipeIngredient(
                name = label,
                singleRxnVolumeUl = round2(p.volumeUl),
                unit = "μL",
                isCommonMasterMix = true,
                notes = p.notes
            )
        }
        val balance = evaluateBalance(targetTotalUl, components, primers)
        val waterVol = round2(balance.autoWaterUl.coerceAtLeast(0.0))
        val waterItem = PcrRecipeIngredient(
            name = WATER_NAME,
            singleRxnVolumeUl = waterVol,
            unit = "μL",
            isCommonMasterMix = true,
            notes = "自动补足至 $targetTotalUl μL"
        )
        return masterComponents + primerItems + listOf(waterItem) + perTubeComponents
    }
}

object PcrProgramFormatter {
    fun createBlankStage(kind: PcrStageKind, index: Int): PcrProgramStage {
        val baseId = "stage_${System.currentTimeMillis()}_$index"
        return when (kind) {
            PcrStageKind.INITIAL_DENATURE -> PcrProgramStage(
                id = baseId,
                name = kind.label,
                kind = kind,
                cycles = 1,
                steps = listOf(PcrTempStep("${baseId}_1", 1, 95.0, 3, PcrDurationUnit.MINUTES.symbol))
            )
            PcrStageKind.CYCLING -> PcrProgramStage(
                id = baseId,
                name = kind.label,
                kind = kind,
                cycles = 35,
                steps = listOf(
                    PcrTempStep("${baseId}_1", 1, 95.0, 30, PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep("${baseId}_2", 2, 58.0, 30, PcrDurationUnit.SECONDS.symbol),
                    PcrTempStep("${baseId}_3", 3, 72.0, 30, PcrDurationUnit.SECONDS.symbol)
                )
            )
            PcrStageKind.FINAL_EXTENSION -> PcrProgramStage(
                id = baseId,
                name = kind.label,
                kind = kind,
                cycles = 1,
                steps = listOf(PcrTempStep("${baseId}_1", 1, 72.0, 5, PcrDurationUnit.MINUTES.symbol))
            )
            PcrStageKind.HOLD -> PcrProgramStage(
                id = baseId,
                name = kind.label,
                kind = kind,
                cycles = 1,
                steps = listOf(PcrTempStep("${baseId}_1", 1, 4.0, 0, PcrDurationUnit.INFINITE.symbol))
            )
            PcrStageKind.CUSTOM -> PcrProgramStage(
                id = baseId,
                name = "自定义阶段",
                kind = kind,
                cycles = 1,
                steps = listOf(PcrTempStep("${baseId}_1", 1, 60.0, 30, PcrDurationUnit.SECONDS.symbol))
            )
        }
    }

    fun duplicateWithFreshIds(stages: List<PcrProgramStage>): List<PcrProgramStage> {
        val stamp = System.currentTimeMillis()
        return stages.mapIndexed { si, stage ->
            val sid = "st_${stamp}_$si"
            stage.copy(
                id = sid,
                steps = stage.steps.mapIndexed { ti, step ->
                    step.copy(id = "${sid}_$ti", stepNumber = ti + 1)
                }
            )
        }
    }

    fun toPreviewRows(stages: List<PcrProgramStage>): List<PcrProgramPreviewRow> {
        val rows = mutableListOf<PcrProgramPreviewRow>()
        for (stage in stages) {
            stage.steps.forEachIndexed { idx, step ->
                val tempStr = if (step.temperatureC % 1.0 == 0.0) {
                    "${step.temperatureC.toInt()}°C"
                } else {
                    "${step.temperatureC}°C"
                }
                val durStr = if (step.durationUnit == PcrDurationUnit.INFINITE.symbol) {
                    "无限保温"
                } else {
                    "${step.durationValue}${step.durationUnit}"
                }
                rows += PcrProgramPreviewRow(
                    stageName = stage.name.ifBlank { stage.kind.label },
                    stageKind = stage.kind,
                    stepNumber = idx + 1,
                    temperatureText = tempStr,
                    durationText = durStr,
                    cyclesText = if (stage.cycles > 1) "${stage.cycles} 次" else "1 次"
                )
            }
        }
        return rows
    }

    fun toReadableText(stages: List<PcrProgramStage>): String {
        if (stages.isEmpty()) return ""
        return stages.joinToString("; ") { stage ->
            val stepsText = stage.steps.joinToString(", ") { step ->
                val temp = if (step.temperatureC % 1.0 == 0.0) "${step.temperatureC.toInt()}°C" else "${step.temperatureC}°C"
                val dur = if (step.durationUnit == PcrDurationUnit.INFINITE.symbol) "∞" else "${step.durationValue}${step.durationUnit}"
                "$temp $dur"
            }
            if (stage.cycles > 1) "${stage.cycles}×($stepsText)" else stepsText
        }
    }

    fun stagesToJson(stages: List<PcrProgramStage>): JSONArray {
        val arr = JSONArray()
        for (stage in stages) {
            val stepsArr = JSONArray()
            for (step in stage.steps) {
                stepsArr.put(
                    JSONObject().apply {
                        put("id", step.id)
                        put("stepNumber", step.stepNumber)
                        put("temperatureC", step.temperatureC)
                        put("durationValue", step.durationValue)
                        put("durationUnit", step.durationUnit)
                        put("notes", step.notes)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", stage.id)
                    put("name", stage.name)
                    put("kind", stage.kind.name)
                    put("cycles", stage.cycles)
                    put("steps", stepsArr)
                }
            )
        }
        return arr
    }

    fun stagesFromJson(arr: JSONArray?): List<PcrProgramStage> {
        if (arr == null) return emptyList()
        val out = mutableListOf<PcrProgramStage>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
            val steps = mutableListOf<PcrTempStep>()
            for (j in 0 until stepsArr.length()) {
                val s = stepsArr.optJSONObject(j) ?: continue
                steps += PcrTempStep(
                    id = s.optString("id"),
                    stepNumber = s.optInt("stepNumber", j + 1),
                    temperatureC = s.optDouble("temperatureC", 95.0),
                    durationValue = s.optInt("durationValue", 30),
                    durationUnit = s.optString("durationUnit", PcrDurationUnit.SECONDS.symbol),
                    notes = s.optString("notes")
                )
            }
            out += PcrProgramStage(
                id = obj.optString("id"),
                name = obj.optString("name"),
                kind = PcrStageKind.fromName(obj.optString("kind")),
                cycles = obj.optInt("cycles", 1),
                steps = steps
            )
        }
        return out
    }

    private fun parseStepToken(token: String, stepNumber: Int): PcrTempStep? {
        val m = Regex("^(\\d+(?:\\.\\d+)?)\\s*(?:°?C|℃|度)\\s*(?:for|,|/|\\s+)?\\s*(\\d+|∞|hold|无限保温|保温)\\s*(s|sec|min|m|∞)?$", RegexOption.IGNORE_CASE)
            .matchEntire(token.trim()) ?: return null
        val temp = m.groupValues[1].toDoubleOrNull() ?: return null
        val durToken = m.groupValues[2]
        val unitToken = m.groupValues[3].lowercase(Locale.ROOT)
        val isInf = durToken == "∞" || durToken.equals("hold", ignoreCase = true) ||
            durToken == "无限保温" || durToken == "保温" || unitToken == "∞"
        val unit = when {
            isInf -> PcrDurationUnit.INFINITE.symbol
            unitToken.startsWith("m") -> PcrDurationUnit.MINUTES.symbol
            unitToken.startsWith("s") -> PcrDurationUnit.SECONDS.symbol
            else -> return null
        }
        val durVal = if (unit == PcrDurationUnit.INFINITE.symbol) 0 else durToken.toIntOrNull() ?: return null
        return PcrTempStep(
            id = "legacy_step_$stepNumber",
            stepNumber = stepNumber,
            temperatureC = temp,
            durationValue = durVal,
            durationUnit = unit
        )
    }

    fun tryParseLegacyProgram(raw: String): Pair<List<PcrProgramStage>, Boolean> {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return emptyList<PcrProgramStage>() to true
        val parts = cleaned.split(Regex("[;；]+")).map { it.trim() }.filter { it.isNotEmpty() }
        val cycleRegex = Regex("^(\\d+)\\s*[×xX*]\\s*\\((.+)\\)$")
        val stages = mutableListOf<PcrProgramStage>()
        parts.forEachIndexed { idx, part ->
            val cm = cycleRegex.matchEntire(part)
            val cycles = cm?.groupValues?.get(1)?.toIntOrNull() ?: 1
            val body = cm?.groupValues?.get(2) ?: part
            val stepTokens = body.split(Regex("[,，]+")).map { it.trim() }.filter { it.isNotEmpty() }
            if (stepTokens.isEmpty()) return emptyList<PcrProgramStage>() to false
            val steps = stepTokens.mapIndexed { si, tok ->
                parseStepToken(tok, si + 1) ?: return emptyList<PcrProgramStage>() to false
            }
            val kind = when {
                cycles > 1 -> PcrStageKind.CYCLING
                steps.any { it.durationUnit == PcrDurationUnit.INFINITE.symbol || it.temperatureC <= 12.0 } -> PcrStageKind.HOLD
                idx == 0 -> PcrStageKind.INITIAL_DENATURE
                idx == parts.lastIndex -> PcrStageKind.FINAL_EXTENSION
                else -> PcrStageKind.CUSTOM
            }
            stages += PcrProgramStage(
                id = "legacy_stage_$idx",
                name = kind.label,
                kind = kind,
                cycles = cycles,
                steps = steps
            )
        }
        return stages to true
    }
}

object PcrMixCalculator {
    val SUPPORTED_GEL_FORMATS: Set<Int> = setOf(25, 27)

    fun calculateSummary(sampleCount: Int, gelFormatWells: Int): PcrCalculationSummary {
        if (!SUPPORTED_GEL_FORMATS.contains(gelFormatWells)) {
            return PcrCalculationSummary(
                gelFormatWells = gelFormatWells,
                sampleCount = sampleCount,
                isValid = false,
                blockReason = "仅支持 25 孔或 27 孔凝胶规格"
            )
        }
        val samplesPerRow = gelFormatWells - 2
        if (sampleCount <= 0) {
            return PcrCalculationSummary(
                gelFormatWells = gelFormatWells,
                sampleCount = 0,
                samplesPerRow = samplesPerRow,
                isValid = false,
                blockReason = "至少需要选择 1 个样本才可计算 PCR 配液"
            )
        }
        val rows = (sampleCount.toLong() + samplesPerRow - 1) / samplesPerRow
        val rowsNeeded = rows.toInt()
        val positiveControls = rowsNeeded
        val negativeControls = rowsNeeded
        val pcrReactions = sampleCount.toLong() + positiveControls + negativeControls
        // One additional common-mix portion per 10 reaction tubes (including controls),
        // rounded up. DNA templates and Marker do not receive these extra portions.
        val lossReactions = (pcrReactions + 9) / 10
        val totalReactions = pcrReactions + lossReactions
        if (totalReactions > Int.MAX_VALUE) {
            return PcrCalculationSummary(
                gelFormatWells = gelFormatWells, sampleCount = sampleCount,
                samplesPerRow = samplesPerRow, formulaVersion = 2,
                blockReason = "反应数量超出有效计算范围"
            )
        }
        return PcrCalculationSummary(
            gelFormatWells = gelFormatWells,
            sampleCount = sampleCount,
            samplesPerRow = samplesPerRow,
            rowsNeeded = rowsNeeded,
            positiveControls = positiveControls,
            negativeControls = negativeControls,
            ladderLanes = 0,
            totalReactions = totalReactions.toInt(),
            isValid = true,
            blockReason = "",
            formulaVersion = 2,
            lossReactions = lossReactions.toInt()
        )
    }

    fun buildMixLines(
        summary: PcrCalculationSummary,
        recipeItems: List<PcrRecipeIngredient>,
        existingOverrides: Map<String, MixOverrideInput> = emptyMap()
    ): List<PcrMixLineSnapshot> {
        val tubeCount = summary.sampleCount + summary.positiveControls + summary.negativeControls
        return recipeItems.map { item ->
            val multiplier = if (item.isCommonMasterMix) summary.totalReactions else tubeCount
            val calc = round2(item.singleRxnVolumeUl * multiplier)
            val override = existingOverrides[item.name]
            val actual = if (override != null) round2(override.actualVolumeUl) else calc
            val isOverridden = override != null
            PcrMixLineSnapshot(
                name = item.name,
                singleRxnVolumeUl = item.singleRxnVolumeUl,
                unit = item.unit,
                isCommonMasterMix = item.isCommonMasterMix,
                reactionMultiplier = multiplier,
                calculatedVolumeUl = calc,
                actualVolumeUl = actual,
                isOverridden = isOverridden,
                overrideReason = override?.reason.orEmpty(),
                overriddenBy = override?.overriddenBy.orEmpty(),
                overriddenAt = if (isOverridden) nowIso() else ""
            )
        }
    }
}

object ParentalInheritanceEngine {
    private val erbb4Regex = Regex("ErbB4[-\\w]*\\s*(F/F|F/\\+|\\+/+)", RegexOption.IGNORE_CASE)
    private val villinRegex = Regex("Villin[-\\w]*\\s*(Cre\\+/-|Cre-/-|\\+/-|-/-)", RegexOption.IGNORE_CASE)

    private fun extractLocusMap(genotype: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        erbb4Regex.find(genotype)?.let { out["ErbB4"] = it.groupValues[1] }
        villinRegex.find(genotype)?.let { out["Cre"] = it.groupValues[1] }
        return out
    }

    private fun erbb4Alleles(call: String): Pair<String, String>? = when (call) {
        "F/F" -> "F" to "F"
        "F/+" -> "F" to "+"
        "+/+" -> "+" to "+"
        else -> null
    }

    private fun crossErbb4(sireCall: String, damCall: String): List<String> {
        val sa = erbb4Alleles(sireCall) ?: return emptyList()
        val da = erbb4Alleles(damCall) ?: return emptyList()
        val combos = linkedSetOf<String>()
        for (a in listOf(sa.first, sa.second)) {
            for (b in listOf(da.first, da.second)) {
                val pair = when {
                    a == "F" && b == "F" -> "F/F"
                    a == "+" && b == "+" -> "+/+"
                    else -> "F/+"
                }
                combos += pair
            }
        }
        return combos.toList()
    }

    private fun crossDominantCre(sireCall: String, damCall: String): List<String> {
        val sPos = sireCall.contains("+")
        val dPos = damCall.contains("+")
        val sNeg = sireCall.contains("-/-")
        val dNeg = damCall.contains("-/-")
        return when {
            sNeg && dNeg -> listOf("Cre-/-")
            sPos || dPos -> listOf("Cre+/-", "Cre-/-")
            else -> emptyList()
        }
    }

    fun inferForMouse(
        mouse: Mouse,
        allMice: List<Mouse>,
        litters: List<Litter>,
        genes: List<Gene>,
        versionsById: Map<String, GeneAssayVersion> = emptyMap()
    ): List<BreedingGenotypeInference> {
        val litter = litters.firstOrNull {
            mouse.litterId.isNotBlank() && normalizeLitterId(it.id) == normalizeLitterId(mouse.litterId)
        }
        if (litter == null) {
            return listOf(
                BreedingGenotypeInference(
                    mouseId = mouse.id,
                    geneId = "__none__",
                    geneName = "",
                    inferenceStatus = InferenceStatus.UNDETERMINED,
                    requiresPcr = true,
                    theoreticalOutcomes = emptyList(),
                    reason = "缺少关联窝号或亲本档案信息，无法自动判断，请人工确认是否纳入检测",
                    selectedForTest = false
                )
            )
        }
        val byId = allMice.associateBy { it.id }
        val sire = byId[litter.sireId]
        val dam = byId[litter.damId]
        val sireMap = extractLocusMap(sire?.genotype.orEmpty())
        val damMap = extractLocusMap(dam?.genotype.orEmpty())
        val results = mutableListOf<BreedingGenotypeInference>()

        for (gene in genes) {
            val gKey = "${gene.shortName} ${gene.name}".uppercase(Locale.ROOT)
            val locus = when {
                gKey.contains("ERBB4") -> "ErbB4"
                gKey.contains("CRE") -> "Cre"
                else -> null
            } ?: continue
            val sc = sireMap[locus]
            val dc = damMap[locus]
            if (sc == null && dc == null) continue
            val outcomes = when {
                sc == null || dc == null -> emptyList()
                locus == "ErbB4" -> crossErbb4(sc, dc)
                else -> crossDominantCre(sc, dc)
            }
            val sDisplay = sc ?: "未知"
            val dDisplay = dc ?: "未知"
            val inference = when {
                outcomes.isEmpty() -> BreedingGenotypeInference(
                    mouseId = mouse.id,
                    geneId = gene.id,
                    geneName = gene.shortName.ifBlank { gene.name },
                    inferenceStatus = InferenceStatus.UNDETERMINED,
                    requiresPcr = true,
                    theoreticalOutcomes = emptyList(),
                    reason = "双亲基因型($sDisplay × $dDisplay)信息不足以自动推导",
                    selectedForTest = true
                )
                outcomes.size == 1 -> BreedingGenotypeInference(
                    mouseId = mouse.id,
                    geneId = gene.id,
                    geneName = gene.shortName.ifBlank { gene.name },
                    inferenceStatus = InferenceStatus.THEORETICAL_KNOWN,
                    requiresPcr = false,
                    theoreticalOutcomes = outcomes,
                    reason = "双亲($sDisplay × $dDisplay)理论稳定遗传，无需常规 PCR",
                    selectedForTest = false
                )
                else -> BreedingGenotypeInference(
                    mouseId = mouse.id,
                    geneId = gene.id,
                    geneName = gene.shortName.ifBlank { gene.name },
                    inferenceStatus = InferenceStatus.RECOMMENDED,
                    requiresPcr = true,
                    theoreticalOutcomes = outcomes,
                    reason = "双亲($sDisplay × $dDisplay)存在多基因型分离 (${outcomes.joinToString(" / ")})，建议检测",
                    selectedForTest = true
                )
            }
            results += inference
        }

        if (results.isEmpty()) {
            return listOf(
                BreedingGenotypeInference(
                    mouseId = mouse.id,
                    geneId = "__none__",
                    geneName = "",
                    inferenceStatus = InferenceStatus.UNDETERMINED,
                    requiresPcr = true,
                    theoreticalOutcomes = emptyList(),
                    reason = "亲本未记录标准位点基因型，请人工勾选需要鉴定的基因",
                    selectedForTest = false
                )
            )
        }
        return results
    }
}

object GenotypeStringMerger {
    fun formatLocusTerm(geneName: String, result: String): String {
        val g = geneName.trim()
        val r = result.trim()
        if (g.isEmpty()) return r
        if (r.isEmpty()) return g
        return if (g.contains("Cre", ignoreCase = true) && r.startsWith("Cre", ignoreCase = true)) {
            "$g ${r.substring(3)}"
        } else {
            "$g $r"
        }
    }

    fun mergeGenotype(existingGenotype: String, updatesByGeneName: Map<String, String>): String {
        if (updatesByGeneName.isEmpty()) return existingGenotype
        val trimmed = existingGenotype.trim()
        val existingParts = if (trimmed.isEmpty() || trimmed == "待鉴定" || trimmed == "待测" || trimmed == "未知") {
            mutableListOf()
        } else {
            trimmed.split(Regex("[;；]+")).map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        }
        for ((geneName, result) in updatesByGeneName) {
            val formatted = formatLocusTerm(geneName, result)
            val idx = existingParts.indexOfFirst { it.startsWith(geneName.trim(), ignoreCase = true) }
            if (idx >= 0) {
                existingParts[idx] = formatted
            } else {
                existingParts += formatted
            }
        }
        return existingParts.joinToString("; ")
    }
}

object GelInterpretationValidator {
    fun parseBucketSampleNumbers(raw: String): Pair<List<Int>, List<String>> {
        val nums = mutableListOf<Int>()
        val invalid = mutableListOf<String>()
        raw.split(Regex("[,，、\\s]+")).map { it.trim() }.filter { it.isNotEmpty() }.forEach { tok ->
            val n = tok.removePrefix("#").toIntOrNull()
            if (n != null && n > 0) nums += n else invalid += tok
        }
        return nums.distinct() to invalid
    }

    fun validateTask(
        task: PCRTask,
        samples: List<GenotypingSample>,
        gels: List<PCRGelImage>,
        laneMappings: List<PCRLaneMapping>,
        interpretations: List<PCRInterpretation>
    ): GelValidationReport {
        val issues = mutableListOf<GelValidationIssue>()
        val validSampleNums = task.sampleNumbers.toSet().ifEmpty { samples.map { it.sampleNumber }.toSet() }
        val bySampleNum = interpretations.groupBy { it.sampleNumber }

        for ((num, list) in bySampleNum) {
            if (validSampleNums.isNotEmpty() && !validSampleNums.contains(num)) {
                issues += GelValidationIssue(
                    isBlockingError = true,
                    title = "样本号超范围",
                    detail = "样本 #$num 不属于当前批次样本列表"
                )
            }
            val distinctResults = list.map { it.resultValue.trim() }.filter { it.isNotEmpty() }.distinct()
            if (distinctResults.size > 1) {
                issues += GelValidationIssue(
                    isBlockingError = true,
                    title = "同一样本存在冲突判读",
                    detail = "样本 #$num 同时被填入：${distinctResults.joinToString(" 与 ")}"
                )
            }
        }

        val sampleLanes = laneMappings.filter { it.sampleNumber != null }
        sampleLanes.groupBy { it.sampleNumber!! }.forEach { (num, list) ->
            if (list.size > 1) {
                val lanesText = list.joinToString(",") { it.laneNumber.toString() }
                issues += GelValidationIssue(
                    isBlockingError = false,
                    title = "泳道映射重复",
                    detail = "样本 #$num 被重复分配到泳道 $lanesText"
                )
            }
        }

        val interpretedNums = interpretations.filter { it.resultValue.isNotBlank() }.map { it.sampleNumber }.toSet()
        val missingNums = validSampleNums.filter { !interpretedNums.contains(it) }.sorted()
        if (missingNums.isNotEmpty()) {
            val preview = missingNums.take(6).joinToString(", #")
            val suffix = if (missingNums.size > 6) " 等" else ""
            issues += GelValidationIssue(
                isBlockingError = false,
                title = "存在未判读样本",
                detail = "以下样本尚未填写判读：#$preview$suffix"
            )
        }

        val hasPos = laneMappings.any { it.laneType == GenotypingStatuses.LANE_POS_CTRL }
        val hasNeg = laneMappings.any { it.laneType == GenotypingStatuses.LANE_NEG_CTRL }
        if (gels.isNotEmpty() && laneMappings.isNotEmpty() && (!hasPos || !hasNeg)) {
            issues += GelValidationIssue(
                isBlockingError = false,
                title = "质控泳道未标全",
                detail = "建议在泳道映射中标明阳性对照与阴性对照孔位"
            )
        }
        return GelValidationReport(issues)
    }
}

object GenotypingSheetFormatter {
    private fun csvCell(raw: String): String {
        val cleaned = raw.replace("\r", " ").replace("\n", " ")
        return if (cleaned.contains(",") || cleaned.contains("\"")) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else cleaned
    }

    fun buildTailClippingCsv(
        batch: GenotypingBatch,
        samples: List<GenotypingSample>,
        genesById: Map<String, Gene>
    ): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("批次号,${csvCell(batch.batchCode)},批次名称,${csvCell(batch.name)},日期,${csvCell(batch.date)},操作人,${csvCell(batch.operator)}")
        sb.appendLine("批次内样本号,小鼠内部ID,剪趾编号,笼号,窝号,性别,现基因型,推荐检测基因,剪尾状态,备注")
        for (s in samples.sortedBy { it.sampleNumber }) {
            val genesText = s.recommendedGeneIds.mapNotNull { id ->
                genesById[id]?.let { it.shortName.ifBlank { it.name } }
            }.joinToString(" / ")
            sb.appendLine(
                listOf(
                    "#${s.sampleNumber}", s.mouseId, s.toeIdSnapshot, s.cageIdSnapshot,
                    s.litterIdSnapshot, s.genderSnapshot, s.existingGenotypeSnapshot,
                    genesText, s.clipStatus, s.notes
                ).joinToString(",") { csvCell(it) }
            )
        }
        return sb.toString()
    }

    fun batchMix(batch: GenotypingBatch, tasks: List<PCRTask>, samples: List<GenotypingSample>): String =
        "\uFEFF" + tasks.filter { it.batchId == batch.id }.joinToString("\n\n") {
            buildPcrMixCsv(batch, it, samples.filter { s -> s.batchId == batch.id }).removePrefix("\uFEFF")
        }

    fun buildPcrMixCsv(
        batch: GenotypingBatch,
        task: PCRTask,
        samples: List<GenotypingSample>
    ): String {
        val calc = task.calculation
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("批次,${csvCell(batch.batchCode)},PCR任务,${csvCell(task.name)},基因,${csvCell(task.geneName)},检测类型,${csvCell(task.assayType)},版本,${csvCell(task.assayVersionLabel)}")
        val extra = if (calc.formulaVersion >= 2) {
            "损耗=${calc.lossReactions},Marker=手动设置不计配液"
        } else {
            "历史公式v1,Ladder=${calc.ladderLanes}"
        }
        sb.appendLine("凝胶规格,${task.gelFormatWells}孔,S=${calc.sampleCount},排数=${calc.rowsNeeded},Pos=${calc.positiveControls},Neg=${calc.negativeControls},$extra,N_total=${calc.totalReactions}")
        sb.appendLine("体系名称,组分名称,体系分类,单管用量,乘数,计算总量,实际配置量,单位,调整原因")
        fun appendSnapshotLines(systemLabel: String, snapshot: PcrRecipeSnapshot) {
            for (l in snapshot.items) {
                val category = if (l.isCommonMasterMix) "公共MasterMix" else "单管独立添加"
                sb.appendLine(
                    listOf(
                        systemLabel,
                        l.name,
                        category,
                        l.singleRxnVolumeUl.toString(),
                        l.reactionMultiplier.toString(),
                        l.calculatedVolumeUl.toString(),
                        l.actualVolumeUl.toString(),
                        l.unit,
                        l.overrideReason
                    ).joinToString(",") { csvCell(it) }
                )
            }
        }
        appendSnapshotLines(task.recipeSnapshot.systemTitle.ifBlank { "主检测体系" }, task.recipeSnapshot)
        task.controlRecipeSnapshot?.let { ctrl ->
            appendSnapshotLines(ctrl.systemTitle.ifBlank { "WT 内参体系" }, ctrl)
        }
        sb.appendLine()
        sb.appendLine("上样样本顺序号,小鼠内部ID,剪趾编号,笼号")
        val selectedIds = task.sampleIds.toSet()
        val orderedSamples = samples.filter { it.id in selectedIds }.sortedBy { it.sampleNumber }
        for (s in orderedSamples) {
            sb.appendLine(
                listOf("#${s.sampleNumber}", s.mouseId, s.toeIdSnapshot, s.cageIdSnapshot)
                    .joinToString(",") { csvCell(it) }
            )
        }
        return sb.toString()
    }
}
