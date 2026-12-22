package com.example.data

import java.util.Locale
import java.util.UUID

/** ID is a persisted reference; label is an editable rack-local physical name. */
object CageIdentity {
    fun newId(): String = "CAGE-" + UUID.randomUUID().toString().uppercase(Locale.ROOT)
    fun explicit(id: String): String = if (id.isBlank() || id == "待分笼" || id.equals("UNASSIGNED", true)) id else "@"+id.removePrefix("@")
    fun display(cage: Cage): String = cage.label.ifBlank { cage.id }
    fun rack(cage: Cage): String = cage.rackCode.ifBlank { CageLayoutHelper.resolvePhysicalRack(display(cage), cage.zone) }
    fun qualified(cage: Cage): String = "${cage.zone} / ${rack(cage)}号架 / ${display(cage)}"
    fun normalizeLabel(input: String): String = input.trim().uppercase(Locale.ROOT).replace(Regex("[’′`]"), "'")
    // Physical coordinates with and without the matching numeric rack prefix
    // describe the same slot (e.g. 1D01 and D1 on rack 1).
    fun slotKey(label: String, rackCode: String): String {
        val normalized = normalizeLabel(label)
        val match = Regex("^([0-9]*)([A-Z]+'?)([0-9]+)$").matchEntire(normalized) ?: return normalized
        val prefix = match.groupValues[1]
        if (prefix.isNotEmpty() && prefix != rackCode) return normalized
        val row = match.groupValues[3].trimStart('0').ifBlank { "0" }
        return match.groupValues[2] + row
    }
    fun sameSlot(a: Cage, b: Cage): Boolean =
        a.zone == b.zone && rack(a).equals(rack(b), true) && slotKey(display(a), rack(a)) == slotKey(display(b), rack(b))

    /** Typed names cannot override a legacy ID with the same label. Picker references are explicit. */
    fun resolve(cages: List<Cage>, raw: String): Cage? {
        val ref = raw.trim()
        if (ref.startsWith("@")) {
            return cages.singleOrNull { it.id.equals(ref.drop(1), true) }
                ?: error("已选笼位不存在，请重新选择")
        }
        val candidates = cages.filter { it.id.equals(ref, true) || normalizeLabel(display(it)) == normalizeLabel(ref) }
        require(candidates.size <= 1) { "笼号 $ref 有多个同名笼位，请按分区和笼架选择" }
        val candidate = candidates.singleOrNull()
        // Once a legacy key is renamed it must not be interpreted as its old
        // physical slot. Only a picker or explicit key may select that cage.
        require(candidate == null || candidate.id.startsWith("CAGE-", true) ||
            normalizeLabel(display(candidate)) == normalizeLabel(ref)) { "旧笼号已改名，请按分区和笼架重新选择" }
        return candidate
    }

    fun slotMatches(cages: List<Cage>, zone: String, rackCode: String, label: String): List<Cage> =
        cages.filter { it.zone == zone && rack(it).equals(rackCode, true) && slotKey(display(it), rackCode) == slotKey(label, rackCode) }

    fun referencePreview(cages: List<Cage>, raw: String): String =
        runCatching { resolve(cages, raw)?.let(::qualified) ?: if (raw.isBlank() || raw == "待分笼") "待分笼" else "新笼号：$raw" }
            .getOrElse { it.message ?: "请选择笼位" }

    fun labelFor(cages: List<Cage>, id: String): String =
        cages.firstOrNull { it.id.equals(id.removePrefix("@"), true) }?.let { cage ->
            if (cages.count { normalizeLabel(display(it)) == normalizeLabel(display(cage)) } > 1) qualified(cage) else display(cage)
        } ?: id
}
