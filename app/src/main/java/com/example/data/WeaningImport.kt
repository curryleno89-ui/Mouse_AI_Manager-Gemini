package com.example.data

data class CardGroup(val gender: String, val cage: Cage, val numbers: List<String>)
data class CardRow(val index: Int, val litter: Litter, val groups: List<CardGroup>, val strain: String)
data class CardImport(val sheetId: String, val cells: List<List<String>>, val rows: List<CardRow>) {
    val count get() = rows.sumOf { row -> row.groups.sumOf { it.numbers.size } }
}

fun prepareCards(sheet: WeaningSheet, cells: List<List<String>>, cages: List<Cage>, litters: List<Litter>, mice: List<Mouse>): CardImport {
    require(cells.size == sheet.rows.size) { "记录表行数不符" }
    val existing = mice.groupingBy { normalizeLitterId(it.litterId) }.eachCount()
    val result = cells.mapIndexedNotNull { i, line ->
        val prefix = litterLabel(sheet.rows[i].litterId) + "（表第" + (i+4) + "行）"
        val original = sheet.rows[i]
        require(line.size == 6 && line[0] == litterLabel(original.litterId) && line[1] == original.position) {
            prefix + "窝号或原笼与保存时不同，请勿调换行序"
        }
        if (line.drop(2).all { it.isBlank() }) return@mapIndexedNotNull null
        require(i !in sheet.receipts) { prefix + "此窝已建卡，请留空已完成行" }
        val litter = requireNotNull(litters.singleOrNull { normalizeLitterId(it.id) == original.litterId }) { prefix + "原窝不存在或不唯一" }
        val origin = requireNotNull(cages.singleOrNull { it.id == original.cageId }) { prefix + "原笼不存在" }
        require(original.zone.isBlank() || origin.zone == original.zone) { prefix + "屏障分区已变化" }
        require(litter.birthDate == original.birth && litter.cageId == origin.id && sheetPosition(origin) == original.position) { prefix + "原窝或笼位已变化" }
        val local = cages.filter { it.zone == origin.zone }
        fun groups(offset: Int, sex: String): List<CardGroup> {
            if (line[offset].isBlank() && line[offset+1].isBlank()) return emptyList()
            fun split(raw: String) = raw.split(';','；').map { it.trim() }
            val targets = split(line[offset])
            val ranges = split(line[offset+1])
            require(targets.size == ranges.size) { prefix + "笼位与编号分组数量不一致" }
            return targets.mapIndexed { j, target ->
                val matches = local.filter {
                    sheetPosition(it).equals(target, true) || CageIdentity.normalizeLabel(CageIdentity.display(it)) == CageIdentity.normalizeLabel(target)
                }
                val cage = requireNotNull(matches.singleOrNull()?.takeIf { target.isNotBlank() }) {
                    prefix + "同分区目标笼「$target」不存在或重名，请填写架-列-行"
                }
                val numbers = sheetNumbers(ranges[j])
                require(!numbers.isNullOrEmpty()) { prefix + "请核对编号范围「" + ranges[j] + "」" }
                CardGroup(sex, cage, numbers)
            }
        }
        val groups = groups(2, MouseGender.M) + groups(4, MouseGender.F)
        val remaining = litter.birthCount - litter.deadCount - (existing[original.litterId] ?: 0)
        require(groups.sumOf { it.numbers.size } in 1..remaining) { prefix + "超出剩余可建卡数量 $remaining" }
        val strain = mice.firstOrNull { it.id == litter.damId || it.id == litter.sireId }?.strain.orEmpty()
        CardRow(i, litter.copy(zone = origin.zone, weanedCount = 0), groups, strain)
    }
    require(result.isNotEmpty()) { "未填写任何笼位和编号，未建卡" }
    return CardImport(sheet.id, cells, result)
}
