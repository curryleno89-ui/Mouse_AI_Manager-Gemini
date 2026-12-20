package com.example.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class RoomConverters {
    @TypeConverter fun stringListToJson(value: List<String>?): String = JSONArray(value ?: emptyList<String>()).toString()
    @TypeConverter fun jsonToStringList(value: String?): List<String> = runCatching {
        val a = JSONArray(value ?: "[]"); (0 until a.length()).map { a.optString(it) }
    }.getOrDefault(emptyList())
    @TypeConverter fun genderToString(value: MouseGender): String = value.name
    @TypeConverter fun stringToGender(value: String): MouseGender = runCatching { MouseGender.valueOf(value) }.getOrElse { MouseGender.from(value) }
    @TypeConverter fun statusToString(value: MouseStatus): String = value.name
    @TypeConverter fun stringToStatus(value: String): MouseStatus = runCatching { MouseStatus.valueOf(value) }.getOrElse { MouseStatus.from(value) }
    @TypeConverter fun assayKindToString(value: PcrStageKind): String = value.name
    @TypeConverter fun stringToAssayKind(value: String): PcrStageKind = runCatching { PcrStageKind.valueOf(value) }.getOrDefault(PcrStageKind.OTHER)
    @TypeConverter fun presetToString(value: MachineGelPreset): String = value.name
    @TypeConverter fun stringToPreset(value: String): MachineGelPreset = runCatching { MachineGelPreset.valueOf(value) }.getOrDefault(MachineGelPreset.CUSTOM)
}

@Entity(tableName = "mice", indices = [Index("toeId")])
data class MouseEntity(
    @PrimaryKey val id: String, val toeId: String, val gender: MouseGender, val strain: String,
    val genotype: String, val cageId: String, val origin: String, val birthDate: String,
    val litterId: String, val status: MouseStatus, val notes: String, val createdAt: String, val updatedAt: String
) {
    fun toDomain(): Mouse = Mouse(id, toeId, gender, strain, genotype, cageId, origin, birthDate, litterId, status, notes, createdAt, updatedAt)
    companion object { fun fromDomain(m: Mouse) = MouseEntity(m.id, m.toeId, m.gender, m.strain, m.genotype, m.cageId, m.origin, m.birthDate, m.litterId, m.status, m.notes, m.createdAt, m.updatedAt) }
}
@Entity(tableName = "cages")
data class CageEntity(@PrimaryKey val id: String, val type: String, val zone: String, val capacity: Int, val notes: String, val rackCode: String) {
    fun toDomain() = Cage(id, type, zone, capacity, notes, rackCode)
    companion object { fun fromDomain(v: Cage) = CageEntity(v.id, v.type, v.zone, v.capacity, v.notes, v.rackCode) }
}
@Entity(tableName = "facility_zones")
data class FacilityZoneEntity(@PrimaryKey val id: String, val name: String, val code: String, val description: String, val color: String, val isDefault: Boolean) {
    fun toDomain() = FacilityZone(id, name, code, description, color, isDefault)
    companion object { fun fromDomain(v: FacilityZone) = FacilityZoneEntity(v.id, v.name, v.code, v.description, v.color, v.isDefault) }
}
@Entity(tableName = "facility_racks")
data class FacilityRackEntity(@PrimaryKey val id: String, val code: String, val name: String, val zone: String, val type: String, val capacity: Int, val description: String, val sortOrder: Int) {
    fun toDomain() = FacilityRack(id, code, name, zone, type, capacity, description, sortOrder)
    companion object { fun fromDomain(v: FacilityRack) = FacilityRackEntity(v.id, v.code, v.name, v.zone, v.type, v.capacity, v.description, v.sortOrder) }
}
@Entity(tableName = "litters")
data class LitterEntity(
    @PrimaryKey val id: String, val cageId: String, val birthCount: Int, val birthDate: String,
    val sireId: String, val damId: String, val deadCount: Int, val notes: String,
    val weanedCount: Int = 0, val archived: Boolean = false
) {
    fun toDomain(): Litter = Litter(id, cageId, birthCount, birthDate, sireId, damId, deadCount, notes, weanedCount, archived)
    fun toDomain(@Suppress("UNUSED_PARAMETER") resolveMouse: (String) -> String, @Suppress("UNUSED_PARAMETER") unused: Int): Litter = toDomain()
    companion object { fun fromDomain(v: Litter) = LitterEntity(v.id, v.cageId, v.birthCount, v.birthDate, v.sireId, v.damId, v.deadCount, v.notes, v.weanedCount, v.archived) }
}
@Entity(tableName = "genotype_tests")
data class GenotypeTestEntity(
    @PrimaryKey val id: String, val mouseId: String, val locus1: String, val locus2: String,
    val combinedGenotype: String, val phase: String, val samplingDate: String, val testDate: String,
    val recommendation: String, val originalGenotype: String, val comparisonStatus: String, val operator: String, val notes: String
) {
    fun toDomain() = GenotypeTest(id, mouseId, locus1, locus2, combinedGenotype, phase, samplingDate, testDate, recommendation, originalGenotype, comparisonStatus, operator, notes)
    companion object {
        fun fromDomain(value: GenotypeTest) = GenotypeTestEntity(
            value.id, value.mouseId, value.locus1, value.locus2, value.combinedGenotype, value.phase,
            value.samplingDate, value.testDate, value.recommendation, value.originalGenotype,
            value.comparisonStatus, value.operator, value.notes
        )
    }
}
@Entity(tableName = "tissue_samplings")
data class TissueSamplingEntity(
    @PrimaryKey val id: String, val mouseIdsJson: String, val tissueSite: String, val experimentName: String,
    val samplingDate: String, val operator: String, val notes: String
) {
    fun toDomain() = TissueSampling(
        id, runCatching {
            val array = JSONArray(mouseIdsJson)
            (0 until array.length()).map { array.optString(it) }
        }.getOrDefault(emptyList()),
        tissueSite, experimentName, samplingDate, operator, notes
    )

    companion object {
        fun fromDomain(value: TissueSampling) = TissueSamplingEntity(
            value.id, JSONArray(value.mouseIds).toString(), value.tissueSite, value.experimentName,
            value.samplingDate, value.operator, value.notes
        )
    }
}
@Entity(tableName = "cage_change_sheets")
data class CageChangeSheetEntity(
    @PrimaryKey val id: String, val rackCode: String, val room: String, val groupLabel: String, val weekNo: Int,
    val year: Int, val dateStart: String, val dateEnd: String, val weekday: String, val litterStart: String,
    val operator: String, val reviewer: String, val notes: String, val recordsJson: String, val status: String,
    val createdAt: String, val updatedAt: String, val changeLogJson: String
) {
    fun toDomain() = CageChangeSheet(
        id, rackCode, room, groupLabel, weekNo, year, dateStart, dateEnd, weekday,
        litterStart, operator, reviewer, notes, recordsJson, status, createdAt, updatedAt, changeLogJson
    )

    companion object {
        fun fromDomain(value: CageChangeSheet) = CageChangeSheetEntity(
            value.id, value.rackCode, value.room, value.groupLabel, value.weekNo, value.year,
            value.dateStart, value.dateEnd, value.weekday, value.litterStart, value.operator,
            value.reviewer, value.notes, encodeCageChangeRecords(value.records), value.status, value.createdAt,
            value.updatedAt, value.changeLogJson
        )
    }
}
@Entity(tableName = "pending_confirmations")
data class PendingConfirmationEntity(
    @PrimaryKey val id: String, val originalPrompt: String, val parsedSummary: String, val actionsJson: String,
    val hasClarificationNeeded: Boolean, val status: String, val createdAt: String, val parseSource: String,
    val modelUsed: String, val fallbackReason: String
) {
    fun toDomain(): PendingConfirmation = PendingConfirmation(
        id, originalPrompt, parsedSummary, decodeActions(actionsJson), hasClarificationNeeded,
        status, createdAt, parseSource, modelUsed, fallbackReason
    )

    companion object {
        fun fromDomain(value: PendingConfirmation): PendingConfirmationEntity = PendingConfirmationEntity(
            value.id, value.originalPrompt, value.parsedSummary, encodeActions(value.actions),
            value.hasClarificationNeeded, value.status, value.createdAt, value.parseSource,
            value.modelUsed, value.fallbackReason
        )

        private fun encodeActions(actions: List<ProposedAction>): String = JSONArray().apply {
            actions.forEach { action ->
                put(org.json.JSONObject().apply {
                    put("id", action.id)
                    put("type", action.type)
                    put("summary", action.summary)
                    put("payloadJson", action.payloadJson)
                    put("missingFields", JSONArray(action.missingFields))
                    put("needsClarification", action.needsClarification)
                    put("clarificationPrompt", action.clarificationPrompt)
                    put("warning", action.warning)
                })
            }
        }.toString()

        private fun decodeActions(json: String): List<ProposedAction> = runCatching {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val missing = item.optJSONArray("missingFields") ?: JSONArray()
                ProposedAction(
                    id = item.optString("id"),
                    type = item.optString("type"),
                    summary = item.optString("summary"),
                    payloadJson = item.optString("payloadJson", "{}"),
                    missingFields = (0 until missing.length()).map { missing.optString(it) },
                    needsClarification = item.optBoolean("needsClarification"),
                    clarificationPrompt = item.optString("clarificationPrompt"),
                    warning = item.optString("warning")
                )
            }
        }.getOrDefault(emptyList())
    }
}
@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String, val timestamp: String, val eventType: String, val targetMiceJson: String,
    val targetCage: String, val targetLitter: String, val details: String, val operatorPrompt: String, val status: String
) {
    fun toDomain() = AuditLog(
        id, timestamp, eventType, runCatching {
            val array = JSONArray(targetMiceJson)
            (0 until array.length()).map { array.optString(it) }
        }.getOrDefault(emptyList()),
        targetCage, targetLitter, details, operatorPrompt, status
    )

    companion object {
        fun fromDomain(value: AuditLog) = AuditLogEntity(
            value.id, value.timestamp, value.eventType, JSONArray(value.targetMice).toString(),
            value.targetCage, value.targetLitter, value.details, value.operatorPrompt, value.status
        )
    }
}
@Entity(tableName = "primer_loci")
data class PrimerLocusEntity(
    @PrimaryKey val id: String, val name: String, val description: String, val systemType: String,
    val forwardPrimer: String, val reversePrimer: String, val reversePrimer2: String, val tm: Double,
    val wtBand: String, val mutBand: String, val creBand: String, val isCustom: Boolean
) {
    fun toDomain() = PrimerLocus(id, name, description, systemType, forwardPrimer, reversePrimer, reversePrimer2, tm, wtBand, mutBand, creBand, isCustom)

    companion object {
        fun fromDomain(value: PrimerLocus) = PrimerLocusEntity(
            value.id, value.name, value.description, value.systemType, value.forwardPrimer,
            value.reversePrimer, value.reversePrimer2, value.tm, value.wtBand, value.mutBand,
            value.creBand, value.isCustom
        )
    }
}
@Entity(tableName = "system_settings")
data class SystemSettingsEntity(
    @PrimaryKey val id: Int = 1, val defaultZone: String = "104副楼二楼鼠房", val defaultOperator: String = "实验员",
    val rackOrderJson: String = "[]", val cageOrderJson: String = "[]", val pinnedMouseIdsJson: String = "[]",
    val nextMouseSeq: Long = 1L
) {
    fun toDomain(): ColonySettings = ColonySettings(
        defaultZone = defaultZone,
        defaultOperator = defaultOperator,
        rackOrder = decodeStringList(rackOrderJson),
        cageOrder = decodeStringList(cageOrderJson),
        pinnedMouseIds = decodeStringList(pinnedMouseIdsJson),
        nextMouseSeq = nextMouseSeq.coerceAtLeast(1L)
    )

    companion object {
        fun fromDomain(value: ColonySettings): SystemSettingsEntity = SystemSettingsEntity(
            defaultZone = value.defaultZone,
            defaultOperator = value.defaultOperator,
            rackOrderJson = JSONArray(value.rackOrder).toString(),
            cageOrderJson = JSONArray(value.cageOrder).toString(),
            pinnedMouseIdsJson = JSONArray(value.pinnedMouseIds).toString(),
            nextMouseSeq = value.nextMouseSeq.coerceAtLeast(1L)
        )

        private fun decodeStringList(json: String): List<String> = runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { array.optString(it) }
        }.getOrDefault(emptyList())
    }
}

@Dao
interface ColonyDao {
    // Observable tables are combined by ColonyRepository into one consistent UI snapshot.
    @Query("SELECT * FROM mice ORDER BY id") fun observeMice(): kotlinx.coroutines.flow.Flow<List<MouseEntity>>
    @Query("SELECT * FROM cages ORDER BY id") fun observeCages(): kotlinx.coroutines.flow.Flow<List<CageEntity>>
    @Query("SELECT * FROM litters ORDER BY birthDate, id") fun observeLitters(): kotlinx.coroutines.flow.Flow<List<LitterEntity>>
    @Query("SELECT * FROM facility_zones ORDER BY name") fun observeZones(): kotlinx.coroutines.flow.Flow<List<FacilityZoneEntity>>
    @Query("SELECT * FROM facility_racks ORDER BY sortOrder, code") fun observeRacks(): kotlinx.coroutines.flow.Flow<List<FacilityRackEntity>>
    @Query("SELECT * FROM genotype_tests ORDER BY testDate") fun observeGenotypeTests(): kotlinx.coroutines.flow.Flow<List<GenotypeTestEntity>>
    @Query("SELECT * FROM tissue_samplings ORDER BY samplingDate") fun observeTissueSamplings(): kotlinx.coroutines.flow.Flow<List<TissueSamplingEntity>>
    @Query("SELECT * FROM cage_change_sheets ORDER BY updatedAt DESC") fun observeCageChangeSheets(): kotlinx.coroutines.flow.Flow<List<CageChangeSheetEntity>>
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC") fun observeAuditLogs(): kotlinx.coroutines.flow.Flow<List<AuditLogEntity>>
    @Query("SELECT * FROM primer_loci ORDER BY name") fun observePrimerLoci(): kotlinx.coroutines.flow.Flow<List<PrimerLocusEntity>>
    @Query("SELECT * FROM pending_confirmations WHERE status = '待确认' ORDER BY createdAt DESC LIMIT 1")
    fun observePendingConfirmation(): kotlinx.coroutines.flow.Flow<PendingConfirmationEntity?>
    @Query("SELECT * FROM mice ORDER BY id") suspend fun getMice(): List<MouseEntity>
    @Query("SELECT * FROM mice WHERE id = :id LIMIT 1") suspend fun getMouse(id: String): MouseEntity?
    @Query("SELECT * FROM mice WHERE toeId = :toeId ORDER BY id") suspend fun getMiceByToeId(toeId: String): List<MouseEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertMouse(value: MouseEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertTissueSampling(value: TissueSamplingEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertPrimerLocus(value: PrimerLocusEntity)
    @Query("DELETE FROM primer_loci WHERE id = :id") suspend fun deletePrimerLocus(id: String)
    @Query("UPDATE pending_confirmations SET status = :status WHERE id = :id") suspend fun updatePendingStatus(id: String, status: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertMice(values: List<MouseEntity>)
    @Query("DELETE FROM mice WHERE id = :id") suspend fun deleteMouse(id: String)
    @Query("SELECT * FROM cages ORDER BY id") suspend fun getCages(): List<CageEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCage(value: CageEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCages(values: List<CageEntity>)
    @Query("DELETE FROM cages WHERE id = :id") suspend fun deleteCage(id: String)
    @Query("SELECT * FROM litters ORDER BY birthDate, id") suspend fun getLitters(): List<LitterEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLitter(value: LitterEntity)
    @Query("DELETE FROM litters WHERE id = :id") suspend fun deleteLitter(id: String)
    @Query("SELECT * FROM facility_zones ORDER BY name") suspend fun getZones(): List<FacilityZoneEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertZone(value: FacilityZoneEntity)
    @Query("DELETE FROM facility_zones WHERE id = :id") suspend fun deleteZone(id: String)
    @Query("SELECT * FROM facility_racks ORDER BY sortOrder, code") suspend fun getRacks(): List<FacilityRackEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertRack(value: FacilityRackEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertRacks(values: List<FacilityRackEntity>)
    @Query("DELETE FROM facility_racks WHERE id IN (:ids)") suspend fun deleteRacks(ids: List<String>)
    @Query("DELETE FROM facility_racks WHERE id = :id") suspend fun deleteRack(id: String)
    @Query("SELECT * FROM genotype_tests ORDER BY testDate") suspend fun getGenotypeTests(): List<GenotypeTestEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertGenotypeTest(value: GenotypeTestEntity)
    @Query("SELECT * FROM tissue_samplings ORDER BY samplingDate") suspend fun getTissueSamplings(): List<TissueSamplingEntity>
    @Query("SELECT * FROM system_settings WHERE id = 1 LIMIT 1") fun observeSettings(): kotlinx.coroutines.flow.Flow<SystemSettingsEntity?>
    @Query("SELECT * FROM system_settings WHERE id = 1 LIMIT 1") suspend fun getSettings(): SystemSettingsEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSettings(value: SystemSettingsEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun savePending(value: PendingConfirmationEntity)
    @Query("SELECT * FROM pending_confirmations WHERE status = '待确认' ORDER BY createdAt DESC LIMIT 1") suspend fun getPendingConfirmation(): PendingConfirmationEntity?
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC") suspend fun getAuditLogs(): List<AuditLogEntity>
    @Query("SELECT * FROM cage_change_sheets ORDER BY updatedAt DESC") suspend fun getCageChangeSheets(): List<CageChangeSheetEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCageChangeSheet(value: CageChangeSheetEntity)
    @Query("DELETE FROM cage_change_sheets WHERE id = :id") suspend fun deleteCageChangeSheet(id: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAuditLog(value: AuditLogEntity)
    @Query("DELETE FROM mice") suspend fun clearMice()
    @Query("DELETE FROM cages") suspend fun clearCages()
    @Query("DELETE FROM litters") suspend fun clearLitters()
}

@Dao
interface GenotypingDao {
    @Query("SELECT * FROM genes ORDER BY name") fun observeGenes(): kotlinx.coroutines.flow.Flow<List<GeneEntity>>
    @Query("SELECT * FROM gene_assay_versions ORDER BY geneId, versionLabel") fun observeAssayVersions(): kotlinx.coroutines.flow.Flow<List<GeneAssayVersionEntity>>
    @Query("SELECT * FROM genotyping_batches ORDER BY date DESC, id") fun observeBatches(): kotlinx.coroutines.flow.Flow<List<GenotypingBatchEntity>>
    @Query("SELECT * FROM genotyping_samples ORDER BY batchId, sampleNumber") fun observeSamples(): kotlinx.coroutines.flow.Flow<List<GenotypingSampleEntity>>
    @Query("SELECT * FROM pcr_tasks ORDER BY id") fun observeTasks(): kotlinx.coroutines.flow.Flow<List<PcrTaskEntity>>
    @Query("SELECT * FROM pcr_gel_images ORDER BY id") fun observeGelImages(): kotlinx.coroutines.flow.Flow<List<PcrGelImageEntity>>
    @Query("SELECT * FROM pcr_lane_mappings ORDER BY gelImageId, laneNumber") fun observeLaneMappings(): kotlinx.coroutines.flow.Flow<List<PcrLaneMappingEntity>>
    @Query("SELECT * FROM pcr_interpretations ORDER BY taskId, sampleNumber") fun observeInterpretations(): kotlinx.coroutines.flow.Flow<List<PcrInterpretationEntity>>
    @Query("SELECT * FROM genes ORDER BY name") suspend fun getGenes(): List<GeneEntity>
    @Query("SELECT * FROM genes WHERE id = :id LIMIT 1") suspend fun getGeneById(id: String): GeneEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertGene(value: GeneEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertGenes(values: List<GeneEntity>)
    @Query("DELETE FROM genes WHERE id = :id") suspend fun deleteGene(id: String)

    @Query("SELECT * FROM gene_assay_versions WHERE geneId = :geneId ORDER BY versionLabel") suspend fun getVersionsForGene(geneId: String): List<GeneAssayVersionEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAssayVersion(value: GeneAssayVersionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAssayVersions(values: List<GeneAssayVersionEntity>)
    @Query("DELETE FROM gene_assay_versions WHERE id = :id") suspend fun deleteAssayVersion(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertBatch(value: GenotypingBatchEntity)
    @Query("SELECT * FROM genotyping_batches WHERE id = :id LIMIT 1") suspend fun getBatchById(id: String): GenotypingBatchEntity?
    @Query("SELECT * FROM genotyping_batches") suspend fun getAllBatchesForCodeAllocation(): List<GenotypingBatchEntity>
    @Query("DELETE FROM genotyping_batches WHERE id = :id") suspend fun deleteBatch(id: String)

    @Query("SELECT * FROM genotyping_samples WHERE batchId = :batchId ORDER BY sampleNumber") suspend fun getSamplesForBatch(batchId: String): List<GenotypingSampleEntity>
    @Query("SELECT * FROM genotyping_samples") suspend fun getAllSamplesForLookup(): List<GenotypingSampleEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertSample(value: GenotypingSampleEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertSamples(values: List<GenotypingSampleEntity>)
    @Query("DELETE FROM genotyping_samples WHERE id = :id") suspend fun deleteSample(id: String)

    @Query("SELECT * FROM pcr_tasks WHERE id = :id LIMIT 1") suspend fun getTaskById(id: String): PcrTaskEntity?
    @Query("SELECT * FROM pcr_tasks WHERE batchId = :batchId") suspend fun getTasksForBatch(batchId: String): List<PcrTaskEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertTask(value: PcrTaskEntity)
    @Query("DELETE FROM pcr_tasks WHERE id = :id") suspend fun deleteTask(id: String)

    @Query("SELECT * FROM pcr_gel_images WHERE taskId = :taskId ORDER BY id") suspend fun getGelImagesForTask(taskId: String): List<PcrGelImageEntity>
    @Query("SELECT * FROM pcr_gel_images WHERE id = :id LIMIT 1") suspend fun getGelImageById(id: String): PcrGelImageEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertGelImage(value: PcrGelImageEntity)
    @Query("DELETE FROM pcr_gel_images WHERE id = :id") suspend fun deleteGelImage(id: String)

    @Query("SELECT * FROM pcr_lane_mappings WHERE gelImageId = :gelId ORDER BY laneNumber") suspend fun getLaneMappingsForGel(gelId: String): List<PcrLaneMappingEntity>
    @Query("SELECT * FROM pcr_lane_mappings WHERE gelImageId = :gelId") suspend fun getAllLaneMappingsForGel(gelId: String): List<PcrLaneMappingEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLaneMapping(value: PcrLaneMappingEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLaneMappings(values: List<PcrLaneMappingEntity>)
    @Query("DELETE FROM pcr_lane_mappings WHERE id = :id") suspend fun deleteLaneMapping(id: String)

    @Query("SELECT * FROM pcr_interpretations WHERE taskId = :taskId ORDER BY sampleNumber") suspend fun getInterpretationsForTask(taskId: String): List<PcrInterpretationEntity>
    @Query("SELECT * FROM pcr_interpretations WHERE batchId = :batchId ORDER BY sampleNumber") suspend fun getAllInterpretationsForBatch(batchId: String): List<PcrInterpretationEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertInterpretation(value: PcrInterpretationEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertInterpretations(values: List<PcrInterpretationEntity>)
    @Query("DELETE FROM pcr_interpretations WHERE id = :id") suspend fun deleteInterpretation(id: String)
}

@Entity(tableName = "genes")
data class GeneEntity(
    @PrimaryKey val id: String, val name: String, val shortName: String, val assayType: String,
    val customAssayTypeName: String, val description: String, val species: String,
    val isActive: Boolean, val currentVersionId: String,
    @ColumnInfo(defaultValue = "''") val defaultNotes: String = ""
) {
    fun toDomain() = Gene(id, name, shortName, assayType, customAssayTypeName, description, species, isActive, currentVersionId, defaultNotes)
    companion object {
        fun fromDomain(value: Gene) = GeneEntity(
            value.id, value.name, value.shortName, value.assayType, value.customAssayTypeName,
            value.description, value.species, value.isActive, value.currentVersionId, value.defaultNotes
        )
    }
}
@Entity(tableName = "gene_assay_versions")
data class GeneAssayVersionEntity(@PrimaryKey val id: String, val geneId: String, val versionLabel: String, val payloadJson: String) {
    fun toDomain(): GeneAssayVersion = GenotypingJson.decodeAssayVersion(id, geneId, versionLabel, payloadJson)
    companion object {
        fun fromDomain(value: GeneAssayVersion) = GeneAssayVersionEntity(
            value.id, value.geneId, value.versionLabel, GenotypingJson.encodeAssayVersion(value)
        )
    }
}
@Entity(tableName = "genotyping_batches")
data class GenotypingBatchEntity(
    @PrimaryKey val id: String,
    val name: String,
    val date: String,
    val operator: String,
    val notes: String,
    val status: String,
    @ColumnInfo(defaultValue = "''") val batchCode: String = "",
    @ColumnInfo(defaultValue = "''") val createdAt: String = "",
    @ColumnInfo(defaultValue = "'[]'") val selectedGeneIdsJson: String = "[]",
    @ColumnInfo(defaultValue = "1") val nextSampleNumber: Int = 1
) {
    fun toDomain() = GenotypingBatch(
        id, batchCode, name, date, operator, notes, status, createdAt, nextSampleNumber,
        runCatching { val a = JSONArray(selectedGeneIdsJson); (0 until a.length()).map { a.optString(it) } }.getOrDefault(emptyList())
    )
    companion object {
        fun fromDomain(value: GenotypingBatch) = GenotypingBatchEntity(
            value.id, value.name, value.date, value.operator, value.notes, value.status,
            value.batchCode, value.createdAt, JSONArray(value.selectedGeneIds).toString(), value.nextSampleNumber
        )
    }
}
@Entity(tableName = "genotyping_samples")
data class GenotypingSampleEntity(@PrimaryKey val id: String, val batchId: String, val mouseId: String, val sampleNumber: Int, val geneIdsJson: String, val clipStatus: String) {
    fun toDomain(): GenotypingSample = runCatching {
        val payload = JSONObject(geneIdsJson)
        GenotypingSample(
            id, batchId, mouseId, sampleNumber,
            selectedGeneIds = (0 until payload.optJSONArray("selectedGeneIds").let { it?.length() ?: 0 }).map { payload.getJSONArray("selectedGeneIds").optString(it) },
            clipStatus = clipStatus,
            toeIdSnapshot = payload.optString("toeIdSnapshot", ""),
            cageIdSnapshot = payload.optString("cageIdSnapshot", ""),
            recommendedGeneIds = (0 until payload.optJSONArray("recommendedGeneIds").let { it?.length() ?: 0 }).map { payload.getJSONArray("recommendedGeneIds").optString(it) },
            litterIdSnapshot = payload.optString("litterIdSnapshot", ""),
            genderSnapshot = payload.optString("genderSnapshot", "未定")
        )
    }.getOrElse {
        GenotypingSample(id, batchId, mouseId, sampleNumber, runCatching {
            val a = org.json.JSONArray(geneIdsJson); (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList()), clipStatus)
    }
    companion object {
        fun fromDomain(value: GenotypingSample) = GenotypingSampleEntity(
            value.id, value.batchId, value.mouseId, value.sampleNumber,
            JSONObject().apply {
                put("selectedGeneIds", JSONArray(value.selectedGeneIds))
                put("toeIdSnapshot", value.toeIdSnapshot)
                put("cageIdSnapshot", value.cageIdSnapshot)
                put("recommendedGeneIds", JSONArray(value.recommendedGeneIds))
                put("litterIdSnapshot", value.litterIdSnapshot)
                put("genderSnapshot", value.genderSnapshot)
            }.toString(), value.clipStatus
        )
    }
}
@Entity(tableName = "pcr_tasks")
data class PcrTaskEntity(@PrimaryKey val id: String, val batchId: String, val name: String, val geneId: String, val payloadJson: String) {
    fun toDomain(): PCRTask = GenotypingJson.decodeTask(id, batchId, name, geneId, payloadJson)
    companion object {
        fun fromDomain(value: PCRTask) = PcrTaskEntity(
            value.id, value.batchId, value.name, value.geneId, GenotypingJson.encodeTask(value)
        )
    }
}
@Entity(tableName = "pcr_gel_images")
data class PcrGelImageEntity(@PrimaryKey val id: String, val taskId: String, val imagePath: String, val payloadJson: String) {
    fun toDomain(): PCRGelImage = GenotypingJson.decodeGel(id, taskId, imagePath, payloadJson)
    companion object {
        fun fromDomain(value: PCRGelImage) = PcrGelImageEntity(
            value.id, value.taskId, value.imagePath, GenotypingJson.encodeGel(value)
        )
    }
}
@Entity(tableName = "pcr_lane_mappings")
data class PcrLaneMappingEntity(@PrimaryKey val id: String, val gelImageId: String, val taskId: String, val laneNumber: Int, val laneType: String, val sampleId: String?, val sampleNumber: Int?, val isEnabled: Boolean, val confirmed: Boolean) {
    fun toDomain() = PCRLaneMapping(id, gelImageId, taskId, laneNumber, laneType, sampleId, sampleNumber, isEnabled, confirmed)
    companion object {
        fun fromDomain(value: PCRLaneMapping) = PcrLaneMappingEntity(
            value.id, value.gelImageId, value.taskId, value.laneNumber, value.laneType,
            value.sampleId, value.sampleNumber, value.isEnabled, value.confirmed
        )
    }
}
@Entity(tableName = "pcr_interpretations")
data class PcrInterpretationEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val batchId: String,
    val sampleId: String,
    val sampleNumber: Int,
    val mouseId: String,
    val geneId: String,
    val geneName: String,
    val gelImageId: String,
    val laneNumber: Int,
    val resultValue: String,
    val version: Int,
    val revisionsJson: String,
    @ColumnInfo(defaultValue = "''") val notes: String = ""
) {
    fun toDomain(): PCRInterpretation = PCRInterpretation(
        id, taskId, batchId, sampleId, sampleNumber, mouseId, geneId, geneName,
        gelImageId, laneNumber, resultValue, version, decodeRevisions(revisionsJson), notes
    )

    companion object {
        fun fromDomain(value: PCRInterpretation): PcrInterpretationEntity =
            PcrInterpretationEntity(
                value.id, value.taskId, value.batchId, value.sampleId, value.sampleNumber,
                value.mouseId, value.geneId, value.geneName, value.gelImageId, value.laneNumber ?: 0,
                value.resultValue, value.version, encodeRevisions(value.revisions), value.notes
            )

        private fun encodeRevisions(values: List<GelInterpretationRevision>): String =
            JSONArray().apply {
                values.forEach { revision ->
                    put(org.json.JSONObject().apply {
                        put("resultValue", revision.resultValue)
                        put("version", revision.version)
                    })
                }
            }.toString()

        private fun decodeRevisions(json: String): List<GelInterpretationRevision> = runCatching {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                GelInterpretationRevision(
                    resultValue = item.optString("resultValue", ""),
                    version = item.optInt("version", 1)
                )
            }
        }.getOrDefault(emptyList())
    }
}

@Database(
    entities = [
        MouseEntity::class, CageEntity::class, FacilityZoneEntity::class, FacilityRackEntity::class,
        LitterEntity::class, GenotypeTestEntity::class, TissueSamplingEntity::class, CageChangeSheetEntity::class,
        PendingConfirmationEntity::class, AuditLogEntity::class, PrimerLocusEntity::class, SystemSettingsEntity::class,
        GeneEntity::class, GeneAssayVersionEntity::class, GenotypingBatchEntity::class, GenotypingSampleEntity::class,
        PcrTaskEntity::class, PcrGelImageEntity::class, PcrLaneMappingEntity::class, PcrInterpretationEntity::class
    ],
    version = 7,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class MouseLabDatabase : RoomDatabase() {
    abstract fun colonyDao(): ColonyDao
    abstract fun genotypingDao(): GenotypingDao

    companion object {
        @Volatile
        private var INSTANCE: MouseLabDatabase? = null

        fun getInstance(context: Context): MouseLabDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: create(context.applicationContext).also { INSTANCE = it }
            }

        fun closeAndResetInstance() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "mice", "toeId")) {
                    db.execSQL("ALTER TABLE mice ADD COLUMN toeId TEXT NOT NULL DEFAULT ''")
                    db.execSQL("UPDATE mice SET toeId = CASE WHEN id LIKE 'M-%' THEN substr(id, length(id)-3, 4) ELSE id END")
                }
                db.execSQL("CREATE TEMP TABLE mouse_id_map(oldId TEXT PRIMARY KEY, newId TEXT NOT NULL)")
                val firstAvailableSequence = db.query("SELECT COALESCE(MAX(CAST(substr(id, -6) AS INTEGER)), 0) + 1 FROM mice WHERE id LIKE 'M-%'").use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else 1L
                }
                db.query("SELECT id FROM mice WHERE id NOT LIKE 'M-%' ORDER BY id").use { cursor ->
                    var seq = firstAvailableSequence
                    while (cursor.moveToNext()) {
                        val oldId = cursor.getString(0)
                        val newId = "M-2026-" + seq.toString().padStart(6, '0')
                        db.execSQL("INSERT INTO mouse_id_map(oldId,newId) VALUES(?,?)", arrayOf(oldId,newId))
                        seq++
                    }
                }
                db.execSQL("UPDATE mice SET id = (SELECT newId FROM mouse_id_map WHERE oldId = mice.id) WHERE id IN (SELECT oldId FROM mouse_id_map)")
                db.execSQL("UPDATE litters SET sireId = COALESCE((SELECT newId FROM mouse_id_map WHERE oldId = litters.sireId), sireId), damId = COALESCE((SELECT newId FROM mouse_id_map WHERE oldId = litters.damId), damId)")
                db.execSQL("UPDATE genotype_tests SET mouseId = COALESCE((SELECT newId FROM mouse_id_map WHERE oldId = genotype_tests.mouseId), mouseId)")
                db.query("SELECT oldId,newId FROM mouse_id_map").use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldId = cursor.getString(0)
                        val newId = cursor.getString(1)
                        db.execSQL("UPDATE tissue_samplings SET mouseIdsJson = REPLACE(mouseIdsJson, ?, ?)", arrayOf(oldId, newId))
                        db.execSQL("UPDATE audit_logs SET targetMiceJson = REPLACE(targetMiceJson, ?, ?)", arrayOf(oldId, newId))
                        db.execSQL("UPDATE system_settings SET pinnedMouseIdsJson = REPLACE(pinnedMouseIdsJson, ?, ?)", arrayOf(oldId, newId))
                    }
                }
                if (!hasColumn(db, "system_settings", "nextMouseSeq")) {
                    db.execSQL("ALTER TABLE system_settings ADD COLUMN nextMouseSeq INTEGER NOT NULL DEFAULT 1")
                }
                db.execSQL("UPDATE system_settings SET nextMouseSeq = MAX(nextMouseSeq, COALESCE((SELECT MAX(CAST(substr(id, -6) AS INTEGER)) + 1 FROM mice WHERE id LIKE 'M-%'), 1))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_mice_toeId ON mice(toeId)")
                db.execSQL("DROP TABLE mouse_id_map")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "litters", "weanedCount")) db.execSQL("ALTER TABLE litters ADD COLUMN weanedCount INTEGER NOT NULL DEFAULT 0")
                if (!hasColumn(db, "litters", "archived")) db.execSQL("ALTER TABLE litters ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS genes (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, shortName TEXT NOT NULL, assayType TEXT NOT NULL, customAssayTypeName TEXT NOT NULL, description TEXT NOT NULL, species TEXT NOT NULL, isActive INTEGER NOT NULL, currentVersionId TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS gene_assay_versions (id TEXT NOT NULL PRIMARY KEY, geneId TEXT NOT NULL, versionLabel TEXT NOT NULL, payloadJson TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS genotyping_batches (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, date TEXT NOT NULL, operator TEXT NOT NULL, notes TEXT NOT NULL, status TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS genotyping_samples (id TEXT NOT NULL PRIMARY KEY, batchId TEXT NOT NULL, mouseId TEXT NOT NULL, sampleNumber INTEGER NOT NULL, geneIdsJson TEXT NOT NULL, clipStatus TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS pcr_tasks (id TEXT NOT NULL PRIMARY KEY, batchId TEXT NOT NULL, name TEXT NOT NULL, geneId TEXT NOT NULL, payloadJson TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS pcr_gel_images (id TEXT NOT NULL PRIMARY KEY, taskId TEXT NOT NULL, imagePath TEXT NOT NULL, payloadJson TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS pcr_lane_mappings (id TEXT NOT NULL PRIMARY KEY, gelImageId TEXT NOT NULL, taskId TEXT NOT NULL, laneNumber INTEGER NOT NULL, laneType TEXT NOT NULL, sampleId TEXT, sampleNumber INTEGER, isEnabled INTEGER NOT NULL, confirmed INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS pcr_interpretations (id TEXT NOT NULL PRIMARY KEY, taskId TEXT NOT NULL, batchId TEXT NOT NULL, sampleId TEXT NOT NULL, sampleNumber INTEGER NOT NULL, mouseId TEXT NOT NULL, geneId TEXT NOT NULL, geneName TEXT NOT NULL, gelImageId TEXT NOT NULL, laneNumber INTEGER NOT NULL, resultValue TEXT NOT NULL, version INTEGER NOT NULL, revisionsJson TEXT NOT NULL)")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "genotyping_batches", "batchCode")) {
                    db.execSQL("ALTER TABLE genotyping_batches ADD COLUMN batchCode TEXT NOT NULL DEFAULT ''")
                }
                if (!hasColumn(db, "genotyping_batches", "createdAt")) {
                    db.execSQL("ALTER TABLE genotyping_batches ADD COLUMN createdAt TEXT NOT NULL DEFAULT ''")
                }
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "genes", "defaultNotes")) {
                    db.execSQL("ALTER TABLE genes ADD COLUMN defaultNotes TEXT NOT NULL DEFAULT ''")
                }
                if (!hasColumn(db, "genotyping_batches", "selectedGeneIdsJson")) {
                    db.execSQL("ALTER TABLE genotyping_batches ADD COLUMN selectedGeneIdsJson TEXT NOT NULL DEFAULT '[]'")
                }
                if (!hasColumn(db, "genotyping_batches", "nextSampleNumber")) {
                    db.execSQL("ALTER TABLE genotyping_batches ADD COLUMN nextSampleNumber INTEGER NOT NULL DEFAULT 1")
                }
            }
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "pcr_interpretations", "notes")) {
                    db.execSQL("ALTER TABLE pcr_interpretations ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                }
            }
        }
        val ALL_MIGRATIONS = arrayOf(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean =
            db.query("PRAGMA table_info($table)").use { cursor ->
                val index = cursor.getColumnIndex("name")
                var found = false
                while (cursor.moveToNext()) if (cursor.getString(index) == column) found = true
                found
            }
        fun create(context: Context, name: String = "mouselab.db"): MouseLabDatabase =
            Room.databaseBuilder(context, MouseLabDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
    }
}


/** Explicit JSON snapshots keep nested assay/task/viewer settings stable across database reopen. */
private object GenotypingJson {
    private fun JSONObject.obj(key: String) = optJSONObject(key) ?: JSONObject()
    private fun JSONObject.arr(key: String) = optJSONArray(key) ?: JSONArray()
    private fun JSONObject.str(key: String, fallback: String = "") = optString(key, fallback).let { if (it == "null") fallback else it }
    private fun JSONObject.num(key: String, fallback: Double = 0.0) = if (has(key) && !isNull(key)) optDouble(key, fallback) else fallback
    private fun JSONObject.int(key: String, fallback: Int = 0) = if (has(key) && !isNull(key)) optInt(key, fallback) else fallback
    private fun JSONObject.bool(key: String, fallback: Boolean = false) = if (has(key) && !isNull(key)) optBoolean(key, fallback) else fallback
    private fun <T> JSONArray.mapItems(block: (JSONObject) -> T): List<T> =
        (0 until length()).mapNotNull { optJSONObject(it)?.let(block) }

    private fun primer(v: PrimerSpec) = JSONObject().apply {
        put("id",v.id); put("name",v.name); put("direction",v.direction); put("sequence",v.sequence)
        put("volumeUl",v.volumeUl); put("systemTag",v.systemTag.name); put("targetSystem",v.targetSystem.name)
    }
    private fun readPrimer(o: JSONObject) = PrimerSpec(
        id=o.str("id",UUID.randomUUID().toString()), name=o.str("name"),
        direction=o.str("direction"), sequence=o.str("sequence"), volumeUl=o.num("volumeUl"),
        systemTag=runCatching { PcrSystemTag.valueOf(o.str("systemTag","PRIMARY")) }.getOrDefault(PcrSystemTag.PRIMARY),
        targetSystem=runCatching { PcrSystemTag.valueOf(o.str("targetSystem",o.str("systemTag","PRIMARY"))) }.getOrDefault(PcrSystemTag.PRIMARY)
    )
    private fun ingredient(v: PcrRecipeIngredient) = JSONObject().apply {
        put("name",v.name); put("singleRxnVolumeUl",v.singleRxnVolumeUl); put("unit",v.unit); put("isCommonMasterMix",v.isCommonMasterMix); put("notes",v.notes)
    }
    private fun readIngredient(o: JSONObject) = PcrRecipeIngredient(
        o.str("name"),o.num("singleRxnVolumeUl"),o.str("unit","μL"),o.bool("isCommonMasterMix"),o.str("notes")
    )
    private fun stage(v: PcrProgramStage) = JSONObject().apply {
        put("id",v.id); put("name",v.name); put("kind",v.kind.name); put("cycles",v.cycles)
        put("steps",JSONArray().apply { v.steps.forEach { s -> put(JSONObject().apply {
            put("id",s.id); put("stepNumber",s.stepNumber); put("temperatureC",s.temperatureC)
            put("durationValue",s.durationValue); put("durationUnit",s.durationUnit)
        }) } })
    }
    private fun readStage(o: JSONObject) = PcrProgramStage(
        id=o.str("id",UUID.randomUUID().toString()), name=o.str("name"),
        kind=runCatching { PcrStageKind.valueOf(o.str("kind","OTHER")) }.getOrDefault(PcrStageKind.OTHER),
        cycles=o.int("cycles",1), steps=o.arr("steps").mapItems { s ->
            PcrTempStep(s.str("id",UUID.randomUUID().toString()),s.int("stepNumber",1),s.num("temperatureC"),s.int("durationValue"),s.str("durationUnit","s"))
        }
    )
    fun encodeAssayVersion(v: GeneAssayVersion) = JSONObject().apply {
        put("versionNumber",v.versionNumber); put("primerF",v.primerF); put("primerR1",v.primerR1); put("primerR2",v.primerR2)
        put("tm",v.tm); put("interpretationOptions",JSONArray(v.interpretationOptions))
        put("positiveControlInfo",v.positiveControlInfo); put("negativeControlInfo",v.negativeControlInfo)
        put("legacyProgramNeedsReview",v.legacyProgramNeedsReview); put("controlPcrProgram",v.controlPcrProgram)
        put("createdAt",v.createdAt)
        put("primers",JSONArray().apply { v.primers.forEach { put(primer(it)) } })
        put("expectedBands",JSONArray().apply { v.expectedBands.forEach { b -> put(JSONObject().apply {
            put("label",b.label); put("sizeBp",b.sizeBp); put("shouldAppear",b.shouldAppear)
            put("targetSystem",b.targetSystem.name); put("meaning",b.meaning)
        }) } })
        put("genotypeRules",JSONArray().apply { v.genotypeRules.forEach { r -> put(JSONObject().apply {
            put("id",r.id); put("resultLabel",r.resultLabel); put("requiredBands",JSONObject().apply { r.bandStates.forEach { (k,value) -> put(k,value) } }); put("notes",r.notes)
        }) } })
        put("recipeItems",JSONArray().apply { v.recipeItems.forEach { put(ingredient(it)) } })
        put("totalVolumeUl",v.totalVolumeUl); put("autoCalcWater",v.autoCalcWater); put("pcrProgram",v.pcrProgram)
        put("programStages",JSONArray().apply { v.programStages.forEach { put(stage(it)) } })
        put("controlPrimers",JSONArray().apply { v.controlPrimers.forEach { put(primer(it)) } })
        put("controlRecipeItems",JSONArray().apply { v.controlRecipeItems.forEach { put(ingredient(it)) } })
        put("controlTotalVolumeUl",v.controlTotalVolumeUl); put("controlAutoCalcWater",v.controlAutoCalcWater)
        put("controlProgramStages",JSONArray().apply { v.controlProgramStages.forEach { put(stage(it)) } })
        put("notes",v.notes)
    }.toString()
    fun decodeAssayVersion(id:String,geneId:String,label:String,json:String):GeneAssayVersion = runCatching {
        val o=JSONObject(json)
        GeneAssayVersion(
            id=id,geneId=geneId,versionLabel=label,versionNumber=o.int("versionNumber",1),
            primerF=o.str("primerF"),primerR1=o.str("primerR1"),primerR2=o.str("primerR2"),
            tm=o.num("tm",60.0),interpretationOptions=(0 until o.arr("interpretationOptions").length()).map { o.arr("interpretationOptions").optString(it) },
            positiveControlInfo=o.str("positiveControlInfo"),negativeControlInfo=o.str("negativeControlInfo"),
            legacyProgramNeedsReview=o.bool("legacyProgramNeedsReview"),controlPcrProgram=o.str("controlPcrProgram"),
            createdAt=o.str("createdAt",nowIso()),
            primers=o.arr("primers").mapItems(::readPrimer),
            expectedBands=o.arr("expectedBands").mapItems {
                GeneBandSpec(it.str("label"),if(it.isNull("sizeBp")) null else it.int("sizeBp"),it.bool("shouldAppear",true),
                    runCatching { PcrSystemTag.valueOf(it.str("targetSystem","PRIMARY")) }.getOrDefault(PcrSystemTag.PRIMARY),it.str("meaning"))
            },
            genotypeRules=o.arr("genotypeRules").mapItems { r ->
                val bands=r.obj("requiredBands"); val map=mutableMapOf<String,Boolean>()
                bands.keys().forEach { k -> map[k]=bands.optBoolean(k) }
                GenotypeComboRule(r.str("id",UUID.randomUUID().toString()),r.str("resultLabel"),map,map,r.str("notes"))
            },
            recipeItems=o.arr("recipeItems").mapItems(::readIngredient), totalVolumeUl=o.num("totalVolumeUl",20.0),
            autoCalcWater=o.bool("autoCalcWater"),pcrProgram=o.str("pcrProgram"),
            programStages=o.arr("programStages").mapItems(::readStage),
            controlPrimers=o.arr("controlPrimers").mapItems(::readPrimer),
            controlRecipeItems=o.arr("controlRecipeItems").mapItems(::readIngredient),
            controlTotalVolumeUl=o.num("controlTotalVolumeUl",20.0),
            controlAutoCalcWater=o.bool("controlAutoCalcWater"),
            controlProgramStages=o.arr("controlProgramStages").mapItems(::readStage),notes=o.str("notes")
        )
    }.getOrElse { GeneAssayVersion(id=id,geneId=geneId,versionLabel=label) }

    private fun recipeLine(v:PcrRecipeLine)=JSONObject().apply {
        put("name",v.name);put("singleRxnVolumeUl",v.singleRxnVolumeUl);put("calculatedVolumeUl",v.calculatedVolumeUl)
        put("actualVolumeUl",v.actualVolumeUl);put("reactionMultiplier",v.reactionMultiplier)
        put("isCommonMasterMix",v.isCommonMasterMix);put("isOverridden",v.isOverridden)
        put("overrideReason",v.overrideReason);put("overrideOperator",v.overrideOperator);put("unit",v.unit)
    }
    private fun readRecipeLine(o:JSONObject)=PcrRecipeLine(
        o.str("name"),o.num("singleRxnVolumeUl"),o.num("calculatedVolumeUl"),
        o.num("actualVolumeUl",o.num("calculatedVolumeUl")),o.int("reactionMultiplier"),
        o.bool("isCommonMasterMix"),o.bool("isOverridden"),o.str("overrideReason"),o.str("overrideOperator"),o.str("unit","μL")
    )
    private fun snapshot(v:PcrRecipeSnapshot)=JSONObject().apply {
        put("items",JSONArray().apply { v.items.forEach { put(recipeLine(it)) } })
        put("expectedBandsSummary",v.expectedBandsSummary)
        put("programStages",JSONArray().apply { v.programStages.forEach { put(stage(it)) } })
        put("interpretationOptions",JSONArray(v.interpretationOptions))
        put("systemTitle",v.systemTitle);put("totalVolumeUl",v.totalVolumeUl);put("primerSummary",v.primerSummary)
        put("pcrProgram",v.pcrProgram);put("positiveControlInfo",v.positiveControlInfo)
    }
    private fun readSnapshot(o:JSONObject)=PcrRecipeSnapshot(
        o.arr("items").mapItems(::readRecipeLine),o.str("expectedBandsSummary"),o.arr("programStages").mapItems(::readStage),
        (0 until o.arr("interpretationOptions").length()).map { o.arr("interpretationOptions").optString(it) },
        o.str("systemTitle","目标基因体系"),o.num("totalVolumeUl",20.0),o.str("primerSummary"),
        o.str("pcrProgram"),o.str("positiveControlInfo")
    )
    fun encodeTask(v:PCRTask)=JSONObject().apply {
        put("geneName",v.geneName);put("assayVersionId",v.assayVersionId);put("sampleIds",JSONArray(v.sampleIds))
        put("calculation",JSONObject().apply {
            put("sampleCount",v.calculation.sampleCount);put("samplesPerRow",v.calculation.samplesPerRow)
            put("rowsNeeded",v.calculation.rowsNeeded);put("positiveControls",v.calculation.positiveControls)
            put("negativeControls",v.calculation.negativeControls);put("ladderLanes",v.calculation.ladderLanes)
            put("totalReactions",v.calculation.totalReactions);put("isValid",v.calculation.isValid)
            put("gelFormatWells",v.calculation.gelFormatWells);put("blockReason",v.calculation.blockReason)
        })
        put("recipeSnapshot",snapshot(v.recipeSnapshot));put("controlRecipeSnapshot",v.controlRecipeSnapshot?.let(::snapshot))
        put("status",v.status);put("operator",v.operator);put("experimentDate",v.experimentDate);put("notes",v.notes)
        put("createdAt",v.createdAt);put("sampleNumbers",JSONArray(v.sampleNumbers));put("gelFormatWells",v.gelFormatWells)
        put("assayVersionLabel",v.assayVersionLabel);put("assayType",v.assayType)
    }.toString()
    fun decodeTask(id:String,batchId:String,name:String,geneId:String,json:String):PCRTask=runCatching {
        val o=JSONObject(json);val m=o.obj("calculation")
        PCRTask(id,batchId,name,geneId,o.str("geneName"),o.str("assayVersionId"),
            (0 until o.arr("sampleIds").length()).map { o.arr("sampleIds").optString(it) },
            PcrMixCalculation(m.int("sampleCount"),m.int("samplesPerRow",23),m.int("rowsNeeded"),
                m.int("positiveControls"),m.int("negativeControls"),m.int("ladderLanes"),m.int("totalReactions"),m.bool("isValid"),
                m.int("gelFormatWells",25),m.str("blockReason")),
            readSnapshot(o.obj("recipeSnapshot")),if(o.isNull("controlRecipeSnapshot")) null else readSnapshot(o.obj("controlRecipeSnapshot")),
            o.str("status","待实验"),o.str("operator"),o.str("experimentDate"),o.str("notes"),
            o.str("createdAt"),(0 until o.arr("sampleNumbers").length()).map { o.arr("sampleNumbers").optInt(it) },o.int("gelFormatWells",25),
            o.str("assayVersionLabel"),o.str("assayType"))
    }.getOrElse { PCRTask(id=id,batchId=batchId,name=name,geneId=geneId) }

    fun encodeGel(v:PCRGelImage)=JSONObject().apply {
        put("imageWidth",v.imageWidth);put("imageHeight",v.imageHeight);put("machinePreset",v.machinePreset.name)
        put("lanesPerRow",v.lanesPerRow);put("rowCount",v.rowCount);put("zoomScale",v.zoomScale.toDouble())
        put("horizontalAdjust",v.horizontalAdjust.toDouble());put("verticalAdjust",v.verticalAdjust.toDouble())
        put("offsetX",v.offsetX.toDouble());put("offsetY",v.offsetY.toDouble())
        put("overlayOffsetX",v.overlayOffsetX.toDouble());put("overlayOffsetY",v.overlayOffsetY.toDouble())
        put("showOverlay",v.showOverlay);put("notes",v.notes);put("displayOrder",v.displayOrder)
    }.toString()
    fun decodeGel(id:String,taskId:String,path:String,json:String):PCRGelImage=runCatching {
        val o=JSONObject(json)
        PCRGelImage(id,taskId,path,o.int("imageWidth"),o.int("imageHeight"),
            runCatching { MachineGelPreset.valueOf(o.str("machinePreset","CUSTOM")) }.getOrDefault(MachineGelPreset.CUSTOM),
            o.int("lanesPerRow",25),o.int("rowCount",1),o.num("zoomScale",1.0).toFloat(),
            o.num("horizontalAdjust").toFloat(),o.num("verticalAdjust").toFloat(),
            o.num("overlayOffsetX").toFloat(),o.num("overlayOffsetY").toFloat(),o.bool("showOverlay",true),o.str("notes"),o.int("displayOrder"),
            o.num("offsetX").toFloat(),o.num("offsetY").toFloat())
    }.getOrElse { PCRGelImage(id=id,taskId=taskId,imagePath=path) }
}
