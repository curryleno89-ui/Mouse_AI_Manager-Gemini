package com.example.data

import com.example.ui.AppRoute
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class OverviewKpiSummary(
    val aliveMice: Int = 0,
    val breedingCages: Int = 0,
    val unweanedLitters: Int = 0,
    val pendingGenotypes: Int = 0
)

data class ZoneOverviewSummary(
    val totalCapacity: Int? = 0,
    val usedCages: Int = 0,
    val selectedZoneLabel: String = "全部分区",
    val badgeLabel: String = "全部分区",
    val rackCount: Int = 0,
    val aliveMiceCount: Int = 0,
    val usageRatio: Float? = 0f,
    val capacityWarning: String? = null,
    val isCapacityComplete: Boolean = true,
    val isAllZones: Boolean = true
)

enum class LabAnomalyType { DUPLICATE_TOE_ID, MISSING_CAGE, MISSING_LITTER, GENOTYPE_CONFLICT, CAGE_CHANGE_ANOMALY }

data class LabAnomalyItem(
    val type: LabAnomalyType,
    val title: String,
    val source: String,
    val count: Int,
    val detailSummary: String,
    val duplicateToeIds: List<String> = emptyList(),
    val targetRoute: AppRoute
)

data class HomeTodoSummary(
    val dueWeaningCount: Int = 0,
    val pendingClipCount: Int = 0,
    val incompleteCount: Int = 0,
    val anomalies: List<LabAnomalyItem> = emptyList(),
    val totalAnomalyCount: Int = 0
)

object OverviewSummaryHelper {
    const val INCOMPLETE_CAPACITY_WARNING = "笼架容量配置不完整，无法准确计算使用率"
    private val pendingGenotypeLabels = setOf("", "待鉴定", "未鉴定", "未知", "待检测")

    fun computeOverviewKpiSummary(colony: ColonySnapshot, selectedZone: String): OverviewKpiSummary {
        val mice = miceInZone(colony, selectedZone)
        val cageIds = cagesInZone(colony, selectedZone).map { it.id }.toSet()
        val alive = mice.filter { it.status == MouseStatus.ALIVE || it.status == MouseStatus.BREEDING }
        return OverviewKpiSummary(
            aliveMice = alive.size,
            breedingCages = colony.cages.count { it.id in cageIds && it.type.contains("繁殖") },
            unweanedLitters = colony.litters.count { litter ->
                !litter.archived && (litter.cageId in cageIds || selectedZone == ALL_ZONES) &&
                    litter.getCount() > 0 && litter.weanedCount < litter.getCount()
            },
            pendingGenotypes = alive.count { it.genotype.trim() in pendingGenotypeLabels }
        )
    }

    fun computeZoneOverviewSummary(colony: ColonySnapshot, selectedZone: String): ZoneOverviewSummary {
        val all = selectedZone == ALL_ZONES
        val zone = colony.zones.firstOrNull {
            it.id == selectedZone || it.name == selectedZone || it.code == selectedZone
        }
        val racks = if (all) colony.racks.filter { rack -> colony.zones.isEmpty() || colony.zones.any { it.name == rack.zone || it.id == rack.zone || it.code == rack.zone } } else colony.racks.filter {
            it.zone == selectedZone || it.zone == zone?.name || it.zone == zone?.code || it.zone == zone?.id
        }
        val rackCodes = racks.map { it.code }.toSet()
        val cages = if (all) colony.cages.filter { cage -> colony.zones.isEmpty() || colony.zones.any { it.name == cage.zone || it.id == cage.zone || it.code == cage.zone } } else colony.cages.filter {
            it.rackCode in rackCodes || it.zone == selectedZone || it.zone == zone?.name || it.zone == zone?.code
        }
        val capacity = racks.sumOf { it.capacity.coerceAtLeast(0) }
        val used = cages.size
        val complete = racks.isNotEmpty() && racks.all { it.capacity > 0 } && cages.all { cage -> cage.rackCode.isNotBlank() && rackCodes.contains(cage.rackCode) }
        val label = zone?.name ?: selectedZone.takeIf { !all } ?: ALL_ZONES
        return ZoneOverviewSummary(
            usedCages = used,
            selectedZoneLabel = label,
            badgeLabel = if (all) ALL_ZONES else "当前分区",
            rackCount = racks.size,
            aliveMiceCount = colony.mice.count { (it.status == MouseStatus.ALIVE || it.status == MouseStatus.BREEDING) && it.cageId in cages.map(Cage::id).toSet() },
            usageRatio = if (complete && capacity > 0) (used.toFloat() / capacity).coerceIn(0f, 1f) else null,
            totalCapacity = if (complete) capacity else null,
            capacityWarning = if (complete) null else INCOMPLETE_CAPACITY_WARNING,
            isCapacityComplete = complete,
            isAllZones = all
        )
    }

    fun computeHomeTodoSummary(colony: ColonySnapshot): HomeTodoSummary {
        val today = LocalDate.now()
        val dueWeaning = colony.litters.count { litter ->
            if (litter.archived || litter.getCount() <= 0 || litter.weanedCount >= litter.getCount()) false
            else {
                val birth = runCatching { LocalDate.parse(normalizeDateInput(litter.birthDate) ?: "") }.getOrNull()
                birth != null && ChronoUnit.DAYS.between(birth, today) >= 18
            }
        }
        val miceById = colony.mice.associateBy { it.id }
        val activeBatchIds = colony.genotypingBatches.filter { it.status !in setOf(GenotypingStatuses.BATCH_CONFIRMED, "已取消", "已归档", "已完成") }.map { it.id }.toSet()
        val newPending = colony.genotypingSamples.filter { it.batchId in activeBatchIds && it.clipStatus == GenotypingStatuses.CLIP_UNCLIPPED && miceById[it.mouseId]?.status in setOf(MouseStatus.ALIVE, MouseStatus.BREEDING) }.map { it.mouseId }.toSet()
        val legacyPending = colony.genotypeTests.filter { it.phase == "sampling_registered" && it.comparisonStatus !in setOf("已取消", "已完成", "match") && miceById[it.mouseId]?.status in setOf(MouseStatus.ALIVE, MouseStatus.BREEDING) }.map { it.mouseId }.toSet() - newPending
        val newSystemMouseIds = colony.genotypingSamples.filter { it.batchId in activeBatchIds }.map { it.mouseId }.toSet()
        val pendingClip = (newPending + (legacyPending - newSystemMouseIds)).size
        val incomplete = MouseIncompleteHelper.getStats(colony.mice).totalIncomplete
        val anomalies = buildList {
            val duplicateIds = colony.mice.filter { it.status == MouseStatus.ALIVE || it.status == MouseStatus.BREEDING }
                .map { toeKey(it.toeId) }
                .filter { it.isNotBlank() }
                .groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted()
            if (duplicateIds.isNotEmpty()) add(
                LabAnomalyItem(
                    type = LabAnomalyType.DUPLICATE_TOE_ID,
                    title = "重复耳标编号",
                    source = "小鼠档案",
                    count = duplicateIds.size,
                    detailSummary = "发现重复耳标编号：" + duplicateIds.joinToString("；") { toe -> toe + "：" + colony.mice.filter { it.status in setOf(MouseStatus.ALIVE, MouseStatus.BREEDING) && toeKey(it.toeId) == toe }.joinToString("、") { it.id } },
                    duplicateToeIds = duplicateIds,
                    targetRoute = AppRoute.INCOMPLETE
                )
            )
            val cageIds = colony.cages.map { it.id }.toSet()
            val orphanCageMice = colony.mice.filter {
                it.status == MouseStatus.ALIVE && it.cageId.isNotBlank() &&
                    it.cageId !in cageIds && it.cageId !in setOf("待分笼", "未分笼", "无")
            }
            if (orphanCageMice.isNotEmpty()) add(
                LabAnomalyItem(
                    type = LabAnomalyType.MISSING_CAGE,
                    title = "笼位关联异常",
                    source = "小鼠档案",
                    count = orphanCageMice.size,
                    detailSummary = "${orphanCageMice.size} 只存活小鼠关联的笼位不存在",
                    targetRoute = AppRoute.BOARD
                )
            )
            val litterIds = colony.litters.map { it.id }.toSet()
            val orphanLitterMice = colony.mice.filter {
                it.status == MouseStatus.ALIVE && it.litterId.isNotBlank() && it.litterId !in litterIds
            }
            if (orphanLitterMice.isNotEmpty()) add(
                LabAnomalyItem(
                    type = LabAnomalyType.MISSING_LITTER,
                    title = "窝号关联异常",
                    source = "小鼠档案",
                    count = orphanLitterMice.size,
                    detailSummary = "${orphanLitterMice.size} 只存活小鼠关联的窝号不存在",
                    targetRoute = AppRoute.LITTERS
                )
            )

            val conflictIds = (colony.genotypeTests.filter { it.comparisonStatus.equals("conflict", true) }.map { it.mouseId } +
                colony.genotypeConfirmations.filter { it.hasConflict && !it.conflictAccepted }.map { it.mouseId }).distinct()
            if (conflictIds.isNotEmpty()) add(
                LabAnomalyItem(LabAnomalyType.GENOTYPE_CONFLICT, "基因型冲突", "基因鉴定", conflictIds.size,
                    "存在未接受的基因型冲突：" + conflictIds.joinToString("、"), targetRoute = AppRoute.GENOTYPING)
            )
            val cageAnomalies = colony.cageChangeSheets.filter { it.status !in setOf("已取消", "cancelled", "canceled") }
                .flatMap { it.records }.filter { it.confirm == "异常待跟进" }
                .map { it.cageId }.distinct()
            if (cageAnomalies.isNotEmpty()) add(
                LabAnomalyItem(LabAnomalyType.CAGE_CHANGE_ANOMALY, "换笼周单异常", "换笼周单", cageAnomalies.size,
                    "有 " + cageAnomalies.size + " 个笼位需要跟进", targetRoute = AppRoute.CAGE_CHANGE)
            )
        }
        return HomeTodoSummary(
            dueWeaningCount = dueWeaning,
            pendingClipCount = pendingClip,
            incompleteCount = incomplete,
            anomalies = anomalies,
            totalAnomalyCount = anomalies.sumOf { it.count }
        )
    }

    private fun miceInZone(colony: ColonySnapshot, selectedZone: String): List<Mouse> {
        val cageIds = cagesInZone(colony, selectedZone).map { it.id }.toSet()
        return colony.mice.filter { it.cageId in cageIds }
    }

    private fun cagesInZone(colony: ColonySnapshot, selectedZone: String): List<Cage> {
        if (selectedZone == ALL_ZONES) {
            val activeZones = colony.zones
            return if (activeZones.isEmpty()) colony.cages else colony.cages.filter { cage -> activeZones.any { it.name == cage.zone || it.id == cage.zone || it.code == cage.zone } }
        }
        val zone = colony.zones.firstOrNull {
            it.id == selectedZone || it.name == selectedZone || it.code == selectedZone
        }
        val rackCodes = colony.racks.filter {
            it.zone == selectedZone || it.zone == zone?.id || it.zone == zone?.name || it.zone == zone?.code
        }.map { it.code }.toSet()
        return colony.cages.filter {
            it.rackCode in rackCodes || it.zone == selectedZone || it.zone == zone?.name || it.zone == zone?.code
        }
    }

    private const val ALL_ZONES = "全部分区"
}
