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
    val rackColumns: Map<String, List<String>> = emptyMap()
)

data class RackGridDefinition(val title: String)

/**
 * Compatibility helpers used by the cage board. Unknown layouts intentionally
 * return no configured geometry rather than fabricating rack/slot positions.
 */
object CageLayoutHelper {
    fun getRoomLayout(roomName: String): RoomRackLayout? = null

    fun rackGroupLetters(roomName: String, rackNo: String): List<String> =
        getRoomLayout(roomName)?.rackColumns?.get(rackNo).orEmpty()

    fun buildRackGrid(roomName: String, rackNo: String): RackGridDefinition? {
        val layout = getRoomLayout(roomName) ?: return null
        val columns = layout.rackColumns[rackNo].orEmpty()
        if (columns.isEmpty()) return null
        return RackGridDefinition(title = "$roomName · $rackNo 号架")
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
