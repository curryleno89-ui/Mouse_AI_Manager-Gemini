package com.example.data

// Snapshot the ID behind a dropdown choice. Re-resolve the displayed text as well:
// a deleted cage replaced by another with the same label must not silently receive pups.
data class WorkbookTarget(val text: String, val expectedId: String = "", val location: String = "", val ambiguous: Boolean = false)
data class PupRoute(val number: String, val sex: String, val target: WorkbookTarget, val cage: Cage?, val issue: String = "")
data class CageOption(val text: String, val cage: Cage)

fun cageOptions(cages: List<Cage>): List<CageOption> {
    val names = cages.groupingBy { CageIdentity.normalizeLabel(CageIdentity.display(it)) }.eachCount()
    return cages.sortedWith(compareBy({ it.zone }, { CageIdentity.rack(it) }, { CageIdentity.display(it) })).map {
        val label = CageIdentity.display(it)
        CageOption(if (names[CageIdentity.normalizeLabel(label)] == 1) label else CageIdentity.qualified(it), it)
    }
}

// Build once per preview, including alternate rack spelling and exact picker IDs.
internal class TargetIndex(cages: List<Cage>) {
    private val lookup = mutableMapOf<String, MutableList<Cage>>()
    init {
        cages.forEach { cage ->
            val names = listOf(CageIdentity.display(cage), CageIdentity.qualified(cage), sheetPosition(cage))
                .filterNot { it.startsWith("@") } + CageIdentity.explicit(cage.id)
            names.map(CageIdentity::normalizeLabel).distinct().forEach { key ->
                lookup.getOrPut(key) { mutableListOf() }.add(cage)
            }
        }
    }
    fun matches(text: String): List<Cage> = lookup[CageIdentity.normalizeLabel(text)].orEmpty()
}

internal fun resolveRoutes(group: DetailGroup, origin: Cage, index: TargetIndex): List<PupRoute> {
    fun routes(numbers: List<String>, targets: List<WorkbookTarget>, sex: String): List<PupRoute> {
        require(targets.isEmpty() || targets.size == numbers.size) { "目标笼与编号未对应" }
        return numbers.mapIndexed { i, number ->
            // Older six-column records did not have destination cells.
            val target = targets.getOrNull(i) ?: WorkbookTarget(CageIdentity.explicit(origin.id))
            val text = target.text.trim()
            val matches = index.matches(text)
            val match = matches.singleOrNull()
            val issue = when {
                text.isEmpty() -> "未填写目标笼"
                target.ambiguous || matches.size > 1 -> "同名笼位，请指定分区和架号"
                match == null -> "目标笼不存在"
                match.zone != origin.zone -> "目标笼不在原分区"
                target.expectedId.isNotEmpty() && (match.id != target.expectedId ||
                    CageIdentity.qualified(match) != target.location) -> "笼位已被替换或移动"
                else -> ""
            }
            PupRoute(number, sex, target, match.takeIf { issue.isEmpty() }, issue)
        }
    }
    return routes(group.males, group.maleTargets, MouseGender.M) + routes(group.females, group.femaleTargets, MouseGender.F)
}

data class CageLoad(val cage: Cage, val arrivals: List<PupRoute>, val existing: Int, val issue: String)
data class TransferPlan(val loads: List<CageLoad>, val issues: Map<Int, Map<Int, String>>)

// The same check runs on the entire proposed batch in preview and inside the write transaction.
fun transferPlan(selected: List<DetailDecision>, mice: List<Mouse>): TransferPlan {
    val living = mice.filter { isActiveForBoard(it.status) }.groupBy { it.cageId }
    val errors = mutableMapOf<Int, MutableMap<Int,String>>()
    val incoming = linkedMapOf<Cage, MutableList<Triple<Int,Int,PupRoute>>>()
    selected.forEach { decision ->
        val row = decision.review
        row.routes.forEachIndexed { i, pup ->
            val cage = decision.destinations.getOrNull(i)
            if (cage == null) errors.getOrPut(row.index) { mutableMapOf() }[i] = pup.issue.ifBlank { "缺少目标笼" }
            else incoming.getOrPut(cage) { mutableListOf() }.add(Triple(row.index, i, pup))
        }
    }
    val loads = incoming.map { (cage, group) ->
        val existing = living[cage.id].orEmpty()
        val sexes = existing.map { it.gender } + group.map { it.third.sex }
        val problem = when {
            cage.type !in setOf(CageType.NORMAL, CageType.HOLDING) || existing.any { it.status == MouseStatus.BREEDING } ->
                "笼位处于繁育、隔离或不可转入状态"
            sexes.any { it != MouseGender.M && it != MouseGender.F } -> "在笼小鼠性别未核实"
            sexes.distinct().size > 1 -> "公母混笼"
            existing.size + group.size > cage.capacity ->
                "超过容量（原有 ${existing.size}，新增 ${group.size}，上限 ${cage.capacity}）"
            else -> ""
        }
        if (problem.isNotBlank()) group.forEach { (row, i, _) ->
            errors.getOrPut(row) { mutableMapOf() }[i] = problem
        }
        CageLoad(cage, group.map { it.third }, existing.size, problem)
    }
    return TransferPlan(loads, errors)
}

enum class QuickAction { DEATH, CORRECT, LATER, SKIP, KEEP, ACCEPT }

data class ReviewFlow(
    val rows: List<DetailReview>, val cursor: Int = 0,
    val answers: Map<Int,DetailDecision?> = emptyMap(), val kept: Set<Int> = emptySet()
) {
    val exceptions = rows.filter { it.blocked.isEmpty() && it.needsReview }
    val current get() = exceptions.getOrNull(cursor)
    val selected get() = rows.mapNotNull { row ->
        when {
            row.blocked.isNotEmpty() -> null
            row.index in answers -> answers[row.index]
            !row.needsReview -> DetailDecision(row)
            else -> null
        }
    }
    fun back() = copy(cursor = (cursor - 1).coerceAtLeast(0))
    fun choose(action: QuickAction): ReviewFlow {
        val review = requireNotNull(current)
        val g = review.group
        val diff = g.difference
        val split = when (action) {
            QuickAction.DEATH -> Distribution(deaths = -diff, wholeDeath = g.total == 0)
            QuickAction.CORRECT -> Distribution(correction = diff, explanation = "原登记错误，核实为 ${g.total} 只")
            QuickAction.LATER -> Distribution(later = -diff)
            QuickAction.ACCEPT -> Distribution()
            QuickAction.SKIP, QuickAction.KEEP -> null
        }
        require(action != QuickAction.KEEP || g.total == 0)
        return answer(split, action == QuickAction.KEEP)
    }
    fun answer(split: Distribution?, keep: Boolean = false): ReviewFlow {
        val review = requireNotNull(current)
        val decision = split?.let {
            val issue = it.problem(review)
            require(issue == null) { issue.orEmpty() }
            DetailDecision(review, it, true, answers[review.index]?.destinations ?: review.routes.map { route -> route.cage })
        }
        // Going back several steps must not require reconfirming unchanged answers.
        val next = (cursor + 1 until exceptions.size).firstOrNull { exceptions[it].index !in answers } ?: exceptions.size
        return copy(cursor = next, answers = answers + (review.index to decision),
            kept = if (keep) kept + review.index else kept - review.index)
    }
    fun replace(index: Int, decision: DetailDecision?) = copy(answers = answers + (index to decision))
}
