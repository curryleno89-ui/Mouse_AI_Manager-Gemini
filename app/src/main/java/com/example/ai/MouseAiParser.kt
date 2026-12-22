package com.example.ai

import android.util.Log
import com.example.data.ActionType
import com.example.data.Mouse
import com.example.data.Cage
import com.example.data.CageIdentity
import com.example.data.PendingConfirmation
import com.example.data.ProposedAction
import com.example.data.buildNumberedIds
import com.example.data.genderDisplay
import com.example.data.isInternalMouseId
import com.example.data.isMouseAlive
import com.example.data.normalizeInternalMouseId
import com.example.data.normalizeToeId
import com.example.data.nowIso
import com.example.data.toeMatches
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

private const val TAG = "MouseAiParser"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

internal const val SYSTEM_INSTRUCTION = """
你是一位极其严谨的实验室小鼠管理 AI 助理。
你的唯一职责是将用户的自然语言指令解析为结构化的操作 JSON。

系统采用【双编号体系】：
- 内部唯一 ID (mouseId): 格式为 M-YYYY-NNNNNN（如 M-2026-000001），由系统自动生成且不可更改。
- 剪趾编号 (toeId): 科研人员日常使用的普通编号（如 "653"、"0241"、"A01" 或留空 ""），允许不同小鼠重复、允许为空、允许修改。
绝不要把裸数字（如 653、542）擅自补全或伪造成 M-YYYY-0653！只有当用户明确写出 M-2026-000012 这类内部 ID 时才作为内部 ID；其余编号均原样保留为剪趾编号或引用标记。

核心原则：
1. 必须支持单次解析多条/多段批量录入指令：提取出文本中提及的所有独立操作指令，并在 actions 数组中包含全部解析出来的指令，切勿在解析出第一条后就停止！
2. 严格语法与解析规则（绝不猜测）：
   - 窝数量变更 (如 "L150变成3只", "L150还剩3只"): 解析为 update_litter，payloadJson: {"litterId":"150","count":3,"newCount":3,"notes":"更新幼鼠数量为3只"}。绝不可把窝号150当成数量！
   - 新窝出生登记 (如 "E2出生8只", "L125新出生8只小鼠"): 解析为 add_litter，payloadJson: {"litterId":"125","count":8,"newCount":8,"cageId":"E2"}。
   - 窝幼鼠编号建档 (如 "笼位 D1，窝号 L107，出生4只，剪尾编号534到537"): 解析为 number_litter，payloadJson: {"litterId":"107","startNumber":534,"endNumber":537,"customIds":["534","535","536","537"],"targetCage":"D1"}。
   - 单只/多只/范围建卡或加入 (如 "A7新增542-544号，546" 或 "A1新增两只653" 或 "A1新增2只未编号小鼠"): 必须压缩为唯一一个 batch_cage_entry，把所有属性放进同一个 payloadJson，使用 "toeIds" 保存剪趾编号列表（保留重复号，未编号用空字符串或仅传 count），不要传 M-YYYY- 伪造ID。未指定笼位默认 cageId="待分笼"。
   - 整笼转移/个体换笼: 解析为 transfer_cage，payloadJson: {"sourceCage":"D5","targetCage":"D4"} 或 {"mouseIds":["653"],"targetCage":"E3"}（如用户写了来源笼则加 sourceCage，如用户写了内部ID M-2026-000001 则直接写入 mouseIds）。
   - 窝幼鼠死亡/整笼死亡/个体死亡: 解析为 mark_death，payloadJson 为 {"litterId":"161","litterIds":["161"]} 或 {"cageId":"G6"} 或 {"mouseIds":["653"]}。注意 L161 是窝号不是笼位 L16！
   - 撤销死亡/恢复存活: 出现 撤销/取消/恢复/复活 且涉及死亡时用 unmark_death (小鼠) 或 unmark_litter_death (窝)。
   - 窝号重命名: 改名为/重命名为/变更编号为 -> rename_litter，payloadJson: {"litterId":"5659","newLitterId":"231"}。
   - 批量基因鉴定结果: batch_genotype，payloadJson: {"items":[{"mouseId":"0545","genotype":"ErbB4-flox F/F; Villin-Cre +/-","recommendation":"keep"}]}。
   - 单个基因鉴定结果: genotype_entry。
   - 修改小鼠属性 (性别/品系/出生日期/窝号/状态/剪趾编号，如 "568 569 判定为处死" -> status:"已处死"，"把653剪趾号改为700" -> newToeId:"700"): update_mouse。
   - 追加备注: update_mouse_notes。
   - 实验取材: tissue_sampling，payloadJson: {"mouseIds":["653"],"tissueSite":"结肠","experimentName":"用户明确提供的实验名称","samplingDate":"明确提供的日期","notes":"备注"}。必须明确部位；不推断死亡或基因型。剪尾/基因鉴定/复核取样用 regenotype_sample，绝不可混入实验取材。
   - 配繁控制: start_breeding / end_breeding，payloadJson: {"cageId":"E1"}。仅标记完整现有笼位，不移动小鼠，不猜测亲本；如需要个体换笼先澄清。
   - 跨区划归: batch_transfer_zone。
   - 离乳分笼: wean_litter。
   - 二次复核取样: regenotype_sample，payloadJson: {"mouseIds":["653"],"samplingDate":"2026-12-21"}（日期仅在明确提供时填写）。复核结果: regenotype_result，payloadJson: {"mouseId":"653","genotype":"用户明确给出的完整基因型","testId":"明确提供的待测记录ID"}（未知 testId 则省略，由系统核对唯一待测记录）。不得推测基因判读或自动覆盖冲突。
   - 删除笼位/小鼠: delete_cage / delete_mouse。
   - 模糊指令: 设置 needsClarification=true 并在 clarificationPrompt 说明缺失信息。

type 只能使用上述 23 个允许值之一，payloadJson 必须是合法的 JSON 对象字符串。
"""

class MouseAiParser {

    private val actionSchema = Schema.obj(
        properties = mapOf(
            "id" to Schema.string(description = "动作唯一标识"),
            "type" to Schema.enumeration(
                values = ActionType.ALL.toList(),
                description = "允许的操作类型之一"
            ),
            "summary" to Schema.string(description = "面向科研人员的中文操作摘要"),
            "payloadJson" to Schema.string(
                description = "合法 JSON 对象字符串，包含该动作所需的参数字段"
            ),
            "missingFields" to Schema.array(
                items = Schema.string(),
                description = "需要补充的字段列表"
            ),
            "needsClarification" to Schema.boolean(description = "是否信息不足需要人工确认"),
            "clarificationPrompt" to Schema.string(description = "需要补充的具体提示"),
            "warning" to Schema.string(description = "潜在风险提示")
        ),
        optionalProperties = listOf("missingFields", "needsClarification", "clarificationPrompt", "warning")
    )

    private val responseSchemaObj = Schema.obj(
        properties = mapOf(
            "parsedSummary" to Schema.string(description = "整体解析说明总结"),
            "actions" to Schema.array(
                items = actionSchema,
                description = "提取出的全部结构化操作列表"
            )
        )
    )

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = responseSchemaObj
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(SYSTEM_INSTRUCTION) }
        )

    private val primaryModel by lazy {
        createModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    suspend fun parseWithGemini(
        prompt: String,
        onStreamProgress: (String) -> Unit = {}
    ): Result<PendingConfirmation> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("指令内容不能为空"))
        }

        val currentYear = LocalDate.now().year
        val userContent = "当前年份为 $currentYear。请解析以下科研小鼠管理指令：\n$cleanPrompt"

        var usedModel = PRIMARY_MODEL_NAME
        val rawJson: String = try {
            try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    streamCollect(primaryModel, userContent, onStreamProgress)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL_NAME", e)
                usedModel = FALLBACK_MODEL_NAME
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamCollect(fallbackModel, userContent, onStreamProgress)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) {
                    throw e
                }
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL_NAME", e)
                usedModel = FALLBACK_MODEL_NAME
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamCollect(fallbackModel, userContent, onStreamProgress)
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini parsing timed out after fallback attempt", e)
            return Result.failure(Exception("AI 解析请求超时，请检查网络或切换规则引擎离线解析。", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini parsing failed", e)
            return Result.failure(e)
        }

        return decodeOnline(cleanPrompt, rawJson, usedModel)
    }

    internal fun decodeOnline(cleanPrompt: String, rawJson: String, usedModel: String): Result<PendingConfirmation> {
        if (rawJson.isBlank()) {
            return Result.failure(Exception("模型返回了空内容，请重试或改用规则引擎解析。"))
        }

        return try {
            val root = JSONObject(rawJson)
            val parsedSummary = root.optString("parsedSummary", "AI 解析完成")
            val arr = root.getJSONArray("actions")
            require(arr.length() in 1..100)
            val parsedActions = mutableListOf<ProposedAction>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val type = obj.getString("type")
                require(type in ActionType.ALL)
                val payloadJson = when {
                    obj.has("payloadJson") -> obj.optString("payloadJson", "{}")
                    obj.optJSONObject("payload") != null -> obj.getJSONObject("payload").toString()
                    else -> error("缺少参数")
                }
                val payload = JSONObject(payloadJson)
                require(payload.length() > 0 && payload.keys().asSequence().none { it.startsWith("_") || it == "ambiguousCandidates" })
                if (type == ActionType.BATCH_CAGE_ENTRY) {
                    require(payload.has("count") || listOf("mice", "toeIds", "mouseIds").any {
                        (payload.optJSONArray(it)?.length() ?: 0) > 0
                    })
                }
                val mfArr = obj.optJSONArray("missingFields")
                val missing = if (mfArr != null) (0 until mfArr.length()).map { mfArr.optString(it) }
                    else emptyList()
                val required = if (obj.optBoolean("needsClarification") && missing.isEmpty())
                    listOf("modelClarification") else missing
                parsedActions.add(
                    ProposedAction(
                        id = newActId(),
                        type = type,
                        summary = obj.optString("summary", "待确认操作"),
                        payloadJson = payloadJson,
                        missingFields = required,
                        needsClarification = required.isNotEmpty(),
                        clarificationPrompt = obj.optString("clarificationPrompt", ""),
                        warning = obj.optString("warning", "")
                    )
                )
            }
            val folded = foldEntryAttributeActions(parsedActions)
            val hasClarify = folded.any { it.needsClarification }
            Result.success(
                PendingConfirmation(
                    id = "CONF-${System.currentTimeMillis()}",
                    originalPrompt = cleanPrompt,
                    parsedSummary = parsedSummary,
                    actions = folded,
                    hasClarificationNeeded = hasClarify,
                    status = "pending",
                    createdAt = nowIso(),
                    parseSource = "ai",
                    modelUsed = usedModel
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception("AI 响应不完整或包含未知操作，请重新解析。"))
        }
    }

    private suspend fun streamCollect(
        model: GenerativeModel,
        prompt: String,
        onStreamProgress: (String) -> Unit
    ): String {
        val sb = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                sb.append(delta)
                onStreamProgress(sb.toString())
            }
        }
        return sb.toString()
    }

    // ===== Dual-ID Disambiguation & Candidate Resolution =====

    /**
     * Resolves mouse references inside a [PendingConfirmation] against actual colony [mice].
     *
     * Rules:
     * - Creation actions (`BATCH_CAGE_ENTRY`, `CREATE_MOUSE`, `NUMBER_LITTER`, `WEAN_LITTER`) allow duplicate or blank toeIds.
     * - Mutation/target actions resolve exact internal IDs immediately; bare toeIds are matched against `mice`:
     *   - 1 match -> resolves to exact internal `mouse.id`
     *   - >1 matches -> NEVER auto-selects; sets `needsClarification = true`, `hasClarificationNeeded = true`,
     *     populates `ambiguousCandidates` in payloadJson and descriptive `clarificationPrompt`.
     */
    fun resolveActionAmbiguities(conf: PendingConfirmation, mice: List<Mouse>): PendingConfirmation {
        val updatedActions = conf.actions.map { act -> resolveScopedRefs(act, mice) }
        return conf.copy(
            actions = updatedActions,
            hasClarificationNeeded = updatedActions.any { it.needsClarification }
        )
    }

    private fun findCandidatesForRef(
        ref: String,
        mice: List<Mouse>,
        cageHint: String?,
        preferAlive: Boolean
    ): List<Mouse> {
        val clean = ref.trim()
        if (clean.isEmpty()) return emptyList()
        val cleanCage = cageHint?.trim()?.removePrefix("@")?.takeIf { it.isNotEmpty() }
        fun matchesCage(mouse: Mouse): Boolean =
            cleanCage == null || mouse.cageId.equals(cleanCage, ignoreCase = true)

        // An explicitly referenced internal ID must resolve exactly. Never fall
        // back to the ID suffix as a toe number or ignore a conflicting cage.
        val byInternal = mice.find { it.id.equals(clean, ignoreCase = true) }
        if (byInternal != null) return if (matchesCage(byInternal)) listOf(byInternal) else emptyList()
        if (isInternalMouseId(clean)) return emptyList()

        val rawHits = mice.filter { toeMatches(it.toeId, clean) && matchesCage(it) }
        // Alive-first is a presentation order only; it must not discard a
        // same-number dead/sacrificed mouse and silently choose another animal.
        return if (preferAlive) rawHits.sortedByDescending { isMouseAlive(it.status) } else rawHits
    }

    private fun buildCandidateJson(m: Mouse, cages: Map<String, Cage>, zone: String): JSONObject = JSONObject().apply {
        put("mouseId", m.id)
        put("toeId", m.toeId)
        put("cageId", m.cageId)
        put("litterId", m.litterId)
        put("gender", m.gender)
        put("genotype", m.genotype)
        put("status", m.status)
        put("updatedAt", m.updatedAt)
        put(
            "displayLabel",
            (if (zone.isNotBlank() && m.zone == zone) "当前区 · " else "") +
                (cages[m.cageId]?.let(CageIdentity::qualified) ?: m.cageId) +
                " · " + m.toeId.ifBlank { "未编号" } + " · " + m.id + " · " + genderDisplay(m.gender) + " · " + m.status
        )
    }

    internal fun resolveScopedRefs(action: ProposedAction, mice: List<Mouse>, cages: Map<String, Cage> = emptyMap(), zone: String = ""): ProposedAction {
        if (action.type in setOf(
                ActionType.BATCH_CAGE_ENTRY,
                ActionType.CREATE_MOUSE,
                ActionType.NUMBER_LITTER,
                ActionType.WEAN_LITTER,
                ActionType.ADD_LITTER,
                ActionType.UPDATE_LITTER,
                ActionType.RENAME_LITTER,
                ActionType.UNMARK_LITTER_DEATH,
                ActionType.END_BREEDING,
                ActionType.DELETE_CAGE
            )
        ) {
            return action
        }

        val p = action.payloadObj()

        fun stringArray(key: String): List<String> {
            val arr = p.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }

        if (action.type == ActionType.BATCH_GENOTYPE) {
            val items = p.optJSONArray("items") ?: return action
            val ambGroups = JSONArray()
            val promptLines = mutableListOf<String>()
            val missingRefs = mutableListOf<String>()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i)
                if (item == null) {
                    missingRefs.add("第 ${i + 1} 条无效")
                    continue
                }
                val ref = item.optString("mouseId").ifBlank { item.optString("toeId") }.trim()
                if (ref.isEmpty()) {
                    missingRefs.add("第 ${i + 1} 条缺少编号")
                    continue
                }
                val hits = findCandidatesForRef(ref, mice, cageHint = null, preferAlive = true)
                when {
                    hits.size == 1 -> {
                        val m = hits.first()
                        item.put("mouseId", m.id)
                        item.put("toeId", m.toeId)
                    }
                    hits.size > 1 -> {
                        ambGroups.put(
                            JSONObject().apply {
                                put("queryRef", ref)
                                put("itemIndex", i)
                                put("candidates", JSONArray().apply { hits.forEach { put(buildCandidateJson(it, cages, zone)) } })
                            }
                        )
                        val candText = hits.joinToString("、") {
                            "${it.id}（笼:${it.cageId}, 窝:${it.litterId.ifBlank { "无" }}, ${genderDisplay(it.gender)}）"
                        }
                        promptLines.add("剪趾号「$ref」匹配到 ${hits.size} 只小鼠：$candText")
                    }
                    else -> missingRefs.add(ref)
                }
            }
            return if (ambGroups.length() > 0 || missingRefs.isNotEmpty()) {
                if (ambGroups.length() > 0) p.put("ambiguousCandidates", ambGroups) else p.remove("ambiguousCandidates")
                val basePrompt = action.clarificationPrompt.takeIf { it.isNotBlank() && !it.startsWith("检测到重号") }
                val combinedPrompt = listOfNotNull(
                    if (promptLines.isNotEmpty()) "检测到重号剪趾编号，无法自动确定个体，请指定具体小鼠：\n${promptLines.joinToString("\n")}" else null,
                    if (missingRefs.isNotEmpty()) "未找到对应小鼠：${missingRefs.joinToString("、")}，请重新核对编号" else null,
                    basePrompt
                ).joinToString("\n")
                action.copy(
                    payloadJson = p.toString(),
                    needsClarification = true,
                    missingFields = (action.missingFields +
                        (if (ambGroups.length() > 0) listOf("ambiguousMouseId") else emptyList()) +
                        (if (missingRefs.isNotEmpty()) listOf("unresolvedMouseId") else emptyList())).distinct(),
                    clarificationPrompt = combinedPrompt
                )
            } else {
                p.remove("ambiguousCandidates")
                action.copy(payloadJson = p.toString())
            }
        }

        // Standard mouse-ref actions
        val arrayRefs = stringArray("mouseIds").ifEmpty { stringArray("toeIds") }
        val singleRef = p.optString("mouseId").ifBlank { p.optString("toeId") }.trim()
        val isSingleOnly = arrayRefs.isEmpty() && singleRef.isNotEmpty()
        val refs = if (arrayRefs.isNotEmpty()) arrayRefs else listOfNotNull(singleRef.takeIf { it.isNotEmpty() })

        // For UPDATE_MOUSE, notice `toeId` in payload might be the NEW toeId when `mouseIds` is present!
        if (refs.isEmpty() || (action.type == ActionType.UPDATE_MOUSE && arrayRefs.isEmpty() && p.optString("mouseId").isBlank())) {
            return action
        }

        val cageHint = when (action.type) {
            ActionType.TRANSFER_CAGE -> p.optString("sourceCage").ifBlank { null }
            ActionType.MARK_DEATH -> p.optString("cageId").ifBlank { null }
            else -> null
        }
        val preferAlive = action.type !in setOf(ActionType.UNMARK_DEATH, ActionType.DELETE_MOUSE)

        val resolvedRefs = mutableListOf<String>()
        val ambGroups = JSONArray()
        val promptLines = mutableListOf<String>()
        val missingRefs = mutableListOf<String>()

        for (ref in refs) {
            val hits = findCandidatesForRef(ref, mice, cageHint = cageHint, preferAlive = preferAlive)
            when {
                hits.size == 1 -> {
                    val m = hits.first()
                    if (m.id !in resolvedRefs) resolvedRefs.add(m.id)
                }
                hits.size > 1 -> {
                    if (ref !in resolvedRefs) resolvedRefs.add(ref)
                    ambGroups.put(
                        JSONObject().apply {
                            put("queryRef", ref)
                            put("candidates", JSONArray().apply { hits.forEach { put(buildCandidateJson(it, cages, zone)) } })
                        }
                    )
                    val candText = hits.joinToString("、") {
                        "${it.id}（笼:${it.cageId}, 窝:${it.litterId.ifBlank { "无" }}, ${genderDisplay(it.gender)}）"
                    }
                    promptLines.add("剪趾号「$ref」匹配到 ${hits.size} 只小鼠：$candText")
                }
                else -> {
                    if (ref !in resolvedRefs) resolvedRefs.add(ref)
                    missingRefs.add(ref)
                }
            }
        }

        if (isSingleOnly) {
            p.put("mouseId", resolvedRefs.firstOrNull() ?: singleRef)
        } else {
            p.put("mouseIds", JSONArray(resolvedRefs))
        }

        return if (ambGroups.length() > 0 || missingRefs.isNotEmpty()) {
            if (ambGroups.length() > 0) p.put("ambiguousCandidates", ambGroups) else p.remove("ambiguousCandidates")
            val basePrompt = action.clarificationPrompt.takeIf { it.isNotBlank() && !it.startsWith("检测到重号") }
            val combinedPrompt = listOfNotNull(
                if (promptLines.isNotEmpty()) "检测到重号剪趾编号，无法自动确定个体，请指定具体小鼠：\n${promptLines.joinToString("\n")}" else null,
                if (missingRefs.isNotEmpty()) "未找到对应小鼠或指定笼位不匹配：${missingRefs.joinToString("、")}，请重新核对" else null,
                basePrompt
            ).joinToString("\n")
            action.copy(
                payloadJson = p.toString(),
                needsClarification = true,
                missingFields = (action.missingFields +
                    (if (ambGroups.length() > 0) listOf("ambiguousMouseId") else emptyList()) +
                    (if (missingRefs.isNotEmpty()) listOf("unresolvedMouseId") else emptyList())).distinct(),
                clarificationPrompt = combinedPrompt
            )
        } else {
            p.remove("ambiguousCandidates")
            action.copy(payloadJson = p.toString())
        }
    }

    /**
     * Resolves one ambiguous reference inside [actionId] to a user-selected internal [chosenMouseId].
     */
    fun resolvePendingActionCandidate(
        conf: PendingConfirmation,
        actionId: String,
        queryRef: String,
        chosenMouseId: String,
        mice: List<Mouse>
    ): PendingConfirmation {
        val chosen = mice.find { it.id.equals(chosenMouseId, ignoreCase = true) } ?: return conf
        val action = conf.actions.firstOrNull { it.id == actionId } ?: return conf
        val groups = action.payloadObj().optJSONArray("ambiguousCandidates") ?: return conf
        val allowed = (0 until groups.length()).any { i ->
            val group = groups.optJSONObject(i)
            if (group == null || !group.optString("queryRef").equals(queryRef, ignoreCase = true)) false
            else {
                val candidates = group.optJSONArray("candidates") ?: JSONArray()
                (0 until candidates.length()).any { index ->
                    val row = candidates.optJSONObject(index)
                    row != null && row.optString("mouseId").equals(chosen.id, true) &&
                        row.optString("toeId") == chosen.toeId && row.optString("cageId") == chosen.cageId &&
                        row.optString("status") == chosen.status && row.optString("updatedAt") == chosen.updatedAt
                }
            }
        }
        if (!allowed) return conf
        val canonicalId = chosen.id
        val nextActions = conf.actions.map { act ->
            if (act.id != actionId) return@map act
            val p = act.payloadObj()

            if (act.type == ActionType.BATCH_GENOTYPE) {
                val items = p.optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val ref = item.optString("mouseId").ifBlank { item.optString("toeId") }
                    if (ref.equals(queryRef, ignoreCase = true) || toeMatches(ref, queryRef)) {
                        item.put("mouseId", canonicalId)
                        item.put("toeId", chosen.toeId)
                    }
                }
            } else {
                val arr = p.optJSONArray("mouseIds")
                if (arr != null) {
                    val updated = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i)
                        val mapped = if (v.equals(queryRef, ignoreCase = true) || toeMatches(v, queryRef)) canonicalId else v
                        if (mapped.isNotBlank() && mapped !in updated) updated.add(mapped)
                    }
                    p.put("mouseIds", JSONArray(updated))
                }
                if (p.optString("mouseId").equals(queryRef, ignoreCase = true)) {
                    p.put("mouseId", canonicalId)
                }
            }

            // Remove resolved queryRef from ambiguousCandidates
            val oldGroups = p.optJSONArray("ambiguousCandidates")
            val remainingGroups = JSONArray()
            if (oldGroups != null) {
                for (i in 0 until oldGroups.length()) {
                    val grp = oldGroups.optJSONObject(i) ?: continue
                    if (!grp.optString("queryRef").equals(queryRef, ignoreCase = true)) {
                        remainingGroups.put(grp)
                    }
                }
            }
            if (remainingGroups.length() > 0) {
                p.put("ambiguousCandidates", remainingGroups)
            } else {
                p.remove("ambiguousCandidates")
            }

            val nextMissing = if (remainingGroups.length() == 0) {
                act.missingFields.filter { it != "ambiguousMouseId" }
            } else {
                act.missingFields
            }
            val stillNeedsClarification = remainingGroups.length() > 0 || nextMissing.isNotEmpty()
            val nextPrompt = if (remainingGroups.length() == 0) {
                if (nextMissing.isEmpty()) "" else act.clarificationPrompt.lineSequence()
                    .filterNot { it.startsWith("检测到重号") || it.startsWith("剪趾号「") }
                    .joinToString("\n")
                    .trim()
            } else {
                val lines = mutableListOf<String>()
                for (i in 0 until remainingGroups.length()) {
                    val grp = remainingGroups.optJSONObject(i) ?: continue
                    val qr = grp.optString("queryRef")
                    val cands = grp.optJSONArray("candidates") ?: JSONArray()
                    val names = (0 until cands.length()).mapNotNull { cands.optJSONObject(it)?.optString("displayLabel") }
                    lines.add("剪趾号「$qr」匹配到 ${cands.length()} 只小鼠：${names.joinToString("、")}")
                }
                "检测到重号剪趾编号，无法自动确定个体，请指定具体小鼠：\n${lines.joinToString("\n")}"
            }

            val labelNote = "${chosen.toeId.ifBlank { "未编号" }}(${chosen.id})"
            val nextSummary = if (act.summary.contains("-> $canonicalId")) {
                act.summary
            } else {
                "${act.summary}（已指定：$labelNote）"
            }

            act.copy(
                summary = nextSummary,
                payloadJson = p.toString(),
                missingFields = nextMissing,
                needsClarification = stillNeedsClarification,
                clarificationPrompt = nextPrompt
            )
        }
        return conf.copy(
            actions = nextActions,
            hasClarificationNeeded = nextActions.any { it.needsClarification }
        )
    }

    // ===== Deterministic Post-Processing & Offline Rule Parser =====

    fun parseWithRuleEngine(prompt: String, reason: String = "本地规则引擎离线解析"): PendingConfirmation {
        val parsed = fallbackRuleBasedParser(prompt)
        return PendingConfirmation(
            id = "CONF-${System.currentTimeMillis()}",
            originalPrompt = prompt.trim(),
            parsedSummary = parsed.first,
            actions = parsed.second,
            hasClarificationNeeded = parsed.second.any { it.needsClarification },
            status = "pending",
            createdAt = nowIso(),
            parseSource = "rule",
            modelUsed = "local-rule-engine",
            fallbackReason = reason
        )
    }

    private fun foldEntryAttributeActions(actions: List<ProposedAction>): List<ProposedAction> {
        val out = mutableListOf<ProposedAction>()
        val entryIndex = mutableMapOf<String, Int>()

        fun refsOf(obj: JSONObject): List<String> {
            val toeArr = obj.optJSONArray("toeIds")
            if (toeArr != null && toeArr.length() > 0) {
                return (0 until toeArr.length()).map { toeArr.optString(it) }.filter { it.isNotBlank() }
            }
            val mouseArr = obj.optJSONArray("mouseIds")
            if (mouseArr != null && mouseArr.length() > 0) {
                return (0 until mouseArr.length()).map { mouseArr.optString(it) }.filter { it.isNotBlank() }
            }
            return emptyList()
        }

        fun coveredAll(entry: ProposedAction, ids: List<String>): Boolean {
            val own = refsOf(entry.payloadObj()).map { it.uppercase() }.toSet()
            return ids.isNotEmpty() && ids.all { it.uppercase() in own }
        }

        for (act in actions) {
            if (act.type == ActionType.BATCH_CAGE_ENTRY) {
                val own = refsOf(act.payloadObj())
                out.add(act)
                val idx = out.lastIndex
                own.forEach { entryIndex[it.uppercase()] = idx }
                continue
            }

            if (act.type == ActionType.UPDATE_MOUSE) {
                val p = act.payloadObj()
                val ids = refsOf(p)
                val idx = ids.firstOrNull()?.let { entryIndex[it.uppercase()] }
                val entry = idx?.let { out.getOrNull(it) }
                if (entry != null && coveredAll(entry, ids)) {
                    val ep = entry.payloadObj()
                    var conflict = false
                    listOf("gender", "strain", "birthDate", "litterId", "status").forEach { field ->
                        val v = p.optString(field, "").trim()
                        if (v.isNotEmpty()) {
                            val cur = ep.optString(field, "").trim()
                            if (cur.isNotEmpty() && cur != v) conflict = true
                            else ep.put(field, v)
                        }
                    }
                    if (!conflict) {
                        out[idx] = entry.copy(payloadJson = ep.toString())
                        continue
                    }
                }
            }

            if (act.type == ActionType.BATCH_GENOTYPE) {
                val items = act.payloadObj().optJSONArray("items")
                if (items != null && items.length() > 0) {
                    val ids = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("mouseId") }
                    val genos = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("genotype")?.trim() }
                    val idx = ids.firstOrNull()?.let { entryIndex[it.uppercase()] }
                    val entry = idx?.let { out.getOrNull(it) }
                    if (entry != null && genos.distinct().size == 1 && coveredAll(entry, ids)) {
                        val ep = entry.payloadObj()
                        val gt = genos.first()
                        val cur = ep.optString("genotype", "").trim()
                        if (cur.isEmpty() || cur == gt) {
                            ep.put("genotype", gt)
                            out[idx] = entry.copy(payloadJson = ep.toString())
                            continue
                        }
                    }
                }
            }

            out.add(act)
        }
        return out
    }

    private fun parseNumberValue(str: String?): Int? {
        val clean = str?.trim() ?: return null
        clean.toIntOrNull()?.let { return it }
        val map = mapOf(
            "零" to 0, "一" to 1, "二" to 2, "两" to 2, "俩" to 2,
            "三" to 3, "四" to 4, "五" to 5, "六" to 6, "七" to 7,
            "八" to 8, "九" to 9, "十" to 10
        )
        map[clean]?.let { return it }
        if (clean.startsWith("十") && clean.length == 2) {
            return map[clean.substring(1)]?.let { 10 + it }
        }
        return null
    }

    private fun extractCageId(seg: String, excludedTokens: List<String> = emptyList()): String? {
        fun isExcluded(id: String): Boolean {
            val up = id.uppercase()
            val digits = up.replace(Regex("""\D"""), "")
            return excludedTokens.any { e ->
                val eu = e.uppercase()
                eu == up || (digits.isNotEmpty() && eu.replace(Regex("""\D"""), "") == digits)
            }
        }
        val leading = Regex("""^([12]?[A-Za-z]'?\d{1,3})(?=笼|新增|建档|录入|加入|补入|登记)""").find(seg)
        if (leading != null && !isExcluded(leading.groupValues[1])) return leading.groupValues[1].uppercase()
        val explicit = Regex("""(?:笼位在|笼位同样在|笼位|移入|放入|调到|换到|转到|转至|到|在|于|出生在|生于)\s*([12]?[A-Za-z]'?\d{1,3})\b""", RegexOption.IGNORE_CASE).find(seg)
        if (explicit != null && !isExcluded(explicit.groupValues[1])) {
            return explicit.groupValues[1].uppercase()
        }
        val prefixVerb = Regex("""\b([12]?[A-Za-z]'?\d{1,3})\s*(?:笼)?\s*(?:新生|出生|新出生|新产|产下|产|生了|生|有|包含|住着|放|放入|进|入|补入|窝|：|:|\s)""", RegexOption.IGNORE_CASE).find(seg)
        if (prefixVerb != null && !isExcluded(prefixVerb.groupValues[1])) {
            return prefixVerb.groupValues[1].uppercase()
        }
        val startMatch = Regex("""^([12]?[A-Za-z]'?\d{1,3})\b""", RegexOption.IGNORE_CASE).find(seg)
        if (startMatch != null && !isExcluded(startMatch.groupValues[1])) {
            return startMatch.groupValues[1].uppercase()
        }
        val allTokens = Regex("""\b([12]?[A-Za-z]'?\d{1,3})\b""", RegexOption.IGNORE_CASE).findAll(seg)
        for (tok in allTokens) {
            val upper = tok.groupValues[1].uppercase()
            if (!isExcluded(upper) && !upper.startsWith("M-")) {
                if (upper.startsWith("L") && !Regex("""笼位|笼""").containsMatchIn(seg)) continue
                return upper
            }
        }
        return null
    }

    /**
     * Parses explicit internal IDs (M-YYYY-NNNNNN) or business toeIds / numeric ranges
     * WITHOUT converting bare numbers into M-YYYY- internal IDs.
     */
    private fun parseToeOrIdRefs(rawNumsStr: String, preserveDuplicates: Boolean = false): List<String> {
        val normalized = rawNumsStr.replace(Regex("""(\d{1,4})\s*([-~—–−－到至])\s*(\d{1,4})"""), "$1$2$3")
        val validIds = mutableListOf<String>()
        fun push(id: String) {
            if (id.isBlank()) return
            if (preserveDuplicates || id !in validIds) validIds.add(id)
        }
        val rest = StringBuilder()
        normalized.split(Regex("""[,，\s、+和与及;；]+""")).forEach { chunk ->
            val explicit = Regex("""M-?\d{4}-?\d{1,6}""", RegexOption.IGNORE_CASE).find(chunk)
            if (explicit != null && !Regex("""^\d""").containsMatchIn(chunk)) {
                push(normalizeInternalMouseId(explicit.value))
            } else {
                rest.append(chunk).append(' ')
            }
        }
        val parts = rest.toString().split(Regex("""[,，\s、+和与及;；]+""")).filter { it.isNotBlank() }
        for (part in parts) {
            val cleaned = part.replace(Regex("""(?:小鼠|只鼠|只|鼠|号|剪趾编号|剪趾号|剪尾编号|编号)"""), "").trim()
            if (cleaned.isEmpty()) continue
            val range = Regex("""^(\d{1,4})\s*[-~—–−－到至]\s*(\d{1,4})$""").matchEntire(cleaned)
            if (range != null) {
                val rawA = range.groupValues[1]
                val rawB = range.groupValues[2]
                val a = rawA.toIntOrNull()
                val b = rawB.toIntOrNull()
                if (a != null && b != null) {
                    val padWidth = if (rawA.startsWith("0") || rawB.startsWith("0")) max(rawA.length, rawB.length) else 0
                    for (i in min(a, b)..max(a, b)) {
                        val s = if (padWidth > 0) i.toString().padStart(padWidth, '0') else i.toString()
                        push(normalizeToeId(s))
                    }
                }
                continue
            }
            if (Regex("""^\d{1,4}$""").matches(cleaned)) {
                val n = cleaned.toIntOrNull()
                if (n != null && n >= 0) push(normalizeToeId(cleaned))
            }
        }
        return validIds
    }

    private fun parseBirthDate(dateStr: String?): String? {
        if (dateStr.isNullOrBlank()) return null
        return com.example.data.normalizeDateInput(dateStr) ?: dateStr.trim()
    }

    private fun newActId() = "act-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(4)}"

    private fun fallbackRuleBasedParser(prompt: String): Pair<String, List<ProposedAction>> {
        val rawText = prompt.trim()
        if (rawText.isEmpty()) return "未接收到有效指令" to emptyList()

        val normalizedText = rawText
            .replace(Regex("""(?:第[一二三四五六七八九十0-9]+[行条项篇位组段次批][：:]|(?:^|(?<=[\s；;。，,]))[1-9]\d?[.、](?!\d)\s*|【\d+】)""", RegexOption.IGNORE_CASE), "\n")
            .replace("；", "\n")
            .replace(";", "\n")

        val lineSegments = normalizedText.split(Regex("""\n+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val actionVerbRe = Regex("""(?:录入|建卡|建档|新增|新建|加入|补入|放入|登记|换笼|换到|移到|转到|放到|调到|移至|调至|转移|调换|死亡|处死|淘汰|出生(?!日期|时间|年月日)|生了|产[下仔]|更新|修改|改为|改成|变成|调整|数量|改名为|重命名|撤销|取消|恢复|复活|解除|撤回|离乳|分笼|盘点|生成|删除|取材|取样|采样|剪尾)""")

        val mergedSegments = mutableListOf<String>()
        for (seg in lineSegments) {
            val prev = mergedSegments.lastOrNull()
            if (prev != null && !actionVerbRe.containsMatchIn(seg)) {
                mergedSegments[mergedSegments.lastIndex] = "$prev；$seg"
            } else {
                mergedSegments.add(seg)
            }
        }
        val toProcess = if (mergedSegments.isNotEmpty()) mergedSegments else listOf(rawText)

        val actions = mutableListOf<ProposedAction>()
        for (seg in toProcess) {
            actions.addAll(parseSingleSegment(seg))
        }
        if (actions.isEmpty()) {
            actions.addAll(parseSingleSegment(rawText))
        }

        if (actions.count { it.type == ActionType.BATCH_GENOTYPE } > 1) {
            val merged = mergeGenotypeActions(actions)
            actions.clear()
            actions.addAll(merged)
        }

        if (actions.isEmpty()) {
            val numOnly = Regex("""^\d{1,5}$""").matchEntire(rawText)
            val hintRef = if (numOnly != null) normalizeToeId(rawText) else rawText.take(20)
            actions.add(
                ProposedAction(
                    id = newActId(),
                    type = ActionType.CREATE_MOUSE,
                    summary = "模糊指令待补充: \"${rawText.take(40)}\"",
                    payloadJson = "{}",
                    missingFields = listOf("actionType", "cageId"),
                    needsClarification = true,
                    clarificationPrompt = "指令信息不明确，请确认具体操作意图：\n1. 是否创建/更新剪趾号 $hintRef？\n2. 所属笼位或窝号是什么？\n3. 是否执行转笼、离乳或死亡记录？"
                )
            )
            return "接收到模糊指令，需补充具体参数" to actions
        }

        return "规则引擎解析到 ${actions.size} 项操作指令" to actions
    }

    private fun mergeGenotypeActions(actions: List<ProposedAction>): List<ProposedAction> {
        val genos = actions.filter { it.type == ActionType.BATCH_GENOTYPE }
        val others = actions.filter { it.type != ActionType.BATCH_GENOTYPE }
        val merged = linkedMapOf<String, String>()
        val conflicts = mutableListOf<String>()
        genos.forEach { act ->
            val arr = act.payloadObj().optJSONArray("items") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("mouseId").ifBlank { item.optString("toeId") }
                val gt = item.optString("genotype")
                val prev = merged[id]
                if (prev != null && prev != gt) {
                    conflicts.add("$id（$prev ↔ $gt）")
                } else {
                    merged[id] = gt
                }
            }
        }
        val itemsArr = JSONArray().apply {
            merged.forEach { (id, gt) ->
                put(JSONObject().apply { put("mouseId", id); put("genotype", gt) })
            }
        }
        val payload = JSONObject().apply { put("items", itemsArr) }.toString()
        val combined = if (conflicts.isNotEmpty()) {
            ProposedAction(
                id = newActId(),
                type = ActionType.BATCH_GENOTYPE,
                summary = "基因型冲突：${conflicts.size} 处编号被分到多个基因型组",
                payloadJson = payload,
                needsClarification = true,
                missingFields = listOf("conflictingGenotype"),
                clarificationPrompt = "以下编号存在冲突，请确认后再提交：\n${conflicts.joinToString("\n")}"
            )
        } else {
            ProposedAction(
                id = newActId(),
                type = ActionType.BATCH_GENOTYPE,
                summary = "批量登记 ${merged.size} 只小鼠基因鉴定结果",
                payloadJson = payload
            )
        }
        return listOf(combined) + others
    }

    private fun parseSingleSegment(p: String): List<ProposedAction> {
        val seg = p.replace(Regex("""^第[一二三四五六七八九十0-9]+[行条项篇位组段次批][：:]\s*""", RegexOption.IGNORE_CASE), "").trim()
        if (seg.isEmpty()) return emptyList()

        // Keep explicit source and toe together. Never interpret the rack number as a toe.
        val scopedStatus = Regex("""(?:在)?([12]?[A-Za-z]'?\d{1,3})笼的?\s*(?:剪趾号|编号|小鼠)?(\d{1,4})号?(?:小鼠)?\s*(?:已|登记)?死亡[。！]?""").matchEntire(seg)
        if (scopedStatus != null) {
            val (from, toe) = scopedStatus.destructured
            return listOf(ProposedAction(id = newActId(), type = ActionType.MARK_DEATH,
                summary = "登记 $from 笼 $toe 号已死亡",
                payloadJson = JSONObject().put("cageId", from.uppercase())
                    .put("mouseIds", JSONArray(listOf(toe))).toString()))
        }
        val scopedMove = Regex("""(?:请)?(?:把|将)?(?:从|由)?\s*([12]?[A-Za-z][\'’]?\d{1,3})(?:\s+|\s*笼的?|的)\s*(?:剪趾号|编号|小鼠)?\s*(\d{1,4})号?\s*(?:小鼠)?\s*(?:调|移|转|换|转移|移动|调笼)(?:到|至|入)\s*([12]?[A-Za-z][\'’]?\d{1,3})笼?[。！]?""").matchEntire(seg)
        if (scopedMove != null) {
            val (from, toe, to) = scopedMove.destructured
            return listOf(ProposedAction(id = newActId(), type = ActionType.TRANSFER_CAGE,
                summary = "将 $from 笼 $toe 号移至 $to",
                payloadJson = JSONObject().put("sourceCage", from.uppercase()).put("targetCage", to.uppercase())
                    .put("mouseIds", JSONArray(listOf(toe))).toString()))
        }
        val breeding = Regex("""^([A-Za-z][A-Za-z0-9'-]*\d[A-Za-z']*)\s*笼?\s*(开始|结束|停止)\s*配繁$""", RegexOption.IGNORE_CASE).matchEntire(seg)
        if (breeding != null) {
            val cage = breeding.groupValues[1].uppercase()
            val start = breeding.groupValues[2] == "开始"
            return listOf(ProposedAction(id = newActId(),
                type = if (start) ActionType.START_BREEDING else ActionType.END_BREEDING,
                summary = "${breeding.groupValues[2]}笼 $cage 配繁（不调笼）",
                payloadJson = JSONObject().put("cageId", cage).toString()))
        }

        // 1. Rename litter
        if (Regex("""(?:改名|重命名|更名|改编号|编号改|变更编号|窝号改|换号)""").containsMatchIn(seg)) {
            val m = Regex("""(?:litter\s*-?\s*|l\s*)?(\d{1,5})\s*窝?[^0-9]{0,12}?(?:改名为|重命名为|更名为|编号改为|改编号为|变更编号为|改名|重命名|更名|改编号|编号改|变更编号|窝号改|换号)\s*(?:为|成|到)?\s*(?:litter\s*-?\s*|l\s*)?(\d{1,5})""", RegexOption.IGNORE_CASE).find(seg)
            if (m != null) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.RENAME_LITTER,
                        summary = "把窝号 ${m.groupValues[1]} 重命名为 ${m.groupValues[2]}",
                        payloadJson = JSONObject().apply {
                            put("litterId", m.groupValues[1])
                            put("newLitterId", m.groupValues[2])
                        }.toString()
                    )
                )
            }
        }

        // 1b. Update toeId specifically (e.g. "把653剪趾号改为700" / "将M-2026-000001编号改为700")
        val toeEdit = Regex("""(?:将|把)?\s*(M-\d{4}-\d{1,6}|\d{1,5})\s*(?:号)?\s*(?:小鼠)?\s*(?:的)?\s*(?:剪趾编号|剪趾号|剪尾编号|编号)\s*(?:改为|改成|更新为|设为|变更为)\s*([A-Za-z0-9\-_]{1,20}|空|无)""", RegexOption.IGNORE_CASE).find(seg)
        if (toeEdit != null) {
            val targetRef = toeEdit.groupValues[1].trim()
            val rawNewToe = toeEdit.groupValues[2].trim()
            val nextToe = if (rawNewToe in setOf("空", "无")) "" else normalizeToeId(rawNewToe)
            return listOf(
                ProposedAction(
                    id = newActId(),
                    type = ActionType.UPDATE_MOUSE,
                    summary = "将小鼠 $targetRef 剪趾编号修改为「${nextToe.ifBlank { "空" }}」",
                    payloadJson = JSONObject().apply {
                        put("mouseIds", JSONArray(listOf(targetRef)))
                        put("newToeId", nextToe)
                    }.toString()
                )
            )
        }

        // 2. Whole cage transfer
        val cageSuffixTransfer = Regex("""([12]?[A-Za-z]'?\d{1,3})\s*笼\s*(?:的)?\s*(?:全部|所有|整笼)?\s*(?:小鼠|动物|老鼠)?\s*(?:换到|转到|移到|放到|调到|转移到|换至|转至|移至|调至)\s*(?:笼位|编号)?\s*([12]?[A-Za-z]?'?\d{1,3})\s*笼?""", RegexOption.IGNORE_CASE).find(seg)
        if (cageSuffixTransfer != null) {
            val src = cageSuffixTransfer.groupValues[1].uppercase()
            val dst = cageSuffixTransfer.groupValues[2].uppercase()
            return listOf(
                ProposedAction(
                    id = newActId(),
                    type = ActionType.TRANSFER_CAGE,
                    summary = "将笼位 $src 全部小鼠（含未编号幼鼠）整笼转移至笼位 $dst",
                    payloadJson = JSONObject().apply {
                        put("sourceCage", src)
                        put("targetCage", dst)
                    }.toString()
                )
            )
        }
        val allTransfer = Regex("""([12]?[A-Za-z]'?\d{1,3})\s*(?:的)?\s*(?:全部|所有|整笼)\s*(?:换到|转到|移到|放到|调到|转移到|换至)\s*([12]?[A-Za-z]'?\d{1,3})""", RegexOption.IGNORE_CASE).find(seg)
        if (allTransfer != null) {
            val src = allTransfer.groupValues[1].uppercase()
            val dst = allTransfer.groupValues[2].uppercase()
            return listOf(
                ProposedAction(
                    id = newActId(),
                    type = ActionType.TRANSFER_CAGE,
                    summary = "将笼位 $src 的全部小鼠整笼转移至笼位 $dst",
                    payloadJson = JSONObject().apply {
                        put("sourceCage", src)
                        put("targetCage", dst)
                    }.toString()
                )
            )
        }

        // 3. Number litter range
        val litterExtract = Regex("""(?:litter-?|l)\s*(\d{1,4})""", RegexOption.IGNORE_CASE).find(seg)
            ?: Regex("""(\d{1,4})\s*窝""", RegexOption.IGNORE_CASE).find(seg)
        val countInSeg = Regex("""(?:出生|共|产|有|幼鼠)?\s*(\d+)\s*只""").find(seg)?.groupValues?.get(1)?.toIntOrNull()
        val rangeExtract =
            Regex("""(?:编号|剪尾编号|剪趾编号|编号从|起始编号|范围是|号是|分配在)\s*(\d{1,4})\s*(?:号)?\s*[-~—－到至]\s*(\d{1,4})\s*(?:号|结束)?""", RegexOption.IGNORE_CASE).find(seg)
                ?: Regex("""(\d{1,4})\s*(?:号)?\s*[-~—－到至]\s*(\d{1,4})\s*(?:号)?""", RegexOption.IGNORE_CASE).find(seg)
                ?: Regex("""(?:起始编号|编号从|剪尾编号|剪趾编号|编号为|编号是|编号)\s*(\d{1,4})""", RegexOption.IGNORE_CASE).find(seg)
        val dateMatch = Regex("""\b(\d{4}-\d{1,2}-\d{1,2}|\d{4}|\d{1,2}[-/.]\d{1,2}|\d{1,2}月\d{1,2}日?)\b""").find(seg)

        if (litterExtract != null && rangeExtract != null) {
            val lNum = litterExtract.groupValues[1]
            val rawStartStr = rangeExtract.groupValues[1]
            val rawEndStr = rangeExtract.groupValues.getOrNull(2).orEmpty()
            val rawStart = rawStartStr.toIntOrNull()
            var rawEnd = rawEndStr.toIntOrNull()
            if (rawEnd == null && rawStart != null) rawEnd = rawStart + (countInSeg ?: 1) - 1
            if (rawStart != null && rawEnd != null && rawStart > 0 && rawEnd > 0) {
                val start = min(rawStart, rawEnd)
                val end = max(rawStart, rawEnd)
                val targetCage = extractCageId(seg, listOf(litterExtract.value, "L$lNum", "Litter-$lNum")) ?: ""
                val birthDate = parseBirthDate(dateMatch?.groupValues?.get(1))
                val padWidth = if (rawStartStr.startsWith("0") || rawEndStr.startsWith("0")) max(rawStartStr.length, rawEndStr.length) else 0
                val startToken = if (padWidth > 0) start.toString().padStart(padWidth, '0') else start.toString()
                val customIds = buildNumberedIds(startToken, end - start + 1)
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.NUMBER_LITTER,
                        summary = "对第 $lNum 窝编号建档 ($start-$end 号 共 ${customIds.size} 只${if (targetCage.isNotEmpty()) "，笼位 $targetCage" else ""})",
                        payloadJson = JSONObject().apply {
                            put("litterId", lNum)
                            put("startNumber", start)
                            put("endNumber", end)
                            put("customIds", JSONArray(customIds))
                            put("targetCage", targetCage)
                            if (birthDate != null) put("birthDate", birthDate)
                        }.toString()
                    )
                )
            }
        }

        // 4. Individual mouse transfer
        val transferMatch = Regex("""(?:(?:从|由)?\s*([12]?[A-Za-z]'?\d{1,3})\s*笼?\s*(?:的)?\s*)?(?:将|把|把小鼠|将小鼠|小鼠)?\s*([0-9M\-、，,\s+与和到至~—－号]+?)\s*(?:[（(][^）)]{0,24}[）)])?\s*(?:号)?\s*(?:小鼠|老鼠|个体|动物)?\s*(?:换到|移到|放到|转到|转移到|调到|调换至|换至|转至|移至|调至|放入)\s*(?:笼位|笼)?\s*([12]?[A-Za-z]?'?\d{1,3})\s*笼?\b""", RegexOption.IGNORE_CASE).find(seg)
        if (transferMatch != null) {
            val src = transferMatch.groupValues[1].uppercase().ifEmpty { null }
            val ids = parseToeOrIdRefs(transferMatch.groupValues[2])
            val dst = transferMatch.groupValues[3].uppercase()
            if (ids.isNotEmpty()) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.TRANSFER_CAGE,
                        summary = "将小鼠 ${ids.joinToString("、")} ${src?.let { "从 $it " } ?: ""}调换至笼位 $dst",
                        payloadJson = JSONObject().apply {
                            put("mouseIds", JSONArray(ids))
                            if (src != null) put("sourceCage", src)
                            put("targetCage", dst)
                        }.toString()
                    )
                )
            }
        }

        // 5. Status change
        val statusChange = Regex("""状态\s*(?:更改为|更改成|改为|改成|变更为|更新为|标记为|设为|设成|为)\s*(存活|死亡|已处死|待处死|配繁|已离乳|待离乳|实验取材|淘汰/处死)""").find(seg)
        if (statusChange != null) {
            val ids = parseToeOrIdRefs(seg)
            if (ids.isNotEmpty()) {
                val st = statusChange.groupValues[1]
                return if (st == "死亡") {
                    listOf(
                        ProposedAction(
                            id = newActId(),
                            type = ActionType.MARK_DEATH,
                            summary = "标记小鼠 ${ids.joinToString("、")} 死亡",
                            payloadJson = JSONObject().apply { put("mouseIds", JSONArray(ids)) }.toString()
                        )
                    )
                } else {
                    val norm = if (st == "淘汰/处死") "已处死" else st
                    listOf(
                        ProposedAction(
                            id = newActId(),
                            type = ActionType.UPDATE_MOUSE,
                            summary = "将小鼠 ${ids.joinToString("、")} 状态更新为「$norm」",
                            payloadJson = JSONObject().apply {
                                put("mouseIds", JSONArray(ids))
                                put("status", norm)
                            }.toString()
                        )
                    )
                }
            }
        }

        // 6. Add litter explicit
        val newLitter = Regex("""(?:登记|新增|新建|添加|记录|录入)\s*(?:新窝|一窝|窝)\s*(?:数量\s*)?(\d{1,3})\s*只""").find(seg)
        if (newLitter != null) {
            val cid = extractCageId(seg, if (litterExtract != null) listOf(litterExtract.value, "L${litterExtract.groupValues[1]}") else emptyList()) ?: "待分笼"
            val cnt = newLitter.groupValues[1].toIntOrNull() ?: 0
            return listOf(
                ProposedAction(
                    id = newActId(),
                    type = ActionType.ADD_LITTER,
                    summary = "登记新窝 $cnt 只，笼位 $cid",
                    payloadJson = JSONObject().apply {
                        if (litterExtract != null) put("litterId", litterExtract.groupValues[1])
                        put("cageId", cid)
                        put("count", cnt)
                        put("newCount", cnt)
                    }.toString()
                )
            )
        }

        // 7. Genotyping sampling and experimental tissue sampling are distinct.
        if (Regex("""(?:取样|采样|剪尾)""").containsMatchIn(seg) &&
            Regex("""(?:基因鉴定|复核|剪尾)""").containsMatchIn(seg) && !seg.contains("取材")) {
            val targetText = seg.substring(0, Regex("""(?:基因鉴定|复核|剪尾|取材|取样|采样)""").find(seg)!!.range.first)
                .trim().removePrefix("对").removePrefix("给").trim()
            val ids = parseToeOrIdRefs(targetText)
            if (ids.isNotEmpty()) {
                return listOf(ProposedAction(
                    id = newActId(), type = ActionType.REGENOTYPE_SAMPLE,
                    summary = "对小鼠 ${ids.joinToString("、")} 登记基因鉴定取样",
                    payloadJson = JSONObject().put("mouseIds", JSONArray(ids)).toString()
                ))
            }
        }
        if (Regex("""(?:取材|取样|采样)""").containsMatchIn(seg)) {
            val targetText = seg.substring(0, Regex("""(?:基因鉴定|复核|剪尾|取材|取样|采样)""").find(seg)!!.range.first)
                .trim().removePrefix("对").removePrefix("给").trim()
            val ids = parseToeOrIdRefs(targetText)
            if (ids.isNotEmpty()) {
                val siteMatch = Regex("""(?:取材|取样|采样)\s*([\u4e00-\u9fa5A-Za-z]{2,12}?)(?:组织|样本|部位)""").find(seg)
                val site = siteMatch?.groupValues?.get(1) ?: ""
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.TISSUE_SAMPLING,
                        summary = "对小鼠 ${ids.joinToString("、")} 实验取材${if (site.isNotEmpty()) "（部位:$site）" else ""}",
                        payloadJson = JSONObject().apply {
                            put("mouseIds", JSONArray(ids))
                            put("tissueSite", site.ifEmpty { "未注明" })
                        }.toString(),
                        needsClarification = site.isEmpty(),
                        clarificationPrompt = if (site.isEmpty()) "请指明取材部位（如：海马体、结肠）。" else ""
                    )
                )
            }
        }

        // 8. Batch cage entry / genotype / direct entry / delete mouse (when no litter word)
        if (!seg.contains("窝") && !Regex("""l\d{2,4}""", RegexOption.IGNORE_CASE).containsMatchIn(seg)) {
            val genoGroups = seg.split(Regex("""[；;\n]""")).map { it.trim() }.filter { it.isNotEmpty() }
            val genoItems = mutableListOf<Pair<String, String>>()
            for (grp in genoGroups) {
                val gm = Regex("""^(.*?)\s*小鼠\s*(?:的?基因型)?\s*(?:为|有|是|：|:)\s*(.+)$""").matchEntire(grp) ?: continue
                val left = gm.groupValues[1].replace(Regex("""[、，,]\s*"""), "; ").trim()
                if (Regex("""Cre|F/F|F/\+|\+/+|fl/|wt/""", RegexOption.IGNORE_CASE).containsMatchIn(left)) {
                    parseToeOrIdRefs(gm.groupValues[2]).forEach { id -> genoItems.add(id to left) }
                }
            }
            if (genoItems.isNotEmpty()) {
                val arr = JSONArray().apply {
                    genoItems.forEach { (id, gt) -> put(JSONObject().apply { put("mouseId", id); put("genotype", gt) }) }
                }
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.BATCH_GENOTYPE,
                        summary = "批量登记 ${genoItems.size} 只小鼠基因鉴定结果",
                        payloadJson = JSONObject().apply { put("items", arr) }.toString()
                    )
                )
            }

            if (seg.contains("处死") && !Regex("""(?:撤销|取消|恢复|误标)""").containsMatchIn(seg)) {
                val ids = parseToeOrIdRefs(seg)
                if (ids.isNotEmpty()) {
                    return listOf(
                        ProposedAction(
                            id = newActId(),
                            type = ActionType.UPDATE_MOUSE,
                            summary = "将 ${ids.joinToString("、")} 生存状态更正为「已处死」",
                            payloadJson = JSONObject().apply {
                                put("mouseIds", JSONArray(ids))
                                put("status", "已处死")
                            }.toString()
                        )
                    )
                }
            }

            // Delete mouse by ref (if not cage deletion)
            if (!seg.contains("笼") && Regex("""(?:删除|移除|销毁|删掉)""").containsMatchIn(seg)) {
                val ids = parseToeOrIdRefs(seg)
                if (ids.isNotEmpty()) {
                    return listOf(
                        ProposedAction(
                            id = newActId(),
                            type = ActionType.DELETE_MOUSE,
                            summary = "删除小鼠档案 ${ids.joinToString("、")}",
                            payloadJson = JSONObject().apply { put("mouseIds", JSONArray(ids)) }.toString()
                        )
                    )
                }
            }

            if (Regex("""(?:录入|新增|增加|建卡|建档|登记|加入|补入)""").containsMatchIn(seg)) {
                val cid = extractCageId(seg) ?: "待分笼"
                val stripped = seg.replace(Regex("""(?:基因型|品系|出生日期)[^；;，,。]+"""), " ")
                    .replace(Regex("""(?:录入|新增|增加|建卡|建档|登记|加入|补入|雄性?|雌性?|母鼠|公鼠|小鼠|编号|剪趾号)"""), " ")
                    .replace(Regex("""([12]?[A-Za-z]'?\d{1,3})\s*笼?"""), " ")
                val unnumbered = Regex("""未编号""").containsMatchIn(seg)
                val countMatch = Regex("""(\d+|[一二两三四五六七八九十]+)\s*只""").find(stripped)
                val explicitCount = countMatch?.let { parseNumberValue(it.groupValues[1]) ?: 0 }
                val strippedForRefs = if (countMatch != null) stripped.replace(countMatch.value, " ") else stripped
                val toeRefs = if (unnumbered) emptyList() else parseToeOrIdRefs(strippedForRefs, preserveDuplicates = true)
                if (explicitCount != null && (explicitCount !in 1..1000 ||
                        toeRefs.size > 1 && explicitCount != toeRefs.size)) {
                    return listOf(ProposedAction(id = newActId(), type = ActionType.BATCH_CAGE_ENTRY,
                        summary = "建档数量待核对", needsClarification = true, missingFields = listOf("count"),
                        clarificationPrompt = "数量超出范围或与编号列表不符，请核对后重新解析。"))
                }
                val finalCount = when {
                    toeRefs.isNotEmpty() -> max(toeRefs.size, explicitCount ?: toeRefs.size)
                    explicitCount != null && explicitCount > 0 -> explicitCount
                    else -> 0
                }
                if (finalCount > 0) {
                    val gender = when {
                        Regex("""雄性|雄鼠|公鼠|♂""").containsMatchIn(seg) -> "M"
                        Regex("""雌性|雌鼠|母鼠|♀""").containsMatchIn(seg) -> "F"
                        else -> ""
                    }
                    val finalToes = if (toeRefs.size == 1 && finalCount > 1) {
                        List(finalCount) { toeRefs.first() }
                    } else {
                        toeRefs
                    }
                    val payload = JSONObject().apply {
                        put("cageId", cid)
                        put("toeIds", JSONArray(finalToes))
                        put("count", finalCount)
                        if (gender.isNotEmpty()) put("gender", gender)
                        Regex("""基因型(?:都是|是|为)?\s*([^；;，,。]+)""").find(seg)?.let { put("genotype", it.groupValues[1].trim()) }
                        Regex("""品系(?:都是|是|为)?\s*([^；;，,。]+)""").find(seg)?.let { put("strain", it.groupValues[1].trim()) }
                        Regex("""出生日期(?:是|为)?\s*(\d{4}[-/.]\d{1,2}[-/.]\d{1,2})""").find(seg)?.let { put("birthDate", it.groupValues[1]) }
                    }
                    val label = if (finalToes.isNotEmpty()) finalToes.joinToString(", ") else "未编号"
                    return listOf(
                        ProposedAction(
                            id = newActId(),
                            type = ActionType.BATCH_CAGE_ENTRY,
                            summary = "笼位 $cid 录入 $finalCount 只小鼠 ($label)",
                            payloadJson = payload.toString()
                        )
                    )
                }
            }
        }

        // 9. Undo death / mark death
        val hasUndo = Regex("""(?:撤销|取消|恢复|复活|撤回|改回|解除|误标)""").containsMatchIn(seg)
        val hasDeath = Regex("""(?:死亡|处死|淘汰|牺牲|死掉|死了)""").containsMatchIn(seg)
        if (hasUndo && litterExtract != null) {
            return listOf(
                ProposedAction(
                    id = newActId(),
                    type = ActionType.UNMARK_LITTER_DEATH,
                    summary = "撤销第 ${litterExtract.groupValues[1]} 窝全窝死亡记录",
                    payloadJson = JSONObject().apply { put("litterId", litterExtract.groupValues[1]) }.toString()
                )
            )
        }
        if (hasUndo && hasDeath) {
            val ids = parseToeOrIdRefs(seg)
            if (ids.isNotEmpty()) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.UNMARK_DEATH,
                        summary = "撤销 ${ids.joinToString("、")} 死亡状态，恢复为存活",
                        payloadJson = JSONObject().apply { put("mouseIds", JSONArray(ids)) }.toString()
                    )
                )
            }
        }
        if (hasDeath) {
            if (litterExtract != null) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.MARK_DEATH,
                        summary = "标记第 ${litterExtract.groupValues[1]} 窝全窝死亡",
                        payloadJson = JSONObject().apply { put("litterId", litterExtract.groupValues[1]) }.toString()
                    )
                )
            }
            val cageRef = extractCageId(seg)
            val segWithoutCage = if (cageRef != null) seg.replace(Regex("""(?:从|在)?\s*$cageRef\s*笼?""", RegexOption.IGNORE_CASE), " ") else seg
            val ids = parseToeOrIdRefs(segWithoutCage)
            if (ids.isNotEmpty()) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.MARK_DEATH,
                        summary = "标记小鼠 ${ids.joinToString("、")} 状态为死亡",
                        payloadJson = JSONObject().apply {
                            put("mouseIds", JSONArray(ids))
                            if (cageRef != null) put("cageId", cageRef)
                        }.toString()
                    )
                )
            }
            if (cageRef != null) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.MARK_DEATH,
                        summary = "标记笼位 $cageRef 内全部小鼠为死亡",
                        payloadJson = JSONObject().apply { put("cageId", cageRef) }.toString()
                    )
                )
            }
        }

        // 10. Litter quantity update / birth without litter
        if (litterExtract != null) {
            val lNum = litterExtract.groupValues[1]
            val segNoL = seg.replace(litterExtract.value, "")
            val cnt = Regex("""(?:变成|改成|剩|有|出生|共)\s*(\d+|[一二两三四五六七八九十]+)""").find(segNoL)
                ?.let { parseNumberValue(it.groupValues[1]) }
                ?: Regex("""(\d+|[一二两三四五六七八九十]+)\s*只""").find(segNoL)?.let { parseNumberValue(it.groupValues[1]) }
            if (cnt != null) {
                val isUpdate = Regex("""(?:变|改|调|更|设|剩|现|存|有)""").containsMatchIn(seg)
                val type = if (isUpdate) ActionType.UPDATE_LITTER else ActionType.ADD_LITTER
                val cid = extractCageId(seg, listOf(litterExtract.value)) ?: ""
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = type,
                        summary = if (isUpdate) "更新窝 $lNum 幼鼠数量为 $cnt 只" else "登记新窝 $lNum（$cnt 只）",
                        payloadJson = JSONObject().apply {
                            put("litterId", lNum)
                            put("count", cnt)
                            put("newCount", cnt)
                            if (cid.isNotEmpty()) put("cageId", cid)
                        }.toString()
                    )
                )
            }
        }

        val birthNoL = Regex("""(\d+|[一二两三四五六七八九十]+)\s*只(?:幼鼠|小鼠|鼠)?""").find(seg)
        if (litterExtract == null && Regex("""(?:新生|出生|产下|生了)""").containsMatchIn(seg) && birthNoL != null) {
            val cid = extractCageId(seg)
            val cnt = parseNumberValue(birthNoL.groupValues[1])
            if (cid != null && cnt != null) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.ADD_LITTER,
                        summary = "登记笼位 $cid 新生幼鼠 $cnt 只",
                        payloadJson = JSONObject().apply {
                            put("cageId", cid)
                            put("count", cnt)
                            put("newCount", cnt)
                        }.toString()
                    )
                )
            }
        }

        // 11. Edit gender
        if (Regex("""(?:性别|公母|雌雄)""").containsMatchIn(seg) && Regex("""(?:改|更正|修正|更新|设为)""").containsMatchIn(seg)) {
            val ids = parseToeOrIdRefs(seg)
            val gender = when {
                Regex("""未知|不明""").containsMatchIn(seg) -> "Unknown"
                Regex("""母|雌|♀""").containsMatchIn(seg) -> "F"
                Regex("""公|雄|♂""").containsMatchIn(seg) -> "M"
                else -> ""
            }
            if (ids.isNotEmpty() && gender.isNotEmpty()) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.UPDATE_MOUSE,
                        summary = "将小鼠 ${ids.joinToString("、")} 性别更正为 $gender",
                        payloadJson = JSONObject().apply {
                            put("mouseIds", JSONArray(ids))
                            put("gender", gender)
                        }.toString()
                    )
                )
            }
        }

        // 12. Weaning
        val wean = Regex("""(?:litter-|l)?(\d{2,4})\s*窝?\s*离乳\s*(?:(\d+)\s*只?公)?\s*(?:(\d+)\s*只?母)?\s*(?:放到|移入|入)?\s*([12]?[A-Za-z]'?\d+)?""", RegexOption.IGNORE_CASE).find(seg)
        if (wean != null) {
            val lNum = wean.groupValues[1]
            val mCnt = wean.groupValues[2].toIntOrNull() ?: 0
            val fCnt = wean.groupValues[3].toIntOrNull() ?: 0
            val dst = wean.groupValues[4].uppercase()
            return listOf(
                ProposedAction(
                    id = newActId(),
                    type = ActionType.WEAN_LITTER,
                    summary = "窝 $lNum 离乳分笼（公:$mCnt，母:$fCnt）移入 ${dst.ifEmpty { "待定" }}",
                    payloadJson = JSONObject().apply {
                        put("litterId", lNum)
                        put("maleCount", mCnt)
                        put("femaleCount", fCnt)
                        if (dst.isNotEmpty()) put("targetCage", dst)
                    }.toString(),
                    needsClarification = dst.isEmpty(),
                    clarificationPrompt = if (dst.isEmpty()) "请指定离乳后的目标笼位。" else ""
                )
            )
        }

        // 13. Delete cage
        if (seg.contains("笼") && Regex("""(?:删除|清理|清空|移除|销毁)""").containsMatchIn(seg)) {
            val cages = Regex("""([12]?[A-Za-z]'?\d{1,3})""", RegexOption.IGNORE_CASE).findAll(seg).map { it.groupValues[1].uppercase() }.distinct().toList()
            if (cages.isNotEmpty()) {
                return listOf(
                    ProposedAction(
                        id = newActId(),
                        type = ActionType.DELETE_CAGE,
                        summary = "清理/删除笼位 ${cages.joinToString("、")}",
                        payloadJson = JSONObject().apply { put("cageIds", JSONArray(cages)) }.toString()
                    )
                )
            }
        }

        return emptyList()
    }
}
