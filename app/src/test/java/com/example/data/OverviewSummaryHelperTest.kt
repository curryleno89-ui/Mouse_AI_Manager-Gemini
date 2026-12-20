package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OverviewSummaryHelperTest {
    @Test
    fun emptyColonyProducesZeroSummaries() {
        val colony = ColonySnapshot()
        val todo = OverviewSummaryHelper.computeHomeTodoSummary(colony)
        val kpi = OverviewSummaryHelper.computeOverviewKpiSummary(colony, "全部分区")
        val zone = OverviewSummaryHelper.computeZoneOverviewSummary(colony, "全部分区")

        assertEquals(0, todo.dueWeaningCount)
        assertEquals(0, todo.pendingClipCount)
        assertEquals(0, todo.incompleteCount)
        assertTrue(todo.anomalies.isEmpty())
        assertEquals(0, kpi.aliveMice)
        assertEquals(0, zone.usedCages)
    }

    @Test
    fun weaningTodoRequiresEighteenDaysAndUnweanedSurvivors() {
        val due = Litter(
            id = "L1", cageId = "C1", birthCount = 4,
            birthDate = LocalDate.now().minusDays(18).toString(), weanedCount = 0
        )
        val tooYoung = due.copy(id = "L2", birthDate = LocalDate.now().minusDays(17).toString())
        val completed = due.copy(id = "L3", weanedCount = 4)
        val archived = due.copy(id = "L4", archived = true)

        val result = OverviewSummaryHelper.computeHomeTodoSummary(
            ColonySnapshot(litters = listOf(due, tooYoung, completed, archived))
        )

        assertEquals(1, result.dueWeaningCount)
    }

    @Test
    fun pendingClipSamplesAreCountedOncePerMouse() {
        val samples = listOf(
            GenotypingSample("S1", "B1", "M1", 1, clipStatus = "待采样"),
            GenotypingSample("S2", "B2", "M1", 1, clipStatus = "待剪尾"),
            GenotypingSample("S3", "B2", "M2", 2, clipStatus = "已采样")
        )
        val result = OverviewSummaryHelper.computeHomeTodoSummary(
            ColonySnapshot(genotypingSamples = samples)
        )
        assertEquals(1, result.pendingClipCount)
    }

    @Test
    fun zoneSummaryUsesRackCapacityAndCountsOccupiedCages() {
        val zone = FacilityZone(id = "Z1", name = "实验区", code = "Z1")
        val racks = listOf(
            FacilityRack(id = "R1", code = "R1", zone = "实验区", capacity = 10),
            FacilityRack(id = "R2", code = "R2", zone = "实验区", capacity = 5)
        )
        val cages = listOf(
            Cage(id = "C1", rackCode = "R1"),
            Cage(id = "C2", rackCode = "R2")
        )
        val mice = listOf(
            Mouse(id = "M1", cageId = "C1", status = MouseStatus.ALIVE),
            Mouse(id = "M2", cageId = "C2", status = MouseStatus.ALIVE),
            Mouse(id = "M3", cageId = "C2", status = MouseStatus.DEAD)
        )

        val result = OverviewSummaryHelper.computeZoneOverviewSummary(
            ColonySnapshot(mice = mice, cages = cages, racks = racks, zones = listOf(zone)),
            "实验区"
        )

        assertEquals(15, result.totalCapacity)
        assertEquals(2, result.usedCages)
        assertEquals(2, result.rackCount)
        assertEquals(2, result.aliveMiceCount)
        assertEquals(2f / 15f, result.usageRatio, 0.0001f)
        assertFalse(result.capacityWarning)
    }

    @Test
    fun duplicateToeIdComparisonIgnoresCaseAndWhitespace() {
        val mice = listOf(
            Mouse(id = "M1", toeId = " a-01 "),
            Mouse(id = "M2", toeId = "A-01")
        )
        val result = OverviewSummaryHelper.computeHomeTodoSummary(ColonySnapshot(mice = mice))
        assertEquals(listOf("A-01"), result.anomalies.single().duplicateToeIds)
    }

    @Test
    fun duplicateToeIdIsReportedAsAnomaly() {
        val mice = listOf(
            Mouse(id = "M1", toeId = " A-01 "),
            Mouse(id = "M2", toeId = "A-01")
        )
        val result = OverviewSummaryHelper.computeHomeTodoSummary(ColonySnapshot(mice = mice))
        assertEquals(1, result.anomalies.size)
        assertEquals(LabAnomalyType.DUPLICATE_TOE_ID, result.anomalies.single().type)
        assertEquals(listOf("A-01"), result.anomalies.single().duplicateToeIds)
    }
}
