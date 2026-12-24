package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.*
import com.example.ui.MainViewModel
import com.example.ui.screens.WeaningAssistantScreen
import com.example.ui.screens.DetailReviewDialog
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class WeaningScreenTest {
    @get:Rule val ui = createComposeRule()

    @Test fun excelReviewNeedsExplicitDeathAndAllowsSkippingUnresolvedLitter() {
        val cage = Cage("E1", rackCode = "1")
        val litters = listOf("101", "102").map { Litter(it, cage.id, birthCount = 2) }
        val colony = ColonySnapshot(cages = listOf(cage), litters = litters)
        val sheet = WeaningSheet("WS-MOCK", "", sheetRows(litters, colony.cages), emptyMap())
        val sources = detailSources(sheet, colony.cages, litters, emptyList())
        val groups = listOf(DetailGroup(sources[0], 2, males = listOf("001", "002")),
            DetailGroup(sources[1], 2, note = "整窝死亡"))
        val plan = reviewDetails(sheet, groups, colony.cages, litters, emptyList())
        var submitted: List<DetailDecision>? = null
        ui.setContent { MaterialTheme { DetailReviewDialog(plan, colony, false, {}, { submitted = it }) } }
        ui.onNodeWithText("仅提交已核对的 1 窝").assertIsDisplayed().performClick()
        ui.runOnIdle {
            org.junit.Assert.assertEquals("101", submitted!!.single().review.group.source.key)
            submitted = null
        }
        ui.onNodeWithText("核实本窝").performScrollTo().performClick()
        ui.onNodeWithTag("detail_reason_0").performScrollTo().performTextInput("2")
        ui.onNodeWithText("核实死亡 2 只及本窝数量").assertIsNotEnabled()
        ui.onNodeWithTag("detail_whole_death").performScrollTo().performClick()
        ui.onNodeWithText("核实死亡 2 只及本窝数量").performClick()
        ui.runOnIdle { org.junit.Assert.assertNull(submitted) }
        ui.onNodeWithText("仅提交已核对的 2 窝").performClick()
        ui.runOnIdle { org.junit.Assert.assertTrue(submitted!!.last().distribution.wholeDeath) }
    }

    @Test fun pickingFarDownDoesNotShiftListAndReviewReturnsToSamePlace() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val db = Room.databaseBuilder(context, MouseLabDatabase::class.java, File(root, "test.db").absolutePath).build()
        try {
            val repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, ColonyBackupStore(db, root))
            val vm = ui.runOnIdle { MainViewModel(repo) }
            val cage = Cage("E1", rackCode = "1")
            val snapshot = ColonySnapshot(cages = listOf(cage), litters = (1..80).map {
                Litter(it.toString(), cage.id, birthCount = 5, birthDate = "2026-01-01", zone = cage.zone)
            })
            ui.setContent {
                MaterialTheme {
                    WeaningAssistantScreen(colony = snapshot, selectedZone = "全部分区", viewModel = vm, onSelectMouse = {})
                }
            }
            ui.onNodeWithTag("weaning_candidates").performScrollToIndex(55)
            val item = ui.onNodeWithTag("pick_weaning_56")
            item.assertIsDisplayed()
            val before = item.fetchSemanticsNode().boundsInRoot.top
            item.performClick()
            ui.onNodeWithText("已选 1 窝").assertIsDisplayed()
            item.assertIsDisplayed()
            org.junit.Assert.assertEquals(before, item.fetchSemanticsNode().boundsInRoot.top, 1f)
            ui.onNodeWithTag("review_weaning").assertIsDisplayed().performClick()
            ui.onNodeWithTag("save_weaning_sheet").assertIsDisplayed()
            ui.onNodeWithText("返回选窝").performClick()
            item.assertIsDisplayed()
            org.junit.Assert.assertEquals(before, item.fetchSemanticsNode().boundsInRoot.top, 1f)
            ui.onNodeWithTag("weaning_tab_1").performClick()
            ui.onNodeWithText("已选 1 窝").assertIsDisplayed()
            ui.onNodeWithTag("weaning_tab_2").performClick()
            ui.onNodeWithTag("weaning_candidates").assertDoesNotExist()
        } finally {
            db.close()
            root.deleteRecursively()
        }
    }

    @Test fun realBoardPicksLitterAndDirectEntryCreatesOnlyConfirmedCards() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val db = Room.databaseBuilder(context, MouseLabDatabase::class.java, File(root, "test.db").absolutePath).build()
        try {
            val repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, ColonyBackupStore(db, root))
            val zone = runBlocking {
                repo.ensureSeeded(demoOnFirstRun = false)
                val room = db.colonyDao().getSettings()!!.defaultZone
                repo.createCage(Cage(id = "D1", rackCode = "1", zone = room))
                repo.createCage(Cage(id = "E1", rackCode = "1", zone = room))
                for (id in listOf("701", "702")) repo.createLitter(Litter(id, "D1", birthCount = 4, birthDate = "2025-01-01"))
                room
            }
            val vm = ui.runOnIdle { MainViewModel(repo).apply { openWeaningBoard = true } }
            ui.setContent {
                MaterialTheme {
                    WeaningAssistantScreen(colony = vm.colony.collectAsState().value, selectedZone = zone, viewModel = vm, onSelectMouse = {})
                }
            }
            fun awaitTag(tag: String) = ui.waitUntil(15000) {
                ui.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            awaitTag("board_litter_701")
            ui.onNodeWithTag("board_drag_mode_btn").assertDoesNotExist()
            ui.onNodeWithTag("board_litter_701", useUnmergedTree = true).assertIsDisplayed().performTouchInput { click() }
            ui.onNodeWithText("已选 1 窝").assertIsDisplayed()
            ui.onNodeWithTag("review_weaning").performClick()
            ui.onNodeWithTag("save_weaning_sheet").performClick()
            awaitTag("numbers_0_0")
            ui.onNodeWithTag("numbers_0_0").performScrollTo().performTextInput("001-002")
            ui.onNodeWithTag("cage_0_0").performScrollTo().performTextInput("1-E-1")
            ui.onNodeWithTag("preview_direct_cards").performClick()
            org.junit.Assert.assertTrue(runBlocking { db.colonyDao().getMice().isEmpty() })
            ui.onNodeWithText("确认整批建卡").performClick()
            ui.waitUntil(15000) { runBlocking { db.colonyDao().getMice().size == 2 } }
            val mice = runBlocking { db.colonyDao().getMice() }
            org.junit.Assert.assertTrue(mice.all { it.litterId == "701" && it.gender == MouseGender.M })
            org.junit.Assert.assertEquals(listOf("001", "002"), mice.map { it.toeId }.sorted())
            ui.waitForIdle()
        } finally {
            db.close()
            root.deleteRecursively()
        }
    }
}
