package com.example.data

import java.time.LocalDate

/** Strict form parsing; never silently clamps invalid dates. MMDD is the most recent
 * occurrence on or before the reference date; use ISO to disambiguate old years. */
object EntryInput {
    fun date(raw: String, reference: LocalDate = LocalDate.now()): LocalDate? {
        val value = raw.trim()
        return runCatching {
            val parsed = if (value.matches(Regex("[0-9]{4}"))) {
                val month = value.substring(0, 2).toInt()
                val day = value.substring(2).toInt()
                val year = if (month > reference.monthValue || (month == reference.monthValue && day > reference.dayOfMonth)) reference.year - 1 else reference.year
                LocalDate.of(year, month, day)
            } else LocalDate.parse(value)
            parsed.takeIf { it <= reference && it.year >= 1900 }
        }.getOrNull()
    }

    data class BirthPreview(val count: Int, val registered: LocalDate, val birth: LocalDate)

    fun birth(count: String, age: String, recorded: String, reference: LocalDate = LocalDate.now()): BirthPreview? {
        val n = count.toIntOrNull()?.takeIf { it in 1..1000 } ?: return null
        val days = age.toLongOrNull()?.takeIf { it in 0..3650 } ?: return null
        val reg = date(recorded, reference) ?: return null
        val birth = reg.minusDays(days).takeIf { it.year >= 1900 } ?: return null
        return BirthPreview(n, reg, birth)
    }

    /** Empty start means unnumbered in count mode. Reject malformed / overflowed ranges. */
    fun batch(start: String, countOrEnd: String, range: Boolean): List<String>? {
        val first = start.trim()
        if (first.isEmpty() && !range) return countOrEnd.toIntOrNull()?.takeIf { it in 1..50 }?.let { List(it) { "" } }
        if (!first.matches(Regex("[0-9]+"))) return null
        val from = first.toLongOrNull() ?: return null
        val n = if (range) {
            val end = countOrEnd.trim().toLongOrNull() ?: return null
            if (end < from || end - from >= 50) return null
            (end - from + 1).toInt()
        } else countOrEnd.toIntOrNull()?.takeIf { it in 1..50 } ?: return null
        if (from > Long.MAX_VALUE - (n - 1)) return null
        return List(n) { (from + it).toString().padStart(first.length, '0') }
    }

    fun nextToe(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.matches(Regex("[0-9]+"))) return ""
        val value = trimmed.toLongOrNull()?.takeIf { it < Long.MAX_VALUE } ?: return ""
        return (value + 1).toString().padStart(trimmed.length, '0')
    }
}
