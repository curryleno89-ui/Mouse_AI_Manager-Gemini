package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenotypeSheetParserTest {
    @Test
    fun parsesGeneBlocksAndExpandsInclusiveRanges() {
        val parsed = GenotypeSheetParser.parseGenotypeSheet(
            "*ErbB4\n+/+: 544, 545\nF/+: 546-548",
            toePadWidth = 4
        )

        assertEquals(listOf("ErbB4"), parsed.genes.map { it.rawGene })
        assertEquals(listOf("0544", "0545", "0546", "0547", "0548"), parsed.mice.map { it.toeId })
        assertEquals("ErbB4: +/+", parsed.mice.first().combinedGenotype)
        assertEquals("ErbB4: F/+", parsed.mice.last().combinedGenotype)
        assertTrue(parsed.warnings.isEmpty())
    }

    @Test
    fun cullMarkersAreIncludedInPreviewButRemainPendingDisposition() {
        val parsed = GenotypeSheetParser.parseGenotypeSheet("*ErbB4\n处死: 561")

        assertEquals(setOf("561"), parsed.cullIds)
        assertTrue(parsed.mice.single().isCull)
        assertEquals("待处置", parsed.rows.single().status)
    }

    @Test
    fun parsesMultipleGeneBlocksForTheSameMouse() {
        val parsed = GenotypeSheetParser.parseGenotypeSheet(
            "*ErbB4\nF/F: 101\n*Villin-Cre\nCre+: 101"
        )

        assertEquals(1, parsed.mice.size)
        assertEquals("ErbB4: F/F；Villin-Cre: Cre+", parsed.mice.single().combinedGenotype)
    }

    @Test
    fun malformedLinesProduceWarningsWithoutInventingMouseRows() {
        val parsed = GenotypeSheetParser.parseGenotypeSheet("not a genotype row\n*ErbB4\n+/+: none")

        assertTrue(parsed.mice.isEmpty())
        assertEquals(2, parsed.warnings.size)
    }
}
