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

    suspend fun deleteMicePermanently(mouseIds: List<String>) {
        mouseIds.distinct().forEach { colonyDao.deleteMouse(it) }
    }

    suspend fun upsertCage(cage: Cage) = colonyDao.upsertCage(CageEntity.fromDomain(cage))
    suspend fun deleteCage(cageId: String) = colonyDao.deleteCage(cageId)
    suspend fun upsertLitter(litter: Litter) = colonyDao.upsertLitter(LitterEntity.fromDomain(litter))
    suspend fun deleteLitter(litterId: String) = colonyDao.deleteLitter(litterId)
    suspend fun upsertZone(zone: FacilityZone) = colonyDao.upsertZone(FacilityZoneEntity.fromDomain(zone))
    suspend fun deleteZone(zoneId: String) = colonyDao.deleteZone(zoneId)
    suspend fun upsertRack(rack: FacilityRack) = colonyDao.upsertRack(FacilityRackEntity.fromDomain(rack))
    suspend fun deleteRack(rackId: String) = colonyDao.deleteRack(rackId)
    suspend fun upsertPrimerLocus(locus: PrimerLocus) =
        colonyDao.upsertPrimerLocus(PrimerLocusEntity.fromDomain(locus))
    suspend fun deletePrimerLocus(id: String) = colonyDao.deletePrimerLocus(id)
}
