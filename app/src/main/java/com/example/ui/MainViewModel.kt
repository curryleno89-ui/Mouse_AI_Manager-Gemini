package com.example.ui
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

import androidx.lifecycle.ViewModel
import com.example.BuildConfig
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.MouseAiParser
import com.example.data.BatchConfirmationResult
import com.example.data.BatchImportSummary
import com.example.data.BreedingGenotypeInference
import com.example.data.Cage
import com.example.data.CageChangeSheet
import com.example.data.ColonyRepository
import com.example.data.ColonySnapshot
import com.example.data.ExecutionResult
import com.example.data.FacilityRack
import com.example.data.FacilityZone
import com.example.data.Gene
import com.example.data.GeneAssayVersion
import com.example.data.GenotypeConfirmation
import com.example.data.GenotypeSheetParseResult
import com.example.data.GenotypeTest
import com.example.data.GenotypingBatch
import com.example.data.ImportRowLike
import com.example.data.InterpretationEntryInput
import com.example.data.Litter
import com.example.data.LitterStartInfo
import com.example.data.MachineGelPreset
import com.example.data.MixOverrideInput
import com.example.data.Mouse
import com.example.data.PCRGelImage
import com.example.data.PCRLaneMapping
import com.example.data.PCRTask
import com.example.data.PendingConfirmation
import com.example.data.PrimerLocus
import com.example.data.ProposedAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val charsCount: Int) : AiUiState
    data class Error(val message: String, val lastPrompt: String) : AiUiState
}

enum class AppRoute(val route: String, val title: String) {
    OVERVIEW("overview", "工作台"),
    INCOMPLETE("incomplete", "待补全"),
    DASHBOARD("dashboard", "群体大盘"),
    BOARD("board", "笼位管理"),
    LITTERS("litters", "窝号管理"),
    WEANING("weaning", "剪尾离乳"),
    GENOTYPING("genotyping", "基因鉴定"),
    CAGE_CHANGE("cage_change", "换笼周单"),
    ZONES("zones", "园区屏障"),
    AUDIT("audit", "变动审计")
}

class MainViewModel(
    private val repository: ColonyRepository,
    private val aiParser: MouseAiParser = MouseAiParser()
) : ViewModel() {

    private val _bannerNotice = MutableStateFlow<String?>(null)
    val bannerNotice: StateFlow<String?> = _bannerNotice.asStateFlow()

    val colony: StateFlow<ColonySnapshot> = repository.colonyFlow
        .catch { e ->
            _bannerNotice.value = "数据加载异常：${e.message ?: "请检查本地数据库"}"
            emit(ColonySnapshot())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ColonySnapshot())

    val pendingConfirmation: StateFlow<PendingConfirmation?> = repository.pendingConfirmationFlow
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _selectedGlobalZone = MutableStateFlow("全部分区")
    val selectedGlobalZone: StateFlow<String> = _selectedGlobalZone.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _executionResult = MutableStateFlow<ExecutionResult?>(null)
    val executionResult: StateFlow<ExecutionResult?> = _executionResult.asStateFlow()

    private val _litterStartInfo = MutableStateFlow<LitterStartInfo?>(null)
    val litterStartInfo: StateFlow<LitterStartInfo?> = _litterStartInfo.asStateFlow()

    private val _activeGenotypingBatchId = MutableStateFlow<String?>(null)
    val activeGenotypingBatchId: StateFlow<String?> = _activeGenotypingBatchId.asStateFlow()

    private val _activePcrTaskId = MutableStateFlow<String?>(null)
    val activePcrTaskId: StateFlow<String?> = _activePcrTaskId.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.ensureSeeded(demoOnFirstRun = false)
                _litterStartInfo.value = repository.getLitterStartInfo()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerNotice.value = "初始化数据异常：${e.message ?: "请尝试重启或恢复备份"}"
            }
        }
    }

    fun selectActiveGenotypingBatch(batchId: String?) {
        _activeGenotypingBatchId.value = batchId
    }

    fun selectActivePcrTask(taskId: String?) {
        _activePcrTaskId.value = taskId
    }

    fun setGlobalZone(zone: String) {
        _selectedGlobalZone.value = zone
    }

    fun clearBanner() {
        _bannerNotice.value = null
    }

    fun showNotice(msg: String) {
        _bannerNotice.value = msg
    }

    fun dismissExecutionResult() {
        _executionResult.value = null
    }

    fun dismissAiError() {
        _aiState.value = AiUiState.Idle
    }

    // ===== AI Parsing & Confirmation Lifecycle =====

    private suspend fun assistantScope(zone: String) = com.example.ai.AssistantScope(
        repository.getMiceSnapshot(), repository.getAssistantCages(), zone
    )

    fun parseCommand(prompt: String, forceRuleEngine: Boolean = false, deepSeekKey: String? = null) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _aiState.value is AiUiState.Loading || _aiState.value is AiUiState.Streaming) return
        val zone = selectedGlobalZone.value
        _aiState.value = AiUiState.Loading
        viewModelScope.launch {
            try {
                val raw = when {
                    forceRuleEngine || BuildConfig.OFFLINE_ONLY || (deepSeekKey == null && !BuildConfig.GEMINI_ENABLED) -> aiParser.parseWithRuleEngine(clean)
                    deepSeekKey != null -> {
                        val response = com.example.ai.DeepSeek.complete(clean, deepSeekKey)
                        aiParser.decodeOnline(clean, response, com.example.ai.DeepSeek.MODEL).getOrThrow()
                    }
                    else -> aiParser.parseWithGemini(clean) { partial ->
                        _aiState.value = AiUiState.Streaming(partial.length)
                    }.getOrThrow()
                }
                repository.savePendingConfirmation(assistantScope(zone).prepare(aiParser, raw))
                _aiState.value = AiUiState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = when {
                    deepSeekKey != null -> "DeepSeek 未能完成请求，请检查密钥或改用本地规则"
                    forceRuleEngine || BuildConfig.OFFLINE_ONLY -> "本地解析失败，请核对指令"
                    else -> "Gemini 调用失败，请重试或改用本地规则"
                }
                _aiState.value = AiUiState.Error(message, clean)
            }
        }
    }

    fun removePendingAction(conf: PendingConfirmation, actionId: String) {
        viewModelScope.launch {
            val remaining = conf.actions.filter { it.id != actionId }
            if (remaining.isEmpty()) {
                repository.rejectPendingConfirmation(conf.id)
            } else {
                repository.updatePendingConfirmation(
                    conf.copy(
                        actions = remaining,
                        hasClarificationNeeded = remaining.any { it.needsClarification }
                    )
                )
            }
        }
    }

    fun updatePendingAction(conf: PendingConfirmation, updatedAction: ProposedAction) {
        viewModelScope.launch {
            val checked = runCatching {
                assistantScope(selectedGlobalZone.value).prepare(aiParser, conf.copy(
                    actions = listOf(updatedAction.copy(missingFields = emptyList(), clarificationPrompt = ""))
                )).actions.single()
            }.getOrElse {
                if (it is CancellationException) throw it
                showNotice("参数无效，未更改确认单")
                return@launch
            }
            val updatedList = conf.actions.map { if (it.id == updatedAction.id) checked else it }
            repository.updatePendingConfirmation(
                conf.copy(
                    actions = updatedList,
                    hasClarificationNeeded = updatedList.any { it.needsClarification }
                )
            )
        }
    }

    fun resolveClarificationMouse(
        conf: PendingConfirmation,
        actionId: String,
        queryRef: String,
        chosenMouseId: String
    ) {
        viewModelScope.launch {
            val updated = assistantScope(selectedGlobalZone.value).choose(
                aiParser, conf, actionId, queryRef, chosenMouseId
            )
            if (updated == conf) {
                showNotice("候选已变化，请重新解析")
                return@launch
            }
            repository.updatePendingConfirmation(updated)
        }
    }

    fun confirmPending(conf: PendingConfirmation) {
        viewModelScope.launch {
            try {
                val res = repository.executeConfirmation(conf)
                _executionResult.value = res
                _litterStartInfo.value = repository.getLitterStartInfo()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerNotice.value = "执行失败：${e.localizedMessage}"
            }
        }
    }

    fun rejectPending(confId: String) {
        viewModelScope.launch {
            _bannerNotice.value = if (repository.rejectPendingConfirmation(confId))
                "已取消待确认指令，未写入任何数据"
            else "该确认单已处理或不存在，无法取消"
        }
    }

    // All protected direct operations report errors rather than letting a
    // failed snapshot/transaction escape and crash the UI coroutine.
    private fun launchWrite(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { _bannerNotice.value = "操作未完成：${e.localizedMessage}" }
    }

    // ===== Direct Repository Operations =====

    fun saveMouse(mouse: Mouse, isNew: Boolean = false) = launchWrite {
        val saved = repository.saveMouse(mouse, isNew)
        val label = saved.toeId.ifBlank { "未编号" }
        _bannerNotice.value = if (isNew) "已新建小鼠 $label（ID:${saved.id}）" else "已更新 $label（ID:${saved.id}）"
    }

    fun updateMouseFields(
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
    ) = launchWrite {
        updateMouseFromForm(mouseId, toeId, gender, strain, genotype, cageId, birthDate, litterId, status, notes)
    }

    suspend fun saveStrain(previous: com.example.data.Strain?, item: com.example.data.Strain) =
        repository.saveStrain(previous, item)

    suspend fun updateMouseFromForm(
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
        repository.updateMouseFields(
            strainId = strainId,
            purpose = purpose,
            lifeStage = lifeStage,
            breedingRole = breedingRole,
            plannedExperiment = plannedExperiment,
            mouseId = mouseId,
            toeId = toeId,
            gender = gender,
            strain = strain,
            genotype = genotype,
            cageId = cageId,
            birthDate = birthDate,
            litterId = litterId,
            status = status,
            notes = notes
        )
        _bannerNotice.value = "已保存 $mouseId 档案更改"
    }

    suspend fun applyBoardBatch(edit: com.example.data.BoardBatchEdit) {
        repository.applyBoardBatch(edit)
        _bannerNotice.value = "已完成${edit.kind.title}：${edit.mice.size} 只小鼠"
    }

    fun batchUpdateMice(
        mouseIds: List<String>,
        targetCage: String? = null,
        gender: String? = null,
        genotype: String? = null,
        litterId: String? = null,
        status: String? = null
    ) = launchWrite {
        repository.batchUpdateMice(mouseIds, targetCage, gender, genotype, litterId, status)
        _bannerNotice.value = "已批量更新 ${mouseIds.size} 只小鼠"
    }

    fun markMiceDead(mouseIds: List<String>, status: String, reason: String) = launchWrite {
        repository.markMiceDead(mouseIds, status, reason)
        _bannerNotice.value = "已标记 ${mouseIds.size} 只小鼠为「$status」"
    }

    fun restoreMiceAlive(mouseIds: List<String>, targetCage: String? = null) = launchWrite {
        repository.restoreMiceAlive(mouseIds, targetCage)
        _bannerNotice.value = "已恢复 ${mouseIds.size} 只小鼠为存活"
    }

    fun deleteMicePermanently(mouseIds: List<String>) = launchWrite {
        repository.deleteMicePermanently(mouseIds)
        _bannerNotice.value = "已永久删除 ${mouseIds.size} 只小鼠记录"
    }

    fun togglePinMouse(mouseId: String) = viewModelScope.launch {
        repository.updateSettings { s ->
            val next = if (mouseId in s.pinnedMouseIds) s.pinnedMouseIds - mouseId else s.pinnedMouseIds + mouseId
            s.copy(pinnedMouseIds = next)
        }
    }

    fun createCage(cage: Cage) = launchWrite {
        repository.createCage(cage)
        _bannerNotice.value = "已新建笼位 ${cage.id}"
    }

    suspend fun createMouseFromForm(mouse: Mouse) {
        val saved = repository.saveMouse(mouse, true)
        _bannerNotice.value = "已新建小鼠 ${saved.toeId.ifBlank { "未编号" }}"
    }

    suspend fun createLitterFromForm(litter: Litter) {
        repository.createLitter(litter)
        _litterStartInfo.value = repository.getLitterStartInfo()
        _bannerNotice.value = "已登记新窝"
    }

    fun upsertCage(cage: Cage, replaceEmpty: Cage? = null) = launchWrite {
        repository.upsertCage(cage, replaceEmpty)
        _bannerNotice.value = "已保存笼位 ${cage.id}"
    }

    fun deleteCage(cageId: String) = launchWrite {
        repository.deleteCage(cageId)
        _bannerNotice.value = "已删除笼位 $cageId"
    }

    fun upsertRack(rack: FacilityRack, previousCode: String? = null) = launchWrite {
        repository.upsertRack(rack, previousCode)
        _bannerNotice.value = "已保存笼架 ${rack.code}（${rack.name}）"
    }

    fun deleteRack(rackId: String) = launchWrite {
        repository.deleteRack(rackId)
        _bannerNotice.value = "已删除笼架"
    }

    fun saveCageOrder(orderedIds: List<String>) = viewModelScope.launch {
        repository.updateSettings { it.copy(cageOrder = orderedIds) }
        _bannerNotice.value = if (orderedIds.isEmpty()) "已恢复默认笼位排序" else "已保存自定义笼位排序"
    }

    fun moveCageToRack(cageId: String, zone: String, newRackCode: String) = launchWrite {
        repository.moveCageToRack(cageId, zone, newRackCode)
        _bannerNotice.value = "已将笼位 $cageId 移至 ${newRackCode.uppercase()}号架"
    }

    fun swapOrMoveCage(
        sourceCageId: String,
        targetCageId: String,
        zone: String,
        targetRackCode: String
    ) = launchWrite {
        repository.swapOrMoveCage(sourceCageId, targetCageId, zone, targetRackCode)
        _bannerNotice.value = "已更新笼位位置：$sourceCageId ↔ $targetCageId"
    }

    fun upsertZone(zone: FacilityZone, previousName: String? = null) = launchWrite {
        repository.upsertZone(zone, previousName)
        _bannerNotice.value = "已保存分区 ${zone.name}"
    }

    fun deleteZone(zoneId: String) = launchWrite {
        repository.deleteZone(zoneId)
        _bannerNotice.value = "已删除空分区"
    }

    fun assignCagesToZone(cageIds: List<String>, targetZone: String) = launchWrite {
        repository.assignCagesToZone(cageIds, targetZone)
        _bannerNotice.value = "已将 ${cageIds.size} 个笼位划归至 $targetZone"
    }

    fun upsertLitter(litter: Litter) = launchWrite {
        repository.upsertLitter(litter)
        _litterStartInfo.value = repository.getLitterStartInfo()
        _bannerNotice.value = "已保存窝号记录"
    }

    fun adjustLitterCounts(litterId: String, newRemaining: Int? = null, deadDelta: Int = 0) = launchWrite {
        val saved = repository.adjustLitterCounts(litterId, newRemaining, deadDelta)
        _bannerNotice.value = if (saved) "已更新窝 $litterId 幼鼠数量" else "未保存：数量超出当前范围或窝已不存在"
    }

    fun deleteLitter(litterId: String) = launchWrite {
        repository.deleteLitter(litterId)
        _bannerNotice.value = "已删除窝记录 $litterId"
    }

    val weanedIds = androidx.compose.runtime.mutableStateListOf<String>()
    var openWeanedSelection = false
    var selectedWeaningSheet by androidx.compose.runtime.mutableStateOf<String?>(null)
    fun applyDetails(selected: List<com.example.data.DetailDecision>, finished: (String?) -> Unit) = viewModelScope.launch {
        try {
            val ids = repository.applyDetails(selected)
            val sheetId = selected.first().review.sheetId
            selected.forEach { decision ->
                repeat(4) { field -> weaningDraft.remove("$sheetId/${decision.review.index}/$field") }
            }
            weanedIds.addAll(ids)
            selectedWeaningSheet = sheetId
            _bannerNotice.value = "已核对 ${selected.size} 窝，建卡 ${ids.size} 只"
            finished(null)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { finished(e.localizedMessage ?: "记录已变化，请重新核对") }
    }

    fun importCards(preview: com.example.data.CardImport, finished: (String?) -> Unit) = viewModelScope.launch {
        try {
            val ids = repository.importWeaningCards(preview)
            preview.rows.forEach { row ->
                repeat(4) { field -> weaningDraft.remove(preview.sheetId + "/" + row.index + "/" + field) }
            }
            weanedIds.addAll(ids)
            selectedWeaningSheet = preview.sheetId
            _bannerNotice.value = "已建卡 " + ids.size + " 只，已同步至鉴定选样"
            finished(null)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { finished(e.localizedMessage ?: "记录已变化，请重新核对") }
    }

    fun saveWeaningSheet(rows: List<com.example.data.SheetRow>, finished: (String?) -> Unit) = viewModelScope.launch {
        try {
            selectedWeaningSheet = repository.saveWeaningSheet(rows)
            val savedKeys = rows.map { it.litterId }.toSet()
            plannedLitters.removeAll { com.example.data.normalizeLitterId(it) in savedKeys }
            if (plannedLitters.isEmpty()) { plannedMale.clear(); plannedFemale.clear() }
            finished(null)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { finished(e.localizedMessage ?: "保存失败，请核对已选窝") }
    }
    // Keep unconfirmed entries across sheet switches, keyed by the immutable sheet and row.
    val weaningDraft = androidx.compose.runtime.mutableStateMapOf<String, String>()
    var openWeaningBoard = false
    var lastBoardRoom = ""
    var lastBoardRack = ""
    var lastBoardMode = "grid"
    val plannedLitters = androidx.compose.runtime.mutableStateListOf<String>()
    val plannedMale = androidx.compose.runtime.mutableStateListOf<String>()
    val plannedFemale = androidx.compose.runtime.mutableStateListOf<String>()


    fun weanLitterDetailed(litter: Litter, pups: List<ColonyRepository.PupWeanSpec>, eventType: String = com.example.data.ActionType.WEAN_LITTER, sheetId: String? = null, onSuccess: () -> Unit = {}) = launchWrite {
        val log = repository.weanLitterDetailed(litter, pups, eventType, sheetId = sheetId)
        if (log != null) {
            onSuccess()
            weanedIds.addAll(log.targetMice)
            plannedLitters.remove(litter.id)
            if (plannedLitters.isEmpty()) { plannedMale.clear(); plannedFemale.clear() }
        }
        _bannerNotice.value = if (log != null) "已完成窝 ${litter.id} 建档（${pups.size} 只）"
            else "未建档：请核对当前剩余未编号数量、窝号及目标笼位"
    }

    fun registerGenotypeSampling(ids: List<String>, date: String, operator: String, notes: String = "") =
        viewModelScope.launch {
            val count = repository.registerGenotypeSampling(ids, date, operator, notes)
            _bannerNotice.value = "已登记 $count 只小鼠剪尾取样待测"
        }

    fun updateGenotypeTestResult(testId: String, genotype: String, rec: String) = viewModelScope.launch {
        repository.updateGenotypeTestResult(testId, genotype, rec)
        _bannerNotice.value = "已更新基因鉴定结果"
    }

    fun resolveGenotypeConflict(test: GenotypeTest, expectedGenotype: String = test.originalGenotype) = viewModelScope.launch {
        val saved = repository.resolveGenotypeConflictAcceptNew(test, expectedGenotype)
        _bannerNotice.value = if (saved) "已确认 ${test.mouseId} 复核基因型" else "未修改：复核记录或当前基因型已变化，请重新核对"
    }

    fun saveDefaultSettings(operator: String, zone: String) = viewModelScope.launch {
        val saved = repository.updateDefaultSettings(operator, zone)
        _bannerNotice.value = if (saved) "已保存默认操作人和分区" else "未保存：请填写操作人并选择现有分区"
    }

    fun applyGenotypeSheetImport(
        parsed: GenotypeSheetParseResult,
        geneMapping: Map<String, String>,
        markCullAsDead: Boolean
    ) = launchWrite {
        val res = repository.applyGenotypeSheetImport(parsed, geneMapping, markCullAsDead)
        val extra = buildString {
            if (res.ambiguousToeIds.isNotEmpty()) append("，重号跳过：${res.ambiguousToeIds.joinToString(",")}")
            if (res.unmatchedToeIds.isNotEmpty()) append("，未匹配：${res.unmatchedToeIds.joinToString(",")}")
        }
        _bannerNotice.value = "已批量导入基因鉴定：更新 ${res.updatedCount} 只（处死标记 ${res.cullCount} 只$extra）"
    }

    fun upsertPrimerLocus(locus: PrimerLocus) = viewModelScope.launch {
        repository.upsertPrimerLocus(locus)
        _bannerNotice.value = "已保存引物位点 ${locus.name}"
    }

    fun deletePrimerLocus(id: String) = viewModelScope.launch {
        repository.deletePrimerLocus(id)
    }

    // ===== Refactored Genotyping Workflow Actions =====

    fun saveGeneAndVersion(
        gene: Gene,
        versionDraft: GeneAssayVersion,
        createNewVersion: Boolean = true
    ) = viewModelScope.launch {
        val g = repository.genotyping ?: return@launch
        val (savedGene, savedVer) = g.saveGeneAndVersion(gene, versionDraft, createNewVersion)
        _bannerNotice.value = "已保存基因「${savedGene.shortName}」（${savedVer.versionLabel}）"
    }

    fun activateGeneVersion(geneId: String, versionId: String) = viewModelScope.launch {
        repository.genotyping?.activateGeneVersion(geneId, versionId)
        _bannerNotice.value = "已切换当前启用检测方案版本"
    }

    fun deleteGene(geneId: String) = launchWrite {
        repository.genotyping?.deleteGene(geneId)
        _bannerNotice.value = "已从基因库删除该基因项"
    }

    suspend fun allocateNextBatchCode(): String =
        repository.genotyping?.allocateNextBatchCode() ?: "PCR-${java.time.LocalDate.now().year}-001"

    suspend fun createGenotypingBatch(
        batchCodeInput: String,
        name: String,
        date: String,
        operator: String,
        notes: String,
        selectedMouseIds: List<String>,
        selectedGeneIds: List<String>,
        inferences: List<BreedingGenotypeInference>
    ): GenotypingBatch? {
        val g = repository.genotyping ?: return null
        val (batch, samples) = g.createBatchWithSamples(
            batchCodeInput = batchCodeInput,
            name = name,
            date = date,
            operator = operator,
            notes = notes,
            selectedMouseIds = selectedMouseIds,
            selectedGeneIds = selectedGeneIds,
            inferences = inferences,
            alreadyClipped = true
        )
        _activeGenotypingBatchId.value = batch.id
        _bannerNotice.value = "已创建批次 ${batch.batchCode}（纳入 ${samples.size} 只小鼠）"
        return batch
    }

    fun addSamplesToBatch(batchId: String, mouseIds: List<String>, geneIds: List<String>) = viewModelScope.launch {
        val added = repository.genotyping?.addSamplesToBatch(batchId, mouseIds, geneIds, alreadyClipped = true).orEmpty()
        _bannerNotice.value = if (added.isNotEmpty()) {
            "已追加 ${added.size} 只样本（编号 ${added.minOf { it.sampleNumber }}..${added.maxOf { it.sampleNumber }}）"
        } else {
            "所选小鼠已全部在当前批次中"
        }
    }

    fun removeSampleFromBatch(batchId: String, sampleId: String) = launchWrite {
        repository.genotyping?.removeSampleFromBatch(batchId, sampleId)
        _bannerNotice.value = "已移除样本（其余样本编号保持不变）"
    }

    fun updateBatchSelectedGenes(
        batchId: String,
        selectedGeneIds: List<String>,
        inferences: List<BreedingGenotypeInference>
    ) = viewModelScope.launch {
        repository.genotyping?.updateBatchSelectedGenes(batchId, selectedGeneIds, inferences)
        _bannerNotice.value = "已更新批次待测基因列表"
    }

    fun updateSampleClipStatus(sampleId: String, status: String, notes: String? = null) = viewModelScope.launch {
        repository.genotyping?.updateSampleClipStatus(sampleId, status, notes)
    }

    fun batchMarkSamplesClipped(sampleIds: List<String>, status: String) = launchWrite {
        repository.genotyping?.batchMarkSamplesClipped(sampleIds, status)
        _bannerNotice.value = "已批量更新 ${sampleIds.size} 只样本采样状态为「$status」"
    }

    suspend fun createPcrTask(
        batchId: String,
        name: String,
        geneId: String,
        sampleIds: List<String>,
        gelFormatWells: Int,
        operator: String,
        experimentDate: String,
        notes: String
    ): Result<PCRTask> {
        val g = repository.genotyping ?: return Result.failure(IllegalStateException("数据库未就绪"))
        return try {
            val task = g.createPcrTask(batchId, name, geneId, sampleIds, gelFormatWells, operator, experimentDate, notes)
            _activePcrTaskId.value = task.id
            _bannerNotice.value = "已创建 PCR 任务「${task.name}」（S=${task.calculation.sampleCount}，总反应 ${task.calculation.totalReactions}）"
            Result.success(task)
        } catch (e: Exception) {
            _bannerNotice.value = e.localizedMessage ?: "创建 PCR 任务失败"
            Result.failure(e)
        }
    }

    fun recalculateOrOverridePcrTask(
        taskId: String,
        sampleIds: List<String>? = null,
        gelFormatWells: Int? = null,
        overrides: Map<String, MixOverrideInput> = emptyMap(),
        newStatus: String? = null,
        notes: String? = null
    ) = viewModelScope.launch {
        repository.genotyping?.recalculateOrOverridePcrTask(taskId, sampleIds, gelFormatWells, overrides, newStatus, notes)
        _bannerNotice.value = "已更新 PCR 配液计算方案"
    }

    suspend fun addGelImage(
        taskId: String,
        imagePath: String,
        imageWidth: Int,
        imageHeight: Int,
        machinePreset: MachineGelPreset,
        lanesPerRow: Int,
        rowCount: Int,
        notes: String = ""
    ): PCRGelImage? {
        val gel = repository.genotyping?.addGelImage(taskId, imagePath, imageWidth, imageHeight, machinePreset, lanesPerRow, rowCount, notes)
        if (gel != null) {
            _bannerNotice.value = "已绑定胶图（${lanesPerRow} 孔 × $rowCount 排）"
        }
        return gel
    }

    fun updateGelViewerState(gel: PCRGelImage) = viewModelScope.launch {
        repository.genotyping?.updateGelViewerState(gel)
    }

    fun saveLaneMappings(gelId: String, mappings: List<PCRLaneMapping>) = launchWrite {
        repository.genotyping?.saveLaneMappings(gelId, mappings)
        _bannerNotice.value = "已保存泳道映射（${mappings.count { it.confirmed }} 孔已确认）"
    }

    fun deleteGelImage(gelId: String) = launchWrite {
        repository.genotyping?.deleteGelImage(gelId)
        _bannerNotice.value = "已移除该胶图记录"
    }

    fun saveInterpretations(
        taskId: String,
        entries: List<InterpretationEntryInput>,
        operator: String,
        onSaved: () -> Unit = {}
    ) = launchWrite {
        val saved = repository.genotyping?.saveInterpretations(taskId, entries, operator).orEmpty()
        if (saved.isNotEmpty()) onSaved()
        _bannerNotice.value = "已保存 ${saved.size} 条人工判读记录（暂未覆盖小鼠档案基因型，请在汇总确认后生效）"
    }

    suspend fun buildConfirmationPreviews(batchId: String): List<GenotypeConfirmation> =
        repository.genotyping?.buildConfirmationPreviews(batchId).orEmpty()

    suspend fun confirmBatchResults(
        batchId: String,
        targetMouseIds: Set<String>? = null,
        acceptConflicts: Boolean = false,
        operator: String = "实验员"
    ): BatchConfirmationResult? {
        return try {
            val res = repository.genotyping?.confirmBatchResults(batchId, targetMouseIds, acceptConflicts, operator)
            if (res != null && res.conflictWarnings.isEmpty()) {
                _bannerNotice.value = "已人工确认并更新 ${res.confirmedCount} 只小鼠基因型"
            }
            res
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _bannerNotice.value = "确认失败：${e.localizedMessage}"
            null
        }
    }

    suspend fun createCageChangeSheet(
        room: String,
        rackCode: String,
        dateStart: String,
        dateEnd: String,
        operator: String,
        reviewer: String,
        litterStart: String,
        prefillOperations: Boolean
    ): CageChangeSheet = repository.createCageChangeSheet(room, rackCode, dateStart, dateEnd, operator, reviewer, litterStart, prefillOperations)

    suspend fun saveCageChangeDraft(sheet: CageChangeSheet): CageChangeSheet = repository.saveCageChangeSheetDraft(sheet)

    suspend fun confirmCageChangeSheet(sheet: CageChangeSheet): Pair<CageChangeSheet, String> {
        val res = repository.confirmCageChangeSheet(sheet)
        _litterStartInfo.value = repository.getLitterStartInfo()
        return res
    }

    fun deleteCageChangeSheet(id: String) = launchWrite {
        repository.deleteCageChangeSheet(id)
        _bannerNotice.value = "已删除换笼周单记录"
    }

    suspend fun batchImportMice(rows: List<ImportRowLike>, autoPrefix: Boolean, overwrite: Boolean): BatchImportSummary {
        val summary = repository.batchImportMice(rows, autoPrefix, overwrite)
        _bannerNotice.value = "导入完成：新增 ${summary.importedCount}，更新 ${summary.updatedCount}，跳过 ${summary.skippedCount}"
        return summary
    }

    suspend fun registerTissueSampling(mouseIds: List<String>, site: String, experiment: String, date: String, operator: String, notes: String) {
        repository.registerTissueSampling(mouseIds, site, experiment, date, operator, notes)
        _bannerNotice.value = "已登记 ${mouseIds.size} 只小鼠实验取材"
    }

    suspend fun exportFullBackupZip(file: java.io.File) = repository.exportFullBackupZip(file)
    suspend fun previewFullBackupFile(file: java.io.File) = repository.previewFullBackupFile(file)
    suspend fun protectionSnapshotFile(name: String) = repository.protectionSnapshotFile(name)
    suspend fun restoreFullBackupFile(file: java.io.File): String {
        val msg = repository.restoreFullBackupFile(file)
        _activeGenotypingBatchId.value = null
        _activePcrTaskId.value = null
        _executionResult.value = null
        _litterStartInfo.value = repository.getLitterStartInfo()
        _bannerNotice.value = msg
        return msg
    }

    suspend fun exportFullBackupJson(): String = repository.exportFullBackupJson()

    suspend fun previewFullBackupJson(json: String) = repository.previewFullBackupJson(json)
    suspend fun listProtectionSnapshots() = repository.listProtectionSnapshots()
    suspend fun readProtectionSnapshot(name: String) = repository.readProtectionSnapshot(name)

    suspend fun restoreFullBackupJson(json: String): String {
        val msg = repository.restoreFullBackupJson(json)
        _activeGenotypingBatchId.value = null
        _activePcrTaskId.value = null
        _executionResult.value = null
        _litterStartInfo.value = repository.getLitterStartInfo()
        _bannerNotice.value = msg
        return msg
    }

    fun clearAllData(resetToSeed: Boolean) = viewModelScope.launch {
        try {
            repository.clearAllColonyData(resetToSeed)
            _activeGenotypingBatchId.value = null
            _activePcrTaskId.value = null
            _executionResult.value = null
            _litterStartInfo.value = repository.getLitterStartInfo()
            _bannerNotice.value = if (resetToSeed) "已恢复默认示例群体数据（旧数据已备份）" else "已清空全部业务档案（旧数据已备份）"
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _bannerNotice.value = "清空失败：${e.localizedMessage}"
        }
    }

    class Factory(private val repository: ColonyRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
