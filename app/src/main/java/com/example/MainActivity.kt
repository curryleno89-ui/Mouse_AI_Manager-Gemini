package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.data.ColonyRepository
import com.example.data.Mouse
import com.example.data.MouseIncompleteHelper
import com.example.data.MouseLabDatabase
import com.example.ui.AppRoute
import com.example.ui.MainViewModel
import com.example.ui.components.AdaptiveTopAppBar
import com.example.ui.components.AiAssistantLauncher
import com.example.ui.components.AiAssistantPanel
import com.example.ui.components.AiTemplatesSheetDialog
import com.example.ui.components.CollapsibleNavigationDrawer
import com.example.ui.components.ConfirmationReviewDialog
import com.example.ui.components.DataCenterDialog
import com.example.ui.components.ExecutionSuccessCard
import com.example.ui.components.GroupedNavigationRail
import com.example.ui.components.MoreRoutesBottomSheet
import com.example.ui.components.MouseDetailDialog
import com.example.ui.components.MouseLabBottomNavigationBar
import com.example.ui.components.NewMouseDialog
import com.example.ui.components.SettingsAndChangelogDialog
import com.example.ui.components.WindowSizeTier
import com.example.ui.components.windowSizeTierForWidth
import com.example.ui.screens.AuditLogScreen
import com.example.ui.screens.CageBoardScreen
import com.example.ui.screens.CageChangeSheetScreen
import com.example.ui.screens.GenotypingScreen
import com.example.ui.screens.IncompleteMiceScreen
import com.example.ui.screens.LitterManagerScreen
import com.example.ui.screens.MouseDashboardScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.WeaningAssistantScreen
import com.example.ui.screens.ZoneManagerScreen
import com.example.ui.theme.MouseLabSpacing
import com.example.ui.theme.MouseLabTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val db = MouseLabDatabase.getInstance(applicationContext)
        MainViewModel.Factory(ColonyRepository(db.colonyDao(), db.genotypingDao(), db,
            com.example.data.ColonyBackupStore(db, applicationContext.filesDir)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure Firebase App Check before composing UI / making Gemini AI calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            MouseLabTheme {
                MouseLabAppShell(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MouseLabAppShell(viewModel: MainViewModel) {
    val colony by viewModel.colony.collectAsStateWithLifecycle()
    val pendingConf by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val selectedZone by viewModel.selectedGlobalZone.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val bannerNotice by viewModel.bannerNotice.collectAsStateWithLifecycle()
    val executionResult by viewModel.executionResult.collectAsStateWithLifecycle()

    val boardStateHolder = rememberSaveableStateHolder()
    var currentRoute by rememberSaveable { mutableStateOf(AppRoute.OVERVIEW) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var showAiPanel by rememberSaveable { mutableStateOf(false) }
    var showMoreSheet by rememberSaveable { mutableStateOf(false) }
    var drawerExpanded by rememberSaveable { mutableStateOf(true) }
    var aiPrompt by rememberSaveable { mutableStateOf("") }
    var showTemplates by remember { mutableStateOf(false) }
    var showZoneDropdown by remember { mutableStateOf(false) }
    var showNewMouseMode by remember { mutableStateOf<Int?>(null) }
    var showNewMouseCageId by remember { mutableStateOf("") }
    var showDataCenter by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedMouse by remember { mutableStateOf<Mouse?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerNotice) {
        val msg = bannerNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg)
        viewModel.clearBanner()
    }

    LaunchedEffect(pendingConf?.id) {
        if (pendingConf != null) {
            showAiPanel = false
        }
    }

    val incompleteCount = remember(colony.mice) {
        MouseIncompleteHelper.getStats(colony.mice).totalIncomplete
    }

    fun navigateTo(route: AppRoute) {
        isFullscreen = false
        showMoreSheet = false
        currentRoute = route
    }

    BackHandler(enabled = isFullscreen || showAiPanel || showMoreSheet || currentRoute != AppRoute.OVERVIEW) {
        when {
            isFullscreen -> isFullscreen = false
            showAiPanel -> showAiPanel = false
            showMoreSheet -> showMoreSheet = false
            else -> navigateTo(AppRoute.OVERVIEW)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sizeTier = windowSizeTierForWidth(maxWidth)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isFullscreen) {
                    AdaptiveTopAppBar(
                        sizeTier = sizeTier,
                        selectedZone = selectedZone,
                        zones = colony.zones,
                        showZoneDropdown = showZoneDropdown,
                        onToggleZoneDropdown = { showZoneDropdown = it },
                        onSelectZone = { viewModel.setGlobalZone(it) },
                        onNewMouse = {
                            showNewMouseCageId = ""
                            showNewMouseMode = 0
                        },
                        onOpenDataCenter = { showDataCenter = true },
                        onOpenSettings = { showSettings = true }
                    )
                }
            },
            bottomBar = {
                if (!isFullscreen && sizeTier == WindowSizeTier.Compact) {
                    MouseLabBottomNavigationBar(
                        currentRoute = currentRoute,
                        showMoreSheet = showMoreSheet,
                        incompleteCount = incompleteCount,
                        onNavigate = { navigateTo(it) },
                        onOpenMore = { showMoreSheet = true }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isFullscreen && sizeTier == WindowSizeTier.Medium) {
                    GroupedNavigationRail(
                        currentRoute = currentRoute,
                        incompleteCount = incompleteCount,
                        onNavigate = { navigateTo(it) }
                    )
                } else if (!isFullscreen && sizeTier == WindowSizeTier.Expanded) {
                    CollapsibleNavigationDrawer(
                        currentRoute = currentRoute,
                        expanded = drawerExpanded,
                        incompleteCount = incompleteCount,
                        onToggleExpanded = { drawerExpanded = !drawerExpanded },
                        onNavigate = { navigateTo(it) }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!isFullscreen) {
                            executionResult?.let { res ->
                                Box(
                                    modifier = Modifier.padding(
                                        horizontal = MouseLabSpacing.md,
                                        vertical = MouseLabSpacing.xs
                                    )
                                ) {
                                    ExecutionSuccessCard(
                                        result = res,
                                        onDismiss = { viewModel.dismissExecutionResult() }
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (currentRoute) {
                                AppRoute.OVERVIEW -> OverviewScreen(
                                    colony = colony,
                                    selectedZone = selectedZone,
                                    onNavigate = { navigateTo(it) },
                                    onFillAiPrompt = {
                                        aiPrompt = it
                                        showAiPanel = true
                                    },
                                    onOpenNewMouse = {
                                        showNewMouseCageId = ""
                                        showNewMouseMode = 0
                                    },
                                    onOpenDataCenter = { showDataCenter = true },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                                    onOpenMorePanel = { showMoreSheet = true },
                                    onOpenAiAssistant = { showAiPanel = true }
                                )

                                AppRoute.INCOMPLETE -> IncompleteMiceScreen(
                                    colony = colony,
                                    viewModel = viewModel,
                                    onSelectMouse = { selectedMouse = it },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                AppRoute.DASHBOARD -> MouseDashboardScreen(
                                    colony = colony,
                                    selectedZone = selectedZone,
                                    viewModel = viewModel,
                                    onSelectMouse = { selectedMouse = it },
                                    onSelectZone = { viewModel.setGlobalZone(it) },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                AppRoute.BOARD -> boardStateHolder.SaveableStateProvider("cage_board") { CageBoardScreen(
                                    onPickWeaning = {
                                        viewModel.openWeaningBoard = true
                                        navigateTo(AppRoute.WEANING)
                                    },
                                    colony = colony,
                                    selectedZone = selectedZone,
                                    viewModel = viewModel,
                                    onSelectMouse = { selectedMouse = it },
                                    onQuickAddMouse = { cid ->
                                        showNewMouseCageId = cid
                                        showNewMouseMode = 0
                                    },
                                    onQuickAddLitter = { cid ->
                                        showNewMouseCageId = cid
                                        showNewMouseMode = 1
                                    },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                }

                                AppRoute.LITTERS -> LitterManagerScreen(
                                    colony = colony,
                                    selectedZone = selectedZone,
                                    viewModel = viewModel,
                                    onSelectMouse = { selectedMouse = it },
                                    onOpenRegisterLitter = {
                                        showNewMouseCageId = ""
                                        showNewMouseMode = 1
                                    },
                                    onNavigateToWeaning = { navigateTo(AppRoute.WEANING) },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                AppRoute.WEANING -> WeaningAssistantScreen(
                                    onGenotyping = { navigateTo(AppRoute.GENOTYPING) },
                                    colony = colony,
                                    selectedZone = selectedZone,
                                    viewModel = viewModel,
                                    onSelectMouse = { selectedMouse = it },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                AppRoute.GENOTYPING -> GenotypingScreen(
                                    colony = colony,
                                    selectedZone = selectedZone,
                                    viewModel = viewModel,
                                    onSelectMouse = { selectedMouse = it },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                AppRoute.CAGE_CHANGE -> CageChangeSheetScreen(
                                    colony = colony,
                                    viewModel = viewModel,
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                AppRoute.ZONES -> ZoneManagerScreen(
                                    colony = colony,
                                    viewModel = viewModel,
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )

                                AppRoute.AUDIT -> AuditLogScreen(
                                    colony = colony,
                                    onSelectMouse = { selectedMouse = it },
                                    isFullscreen = isFullscreen,
                                    onToggleFullscreen = { isFullscreen = !isFullscreen }
                                )
                            }
                        }
                    }

                    if (!isFullscreen && !showAiPanel && currentRoute != AppRoute.OVERVIEW) {
                        AiAssistantLauncher(
                            aiState = aiState,
                            onClick = { showAiPanel = true },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(MouseLabSpacing.md)
                        )
                    }
                }
            }
        }

        if (showMoreSheet) {
            MoreRoutesBottomSheet(
                currentRoute = currentRoute,
                incompleteCount = incompleteCount,
                onSelectRoute = { navigateTo(it) },
                onDismiss = { showMoreSheet = false }
            )
        }

        if (showAiPanel) {
            AiAssistantPanel(
                sizeTier = sizeTier,
                currentRoute = currentRoute,
                selectedZone = selectedZone,
                prompt = aiPrompt,
                onPromptChange = { aiPrompt = it },
                aiState = aiState,
                onSubmitDeepSeek = { key -> viewModel.parseCommand(aiPrompt, deepSeekKey = key) },
                onSubmitGemini = { viewModel.parseCommand(aiPrompt, forceRuleEngine = false) },
                onSubmitRuleEngine = { viewModel.parseCommand(aiPrompt, forceRuleEngine = true) },
                onOpenTemplates = { showTemplates = true },
                onDismissError = { viewModel.dismissAiError() },
                onDismiss = { showAiPanel = false }
            )
        }
    }

    if (showTemplates) {
        AiTemplatesSheetDialog(
            onPickTemplate = { tmpl, runRule ->
                aiPrompt = tmpl
                showTemplates = false
                if (runRule) viewModel.parseCommand(tmpl, forceRuleEngine = true)
            },
            onDismiss = { showTemplates = false }
        )
    }

    pendingConf?.let { conf ->
        ConfirmationReviewDialog(
            confirmation = conf,
            onUpdateAction = { viewModel.updatePendingAction(conf, it) },
            onRemoveAction = { viewModel.removePendingAction(conf, it) },
            onResolveCandidate = { actionId, queryRef, chosenMouseId ->
                viewModel.resolveClarificationMouse(conf, actionId, queryRef, chosenMouseId)
            },
            onConfirm = {
                viewModel.confirmPending(conf)
                aiPrompt = ""
            },
            onReject = { viewModel.rejectPending(conf.id) }
        )
    }

    showNewMouseMode?.let { mode ->
        NewMouseDialog(
            colony = colony,
            initialMode = mode,
            initialCageId = showNewMouseCageId,
            viewModel = viewModel,
            onDismiss = {
                showNewMouseMode = null
                showNewMouseCageId = ""
            }
        )
    }

    selectedMouse?.let { m ->
        val fresh = colony.mice.find { it.id == m.id } ?: m
        MouseDetailDialog(
            mouse = fresh,
            colony = colony,
            viewModel = viewModel,
            onDismiss = { selectedMouse = null }
        )
    }

    if (showDataCenter) {
        DataCenterDialog(
            colony = colony,
            viewModel = viewModel,
            onDismiss = { showDataCenter = false }
        )
    }

    if (showSettings) {
        SettingsAndChangelogDialog(colony = colony, viewModel = viewModel, onDismiss = { showSettings = false })
    }
}
