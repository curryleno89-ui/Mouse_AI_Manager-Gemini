package com.example.data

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
    private val colonyDao: ColonyDao,
    private val genotypingDao: GenotypingDao
) {
    private val settingsMutex = Mutex()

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
        colonyDao.observeCageChangeSheets(),
        genotypingDao.observeBatches(),
        genotypingDao.observeSamples()
    ) { tests, logs, sheets, batches, samples ->
        ColonySnapshot(
            genotypeTests = tests.map(GenotypeTestEntity::toDomain),
            auditLogs = logs.map(AuditLogEntity::toDomain),
            cageChangeSheets = sheets.map(CageChangeSheetEntity::toDomain),
            genotypingBatches = batches.map(GenotypingBatchEntity::toDomain),
            genotypingSamples = samples.map(GenotypingSampleEntity::toDomain)
        )
    }

    val colonyFlow: Flow<ColonySnapshot> = combine(
        coreSnapshot,
        activitySnapshot,
        colonyDao.observeSettings()
    ) { core, activity, settings ->
        core.copy(
            genotypeTests = activity.genotypeTests,
            auditLogs = activity.auditLogs,
            cageChangeSheets = activity.cageChangeSheets,
            genotypingBatches = activity.genotypingBatches,
            genotypingSamples = activity.genotypingSamples,
            settings = settings?.toDomain() ?: ColonySettings()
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

    suspend fun upsertCage(cage: Cage) = colonyDao.upsertCage(CageEntity.fromDomain(cage))
    suspend fun deleteCage(cageId: String) = colonyDao.deleteCage(cageId)
    suspend fun upsertLitter(litter: Litter) = colonyDao.upsertLitter(LitterEntity.fromDomain(litter))
    suspend fun deleteLitter(litterId: String) = colonyDao.deleteLitter(litterId)
    suspend fun upsertZone(zone: FacilityZone, previousName: String? = null) {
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

    suspend fun deleteZone(zoneId: String) {
        val zone = colonyDao.getZones().firstOrNull { it.id == zoneId } ?: return
        val fallback = colonyDao.getSettings()?.defaultZone?.takeIf { it.isNotBlank() && !it.equals(zone.name, true) }
            ?: colonyDao.getZones().firstOrNull { it.id != zoneId }?.name.orEmpty()
        val cages = colonyDao.getCages().filter { it.zone.equals(zone.name, true) }
            .map { it.copy(zone = fallback, rackCode = "") }
        val racks = colonyDao.getRacks().filter { it.zone.equals(zone.name, true) }
        if (cages.isNotEmpty()) colonyDao.upsertCages(cages)
        if (racks.isNotEmpty()) colonyDao.deleteRacks(racks.map { it.id })
        colonyDao.deleteZone(zoneId)
    }

    suspend fun assignCagesToZone(cageIds: List<String>, targetZone: String) {
        require(targetZone.isNotBlank()) { "目标分区不能为空" }
        val ids = cageIds.toSet()
        val updated = colonyDao.getCages().filter { it.id in ids }.map { it.copy(zone = targetZone) }
        if (updated.isNotEmpty()) colonyDao.upsertCages(updated)
    }

    suspend fun moveCageToRack(cageId: String, zone: String, newRackCode: String) {
        val cage = colonyDao.getCages().firstOrNull { it.id == cageId }
            ?: throw NoSuchElementException("找不到笼位：$cageId")
        require(newRackCode.isNotBlank()) { "目标笼架编号不能为空" }
        colonyDao.upsertCage(cage.copy(zone = zone, rackCode = newRackCode))
    }

    suspend fun swapOrMoveCage(sourceCageId: String, targetCageId: String, zone: String, targetRackCode: String) {
        val cages = colonyDao.getCages()
        val source = cages.firstOrNull { it.id == sourceCageId }
            ?: throw NoSuchElementException("找不到源笼位：$sourceCageId")
        val target = cages.firstOrNull { it.id == targetCageId }
            ?: throw NoSuchElementException("找不到目标笼位：$targetCageId")
        val updated = if (source.rackCode == target.rackCode && source.zone == target.zone) {
            listOf(source.copy(zone = zone, rackCode = targetRackCode), target.copy(zone = source.zone, rackCode = source.rackCode))
        } else {
            listOf(source.copy(zone = zone, rackCode = targetRackCode), target.copy(zone = zone, rackCode = source.rackCode))
        }
        colonyDao.upsertCages(updated)
    }

    suspend fun adjustLitterCounts(litterId: String, newRemaining: Int? = null, deadDelta: Int = 0) {
        val entity = colonyDao.getLitters().firstOrNull { it.id == litterId }
            ?: throw NoSuchElementException("找不到窝记录：$litterId")
        val current = entity.toDomain()
        val dead = (current.deadCount + deadDelta).coerceIn(0, current.birthCount)
        val remaining = newRemaining ?: current.getCount()
        require(remaining >= 0) { "存活幼鼠数量不能为负数" }
        val updated = current.copy(
            birthCount = remaining + dead,
            deadCount = dead,
            weanedCount = current.weanedCount.coerceAtMost(remaining)
        )
        colonyDao.upsertLitter(LitterEntity.fromDomain(updated))
    }
    suspend fun upsertRack(rack: FacilityRack, previousCode: String? = null) {
        if (!previousCode.isNullOrBlank() && previousCode != rack.code) {
            val affected = colonyDao.getCages().filter { it.rackCode.equals(previousCode, true) }
                .map { it.copy(rackCode = rack.code, zone = rack.zone) }
            if (affected.isNotEmpty()) colonyDao.upsertCages(affected)
        }
        colonyDao.upsertRack(FacilityRackEntity.fromDomain(rack))
    }

    suspend fun deleteRack(rackId: String) {
        val rack = colonyDao.getRacks().firstOrNull { it.id == rackId }
        if (rack != null) {
            val affected = colonyDao.getCages().filter { it.rackCode.equals(rack.code, true) }
                .map { it.copy(rackCode = "") }
            if (affected.isNotEmpty()) colonyDao.upsertCages(affected)
        }
        colonyDao.deleteRack(rackId)
    }
    suspend fun upsertPrimerLocus(locus: PrimerLocus) =
        colonyDao.upsertPrimerLocus(PrimerLocusEntity.fromDomain(locus))
    suspend fun deletePrimerLocus(id: String) = colonyDao.deletePrimerLocus(id)
}
