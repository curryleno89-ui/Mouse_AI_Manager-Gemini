package com.example.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

// ==================== Room Persistence JSON Helpers ====================

internal fun recordsToJson(records: List<CageChangeRecord>): String {
    val arr = JSONArray()
    records.forEach { r ->
        arr.put(
            JSONObject().apply {
                put("cageId", r.cageId)
                if (r.cageLabelSnapshot.isNotBlank()) put("cageLabelSnapshot", r.cageLabelSnapshot)
                put("rackCode", r.rackCode)
                put("existingSummary", r.existingSummary)
                put("operation", r.operation)
                put("newLitterId", r.newLitterId)
                put("pupCount", r.pupCount)
                put("deathCount", r.deathCount)
                put("note", r.note)
                put("confirmStatus", r.confirmStatus)
                put("hasWeaningDue", r.hasWeaningDue)
                put("weaningHint", r.weaningHint)
                put("refNumberedCount", r.refNumberedCount)
                put("refUnnumberedCount", r.refUnnumberedCount)
                put("countedNumbered", r.countedNumbered)
                put("countedUnnumbered", r.countedUnnumbered)
                put("newLitters", r.newLitters)
                put("birthCount", r.birthCount)
                put("birthDate", r.birthDate)
                put("deathMouseIds", r.deathMouseIds)
                put("plannedHint", r.plannedHint)
                put("confirm", r.confirm)
            }
        )
    }
    return arr.toString()
}

internal fun parseRecordsJson(raw: String): List<CageChangeRecord> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            CageChangeRecord(
                cageId = o.optString("cageId"),
                cageLabelSnapshot = o.optString("cageLabelSnapshot"),
                rackCode = o.optString("rackCode"),
                existingSummary = o.optString("existingSummary"),
                operation = o.optString("operation", "常规换笼"),
                newLitterId = o.optString("newLitterId"),
                pupCount = o.optInt("pupCount", 0),
                deathCount = o.optInt("deathCount", 0),
                note = o.optString("note"),
                confirmStatus = o.optString("confirmStatus", "待核对"),
                hasWeaningDue = o.optBoolean("hasWeaningDue", false),
                weaningHint = o.optString("weaningHint"),
                refNumberedCount = o.optInt("refNumberedCount", 0),
                refUnnumberedCount = o.optInt("refUnnumberedCount", 0),
                countedNumbered = o.optString("countedNumbered"),
                countedUnnumbered = o.optString("countedUnnumbered"),
                newLitters = o.optString("newLitters"),
                birthCount = o.optString("birthCount"),
                birthDate = o.optString("birthDate"),
                deathMouseIds = o.optString("deathMouseIds"),
                plannedHint = o.optString("plannedHint"),
                confirm = o.optString("confirm")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun actionsToJson(actions: List<ProposedAction>): String {
    val arr = JSONArray()
    actions.forEach { a ->
        arr.put(
            JSONObject().apply {
                put("id", a.id)
                put("type", a.type)
                put("summary", a.summary)
                put("payloadJson", a.payloadJson)
                put("missingFields", JSONArray(a.missingFields))
                put("needsClarification", a.needsClarification)
                put("clarificationPrompt", a.clarificationPrompt)
                put("warning", a.warning)
            }
        )
    }
    return arr.toString()
}

internal fun parseActionsJson(raw: String): List<ProposedAction> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val mfArr = o.optJSONArray("missingFields") ?: JSONArray()
            val mf = (0 until mfArr.length()).map { mfArr.optString(it) }
            ProposedAction(
                id = o.optString("id"),
                type = o.optString("type", ActionType.CREATE_MOUSE),
                summary = o.optString("summary"),
                payloadJson = o.optString("payloadJson", "{}"),
                missingFields = mf,
                needsClarification = o.optBoolean("needsClarification", false),
                clarificationPrompt = o.optString("clarificationPrompt"),
                warning = o.optString("warning")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

// ==================== Room Entities (Exact v5 Schema) ====================

@Entity(tableName = "facility_zones")
data class FacilityZoneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val code: String,
    val description: String,
    val color: String,
    val isDefault: Boolean
) {
    fun toDomain(): FacilityZone = FacilityZone(id, name, code, description, color, isDefault)

    companion object {
        fun fromDomain(z: FacilityZone): FacilityZoneEntity =
            FacilityZoneEntity(z.id, z.name, z.code, z.description, z.color, z.isDefault)
    }
}

@Entity(tableName = "facility_racks")
data class FacilityRackEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val zone: String,
    val type: String,
    val capacity: Int,
    val description: String,
    val sortOrder: Int
) {
    fun toDomain(): FacilityRack = FacilityRack(id, code, name, zone, type, capacity, description, sortOrder)

    companion object {
        fun fromDomain(r: FacilityRack): FacilityRackEntity =
            FacilityRackEntity(r.id, r.code, r.name, r.zone, r.type, r.capacity, r.description, r.sortOrder)
    }
}

@Entity(tableName = "cages")
data class CageEntity(
    @PrimaryKey val id: String,
    val type: String,
    val zone: String,
    val capacity: Int,
    val notes: String,
    val rackCode: String,
    @ColumnInfo(defaultValue = "''") val label: String = id
) {
    fun toDomain(): Cage = Cage(id, type, zone, capacity, notes, rackCode, label.ifBlank { id })

    companion object {
        fun fromDomain(c: Cage): CageEntity = CageEntity(c.id, c.type, c.zone, c.capacity, c.notes, c.rackCode, CageIdentity.display(c))
    }
}

@Entity(
    tableName = "mice",
    indices = [Index(value = ["toeId"])]
)
data class MouseEntity(
    @PrimaryKey val id: String,
    val toeId: String,
    val gender: String,
    val strain: String,
    val genotype: String,
    val cageId: String,
    val origin: String,
    val birthDate: String,
    val litterId: String,
    val status: String,
    val notes: String,
    val createdAt: String,
    val updatedAt: String,
    @ColumnInfo(defaultValue = "''") val strainId: String = "",
    @ColumnInfo(defaultValue = "''") val purpose: String = "",
    @ColumnInfo(defaultValue = "''") val lifeStage: String = "",
    @ColumnInfo(defaultValue = "''") val breedingRole: String = "",
    @ColumnInfo(defaultValue = "''") val plannedExperiment: String = ""
) {
    fun toDomain(resolveZone: (String) -> String = { "" }): Mouse = Mouse(
        id = id,
        toeId = toeId,
        gender = gender,
        strain = strain,
        strainId = strainId,
        purpose = purpose,
        lifeStage = lifeStage,
        breedingRole = breedingRole,
        plannedExperiment = plannedExperiment,
        genotype = genotype,
        cageId = cageId,
        origin = origin,
        birthDate = birthDate,
        litterId = litterId,
        status = status,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt,
        zone = resolveZone(cageId)
    )

    companion object {
        fun fromDomain(m: Mouse): MouseEntity = MouseEntity(
            id = m.id,
            toeId = m.toeId,
            gender = m.gender,
            strain = m.strain,
            strainId = m.strainId,
            purpose = m.purpose,
            lifeStage = m.lifeStage,
            breedingRole = m.breedingRole,
            plannedExperiment = m.plannedExperiment,
            genotype = m.genotype,
            cageId = m.cageId,
            origin = m.origin,
            birthDate = m.birthDate,
            litterId = m.litterId,
            status = m.status,
            notes = m.notes,
            createdAt = m.createdAt,
            updatedAt = m.updatedAt
        )
    }
}

@Entity(tableName = "litters")
data class LitterEntity(
    @PrimaryKey val id: String,
    val cageId: String,
    val birthCount: Int,
    val birthDate: String,
    val sireId: String,
    val damId: String,
    val deadCount: Int,
    val notes: String
) {
    fun toDomain(resolveZone: (String) -> String = { "" }, weanedCount: Int = 0): Litter = Litter(
        id = id,
        cageId = cageId,
        birthCount = birthCount,
        birthDate = birthDate,
        sireId = sireId,
        damId = damId,
        deadCount = deadCount,
        notes = notes,
        weanedCount = weanedCount,
        zone = resolveZone(cageId)
    )

    companion object {
        fun fromDomain(l: Litter): LitterEntity = LitterEntity(
            id = l.id,
            cageId = l.cageId,
            birthCount = l.birthCount,
            birthDate = l.birthDate,
            sireId = l.sireId,
            damId = l.damId,
            deadCount = l.deadCount,
            notes = l.notes
        )
    }
}

@Entity(tableName = "genotype_tests")
data class GenotypeTestEntity(
    @PrimaryKey val id: String,
    val mouseId: String,
    val locus1: String,
    val locus2: String,
    val combinedGenotype: String,
    val phase: String,
    val samplingDate: String,
    val testDate: String,
    val recommendation: String,
    val originalGenotype: String,
    val comparisonStatus: String,
    val operator: String,
    val notes: String
) {
    fun toDomain(): GenotypeTest = GenotypeTest(
        id, mouseId, locus1, locus2, combinedGenotype, phase, samplingDate,
        testDate, recommendation, originalGenotype, comparisonStatus, operator, notes
    )

    companion object {
        fun fromDomain(t: GenotypeTest): GenotypeTestEntity = GenotypeTestEntity(
            t.id, t.mouseId, t.locus1, t.locus2, t.combinedGenotype, t.phase, t.samplingDate,
            t.testDate, t.recommendation, t.originalGenotype, t.comparisonStatus, t.operator, t.notes
        )
    }
}

@Entity(tableName = "tissue_samplings")
data class TissueSamplingEntity(
    @PrimaryKey val id: String,
    val mouseIdsJson: String,
    val tissueSite: String,
    val experimentName: String,
    val samplingDate: String,
    val operator: String,
    val notes: String
) {
    fun toDomain(): TissueSampling = TissueSampling(
        id = id,
        mouseIds = parseStringListJson(mouseIdsJson),
        tissueSite = tissueSite,
        experimentName = experimentName,
        samplingDate = samplingDate,
        operator = operator,
        notes = notes
    )

    companion object {
        fun fromDomain(t: TissueSampling): TissueSamplingEntity = TissueSamplingEntity(
            id = t.id,
            mouseIdsJson = stringListToJson(t.mouseIds),
            tissueSite = t.tissueSite,
            experimentName = t.experimentName,
            samplingDate = t.samplingDate,
            operator = t.operator,
            notes = t.notes
        )
    }
}

@Entity(tableName = "cage_change_sheets")
data class CageChangeSheetEntity(
    @PrimaryKey val id: String,
    val rackCode: String,
    val room: String,
    val groupLabel: String,
    val weekNo: Int,
    val year: Int,
    val dateStart: String,
    val dateEnd: String,
    val weekday: String,
    val litterStart: String,
    val operator: String,
    val reviewer: String,
    val notes: String,
    val recordsJson: String,
    val status: String,
    val createdAt: String,
    val updatedAt: String,
    val changeLogJson: String
) {
    fun toDomain(): CageChangeSheet = CageChangeSheet(
        id = id,
        rackCode = rackCode,
        room = room,
        groupLabel = groupLabel,
        weekNo = weekNo,
        year = year,
        dateStart = dateStart,
        dateEnd = dateEnd,
        weekday = weekday,
        litterStart = litterStart,
        operator = operator,
        reviewer = reviewer,
        notes = notes,
        records = parseRecordsJson(recordsJson),
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt,
        changeLog = parseStringListJson(changeLogJson)
    )

    companion object {
        fun fromDomain(s: CageChangeSheet): CageChangeSheetEntity = CageChangeSheetEntity(
            id = s.id,
            rackCode = s.rackCode,
            room = s.room,
            groupLabel = s.groupLabel,
            weekNo = s.weekNo,
            year = s.year,
            dateStart = s.dateStart,
            dateEnd = s.dateEnd,
            weekday = s.weekday,
            litterStart = s.litterStart,
            operator = s.operator,
            reviewer = s.reviewer,
            notes = s.notes,
            recordsJson = recordsToJson(s.records),
            status = s.status,
            createdAt = s.createdAt,
            updatedAt = s.updatedAt,
            changeLogJson = stringListToJson(s.changeLog)
        )
    }
}

@Entity(tableName = "pending_confirmations")
data class PendingConfirmationEntity(
    @PrimaryKey val id: String,
    val originalPrompt: String,
    val parsedSummary: String,
    val actionsJson: String,
    val hasClarificationNeeded: Boolean,
    val status: String,
    val createdAt: String,
    val parseSource: String,
    val modelUsed: String,
    val fallbackReason: String
) {
    fun toDomain(): PendingConfirmation = PendingConfirmation(
        id = id,
        originalPrompt = originalPrompt,
        parsedSummary = parsedSummary,
        actions = parseActionsJson(actionsJson),
        hasClarificationNeeded = hasClarificationNeeded,
        status = status,
        createdAt = createdAt,
        parseSource = parseSource,
        modelUsed = modelUsed,
        fallbackReason = fallbackReason
    )

    companion object {
        fun fromDomain(p: PendingConfirmation): PendingConfirmationEntity = PendingConfirmationEntity(
            id = p.id,
            originalPrompt = p.originalPrompt,
            parsedSummary = p.parsedSummary,
            actionsJson = actionsToJson(p.actions),
            hasClarificationNeeded = p.hasClarificationNeeded,
            status = p.status,
            createdAt = p.createdAt,
            parseSource = p.parseSource,
            modelUsed = p.modelUsed,
            fallbackReason = p.fallbackReason
        )
    }
}

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val timestamp: String,
    val eventType: String,
    val targetMiceJson: String,
    val targetCage: String,
    val targetLitter: String,
    val details: String,
    val operatorPrompt: String,
    val status: String
) {
    fun toDomain(): AuditLog = AuditLog(
        id = id,
        timestamp = timestamp,
        eventType = eventType,
        targetMice = parseStringListJson(targetMiceJson),
        targetCage = targetCage,
        targetLitter = targetLitter,
        details = details,
        operatorPrompt = operatorPrompt,
        status = status
    )

    companion object {
        fun fromDomain(a: AuditLog): AuditLogEntity = AuditLogEntity(
            id = a.id,
            timestamp = a.timestamp,
            eventType = a.eventType,
            targetMiceJson = stringListToJson(a.targetMice),
            targetCage = a.targetCage,
            targetLitter = a.targetLitter,
            details = a.details,
            operatorPrompt = a.operatorPrompt,
            status = a.status
        )
    }
}

@Entity(tableName = "primer_loci")
data class PrimerLocusEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val systemType: String,
    val forwardPrimer: String,
    val reversePrimer: String,
    val reversePrimer2: String,
    val tm: Double,
    val wtBand: String,
    val mutBand: String,
    val creBand: String,
    val isCustom: Boolean
) {
    fun toDomain(): PrimerLocus = PrimerLocus(
        id, name, description, systemType, forwardPrimer, reversePrimer,
        reversePrimer2, tm, wtBand, mutBand, creBand, isCustom
    )

    companion object {
        fun fromDomain(p: PrimerLocus): PrimerLocusEntity = PrimerLocusEntity(
            p.id, p.name, p.description, p.systemType, p.forwardPrimer, p.reversePrimer,
            p.reversePrimer2, p.tm, p.wtBand, p.mutBand, p.creBand, p.isCustom
        )
    }
}

@Entity(tableName = "system_settings")
data class SystemSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val defaultZone: String,
    val defaultOperator: String,
    val rackOrderJson: String,
    val cageOrderJson: String,
    val pinnedMouseIdsJson: String,
    val nextMouseSeq: Long = 1L,
    @ColumnInfo(defaultValue = "''") val strainLibraryJson: String = ""
) {
    fun toDomain(): SystemSettings = SystemSettings(
        id = id,
        defaultZone = defaultZone,
        defaultOperator = defaultOperator,
        rackOrder = parseStringListJson(rackOrderJson),
        cageOrder = parseStringListJson(cageOrderJson),
        pinnedMouseIds = parseStringListJson(pinnedMouseIdsJson),
        strainLibraryJson = strainLibraryJson,
        nextMouseSeq = nextMouseSeq
    )

    companion object {
        fun fromDomain(s: SystemSettings): SystemSettingsEntity = SystemSettingsEntity(
            id = s.id,
            defaultZone = s.defaultZone,
            defaultOperator = s.defaultOperator,
            rackOrderJson = stringListToJson(s.rackOrder),
            cageOrderJson = stringListToJson(s.cageOrder),
            pinnedMouseIdsJson = stringListToJson(s.pinnedMouseIds),
            strainLibraryJson = s.strainLibraryJson,
            nextMouseSeq = s.nextMouseSeq
        )
    }
}

// ==================== Colony DAO ====================

@Dao
interface ColonyDao {
    @Query("SELECT * FROM facility_zones")
    fun observeZones(): Flow<List<FacilityZoneEntity>>

    @Query("SELECT * FROM facility_zones")
    suspend fun getZones(): List<FacilityZoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertZone(zone: FacilityZoneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertZones(zones: List<FacilityZoneEntity>)

    @Query("DELETE FROM facility_zones WHERE id = :id")
    suspend fun deleteZone(id: String)

    @Query("DELETE FROM facility_zones")
    suspend fun clearZones()

    @Query("SELECT * FROM facility_racks ORDER BY sortOrder ASC")
    fun observeRacks(): Flow<List<FacilityRackEntity>>

    @Query("SELECT * FROM facility_racks ORDER BY sortOrder ASC")
    suspend fun getRacks(): List<FacilityRackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRack(rack: FacilityRackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRacks(racks: List<FacilityRackEntity>)

    @Query("DELETE FROM facility_racks WHERE id = :id")
    suspend fun deleteRack(id: String)

    @Query("DELETE FROM facility_racks")
    suspend fun clearRacks()

    @Query("SELECT * FROM cages")
    fun observeCages(): Flow<List<CageEntity>>

    @Query("SELECT * FROM cages")
    suspend fun getCages(): List<CageEntity>

    @Query("SELECT * FROM cages WHERE id = :id")
    suspend fun getCageById(id: String): CageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCage(cage: CageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCages(cages: List<CageEntity>)

    @Query("DELETE FROM cages WHERE id = :id")
    suspend fun deleteCage(id: String)

    @Query("DELETE FROM cages")
    suspend fun clearCages()

    @Query("SELECT * FROM mice")
    fun observeMice(): Flow<List<MouseEntity>>

    @Query("SELECT * FROM mice")
    suspend fun getMice(): List<MouseEntity>

    @Query("SELECT * FROM mice WHERE id = :id")
    suspend fun getMouseById(id: String): MouseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMouse(mouse: MouseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMice(mice: List<MouseEntity>)

    @Query("DELETE FROM mice WHERE id IN (:ids)")
    suspend fun deleteMice(ids: List<String>)

    @Query("DELETE FROM mice")
    suspend fun clearMice()

    @Query("SELECT * FROM litters")
    fun observeLitters(): Flow<List<LitterEntity>>

    @Query("SELECT * FROM litters")
    suspend fun getLitters(): List<LitterEntity>

    @Query("SELECT * FROM litters WHERE id = :id")
    suspend fun getLitterById(id: String): LitterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLitter(litter: LitterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLitters(litters: List<LitterEntity>)

    @Query("DELETE FROM litters WHERE id = :id")
    suspend fun deleteLitter(id: String)

    @Query("DELETE FROM litters")
    suspend fun clearLitters()

    // Rename the live litter record and its live mouse references atomically.
    // Historical audit logs and exported/sampling snapshots remain unchanged.
    @Transaction
    suspend fun renameLitterAndMouseLinks(oldId: String, newId: String, now: String): List<String>? {
        if (oldId.isBlank() || newId.isBlank() || oldId == newId) return null
        val litters = getLitters()
        val existing = litters.filter { normalizeLitterId(it.id) == oldId }.singleOrNull() ?: return null
        if (litters.any { normalizeLitterId(it.id) == newId }) return null
        val mice = getMice()
        // Do not adopt existing orphan mouse links under the new identifier.
        if (mice.any { normalizeLitterId(it.litterId) == newId }) return null
        val linked = mice.filter { normalizeLitterId(it.litterId) == oldId }
        upsertLitter(existing.copy(id = newId))
        if (linked.isNotEmpty()) {
            upsertMice(linked.map { it.copy(litterId = newId, updatedAt = now) })
        }
        deleteLitter(existing.id)
        return linked.map { it.id }
    }

    @Transaction
    suspend fun commitLitterNumbering(litterId: String, pups: List<MouseEntity>, audit: AuditLogEntity): Boolean {
        val litter = getLitterById(litterId) ?: return false
        val mice = getMice()
        val key = normalizeLitterId(litter.id)
        val existing = mice.count { normalizeLitterId(it.litterId) == key }
        if (pups.isEmpty() || pups.size > litter.birthCount - litter.deadCount - existing ||
            pups.any { pup -> mice.any { it.id == pup.id } }) return false
        upsertMice(pups)
        upsertAuditLog(audit)
        return true
    }

    // One confirmed manual operation: never leave a test record without its
    // associated mouse changes/audit, or overwrite a concurrently changed record.
    @Transaction
    suspend fun commitManualGenotype(
        before: List<MouseEntity>,
        previousTests: List<GenotypeTestEntity>,
        records: List<GenotypeTestEntity>,
        updated: List<MouseEntity>,
        audit: AuditLogEntity
    ): Boolean {
        if (before.isEmpty() || before.any { getMouseById(it.id) != it }) return false
        val currentTests = getGenotypeTests().associateBy { it.id }
        val expected = previousTests.associateBy { it.id }
        if (records.any { currentTests[it.id] != expected[it.id] }) return false
        if (records.any { record -> record.phase == "sampling_registered" && currentTests.values.any { it.mouseId == record.mouseId && it.phase == "sampling_registered" } }) return false
        upsertGenotypeTests(records)
        if (updated.isNotEmpty()) upsertMice(updated)
        upsertAuditLog(audit)
        return true
    }

    @Transaction
    suspend fun commitBreeding(
        cage: CageEntity,
        occupants: List<MouseEntity>,
        updated: List<MouseEntity>,
        newType: String,
        audit: AuditLogEntity
    ): Boolean {
        if (getCageById(cage.id) != cage) return false
        if (getMice().filter { it.cageId.equals(cage.id, ignoreCase = true) }.toSet() != occupants.toSet()) return false
        upsertCage(cage.copy(type = newType))
        if (updated.isNotEmpty()) upsertMice(updated)
        upsertAuditLog(audit)
        return true
    }

    @Query("SELECT * FROM genotype_tests")
    fun observeGenotypeTests(): Flow<List<GenotypeTestEntity>>

    @Query("SELECT * FROM genotype_tests")
    suspend fun getGenotypeTests(): List<GenotypeTestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGenotypeTest(test: GenotypeTestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGenotypeTests(tests: List<GenotypeTestEntity>)

    @Query("DELETE FROM genotype_tests")
    suspend fun clearGenotypeTests()

    @Query("SELECT * FROM tissue_samplings")
    fun observeTissueSamplings(): Flow<List<TissueSamplingEntity>>

    @Query("SELECT * FROM tissue_samplings")
    suspend fun getTissueSamplings(): List<TissueSamplingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTissueSampling(sampling: TissueSamplingEntity)

    @Query("DELETE FROM tissue_samplings")
    suspend fun clearTissueSamplings()

    @Query("SELECT * FROM cage_change_sheets ORDER BY createdAt DESC")
    fun observeCageChangeSheets(): Flow<List<CageChangeSheetEntity>>

    @Query("SELECT * FROM cage_change_sheets ORDER BY createdAt DESC")
    suspend fun getCageChangeSheets(): List<CageChangeSheetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCageChangeSheet(sheet: CageChangeSheetEntity)

    @Query("DELETE FROM cage_change_sheets WHERE id = :id")
    suspend fun deleteCageChangeSheet(id: String)

    @Query("DELETE FROM cage_change_sheets")
    suspend fun clearCageChangeSheets()

    @Query("SELECT * FROM pending_confirmations WHERE status = 'pending' ORDER BY createdAt DESC LIMIT 1")
    fun observePendingConfirmation(): Flow<PendingConfirmationEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingConfirmation(pending: PendingConfirmationEntity)

    @Query("SELECT * FROM pending_confirmations WHERE id = :id")
    suspend fun getPendingConfirmationById(id: String): PendingConfirmationEntity?

    @Query("UPDATE pending_confirmations SET status = :status WHERE id = :id")
    suspend fun updatePendingStatus(id: String, status: String)

    @Query("DELETE FROM pending_confirmations")
    suspend fun clearPendingConfirmations()

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    suspend fun getAuditLogs(): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs WHERE id = :id")
    suspend fun getPlanAudit(id: String): AuditLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLog(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLogs(logs: List<AuditLogEntity>)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()

    @Query("SELECT * FROM primer_loci")
    fun observePrimerLoci(): Flow<List<PrimerLocusEntity>>

    @Query("SELECT * FROM primer_loci")
    suspend fun getPrimerLoci(): List<PrimerLocusEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrimerLocus(locus: PrimerLocusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrimerLoci(loci: List<PrimerLocusEntity>)

    @Query("DELETE FROM primer_loci WHERE id = :id")
    suspend fun deletePrimerLocus(id: String)

    @Query("DELETE FROM primer_loci")
    suspend fun clearPrimerLoci()

    @Query("SELECT * FROM system_settings WHERE id = 1")
    fun observeSettings(): Flow<SystemSettingsEntity?>

    @Query("SELECT * FROM system_settings WHERE id = 1")
    suspend fun getSettings(): SystemSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: SystemSettingsEntity)
}

// ==================== Room Database & Migrations (v5) ====================

@Database(
    entities = [
        FacilityZoneEntity::class,
        FacilityRackEntity::class,
        CageEntity::class,
        MouseEntity::class,
        LitterEntity::class,
        GenotypeTestEntity::class,
        TissueSamplingEntity::class,
        CageChangeSheetEntity::class,
        PendingConfirmationEntity::class,
        AuditLogEntity::class,
        PrimerLocusEntity::class,
        SystemSettingsEntity::class,
        GeneEntity::class,
        GeneAssayVersionEntity::class,
        GenotypingBatchEntity::class,
        GenotypingSampleEntity::class,
        PCRTaskEntity::class,
        PCRGelImageEntity::class,
        PCRLaneMappingEntity::class,
        PCRInterpretationEntity::class,
        GenotypeConfirmationEntity::class
    ],
    version = 9,
    exportSchema = true
)
abstract class MouseLabDatabase : RoomDatabase() {
    abstract fun colonyDao(): ColonyDao
    abstract fun genotypingDao(): GenotypingDao

    companion object {
        @Volatile
        private var INSTANCE: MouseLabDatabase? = null

        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            db.query("PRAGMA table_info($table)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex >= 0 && cursor.getString(nameIndex) == column) return true
                }
            }
            return false
        }

        private fun ensureColumn(db: SupportSQLiteDatabase, table: String, column: String, definition: String) {
            if (!hasColumn(db, table, column)) {
                db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "facility_racks", "sortOrder", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "cages", "rackCode", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (hasColumn(db, "mice", "toeId")) {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_mice_toeId ON mice(toeId)")
                    ensureColumn(db, "system_settings", "nextMouseSeq", "INTEGER NOT NULL DEFAULT 1")
                    return
                }
                val year = LocalDate.now().year
                var nextSeq = 1L
                val idMap = linkedMapOf<String, String>()
                val miceRows = mutableListOf<Array<Any>>()

                db.query("SELECT id, gender, strain, genotype, cageId, origin, birthDate, litterId, status, notes, createdAt, updatedAt FROM mice").use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldId = cursor.getString(0) ?: continue
                        val newInternal = if (isInternalMouseId(oldId)) {
                            val seq = extractInternalMouseSeq(oldId)
                            if (seq >= nextSeq) nextSeq = seq + 1L
                            normalizeInternalMouseId(oldId)
                        } else {
                            formatInternalMouseId(year, nextSeq++)
                        }
                        val toeId = if (isInternalMouseId(oldId)) {
                            extractInternalMouseSeq(oldId).takeIf { it > 0L }?.toString()?.padStart(4, '0').orEmpty()
                        } else {
                            oldId
                        }
                        idMap[oldId] = newInternal
                        miceRows += arrayOf(
                            newInternal,
                            toeId,
                            cursor.getString(1) ?: MouseGender.UNKNOWN,
                            cursor.getString(2) ?: "",
                            cursor.getString(3) ?: "待鉴定",
                            cursor.getString(4) ?: "待分笼",
                            cursor.getString(5) ?: MouseOrigin.BORN_HERE,
                            cursor.getString(6) ?: "",
                            cursor.getString(7) ?: "",
                            cursor.getString(8) ?: MouseStatus.ALIVE,
                            cursor.getString(9) ?: "",
                            cursor.getString(10) ?: "",
                            cursor.getString(11) ?: ""
                        )
                    }
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS mice_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        toeId TEXT NOT NULL,
                        gender TEXT NOT NULL,
                        strain TEXT NOT NULL,
                        genotype TEXT NOT NULL,
                        cageId TEXT NOT NULL,
                        origin TEXT NOT NULL,
                        birthDate TEXT NOT NULL,
                        litterId TEXT NOT NULL,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt TEXT NOT NULL,
                        updatedAt TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                miceRows.forEach { row ->
                    db.execSQL(
                        "INSERT OR REPLACE INTO mice_new VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        row
                    )
                }
                db.execSQL("DROP TABLE mice")
                db.execSQL("ALTER TABLE mice_new RENAME TO mice")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_mice_toeId ON mice(toeId)")

                // Update FK references in litters
                val litterUpdates = mutableListOf<Triple<String, String, String>>()
                db.query("SELECT id, sireId, damId FROM litters").use { cursor ->
                    while (cursor.moveToNext()) {
                        val lid = cursor.getString(0) ?: continue
                        val sire = cursor.getString(1) ?: ""
                        val dam = cursor.getString(2) ?: ""
                        val newSire = idMap[sire] ?: sire
                        val newDam = idMap[dam] ?: dam
                        if (newSire != sire || newDam != dam) {
                            litterUpdates += Triple(lid, newSire, newDam)
                        }
                    }
                }
                litterUpdates.forEach { (lid, sire, dam) ->
                    db.execSQL("UPDATE litters SET sireId = ?, damId = ? WHERE id = ?", arrayOf(sire, dam, lid))
                }

                // Update genotype_tests
                val gtUpdates = mutableListOf<Pair<String, String>>()
                db.query("SELECT id, mouseId FROM genotype_tests").use { cursor ->
                    while (cursor.moveToNext()) {
                        val gid = cursor.getString(0) ?: continue
                        val mid = cursor.getString(1) ?: ""
                        val mapped = idMap[mid]
                        if (mapped != null && mapped != mid) gtUpdates += gid to mapped
                    }
                }
                gtUpdates.forEach { (gid, newMid) ->
                    db.execSQL("UPDATE genotype_tests SET mouseId = ? WHERE id = ?", arrayOf(newMid, gid))
                }

                // Update tissue_samplings
                val tsUpdates = mutableListOf<Pair<String, String>>()
                db.query("SELECT id, mouseIdsJson FROM tissue_samplings").use { cursor ->
                    while (cursor.moveToNext()) {
                        val tid = cursor.getString(0) ?: continue
                        val raw = cursor.getString(1) ?: "[]"
                        val ids = parseStringListJson(raw)
                        val mapped = ids.map { idMap[it] ?: it }
                        if (mapped != ids) tsUpdates += tid to stringListToJson(mapped)
                    }
                }
                tsUpdates.forEach { (tid, json) ->
                    db.execSQL("UPDATE tissue_samplings SET mouseIdsJson = ? WHERE id = ?", arrayOf(json, tid))
                }

                // Update audit_logs
                val logUpdates = mutableListOf<Pair<String, String>>()
                db.query("SELECT id, targetMiceJson FROM audit_logs").use { cursor ->
                    while (cursor.moveToNext()) {
                        val aid = cursor.getString(0) ?: continue
                        val raw = cursor.getString(1) ?: "[]"
                        val ids = parseStringListJson(raw)
                        val mapped = ids.map { idMap[it] ?: it }
                        if (mapped != ids) logUpdates += aid to stringListToJson(mapped)
                    }
                }
                logUpdates.forEach { (aid, json) ->
                    db.execSQL("UPDATE audit_logs SET targetMiceJson = ? WHERE id = ?", arrayOf(json, aid))
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS system_settings_new (
                        id INTEGER NOT NULL PRIMARY KEY,
                        defaultZone TEXT NOT NULL,
                        defaultOperator TEXT NOT NULL,
                        rackOrderJson TEXT NOT NULL,
                        cageOrderJson TEXT NOT NULL,
                        pinnedMouseIdsJson TEXT NOT NULL,
                        nextMouseSeq INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                var copiedSettings = false
                db.query("SELECT id, defaultZone, defaultOperator, rackOrderJson, cageOrderJson, pinnedMouseIdsJson FROM system_settings").use { cursor ->
                    while (cursor.moveToNext()) {
                        copiedSettings = true
                        val rawPinned = cursor.getString(5) ?: "[]"
                        val remappedPinned = stringListToJson(parseStringListJson(rawPinned).map { idMap[it] ?: it })
                        db.execSQL(
                            "INSERT INTO system_settings_new VALUES (?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(
                                cursor.getInt(0),
                                cursor.getString(1) ?: "104副楼二楼鼠房",
                                cursor.getString(2) ?: "实验员",
                                cursor.getString(3) ?: "[]",
                                cursor.getString(4) ?: "[]",
                                remappedPinned,
                                nextSeq
                            )
                        )
                    }
                }
                if (!copiedSettings) {
                    db.execSQL(
                        "INSERT INTO system_settings_new VALUES (1, '104副楼二楼鼠房', '实验员', '[]', '[]', '[]', ?)",
                        arrayOf(nextSeq)
                    )
                }
                db.execSQL("DROP TABLE system_settings")
                db.execSQL("ALTER TABLE system_settings_new RENAME TO system_settings")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS genes (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        shortName TEXT NOT NULL,
                        assayType TEXT NOT NULL,
                        customAssayTypeName TEXT NOT NULL DEFAULT '',
                        description TEXT NOT NULL,
                        defaultNotes TEXT NOT NULL,
                        currentVersionId TEXT NOT NULL,
                        createdAt TEXT NOT NULL,
                        updatedAt TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS gene_assay_versions (
                        id TEXT NOT NULL PRIMARY KEY,
                        geneId TEXT NOT NULL,
                        versionNumber INTEGER NOT NULL,
                        versionLabel TEXT NOT NULL,
                        primerF TEXT NOT NULL,
                        primerR1 TEXT NOT NULL,
                        primerR2 TEXT NOT NULL,
                        tm REAL NOT NULL,
                        pcrProgram TEXT NOT NULL,
                        expectedBandsJson TEXT NOT NULL,
                        interpretationOptionsJson TEXT NOT NULL,
                        recipeItemsJson TEXT NOT NULL,
                        positiveControlInfo TEXT NOT NULL,
                        negativeControlInfo TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        createdAt TEXT NOT NULL,
                        structuredConfigJson TEXT NOT NULL DEFAULT '{}'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS genotyping_batches (
                        id TEXT NOT NULL PRIMARY KEY,
                        batchCode TEXT NOT NULL,
                        name TEXT NOT NULL,
                        date TEXT NOT NULL,
                        operator TEXT NOT NULL,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        selectedGeneIdsJson TEXT NOT NULL,
                        nextSampleNumber INTEGER NOT NULL,
                        createdAt TEXT NOT NULL,
                        updatedAt TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS genotyping_samples (
                        id TEXT NOT NULL PRIMARY KEY,
                        batchId TEXT NOT NULL,
                        sampleNumber INTEGER NOT NULL,
                        mouseId TEXT NOT NULL,
                        toeIdSnapshot TEXT NOT NULL,
                        cageIdSnapshot TEXT NOT NULL,
                        litterIdSnapshot TEXT NOT NULL,
                        genderSnapshot TEXT NOT NULL,
                        strainSnapshot TEXT NOT NULL,
                        existingGenotypeSnapshot TEXT NOT NULL,
                        recommendedGeneIdsJson TEXT NOT NULL,
                        theoreticalHintsJson TEXT NOT NULL,
                        clipStatus TEXT NOT NULL,
                        clippedAt TEXT NOT NULL,
                        notes TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pcr_tasks (
                        id TEXT NOT NULL PRIMARY KEY,
                        batchId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        geneId TEXT NOT NULL,
                        geneName TEXT NOT NULL,
                        assayVersionId TEXT NOT NULL,
                        assayVersionLabel TEXT NOT NULL,
                        sampleIdsJson TEXT NOT NULL,
                        sampleNumbersJson TEXT NOT NULL,
                        gelFormatWells INTEGER NOT NULL,
                        calculationJson TEXT NOT NULL,
                        recipeSnapshotJson TEXT NOT NULL,
                        status TEXT NOT NULL,
                        operator TEXT NOT NULL,
                        experimentDate TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt TEXT NOT NULL,
                        updatedAt TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pcr_gel_images (
                        id TEXT NOT NULL PRIMARY KEY,
                        taskId TEXT NOT NULL,
                        batchId TEXT NOT NULL,
                        imagePath TEXT NOT NULL,
                        imageWidth INTEGER NOT NULL,
                        imageHeight INTEGER NOT NULL,
                        machinePreset TEXT NOT NULL,
                        lanesPerRow INTEGER NOT NULL,
                        rowCount INTEGER NOT NULL,
                        zoomScale REAL NOT NULL,
                        horizontalAdjust REAL NOT NULL,
                        verticalAdjust REAL NOT NULL,
                        overlayOffsetX REAL NOT NULL,
                        overlayOffsetY REAL NOT NULL,
                        showOverlay INTEGER NOT NULL,
                        displayOrder INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        uploadedAt TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pcr_lane_mappings (
                        id TEXT NOT NULL PRIMARY KEY,
                        gelId TEXT NOT NULL,
                        taskId TEXT NOT NULL,
                        laneNumber INTEGER NOT NULL,
                        laneType TEXT NOT NULL,
                        sampleId TEXT,
                        sampleNumber INTEGER,
                        confirmed INTEGER NOT NULL,
                        notes TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pcr_interpretations (
                        id TEXT NOT NULL PRIMARY KEY,
                        taskId TEXT NOT NULL,
                        batchId TEXT NOT NULL,
                        sampleId TEXT NOT NULL,
                        sampleNumber INTEGER NOT NULL,
                        mouseId TEXT NOT NULL,
                        geneId TEXT NOT NULL,
                        geneName TEXT NOT NULL,
                        gelImageId TEXT NOT NULL,
                        laneNumber INTEGER,
                        resultValue TEXT NOT NULL,
                        isNonGenotype INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        revisionsJson TEXT NOT NULL,
                        interpretedBy TEXT NOT NULL,
                        interpretedAt TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS genotype_confirmations (
                        id TEXT NOT NULL PRIMARY KEY,
                        batchId TEXT NOT NULL,
                        mouseId TEXT NOT NULL,
                        toeIdSnapshot TEXT NOT NULL,
                        sampleNumber INTEGER NOT NULL,
                        locusResultsJson TEXT NOT NULL,
                        summaryStatus TEXT NOT NULL,
                        beforeGenotype TEXT NOT NULL,
                        afterGenotype TEXT NOT NULL,
                        hasConflict INTEGER NOT NULL,
                        conflictAccepted INTEGER NOT NULL,
                        confirmed INTEGER NOT NULL,
                        confirmedBy TEXT NOT NULL,
                        confirmedAt TEXT NOT NULL,
                        notes TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "facility_racks", "sortOrder", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "cages", "rackCode", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "genes", "customAssayTypeName", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "gene_assay_versions", "structuredConfigJson", "TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_mice_toeId ON mice(toeId)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "cages", "label", "TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE cages SET label = id WHERE label = ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "mice", "strainId", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "system_settings", "strainLibraryJson", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "mice", "purpose", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "mice", "lifeStage", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "mice", "breedingRole", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "mice", "plannedExperiment", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9
        )

        fun getInstance(context: Context): MouseLabDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MouseLabDatabase::class.java,
                    "mouselab_ai.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun closeAndResetInstance() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}
