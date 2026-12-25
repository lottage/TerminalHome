package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.prefs.WallpaperMode
import com.example.ui.components.AiChatPane
import com.example.ui.components.AppDrawerPane
import com.example.ui.components.ContextualSettingsSheet
import com.example.ui.components.FileExplorerPane
import com.example.ui.components.GroveAgentsSheet
import com.example.ui.components.HuggingFacePortalSheet
import com.example.ui.components.SettingsContext
import com.example.ui.components.SharedRagSheet
import com.example.ui.components.TelemetryTopHeader
import com.example.ui.components.TerminalHomePane
import com.example.ui.components.ThemeEngineSheet
import com.example.ui.components.WebBrowserPane
import com.example.ui.theme.LocalTerminalPalette
import com.example.ui.theme.TermHomeTheme
import com.example.viewmodel.LauncherEvent
import com.example.viewmodel.LauncherViewModel
import kotlinx.coroutines.launch

@Composable
fun TermHomeApp(
    viewModel: LauncherViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val terminalLines by viewModel.terminalLines.collectAsStateWithLifecycle()
    val commandInput by viewModel.commandInput.collectAsStateWithLifecycle()
    val fuzzyResults by viewModel.fuzzyResults.collectAsStateWithLifecycle()

    val enrichedApps by viewModel.enrichedApps.collectAsStateWithLifecycle()
    val drawerApps by viewModel.filteredDrawerApps.collectAsStateWithLifecycle()
    val drawerSearch by viewModel.drawerSearch.collectAsStateWithLifecycle()
    val selectedFolderFilter by viewModel.selectedFolderFilter.collectAsStateWithLifecycle()
    val uiLayoutConfig by viewModel.uiLayoutConfig.collectAsStateWithLifecycle()
    val defaultSearchEngine by viewModel.defaultSearchEngine.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val aliases by viewModel.aliases.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()

    val activeWebUrl by viewModel.activeWebUrl.collectAsStateWithLifecycle()
    val recentWebUrls by viewModel.recentWebUrls.collectAsStateWithLifecycle()

    val currentFsLocation by viewModel.currentFsLocation.collectAsStateWithLifecycle()
    val fsEntries by viewModel.fsEntries.collectAsStateWithLifecycle()
    val mountedDirs by viewModel.mountedDirs.collectAsStateWithLifecycle()
    val filePreview by viewModel.filePreview.collectAsStateWithLifecycle()

    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val googleAccount by viewModel.googleAccount.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val aiStreamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val localTestStatus by viewModel.localTestStatus.collectAsStateWithLifecycle()
    val localDiscoveredModels by viewModel.localDiscoveredModels.collectAsStateWithLifecycle()
    val hfSearchResults by viewModel.hfSearchResults.collectAsStateWithLifecycle()
    val hfIsSearching by viewModel.hfIsSearching.collectAsStateWithLifecycle()
    val hfSearchError by viewModel.hfSearchError.collectAsStateWithLifecycle()
    val hfExpandedRepoFiles by viewModel.hfExpandedRepoFiles.collectAsStateWithLifecycle()
    val hfLoadingRepoFiles by viewModel.hfLoadingRepoFiles.collectAsStateWithLifecycle()
    val hfDownloadProgress by viewModel.hfDownloadProgress.collectAsStateWithLifecycle()
    val hfDownloadedModels by viewModel.hfDownloadedModels.collectAsStateWithLifecycle()
    val customWallpaperBitmap by viewModel.customWallpaperBitmap.collectAsStateWithLifecycle()
    val devHudSummary by viewModel.devHudSummary.collectAsStateWithLifecycle()
    val clearWebCacheToken by viewModel.clearWebCacheToken.collectAsStateWithLifecycle()
    val remoteWorkspaceStatus by viewModel.remoteWorkspaceStatus.collectAsStateWithLifecycle()
    val githubRepos by viewModel.githubRepos.collectAsStateWithLifecycle()
    val ragDocuments by viewModel.ragDocuments.collectAsStateWithLifecycle()
    val ragStatus by viewModel.ragStatus.collectAsStateWithLifecycle()
    val ragIsIndexing by viewModel.ragIsIndexing.collectAsStateWithLifecycle()
    val ragPreviewMatches by viewModel.ragPreviewMatches.collectAsStateWithLifecycle()
    val voicePlaybackState by viewModel.voicePlaybackState.collectAsStateWithLifecycle()
    val notebookSources by viewModel.notebookSources.collectAsStateWithLifecycle()
    val workspaceTextFiles by viewModel.workspaceTextFiles.collectAsStateWithLifecycle()
    val pendingAiImage by viewModel.pendingAiImage.collectAsStateWithLifecycle()
    val pendingAiFile by viewModel.pendingAiFile.collectAsStateWithLifecycle()
    val isImageGenMode by viewModel.isImageGenMode.collectAsStateWithLifecycle()
    val stackSnapshot by viewModel.stackSnapshot.collectAsStateWithLifecycle()
    val stackStatusMessage by viewModel.stackStatusMessage.collectAsStateWithLifecycle()
    val watchSyncStatus by viewModel.watchSyncStatus.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.trySilentAutoSignIn(context)
    }

    // Dynamically enable/clear FLAG_SHOW_WALLPAPER on the Activity window when System Wallpaper mode is active
    DisposableEffect(context, uiLayoutConfig.wallpaperMode) {
        val window = (context as? Activity)?.window
        if (window != null) {
            if (uiLayoutConfig.wallpaperMode == WallpaperMode.SYSTEM) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                window.setBackgroundDrawableResource(android.R.color.transparent)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            }
        }
        onDispose { }
    }

    var showThemeSheet by remember { mutableStateOf(false) }
    var showContextSettings by remember { mutableStateOf(false) }
    var showSharedRagSheet by remember { mutableStateOf(false) }
    var showHuggingFacePortal by remember { mutableStateOf(false) }
    var showGroveAgentsSheet by remember { mutableStateOf(false) }
    var webChromeVisible by remember { mutableStateOf(true) }

    // Swipe-up App Drawer state + sub-tab (0 = APPS, 1 = FILES)
    var isAppDrawerOpen by remember { mutableStateOf(false) }
    var appDrawerSubTab by remember { mutableIntStateOf(0) }

    // Chat pane sub-tab (0 = CHAT, 1 = FILES)
    var chatPaneSubTab by remember { mutableIntStateOf(0) }

    // 3-page HorizontalPager centered on Home CLI:
    // Page 0 = WEB (swipe right from Home)
    // Page 1 = CLI (Home center)
    // Page 2 = CHAT + FILES (swipe left from Home)
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })

    LaunchedEffect(pagerState.currentPage, activeWebUrl) {
        if (pagerState.currentPage != 0 || activeWebUrl == null) {
            webChromeVisible = true
        }
    }

    val activeSettingsContext = when {
        isAppDrawerOpen -> if (appDrawerSubTab == 0) SettingsContext.APPS else SettingsContext.FILES
        pagerState.currentPage == 0 -> SettingsContext.WEB
        pagerState.currentPage == 2 -> if (chatPaneSubTab == 0) SettingsContext.CHAT else SettingsContext.FILES
        else -> SettingsContext.TERM
    }

    val mountTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.onSafTreeMounted(uri)
        }
    }

    val pickDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openArbitraryPickedUri(uri)
        }
    }

    val pickAiImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onAiImagePicked(uri)
        }
    }

    val pickAiAttachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onAiFileAttachmentPicked(uri)
        }
    }

    val pickNotebookDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onNotebookDocPicked(uri)
        }
    }

    val pickRagFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            viewModel.indexRagDocumentUris(uris)
        }
    }

    val pickRagFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.indexRagSafFolder(uri)
        }
    }

    val pickWallpaperLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onCustomWallpaperPicked(uri)
        }
    }

    val pickGgufLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onGgufModelPicked(uri)
        }
    }

    var pendingWatchPingAfterPermission by remember { mutableStateOf(false) }
    val requestNotificationsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldPing = pendingWatchPingAfterPermission
        pendingWatchPingAfterPermission = false
        if (granted) {
            if (shouldPing) viewModel.sendWatchTestNotification()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Notification permission denied; watch alert mirroring requires it on Android 13+.")
            }
        }
    }

    val sendWatchPingWithPermission: () -> Unit = {
        val needsRuntimePerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            aiConfig.stackConfig.watchMirrorNotifications &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        if (needsRuntimePerm) {
            pendingWatchPingAfterPermission = true
            requestNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.sendWatchTestNotification()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                LauncherEvent.RequestMountFolder -> mountTreeLauncher.launch(null)
                LauncherEvent.RequestPickDocument -> pickDocumentLauncher.launch(arrayOf("*/*"))
                LauncherEvent.RequestPickWallpaper -> pickWallpaperLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
                LauncherEvent.OpenThemeSheet -> showThemeSheet = true
                LauncherEvent.OpenHuggingFacePortal -> {
                    viewModel.refreshDownloadedGgufModels()
                    showHuggingFacePortal = true
                }
                LauncherEvent.OpenGroveAgentsSheet -> {
                    showGroveAgentsSheet = true
                }
                is LauncherEvent.SwitchPage -> {
                    isAppDrawerOpen = false
                    pagerState.animateScrollToPage(event.pageIndex.coerceIn(0, 2))
                }
                is LauncherEvent.OpenAppDrawer -> {
                    appDrawerSubTab = if (event.showFilesTab) 1 else 0
                    isAppDrawerOpen = true
                }
                is LauncherEvent.ShowToast -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    // Back handling: preview -> files up -> close app drawer -> close web page -> return to center TERM
    val interceptBack = filePreview != null || isAppDrawerOpen || pagerState.currentPage != 1 || activeWebUrl != null
    BackHandler(enabled = interceptBack) {
        when {
            filePreview != null -> viewModel.dismissFilePreview()
            isAppDrawerOpen -> {
                if (appDrawerSubTab == 1 && viewModel.navigateUp()) Unit
                else isAppDrawerOpen = false
            }
            pagerState.currentPage == 2 && chatPaneSubTab == 1 -> {
                if (!viewModel.navigateUp()) chatPaneSubTab = 0
            }
            pagerState.currentPage == 0 && activeWebUrl != null -> {
                viewModel.closeActiveWebPage()
            }
            pagerState.currentPage != 1 -> {
                scope.launch { pagerState.animateScrollToPage(1) }
            }
        }
    }

    TermHomeTheme(themeConfig = themeConfig) {
        val palette = LocalTerminalPalette.current
        val hasWallpaper = uiLayoutConfig.wallpaperMode != WallpaperMode.NONE
        val showTopHeader = !(pagerState.currentPage == 0 && activeWebUrl != null && uiLayoutConfig.webAutoHideAddressBar && !webChromeVisible)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (hasWallpaper) Color.Transparent else palette.background)
        ) {
            if (uiLayoutConfig.wallpaperMode == WallpaperMode.CUSTOM_IMAGE && customWallpaperBitmap != null) {
                Image(
                    bitmap = customWallpaperBitmap!!.asImageBitmap(),
                    contentDescription = "Custom wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (hasWallpaper) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.background.copy(alpha = uiLayoutConfig.wallpaperScrimAlpha))
                )
            }

            Scaffold(
                containerColor = if (hasWallpaper) Color.Transparent else palette.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                modifier = Modifier.fillMaxSize()
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    AnimatedVisibility(
                        visible = showTopHeader,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        TelemetryTopHeader(
                            telemetry = telemetry,
                            aiMode = aiConfig.mode,
                            activePage = pagerState.currentPage,
                            isAppDrawerOpen = isAppDrawerOpen,
                            activeSettingsContext = activeSettingsContext,
                            hasWallpaper = hasWallpaper,
                            devHudSummary = if (uiLayoutConfig.showDevHud) devHudSummary else null,
                            onSelectPage = { page ->
                                isAppDrawerOpen = false
                                scope.launch { pagerState.animateScrollToPage(page) }
                            },
                            onToggleAppDrawer = {
                                if (!isAppDrawerOpen) appDrawerSubTab = 0
                                isAppDrawerOpen = !isAppDrawerOpen
                            },
                            onOpenThemeSheet = { showThemeSheet = true },
                            onOpenContextSettings = { showContextSettings = true },
                            stackBadgeText = if (aiConfig.stackConfig.isConfigured()) {
                                val a = stackSnapshot.activeAgentCount
                                val ask = stackSnapshot.pendingApprovals
                                if (ask > 0) "STK!$ask" else if (stackSnapshot.isReachable) "STK:${a}A" else "STK:OFF"
                            } else null,
                            stackOnline = stackSnapshot.isReachable,
                            onTapStackBadge = {
                                isAppDrawerOpen = false
                                viewModel.selectAiWorkspace(com.example.ai.AiSuiteWorkspace.STACK)
                                scope.launch { pagerState.animateScrollToPage(2) }
                            }
                        )
                    }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    val density = LocalDensity.current
                    val basePagerFling = PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1),
                        snapPositionalThreshold = 0.48f
                    )
                    val dampedPagerFling = remember(basePagerFling, density) {
                        val minFlingVelocityPx = with(density) { 540.dp.toPx() }
                        object : TargetedFlingBehavior {
                            override suspend fun ScrollScope.performFling(
                                initialVelocity: Float,
                                onRemainingDistanceUpdated: (Float) -> Unit
                            ): Float {
                                // Ignore casual/accidental low-velocity horizontal flicks so vertical scrolling & browsing stay steady
                                val effectiveVelocity = if (kotlin.math.abs(initialVelocity) < minFlingVelocityPx) {
                                    0f
                                } else {
                                    initialVelocity * 0.72f
                                }
                                return with(basePagerFling) {
                                    performFling(effectiveVelocity, onRemainingDistanceUpdated)
                                }
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        // Lock horizontal pager dragging while actively browsing a live webpage in the embedded WebView
                        userScrollEnabled = !(pagerState.currentPage == 0 && activeWebUrl != null),
                        flingBehavior = dampedPagerFling,
                        beyondViewportPageCount = 0,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (page) {
                            // Swipe Right -> Internet / Chromium Web Pane
                            0 -> WebBrowserPane(
                                activeUrl = activeWebUrl,
                                recentUrls = recentWebUrls,
                                urlShortcuts = shortcuts.filter { it.shortcutType == "URL" },
                                defaultSearchEngine = defaultSearchEngine,
                                layoutConfig = uiLayoutConfig,
                                clearWebCacheToken = clearWebCacheToken,
                                onSelectSearchEngine = viewModel::setDefaultSearchEngine,
                                onNavigate = viewModel::navigateWebPane,
                                onClosePage = viewModel::closeActiveWebPage,
                                onOpenExternal = viewModel::openUrl,
                                onToggleDesktopMode = viewModel::setWebDesktopMode,
                                onOpenWebSettings = { showContextSettings = true },
                                onBrowserChromeVisibleChanged = { visible -> webChromeVisible = visible },
                                onReturnToTerminal = {
                                    webChromeVisible = true
                                    scope.launch { pagerState.animateScrollToPage(1) }
                                }
                            )

                            // Center Home -> Terminal CLI (Swipe Up for App Drawer)
                            1 -> TerminalHomePane(
                                cwdPath = currentFsLocation.displayPath(),
                                pinnedApps = enrichedApps.filter { it.isPinned },
                                pinnedShortcuts = shortcuts.filter { it.isPinned },
                                terminalLines = terminalLines,
                                commandInput = commandInput,
                                fuzzyResults = fuzzyResults,
                                layoutConfig = uiLayoutConfig,
                                onCommandInputChange = viewModel::updateCommandInput,
                                onSubmitCommand = { viewModel.submitCommand() },
                                onAutocompleteTab = viewModel::autocompleteTab,
                                onHistoryUp = { viewModel.cycleHistory(up = true) },
                                onHistoryDown = { viewModel.cycleHistory(up = false) },
                                onExecuteAction = viewModel::executeAction,
                                onQuickCommand = { cmd -> viewModel.submitCommand(cmd) },
                                onSwipeUpOpenDrawer = {
                                    appDrawerSubTab = 0
                                    isAppDrawerOpen = true
                                }
                            )

                            // Swipe Left -> Chat Pane with CHAT | FILES sub-tabs
                            2 -> Column(modifier = Modifier.fillMaxSize()) {
                                SubTabStrip(
                                    firstLabel = "CHAT",
                                    secondLabel = "FILES",
                                    selectedIndex = chatPaneSubTab,
                                    firstTag = "chat_subtab_chat",
                                    secondTag = "chat_subtab_files",
                                    onSelect = { chatPaneSubTab = it }
                                )
                                if (chatPaneSubTab == 0) {
                                    AiChatPane(
                                        aiConfig = aiConfig,
                                        googleAccount = googleAccount,
                                        messages = chatMessages,
                                        streamState = aiStreamState,
                                        voiceState = voicePlaybackState,
                                        notebookSources = notebookSources,
                                        workspaceTextFiles = workspaceTextFiles,
                                        pendingImage = pendingAiImage,
                                        pendingFileAttachment = pendingAiFile,
                                        isImageGenMode = isImageGenMode,
                                        ragEnabledCount = ragDocuments.count { it.enabled },
                                        downloadedModelCount = hfDownloadedModels.size,
                                        onOpenSharedRag = { showSharedRagSheet = true },
                                        onOpenHuggingFacePortal = {
                                            viewModel.refreshDownloadedGgufModels()
                                            showHuggingFacePortal = true
                                        },
                                        onSignInGoogle = { viewModel.signInWithGoogle(context) },
                                        onSelectWorkspace = viewModel::selectAiWorkspace,
                                        onUpdateAiConfig = viewModel::updateAiConfig,
                                        onToggleImageGenMode = viewModel::toggleImageGenMode,
                                        onOpenAiSettings = { showContextSettings = true },
                                        onRequestPickImage = {
                                            pickAiImageLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onRequestPickFileAttachment = {
                                            pickAiAttachmentLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
                                        },
                                        onClearAttachments = viewModel::clearAiAttachments,
                                        onAddNotebookWorkspaceFile = viewModel::addNotebookWorkspaceFile,
                                        onRequestPickNotebookDoc = {
                                            pickNotebookDocLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
                                        },
                                        onAddNotebookUrl = viewModel::addNotebookUrlSource,
                                        onAddNotebookNote = viewModel::addNotebookNoteSource,
                                        onToggleNotebookSource = viewModel::toggleNotebookSource,
                                        onRemoveNotebookSource = viewModel::removeNotebookSource,
                                        onGenerateNotebookStudio = viewModel::generateNotebookStudio,
                                        onSendPrompt = { prompt -> viewModel.sendAiPrompt(prompt, mirrorToTerminal = false) },
                                        onSpeakMessage = viewModel::speakMessage,
                                        onPlayPodcast = viewModel::playPodcast,
                                        onStopVoice = viewModel::stopVoicePlayback,
                                        onSaveGeneratedImage = viewModel::saveGeneratedImageToWorkspace,
                                        onSaveArtifactToWorkspace = viewModel::saveArtifactToWorkspace,
                                        onApproveAgentAction = viewModel::approveAgentAction,
                                        onRejectAgentAction = viewModel::rejectAgentAction,
                                        onClearChat = viewModel::clearAiChat,
                                        modifier = Modifier.weight(1f),
                                        stackSnapshot = stackSnapshot,
                                        watchSyncStatus = watchSyncStatus,
                                        onProbeStack = { viewModel.probeAiStack(syncWatch = true) },
                                        onSyncWatchNow = viewModel::syncWatchFaceNow,
                                        onSendWatchPing = sendWatchPingWithPermission,
                                        onOpenCockpit = viewModel::openStoneSageCockpit,
                                        onOpenGroveAgents = {
                                            viewModel.probeAiStack(syncWatch = false)
                                            showGroveAgentsSheet = true
                                        },
                                        onRespondApproval = viewModel::respondToApproval
                                    )
                                } else {
                                    FileExplorerPane(
                                        currentLocation = currentFsLocation,
                                        entries = fsEntries,
                                        mountedDirs = mountedDirs,
                                        filePreview = filePreview,
                                        onNavigateInto = viewModel::navigateInto,
                                        onNavigateUp = { viewModel.navigateUp() },
                                        onSwitchToWorkspace = viewModel::switchToLocalWorkspace,
                                        onSwitchToSystemRoot = viewModel::switchToSystemRoot,
                                        onSwitchToModelsDir = viewModel::switchToModelsDirectory,
                                        onSwitchToMounted = viewModel::switchToMountedDir,
                                        onUnmountDir = viewModel::unmountDir,
                                        onRequestMountFolder = { mountTreeLauncher.launch(null) },
                                        onRequestPickFile = { pickDocumentLauncher.launch(arrayOf("*/*")) },
                                        onCreateFile = viewModel::createWorkspaceFile,
                                        onCreateFolder = viewModel::createWorkspaceFolder,
                                        onDeleteLocalEntry = viewModel::deleteWorkspaceEntry,
                                        onOpenWithSystemHandler = viewModel::openEntryWithSystemHandler,
                                        onSavePreviewEdits = viewModel::savePreviewEdits,
                                        onDismissPreview = viewModel::dismissFilePreview,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Swipe-Up Full-Screen App Drawer Overlay with APPS | FILES sub-tabs
                    // Collapses smoothly when swiping down on the handle OR at the top of the app/file list
                    var drawerPullOffsetPx by remember { mutableFloatStateOf(0f) }
                    LaunchedEffect(isAppDrawerOpen) {
                        if (!isAppDrawerOpen) drawerPullOffsetPx = 0f
                    }
                    val collapseThresholdPx = with(density) { 104.dp.toPx() }
                    val drawerCollapseConnection = remember(collapseThresholdPx) {
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                // If the user already pulled the drawer down and now drags back up, restore offset first
                                if (drawerPullOffsetPx > 0f && available.y < 0f) {
                                    val newOffset = (drawerPullOffsetPx + available.y).coerceAtLeast(0f)
                                    val consumedY = newOffset - drawerPullOffsetPx
                                    drawerPullOffsetPx = newOffset
                                    return Offset(0f, consumedY)
                                }
                                return Offset.Zero
                            }

                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset {
                                // Inner LazyGrid / LazyColumn is at the top of its list and received extra downward drag
                                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                                    drawerPullOffsetPx = (drawerPullOffsetPx + available.y * 0.85f).coerceAtLeast(0f)
                                    return Offset(0f, available.y)
                                }
                                return Offset.Zero
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                if (drawerPullOffsetPx > 0f) {
                                    if (drawerPullOffsetPx >= collapseThresholdPx || available.y > 900f) {
                                        drawerPullOffsetPx = 0f
                                        isAppDrawerOpen = false
                                    } else {
                                        drawerPullOffsetPx = 0f
                                    }
                                    return available
                                }
                                return Velocity.Zero
                            }

                            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                                if (drawerPullOffsetPx >= collapseThresholdPx) {
                                    drawerPullOffsetPx = 0f
                                    isAppDrawerOpen = false
                                } else {
                                    drawerPullOffsetPx = 0f
                                }
                                return Velocity.Zero
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isAppDrawerOpen,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                        ),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(drawerCollapseConnection)
                                .graphicsLayer { translationY = drawerPullOffsetPx.coerceAtLeast(0f) }
                                .background(palette.background)
                        ) {
                            // Swipe-Down Drag Handle + Close Button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.surface)
                                    .pointerInput(collapseThresholdPx) {
                                        detectVerticalDragGestures(
                                            onDragEnd = {
                                                if (drawerPullOffsetPx >= collapseThresholdPx * 0.7f) {
                                                    isAppDrawerOpen = false
                                                }
                                                drawerPullOffsetPx = 0f
                                            },
                                            onDragCancel = { drawerPullOffsetPx = 0f }
                                        ) { _, dragAmount ->
                                            drawerPullOffsetPx = (drawerPullOffsetPx + dragAmount).coerceAtLeast(0f)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Spacer(modifier = Modifier.width(48.dp))
                                Box(
                                    modifier = Modifier
                                        .width(44.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(palette.textMuted.copy(alpha = 0.55f))
                                )
                                IconButton(
                                    onClick = { isAppDrawerOpen = false },
                                    modifier = Modifier.testTag("close_app_drawer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Close app drawer",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // APPS | FILES Sub-Tabs inside App Drawer
                            SubTabStrip(
                                firstLabel = "APPS",
                                secondLabel = "FILES",
                                selectedIndex = appDrawerSubTab,
                                firstTag = "drawer_subtab_apps",
                                secondTag = "drawer_subtab_files",
                                onSelect = { appDrawerSubTab = it }
                            )

                            if (appDrawerSubTab == 0) {
                                AppDrawerPane(
                                    apps = drawerApps,
                                    allApps = enrichedApps,
                                    folders = folders,
                                    aliases = aliases,
                                    shortcuts = shortcuts,
                                    searchQuery = drawerSearch,
                                    selectedFolderFilter = selectedFolderFilter,
                                    sortMode = sortMode,
                                    layoutConfig = uiLayoutConfig,
                                    onSearchQueryChange = viewModel::updateDrawerSearch,
                                    onSelectFolderFilter = viewModel::setSelectedFolderFilter,
                                    onSelectAutoCategory = viewModel::selectAutoCategoryFilter,
                                    onSelectSortMode = viewModel::setSortMode,
                                    onToggleGridView = viewModel::toggleAppGridView,
                                    onAutoOrganizeFolders = viewModel::autoOrganizeCustomFolders,
                                    onLaunchApp = viewModel::launchApp,
                                    onOpenAppInfo = viewModel::openAppInfo,
                                    onTogglePinApp = viewModel::togglePinApp,
                                    onSetAppInFolder = viewModel::setAppInFolder,
                                    onCreateFolder = viewModel::createFolder,
                                    onDeleteFolder = viewModel::deleteFolder,
                                    onSaveAlias = viewModel::saveAlias,
                                    onDeleteAlias = viewModel::deleteAlias,
                                    onAddShortcut = { label, target, type ->
                                        viewModel.addShortcut(label, target, type, isPinned = true)
                                    },
                                    onDeleteShortcut = viewModel::deleteShortcut,
                                    onExecuteAction = viewModel::executeAction,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                FileExplorerPane(
                                    currentLocation = currentFsLocation,
                                    entries = fsEntries,
                                    mountedDirs = mountedDirs,
                                    filePreview = filePreview,
                                    onNavigateInto = viewModel::navigateInto,
                                    onNavigateUp = { viewModel.navigateUp() },
                                    onSwitchToWorkspace = viewModel::switchToLocalWorkspace,
                                    onSwitchToSystemRoot = viewModel::switchToSystemRoot,
                                    onSwitchToModelsDir = viewModel::switchToModelsDirectory,
                                    onSwitchToMounted = viewModel::switchToMountedDir,
                                    onUnmountDir = viewModel::unmountDir,
                                    onRequestMountFolder = { mountTreeLauncher.launch(null) },
                                    onRequestPickFile = { pickDocumentLauncher.launch(arrayOf("*/*")) },
                                    onCreateFile = viewModel::createWorkspaceFile,
                                    onCreateFolder = viewModel::createWorkspaceFolder,
                                    onDeleteLocalEntry = viewModel::deleteWorkspaceEntry,
                                    onOpenWithSystemHandler = viewModel::openEntryWithSystemHandler,
                                    onSavePreviewEdits = viewModel::savePreviewEdits,
                                    onDismissPreview = viewModel::dismissFilePreview,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        if (showThemeSheet) {
            ThemeEngineSheet(
                currentConfig = themeConfig,
                layoutConfig = uiLayoutConfig,
                onSelectPreset = viewModel::setThemePreset,
                onApplyCustomHex = viewModel::setCustomHexTheme,
                onSetWallpaperMode = viewModel::setWallpaperMode,
                onSetWallpaperScrim = viewModel::setWallpaperScrimAlpha,
                onPickWallpaperPhoto = {
                    pickWallpaperLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClearWallpaper = viewModel::clearCustomWallpaper,
                onDismiss = { showThemeSheet = false }
            )
        }

        if (showContextSettings) {
            val devDiagLines = remember(showContextSettings, telemetry) {
                viewModel.getDevDiagnosticsLines()
            }
            ContextualSettingsSheet(
                context = activeSettingsContext,
                layoutConfig = uiLayoutConfig,
                sortMode = sortMode,
                defaultSearchEngine = defaultSearchEngine,
                shortcuts = shortcuts,
                mountedDirs = mountedDirs,
                aiConfig = aiConfig,
                googleAccount = googleAccount,
                githubRepos = githubRepos,
                remoteWorkspaceStatus = remoteWorkspaceStatus,
                notebookSourceCount = notebookSources.size,
                localTestStatus = localTestStatus,
                localDiscoveredModels = localDiscoveredModels,
                downloadedModelCount = hfDownloadedModels.size,
                devDiagnosticsLines = devDiagLines,
                onSignInGoogle = { viewModel.signInWithGoogle(context) },
                onSignOutGoogle = { viewModel.signOutGoogle(context) },
                onUpdateDailyQuota = viewModel::updatePersonalDailyQuota,
                onSetSearchEngine = viewModel::setDefaultSearchEngine,
                onSetWebOpenExternal = viewModel::setWebOpenExternalByDefault,
                onSetWebAutoHideAddressBar = viewModel::setWebAutoHideAddressBar,
                onSetWebDesktopMode = viewModel::setWebDesktopMode,
                onSetWebJavaScriptEnabled = viewModel::setWebJavaScriptEnabled,
                onSetWebDomStorageEnabled = viewModel::setWebDomStorageEnabled,
                onSetWebBlockThirdPartyCookies = viewModel::setWebBlockThirdPartyCookies,
                onSetWebForceDark = viewModel::setWebForceDark,
                onSetWebTextZoom = viewModel::setWebTextZoom,
                onSetWebSupportZoom = viewModel::setWebSupportZoom,
                onClearBrowserData = viewModel::clearBrowserData,
                onAddUrlShortcut = { label, url ->
                    viewModel.addShortcut(label, url, "URL", isPinned = true)
                },
                onDeleteShortcut = viewModel::deleteShortcut,
                onSetAppGridColumns = viewModel::setAppGridColumns,
                onSetAppDensity = viewModel::setAppDensity,
                onSetAppDefaultGridView = viewModel::setAppDefaultGridView,
                onSetShowAppBadges = viewModel::setShowAppBadges,
                onSetSortMode = viewModel::setSortMode,
                onAutoSortFolders = viewModel::autoOrganizeCustomFolders,
                onSetTerminalFontSize = viewModel::setTerminalFontSize,
                onSetShowPinnedDock = viewModel::setShowPinnedDock,
                onSetShowAccessoryKeys = viewModel::setShowAccessoryKeys,
                onSetShowDevHud = viewModel::setShowDevHud,
                onSetWallpaperMode = viewModel::setWallpaperMode,
                onSetWallpaperScrim = viewModel::setWallpaperScrimAlpha,
                onPickWallpaperPhoto = {
                    pickWallpaperLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClearTerminal = viewModel::clearTerminalBuffer,
                onRunCliCommand = { cmd -> viewModel.submitCommand(cmd) },
                onOpenThemeSheet = { showThemeSheet = true },
                onOpenHomeSettings = { viewModel.openSystemSettings("home") },
                onOpenSystemSettingsSection = { sec -> viewModel.openSystemSettings(sec) },
                onSetFileSortMode = viewModel::setFileSortMode,
                onSetShowHiddenFiles = viewModel::setShowHiddenFiles,
                onRequestMountFolder = { mountTreeLauncher.launch(null) },
                onUnmountDir = viewModel::unmountDir,
                onUpdateAiConfig = viewModel::updateAiConfig,
                onSelectAiMode = viewModel::setAiBackendMode,
                onUpdateLocalAiConfig = viewModel::updateLocalApiConfig,
                onTestLocalAi = viewModel::testLocalApiConnection,
                onPickGgufModel = { pickGgufLauncher.launch(arrayOf("*/*")) },
                onOpenHuggingFacePortal = {
                    viewModel.refreshDownloadedGgufModels()
                    showHuggingFacePortal = true
                },
                onTestGitHub = viewModel::testGitHubConnection,
                onLoadGitHubRepos = viewModel::loadGitHubRepos,
                onTestWebDav = viewModel::testWebDavConnection,
                onSelectAntigravitySafMount = viewModel::selectAntigravitySafMount,
                onClearNotebookSources = viewModel::clearNotebookSources,
                onClearAiChat = viewModel::clearAiChat,
                onDismiss = { showContextSettings = false },
                stackSnapshot = stackSnapshot,
                stackStatusMessage = stackStatusMessage,
                watchSyncStatus = watchSyncStatus,
                onProbeStack = { viewModel.probeAiStack(syncWatch = true) },
                onSyncWatchNow = viewModel::syncWatchFaceNow,
                onSendWatchPing = sendWatchPingWithPermission,
                onOpenCockpit = viewModel::openStoneSageCockpit
            )
        }

        if (showSharedRagSheet) {
            SharedRagSheet(
                aiConfig = aiConfig,
                ragDocuments = ragDocuments,
                mountedDirs = mountedDirs,
                ragStatus = ragStatus,
                ragIsIndexing = ragIsIndexing,
                ragPreviewMatches = ragPreviewMatches,
                onUpdateAiConfig = viewModel::updateAiConfig,
                onPickPhoneOrDriveFiles = { pickRagFilesLauncher.launch(arrayOf("*/*")) },
                onPickPhoneOrDriveFolder = { pickRagFolderLauncher.launch(null) },
                onIndexMountedDir = { uri, name -> viewModel.indexRagSafFolder(uri, labelOverride = name) },
                onIndexWorkspace = viewModel::indexRagLocalWorkspace,
                onToggleDocument = viewModel::toggleRagDocument,
                onRefreshDocument = viewModel::refreshRagDocument,
                onDeleteDocument = viewModel::deleteRagDocument,
                onClearAllDocuments = viewModel::clearAllRagDocuments,
                onRunPreviewQuery = viewModel::runRagPreviewSearch,
                onDismiss = { showSharedRagSheet = false }
            )
        }

        if (showHuggingFacePortal) {
            HuggingFacePortalSheet(
                searchResults = hfSearchResults,
                isSearching = hfIsSearching,
                searchError = hfSearchError,
                expandedRepoFiles = hfExpandedRepoFiles,
                loadingRepoFiles = hfLoadingRepoFiles,
                downloadProgress = hfDownloadProgress,
                downloadedModels = hfDownloadedModels,
                deviceTotalRamBytes = viewModel.deviceTotalRamBytes,
                huggingFaceToken = aiConfig.huggingFaceToken,
                llamaCppParams = aiConfig.llamaCppParams,
                onSearch = viewModel::searchHuggingFaceModels,
                onLoadRepoFiles = viewModel::loadHuggingFaceRepoFiles,
                onDownloadFile = viewModel::downloadHuggingFaceGguf,
                onCancelDownload = viewModel::cancelHuggingFaceDownload,
                onUseDownloadedModel = { model ->
                    viewModel.useDownloadedGgufModel(model)
                    showHuggingFacePortal = false
                },
                onDeleteDownloadedModel = viewModel::deleteDownloadedGgufModel,
                onSaveHfToken = viewModel::saveHuggingFaceToken,
                onDismiss = { showHuggingFacePortal = false }
            )
        }

        if (showGroveAgentsSheet) {
            GroveAgentsSheet(
                snapshot = stackSnapshot,
                onRefresh = { viewModel.probeAiStack(syncWatch = true) },
                onDecideApproval = viewModel::decideGroveApproval,
                onResidentAction = viewModel::runGroveResidentAction,
                onOpenGrove3dWeb = {
                    showGroveAgentsSheet = false
                    val base = aiConfig.stackConfig.stoneSageBaseUrl()
                    if (base.isNotBlank()) {
                        viewModel.openUrl("$base/commons3d/")
                    } else {
                        viewModel.openStoneSageCockpit()
                    }
                },
                onDismiss = { showGroveAgentsSheet = false }
            )
        }
    }
}

@Composable
private fun SubTabStrip(
    firstLabel: String,
    secondLabel: String,
    selectedIndex: Int,
    firstTag: String,
    secondTag: String,
    onSelect: (Int) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(0, firstLabel, firstTag),
                Triple(1, secondLabel, secondTag)
            ).forEach { (idx, label, tag) ->
                val selected = selectedIndex == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
                        .border(
                            width = 1.dp,
                            color = if (selected) cs.primary else palette.border,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelect(idx) }
                        .padding(vertical = 8.dp)
                        .testTag(tag),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) cs.primary else palette.textMuted,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        HorizontalDivider(color = palette.border, thickness = 0.75.dp)
    }
}
