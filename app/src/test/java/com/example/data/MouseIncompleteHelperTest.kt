package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MouseIncompleteHelperTest {

    @Test
    fun reportsOnlyMissingProfileFieldsForEachMouse() {
        val mouse = Mouse(
            id = "M-2026-000001",
            toeId = "653",
            gender = MouseGender.UNKNOWN,
            genotype = "待鉴定",
            cageId = "待分笼",
            litterId = ""
        )

        val fields = MouseIncompleteHelper.getIncompleteFields(mouse)

        assertEquals(
            setOf("gender", "genotype", "litterId", "cageId"),
            fields.map { it.key }.toSet()
        )
    }

    @Test
    fun completeMouseHasNoIncompleteFields() {
        val mouse = Mouse(
            id = "M-2026-000002",
            toeId = "654",
            gender = MouseGender.M,
            genotype = "ErbB4-flox F/F",
            cageId = "A1",
            litterId = "L2601"
        )

        assertTrue(MouseIncompleteHelper.getIncompleteFields(mouse).isEmpty())
    }

    @Test
    fun statisticsExcludeNonAliveMiceAndCountEachMissingCategory() {
        val mice = listOf(
            Mouse(id = "M-2026-000001", gender = MouseGender.UNKNOWN),
            Mouse(
                id = "M-2026-000002",
                gender = MouseGender.F,
                genotype = "WT",
                cageId = "A1",
                litterId = "L2601"
            ),
            Mouse(id = "M-2026-000003", status = MouseStatus.DEAD)
        )

        val stats = MouseIncompleteHelper.getStats(mice)

        assertEquals(1, stats.totalIncomplete)
        assertEquals(1, stats.missingGender)
        assertEquals(1, stats.missingGenotype)
        assertEquals(1, stats.missingLitter)
        assertEquals(1, stats.unassignedCage)
        assertEquals(listOf("M-2026-000001"), stats.incompleteMice.map { it.id })
    }

    @Test
    fun duplicateToeDetectionIgnoresCaseAndBlankIdentifiers() {
        val mice = listOf(
            Mouse(id = "1", toeId = "653"),
            Mouse(id = "2", toeId = " 653 "),
            Mouse(id = "3", toeId = ""),
            Mouse(id = "4", toeId = "654")
        )

        val duplicates = computeDuplicateToeKeys(mice)

        assertEquals(setOf("653"), duplicates)
        assertTrue(isDuplicateToeMouse(mice[0], duplicates))
        assertTrue(isDuplicateToeMouse(mice[1], duplicates))
        assertFalse(isDuplicateToeMouse(mice[2], duplicates))
        assertFalse(isDuplicateToeMouse(mice[3], duplicates))
    }

    @Test
    fun primaryLabelUsesToeIdOrUnnumberedFallback() {
        assertEquals("653", mousePrimaryLabel(Mouse(id = "1", toeId = "653")))
        assertEquals("未编号", mousePrimaryLabel(Mouse(id = "2", toeId = "")))
    }
}
