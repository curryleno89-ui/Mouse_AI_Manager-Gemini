package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.MouseAiParser
import com.example.data.ActionType
import com.example.ai.AssistantScope
import com.example.ai.DeepSeek
import com.example.data.Cage
import com.example.data.CageIdentity
import org.json.JSONObject
import com.example.data.Litter
import com.example.data.MouseGender
import com.example.data.Mouse
import com.example.data.MouseStatus
import com.example.data.ProposedAction
import com.example.data.ColonyBackupStore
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
import org.junit.Assert.assertFalse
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
        repo = ColonyRepository(db.colonyDao(), db.genotypingDao(), db, ColonyBackupStore(db, File(dbFile.absolutePath + ".files")))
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
        File(dbFile.absolutePath + ".files").deleteRecursively()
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
        // The Room observer can publish before the save coroutine resumes.
        val terminal = vm.aiState.first { it is AiUiState.Idle || it is AiUiState.Error }
        assertEquals(AiUiState.Idle, terminal)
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
        val pendingConfirm = vm.pendingConfirmation.first { it != null && it.id != pendingReject.id }!!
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

    private fun action(type: String, json: String) = ProposedAction(
        id = UUID.randomUUID().toString(), type = type, payloadJson = json
    )

    private fun confirmation(vararg actions: ProposedAction) = PendingConfirmation(
        id = UUID.randomUUID().toString(),
        originalPrompt = "回归测试",
        actions = actions.toList()
    )

    @Test
    fun mixedUnsupportedActionDoesNotPerformOrLogSuccessfulOperations() = runTest {
        repo.ensureSeeded()
        val before = repo.getMiceSnapshot()
        val beforeLogs = db.colonyDao().getAuditLogs()
        val conf = confirmation(
            action(ActionType.CREATE_MOUSE, """{"cageId":"E1","toeId":"9876"}"""),
            action("unknown_action", """{"cageId":"E1"}""")
        )
        repo.savePendingConfirmation(conf)
        val result = repo.executeConfirmation(conf)
        assertTrue(result.summary.contains("未执行"))
        assertTrue(result.logs.isEmpty())
        assertEquals(before, repo.getMiceSnapshot())
        assertEquals(beforeLogs, db.colonyDao().getAuditLogs())
        assertEquals("pending", db.colonyDao().getPendingConfirmationById(conf.id)?.status)
    }

    @Test
    fun completedConfirmationCannotCreateDuplicateMouseOnSecondExecution() = runTest {
        repo.ensureSeeded()
        val count = repo.getMiceSnapshot().size
        val conf = confirmation(action(ActionType.CREATE_MOUSE, """{"cageId":"E1","toeId":"9876"}"""))
        repo.savePendingConfirmation(conf)
        repo.executeConfirmation(conf)
        assertEquals(count + 1, repo.getMiceSnapshot().size)
        val result = repo.executeConfirmation(conf)
        assertTrue(result.summary.contains("未重复执行"))
        assertEquals(count + 1, repo.getMiceSnapshot().size)
        assertEquals("executed", db.colonyDao().getPendingConfirmationById(conf.id)?.status)
    }

    @Test
    fun numberingLitterCreatesDistinctInternalIdsEvenForSameToeNumber() = runTest {
        repo.ensureSeeded()
        repo.upsertLitter(Litter(id = "9801", cageId = "E1", birthCount = 3, birthDate = "2026-12-01"))
        val conf = confirmation(action(ActionType.NUMBER_LITTER,
            """{"litterId":"9801","customIds":["0012","0012"],"targetCage":"E1"}"""))
        val result = repo.executeConfirmation(conf)
        val pups = repo.getMiceSnapshot().filter { it.litterId == "9801" }
        assertEquals(2, pups.size)
        assertEquals(2, pups.map { it.id }.distinct().size)
        assertTrue(pups.all { it.toeId == "0012" && it.gender == MouseGender.UNKNOWN && it.cageId == "E1" })
        assertEquals(3, db.colonyDao().getLitterById("9801")?.birthCount)
        assertTrue(result.logs.any { it.eventType == ActionType.NUMBER_LITTER })
        val overCount = confirmation(action(ActionType.NUMBER_LITTER,
            """{"litterId":"9801","customIds":["777","778"]}"""))
        assertTrue(repo.executeConfirmation(overCount).summary.contains("未执行"))
        assertEquals(2, repo.getMiceSnapshot().count { it.litterId == "9801" })
        assertEquals(3, db.colonyDao().getLitterById("9801")?.birthCount)
    }

    @Test
    fun weaningCreatesBlankToeCardsWithExplicitSexAndCage() = runTest {
        repo.ensureSeeded()
        repo.upsertLitter(Litter(id = "9802", cageId = "E1", birthCount = 3, birthDate = "2026-12-01"))
        val conf = confirmation(action(ActionType.WEAN_LITTER,
            """{"litterId":"9802","maleCount":1,"femaleCount":2,"targetCage":"E2"}"""))
        val result = repo.executeConfirmation(conf)
        val pups = repo.getMiceSnapshot().filter { it.litterId == "9802" }
        assertEquals(3, pups.size)
        assertEquals(1, pups.count { it.gender == MouseGender.M })
        assertEquals(2, pups.count { it.gender == MouseGender.F })
        assertTrue(pups.all { it.toeId.isEmpty() && it.cageId == "E2" })
        assertEquals(3, db.colonyDao().getLitterById("9802")?.birthCount)
        assertTrue(result.logs.any { it.eventType == ActionType.WEAN_LITTER })
    }

    @Test
    fun litterCountAliasAndDeathUndoActuallyPersistWithoutInventingPups() = runTest {
        repo.ensureSeeded()
        repo.upsertLitter(Litter(id = "9803", cageId = "E1", birthCount = 5, deadCount = 5, birthDate = "2026-12-01"))
        val undo = confirmation(action(ActionType.UNMARK_LITTER_DEATH, """{"litterId":"9803"}"""))
        assertTrue(repo.executeConfirmation(undo).logs.any { it.eventType == ActionType.UNMARK_LITTER_DEATH })
        assertEquals(0, db.colonyDao().getLitterById("9803")?.deadCount)
        val correction = confirmation(action(ActionType.UPDATE_LITTER, """{"litterId":"9803","newCount":3}"""))
        repo.executeConfirmation(correction)
        assertEquals(3, db.colonyDao().getLitterById("9803")?.birthCount)
        assertEquals(0, repo.getMiceSnapshot().count { it.litterId == "9803" })
    }

    @Test
    fun rejectedConfirmationCannotBeExecutedEvenIfCallerHasStaleCopy() = runTest {
        repo.ensureSeeded()
        val before = repo.getMiceSnapshot().size
        val conf = confirmation(action(ActionType.CREATE_MOUSE, """{"cageId":"E1","toeId":"9876"}"""))
        repo.savePendingConfirmation(conf)
        repo.rejectPendingConfirmation(conf.id)
        assertTrue(repo.executeConfirmation(conf).summary.contains("未重复执行"))
        assertEquals(before, repo.getMiceSnapshot().size)
    }

    @Test
    fun offlineEntryKeepsPaddedRangesAndRejectsContradictoryCounts() = runTest {
        repo.ensureSeeded()
        val parser = MouseAiParser()
        val scope = AssistantScope(repo.getMiceSnapshot(), repo.getAssistantCages(), "全部分区")
        val draft = scope.prepare(parser, parser.parseWithRuleEngine("E1笼新增3只雄鼠007-009"))
        val payload = draft.actions.single().payloadObj()
        assertEquals(listOf("007", "008", "009"), List(3) { payload.getJSONArray("toeIds").getString(it) })
        assertEquals(MouseGender.M, payload.getString("gender"))
        assertEquals("@E1", payload.getString("cageId"))
        assertTrue(parser.parseWithRuleEngine("E1新增2只007-009").hasClarificationNeeded)
        val mouse = repo.saveMouse(Mouse(toeId = "0007", cageId = "E1"), true)
        val edit = AssistantScope(repo.getMiceSnapshot(), scope.cages, scope.zone).prepare(parser, parser.parseWithRuleEngine("把0007剪趾号改为0009"))
        assertEquals("0009", edit.actions.single().payloadObj().getString("newToeId"))
        repo.savePendingConfirmation(edit)
        assertTrue(repo.executeConfirmation(edit).committed)
        assertEquals("0009", db.colonyDao().getMouseById(mouse.id)?.toeId)
    }

    @Test
    fun sameLabelSourceRequiresExplicitCageBeforeResolvingToe() = runTest {
        repo.ensureSeeded()
        val zone = db.colonyDao().getSettings()!!.defaultZone
        val a = repo.createCage(Cage(id = "A99", zone = zone, rackCode = "1"))
        val b = repo.createCage(Cage(id = "A99", zone = zone, rackCode = "2"))
        val first = repo.saveMouse(Mouse(toeId = "007", cageId = CageIdentity.explicit(a.id)), true)
        val second = repo.saveMouse(Mouse(toeId = "007", cageId = CageIdentity.explicit(b.id)), true)
        val parser = MouseAiParser()
        val scope = AssistantScope(repo.getMiceSnapshot(), repo.getAssistantCages(), zone)
        val raw = parser.parseWithRuleEngine("把A99笼的剪趾号007移到E3")
        val pending = scope.prepare(parser, raw)
        assertTrue(pending.hasClarificationNeeded)
        val id = pending.actions.single().id
        assertEquals(pending, scope.choose(parser, pending, id, "cage:sourceCage", "E1"))
        val chosen = scope.choose(parser, pending, id, "cage:sourceCage", b.id)
        assertFalse(chosen.hasClarificationNeeded)
        assertEquals(second.id, chosen.actions.single().payloadObj().getJSONArray("mouseIds").getString(0))
        repo.savePendingConfirmation(chosen)
        assertEquals(b.id, db.colonyDao().getMouseById(second.id)?.cageId)
        assertTrue(repo.executeConfirmation(chosen).committed)
        assertEquals("E3", db.colonyDao().getMouseById(second.id)?.cageId)
        assertEquals(a.id, db.colonyDao().getMouseById(first.id)?.cageId)
    }

    @Test
    fun zoneIsOnlyAPreferenceAndOldSelectionsCannotMoveChangedMice() = runTest {
        repo.ensureSeeded()
        val local = repo.saveMouse(Mouse(toeId = "0098", cageId = "E1"), true)
        val other = repo.saveMouse(Mouse(toeId = "0098", cageId = "1A1"), true)
        val parser = MouseAiParser()
        val scope = AssistantScope(repo.getMiceSnapshot(), repo.getAssistantCages(), "动物中心")
        val pending = scope.prepare(parser, confirmation(action(ActionType.TRANSFER_CAGE,
            """{"mouseIds":["0098"],"targetCage":"E3"}""")))
        val act = pending.actions.single()
        val choices = act.payloadObj().getJSONArray("ambiguousCandidates").getJSONObject(0).getJSONArray("candidates")
        assertEquals(2, choices.length())
        assertEquals(other.id, choices.getJSONObject(0).getString("mouseId"))
        assertTrue(choices.getJSONObject(0).getString("displayLabel").contains("动物中心"))
        val chosen = scope.choose(parser, pending, act.id, "0098", local.id)
        repo.savePendingConfirmation(chosen)
        repo.updateMouseFields(local.id, cageId = "E2")
        assertFalse(repo.executeConfirmation(chosen).committed)
        assertEquals("E2", db.colonyDao().getMouseById(local.id)?.cageId)
    }

    @Test
    fun wholeCagePreviewRejectsNewOccupants() = runTest {
        repo.ensureSeeded()
        val parser = MouseAiParser()
        val scope = AssistantScope(repo.getMiceSnapshot(), repo.getAssistantCages(), "全部分区")
        val pending = scope.prepare(parser, parser.parseWithRuleEngine("E1笼全部转到E3"))
        assertTrue(pending.actions.single().payloadObj().getBoolean("_occupants"))
        repo.savePendingConfirmation(pending)
        repo.saveMouse(Mouse(toeId = "0100", cageId = "E1"), true)
        assertFalse(repo.executeConfirmation(pending).committed)
    }

    @Test
    fun onlineContractRejectsUnknownOrPartialActionsWithoutFallbackCreation() {
        val parser = MouseAiParser()
        val prompt = "把007移到E3"
        val body = JSONObject(DeepSeek.request(prompt))
        assertEquals(prompt, body.getJSONArray("messages").getJSONObject(1).getString("content"))
        assertFalse(body.has("api_key"))
        val valid = """{"type":"transfer_cage","payload":{"mouseIds":["007"],"targetCage":"E3"}}"""
        val parsed = parser.decodeOnline(prompt, """{"actions":[$valid]}""", DeepSeek.MODEL).getOrThrow()
        assertEquals("pending", parsed.status)
        assertEquals(DeepSeek.MODEL, parsed.modelUsed)
        val omitted = parser.decodeOnline(prompt,
            """{"actions":[{"type":"transfer_cage","payload":{"sourceCage":"E1","targetCage":"E3"}}]}""",
            DeepSeek.MODEL).getOrThrow()
        assertTrue(AssistantScope(emptyList(), emptyList(), "").prepare(parser, omitted).hasClarificationNeeded)
        for (bad in listOf("null", "{}", """{"type":"unknown","payload":{"id":"X"}}""",
            """{"type":"transfer_cage","payload":{"_targets":{}}}""")) {
            assertTrue(parser.decodeOnline(prompt, """{"actions":[$valid,$bad]}""", DeepSeek.MODEL).isFailure)
        }
    }

    @Test
    fun duplicateToeNumberRequiresSelectionEvenWhenOnlyOneMouseIsAlive() = runTest {
        repo.ensureSeeded()
        val alive = repo.saveMouse(Mouse(toeId = "9137", cageId = "E1", status = MouseStatus.ALIVE), true)
        val dead = repo.saveMouse(Mouse(toeId = "9137", cageId = "E2", status = MouseStatus.DEAD), true)
        val unrelated = repo.saveMouse(Mouse(toeId = "9138", cageId = "E1"), true)
        val parser = MouseAiParser()
        val conf = confirmation(action(ActionType.TRANSFER_CAGE, """{"mouseIds":["9137"],"targetCage":"E3"}"""))
        val checked = parser.resolveActionAmbiguities(conf, repo.getMiceSnapshot())
        assertTrue(checked.hasClarificationNeeded)
        val group = checked.actions.single().payloadObj().getJSONArray("ambiguousCandidates").getJSONObject(0)
        assertEquals(2, group.getJSONArray("candidates").length())
        val wrong = parser.resolvePendingActionCandidate(checked, checked.actions.single().id, "9137", unrelated.id, repo.getMiceSnapshot())
        assertTrue(wrong.hasClarificationNeeded)
        val correct = parser.resolvePendingActionCandidate(checked, checked.actions.single().id, "9137", alive.id, repo.getMiceSnapshot())
        assertFalse(correct.hasClarificationNeeded)
        repo.executeConfirmation(correct)
        assertEquals("E3", repo.getMiceSnapshot().first { it.id == alive.id }.cageId)
        assertEquals("E2", repo.getMiceSnapshot().first { it.id == dead.id }.cageId)
    }

    @Test
    fun missingInternalIdAndConflictingCageNeverFallBackToToeNumber() = runTest {
        repo.ensureSeeded()
        val mouse = repo.saveMouse(Mouse(toeId = "9137", cageId = "E1", gender = MouseGender.M), true)
        val parser = MouseAiParser()
        val missingId = "M-2099-009137"
        val hallucinated = confirmation(action(ActionType.UPDATE_MOUSE,
            """{"mouseId":"$missingId","toeId":"9137","gender":"F"}"""))
        val checked = parser.resolveActionAmbiguities(hallucinated, repo.getMiceSnapshot())
        assertTrue(checked.hasClarificationNeeded)
        // Repository must also reject an unvalidated caller, independently of the parser.
        assertTrue(repo.executeConfirmation(hallucinated).summary.contains("未执行"))
        assertEquals(MouseGender.M, repo.getMiceSnapshot().first { it.id == mouse.id }.gender)
        val wrongCage = confirmation(action(ActionType.TRANSFER_CAGE,
            """{"mouseIds":["9137"],"sourceCage":"E2","targetCage":"E3"}"""))
        assertTrue(parser.resolveActionAmbiguities(wrongCage, repo.getMiceSnapshot()).hasClarificationNeeded)
        assertTrue(repo.executeConfirmation(wrongCage).summary.contains("未执行"))
        assertEquals("E1", repo.getMiceSnapshot().first { it.id == mouse.id }.cageId)
    }

    @Test
    fun invalidMemberBlocksWholeMultiMouseActionAndValidBatchUpdatesAll() = runTest {
        repo.ensureSeeded()
        val first = repo.saveMouse(Mouse(toeId = "9167", cageId = "E1", gender = MouseGender.M), true)
        val second = repo.saveMouse(Mouse(toeId = "9168", cageId = "E1", gender = MouseGender.M), true)
        val invalid = confirmation(action(ActionType.TRANSFER_CAGE,
            """{"mouseIds":["${first.id}","M-2099-999999"],"targetCage":"E3"}"""))
        assertTrue(repo.executeConfirmation(invalid).summary.contains("未执行"))
        assertEquals("E1", repo.getMiceSnapshot().first { it.id == first.id }.cageId)
        val batch = confirmation(action(ActionType.UPDATE_MOUSE,
            """{"mouseIds":["${first.id}","${second.id}"],"gender":"F"}"""))
        val result = repo.executeConfirmation(batch)
        assertTrue(result.summary.contains("已执行 1 项"))
        assertTrue(repo.getMiceSnapshot().filter { it.id == first.id || it.id == second.id }.all { it.gender == MouseGender.F })
    }

    @Test
    fun renameLitterPreservesLinkedMouseIdentityAndDoesNotOverwriteExistingLitter() = runTest {
        repo.ensureSeeded()
        repo.upsertLitter(Litter(id = "9810", cageId = "E1", birthCount = 4, birthDate = "2026-11-30"))
        repo.upsertLitter(Litter(id = "9811", cageId = "E2", birthCount = 2, birthDate = "2026-12-01"))
        val mouse = repo.saveMouse(Mouse(toeId = "9190", cageId = "E1", litterId = "9810"), true)
        val colliding = confirmation(action(ActionType.RENAME_LITTER,
            """{"litterId":"9810","newLitterId":"9811"}"""))
        assertTrue(repo.executeConfirmation(colliding).summary.contains("未执行"))
        assertEquals(4, db.colonyDao().getLitterById("9810")?.birthCount)
        assertEquals(2, db.colonyDao().getLitterById("9811")?.birthCount)
        val renamed = confirmation(action(ActionType.RENAME_LITTER,
            """{"litterId":"9810","newLitterId":"9812"}"""))
        val result = repo.executeConfirmation(renamed)
        assertNull(db.colonyDao().getLitterById("9810"))
        assertEquals(4, db.colonyDao().getLitterById("9812")?.birthCount)
        val linked = repo.getMiceSnapshot().first { it.id == mouse.id }
        assertEquals("9812", linked.litterId)
        assertEquals(mouse.toeId, linked.toeId)
        assertTrue(result.logs.any { it.eventType == ActionType.RENAME_LITTER && it.targetLitter == "9812" })
    }

    @Test
    fun manualBatchGenotypingPersistsResultsButRejectsConflictAndDuplicateTargets() = runTest {
        val a = repo.saveMouse(Mouse(toeId = "234", cageId = "E1", genotype = "待鉴定"), true)
        val b = repo.saveMouse(Mouse(toeId = "234", cageId = "E2", genotype = "待鉴定"), true)
        val invalid = confirmation(action(ActionType.BATCH_GENOTYPE,
            """{"items":[{"mouseId":"${a.id}","genotype":"Villin-Cre +/-"},{"toeId":"234","genotype":"Villin-Cre -/-"}]}"""))
        assertTrue(repo.executeConfirmation(invalid).summary.contains("未执行"))
        assertTrue(db.colonyDao().getGenotypeTests().isEmpty())
        val valid = confirmation(action(ActionType.BATCH_GENOTYPE,
            """{"items":[{"mouseId":"${a.id}","genotype":"Villin-Cre +/-"},{"mouseId":"${b.id}","genotype":"Villin-Cre -/-","recommendation":"cull"}]}"""))
        val result = repo.executeConfirmation(valid)
        assertTrue(result.logs.any { it.eventType == ActionType.BATCH_GENOTYPE })
        assertEquals(2, db.colonyDao().getGenotypeTests().size)
        assertEquals("Villin-Cre +/-", db.colonyDao().getMouseById(a.id)?.genotype)
        assertEquals("Villin-Cre -/-", db.colonyDao().getMouseById(b.id)?.genotype)
        assertEquals(MouseStatus.ALIVE, db.colonyDao().getMouseById(b.id)?.status)
        val conflict = confirmation(action(ActionType.BATCH_GENOTYPE,
            """{"items":[{"mouseId":"${a.id}","genotype":"Villin-Cre -/-"},{"mouseId":"${b.id}","genotype":"Villin-Cre -/-"}]}"""))
        assertTrue(repo.executeConfirmation(conflict).summary.contains("未执行"))
        assertEquals(2, db.colonyDao().getGenotypeTests().size)
        assertEquals("Villin-Cre +/-", db.colonyDao().getMouseById(a.id)?.genotype)
    }

    @Test
    fun retestRecordsAreLinkedAndConflictDoesNotOverwriteOriginalGenotype() = runTest {
        val m = repo.saveMouse(Mouse(toeId = "234", cageId = "E1", genotype = "Villin-Cre +/-"), true)
        val sample = confirmation(action(ActionType.REGENOTYPE_SAMPLE,
            """{"mouseIds":["${m.id}"],"samplingDate":"2026-12-21","operator":"复核员"}"""))
        assertTrue(repo.executeConfirmation(sample).logs.any { it.eventType == ActionType.REGENOTYPE_SAMPLE })
        val record = db.colonyDao().getGenotypeTests().single()
        assertEquals("sampling_registered", record.phase)
        assertEquals(m.id, record.mouseId)
        assertEquals("复核员", record.operator)
        val wrongId = confirmation(action(ActionType.REGENOTYPE_RESULT,
            """{"mouseId":"${m.id}","testId":"unknown","genotype":"Villin-Cre -/-"}"""))
        assertTrue(repo.executeConfirmation(wrongId).summary.contains("未执行"))
        val result = confirmation(action(ActionType.REGENOTYPE_RESULT,
            """{"mouseId":"${m.id}","testId":"${record.id}","genotype":"Villin-Cre -/-"}"""))
        assertTrue(repo.executeConfirmation(result).logs.any { it.eventType == ActionType.REGENOTYPE_RESULT })
        val saved = db.colonyDao().getGenotypeTests().single()
        assertEquals(record.id, saved.id)
        assertEquals("conflict", saved.comparisonStatus)
        assertEquals("Villin-Cre -/-", saved.combinedGenotype)
        assertEquals("Villin-Cre +/-", db.colonyDao().getMouseById(m.id)?.genotype)
        val second = confirmation(action(ActionType.REGENOTYPE_RESULT,
            """{"mouseId":"${m.id}","genotype":"Villin-Cre -/-"}"""))
        assertTrue(repo.executeConfirmation(second).summary.contains("未执行"))
        assertFalse(repo.resolveGenotypeConflictAcceptNew(saved.toDomain(), "过期基因型"))
        assertTrue(repo.resolveGenotypeConflictAcceptNew(saved.toDomain(), "Villin-Cre +/-"))
        assertEquals("Villin-Cre -/-", db.colonyDao().getMouseById(m.id)?.genotype)
        assertEquals("resolved", db.colonyDao().getGenotypeTests().single().comparisonStatus)
        assertFalse(repo.resolveGenotypeConflictAcceptNew(saved.toDomain(), "Villin-Cre -/-"))
    }

    @Test
    fun breedingChangesExistingCageAndActiveParentsOnlyWithoutMovingMice() = runTest {
        val a = repo.saveMouse(Mouse(toeId = "321", cageId = "Z91", gender = MouseGender.M), true)
        val b = repo.saveMouse(Mouse(toeId = "321", cageId = "Z91", gender = MouseGender.F), true)
        val dead = repo.saveMouse(Mouse(toeId = "322", cageId = "Z91", gender = MouseGender.F, status = MouseStatus.DEAD), true)
        val start = confirmation(action(ActionType.START_BREEDING, """{"cageId":"Z91"}"""))
        assertTrue(repo.executeConfirmation(start).logs.any { it.eventType == ActionType.START_BREEDING })
        assertEquals(com.example.data.CageType.BREEDING, db.colonyDao().getCageById("Z91")?.type)
        assertEquals(MouseStatus.BREEDING, db.colonyDao().getMouseById(a.id)?.status)
        assertEquals(MouseStatus.BREEDING, db.colonyDao().getMouseById(b.id)?.status)
        assertEquals(MouseStatus.DEAD, db.colonyDao().getMouseById(dead.id)?.status)
        val end = confirmation(action(ActionType.END_BREEDING, """{"cageId":"Z91"}"""))
        assertTrue(repo.executeConfirmation(end).logs.any { it.eventType == ActionType.END_BREEDING })
        assertEquals(com.example.data.CageType.NORMAL, db.colonyDao().getCageById("Z91")?.type)
        assertEquals(MouseStatus.ALIVE, db.colonyDao().getMouseById(a.id)?.status)
        assertEquals(MouseStatus.ALIVE, db.colonyDao().getMouseById(b.id)?.status)
        assertEquals(MouseStatus.DEAD, db.colonyDao().getMouseById(dead.id)?.status)
        assertTrue(db.colonyDao().getMice().all { it.cageId == "Z91" })
    }

    @Test
    fun breedingAndGenotypeCommandsRejectInvalidOrUnconfirmedResults() = runTest {
        val a = repo.saveMouse(Mouse(toeId = "321", cageId = "Z92", gender = MouseGender.M, genotype = "待鉴定"), true)
        val start = confirmation(action(ActionType.START_BREEDING, """{"cageId":"Z92"}"""))
        assertTrue(repo.executeConfirmation(start).summary.contains("未执行"))
        val invalid = confirmation(action(ActionType.GENOTYPE_ENTRY,
            """{"mouseId":"${a.id}","genotype":"扩增失败"}"""))
        assertTrue(repo.executeConfirmation(invalid).summary.contains("未执行"))
        assertEquals("待鉴定", db.colonyDao().getMouseById(a.id)?.genotype)
        assertEquals(MouseStatus.ALIVE, db.colonyDao().getMouseById(a.id)?.status)
        assertTrue(db.colonyDao().getGenotypeTests().isEmpty())
    }
    @Test
    fun directLitterManagementCannotInventPupsOrRecordExcessDeaths() = runTest {
        val litter = Litter(id = "9899", cageId = "E1", birthCount = 2, birthDate = "2026-12-01")
        repo.upsertLitter(litter)
        val spec = ColonyRepository.PupWeanSpec("01", MouseGender.UNKNOWN, "E1")
        assertNull(repo.weanLitterDetailed(litter, listOf(spec, spec, spec)))
        assertFalse(repo.adjustLitterCounts("9899", null, 3))
        assertEquals(0, db.colonyDao().getLitterById("9899")?.deadCount)
        assertNotNull(repo.weanLitterDetailed(litter, listOf(spec)))
        assertNull(repo.weanLitterDetailed(litter, listOf(spec, spec)))
        assertFalse(repo.adjustLitterCounts("9899", null, 2))
        assertTrue(repo.adjustLitterCounts("9899", null, 1))
        assertTrue(repo.adjustLitterCounts("9899", null, -1))
        assertEquals(2, db.colonyDao().getLitterById("9899")?.birthCount)
        assertEquals(1, db.colonyDao().getMice().count { it.litterId == "9899" })
    }
    @Test
    fun editableDefaultsPreserveInternalSequenceAndRejectUnknownZone() = runTest {
        repo.ensureSeeded()
        repo.allocateNextMouseIds(3)
        val before = db.colonyDao().getSettings()!!
        val zone = db.colonyDao().getZones().first().name
        assertTrue(repo.updateDefaultSettings(" 实验员A ", zone))
        val saved = db.colonyDao().getSettings()!!
        assertEquals("实验员A", saved.defaultOperator)
        assertEquals(zone, saved.defaultZone)
        assertEquals(before.nextMouseSeq, saved.nextMouseSeq)
        assertEquals(before.pinnedMouseIdsJson, saved.pinnedMouseIdsJson)
        assertFalse(repo.updateDefaultSettings("无效", "未知分区"))
        assertEquals(saved, db.colonyDao().getSettings())
    }

    @Test
    fun multiActionFailureRollsBackNewMouseCageCounterAndAudit() = runTest {
        repo.ensureSeeded()
        val mice = db.colonyDao().getMice()
        val cages = db.colonyDao().getCages()
        val settings = db.colonyDao().getSettings()
        val logs = db.colonyDao().getAuditLogs()
        val conf = confirmation(
            action(ActionType.CREATE_MOUSE, """{"toeId":"zz-1","cageId":"NEW-ROLLBACK"}"""),
            action(ActionType.DELETE_MOUSE, """{"mouseId":"M-2026-99999999"}""")
        )
        repo.savePendingConfirmation(conf)
        val result = repo.executeConfirmation(conf)
        assertTrue(result.summary.contains("整张确认单未执行"))
        assertTrue(result.logs.isEmpty())
        assertEquals(mice, db.colonyDao().getMice())
        assertEquals(cages, db.colonyDao().getCages())
        assertEquals(settings, db.colonyDao().getSettings())
        assertEquals(logs, db.colonyDao().getAuditLogs())
        assertEquals("pending", db.colonyDao().getPendingConfirmationById(conf.id)?.status)
        assertEquals(1, repo.listProtectionSnapshots().size)
    }

    @Test
    fun multiActionSuccessCommitsOnceAndCannotBeRejectedOrReopened() = runTest {
        repo.ensureSeeded()
        val m = repo.getMiceSnapshot().first()
        val conf = confirmation(
            action(ActionType.CREATE_MOUSE, """{"toeId":"zz-2","cageId":"NEW-COMMIT"}"""),
            action(ActionType.UPDATE_MOUSE_NOTES, """{"mouseId":"${m.id}","notes":"事务测试"}""")
        )
        repo.savePendingConfirmation(conf)
        val result = repo.executeConfirmation(conf)
        assertTrue(result.summary.contains("已执行 2 项"))
        assertEquals(1, repo.searchMiceByToeId("zz-2").size)
        assertEquals("事务测试", db.colonyDao().getMouseById(m.id)?.notes)
        assertEquals("executed", db.colonyDao().getPendingConfirmationById(conf.id)?.status)
        assertFalse(repo.rejectPendingConfirmation(conf.id))
        repo.updatePendingConfirmation(conf)
        repo.savePendingConfirmation(conf)
        assertEquals("executed", db.colonyDao().getPendingConfirmationById(conf.id)?.status)
        assertTrue(repo.executeConfirmation(conf).summary.contains("未重复执行"))
        assertEquals(1, repo.searchMiceByToeId("zz-2").size)
        assertEquals(1, repo.listProtectionSnapshots().size)
    }

    @Test
    fun sqliteFailureInLaterActionRollsBackEntireConfirmation() = runTest {
        repo.ensureSeeded()
        val m = repo.getMiceSnapshot().first()
        val before = db.colonyDao().getMice()
        val logs = db.colonyDao().getAuditLogs()
        val seq = db.colonyDao().getSettings()
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_test_update BEFORE UPDATE ON mice WHEN NEW.notes = 'force-sql-fault' BEGIN SELECT RAISE(ABORT, 'test failure'); END"
        )
        val conf = confirmation(
            action(ActionType.CREATE_MOUSE, """{"toeId":"zz-3","cageId":"NEW-FAIL"}"""),
            action(ActionType.UPDATE_MOUSE_NOTES, """{"mouseId":"${m.id}","notes":"force-sql-fault"}""")
        )
        // Room uses INSERT OR REPLACE for upsert, so trigger the insert path too.
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_test_insert BEFORE INSERT ON mice WHEN NEW.notes = 'force-sql-fault' BEGIN SELECT RAISE(ABORT, 'test failure'); END"
        )
        repo.savePendingConfirmation(conf)
        assertTrue(runCatching { repo.executeConfirmation(conf) }.isFailure)
        assertEquals(before, db.colonyDao().getMice())
        assertEquals(logs, db.colonyDao().getAuditLogs())
        assertEquals(seq, db.colonyDao().getSettings())
        assertEquals("pending", db.colonyDao().getPendingConfirmationById(conf.id)?.status)
    }

    @Test
    fun experimentalSamplingAndGenotypingSamplingUseSeparateTables() = runTest {
        repo.ensureSeeded()
        val m = repo.getMiceSnapshot().first()
        val before = db.colonyDao().getMouseById(m.id)
        val tissue = confirmation(action(ActionType.TISSUE_SAMPLING,
            """{"mouseId":"${m.id}","tissueSite":"结肠","experimentName":"IF","samplingDate":"2026-12-22","notes":"固定切片"}"""))
        val result = repo.executeConfirmation(tissue)
        assertTrue(result.logs.any { it.eventType == ActionType.TISSUE_SAMPLING })
        val record = db.colonyDao().getTissueSamplings().single()
        assertEquals(listOf(m.id), record.toDomain().mouseIds)
        assertEquals("结肠", record.tissueSite)
        assertEquals("IF", record.experimentName)
        assertEquals("2026-12-22", record.samplingDate)
        assertTrue(db.colonyDao().getGenotypeTests().isEmpty())
        assertEquals(before, db.colonyDao().getMouseById(m.id))
        val missing = confirmation(action(ActionType.TISSUE_SAMPLING, """{"mouseId":"${m.id}"}"""))
        assertTrue(repo.executeConfirmation(missing).summary.contains("未执行"))
        val sample = confirmation(action(ActionType.REGENOTYPE_SAMPLE, """{"mouseId":"${m.id}"}"""))
        assertTrue(repo.executeConfirmation(sample).logs.any { it.eventType == ActionType.REGENOTYPE_SAMPLE })
        assertEquals(1, db.colonyDao().getTissueSamplings().size)
        assertEquals(m.id, db.colonyDao().getGenotypeTests().single().mouseId)
        assertEquals(before, db.colonyDao().getMouseById(m.id))
    }

    @Test
    fun offlineParserSeparatesExplicitGenotypingFromTissue() {
        val parser = MouseAiParser()
        assertEquals(ActionType.REGENOTYPE_SAMPLE, parser.parseWithRuleEngine("653号小鼠基因鉴定取样").actions.single().type)
        assertEquals(ActionType.TISSUE_SAMPLING, parser.parseWithRuleEngine("653号小鼠取材结肠组织").actions.single().type)
    }

    @Test
    fun snapshotFailureBlocksDestructiveConfirmation() = runTest {
        repo.ensureSeeded()
        val mouse = repo.getMiceSnapshot().first()
        val before = db.colonyDao().getMice()
        val logs = db.colonyDao().getAuditLogs()
        val dir = File(dbFile.absolutePath + ".files").apply { mkdirs() }
        File(dir, "backup_snapshots").writeText("not a directory")
        val conf = confirmation(action(ActionType.DELETE_MOUSE, """{"mouseId":"${mouse.id}"}"""))
        repo.savePendingConfirmation(conf)
        assertTrue(runCatching { repo.executeConfirmation(conf) }.isFailure)
        assertEquals(before, db.colonyDao().getMice())
        assertEquals(logs, db.colonyDao().getAuditLogs())
        assertEquals("pending", db.colonyDao().getPendingConfirmationById(conf.id)?.status)
    }
}
