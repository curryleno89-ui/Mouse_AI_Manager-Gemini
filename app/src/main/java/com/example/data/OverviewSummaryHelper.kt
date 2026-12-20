package com.example.data

import com.example.ui.AppRoute
import java.util.Locale

enum class LabAnomalyType(val displayLabel: String) {
    GENOTYPE_CONFLICT("基因型冲突"),
    CAGE_CHANGE_ANOMALY("每周换笼异常"),
    DUPLICATE_TOE_ID("在养剪趾重号")
}

data class LabAnomalyItem(
    val type: LabAnomalyType,
    val title: String,
    val source: String,
    val count: Int,
    val detailSummary: String,
    val targetRoute: AppRoute,
    val duplicateToeIds: List<String> = emptyList()
)

data class OverviewKpiSummary(
    val aliveMice: Int,
    val breedingCages: Int,
    val unweanedLitters: Int,
    val pendingGenotypes: Int
)

data class ZoneOverviewSummary(
    val selectedZoneLabel: String,
    val isAllZones: Boolean,
    val badgeLabel: String,
    val rackCount: Int,
    val usedCages: Int,
    val totalCapacity: Int?,
    val aliveMiceCount: Int,
    val usageRatio: Float?,
    val isCapacityComplete: Boolean,
    val capacityWarning: String?
)

data class HomeTodoSummary(
    val dueWeaningCount: Int,
    val pendingClipCount: Int,
    val incompleteCount: Int,
    val anomalies: List<LabAnomalyItem>,
    val totalAnomalyCount: Int
)

object OverviewSummaryHelper {
    const val INCOMPLETE_CAPACITY_WARNING: String = "容量数据不完整，暂不计算总体使用率"

    private val pendingGenotypeTokens: Set<String> = setOf("待鉴定", "待测", "未知")

    private fun effectiveValidZones(colony: ColonySnapshot): Set<String> {
        val names = colony.zones.map { it.name.trim() }.filter { it.isNotEmpty() }.toSet()
        return names
    }

    private fun isBatchCancelled(status: String): Boolean {
        return status.trim().contains("取消")
    }

    private fun isBatchClosedOrCancelled(status: String): Boolean {
        val trimmed = status.trim()
        return trimmed == "已确认归档" ||
            trimmed.contains("取消") ||
            trimmed.contains("完成") ||
            trimmed.contains("归档")
    }

    private fun normalizeMouseDedupeKey(mouseId: String, fallbackRecordId: String): String {
        val upper = mouseId.trim().uppercase(Locale.ROOT)
        if (upper.isEmpty()) {
            return "REC:${fallbackRecordId.trim().uppercase(Locale.ROOT)}"
        }
        return upper
    }

    fun computeOverviewKpiSummary(
        colony: ColonySnapshot,
        selectedZone: String
    ): OverviewKpiSummary {
        val isAll = selectedZone.isBlank() || selectedZone == "全部分区"
        val validZones = if (isAll) effectiveValidZones(colony) else setOf(selectedZone)

        val aliveMice = colony.mice.filter { m ->
            isMouseAlive(m.status) && (validZones.isEmpty() || m.zone in validZones)
        }
        val zoneCages = colony.cages.filter { c ->
            validZones.isEmpty() || c.zone in validZones
        }
        val activeLitters = colony.litters.filter { l ->
            l.status != LitterStatus.COMPLETE &&
                l.status != LitterStatus.TERMINATED &&
                l.count > 0 &&
                (validZones.isEmpty() || l.zone in validZones)
        }
        val pendingGenotypes = aliveMice.count { m ->
            m.genotype.isBlank() || m.genotype.trim() in pendingGenotypeTokens
        }
        val breedingCages = zoneCages.count { it.type == CageType.BREEDING }

        return OverviewKpiSummary(
            aliveMice = aliveMice.size,
            breedingCages = breedingCages,
            unweanedLitters = activeLitters.size,
            pendingGenotypes = pendingGenotypes
        )
    }

    fun computeZoneOverviewSummary(
        colony: ColonySnapshot,
        selectedZone: String
    ): ZoneOverviewSummary {
        val isAll = selectedZone.isBlank() || selectedZone == "全部分区"
        val validZones = if (isAll) effectiveValidZones(colony) else setOf(selectedZone)

        val racks = colony.racks.filter { r ->
            validZones.isEmpty() || r.zone in validZones
        }
        val cages = colony.cages.filter { c ->
            validZones.isEmpty() || c.zone in validZones
        }
        val aliveMice = colony.mice.filter { m ->
            isMouseAlive(m.status) && (validZones.isEmpty() || m.zone in validZones)
        }

        val allRacksHaveCapacity = racks.isNotEmpty() && racks.all { it.capacity > 0 }
        val validRacks = racks.filter { it.capacity > 0 }

        var allCagesMapped = true
        for (cage in cages) {
            val code = cage.rackCode.trim()
            val matched = if (code.isNotEmpty()) {
                validRacks.any { r -> r.zone == cage.zone && r.code.equals(code, ignoreCase = true) }
            } else {
                false
            }
            if (!matched) {
                allCagesMapped = false
                break
            }
        }

        val isComplete = allRacksHaveCapacity && allCagesMapped
        val totalCapacity: Int? = if (isComplete) racks.sumOf { it.capacity } else null
        val usedCages = cages.size
        val usageRatio: Float? = if (totalCapacity != null && totalCapacity > 0) {
            (usedCages.toFloat() / totalCapacity.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

        return ZoneOverviewSummary(
            selectedZoneLabel = if (isAll) "全部分区" else selectedZone,
            isAllZones = isAll,
            badgeLabel = if (isAll) "全部分区" else "当前分区",
            rackCount = racks.size,
            usedCages = usedCages,
            totalCapacity = totalCapacity,
            aliveMiceCount = aliveMice.size,
            usageRatio = usageRatio,
            isCapacityComplete = isComplete,
            capacityWarning = if (isComplete) null else INCOMPLETE_CAPACITY_WARNING
        )
    }

    fun computePendingClipCount(colony: ColonySnapshot): Int {
        val batchById = colony.genotypingBatches.associateBy { it.id }
        val mouseByUpperId = colony.mice.associateBy { it.id.trim().uppercase(Locale.ROOT) }

        val seenInActiveBatches = LinkedHashSet<String>()
        val pendingKeys = LinkedHashSet<String>()

        for (sample in colony.genotypingSamples) {
            val batch = batchById[sample.batchId]
            if (batch != null && isBatchCancelled(batch.status)) continue

            val upperMouseId = sample.mouseId.trim().uppercase(Locale.ROOT)
            val mouse = if (upperMouseId.isNotEmpty()) mouseByUpperId[upperMouseId] else null
            if (mouse != null && !isMouseAlive(mouse.status)) continue

            val key = normalizeMouseDedupeKey(sample.mouseId, sample.id)
            seenInActiveBatches.add(key)

            val isClosed = batch != null && isBatchClosedOrCancelled(batch.status)
            if (!isClosed && sample.clipStatus == GenotypingStatuses.CLIP_UNCLIPPED) {
                pendingKeys.add(key)
            }
        }

        for (test in colony.genotypeTests) {
            val phase = test.phase.trim().lowercase(Locale.ROOT)
            val comp = test.comparisonStatus.trim().lowercase(Locale.ROOT)
            if (phase != "sampling_registered") continue
            if (comp == "cancelled" || comp == "completed" || comp.contains("取消") || comp.contains("完成")) {
                continue
            }

            val upperMouseId = test.mouseId.trim().uppercase(Locale.ROOT)
            val mouse = if (upperMouseId.isNotEmpty()) mouseByUpperId[upperMouseId] else null
            if (mouse != null && !isMouseAlive(mouse.status)) continue

            val key = normalizeMouseDedupeKey(test.mouseId, test.id)
            if (key !in seenInActiveBatches) {
                pendingKeys.add(key)
            }
        }

        return pendingKeys.size
    }

    fun computeAnomalies(colony: ColonySnapshot): List<LabAnomalyItem> {
        val batchById = colony.genotypingBatches.associateBy { it.id }
        val anomalies = mutableListOf<LabAnomalyItem>()

        // 1. Genotype conflicts
        val conflictKeys = LinkedHashSet<String>()
        for (test in colony.genotypeTests) {
            if (test.comparisonStatus.equals("conflict", ignoreCase = true)) {
                conflictKeys.add(normalizeMouseDedupeKey(test.mouseId, test.id))
            }
        }
        for (conf in colony.genotypeConfirmations) {
            val batch = batchById[conf.batchId]
            if (batch != null && isBatchCancelled(batch.status)) continue
            if (conf.hasConflict && !conf.conflictAccepted) {
                conflictKeys.add(normalizeMouseDedupeKey(conf.mouseId, conf.id))
            }
        }
        if (conflictKeys.isNotEmpty()) {
            anomalies.add(
                LabAnomalyItem(
                    type = LabAnomalyType.GENOTYPE_CONFLICT,
                    title = LabAnomalyType.GENOTYPE_CONFLICT.displayLabel,
                    source = "基因鉴定",
                    count = conflictKeys.size,
                    detailSummary = "${conflictKeys.size} 例样本基因型与原有档案存在冲突",
                    targetRoute = AppRoute.GENOTYPING
                )
            )
        }

        // 2. Cage change anomalies
        val anomalousCages = mutableListOf<String>()
        for (sheet in colony.cageChangeSheets) {
            if (sheet.status.contains("取消")) continue
            for (record in sheet.records) {
                val confirmText = record.confirm.ifBlank { record.confirmStatus }
                if (confirmText == "已完成" || confirmText == "已确认") continue
                if (confirmText.contains("异常") || record.confirmStatus.contains("异常")) {
                    anomalousCages.add(record.cageId.ifBlank { sheet.rackCode })
                }
            }
        }
        if (anomalousCages.isNotEmpty()) {
            val distinct = anomalousCages.distinct()
            val preview = distinct.take(4).joinToString("、")
            val suffix = if (distinct.size > 4) " 等" else ""
            anomalies.add(
                LabAnomalyItem(
                    type = LabAnomalyType.CAGE_CHANGE_ANOMALY,
                    title = LabAnomalyType.CAGE_CHANGE_ANOMALY.displayLabel,
                    source = "换笼周单",
                    count = anomalousCages.size,
                    detailSummary = "笼位 $preview$suffix 存在换笼异常待跟进",
                    targetRoute = AppRoute.CAGE_CHANGE
                )
            )
        }

        // 3. Duplicate toe IDs among alive mice
        val aliveMice = colony.mice.filter { isMouseAlive(it.status) }
        val dupKeys = computeDuplicateToeKeys(aliveMice, aliveOnly = true)
        if (dupKeys.isNotEmpty()) {
            val dupMice = aliveMice.filter { toeKey(it.toeId) in dupKeys }
            val grouped = dupMice.groupBy { toeKey(it.toeId) }
                .entries
                .sortedWith { a, b -> naturalCompare(a.key, b.key) }

            val toeLabels = grouped.map { entry ->
                entry.value.first().toeId.trim().ifBlank { entry.value.first().id }
            }
            val detail = grouped.joinToString("、") { entry ->
                val toe = entry.value.first().toeId.trim()
                val members = entry.value.joinToString(", ") { m ->
                    val cage = m.cageId.trim()
                    if (cage.isNotEmpty()) "${m.id}($cage)" else m.id
                }
                "$toe (${entry.value.size}只: $members)"
            }
            anomalies.add(
                LabAnomalyItem(
                    type = LabAnomalyType.DUPLICATE_TOE_ID,
                    title = LabAnomalyType.DUPLICATE_TOE_ID.displayLabel,
                    source = "群体档案",
                    count = toeLabels.size,
                    detailSummary = "重复剪趾编号：$detail",
                    targetRoute = AppRoute.DASHBOARD,
                    duplicateToeIds = toeLabels
                )
            )
        }

        return anomalies
    }

    fun computeHomeTodoSummary(colony: ColonySnapshot): HomeTodoSummary {
        val dueWeaningCount = colony.litters.count { l ->
            l.status != LitterStatus.COMPLETE &&
                l.status != LitterStatus.TERMINATED &&
                l.count > 0 &&
                (ageInDays(l.birthDate) ?: -1) >= 18
        }
        val pendingClipCount = computePendingClipCount(colony)
        val incompleteCount = MouseIncompleteHelper.getStats(colony.mice).totalIncomplete
        val anomalies = computeAnomalies(colony)
        val totalAnomalyCount = anomalies.sumOf { it.count }

        return HomeTodoSummary(
            dueWeaningCount = dueWeaningCount,
            pendingClipCount = pendingClipCount,
            incompleteCount = incompleteCount,
            anomalies = anomalies,
            totalAnomalyCount = totalAnomalyCount
        )
    }
}
