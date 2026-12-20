package com.example.data

import java.util.UUID

enum class AssayTypeOption(val label: String, val systemCount: Int, val shortHint: String) {
    SINGLE_PCR("常规 PCR", 1, "单套目标基因引物体系，按目标条带判定基因型。"),
    MULTIPLEX_PCR("多重 PCR", 1, "同一反应体系中使用多对引物，按多条带组合判定。"),
    TARGET_PLUS_CONTROL("目标基因 + 内参 PCR", 2, "目标基因与 WT/内参分别配制体系、分别进行 PCR。"),
    OTHER("其他", 1, "请补充具体检测方法及判读规则。");

    companion object {
        fun fromLabel(value: String): AssayTypeOption =
            entries.firstOrNull { it.label == value } ?: OTHER

        fun normalizeLegacy(value: String, customName: String = ""): Pair<String, String> = when (value.trim()) {
            "常规PCR", "常规 PCR", "单重 PCR", "单条带 PCR" -> SINGLE_PCR.label to ""
            "三引物多重 PCR", "多重PCR", "多重 PCR", "双条带 PCR" -> MULTIPLEX_PCR.label to ""
            "内参双对引物PCR", "目标基因 + 内参 PCR", "目标基因+内参 PCR" -> TARGET_PLUS_CONTROL.label to ""
            else -> if (value.isBlank()) SINGLE_PCR.label to "" else OTHER.label to customName.ifBlank { value.trim() }
        }
    }
}

enum class InferenceStatus(val label: String) {
    RECOMMENDED("推荐检测"),
    THEORETICAL_KNOWN("理论已知"),
    UNDETERMINED("无法自动判断")
}

object GenotypingStatuses {
    const val LANE_LADDER = "LADDER"
    const val LANE_SAMPLE = "SAMPLE"
    const val LANE_EMPTY = "EMPTY"
    const val LANE_UNLOADED = LANE_EMPTY
    val ALL_LANE_TYPES: List<Pair<String, String>> = listOf(
        LANE_LADDER to "Marker / Ladder", LANE_SAMPLE to "样本", LANE_POS_CTRL to "阳性对照",
        LANE_NEG_CTRL to "阴性对照", LANE_EMPTY to "空孔"
    )
    const val LANE_POS_CTRL = "POS_CTRL"
    const val LANE_NEG_CTRL = "NEG_CTRL"
    const val NON_GENO_WEAK_REVIEW = "条带弱，待复核"
    const val NON_GENO_NOT_TESTED = "未检测"
    const val NON_GENO_ANOMALY_REVIEW = "异常组合/待复核"
    const val SUMMARY_PARTIAL = "部分完成"
    const val SUMMARY_COMPLETE = "已完成"
    const val SUMMARY_PENDING_REVIEW = "待复核"
    const val BATCH_CONFIRMED = "已确认"
    const val BATCH_CLIPPING = "剪尾中"
    const val BATCH_PCR_RUNNING = "PCR进行中"
    const val BATCH_CLIPPING = "剪尾中"
    const val BATCH_PCR_RUNNING = "PCR进行中"
    const val CLIP_CLIPPED = "已剪尾"
    const val CLIP_UNCLIPPED = "未剪尾"
    const val CLIP_FAILED = "剪尾失败"
    const val CLIP_LOST = "样本丢失"
    val ALL_CLIP_STATUSES: List<String> = listOf(CLIP_UNCLIPPED, CLIP_CLIPPED, CLIP_FAILED, CLIP_LOST)
    val NON_GENOTYPE_OPTIONS: List<String> = listOf(
        NON_GENO_WEAK_REVIEW, NON_GENO_NOT_TESTED, NON_GENO_ANOMALY_REVIEW
    )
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
    val currentVersionId: String = "",
    val defaultNotes: String = ""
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
    val shouldAppear: Boolean = true,
    val targetSystem: PcrSystemTag = PcrSystemTag.PRIMARY,
    val meaning: String = ""
) {
    fun formattedLabel(): String = if (sizeBp == null) label else "$label: $sizeBp bp"
}

data class GenotypeComboRule(
    val id: String = UUID.randomUUID().toString(),
    val resultLabel: String = "",
    val requiredBands: Map<String, Boolean> = emptyMap(),
    val bandStates: Map<String, Boolean> = requiredBands,
    val notes: String = ""
)

data class PcrRecipeIngredient(
    val name: String,
    val singleRxnVolumeUl: Double,
    val unit: String = "μL",
    val isCommonMasterMix: Boolean = false,
    val notes: String = ""
)

enum class PcrSystemTag { PRIMARY, CONTROL }

enum class PrimerDirection(val code: String, val label: String) {
    F("F", "正向引物"), R("R", "反向引物"), R1("R1", "反向引物 1"), R2("R2", "反向引物 2")
}

enum class PcrDurationUnit(val symbol: String) {
    SECOND("s"), MINUTE("min"), INFINITE("∞")
}

data class PrimerSpec(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val direction: String = "",
    val sequence: String = "",
    val volumeUl: Double = 0.0,
    val systemTag: PcrSystemTag = PcrSystemTag.PRIMARY,
    val targetSystem: PcrSystemTag = systemTag
) {
    val displaySummary: String get() = listOf(name, direction, sequence).filter(String::isNotBlank).joinToString(" · ")
}

enum class PcrStageKind {
    INITIAL_DENATURE, CYCLING, FINAL_EXTENSION, HOLD, OTHER;

    val label: String get() = when (this) {
        INITIAL_DENATURE -> "预变性"
        CYCLING -> "循环扩增"
        FINAL_EXTENSION -> "终延伸"
        HOLD -> "保温"
        OTHER -> "其他"
    }
}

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
    val versionNumber: Int = 1,
    val primerF: String = "",
    val primerR1: String = "",
    val primerR2: String = "",
    val tm: Double = 60.0,
    val interpretationOptions: List<String> = emptyList(),
    val positiveControlInfo: String = "",
    val negativeControlInfo: String = "",
    val legacyProgramNeedsReview: Boolean = false,
    val controlPcrProgram: String = "",
    val createdAt: String = nowIso(),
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
            rule.bandStates.all { (band, present) -> observed[band] == present }
        }
        if (matched != null) return matched.resultLabel
        return GenotypingStatuses.NON_GENO_ANOMALY_REVIEW
    }
    fun effectiveRecipeItems(): List<PcrRecipeIngredient> = recipeItems
    fun effectivePrimers(): List<PrimerSpec> = primers.ifEmpty {
        listOfNotNull(
            primerF.takeIf(String::isNotBlank)?.let { PrimerSpec(name = it, direction = "F") },
            primerR1.takeIf(String::isNotBlank)?.let { PrimerSpec(name = it, direction = "R1") },
            primerR2.takeIf(String::isNotBlank)?.let { PrimerSpec(name = it, direction = "R2") }
        )
    }
    fun effectiveProgramStages(): List<PcrProgramStage> =
        programStages.ifEmpty { PcrProgramFormatter.tryParseLegacyProgram(pcrProgram).first }
    fun effectiveControlRecipeItems(): List<PcrRecipeIngredient> = controlRecipeItems
    fun allInterpretationOptions(): List<String> =
        (interpretationOptions + genotypeRules.map { it.resultLabel }).map(String::trim).filter(String::isNotBlank).distinct()
    val bandsSummary: String get() = expectedBands.joinToString("、") { it.formattedLabel() }
}

data class InterpretationEntryInput(
    val sampleId: String,
    val sampleNumber: Int,
    val gelId: String,
    val laneNumber: Int?,
    val resultValue: String,
    val isNonGenotypeStatus: Boolean = false,
    val notes: String = ""
) {
    val gelImageId: String get() = gelId
    val note: String get() = notes
}

data class MixOverrideInput(
    val actualVolumeUl: Double,
    val reason: String = "",
    val operator: String = ""
)

enum class MachineGelPreset(
    val label: String,
    val defaultWellsPerRow: Int,
    val defaultZoom: Float = 1f,
    val defaultHorizontalAdjust: Float = 0f,
    val defaultVerticalAdjust: Float = 0f
) {
    LAB_25_WELL("25 孔胶板", 25),
    LAB_27_WELL("27 孔胶板", 27),
    CUSTOM("自定义", 25)
}

data class PCRLaneMapping(
    val id: String,
    val gelId: String = "",
    val taskId: String = "",
    val laneNumber: Int = 1,
    val laneType: String = GenotypingStatuses.LANE_EMPTY,
    val sampleId: String? = null,
    val sampleNumber: Int? = null,
    val isEnabled: Boolean = true,
    val confirmed: Boolean = isEnabled
) {
    val gelImageId: String get() = gelId
}

data class PcrProgramPreviewRow(
    val stageName: String,
    val stepNumber: Int,
    val temperatureText: String,
    val durationText: String,
    val cyclesText: String
)

typealias PcrPreviewRow = PcrProgramPreviewRow

object PcrProgramFormatter {
    fun toPreviewRows(stages: List<PcrProgramStage>): List<PcrPreviewRow> =
        stages.flatMap { stage ->
            stage.steps.map { step ->
                val duration = when {
                    step.durationUnit == "∞" -> "无限保温"
                    else -> "${step.durationValue} ${step.durationUnit}"
                }
                PcrPreviewRow(
                    stageName = stage.name,
                    stepNumber = step.stepNumber,
                    temperatureText = "${step.temperatureC} ℃",
                    durationText = duration,
                    cyclesText = if (stage.kind == PcrStageKind.CYCLING) "${stage.cycles} 次" else ""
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

    fun createBlankStage(kind: PcrStageKind, index: Int): PcrProgramStage {
        val defaultStep = when (kind) {
            PcrStageKind.INITIAL_DENATURE -> PcrTempStep(stepNumber = 1, temperatureC = 95.0, durationValue = 3, durationUnit = "min")
            PcrStageKind.CYCLING -> PcrTempStep(stepNumber = 1, temperatureC = 95.0, durationValue = 30, durationUnit = "s")
            PcrStageKind.FINAL_EXTENSION -> PcrTempStep(stepNumber = 1, temperatureC = 72.0, durationValue = 5, durationUnit = "min")
            PcrStageKind.HOLD -> PcrTempStep(stepNumber = 1, temperatureC = 4.0, durationValue = 0, durationUnit = "∞")
            PcrStageKind.OTHER -> PcrTempStep(stepNumber = 1, temperatureC = 0.0, durationValue = 30, durationUnit = "s")
        }
        return PcrProgramStage(
            name = kind.label,
            kind = kind,
            cycles = if (kind == PcrStageKind.CYCLING) 35 else 1,
            steps = listOf(defaultStep.copy(id = "step_${index}_1"))
        )
    }
}

data class ReactionBalanceReport(
    val targetTotalUl: Double,
    val usedWithoutWaterUl: Double,
    val autoWaterUl: Double,
    val isOverVolume: Boolean,
    val errorMessage: String? = null
)

object PcrRecipeHelper {
    const val DEFAULT_TOTAL_VOLUME_UL = 20.0

    fun createDefaultNewGenePrimers(): List<PrimerSpec> = listOf(
        PrimerSpec(name = "Forward primer", direction = "F", volumeUl = 1.0),
        PrimerSpec(name = "Reverse primer", direction = "R", volumeUl = 1.0)
    )
    fun createDefaultNewGeneComponents(): List<PcrRecipeIngredient> = listOf(
        PcrRecipeIngredient("PCR Mix", 10.0, "μL", true),
        PcrRecipeIngredient("DNA 模板", 2.0, "μL", false)
    )
    fun evaluateBalance(targetTotalUl: Double, components: List<PcrRecipeIngredient>, primers: List<PrimerSpec>): ReactionBalanceReport {
        val used = components.sumOf { it.singleRxnVolumeUl } + primers.sumOf { it.volumeUl }
        val water = targetTotalUl - used
        return ReactionBalanceReport(
            targetTotalUl = targetTotalUl,
            usedWithoutWaterUl = used,
            autoWaterUl = water.coerceAtLeast(0.0),
            isOverVolume = water < 0.0,
            errorMessage = if (water < 0.0) "配方总体积超出反应体系" else null
        )
    }
    fun assembleFullRecipeItems(
        targetTotalUl: Double,
        components: List<PcrRecipeIngredient>,
        primers: List<PrimerSpec>,
        autoCalcWater: Boolean
    ): List<PcrRecipeIngredient> {
        if (!autoCalcWater) return components + primers.map { PcrRecipeIngredient(it.name, it.volumeUl, "μL", false) }
        val balance = evaluateBalance(targetTotalUl, components, primers)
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
    val createdAt: String = nowIso(),
    val nextSampleNumber: Int = 1,
    val selectedGeneIds: List<String> = emptyList()
)

data class PcrMixCalculation(
    val sampleCount: Int = 0,
    val samplesPerRow: Int = 23,
    val rowsNeeded: Int = 0,
    val positiveControls: Int = 0,
    val negativeControls: Int = 0,
    val ladderLanes: Int = 0,
    val totalReactions: Int = 0,
    val isValid: Boolean = sampleCount > 0,
    val gelFormatWells: Int = 25,
    val blockReason: String = if (sampleCount <= 0) "请至少选择一个 PCR 样本" else ""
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
    val overrideOperator: String = "",
    val unit: String = "μL"
)

data class PcrRecipeSnapshot(
    val items: List<PcrRecipeLine> = emptyList(),
    val expectedBandsSummary: String = "",
    val programStages: List<PcrProgramStage> = emptyList(),
    val interpretationOptions: List<String> = emptyList(),
    val systemTitle: String = "目标基因体系",
    val totalVolumeUl: Double = 20.0,
    val primerSummary: String = "",
    val pcrProgram: String = "",
    val positiveControlInfo: String = ""
)

typealias PcrMixLineSnapshot = PcrRecipeLine
typealias PcrCalculationSummary = PcrMixCalculation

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
    val notes: String = "",
    val createdAt: String = "",
    val sampleNumbers: List<Int> = emptyList(),
    val gelFormatWells: Int = 25,
    val assayVersionLabel: String = "",
    val assayType: String = ""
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
    val notes: String = "",
    val displayOrder: Int = 0,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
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
    val gelId: String = "",
    val laneNumber: Int? = null,
    val resultValue: String,
    val version: Int = 1,
    val revisions: List<GelInterpretationRevision> = emptyList(),
    val notes: String = "",
    val isNonGenotypeStatus: Boolean = resultValue in GenotypingStatuses.NON_GENOTYPE_OPTIONS
) {
    val gelImageId: String get() = gelId
}

data class GenotypingSample(
    val id: String,
    val batchId: String,
    val mouseId: String,
    val sampleNumber: Int,
    val selectedGeneIds: List<String> = emptyList(),
    val clipStatus: String = "待采样",
    val toeIdSnapshot: String = "",
    val cageIdSnapshot: String = "",
    val recommendedGeneIds: List<String> = emptyList(),
    val litterIdSnapshot: String = "",
    val genderSnapshot: String = "未定"
)


/**
 * Mendelian inference is intentionally conservative: it only calculates a locus
 * when both parents have an explicitly identifiable diploid allele pair.
 * Combined multi-gene genotype strings are never guessed across loci.
 */
object ParentalInheritanceEngine {
    private val allelePair = Regex("""([A-Za-z0-9+−-]+)\s*/\s*([A-Za-z0-9+−-]+)""")

    fun inferForMouse(
        mouse: Mouse,
        mice: List<Mouse>,
        litters: List<Litter>,
        genes: List<Gene>,
        versionsById: Map<String, GeneAssayVersion>
    ): List<BreedingGenotypeInference> {
        val litter = litters.firstOrNull { it.id.equals(mouse.litterId, true) }
        val sire = litter?.sireId?.let { parentRef -> mice.firstOrNull {
            it.id.equals(parentRef, true) || it.toeId.equals(parentRef, true)
        } }
        val dam = litter?.damId?.let { parentRef -> mice.firstOrNull {
            it.id.equals(parentRef, true) || it.toeId.equals(parentRef, true)
        } }
        return genes.filter { it.isActive }.map { gene ->
            val sirePair = sire?.let { extractAlleles(it.genotype, gene, genes.size) }
            val damPair = dam?.let { extractAlleles(it.genotype, gene, genes.size) }
            val outcomes = if (sirePair != null && damPair != null) {
                (sirePair.flatMap { paternal -> damPair.map { maternal -> canonicalPair(paternal, maternal) } })
                    .distinct().sorted()
            } else emptyList()
            val status = when {
                outcomes.isEmpty() -> InferenceStatus.UNDETERMINED
                outcomes.size == 1 -> InferenceStatus.THEORETICAL_KNOWN
                else -> InferenceStatus.RECOMMENDED
            }
            val reason = when {
                litter == null -> "未找到所属窝记录，无法定位亲本"
                sire == null || dam == null -> "亲本档案不完整，无法同时读取父母本基因型"
                sirePair == null || damPair == null -> "亲本基因型未明确标注该位点的两个等位基因"
                outcomes.size == 1 -> "父母本组合仅产生一种理论结果；仍应按实验方案决定是否抽检"
                else -> "父母本组合存在多种理论结果，建议进行 PCR 鉴定"
            }
            BreedingGenotypeInference(
                mouseId = mouse.id,
                geneId = gene.id,
                inferenceStatus = status,
                requiresPcr = status != InferenceStatus.THEORETICAL_KNOWN,
                theoreticalOutcomes = outcomes,
                geneName = gene.shortName.ifBlank { gene.name },
                selectedForTest = status == InferenceStatus.RECOMMENDED || status == InferenceStatus.UNDETERMINED,
                reason = reason
            )
        }
    }

    private fun extractAlleles(genotype: String, gene: Gene, geneCount: Int): List<String>? {
        val raw = genotype.trim()
        if (raw.isBlank() || raw in setOf("待鉴定", "未鉴定", "未知", "待检测")) return null
        val tokens = raw.split(Regex("[;；,，\\n]")).map(String::trim).filter(String::isNotBlank)
        val geneKeys = listOf(gene.shortName, gene.name).filter(String::isNotBlank)
        val candidate = tokens.firstOrNull { token ->
            geneKeys.any { key -> token.contains(key, ignoreCase = true) }
        } ?: if (geneCount == 1) raw else return null
        val pair = allelePair.find(candidate)?.groupValues?.drop(1) ?: return null
        return pair.takeIf { it.size == 2 && it.all(String::isNotBlank) }
    }

    private fun canonicalPair(first: String, second: String): String =
        listOf(first, second).sorted().joinToString("/")
}


/** CSV exports for the individual genotyping workflow. */
object GenotypingSheetFormatter {
    fun buildTailClippingCsv(
        batch: GenotypingBatch,
        samples: List<GenotypingSample>,
        genesById: Map<String, Gene>
    ): String {
        val rows = mutableListOf<List<Any?>>(
            listOf("批次编号", "批次名称", "样本序号", "内部ID", "剪趾编号快照", "笼号快照", "待测基因", "剪尾状态")
        )
        samples.sortedBy { it.sampleNumber }.forEach { sample ->
            val geneNames = (sample.recommendedGeneIds.ifEmpty { sample.selectedGeneIds })
                .mapNotNull { id -> genesById[id]?.let { gene -> gene.shortName.ifBlank { gene.name } } }
                .joinToString("、")
            rows += listOf(batch.batchCode, batch.name, sample.sampleNumber, sample.mouseId,
                sample.toeIdSnapshot, sample.cageIdSnapshot, geneNames, sample.clipStatus)
        }
        return csv(rows)
    }

    fun buildPcrMixCsv(
        batch: GenotypingBatch,
        task: PCRTask,
        samples: List<GenotypingSample>
    ): String {
        val rows = mutableListOf<List<Any?>>(
            listOf("批次", batch.batchCode),
            listOf("任务", task.name),
            listOf("基因", task.geneName),
            listOf("样本数", task.calculation.sampleCount),
            listOf("总反应数", task.calculation.totalReactions),
            emptyList(),
            listOf("试剂", "单管体积", "反应倍数", "计算总体积", "实际总体积", "单位", "备注")
        )
        task.recipeSnapshot.items.forEach { line ->
            rows += listOf(line.name, line.singleRxnVolumeUl, line.reactionMultiplier,
                line.calculatedVolumeUl, line.actualVolumeUl, line.unit,
                if (line.isOverridden) "人工调整：${line.overrideReason}" else "")
        }
        rows.add(emptyList())
        rows.add(listOf("样本序号", "内部ID", "剪趾编号快照", "笼号快照"))
        val sampleMap = samples.associateBy { it.id }
        task.sampleIds.forEach { id ->
            sampleMap[id]?.let { sample ->
                rows += listOf(sample.sampleNumber, sample.mouseId, sample.toeIdSnapshot, sample.cageIdSnapshot)
            }
        }
        return csv(rows)
    }

    private fun csv(rows: List<List<Any?>>): String =
        rows.joinToString("\n") { row ->
            row.joinToString(",") { value ->
                val text = value?.toString().orEmpty()
                "\"" + text.replace("\"", "\"\"") + "\""
            }
        }
}

object PcrMixCalculator {
    val SUPPORTED_GEL_FORMATS: Set<Int> = setOf(25, 27)

    fun calculateSummary(sampleCount: Int, gelFormatWells: Int): PcrMixCalculation {
        if (sampleCount <= 0) return PcrMixCalculation(sampleCount = sampleCount, gelFormatWells = gelFormatWells, isValid = false, blockReason = "请至少选择一个 PCR 样本")
        val capacity = if (gelFormatWells == 27) 25 else 23
        val rows = kotlin.math.ceil(sampleCount.toDouble() / capacity).toInt()
        val controls = rows
        val ladders = kotlin.math.ceil(sampleCount.toDouble() / 10.0).toInt()
        val total = sampleCount + controls * 2 + ladders
        return PcrMixCalculation(sampleCount, capacity, rows, controls, controls, ladders, total, true, gelFormatWells, "")
    }
}

data class GelValidationIssue(
    val title: String,
    val detail: String,
    val isBlockingError: Boolean = false
)

data class GelValidationReport(
    val issues: List<GelValidationIssue> = emptyList(),
    val warnings: List<GelValidationIssue> = emptyList()
) {
    val hasBlockingErrors: Boolean get() = issues.any { it.isBlockingError }
    val hasWarnings: Boolean get() = warnings.isNotEmpty() || issues.any { !it.isBlockingError }
}

object GelInterpretationValidator {
    fun validate(result: String): Boolean = result.isNotBlank()

    fun parseBucketSampleNumbers(raw: String): Pair<List<Int>, Boolean> {
        val values = mutableListOf<Int>()
        var invalid = false
        raw.split(Regex("[,，、;；\\s]+")).filter(String::isNotBlank).forEach { token ->
            val range = Regex("^(\\d+)-(\\d+)$").matchEntire(token)
            if (range != null) {
                val start = range.groupValues[1].toIntOrNull()
                val end = range.groupValues[2].toIntOrNull()
                if (start == null || end == null || start <= 0 || end < start || end - start > 500) invalid = true
                else values.addAll(start..end)
            } else {
                val number = token.toIntOrNull()
                if (number == null || number <= 0) invalid = true else values += number
            }
        }
        return values.distinct().sorted() to invalid
    }

    fun validateTask(
        task: PCRTask,
        samples: List<GenotypingSample>,
        gels: List<PCRGelImage>,
        laneMappings: List<PCRLaneMapping>,
        interpretations: List<PCRInterpretation>
    ): GelValidationReport {
        val errors = mutableListOf<GelValidationIssue>()
        val warnings = mutableListOf<GelValidationIssue>()
        val sampleById = samples.associateBy { it.id }
        val gelById = gels.associateBy { it.id }
        laneMappings.groupBy { it.laneNumber }.filterValues { it.size > 1 }.forEach { (lane, _) ->
            errors += GelValidationIssue("泳道重复", "L" + lane + " 被重复映射。", true)
        }
        laneMappings.forEach { mapping ->
            val gel = gelById[mapping.gelId]
            if (gel == null) {
                errors += GelValidationIssue("胶图不存在", "泳道 L" + mapping.laneNumber + " 关联的胶图不存在。", true)
            } else if (mapping.laneNumber !in 1..(gel.lanesPerRow * gel.rowCount)) {
                errors += GelValidationIssue("泳道越界", "L" + mapping.laneNumber + " 超出当前胶板孔位范围。", true)
            }
            if (mapping.laneType == GenotypingStatuses.LANE_SAMPLE) {
                val sample = mapping.sampleId?.let(sampleById::get)
                if (sample == null || mapping.sampleNumber != sample.sampleNumber) {
                    errors += GelValidationIssue("样本映射无效", "L" + mapping.laneNumber + " 未正确关联本任务样本。", true)
                }
            }
        }
        interpretations.forEach { interpretation ->
            val sample = sampleById[interpretation.sampleId]
            if (sample == null || sample.sampleNumber != interpretation.sampleNumber) {
                errors += GelValidationIssue("判读样本无效", "样本序号 " + interpretation.sampleNumber + " 不属于当前任务。", true)
            }
            if (interpretation.gelId.isNotBlank() && interpretation.gelId !in gelById) {
                errors += GelValidationIssue("判读胶图不存在", "样本 #" + interpretation.sampleNumber + " 关联的胶图已不存在。", true)
            }
        }
        val mappedSamples = laneMappings.filter { it.laneType == GenotypingStatuses.LANE_SAMPLE }
            .mapNotNull { it.sampleNumber }.toSet()
        val duplicateSampleMappings = laneMappings.filter { it.laneType == GenotypingStatuses.LANE_SAMPLE }
            .mapNotNull { it.sampleNumber }.groupingBy { it }.eachCount().filterValues { it > 1 }
        duplicateSampleMappings.keys.forEach { number ->
            warnings += GelValidationIssue("样本重复上样", "样本 #" + number + " 被映射到多个泳道。")
        }
        val missingMappings = samples.filter { it.sampleNumber !in mappedSamples }
        if (missingMappings.isNotEmpty()) {
            warnings += GelValidationIssue("样本尚未映射", "有 " + missingMappings.size + " 个任务样本尚未分配泳道。")
        }
        if (gels.isEmpty()) warnings += GelValidationIssue("尚无胶板", "请先创建胶板并完成泳道映射。")
        val laneTypes = laneMappings.map { it.laneType }.toSet()
        if (GenotypingStatuses.LANE_LADDER !in laneTypes) warnings += GelValidationIssue("缺少 Marker", "尚未设置 Marker / Ladder 泳道。")
        if (GenotypingStatuses.LANE_POS_CTRL !in laneTypes) warnings += GelValidationIssue("缺少阳性对照", "尚未设置阳性对照泳道。")
        if (GenotypingStatuses.LANE_NEG_CTRL !in laneTypes) warnings += GelValidationIssue("缺少阴性对照", "尚未设置阴性对照泳道。")
        val interpreted = interpretations.map { it.sampleNumber }.toSet()
        val missingInterpretations = samples.filter { it.sampleNumber !in interpreted }
        if (missingInterpretations.isNotEmpty()) {
            warnings += GelValidationIssue("判读尚未完成", "还有 " + missingInterpretations.size + " 个样本未录入判读结果。")
        }
        return GelValidationReport(errors, warnings)
    }
}


/** Canonical starter assays used by first-run setup and migration recovery. */
object SeedData {
    fun defaultGenesAndVersions(): Pair<List<Gene>, List<GeneAssayVersion>> {
        val erbb4Version = GeneAssayVersion(
            id = "assay_erbb4_flox_v1", geneId = "gene_erbb4_flox",
            versionLabel = "v1.0", versionNumber = 1,
            primers = listOf(PrimerSpec(name = "ErbB4-F", direction = "F", volumeUl = 1.0),
                PrimerSpec(name = "ErbB4-R", direction = "R", volumeUl = 1.0)),
            expectedBands = listOf(GeneBandSpec("Flox", 500), GeneBandSpec("WT", 363)),
            interpretationOptions = listOf("F/F", "F/+", "+/+"),
            recipeItems = listOf(PcrRecipeIngredient("2× Taq Master Mix", 10.0, "μL", true),
                PcrRecipeIngredient("DNA 模板", 2.0, "μL", false)),
            totalVolumeUl = 20.0, autoCalcWater = true
        )
        val villinVersion = GeneAssayVersion(
            id = "assay_villin_cre_v1", geneId = "gene_villin_cre",
            versionLabel = "v1.0", versionNumber = 1,
            primers = listOf(PrimerSpec(name = "Villin-Cre-F", direction = "F", volumeUl = 1.0),
                PrimerSpec(name = "Villin-Cre-R", direction = "R", volumeUl = 1.0)),
            expectedBands = listOf(GeneBandSpec("WT", 180), GeneBandSpec("Cre", 150)),
            interpretationOptions = listOf("Cre+/-", "Cre-/-"),
            recipeItems = listOf(PcrRecipeIngredient("2× Taq Master Mix", 10.0, "μL", true),
                PcrRecipeIngredient("DNA 模板", 2.0, "μL", false)),
            totalVolumeUl = 20.0, autoCalcWater = true
        )
        val genes = listOf(
            Gene(id = "gene_erbb4_flox", name = "ErbB4-flox", shortName = "ErbB4-flox",
                assayType = AssayTypeOption.SINGLE_PCR.label, currentVersionId = erbb4Version.id),
            Gene(id = "gene_villin_cre", name = "Villin-Cre", shortName = "Villin-Cre",
                assayType = AssayTypeOption.SINGLE_PCR.label, currentVersionId = villinVersion.id)
        )
        return genes to listOf(erbb4Version, villinVersion)
    }
}
