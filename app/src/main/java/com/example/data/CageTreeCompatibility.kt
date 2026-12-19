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

object DataCenterExporter {

    fun buildCageChangeSheetCsv(sheet: CageChangeSheet): String {
        fun cell(value: Any?): String {
            val raw = value?.toString().orEmpty()
            return "\"" + raw.replace("\"", "\"\"") + "\""
        }
        val rows = mutableListOf(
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
