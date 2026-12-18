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
