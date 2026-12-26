package com.example.data

import androidx.room.withTransaction
import java.time.LocalDate
import java.util.UUID

class GenotypingRepositorySupport(
    private val colonyDao: ColonyDao,
    private val genotypingDao: GenotypingDao,
    private val database: MouseLabDatabase? = null,
    private val backupStore: ColonyBackupStore? = null
) {
    private suspend fun <T> protectedWrite(block: suspend () -> T): T {
        val db = requireNotNull(database) { "鉴定操作需要事务数据库" }
        val backup = requireNotNull(backupStore) { "鉴定操作需要保护快照" }
        return db.withTransaction { backup.saveProtectionSnapshot(); block() }
    }

    suspend fun seedIfEmpty() {
        if (genotypingDao.getGenes().isEmpty()) {
            val (genes, versions) = SeedData.defaultGenesAndVersions()
            genotypingDao.upsertGenes(genes.map { GeneEntity.fromDomain(it) })
            genotypingDao.upsertVersions(versions.map { GeneAssayVersionEntity.fromDomain(it) })
        }
    }

    suspend fun saveGeneAndVersion(
        gene: Gene,
        versionDraft: GeneAssayVersion,
        createNewVersion: Boolean = true
    ): Pair<Gene, GeneAssayVersion> {
        val now = nowIso()
        val (normType, normCustom) = AssayTypeOption.normalizeLegacy(gene.assayType, gene.customAssayTypeName)
        val geneId = gene.id.ifBlank { "gene_${UUID.randomUUID().toString().take(8)}" }
        val existingVersions = genotypingDao.getVersionsForGene(geneId).map { it.toDomain() }
        val nextNum = (existingVersions.maxOfOrNull { it.versionNumber } ?: 0) + 1
        val verId = if (createNewVersion || versionDraft.id.isBlank()) {
            "ver_${geneId}_v${nextNum}_${UUID.randomUUID().toString().take(4)}"
        } else {
            versionDraft.id
        }
        val verNumber = if (createNewVersion || versionDraft.versionNumber <= 0) {
            nextNum
        } else {
            versionDraft.versionNumber
        }
        val verLabel = versionDraft.versionLabel.ifBlank { "v$verNumber.0" }

        val savedVer = versionDraft.copy(
            id = verId,
            geneId = geneId,
            versionNumber = verNumber,
            versionLabel = verLabel,
            isActive = true,
            createdAt = now
        )
        val savedGene = gene.copy(
            id = geneId,
            shortName = gene.shortName.ifBlank { gene.name },
            assayType = normType,
            customAssayTypeName = normCustom,
            currentVersionId = verId,
            createdAt = gene.createdAt.ifBlank { now },
            updatedAt = now
        )
        genotypingDao.upsertGene(GeneEntity.fromDomain(savedGene))
        genotypingDao.upsertVersion(GeneAssayVersionEntity.fromDomain(savedVer))
        genotypingDao.setActiveVersion(geneId, verId)
        return savedGene to savedVer
    }

    suspend fun activateGeneVersion(geneId: String, versionId: String) {
        val gene = genotypingDao.getGenes().firstOrNull { it.id == geneId }?.toDomain() ?: return
        genotypingDao.setActiveVersion(geneId, versionId)
        genotypingDao.upsertGene(GeneEntity.fromDomain(gene.copy(currentVersionId = versionId, updatedAt = nowIso())))
    }

    suspend fun deleteGene(geneId: String): Unit = protectedWrite {
        require(genotypingDao.getGenes().any { it.id == geneId }) { "基因不存在" }
        require(genotypingDao.getBatches().none { batch ->
            geneId in batch.toDomain().selectedGeneIds ||
                genotypingDao.getSamplesForBatch(batch.id).any { geneId in it.toDomain().recommendedGeneIds } ||
                genotypingDao.getTasksForBatch(batch.id).any { it.geneId == geneId } ||
                genotypingDao.getInterpretationsForBatch(batch.id).any { it.geneId == geneId }
        }) { "该基因已有鉴定批次或历史记录，不能删除" }
        genotypingDao.deleteVersionsForGene(geneId)
        genotypingDao.deleteGene(geneId)
    }

    suspend fun allocateNextBatchCode(): String {
        val year = LocalDate.now().year
        val prefix = "PCR-$year-"
        val maxSeq = genotypingDao.getBatches()
            .mapNotNull { it.batchCode.removePrefix(prefix).toIntOrNull() }
            .maxOrNull() ?: 0
        return "$prefix${(maxSeq + 1).toString().padStart(3, '0')}"
    }

    private suspend fun planningSnapshot(): ColonySnapshot = with(genotypingDao) {
        ColonySnapshot(
            mice = colonyDao.getMice().map { it.toDomain() },
            litters = colonyDao.getLitters().map { it.toDomain() },
            settings = colonyDao.getSettings()?.toDomain() ?: SystemSettings(),
            genes = getGenes().map { it.toDomain() },
            geneAssayVersions = planGeneVersions().map { it.toDomain() },
            genotypingBatches = getBatches().map { it.toDomain() },
            genotypingSamples = planSamples().map { it.toDomain() },
            pcrTasks = planPcrTasks().map { it.toDomain() },
            pcrInterpretations = planInterpretations().map { it.toDomain() },
            genotypeConfirmations = planConfirmations().map { it.toDomain() }
        )
    }

    suspend fun createPlannedBatch(
        code: String, name: String, date: String, operator: String, notes: String,
        source: String, expected: List<MousePlan>, selection: PlanSelection
    ): Pair<GenotypingBatch, List<GenotypingSample>> = protectedWrite {
        val chosen = selection.candidates(expected) - selection.excluded
        require(chosen.isNotEmpty()) { "请选择待鉴定项目" }
        val ids = chosen.map { it.mouse }.toSet()
        val current = planningSnapshot()
        val actual = current.planMice(ids)
        require(actual == expected.filter { it.id in ids } && actual.size == ids.size) {
            "小鼠、检测方案或任务状态已变化，请重新核对计划"
        }
        require(code.isBlank() || current.genotypingBatches.none { it.batchCode == code.trim() }) { "批次编号重复，请修改" }
        val pairs = chosen.groupBy({ it.mouse }, { it.gene })
        val created = createBatchWithSamples(code, name, date, operator, notes, ids.toList(),
            chosen.map { it.gene }.distinct(), actual.flatMap { it.references }, true, pairs)
        val versions = actual.first().versions
        val detail = org.json.JSONObject().put("source", source).put("batch", created.first.id)
            .put("versions", org.json.JSONObject(versions.filterKeys { it in created.first.selectedGeneIds }))
            .put("projects", org.json.JSONObject(pairs))
            .put("manual", org.json.JSONObject(chosen.intersect(selection.explicit).groupBy({ it.mouse }, { it.gene })))
        colonyDao.upsertAuditLog(AuditLogEntity(
            id = "PLAN-${created.first.id}", timestamp = nowIso(), eventType = "创建鉴定计划",
            targetMiceJson = stringListToJson(ids.toList()), targetCage = "", targetLitter = "",
            details = detail.toString(), operatorPrompt = operator, status = "SUCCESS"
        ))
        created
    }

    suspend fun createBatchWithSamples(
        batchCodeInput: String = "",
        name: String,
        date: String = todayIso(),
        operator: String = "实验员",
        notes: String = "",
        selectedMouseIds: List<String>,
        selectedGeneIds: List<String>,
        inferences: List<BreedingGenotypeInference> = emptyList(),
        alreadyClipped: Boolean = false,
        planned: Map<String, List<String>>? = null
    ): Pair<GenotypingBatch, List<GenotypingSample>> {
        val now = nowIso()
        val batchId = "batch_${UUID.randomUUID().toString().take(8)}"
        val batchCode = batchCodeInput.trim().ifBlank { allocateNextBatchCode() }
        val allMice = colonyDao.getMice().associateBy { it.id }
        val cageSnapshots = colonyDao.getCages().associate { it.id to CageIdentity.qualified(it.toDomain()) }
        val inferenceByMouse = inferences.groupBy { it.mouseId }

        val samples = mutableListOf<GenotypingSample>()
        var nextNum = 1
        selectedMouseIds.distinct().forEach { mid ->
            val m = allMice[mid]?.toDomain() ?: return@forEach
            val infs = inferenceByMouse[mid].orEmpty()
            val recGenes = planned?.getValue(mid) ?: infs.filter { it.selectedForTest && it.geneId != "__none__" }.map { it.geneId }
                .ifEmpty { selectedGeneIds }
            val hints = infs.filter { it.geneId != "__none__" }.associate { it.geneId to it.reason }
            samples += GenotypingSample(
                id = "smp_${batchId}_${nextNum}_${UUID.randomUUID().toString().take(4)}",
                batchId = batchId,
                sampleNumber = nextNum++,
                mouseId = m.id,
                toeIdSnapshot = m.toeId,
                cageIdSnapshot = cageSnapshots[m.cageId]?.let { "$it [${m.cageId}]" } ?: m.cageId,
                litterIdSnapshot = m.litterId,
                genderSnapshot = m.gender,
                strainSnapshot = m.strain,
                existingGenotypeSnapshot = m.genotype,
                recommendedGeneIds = recGenes.distinct(),
                theoreticalHints = hints,
                clipStatus = if (alreadyClipped) GenotypingStatuses.CLIP_CLIPPED else GenotypingStatuses.CLIP_UNCLIPPED,
                clippedAt = if (alreadyClipped) now else ""
            )
        }

        val batch = GenotypingBatch(
            id = batchId,
            batchCode = batchCode,
            name = name.ifBlank { batchCode },
            date = date.ifBlank { todayIso() },
            operator = operator.ifBlank { "实验员" },
            status = GenotypingStatuses.BATCH_DRAFT,
            notes = notes,
            selectedGeneIds = selectedGeneIds.distinct(),
            nextSampleNumber = nextNum,
            createdAt = now,
            updatedAt = now
        )
        genotypingDao.upsertBatch(GenotypingBatchEntity.fromDomain(batch))
        if (samples.isNotEmpty()) {
            genotypingDao.upsertSamples(samples.map { GenotypingSampleEntity.fromDomain(it) })
        }
        return batch to samples
    }

    suspend fun addSamplesToBatch(
        batchId: String,
        mouseIds: List<String>,
        geneIds: List<String> = emptyList(),
        alreadyClipped: Boolean = false
    ): List<GenotypingSample> = protectedWrite {
        val batch = genotypingDao.getBatchById(batchId)?.toDomain() ?: return@protectedWrite emptyList()
        val existingSamples = genotypingDao.getSamplesForBatch(batchId).map { it.toDomain() }
        val existingMouseIds = existingSamples.map { it.mouseId }.toSet()
        val maxExistingNum = existingSamples.maxOfOrNull { it.sampleNumber } ?: 0
        var nextNum = maxOf(batch.nextSampleNumber, maxExistingNum + 1)
        val miceById = colonyDao.getMice().associateBy { it.id }
        val cageSnapshots = colonyDao.getCages().associate { it.id to CageIdentity.qualified(it.toDomain()) }
        val effectiveGenes = geneIds.ifEmpty { batch.selectedGeneIds }.distinct()

        val obligations = if (colonyDao.getPlanAudit("PLAN-$batchId") != null)
            planningSnapshot().planMice(mouseIds.toSet()).associate { it.id to it.pending } else null
        val added = mutableListOf<GenotypingSample>()
        mouseIds.distinct().filter { !existingMouseIds.contains(it) }.forEach { mid ->
            val m = miceById[mid]?.toDomain() ?: return@forEach
            val pending = obligations?.let { effectiveGenes.intersect(it[mid].orEmpty()).toList() } ?: effectiveGenes
            if (obligations != null && pending.isEmpty()) return@forEach
            added += GenotypingSample(
                id = "smp_${batchId}_${nextNum}_${UUID.randomUUID().toString().take(4)}",
                batchId = batchId,
                sampleNumber = nextNum++,
                mouseId = m.id,
                toeIdSnapshot = m.toeId,
                cageIdSnapshot = cageSnapshots[m.cageId]?.let { "$it [${m.cageId}]" } ?: m.cageId,
                litterIdSnapshot = m.litterId,
                genderSnapshot = m.gender,
                strainSnapshot = m.strain,
                existingGenotypeSnapshot = m.genotype,
                recommendedGeneIds = pending,
                clipStatus = if (alreadyClipped) GenotypingStatuses.CLIP_CLIPPED else GenotypingStatuses.CLIP_UNCLIPPED,
                clippedAt = if (alreadyClipped) nowIso() else ""
            )
        }
        if (added.isNotEmpty()) {
            genotypingDao.upsertSamples(added.map { GenotypingSampleEntity.fromDomain(it) })
            genotypingDao.upsertBatch(
                GenotypingBatchEntity.fromDomain(
                    batch.copy(nextSampleNumber = nextNum, updatedAt = nowIso())
                )
            )
        }
        added
    }

    suspend fun removeSampleFromBatch(batchId: String, sampleId: String): Unit = protectedWrite {
        val batch = genotypingDao.getBatchById(batchId)?.toDomain() ?: error("鉴定批次不存在")
        val sample = genotypingDao.getSampleById(sampleId)?.takeIf { it.batchId == batchId } ?: error("样本不属于本批次")
        require(sample.clipStatus == GenotypingStatuses.CLIP_UNCLIPPED && sample.clippedAt.isBlank() &&
            genotypingDao.getTasksForBatch(batchId).none { task ->
                sampleId in task.toDomain().sampleIds || genotypingDao.getGelImagesForTask(task.id).any { gel ->
                    genotypingDao.getLaneMappingsForGel(gel.id).any { it.sampleId == sampleId }
                }
            } &&
            genotypingDao.getInterpretationsForBatch(batchId).none { it.sampleId == sampleId } &&
            genotypingDao.getConfirmationsForBatch(batchId).none { it.mouseId == sample.mouseId }) {
            "已取样或已关联实验/鉴定记录的样本不能删除，请保留历史"
        }
        genotypingDao.deleteSample(sampleId)
        genotypingDao.upsertBatch(GenotypingBatchEntity.fromDomain(batch.copy(updatedAt = nowIso())))
    }

    suspend fun updateBatchSelectedGenes(
        batchId: String,
        selectedGeneIds: List<String>,
        inferences: List<BreedingGenotypeInference> = emptyList()
    ) {
        val batch = genotypingDao.getBatchById(batchId)?.toDomain() ?: return
        val updatedBatch = batch.copy(
            selectedGeneIds = selectedGeneIds.distinct(),
            updatedAt = nowIso()
        )
        genotypingDao.upsertBatch(GenotypingBatchEntity.fromDomain(updatedBatch))
        if (inferences.isNotEmpty()) {
            val infByMouse = inferences.groupBy { it.mouseId }
            val updatedSamples = genotypingDao.getSamplesForBatch(batchId).map { ent ->
                val s = ent.toDomain()
                val infs = infByMouse[s.mouseId].orEmpty()
                if (infs.isEmpty()) ent else {
                    val rec = infs.filter { it.selectedForTest && it.geneId != "__none__" }.map { it.geneId }
                        .ifEmpty { selectedGeneIds }
                    val hints = infs.filter { it.geneId != "__none__" }.associate { it.geneId to it.reason }
                    GenotypingSampleEntity.fromDomain(s.copy(recommendedGeneIds = rec.distinct(), theoreticalHints = hints))
                }
            }
            genotypingDao.upsertSamples(updatedSamples)
        }
    }

    suspend fun updateSampleClipStatus(sampleId: String, status: String, notes: String? = null) {
        val sample = genotypingDao.getSampleById(sampleId)?.toDomain() ?: return
        val clippedAt = if (status == GenotypingStatuses.CLIP_CLIPPED) nowIso() else sample.clippedAt
        genotypingDao.upsertSample(
            GenotypingSampleEntity.fromDomain(
                sample.copy(
                    clipStatus = status,
                    clippedAt = clippedAt,
                    notes = notes ?: sample.notes
                )
            )
        )
    }

    suspend fun batchMarkSamplesClipped(sampleIds: List<String>, status: String): Unit = requireNotNull(database).withTransaction {
        require(sampleIds.distinct().size == sampleIds.size && sampleIds.all { genotypingDao.getSampleById(it) != null }) { "样本不存在或重复，未执行批量更新" }
        val now = nowIso()
        val updated = sampleIds.mapNotNull { id ->
            val s = genotypingDao.getSampleById(id)?.toDomain() ?: return@mapNotNull null
            GenotypingSampleEntity.fromDomain(
                s.copy(
                    clipStatus = status,
                    clippedAt = if (status == GenotypingStatuses.CLIP_CLIPPED) now else s.clippedAt
                )
            )
        }
        if (updated.isNotEmpty()) genotypingDao.upsertSamples(updated)
    }

    private fun buildSnapshot(
        gene: Gene,
        version: GeneAssayVersion,
        summary: PcrCalculationSummary,
        overrides: Map<String, MixOverrideInput>,
        isControl: Boolean
    ): PcrRecipeSnapshot {
        val primers = if (isControl) version.controlPrimers else version.primers
        val primerSummary = if (primers.isNotEmpty()) {
            primers.joinToString(" / ") { "${it.name}(${it.direction}): ${it.sequence}" }
        } else {
            listOf(version.primerF, version.primerR1, version.primerR2).filter { it.isNotBlank() }.joinToString(" / ")
        }
        val stages = if (isControl) version.controlProgramStages else version.programStages
        val programText = if (isControl) {
            version.controlPcrProgram.ifBlank { PcrProgramFormatter.toReadableText(stages) }
        } else {
            version.pcrProgram.ifBlank { PcrProgramFormatter.toReadableText(stages) }
        }
        val targetTag = if (isControl) PcrSystemTag.CONTROL else PcrSystemTag.PRIMARY
        val bands = version.expectedBands.filter {
            if (gene.isDualSystem()) it.targetSystem == targetTag else true
        }
        val bandsSummary = bands.joinToString(" / ") { it.formattedLabel() }
        val recipeItems = if (isControl) version.controlRecipeItems else version.recipeItems
        val scopedOverrides = if (isControl) {
            overrides.filterKeys { it.startsWith("CONTROL::") }.mapKeys { it.key.removePrefix("CONTROL::") }
        } else {
            overrides.filterKeys { !it.startsWith("CONTROL::") }
        }
        val lines = PcrMixCalculator.buildMixLines(summary, recipeItems, scopedOverrides)
        val totalVol = if (isControl) version.controlTotalVolumeUl else version.totalVolumeUl
        return PcrRecipeSnapshot(
            geneName = gene.shortName.ifBlank { gene.name },
            versionLabel = version.versionLabel,
            primerSummary = primerSummary,
            pcrProgram = programText,
            expectedBandsSummary = bandsSummary,
            positiveControlInfo = version.positiveControlInfo,
            negativeControlInfo = version.negativeControlInfo,
            interpretationOptions = version.interpretationOptions,
            items = lines,
            programStages = stages,
            totalVolumeUl = totalVol,
            systemTitle = if (isControl) "WT 内参体系" else if (gene.isDualSystem()) "目标基因体系" else ""
        )
    }

    suspend fun createPcrTask(
        batchId: String,
        name: String,
        geneId: String,
        sampleIds: List<String>,
        gelFormatWells: Int,
        operator: String = "实验员",
        experimentDate: String = todayIso(),
        notes: String = ""
    ): PCRTask {
        val gene = genotypingDao.getGenes().firstOrNull { it.id == geneId }?.toDomain()
            ?: throw IllegalArgumentException("未找到指定基因：$geneId")
        val plan = colonyDao.getPlanAudit("PLAN-$batchId")
        val pinned = plan?.let { org.json.JSONObject(it.details).getJSONObject("versions").optString(geneId) }
        val version = genotypingDao.getVersionById(pinned ?: gene.currentVersionId)?.toDomain()
        require(version != null && version.geneId == geneId) { "检测方案版本缺失或不匹配" }
        val batchSamples = genotypingDao.getSamplesForBatch(batchId).map { it.toDomain() }
        val selected = batchSamples.filter { sampleIds.contains(it.id) }.sortedBy { it.sampleNumber }
        require(selected.size == sampleIds.size && (plan == null || selected.all { geneId in it.recommendedGeneIds })) {
            "所选样本不属于此项目"
        }
        val summary = PcrMixCalculator.calculateSummary(selected.size, gelFormatWells)
        require(summary.isValid) { summary.blockReason }

        val now = nowIso()
        val task = PCRTask(
            id = "task_${UUID.randomUUID().toString().take(8)}",
            batchId = batchId,
            name = name.ifBlank { "${gene.shortName} PCR" },
            geneId = gene.id,
            geneName = gene.shortName.ifBlank { gene.name },
            assayType = gene.assayType,
            assayVersionId = version.id,
            assayVersionLabel = version.versionLabel,
            sampleIds = selected.map { it.id },
            sampleNumbers = selected.map { it.sampleNumber },
            gelFormatWells = gelFormatWells,
            calculation = summary,
            recipeSnapshot = buildSnapshot(gene, version, summary, emptyMap(), isControl = false),
            controlRecipeSnapshot = if (gene.isDualSystem()) {
                buildSnapshot(gene, version, summary, emptyMap(), isControl = true)
            } else null,
            status = GenotypingStatuses.TASK_PLANNED,
            operator = operator.ifBlank { "实验员" },
            experimentDate = experimentDate.ifBlank { todayIso() },
            notes = notes,
            createdAt = now,
            updatedAt = now
        )
        genotypingDao.upsertTask(PCRTaskEntity.fromDomain(task))
        return task
    }

    suspend fun recalculateOrOverridePcrTask(
        taskId: String,
        sampleIds: List<String>? = null,
        gelFormatWells: Int? = null,
        overrides: Map<String, MixOverrideInput> = emptyMap(),
        newStatus: String? = null,
        notes: String? = null
    ): PCRTask? {
        val task = genotypingDao.getTaskById(taskId)?.toDomain() ?: return null
        val targetWells = gelFormatWells ?: task.gelFormatWells
        val targetSampleIds = sampleIds ?: task.sampleIds
        val layoutChanged = targetWells != task.gelFormatWells ||
            targetSampleIds.toSet() != task.sampleIds.toSet()
        // Notes, status, and manual volume overrides must not silently reprice
        // a historical task, even if the calculation formula has since changed.
        val selected = if (layoutChanged) {
            val batchSamples = genotypingDao.getSamplesForBatch(task.batchId).map { it.toDomain() }
            batchSamples.filter { targetSampleIds.contains(it.id) }.sortedBy { it.sampleNumber }.also {
                if (colonyDao.getPlanAudit("PLAN-${task.batchId}") != null) {
                    require(it.all { sample -> task.geneId in sample.recommendedGeneIds }) { "样本不属于此项目" }
                }
                require(it.size == targetSampleIds.toSet().size) { "部分样本已经不存在，请重新选择" }
            }
        } else null
        val newCalc = if (selected != null) {
            PcrMixCalculator.calculateSummary(selected.size, targetWells).also {
                require(it.isValid) { it.blockReason }
            }
        } else task.calculation

        val updatedPrimary = applySnapshotLines(
            overrides = overrides,
            newCalc = newCalc,
            snapshot = task.recipeSnapshot,
            prefix = "",
            recalculate = layoutChanged
        )
        val updatedControl = task.controlRecipeSnapshot?.let { ctrl ->
            applySnapshotLines(
                overrides = overrides,
                newCalc = newCalc,
                snapshot = ctrl,
                prefix = "CONTROL::",
                recalculate = layoutChanged
            )
        }

        val updated = task.copy(
            sampleIds = selected?.map { it.id } ?: task.sampleIds,
            sampleNumbers = selected?.map { it.sampleNumber } ?: task.sampleNumbers,
            gelFormatWells = targetWells,
            calculation = newCalc,
            recipeSnapshot = updatedPrimary,
            controlRecipeSnapshot = updatedControl,
            status = newStatus ?: task.status,
            notes = notes ?: task.notes,
            updatedAt = nowIso()
        )
        genotypingDao.upsertTask(PCRTaskEntity.fromDomain(updated))
        return updated
    }

    private fun applySnapshotLines(
        overrides: Map<String, MixOverrideInput>,
        newCalc: PcrCalculationSummary,
        snapshot: PcrRecipeSnapshot,
        prefix: String,
        recalculate: Boolean
    ): PcrRecipeSnapshot {
        val tubeCount = newCalc.sampleCount + newCalc.positiveControls + newCalc.negativeControls
        val newLines = snapshot.items.map { line ->
            val mult = if (!recalculate) line.reactionMultiplier else
                if (line.isCommonMasterMix) newCalc.totalReactions else tubeCount
            val calc = if (recalculate) round2(line.singleRxnVolumeUl * mult) else line.calculatedVolumeUl
            val ov = overrides["$prefix${line.name}"]
            if (ov != null) {
                line.copy(
                    reactionMultiplier = mult,
                    calculatedVolumeUl = calc,
                    actualVolumeUl = round2(ov.actualVolumeUl),
                    isOverridden = true,
                    overrideReason = ov.reason,
                    overriddenBy = ov.overriddenBy,
                    overriddenAt = nowIso()
                )
            } else if (recalculate) {
                line.copy(
                    reactionMultiplier = mult,
                    calculatedVolumeUl = calc,
                    actualVolumeUl = if (line.isOverridden) line.actualVolumeUl else calc
                )
            } else line
        }
        return snapshot.copy(items = newLines)
    }

    suspend fun addGelImage(
        taskId: String,
        imagePath: String,
        imageWidth: Int,
        imageHeight: Int,
        machinePreset: MachineGelPreset,
        lanesPerRow: Int = machinePreset.defaultLanesPerRow,
        rowCount: Int = 1,
        notes: String = ""
    ): PCRGelImage {
        val task = genotypingDao.getTaskById(taskId)?.toDomain()
            ?: error("PCR task not found: $taskId")
        val existing = genotypingDao.getGelImagesForTask(taskId)
        val gel = PCRGelImage(
            id = "gel_${UUID.randomUUID().toString().take(8)}",
            taskId = taskId,
            batchId = task.batchId,
            imagePath = imagePath,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            machinePreset = machinePreset,
            lanesPerRow = lanesPerRow,
            rowCount = rowCount,
            zoomScale = machinePreset.defaultZoom,
            horizontalAdjust = machinePreset.defaultHorizontalAdjust,
            verticalAdjust = machinePreset.defaultVerticalAdjust,
            overlayOffsetX = 0f,
            overlayOffsetY = 0f,
            showOverlay = true,
            displayOrder = existing.size,
            notes = notes,
            uploadedAt = nowIso()
        )
        genotypingDao.upsertGelImage(PCRGelImageEntity.fromDomain(gel))
        return gel
    }

    suspend fun updateGelViewerState(gel: PCRGelImage) {
        genotypingDao.upsertGelImage(PCRGelImageEntity.fromDomain(gel))
    }

    suspend fun deleteGelImage(gelId: String): Unit = protectedWrite {
        val task = genotypingDao.getBatches().flatMap { genotypingDao.getTasksForBatch(it.id) }
            .singleOrNull { t -> genotypingDao.getGelImagesForTask(t.id).any { it.id == gelId } }
            ?: error("胶图不存在或缺少关联任务")
        require(genotypingDao.getInterpretationsForTask(task.id).isEmpty()) { "该任务已有人工判读记录，不能删除胶图" }
        genotypingDao.deleteMappingsForGel(gelId)
        genotypingDao.deleteGelImage(gelId)
        // Keep original image file; snapshot can restore it.
    }

    suspend fun saveLaneMappings(gelId: String, mappings: List<PCRLaneMapping>): Unit =
        requireNotNull(database).withTransaction {
        val gelTask = genotypingDao.getBatches().flatMap { genotypingDao.getTasksForBatch(it.id) }
            .singleOrNull { task -> genotypingDao.getGelImagesForTask(task.id).any { it.id == gelId } }
            ?.toDomain() ?: error("胶图不存在")
        val gel = genotypingDao.getGelImagesForTask(gelTask.id).single { it.id == gelId }.toDomain()
        val samples = genotypingDao.getSamplesForBatch(gelTask.batchId).associateBy { it.id }
        require(mappings.map { it.id }.distinct().size == mappings.size &&
            mappings.map { it.laneNumber }.distinct().size == mappings.size &&
            mappings.all { mapping ->
                mapping.gelId == gelId && mapping.taskId == gelTask.id &&
                mapping.laneNumber in 1..(gel.lanesPerRow * gel.rowCount) &&
                (mapping.sampleId == null || (mapping.sampleId in gelTask.sampleIds &&
                    samples[mapping.sampleId]?.sampleNumber == mapping.sampleNumber))
            }) { "泳道编号或样本归属无效，未覆盖原映射" }
        genotypingDao.deleteMappingsForGel(gelId)
        if (mappings.isNotEmpty()) {
            genotypingDao.upsertLaneMappings(mappings.map { PCRLaneMappingEntity.fromDomain(it) })
        }
    }

    suspend fun saveInterpretations(
        taskId: String,
        entries: List<InterpretationEntryInput>,
        operator: String = "实验员"
    ): List<PCRInterpretation> = requireNotNull(database).withTransaction {
        val task = genotypingDao.getTaskById(taskId)?.toDomain() ?: error("PCR 任务不存在")
        val samplesById = genotypingDao.getSamplesForBatch(task.batchId).associate { it.id to it.toDomain() }
        val gels = genotypingDao.getGelImagesForTask(taskId).associateBy { it.id }
        require(entries.map { it.sampleId }.distinct().size == entries.size &&
            entries.all { e ->
                e.sampleId in task.sampleIds && samplesById[e.sampleId]?.sampleNumber == e.sampleNumber &&
                (e.gelId.isBlank() || e.gelId in gels) &&
                (e.laneNumber == null || gels[e.gelId]?.let { gel -> e.laneNumber in 1..(gel.lanesPerRow * gel.rowCount) } == true)
            }) { "判读包含重复样本、非本任务样本或无效胶图/泳道，整批未保存" }
        val existingBySample = genotypingDao.getInterpretationsForTask(taskId)
            .map { it.toDomain() }
            .associateBy { it.sampleId }
        val now = nowIso()

        val saved = entries.mapNotNull { entry ->
            val sample = samplesById[entry.sampleId] ?: return@mapNotNull null
            val prev = existingBySample[entry.sampleId]
            val nextVer = (prev?.version ?: 0) + 1
            val revision = InterpretationRevision(
                version = nextVer,
                resultValue = entry.resultValue,
                isNonGenotypeStatus = entry.isNonGenotypeStatus,
                operator = operator,
                timestamp = now,
                notes = entry.notes
            )
            PCRInterpretation(
                id = prev?.id ?: "interp_${taskId}_${sample.sampleNumber}",
                taskId = taskId,
                batchId = task.batchId,
                sampleId = sample.id,
                sampleNumber = entry.sampleNumber,
                mouseId = sample.mouseId,
                geneId = task.geneId,
                geneName = task.geneName,
                gelId = entry.gelId,
                laneNumber = entry.laneNumber,
                resultValue = entry.resultValue,
                isNonGenotypeStatus = entry.isNonGenotypeStatus,
                notes = entry.notes,
                version = nextVer,
                revisions = (prev?.revisions.orEmpty()) + revision,
                interpretedBy = operator,
                interpretedAt = now
            )
        }
        if (saved.isNotEmpty()) {
            genotypingDao.upsertInterpretations(saved.map { PCRInterpretationEntity.fromDomain(it) })
            genotypingDao.upsertTask(PCRTaskEntity.fromDomain(task.copy(status = GenotypingStatuses.TASK_COMPLETED, updatedAt = now)))
        }
        saved
    }

    suspend fun buildConfirmationPreviews(batchId: String): List<GenotypeConfirmation> {
        val batch = genotypingDao.getBatchById(batchId)?.toDomain() ?: return emptyList()
        val samples = genotypingDao.getSamplesForBatch(batchId).map { it.toDomain() }.sortedBy { it.sampleNumber }
        val interps = genotypingDao.getInterpretationsForBatch(batchId).map { it.toDomain() }
        val existingConfs = genotypingDao.getConfirmationsForBatch(batchId).map { it.toDomain() }.associateBy { it.mouseId }
        val miceById = colonyDao.getMice().associateBy { it.id }

        // Completing a subset in this batch must not close other matched loci.
        val outstanding = if (colonyDao.getPlanAudit("PLAN-$batchId") != null) {
            planningSnapshot().planMice(samples.map { it.mouseId }.toSet()).associate { p ->
                p.id to p.states.filterValues { it != LocusState.DONE }.keys
            }
        } else emptyMap()
        val previews = samples.map { s ->
            val mouse = miceById[s.mouseId]?.toDomain()
            val sampleInterps = interps.filter { it.sampleId == s.id }
            val locusMap = linkedMapOf<String, String>()
            val validUpdates = linkedMapOf<String, String>()
            var hasNonGeno = false

            sampleInterps.forEach { it ->
                locusMap[it.geneName] = it.resultValue
                if (!it.isDefinitive()) {
                    hasNonGeno = true
                } else {
                    validUpdates[it.geneName] = it.resultValue
                }
            }

            val before = mouse?.genotype ?: s.existingGenotypeSnapshot
            val after = if (validUpdates.isNotEmpty()) GenotypeStringMerger.mergeGenotype(before, validUpdates) else before
            val beforeTrim = before.trim()
            val hasBeforeFormal = beforeTrim.isNotEmpty() && beforeTrim != "待鉴定" && beforeTrim != "待测" && beforeTrim != "未知"
            val hasConflict = hasBeforeFormal && validUpdates.isNotEmpty() && beforeTrim != after.trim()
            val summaryStatus = when {
                validUpdates.isEmpty() -> GenotypingStatuses.SUMMARY_PENDING_REVIEW
                hasNonGeno || !sampleInterps.map { it.geneId }.containsAll(
                    s.recommendedGeneIds.ifEmpty { batch.selectedGeneIds } + outstanding[s.mouseId].orEmpty()
                ) ->
                    GenotypingStatuses.SUMMARY_PARTIAL
                else -> GenotypingStatuses.SUMMARY_COMPLETE
            }
            val prev = existingConfs[s.mouseId]?.takeIf { old ->
                old.locusResults == locusMap && sampleInterps.none { it.interpretedAt > old.confirmedAt }
            }
            GenotypeConfirmation(
                id = prev?.id ?: "conf_${batchId}_${s.mouseId}",
                batchId = batchId,
                mouseId = s.mouseId,
                toeIdSnapshot = s.toeIdSnapshot,
                sampleNumber = s.sampleNumber,
                locusResults = locusMap,
                summaryStatus = summaryStatus,
                beforeGenotype = before,
                afterGenotype = after,
                hasConflict = hasConflict,
                conflictAccepted = prev?.conflictAccepted ?: false,
                confirmed = prev?.confirmed ?: false,
                confirmedBy = prev?.confirmedBy.orEmpty(),
                confirmedAt = prev?.confirmedAt.orEmpty(),
                notes = prev?.notes.orEmpty()
            )
        }
        if (previews.isNotEmpty()) {
            genotypingDao.upsertConfirmations(previews.map { GenotypeConfirmationEntity.fromDomain(it) })
        }
        return previews
    }

    suspend fun confirmBatchResults(
        batchId: String,
        targetMouseIds: Set<String>? = null,
        acceptConflicts: Boolean = false,
        operator: String = "实验员"
    ): BatchConfirmationResult = protectedWrite { confirmBatchResultsInternal(batchId, targetMouseIds, acceptConflicts, operator) }

    private suspend fun confirmBatchResultsInternal(
        batchId: String, targetMouseIds: Set<String>?, acceptConflicts: Boolean, operator: String
    ): BatchConfirmationResult {
        val previews = buildConfirmationPreviews(batchId)
        val filtered = if (targetMouseIds != null) previews.filter { targetMouseIds.contains(it.mouseId) } else previews
        val now = nowIso()
        var confirmedCount = 0
        var partialCount = 0
        var skippedCount = 0
        val warnings = mutableListOf<GenotypeConfirmation>()
        if (!acceptConflicts) {
            val conflicts = filtered.filter {
                it.afterGenotype.isNotBlank() && it.afterGenotype != "待鉴定" && it.hasConflict
            }
            if (conflicts.isNotEmpty()) {
                return BatchConfirmationResult(
                    confirmedCount = 0,
                    partialCount = 0,
                    skippedCount = filtered.size,
                    conflictWarnings = conflicts
                )
            }
        }
        val updatedConfs = mutableListOf<GenotypeConfirmationEntity>()
        val miceToUpdate = mutableListOf<MouseEntity>()
        val affectedIds = mutableListOf<String>()

        for (conf in filtered) {
            if (conf.summaryStatus == GenotypingStatuses.SUMMARY_PENDING_REVIEW ||
                conf.afterGenotype.isBlank() || conf.afterGenotype == "待鉴定") {
                skippedCount++
                continue
            }
            if (conf.hasConflict && !acceptConflicts) {
                warnings += conf
                skippedCount++
                continue
            }
            val mouseEnt = colonyDao.getMouseById(conf.mouseId) ?: error("鉴定结果引用的小鼠不存在，整批未写入")
            miceToUpdate += mouseEnt.copy(genotype = conf.afterGenotype, updatedAt = now)
            affectedIds += mouseEnt.id
            val done = conf.copy(
                confirmed = true,
                conflictAccepted = conf.hasConflict && acceptConflicts,
                confirmedBy = operator,
                confirmedAt = now
            )
            updatedConfs += GenotypeConfirmationEntity.fromDomain(done)
            confirmedCount++
            if (conf.summaryStatus == GenotypingStatuses.SUMMARY_PARTIAL) partialCount++
        }

        if (miceToUpdate.isNotEmpty()) colonyDao.upsertMice(miceToUpdate)
        if (updatedConfs.isNotEmpty()) genotypingDao.upsertConfirmations(updatedConfs)
        if (affectedIds.isNotEmpty()) {
            colonyDao.upsertAuditLog(
                AuditLogEntity(
                    id = "LOG-${UUID.randomUUID().toString().take(8)}",
                    timestamp = now,
                    eventType = ActionType.BATCH_GENOTYPE,
                    targetMiceJson = stringListToJson(affectedIds),
                    targetCage = "",
                    targetLitter = "",
                    details = "基因鉴定批次 $batchId 人工确认回写 $confirmedCount 只小鼠（部分完成 $partialCount，跳过 $skippedCount）",
                    operatorPrompt = operator,
                    status = "SUCCESS"
                )
            )
        }
        if (warnings.isEmpty() && confirmedCount > 0) {
            genotypingDao.getBatchById(batchId)?.toDomain()?.let { b ->
                genotypingDao.upsertBatch(
                    GenotypingBatchEntity.fromDomain(b.copy(status = GenotypingStatuses.BATCH_CONFIRMED, updatedAt = now))
                )
            }
        }
        return BatchConfirmationResult(
            confirmedCount = confirmedCount,
            partialCount = partialCount,
            skippedCount = skippedCount,
            conflictWarnings = warnings
        )
    }
}
