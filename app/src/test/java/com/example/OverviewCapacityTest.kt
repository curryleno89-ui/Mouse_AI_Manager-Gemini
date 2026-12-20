package com.example

import com.example.data.Cage
import com.example.data.ColonySnapshot
import com.example.data.FacilityRack
import com.example.data.FacilityZone
import com.example.data.Mouse
import com.example.data.MouseStatus
import com.example.data.OverviewSummaryHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewCapacityTest {

    @Test
    fun completeCapacityComputesRealTotalAndUsageRatio() {
        val colony = ColonySnapshot(
            zones = listOf(FacilityZone(id = "z1", name = "SPF 一区")),
            racks = listOf(
                FacilityRack(id = "r1", code = "1", zone = "SPF 一区", capacity = 40),
                FacilityRack(id = "r2", code = "2", zone = "SPF 一区", capacity = 60)
            ),
            cages = List(25) { idx ->
                Cage(id = "C$idx", zone = "SPF 一区", rackCode = if (idx < 15) "1" else "2")
            },
            mice = listOf(Mouse(id = "M-1", status = MouseStatus.ALIVE, zone = "SPF 一区"))
        )

        val summary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "SPF 一区")
        assertTrue(summary.isCapacityComplete)
        assertEquals(2, summary.rackCount)
        assertEquals(25, summary.usedCages)
        assertEquals(100, summary.totalCapacity)
        assertEquals(0.25f, summary.usageRatio!!, 0.0001f)
        assertNull(summary.capacityWarning)
    }

    @Test
    fun noRacksInScopeReportsIncompleteCapacityWithoutFakeRatio() {
        val colony = ColonySnapshot(
            zones = listOf(FacilityZone(id = "z1", name = "SPF 一区")),
            racks = emptyList(),
            cages = listOf(Cage(id = "E1", zone = "SPF 一区", rackCode = "1"))
        )

        val summary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "SPF 一区")
        assertFalse(summary.isCapacityComplete)
        assertEquals(0, summary.rackCount)
        assertEquals(1, summary.usedCages)
        assertNull(summary.totalCapacity)
        assertNull(summary.usageRatio)
        assertEquals(OverviewSummaryHelper.INCOMPLETE_CAPACITY_WARNING, summary.capacityWarning)
    }

    @Test
    fun zeroOrNegativeRackCapacityReportsIncompleteCapacity() {
        val colony = ColonySnapshot(
            zones = listOf(FacilityZone(id = "z1", name = "SPF 一区")),
            racks = listOf(
                FacilityRack(id = "r1", code = "1", zone = "SPF 一区", capacity = 40),
                FacilityRack(id = "r2", code = "2", zone = "SPF 一区", capacity = 0)
            ),
            cages = listOf(
                Cage(id = "E1", zone = "SPF 一区", rackCode = "1"),
                Cage(id = "A1", zone = "SPF 一区", rackCode = "2")
            )
        )

        val summary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "SPF 一区")
        assertFalse(summary.isCapacityComplete)
        assertNull(summary.totalCapacity)
        assertNull(summary.usageRatio)
        assertEquals(OverviewSummaryHelper.INCOMPLETE_CAPACITY_WARNING, summary.capacityWarning)
    }

    @Test
    fun unassignedCageOrUnknownRackReportsIncompleteCapacity() {
        val colony = ColonySnapshot(
            zones = listOf(FacilityZone(id = "z1", name = "SPF 一区")),
            racks = listOf(
                FacilityRack(id = "r1", code = "1", zone = "SPF 一区", capacity = 40)
            ),
            cages = listOf(
                Cage(id = "E1", zone = "SPF 一区", rackCode = "1"),
                Cage(id = "ORPHAN", zone = "SPF 一区", rackCode = "")
            )
        )

        val summary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "SPF 一区")
        assertFalse(summary.isCapacityComplete)
        assertEquals(2, summary.usedCages)
        assertNull(summary.totalCapacity)
        assertNull(summary.usageRatio)
        assertEquals(OverviewSummaryHelper.INCOMPLETE_CAPACITY_WARNING, summary.capacityWarning)
    }

    @Test
    fun emptyCagesWithConfiguredRacksReportsZeroUsage() {
        val colony = ColonySnapshot(
            zones = listOf(FacilityZone(id = "z1", name = "SPF 一区")),
            racks = listOf(FacilityRack(id = "r1", code = "1", zone = "SPF 一区", capacity = 28)),
            cages = emptyList()
        )

        val summary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "SPF 一区")
        assertTrue(summary.isCapacityComplete)
        assertEquals(28, summary.totalCapacity)
        assertEquals(0, summary.usedCages)
        assertEquals(0f, summary.usageRatio!!, 0.0001f)
        assertNull(summary.capacityWarning)
    }

    @Test
    fun allZonesReportsIncompleteCapacityWhenAnyActiveZoneRackIsMissingOrZero() {
        val colony = ColonySnapshot(
            zones = listOf(
                FacilityZone(id = "z1", name = "SPF 一区"),
                FacilityZone(id = "z2", name = "SPF 二区")
            ),
            racks = listOf(
                FacilityRack(id = "r1", code = "1", zone = "SPF 一区", capacity = 40),
                FacilityRack(id = "r2", code = "1", zone = "SPF 二区", capacity = 0)
            ),
            cages = listOf(
                Cage(id = "E1", zone = "SPF 一区", rackCode = "1"),
                Cage(id = "B1", zone = "SPF 二区", rackCode = "1")
            )
        )

        val zone1Only = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "SPF 一区")
        assertTrue(zone1Only.isCapacityComplete)
        assertEquals(40, zone1Only.totalCapacity)

        val allZones = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "全部分区")
        assertFalse(allZones.isCapacityComplete)
        assertNull(allZones.totalCapacity)
        assertNull(allZones.usageRatio)
        assertEquals(OverviewSummaryHelper.INCOMPLETE_CAPACITY_WARNING, allZones.capacityWarning)
    }
}
