package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.MouseLabDatabase
import com.example.ui.AppRoute
import com.example.ui.components.ALL_NAV_GROUPS
import com.example.ui.components.MOBILE_BOTTOM_ENTRIES
import com.example.ui.components.WindowSizeTier
import com.example.ui.components.contextSamplePromptForRoute
import com.example.ui.components.isMobileMoreSelected
import com.example.ui.components.windowSizeTierForWidth
import com.example.ui.screens.OVERVIEW_QUICK_ACTIONS
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationRouteTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MouseLabDatabase.closeAndResetInstance()
        deleteDbFiles()
    }

    @After
    fun tearDown() {
        MouseLabDatabase.closeAndResetInstance()
        deleteDbFiles()
    }

    private fun deleteDbFiles() {
        val dbFile = context.getDatabasePath("mouselab_ai.db")
        dbFile.delete()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
    }

    @Test
    fun allNavGroupsCoverAllTenRoutesUniquelyInFourGroups() {
        assertEquals(4, ALL_NAV_GROUPS.size)
        assertEquals(
            listOf("工作台", "小鼠管理", "繁育管理", "实验与系统"),
            ALL_NAV_GROUPS.map { it.title }
        )
        val flattened = ALL_NAV_GROUPS.flatMap { it.items.map { item -> item.route } }
        assertEquals(10, flattened.size)
        assertEquals(flattened.size, flattened.toSet().size)
        assertEquals(AppRoute.entries.toSet(), flattened.toSet())
    }

    @Test
    fun mobileBottomEntriesKeepFiveItemsAndMoreDoesNotCreateRoute() {
        assertEquals(5, MOBILE_BOTTOM_ENTRIES.size)
        assertEquals(listOf("首页", "小鼠", "笼位", "鉴定", "更多"), MOBILE_BOTTOM_ENTRIES.map { it.label })
        assertEquals(
            listOf(AppRoute.OVERVIEW, AppRoute.DASHBOARD, AppRoute.BOARD, AppRoute.GENOTYPING),
            MOBILE_BOTTOM_ENTRIES.take(4).mapNotNull { it.route }
        )
        val moreEntry = MOBILE_BOTTOM_ENTRIES.last()
        assertEquals("更多", moreEntry.label)
        assertNull(moreEntry.route)
    }

    @Test
    fun windowSizeTierBreakpointsMatchSpec() {
        assertEquals(WindowSizeTier.Compact, windowSizeTierForWidth(393.dp))
        assertEquals(WindowSizeTier.Compact, windowSizeTierForWidth(599.dp))
        assertEquals(WindowSizeTier.Medium, windowSizeTierForWidth(600.dp))
        assertEquals(WindowSizeTier.Medium, windowSizeTierForWidth(840.dp))
        assertEquals(WindowSizeTier.Medium, windowSizeTierForWidth(1024.dp))
        assertEquals(WindowSizeTier.Medium, windowSizeTierForWidth(1199.dp))
        assertEquals(WindowSizeTier.Expanded, windowSizeTierForWidth(1200.dp))
        assertEquals(WindowSizeTier.Expanded, windowSizeTierForWidth(1440.dp))
    }

    @Test
    fun mobileMoreSelectedStateTracksSheetAndOverflowRoutes() {
        val directRoutes = setOf(AppRoute.OVERVIEW, AppRoute.DASHBOARD, AppRoute.BOARD, AppRoute.GENOTYPING)
        directRoutes.forEach { route ->
            assertFalse(isMobileMoreSelected(route, showMoreSheet = false))
            assertTrue(isMobileMoreSelected(route, showMoreSheet = true))
        }
        val overflowRoutes = AppRoute.entries.filterNot { it in directRoutes }
        assertEquals(6, overflowRoutes.size)
        overflowRoutes.forEach { route ->
            assertTrue(isMobileMoreSelected(route, showMoreSheet = false))
            assertTrue(isMobileMoreSelected(route, showMoreSheet = true))
        }
    }

    @Test
    fun aiContextSamplePromptAdaptsToCurrentRoute() {
        assertTrue(contextSamplePromptForRoute(AppRoute.BOARD).contains("换到"))
        assertTrue(contextSamplePromptForRoute(AppRoute.LITTERS).contains("窝号"))
        assertTrue(contextSamplePromptForRoute(AppRoute.WEANING).contains("窝号"))
        assertTrue(contextSamplePromptForRoute(AppRoute.GENOTYPING).contains("ErbB4"))
        assertTrue(contextSamplePromptForRoute(AppRoute.OVERVIEW).isNotBlank())
    }

    @Test
    fun overviewQuickActionsReuseUnifiedNavRoutes() {
        assertEquals(4, OVERVIEW_QUICK_ACTIONS.size)
        assertEquals(
            listOf(AppRoute.BOARD, AppRoute.GENOTYPING, AppRoute.LITTERS, AppRoute.CAGE_CHANGE),
            OVERVIEW_QUICK_ACTIONS.map { it.route }
        )
        val navSpecByRoute = ALL_NAV_GROUPS.flatMap { it.items }.associateBy { it.route }
        OVERVIEW_QUICK_ACTIONS.forEach { action ->
            val spec = navSpecByRoute[action.route]
            assertNotNull("Route ${action.route} must exist in ALL_NAV_GROUPS", spec)
            assertTrue(action.title.isNotBlank())
            assertEquals(spec!!.icon, action.icon)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h852dp-port")
    fun compactMobileShellStartsCleanly() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1024dp-h1366dp-port")
    fun mediumTabletShellStartsCleanly() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1440dp-h900dp-land")
    fun expandedDesktopShellStartsCleanly() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }
}
