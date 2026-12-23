package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.*
import com.example.ui.MainViewModel
import com.example.ui.screens.WeaningAssistantScreen
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class WeaningScreenTest {
    @get:Rule val ui = createComposeRule()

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
}
