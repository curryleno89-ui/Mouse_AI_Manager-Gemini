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

    @Test fun carriedSheetDefaultsToOneTapCreationWithoutIndividualRows() {
        val (genes, versions) = SeedData.defaultGenesAndVersions()
        val mice = (1..100).map { Mouse("M$it", "001", strainId = "ac-16", litterId = "L1") }
        val source = ColonySnapshot(genes = genes, geneAssayVersions = versions, mice = mice, auditLogs = listOf(
            AuditLog("S1", eventType = SHEET_EVENT, details = """[["L1","C1","",""]]"""),
            AuditLog("S1/0", eventType = ActionType.WEAN_LITTER, targetLitter = "L1", targetMice = mice.map { it.id })
        ))
        var count = 0
        ui.setContent {
            MaterialTheme {
                com.example.ui.screens.BatchPlanner(source, "全部分区", "S1", emptyList(), "code", {}, {}) {
                    _, _, _, _, sheet, plans, selection ->
                    check(sheet == "S1")
                    count += (selection.candidates(plans) - selection.excluded).size
                }
            }
        }
        ui.onNodeWithText("已选 100", substring = true).assertExists()
        ui.onNodeWithTag("batch_mouse_search_input").assertDoesNotExist()
        ui.onNodeWithTag("genotype_plan").performScrollToNode(hasTestTag("create_genotyping_batch_btn"))
        ui.onNodeWithTag("create_genotyping_batch_btn").performClick()
        ui.runOnIdle { check(count == 100) }
    }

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
        ui.onNodeWithText("整窝无编号（1/1）").assertIsDisplayed()
        ui.onNodeWithText("跳过该窝").performClick()
        ui.onNodeWithText("建卡 2 只    公 2    母 0").assertIsDisplayed()
        ui.runOnIdle { org.junit.Assert.assertNull(submitted) }
        ui.onNodeWithText("上一条").performClick()
        ui.onNodeWithTag("quick_death").performClick()
        ui.runOnIdle { org.junit.Assert.assertNull(submitted) }
        ui.onNodeWithTag("submit_details").assertIsEnabled().performClick()
        ui.runOnIdle { org.junit.Assert.assertTrue(submitted!!.last().distribution.wholeDeath) }
    }

    @Test fun consecutiveExceptionsCanGoBackAndCancelWithoutWriting() {
        val cage = Cage("E1", rackCode = "1")
        val litters = listOf("101", "102").map { Litter(it,cage.id,birthCount=2) }
        val sheet = WeaningSheet("WS-MOCK","",sheetRows(litters,listOf(cage)),emptyMap())
        val sources = detailSources(sheet,listOf(cage),litters,emptyList())
        val groups = listOf(DetailGroup(sources[0],2,males=listOf("01")),
            DetailGroup(sources[1],2,males=listOf("02","03","04")))
        val rows = reviewDetails(sheet,groups,listOf(cage),litters,emptyList())
        var cancelled = false
        ui.setContent { MaterialTheme {
            DetailReviewDialog(rows,ColonySnapshot(cages=listOf(cage),litters=litters),false,
                { cancelled=true }, { error("取消时不能提交") })
        } }
        ui.onNodeWithText("数量减少（1/2）").assertIsDisplayed()
        ui.onNodeWithText("剩余 1 只暂未离乳").performClick()
        ui.onNodeWithText("数量增加（2/2）").assertIsDisplayed()
        ui.onNodeWithText("上一条").performClick()
        ui.onNodeWithTag("quick_death").performScrollTo().performClick()
        ui.onNodeWithText("确认修正为 3 只").performClick()
        ui.onNodeWithTag("submit_details").assertIsEnabled()
        ui.onNodeWithText("取消导入").performClick()
        ui.runOnIdle { org.junit.Assert.assertTrue(cancelled) }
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
