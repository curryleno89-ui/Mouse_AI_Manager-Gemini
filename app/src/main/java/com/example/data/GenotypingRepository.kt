package com.example.data

import androidx.room.withTransaction
import java.util.UUID

/** Transactional application service for the genotyping workflow. */
class GenotypingRepository(
    private val database: MouseLabDatabase,
    private val colonyDao: ColonyDao,
    private val dao: GenotypingDao
) {
    suspend fun saveGeneAndVersion(gene: Gene, versionDraft: GeneAssayVersion, createNewVersion: Boolean): Pair<Gene, GeneAssayVersion> =
        database.withTransaction {
            val versions = dao.getVersionsForGene(gene.id).map { it.toDomain() }
            val existing = versions.firstOrNull { it.id == versionDraft.id }
            val nextNumber = (versions.maxOfOrNull { it.versionNumber } ?: 0) + 1
            val version = if (createNewVersion || existing == null) versionDraft.copy(
                id = UUID.randomUUID().toString(), geneId = gene.id,
                versionNumber = if (versions.isEmpty()) 1 else nextNumber, createdAt = nowIso()
            ) else versionDraft.copy(id = existing.id, geneId = gene.id, versionNumber = existing.versionNumber)
            val savedGene = gene.copy(currentVersionId = version.id)
            dao.upsertGene(GeneEntity.fromDomain(savedGene))
            dao.upsertAssayVersion(GeneAssayVersionEntity.fromDomain(version))
            savedGene to version
        }

    suspend fun activateGeneVersion(geneId: String, versionId: String) = database.withTransaction {
        val version = dao.getVersionsForGene(geneId).firstOrNull { it.id == versionId }
            ?: throw NoSuchElementException("找不到检测方案版本")
        val gene = dao.getGeneById(geneId)?.toDomain() ?: throw NoSuchElementException("找不到基因记录")
        dao.upsertGene(GeneEntity.fromDomain(gene.copy(currentVersionId = version.id)))
    }

    suspend fun deleteGene(geneId: String) = database.withTransaction {
        dao.getVersionsForGene(geneId).forEach { dao.deleteAssayVersion(it.id) }
        dao.deleteGene(geneId)
    }

    suspend fun allocateNextBatchCode(): String {
        val year = java.time.LocalDate.now().year
        val maxSeq = dao.getAllBatchesForCodeAllocation().mapNotNull { row ->
            Regex("^PCR-$year-(\\d+)$").matchEntire(row.batchCode)?.groupValues?.get(1)?.toIntOrNull()
        }.maxOrNull() ?: 0
        return "PCR-$year-" + (maxSeq + 1).toString().padStart(3, '0')
    }

    suspend fun createBatchWithSamples(
        batchCodeInput: String = "", name: String, date: String = java.time.LocalDate.now().toString(),
        operator: String = "", notes: String = "",
        selectedMouseIds: List<String>, selectedGeneIds: List<String> = emptyList(),
        inferences: List<BreedingGenotypeInference> = emptyList()
    ): Pair<GenotypingBatch, List<GenotypingSample>> = database.withTransaction {
        require(selectedMouseIds.isNotEmpty()) { "至少选择一只小鼠" }
        val mice = colonyDao.getMice().map { it.toDomain() }.associateBy { it.id }
        val selectedMice = selectedMouseIds.distinct().map { id ->
            mice[id] ?: throw NoSuchElementException("找不到小鼠：$id")
        }
        val code = batchCodeInput.trim().ifBlank { allocateNextBatchCode() }
        require(dao.getAllBatchesForCodeAllocation().none { it.batchCode.equals(code, true) }) { "批次编号已存在：$code" }
        val batch = GenotypingBatch(batchCode = code, name = name.trim(), date = date.trim(),
            operator = operator.trim(), notes = notes.trim(), createdAt = nowIso(),
            nextSampleNumber = selectedMice.size + 1, selectedGeneIds = selectedGeneIds.distinct())
        val samples = selectedMice.mapIndexed { index, mouse ->
            val recommended = inferences.filter { it.mouseId == mouse.id && it.selectedForTest }
                .map { it.geneId }.filter(String::isNotBlank).distinct()
            GenotypingSample(
                id = UUID.randomUUID().toString(), batchId = batch.id, mouseId = mouse.id,
                sampleNumber = index + 1, selectedGeneIds = selectedGeneIds.distinct(),
                clipStatus = GenotypingStatuses.CLIP_UNCLIPPED, toeIdSnapshot = mouse.toeId,
                cageIdSnapshot = mouse.cageId, recommendedGeneIds = recommended,
                litterIdSnapshot = mouse.litterId, genderSnapshot = mouse.gender.displayName
            )
        }
        dao.upsertBatch(GenotypingBatchEntity.fromDomain(batch))
        dao.upsertSamples(samples.map(GenotypingSampleEntity::fromDomain))
        batch to samples
    }

    suspend fun addSamplesToBatch(batchId: String, mouseIds: List<String>, geneIds: List<String> = emptyList()): List<GenotypingSample> =
        database.withTransaction {
            val batch = dao.getBatchById(batchId)?.toDomain() ?: throw NoSuchElementException("找不到检测批次")
            val current = dao.getSamplesForBatch(batchId).map { it.toDomain() }
            val existingIds = current.map { it.mouseId }.toSet()
            val mice = colonyDao.getMice().map { it.toDomain() }.associateBy { it.id }
            val additions = mouseIds.distinct().filterNot { it in existingIds }.mapNotNull { mice[it] }
            val start = (current.maxOfOrNull { it.sampleNumber } ?: 0) + 1
            val samples = additions.mapIndexed { index, mouse ->
                GenotypingSample(
                    id = UUID.randomUUID().toString(), batchId = batch.id, mouseId = mouse.id,
                    sampleNumber = start + index, selectedGeneIds = geneIds.distinct(),
                    clipStatus = GenotypingStatuses.CLIP_UNCLIPPED, toeIdSnapshot = mouse.toeId,
                    cageIdSnapshot = mouse.cageId, recommendedGeneIds = geneIds.distinct(),
                    litterIdSnapshot = mouse.litterId, genderSnapshot = mouse.gender.displayName
                )
            }
            if (samples.isNotEmpty()) dao.upsertSamples(samples.map(GenotypingSampleEntity::fromDomain))
            dao.upsertBatch(GenotypingBatchEntity.fromDomain(batch.copy(
                nextSampleNumber = start + samples.size,
                selectedGeneIds = (batch.selectedGeneIds + geneIds).distinct()
            )))
            samples
        }

    suspend fun removeSampleFromBatch(batchId: String, sampleId: String) {
        val sample = dao.getSamplesForBatch(batchId).firstOrNull { it.id == sampleId } ?: return
        require(dao.getTasksForBatch(batchId).none { sampleId in it.toDomain().sampleIds }) {
            "该样本已关联 PCR 任务，不能直接移除"
        }
        dao.deleteSample(sample.id)
    }

    suspend fun updateBatchSelectedGenes(batchId: String, selectedGeneIds: List<String>, inferences: List<BreedingGenotypeInference>) =
        database.withTransaction {
            val updated = dao.getSamplesForBatch(batchId).map { it.toDomain() }.map { sample ->
                val recommended = inferences.filter { it.mouseId == sample.mouseId && it.selectedForTest }
                    .map { it.geneId }.filter(String::isNotBlank).distinct()
                sample.copy(selectedGeneIds = selectedGeneIds.distinct(), recommendedGeneIds = recommended)
            }
            if (updated.isNotEmpty()) dao.upsertSamples(updated.map(GenotypingSampleEntity::fromDomain))
            dao.getBatchById(batchId)?.toDomain()?.let { batch ->
                dao.upsertBatch(GenotypingBatchEntity.fromDomain(batch.copy(
                    selectedGeneIds = selectedGeneIds.distinct(),
                    nextSampleNumber = (updated.maxOfOrNull { it.sampleNumber } ?: 0) + 1
                )))
            }
        }

    suspend fun updateSampleClipStatus(sampleId: String, status: String, notes: String? = null) {
        val sample = dao.getAllSamplesForLookup().firstOrNull { it.id == sampleId }?.toDomain()
            ?: throw NoSuchElementException("找不到剪尾样本")
        require(status in setOf(GenotypingStatuses.CLIP_CLIPPED, GenotypingStatuses.CLIP_UNCLIPPED,
            GenotypingStatuses.CLIP_FAILED, GenotypingStatuses.CLIP_LOST)) { "未知的剪尾状态：$status" }
        dao.upsertSample(GenotypingSampleEntity.fromDomain(sample.copy(clipStatus = status)))
    }

    suspend fun batchMarkSamplesClipped(sampleIds: List<String>, status: String) = database.withTransaction {
        require(status in setOf(GenotypingStatuses.CLIP_CLIPPED, GenotypingStatuses.CLIP_UNCLIPPED,
            GenotypingStatuses.CLIP_FAILED, GenotypingStatuses.CLIP_LOST)) { "未知的剪尾状态：$status" }
        val ids = sampleIds.toSet()
        dao.getAllSamplesForLookup().filter { it.id in ids }.forEach { entity ->
            dao.upsertSample(GenotypingSampleEntity.fromDomain(entity.toDomain().copy(clipStatus = status)))
        }
    }

    suspend fun createPcrTask(
        batchId: String, name: String, geneId: String, sampleIds: List<String>, gelFormatWells: Int = 25,
        operator: String = "", experimentDate: String = java.time.LocalDate.now().toString(), notes: String = ""
    ): PCRTask = database.withTransaction {
        val gene = dao.getGeneById(geneId)?.toDomain() ?: throw NoSuchElementException("找不到目标基因")
        val version = dao.getVersionsForGene(geneId).map { it.toDomain() }
            .firstOrNull { it.id == gene.currentVersionId } ?: throw NoSuchElementException("该基因尚未配置当前检测方案")
        val selected = dao.getSamplesForBatch(batchId).map { it.toDomain() }.filter { it.id in sampleIds.toSet() }
        require(selected.isNotEmpty()) { "PCR 任务至少需要一个样本" }
        val calculation = PcrMixCalculator.calculateSummary(selected.size, gelFormatWells)
        fun snapshot(items: List<PcrRecipeIngredient>, bands: List<GeneBandSpec>, stages: List<PcrProgramStage>, options: List<String>, title: String, totalVolume: Double, primers: List<PrimerSpec>) =
            PcrRecipeSnapshot(
                items = items.map { item ->
                    val volume = item.singleRxnVolumeUl * calculation.totalReactions
                    PcrRecipeLine(item.name, item.singleRxnVolumeUl, volume, volume, calculation.totalReactions, item.isCommonMasterMix, unit = item.unit)
                },
                expectedBandsSummary = bands.joinToString("、") { it.formattedLabel() },
                programStages = stages, interpretationOptions = options,
                systemTitle = title, totalVolumeUl = totalVolume,
                primerSummary = primers.joinToString("、") { it.name }
            )
        val task = PCRTask(
            batchId = batchId, name = name.trim(), geneId = geneId,
            geneName = gene.shortName.ifBlank { gene.name }, assayVersionId = version.id,
            sampleIds = selected.map { it.id }, calculation = calculation,
            recipeSnapshot = snapshot(version.effectiveRecipeItems(), version.expectedBands, version.effectiveProgramStages(), version.allInterpretationOptions(),
                "目标基因体系", version.totalVolumeUl, version.effectivePrimers()).copy(
                    pcrProgram = version.pcrProgram, positiveControlInfo = version.positiveControlInfo
                ),
            controlRecipeSnapshot = if (gene.isDualSystem()) snapshot(version.effectiveControlRecipeItems(), emptyList(), version.controlProgramStages, emptyList(),
                "WT 内参体系", version.controlTotalVolumeUl, version.controlPrimers) else null,
            operator = operator, experimentDate = experimentDate, notes = notes, createdAt = nowIso(),
            sampleNumbers = selected.map { it.sampleNumber }, gelFormatWells = gelFormatWells,
            assayVersionLabel = version.versionLabel, assayType = gene.effectiveAssayTypeDisplay()
        )
        dao.upsertTask(PcrTaskEntity.fromDomain(task))
        task
    }

    suspend fun recalculateOrOverridePcrTask(
        taskId: String, sampleIds: List<String>? = null, gelFormatWells: Int? = null,
        overrides: Map<String, MixOverrideInput> = emptyMap(), newStatus: String? = null, notes: String? = null
    ): PCRTask = database.withTransaction {
        val task = dao.getTaskById(taskId)?.toDomain() ?: throw NoSuchElementException("找不到 PCR 任务")
        val ids = sampleIds ?: task.sampleIds
        val samples = dao.getSamplesForBatch(task.batchId).map { it.toDomain() }
        require(ids.all { id -> samples.any { it.id == id } }) { "PCR 任务包含不属于该批次的样本" }
        val reactions = PcrMixCalculator.calculateSummary(ids.size, gelFormatWells ?: task.gelFormatWells)
        val lines = task.recipeSnapshot.items.map { line ->
            val calculated = line.singleRxnVolumeUl * reactions.totalReactions
            val override = overrides[line.name]
            if (override == null) line.copy(calculatedVolumeUl = calculated, actualVolumeUl = calculated, reactionMultiplier = reactions.totalReactions)
            else line.copy(calculatedVolumeUl = calculated, actualVolumeUl = override.actualVolumeUl,
                reactionMultiplier = reactions.totalReactions, isOverridden = true,
                overrideReason = override.reason, overrideOperator = override.operator)
        }
        val updated = task.copy(
            sampleIds = ids, sampleNumbers = ids.mapNotNull { id -> samples.firstOrNull { it.id == id }?.sampleNumber },
            calculation = reactions, recipeSnapshot = task.recipeSnapshot.copy(items = lines),
            status = newStatus ?: task.status, notes = notes ?: task.notes,
            gelFormatWells = gelFormatWells ?: task.gelFormatWells
        )
        dao.upsertTask(PcrTaskEntity.fromDomain(updated))
        updated
    }

    suspend fun addGelImage(
        taskId: String, imagePath: String, imageWidth: Int, imageHeight: Int,
        machinePreset: MachineGelPreset, lanesPerRow: Int = machinePreset.defaultWellsPerRow, rowCount: Int = 1, notes: String = ""
    ): PCRGelImage {
        require(dao.getTaskById(taskId) != null) { "找不到 PCR 任务" }
        val current = dao.getGelImagesForTask(taskId).map { it.toDomain() }
        val gel = PCRGelImage(taskId = taskId, imagePath = imagePath, imageWidth = imageWidth,
            imageHeight = imageHeight, machinePreset = machinePreset, lanesPerRow = lanesPerRow,
            rowCount = rowCount, displayOrder = (current.maxOfOrNull { it.displayOrder } ?: 0) + 1, notes = notes)
        dao.upsertGelImage(PcrGelImageEntity.fromDomain(gel))
        return gel
    }

    suspend fun updateGelViewerState(gel: PCRGelImage) {
        require(dao.getGelImageById(gel.id) != null) { "找不到胶图" }
        dao.upsertGelImage(PcrGelImageEntity.fromDomain(gel))
    }

    suspend fun saveLaneMappings(gelId: String, mappings: List<PCRLaneMapping>) = database.withTransaction {
        val gel = dao.getGelImageById(gelId)?.toDomain() ?: throw NoSuchElementException("找不到目标胶图")
        require(mappings.all { it.gelImageId == gelId && it.taskId == dao.getTaskById(gel.taskId)?.id }) {
            "泳道映射与胶图/PCR任务不匹配"
        }
        require(mappings.map { it.laneNumber }.distinct().size == mappings.size) { "泳道号不能重复" }
        dao.upsertLaneMappings(mappings.map(PcrLaneMappingEntity::fromDomain))
    }

    suspend fun deleteGelImage(gelId: String) = database.withTransaction {
        dao.getAllLaneMappingsForGel(gelId).forEach { dao.deleteLaneMapping(it.id) }
        dao.deleteGelImage(gelId)
    }

    suspend fun saveInterpretations(taskId: String, entries: List<InterpretationEntryInput>, operator: String = ""): List<PCRInterpretation> =
        database.withTransaction {
            val task = dao.getTaskById(taskId)?.toDomain() ?: throw NoSuchElementException("找不到 PCR 任务")
            val samples = dao.getSamplesForBatch(task.batchId).map { it.toDomain() }.associateBy { it.id }
            val gene = dao.getGeneById(task.geneId)?.toDomain()
            val previous = dao.getInterpretationsForTask(taskId).map { it.toDomain() }
            val saved = entries.map { entry ->
                val sample = samples[entry.sampleId] ?: throw NoSuchElementException("找不到样本：${entry.sampleId}")
                val old = previous.firstOrNull { it.sampleId == entry.sampleId && it.geneId == task.geneId }
                PCRInterpretation(
                    id = old?.id ?: UUID.randomUUID().toString(), taskId = task.id, batchId = task.batchId,
                    sampleId = sample.id, sampleNumber = sample.sampleNumber, mouseId = sample.mouseId,
                    geneId = task.geneId, geneName = task.geneName.ifBlank { gene?.name.orEmpty() },
                    gelId = entry.gelImageId, laneNumber = entry.laneNumber,
                    resultValue = entry.resultValue, version = (old?.version ?: 0) + 1,
                    isNonGenotypeStatus = entry.isNonGenotypeStatus,
                    revisions = old?.let { it.revisions + GelInterpretationRevision(it.resultValue, it.version) }.orEmpty(),
                    notes = entry.note.ifBlank { operator }
                )
            }
            if (saved.isNotEmpty()) dao.upsertInterpretations(saved.map(PcrInterpretationEntity::fromDomain))
            saved
        }

    suspend fun buildConfirmationPreviews(batchId: String): List<GenotypeConfirmation> {
        val samples = dao.getSamplesForBatch(batchId).map { it.toDomain() }
        val sampleIds = samples.map { it.id }.toSet()
        val interpretations = dao.getAllInterpretationsForBatch(batchId).map { it.toDomain() }.filter { it.sampleId in sampleIds }
        val genes = dao.getGenes().map { it.toDomain() }.associateBy { it.id }
        val miceById = colonyDao.getMice().associate { entity -> entity.id to entity.toDomain() }
        return samples.groupBy { it.mouseId }.map { (mouseId, mouseSamples) ->
            val results = interpretations.filter { it.sampleId in mouseSamples.map { sample -> sample.id } }
            val loci = results.associate { result ->
                (genes[result.geneId]?.shortName ?: result.geneName).ifBlank { result.geneId } to result.resultValue
            }
            val valid = loci.filterValues { it.isNotBlank() && it !in GenotypingStatuses.NON_GENOTYPE_OPTIONS }
            val expected = mouseSamples.flatMap { it.selectedGeneIds }.distinct().size
            val status = when {
                results.isEmpty() -> GenotypingStatuses.SUMMARY_PENDING_REVIEW
                expected > 0 && valid.size >= expected -> GenotypingStatuses.SUMMARY_COMPLETE
                valid.isNotEmpty() -> GenotypingStatuses.SUMMARY_PARTIAL
                else -> GenotypingStatuses.SUMMARY_PENDING_REVIEW
            }
            val mouse = miceById[mouseId]
            val before = mouse?.genotype.orEmpty()
            val conflicts = valid.any { (gene, result) ->
                before.contains(gene, true) && !before.contains(result, true)
            }
            val retained = before.split(Regex("[;；]")).map(String::trim).filter(String::isNotBlank)
                .filterNot { old -> valid.keys.any { old.startsWith(it, true) } }
            val after = (retained + valid.map { (gene, result) -> gene + " " + result }).distinct().joinToString("；")
            val sample = mouseSamples.minByOrNull { it.sampleNumber }
            GenotypeConfirmation(
                mouseId = mouseId,
                genotype = after.ifBlank { before },
                confirmed = false,
                locusResults = loci,
                summaryStatus = status,
                hasConflict = conflicts,
                batchId = batchId,
                sampleNumber = sample?.sampleNumber ?: 0,
                toeIdSnapshot = sample?.toeIdSnapshot.orEmpty(),
                beforeGenotype = before,
                afterGenotype = after.ifBlank { before }
            )
        }
    }

    suspend fun confirmBatchResults(
        batchId: String, targetMouseIds: Set<String>? = null, acceptConflicts: Boolean = false, operator: String = ""
    ): BatchConfirmationResult = database.withTransaction {
        val previews = buildConfirmationPreviews(batchId).filter { targetMouseIds == null || it.mouseId in targetMouseIds }
        val mice = colonyDao.getMice().associateBy { it.id }
        val warnings = mutableListOf<GenotypeConflictWarning>()
        var confirmed = 0
        var partial = 0
        previews.forEach { preview ->
            val entity = mice[preview.mouseId] ?: return@forEach
            val mouse = entity.toDomain()
            val additions = preview.locusResults.filterValues { it.isNotBlank() && it !in GenotypingStatuses.NON_GENOTYPE_OPTIONS }
            if (additions.isEmpty()) return@forEach
            val conflicts = additions.filter { (gene, result) ->
                mouse.genotype.contains(gene, true) && !mouse.genotype.contains(result, true)
            }
            if (conflicts.isNotEmpty() && !acceptConflicts) {
                warnings += GenotypeConflictWarning(
                    mouseId = mouse.id,
                    message = "已有基因型与本次结果冲突：${conflicts.keys.joinToString("、")}",
                    sampleNumber = preview.sampleNumber,
                    toeIdSnapshot = preview.toeIdSnapshot,
                    beforeGenotype = mouse.genotype,
                    afterGenotype = preview.afterGenotype
                )
                return@forEach
            }
            val retained = mouse.genotype.split(Regex("[;；]")).map(String::trim).filter(String::isNotBlank)
                .filterNot { old -> additions.keys.any { old.startsWith(it, true) } }
            val merged = (retained + additions.map { (gene, result) -> gene + " " + result }).distinct().joinToString("；")
            colonyDao.upsertMouse(MouseEntity.fromDomain(mouse.copy(genotype = merged, updatedAt = nowIso())))
            confirmed++
            if (preview.summaryStatus == GenotypingStatuses.SUMMARY_PARTIAL) partial++
        }
        BatchConfirmationResult(confirmedCount = confirmed, partialCount = partial, conflictWarnings = warnings)
    }
}
