package com.example.data

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Reconstructed core colony domain types.
 *
 * Internal mouse IDs are immutable database identities; toeId is the user-facing
 * laboratory identifier and is intentionally non-unique and may be blank.
 */
enum class MouseGender(val displayName: String) {
    M("公"), F("母"), UNKNOWN("未定");

    companion object {
        fun from(value: String?): MouseGender = when (value?.trim()?.uppercase()) {
            "M", "MALE", "公", "雄" -> M
            "F", "FEMALE", "母", "雌" -> F
            else -> UNKNOWN
        }
    }
}

enum class MouseStatus(val displayName: String) {
    ALIVE("存活"), BREEDING("配繁"), DEAD("已死亡"), EUTHANIZED("已处死"), ARCHIVED("已归档");

    companion object {
        val ALL: List<MouseStatus> = entries

        fun from(value: String?): MouseStatus = when (value?.trim()) {
            "配繁", "繁殖中", "BREEDING" -> BREEDING
            "已死亡", "死亡", "死亡归档", "DEAD" -> DEAD
            "已处死", "处死", "EUTHANIZED" -> EUTHANIZED
            "已归档", "归档", "ARCHIVED" -> ARCHIVED
            else -> ALIVE
        }
    }
}


data class Mouse(
    val id: String = "",
    val toeId: String = "",
    val gender: MouseGender = MouseGender.UNKNOWN,
    val strain: String = "",
    val genotype: String = "待鉴定",
    val cageId: String = "待分笼",
    val origin: String = "",
    val birthDate: String = "",
    val litterId: String = "",
    val status: MouseStatus = MouseStatus.ALIVE,
    val notes: String = "",
    val createdAt: String = nowIso(),
    val updatedAt: String = nowIso()
) {
    val displayId: String get() = toeId.ifBlank { "未编号" }
    val isAlive: Boolean get() = status == MouseStatus.ALIVE || status == MouseStatus.BREEDING
    val isIncomplete: Boolean get() =
        gender == MouseGender.UNKNOWN ||
            genotype.isBlank() || genotype.trim() in setOf("待鉴定", "未鉴定", "未知") ||
            litterId.isBlank() ||
            cageId.isBlank() || cageId.trim() in setOf("待分笼", "未分笼", "无")
}

data class Cage(
    val id: String,
    val type: String = "普通笼",
    val zone: String = "104副楼二楼鼠房",
    val capacity: Int = 5,
    val notes: String = "",
    val rackCode: String = ""
)

data class FacilityZone(
    val id: String,
    val name: String,
    val code: String = "",
    val description: String = "",
    val color: String = "#64748B",
    val isDefault: Boolean = false
)

data class FacilityRack(
    val id: String,
    val code: String,
    val name: String = code,
    val zone: String = "",
    val type: String = "普通笼架",
    val capacity: Int = 0,
    val description: String = "",
    val sortOrder: Int = 0
)

data class Litter(
    val id: String,
    val cageId: String = "",
    val birthCount: Int = 0,
    val birthDate: String = "",
    val sireId: String = "",
    val damId: String = "",
    val deadCount: Int = 0,
    val notes: String = "",
    val weanedCount: Int = 0,
    val archived: Boolean = false
) {
    fun getCount(): Int = (birthCount - deadCount).coerceAtLeast(0)
    fun getStatus(): String = when {
        archived -> "已归档"
        weanedCount >= getCount() && getCount() > 0 -> "已离乳"
        deadCount >= birthCount && birthCount > 0 -> "全部死亡"
        else -> "哺乳中"
    }
    // Keep the Kotlin property aliases while avoiding JVM getter collisions
    // with the legacy getCount()/getStatus() methods above.
    @get:JvmName("getCountValue")
    val count: Int get() = getCount()

    @get:JvmName("getStatusValue")
    val status: String get() = getStatus()
}

data class GenotypeTest(
    val id: String = UUID.randomUUID().toString(),
    val mouseId: String,
    val locus1: String = "",
    val locus2: String = "",
    val combinedGenotype: String = "",
    val phase: String = "",
    val samplingDate: String = "",
    val testDate: String = "",
    val recommendation: String = "",
    val originalGenotype: String = "",
    val comparisonStatus: String = "",
    val operator: String = "",
    val notes: String = ""
)

data class TissueSampling(
    val id: String = UUID.randomUUID().toString(),
    val mouseIds: List<String> = emptyList(),
    val tissueSite: String = "",
    val experimentName: String = "",
    val samplingDate: String = "",
    val operator: String = "",
    val notes: String = ""
)

data class AuditLog(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: String = nowIso(),
    val eventType: String = "",
    val targetMice: List<String> = emptyList(),
    val targetCage: String = "",
    val targetLitter: String = "",
    val details: String = "",
    val operatorPrompt: String = "",
    val status: String = "已完成"
)

/**
 * User-configurable colony preferences persisted in the singleton system_settings row.
 * Lists are ordered exactly as supplied by the UI; empty lists mean use natural/default ordering.
 */
data class ColonySettings(
    val defaultZone: String = "104副楼二楼鼠房",
    val defaultOperator: String = "实验员",
    val rackOrder: List<String> = emptyList(),
    val cageOrder: List<String> = emptyList(),
    val pinnedMouseIds: List<String> = emptyList(),
    val nextMouseSeq: Long = 1L
)

data class ColonySnapshot(
    val mice: List<Mouse> = emptyList(),
    val cages: List<Cage> = emptyList(),
    val litters: List<Litter> = emptyList(),
    val zones: List<FacilityZone> = emptyList(),
    val racks: List<FacilityRack> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val genotypeTests: List<GenotypeTest> = emptyList(),
    val genotypeConfirmations: List<GenotypeConfirmation> = emptyList(),
    val genes: List<Gene> = emptyList(),
    val geneAssayVersions: List<GeneAssayVersion> = emptyList(),
    val genotypingBatches: List<GenotypingBatch> = emptyList(),
    val genotypingSamples: List<GenotypingSample> = emptyList(),
    val pcrTasks: List<PCRTask> = emptyList(),
    val pcrGelImages: List<PCRGelImage> = emptyList(),
    val pcrLaneMappings: List<PCRLaneMapping> = emptyList(),
    val pcrInterpretations: List<PCRInterpretation> = emptyList(),
    val tissueSamplings: List<TissueSampling> = emptyList(),
    val primerLoci: List<PrimerLocus> = emptyList(),
    val cageChangeSheets: List<CageChangeSheet> = emptyList(),
    val settings: ColonySettings = ColonySettings()
)

data class LitterStartInfo(
    val nextLitterId: String = "",
    val suggestedBirthDate: String = LocalDate.now().toString(),
    val existingLitters: List<Litter> = emptyList()
) {
    val nextSuggestion: String get() = nextLitterId
}

object ActionType {
    const val CREATE_MOUSE = "create_mouse"
    const val ADD_LITTER = "add_litter"
    const val UPDATE_LITTER = "update_litter"
    const val NUMBER_LITTER = "number_litter"
    const val BATCH_CAGE_ENTRY = "batch_cage_entry"
    const val TRANSFER_CAGE = "transfer_cage"
    const val MARK_DEATH = "mark_death"
    const val UNMARK_DEATH = "unmark_death"
    const val UNMARK_LITTER_DEATH = "unmark_litter_death"
    const val RENAME_LITTER = "rename_litter"
    const val BATCH_GENOTYPE = "batch_genotype"
    const val GENOTYPE_ENTRY = "genotype_entry"
    const val UPDATE_MOUSE = "update_mouse"
    const val UPDATE_MOUSE_NOTES = "update_mouse_notes"
    const val TISSUE_SAMPLING = "tissue_sampling"
    const val START_BREEDING = "start_breeding"
    const val END_BREEDING = "end_breeding"
    const val BATCH_TRANSFER_ZONE = "batch_transfer_zone"
    const val WEAN_LITTER = "wean_litter"
    const val REGENOTYPE_SAMPLE = "regenotype_sample"
    const val REGENOTYPE_RESULT = "regenotype_result"
    const val DELETE_CAGE = "delete_cage"
    const val DELETE_MOUSE = "delete_mouse"
    val ALL: Set<String> = setOf(
        CREATE_MOUSE, ADD_LITTER, UPDATE_LITTER, NUMBER_LITTER, BATCH_CAGE_ENTRY,
        TRANSFER_CAGE, MARK_DEATH, UNMARK_DEATH, UNMARK_LITTER_DEATH, RENAME_LITTER,
        BATCH_GENOTYPE, GENOTYPE_ENTRY, UPDATE_MOUSE, UPDATE_MOUSE_NOTES, TISSUE_SAMPLING,
        START_BREEDING, END_BREEDING, BATCH_TRANSFER_ZONE, WEAN_LITTER,
        REGENOTYPE_SAMPLE, REGENOTYPE_RESULT, DELETE_CAGE, DELETE_MOUSE
    )
}

data class ProposedAction(
    val id: String = UUID.randomUUID().toString(),
    val type: String,
    val summary: String = "",
    val payloadJson: String = "{}",
    val missingFields: List<String> = emptyList(),
    val needsClarification: Boolean = false,
    val clarificationPrompt: String = "",
    val warning: String = ""
) {
    fun payloadObj(): JSONObject = runCatching { JSONObject(payloadJson) }.getOrElse { JSONObject() }
}

data class PendingConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val originalPrompt: String = "",
    val parsedSummary: String = "",
    val actions: List<ProposedAction> = emptyList(),
    val hasClarificationNeeded: Boolean = actions.any { it.needsClarification },
    val status: String = "待确认",
    val createdAt: String = nowIso(),
    val parseSource: String = "",
    val modelUsed: String = "",
    val fallbackReason: String = ""
)

data class ExecutionResult(
    val successCount: Int = 0,
    val failedCount: Int = 0,
    val summary: String = "",
    val details: List<String> = emptyList()
) {
    /** Legacy UI name retained as a read-only alias; details remains the stored source. */
    val logs: List<String> get() = details
}

data class BatchImportSummary(
    val importedCount: Int = 0,
    val updatedCount: Int = 0,
    val skippedCount: Int = 0,
    val errors: List<String> = emptyList()
)

data class BatchConfirmationResult(
    val confirmedCount: Int = 0,
    val partialCount: Int = 0,
    val conflictWarnings: List<GenotypeConflictWarning> = emptyList()
)

data class GenotypeConflictWarning(
    val mouseId: String,
    val message: String = "",
    val sampleNumber: Int = 0,
    val toeIdSnapshot: String = "",
    val beforeGenotype: String = "",
    val afterGenotype: String = ""
)

data class GenotypeConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val mouseId: String,
    val genotype: String = "",
    val recommendation: String = "",
    val confirmed: Boolean = false,
    val locusResults: Map<String, String> = emptyMap(),
    val summaryStatus: String = GenotypingStatuses.SUMMARY_PENDING_REVIEW,
    val hasConflict: Boolean = false,
    val conflictAccepted: Boolean = false,
    val batchId: String = "",
    val sampleNumber: Int = 0,
    val toeIdSnapshot: String = "",
    val beforeGenotype: String = "",
    val afterGenotype: String = genotype,
    val id: String = UUID.randomUUID().toString(),
    val conflictAccepted: Boolean = false
)

data class GenotypeSheetImportResult(
    val updatedCount: Int = 0,
    val cullCount: Int = 0,
    val ambiguousToeIds: List<String> = emptyList(),
    val unmatchedToeIds: List<String> = emptyList()
)

data class GenotypeSheetGene(val rawGene: String)

data class GenotypeSheetMouse(
    val toeId: String,
    val combinedGenotype: String,
    val isCull: Boolean = false
)

data class GenotypeSheetParseResult(
    val rows: List<ImportRowLike> = emptyList(),
    val errors: List<String> = emptyList(),
    val genes: List<GenotypeSheetGene> = emptyList(),
    val mice: List<GenotypeSheetMouse> = emptyList(),
    val cullIds: Set<String> = emptySet(),
    val warnings: List<String> = emptyList()
)

data class ImportRowLike(
    val mouseId: String = "",
    val toeId: String = "",
    val gender: String = "",
    val cageId: String = "",
    val genotype: String = "",
    val strain: String = "",
    val birthDate: String = "",
    val litterId: String = "",
    val status: String = "存活",
    val notes: String = "",
    val rowNumber: Int = 0
)

data class ImportValidationIssue(val rowNumber: Int, val message: String)
data class ImportValidationResult<T>(val validRows: List<T>, val issues: List<ImportValidationIssue>)
data class ImportRow(val rowNumber: Int, val values: Map<String, String>)

data class BreedingGenotypeInference(
    val mouseId: String,
    val geneId: String = "",
    val inferenceStatus: InferenceStatus = InferenceStatus.UNDETERMINED,
    val requiresPcr: Boolean = true,
    val theoreticalOutcomes: List<String> = emptyList(),
    val geneName: String = "",
    val selectedForTest: Boolean = true,
    val reason: String = ""
)

const val CAGE_CHANGE_CONFIRM_PENDING = "待核对"
const val CAGE_CHANGE_CONFIRM_COMPLETE = "已完成"
const val CAGE_CHANGE_CONFIRM_REVIEW = "异常/待复核"
val CAGE_CHANGE_CONFIRM_STATUSES = listOf(
    CAGE_CHANGE_CONFIRM_PENDING, CAGE_CHANGE_CONFIRM_COMPLETE, CAGE_CHANGE_CONFIRM_REVIEW
)
val CAGE_CHANGE_OPERATIONS = listOf("常规换笼", "无需换笼", "新产窝", "死亡处理", "其他")

data class CageChangeRecord(
    val cageId: String,
    val confirmStatus: String = "",
    val refNumberedCount: Int = 0,
    val refUnnumberedCount: Int = 0,
    val countedNumbered: String = "",
    val countedUnnumbered: String = "",
    val plannedHint: String = "",
    val newLitters: String = "",
    val birthCount: String = "",
    val birthDate: String = "",
    val deathMouseIds: String = "",
    val operation: String = "",
    val confirm: String = CAGE_CHANGE_CONFIRM_PENDING,
    val confirmStatus: String = ""
)

data class CageChangeSheet(
    val id: String = UUID.randomUUID().toString(),
    val rackCode: String = "",
    val room: String = "",
    val groupLabel: String = "",
    val weekNo: Int = 0,
    val year: Int = LocalDate.now().year,
    val dateStart: String = "",
    val dateEnd: String = "",
    val weekday: String = "",
    val litterStart: String = "",
    val operator: String = "",
    val reviewer: String = "",
    val notes: String = "",
    val recordsJson: String = "[]",
    val status: String = "草稿",
    val createdAt: String = nowIso(),
    val updatedAt: String = nowIso(),
    val changeLogJson: String = "[]",
    val records: List<CageChangeRecord> = decodeCageChangeRecords(recordsJson)
)

data class PrimerLocus(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val description: String = "",
    val systemType: String = "",
    val forwardPrimer: String = "",
    val reversePrimer: String = "",
    val reversePrimer2: String = "",
    val tm: Double = 0.0,
    val wtBand: String = "",
    val mutBand: String = "",
    val creBand: String = "",
    val isCustom: Boolean = false
)

fun decodeCageChangeRecords(json: String): List<CageChangeRecord> = runCatching {
    val array = org.json.JSONArray(json)
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        CageChangeRecord(
            cageId = item.optString("cageId", ""),
            refNumberedCount = item.optInt("refNumberedCount", 0),
            refUnnumberedCount = item.optInt("refUnnumberedCount", 0),
            countedNumbered = item.optString("countedNumbered", ""),
            countedUnnumbered = item.optString("countedUnnumbered", ""),
            plannedHint = item.optString("plannedHint", ""),
            newLitters = item.optString("newLitters", ""),
            birthCount = item.optString("birthCount", ""),
            birthDate = item.optString("birthDate", ""),
            deathMouseIds = item.optString("deathMouseIds", ""),
            operation = item.optString("operation", ""),
            confirm = item.optString("confirm", CAGE_CHANGE_CONFIRM_PENDING),
            confirmStatus = item.optString("confirmStatus", "")
        )
    }
}.getOrDefault(emptyList())

fun encodeCageChangeRecords(records: List<CageChangeRecord>): String =
    org.json.JSONArray().apply {
        records.forEach { record ->
            put(org.json.JSONObject().apply {
                put("cageId", record.cageId)
                put("refNumberedCount", record.refNumberedCount)
                put("refUnnumberedCount", record.refUnnumberedCount)
                put("countedNumbered", record.countedNumbered)
                put("countedUnnumbered", record.countedUnnumbered)
                put("plannedHint", record.plannedHint)
                put("newLitters", record.newLitters)
                put("birthCount", record.birthCount)
                put("birthDate", record.birthDate)
                put("deathMouseIds", record.deathMouseIds)
                put("operation", record.operation)
                put("confirm", record.confirm)
                put("confirmStatus", record.confirmStatus)
                put("confirmStatus", record.confirmStatus)
            })
        }
    }.toString()

fun nowIso(): String = Instant.now().toString()
fun genderDisplay(gender: MouseGender): String = gender.displayName
fun isMouseAlive(status: MouseStatus): Boolean = status == MouseStatus.ALIVE || status == MouseStatus.BREEDING
fun normalizeToeId(value: String): String = value.trim()
fun normalizeInternalMouseId(value: String): String = value.trim().uppercase()
fun isInternalMouseId(value: String): Boolean = Regex("^M-\\d{4}-\\d{6}$").matches(value.trim().uppercase())
fun toeKey(value: String): String = normalizeToeId(value).uppercase().let { key -> if (key.all { it.isDigit() }) key.trimStart('0').ifEmpty { "0" } else key }
fun toeMatches(left: String, right: String): Boolean = toeKey(left) == toeKey(right)
fun buildNumberedIds(start: Int, end: Int): List<String> =
    if (end < start) emptyList() else (start..end).map(Int::toString)

/** Build a count-sized sequence while preserving an explicitly supplied zero-padding width. */
fun buildNumberedIds(startToken: String, count: Int): List<String> {
    val start = startToken.toIntOrNull() ?: return emptyList()
    if (count <= 0) return emptyList()
    val width = startToken.length
    return (start until (start + count)).map { it.toString().padStart(width, '0') }
}

/** Normalize common spreadsheet and conversational date formats to ISO yyyy-MM-dd. */
fun normalizeDateInput(value: String): String? {
    val raw = value.trim()
    if (raw.isEmpty()) return null
    val patterns = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/M/d"),
        DateTimeFormatter.ofPattern("yyyy-M-d"),
        DateTimeFormatter.ofPattern("yyyy.MM.dd"),
        DateTimeFormatter.ofPattern("yyyyMMdd")
    )
    return patterns.firstNotNullOfOrNull { formatter ->
        runCatching { LocalDate.parse(raw, formatter).format(DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
    }
}
fun formatMouseDisambiguationHint(mouse: Mouse): String =
    listOf(mouse.toeId.ifBlank { "未编号" }, mouse.cageId, mouse.gender.displayName, mouse.genotype)
        .filter(String::isNotBlank).joinToString(" · ")


data class LegacyJsonMigrationAnomaly(val recordId: String, val candidateMouseIds: List<String>)
data class LegacyJsonMigrationReport(
    val validationPassed: Boolean = false,
    val sourceMouseCount: Int = 0,
    val migratedMouseCount: Int = 0,
    val preservedInternalIds: Int = 0,
    val newlyAssignedInternalIds: Int = 0,
    val duplicateToeIdGroups: Map<String, List<String>> = emptyMap(),
    val anomalies: List<LegacyJsonMigrationAnomaly> = emptyList()
)


data class LegacyJsonMigrationAnomaly(val recordId: String, val candidateMouseIds: List<String>)
data class LegacyJsonMigrationReport(
    val validationPassed: Boolean = false,
    val sourceMouseCount: Int = 0,
    val migratedMouseCount: Int = 0,
    val preservedInternalIds: Int = 0,
    val newlyAssignedInternalIds: Int = 0,
    val duplicateToeIdGroups: Map<String, List<String>> = emptyMap(),
    val anomalies: List<LegacyJsonMigrationAnomaly> = emptyList()
)
