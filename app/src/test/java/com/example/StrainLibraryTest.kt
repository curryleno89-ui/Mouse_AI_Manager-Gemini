package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.components.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StrainLibraryTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun sharedNamesAndIndependentNestinEntries() {
        val rows = StrainLibrary(context).records
        val center = rows.enabledIn(setOf("zone_ac"))
        assertEquals(31, center.size)
        assertTrue(center.containsAll(listOf("Nestin-Cre", "Nestin-CreER")))
        assertEquals(listOf("ErbB4-flox", "Villin-Cre"), rows.enabledIn(setOf("zone_ac", "zone_104")))
        assertTrue(rows.single { it.name == "SKO" }.loci.isEmpty())
        assertTrue(rows.none { it.genotypes.isNotEmpty() })
        assertTrue(rows.enabledIn(setOf("other")).isEmpty())
    }

    @Test fun customCombinationRoundTripAndDisable() {
        val lib = StrainLibrary(context)
        val item = StrainRecord("组合", setOf("zone_ac"), loci = setOf("a", "b"), genotypes = setOf("A", "B"))
        lib.save(item)
        val backup = lib.exportText()
        lib.save(item.copy(rooms = emptySet()))
        assertFalse("组合" in lib.records.enabledIn(setOf("zone_ac")))
        lib.merge(backup)
        assertEquals(item, StrainLibrary(context).records.single { it.name == item.name })
    }

    @Test fun malformedImportIsAtomic() {
        val lib = StrainLibrary(context)
        val before = lib.exportText()
        assertTrue(runCatching { lib.merge("""{"strainOverridesV1":{"a":{"rooms":[],"loci":[],"genotypes":[]},"b":{}}}""") }.isFailure)
        assertEquals(before, lib.exportText())
    }

    @Test fun cageOverridesRoomAndDefaultsStaySeparate() {
        val zones = SeedData.defaultZones()
        val colony = ColonySnapshot(zones = zones, cages = listOf(Cage(id = "C", zone = zones.last().name)))
        val room = colony.entryRoom("@C", zones.first().name)
        assertEquals(zones.last().name, room)
        colony.entryDefaults(context, room).edit().putString("nextToe", "007").apply()
        assertNull(colony.entryDefaults(context, zones.first().name).getString("nextToe", null))
        assertEquals("007", colony.entryDefaults(context, room).getString("nextToe", null))
    }

    @Test fun currentVersionMustBelongToTheSelectedLocus() {
        val methods = listOf(AssayTypeOption.SINGLE_PCR, AssayTypeOption.MULTIPLEX_PCR, AssayTypeOption.TARGET_PLUS_CONTROL)
        for (method in methods) {
            val gene = Gene(id = "g", name = "G", assayType = method.label, currentVersionId = "v")
            val version = GeneAssayVersion(id = "v", geneId = "g", versionLabel = "v2")
            val colony = ColonySnapshot(genes = listOf(gene), geneAssayVersions = listOf(version))
            assertEquals("G · " + method.label + " v2", colony.locusSummary("g"))
            assertEquals("G · 未配置方案", colony.copy(geneAssayVersions = listOf(version.copy(geneId = "other"))).locusSummary("g"))
        }
    }
}
