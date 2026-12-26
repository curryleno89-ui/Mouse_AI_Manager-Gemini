package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

// ==================== Genotyping JSON Helpers ====================

internal fun parseStringListJson(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.optString(it) }
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun stringListToJson(list: List<String>): String {
    val arr = JSONArray()
    list.forEach { arr.put(it) }
    return arr.toString()
}

internal fun parseIntListJson(raw: String): List<Int> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.optInt(it) }
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun intListToJson(list: List<Int>): String {
    val arr = JSONArray()
    list.forEach { arr.put(it) }
    return arr.toString()
}

internal fun parseStringMapJson(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    return try {
        val obj = JSONObject(raw)
        val out = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optString(k)
        }
        out
    } catch (_: Exception) {
        emptyMap()
    }
}

internal fun stringMapToJson(map: Map<String, String>): String {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, v) }
    return obj.toString()
}

internal fun bandsToJson(bands: List<GeneBandSpec>): String {
    val arr = JSONArray()
    bands.forEach { b ->
        arr.put(
            JSONObject().apply {
                put("label", b.label)
                if (b.sizeBp != null) put("sizeBp", b.sizeBp) else put("sizeBp", JSONObject.NULL)
                put("shouldAppear", b.shouldAppear)
                put("meaning", b.meaning)
                put("notes", b.notes)
                put("targetSystem", b.targetSystem)
            }
        )
    }
    return arr.toString()
}

internal fun parseBandsJson(raw: String): List<GeneBandSpec> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            GeneBandSpec(
                label = o.optString("label"),
                sizeBp = if (o.isNull("sizeBp")) null else o.optInt("sizeBp"),
                shouldAppear = o.optBoolean("shouldAppear", true),
                meaning = o.optString("meaning"),
                notes = o.optString("notes"),
                targetSystem = o.optString("targetSystem", PcrSystemTag.PRIMARY).ifBlank { PcrSystemTag.PRIMARY }
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun primersToJson(primers: List<PrimerSpec>): JSONArray {
    val arr = JSONArray()
    primers.forEach { p ->
        arr.put(
            JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("direction", p.direction)
                put("sequence", p.sequence)
                put("volumeUl", p.volumeUl)
                put("targetSystem", p.targetSystem)
                put("notes", p.notes)
            }
        )
    }
    return arr
}

internal fun parsePrimersJson(arr: JSONArray?): List<PrimerSpec> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        PrimerSpec(
            id = o.optString("id").ifBlank { "p_$i" },
            name = o.optString("name"),
            direction = o.optString("direction", "F").ifBlank { "F" },
            sequence = o.optString("sequence"),
            volumeUl = o.optDouble("volumeUl", 0.0),
            targetSystem = o.optString("targetSystem", PcrSystemTag.PRIMARY).ifBlank { PcrSystemTag.PRIMARY },
            notes = o.optString("notes")
        )
    }
}

internal fun rulesToJson(rules: List<GenotypeComboRule>): JSONArray {
    val arr = JSONArray()
    rules.forEach { r ->
        val states = JSONObject()
        r.bandStates.forEach { (k, v) -> states.put(k, v) }
        arr.put(
            JSONObject().apply {
                put("id", r.id)
                put("resultLabel", r.resultLabel)
                put("bandStates", states)
                put("notes", r.notes)
            }
        )
    }
    return arr
}

internal fun parseRulesJson(arr: JSONArray?): List<GenotypeComboRule> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val statesObj = o.optJSONObject("bandStates") ?: JSONObject()
        val states = linkedMapOf<String, Boolean>()
        val keys = statesObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            states[k] = statesObj.optBoolean(k, false)
        }
        GenotypeComboRule(
            id = o.optString("id").ifBlank { "rule_$i" },
            resultLabel = o.optString("resultLabel"),
            bandStates = states,
            notes = o.optString("notes")
        )
    }
}

internal fun recipeToJson(items: List<PcrRecipeIngredient>): String {
    val arr = JSONArray()
    items.forEach { it ->
        arr.put(
            JSONObject().apply {
                put("name", it.name)
                put("singleRxnVolumeUl", it.singleRxnVolumeUl)
                put("unit", it.unit)
                put("isCommonMasterMix", it.isCommonMasterMix)
                put("notes", it.notes)
            }
        )
    }
    return arr.toString()
}

internal fun parseRecipeJson(raw: String): List<PcrRecipeIngredient> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            PcrRecipeIngredient(
                name = o.optString("name"),
                singleRxnVolumeUl = o.optDouble("singleRxnVolumeUl", 0.0),
                unit = o.optString("unit", "μL"),
                isCommonMasterMix = o.optBoolean("isCommonMasterMix", true),
                notes = o.optString("notes")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun calcToJson(c: PcrCalculationSummary): String = JSONObject().apply {
    put("gelFormatWells", c.gelFormatWells)
    put("sampleCount", c.sampleCount)
    put("samplesPerRow", c.samplesPerRow)
    put("rowsNeeded", c.rowsNeeded)
    put("positiveControls", c.positiveControls)
    put("negativeControls", c.negativeControls)
    put("ladderLanes", c.ladderLanes)
    put("totalReactions", c.totalReactions)
    put("formulaVersion", c.formulaVersion)
    put("lossReactions", c.lossReactions)
    put("isValid", c.isValid)
    put("blockReason", c.blockReason)
}.toString()

internal fun parseCalcJson(raw: String): PcrCalculationSummary {
    if (raw.isBlank()) return PcrCalculationSummary()
    return try {
        val o = JSONObject(raw)
        PcrCalculationSummary(
            gelFormatWells = o.optInt("gelFormatWells", 25),
            sampleCount = o.optInt("sampleCount", 0),
            samplesPerRow = o.optInt("samplesPerRow", 23),
            rowsNeeded = o.optInt("rowsNeeded", 0),
            positiveControls = o.optInt("positiveControls", 0),
            negativeControls = o.optInt("negativeControls", 0),
            ladderLanes = o.optInt("ladderLanes", 0),
            totalReactions = o.optInt("totalReactions", 0),
            isValid = o.optBoolean("isValid", false),
            blockReason = o.optString("blockReason"),
            formulaVersion = o.optInt("formulaVersion", 1),
            lossReactions = o.optInt("lossReactions", 0)
        )
    } catch (_: Exception) {
        PcrCalculationSummary()
    }
}

internal fun recipeSnapshotToObj(s: PcrRecipeSnapshot): JSONObject {
    val optsArr = JSONArray()
    s.interpretationOptions.forEach { optsArr.put(it) }
    val itemsArr = JSONArray()
    s.items.forEach { line ->
        itemsArr.put(
            JSONObject().apply {
                put("name", line.name)
                put("singleRxnVolumeUl", line.singleRxnVolumeUl)
                put("unit", line.unit)
                put("isCommonMasterMix", line.isCommonMasterMix)
                put("reactionMultiplier", line.reactionMultiplier)
                put("calculatedVolumeUl", line.calculatedVolumeUl)
                put("actualVolumeUl", line.actualVolumeUl)
                put("isOverridden", line.isOverridden)
                put("overrideReason", line.overrideReason)
                put("overriddenBy", line.overriddenBy)
                put("overriddenAt", line.overriddenAt)
            }
        )
    }
    return JSONObject().apply {
        put("geneName", s.geneName)
        put("versionLabel", s.versionLabel)
        put("primerSummary", s.primerSummary)
        put("pcrProgram", s.pcrProgram)
        put("expectedBandsSummary", s.expectedBandsSummary)
        put("positiveControlInfo", s.positiveControlInfo)
        put("negativeControlInfo", s.negativeControlInfo)
        put("interpretationOptions", optsArr)
        put("items", itemsArr)
        put("programStages", PcrProgramFormatter.stagesToJson(s.programStages))
        put("totalVolumeUl", s.totalVolumeUl)
        put("systemTitle", s.systemTitle)
    }
}

internal fun parseRecipeSnapshotObj(o: JSONObject?): PcrRecipeSnapshot {
    if (o == null) return PcrRecipeSnapshot()
    val optsArr = o.optJSONArray("interpretationOptions") ?: JSONArray()
    val opts = (0 until optsArr.length()).map { optsArr.optString(it) }
    val itemsArr = o.optJSONArray("items") ?: JSONArray()
    val items = (0 until itemsArr.length()).mapNotNull { i ->
        val l = itemsArr.optJSONObject(i) ?: return@mapNotNull null
        PcrMixLineSnapshot(
            name = l.optString("name"),
            singleRxnVolumeUl = l.optDouble("singleRxnVolumeUl", 0.0),
            unit = l.optString("unit", "μL"),
            isCommonMasterMix = l.optBoolean("isCommonMasterMix", true),
            reactionMultiplier = l.optInt("reactionMultiplier", 0),
            calculatedVolumeUl = l.optDouble("calculatedVolumeUl", 0.0),
            actualVolumeUl = l.optDouble("actualVolumeUl", 0.0),
            isOverridden = l.optBoolean("isOverridden", false),
            overrideReason = l.optString("overrideReason"),
            overriddenBy = l.optString("overriddenBy"),
            overriddenAt = l.optString("overriddenAt")
        )
    }
    return PcrRecipeSnapshot(
        geneName = o.optString("geneName"),
        versionLabel = o.optString("versionLabel"),
        primerSummary = o.optString("primerSummary"),
        pcrProgram = o.optString("pcrProgram"),
        expectedBandsSummary = o.optString("expectedBandsSummary"),
        positiveControlInfo = o.optString("positiveControlInfo"),
        negativeControlInfo = o.optString("negativeControlInfo"),
        interpretationOptions = opts,
        items = items,
        programStages = PcrProgramFormatter.stagesFromJson(o.optJSONArray("programStages")),
        totalVolumeUl = o.optDouble("totalVolumeUl", PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL),
        systemTitle = o.optString("systemTitle")
    )
}

internal fun revisionsToJson(revisions: List<InterpretationRevision>): String {
    val arr = JSONArray()
    revisions.forEach { r ->
        arr.put(
            JSONObject().apply {
                put("version", r.version)
                put("resultValue", r.resultValue)
                put("isNonGenotype", r.isNonGenotypeStatus)
                put("operator", r.operator)
                put("timestamp", r.timestamp)
                put("notes", r.notes)
            }
        )
    }
    return arr.toString()
}

internal fun parseRevisionsJson(raw: String): List<InterpretationRevision> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            InterpretationRevision(
                version = o.optInt("version", 1),
                resultValue = o.optString("resultValue"),
                isNonGenotypeStatus = o.optBoolean("isNonGenotype", o.optBoolean("isNonGenotypeStatus", false)),
                operator = o.optString("operator"),
                timestamp = o.optString("timestamp"),
                notes = o.optString("notes")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

// ==================== Room Entities (Exact v5 Schema) ====================

@Entity(tableName = "genes")
data class GeneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val shortName: String,
    val assayType: String,
    val customAssayTypeName: String,
    val description: String,
    val defaultNotes: String,
    val currentVersionId: String,
    val createdAt: String,
    val updatedAt: String
) {
    fun toDomain(): Gene = Gene(
        id = id,
        name = name,
        shortName = shortName,
        assayType = assayType,
        customAssayTypeName = customAssayTypeName,
        description = description,
        defaultNotes = defaultNotes,
        currentVersionId = currentVersionId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(g: Gene): GeneEntity = GeneEntity(
            id = g.id,
            name = g.name,
            shortName = g.shortName,
            assayType = g.assayType,
            customAssayTypeName = g.customAssayTypeName,
            description = g.description,
            defaultNotes = g.defaultNotes,
            currentVersionId = g.currentVersionId,
            createdAt = g.createdAt,
            updatedAt = g.updatedAt
        )
    }
}

@Entity(tableName = "gene_assay_versions")
data class GeneAssayVersionEntity(
    @PrimaryKey val id: String,
    val geneId: String,
    val versionNumber: Int,
    val versionLabel: String,
    val primerF: String,
    val primerR1: String,
    val primerR2: String,
    val tm: Double,
    val pcrProgram: String,
    val expectedBandsJson: String,
    val interpretationOptionsJson: String,
    val recipeItemsJson: String,
    val positiveControlInfo: String,
    val negativeControlInfo: String,
    val notes: String,
    val isActive: Boolean,
    val createdAt: String,
    val structuredConfigJson: String
) {
    fun toDomain(): GeneAssayVersion {
        val cfg = try {
            JSONObject(structuredConfigJson.ifBlank { "{}" })
        } catch (_: Exception) {
            JSONObject()
        }
        return GeneAssayVersion(
            id = id,
            geneId = geneId,
            versionNumber = versionNumber,
            versionLabel = versionLabel,
            primerF = primerF,
            primerR1 = primerR1,
            primerR2 = primerR2,
            tm = tm,
            pcrProgram = pcrProgram,
            expectedBands = parseBandsJson(expectedBandsJson),
            interpretationOptions = parseStringListJson(interpretationOptionsJson),
            recipeItems = parseRecipeJson(recipeItemsJson),
            positiveControlInfo = positiveControlInfo,
            negativeControlInfo = negativeControlInfo,
            notes = notes,
            isActive = isActive,
            createdAt = createdAt,
            primers = parsePrimersJson(cfg.optJSONArray("primers")),
            genotypeRules = parseRulesJson(cfg.optJSONArray("genotypeRules")),
            programStages = PcrProgramFormatter.stagesFromJson(cfg.optJSONArray("programStages")),
            legacyProgramNeedsReview = cfg.optBoolean("legacyProgramNeedsReview", false),
            totalVolumeUl = cfg.optDouble("totalVolumeUl", PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL),
            autoCalcWater = cfg.optBoolean("autoCalcWater", true),
            controlPrimers = parsePrimersJson(cfg.optJSONArray("controlPrimers")),
            controlPcrProgram = cfg.optString("controlPcrProgram"),
            controlProgramStages = PcrProgramFormatter.stagesFromJson(cfg.optJSONArray("controlProgramStages")),
            controlTotalVolumeUl = cfg.optDouble("controlTotalVolumeUl", PcrRecipeHelper.DEFAULT_TOTAL_VOLUME_UL),
            controlRecipeItems = parseRecipeJson(cfg.optString("controlRecipeItems", "[]")),
            controlAutoCalcWater = cfg.optBoolean("controlAutoCalcWater", true)
        )
    }

    companion object {
        fun fromDomain(v: GeneAssayVersion): GeneAssayVersionEntity {
            val cfg = JSONObject().apply {
                put("primers", primersToJson(v.primers))
                put("genotypeRules", rulesToJson(v.genotypeRules))
                put("programStages", PcrProgramFormatter.stagesToJson(v.programStages))
                put("legacyProgramNeedsReview", v.legacyProgramNeedsReview)
                put("totalVolumeUl", v.totalVolumeUl)
                put("autoCalcWater", v.autoCalcWater)
                put("controlPrimers", primersToJson(v.controlPrimers))
                put("controlPcrProgram", v.controlPcrProgram)
                put("controlProgramStages", PcrProgramFormatter.stagesToJson(v.controlProgramStages))
                put("controlTotalVolumeUl", v.controlTotalVolumeUl)
                put("controlRecipeItems", recipeToJson(v.controlRecipeItems))
                put("controlAutoCalcWater", v.controlAutoCalcWater)
            }
            return GeneAssayVersionEntity(
                id = v.id,
                geneId = v.geneId,
                versionNumber = v.versionNumber,
                versionLabel = v.versionLabel,
                primerF = v.primerF,
                primerR1 = v.primerR1,
                primerR2 = v.primerR2,
                tm = v.tm,
                pcrProgram = v.pcrProgram,
                expectedBandsJson = bandsToJson(v.expectedBands),
                interpretationOptionsJson = stringListToJson(v.interpretationOptions),
                recipeItemsJson = recipeToJson(v.recipeItems),
                positiveControlInfo = v.positiveControlInfo,
                negativeControlInfo = v.negativeControlInfo,
                notes = v.notes,
                isActive = v.isActive,
                createdAt = v.createdAt,
                structuredConfigJson = cfg.toString()
            )
        }
    }
}

@Entity(tableName = "genotyping_batches")
data class GenotypingBatchEntity(
    @PrimaryKey val id: String,
    val batchCode: String,
    val name: String,
    val date: String,
    val operator: String,
    val status: String,
    val notes: String,
    val selectedGeneIdsJson: String,
    val nextSampleNumber: Int,
    val createdAt: String,
    val updatedAt: String
) {
    fun toDomain(): GenotypingBatch = GenotypingBatch(
        id = id,
        batchCode = batchCode,
        name = name,
        date = date,
        operator = operator,
        status = status,
        notes = notes,
        selectedGeneIds = parseStringListJson(selectedGeneIdsJson),
        nextSampleNumber = nextSampleNumber,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun fromDomain(b: GenotypingBatch): GenotypingBatchEntity = GenotypingBatchEntity(
            id = b.id,
            batchCode = b.batchCode,
            name = b.name,
            date = b.date,
            operator = b.operator,
            status = b.status,
            notes = b.notes,
            selectedGeneIdsJson = stringListToJson(b.selectedGeneIds),
            nextSampleNumber = b.nextSampleNumber,
            createdAt = b.createdAt,
            updatedAt = b.updatedAt
        )
    }
}

@Entity(tableName = "genotyping_samples")
data class GenotypingSampleEntity(
    @PrimaryKey val id: String,
    val batchId: String,
    val sampleNumber: Int,
    val mouseId: String,
    val toeIdSnapshot: String,
    val cageIdSnapshot: String,
    val litterIdSnapshot: String,
    val genderSnapshot: String,
    val strainSnapshot: String,
    val existingGenotypeSnapshot: String,
    val recommendedGeneIdsJson: String,
    val theoreticalHintsJson: String,
    val clipStatus: String,
    val clippedAt: String,
    val notes: String
) {
    fun toDomain(): GenotypingSample = GenotypingSample(
        id = id,
        batchId = batchId,
        sampleNumber = sampleNumber,
        mouseId = mouseId,
        toeIdSnapshot = toeIdSnapshot,
        cageIdSnapshot = cageIdSnapshot,
        litterIdSnapshot = litterIdSnapshot,
        genderSnapshot = genderSnapshot,
        strainSnapshot = strainSnapshot,
        existingGenotypeSnapshot = existingGenotypeSnapshot,
        recommendedGeneIds = parseStringListJson(recommendedGeneIdsJson),
        theoreticalHints = parseStringMapJson(theoreticalHintsJson),
        clipStatus = clipStatus,
        clippedAt = clippedAt,
        notes = notes
    )

    companion object {
        fun fromDomain(s: GenotypingSample): GenotypingSampleEntity = GenotypingSampleEntity(
            id = s.id,
            batchId = s.batchId,
            sampleNumber = s.sampleNumber,
            mouseId = s.mouseId,
            toeIdSnapshot = s.toeIdSnapshot,
            cageIdSnapshot = s.cageIdSnapshot,
            litterIdSnapshot = s.litterIdSnapshot,
            genderSnapshot = s.genderSnapshot,
            strainSnapshot = s.strainSnapshot,
            existingGenotypeSnapshot = s.existingGenotypeSnapshot,
            recommendedGeneIdsJson = stringListToJson(s.recommendedGeneIds),
            theoreticalHintsJson = stringMapToJson(s.theoreticalHints),
            clipStatus = s.clipStatus,
            clippedAt = s.clippedAt,
            notes = s.notes
        )
    }
}

@Entity(tableName = "pcr_tasks")
data class PCRTaskEntity(
    @PrimaryKey val id: String,
    val batchId: String,
    val name: String,
    val geneId: String,
    val geneName: String,
    val assayVersionId: String,
    val assayVersionLabel: String,
    val sampleIdsJson: String,
    val sampleNumbersJson: String,
    val gelFormatWells: Int,
    val calculationJson: String,
    val recipeSnapshotJson: String,
    val status: String,
    val operator: String,
    val experimentDate: String,
    val notes: String,
    val createdAt: String,
    val updatedAt: String
) {
    fun toDomain(): PCRTask {
        val snapObj = try {
            JSONObject(recipeSnapshotJson.ifBlank { "{}" })
        } catch (_: Exception) {
            JSONObject()
        }
        val ctrlObj = snapObj.optJSONObject("controlRecipeSnapshot")
        return PCRTask(
            id = id,
            batchId = batchId,
            name = name,
            geneId = geneId,
            geneName = geneName,
            assayType = snapObj.optString("assayType", AssayTypeOption.SINGLE_PCR.label),
            assayVersionId = assayVersionId,
            assayVersionLabel = assayVersionLabel,
            sampleIds = parseStringListJson(sampleIdsJson),
            sampleNumbers = parseIntListJson(sampleNumbersJson),
            gelFormatWells = gelFormatWells,
            calculation = parseCalcJson(calculationJson),
            recipeSnapshot = parseRecipeSnapshotObj(snapObj),
            controlRecipeSnapshot = if (ctrlObj != null) parseRecipeSnapshotObj(ctrlObj) else null,
            status = status,
            operator = operator,
            experimentDate = experimentDate,
            notes = notes,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    companion object {
        fun fromDomain(t: PCRTask): PCRTaskEntity {
            val snapObj = recipeSnapshotToObj(t.recipeSnapshot).apply {
                put("assayType", t.assayType)
                if (t.controlRecipeSnapshot != null) {
                    put("controlRecipeSnapshot", recipeSnapshotToObj(t.controlRecipeSnapshot))
                }
            }
            return PCRTaskEntity(
                id = t.id,
                batchId = t.batchId,
                name = t.name,
                geneId = t.geneId,
                geneName = t.geneName,
                assayVersionId = t.assayVersionId,
                assayVersionLabel = t.assayVersionLabel,
                sampleIdsJson = stringListToJson(t.sampleIds),
                sampleNumbersJson = intListToJson(t.sampleNumbers),
                gelFormatWells = t.gelFormatWells,
                calculationJson = calcToJson(t.calculation),
                recipeSnapshotJson = snapObj.toString(),
                status = t.status,
                operator = t.operator,
                experimentDate = t.experimentDate,
                notes = t.notes,
                createdAt = t.createdAt,
                updatedAt = t.updatedAt
            )
        }
    }
}

@Entity(tableName = "pcr_gel_images")
data class PCRGelImageEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val batchId: String,
    val imagePath: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val machinePreset: String,
    val lanesPerRow: Int,
    val rowCount: Int,
    val zoomScale: Float,
    val horizontalAdjust: Float,
    val verticalAdjust: Float,
    val overlayOffsetX: Float,
    val overlayOffsetY: Float,
    val showOverlay: Boolean,
    val displayOrder: Int,
    val notes: String,
    val uploadedAt: String
) {
    fun toDomain(): PCRGelImage = PCRGelImage(
        id = id,
        taskId = taskId,
        batchId = batchId,
        imagePath = imagePath,
        imageWidth = imageWidth,
        imageHeight = imageHeight,
        machinePreset = MachineGelPreset.fromId(machinePreset),
        lanesPerRow = lanesPerRow,
        rowCount = rowCount,
        zoomScale = zoomScale,
        offsetX = 0f,
        offsetY = 0f,
        horizontalAdjust = horizontalAdjust,
        verticalAdjust = verticalAdjust,
        overlayOffsetX = overlayOffsetX,
        overlayOffsetY = overlayOffsetY,
        showOverlay = showOverlay,
        displayOrder = displayOrder,
        notes = notes,
        uploadedAt = uploadedAt
    )

    companion object {
        fun fromDomain(g: PCRGelImage): PCRGelImageEntity = PCRGelImageEntity(
            id = g.id,
            taskId = g.taskId,
            batchId = g.batchId,
            imagePath = g.imagePath,
            imageWidth = g.imageWidth,
            imageHeight = g.imageHeight,
            machinePreset = g.machinePreset.id,
            lanesPerRow = g.lanesPerRow,
            rowCount = g.rowCount,
            zoomScale = g.zoomScale,
            horizontalAdjust = g.horizontalAdjust,
            verticalAdjust = g.verticalAdjust,
            overlayOffsetX = g.overlayOffsetX,
            overlayOffsetY = g.overlayOffsetY,
            showOverlay = g.showOverlay,
            displayOrder = g.displayOrder,
            notes = g.notes,
            uploadedAt = g.uploadedAt
        )
    }
}

@Entity(tableName = "pcr_lane_mappings")
data class PCRLaneMappingEntity(
    @PrimaryKey val id: String,
    val gelId: String,
    val taskId: String,
    val laneNumber: Int,
    val laneType: String,
    val sampleId: String?,
    val sampleNumber: Int?,
    val confirmed: Boolean,
    val notes: String
) {
    fun toDomain(): PCRLaneMapping = PCRLaneMapping(
        id = id,
        gelId = gelId,
        taskId = taskId,
        laneNumber = laneNumber,
        laneType = laneType,
        sampleId = sampleId,
        sampleNumber = sampleNumber,
        confirmed = confirmed,
        notes = notes
    )

    companion object {
        fun fromDomain(m: PCRLaneMapping): PCRLaneMappingEntity = PCRLaneMappingEntity(
            id = m.id,
            gelId = m.gelId,
            taskId = m.taskId,
            laneNumber = m.laneNumber,
            laneType = m.laneType,
            sampleId = m.sampleId,
            sampleNumber = m.sampleNumber,
            confirmed = m.confirmed,
            notes = m.notes
        )
    }
}

@Entity(tableName = "pcr_interpretations")
data class PCRInterpretationEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val batchId: String,
    val sampleId: String,
    val sampleNumber: Int,
    val mouseId: String,
    val geneId: String,
    val geneName: String,
    val gelImageId: String,
    val laneNumber: Int?,
    val resultValue: String,
    val isNonGenotype: Boolean,
    val notes: String,
    val version: Int,
    val revisionsJson: String,
    val interpretedBy: String,
    val interpretedAt: String
) {
    fun toDomain(): PCRInterpretation = PCRInterpretation(
        id = id,
        taskId = taskId,
        batchId = batchId,
        sampleId = sampleId,
        sampleNumber = sampleNumber,
        mouseId = mouseId,
        geneId = geneId,
        geneName = geneName,
        gelId = gelImageId,
        laneNumber = laneNumber,
        resultValue = resultValue,
        isNonGenotypeStatus = isNonGenotype,
        notes = notes,
        version = version,
        revisions = parseRevisionsJson(revisionsJson),
        interpretedBy = interpretedBy,
        interpretedAt = interpretedAt
    )

    companion object {
        fun fromDomain(p: PCRInterpretation): PCRInterpretationEntity = PCRInterpretationEntity(
            id = p.id,
            taskId = p.taskId,
            batchId = p.batchId,
            sampleId = p.sampleId,
            sampleNumber = p.sampleNumber,
            mouseId = p.mouseId,
            geneId = p.geneId,
            geneName = p.geneName,
            gelImageId = p.gelId,
            laneNumber = p.laneNumber,
            resultValue = p.resultValue,
            isNonGenotype = p.isNonGenotypeStatus,
            notes = p.notes,
            version = p.version,
            revisionsJson = revisionsToJson(p.revisions),
            interpretedBy = p.interpretedBy,
            interpretedAt = p.interpretedAt
        )
    }
}

@Entity(tableName = "genotype_confirmations")
data class GenotypeConfirmationEntity(
    @PrimaryKey val id: String,
    val batchId: String,
    val mouseId: String,
    val toeIdSnapshot: String,
    val sampleNumber: Int,
    val locusResultsJson: String,
    val summaryStatus: String,
    val beforeGenotype: String,
    val afterGenotype: String,
    val hasConflict: Boolean,
    val conflictAccepted: Boolean,
    val confirmed: Boolean,
    val confirmedBy: String,
    val confirmedAt: String,
    val notes: String
) {
    fun toDomain(): GenotypeConfirmation = GenotypeConfirmation(
        id = id,
        batchId = batchId,
        mouseId = mouseId,
        toeIdSnapshot = toeIdSnapshot,
        sampleNumber = sampleNumber,
        locusResults = parseStringMapJson(locusResultsJson),
        summaryStatus = summaryStatus,
        beforeGenotype = beforeGenotype,
        afterGenotype = afterGenotype,
        hasConflict = hasConflict,
        conflictAccepted = conflictAccepted,
        confirmed = confirmed,
        confirmedBy = confirmedBy,
        confirmedAt = confirmedAt,
        notes = notes
    )

    companion object {
        fun fromDomain(c: GenotypeConfirmation): GenotypeConfirmationEntity = GenotypeConfirmationEntity(
            id = c.id,
            batchId = c.batchId,
            mouseId = c.mouseId,
            toeIdSnapshot = c.toeIdSnapshot,
            sampleNumber = c.sampleNumber,
            locusResultsJson = stringMapToJson(c.locusResults),
            summaryStatus = c.summaryStatus,
            beforeGenotype = c.beforeGenotype,
            afterGenotype = c.afterGenotype,
            hasConflict = c.hasConflict,
            conflictAccepted = c.conflictAccepted,
            confirmed = c.confirmed,
            confirmedBy = c.confirmedBy,
            confirmedAt = c.confirmedAt,
            notes = c.notes
        )
    }
}

// ==================== Genotyping DAO ====================

@Dao
interface GenotypingDao {
    @Query("SELECT * FROM genes")
    fun observeGenes(): Flow<List<GeneEntity>>

    @Query("SELECT * FROM genes")
    suspend fun getGenes(): List<GeneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGene(gene: GeneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGenes(genes: List<GeneEntity>)

    @Query("DELETE FROM genes WHERE id = :id")
    suspend fun deleteGene(id: String)

    @Query("DELETE FROM genes")
    suspend fun clearGenes()

    @Query("SELECT * FROM gene_assay_versions")
    fun observeGeneVersions(): Flow<List<GeneAssayVersionEntity>>

    @Query("SELECT * FROM gene_assay_versions")
    suspend fun planGeneVersions(): List<GeneAssayVersionEntity>

    @Query("SELECT * FROM gene_assay_versions WHERE geneId = :geneId ORDER BY versionNumber DESC")
    suspend fun getVersionsForGene(geneId: String): List<GeneAssayVersionEntity>

    @Query("DELETE FROM gene_assay_versions WHERE geneId = :geneId")
    suspend fun deleteVersionsForGene(geneId: String)

    @Query("SELECT * FROM gene_assay_versions WHERE id = :id")
    suspend fun getVersionById(id: String): GeneAssayVersionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVersion(version: GeneAssayVersionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVersions(versions: List<GeneAssayVersionEntity>)

    @Query("UPDATE gene_assay_versions SET isActive = CASE WHEN id = :activeVersionId THEN 1 ELSE 0 END WHERE geneId = :geneId")
    suspend fun setActiveVersion(geneId: String, activeVersionId: String)

    @Query("DELETE FROM gene_assay_versions")
    suspend fun clearVersions()

    @Query("SELECT * FROM genotyping_batches ORDER BY createdAt DESC")
    fun observeBatches(): Flow<List<GenotypingBatchEntity>>

    @Query("SELECT * FROM genotyping_batches")
    suspend fun getBatches(): List<GenotypingBatchEntity>

    @Query("SELECT * FROM genotyping_batches WHERE id = :id")
    suspend fun getBatchById(id: String): GenotypingBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatch(batch: GenotypingBatchEntity)

    @Query("DELETE FROM genotyping_batches")
    suspend fun clearBatches()

    @Query("SELECT * FROM genotyping_samples ORDER BY sampleNumber ASC")
    fun observeSamples(): Flow<List<GenotypingSampleEntity>>

    @Query("SELECT * FROM genotyping_samples")
    suspend fun planSamples(): List<GenotypingSampleEntity>

    @Query("SELECT * FROM genotyping_samples WHERE batchId = :batchId ORDER BY sampleNumber ASC")
    suspend fun getSamplesForBatch(batchId: String): List<GenotypingSampleEntity>

    @Query("SELECT * FROM genotyping_samples WHERE id = :id")
    suspend fun getSampleById(id: String): GenotypingSampleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSample(sample: GenotypingSampleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSamples(samples: List<GenotypingSampleEntity>)

    @Query("DELETE FROM genotyping_samples WHERE id = :id")
    suspend fun deleteSample(id: String)

    @Query("DELETE FROM genotyping_samples")
    suspend fun clearSamples()

    @Query("SELECT * FROM pcr_tasks ORDER BY createdAt DESC")
    fun observePcrTasks(): Flow<List<PCRTaskEntity>>

    @Query("SELECT * FROM pcr_tasks")
    suspend fun planPcrTasks(): List<PCRTaskEntity>

    @Query("SELECT * FROM pcr_tasks WHERE batchId = :batchId")
    suspend fun getTasksForBatch(batchId: String): List<PCRTaskEntity>

    @Query("SELECT * FROM pcr_tasks WHERE id = :id")
    suspend fun getTaskById(id: String): PCRTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: PCRTaskEntity)

    @Query("DELETE FROM pcr_tasks")
    suspend fun clearTasks()

    @Query("SELECT * FROM pcr_gel_images ORDER BY displayOrder ASC")
    fun observeGelImages(): Flow<List<PCRGelImageEntity>>

    @Query("SELECT * FROM pcr_gel_images WHERE taskId = :taskId ORDER BY displayOrder ASC")
    suspend fun getGelImagesForTask(taskId: String): List<PCRGelImageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGelImage(gel: PCRGelImageEntity)

    @Query("DELETE FROM pcr_gel_images WHERE id = :id")
    suspend fun deleteGelImage(id: String)

    @Query("DELETE FROM pcr_gel_images")
    suspend fun clearGels()

    @Query("SELECT * FROM pcr_lane_mappings ORDER BY laneNumber ASC")
    fun observeLaneMappings(): Flow<List<PCRLaneMappingEntity>>

    @Query("SELECT * FROM pcr_lane_mappings WHERE gelId = :gelId ORDER BY laneNumber ASC")
    suspend fun getLaneMappingsForGel(gelId: String): List<PCRLaneMappingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLaneMappings(mappings: List<PCRLaneMappingEntity>)

    @Query("DELETE FROM pcr_lane_mappings WHERE gelId = :gelId")
    suspend fun deleteMappingsForGel(gelId: String)

    @Query("DELETE FROM pcr_lane_mappings")
    suspend fun clearMappings()

    @Query("SELECT * FROM pcr_interpretations ORDER BY sampleNumber ASC")
    fun observeInterpretations(): Flow<List<PCRInterpretationEntity>>

    @Query("SELECT * FROM pcr_interpretations")
    suspend fun planInterpretations(): List<PCRInterpretationEntity>

    @Query("SELECT * FROM pcr_interpretations WHERE taskId = :taskId ORDER BY sampleNumber ASC")
    suspend fun getInterpretationsForTask(taskId: String): List<PCRInterpretationEntity>

    @Query("SELECT * FROM pcr_interpretations WHERE batchId = :batchId ORDER BY sampleNumber ASC")
    suspend fun getInterpretationsForBatch(batchId: String): List<PCRInterpretationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInterpretations(interpretations: List<PCRInterpretationEntity>)

    @Query("DELETE FROM pcr_interpretations")
    suspend fun clearInterpretations()

    @Query("SELECT * FROM genotype_confirmations ORDER BY sampleNumber ASC")
    fun observeConfirmations(): Flow<List<GenotypeConfirmationEntity>>

    @Query("SELECT * FROM genotype_confirmations")
    suspend fun planConfirmations(): List<GenotypeConfirmationEntity>

    @Query("SELECT * FROM genotype_confirmations WHERE batchId = :batchId ORDER BY sampleNumber ASC")
    suspend fun getConfirmationsForBatch(batchId: String): List<GenotypeConfirmationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfirmations(confirmations: List<GenotypeConfirmationEntity>)

    @Query("DELETE FROM genotype_confirmations")
    suspend fun clearConfirmations()
}
