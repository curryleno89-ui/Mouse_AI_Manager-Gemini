package com.example.ai

import com.example.data.*
import org.json.JSONArray
import org.json.JSONObject

/** Only local catalog rows can supply qualified cage references or candidate identities. */
class AssistantScope(val mice: List<Mouse>, val cages: List<Cage>, val zone: String) {
    private val byId = cages.associateBy { it.id }
    private val ordered = mice.sortedByDescending { it.zone == zone }

    fun prepare(parser: MouseAiParser, conf: PendingConfirmation): PendingConfirmation {
        val actions = conf.actions.map { action ->
            val p = JSONObject(action.payloadJson)
            val whole = action.type == ActionType.TRANSFER_CAGE && p.has("sourceCage") &&
                listOf("mouseId", "mouseIds", "toeId", "toeIds").none { p.has(it) }
            if (whole && conf.parseSource == "ai" &&
                !Regex("全部|整笼|所有|全笼").containsMatchIn(conf.originalPrompt)) {
                action.copy(needsClarification = true, missingFields = listOf("mouseIds"),
                    clarificationPrompt = "未明确整笼转移，请补充个体编号或重新解析。")
            } else prepareAction(parser, action)
        }
        return conf.copy(actions = actions, hasClarificationNeeded = actions.any { it.needsClarification })
    }

    private fun prepareAction(parser: MouseAiParser, action: ProposedAction): ProposedAction {
        val p = JSONObject(action.payloadJson)
        p.remove("ambiguousCandidates")
        p.remove("_locations")
        p.remove("_targets")
        p.remove("_occupants")
        if (p.length() == 0 || action.type == ActionType.TRANSFER_CAGE && p.optString("targetCage").isBlank()) {
            return action.copy(needsClarification = true, missingFields = action.missingFields + "payload",
                clarificationPrompt = action.clarificationPrompt.ifBlank { "操作参数不完整，请核对目标笼或重新输入。" })
        }
        val fields = when (action.type) {
            ActionType.TRANSFER_CAGE -> listOf("sourceCage", "targetCage")
            ActionType.UPDATE_MOUSE, ActionType.MARK_DEATH, ActionType.START_BREEDING, ActionType.END_BREEDING,
            ActionType.CREATE_MOUSE, ActionType.BATCH_CAGE_ENTRY, ActionType.ADD_LITTER -> listOf("cageId")
            else -> emptyList()
        }
        val locations = JSONObject()
        for (field in fields) {
            val ref = p.optString(field).trim()
            if (ref.isBlank() || ref == "待分笼") continue
            val matches = cages.filter {
                if (ref.startsWith("@")) it.id.equals(ref.drop(1), true)
                else CageIdentity.normalizeLabel(CageIdentity.display(it)) == CageIdentity.normalizeLabel(ref)
            }.sortedByDescending { it.zone == zone }
            if (matches.size > 1) {
                if (locations.length() > 0) p.put("_locations", locations)
                val choices = JSONArray()
                matches.forEach { c ->
                    choices.put(JSONObject().put("cageId", c.id).put("displayLabel", CageIdentity.qualified(c)))
                }
                p.put("ambiguousCandidates", JSONArray().put(JSONObject().put("queryRef", "cage:$field").put("candidates", choices)))
                return action.copy(payloadJson = p.toString(), needsClarification = true,
                    missingFields = action.missingFields + "ambiguousCage",
                    clarificationPrompt = "笼号 $ref 跨区或跨架重名，请选择具体笼位。" + action.clarificationPrompt)
            }
            val cage = matches.singleOrNull()
            if (cage == null) {
                if (field == "sourceCage" || ref.startsWith("@") || cages.any { it.id.equals(ref, true) } ||
                    action.type in setOf(ActionType.MARK_DEATH, ActionType.START_BREEDING, ActionType.END_BREEDING))
                    return action.copy(needsClarification = true, missingFields = action.missingFields + field,
                        clarificationPrompt = "未找到笼位 $ref，请核对分区、笼架及显示号。")
                continue
            }
            p.put(field, CageIdentity.explicit(cage.id))
            locations.put(field, CageIdentity.qualified(cage))
        }
        if (locations.length() > 0) p.put("_locations", locations)
        val whole = action.type == ActionType.TRANSFER_CAGE && p.has("sourceCage") &&
            listOf("mouseId", "mouseIds", "toeId", "toeIds").none { p.has(it) }
        if (whole) {
            val source = p.getString("sourceCage").removePrefix("@")
            val ids = mice.filter { it.cageId == source && isMouseAlive(it.status) }.map { it.id }
            if (ids.isEmpty()) return action.copy(needsClarification = true,
                missingFields = action.missingFields + "mouseIds", clarificationPrompt = "源笼没有在养个体档案，未移动出生窝。")
            p.put("mouseIds", JSONArray(ids)).put("_occupants", true)
        }
        val base = action.copy(payloadJson = p.toString(), summary = if (whole)
            "转移源笼全部在养个体档案（共 " + p.getJSONArray("mouseIds").length() + " 只，不移动出生窝）" else action.summary)
        val resolved = parser.resolveScopedRefs(base, ordered, byId, zone)
        return freeze(resolved)
    }

    private fun freeze(action: ProposedAction): ProposedAction {
        val p = action.payloadObj()
        p.remove("_targets")
        val refs = mutableSetOf(p.optString("mouseId"))
        p.optJSONArray("mouseIds")?.let { a -> repeat(a.length()) { refs.add(a.optString(it)) } }
        p.optJSONArray("items")?.let { a -> repeat(a.length()) { refs.add(a.optJSONObject(it)?.optString("mouseId").orEmpty()) } }
        val targets = JSONObject()
        mice.filter { it.id in refs }.forEach { m ->
            targets.put(m.id, JSONArray(listOf(m.toeId, m.cageId, m.status, m.updatedAt)))
        }
        if (targets.length() > 0) p.put("_targets", targets)
        return action.copy(payloadJson = p.toString())
    }

    fun choose(parser: MouseAiParser, conf: PendingConfirmation, actionId: String, query: String, id: String): PendingConfirmation {
        val act = conf.actions.singleOrNull { it.id == actionId } ?: return conf
        if (!query.startsWith("cage:")) {
            val before = act.payloadObj()
            val old = before.optJSONObject("_targets")
            old?.keys()?.forEach { mid ->
                val m = mice.find { it.id == mid } ?: return conf
                if (old.optJSONArray(mid)?.toString() != JSONArray(listOf(m.toeId, m.cageId, m.status, m.updatedAt)).toString()) return conf
            }
            val next = parser.resolvePendingActionCandidate(conf, actionId, query, id, mice)
            if (next == conf) return conf
            return next.copy(actions = next.actions.map { if (it.id == actionId) freeze(it) else it })
        }
        val p = act.payloadObj()
        val locations = p.optJSONObject("_locations")
        locations?.keys()?.forEach { field ->
            val previous = byId[p.optString(field).removePrefix("@")] ?: return conf
            if (locations.optString(field) != CageIdentity.qualified(previous)) return conf
        }
        val group = p.optJSONArray("ambiguousCandidates")?.optJSONObject(0) ?: return conf
        val list = group.getJSONArray("candidates")
        val cage = byId[id] ?: return conf
        if (group.optString("queryRef") != query || (0 until list.length()).none {
            val c = list.getJSONObject(it)
            c.optString("cageId") == id && c.optString("displayLabel") == CageIdentity.qualified(cage)
        }) return conf
        p.put(query.substringAfter(":"), CageIdentity.explicit(id))
        val missing = act.missingFields - "ambiguousCage"
        val next = prepareAction(parser, act.copy(payloadJson = p.toString(), missingFields = missing,
            needsClarification = missing.isNotEmpty(), clarificationPrompt = act.clarificationPrompt.substringAfter("。", "")))
        val actions = conf.actions.map { if (it.id == actionId) next else it }
        return conf.copy(actions = actions, hasClarificationNeeded = actions.any { it.needsClarification })
    }
}
