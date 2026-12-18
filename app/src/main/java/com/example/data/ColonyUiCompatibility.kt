package com.example.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Compatibility helpers used by the existing Compose screens.
 *
 * These functions are deliberately derived from persisted domain values; they do not
 * introduce a second source of truth or mutate colony records.
 */
object LitterStatus {
    const val UNWEANED = "哺乳中"
    const val PARTIAL = "部分离乳"
    const val COMPLETE = "已离乳"
    const val TERMINATED = "已终止"
}

fun ageInDays(date: String, today: LocalDate = LocalDate.now()): Long? {
    val normalized = normalizeDateInput(date) ?: return null
    val birth = runCatching { LocalDate.parse(normalized) }.getOrNull() ?: return null
    return ChronoUnit.DAYS.between(birth, today).coerceAtLeast(0)
}

fun todayIso(): String = LocalDate.now().toString()

fun normalizeLitterId(value: String): String =
    value.trim().uppercase().replace(Regex("\\s+"), "")

fun litterLabel(value: String): String =
    normalizeLitterId(value).ifBlank { "未编号窝" }

fun nextMouseSerial(mice: List<Mouse>): Int {
    val largest = mice.mapNotNull { mouse ->
        mouse.toeId.trim().toIntOrNull()
    }.maxOrNull() ?: 0
    return largest + 1
}

/** Natural ordering keeps numeric portions of cage and mouse identifiers numeric. */
fun naturalCompare(left: String, right: String): Int {
    val a = Regex("\\d+|\\D+").findAll(left.lowercase()).map { it.value }.toList()
    val b = Regex("\\d+|\\D+").findAll(right.lowercase()).map { it.value }.toList()
    for (index in 0 until minOf(a.size, b.size)) {
        val x = a[index]
        val y = b[index]
        val comparison = if (x.all(Char::isDigit) && y.all(Char::isDigit)) {
            x.toBigIntegerOrNull()?.compareTo(y.toBigIntegerOrNull() ?: BigIntegerZero) ?: x.compareTo(y)
        } else x.compareTo(y)
        if (comparison != 0) return comparison
    }
    return a.size.compareTo(b.size)
}

private val BigIntegerZero = java.math.BigInteger.ZERO
