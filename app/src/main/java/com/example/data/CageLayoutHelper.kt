package com.example.data

/**
 * Optional legacy rack-layout metadata.
 *
 * No room geometry is hard-coded here: the repository currently has no
 * authoritative room-layout catalogue. Callers can safely fall back to
 * occupied cage coordinates until such metadata is configured.
 */
data class RoomRackLayout(
    val prefixed: Boolean = false,
    val racks: Map<String, List<String>> = emptyMap(),
    val rackColumns: Map<String, List<String>> = emptyMap(),
    val slots: Map<String, List<String>> = emptyMap()
)

data class RackGridDefinition(
    val title: String,
    val colCount: Int = 0,
    val rowCount: Int = 0,
    private val columns: List<String> = emptyList()
) {
    fun slotLabel(columnIndex: Int, rowIndex: Int): String {
        val column = columns.getOrNull(columnIndex).orEmpty()
        return if (column.isBlank()) "" else column + (rowIndex + 1)
    }
}

/**
 * Compatibility helpers used by the cage board. Unknown layouts intentionally
 * return no configured geometry rather than fabricating rack/slot positions.
 */
object CageLayoutHelper {
    fun getRoomLayout(roomName: String): RoomRackLayout? = null

    /**
     * Resolve a physical rack from an entered cage label.
     *
     * Explicit room-layout membership takes precedence. When no layout is
     * configured, only the established numeric-prefix convention (for
     * example 1A4 -> rack 1) is recognized; labels such as A4 remain unknown.
     */
    fun resolvePhysicalRack(cageId: String, roomName: String): String? {
        val clean = cageId.trim().uppercase().replace(Regex("[’′`\\\"]"), "'")
        if (clean.isBlank()) return null

        val layout = getRoomLayout(roomName)
        if (layout != null) {
            val configured = layout.racks.entries.firstOrNull { (_, cageLabels) ->
                cageLabels.any { it.trim().equals(clean, ignoreCase = true) }
            }?.key
            if (!configured.isNullOrBlank()) return configured
        }

        val prefixed = Regex("^(\\\\d+)([A-Z]'?)(\\\\d+)$").matchEntire(clean)
        if (prefixed != null) return prefixed.groupValues[1]
        return null
    }

    fun rackGroupLetters(roomName: String, rackNo: String): List<String> =
        getRoomLayout(roomName)?.rackColumns?.get(rackNo).orEmpty()

    fun buildRackGrid(roomName: String, rackNo: String): RackGridDefinition? {
        val layout = getRoomLayout(roomName) ?: return null
        val columns = layout.rackColumns[rackNo].orEmpty()
        if (columns.isEmpty()) return null
        val rows = layout.slots[rackNo].orEmpty().size
        return RackGridDefinition(
            title = roomName + " · " + rackNo + " 号架",
            colCount = columns.size,
            rowCount = rows,
            columns = columns
        )
    }

    fun dominantStrain(mice: List<Mouse>): String =
        mice.asSequence()
            .map { it.strain.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .firstOrNull()
            ?.key
            .orEmpty()
}
