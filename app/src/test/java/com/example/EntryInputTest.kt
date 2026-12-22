package com.example

import com.example.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EntryInputTest {
    private val now = LocalDate.of(2026, 12, 22)

    @Test fun quickBirthPreviewAndP0() {
        val p = requireNotNull(EntryInput.birth("7", "2", "1214", now))
        assertEquals(7, p.count)
        assertEquals(LocalDate.of(2026, 12, 14), p.registered)
        assertEquals(LocalDate.of(2026, 12, 12), p.birth)
        assertEquals(p.registered, EntryInput.birth("7", "0", "1214", now)?.birth)
    }

    @Test fun crossYearAndInvalidInputs() {
        val jan = LocalDate.of(2027, 1, 2)
        assertEquals(LocalDate.of(2026, 12, 30), EntryInput.birth("6", "3", "0102", jan)?.birth)
        assertEquals(LocalDate.of(2026, 12, 31), EntryInput.date("1231", jan))
        assertNull(EntryInput.date("2026-12-23", now))
        assertNull(EntryInput.date("0230", now))
        assertNull(EntryInput.date("0229", LocalDate.of(2024, 1, 1)))
        assertEquals(LocalDate.of(2024, 2, 29), EntryInput.date("0229", LocalDate.of(2024, 3, 1)))
        assertNull(EntryInput.birth("0", "2", "1214", now))
        assertNull(EntryInput.birth("7", "-1", "1214", now))
    }

    @Test fun batchModesAndNextToe() {
        assertEquals(listOf("009", "010", "011"), EntryInput.batch("009", "3", false))
        assertEquals(listOf("009", "010", "011"), EntryInput.batch("009", "011", true))
        assertEquals(listOf("", ""), EntryInput.batch("", "2", false))
        assertNull(EntryInput.batch("10", "9", true))
        assertNull(EntryInput.batch("1", "51", false))
        assertNull(EntryInput.batch(Long.MAX_VALUE.toString(), "2", false))
        assertEquals("010", EntryInput.nextToe("009"))
    }

    @Test fun duplicatesAreScopedToZoneAndAlive() {
        val a = Mouse(id = "A", toeId = "0542", zone = "room1")
        val b = a.copy(id = "B", toeId = "542")
        val c = b.copy(id = "C", zone = "room2")
        assertEquals(setOf("A", "B"), computeZoneDuplicateMouseIds(listOf(a,b,c)))
        assertTrue(computeZoneDuplicateMouseIds(listOf(a,c)).isEmpty())
        assertTrue(computeZoneDuplicateMouseIds(listOf(a,b.copy(status = MouseStatus.DEAD),c)).isEmpty())
    }
}
