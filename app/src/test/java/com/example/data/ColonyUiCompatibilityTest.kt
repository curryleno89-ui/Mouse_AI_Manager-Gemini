package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ColonyUiCompatibilityTest {
    @Test
    fun ageInDaysNormalizesSupportedDateFormats() {
        assertEquals(9L, ageInDays("2026/12/10", LocalDate.parse("2026-12-19")))
        assertNull(ageInDays("not-a-date", LocalDate.parse("2026-12-19")))
    }

    @Test
    fun litterIdsAreNormalizedForComparison() {
        assertEquals("L262", normalizeLitterId(" l 262 "))
        assertEquals("L262", litterLabel("l262").uppercase())
    }

    @Test
    fun naturalCompareOrdersNumericSegmentsNumerically() {
        assertEquals(-1, naturalCompare("E2", "E10"))
        assertEquals(0, naturalCompare("B06", "b06"))
    }

    @Test
    fun nextMouseSerialUsesLargestNumericToeId() {
        val mice = listOf(
            Mouse(id = "M-2026-000001", toeId = "004"),
            Mouse(id = "M-2026-000002", toeId = "12"),
            Mouse(id = "M-2026-000003", toeId = "not-number")
        )
        assertEquals(13, nextMouseSerial(mice))
    }
}
