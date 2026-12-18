package com.example

import com.example.data.ColonySnapshot
import com.example.data.GenotypeTest
import com.example.data.GenotypingBatch
import com.example.data.GenotypingSample
import com.example.data.GenotypingStatuses
import com.example.data.Litter
import com.example.data.Mouse
import com.example.data.MouseGender
import com.example.data.MouseStatus
import com.example.data.OverviewSummaryHelper
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class OverviewTodoTest {

    @Test
    fun dueWeaningCountCountsOnlyActiveLittersAtLeast18DaysOld() {
        val today = LocalDate.now()
        val dueDate = today.minusDays(18).toString()
        val olderDueDate = today.minusDays(25).toString()
        val youngDate = today.minusDays(10).toString()

        val colony = ColonySnapshot(
            litters = listOf(
                Litter(id = "L1", birthCount = 5, weanedCount = 0, deadCount = 0, birthDate = dueDate), // due
                Litter(id = "L2", birthCount = 6, weanedCount = 2, deadCount = 0, birthDate = olderDueDate), // partial -> due
                Litter(id = "L3", birthCount = 4, weanedCount = 4, deadCount = 0, birthDate = olderDueDate), // COMPLETE -> excluded
                Litter(id = "L4", birthCount = 4, weanedCount = 0, deadCount = 4, birthDate = olderDueDate), // TERMINATED -> excluded
                Litter(id = "L5", birthCount = 5, weanedCount = 0, deadCount = 0, birthDate = youngDate) // < 18d -> excluded
            )
        )

        val summary = OverviewSummaryHelper.computeHomeTodoSummary(colony)
        assertEquals(2, summary.dueWeaningCount)
    }

    @Test
    fun pendingClipCountDeduplicatesBetweenNewAndLegacySourcesAndExcludesClosedRecords() {
        val colony = ColonySnapshot(
            mice = listOf(
                Mouse(id = "M-1", toeId = "0101", status = MouseStatus.ALIVE),
                Mouse(id = "M-2", toeId = "0102", status = MouseStatus.ALIVE),
                Mouse(id = "M-3", toeId = "0103", status = MouseStatus.ALIVE),
                Mouse(id = "M-4", toeId = "0104", status = MouseStatus.DEAD),
                Mouse(id = "M-5", toeId = "0105", status = MouseStatus.ALIVE),
                Mouse(id = "M-6", toeId = "0106", status = MouseStatus.ALIVE)
            ),
            genotypingBatches = listOf(
                GenotypingBatch(id = "B-OPEN", status = GenotypingStatuses.BATCH_CLIPPING),
                GenotypingBatch(id = "B-OPEN-2", status = GenotypingStatuses.BATCH_PCR_RUNNING),
                GenotypingBatch(id = "B-DONE", status = GenotypingStatuses.BATCH_CONFIRMED),
                GenotypingBatch(id = "B-CANCEL", status = "已取消")
            ),
            genotypingSamples = listOf(
                // M-1 appears twice across active batches -> should count once
                GenotypingSample(id = "S1", batchId = "B-OPEN", mouseId = "M-1", clipStatus = GenotypingStatuses.CLIP_UNCLIPPED),
                GenotypingSample(id = "S1b", batchId = "B-OPEN-2", mouseId = "M-1", clipStatus = GenotypingStatuses.CLIP_UNCLIPPED),
                // M-2 is already clipped in new system -> must NOT be counted even if legacy test exists
                GenotypingSample(id = "S2", batchId = "B-OPEN", mouseId = "M-2", clipStatus = GenotypingStatuses.CLIP_CLIPPED),
                // M-4 is dead -> must be excluded
                GenotypingSample(id = "S4", batchId = "B-OPEN", mouseId = "M-4", clipStatus = GenotypingStatuses.CLIP_UNCLIPPED),
                // M-5 is in confirmed/archived batch -> must be excluded
                GenotypingSample(id = "S5", batchId = "B-DONE", mouseId = "M-5", clipStatus = GenotypingStatuses.CLIP_UNCLIPPED),
                // M-6 is in cancelled batch -> must be excluded (and does not block legacy fallback if valid)
                GenotypingSample(id = "S6", batchId = "B-CANCEL", mouseId = "M-6", clipStatus = GenotypingStatuses.CLIP_UNCLIPPED),
                // Failed/lost clip statuses are not pending unclipped samples
                GenotypingSample(id = "S7", batchId = "B-OPEN", mouseId = "M-7", clipStatus = GenotypingStatuses.CLIP_FAILED)
            ),
            genotypeTests = listOf(
                // Duplicate of M-1 -> deduplicated
                GenotypeTest(id = "T1", mouseId = "M-1", phase = "sampling_registered"),
                // Covered by clipped M-2 in new system -> excluded
                GenotypeTest(id = "T2", mouseId = "M-2", phase = "sampling_registered"),
                // M-3 only in legacy source -> included as fallback
                GenotypeTest(id = "T3", mouseId = "M-3", phase = "sampling_registered"),
                // Completed/cancelled legacy tests -> excluded
                GenotypeTest(id = "T3b", mouseId = "M-6", phase = "completed", comparisonStatus = "match"),
                GenotypeTest(id = "T3c", mouseId = "M-8", phase = "sampling_registered", comparisonStatus = "已取消"),
                GenotypeTest(id = "T3d", mouseId = "M-9", phase = "sampling_registered", comparisonStatus = "已完成")
            )
        )

        val summary = OverviewSummaryHelper.computeHomeTodoSummary(colony)
        // Expected: M-1 (new) + M-3 (legacy fallback) = 2
        assertEquals(2, summary.pendingClipCount)
    }

    @Test
    fun incompleteCountMatchesAliveIncompleteMice() {
        val colony = ColonySnapshot(
            mice = listOf(
                Mouse(
                    id = "M-1",
                    toeId = "0001",
                    gender = MouseGender.UNKNOWN,
                    genotype = "F/F",
                    cageId = "E1",
                    litterId = "101",
                    status = MouseStatus.ALIVE
                ),
                Mouse(
                    id = "M-2",
                    toeId = "0002",
                    gender = MouseGender.M,
                    genotype = "F/F",
                    cageId = "E1",
                    litterId = "101",
                    status = MouseStatus.ALIVE
                ),
                Mouse(
                    id = "M-3",
                    toeId = "0003",
                    gender = MouseGender.UNKNOWN,
                    genotype = "待鉴定",
                    cageId = "待分笼",
                    litterId = "",
                    status = MouseStatus.DEAD
                )
            )
        )

        val summary = OverviewSummaryHelper.computeHomeTodoSummary(colony)
        assertEquals(1, summary.incompleteCount)
    }
}
