package com.example.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// ==================== Domain Constants ====================

object MouseGender {
    const val M = "M"
    const val F = "F"
    const val UNKNOWN = "Unknown"
}

object MouseStatus {
    const val ALIVE = "存活"
    const val BREEDING = "配繁"
    const val SAMPLED = "实验取材"
    const val TO_SACRIFICE = "待处死"
    const val SACRIFICED = "已处死"
    const val DEAD = "死亡"

    val ALL: List<String> = listOf(ALIVE, BREEDING, SAMPLED, TO_SACRIFICE, SACRIFICED, DEAD)

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        return when (trimmed) {
            "", "正常", "在养", ALIVE -> ALIVE
            "繁育", BREEDING -> BREEDING
            "取材", SAMPLED -> SAMPLED
            "淘汰", TO_SACRIFICE -> TO_SACRIFICE
            "处死", SACRIFICED -> SACRIFICED
            DEAD -> DEAD
            else -> trimmed
        }
    }
}

object MouseOrigin {
    const val BORN_HERE = "本所繁育"
    const val IMPORTED = "外购导入"
    const val INHERITED = "接手存量"
}

object CageType {
    const val NORMAL = "普通笼"
    const val BREEDING = "繁育笼"
    const val HOLDING = "暂存笼"
    const val ISOLATION = "隔离笼"

    val ALL: List<String> = listOf(NORMAL, BREEDING, HOLDING, ISOLATION)
}

object LitterStatus {
    const val UNWEANED = "待离乳"
    const val PARTIAL = "部分离乳"
    const val COMPLETE = "已离乳"
    const val TERMINATED = "全窝死亡"
}

object ActionType {
    const val CREATE_MOUSE = "create_mouse"
    const val BATCH_CAGE_ENTRY = "batch_cage_entry"
    const val UPDATE_MOUSE = "update_mouse"
    const val UPDATE_MOUSE_NOTES = "update_mouse_notes"
    const val DELETE_MOUSE = "delete_mouse"
    const val TRANSFER_CAGE = "transfer_cage"
    const val MARK_DEATH = "mark_death"
    const val UNMARK_DEATH = "unmark_death"
    const val ADD_LITTER = "add_litter"
    const val UPDATE_LITTER = "update_litter"
    const val RENAME_LITTER = "rename_litter"
    const val UNMARK_LITTER_DEATH = "unmark_litter_death"
    const val NUMBER_LITTER = "number_litter"
    const val WEAN_LITTER = "wean_litter"
    const val TISSUE_SAMPLING = "tissue_sampling"
    const val GENOTYPE_ENTRY = "genotype_entry"
    const val BATCH_GENOTYPE = "batch_genotype"
    const val REGENOTYPE_SAMPLE = "regenotype_sample"
    const val REGENOTYPE_RESULT = "regenotype_result"
    const val START_BREEDING = "start_breeding"
    const val END_BREEDING = "end_breeding"
    const val BATCH_TRANSFER_ZONE = "batch_transfer_zone"
    const val DELETE_CAGE = "delete_cage"

    val ALL: Set<String> = setOf(
        CREATE_MOUSE,
        BATCH_CAGE_ENTRY,
        UPDATE_MOUSE,
        UPDATE_MOUSE_NOTES,
        DELETE_MOUSE,
        TRANSFER_CAGE,
        MARK_DEATH,
        UNMARK_DEATH,
        ADD_LITTER,
        UPDATE_LITTER,
        RENAME_LITTER,
        UNMARK_LITTER_DEATH,
        NUMBER_LITTER,
        WEAN_LITTER,
        TISSUE_SAMPLING,
        GENOTYPE_ENTRY,
        BATCH_GENOTYPE,
        REGENOTYPE_SAMPLE,
        REGENOTYPE_RESULT,
        START_BREEDING,
        END_BREEDING,
        BATCH_TRANSFER_ZONE,
        DELETE_CAGE
    )
}

val CAGE_CHANGE_OPERATIONS: List<String> = listOf(
    "常规换笼",
    "分笼/合笼",
    "新增幼鼠",
    "处死/死亡",
    "取材/异常",
    "无需换笼"
)

val CAGE_CHANGE_CONFIRM_STATUSES: List<String> = listOf(
    "待核对",
    "已确认",
    "异常待跟进"
)

private val INTERNAL_MOUSE_ID_REGEX = Regex("^M-\\d{4}-\\d{4,}$")

// ==================== Core Data Models ====================

@Immutable
data class FacilityZone(
    val id: String = "",
    val name: String = "",
    val code: String = "",
    val description: String = "",
    val color: String = "#4F46E5",
    val isDefault: Boolean = false
)

@Immutable
data class FacilityRack(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val zone: String = "",
    val type: String = "标准笼架",
    val capacity: Int = 40,
    val description: String = "",
    val sortOrder: Int = 0
)

@Immutable
data class Cage(
    val id: String = "",
    val type: String = CageType.NORMAL,
    val zone: String = "104副楼二楼鼠房",
    val capacity: Int = 5,
    val notes: String = "",
    val rackCode: String = "",
    val label: String = id
)

@Immutable
data class Mouse(
    val id: String = "",
    val toeId: String = "",
    val gender: String = MouseGender.UNKNOWN,
    val strain: String = "",
    val genotype: String = "待鉴定",
    val cageId: String = "待分笼",
    val origin: String = MouseOrigin.BORN_HERE,
    val birthDate: String = "",
    val litterId: String = "",
    val status: String = MouseStatus.ALIVE,
    val notes: String = "",
    val createdAt: String = "",
    val updatedAt: String = "",
    val zone: String = "",
    val strainId: String = "",
    val purpose: String = "",
    val lifeStage: String = "",
    val breedingRole: String = "",
    val plannedExperiment: String = ""
)

@Immutable
data class Litter(
    val id: String = "",
    val cageId: String = "",
    val birthCount: Int = 0,
    val birthDate: String = "",
    val sireId: String = "",
    val damId: String = "",
    val deadCount: Int = 0,
    val notes: String = "",
    val weanedCount: Int = 0,
    val zone: String = ""
) {
    val count: Int
        get() = (birthCount - weanedCount - deadCount).coerceAtLeast(0)

    val status: String
        get() = when {
            count == 0 && deadCount >= birthCount && birthCount > 0 -> LitterStatus.TERMINATED
            count == 0 && weanedCount > 0 -> LitterStatus.COMPLETE
            weanedCount > 0 && count > 0 -> LitterStatus.PARTIAL
            else -> LitterStatus.UNWEANED
        }
}

@Immutable
data class GenotypeTest(
    val id: String = "",
    val mouseId: String = "",
    val locus1: String = "",
    val locus2: String = "",
    val combinedGenotype: String = "",
    val phase: String = "sampling_registered",
    val samplingDate: String = "",
    val testDate: String = "",
    val recommendation: String = "keep",
    val originalGenotype: String = "",
    val comparisonStatus: String = "pending",
    val operator: String = "实验员",
    val notes: String = ""
)

@Immutable
data class TissueSampling(
    val id: String = "",
    val mouseIds: List<String> = emptyList(),
    val tissueSite: String = "",
    val experimentName: String = "",
    val samplingDate: String = "",
    val operator: String = "",
    val notes: String = ""
)

@Immutable
data class CageChangeRecord(
    val cageId: String = "",
    val rackCode: String = "",
    val existingSummary: String = "",
    val operation: String = "常规换笼",
    val newLitterId: String = "",
    val pupCount: Int = 0,
    val deathCount: Int = 0,
    val note: String = "",
    val confirmStatus: String = "待核对",
    val hasWeaningDue: Boolean = false,
    val weaningHint: String = "",
    val refNumberedCount: Int = 0,
    val refUnnumberedCount: Int = 0,
    val countedNumbered: String = "",
    val countedUnnumbered: String = "",
    val newLitters: String = "",
    val birthCount: String = "",
    val birthDate: String = "",
    val deathMouseIds: String = "",
    val plannedHint: String = "",
    val confirm: String = "",
    val cageLabelSnapshot: String = ""
)

@Immutable
data class CageChangeSheet(
    val id: String = "",
    val rackCode: String = "ALL",
    val room: String = "104副楼二楼鼠房",
    val groupLabel: String = "",
    val weekNo: Int = 1,
    val year: Int = LocalDate.now().year,
    val dateStart: String = todayIso(),
    val dateEnd: String = todayIso(),
    val weekday: String = "",
    val litterStart: String = "",
    val operator: String = "实验员",
    val reviewer: String = "",
    val notes: String = "",
    val records: List<CageChangeRecord> = emptyList(),
    val status: String = "draft",
    val createdAt: String = nowIso(),
    val updatedAt: String = nowIso(),
    val changeLog: List<String> = emptyList()
)

@Immutable
data class ProposedAction(
    val id: String = "",
    val type: String = ActionType.CREATE_MOUSE,
    val summary: String = "",
    val payloadJson: String = "{}",
    val missingFields: List<String> = emptyList(),
    val needsClarification: Boolean = false,
    val clarificationPrompt: String = "",
    val warning: String = ""
) {
    fun payloadObj(): JSONObject = try {
        JSONObject(payloadJson.ifBlank { "{}" })
    } catch (_: Exception) {
        JSONObject()
    }
}

@Immutable
data class PendingConfirmation(
    val id: String = "",
    val originalPrompt: String = "",
    val parsedSummary: String = "",
    val actions: List<ProposedAction> = emptyList(),
    val hasClarificationNeeded: Boolean = false,
    val status: String = "pending",
    val createdAt: String = nowIso(),
    val parseSource: String = "ai",
    val modelUsed: String = "",
    val fallbackReason: String = ""
)

@Immutable
data class AuditLog(
    val id: String = "",
    val timestamp: String = nowIso(),
    val eventType: String = "",
    val targetMice: List<String> = emptyList(),
    val targetCage: String = "",
    val targetLitter: String = "",
    val details: String = "",
    val operatorPrompt: String = "",
    val status: String = "SUCCESS"
)

@Immutable
data class PrimerLocus(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val systemType: String = "单对引物",
    val forwardPrimer: String = "",
    val reversePrimer: String = "",
    val reversePrimer2: String = "",
    val tm: Double = 58.5,
    val wtBand: String = "",
    val mutBand: String = "",
    val creBand: String = "",
    val isCustom: Boolean = true
)

@Immutable
data class SystemSettings(
    val id: Int = 1,
    val defaultZone: String = "104副楼二楼鼠房",
    val defaultOperator: String = "实验员",
    val rackOrder: List<String> = emptyList(),
    val cageOrder: List<String> = emptyList(),
    val pinnedMouseIds: List<String> = emptyList(),
    val nextMouseSeq: Long = 1L,
    val strainLibraryJson: String = ""
)

@Immutable
data class ZoneStat(
    val miceCount: Int = 0,
    val cageCount: Int = 0
)

@Immutable
data class ColonyStats(
    val totalMice: Int = 0,
    val aliveMice: Int = 0,
    val totalCages: Int = 0,
    val totalZones: Int = 0,
    val breedingPairs: Int = 0,
    val unweanedLitters: Int = 0,
    val pendingGenotypes: Int = 0,
    val zoneStats: Map<String, ZoneStat> = emptyMap()
)

@Immutable
data class ColonySnapshot(
    val zones: List<FacilityZone> = emptyList(),
    val racks: List<FacilityRack> = emptyList(),
    val cages: List<Cage> = emptyList(),
    val mice: List<Mouse> = emptyList(),
    val litters: List<Litter> = emptyList(),
    val genotypeTests: List<GenotypeTest> = emptyList(),
    val tissueSamplings: List<TissueSampling> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val primerLoci: List<PrimerLocus> = emptyList(),
    val cageChangeSheets: List<CageChangeSheet> = emptyList(),
    val settings: SystemSettings = SystemSettings(),
    val genes: List<Gene> = emptyList(),
    val geneAssayVersions: List<GeneAssayVersion> = emptyList(),
    val genotypingBatches: List<GenotypingBatch> = emptyList(),
    val genotypingSamples: List<GenotypingSample> = emptyList(),
    val pcrTasks: List<PCRTask> = emptyList(),
    val pcrGelImages: List<PCRGelImage> = emptyList(),
    val pcrLaneMappings: List<PCRLaneMapping> = emptyList(),
    val pcrInterpretations: List<PCRInterpretation> = emptyList(),
    val genotypeConfirmations: List<GenotypeConfirmation> = emptyList()
) {
    val strains by lazy { Strains.decode(settings.strainLibraryJson).sortedBy { it.rank } }

    val stats: ColonyStats by lazy {
        val aliveList = mice.filter { isMouseAlive(it.status) }
        val breedingPairs = cages.count { it.type == CageType.BREEDING }
        val unweanedLitters = litters.count { it.count > 0 && it.status != LitterStatus.TERMINATED && it.status != LitterStatus.COMPLETE }
        val pendingGenotypes = aliveList.count {
            it.genotype.isBlank() || it.genotype.contains("待鉴定") || it.genotype.contains("待测")
        }
        val cageZoneById = cages.associateBy({ it.id.uppercase(Locale.ROOT) }, { it.zone })
        val zoneStatsMap = linkedMapOf<String, ZoneStat>()
        zones.forEach { z ->
            val zCages = cages.count { it.zone == z.name }
            val zMice = aliveList.count { m ->
                val resolvedZone = m.zone.ifBlank { cageZoneById[m.cageId.uppercase(Locale.ROOT)].orEmpty() }
                resolvedZone == z.name
            }
            zoneStatsMap[z.name] = ZoneStat(miceCount = zMice, cageCount = zCages)
        }
        ColonyStats(
            totalMice = mice.size,
            aliveMice = aliveList.size,
            totalCages = cages.size,
            totalZones = zones.size,
            breedingPairs = breedingPairs,
            unweanedLitters = unweanedLitters,
            pendingGenotypes = pendingGenotypes,
            zoneStats = zoneStatsMap
        )
    }
}

@Immutable
data class ExecutionResult(
    val summary: String = "",
    val logs: List<AuditLog> = emptyList(),
    val committed: Boolean = false
)

@Immutable
data class BatchImportSummary(
    val importedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int
)

@Immutable
data class LitterStartInfo(
    val nextSuggestion: String = "",
    val maxExisting: Int = 0,
    val activeLittersCount: Int = 0
)

@Immutable
data class CageTreeNode(
    val id: String,
    val label: String,
    val meta: String = "",
    val cageId: String? = null,
    val children: List<CageTreeNode> = emptyList()
)

@Immutable
data class GenotypeSheetGeneBlock(
    val rawGene: String,
    val entries: Map<String, String>
)

@Immutable
data class GenotypeSheetMouseEntry(
    val toeId: String,
    val combinedGenotype: String,
    val isCull: Boolean
)

@Immutable
data class GenotypeSheetParseResult(
    val genes: List<GenotypeSheetGeneBlock>,
    val mice: List<GenotypeSheetMouseEntry>,
    val cullIds: Set<String>,
    val warnings: List<String>
)

@Immutable
data class GenotypeSheetApplyResult(
    val updatedCount: Int,
    val cullCount: Int,
    val unmatchedToeIds: List<String>,
    val ambiguousToeIds: List<String>
)

@Immutable
data class ImportRowLike(
    val mouseId: String = "",
    val toeId: String = "",
    val gender: String = MouseGender.UNKNOWN,
    val strain: String = "",
    val genotype: String = "待鉴定",
    val cageId: String = "待分笼",
    val origin: String = MouseOrigin.BORN_HERE,
    val birthDate: String = "",
    val litterId: String = "",
    val status: String = MouseStatus.ALIVE,
    val notes: String = "",
    val strainId: String = "",
    val purpose: String = "",
    val lifeStage: String = "",
    val breedingRole: String = "",
    val plannedExperiment: String = ""
)

@Immutable
data class ImportRowValidation(
    val index: Int,
    val row: ImportRowLike,
    val errors: List<String>,
    val warnings: List<String>
)

@Immutable
data class ImportBatchValidation(
    val rows: List<ImportRowValidation>,
    val errorCount: Int,
    val warningCount: Int,
    val duplicateToeIds: List<String>
)

@Immutable
data class LegacyMigrationAnomaly(
    val category: String,
    val recordId: String,
    val reference: String,
    val candidateMouseIds: List<String>,
    val message: String
)

@Immutable
data class LegacyMigrationReport(
    val validationPassed: Boolean,
    val sourceMouseCount: Int,
    val migratedMouseCount: Int,
    val preservedInternalIds: Int,
    val newlyAssignedInternalIds: Int,
    val duplicateToeIdGroups: Map<String, List<String>>,
    val anomalies: List<LegacyMigrationAnomaly>,
    val summary: String
)

// ==================== Top-level Helper Functions ====================

fun todayIso(): String = LocalDate.now().toString()

fun nowIso(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))

fun shortDate(dateStr: String): String {
    val trimmed = dateStr.trim()
    if (trimmed.isEmpty()) return ""
    val m = Regex("^\\d{4}-(\\d{2})-(\\d{2})").find(trimmed)
    return if (m != null) "${m.groupValues[1]}.${m.groupValues[2]}" else trimmed
}

fun ageInDays(birthDate: String): Int? {
    val normalized = normalizeDateInput(birthDate)
    if (normalized.isBlank()) return null
    return try {
        val dob = LocalDate.parse(normalized)
        ChronoUnit.DAYS.between(dob, LocalDate.now()).toInt().coerceAtLeast(0)
    } catch (_: Exception) {
        null
    }
}

fun normalizeDateInput(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})$").matchEntire(trimmed)?.let { m ->
        val y = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt().coerceIn(1, 12)
        val d = m.groupValues[3].toInt().coerceIn(1, 31)
        return String.format("%04d-%02d-%02d", y, mo, d)
    }
    val year = LocalDate.now().year
    Regex("^(\\d{1,2})[-/.](\\d{1,2})$").matchEntire(trimmed)?.let { m ->
        val mo = m.groupValues[1].toInt().coerceIn(1, 12)
        val d = m.groupValues[2].toInt().coerceIn(1, 31)
        return String.format("%04d-%02d-%02d", year, mo, d)
    }
    Regex("^(\\d{1,2})月(\\d{1,2})日?$").matchEntire(trimmed)?.let { m ->
        val mo = m.groupValues[1].toInt().coerceIn(1, 12)
        val d = m.groupValues[2].toInt().coerceIn(1, 31)
        return String.format("%04d-%02d-%02d", year, mo, d)
    }
    Regex("^(\\d{2})(\\d{2})$").matchEntire(trimmed)?.let { m ->
        val mo = m.groupValues[1].toInt().coerceIn(1, 12)
        val d = m.groupValues[2].toInt().coerceIn(1, 31)
        return String.format("%04d-%02d-%02d", year, mo, d)
    }
    return trimmed
}

fun isMouseAlive(status: String): Boolean {
    return status != MouseStatus.DEAD && status != MouseStatus.SACRIFICED
}

fun isActiveForBoard(status: String): Boolean = isMouseAlive(status)

fun genderSymbol(gender: String): String = when (gender) {
    MouseGender.M -> "♂"
    MouseGender.F -> "♀"
    else -> "?"
}

fun genderDisplay(gender: String): String = when (gender) {
    MouseGender.M -> "♂ 公"
    MouseGender.F -> "♀ 母"
    else -> "未知"
}

fun normalizeLitterId(raw: String): String {
    val trimmed = raw.trim().uppercase(Locale.ROOT)
    if (trimmed.isEmpty()) return ""
    return trimmed.replace(Regex("^(?:LITTER-?|L)"), "")
}

fun litterLabel(raw: String): String {
    val norm = normalizeLitterId(raw)
    return if (norm.isEmpty()) "" else "L$norm"
}

fun isInternalMouseId(raw: String): Boolean {
    return INTERNAL_MOUSE_ID_REGEX.matches(normalizeInternalMouseId(raw))
}

fun normalizeInternalMouseId(raw: String): String {
    return raw.trim().uppercase(Locale.ROOT)
}

fun formatInternalMouseId(year: Int, seq: Long): String {
    return "M-$year-${seq.toString().padStart(6, '0')}"
}

fun extractInternalMouseSeq(id: String): Long {
    val norm = id.trim().uppercase(Locale.ROOT)
    if (!INTERNAL_MOUSE_ID_REGEX.matches(norm)) return 0L
    return norm.substringAfterLast("-").toLongOrNull() ?: 0L
}

fun normalizeToeId(raw: String): String = raw.trim()

fun toeKey(raw: String): String {
    val cleaned = raw.trim()
    if (cleaned.isEmpty()) return ""
    val stripped = cleaned.trimStart('0')
    val base = if (stripped.isEmpty()) "0" else stripped
    return base.lowercase(Locale.ROOT)
}

fun toeMatches(a: String, b: String): Boolean {
    val ka = toeKey(a)
    val kb = toeKey(b)
    return ka.isNotEmpty() && ka == kb
}

fun computeDuplicateToeKeys(mice: List<Mouse>, aliveOnly: Boolean = false): Set<String> {
    val filtered = if (aliveOnly) mice.filter { isMouseAlive(it.status) } else mice
    return filtered
        .map { toeKey(it.toeId) }
        .filter { it.isNotEmpty() }
        .groupingBy { it }
        .eachCount()
        .filterValues { it > 1 }
        .keys
}

fun zoneToeKey(mouse: Mouse): Pair<String, String> = mouse.zone to toeKey(mouse.toeId)

/** Individual IDs rather than bare toe numbers: no cross-zone false positive. */
fun computeZoneDuplicateMouseIds(mice: List<Mouse>, aliveOnly: Boolean = true): Set<String> =
    mice.filter { (!aliveOnly || isMouseAlive(it.status)) && toeKey(it.toeId).isNotEmpty() }
        .groupBy(::zoneToeKey).values.filter { it.size > 1 }.flatten().map { it.id }.toSet()

fun isZoneDuplicateMouse(mouse: Mouse, duplicateIds: Set<String>): Boolean = mouse.id in duplicateIds

fun isDuplicateToeMouse(mouse: Mouse, duplicateKeys: Set<String>): Boolean {
    val k = toeKey(mouse.toeId)
    return k.isNotEmpty() && duplicateKeys.contains(k)
}

fun mouseToeDisplay(mouse: Mouse): String {
    return mouse.toeId.trim().ifBlank { "未编号" }
}

fun mousePrimaryLabel(mouse: Mouse): String {
    return mouse.toeId.trim().ifBlank { "未编号" }
}

fun mouseCompactLabel(mouse: Mouse): String {
    return mouse.toeId.trim().ifBlank { "未编号" }
}

fun formatMouseDisambiguationHint(mouse: Mouse): String {
    val litterPart = "窝:${mouse.litterId.ifBlank { "无窝号" }}"
    val birthPart = shortDate(mouse.birthDate).ifBlank { "未知日期" }
    val cagePart = " · 笼:${mouse.cageId.ifBlank { "待分笼" }}"
    val idPart = " · ID:${mouse.id}"
    return "$litterPart · $birthPart$cagePart$idPart"
}

fun naturalCompare(a: String, b: String): Int {
    val tokenRegex = Regex("\\d+|\\D+")
    val ta = tokenRegex.findAll(a.uppercase(Locale.ROOT)).map { it.value }.toList()
    val tb = tokenRegex.findAll(b.uppercase(Locale.ROOT)).map { it.value }.toList()
    val minSize = minOf(ta.size, tb.size)
    for (i in 0 until minSize) {
        val pa = ta[i]
        val pb = tb[i]
        val na = pa.toLongOrNull()
        val nb = pb.toLongOrNull()
        val cmp = if (na != null && nb != null) {
            na.compareTo(nb)
        } else {
            pa.compareTo(pb)
        }
        if (cmp != 0) return cmp
    }
    return ta.size.compareTo(tb.size)
}

fun buildNumberedIds(startToken: String, count: Int): List<String> {
    if (count <= 0) return emptyList()
    val m = Regex("^(.*?)(\\d+)$").matchEntire(startToken.trim()) ?: return List(count) { startToken.trim() }
    val prefix = m.groupValues[1]
    val digits = m.groupValues[2]
    val startNum = digits.toIntOrNull() ?: return List(count) { startToken.trim() }
    val width = digits.length
    return (0 until count).map { offset ->
        prefix + (startNum + offset).toString().padStart(width, '0')
    }
}

fun nextMouseSerial(mice: List<Mouse>): Int {
    val regex = Regex("(\\d+)$")
    val maxNum = mice.mapNotNull { m ->
        regex.find(m.toeId.trim())?.groupValues?.get(1)?.toIntOrNull()
    }.maxOrNull() ?: 0
    return maxNum + 1
}

// ==================== Helpers ====================

object MouseIncompleteHelper {
    @Immutable
    data class IncompleteField(
        val key: String,
        val label: String
    )

    @Immutable
    data class IncompleteStats(
        val missingGender: Int,
        val missingGenotype: Int,
        val missingLitter: Int,
        val unassignedCage: Int,
        val totalIncomplete: Int,
        val incompleteMice: List<Mouse>
    )

    fun getIncompleteFields(m: Mouse): List<IncompleteField> {
        val list = mutableListOf<IncompleteField>()
        if (m.gender.isBlank() || m.gender == MouseGender.UNKNOWN) {
            list += IncompleteField("gender", "缺性别")
        }
        val g = m.genotype.trim()
        if (g.isEmpty() || g.contains("待鉴定") || g.contains("待测") || g == "未知") {
            list += IncompleteField("genotype", "缺基因型")
        }
        if (m.litterId.isBlank()) {
            list += IncompleteField("litterId", "缺窝号")
        }
        if (m.cageId.isBlank() || m.cageId == "待分笼") {
            list += IncompleteField("cageId", "待分笼")
        }
        return list
    }

    fun isIncomplete(m: Mouse): Boolean {
        return isMouseAlive(m.status) && getIncompleteFields(m).isNotEmpty()
    }

    fun getStats(mice: List<Mouse>): IncompleteStats {
        var missingGender = 0
        var missingGenotype = 0
        var missingLitter = 0
        var unassignedCage = 0
        val incomplete = mutableListOf<Mouse>()
        for (m in mice) {
            if (!isMouseAlive(m.status)) continue
            val fields = getIncompleteFields(m)
            if (fields.isNotEmpty()) {
                incomplete += m
                fields.forEach { f ->
                    when (f.key) {
                        "gender" -> missingGender++
                        "genotype" -> missingGenotype++
                        "litterId" -> missingLitter++
                        "cageId" -> unassignedCage++
                    }
                }
            }
        }
        return IncompleteStats(
            missingGender = missingGender,
            missingGenotype = missingGenotype,
            missingLitter = missingLitter,
            unassignedCage = unassignedCage,
            totalIncomplete = incomplete.size,
            incompleteMice = incomplete
        )
    }
}

object CageLayoutHelper {
    @Immutable
    data class RoomLayout(
        val zoneName: String,
        val prefixed: Boolean,
        val racks: Map<String, List<String>>,
        val slots: List<Int>
    )

    @Immutable
    data class RackGridData(
        val columns: List<String>,
        val rows: List<Int>,
        val prefixed: Boolean,
        val rackNo: String,
        val title: String = "${rackNo}号笼架"
    ) {
        val rowCount: Int get() = rows.size
        val colCount: Int get() = columns.size

        fun slotLabel(colIndex: Int, rowIndex: Int): String {
            val col = if (colIndex in columns.indices) columns[colIndex] else ""
            val row = if (rowIndex in rows.indices) rows[rowIndex] else rowIndex + 1
            return if (prefixed) "$rackNo$col$row" else "$col$row"
        }
    }

    val room104Layout = RoomLayout(
        zoneName = "104副楼二楼鼠房",
        prefixed = false,
        racks = linkedMapOf(
            "1" to listOf("A", "B", "C", "D", "E", "F", "G", "H"),
            "2" to listOf("A", "B", "C", "D", "E", "F", "G", "H")
        ),
        slots = (1..7).toList()
    )

    val animalCenterLayout = RoomLayout(
        zoneName = "动物中心",
        prefixed = true,
        racks = linkedMapOf(
            "1" to listOf("A", "B", "C", "D", "E"),
            "2" to listOf("A", "B", "C", "D", "E")
        ),
        slots = (1..8).toList()
    )

    fun getRoomLayout(zoneName: String): RoomLayout? {
        return when {
            zoneName.contains("104") -> room104Layout
            zoneName.contains("动物中心") -> animalCenterLayout
            else -> null
        }
    }

    fun rackGroupLetters(zoneName: String, rackNo: String): List<String> {
        return when {
            zoneName.contains("104") && rackNo == "1" -> listOf("D", "E", "F", "G", "H")
            zoneName.contains("104") && rackNo == "2" -> listOf("A", "B", "C", "D")
            rackNo == "1" -> listOf("E", "F", "G", "H")
            else -> listOf("A", "B", "C", "D")
        }
    }

    fun buildRackGrid(zoneName: String, rackNo: String): RackGridData {
        val layout = getRoomLayout(zoneName)
        val columns = rackGroupLetters(zoneName, rackNo)
        val rows = layout?.slots ?: (1..7).toList()
        val prefixed = layout?.prefixed == true
        return RackGridData(
            columns = columns,
            rows = rows,
            prefixed = prefixed,
            rackNo = rackNo,
            title = "$zoneName · ${rackNo}号架"
        )
    }

    fun resolvePhysicalRack(cageId: String, zoneName: String = ""): String {
        val id = cageId.trim().uppercase(Locale.ROOT)
        if (id.isEmpty() || id == "待分笼" || id == "UNASSIGNED") return "OTHER"
        Regex("^([12])[A-Z]+'?\\d+").find(id)?.let { return it.groupValues[1] }
        if (zoneName.contains("104")) {
            val letter = Regex("^([A-Z])").find(id)?.groupValues?.get(1)
            if (id.startsWith("D'")) return "2"
            if (letter in listOf("D", "E", "F", "G", "H")) return "1"
            if (letter in listOf("A", "B", "C")) return "2"
            return "1"
        }
        return "OTHER"
    }

    fun dominantStrain(mice: List<Mouse>): String {
        val counts = mice
            .filter { it.strain.isNotBlank() && isMouseAlive(it.status) }
            .groupingBy { it.strain }
            .eachCount()
        return counts.maxByOrNull { it.value }?.key.orEmpty()
    }
}

object DataCenterExporter {
    @Immutable
    data class CagePlacement(
        val zone: String,
        val rackNo: String,
        val column: String
    )

    @Immutable
    data class CageBlock(
        val zone: String,
        val rackNo: String,
        val cage: Cage,
        val mice: List<Mouse>,
        val litters: List<Litter>
    )

    private fun csvEscape(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ")
        return if (cleaned.contains(",") || cleaned.contains("\"")) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }

    fun resolveCagePlacement(cage: Cage): CagePlacement {
        val zone = cage.zone.ifBlank { "104副楼二楼鼠房" }
        val rackNo = cage.rackCode.ifBlank { CageLayoutHelper.resolvePhysicalRack(CageIdentity.display(cage), zone) }
        val col = Regex("^[12]?([A-Z]+'?)").find(CageIdentity.display(cage).trim().uppercase(Locale.ROOT))?.groupValues?.get(1) ?: "其他"
        return CagePlacement(zone = zone, rackNo = rackNo, column = col)
    }

    fun buildCageBlocks(
        mice: List<Mouse>,
        cages: List<Cage>,
        includeEmptyCages: Boolean = true,
        zoneOrder: List<String> = emptyList(),
        litters: List<Litter> = emptyList()
    ): List<CageBlock> {
        val miceByCage = mice.groupBy { it.cageId.uppercase(Locale.ROOT) }
        val littersByCage = litters.groupBy { it.cageId.uppercase(Locale.ROOT) }
        val zoneIndex = zoneOrder.withIndex().associate { it.value to it.index }
        val sortedCages = cages.sortedWith { a, b ->
            val za = zoneIndex[a.zone] ?: Int.MAX_VALUE
            val zb = zoneIndex[b.zone] ?: Int.MAX_VALUE
            if (za != zb) za.compareTo(zb)
            else naturalCompare(CageIdentity.display(a), CageIdentity.display(b))
        }
        return sortedCages.mapNotNull { cage ->
            val key = cage.id.uppercase(Locale.ROOT)
            val cageMice = miceByCage[key].orEmpty().sortedWith { a, b -> naturalCompare(a.toeId, b.toeId) }
            val cageLitters = littersByCage[key].orEmpty().filter { it.count > 0 }
            if (!includeEmptyCages && cageMice.isEmpty() && cageLitters.isEmpty()) return@mapNotNull null
            val placement = resolveCagePlacement(cage)
            CageBlock(
                zone = placement.zone,
                rackNo = placement.rackNo,
                cage = cage,
                mice = cageMice,
                litters = cageLitters
            )
        }
    }

    fun buildCageBlockCsv(blocks: List<CageBlock>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("分区,笼架,笼号,笼类型,内部唯一ID,剪趾编号,性别,基因型,窝号,数量/备注,笼位内部ID")
        for (block in blocks) {
            if (block.mice.isEmpty() && block.litters.isEmpty()) {
                sb.appendLine(
                    listOf(block.zone, block.rackNo, CageIdentity.display(block.cage), block.cage.type, "", "", "", "", "", "空笼", block.cage.id)
                        .joinToString(",") { csvEscape(it) }
                )
            } else {
                for (m in block.mice) {
                    sb.appendLine(
                        listOf(
                            block.zone,
                            block.rackNo,
                            CageIdentity.display(block.cage),
                            block.cage.type,
                            m.id,
                            m.toeId,
                            m.gender,
                            m.genotype,
                            m.litterId,
                            m.notes, block.cage.id
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
                for (l in block.litters) {
                    sb.appendLine(
                        listOf(
                            block.zone,
                            block.rackNo,
                            CageIdentity.display(block.cage),
                            block.cage.type,
                            "LITTER-${l.id}",
                            "未编号幼鼠",
                            "-",
                            "-",
                            l.id,
                            "未编号 ${l.count} 只 (${l.birthDate})", block.cage.id
                        ).joinToString(",") { csvEscape(it) }
                    )
                }
            }
        }
        return sb.toString()
    }

    fun buildFlatCsv(mice: List<Mouse>, cages: List<Cage>): String {
        val cageMap = cages.associateBy { it.id.uppercase(Locale.ROOT) }
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("内部唯一ID,剪趾编号,性别,品系,基因型,当前笼号,分区,物理笼架,窝号,出生日期,状态,备注,笼位内部ID,用途,生长阶段,繁殖分类,后续实验")
        for (m in mice) {
            val c = cageMap[m.cageId.uppercase(Locale.ROOT)]
            val zone = m.zone.ifBlank { c?.zone.orEmpty() }
            val rack = c?.rackCode?.ifBlank { CageIdentity.rack(c) }.orEmpty()
            sb.appendLine(
                listOf(
                    m.id, m.toeId, m.gender, m.strain, m.genotype, c?.let(CageIdentity::display) ?: m.cageId,
                    zone, rack, m.litterId, m.birthDate, m.status, m.notes, m.cageId, m.purpose, m.lifeStage, m.breedingRole, m.plannedExperiment
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    fun buildGenotypeRecordsCsv(tests: List<GenotypeTest>, mice: List<Mouse>): String {
        val mouseMap = mice.associateBy { it.id.uppercase(Locale.ROOT) }
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("工单ID,内部唯一ID,剪趾编号,位点1,位点2,综合基因型,阶段,取样日期,鉴定日期,建议,原档案基因型,比对状态,操作人,备注")
        for (t in tests) {
            val m = mouseMap[t.mouseId.uppercase(Locale.ROOT)]
            sb.appendLine(
                listOf(
                    t.id, t.mouseId, m?.toeId.orEmpty(), t.locus1, t.locus2,
                    t.combinedGenotype, t.phase, t.samplingDate, t.testDate,
                    t.recommendation, t.originalGenotype, t.comparisonStatus, t.operator, t.notes
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    fun buildCageChangeSheetCsv(sheet: CageChangeSheet): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("鼠房,${csvEscape(sheet.room)},笼架,${csvEscape(sheet.rackCode)},日期,${csvEscape(sheet.dateStart)},第${sheet.weekNo}周,换笼人,${csvEscape(sheet.operator)}")
        sb.appendLine("笼号,笼架,现有情况,本周操作,新窝号,新生幼鼠数,死亡数,核对状态,备注,笼位内部ID,用途,生长阶段,繁殖分类,后续实验")
        for (r in sheet.records) {
            sb.appendLine(
                listOf(
                    r.cageLabelSnapshot.ifBlank { r.cageId }, r.rackCode, r.existingSummary, r.operation,
                    r.newLitterId, r.pupCount.toString(), r.deathCount.toString(),
                    r.confirmStatus, r.note, r.cageId
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    fun buildCageTree(
        cages: List<Cage>,
        mice: List<Mouse>,
        zones: List<FacilityZone>,
        racks: List<FacilityRack>
    ): List<CageTreeNode> {
        val aliveByCage = mice.filter { isMouseAlive(it.status) }.groupBy { it.cageId.uppercase(Locale.ROOT) }
        val zoneNames = (zones.map { it.name } + cages.map { it.zone.ifBlank { "104副楼二楼鼠房" } }).distinct()
        return zoneNames.map { zName ->
            val zCages = cages.filter { (it.zone.ifBlank { "104副楼二楼鼠房" }) == zName }
            val byRack = zCages.groupBy { c ->
                c.rackCode.ifBlank { CageIdentity.rack(c) }
            }
            val rackNodes = byRack.entries
                .sortedWith { a, b -> naturalCompare(a.key, b.key) }
                .map { (rackKey, rackCages) ->
                    val rackDef = racks.firstOrNull { it.zone == zName && it.code == rackKey }
                    val cageNodes = rackCages
                        .sortedWith { a, b -> naturalCompare(CageIdentity.display(a), CageIdentity.display(b)) }
                        .map { c ->
                            val cnt = aliveByCage[c.id.uppercase(Locale.ROOT)]?.size ?: 0
                            CageTreeNode(
                                id = "cage_${zName}_${c.id}",
                                label = CageIdentity.display(c),
                                meta = "$cnt/${c.capacity}只",
                                cageId = c.id,
                                children = emptyList()
                            )
                        }
                    val rackTitle = rackDef?.name?.ifBlank { "${rackKey}号架" } ?: "${rackKey}号架"
                    CageTreeNode(
                        id = "rack_${zName}_$rackKey",
                        label = "$rackTitle · ${rackCages.size} 笼",
                        meta = "${rackCages.sumOf { aliveByCage[it.id.uppercase(Locale.ROOT)]?.size ?: 0 }}只",
                        cageId = null,
                        children = cageNodes
                    )
                }
            CageTreeNode(
                id = "zone_$zName",
                label = zName,
                meta = "${zCages.size} 笼",
                cageId = null,
                children = rackNodes
            )
        }
    }
}

object ImportValidator {
    fun parseCsvOrJsonImportRows(raw: String): List<ImportRowLike> {
        val cleaned = raw.trim().removePrefix("\uFEFF")
        if (cleaned.isEmpty()) return emptyList()
        if (cleaned.startsWith("[") || cleaned.startsWith("{")) {
            return try {
                val arr = if (cleaned.startsWith("[")) JSONArray(cleaned) else JSONArray().put(JSONObject(cleaned))
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                    ImportRowLike(
                        mouseId = obj.optString("mouseId").ifBlank { obj.optString("id") },
                        toeId = obj.optString("toeId").ifBlank { obj.optString("剪趾编号") },
                        gender = obj.optString("gender").ifBlank { obj.optString("性别", MouseGender.UNKNOWN) },
                        purpose = obj.optString("purpose").ifBlank { obj.optString("用途") }.trim(),
                        lifeStage = obj.optString("lifeStage").ifBlank { obj.optString("生长阶段", obj.optString("阶段")) }.trim(),
                        breedingRole = obj.optString("breedingRole", obj.optString("繁殖分类")).trim(),
                        plannedExperiment = obj.optString("plannedExperiment", obj.optString("后续实验")).trim(),
                        strain = obj.optString("strain").ifBlank { obj.optString("品系") },
                        genotype = obj.optString("genotype").ifBlank { obj.optString("基因型", "待鉴定") },
                        cageId = obj.optString("cageId").ifBlank { obj.optString("当前笼号", "待分笼") },
                        origin = obj.optString("origin", MouseOrigin.BORN_HERE),
                        birthDate = obj.optString("birthDate"),
                        litterId = obj.optString("litterId"),
                        status = obj.optString("status", MouseStatus.ALIVE),
                        notes = obj.optString("notes")
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        fun splitCsvLine(line: String): List<String> {
            val out = mutableListOf<String>()
            val cur = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            cur.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == ',' && !inQuotes -> {
                        out += cur.toString().trim()
                        cur.setLength(0)
                    }
                    else -> cur.append(ch)
                }
                i++
            }
            out += cur.toString().trim()
            return out
        }

        val headers = splitCsvLine(lines.first()).map { it.lowercase(Locale.ROOT) }
        fun colIndex(vararg names: String): Int {
            for (n in names) {
                val idx = headers.indexOfFirst { it.contains(n.lowercase(Locale.ROOT)) }
                if (idx >= 0) return idx
            }
            return -1
        }

        val idIdx = colIndex("内部唯一id", "mouseid", "internalid", "id")
        val toeIdx = colIndex("剪趾编号", "toeid", "编号")
        val genderIdx = colIndex("性别", "gender")
        val purposeIdx = colIndex("用途", "purpose")
        val stageIdx = colIndex("生长阶段", "lifeStage", "阶段")
        val breedingIdx = colIndex("繁殖分类", "breedingRole")
        val experimentIdx = colIndex("后续实验", "plannedExperiment")
        val strainIdx = colIndex("品系", "strain")
        val genoIdx = colIndex("基因", "genotype")
        val cageIdx = colIndex("当前笼号", "笼", "cage")
        val cageKeyIdx = colIndex("笼位内部id")
        val originIdx = colIndex("来源", "origin")
        val birthIdx = colIndex("出生", "birth")
        val litterIdx = colIndex("窝号", "litter")
        val statusIdx = colIndex("状态", "status")
        val notesIdx = colIndex("备注", "notes")

        fun List<String>.at(idx: Int, default: String = ""): String =
            if (idx in indices) this[idx].trim().ifBlank { default } else default

        return lines.drop(1).map { line ->
            val cols = splitCsvLine(line)
            ImportRowLike(
                mouseId = if (idIdx != toeIdx) cols.at(idIdx) else "",
                toeId = cols.at(toeIdx),
                gender = cols.at(genderIdx, MouseGender.UNKNOWN),
                strain = cols.at(strainIdx),
                purpose = cols.at(purposeIdx),
                lifeStage = cols.at(stageIdx),
                breedingRole = cols.at(breedingIdx),
                plannedExperiment = cols.at(experimentIdx),
                genotype = cols.at(genoIdx, "待鉴定"),
                cageId = cols.at(cageKeyIdx).takeIf { it.isNotBlank() }?.let(CageIdentity::explicit) ?: cols.at(cageIdx, "待分笼"),
                origin = cols.at(originIdx, MouseOrigin.BORN_HERE),
                birthDate = cols.at(birthIdx),
                litterId = cols.at(litterIdx),
                status = cols.at(statusIdx, MouseStatus.ALIVE),
                notes = cols.at(notesIdx)
            )
        }
    }

    fun validateImportBatch(
        rows: List<ImportRowLike>,
        existingMouseIds: List<String>,
        existingToeIds: List<String>,
        autoPrefixWithCage: Boolean,
        overwriteByInternalId: Boolean
    ): ImportBatchValidation {
        val existingInternalSet = existingMouseIds.map { it.trim().uppercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
        val existingToeSet = existingToeIds.map { toeKey(it) }.filter { it.isNotEmpty() }.toSet()
        val seenInternalIds = mutableSetOf<String>()
        val seenToeKeys = mutableSetOf<String>()
        val dupToeIds = mutableSetOf<String>()
        var errorCount = 0
        var warningCount = 0

        val validated = rows.mapIndexed { idx, row ->
            val errors = mutableListOf<String>()
            val warnings = mutableListOf<String>()
            val normId = normalizeInternalMouseId(row.mouseId)
            if (normId.isNotEmpty()) {
                if (!isInternalMouseId(normId)) {
                    errors += "内部 ID 格式无效（应为 M-YYYY-NNNNNN 或留空自动生成）"
                } else if (!seenInternalIds.add(normId)) {
                    errors += "同一内部 ID 在本批重复，不能重复覆盖"
                } else if (!existingInternalSet.contains(normId)) {
                    errors += "内部 ID 不在当前数据库；新增请留空，由系统分配，历史备份请走恢复/迁移"
                } else if (existingInternalSet.contains(normId) && !overwriteByInternalId) {
                    warnings += "内部 ID 已存在且未勾选覆盖，将跳过"
                }
            }
            val effectiveToe = if (autoPrefixWithCage && row.toeId.isNotBlank() && row.cageId.isNotBlank() && row.cageId != "待分笼") {
                "${row.cageId}-${row.toeId}"
            } else {
                row.toeId.trim()
            }
            val tKey = toeKey(effectiveToe)
            if (tKey.isEmpty()) {
                warnings += "剪趾编号为空，将作为未编号个体建档"
            } else if (existingToeSet.contains(tKey) || !seenToeKeys.add(tKey)) {
                dupToeIds += effectiveToe
                warnings += "剪趾编号「$effectiveToe」存在重号，将作为独立个体生成独立内部 ID"
            }
            errorCount += errors.size
            warningCount += warnings.size
            ImportRowValidation(
                index = idx,
                row = row.copy(toeId = effectiveToe),
                errors = errors,
                warnings = warnings
            )
        }
        return ImportBatchValidation(
            rows = validated,
            errorCount = errorCount,
            warningCount = warningCount,
            duplicateToeIds = dupToeIds.toList()
        )
    }
}

object GenotypeSheetParser {
    fun detectToePadWidth(toeIds: List<String>): Int {
        return toeIds.map { it.trim() }.filter { it.all(Char::isDigit) && it.isNotEmpty() }
            .maxOfOrNull { it.length } ?: 4
    }

    fun extractKnownLoci(genotypes: List<String>): List<String> {
        val result = linkedSetOf<String>()
        val stripSuffix = Regex("\\s+(?:F/F|F/\\+|\\+/+|\\+/-|-/-|Cre\\+/-|Cre-/-|WT|Mut)$")
        for (g in genotypes) {
            if (g.isBlank() || g == "待鉴定" || g == "WT") continue
            g.split(Regex("[;；]+")).forEach { part ->
                val cleaned = part.trim().replace(stripSuffix, "").trim()
                if (cleaned.isNotEmpty()) result += cleaned
            }
        }
        return result.toList()
    }

    fun suggestGeneName(rawGene: String, knownLoci: List<String>): String {
        val lower = rawGene.trim().lowercase(Locale.ROOT)
        knownLoci.firstOrNull { it.equals(rawGene.trim(), ignoreCase = true) }?.let { return it }
        return when {
            lower.contains("erbb4") -> "ErbB4-flox"
            lower.contains("villin") && lower.contains("cre") -> "Villin-Cre"
            else -> rawGene.trim()
        }
    }

    private fun expandToeTokens(raw: String, padWidth: Int): List<String> {
        val out = mutableListOf<String>()
        val rangeRegex = Regex("^(\\d{1,5})[-~—－到至](\\d{1,5})$")
        raw.split(Regex("[,，、\\s]+")).map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
            val m = rangeRegex.matchEntire(token)
            if (m != null) {
                val start = m.groupValues[1].toIntOrNull()
                val end = m.groupValues[2].toIntOrNull()
                if (start != null && end != null && end >= start && (end - start) <= 200) {
                    val width = maxOf(padWidth, m.groupValues[1].length, m.groupValues[2].length)
                    for (n in start..end) {
                        out += n.toString().padStart(width, '0')
                    }
                } else {
                    out += token
                }
            } else {
                out += if (token.all(Char::isDigit) && token.length < padWidth) {
                    token.padStart(padWidth, '0')
                } else token
            }
        }
        return out
    }

    fun parseGenotypeSheet(rawText: String, padWidth: Int = 4): GenotypeSheetParseResult {
        val blocks = mutableListOf<Pair<String, MutableMap<String, String>>>()
        val cullIds = linkedSetOf<String>()
        val warnings = mutableListOf<String>()
        var currentGene = "默认位点"

        fun getOrCreateBlock(gene: String): MutableMap<String, String> {
            val existing = blocks.firstOrNull { it.first.equals(gene, ignoreCase = true) }
            if (existing != null) return existing.second
            val map = linkedMapOf<String, String>()
            blocks += gene to map
            return map
        }

        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val isCullLine = line.startsWith("*") || line.contains("处死") || line.contains("淘汰")
            val cleaned = line.trimStart('*').trim()
            if (cleaned.contains(":") || cleaned.contains("：")) {
                val parts = cleaned.split(Regex("[:：]"), limit = 2)
                val left = parts[0].trim()
                val right = parts.getOrNull(1)?.trim().orEmpty()
                if (right.isEmpty()) {
                    currentGene = left
                    getOrCreateBlock(currentGene)
                    continue
                }
                val tokens = expandToeTokens(right, padWidth)
                if (tokens.isEmpty()) {
                    warnings += "行「$line」未解析到剪趾编号"
                    continue
                }
                val map = getOrCreateBlock(currentGene)
                tokens.forEach { t ->
                    map[t] = left
                    if (isCullLine) cullIds += t
                }
            } else {
                warnings += "无法识别行格式：$line"
            }
        }

        val allToes = blocks.flatMap { it.second.keys }.distinct()
        val entries = allToes.map { toe ->
            val combined = blocks.mapNotNull { (gene, map) ->
                val call = map[toe] ?: return@mapNotNull null
                if (gene == "默认位点") call else "$gene $call"
            }.joinToString("; ")
            GenotypeSheetMouseEntry(
                toeId = toe,
                combinedGenotype = combined,
                isCull = cullIds.contains(toe)
            )
        }
        return GenotypeSheetParseResult(
            genes = blocks.map { GenotypeSheetGeneBlock(it.first, it.second) },
            mice = entries,
            cullIds = cullIds,
            warnings = warnings
        )
    }
}
