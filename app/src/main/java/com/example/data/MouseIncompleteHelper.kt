package com.example.data

/**
 * Derived UI helpers for identifying colony records that need manual completion.
 *
 * These helpers never mutate persisted mouse records.
 */
data class IncompleteMouseField(
    val key: String,
    val label: String
)

data class MouseIncompleteStats(
    val incompleteMice: List<Mouse>,
    val totalIncomplete: Int,
    val missingGender: Int,
    val missingGenotype: Int,
    val missingLitter: Int,
    val unassignedCage: Int
)

object MouseIncompleteHelper {
    private fun Mouse.missingFields(): List<IncompleteMouseField> = buildList {
        if (gender == MouseGender.UNKNOWN) {
            add(IncompleteMouseField(key = "gender", label = "缺少性别"))
        }
        if (genotype.isBlank() || genotype.trim() in setOf("待鉴定", "未鉴定", "未知")) {
            add(IncompleteMouseField(key = "genotype", label = "缺少基因型"))
        }
        if (litterId.isBlank()) {
            add(IncompleteMouseField(key = "litterId", label = "缺少窝号"))
        }
        if (cageId.isBlank() || cageId.trim() in setOf("待分笼", "未分笼", "无")) {
            add(IncompleteMouseField(key = "cageId", label = "待分笼"))
        }
    }

    fun isIncomplete(mouse: Mouse): Boolean = mouse.missingFields().isNotEmpty()

    fun getIncompleteFields(mouse: Mouse): List<IncompleteMouseField> =
        mouse.missingFields()

    fun getStats(mice: List<Mouse>): MouseIncompleteStats {
        val aliveMice = mice.filter { isMouseAlive(it.status) }
        val incomplete = aliveMice.filter { it.missingFields().isNotEmpty() }
        return MouseIncompleteStats(
            incompleteMice = incomplete,
            totalIncomplete = incomplete.size,
            missingGender = incomplete.count { mouse -> mouse.missingFields().any { it.key == "gender" } },
            missingGenotype = incomplete.count { mouse -> mouse.missingFields().any { it.key == "genotype" } },
            missingLitter = incomplete.count { mouse -> mouse.missingFields().any { it.key == "litterId" } },
            unassignedCage = incomplete.count { mouse -> mouse.missingFields().any { it.key == "cageId" } }
        )
    }
}

/** Normalized, nonblank toe identifiers that occur on more than one mouse. */
fun computeDuplicateToeKeys(mice: List<Mouse>, aliveOnly: Boolean = false): Set<String> =
    mice.asSequence()
        .filter { !aliveOnly || isMouseAlive(it.status) }
        .map { toeKey(it.toeId) }
        .filter(String::isNotBlank)
        .groupingBy { it }
        .eachCount()
        .filterValues { it > 1 }
        .keys

fun isDuplicateToeMouse(mouse: Mouse, duplicateToeKeys: Set<String>): Boolean =
    toeKey(mouse.toeId).let { it.isNotBlank() && it in duplicateToeKeys }

/** Human-facing primary label; the internal database ID remains available separately. */
fun mousePrimaryLabel(mouse: Mouse): String =
    mouse.toeId.trim().ifBlank { "未编号" }
