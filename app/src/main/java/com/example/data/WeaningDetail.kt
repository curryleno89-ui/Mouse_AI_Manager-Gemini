package com.example.data

import java.security.MessageDigest

// The stable source key comes from the saved sheet. The stamp covers the original
// count and the specific pups already recorded, independently of Excel row numbers.
data class DetailSource(val key: String, val pending: Int, val stamp: String)
data class DetailGroup(
    val source: DetailSource, val reported: Int, val males: List<String> = emptyList(),
    val females: List<String> = emptyList(), val note: String = "",
    val maleTargets: List<WorkbookTarget> = emptyList(), val femaleTargets: List<WorkbookTarget> = emptyList(),
    val sourceLabel: String = ""
) {
    val total get() = males.size + females.size
    val difference get() = total - source.pending
    val blank get() = total == 0 && note.isBlank()
}

private fun detailSource(sheet: WeaningSheet, index: Int, litter: Litter, linked: List<Mouse>): DetailSource {
    val row = sheet.rows[index]
    val pending = litter.birthCount - litter.deadCount - linked.size
    val fields = listOf(sheet.id, row.litterId, row.cageId, row.birth, litter.id, litter.damId, litter.sireId,
        litter.birthCount.toString(), litter.deadCount.toString(), pending.toString()) +
        linked.map { it.id }.sorted() + sheet.detailReceipts.filter { it.startsWith(sheet.receiptId(index) + "/") }.sorted()
    val bytes = fields.joinToString("") { it.length.toString() + ":" + it }.toByteArray()
    val stamp = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    return DetailSource(row.litterId, pending, stamp)
}

private fun checkOrigin(row: SheetRow, litter: Litter, cages: List<Cage>): Cage {
    val cage = requireNotNull(cages.singleOrNull { it.id == row.cageId }) { "原笼不存在" }
    require(litter.birthDate == row.birth && litter.cageId == row.cageId && sheetPosition(cage) == row.position &&
        (row.zone.isBlank() || row.zone == cage.zone)) { "原窝或笼位已变动" }
    return cage
}

fun detailSources(sheet: WeaningSheet, cages: List<Cage>, litters: List<Litter>, mice: List<Mouse>): List<DetailSource> {
    val byKey = litters.groupBy { normalizeLitterId(it.id) }
    val linked = mice.groupBy { normalizeLitterId(it.litterId) }
    val sources = sheet.rows.mapIndexedNotNull { i, row ->
        val litter = requireNotNull(byKey[row.litterId]?.singleOrNull()) { "窝 L${row.litterId} 不存在或不唯一" }
        val source = detailSource(sheet, i, litter, linked[row.litterId].orEmpty())
        if (source.pending <= 0) return@mapIndexedNotNull null
        checkOrigin(row, litter, cages)
        source
    }
    require(sources.isNotEmpty()) { "此表已无待处理幼鼠" }
    require(sources.distinctBy { it.key }.size == sources.size) { "来源窝号重复" }
    return sources
}

data class DetailReview(
    val sheetId: String, val index: Int, val row: SheetRow, val group: DetailGroup,
    val litter: Litter? = null, val origin: Cage? = null, val strain: String = "",
    val strainId: String = "", val repeated: Boolean = false, val blocked: String = "",
    val routes: List<PupRoute> = emptyList()
) {
    val needsReview get() = group.difference != 0 || group.note.isNotBlank() || repeated
    val receipt get() = "$sheetId/$index/detail/" + group.source.stamp
}

fun reviewDetails(sheet: WeaningSheet, groups: List<DetailGroup>, cages: List<Cage>,
                  litters: List<Litter>, mice: List<Mouse>): List<DetailReview> {
    require(groups.isNotEmpty() && groups.distinctBy { it.source.key }.size == groups.size) { "记录表为空或来源窝重复" }
    val byKey = litters.groupBy { normalizeLitterId(it.id) }
    val linked = mice.groupBy { normalizeLitterId(it.litterId) }
    val targets = TargetIndex(cages)
    return groups.map { g ->
        val index = sheet.rows.indices.single { sheet.rows[it].litterId == g.source.key }
        val row = sheet.rows[index]
        val review = DetailReview(sheet.id, index, row, g)
        if (review.receipt in sheet.detailReceipts) return@map review.copy(blocked = "本次已处理，剩余幼鼠请重新导出")
        val litter = byKey[row.litterId]?.singleOrNull() ?: return@map review.copy(blocked = "来源窝不存在或不唯一")
        val origin = try { checkOrigin(row, litter, cages) } catch (e: IllegalArgumentException) {
            return@map review.copy(blocked = e.message ?: "原笼已变化")
        }
        if (g.sourceLabel.isNotBlank() && g.sourceLabel != CageIdentity.display(origin))
            return@map review.copy(blocked = "原笼显示号已经变化，请重新导出")
        val pups = linked[row.litterId].orEmpty()
        if (detailSource(sheet, index, litter, pups) != g.source || g.source.pending <= 0)
            return@map review.copy(blocked = "原窝数量、亲本或建卡记录已变化，请重新导出")
        val numbers = g.males + g.females
        require(numbers.all(::singlePupNumber)) { "请一行只填一个编号" }
        val used = pups.map { toeKey(it.toeId) }.toMutableSet()
        val repeated = numbers.any { !used.add(toeKey(it)) }
        val parent = listOf(litter.damId, litter.sireId).firstNotNullOfOrNull { id ->
            mice.firstOrNull { id.isNotBlank() && it.id == id && it.strain.isNotBlank() }
        }
        review.copy(litter = litter.copy(zone = origin.zone, weanedCount = pups.size), origin = origin,
            strain = parent?.strain.orEmpty(), strainId = parent?.strainId.orEmpty(), repeated = repeated,
            routes = resolveRoutes(g, origin, targets))
    }
}

fun singlePupNumber(value: String) = value.matches(Regex("""[\p{L}\p{N}_]+(?:-[\p{L}\p{N}_]+)*""")) &&
    !value.matches(Regex("""[0-9]+-[0-9]+""")) && value.length <= 64

// Positive correction = previously undercounted. The three pending reasons
// remain in the litter and are never added to its cumulative deaths.
data class Distribution(
    val deaths: Int = 0, val correction: Int = 0, val later: Int = 0, val unknown: Int = 0,
    val other: Int = 0, val explanation: String = "", val wholeDeath: Boolean = false,
    val separateIds: Boolean = false
) {
    val remaining get() = later + unknown + other
    fun problem(review: DetailReview): String? {
        val g = review.group
        if (review.blocked.isNotEmpty()) return review.blocked
        if (listOf(deaths, later, unknown, other).any { it !in 0..1000 } || correction !in -1000..1000)
            return "请填写有效的整数数量"
        if (g.source.pending + correction != g.total + deaths + remaining)
            return "原数量加修正应等于建卡、死亡和保留之和"
        if (requireNotNull(review.litter).birthCount.toLong() + correction !in 1L..1000L)
            return "修正后出生总数应在 1 至 1000 之间"
        if ((other > 0 || correction != 0) && explanation.isBlank()) return "请写明登记错误或其他原因"
        if (g.blank && deaths == 0 && correction == 0 && remaining == 0) return "空窝默认跳过"
        if (wholeDeath != (g.total == 0 && deaths > 0 && remaining == 0)) return "请单独核实全部剩余幼鼠死亡"
        if (review.repeated && !separateIds) return "请确认同窝重号对应不同个体"
        return null
    }
    fun summary() = "死亡 $deaths，登记修正 $correction，暂未离乳 $later，待核实 $unknown，其他保留 $other"
}

data class DetailDecision(
    val review: DetailReview, val distribution: Distribution = Distribution(),
    val confirmed: Boolean = false,
    val destinations: List<Cage?> = review.routes.map { it.cage }
) {
    fun check(cages: List<Cage>) {
        val problem = distribution.problem(review)
        require(problem == null) { problem.orEmpty() }
        require(confirmed || (!review.needsReview && distribution == Distribution())) { "异常窝须逐窝确认" }
        require(destinations.size == review.group.total && destinations.size == review.routes.size)
        destinations.forEach { cage ->
            require(cage != null && cage.zone == review.origin?.zone &&
                cages.singleOrNull { it.id.equals(cage.id, true) } == cage) { "目标笼位缺失或已变化" }
        }
    }
}
