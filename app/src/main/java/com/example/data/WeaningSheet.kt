package com.example.data

import org.json.JSONArray

data class SheetRow(val litterId: String, val cageId: String, val position: String, val birth: String,
                    val males: List<String> = emptyList(), val females: List<String> = emptyList(),
                    val zone: String = "")
data class WeaningSheet(val id: String, val date: String, val rows: List<SheetRow>, val receipts: Map<Int, List<String>>,
                        val detailReceipts: Set<String> = emptySet()) {
    val label get() = date.take(16).replace('T',' ') + " · " + id.takeLast(5)
    val mice get() = rows.indices.flatMap { receipts[it].orEmpty() }.distinct()
    fun receiptId(index: Int) = "$id/$index"
}

const val SHEET_EVENT = "剪尾离乳记录表"

fun sheetPosition(cage: Cage): String {
    val rack = CageIdentity.rack(cage)
    val key = CageIdentity.slotKey(CageIdentity.display(cage), rack)
    val parts = Regex("([A-Z]+'?)([0-9]+)").matchEntire(key)
    return if (parts == null) "$rack-" + CageIdentity.display(cage)
        else "$rack-" + parts.groupValues[1] + "-" + parts.groupValues[2]
}

fun sheetRows(litters: List<Litter>, cages: List<Cage>, males: List<String> = emptyList(), females: List<String> = emptyList()): List<SheetRow> {
    val byId = cages.associateBy { it.id }
    return litters.map { l -> SheetRow(normalizeLitterId(l.id), l.cageId,
        byId[l.cageId]?.let(::sheetPosition) ?: l.cageId, l.birthDate, males.toList(), females.toList(), byId[l.cageId]?.zone.orEmpty()) }
}

fun encodeSheet(rows: List<SheetRow>): String = JSONArray().apply {
    rows.forEach { put(JSONArray().put(it.litterId).put(it.cageId).put(it.position).put(it.birth).put(JSONArray(it.males)).put(JSONArray(it.females)).put(it.zone)) }
}.toString()

fun weaningSheets(logs: List<AuditLog>): List<WeaningSheet> {
    val receipts = logs.filter { it.eventType == ActionType.WEAN_LITTER && it.status == "SUCCESS" }.associateBy { it.id }
    val detail = logs.filter { it.status == "SUCCESS" && "/detail/" in it.id &&
        it.eventType in setOf(ActionType.UPDATE_LITTER, ActionType.WEAN_LITTER) }.groupBy { it.id.substringBefore("/detail/") }
    return logs.filter { it.eventType == SHEET_EVENT && it.status == "SUCCESS" }.mapNotNull { log ->
        runCatching {
            val json = JSONArray(log.details)
            val rows = List(json.length()) { i ->
                val item = json.getJSONArray(i)
                fun refs(key: Int) = item.optJSONArray(key)?.let { values -> List(values.length()) { values.getString(it) } }.orEmpty()
                SheetRow(item.getString(0), item.getString(1), item.getString(2), item.getString(3), refs(4), refs(5), item.optString(6, ""))
            }
            val sheet = WeaningSheet(log.id, log.timestamp, rows, emptyMap())
            val processed = mutableSetOf<String>()
            sheet.copy(receipts = rows.indices.mapNotNull { i ->
                val key = sheet.receiptId(i)
                val all = (listOfNotNull(receipts[key]) + detail[key].orEmpty()).filter { it.targetLitter == rows[i].litterId }
                processed.addAll(all.map { it.id })
                if (all.isEmpty()) null else i to all.flatMap { it.targetMice }.distinct()
            }.toMap(), detailReceipts = processed)
        }.getOrNull()
    }.sortedByDescending { it.date }
}

fun sheetNumbers(text: String): List<String>? {
    if (text.isBlank()) return emptyList()
    return text.trim().split(Regex("[,，\\s]+")).flatMap { token ->
        val parts = token.split('-')
        if (parts.size > 2 || parts.any { !it.matches(Regex("[0-9]+")) }) return null
        EntryInput.batch(parts.first(), parts.last(), true) ?: return null
    }
}
