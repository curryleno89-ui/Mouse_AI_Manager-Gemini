package com.example.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Room-backed persistence boundary for the colony domain.
 *
 * This first implementation deliberately covers the observable colony snapshot,
 * settings and mouse-record operations. Higher-level breeding, cage and
 * genotyping workflows are added in subsequent recovery steps.
 */
class ColonyRepository(
    private val database: MouseLabDatabase,
    private val colonyDao: ColonyDao = database.colonyDao(),
    private val genotypingDao: GenotypingDao = database.genotypingDao()
) {
    private val settingsMutex = Mutex()

    /** Genotyping workflow service shares this repository's Room transaction boundary. */
    val genotyping: GenotypingRepository by lazy {
        GenotypingRepository(database, colonyDao, genotypingDao)
    }

    private val coreSnapshot = combine(
        colonyDao.observeMice(),
        colonyDao.observeCages(),
        colonyDao.observeLitters(),
        colonyDao.observeZones(),
        colonyDao.observeRacks()
    ) { mice, cages, litters, zones, racks ->
        ColonySnapshot(
            mice = mice.map(MouseEntity::toDomain),
            cages = cages.map(CageEntity::toDomain),
            litters = litters.map(LitterEntity::toDomain),
            zones = zones.map(FacilityZoneEntity::toDomain),
            racks = racks.map(FacilityRackEntity::toDomain)
        )
    }

    private val activitySnapshot = combine(
        colonyDao.observeGenotypeTests(),
        colonyDao.observeAuditLogs(),
        colonyDao.observeCageChangeSheets()
    ) { tests, logs, sheets ->
        ColonySnapshot(
            genotypeTests = tests.map(GenotypeTestEntity::toDomain),
            auditLogs = logs.map(AuditLogEntity::toDomain),
            cageChangeSheets = sheets.map(CageChangeSheetEntity::toDomain)
        )
    }

    private val genotypingCatalogSnapshot = combine(
        genotypingDao.observeGenes(),
        genotypingDao.observeAssayVersions()
    ) { genes, versions ->
        ColonySnapshot(
            genes = genes.map(GeneEntity::toDomain),
            geneAssayVersions = versions.map(GeneAssayVersionEntity::toDomain)
        )
    }

    private val genotypingWorkSnapshot = combine(
        genotypingDao.observeBatches(),
        genotypingDao.observeSamples(),
        genotypingDao.observeTasks(),
        genotypingDao.observeGelImages()
    ) { batches, samples, tasks, gels ->
        ColonySnapshot(
            genotypingBatches = batches.map(GenotypingBatchEntity::toDomain),
            genotypingSamples = samples.map(GenotypingSampleEntity::toDomain),
            pcrTasks = tasks.map(PcrTaskEntity::toDomain),
            pcrGelImages = gels.map(PcrGelImageEntity::toDomain)
        )
    }

    private val genotypingReviewSnapshot = combine(
        genotypingDao.observeLaneMappings(),
        genotypingDao.observeInterpretations()
    ) { mappings, interpretations ->
        ColonySnapshot(
            pcrLaneMappings = mappings.map(PcrLaneMappingEntity::toDomain),
            pcrInterpretations = interpretations.map(PcrInterpretationEntity::toDomain)
        )
    }

    private val personalLabSnapshot = combine(
        colonyDao.observeTissueSamplings(),
        colonyDao.observePrimerLoci()
    ) { samplings, loci ->
        ColonySnapshot(
            tissueSamplings = samplings.map(TissueSamplingEntity::toDomain),
            primerLoci = loci.map(PrimerLocusEntity::toDomain)
        )
    }

    // Keep each combine within the typed overloads (up to five flows). The previous
    // seven-flow call selected the vararg Array<Any?> overload and made the destructured
    // lambda parameters invalid at compile time.
    private val coreWithActivity: Flow<ColonySnapshot> = combine(coreSnapshot, activitySnapshot) { core, activity ->
        core.copy(
            genotypeTests = activity.genotypeTests,
            auditLogs = activity.auditLogs,
            cageChangeSheets = activity.cageChangeSheets
        )
    }

    private val catalogWithWork: Flow<ColonySnapshot> = combine(
        genotypingCatalogSnapshot, genotypingWorkSnapshot
    ) { catalog, work ->
        catalog.copy(
            genotypingBatches = work.genotypingBatches,
            genotypingSamples = work.genotypingSamples,
            pcrTasks = work.pcrTasks,
            pcrGelImages = work.pcrGelImages
        )
    }

    private val reviewWithPersonal: Flow<ColonySnapshot> = combine(
        genotypingReviewSnapshot, personalLabSnapshot
    ) { review, personal ->
        review.copy(
            pcrLaneMappings = review.pcrLaneMappings,
            pcrInterpretations = review.pcrInterpretations,
            tissueSamplings = personal.tissueSamplings,
            primerLoci = personal.primerLoci
        )
    }

    val colonyFlow: Flow<ColonySnapshot> = combine(
        coreWithActivity,
        catalogWithWork,
        reviewWithPersonal,
        colonyDao.observeSettings().map { it?.toDomain() ?: ColonySettings() }
    ) { core, catalog, reviewPersonal, settings ->
        core.copy(
            genes = catalog.genes,
            geneAssayVersions = catalog.geneAssayVersions,
            genotypingBatches = catalog.genotypingBatches,
            genotypingSamples = catalog.genotypingSamples,
            pcrTasks = catalog.pcrTasks,
            pcrGelImages = catalog.pcrGelImages,
            pcrLaneMappings = reviewPersonal.pcrLaneMappings,
            pcrInterpretations = reviewPersonal.pcrInterpretations,
            tissueSamplings = reviewPersonal.tissueSamplings,
            primerLoci = reviewPersonal.primerLoci,
            settings = settings
        )
    }

    val pendingConfirmationFlow: Flow<PendingConfirmation?> =
        colonyDao.observePendingConfirmation().map { it?.toDomain() }

    /** Create the settings row only; never invent or overwrite colony records. */
    suspend fun ensureSeeded() {
        settingsMutex.withLock {
            if (colonyDao.getSettings() == null) {
                colonyDao.saveSettings(SystemSettingsEntity())
            }
        }
    }

    suspend fun updateSettings(transform: (ColonySettings) -> ColonySettings): ColonySettings =
        settingsMutex.withLock {
            val current = colonyDao.getSettings()?.toDomain() ?: ColonySettings()
            val transformed = transform(current)
            val updated = transformed.copy(nextMouseSeq = transformed.nextMouseSeq.coerceAtLeast(1L))
            colonyDao.saveSettings(SystemSettingsEntity.fromDomain(updated))
            updated
        }

    suspend fun getMiceSnapshot(): List<Mouse> = colonyDao.getMice().map(MouseEntity::toDomain)

    suspend fun saveMouse(mouse: Mouse, isNew: Boolean = false): Mouse {
        val now = nowIso()
        val saved = mouse.copy(
            id = mouse.id.ifBlank { if (isNew) UUID.randomUUID().toString() else mouse.id },
            createdAt = if (isNew || mouse.createdAt.isBlank()) now else mouse.createdAt,
            updatedAt = now
        )
        require(saved.id.isNotBlank()) { "小鼠记录缺少内部 ID" }
        colonyDao.upsertMouse(MouseEntity.fromDomain(saved))
        return saved
    }

    suspend fun updateMouseFields(
        mouseId: String,
        toeId: String? = null,
        gender: String? = null,
        strain: String? = null,
        genotype: String? = null,
        cageId: String? = null,
        birthDate: String? = null,
        litterId: String? = null,
        status: String? = null,
        notes: String? = null
    ) {
        val current = colonyDao.getMouse(mouseId)?.toDomain()
            ?: throw NoSuchElementException("找不到小鼠记录：$mouseId")
        val updated = current.copy(
            toeId = toeId ?: current.toeId,
            gender = gender?.let { MouseGender.from(it) } ?: current.gender,
            strain = strain ?: current.strain,
            genotype = genotype ?: current.genotype,
            cageId = cageId ?: current.cageId,
            birthDate = birthDate ?: current.birthDate,
            litterId = litterId ?: current.litterId,
            status = status?.let { MouseStatus.from(it) } ?: current.status,
            notes = notes ?: current.notes,
            updatedAt = nowIso()
        )
        colonyDao.upsertMouse(MouseEntity.fromDomain(updated))
    }

    suspend fun batchUpdateMice(
        mouseIds: List<String>,
        targetCage: String? = null,
        gender: String? = null,
        genotype: String? = null,
        litterId: String? = null,
        status: String? = null
    ) {
        val ids = mouseIds.toSet()
        if (ids.isEmpty()) return
        val updated = colonyDao.getMice().filter { it.id in ids }.map { entity ->
            entity.toDomain().copy(
                cageId = targetCage ?: entity.cageId,
                gender = gender?.let(MouseGender::from) ?: entity.gender,
                genotype = genotype ?: entity.genotype,
                litterId = litterId ?: entity.litterId,
                status = status?.let(MouseStatus::from) ?: entity.status,
                updatedAt = nowIso()
            ).let(MouseEntity::fromDomain)
        }
        colonyDao.upsertMice(updated)
    }

    suspend fun markMiceDead(mouseIds: List<String>, status: String, reason: String) {
        val targetStatus = MouseStatus.from(status)
        require(targetStatus != MouseStatus.ALIVE) { "死亡/处置状态不能设置为存活" }
        val ids = mouseIds.toSet()
        if (ids.isEmpty()) return
        val now = nowIso()
        val updated = colonyDao.getMice().filter { it.id in ids }.map { entity ->
            entity.toDomain().copy(status = targetStatus, notes = listOf(entity.notes, reason)
                .filter(String::isNotBlank).joinToString("；"), updatedAt = now)
                .let(MouseEntity::fromDomain)
        }
        colonyDao.upsertMice(updated)
    }

    suspend fun restoreMiceAlive(mouseIds: List<String>, targetCage: String? = null) {
        val ids = mouseIds.toSet()
        if (ids.isEmpty()) return
        val now = nowIso()
        val updated = colonyDao.getMice().filter { it.id in ids }.map { entity ->
            entity.toDomain().copy(status = MouseStatus.ALIVE,
                cageId = targetCage ?: entity.cageId, updatedAt = now)
                .let(MouseEntity::fromDomain)
        }
        colonyDao.upsertMice(updated)
    }

    suspend fun deleteMicePermanently(mouseIds: List<String>) {
        mouseIds.distinct().forEach { colonyDao.deleteMouse(it) }
    }

    /** A single proposed weaning row; the domain gender enum is retained end-to-end. */
    data class PupWeanSpec(
        val toeId: String,
        val gender: MouseGender,
        val targetCage: String,
        val genotype: String = "待鉴定",
        val strain: String = ""
    )

    /** Return a stable next litter suggestion without reserving or writing an ID. */
    suspend fun getLitterStartInfo(): LitterStartInfo {
        val litters = colonyDao.getLitters().map(LitterEntity::toDomain)
        val numericSuffixes = litters.mapNotNull { litter ->
            Regex("(\\d+)$").find(litter.id)?.groupValues?.get(1)?.toIntOrNull()
        }
        val nextNumber = (numericSuffixes.maxOrNull() ?: 0) + 1
        val width = maxOf(3, numericSuffixes.maxOfOrNull { it.toString().length } ?: 3)
        return LitterStartInfo(
            nextLitterId = "L" + nextNumber.toString().padStart(width, '0'),
            suggestedBirthDate = litters.maxByOrNull { it.birthDate }?.birthDate
                ?.takeIf(String::isNotBlank) ?: java.time.LocalDate.now().toString(),
            existingLitters = litters
        )
    }

    suspend fun savePendingConfirmation(conf: PendingConfirmation) {
        require(conf.actions.isNotEmpty()) { "待确认指令没有可执行操作" }
        colonyDao.savePending(PendingConfirmationEntity.fromDomain(conf))
    }

    suspend fun updatePendingConfirmation(conf: PendingConfirmation) {
        require(conf.actions.isNotEmpty()) { "待确认指令没有可执行操作" }
        colonyDao.savePending(PendingConfirmationEntity.fromDomain(conf))
    }

    suspend fun rejectPendingConfirmation(id: String) {
        colonyDao.updatePendingStatus(id, "已取消")
    }

    /** Adjust only the unweaned/dead counters; historical birth count is never reduced. */
    suspend fun adjustLitterCounts(litterId: String, newRemaining: Int? = null, deadDelta: Int = 0) {
        require(deadDelta >= 0) { "新增死亡只数不能为负数" }
        database.withTransaction {
            val current = colonyDao.getLitters().firstOrNull { it.id == litterId }?.toDomain()
                ?: throw NoSuchElementException("找不到窝记录：$litterId")
            val nextDead = (current.deadCount + deadDelta).coerceAtMost(current.birthCount)
            val remaining = newRemaining ?: (current.birthCount - nextDead - current.weanedCount).coerceAtLeast(0)
            require(remaining >= 0) { "剩余幼鼠数不能为负数" }
            val nextBirthCount = maxOf(current.birthCount, remaining + nextDead + current.weanedCount)
            colonyDao.upsertLitter(
                LitterEntity.fromDomain(
                    current.copy(birthCount = nextBirthCount, deadCount = nextDead)
                )
            )
        }
    }

    /**
     * Create all weaned mouse records and update the litter counter atomically.
     * A failure writing any mouse rolls back both the new records and litter update.
     */
    suspend fun weanLitterDetailed(litter: Litter, pups: List<PupWeanSpec>) {
        require(pups.isNotEmpty()) { "离乳名单不能为空" }
        require(pups.all { it.targetCage.isNotBlank() }) { "每只幼鼠都必须指定目标笼" }
        database.withTransaction {
            val current = colonyDao.getLitters().firstOrNull { it.id == litter.id }?.toDomain()
                ?: throw NoSuchElementException("找不到窝记录：${litter.id}")
            val remainingUnweaned = (current.count - current.weanedCount).coerceAtLeast(0)
            require(pups.size <= remainingUnweaned) {
                "本次离乳数量（${pups.size}）超过当前未离乳幼鼠数（${remainingUnweaned}）"
            }
            val now = nowIso()
            val mice = pups.map { pup ->
                Mouse(
                    id = UUID.randomUUID().toString(),
                    toeId = pup.toeId.trim(),
                    gender = pup.gender,
                    strain = pup.strain,
                    genotype = pup.genotype,
                    cageId = pup.targetCage.trim(),
                    birthDate = current.birthDate,
                    litterId = current.id,
                    status = MouseStatus.ALIVE,
                    createdAt = now,
                    updatedAt = now
                )
            }
            colonyDao.upsertMice(mice.map(MouseEntity::fromDomain))
            colonyDao.upsertLitter(
                LitterEntity.fromDomain(
                    current.copy(weanedCount = (current.weanedCount + pups.size).coerceAtMost(current.birthCount - current.deadCount))
                )
            )
        }
    }

    suspend fun upsertCage(cage: Cage) = colonyDao.upsertCage(CageEntity.fromDomain(cage))
    suspend fun deleteCage(cageId: String) = colonyDao.deleteCage(cageId)
    suspend fun upsertLitter(litter: Litter) = colonyDao.upsertLitter(LitterEntity.fromDomain(litter))
    suspend fun deleteLitter(litterId: String) = colonyDao.deleteLitter(litterId)
    suspend fun upsertZone(zone: FacilityZone, previousName: String? = null) {
        database.withTransaction {
            if (!previousName.isNullOrBlank() && previousName != zone.name) {
                val cages = colonyDao.getCages().filter { it.zone.equals(previousName, true) }
                    .map { it.copy(zone = zone.name) }
                val racks = colonyDao.getRacks().filter { it.zone.equals(previousName, true) }
                    .map { it.copy(zone = zone.name) }
                if (cages.isNotEmpty()) colonyDao.upsertCages(cages)
                if (racks.isNotEmpty()) colonyDao.upsertRacks(racks)
            }
            colonyDao.upsertZone(FacilityZoneEntity.fromDomain(zone))
        }
    }

    /**
     * Remove a zone without deleting its physical rack records. Existing cages and racks
     * are reassigned to a valid fallback zone in the same transaction.
     */
    suspend fun deleteZone(zoneId: String) {
        database.withTransaction {
            val zone = colonyDao.getZones().firstOrNull { it.id == zoneId } ?: return@withTransaction
            val remainingZones = colonyDao.getZones().filter { it.id != zoneId }
            val fallback = colonyDao.getSettings()?.defaultZone
                ?.takeIf { name -> name.isNotBlank() && !name.equals(zone.name, true) &&
                    remainingZones.any { it.name.equals(name, true) } }
                ?: remainingZones.firstOrNull()?.name.orEmpty()
            val cages = colonyDao.getCages().filter { it.zone.equals(zone.name, true) }
                .map { it.copy(zone = fallback) }
            val racks = colonyDao.getRacks().filter { it.zone.equals(zone.name, true) }
                .map { it.copy(zone = fallback) }
            if (cages.isNotEmpty()) colonyDao.upsertCages(cages)
            if (racks.isNotEmpty()) colonyDao.upsertRacks(racks)
            colonyDao.deleteZone(zoneId)
        }
    }

    suspend fun assignCagesToZone(cageIds: List<String>, targetZone: String) {
        require(targetZone.isNotBlank()) { "目标分区不能为空" }
        database.withTransaction {
            val zones = colonyDao.getZones()
            require(zones.isEmpty() || zones.any { it.name.equals(targetZone, true) }) {
                "目标分区不存在：$targetZone"
            }
            val ids = cageIds.toSet()
            val updated = colonyDao.getCages().filter { it.id in ids }.map { it.copy(zone = targetZone) }
            if (updated.isNotEmpty()) colonyDao.upsertCages(updated)
        }
    }

    suspend fun moveCageToRack(cageId: String, zone: String, newRackCode: String) {
        database.withTransaction {
            val cage = colonyDao.getCages().firstOrNull { it.id == cageId }
                ?: throw NoSuchElementException("找不到笼位：$cageId")
            require(newRackCode.isNotBlank()) { "目标笼架编号不能为空" }
            val rack = colonyDao.getRacks().firstOrNull {
                it.code.equals(newRackCode, true) && it.zone.equals(zone, true)
            }
            require(rack != null) { "目标笼架不存在：$zone / $newRackCode" }
            colonyDao.upsertCage(cage.copy(zone = zone, rackCode = rack.code))
        }
    }

    suspend fun swapOrMoveCage(sourceCageId: String, targetCageId: String, zone: String, targetRackCode: String) {
        database.withTransaction {
            require(sourceCageId != targetCageId) { "源笼位与目标笼位不能相同" }
            val cages = colonyDao.getCages()
            val source = cages.firstOrNull { it.id == sourceCageId }
                ?: throw NoSuchElementException("找不到源笼位：$sourceCageId")
            val target = cages.firstOrNull { it.id == targetCageId }
                ?: throw NoSuchElementException("找不到目标笼位：$targetCageId")
            val targetRack = colonyDao.getRacks().firstOrNull {
                it.code.equals(targetRackCode, true) && it.zone.equals(zone, true)
            } ?: throw NoSuchElementException("找不到目标笼架：$zone / $targetRackCode")

            // The UI selects a target cage/slot. Move the source cage into that slot;
            // move the target cage into the source's former slot (a true position swap).
            val updatedSource = source.copy(zone = zone, rackCode = targetRack.code)
            val sourceOldRack = colonyDao.getRacks().firstOrNull {
                it.code.equals(source.rackCode, true) && it.zone.equals(source.zone, true)
            }
            val updatedTarget = target.copy(
                zone = source.zone,
                rackCode = sourceOldRack?.code ?: source.rackCode
            )
            colonyDao.upsertCages(listOf(updatedSource, updatedTarget))
        }
    }

    suspend fun upsertRack(rack: FacilityRack, previousCode: String? = null) {
        database.withTransaction {
            if (!previousCode.isNullOrBlank() && previousCode != rack.code) {
                val affected = colonyDao.getCages().filter {
                    it.rackCode.equals(previousCode, true) && it.zone.equals(rack.zone, true)
                }.map { it.copy(rackCode = rack.code, zone = rack.zone) }
                if (affected.isNotEmpty()) colonyDao.upsertCages(affected)
            }
            colonyDao.upsertRack(FacilityRackEntity.fromDomain(rack))
        }
    }

    suspend fun deleteRack(rackId: String) {
        database.withTransaction {
            val rack = colonyDao.getRacks().firstOrNull { it.id == rackId } ?: return@withTransaction
            val affected = colonyDao.getCages().filter {
                it.rackCode.equals(rack.code, true) && it.zone.equals(rack.zone, true)
            }.map { it.copy(rackCode = "") }
            if (affected.isNotEmpty()) colonyDao.upsertCages(affected)
            colonyDao.deleteRack(rackId)
        }
    }
    suspend fun upsertPrimerLocus(locus: PrimerLocus) =
        colonyDao.upsertPrimerLocus(PrimerLocusEntity.fromDomain(locus))
    suspend fun deletePrimerLocus(id: String) = colonyDao.deletePrimerLocus(id)
}
