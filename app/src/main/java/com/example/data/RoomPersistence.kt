package com.example.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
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
)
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
)

@Dao
interface ColonyDao {
    @Query("SELECT * FROM mice ORDER BY id") suspend fun getMice(): List<MouseEntity>
    @Query("SELECT * FROM mice ORDER BY id") fun observeMice(): kotlinx.coroutines.flow.Flow<List<MouseEntity>>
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
    @Query("DELETE FROM cages WHERE id = :id") suspend fun deleteCage(id: String)
    @Query("SELECT * FROM litters ORDER BY birthDate, id") suspend fun getLitters(): List<LitterEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertLitter(value: LitterEntity)
    @Query("DELETE FROM litters WHERE id = :id") suspend fun deleteLitter(id: String)
    @Query("SELECT * FROM facility_zones ORDER BY name") suspend fun getZones(): List<FacilityZoneEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertZone(value: FacilityZoneEntity)
    @Query("DELETE FROM facility_zones WHERE id = :id") suspend fun deleteZone(id: String)
    @Query("SELECT * FROM facility_racks ORDER BY sortOrder, code") suspend fun getRacks(): List<FacilityRackEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertRack(value: FacilityRackEntity)
    @Query("DELETE FROM facility_racks WHERE id = :id") suspend fun deleteRack(id: String)
    @Query("SELECT * FROM genotype_tests ORDER BY testDate") suspend fun getGenotypeTests(): List<GenotypeTestEntity>
    @Query("SELECT * FROM tissue_samplings ORDER BY samplingDate") suspend fun getTissueSamplings(): List<TissueSamplingEntity>
    @Query("SELECT * FROM system_settings WHERE id = 1 LIMIT 1") suspend fun getSettings(): SystemSettingsEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSettings(value: SystemSettingsEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun savePending(value: PendingConfirmationEntity)
    @Query("SELECT * FROM pending_confirmations WHERE status = '待确认' ORDER BY createdAt DESC LIMIT 1") suspend fun getPendingConfirmation(): PendingConfirmationEntity?
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC") suspend fun getAuditLogs(): List<AuditLogEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAuditLog(value: AuditLogEntity)
    @Query("DELETE FROM mice") suspend fun clearMice()
    @Query("DELETE FROM cages") suspend fun clearCages()
    @Query("DELETE FROM litters") suspend fun clearLitters()
}

@Dao
interface GenotypingDao {
    @Query("SELECT * FROM genes ORDER BY name") suspend fun getGenes(): List<GeneEntity>
    @Query("SELECT * FROM gene_assay_versions WHERE geneId = :geneId ORDER BY versionLabel") suspend fun getVersionsForGene(geneId: String): List<GeneAssayVersionEntity>
    @Query("SELECT * FROM genotyping_samples WHERE batchId = :batchId ORDER BY sampleNumber") suspend fun getSamplesForBatch(batchId: String): List<GenotypingSampleEntity>
    @Query("SELECT * FROM pcr_tasks WHERE id = :id LIMIT 1") suspend fun getTaskById(id: String): PcrTaskEntity?
    @Query("SELECT * FROM pcr_gel_images WHERE taskId = :taskId ORDER BY rowCount, id") suspend fun getGelImagesForTask(taskId: String): List<PcrGelImageEntity>
    @Query("SELECT * FROM pcr_lane_mappings WHERE gelImageId = :gelId ORDER BY laneNumber") suspend fun getLaneMappingsForGel(gelId: String): List<PcrLaneMappingEntity>
    @Query("SELECT * FROM pcr_interpretations WHERE taskId = :taskId ORDER BY sampleNumber") suspend fun getInterpretationsForTask(taskId: String): List<PcrInterpretationEntity>
}

@Entity(tableName = "genes")
data class GeneEntity(@PrimaryKey val id: String, val name: String, val shortName: String, val assayType: String, val customAssayTypeName: String, val description: String, val species: String, val isActive: Boolean, val currentVersionId: String) {
    fun toDomain() = Gene(id, name, shortName, assayType, customAssayTypeName, description, species, isActive, currentVersionId)
}
@Entity(tableName = "gene_assay_versions")
data class GeneAssayVersionEntity(@PrimaryKey val id: String, val geneId: String, val versionLabel: String, val payloadJson: String) {
    fun toDomain(): GeneAssayVersion = runCatching { GeneAssayVersion(id = id, geneId = geneId, versionLabel = versionLabel) }.getOrDefault(GeneAssayVersion(id, geneId, versionLabel))
}
@Entity(tableName = "genotyping_batches")
data class GenotypingBatchEntity(@PrimaryKey val id: String, val name: String, val date: String, val operator: String, val notes: String, val status: String)
@Entity(tableName = "genotyping_samples")
data class GenotypingSampleEntity(@PrimaryKey val id: String, val batchId: String, val mouseId: String, val sampleNumber: Int, val geneIdsJson: String, val clipStatus: String) {
    fun toDomain(): GenotypingSample = GenotypingSample(id, batchId, mouseId, sampleNumber, runCatching {
        val a = org.json.JSONArray(geneIdsJson); (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList()), clipStatus)
}
@Entity(tableName = "pcr_tasks")
data class PcrTaskEntity(@PrimaryKey val id: String, val batchId: String, val name: String, val geneId: String, val payloadJson: String) {
    fun toDomain(): PCRTask = PCRTask(id = id, batchId = batchId, name = name, geneId = geneId)
}
@Entity(tableName = "pcr_gel_images")
data class PcrGelImageEntity(@PrimaryKey val id: String, val taskId: String, val imagePath: String, val payloadJson: String) {
    fun toDomain(): PCRGelImage = PCRGelImage(id = id, taskId = taskId, imagePath = imagePath)
}
@Entity(tableName = "pcr_lane_mappings")
data class PcrLaneMappingEntity(@PrimaryKey val id: String, val gelImageId: String, val taskId: String, val laneNumber: Int, val laneType: String, val sampleId: String?, val sampleNumber: Int?, val isEnabled: Boolean, val confirmed: Boolean) {
    fun toDomain() = PCRLaneMapping(id, gelImageId, taskId, laneNumber, laneType, sampleId, sampleNumber, isEnabled, confirmed)
}
@Entity(tableName = "pcr_interpretations")
data class PcrInterpretationEntity(@PrimaryKey val id: String, val taskId: String, val batchId: String, val sampleId: String, val sampleNumber: Int, val mouseId: String, val geneId: String, val geneName: String, val gelImageId: String, val laneNumber: Int, val resultValue: String, val version: Int, val revisionsJson: String)

@Database(
    entities = [
        MouseEntity::class, CageEntity::class, FacilityZoneEntity::class, FacilityRackEntity::class,
        LitterEntity::class, GenotypeTestEntity::class, TissueSamplingEntity::class, CageChangeSheetEntity::class,
        PendingConfirmationEntity::class, AuditLogEntity::class, PrimerLocusEntity::class, SystemSettingsEntity::class,
        GeneEntity::class, GeneAssayVersionEntity::class, GenotypingBatchEntity::class, GenotypingSampleEntity::class,
        PcrTaskEntity::class, PcrGelImageEntity::class, PcrLaneMappingEntity::class, PcrInterpretationEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class MouseLabDatabase : RoomDatabase() {
    abstract fun colonyDao(): ColonyDao
    abstract fun genotypingDao(): GenotypingDao

    companion object {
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
        val ALL_MIGRATIONS = arrayOf(MIGRATION_2_3, MIGRATION_3_4)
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
