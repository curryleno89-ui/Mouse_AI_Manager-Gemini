package com.example.data

/**
 * Read-only hierarchy consumed by the cage picker:
 * facility zone -> physical rack -> cage.
 *
 * The tree is derived from the existing colony snapshot; it is not a second
 * persisted representation of cage placement.
 */
data class CageTreeNode(
    val id: String,
    val label: String,
    val meta: String = "",
    val children: List<CageTreeNode> = emptyList(),
    val cageId: String? = null
)


data class CageBlock(
    val zone: String,
    val rackNo: String,
    val cageId: String,
    val mice: List<Mouse>,
    val unnumberedCount: Int = 0,
    val litterSummary: String = ""
)

object DataCenterExporter {


    fun buildFlatCsv(mice: List<Mouse>, cages: List<Cage>): String {
        val cageById = cages.associateBy { it.id }
        val rows = mutableListOf<List<Any?>>(
            listOf("内部ID", "剪趾编号", "性别", "基因型", "品系", "出生日期", "分区", "物理笼架", "笼号", "窝号", "状态", "备注")
        )
        mice.sortedWith { a, b -> naturalCompare(a.toeId, b.toeId) }.forEach { mouse ->
            val cage = cageById[mouse.cageId]
            val placement = cage?.let { resolveCagePlacement(it) } ?: CagePlacement()
            rows += listOf(mouse.id, mouse.toeId, mouse.gender.displayName, mouse.genotype, mouse.strain,
                mouse.birthDate, cage?.zone.orEmpty(), placement.rackNo, mouse.cageId,
                mouse.litterId, mouse.status.displayName, mouse.notes)
        }
        return toCsv(rows)
    }

    fun buildCageBlocks(
        mice: List<Mouse>,
        cages: List<Cage>,
        includeEmptyCages: Boolean,
        zoneOrder: List<String>,
        litters: List<Litter>
    ): List<CageBlock> {
        val activeMice = mice.filter { isMouseAlive(it.status) }
        val cagesToExport = if (includeEmptyCages) cages else cages.filter { cage ->
            activeMice.any { it.cageId.equals(cage.id, true) } || litters.any { it.cageId.equals(cage.id, true) && it.getCount() > it.weanedCount }
        }
        return cagesToExport.sortedWith(compareBy<Cage> {
            val order = zoneOrder.indexOf(it.zone)
            if (order < 0) Int.MAX_VALUE else order
        }.thenBy { it.zone }.thenBy { resolveCagePlacement(it).rackNo }.thenBy { it.id })
            .map { cage ->
                val inCage = activeMice.filter { it.cageId.equals(cage.id, true) }
                val unweaned = litters.filter { it.cageId.equals(cage.id, true) && !it.archived }
                    .sumOf { (it.getCount() - it.weanedCount).coerceAtLeast(0) }
                CageBlock(
                    zone = cage.zone, rackNo = resolveCagePlacement(cage).rackNo,
                    cageId = cage.id, mice = inCage,
                    unnumberedCount = unweaned,
                    litterSummary = litters.filter { it.cageId.equals(cage.id, true) && !it.archived }
                        .joinToString("、") { it.id + ":" + (it.getCount() - it.weanedCount).coerceAtLeast(0) }
                )
            }
    }

    fun buildCageBlockCsv(blocks: List<CageBlock>): String {
        val rows = mutableListOf<List<Any?>>(
            listOf("分区", "物理笼架", "笼号", "内部ID", "剪趾编号", "性别", "基因型", "品系", "窝号", "未编号幼鼠数", "窝记录")
        )
        blocks.forEach { block ->
            if (block.mice.isEmpty()) {
                rows += listOf(block.zone, block.rackNo, block.cageId, "", "", "", "", "", "", block.unnumberedCount, block.litterSummary)
            } else {
                block.mice.forEach { mouse ->
                    rows += listOf(block.zone, block.rackNo, block.cageId, mouse.id, mouse.toeId,
                        mouse.gender.displayName, mouse.genotype, mouse.strain, mouse.litterId,
                        block.unnumberedCount, block.litterSummary)
                }
            }
            repeat(block.unnumberedCount.coerceAtMost(100)) { index ->
                rows += listOf(block.zone, block.rackNo, block.cageId, "", "未编号幼鼠 ${index + 1}", "", "待鉴定", "", "", "", block.litterSummary)
            }
        }
        return toCsv(rows)
    }

    fun buildGenotypeRecordsCsv(tests: List<GenotypeTest>, mice: List<Mouse>): String {
        val miceById = mice.associateBy { it.id }
        val rows = mutableListOf<List<Any?>>(
            listOf("内部ID", "剪趾编号", "位点1", "位点2", "组合基因型", "建议", "采样日期", "检测日期", "比对状态", "操作人", "备注")
        )
        tests.forEach { test ->
            val mouse = miceById[test.mouseId]
            rows += listOf(test.mouseId, mouse?.toeId.orEmpty(), test.locus1, test.locus2,
                test.combinedGenotype, test.recommendation, test.samplingDate, test.testDate,
                test.comparisonStatus, test.operator, test.notes)
        }
        return toCsv(rows)
    }

    private fun toCsv(rows: List<List<Any?>>): String = "\uFEFF" + rows.joinToString("\r\n") { row ->
        row.joinToString(",") { value ->
            val text = value?.toString().orEmpty()
            "\"" + text.replace("\"", "\"\"") + "\""
        }
    }

    fun buildCageChangeSheetCsv(sheet: CageChangeSheet): String {
        fun cell(value: Any?): String {
            val raw = value?.toString().orEmpty()
            return "\"" + raw.replace("\"", "\"\"") + "\""
        }
        val rows = mutableListOf<List<Any?>>(
            listOf("笼号", "库内已编号", "库内未编号", "实清成鼠", "实清幼鼠", "提示", "新窝号", "出生只数", "出生日期", "死亡鼠编号", "处理类型", "确认状态")
        )
        sheet.records.forEach { record ->
            rows += listOf(
                record.cageId, record.refNumberedCount, record.refUnnumberedCount,
                record.countedNumbered, record.countedUnnumbered, record.plannedHint,
                record.newLitters, record.birthCount, record.birthDate, record.deathMouseIds,
                record.operation, record.confirm
            )
        }
        return rows.joinToString("\n") { row -> row.joinToString(",") { cell(it) } }
    }

    fun buildCageTree(
        cages: List<Cage>,
        mice: List<Mouse>,
        zones: List<FacilityZone>,
        racks: List<FacilityRack>
    ): List<CageTreeNode> {
        val zoneNames = (zones.map { it.name } + racks.map { it.zone } +
            cages.map { it.zone }).map(String::trim).filter(String::isNotBlank).distinct()
            .sortedWith { a, b -> naturalCompare(a, b) }

        return zoneNames.map { zoneName ->
            val zoneCages = cages.filter { it.zone.equals(zoneName, ignoreCase = true) }
            val rackCodes = (racks.filter { it.zone.equals(zoneName, ignoreCase = true) }.map { it.code } +
                zoneCages.map { it.rackCode.ifBlank { "未分配笼架" } })
                .map(String::trim).filter(String::isNotBlank).distinct()
                .sortedWith { a, b -> naturalCompare(a, b) }

            val rackNodes = rackCodes.map { rackCode ->
                val rack = racks.firstOrNull {
                    it.zone.equals(zoneName, ignoreCase = true) &&
                        it.code.equals(rackCode, ignoreCase = true)
                }
                val rackCages = zoneCages.filter {
                    (it.rackCode.ifBlank { "未分配笼架" }).equals(rackCode, ignoreCase = true)
                }.sortedWith { a, b -> naturalCompare(a.id, b.id) }

                CageTreeNode(
                    id = "zone:$zoneName/rack:$rackCode",
                    label = rack?.name?.ifBlank { rackCode } ?: rackCode,
                    meta = "${rackCages.size} 个笼位",
                    children = rackCages.map { cage ->
                        val activeCount = mice.count {
                            it.cageId.equals(cage.id, ignoreCase = true) &&
                                it.status == MouseStatus.ALIVE
                        }
                        CageTreeNode(
                            id = "cage:${cage.id}",
                            label = cage.id,
                            meta = "$activeCount 只小鼠",
                            cageId = cage.id
                        )
                    }
                )
            }

            CageTreeNode(
                id = "zone:$zoneName",
                label = zoneName,
                meta = "${zoneCages.size} 个笼位",
                children = rackNodes
            )
        }
    }
}


/** Cage categories retained as wire-compatible strings for existing UI and backup data. */
object CageType {
    const val NORMAL = "普通笼"
    const val BREEDING = "繁殖笼"
    const val ISOLATION = "隔离笼"
    const val QUARANTINE = "检疫笼"
    const val OTHER = "其他"
    val ALL: List<String> = listOf(NORMAL, BREEDING, ISOLATION, QUARANTINE, OTHER)
}

data class CagePlacement(val rackNo: String = "", val column: String = "", val row: Int? = null)

/**
 * Resolves an explicit rack assignment first. If absent, recognizes the common
 * physical cage labels such as 1A1 / A1 and returns the numeric rack prefix.
 * Unknown formats remain unassigned rather than being guessed.
 */
fun DataCenterExporter.resolveCagePlacement(cage: Cage): CagePlacement {
    val explicitRack = cage.rackCode.trim()
    if (explicitRack.isNotEmpty()) {
        val match = Regex("""^(\\d+)([A-Z]'?)(\\d+)$""", RegexOption.IGNORE_CASE)
            .matchEntire(cage.id.trim())
        return CagePlacement(
            rackNo = explicitRack,
            column = match?.groupValues?.get(2)?.uppercase().orEmpty(),
            row = match?.groupValues?.get(3)?.toIntOrNull()
        )
    }

    val clean = cage.id.trim().uppercase().replace(Regex("""[’′`"]"""), "'")
    val prefixed = Regex("""^(\\d+)([A-Z]'?)(\\d+)$""").matchEntire(clean)
    if (prefixed != null) {
        return CagePlacement(
            rackNo = prefixed.groupValues[1],
            column = prefixed.groupValues[2],
            row = prefixed.groupValues[3].toIntOrNull()
        )
    }
    val plain = Regex("""^([A-Z]+'?)(\\d+)$""").matchEntire(clean)
    if (plain != null) {
        return CagePlacement(rackNo = "", column = plain.groupValues[1], row = plain.groupValues[2].toIntOrNull())
    }
    return CagePlacement()
}
