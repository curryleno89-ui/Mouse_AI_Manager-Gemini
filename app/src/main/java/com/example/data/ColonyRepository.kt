package com.example.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

class ColonyRepository(
    private val dao: ColonyDao,
    private val genotypingDao: GenotypingDao? = null,
    private val database: MouseLabDatabase? = null,
    private val backupStore: ColonyBackupStore? = null
) {
    private val idMutex = Mutex()
    private val confirmationMutex = Mutex()

    private suspend fun <T> protectedWrite(block: suspend () -> T): T = confirmationMutex.withLock {
        idMutex.withLock {
            val db = requireNotNull(database) { "高风险操作需要事务数据库" }
            val backup = requireNotNull(backupStore) { "高风险操作需要保护快照" }
            db.withTransaction {
                backup.saveProtectionSnapshot()
                block()
            }
        }
    }

    val genotyping: GenotypingRepositorySupport? = genotypingDao?.let {
        GenotypingRepositorySupport(dao, it, database, backupStore)
    }

    private data class CorePartA(
        val zones: List<FacilityZone>,
        val racks: List<FacilityRack>,
        val cages: List<Cage>,
        val mice: List<Mouse>,
        val litters: List<Litter>
    )

    private data class CorePartB(
        val tests: List<GenotypeTest>,
        val samplings: List<TissueSampling>,
        val logs: List<AuditLog>,
        val primers: List<PrimerLocus>,
        val sheets: List<CageChangeSheet>,
        val settings: SystemSettings
    )

    private data class GenoPartA(
        val genes: List<Gene>,
        val versions: List<GeneAssayVersion>,
        val batches: List<GenotypingBatch>,
        val samples: List<GenotypingSample>
    )

    private data class GenoPartB(
        val tasks: List<PCRTask>,
        val gels: List<PCRGelImage>,
        val mappings: List<PCRLaneMapping>,
        val interpretations: List<PCRInterpretation>,
        val confirmations: List<GenotypeConfirmation>
    )

    private val corePartAFlow: Flow<CorePartA> = combine(
        dao.observeZones(),
        dao.observeRacks(),
        dao.observeCages(),
        dao.observeMice(),
        dao.observeLitters()
    ) { zonesEnt, racksEnt, cagesEnt, miceEnt, littersEnt ->
        val zones = zonesEnt.map { it.toDomain() }
        val racks = racksEnt.map { it.toDomain() }
        val cages = cagesEnt.map { it.toDomain() }
        val zoneByCage = cages.associate { it.id.uppercase(Locale.ROOT) to it.zone }
        val resolveZone: (String) -> String = { cageId ->
            zoneByCage[cageId.uppercase(Locale.ROOT)].orEmpty()
        }
        val mice = miceEnt.map { it.toDomain(resolveZone) }
        val weanedByLitter = mice
            .filter { it.litterId.isNotBlank() }
            .groupingBy { normalizeLitterId(it.litterId) }
            .eachCount()
        val litters = littersEnt.map { l ->
            val weaned = weanedByLitter[normalizeLitterId(l.id)] ?: 0
            l.toDomain(resolveZone, weaned)
        }
        CorePartA(zones, racks, cages, mice, litters)
    }

    private val corePartBFlow: Flow<CorePartB> = combine(
        dao.observeGenotypeTests(),
        dao.observeTissueSamplings(),
        dao.observeAuditLogs(),
        dao.observePrimerLoci(),
        combine(dao.observeCageChangeSheets(), dao.observeSettings()) { sheets, settings -> sheets to settings }
    ) { tests, samplings, logs, primers, (sheets, settings) ->
        CorePartB(
            tests = tests.map { it.toDomain() },
            samplings = samplings.map { it.toDomain() },
            logs = logs.map { it.toDomain() },
            primers = primers.map { it.toDomain() },
            sheets = sheets.map { it.toDomain() },
            settings = settings?.toDomain() ?: SystemSettings()
        )
    }

    private val genotypingPartAFlow: Flow<GenoPartA> = genotypingDao?.let { gd ->
        combine(
            gd.observeGenes(),
            gd.observeGeneVersions(),
            gd.observeBatches(),
            gd.observeSamples()
        ) { genes, versions, batches, samples ->
            GenoPartA(
                genes = genes.map { it.toDomain() },
                versions = versions.map { it.toDomain() },
                batches = batches.map { it.toDomain() },
                samples = samples.map { it.toDomain() }
            )
        }
    } ?: flowOf(GenoPartA(emptyList(), emptyList(), emptyList(), emptyList()))

    private val genotypingPartBFlow: Flow<GenoPartB> = genotypingDao?.let { gd ->
        combine(
            gd.observePcrTasks(),
            gd.observeGelImages(),
            gd.observeLaneMappings(),
            gd.observeInterpretations(),
            gd.observeConfirmations()
        ) { tasks, gels, mappings, interps, confs ->
            GenoPartB(
                tasks = tasks.map { it.toDomain() },
                gels = gels.map { it.toDomain() },
                mappings = mappings.map { it.toDomain() },
                interpretations = interps.map { it.toDomain() },
                confirmations = confs.map { it.toDomain() }
            )
        }
    } ?: flowOf(GenoPartB(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))

    val colonyFlow: Flow<ColonySnapshot> = combine(
        corePartAFlow,
        corePartBFlow,
        genotypingPartAFlow,
        genotypingPartBFlow
    ) { a, b, ga, gb ->
        ColonySnapshot(
            zones = a.zones,
            racks = a.racks,
            cages = a.cages,
            mice = a.mice,
            litters = a.litters,
            genotypeTests = b.tests,
            tissueSamplings = b.samplings,
            auditLogs = b.logs,
            primerLoci = b.primers,
            cageChangeSheets = b.sheets,
            settings = b.settings,
            genes = ga.genes,
            geneAssayVersions = ga.versions,
            genotypingBatches = ga.batches,
            genotypingSamples = ga.samples,
            pcrTasks = gb.tasks,
            pcrGelImages = gb.gels,
            pcrLaneMappings = gb.mappings,
            pcrInterpretations = gb.interpretations,
            genotypeConfirmations = gb.confirmations
        )
    }

    val pendingConfirmationFlow: Flow<PendingConfirmation?> =
        dao.observePendingConfirmation().map { it?.toDomain() }

    data class PupWeanSpec(
        val toeId: String,
        val gender: String,
        val targetCage: String,
        val genotype: String = "待鉴定",
        val strain: String = ""
    )

    // ==================== Seeding & ID Allocation ====================

    suspend fun ensureSeeded(demoOnFirstRun: Boolean = true) {
        val db = database
        if (db != null) db.withTransaction { initializeIfNeeded(demoOnFirstRun) }
        else initializeIfNeeded(demoOnFirstRun)
    }

    private suspend fun initializeIfNeeded(demoOnFirstRun: Boolean) {
        // A present settings row also marks an intentionally empty database.
        // Do not silently recreate demo mice after clearing/restoring empty data.
        val hasAny = dao.getZones().isNotEmpty() || dao.getCages().isNotEmpty() || dao.getMice().isNotEmpty()
        if (dao.getSettings() != null) {
            if (hasAny) genotyping?.seedIfEmpty() // existing installations migrated from v3
            return
        }
        if (!hasAny) {
            if (demoOnFirstRun) seedDemo(1L, preserveSeedIds = true)
            else {
                // Production starts with room/rack templates and gene definitions only.
                // Never silently mix demonstration animals or litters into research data.
                dao.upsertZones(SeedData.defaultZones().map { FacilityZoneEntity.fromDomain(it) })
                dao.upsertRacks(SeedData.defaultRacks().map { FacilityRackEntity.fromDomain(it) })
                dao.upsertPrimerLoci(SeedData.defaultPrimerLoci().map { PrimerLocusEntity.fromDomain(it) })
                dao.upsertSettings(SystemSettingsEntity.fromDomain(SystemSettings(nextMouseSeq = 1L)))
                genotyping?.seedIfEmpty()
            }
        } else {
            val maxSeq = dao.getMice().maxOfOrNull { extractInternalMouseSeq(it.id) } ?: 0L
            dao.upsertSettings(SystemSettingsEntity.fromDomain(SystemSettings(nextMouseSeq = maxSeq + 1L)))
            genotyping?.seedIfEmpty()
        }
    }

    private suspend fun seedDemo(startSeq: Long, preserveSeedIds: Boolean) {
        val original = SeedData.defaultMice()
        val idMap = original.mapIndexed { i, mouse ->
            mouse.id to if (preserveSeedIds) mouse.id else formatInternalMouseId(LocalDate.now().year, startSeq + i)
        }.toMap()
        val mice = original.map { it.copy(id = idMap.getValue(it.id)) }
        dao.upsertZones(SeedData.defaultZones().map { FacilityZoneEntity.fromDomain(it) })
        dao.upsertRacks(SeedData.defaultRacks().map { FacilityRackEntity.fromDomain(it) })
        dao.upsertCages(SeedData.defaultCages().map { CageEntity.fromDomain(it) })
        dao.upsertMice(mice.map { MouseEntity.fromDomain(it) })
        dao.upsertLitters(SeedData.defaultLitters().map {
            LitterEntity.fromDomain(it.copy(sireId = idMap[it.sireId] ?: it.sireId, damId = idMap[it.damId] ?: it.damId))
        })
        dao.upsertPrimerLoci(SeedData.defaultPrimerLoci().map { PrimerLocusEntity.fromDomain(it) })
        dao.upsertAuditLogs(SeedData.defaultAuditLogs().map {
            AuditLogEntity.fromDomain(it.copy(targetMice = it.targetMice.map { mid -> idMap[mid] ?: mid }))
        })
        val max = mice.maxOfOrNull { extractInternalMouseSeq(it.id) } ?: 0L
        dao.upsertSettings(SystemSettingsEntity.fromDomain(SystemSettings(nextMouseSeq = maxOf(startSeq, max + 1L))))
        genotyping?.seedIfEmpty()
    }

    suspend fun allocateNextMouseIds(count: Int): List<String> {
        return idMutex.withLock { allocateNextMouseIdsLocked(count) }
    }

    // Caller owns idMutex; confirmation transactions must not reacquire it.
    private suspend fun allocateNextMouseIdsLocked(count: Int): List<String> {
        if (count <= 0) return emptyList()
        val currentSettings = dao.getSettings()?.toDomain() ?: SystemSettings()
        val maxExistingSeq = dao.getMice().maxOfOrNull { extractInternalMouseSeq(it.id) } ?: 0L
        val startSeq = maxOf(currentSettings.nextMouseSeq, maxExistingSeq + 1L)
        val year = LocalDate.now().year
        require(startSeq > 0 && startSeq <= Long.MAX_VALUE - count) { "内部编号超出有效范围" }
        val ids = (0 until count).map { offset -> formatInternalMouseId(year, startSeq + offset) }
        dao.upsertSettings(
            SystemSettingsEntity.fromDomain(
                currentSettings.copy(nextMouseSeq = startSeq + count)
            )
        )
        return ids
    }

    // ==================== Queries ====================

    suspend fun getAssistantCages(): List<Cage> = dao.getCages().map { it.toDomain() }

    suspend fun getMiceSnapshot(): List<Mouse> {
        val zoneByCage = dao.getCages().associate { it.id.uppercase(Locale.ROOT) to it.zone }
        return dao.getMice().map { m -> m.toDomain { zoneByCage[it.uppercase(Locale.ROOT)].orEmpty() } }
    }

    suspend fun searchMice(query: String): List<Mouse> {
        val q = query.trim()
        val all = getMiceSnapshot()
        if (q.isEmpty()) return all
        val normKey = toeKey(q)
        return all.filter { m ->
            m.id.equals(q, ignoreCase = true) ||
                (normKey.isNotEmpty() && toeKey(m.toeId) == normKey) ||
                m.toeId.contains(q, ignoreCase = true) ||
                m.cageId.contains(q, ignoreCase = true) ||
                m.strain.contains(q, ignoreCase = true) ||
                m.genotype.contains(q, ignoreCase = true) ||
                m.litterId.contains(q, ignoreCase = true)
        }
    }

    suspend fun searchMiceByToeId(toeId: String): List<Mouse> {
        val key = toeKey(toeId)
        if (key.isEmpty()) return emptyList()
        return getMiceSnapshot().filter { toeKey(it.toeId) == key }
    }

    suspend fun getLitterStartInfo(): LitterStartInfo {
        val litters = dao.getLitters()
        val maxNum = litters.mapNotNull { normalizeLitterId(it.id).toIntOrNull() }.maxOrNull() ?: 0
        val suggestion = if (maxNum > 0) (maxNum + 1).toString() else "1"
        return LitterStartInfo(
            nextSuggestion = suggestion,
            maxExisting = maxNum,
            activeLittersCount = litters.size
        )
    }

    // ==================== Helpers ====================

    private suspend fun resolveZoneForCage(cageId: String): String {
        val cage = dao.getCageById(cageId)
        if (cage != null && cage.zone.isNotBlank()) return cage.zone
        return dao.getSettings()?.defaultZone ?: "104副楼二楼鼠房"
    }

    private suspend fun existingCageReference(raw: String): Cage? =
        CageIdentity.resolve(dao.getCages().map { it.toDomain() }, raw)

    private suspend fun ensureCageExists(cageId: String, zoneHint: String = ""): Cage? {
        val trimmed = cageId.trim()
        if (trimmed.isEmpty() || trimmed == "待分笼" || trimmed.equals("UNASSIGNED", ignoreCase = true)) return null
        val existing = existingCageReference(trimmed)
        if (existing != null) return existing
        require(!trimmed.startsWith("CAGE-", true)) { "笼位内部编号不存在，请重新选择" }
        val zone = zoneHint.ifBlank { dao.getSettings()?.defaultZone ?: "104副楼二楼鼠房" }
        // Keep compatibility with legacy implicit creation via typed names and old import APIs.
        val newCage = Cage(id = trimmed, type = CageType.NORMAL, zone = zone, capacity = 5,
            rackCode = CageLayoutHelper.resolvePhysicalRack(trimmed, zone))
        // Legacy direct entry can precede application initialization on an empty database.
        // Only initialize known facility templates, never invent an unknown zone or demo mice.
        if (dao.getZones().isEmpty() && SeedData.defaultZones().any { it.name == zone }) {
            dao.upsertZones(SeedData.defaultZones().map { FacilityZoneEntity.fromDomain(it) })
            if (dao.getRacks().isEmpty()) {
                dao.upsertRacks(SeedData.defaultRacks().map { FacilityRackEntity.fromDomain(it) })
            }
        }
        validateCageSlot(newCage)
        dao.upsertCage(CageEntity.fromDomain(newCage))
        return newCage
    }

    private suspend fun requireCageSlotSet(cages: List<Cage>) {
        val all = dao.getCages().map { it.toDomain() }
        val replaced = cages.map { it.id }.toSet()
        val unchanged = all.filterNot { it.id in replaced }
        for (i in cages.indices) {
            val c = cages[i]
            require(unchanged.none { CageIdentity.sameSlot(it, c) } &&
                cages.take(i).none { CageIdentity.sameSlot(it, c) }) { "该分区、笼架已有同名笼位，未修改" }
        }
    }

    private suspend fun validateCageSlot(cage: Cage) {
        require(CageIdentity.display(cage).isNotBlank() && CageIdentity.display(cage) !in listOf("待分笼", "UNASSIGNED") &&
            !CageIdentity.display(cage).startsWith("@") && !CageIdentity.display(cage).startsWith("CAGE-", true)) { "笼号无效" }
        require(dao.getZones().any { it.name == cage.zone }) { "目标分区不存在" }
        requireCageSlotSet(listOf(cage))
    }

    private fun makeAudit(
        eventType: String,
        targetMice: List<String>,
        targetCage: String = "",
        targetLitter: String = "",
        details: String,
        operatorPrompt: String = ""
    ): AuditLog {
        return AuditLog(
            id = "LOG-${UUID.randomUUID().toString().take(8)}",
            timestamp = nowIso(),
            eventType = eventType,
            targetMice = targetMice,
            targetCage = targetCage,
            targetLitter = targetLitter,
            details = details,
            operatorPrompt = operatorPrompt,
            status = "SUCCESS"
        )
    }

    private suspend fun recordAudit(
        eventType: String,
        targetMice: List<String>,
        targetCage: String = "",
        targetLitter: String = "",
        details: String,
        operatorPrompt: String = ""
    ): AuditLog {
        val log = makeAudit(eventType, targetMice, targetCage, targetLitter, details, operatorPrompt)
        dao.upsertAuditLog(AuditLogEntity.fromDomain(log))
        return log
    }

    private suspend fun resolveSingleTargetMouse(
        mouseIdHint: String,
        toeIdHint: String
    ): Mouse? {
        val all = getMiceSnapshot()
        val ref = mouseIdHint.ifBlank { toeIdHint }.trim()
        if (ref.isBlank()) return null
        all.firstOrNull { it.id.equals(ref, ignoreCase = true) }?.let { return it }
        if (isInternalMouseId(ref)) return null
        // A different liveness status does not make a duplicate toeId unique.
        return all.filter { toeMatches(it.toeId, ref) }.singleOrNull()
    }

    private suspend fun resolveActionTargets(p: JSONObject, expectedCage: String = ""): List<Mouse> {
        val array = p.optJSONArray("mouseIds") ?: p.optJSONArray("toeIds")
        val refs = if (array != null && array.length() > 0) {
            (0 until array.length()).map { array.optString(it) }
        } else {
            listOf(p.optString("mouseId").ifBlank { p.optString("toeId", p.optString("id")) })
        }
        val expectedKey = if (expectedCage.isBlank()) "" else existingCageReference(expectedCage)?.id ?: return emptyList()
        val resolved = mutableListOf<Mouse>()
        for (ref in refs) {
            val mouse = resolveSingleTargetMouse(ref, ref) ?: return emptyList()
            if (expectedCage.isNotBlank() && !mouse.cageId.equals(expectedKey, ignoreCase = true)) {
                return emptyList()
            }
            resolved += mouse
        }
        return resolved.distinctBy { it.id }
    }

    // ==================== Mouse CRUD ====================

    suspend fun saveMouse(mouse: Mouse, isNew: Boolean): Mouse =
        if (!isNew) protectedWrite { saveMouseInternal(mouse, false, ::allocateNextMouseIdsLocked) }
        else idMutex.withLock {
            val db = requireNotNull(database) { "建档需要事务数据库" }
            db.withTransaction { saveMouseInternal(mouse, true, ::allocateNextMouseIdsLocked) }
        }

    private suspend fun checkStrainLink(id: String, name: String) {
        if (id.isEmpty()) return
        val rows = Strains.decode(dao.getSettings()?.strainLibraryJson.orEmpty())
        require(rows.any { it.id == id && it.enabled && it.name == name }) {
            "品系已变更或停用，请重新选择"
        }
    }

    private suspend fun saveMouseInternal(mouse: Mouse, isNew: Boolean, allocate: suspend (Int) -> List<String>): Mouse {
        val now = nowIso()
        val id = if (isNew) allocate(1).first() else {
            val existingId = normalizeInternalMouseId(mouse.id)
            require(isInternalMouseId(existingId) && dao.getMouseById(existingId) != null) { "小鼠档案已不存在，不能重新使用内部 ID" }
            existingId
        }
        val previous = if (isNew) null else dao.getMouseById(id)
        if (previous == null || previous.strainId != mouse.strainId || previous.strain != mouse.strain)
            checkStrainLink(mouse.strainId, mouse.strain)
        val rawCage = mouse.cageId.trim().ifBlank { "待分笼" }
        val cage = ensureCageExists(rawCage, mouse.zone)?.id ?: "待分笼"
        val zone = mouse.zone.ifBlank { resolveZoneForCage(cage) }
        val saved = mouse.copy(
            id = id,
            toeId = normalizeToeId(mouse.toeId),
            cageId = cage,
            status = MouseStatus.normalize(mouse.status),
            litterId = normalizeLitterId(mouse.litterId),
            birthDate = normalizeDateInput(mouse.birthDate),
            createdAt = mouse.createdAt.ifBlank { now },
            updatedAt = now,
            zone = zone
        )
        dao.upsertMouse(MouseEntity.fromDomain(saved))
        recordAudit(
            eventType = if (isNew) ActionType.CREATE_MOUSE else ActionType.UPDATE_MOUSE,
            targetMice = listOf(saved.id),
            targetCage = saved.cageId,
            targetLitter = saved.litterId,
            details = "${if (isNew) "新增" else "更新"}小鼠 ${mouseToeDisplay(saved)} (ID: ${saved.id}, 笼号: ${saved.cageId})"
        )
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
        notes: String? = null,
        strainId: String? = null,
        purpose: String? = null,
        lifeStage: String? = null,
        breedingRole: String? = null,
        plannedExperiment: String? = null
    ): Unit = protectedWrite { updateMouseFieldsInternal(mouseId, toeId, gender, strain, genotype, cageId, birthDate, litterId, status, notes, strainId, purpose, lifeStage, breedingRole, plannedExperiment) }

    private suspend fun updateMouseFieldsInternal(
        mouseId: String,
        toeId: String? = null,
        gender: String? = null,
        strain: String? = null,
        genotype: String? = null,
        cageId: String? = null,
        birthDate: String? = null,
        litterId: String? = null,
        status: String? = null,
        notes: String? = null,
        strainId: String? = null,
        purpose: String? = null,
        lifeStage: String? = null,
        breedingRole: String? = null,
        plannedExperiment: String? = null
    ) {
        val existing = dao.getMouseById(mouseId)?.toDomain() ?: error("小鼠档案已不存在")
        val newCage = if (cageId != null) ensureCageExists(cageId)?.id ?: "待分笼" else existing.cageId
        val updated = existing.copy(
            toeId = toeId?.let { normalizeToeId(it) } ?: existing.toeId,
            gender = gender ?: existing.gender,
            purpose = purpose?.trim() ?: existing.purpose,
            lifeStage = lifeStage?.trim() ?: existing.lifeStage,
            breedingRole = breedingRole?.trim() ?: existing.breedingRole,
            plannedExperiment = plannedExperiment?.trim() ?: existing.plannedExperiment,
            strain = strain ?: existing.strain,
            strainId = strainId ?: if (strain == null || strain == existing.strain) existing.strainId else "",
            genotype = genotype ?: existing.genotype,
            cageId = newCage,
            birthDate = birthDate?.let { normalizeDateInput(it) } ?: existing.birthDate,
            litterId = litterId?.let { normalizeLitterId(it) } ?: existing.litterId,
            status = status?.let { MouseStatus.normalize(it) } ?: existing.status,
            notes = notes ?: existing.notes,
            updatedAt = nowIso()
        )
        if (updated.strainId != existing.strainId || updated.strain != existing.strain)
            checkStrainLink(updated.strainId, updated.strain)
        dao.upsertMouse(MouseEntity.fromDomain(updated))
        recordAudit(
            eventType = ActionType.UPDATE_MOUSE,
            targetMice = listOf(updated.id),
            targetCage = updated.cageId,
            targetLitter = updated.litterId,
            details = "更新小鼠档案 ${mouseToeDisplay(updated)} (ID: ${updated.id})"
        )
    }

    suspend fun applyBoardBatch(edit: BoardBatchEdit): Unit = protectedWrite {
        edit.validate()
        val ids = edit.mice.map { it.id }
        // The UI preview is an immutable snapshot. Re-read every record before any change.
        require(edit.mice.all { expected ->
            dao.getMouseById(expected.id)?.toDomain()?.copy(zone = "") == expected.copy(zone = "")
        }) { "预览后小鼠档案已变化，请关闭并重新选择；未执行" }
        val sourceIds = edit.mice.map { it.cageId }.distinct()
        val currentSources = sourceIds.mapNotNull { dao.getCageById(it)?.toDomain() }.toSet()
        require(currentSources == edit.sourceCages.toSet()) { "预览后来源笼位已变化，请重新选择" }
        when (edit.kind) {
            BoardBatchKind.MOVE -> {
                val target = requireNotNull(edit.target)
                require(dao.getCageById(target.id)?.toDomain() == target) { "目标笼位已变化，请重新选择" }
                batchUpdateMiceInternal(ids, targetCage = CageIdentity.explicit(target.id))
            }
            BoardBatchKind.GENDER -> batchUpdateMiceInternal(ids, gender = edit.value)
            BoardBatchKind.STRAIN -> {
                checkStrainLink(edit.strainId, edit.value.trim())
                dao.upsertMice(edit.mice.map { MouseEntity.fromDomain(it.copy(strain = edit.value.trim(), strainId = edit.strainId, updatedAt = nowIso())) })
                recordAudit(ActionType.UPDATE_MOUSE, ids, details = "批量修改品系为 " + edit.value.trim())
            }
            BoardBatchKind.CLASSIFY -> {
                val field = requireNotNull(edit.field)
                val timestamp = nowIso()
                val changes = edit.mice.map { field.assign(it, edit.value).copy(updatedAt = timestamp) }
                dao.upsertMice(changes.map { MouseEntity.fromDomain(it) })
                recordAudit(ActionType.UPDATE_MOUSE, ids, details =
                    "批量修改" + field.title + " → " + edit.value.trim().ifEmpty { "未分类" })
            }
            BoardBatchKind.DEATH -> markMiceDeadInternal(ids, MouseStatus.DEAD, edit.value.trim())
        }
    }

    suspend fun batchUpdateMice(mouseIds: List<String>, targetCage: String? = null, gender: String? = null, genotype: String? = null, litterId: String? = null, status: String? = null): Unit = protectedWrite { batchUpdateMiceInternal(mouseIds, targetCage, gender, genotype, litterId, status) }

    private suspend fun batchUpdateMiceInternal(
        mouseIds: List<String>,
        targetCage: String? = null,
        gender: String? = null,
        genotype: String? = null,
        litterId: String? = null,
        status: String? = null
    ) {
        if (mouseIds.isEmpty()) return
        require(mouseIds.distinct().size == mouseIds.size && mouseIds.all { dao.getMouseById(it) != null }) { "部分小鼠不存在或重复，未执行整批操作" }
        val now = nowIso()
        val normCage = targetCage?.let { ensureCageExists(it)?.id ?: "待分笼" }
        val updated = mouseIds.mapNotNull { id ->
            val m = dao.getMouseById(id)?.toDomain() ?: return@mapNotNull null
            MouseEntity.fromDomain(
                m.copy(
                    cageId = normCage ?: m.cageId,
                    gender = gender ?: m.gender,
                    genotype = genotype ?: m.genotype,
                    litterId = litterId?.let { normalizeLitterId(it) } ?: m.litterId,
                    status = status?.let { MouseStatus.normalize(it) } ?: m.status,
                    updatedAt = now
                )
            )
        }
        if (updated.isNotEmpty()) {
            dao.upsertMice(updated)
            recordAudit(
                eventType = if (normCage != null) ActionType.TRANSFER_CAGE else ActionType.UPDATE_MOUSE,
                targetMice = updated.map { it.id },
                targetCage = normCage.orEmpty(),
                details = "批量更新 ${updated.size} 只小鼠"
            )
        }
    }

    suspend fun markMiceDead(mouseIds: List<String>, status: String, reason: String): Unit = protectedWrite { markMiceDeadInternal(mouseIds, status, reason) }

    private suspend fun markMiceDeadInternal(mouseIds: List<String>, status: String, reason: String) {
        if (mouseIds.isEmpty()) return
        require(mouseIds.distinct().size == mouseIds.size && mouseIds.all { dao.getMouseById(it) != null }) { "部分小鼠不存在或重复，未执行整批操作" }
        val now = nowIso()
        val normStatus = MouseStatus.normalize(status).ifBlank { MouseStatus.DEAD }
        val updated = mouseIds.mapNotNull { id ->
            val m = dao.getMouseById(id)?.toDomain() ?: return@mapNotNull null
            val newNotes = if (reason.isNotBlank()) listOf(m.notes, reason).filter { it.isNotBlank() }.joinToString(" | ") else m.notes
            MouseEntity.fromDomain(m.copy(status = normStatus, notes = newNotes, updatedAt = now))
        }
        if (updated.isNotEmpty()) {
            dao.upsertMice(updated)
            recordAudit(
                eventType = ActionType.MARK_DEATH,
                targetMice = updated.map { it.id },
                details = "标记 ${updated.size} 只小鼠为「$normStatus」${if (reason.isNotBlank()) "（原因：$reason）" else ""}"
            )
        }
    }

    suspend fun restoreMiceAlive(mouseIds: List<String>, targetCage: String? = null): Unit = protectedWrite { restoreMiceAliveInternal(mouseIds, targetCage) }

    private suspend fun restoreMiceAliveInternal(mouseIds: List<String>, targetCage: String? = null) {
        if (mouseIds.isEmpty()) return
        require(mouseIds.distinct().size == mouseIds.size && mouseIds.all { dao.getMouseById(it) != null }) { "部分小鼠不存在或重复，未执行整批操作" }
        val now = nowIso()
        val normCage = targetCage?.takeIf { it.isNotBlank() }?.let { ensureCageExists(it)?.id ?: "待分笼" }.orEmpty()
        val updated = mouseIds.mapNotNull { id ->
            val m = dao.getMouseById(id)?.toDomain() ?: return@mapNotNull null
            MouseEntity.fromDomain(
                m.copy(
                    status = MouseStatus.ALIVE,
                    cageId = if (normCage.isNotEmpty()) normCage else m.cageId,
                    updatedAt = now
                )
            )
        }
        if (updated.isNotEmpty()) {
            dao.upsertMice(updated)
            recordAudit(
                eventType = ActionType.UNMARK_DEATH,
                targetMice = updated.map { it.id },
                targetCage = normCage,
                details = "恢复 ${updated.size} 只小鼠为存活状态"
            )
        }
    }

    suspend fun deleteMicePermanently(mouseIds: List<String>): Unit = protectedWrite { deleteMicePermanentlyInternal(mouseIds) }

    private suspend fun deleteMicePermanentlyInternal(mouseIds: List<String>) {
        if (mouseIds.isEmpty()) return
        require(mouseIds.distinct().size == mouseIds.size && mouseIds.all { dao.getMouseById(it) != null }) { "部分小鼠不存在或重复，未执行整批操作" }
        val ids = mouseIds.toSet()
        val litters = dao.getLitters()
        require(litters.none { it.sireId in ids || it.damId in ids } &&
            dao.getMice().none { it.id in ids && litters.any { l -> normalizeLitterId(l.id) == normalizeLitterId(it.litterId) } }) {
            "小鼠关联出生窝或亲本记录，请保留档案并标记状态，不能永久删除"
        }
        require(dao.getGenotypeTests().none { it.mouseId in ids } &&
            dao.getTissueSamplings().none { it.toDomain().mouseIds.any { id -> id in ids } } &&
            genotypingDao?.let { gd -> gd.getBatches().none { b ->
                gd.getSamplesForBatch(b.id).any { it.mouseId in ids } ||
                gd.getInterpretationsForBatch(b.id).any { it.mouseId in ids } ||
                gd.getConfirmationsForBatch(b.id).any { it.mouseId in ids }
            } } != false) {
            "小鼠关联实验或鉴定记录，请保留档案并标记状态"
        }
        dao.deleteMice(mouseIds)
        recordAudit(
            eventType = ActionType.DELETE_MOUSE,
            targetMice = mouseIds,
            details = "永久删除 ${mouseIds.size} 只小鼠档案"
        )
    }

    // ==================== Settings, Zones, Racks, Cages ====================

    suspend fun saveStrain(previous: Strain?, item: Strain): Unit = protectedWrite {
        val settings = requireNotNull(dao.getSettings())
        val rows = Strains.decode(settings.strainLibraryJson)
        require(rows.singleOrNull { it.id == item.id } == previous) { "品系已变更，请重新打开" }
        val next = if (previous == null) rows + item else rows.map { if (it.id == item.id) item else it }
        dao.upsertSettings(settings.copy(strainLibraryJson = Strains.encode(next)))
        recordAudit("品系维护", emptyList(), details = item.id + " · " + item.name)
    }

    suspend fun updateSettings(transform: (SystemSettings) -> SystemSettings) = idMutex.withLock {
        val current = dao.getSettings()?.toDomain() ?: SystemSettings()
        dao.upsertSettings(SystemSettingsEntity.fromDomain(transform(current)))
    }

    suspend fun updateDefaultSettings(operator: String, zone: String): Boolean {
        val name = operator.trim()
        if (name.isBlank() || dao.getZones().none { it.name == zone }) return false
        updateSettings { it.copy(defaultOperator = name, defaultZone = zone) }
        return true
    }

    suspend fun upsertZone(zone: FacilityZone, previousName: String? = null): Unit = protectedWrite { upsertZoneInternal(zone, previousName) }

    private suspend fun upsertZoneInternal(zone: FacilityZone, previousName: String? = null) {
        val id = zone.id.ifBlank { "zone_${UUID.randomUUID().toString().take(6)}" }
        val saved = zone.copy(id = id)
        require(saved.name.isNotBlank() && dao.getZones().none { it.id != id && it.name == saved.name }) { "分区名称为空或重复" }
        val oldName = dao.getZones().singleOrNull { it.id == id }?.name
        require(previousName == null || oldName == previousName) { "分区已被其他操作修改" }
        dao.upsertZone(FacilityZoneEntity.fromDomain(saved))
        if (!oldName.isNullOrBlank() && oldName != saved.name) {
            val renamedRacks = dao.getRacks().filter { it.zone == oldName }.map { it.copy(zone = saved.name) }
            if (renamedRacks.isNotEmpty()) dao.upsertRacks(renamedRacks)
            val renamedCages = dao.getCages().filter { it.zone == oldName }.map { it.copy(zone = saved.name) }
            if (renamedCages.isNotEmpty()) { requireCageSlotSet(renamedCages.map { it.toDomain() }); dao.upsertCages(renamedCages) }
            dao.getSettings()?.let { if (it.defaultZone == oldName) dao.upsertSettings(it.copy(defaultZone = saved.name)) }
        }
    }

    suspend fun deleteZone(zoneId: String): Unit = protectedWrite { deleteZoneInternal(zoneId) }

    private suspend fun deleteZoneInternal(zoneId: String) {
        val zone = dao.getZones().singleOrNull { it.id == zoneId } ?: error("分区不存在")
        require(dao.getCages().none { it.zone == zone.name } && dao.getRacks().none { it.zone == zone.name }) {
            "分区仍有笼位或笼架，请先迁移或清空关联设施"
        }
        require(dao.getSettings()?.defaultZone != zone.name) { "请先在设置中更换默认分区" }
        dao.deleteZone(zoneId)
        recordAudit("DELETE_ZONE", emptyList(), details = "删除空分区 ${zone.name}")
    }

    suspend fun upsertRack(rack: FacilityRack, previousCode: String? = null): Unit = protectedWrite { upsertRackInternal(rack, previousCode) }

    private suspend fun upsertRackInternal(rack: FacilityRack, previousCode: String? = null) {
        val id = rack.id.ifBlank { "rack_${UUID.randomUUID().toString().take(6)}" }
        val saved = rack.copy(id = id)
        require(saved.code.isNotBlank() && dao.getZones().any { it.name == saved.zone } &&
            dao.getRacks().none { it.id != id && it.zone == saved.zone && it.code == saved.code }) { "笼架分区或代号无效/重复" }
        val oldRack = dao.getRacks().singleOrNull { it.id == id }
        require(previousCode == null || oldRack?.code == previousCode) { "笼架已被其他操作修改" }
        dao.upsertRack(FacilityRackEntity.fromDomain(saved))
        if (oldRack != null && (oldRack.code != saved.code || oldRack.zone != saved.zone)) {
            val renamedCages = dao.getCages()
                .filter { it.zone == oldRack.zone && it.rackCode == oldRack.code }
                .map { it.copy(zone = saved.zone, rackCode = saved.code) }
            if (renamedCages.isNotEmpty()) { requireCageSlotSet(renamedCages.map { it.toDomain() }); dao.upsertCages(renamedCages) }
        }
    }

    suspend fun deleteRack(rackId: String): Unit = protectedWrite { deleteRackInternal(rackId) }

    private suspend fun deleteRackInternal(rackId: String) {
        val rack = dao.getRacks().singleOrNull { it.id == rackId } ?: error("笼架不存在")
        require(dao.getCages().none { it.zone == rack.zone && (it.rackCode == rack.code ||
            (it.rackCode.isBlank() && CageIdentity.rack(it.toDomain()) == rack.code)) }) {
            "笼架仍有笼位，请先移动笼位"
        }
        dao.deleteRack(rackId)
        recordAudit("DELETE_RACK", emptyList(), details = "删除空笼架 ${rack.code}")
    }

    suspend fun createCage(cage: Cage): Cage = protectedWrite {
        val label = CageIdentity.normalizeLabel(CageIdentity.display(cage))
        val zone = cage.zone.ifBlank { dao.getSettings()?.defaultZone ?: "104副楼二楼鼠房" }
        val rackCode = cage.rackCode.ifBlank { CageLayoutHelper.resolvePhysicalRack(label, zone) }
        val saved = cage.copy(id = CageIdentity.newId(), label = label, zone = zone, rackCode = rackCode)
        validateCageSlot(saved)
        dao.upsertCage(CageEntity.fromDomain(saved))
        recordAudit("CREATE_CAGE", emptyList(), targetCage = saved.id, details = "新增笼位 ${CageIdentity.qualified(saved)}")
        saved
    }

    suspend fun upsertCage(cage: Cage, replaceEmpty: Cage? = null): Unit = protectedWrite {
        val zone = cage.zone.ifBlank { dao.getSettings()?.defaultZone ?: "104副楼二楼鼠房" }
        val label = CageIdentity.normalizeLabel(CageIdentity.display(cage))
        val rackCode = cage.rackCode.ifBlank { CageLayoutHelper.resolvePhysicalRack(label, zone) }
        val saved = cage.copy(zone = zone, rackCode = rackCode, label = label)
        if (replaceEmpty != null) {
            require(dao.getCageById(saved.id) != null && replaceEmpty.id != saved.id &&
                dao.getCageById(replaceEmpty.id)?.toDomain() == replaceEmpty &&
                CageIdentity.sameSlot(saved, replaceEmpty)) { "笼位已变化，请重新选择" }
            deleteCageInternal(replaceEmpty.id)
        }
        validateCageSlot(saved)
        dao.upsertCage(CageEntity.fromDomain(saved))
        recordAudit("UPDATE_CAGE", emptyList(), targetCage = saved.id, details = "修改笼位 ${CageIdentity.qualified(saved)}")
    }

    suspend fun deleteCage(cageId: String): Unit = protectedWrite { deleteCageInternal(cageId) }

    private suspend fun deleteCageInternal(cageId: String) {
        require(dao.getCageById(cageId) != null) { "笼位不存在" }
        require(dao.getMice().none { it.cageId.equals(cageId, true) } &&
            dao.getLitters().none { it.cageId.equals(cageId, true) }) { "笼位仍关联小鼠或出生窝，请先移动关联记录" }
        dao.deleteCage(cageId)
        recordAudit(ActionType.DELETE_CAGE, emptyList(), targetCage = cageId, details = "删除笼位 $cageId")
    }

    suspend fun assignCagesToZone(cageIds: List<String>, targetZone: String): Unit = protectedWrite { assignCagesToZoneInternal(cageIds, targetZone) }

    private suspend fun assignCagesToZoneInternal(cageIds: List<String>, targetZone: String) {
        if (cageIds.isEmpty()) return
        require(dao.getZones().any { it.name == targetZone } && cageIds.distinct().size == cageIds.size &&
            cageIds.all { dao.getCageById(it) != null }) { "目标分区不存在或笼位列表无效，未执行" }
        val updated = cageIds.mapNotNull { id ->
            val c = dao.getCageById(id) ?: return@mapNotNull null
            c.copy(zone = targetZone, rackCode = CageLayoutHelper.resolvePhysicalRack(c.label.ifBlank { c.id }, targetZone))
        }
        if (updated.isNotEmpty()) {
            requireCageSlotSet(updated.map { it.toDomain() })
            dao.upsertCages(updated)
            recordAudit(
                ActionType.BATCH_TRANSFER_ZONE,
                emptyList(),
                details = "批量将 ${updated.size} 个笼位移入分区「$targetZone」"
            )
        }
    }

    suspend fun moveCageToRack(cageId: String, zone: String, newRackCode: String): Unit = protectedWrite { moveCageToRackInternal(cageId, zone, newRackCode) }

    private suspend fun moveCageToRackInternal(cageId: String, zone: String, newRackCode: String) {
        val cage = dao.getCageById(cageId) ?: error("笼位不存在")
        require(dao.getZones().any { it.name == zone }) { "目标分区不存在" }
        val saved = cage.copy(zone = zone, rackCode = newRackCode)
        validateCageSlot(saved.toDomain())
        dao.upsertCage(saved)
        recordAudit(ActionType.TRANSFER_CAGE, emptyList(), targetCage = cageId, details = "移动笼位 $cageId 至 $zone / $newRackCode")
    }

    suspend fun swapOrMoveCage(sourceCageId: String, targetCageId: String, zone: String, targetRackCode: String): Unit = protectedWrite { swapOrMoveCageInternal(sourceCageId, targetCageId, zone, targetRackCode) }

    private suspend fun swapOrMoveCageInternal(sourceCageId: String, targetCageId: String, zone: String, targetRackCode: String) {
        val src = dao.getCageById(sourceCageId)?.toDomain() ?: error("源笼不存在")
        require(dao.getZones().any { it.name == zone } && targetCageId.isNotBlank()) { "目标分区或笼位无效" }
        val all = dao.getCages().map { it.toDomain() }
        // Board destinations are explicit occupied IDs or rack-local labels of empty slots.
        val dst = if (targetCageId.startsWith("@")) {
            val picked = CageIdentity.resolve(all, targetCageId) ?: error("目标笼不存在")
            require(picked.zone == zone && CageIdentity.rack(picked).equals(targetRackCode, true)) { "目标笼位已经移动，请重试" }
            picked
        } else {
            val matches = CageIdentity.slotMatches(all, zone, targetRackCode, targetCageId)
            require(matches.size <= 1) { "目标槽位已有多条历史记录，请先核对" }
            matches.singleOrNull()
        }
        require(dst?.id != src.id) { "源笼与目标笼相同" }
        val next = src.copy(zone = zone, rackCode = targetRackCode,
            label = dst?.let(CageIdentity::display) ?: CageIdentity.normalizeLabel(targetCageId))
        val moved = listOfNotNull(next, dst?.copy(zone = src.zone, rackCode = CageIdentity.rack(src), label = CageIdentity.display(src)))
        requireCageSlotSet(moved)
        // No mouse/litter/audit/sample foreign reference changes: the physical cage travels with occupants.
        dao.upsertCages(moved.map(CageEntity::fromDomain))
        recordAudit(ActionType.TRANSFER_CAGE, emptyList(), targetCage = src.id,
            details = "笼位${if (dst != null) "互换" else "移动"}：${CageIdentity.qualified(src)} → ${CageIdentity.qualified(next)}")
    }

    // ==================== Litters & Weaning ====================

    suspend fun createLitter(litter: Litter): Unit = protectedWrite {
        val id = normalizeLitterId(litter.id).ifBlank { getLitterStartInfo().nextSuggestion }
        require(dao.getLitters().none { normalizeLitterId(it.id) == id }) { "窝号已存在，请编辑原窝而不是重复登记" }
        require(litter.birthCount in 1..1000) { "出生总数无效" }
        require(litter.birthDate.isBlank() || EntryInput.date(litter.birthDate) != null) { "出生日期无效" }
        upsertLitterInternal(litter.copy(id = id))
    }

    suspend fun upsertLitter(litter: Litter): Unit = protectedWrite { upsertLitterInternal(litter) }

    private suspend fun upsertLitterInternal(litter: Litter) {
        val normId = normalizeLitterId(litter.id).ifBlank { getLitterStartInfo().nextSuggestion }
        val cage = ensureCageExists(litter.cageId, litter.zone)?.id ?: "待分笼"
        val saved = litter.copy(
            id = normId,
            cageId = cage,
            birthDate = normalizeDateInput(litter.birthDate)
        )
        dao.upsertLitter(LitterEntity.fromDomain(saved))
        recordAudit(ActionType.ADD_LITTER, emptyList(), targetCage = saved.cageId, targetLitter = saved.id, details = "保存窝记录 L${saved.id} (${saved.birthCount}只)")
    }

    suspend fun adjustLitterCounts(litterId: String, newRemaining: Int?, deadDelta: Int): Boolean = protectedWrite { adjustLitterCountsInternal(litterId, newRemaining, deadDelta) }

    private suspend fun adjustLitterCountsInternal(litterId: String, newRemaining: Int?, deadDelta: Int): Boolean {
        val existing = dao.getLitterById(litterId) ?: return false
        val weanedCount = dao.getMice().count { normalizeLitterId(it.litterId) == normalizeLitterId(litterId) }
        val deadLong = existing.deadCount.toLong() + deadDelta
        if (deadLong < 0 || deadLong > Int.MAX_VALUE || (newRemaining != null && newRemaining < 0) ||
            (newRemaining == null && deadLong + weanedCount > existing.birthCount) ||
            (newRemaining != null && newRemaining.toLong() + deadLong + weanedCount > Int.MAX_VALUE)) return false
        val newDead = deadLong.toInt()
        val newBirth = if (newRemaining != null) {
            (newRemaining + weanedCount + newDead).coerceAtLeast(weanedCount + newDead)
        } else {
            existing.birthCount
        }
        dao.upsertLitter(existing.copy(birthCount = newBirth, deadCount = newDead))
        recordAudit(ActionType.UPDATE_LITTER, emptyList(), targetCage = existing.cageId, targetLitter = litterId, details = "调整窝 L$litterId 数量（出生 $newBirth，死亡 $newDead）")
        return true
    }

    suspend fun deleteLitter(litterId: String): Unit = protectedWrite { deleteLitterInternal(litterId) }

    private suspend fun deleteLitterInternal(litterId: String) {
        require(dao.getLitterById(litterId) != null) { "窝不存在" }
        require(dao.getMice().none { normalizeLitterId(it.litterId) == normalizeLitterId(litterId) }) {
            "出生窝仍关联已编号小鼠，不能删除历史窝记录"
        }
        dao.deleteLitter(litterId)
        recordAudit("DELETE_LITTER", emptyList(), targetLitter = litterId, details = "删除窝记录 $litterId")
    }

    suspend fun applyDetails(selected: List<DetailDecision>): List<String> = protectedWrite {
        val id = selected.firstOrNull()?.review?.sheetId ?: error("未选择可提交的窝")
        val sheet = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).single { it.id == id }
        val cages = dao.getCages().map { it.toDomain() }
        val checked = reviewDetails(sheet, selected.map { it.review.group }, cages,
            dao.getLitters().map { it.toDomain() }, dao.getMice().map { it.toDomain() })
        selected.zip(checked).forEach { (decision, now) ->
            require(decision.review == now) { "L${now.row.litterId} 已处理或发生变化，请重新核对" }
            decision.check(cages)
            if (now.group.total > 0) checkStrainLink(now.strainId, now.strain)
        }
        val allocation = transferPlan(selected, dao.getMice().map { it.toDomain() })
        require(allocation.issues.isEmpty()) { "笼位状态已变化，请重新导入核对分笼" }
        selected.flatMap { decision ->
            val review = decision.review
            val group = review.group
            val litter = requireNotNull(review.litter)
            val split = decision.distribution
            val current = requireNotNull(dao.getLitterById(litter.id))
            if (split.correction != 0 || split.deaths != 0) {
                dao.upsertLitter(current.copy(birthCount = current.birthCount + split.correction,
                    deadCount = current.deadCount + split.deaths))
            }
            val pups = review.routes.mapIndexed { i, route ->
                PupWeanSpec(route.number, route.sex, CageIdentity.explicit(requireNotNull(decision.destinations[i]).id), strain = review.strain)
            }
            val created = if (pups.isEmpty()) emptyList() else requireNotNull(
                weanLitterInternal(litter, pups, ActionType.WEAN_LITTER, "", ::allocateNextMouseIdsLocked,
                    strainId = review.strainId)
            ) { "建卡失败，本次已撤销" }.targetMice
            val description = buildString {
                append("逐鼠核对 $id，L${review.row.litterId}，原笼 ${review.row.position}，原出生 ${litter.birthCount}，原死亡 ${litter.deadCount}")
                append("，原待处理 ${group.source.pending}，表填 ${group.reported}，公 ${group.males.size}，母 ${group.females.size}，建卡 ${created.size}")
                append("，${split.summary()}，剩余 ${split.remaining}")
                if (created.isNotEmpty()) append("，分笼 " + created.mapIndexed { i, mouseId ->
                    mouseId + "→" + requireNotNull(decision.destinations[i]).id
                }.joinToString())
                if (split.wholeDeath) append(if (litter.weanedCount == 0) "，确认整窝死亡" else "，确认剩余全部死亡")
                if (split.separateIds) append("，已核实重号为不同个体")
                if (split.explanation.isNotBlank()) append("，核实原因 ${split.explanation}")
                if (group.note.isNotBlank()) append("，现场备注 ${group.note}")
            }
            val receipt = makeAudit(ActionType.UPDATE_LITTER, created, litter.cageId, review.row.litterId,
                description).copy(id = review.receipt)
            dao.upsertAuditLog(AuditLogEntity.fromDomain(receipt))
            created
        }
    }

    suspend fun importWeaningCards(preview: CardImport): List<String> = protectedWrite {
        val sheet = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).single { it.id == preview.sheetId }
        val verified = prepareCards(sheet, preview.cells, dao.getCages().map { it.toDomain() },
            dao.getLitters().map { it.toDomain() }, dao.getMice().map { it.toDomain() })
        require(verified == preview) { "记录已变化，请重新导入核对" }
        verified.rows.flatMap { row ->
            val pups = row.groups.flatMap { group ->
                group.numbers.map { PupWeanSpec(it, group.gender, CageIdentity.explicit(group.cage.id), strain = row.strain) }
            }
            requireNotNull(weanLitterInternal(row.litter, pups, ActionType.WEAN_LITTER, "",
                ::allocateNextMouseIdsLocked, sheet.receiptId(row.index))) { "建卡失败，整表已撤销" }.targetMice
        }
    }

    // A sheet stores the display key. Old backups can retain a prefixed Room primary key.
    private fun Map<String, List<LitterEntity>>.uniqueLitter(key: String): LitterEntity {
        val matches = get(key).orEmpty()
        require(matches.isNotEmpty()) { "窝 L$key 已不存在或已改号，请移除此窝后重新选择" }
        require(matches.size == 1) { "窝 L$key 对应多条记录，请先核对窝号" }
        return matches.single()
    }

    private fun checkSheetRow(row: SheetRow, current: LitterEntity, cages: Map<String, Cage>) {
        val name = "窝 L" + row.litterId
        require(current.cageId == row.cageId) {
            name + " 已从 " + row.position + " 移至 " +
                (cages[current.cageId]?.let(CageIdentity::qualified) ?: current.cageId)
        }
        require(current.birthDate == row.birth) { name + " 出生日期已变化，请核对 " + current.birthDate }
        val cage = cages[row.cageId]
        require(row.zone.isBlank() || row.zone == cage?.zone) { name + " 原分区或笼位已变化，请核对 " + row.zone }
        val position = cage?.let(::sheetPosition) ?: row.cageId
        require(position == row.position) { name + " 原笼位置已从 " + row.position + " 变为 " + position }
    }

    suspend fun saveWeaningSheet(rows: List<SheetRow>): String = protectedWrite {
        require(rows.isNotEmpty()) { "请先选择窝" }
        val cages = dao.getCages().associate { it.id to it.toDomain() }
        val litters = dao.getLitters().groupBy { normalizeLitterId(it.id) }
        val numbered = dao.getMice().groupingBy { normalizeLitterId(it.litterId) }.eachCount()
        val seen = mutableSetOf<String>()
        rows.forEach { row ->
            val id = row.litterId
            require(seen.add(id)) { "窝 L$id 重复，请核对窝号" }
            val current = litters.uniqueLitter(id)
            checkSheetRow(row, current, cages)
            require(current.birthCount - current.deadCount > (numbered[id] ?: 0)) { "窝 L$id 已无待离乳小鼠" }
        }
        val same = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).firstOrNull {
            it.rows == rows && it.receipts.isEmpty()
        }
        if (same != null) return@protectedWrite same.id
        val log = AuditLog(id = "WS-" + UUID.randomUUID(), eventType = SHEET_EVENT, details = encodeSheet(rows))
        dao.upsertAuditLog(AuditLogEntity.fromDomain(log))
        log.id
    }

    suspend fun weanLitterDetailed(
        litter: Litter,
        pups: List<PupWeanSpec>,
        eventType: String = ActionType.WEAN_LITTER,
        operatorPrompt: String = "",
        sheetId: String? = null
    ): AuditLog? = protectedWrite {
        val receipt = sheetId?.let { id ->
            val sheet = weaningSheets(dao.getAuditLogs().map { it.toDomain() }).singleOrNull { it.id == id }
                ?: error("记录表不存在")
            val index = sheet.rows.indexOfFirst { it.litterId == normalizeLitterId(litter.id) }
            require(index >= 0 && index !in sheet.receipts && eventType == ActionType.WEAN_LITTER) { "该窝不在此表或已回填" }
            val row = sheet.rows[index]
            val current = dao.getLitters().groupBy { normalizeLitterId(it.id) }.uniqueLitter(row.litterId)
            checkSheetRow(row, current, dao.getCages().associate { it.id to it.toDomain() })
            sheet.receiptId(index)
        }
        weanLitterInternal(litter, pups, eventType, operatorPrompt, ::allocateNextMouseIdsLocked, receipt)
    }

    private suspend fun weanLitterInternal(
        litter: Litter, pups: List<PupWeanSpec>, eventType: String, operatorPrompt: String,
        allocate: suspend (Int) -> List<String>, receipt: String? = null, strainId: String = ""
    ): AuditLog? {
        val normLitterId = normalizeLitterId(litter.id)
        val matches = dao.getLitters().groupBy { normalizeLitterId(it.id) }
        if (normLitterId !in matches) return null
        val currentLitter = matches.uniqueLitter(normLitterId)
        val existing = dao.getMice().count { normalizeLitterId(it.litterId) == normLitterId }
        if (pups.isEmpty() || pups.size > currentLitter.birthCount - currentLitter.deadCount - existing ||
            pups.any { it.targetCage.isBlank() || it.gender !in listOf(MouseGender.M, MouseGender.F, MouseGender.UNKNOWN) }) return null
        val ids = allocate(pups.size)
        val now = nowIso()
        val created = pups.mapIndexed { idx, spec ->
            val cage = ensureCageExists(spec.targetCage, litter.zone)?.id ?: "待分笼"
            MouseEntity(
                id = ids[idx],
                toeId = normalizeToeId(spec.toeId),
                gender = spec.gender,
                strain = spec.strain,
                strainId = strainId,
                genotype = spec.genotype.ifBlank { "待鉴定" },
                cageId = cage,
                origin = MouseOrigin.BORN_HERE,
                birthDate = currentLitter.birthDate,
                litterId = normLitterId,
                status = MouseStatus.ALIVE,
                notes = "",
                createdAt = now,
                updatedAt = now
            )
        }
        val audit = makeAudit(
            eventType,
            created.map { it.id },
            targetCage = pups.map { it.targetCage }.distinct().singleOrNull() ?: currentLitter.cageId,
            targetLitter = normLitterId,
            details = "窝 L$normLitterId ${if (eventType == ActionType.NUMBER_LITTER) "编号建档" else "离乳编号"} ${created.size} 只幼鼠",
            operatorPrompt = operatorPrompt
        )
        val saved = if (receipt == null) audit else audit.copy(id = receipt)
        return if (dao.commitLitterNumbering(currentLitter.id, created, AuditLogEntity.fromDomain(saved))) saved else null
    }

    // ==================== Legacy Genotype Tests & Primers ====================

    suspend fun registerGenotypeSampling(
        mouseIds: List<String>,
        samplingDate: String,
        operator: String,
        notes: String
    ): Int {
        val normDate = normalizeDateInput(samplingDate).ifBlank { todayIso() }
        val tests = mouseIds.mapNotNull { mid ->
            val m = dao.getMouseById(mid)?.toDomain() ?: return@mapNotNull null
            GenotypeTestEntity.fromDomain(
                GenotypeTest(
                    id = "GT-${UUID.randomUUID().toString().take(8)}",
                    mouseId = m.id,
                    phase = "sampling_registered",
                    samplingDate = normDate,
                    originalGenotype = m.genotype,
                    comparisonStatus = "pending",
                    operator = operator.ifBlank { "实验员" },
                    notes = notes
                )
            )
        }
        if (tests.isNotEmpty()) {
            dao.upsertGenotypeTests(tests)
            recordAudit(ActionType.REGENOTYPE_SAMPLE, tests.map { it.mouseId }, details = "登记 ${tests.size} 只小鼠基因鉴定取样")
        }
        return tests.size
    }

    suspend fun updateGenotypeTestResult(testId: String, genotype: String, recommendation: String) {
        val existing = dao.getGenotypeTests().firstOrNull { it.id == testId }?.toDomain() ?: return
        val mouse = dao.getMouseById(existing.mouseId)?.toDomain()
        val orig = existing.originalGenotype.ifBlank { mouse?.genotype.orEmpty() }
        val hasOrigFormal = orig.isNotBlank() && orig != "待鉴定" && orig != "待测" && orig != "未知"
        val status = when {
            !hasOrigFormal -> "matched"
            orig.equals(genotype, ignoreCase = true) -> "matched"
            else -> "conflict"
        }
        dao.upsertGenotypeTest(
            GenotypeTestEntity.fromDomain(
                existing.copy(
                    combinedGenotype = genotype,
                    phase = "result_entered",
                    testDate = todayIso(),
                    recommendation = recommendation,
                    comparisonStatus = status
                )
            )
        )
        if (mouse != null && status == "matched") {
            dao.upsertMouse(MouseEntity.fromDomain(mouse.copy(genotype = genotype, updatedAt = nowIso())))
        }
    }

    suspend fun resolveGenotypeConflictAcceptNew(test: GenotypeTest, expectedGenotype: String = test.originalGenotype): Boolean {
        val existing = dao.getGenotypeTests().singleOrNull { it.id == test.id } ?: return false
        if (existing.toDomain() != test || existing.comparisonStatus != "conflict" ||
            !isFormalGenotype(existing.combinedGenotype)) return false
        val mouse = dao.getMouseById(existing.mouseId) ?: return false
        if (mouse.genotype != expectedGenotype) return false
        val audit = makeAudit(ActionType.GENOTYPE_ENTRY, listOf(mouse.id),
            details = "人工确认复核冲突：${mouse.genotype} → ${existing.combinedGenotype}")
        return dao.commitManualGenotype(listOf(mouse), listOf(existing),
            listOf(existing.copy(comparisonStatus = "resolved")),
            listOf(mouse.copy(genotype = existing.combinedGenotype, updatedAt = nowIso())),
            AuditLogEntity.fromDomain(audit))
    }

    suspend fun applyGenotypeSheetImport(parsed: GenotypeSheetParseResult, geneMapping: Map<String, String>, markCullAsDead: Boolean): GenotypeSheetApplyResult = protectedWrite { applyGenotypeSheetImportInternal(parsed, geneMapping, markCullAsDead) }

    private suspend fun applyGenotypeSheetImportInternal(
        parsed: GenotypeSheetParseResult,
        geneMapping: Map<String, String>,
        markCullAsDead: Boolean
    ): GenotypeSheetApplyResult {
        val allMice = getMiceSnapshot()
        val byToeKey = allMice.filter { it.toeId.isNotBlank() }.groupBy { toeKey(it.toeId) }
        val unmatched = mutableListOf<String>()
        val ambiguous = mutableListOf<String>()
        val toUpdate = mutableListOf<MouseEntity>()
        var updatedCount = 0
        var cullCount = 0
        val now = nowIso()

        for (entry in parsed.mice) {
            val matches = byToeKey[toeKey(entry.toeId)].orEmpty()
            when {
                matches.isEmpty() -> unmatched += entry.toeId
                matches.size > 1 -> ambiguous += entry.toeId
                else -> {
                    val m = matches.first()
                    val mappedUpdates = linkedMapOf<String, String>()
                    parsed.genes.forEach { block ->
                        val call = block.entries[entry.toeId] ?: return@forEach
                        val targetName = geneMapping[block.rawGene]?.ifBlank { block.rawGene } ?: block.rawGene
                        mappedUpdates[targetName] = call
                    }
                    val merged = GenotypeStringMerger.mergeGenotype(m.genotype, mappedUpdates)
                    val newStatus = if (markCullAsDead && entry.isCull) {
                        cullCount++
                        MouseStatus.TO_SACRIFICE
                    } else m.status
                    toUpdate += MouseEntity.fromDomain(m.copy(genotype = merged, status = newStatus, updatedAt = now))
                    updatedCount++
                }
            }
        }
        if (toUpdate.isNotEmpty()) {
            dao.upsertMice(toUpdate)
            recordAudit(ActionType.BATCH_GENOTYPE, toUpdate.map { it.id }, details = "导入鉴定结果表：更新 $updatedCount 只，标记淘汰 $cullCount 只")
        }
        return GenotypeSheetApplyResult(updatedCount, cullCount, unmatched, ambiguous)
    }

    suspend fun upsertPrimerLocus(locus: PrimerLocus) {
        val id = locus.id.ifBlank { "locus_${UUID.randomUUID().toString().take(6)}" }
        dao.upsertPrimerLocus(PrimerLocusEntity.fromDomain(locus.copy(id = id)))
    }

    suspend fun deletePrimerLocus(id: String) {
        dao.deletePrimerLocus(id)
    }

    // ==================== Cage Change Sheets ====================

    suspend fun createCageChangeSheet(
        room: String,
        rackCode: String,
        dateStart: String,
        dateEnd: String,
        operator: String,
        reviewer: String,
        litterStart: String,
        prefillOperations: Boolean
    ): CageChangeSheet {
        val cages = dao.getCages().map { it.toDomain() }
            .filter { (room == "ALL" || it.zone == room) && (rackCode == "ALL" || it.rackCode == rackCode || CageIdentity.rack(it) == rackCode) }
            .sortedWith { a, b -> naturalCompare(a.id, b.id) }
        val mice = getMiceSnapshot().filter { isMouseAlive(it.status) }
        val litters = dao.getLitters().map { it.toDomain() }
        val records = cages.map { cage ->
            val cageMice = mice.filter { it.cageId.equals(cage.id, ignoreCase = true) }
            val cageLitters = litters.filter { it.cageId.equals(cage.id, ignoreCase = true) && it.count > 0 }
            val weaningDue = cageLitters.any { (ageInDays(it.birthDate) ?: 0) >= 21 }
            CageChangeRecord(
                cageId = cage.id,
                cageLabelSnapshot = if (room == "ALL") "${cage.zone} / ${CageIdentity.display(cage)}" else CageIdentity.display(cage),
                rackCode = cage.rackCode.ifBlank { CageIdentity.rack(cage) },
                existingSummary = "${cageMice.size}只成鼠" + if (cageLitters.isNotEmpty()) " · ${cageLitters.sumOf { it.count }}只幼鼠" else "",
                operation = if (prefillOperations) "常规换笼" else "无需换笼",
                hasWeaningDue = weaningDue,
                weaningHint = if (weaningDue) "有满21天待离乳幼鼠" else "",
                refNumberedCount = cageMice.size,
                refUnnumberedCount = cageLitters.sumOf { it.count }
            )
        }
        val now = nowIso()
        val sheet = CageChangeSheet(
            id = "CCS-${UUID.randomUUID().toString().take(8)}",
            rackCode = rackCode,
            room = room,
            dateStart = dateStart.ifBlank { todayIso() },
            dateEnd = dateEnd.ifBlank { todayIso() },
            litterStart = litterStart,
            operator = operator.ifBlank { "实验员" },
            reviewer = reviewer,
            records = records,
            status = "draft",
            createdAt = now,
            updatedAt = now
        )
        dao.upsertCageChangeSheet(CageChangeSheetEntity.fromDomain(sheet))
        return sheet
    }

    suspend fun saveCageChangeSheetDraft(sheet: CageChangeSheet): CageChangeSheet = protectedWrite {
        require(dao.getCageChangeSheets().none { it.id == sheet.id && it.status == "confirmed" }) { "已归档周单不能覆盖草稿" }
        val updated = sheet.copy(updatedAt = nowIso())
        dao.upsertCageChangeSheet(CageChangeSheetEntity.fromDomain(updated))
        updated
    }

    suspend fun confirmCageChangeSheet(sheet: CageChangeSheet): Pair<CageChangeSheet, String> = protectedWrite { confirmCageChangeSheetInternal(sheet) }

    private suspend fun confirmCageChangeSheetInternal(sheet: CageChangeSheet): Pair<CageChangeSheet, String> {
        require(sheet.id.isNotBlank() && sheet.records.isNotEmpty()) { "换笼周单无有效记录" }
        val existing = dao.getCageChangeSheets().singleOrNull { it.id == sheet.id }
        require(existing?.status != "confirmed") { "该周单已归档，不能重复确认" }
        val confirmed = sheet.copy(status = "confirmed", updatedAt = nowIso())
        dao.upsertCageChangeSheet(CageChangeSheetEntity.fromDomain(confirmed))
        val msg = "已归档换笼周单（${confirmed.records.size} 笼）"
        recordAudit("CONFIRM_CAGE_CHANGE_SHEET", emptyList(), details = msg)
        return confirmed to msg
    }

    suspend fun deleteCageChangeSheet(id: String): Unit = protectedWrite { deleteCageChangeSheetInternal(id) }

    private suspend fun deleteCageChangeSheetInternal(id: String) {
        require(dao.getCageChangeSheets().any { it.id == id }) { "换笼周单不存在" }
        dao.deleteCageChangeSheet(id)
        recordAudit("DELETE_CAGE_CHANGE_SHEET", emptyList(), details = "删除换笼周单 $id")
    }

    // ==================== AI Pending Confirmations ====================

    suspend fun savePendingConfirmation(pending: PendingConfirmation): Unit = confirmationMutex.withLock {
        if (dao.getPendingConfirmationById(pending.id) == null) {
            dao.upsertPendingConfirmation(PendingConfirmationEntity.fromDomain(pending))
        }
    }

    suspend fun updatePendingConfirmation(pending: PendingConfirmation): Unit = confirmationMutex.withLock {
        if (dao.getPendingConfirmationById(pending.id)?.status == "pending" && pending.status == "pending") {
            dao.upsertPendingConfirmation(PendingConfirmationEntity.fromDomain(pending))
        }
    }

    suspend fun rejectPendingConfirmation(id: String): Boolean = confirmationMutex.withLock {
        if (dao.getPendingConfirmationById(id)?.status != "pending") return@withLock false
        dao.updatePendingStatus(id, "rejected")
        true
    }

    private class ConfirmationRejected(message: String) : IllegalStateException(message)

    // Lock order matches restore and clear. The SQL transaction includes status,
    // every action, audit entries and counter updates; cancellation rolls back.
    suspend fun executeConfirmation(conf: PendingConfirmation): ExecutionResult = confirmationMutex.withLock {
        idMutex.withLock {
            val db = requireNotNull(database) { "确认单需要事务数据库" }
            try {
                db.withTransaction { executeConfirmationLocked(conf) }
            } catch (e: ConfirmationRejected) {
                ExecutionResult(summary = "整张确认单未执行，全部操作已回滚：${e.message}")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                throw IllegalStateException("确认单执行失败，请核对错误信息；数据库事务已回滚（历史已处理单不会重放）。", e)
            }
        }
    }

    private suspend fun executeConfirmationLocked(conf: PendingConfirmation): ExecutionResult {
        if (conf.hasClarificationNeeded || conf.actions.any { it.needsClarification }) {
            return ExecutionResult(
                summary = "存在待澄清的重号或歧义指令，未执行写入操作",
                logs = emptyList()
            )
        }
        if (conf.id.isBlank() || conf.actions.isEmpty()) {
            return ExecutionResult(summary = "确认单为空，未执行任何操作")
        }
        val stored = dao.getPendingConfirmationById(conf.id)
        if (conf.status != "pending" || (stored != null && stored.status != "pending")) {
            return ExecutionResult(summary = "该确认单已处理或已取消，未重复执行")
        }
        if (stored != null && (stored.hasClarificationNeeded || stored.toDomain().actions != conf.actions)) {
            return ExecutionResult(summary = "确认单内容已更新或仍待澄清，请重新打开确认单，未执行")
        }

        // Do not silently execute only the supported portion of a mixed command.
        val supported = setOf(
            ActionType.CREATE_MOUSE, ActionType.BATCH_CAGE_ENTRY,
            ActionType.UPDATE_MOUSE, ActionType.UPDATE_MOUSE_NOTES,
            ActionType.DELETE_MOUSE, ActionType.TRANSFER_CAGE,
            ActionType.MARK_DEATH, ActionType.UNMARK_DEATH, ActionType.ADD_LITTER,
            ActionType.UPDATE_LITTER, ActionType.UNMARK_LITTER_DEATH, ActionType.RENAME_LITTER,
            ActionType.NUMBER_LITTER, ActionType.WEAN_LITTER, ActionType.GENOTYPE_ENTRY,
            ActionType.TISSUE_SAMPLING, ActionType.DELETE_CAGE, ActionType.BATCH_TRANSFER_ZONE,
            ActionType.BATCH_GENOTYPE, ActionType.REGENOTYPE_SAMPLE, ActionType.REGENOTYPE_RESULT,
            ActionType.START_BREEDING, ActionType.END_BREEDING
        )
        val unsupported = conf.actions.filter { it.type !in supported }
        if (unsupported.isNotEmpty()) {
            return ExecutionResult(
                summary = "包含尚未支持的操作（${unsupported.joinToString("、") { it.type }}），整张确认单未执行，请使用对应管理页面"
            )
        }
        if (conf.actions.any { runCatching { JSONObject(it.payloadJson) }.isFailure }) {
            return ExecutionResult(summary = "确认单含无效操作数据，未执行")
        }
        for (action in conf.actions) {
            val p = action.payloadObj()
            if (action.missingFields.isNotEmpty() || p.has("ambiguousCandidates"))
                return ExecutionResult(summary = "仍有待澄清信息，未执行")
            val locations = p.optJSONObject("_locations")
            locations?.keys()?.forEach { field ->
                val cage = dao.getCageById(p.optString(field).removePrefix("@"))?.toDomain()
                if (cage == null || CageIdentity.qualified(cage) != locations.optString(field))
                    return ExecutionResult(summary = "笼位已变化，请重新解析，未执行")
            }
            val targets = p.optJSONObject("_targets")
            targets?.keys()?.forEach { id ->
                val m = dao.getMouseById(id)
                if (m == null || JSONArray(listOf(m.toeId, m.cageId, m.status, m.updatedAt)).toString() != targets.optJSONArray(id)?.toString())
                    return ExecutionResult(summary = "候选小鼠已变化，请重新解析，未执行")
            }
            if (p.optBoolean("_occupants")) {
                val source = p.optString("sourceCage").removePrefix("@")
                val current = dao.getMice().filter { it.cageId == source && isMouseAlive(it.status) }.map { it.id }.toSet()
                if (current != targets?.keys()?.asSequence()?.toSet())
                    return ExecutionResult(summary = "源笼成员已变化，未执行")
            }
        }
        // Snapshot before any destructive or bulk action. For production the
        // backup service is always supplied by MainActivity; failure blocks execution.
        val protectedActions = setOf(
            ActionType.DELETE_MOUSE, ActionType.DELETE_CAGE, ActionType.BATCH_CAGE_ENTRY,
            ActionType.UPDATE_MOUSE, ActionType.UPDATE_MOUSE_NOTES, ActionType.TRANSFER_CAGE,
            ActionType.MARK_DEATH, ActionType.UNMARK_DEATH, ActionType.ADD_LITTER,
            ActionType.UPDATE_LITTER, ActionType.UNMARK_LITTER_DEATH, ActionType.RENAME_LITTER,
            ActionType.NUMBER_LITTER, ActionType.WEAN_LITTER, ActionType.BATCH_TRANSFER_ZONE,
            ActionType.BATCH_GENOTYPE, ActionType.GENOTYPE_ENTRY, ActionType.REGENOTYPE_RESULT,
            ActionType.START_BREEDING, ActionType.END_BREEDING
        )
        if (conf.actions.any { it.type in protectedActions }) {
            requireNotNull(backupStore) { "高风险确认单需要保护快照" }.saveProtectionSnapshot()
        }
        if (stored == null) {
            dao.upsertPendingConfirmation(PendingConfirmationEntity.fromDomain(conf.copy(status = "executing")))
        } else {
            dao.updatePendingStatus(conf.id, "executing")
        }
        return applyConfirmedActions(conf)
    }

    // Manual text entry is separate from the gel workflow. Non-genotype outcomes
    // are never interpreted as genetic calls or used to change mouse survival status.
    private fun isFormalGenotype(value: String): Boolean {
        val v = value.trim()
        return v.isNotEmpty() && v !in setOf("待鉴定", "待测", "未知", "待复核") &&
            GenotypingStatuses.NON_GENOTYPE_OPTIONS.none { v.contains(it) } &&
            !v.contains("待复核") && !v.contains("待鉴定") && !v.contains("条带模糊") && !v.contains("异常组合")
    }

    private suspend fun applyManualGenotype(action: ProposedAction, p: JSONObject, prompt: String): Pair<AuditLog?, String> {
        val operator = p.optString("operator").ifBlank { dao.getSettings()?.defaultOperator ?: "实验员" }
        val now = nowIso()
        val before = mutableListOf<MouseEntity>()
        val previousTests = mutableListOf<GenotypeTestEntity>()
        val records = mutableListOf<GenotypeTestEntity>()
        val updated = mutableListOf<MouseEntity>()
        var conflicts = 0
        val isSampling = action.type == ActionType.REGENOTYPE_SAMPLE
        val isRetest = action.type == ActionType.REGENOTYPE_RESULT
        val items = if (action.type == ActionType.BATCH_GENOTYPE) {
            val array = p.optJSONArray("items") ?: return null to "缺少基因型结果列表"
            (0 until array.length()).map { array.optJSONObject(it) ?: return null to "基因型结果列表无效" }
        } else if (isSampling) {
            val targets = resolveActionTargets(p)
            if (targets.isEmpty()) return null to "取样目标不存在或编号不唯一"
            targets.map { JSONObject().put("mouseId", it.id) }
        } else listOf(p)
        if (items.isEmpty()) return null to "未填写操作目标"
        val tests = if (isRetest || isSampling) dao.getGenotypeTests() else emptyList()
        for (item in items) {
            val target = resolveSingleTargetMouse(item.optString("mouseId"), item.optString("toeId"))
                ?: return null to "存在无法唯一识别的小鼠，整批未执行"
            val current = dao.getMouseById(target.id) ?: return null to "小鼠已不存在"
            if (before.any { it.id == current.id }) return null to "同一小鼠重复填写，整批未执行"
            before += current
            val genotype = item.optString("genotype").trim()
            val record = when {
                isSampling -> {
                    if (tests.any { it.mouseId == current.id && it.phase == "sampling_registered" }) {
                        return null to "存在尚未录入结果的取样记录，请先处理"
                    }
                    GenotypeTest(id = "GT-${UUID.randomUUID()}", mouseId = current.id,
                        originalGenotype = current.genotype, samplingDate = normalizeDateInput(p.optString("samplingDate")).ifBlank { todayIso() },
                        operator = operator, notes = p.optString("notes"))
                }
                else -> {
                    if (!isFormalGenotype(genotype)) return null to "缺少明确的人工基因型结果；非基因型判读请使用胶图工作台"
                    val conflict = current.genotype.trim() !in setOf("", "待鉴定", "待测", "未知") && !current.genotype.trim().equals(genotype, ignoreCase = true)
                    if (conflict && !isRetest) return null to "已有不同的正式基因型，整批未写入；请登记复核并人工确认冲突"
                    val old = if (isRetest) {
                        val testId = p.optString("testId").trim()
                        tests.filter { it.mouseId == current.id && it.phase == "sampling_registered" &&
                            (testId.isBlank() || it.id == testId) }.singleOrNull()
                            ?: return null to "请指定该小鼠唯一的待测取样记录"
                    } else null
                    if (old != null) previousTests += old
                    if (conflict) conflicts++ else updated += current.copy(genotype = genotype, updatedAt = now)
                    (old?.toDomain() ?: GenotypeTest(id = "GT-${UUID.randomUUID()}", mouseId = current.id,
                        originalGenotype = current.genotype, operator = operator)).copy(
                        combinedGenotype = genotype, phase = "result_entered", testDate = todayIso(),
                        recommendation = item.optString("recommendation", "keep"),
                        comparisonStatus = if (conflict) "conflict" else "matched",
                        notes = old?.notes.orEmpty().ifBlank { p.optString("notes") })
                }
            }
            records += GenotypeTestEntity.fromDomain(record)
        }
        val details = if (isSampling) "已登记 ${records.size} 只小鼠复核取样" else
            "已记录 ${records.size} 份人工结果；更新档案 ${updated.size} 只，冲突待人工处理 $conflicts 只（保留原基因型）"
        val audit = makeAudit(action.type, before.map { it.id }, details = details, operatorPrompt = prompt)
        if (!dao.commitManualGenotype(before, previousTests, records, updated, AuditLogEntity.fromDomain(audit))) {
            return null to "记录已被其他操作修改，请重新核对"
        }
        return audit to details
    }

    private suspend fun applyBreeding(action: ProposedAction, p: JSONObject, prompt: String): Pair<AuditLog?, String> {
        // This command labels existing cage occupants; it never moves animals or
        // assumes intended parents from a partial list of toe numbers.
        if (listOf("mouseIds", "toeIds", "mouseId", "toeId", "sireId", "damId", "sourceCage", "targetCage").any { p.has(it) }) {
            return null to "配繁指令仅支持指定完整现有笼位，个体调笼请先单独确认"
        }
        val cageId = p.optString("cageId").trim()
        val cage = existingCageReference(cageId)
            ?: return null to "指定配繁笼不存在"
        val occupants = dao.getMice().filter { it.cageId.equals(cage.id, ignoreCase = true) }
        val start = action.type == ActionType.START_BREEDING
        val active = occupants.filter { it.status == MouseStatus.ALIVE || it.status == MouseStatus.BREEDING }
        if (start && (cage.type !in listOf(CageType.NORMAL, CageType.BREEDING) ||
            active.any { it.gender !in listOf(MouseGender.M, MouseGender.F) } ||
            active.none { it.gender == MouseGender.M } || active.none { it.gender == MouseGender.F })) {
            return null to "开始配繁需要普通/繁育笼且在养小鼠性别已知、至少一公一母"
        }
        if (!start && cage.type != CageType.BREEDING) return null to "该笼不是繁育笼"
        val newStatus = if (start) MouseStatus.BREEDING else MouseStatus.ALIVE
        val selected = if (start) active else occupants.filter { it.status == MouseStatus.BREEDING }
        val changed = selected.filter { it.status != newStatus }.map { it.copy(status = newStatus, updatedAt = nowIso()) }
        val newType = if (start) CageType.BREEDING else CageType.NORMAL
        if (changed.isEmpty() && cage.type == newType) return null to "当前已是目标配繁状态"
        val details = "${if (start) "开始" else "结束"}笼 ${cage.id} 配繁，更新 ${changed.size} 只小鼠状态；未改变笼位及历史亲本"
        val audit = makeAudit(action.type, changed.map { it.id }, cage.id, details = details, operatorPrompt = prompt)
        if (!dao.commitBreeding(CageEntity.fromDomain(cage), occupants, changed, newType, AuditLogEntity.fromDomain(audit))) return null to "笼位或小鼠状态已变化，请重新核对"
        return audit to details
    }

    private suspend fun applyConfirmedActions(conf: PendingConfirmation): ExecutionResult {
        val logs = mutableListOf<AuditLog>()
        val skipped = mutableListOf<String>()
        var applied = 0
        for (action in conf.actions) {
            val before = applied
            val p = action.payloadObj()
            when (action.type) {
                ActionType.CREATE_MOUSE -> {
                    val cage = p.optString("cageId", "待分笼").ifBlank { "待分笼" }
                    val toe = p.optString("toeId", p.optString("id"))
                    val saved = saveMouseInternal(
                        Mouse(
                            id = "",
                            toeId = toe,
                            gender = p.optString("gender", MouseGender.UNKNOWN),
                            strain = p.optString("strain"),
                            genotype = p.optString("genotype", "待鉴定"),
                            cageId = cage,
                            birthDate = normalizeDateInput(p.optString("birthDate")),
                            litterId = normalizeLitterId(p.optString("litterId")),
                            status = MouseStatus.normalize(p.optString("status", MouseStatus.ALIVE)),
                            notes = p.optString("notes")
                        ),
                        isNew = true, allocate = ::allocateNextMouseIdsLocked
                    )
                    logs += recordAudit(action.type, listOf(saved.id), saved.cageId, saved.litterId, action.summary.ifBlank { "AI 新增小鼠 ${mouseToeDisplay(saved)}" }, conf.originalPrompt)
                    applied++
                }
                ActionType.BATCH_CAGE_ENTRY -> {
                    val cage = p.optString("cageId", "待分笼").ifBlank { "待分笼" }
                    val ids = mutableListOf<String>()
                    val miceArr = p.optJSONArray("mice")
                    val toeIdsArr = p.optJSONArray("toeIds") ?: p.optJSONArray("mouseIds")
                    val listedCount = maxOf(miceArr?.length() ?: 0, toeIdsArr?.length() ?: 0)
                    val requested = p.optInt("count", if (listedCount > 0) listedCount else 1)
                    if (requested !in 1..1000 || (listedCount > 0 && requested != listedCount))
                        throw ConfirmationRejected("批量建档数量无效或与列表不符")
                    val defaultGender = p.optString("gender", MouseGender.UNKNOWN).ifBlank { MouseGender.UNKNOWN }
                    val defaultStrain = p.optString("strain")
                    val defaultGeno = p.optString("genotype", "待鉴定").ifBlank { "待鉴定" }
                    val defaultBirth = normalizeDateInput(p.optString("birthDate"))
                    val defaultLitter = normalizeLitterId(p.optString("litterId"))
                    val defaultNotes = p.optString("notes")
                    when {
                        miceArr != null && miceArr.length() > 0 -> {
                            for (i in 0 until miceArr.length()) {
                                val obj = miceArr.optJSONObject(i) ?: throw ConfirmationRejected("批量建档记录格式无效")
                                val m = saveMouseInternal(
                                    Mouse(
                                        id = "",
                                        toeId = obj.optString("toeId", obj.optString("id")),
                                        gender = obj.optString("gender", defaultGender),
                                        strain = obj.optString("strain", defaultStrain),
                                        genotype = obj.optString("genotype", defaultGeno),
                                        cageId = cage,
                                        birthDate = normalizeDateInput(obj.optString("birthDate", defaultBirth)),
                                        litterId = normalizeLitterId(obj.optString("litterId", defaultLitter)),
                                        notes = obj.optString("notes", defaultNotes)
                                    ),
                                    isNew = true, allocate = ::allocateNextMouseIdsLocked
                                )
                                ids += m.id
                            }
                        }
                        toeIdsArr != null && toeIdsArr.length() > 0 -> {
                            for (i in 0 until toeIdsArr.length()) {
                                val toe = toeIdsArr.optString(i).trim()
                                val m = saveMouseInternal(
                                    Mouse(
                                        id = "",
                                        toeId = toe,
                                        gender = defaultGender,
                                        strain = defaultStrain,
                                        genotype = defaultGeno,
                                        cageId = cage,
                                        birthDate = defaultBirth,
                                        litterId = defaultLitter,
                                        notes = defaultNotes
                                    ),
                                    isNew = true, allocate = ::allocateNextMouseIdsLocked
                                )
                                ids += m.id
                            }
                        }
                        else -> {
                            val count = p.optInt("count", 1)
                            if (count <= 0) throw ConfirmationRejected("批量建档数量必须大于 0")
                            repeat(count) {
                                val m = saveMouseInternal(
                                    Mouse(
                                        id = "",
                                        toeId = "",
                                        gender = defaultGender,
                                        strain = defaultStrain,
                                        genotype = defaultGeno,
                                        cageId = cage,
                                        birthDate = defaultBirth,
                                        litterId = defaultLitter,
                                        notes = defaultNotes
                                    ),
                                    isNew = true, allocate = ::allocateNextMouseIdsLocked
                                )
                                ids += m.id
                            }
                        }
                    }
                    if (ids.isNotEmpty()) {
                        logs += recordAudit(action.type, ids, existingCageReference(cage)?.id ?: "待分笼", details = action.summary.ifBlank { "批量录入 ${ids.size} 只小鼠至 $cage" }, operatorPrompt = conf.originalPrompt)
                        applied++
                    }
                }
                ActionType.UPDATE_MOUSE, ActionType.UPDATE_MOUSE_NOTES -> {
                    val targets = resolveActionTargets(p)
                    val hasUpdates = listOf("newToeId", "gender", "strain", "genotype", "cageId", "birthDate", "litterId", "status", "notes").any { p.has(it) }
                    if (targets.isNotEmpty() && hasUpdates) {
                        for (target in targets) {
                            updateMouseFieldsInternal(
                                mouseId = target.id,
                                toeId = if (p.has("newToeId")) p.optString("newToeId") else null,
                                gender = if (p.has("gender")) p.optString("gender") else null,
                                strain = if (p.has("strain")) p.optString("strain") else null,
                                genotype = if (p.has("genotype")) p.optString("genotype") else null,
                                cageId = if (p.has("cageId")) p.optString("cageId") else null,
                                birthDate = if (p.has("birthDate")) p.optString("birthDate") else null,
                                litterId = if (p.has("litterId")) p.optString("litterId") else null,
                                status = if (p.has("status")) p.optString("status") else null,
                                notes = if (p.has("notes")) p.optString("notes") else null
                            )
                        }
                        logs += recordAudit(action.type, targets.map { it.id }, details = action.summary.ifBlank { "更新 ${targets.size} 只小鼠" }, operatorPrompt = conf.originalPrompt)
                        applied++
                    }
                }
                ActionType.DELETE_MOUSE -> {
                    val targets = resolveActionTargets(p)
                    if (targets.isNotEmpty()) {
                        val ids = targets.map { it.id }
                        deleteMicePermanentlyInternal(ids)
                        logs += recordAudit(action.type, ids, details = action.summary.ifBlank { "删除 ${ids.size} 只小鼠" }, operatorPrompt = conf.originalPrompt)
                        applied++
                    }
                }
                ActionType.TRANSFER_CAGE -> {
                    val targetCage = p.optString("targetCage", p.optString("cageId"))
                    val ids = resolveActionTargets(p, p.optString("sourceCage")).map { it.id }
                    if (ids.isNotEmpty() && targetCage.isNotBlank()) {
                        batchUpdateMiceInternal(ids, targetCage = targetCage)
                        logs += recordAudit(action.type, ids, existingCageReference(targetCage)?.id ?: "待分笼", details = action.summary.ifBlank { "转移 ${ids.size} 只小鼠至 $targetCage" }, operatorPrompt = conf.originalPrompt)
                        applied++
                    }
                }
                ActionType.MARK_DEATH -> {
                    val status = p.optString("status", MouseStatus.DEAD)
                    val reason = p.optString("reason")
                    val ids = resolveActionTargets(p, p.optString("cageId")).map { it.id }
                    if (ids.isNotEmpty()) {
                        markMiceDeadInternal(ids, status, reason)
                        logs += recordAudit(action.type, ids, details = action.summary.ifBlank { "标记 ${ids.size} 只小鼠为 $status" }, operatorPrompt = conf.originalPrompt)
                        applied++
                    }
                }
                ActionType.UNMARK_DEATH -> {
                    val ids = resolveActionTargets(p).map { it.id }
                    if (ids.isNotEmpty()) {
                        restoreMiceAliveInternal(ids, p.optString("targetCage").ifBlank { null })
                        applied++
                    }
                }
                ActionType.ADD_LITTER -> {
                    val lit = Litter(
                        id = normalizeLitterId(p.optString("litterId", p.optString("id"))),
                        cageId = p.optString("cageId"),
                        birthCount = p.optInt("birthCount", p.optInt("count", 1)),
                        birthDate = normalizeDateInput(p.optString("birthDate", todayIso())),
                        sireId = p.optString("sireId"),
                        damId = p.optString("damId"),
                        notes = p.optString("notes")
                    )
                    if (lit.birthCount <= 0 || lit.cageId.isBlank() ||
                        (lit.id.isNotBlank() && dao.getLitterById(lit.id) != null)) {
                        throw ConfirmationRejected("新窝数量、笼号无效或窝号已存在，请使用调整窝记录")
                    }
                    upsertLitterInternal(lit)
                    applied++
                }
                ActionType.UPDATE_LITTER -> {
                    val lid = normalizeLitterId(p.optString("litterId", p.optString("id")))
                    val existing = dao.getLitterById(lid)
                    val quantityKey = listOf("remaining", "newCount", "count").firstOrNull { p.has(it) }
                    val newRem = quantityKey?.let { p.optInt(it, -1) }
                    val deadDelta = p.optInt("deadDelta", 0)
                    val weaned = dao.getMice().count { normalizeLitterId(it.litterId) == lid }
                    if (existing == null || (newRem != null && newRem < 0) ||
                        (newRem == null && deadDelta == 0) ||
                        existing.deadCount.toLong() + deadDelta < 0 ||
                        (newRem == null && existing.deadCount.toLong() + deadDelta + weaned > existing.birthCount)) {
                        throw ConfirmationRejected("窝 $lid 数量无效或不存在")
                    }
                    if (newRem != null && newRem.toLong() + weaned + existing.deadCount + deadDelta > Int.MAX_VALUE) {
                        throw ConfirmationRejected("窝 $lid 数量超出有效范围")
                    }
                    if (!adjustLitterCountsInternal(lid, newRem, deadDelta)) throw ConfirmationRejected("窝数量调整失败")
                    applied++
                }
                ActionType.RENAME_LITTER -> {
                    val oldId = normalizeLitterId(p.optString("litterId"))
                    val newId = normalizeLitterId(p.optString("newLitterId"))
                    val renamed = dao.renameLitterAndMouseLinks(oldId, newId, nowIso())
                    if (renamed == null) {
                        throw ConfirmationRejected("窝号重命名失败：原窝不存在、新窝号无效或已被使用")
                    }
                    logs += recordAudit(action.type, renamed, targetLitter = newId,
                        details = "窝号 L$oldId 重命名为 L$newId，更新 ${renamed.size} 只关联小鼠",
                        operatorPrompt = conf.originalPrompt)
                    applied++
                }
                ActionType.UNMARK_LITTER_DEATH -> {
                    val lid = normalizeLitterId(p.optString("litterId"))
                    val existing = dao.getLitterById(lid)
                    val weaned = dao.getMice().count { normalizeLitterId(it.litterId) == lid }
                    // A full-litter undo is allowed only for a litter with no
                    // remaining unnumbered pups; partial death corrections require an explicit quantity.
                    val count = if (p.has("count")) p.optInt("count", -1) else existing?.deadCount ?: 0
                    if (existing == null || count <= 0 || count > existing.deadCount ||
                        (!p.has("count") && existing.birthCount - weaned - existing.deadCount != 0)) {
                        throw ConfirmationRejected("窝 $lid 无可撤销的整窝死亡记录或需要明确撤销数量")
                    }
                    if (!adjustLitterCountsInternal(lid, null, -count)) throw ConfirmationRejected("窝死亡撤销失败")
                    logs += recordAudit(action.type, emptyList(), existing.cageId, lid, "撤销 $count 只未编号幼鼠死亡记录", conf.originalPrompt)
                    applied++
                }
                ActionType.NUMBER_LITTER, ActionType.WEAN_LITTER -> {
                    val lid = normalizeLitterId(p.optString("litterId"))
                    val entity = dao.getLitterById(lid)
                    val alreadyNumbered = dao.getMice().count { normalizeLitterId(it.litterId) == lid }
                    if (entity == null) {
                        throw ConfirmationRejected("窝 $lid 不存在")
                    }
                    val litter = entity.toDomain(weanedCount = alreadyNumbered).copy(zone = resolveZoneForCage(entity.cageId))
                    val targetCage = p.optString("targetCage").trim()
                    val pups: List<PupWeanSpec>
                    if (action.type == ActionType.NUMBER_LITTER) {
                        val custom = p.optJSONArray("customIds")
                        val start = p.optInt("startNumber", -1)
                        val end = p.optInt("endNumber", -1)
                        val count = if (custom != null) custom.length().toLong() else end.toLong() - start + 1
                        if (count <= 0 || count > litter.count ||
                            (custom == null && (start <= 0 || end < start))) {
                            throw ConfirmationRejected("窝 $lid 编号数量超出当前未编号数量或编号无效")
                        }
                        val toes = if (custom != null) (0 until custom.length()).map { custom.optString(it) }
                            else (start..end).map { it.toString() }
                        if (toes.any { it.isBlank() }) {
                            throw ConfirmationRejected("窝 $lid 存在未填写的剪趾编号")
                        }
                        pups = toes.map { PupWeanSpec(it, MouseGender.UNKNOWN, targetCage.ifBlank { CageIdentity.explicit(litter.cageId) }) }
                    } else {
                        val male = p.optInt("maleCount", 0)
                        val female = p.optInt("femaleCount", 0)
                        val count = male.toLong() + female.toLong()
                        if (male < 0 || female < 0 || count <= 0 || count > litter.count || targetCage.isBlank()) {
                            throw ConfirmationRejected("窝 $lid 离乳数量或目标笼位无效")
                        }
                        pups = List(male) { PupWeanSpec("", MouseGender.M, targetCage) } +
                            List(female) { PupWeanSpec("", MouseGender.F, targetCage) }
                    }
                    val log = weanLitterInternal(litter, pups, action.type, conf.originalPrompt, ::allocateNextMouseIdsLocked)
                    if (log != null) {
                        logs += log
                        applied++
                    }
                }
                ActionType.GENOTYPE_ENTRY, ActionType.BATCH_GENOTYPE,
                ActionType.REGENOTYPE_SAMPLE, ActionType.REGENOTYPE_RESULT,
                ActionType.START_BREEDING, ActionType.END_BREEDING -> {
                    val (log, message) = if (action.type == ActionType.START_BREEDING || action.type == ActionType.END_BREEDING)
                        applyBreeding(action, p, conf.originalPrompt)
                    else applyManualGenotype(action, p, conf.originalPrompt)
                    if (log == null) skipped += message else {
                        logs += log
                        applied++
                    }
                }
                ActionType.TISSUE_SAMPLING -> {
                    val ids = resolveActionTargets(p).map { it.id }
                    val site = p.optString("tissueSite").trim()
                    if (ids.isNotEmpty() && site.isNotBlank() && site !in setOf("未注明", "未知", "待定", "null")) {
                        val sampling = TissueSampling(
                            id = "TS-${UUID.randomUUID()}", mouseIds = ids, tissueSite = site,
                            experimentName = p.optString("experimentName").trim(),
                            samplingDate = normalizeDateInput(p.optString("samplingDate")).ifBlank { todayIso() },
                            operator = p.optString("operator").ifBlank { dao.getSettings()?.defaultOperator ?: "实验员" },
                            notes = p.optString("notes")
                        )
                        dao.upsertTissueSampling(TissueSamplingEntity.fromDomain(sampling))
                        logs += recordAudit(ActionType.TISSUE_SAMPLING, ids, details = "登记 ${ids.size} 只小鼠实验取材：$site（未更改基因型及存活状态）", operatorPrompt = conf.originalPrompt)
                        applied++
                    } else skipped += "实验取材需要明确小鼠与取材部位"
                }
                ActionType.DELETE_CAGE -> {
                    val cageId = p.optString("cageId")
                    val cage = existingCageReference(cageId)
                    if (cage != null && dao.getMice().none { it.cageId.equals(cage.id, ignoreCase = true) } &&
                        dao.getLitters().none { it.cageId.equals(cage.id, ignoreCase = true) }) {
                        deleteCageInternal(cage.id)
                        applied++
                    } else skipped += "笼位不存在或仍有关联小鼠/窝记录"
                }
                ActionType.BATCH_TRANSFER_ZONE -> {
                    val zone = p.optString("targetZone", p.optString("zone"))
                    val arr = p.optJSONArray("cageIds") ?: JSONArray()
                    val cIds = (0 until arr.length()).map { existingCageReference(arr.optString(it))?.id ?: error("目标笼位不存在") }
                    if (dao.getZones().any { it.name == zone } && cIds.isNotEmpty() &&
                        cIds.all { dao.getCageById(it) != null }) {
                        assignCagesToZoneInternal(cIds, zone)
                        applied++
                    }
                }
                else -> error("Unsupported confirmation action: ${action.type}")
            }
            if (applied != before + 1) {
                throw ConfirmationRejected(skipped.lastOrNull() ?: "操作 ${action.summary.ifBlank { action.type }} 的目标或参数无效")
            }
        }
        dao.updatePendingStatus(conf.id, "executed")
        return ExecutionResult(summary = "已执行 $applied 项操作并写入数据库", logs = logs, committed = true)
    }

    // ==================== Import / Export / Legacy Migration ====================

    suspend fun batchImportMice(rows: List<ImportRowLike>, autoPrefixWithCage: Boolean = false, overwrite: Boolean = false): BatchImportSummary = protectedWrite { batchImportMiceInternal(rows, autoPrefixWithCage, overwrite) }

    private suspend fun batchImportMiceInternal(
        rows: List<ImportRowLike>,
        autoPrefixWithCage: Boolean = false,
        overwrite: Boolean = false
    ): BatchImportSummary {
        val current = dao.getMice()
        val validation = ImportValidator.validateImportBatch(rows, current.map { it.id }, current.map { it.toeId }, autoPrefixWithCage, overwrite)
        require(validation.errorCount == 0) { "导入含无效或重复内部 ID，未写入" }
        var imported = 0
        var updated = 0
        var skipped = 0
        val now = nowIso()

        rows.distinctBy { it.strainId to it.strain }.forEach { checkStrainLink(it.strainId, it.strain) }
        for (row in rows) {
            val normId = normalizeInternalMouseId(row.mouseId)
            val existing = if (normId.isNotEmpty() && isInternalMouseId(normId)) {
                dao.getMouseById(normId)?.toDomain()
            } else null

            if (existing != null) {
                if (overwrite) {
                    saveMouseInternal(
                        existing.copy(
                            toeId = row.toeId.ifBlank { existing.toeId },
                            gender = row.gender.ifBlank { existing.gender },
                            purpose = row.purpose.trim().ifEmpty { existing.purpose },
                            lifeStage = row.lifeStage.trim().ifEmpty { existing.lifeStage },
                            breedingRole = row.breedingRole.trim().ifEmpty { existing.breedingRole },
                            plannedExperiment = row.plannedExperiment.trim().ifEmpty { existing.plannedExperiment },
                            strainId = if (row.strain.isBlank()) existing.strainId else row.strainId,
                            strain = row.strain.ifBlank { existing.strain },
                            genotype = row.genotype.ifBlank { existing.genotype },
                            cageId = row.cageId.ifBlank { CageIdentity.explicit(existing.cageId) },
                            origin = row.origin.ifBlank { existing.origin },
                            birthDate = row.birthDate.ifBlank { existing.birthDate },
                            litterId = row.litterId.ifBlank { existing.litterId },
                            status = row.status.ifBlank { existing.status },
                            notes = row.notes.ifBlank { existing.notes },
                            updatedAt = now
                        ),
                        isNew = false, allocate = ::allocateNextMouseIdsLocked
                    )
                    updated++
                } else {
                    skipped++
                }
                continue
            }

            val target = ensureCageExists(row.cageId)
            val effToe = if (autoPrefixWithCage && row.toeId.isNotBlank() && target != null) {
                "${CageIdentity.display(target)}-${row.toeId}"
            } else row.toeId

            val newId = allocateNextMouseIdsLocked(1).first()
            val cage = target?.id ?: "待分笼"
            dao.upsertMouse(
                MouseEntity(
                    id = newId,
                    toeId = normalizeToeId(effToe),
                    gender = row.gender.ifBlank { MouseGender.UNKNOWN },
                    strain = row.strain,
                    strainId = row.strainId,
                    purpose = row.purpose.trim(),
                    lifeStage = row.lifeStage.trim(),
                    breedingRole = row.breedingRole.trim(),
                    plannedExperiment = row.plannedExperiment.trim(),
                    genotype = row.genotype.ifBlank { "待鉴定" },
                    cageId = cage,
                    origin = row.origin.ifBlank { MouseOrigin.BORN_HERE },
                    birthDate = normalizeDateInput(row.birthDate),
                    litterId = normalizeLitterId(row.litterId),
                    status = MouseStatus.normalize(row.status),
                    notes = row.notes,
                    createdAt = now,
                    updatedAt = now
                )
            )
            imported++
        }
        if (imported + updated > 0) recordAudit("BATCH_IMPORT", emptyList(), details = "批量导入：新增 $imported，更新 $updated，跳过 $skipped")
        return BatchImportSummary(imported, updated, skipped)
    }

    suspend fun exportFullBackupZip(file: java.io.File) = requireNotNull(backupStore).exportZip(file)
    suspend fun previewFullBackupFile(file: java.io.File) = requireNotNull(backupStore).previewFile(file)
    suspend fun restoreFullBackupFile(file: java.io.File): String = confirmationMutex.withLock {
        idMutex.withLock { requireNotNull(backupStore).restoreFile(file) }
    }
    suspend fun protectionSnapshotFile(name: String) = requireNotNull(backupStore).protectionSnapshotFile(name)

    suspend fun registerTissueSampling(mouseIds: List<String>, tissueSite: String, experiment: String,
                                      date: String, operator: String, notes: String): TissueSampling = protectedWrite {
        val site = tissueSite.trim()
        require(mouseIds.isNotEmpty() && mouseIds.distinct().size == mouseIds.size &&
            mouseIds.all { dao.getMouseById(it) != null }) { "请重新选择有效小鼠" }
        require(site.isNotBlank() && site !in setOf("未注明", "未知", "待定", "null")) { "请填写明确的取材部位" }
        val validDate = date.trim()
        require(runCatching { java.time.LocalDate.parse(validDate) }.isSuccess) { "日期格式须为 YYYY-MM-DD" }
        val sampling = TissueSampling(id = "TS-${UUID.randomUUID()}", mouseIds = mouseIds, tissueSite = site,
            experimentName = experiment.trim(), samplingDate = validDate,
            operator = operator.trim().ifBlank { dao.getSettings()?.defaultOperator ?: "实验员" }, notes = notes.trim())
        dao.upsertTissueSampling(TissueSamplingEntity.fromDomain(sampling))
        recordAudit(ActionType.TISSUE_SAMPLING, mouseIds, details = "人工登记 ${mouseIds.size} 只小鼠实验取材：$site（未更改基因型及存活状态）")
        sampling
    }

    suspend fun exportFullBackupJson(): String =
        requireNotNull(backupStore) { "完整备份服务未初始化" }.export()

    suspend fun previewFullBackupJson(json: String): ColonyBackupStore.Preview =
        requireNotNull(backupStore) { "完整备份服务未初始化" }.preview(json)

    suspend fun restoreFullBackupJson(json: String): String = confirmationMutex.withLock {
        idMutex.withLock {
            requireNotNull(backupStore) { "完整备份服务未初始化" }.restore(json)
        }
    }

    suspend fun listProtectionSnapshots(): List<String> =
        requireNotNull(backupStore).listProtectionSnapshots()

    suspend fun readProtectionSnapshot(name: String): String =
        requireNotNull(backupStore).readProtectionSnapshot(name)

    suspend fun migrateLegacyJsonBackup(legacyJson: String, applyToDatabase: Boolean): LegacyMigrationReport =
        if (applyToDatabase) protectedWrite { migrateLegacyInternal(legacyJson, true) } else migrateLegacyInternal(legacyJson, false)

    private suspend fun migrateLegacyInternal(legacyJson: String, applyToDatabase: Boolean): LegacyMigrationReport {
        require(legacyJson.length <= ColonyBackupStore.MAX_JSON_CHARS) { "旧备份文件过大" }
        val root = JSONObject(legacyJson)
        val miceArr = root.getJSONArray("mice")
        val testsArr = if (root.has("genotypeTests")) root.getJSONArray("genotypeTests") else JSONArray()
        val year = LocalDate.now().year
        var nextSeq = maxOf(
            dao.getSettings()?.nextMouseSeq ?: 1L,
            (dao.getMice().maxOfOrNull { extractInternalMouseSeq(it.id) } ?: 0L) + 1L
        )
        val initialHighWater = nextSeq
        val currentMouseIds = dao.getMice().map { it.id }.toSet()
        val sourceInternalIds = (0 until miceArr.length()).mapNotNull { index ->
            miceArr.optJSONObject(index)?.optString("id")?.trim()?.takeIf(::isInternalMouseId)?.let(::normalizeInternalMouseId)
        }
        val reservedIds = sourceInternalIds.toSet()
        val incomingMax = reservedIds.maxOfOrNull(::extractInternalMouseSeq) ?: 0L
        require(incomingMax < Long.MAX_VALUE && initialHighWater > 0 && initialHighWater < Long.MAX_VALUE) { "旧数据编号超出范围" }
        nextSeq = maxOf(nextSeq, incomingMax + 1)
        require(nextSeq <= Long.MAX_VALUE - miceArr.length()) { "编号超出有效范围" }
        var preserved = 0
        var assigned = 0
        val now = nowIso()

        val migratedMice = mutableListOf<MouseEntity>()
        val candidatesByOldId = mutableMapOf<String, MutableList<String>>()
        val dupToeGroups = linkedMapOf<String, MutableList<String>>()

        for (i in 0 until miceArr.length()) {
            val o = miceArr.optJSONObject(i) ?: continue
            val rawId = o.optString("id").trim()
            val rawToe = o.optString("toeId").trim()
            val isInternal = isInternalMouseId(rawId)
            val newId = if (isInternal) {
                preserved++
                normalizeInternalMouseId(rawId)
            } else {
                assigned++
                formatInternalMouseId(year, nextSeq++)
            }
            val effectiveToe = rawToe.ifBlank { if (!isInternal) rawId else "" }
            if (rawId.isNotEmpty()) {
                candidatesByOldId.getOrPut(rawId) { mutableListOf() }.add(newId)
            }
            val tKey = toeKey(effectiveToe)
            if (tKey.isNotEmpty()) {
                dupToeGroups.getOrPut(tKey) { mutableListOf() }.add(newId)
            }
            migratedMice += MouseEntity(
                id = newId,
                toeId = effectiveToe,
                gender = o.optString("gender", MouseGender.UNKNOWN),
                strain = o.optString("strain"),
                genotype = o.optString("genotype", "待鉴定"),
                cageId = o.optString("cageId", "待分笼").trim().ifBlank { "待分笼" },
                origin = o.optString("origin", MouseOrigin.INHERITED),
                birthDate = normalizeDateInput(o.optString("birthDate")),
                litterId = normalizeLitterId(o.optString("litterId")),
                status = MouseStatus.normalize(o.optString("status", MouseStatus.ALIVE)),
                notes = o.optString("notes"),
                createdAt = o.optString("createdAt", now),
                updatedAt = now
            )
        }

        val onlyDupGroups = dupToeGroups.filterValues { it.size > 1 }
        val anomalies = mutableListOf<LegacyMigrationAnomaly>()
        val conflicts = sourceInternalIds.filter { it in currentMouseIds || extractInternalMouseSeq(it) < initialHighWater }
        if (reservedIds.size != sourceInternalIds.size || conflicts.isNotEmpty()) {
            anomalies += LegacyMigrationAnomaly("internal_id_conflict", "", conflicts.joinToString(), conflicts,
                "旧备份内部 ID 重复、已占用或低于当前流水号，不能覆盖/重用")
        }
        val migratedTests = mutableListOf<GenotypeTestEntity>()

        for (i in 0 until testsArr.length()) {
            val o = testsArr.optJSONObject(i) ?: continue
            val testId = o.optString("id", "GT-MIG-$i")
            val refMouse = o.optString("mouseId").trim()
            val cands = candidatesByOldId[refMouse].orEmpty()
            val resolvedMouseId = when {
                cands.size == 1 -> cands.first()
                cands.size > 1 -> {
                    anomalies += LegacyMigrationAnomaly(
                        category = "ambiguous_reference",
                        recordId = testId,
                        reference = refMouse,
                        candidateMouseIds = cands,
                        message = "历史基因鉴定记录「$testId」引用的编号「$refMouse」对应多只小鼠，需人工确认关联"
                    )
                    refMouse
                }
                else -> {
                    anomalies += LegacyMigrationAnomaly("unresolved_reference", testId, refMouse, emptyList(),
                        "旧鉴定记录引用的小鼠不在本次备份，禁止猜测")
                    refMouse
                }
            }
            migratedTests += GenotypeTestEntity(
                id = testId,
                mouseId = resolvedMouseId,
                locus1 = o.optString("locus1"),
                locus2 = o.optString("locus2"),
                combinedGenotype = o.optString("combinedGenotype"),
                phase = o.optString("phase", "result_entered"),
                samplingDate = o.optString("samplingDate"),
                testDate = o.optString("testDate"),
                recommendation = o.optString("recommendation", "keep"),
                originalGenotype = o.optString("originalGenotype"),
                comparisonStatus = o.optString("comparisonStatus", "pending"),
                operator = o.optString("operator", "实验员"),
                notes = o.optString("notes")
            )
        }

        val currentTestIds = dao.getGenotypeTests().map { it.id }.toSet()
        if (migratedTests.map { it.id }.distinct().size != migratedTests.size || migratedTests.any { it.id.isBlank() || it.id in currentTestIds }) {
            anomalies += LegacyMigrationAnomaly("test_id_conflict", "", "", emptyList(), "旧鉴定记录主键重复或已存在")
        }
        val knownLitterIds = dao.getLitters().map { normalizeLitterId(it.id) }.toSet()
        if (migratedMice.any { it.litterId.isNotBlank() && normalizeLitterId(it.litterId) !in knownLitterIds }) {
            anomalies += LegacyMigrationAnomaly("missing_litter", "", "", emptyList(), "旧小鼠档案关联未迁移的出生窝，请先核对")
        }
        val structurallyValid = migratedMice.size == miceArr.length() && migratedTests.size == testsArr.length() &&
            migratedMice.map { it.id }.distinct().size == migratedMice.size &&
            migratedMice.isNotEmpty()
        val mayApply = structurallyValid && anomalies.isEmpty()
        if (applyToDatabase && mayApply) {
            val cageKeys = migratedMice.map { it.cageId }.distinct().associateWith { ensureCageExists(it)?.id ?: "待分笼" }
            dao.upsertMice(migratedMice.map { it.copy(cageId = cageKeys.getValue(it.cageId)) })
            if (migratedTests.isNotEmpty()) dao.upsertGenotypeTests(migratedTests)
            val settings = dao.getSettings()?.toDomain() ?: SystemSettings()
            dao.upsertSettings(SystemSettingsEntity.fromDomain(settings.copy(nextMouseSeq = maxOf(settings.nextMouseSeq, nextSeq))))
            recordAudit("LEGACY_IMPORT", migratedMice.map { it.id }, details = "合并历史档案 ${migratedMice.size} 只，鉴定 ${migratedTests.size} 条；未清空已有记录")
        }

        val summary = "共解析 ${miceArr.length()} 只小鼠（保留内部 ID $preserved 只，新分配 $assigned 只，重号组 ${onlyDupGroups.size}，异常引用 ${anomalies.size}）" +
            if (applyToDatabase && !mayApply) "；存在未解决数据异常，未写入任何记录" else if (applyToDatabase) "；已合并，原有记录保留" else "；仅预览"
        return LegacyMigrationReport(
            validationPassed = mayApply,
            sourceMouseCount = miceArr.length(),
            migratedMouseCount = migratedMice.size,
            preservedInternalIds = preserved,
            newlyAssignedInternalIds = assigned,
            duplicateToeIdGroups = onlyDupGroups,
            anomalies = anomalies,
            summary = summary
        )
    }

    suspend fun clearAllColonyData(resetToSeed: Boolean) = confirmationMutex.withLock {
        idMutex.withLock {
            val db = requireNotNull(database) { "清空操作需要已初始化的数据库保护服务" }
            val backup = requireNotNull(backupStore) { "清空操作需要保护快照" }
            db.withTransaction {
                backup.saveProtectionSnapshot()
                val highWater = maxOf(dao.getSettings()?.nextMouseSeq ?: 1L,
                    (dao.getMice().maxOfOrNull { extractInternalMouseSeq(it.id) } ?: 0L) + 1L)
                require(highWater <= Long.MAX_VALUE - SeedData.defaultMice().size - 1)
                dao.clearMice()
                dao.clearLitters()
                dao.clearCages()
                dao.clearRacks()
                dao.clearZones()
                dao.clearGenotypeTests()
                dao.clearTissueSamplings()
                dao.clearCageChangeSheets()
                dao.clearPendingConfirmations()
                dao.clearAuditLogs()
                dao.clearPrimerLoci()
                requireNotNull(genotypingDao).let { gd ->
                    gd.clearConfirmations()
                    gd.clearInterpretations()
                    gd.clearMappings()
                    gd.clearGels()
                    gd.clearTasks()
                    gd.clearSamples()
                    gd.clearBatches()
                    gd.clearVersions()
                    gd.clearGenes()
                }
                dao.upsertSettings(SystemSettingsEntity.fromDomain(SystemSettings(nextMouseSeq = highWater)))
                if (resetToSeed) seedDemo(highWater, preserveSeedIds = false)
            }
        }
    }
}
