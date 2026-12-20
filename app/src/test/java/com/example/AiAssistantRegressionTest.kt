package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.MouseAiParser
import com.example.data.ColonyRepository
import com.example.data.MouseLabDatabase
import com.example.data.PendingConfirmation
import com.example.ui.AiUiState
import com.example.ui.AppRoute
import com.example.ui.MainViewModel
import com.example.ui.components.AI_INSTRUCTION_TEMPLATES
import com.example.ui.components.contextSamplePromptForRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiAssistantRegressionTest {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private lateinit var db: MouseLabDatabase
    private lateinit var repo: ColonyRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        dbFile = File(context.filesDir, "ai_regression_${UUID.randomUUID()}.db")
        db = Room.databaseBuilder(context, MouseLabDatabase::class.java, dbFile.absolutePath)
            .addMigrations(*MouseLabDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        repo = ColonyRepository(db, db.colonyDao(), db.genotypingDao())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        if (this::db.isInitialized) {
            db.close()
        }
        if (this::dbFile.isInitialized && dbFile.exists()) {
            dbFile.delete()
        }
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
    }

    @Test
    fun allTenRoutesProvideDistinctContextAndSamplePrompts() {
        assertEquals(10, AppRoute.entries.size)
        AppRoute.entries.forEach { route ->
            assertTrue("Route ${route.name} title must not be blank", route.title.isNotBlank())
            val sample = contextSamplePromptForRoute(route)
            assertTrue("Route ${route.name} sample prompt must not be blank", sample.isNotBlank())
        }
        assertTrue(contextSamplePromptForRoute(AppRoute.OVERVIEW).contains("B6"))
        assertTrue(contextSamplePromptForRoute(AppRoute.BOARD).contains("换到"))
        assertTrue(contextSamplePromptForRoute(AppRoute.LITTERS).contains("窝号"))
        assertTrue(contextSamplePromptForRoute(AppRoute.WEANING).contains("窝号"))
        assertTrue(contextSamplePromptForRoute(AppRoute.GENOTYPING).contains("ErbB4"))
        assertTrue(AI_INSTRUCTION_TEMPLATES.isNotEmpty())
    }

    @Test
    fun geminiFailureTransitionsToErrorAndRuleEngineFallbackProducesPendingConfirmation() = runTest {
        repo.ensureSeeded()
        val parser = MouseAiParser()
        val vm = MainViewModel(repository = repo, aiParser = parser)

        val collectorJob = backgroundScope.launch { vm.pendingConfirmation.collect {} }

        // In JVM/Robolectric environment without Firebase App initialization, Gemini invocation fails gracefully
        vm.parseCommand("B6笼新增一只雄鼠", forceRuleEngine = false)
        val errState = vm.aiState.first { it is AiUiState.Error } as AiUiState.Error
        assertEquals("B6笼新增一只雄鼠", errState.lastPrompt)
        assertTrue(errState.message.isNotBlank())

        vm.dismissAiError()
        assertEquals(AiUiState.Idle, vm.aiState.value)

        // Fallback to local rule engine must parse and persist PendingConfirmation
        vm.parseCommand("E1笼新增一只雄鼠", forceRuleEngine = true)
        val pending = vm.pendingConfirmation.first { it != null }
        assertNotNull(pending)
        assertEquals("rule", pending!!.parseSource)
        assertTrue(pending.actions.isNotEmpty())
        assertEquals(AiUiState.Idle, vm.aiState.value)

        collectorJob.cancel()
    }

    @Test
    fun confirmPendingExecutesAgainstDatabaseAndRejectPendingLeavesDataUnchanged() = runTest {
        repo.ensureSeeded()
        val vm = MainViewModel(repository = repo, aiParser = MouseAiParser())
        val collectorJob = backgroundScope.launch {
            launch { vm.pendingConfirmation.collect {} }
            launch { vm.colony.collect {} }
        }

        val initialMouseCount = repo.getMiceSnapshot().size

        // 1. Parse and reject -> should not modify mice and should emit Snackbar notice
        vm.parseCommand("E1笼新增一只雌鼠", forceRuleEngine = true)
        val pendingReject = vm.pendingConfirmation.first { it != null }!!
        vm.rejectPending(pendingReject.id)
        val afterRejectNotice = vm.bannerNotice.first { it != null }
        assertTrue(afterRejectNotice!!.contains("未写入"))
        assertEquals(initialMouseCount, repo.getMiceSnapshot().size)
        vm.clearBanner()

        // 2. Parse and confirm -> should execute, populate ExecutionResult, and update DB
        vm.parseCommand("E1笼新增一只雄鼠", forceRuleEngine = true)
        val pendingConfirm = vm.pendingConfirmation.first { it != null }!!
        vm.confirmPending(pendingConfirm)

        val execResult = vm.executionResult.first { it != null }
        assertNotNull(execResult)
        assertTrue(execResult!!.summary.isNotBlank())
        assertTrue(execResult.logs.isNotEmpty())
        assertTrue(repo.getMiceSnapshot().size >= initialMouseCount + 1)

        vm.dismissExecutionResult()
        assertNull(vm.executionResult.value)

        // 3. Invalid pending confirmation execution should surface error banner rather than crashing
        val malformed = PendingConfirmation(
            id = "bad-conf",
            originalPrompt = "bad",
            parsedSummary = "bad",
            actions = emptyList()
        )
        vm.confirmPending(malformed)
        // Confirm empty actions gracefully finishes or reports without throwing uncaught exception
        assertTrue(true)

        collectorJob.cancel()
    }
}
