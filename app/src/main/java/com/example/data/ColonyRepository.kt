package com.example.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Base64

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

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
            if (genotypingDao.getGenes().isEmpty()) {
                val (genes, versions) = SeedData.defaultGenesAndVersions()
                genes.forEach { genotypingDao.upsertGene(GeneEntity.fromDomain(it)) }
                versions.forEach { genotypingDao.upsertAssayVersion(GeneAssayVersionEntity.fromDomain(it)) }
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

    /**
     * Allocate immutable internal IDs in one Room transaction. The persisted
     * sequence is monotonic and reconciles IDs already present for this year.
     */
    suspend fun allocateNextMouseIds(count: Int): List<String> {
        require(count >= 0) { "分配数量不能为负数" }
        if (count == 0) return emptyList()
        val year = java.time.LocalDate.now().year
        return database.withTransaction {
            settingsMutex.withLock {
                val settings = colonyDao.getSettings()?.toDomain() ?: ColonySettings()
                val prefix = "M-$year-"
                val maxExisting = colonyDao.getMice().mapNotNull { entity ->
                    entity.id.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.toLongOrNull()
                }.maxOrNull() ?: 0L
                val start = maxOf(settings.nextMouseSeq, maxExisting + 1L)
                val endExclusive = Math.addExact(start, count.toLong())
                colonyDao.saveSettings(SystemSettingsEntity.fromDomain(settings.copy(nextMouseSeq = endExclusive)))
                (start until endExclusive).map { "$prefix${it.toString().padStart(6, '0')}" }
            }
        }
    }

    suspend fun searchMiceByToeId(toeId: String): List<Mouse> {
        val key = toeKey(toeId)
        if (key.isBlank()) return emptyList()
        return colonyDao.getMice().map(MouseEntity::toDomain).filter { toeKey(it.toeId) == key }
    }

    suspend fun searchMice(query: String): List<Mouse> {
        val normalized = query.trim()
        if (normalized.isBlank()) return emptyList()
        val key = toeKey(normalized)
        return colonyDao.getMice().map(MouseEntity::toDomain).filter { mouse ->
            mouse.id.equals(normalized, ignoreCase = true) ||
                (key.isNotBlank() && toeKey(mouse.toeId) == key) ||
                mouse.toeId.contains(normalized, ignoreCase = true)
        }
    }

    suspend fun saveMouse(mouse: Mouse, isNew: Boolean = false): Mouse {
        val now = nowIso()
        val assignedId = if (isNew && mouse.id.isBlank()) allocateNextMouseIds(1).single() else mouse.id
        val saved = mouse.copy(
            id = assignedId,
            createdAt = if (isNew || mouse.createdAt.isBlank()) now else mouse.createdAt,
            updatedAt = now
        )
        require(saved.id.isNotBlank()) { "小鼠记录缺少内部 ID" }
        if (!isNew) {
            val existing = colonyDao.getMouse(saved.id)
            require(existing != null || isInternalMouseId(saved.id)) { "更新小鼠时必须使用原有内部 ID" }
        }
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

    suspend fun registerGenotypeSampling(ids: List<String>, date: String, operator: String, notes: String = ""): Int =
        database.withTransaction {
            val all = colonyDao.getMice().map { it.toDomain() }
            val selected = ids.distinct().mapNotNull { ref ->
                all.firstOrNull { it.id.equals(ref, true) || toeMatches(it.toeId, ref) }
            }
            selected.forEach { mouse ->
                colonyDao.upsertGenotypeTest(GenotypeTestEntity.fromDomain(
                    GenotypeTest(
                        mouseId = mouse.id, samplingDate = date, operator = operator,
                        comparisonStatus = "待检测", notes = notes
                    )
                ))
            }
            selected.size
        }

    suspend fun updateGenotypeTestResult(testId: String, genotype: String, recommendation: String) =
        database.withTransaction {
            val current = colonyDao.getGenotypeTests().firstOrNull { it.id == testId }?.toDomain()
                ?: throw NoSuchElementException("找不到基因鉴定记录")
            colonyDao.upsertGenotypeTest(GenotypeTestEntity.fromDomain(
                current.copy(combinedGenotype = genotype.trim(), recommendation = recommendation,
                    testDate = todayIso(), comparisonStatus = "待确认")
            ))
        }

    suspend fun resolveGenotypeConflictAcceptNew(test: GenotypeTest) = database.withTransaction {
        val mice = colonyDao.getMice().map { it.toDomain() }
        val mouse = mice.firstOrNull { it.id == test.mouseId }
            ?: throw NoSuchElementException("找不到待复核小鼠：${test.mouseId}")
        colonyDao.upsertMouse(MouseEntity.fromDomain(
            mouse.copy(genotype = test.combinedGenotype, updatedAt = nowIso())
        ))
        colonyDao.upsertGenotypeTest(GenotypeTestEntity.fromDomain(
            test.copy(comparisonStatus = "已人工确认")
        ))
    }

    suspend fun applyGenotypeSheetImport(
        parsed: GenotypeSheetParseResult,
        geneMapping: Map<String, String>,
        markCullAsDead: Boolean
    ): GenotypeSheetImportResult = database.withTransaction {
        val all = colonyDao.getMice().map { it.toDomain() }
        val updatedIds = mutableSetOf<String>()
        val ambiguous = mutableListOf<String>()
        val unmatched = mutableListOf<String>()
        var cullCount = 0
        parsed.mice.forEach { row ->
            val matches = all.filter { toeMatches(it.toeId, row.toeId) }
            when {
                matches.isEmpty() -> unmatched += row.toeId
                matches.size > 1 -> ambiguous += row.toeId
                else -> {
                    val mouse = matches.single()
                    val mappedGenotype = row.combinedGenotype.split("；").filter(String::isNotBlank).joinToString("；") { locus ->
                        val separator = locus.indexOf(':')
                        if (separator < 0) locus else {
                            val rawGene = locus.substring(0, separator).trim()
                            (geneMapping[rawGene] ?: rawGene) + locus.substring(separator)
                        }
                    }
                    val nextStatus = if (row.isCull && markCullAsDead) MouseStatus.EUTHANIZED else mouse.status
                    colonyDao.upsertMouse(MouseEntity.fromDomain(
                        mouse.copy(
                            genotype = mappedGenotype.ifBlank { mouse.genotype },
                            status = nextStatus,
                            notes = if (row.isCull && markCullAsDead)
                                listOf(mouse.notes, "基因鉴定表标记处死/条带弱").filter(String::isNotBlank).joinToString("；")
                            else mouse.notes,
                            updatedAt = nowIso()
                        )
                    ))
                    updatedIds += mouse.id
                    if (row.isCull && markCullAsDead) cullCount++
                }
            }
        }
        GenotypeSheetImportResult(
            updatedCount = updatedIds.size, cullCount = cullCount,
            ambiguousToeIds = ambiguous.distinct(), unmatchedToeIds = unmatched.distinct()
        )
    }

    suspend fun createCageChangeSheet(
        room: String, rackCode: String, dateStart: String, dateEnd: String,
        operator: String, reviewer: String, litterStart: String, prefillOperations: Boolean
    ): CageChangeSheet = database.withTransaction {
        val cages = colonyDao.getCages().map { it.toDomain() }.filter { cage ->
            cage.zone.equals(room, true) && (rackCode == "ALL" ||
                resolveCagePlacement(cage).rackNo.equals(rackCode, true) || cage.rackCode.equals(rackCode, true))
        }
        val mice = colonyDao.getMice().map { it.toDomain() }
        val litters = colonyDao.getLitters().map { it.toDomain() }
        val records = cages.sortedWith { a, b -> naturalCompare(a.id, b.id) }.map { cage ->
            val active = mice.filter { it.cageId.equals(cage.id, true) && isMouseAlive(it.status) }
            val unweaned = litters.filter { it.cageId.equals(cage.id, true) && !it.archived }
            val due = unweaned.filter { litter ->
                runCatching {
                    java.time.temporal.ChronoUnit.DAYS.between(
                        java.time.LocalDate.parse(litter.birthDate), java.time.LocalDate.now()
                    ) >= 18L
                }.getOrDefault(false)
            }
            CageChangeRecord(
                cageId = cage.id,
                refNumberedCount = active.count { it.toeId.isNotBlank() },
                refUnnumberedCount = active.count { it.toeId.isBlank() } +
                    unweaned.sumOf { (it.getCount() - it.weanedCount).coerceAtLeast(0) },
                plannedHint = if (due.isNotEmpty()) "待离乳：" + due.joinToString("、") { it.id } else "",
                operation = if (prefillOperations) "常规换笼" else "",
                confirm = CAGE_CHANGE_CONFIRM_PENDING
            )
        }
        val start = normalizeDateInput(dateStart) ?: dateStart
        val parsedDate = runCatching { java.time.LocalDate.parse(start) }.getOrNull()
        val week = parsedDate?.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear()) ?: 0
        val sheet = CageChangeSheet(
            rackCode = rackCode, room = room, groupLabel = "", weekNo = week,
            year = parsedDate?.year ?: java.time.LocalDate.now().year,
            dateStart = start, dateEnd = normalizeDateInput(dateEnd) ?: dateEnd,
            weekday = parsedDate?.dayOfWeek?.name.orEmpty(), litterStart = litterStart,
            operator = operator, reviewer = reviewer, recordsJson = encodeCageChangeRecords(records),
            status = "草稿", records = records
        )
        colonyDao.upsertCageChangeSheet(CageChangeSheetEntity.fromDomain(sheet))
        sheet
    }

    suspend fun saveCageChangeSheetDraft(sheet: CageChangeSheet): CageChangeSheet {
        require(sheet.records.map { it.cageId }.distinct().size == sheet.records.size) { "周单中笼号重复" }
        val saved = sheet.copy(updatedAt = nowIso(), recordsJson = encodeCageChangeRecords(sheet.records))
        colonyDao.upsertCageChangeSheet(CageChangeSheetEntity.fromDomain(saved))
        return saved
    }

    suspend fun confirmCageChangeSheet(sheet: CageChangeSheet): Pair<CageChangeSheet, String> =
        database.withTransaction {
            require(sheet.status != "confirmed") { "该周单已入库，不能重复确认" }
            val allMice = colonyDao.getMice().map { it.toDomain() }
            val allLitters = colonyDao.getLitters().map { it.toDomain() }
            var deathCount = 0
            var newLitterCount = 0
            sheet.records.forEach { record ->
                val deathRefs = record.deathMouseIds.split(Regex("[\\s,，、;；]+")).filter(String::isNotBlank)
                deathRefs.forEach { ref ->
                    val matches = allMice.filter { it.id.equals(ref, true) || toeMatches(it.toeId, ref) }
                    require(matches.size == 1) {
                        if (matches.isEmpty()) "死亡编号未匹配到小鼠：$ref" else "死亡编号存在重号，不能自动入库：$ref"
                    }
                    val mouse = matches.single()
                    colonyDao.upsertMouse(MouseEntity.fromDomain(mouse.copy(status = MouseStatus.DEAD, updatedAt = nowIso())))
                    deathCount++
                }
                val newIds = record.newLitters.split(Regex("[\\s,，、;；]+")).filter(String::isNotBlank)
                newIds.forEach { rawId ->
                    val id = normalizeLitterId(rawId)
                    require(allLitters.none { it.id.equals(id, true) }) { "新窝号已存在：$id" }
                    val count = record.birthCount.toIntOrNull() ?: 0
                    require(count > 0) { "新窝 $id 的出生只数必须大于 0" }
                    val date = normalizeDateInput(record.birthDate).orEmpty().ifBlank { sheet.dateStart }
                    colonyDao.upsertLitter(LitterEntity.fromDomain(Litter(
                        id = id, cageId = record.cageId, birthCount = count, birthDate = date
                    )))
                    newLitterCount++
                }
            }
            val confirmedRecords = sheet.records.map { record ->
                if (record.confirm == CAGE_CHANGE_CONFIRM_PENDING) record.copy(confirm = CAGE_CHANGE_CONFIRM_COMPLETE) else record
            }
            val saved = sheet.copy(
                status = "confirmed", updatedAt = nowIso(),
                records = confirmedRecords, recordsJson = encodeCageChangeRecords(confirmedRecords)
            )
            colonyDao.upsertCageChangeSheet(CageChangeSheetEntity.fromDomain(saved))
            saved to "已入库：死亡处理 $deathCount 只，新建窝记录 $newLitterCount 个"
        }

    suspend fun deleteCageChangeSheet(id: String) = colonyDao.deleteCageChangeSheet(id)

    suspend fun batchImportMice(rows: List<ImportRowLike>, autoPrefix: Boolean = false, overwrite: Boolean = false): BatchImportSummary =
        database.withTransaction {
            val existing = colonyDao.getMice().map { it.toDomain() }
            val existingById = existing.associateBy { normalizeInternalMouseId(it.id) }
            var imported = 0
            var updated = 0
            var skipped = 0
            val errors = mutableListOf<String>()
            rows.forEach { row ->
                try {
                    val id = normalizeInternalMouseId(row.mouseId)
                    val targetToe = if (autoPrefix && row.toeId.isNotBlank() && row.cageId.isNotBlank())
                        row.cageId.trim() + "-" + row.toeId.trim() else row.toeId.trim()
                    val current = id.takeIf(String::isNotBlank)?.let(existingById::get)
                    if (current != null && !overwrite) {
                        skipped++
                    } else if (current != null) {
                        colonyDao.upsertMouse(MouseEntity.fromDomain(current.copy(
                            toeId = targetToe, gender = MouseGender.from(row.gender),
                            genotype = row.genotype.ifBlank { current.genotype },
                            cageId = row.cageId.ifBlank { current.cageId },
                            strain = row.strain.ifBlank { current.strain },
                            birthDate = row.birthDate.ifBlank { current.birthDate },
                            litterId = row.litterId.ifBlank { current.litterId },
                            status = MouseStatus.from(row.status), notes = row.notes.ifBlank { current.notes },
                            updatedAt = nowIso()
                        )))
                        updated++
                    } else {
                        val mouse = Mouse(
                            id = UUID.randomUUID().toString(), toeId = targetToe,
                            gender = MouseGender.from(row.gender), genotype = row.genotype.ifBlank { "待鉴定" },
                            cageId = row.cageId.ifBlank { "待分笼" }, strain = row.strain,
                            birthDate = normalizeDateInput(row.birthDate) ?: row.birthDate,
                            litterId = row.litterId, status = MouseStatus.from(row.status),
                            origin = MouseOrigin.IMPORTED.name, notes = row.notes
                        )
                        colonyDao.upsertMouse(MouseEntity.fromDomain(mouse))
                        imported++
                    }
                } catch (e: Exception) {
                    skipped++
                    errors += "第 ${row.rowNumber} 行：${e.localizedMessage ?: "导入失败"}"
                }
            }
            BatchImportSummary(importedCount = imported, updatedCount = updated, skippedCount = skipped, errors = errors)
        }

    suspend fun executeConfirmation(conf: PendingConfirmation): ExecutionResult {
        require(conf.actions.isNotEmpty()) { "没有待执行的操作" }
        var succeeded = 0
        var failed = 0
        val details = mutableListOf<String>()
        conf.actions.forEach { action ->
            try {
                val payload = JSONObject(action.payloadJson)
                when (action.type) {
                    ActionType.CREATE_MOUSE -> {
                        val mouse = Mouse(
                            id = UUID.randomUUID().toString(), toeId = payload.optString("toeId"),
                            gender = MouseGender.from(payload.optString("gender")),
                            strain = payload.optString("strain"), genotype = payload.optString("genotype", "待鉴定"),
                            cageId = payload.optString("cageId", "待分笼"),
                            birthDate = payload.optString("birthDate"), litterId = payload.optString("litterId"),
                            notes = payload.optString("notes"), origin = payload.optString("origin", MouseOrigin.BORN_HERE.name)
                        )
                        saveMouse(mouse, isNew = true)
                    }
                    ActionType.ADD_LITTER -> {
                        val id = normalizeLitterId(payload.optString("litterId"))
                        val count = payload.optInt("count", payload.optInt("newCount", 0))
                        require(id.isNotBlank() && count > 0) { "新窝号和出生只数必须填写" }
                        upsertLitter(Litter(id, payload.optString("cageId"), count,
                            normalizeDateInput(payload.optString("birthDate")).orEmpty()))
                    }
                    ActionType.UPDATE_LITTER -> adjustLitterCounts(
                        normalizeLitterId(payload.optString("litterId")),
                        payload.optInt("newCount", payload.optInt("count", -1)).takeIf { it >= 0 }
                    )
                    ActionType.BATCH_CAGE_ENTRY -> {
                        val cage = payload.optString("cageId", "待分笼")
                        val toeIds = payload.optJSONArray("toeIds")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }
                            ?: List(payload.optInt("count", 1).coerceAtLeast(1)) { "" }
                        toeIds.forEach { toe ->
                            saveMouse(Mouse(
                                id = UUID.randomUUID().toString(), toeId = toe, gender = MouseGender.from(payload.optString("gender")),
                                strain = payload.optString("strain"), genotype = payload.optString("genotype", "待鉴定"),
                                cageId = cage, birthDate = payload.optString("birthDate"), litterId = payload.optString("litterId"),
                                origin = MouseOrigin.BORN_HERE.name
                            ), isNew = true)
                        }
                    }
                    ActionType.TRANSFER_CAGE -> {
                        val target = payload.optString("targetCage")
                        val source = payload.optString("sourceCage")
                        if (source.isNotBlank()) {
                            val ids = colonyDao.getMice().filter { it.cageId.equals(source, true) }.map { it.id }
                            batchUpdateMice(ids, targetCage = target)
                        } else {
                            val ids = resolveActionMouseIds(payload.optJSONArray("mouseIds"))
                            batchUpdateMice(ids, targetCage = target)
                        }
                    }
                    ActionType.MARK_DEATH -> {
                        val refs = payload.optJSONArray("mouseIds")
                        if (refs != null) markMiceDead(resolveActionMouseIds(refs), "已死亡", "AI 确认死亡登记")
                        else {
                            val cage = payload.optString("cageId")
                            val ids = colonyDao.getMice().filter { it.cageId.equals(cage, true) }.map { it.id }
                            markMiceDead(ids, "已死亡", "整笼死亡登记")
                        }
                    }
                    ActionType.UNMARK_DEATH -> restoreMiceAlive(resolveActionMouseIds(payload.optJSONArray("mouseIds")))
                    ActionType.DELETE_MOUSE -> deleteMicePermanently(resolveActionMouseIds(payload.optJSONArray("mouseIds")))
                    ActionType.DELETE_CAGE -> deleteCage(payload.optString("cageId"))
                    ActionType.UPDATE_MOUSE -> {
                        val refs = payload.optJSONArray("mouseIds")
                        val ids = if (refs != null) resolveActionMouseIds(refs) else resolveActionMouseIds(JSONArray().put(payload.optString("mouseId")))
                        ids.forEach { id -> updateMouseFields(
                            id, toeId = payload.optString("toeId").takeIf(String::isNotBlank),
                            gender = payload.optString("gender").takeIf(String::isNotBlank),
                            strain = payload.optString("strain").takeIf(String::isNotBlank),
                            genotype = payload.optString("genotype").takeIf(String::isNotBlank),
                            cageId = payload.optString("cageId").takeIf(String::isNotBlank),
                            birthDate = payload.optString("birthDate").takeIf(String::isNotBlank),
                            litterId = payload.optString("litterId").takeIf(String::isNotBlank),
                            status = payload.optString("status").takeIf(String::isNotBlank)
                        ) }
                    }
                    ActionType.UPDATE_MOUSE_NOTES -> {
                        val ids = resolveActionMouseIds(payload.optJSONArray("mouseIds"))
                        ids.forEach { id ->
                            val current = colonyDao.getMouse(id)?.toDomain() ?: return@forEach
                            updateMouseFields(id, notes = listOf(current.notes, payload.optString("notes"))
                                .filter(String::isNotBlank).joinToString("；"))
                        }
                    }
                    ActionType.GENOTYPE_ENTRY -> {
                        val id = payload.optString("mouseId")
                        val matches = resolveActionMouseIds(JSONArray().put(id))
                        matches.forEach { updateMouseFields(it, genotype = payload.optString("genotype")) }
                    }
                    ActionType.BATCH_GENOTYPE -> {
                        val items = payload.optJSONArray("items") ?: JSONArray()
                        for (i in 0 until items.length()) {
                            val item = items.optJSONObject(i) ?: continue
                            val ids = resolveActionMouseIds(JSONArray().put(item.optString("mouseId")))
                            ids.forEach { updateMouseFields(it, genotype = item.optString("genotype")) }
                        }
                    }
                    ActionType.START_BREEDING, ActionType.END_BREEDING -> {
                        val ids = resolveActionMouseIds(payload.optJSONArray("mouseIds"))
                        batchUpdateMice(ids, status = if (action.type == ActionType.START_BREEDING) "配繁" else "存活")
                    }
                    ActionType.BATCH_TRANSFER_ZONE -> {
                        val targetZone = payload.optString("targetZone")
                        val cageIds = payload.optJSONArray("cageIds")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }.orEmpty()
                        assignCagesToZone(cageIds, targetZone)
                    }
                    ActionType.TISSUE_SAMPLING -> {
                        val ids = resolveActionMouseIds(payload.optJSONArray("mouseIds"))
                        colonyDao.upsertTissueSampling(TissueSamplingEntity.fromDomain(TissueSampling(
                            mouseIds = ids, tissueSite = payload.optString("tissueSite"),
                            experimentName = payload.optString("experimentName"),
                            samplingDate = payload.optString("samplingDate", todayIso()),
                            operator = payload.optString("operator"), notes = payload.optString("notes")
                        )))
                    }
                    ActionType.REGENOTYPE_SAMPLE -> registerGenotypeSampling(
                        resolveActionMouseIds(payload.optJSONArray("mouseIds")),
                        payload.optString("samplingDate", todayIso()), payload.optString("operator"), payload.optString("notes")
                    )
                    ActionType.REGENOTYPE_RESULT -> {
                        val testId = payload.optString("testId")
                        updateGenotypeTestResult(testId, payload.optString("genotype"), payload.optString("recommendation"))
                    }
                    ActionType.NUMBER_LITTER, ActionType.WEAN_LITTER -> {
                        val litterId = normalizeLitterId(payload.optString("litterId"))
                        val litter = colonyDao.getLitters().firstOrNull { it.id.equals(litterId, true) }?.toDomain()
                            ?: throw NoSuchElementException("找不到窝：$litterId")
                        val customIds = payload.optJSONArray("customIds")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }
                        val count = customIds?.size ?: (payload.optInt("count", 0).takeIf { it > 0 }
                            ?: ((payload.optInt("endNumber") - payload.optInt("startNumber") + 1).coerceAtLeast(0)))
                        require(count > 0) { "未提供有效的编号数量" }
                        val ids = customIds ?: buildNumberedIds(payload.optInt("startNumber").toString(), count)
                        weanLitterDetailed(litter, ids.map { toe ->
                            PupWeanSpec(toe, MouseGender.UNKNOWN, payload.optString("targetCage").ifBlank { litter.cageId })
                        })
                    }
                    ActionType.RENAME_LITTER -> {
                        val oldId = normalizeLitterId(payload.optString("litterId"))
                        val newId = normalizeLitterId(payload.optString("newLitterId"))
                        require(newId.isNotBlank()) { "新窝号不能为空" }
                        val litter = colonyDao.getLitters().firstOrNull { it.id.equals(oldId, true) }?.toDomain()
                            ?: throw NoSuchElementException("找不到窝：$oldId")
                        require(colonyDao.getLitters().none { it.id.equals(newId, true) }) { "新窝号已存在：$newId" }
                        colonyDao.deleteLitter(oldId)
                        colonyDao.upsertLitter(LitterEntity.fromDomain(litter.copy(id = newId)))
                        val mice = colonyDao.getMice().filter { it.litterId.equals(oldId, true) }
                            .map { it.toDomain().copy(litterId = newId) }
                        if (mice.isNotEmpty()) colonyDao.upsertMice(mice.map(MouseEntity::fromDomain))
                    }
                    ActionType.UNMARK_LITTER_DEATH -> {
                        val litterId = normalizeLitterId(payload.optString("litterId"))
                        val litter = colonyDao.getLitters().firstOrNull { it.id.equals(litterId, true) }?.toDomain()
                            ?: throw NoSuchElementException("找不到窝：$litterId")
                        colonyDao.upsertLitter(LitterEntity.fromDomain(litter.copy(deadCount = (litter.deadCount - payload.optInt("count", 1)).coerceAtLeast(0))))
                    }
                    else -> throw IllegalArgumentException("当前版本暂不支持该操作类型：${action.type}")
                }
                succeeded++
                details += "✓ ${action.summary.ifBlank { action.type }}"
            } catch (e: Exception) {
                failed++
                details += "✗ ${action.summary.ifBlank { action.type }}：${e.localizedMessage ?: "执行失败"}"
            }
        }
        return ExecutionResult(succeeded, failed, "成功 $succeeded 项，失败 $failed 项", details)
    }

    private suspend fun resolveActionMouseIds(refs: JSONArray?): List<String> {
        if (refs == null) return emptyList()
        val mice = colonyDao.getMice().map { it.toDomain() }
        return (0 until refs.length()).mapNotNull { index ->
            val ref = refs.optString(index).trim()
            val matches = mice.filter { it.id.equals(ref, true) || toeMatches(it.toeId, ref) }
            when {
                matches.isEmpty() -> throw NoSuchElementException("找不到小鼠：$ref")
                matches.size > 1 -> throw IllegalArgumentException("剪趾编号存在重号，请使用内部ID：$ref")
                else -> matches.single().id
            }
        }.distinct()
    }


    /**
     * Database-level snapshot export includes every user table, including newer
     * genotyping tables and settings, without maintaining a second partial schema.
     */
    suspend fun exportFullBackupJson(): String {
        val sqlDb = database.openHelper.readableDatabase
        val tables = JSONArray()
        val tableCursor = sqlDb.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name"
        )
        val tableNames = mutableListOf<String>()
        tableCursor.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                if (name !in setOf("room_master_table", "android_metadata")) tableNames += name
            }
        }
        tableNames.forEach { table ->
            val rows = JSONArray()
            sqlDb.query("SELECT * FROM `$table`").use { cursor ->
                while (cursor.moveToNext()) {
                    val row = JSONObject()
                    for (index in 0 until cursor.columnCount) {
                        val key = cursor.getColumnName(index)
                        when (cursor.getType(index)) {
                            Cursor.FIELD_TYPE_NULL -> row.put(key, JSONObject.NULL)
                            Cursor.FIELD_TYPE_INTEGER -> row.put(key, cursor.getLong(index))
                            Cursor.FIELD_TYPE_FLOAT -> row.put(key, cursor.getDouble(index))
                            Cursor.FIELD_TYPE_BLOB -> row.put(key, JSONObject().put("__blobBase64",
                                Base64.encodeToString(cursor.getBlob(index), Base64.NO_WRAP)))
                            else -> row.put(key, cursor.getString(index))
                        }
                    }
                    rows.put(row)
                }
            }
            tables.put(JSONObject().put("name", table).put("rows", rows))
        }
        return JSONObject()
            .put("format", "MouseLab-Room-Backup")
            .put("formatVersion", 1)
            .put("exportedAt", nowIso())
            .put("tables", tables)
            .toString(2)
    }

    suspend fun restoreFullBackupJson(json: String): String {
        val root = JSONObject(json)
        require(root.optString("format") == "MouseLab-Room-Backup") { "备份文件格式不受支持" }
        require(root.optInt("formatVersion") == 1) { "备份文件版本不受支持" }
        val backupTables = root.optJSONArray("tables") ?: throw IllegalArgumentException("备份文件缺少数据表")
        val sqlDb = database.openHelper.writableDatabase
        val available = mutableSetOf<String>()
        sqlDb.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
            while (cursor.moveToNext()) available += cursor.getString(0)
        }
        val payload = mutableListOf<Pair<String, JSONArray>>()
        for (index in 0 until backupTables.length()) {
            val table = backupTables.optJSONObject(index) ?: continue
            val name = table.optString("name")
            require(name in available && name !in setOf("room_master_table", "android_metadata")) {
                "备份包含未知数据表：$name"
            }
            payload += name to (table.optJSONArray("rows") ?: JSONArray())
        }
        require(payload.isNotEmpty()) { "备份文件中没有可恢复的数据表" }
        database.clearAllTables()
        sqlDb.beginTransaction()
        try {
            payload.forEach { (tableName, rows) ->
                for (rowIndex in 0 until rows.length()) {
                    val row = rows.optJSONObject(rowIndex) ?: continue
                    val values = ContentValues()
                    val keys = row.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = row.opt(key)
                        when {
                            value == null || value === JSONObject.NULL -> values.putNull(key)
                            value is JSONObject && value.has("__blobBase64") ->
                                values.put(key, Base64.decode(value.optString("__blobBase64"), Base64.DEFAULT))
                            value is Boolean -> values.put(key, if (value) 1 else 0)
                            value is Int -> values.put(key, value)
                            value is Long -> values.put(key, value)
                            value is Number -> values.put(key, value.toDouble())
                            else -> values.put(key, value.toString())
                        }
                    }
                    val inserted = sqlDb.insert(tableName, SQLiteDatabase.CONFLICT_REPLACE, values)
                    check(inserted >= 0) { "恢复数据表 $tableName 第 ${rowIndex + 1} 行失败" }
                }
            }
            sqlDb.setTransactionSuccessful()
        } finally {
            sqlDb.endTransaction()
        }
        ensureSeeded()
        return "已恢复 ${payload.sumOf { it.second.length() }} 条数据库行记录"
    }

    suspend fun clearAllColonyData(resetToSeed: Boolean) {
        database.clearAllTables()
        ensureSeeded()
        if (resetToSeed) {
            val defaultZone = FacilityZone(
                id = "zone-default", name = "104副楼二楼鼠房",
                code = "104", description = "默认鼠房分区", isDefault = true
            )
            upsertZone(defaultZone)
            upsertRack(FacilityRack(
                id = "rack-default-1", code = "1", name = "1号架",
                zone = defaultZone.name, capacity = 0, sortOrder = 0
            ))
        }
    }

    /**
     * Preview or apply a legacy db.json migration. Ambiguous references are
     * reported and deliberately not guessed; duplicate toe IDs are preserved.
     */
    suspend fun migrateLegacyJsonBackup(json: String, applyToDatabase: Boolean): LegacyJsonMigrationReport {
        val root = JSONObject(json)
        val cageRows = root.optJSONArray("cages") ?: JSONArray()
        val mouseRows = root.optJSONArray("mice") ?: JSONArray()
        val testRows = root.optJSONArray("genotypeTests") ?: JSONArray()
        val existing = colonyDao.getMice().map { it.toDomain() }
        val existingIds = existing.map { it.id }.toSet()
        val year = java.time.LocalDate.now().year
        val prefix = "M-$year-"
        val settings = colonyDao.getSettings()?.toDomain() ?: ColonySettings()
        val maxExisting = existing.mapNotNull { it.id.takeIf { id -> id.startsWith(prefix) }
            ?.removePrefix(prefix)?.toLongOrNull() }.maxOrNull() ?: 0L
        var next = maxOf(settings.nextMouseSeq, maxExisting + 1L)
        val idMap = linkedMapOf<String, MutableList<String>>()
        val migrated = mutableListOf<Mouse>()
        val preservedIds = mutableSetOf<String>()
        val toeGroups = linkedMapOf<String, MutableList<String>>()
        for (i in 0 until mouseRows.length()) {
            val row = mouseRows.optJSONObject(i) ?: throw IllegalArgumentException("mice[$i] 不是对象")
            val oldId = row.optString("id").trim()
            val rawToe = row.optString("toeId", oldId).ifBlank { oldId }
            val id = if (isInternalMouseId(oldId)) {
                oldId.also { preservedIds += it }
            } else {
                (prefix + next.toString().padStart(6, '0')).also { next++ }
            }
            idMap.getOrPut(oldId) { mutableListOf() }.add(id)
            val toe = toeKey(rawToe)
            if (toe.isNotBlank()) toeGroups.getOrPut(toe) { mutableListOf() }.add(id)
            migrated += Mouse(
                id = id, toeId = rawToe, gender = MouseGender.from(row.optString("gender")),
                strain = row.optString("strain"), genotype = row.optString("genotype", "待鉴定"),
                cageId = row.optString("cageId", "待分笼"),
                birthDate = row.optString("birthDate"), litterId = row.optString("litterId"),
                status = MouseStatus.from(row.optString("status")), notes = row.optString("notes")
            )
        }
        val duplicates = toeGroups.filterValues { it.size > 1 }.mapValues { it.value.toList() }
        val anomalies = testRows.let { rows ->
            (0 until rows.length()).mapNotNull { i ->
                val row = rows.optJSONObject(i) ?: return@mapNotNull null
                val oldRef = row.optString("mouseId")
                val candidates = idMap[oldRef].orEmpty()
                if (candidates.size > 1) LegacyJsonMigrationAnomaly(row.optString("id"), candidates.toList()) else null
            }
        }
        if (applyToDatabase) {
            database.withTransaction {
                for (i in 0 until cageRows.length()) {
                    val row = cageRows.optJSONObject(i) ?: continue
                    val cageId = row.optString("id").trim()
                    if (cageId.isNotBlank()) colonyDao.upsertCage(CageEntity.fromDomain(Cage(
                        id = cageId, type = row.optString("type", "普通笼"),
                        zone = row.optString("zone", settings.defaultZone),
                        capacity = row.optInt("capacity", 5), rackCode = row.optString("rackCode")
                    )))
                }
                if (migrated.isNotEmpty()) colonyDao.upsertMice(migrated.map(MouseEntity::fromDomain))
                for (i in 0 until testRows.length()) {
                    val row = testRows.optJSONObject(i) ?: continue
                    val candidates = idMap[row.optString("mouseId")].orEmpty()
                    if (candidates.size == 1) colonyDao.upsertGenotypeTest(GenotypeTestEntity.fromDomain(
                        GenotypeTest(id = row.optString("id"), mouseId = candidates.single(),
                            combinedGenotype = row.optString("combinedGenotype"))
                    ))
                }
                colonyDao.saveSettings(SystemSettingsEntity.fromDomain(settings.copy(nextMouseSeq = maxOf(settings.nextMouseSeq, next))))
            }
        }
        return LegacyJsonMigrationReport(
            validationPassed = true, sourceMouseCount = mouseRows.length(),
            migratedMouseCount = migrated.size, preservedInternalIds = preservedIds.size,
            newlyAssignedInternalIds = migrated.size - preservedIds.size,
            duplicateToeIdGroups = duplicates, anomalies = anomalies
        )
    }


}
