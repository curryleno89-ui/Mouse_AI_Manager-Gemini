package com.example

import com.example.data.Cage
import com.example.data.CageType
import com.example.data.ColonySnapshot
import com.example.data.FacilityRack
import com.example.data.FacilityZone
import com.example.data.Litter
import com.example.data.Mouse
import com.example.data.MouseStatus
import com.example.data.OverviewSummaryHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewZoneTest {

    private fun buildMultiZoneColony(): ColonySnapshot {
        return ColonySnapshot(
            zones = listOf(
                FacilityZone(id = "z1", name = "104副楼二楼鼠房", code = "104F2"),
                FacilityZone(id = "z2", name = "动物中心", code = "AC")
            ),
            racks = listOf(
                FacilityRack(id = "r1", code = "1", zone = "104副楼二楼鼠房", capacity = 28),
                FacilityRack(id = "r2", code = "2", zone = "104副楼二楼鼠房", capacity = 28),
                FacilityRack(id = "r3", code = "1", zone = "动物中心", capacity = 40),
                // Invalid/archived zone rack should not be included in active all-zone totals
                FacilityRack(id = "r_old", code = "9", zone = "已停用分区", capacity = 20)
            ),
            cages = listOf(
                Cage(id = "E1", type = CageType.BREEDING, zone = "104副楼二楼鼠房", rackCode = "1"),
                Cage(id = "E2", type = CageType.NORMAL, zone = "104副楼二楼鼠房", rackCode = "1"),
                Cage(id = "1A1", type = CageType.BREEDING, zone = "动物中心", rackCode = "1"),
                Cage(id = "OLD1", type = CageType.BREEDING, zone = "已停用分区", rackCode = "9")
            ),
            mice = listOf(
                Mouse(id = "M-1", status = MouseStatus.ALIVE, genotype = "待鉴定", cageId = "E1"),
                Mouse(id = "M-2", status = MouseStatus.BREEDING, genotype = "F/F", cageId = "E2"),
                Mouse(id = "M-3", status = MouseStatus.DEAD, genotype = "待鉴定", cageId = "E1"),
                Mouse(id = "M-4", status = MouseStatus.EUTHANIZED, genotype = "待鉴定", cageId = "E1"),
                Mouse(id = "M-5", status = MouseStatus.ALIVE, genotype = "F/+", cageId = "1A1"),
                Mouse(id = "M-6", status = MouseStatus.ALIVE, genotype = "待鉴定", cageId = "OLD1")
            ),
            litters = listOf(
                Litter(id = "L1", cageId = "E1", birthCount = 5, weanedCount = 0, deadCount = 0, zone = "104副楼二楼鼠房"),
                Litter(id = "L2", cageId = "E2", birthCount = 4, weanedCount = 4, deadCount = 0, zone = "104副楼二楼鼠房"),
                Litter(id = "L3", cageId = "1A1", birthCount = 6, weanedCount = 1, deadCount = 0, zone = "动物中心")
            )
        )
    }

    @Test
    fun specificZoneFiltersAllZoneAndKpiMetricsToSelectedZone() {
        val colony = buildMultiZoneColony()

        val zoneSummary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "104副楼二楼鼠房")
        assertFalse(zoneSummary.isAllZones)
        assertEquals("104副楼二楼鼠房", zoneSummary.selectedZoneLabel)
        assertEquals("当前分区", zoneSummary.badgeLabel)
        assertEquals(2, zoneSummary.rackCount)
        assertEquals(2, zoneSummary.usedCages)
        assertEquals(2, zoneSummary.aliveMiceCount)

        val kpiSummary = OverviewSummaryHelper.computeOverviewKpiSummary(colony, "104副楼二楼鼠房")
        assertEquals(2, kpiSummary.aliveMice)
        assertEquals(1, kpiSummary.breedingCages)
        assertEquals(1, kpiSummary.unweanedLitters)
        assertEquals(1, kpiSummary.pendingGenotypes)

        val zone2Summary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "动物中心")
        assertEquals(1, zone2Summary.rackCount)
        assertEquals(1, zone2Summary.usedCages)
        assertEquals(1, zone2Summary.aliveMiceCount)
    }

    @Test
    fun allZonesAggregatesValidZonesAndExcludesDeadSacrificedAndInactiveZones() {
        val colony = buildMultiZoneColony()

        val zoneSummary = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "全部分区")
        assertTrue(zoneSummary.isAllZones)
        assertEquals("全部分区", zoneSummary.selectedZoneLabel)
        assertEquals("全部分区", zoneSummary.badgeLabel)
        assertEquals(3, zoneSummary.rackCount)
        assertEquals(3, zoneSummary.usedCages)
        assertEquals(3, zoneSummary.aliveMiceCount)

        val kpiSummary = OverviewSummaryHelper.computeOverviewKpiSummary(colony, "全部分区")
        assertEquals(3, kpiSummary.aliveMice)
        assertEquals(2, kpiSummary.breedingCages)
        assertEquals(2, kpiSummary.unweanedLitters)
        assertEquals(1, kpiSummary.pendingGenotypes)
    }
}
