package com.example

import com.example.data.CageChangeRecord
import com.example.data.CageChangeSheet
import com.example.data.ColonySnapshot
import com.example.data.GenotypeConfirmation
import com.example.data.GenotypeTest
import com.example.data.LabAnomalyType
import com.example.data.Mouse
import com.example.data.MouseStatus
import com.example.data.OverviewSummaryHelper
import com.example.ui.AppRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewExceptionTest {

    @Test
    fun classifiesAllThreeAnomalyTypesWithSourcesRoutesAndExactDuplicateToeIds() {
        val colony = ColonySnapshot(
            mice = listOf(
                Mouse(id = "M-1", toeId = "0542", status = MouseStatus.ALIVE),
                Mouse(id = "M-2", toeId = "0542", status = MouseStatus.BREEDING),
                Mouse(id = "M-3", toeId = "0618", status = MouseStatus.ALIVE),
                Mouse(id = "M-4", toeId = "618", status = MouseStatus.ALIVE),
                // Dead mouse sharing 0999 with one alive mouse must NOT trigger duplicate toe ID
                Mouse(id = "M-5", toeId = "0999", status = MouseStatus.ALIVE),
                Mouse(id = "M-6", toeId = "0999", status = MouseStatus.DEAD)
            ),
            genotypeTests = listOf(
                GenotypeTest(id = "GT-1", mouseId = "M-1", comparisonStatus = "conflict"),
                GenotypeTest(id = "GT-2", mouseId = "M-3", comparisonStatus = "match")
            ),
            genotypeConfirmations = listOf(
                // M-1 overlaps with GT-1 -> deduplicated
                GenotypeConfirmation(id = "GC-1", mouseId = "M-1", hasConflict = true, conflictAccepted = false),
                // M-2 is unaccepted conflict -> counted
                GenotypeConfirmation(id = "GC-2", mouseId = "M-2", hasConflict = true, conflictAccepted = false),
                // Accepted conflict -> excluded
                GenotypeConfirmation(id = "GC-3", mouseId = "M-3", hasConflict = true, conflictAccepted = true)
            ),
            cageChangeSheets = listOf(
                CageChangeSheet(
                    id = "CC-1",
                    status = "confirmed",
                    records = listOf(
                        CageChangeRecord(cageId = "E1", confirm = "异常待跟进", confirmStatus = "异常待跟进"),
                        CageChangeRecord(cageId = "E2", confirm = "已完成", confirmStatus = "异常待跟进"),
                        CageChangeRecord(cageId = "E3", confirm = "异常待跟进", confirmStatus = "异常待跟进")
                    )
                ),
                CageChangeSheet(
                    id = "CC-CANCEL",
                    status = "已取消",
                    records = listOf(
                        CageChangeRecord(cageId = "E4", confirm = "异常待跟进", confirmStatus = "异常待跟进")
                    )
                )
            )
        )

        val summary = OverviewSummaryHelper.computeHomeTodoSummary(colony)
        assertEquals(3, summary.anomalies.size)
        // 2 genotype conflicts (M-1, M-2) + 2 cage change anomalies (E1, E3) + 2 duplicate toe groups (0542, 0618) = 6
        assertEquals(6, summary.totalAnomalyCount)

        val genoItem = summary.anomalies.first { it.type == LabAnomalyType.GENOTYPE_CONFLICT }
        assertEquals("基因鉴定", genoItem.source)
        assertEquals(2, genoItem.count)
        assertEquals(AppRoute.GENOTYPING, genoItem.targetRoute)

        val cageItem = summary.anomalies.first { it.type == LabAnomalyType.CAGE_CHANGE_ANOMALY }
        assertEquals("换笼周单", cageItem.source)
        assertEquals(2, cageItem.count)
        assertEquals(AppRoute.CAGE_CHANGE, cageItem.targetRoute)

        val dupItem = summary.anomalies.first { it.type == LabAnomalyType.DUPLICATE_TOE_ID }
        assertEquals("群体档案", dupItem.source)
        assertEquals(2, dupItem.count)
        assertEquals(AppRoute.DASHBOARD, dupItem.targetRoute)
        assertEquals(listOf("0542", "0618"), dupItem.duplicateToeIds)
        assertTrue(dupItem.detailSummary.contains("0542"))
        assertTrue(dupItem.detailSummary.contains("0618"))
        assertTrue(dupItem.detailSummary.contains("M-1"))
        assertTrue(dupItem.detailSummary.contains("M-2"))
        assertTrue(dupItem.detailSummary.contains("M-3"))
        assertTrue(dupItem.detailSummary.contains("M-4"))
    }

    @Test
    fun singleAnomalyTargetsSpecificRouteAndCleanColonyHasNoAnomalies() {
        val singleCageConflict = ColonySnapshot(
            cageChangeSheets = listOf(
                CageChangeSheet(
                    id = "CC-1",
                    records = listOf(CageChangeRecord(cageId = "A1", confirm = "异常待跟进"))
                )
            )
        )
        val singleSummary = OverviewSummaryHelper.computeHomeTodoSummary(singleCageConflict)
        assertEquals(1, singleSummary.anomalies.size)
        assertEquals(AppRoute.CAGE_CHANGE, singleSummary.anomalies.first().targetRoute)

        val cleanColony = ColonySnapshot(
            mice = listOf(
                Mouse(id = "M-1", toeId = "0101", status = MouseStatus.ALIVE),
                Mouse(id = "M-2", toeId = "0102", status = MouseStatus.ALIVE)
            )
        )
        val cleanSummary = OverviewSummaryHelper.computeHomeTodoSummary(cleanColony)
        assertTrue(cleanSummary.anomalies.isEmpty())
        assertEquals(0, cleanSummary.totalAnomalyCount)
    }
}
