package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CageLayoutHelperTest {
    @Test
    fun doesNotInventRoomGeometryWhenNoLayoutCatalogueExists() {
        assertNull(CageLayoutHelper.getRoomLayout("未知鼠房"))
        assertEquals(emptyList<String>(), CageLayoutHelper.rackGroupLetters("未知鼠房", "1"))
        assertNull(CageLayoutHelper.buildRackGrid("未知鼠房", "1"))
    }

    @Test
    fun selectsMostCommonNonBlankStrainDeterministically() {
        val mice = listOf(
            Mouse(id = "m1", strain = "C57BL/6J"),
            Mouse(id = "m2", strain = " BALB/c "),
            Mouse(id = "m3", strain = "C57BL/6J"),
            Mouse(id = "m4", strain = "")
        )
        assertEquals("C57BL/6J", CageLayoutHelper.dominantStrain(mice))
    }

    @Test
    fun returnsBlankStrainWhenNoMouseHasOne() {
        assertEquals("", CageLayoutHelper.dominantStrain(listOf(Mouse(id = "m1"))))
    }
}
