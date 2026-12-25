package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AgentActionStatus
import com.example.ai.AgentActionType
import com.example.ai.AgentProposedAction
import com.example.ai.AiBackendMode
import com.example.ai.AiConfig
import com.example.ai.AiRepository
import com.example.ai.AiStackConfig
import com.example.ai.AiStackSnapshot
import com.example.ai.AiStreamState
import com.example.ai.AiSuiteWorkspace
import com.example.ai.AiVoiceEngine
import com.example.ai.AntigravityAutonomyPolicy
import com.example.ai.AntigravityTarget
import com.example.ai.ChatMessage
import com.example.ai.ChatRole
import com.example.ai.DownloadedGgufModel
import com.example.ai.GroveApprovalItem
import com.example.ai.HfDownloadProgress
import com.example.ai.HfGgufFile
import com.example.ai.HfModelSummary
import com.example.ai.HfSortOption
import com.example.ai.HuggingFaceHubService
import com.example.ai.LocalApiProtocol
import com.example.ai.NotebookSource
import com.example.ai.NotebookSourceKind
import com.example.ai.NotebookStudioArtifact
import com.example.ai.PodcastLine
import com.example.ai.StackTargetMode
import com.example.ai.VoicePlaybackState
import com.example.data.db.AppFolderEntity
import com.example.data.db.CommandAliasEntity
import com.example.data.db.CustomShortcutEntity
import com.example.data.db.MountedDirEntity
import com.example.data.db.RagDocumentEntity
import com.example.data.db.TermHomeDatabase
import com.example.data.prefs.AppDensity
import com.example.data.prefs.AppSortMode
import com.example.data.prefs.FileSortMode
import com.example.data.prefs.LauncherPreferences
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.example.data.prefs.TerminalFontSize
import com.example.data.prefs.UiLayoutConfig
import com.example.data.prefs.WallpaperMode
import com.example.data.repo.LauncherRepository
import com.example.domain.AiStackClient
import com.example.domain.AppCategory
import com.example.domain.AppPackageService
import com.example.domain.CliCommandRegistry
import com.example.domain.FilePreviewState
import com.example.domain.FileSystemService
import com.example.domain.FsEntry
import com.example.domain.FsLocation
import com.example.domain.FuzzySearchEngine
import com.example.domain.FuzzySearchResult
import com.example.domain.GitHubRepoSummary
import com.example.domain.GitHubWorkspaceClient
import com.example.domain.InstalledApp
import com.example.domain.RagRetrievalResult
import com.example.domain.RetrievedRagChunk
import com.example.domain.SharedRagEngine
import com.example.domain.WebDavDriveClient
import com.example.domain.MathEvaluator
import com.example.domain.SystemTelemetry
import com.example.domain.SystemTelemetryService
import com.example.domain.TerminalLine
import com.example.domain.TerminalLineKind
import com.example.domain.TerminalRowAction
import com.example.domain.WatchBridgeClient
import android.content.Context
import com.example.auth.GoogleAuthManager
import com.example.data.remote.UserAiProfile
import com.example.data.remote.UserUsageRepository
import com.example.ui.theme.TerminalThemeConfig
import com.example.ui.theme.TerminalThemeEngine
import com.example.ui.theme.TerminalThemePreset
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private const val TAG = "LauncherViewModel"

data class GoogleAccountState(
    val uid: String? = null,
    val displayName: String = "",
    val email: String = "",
    val isSigningIn: Boolean = false,
    val errorMessage: String? = null,
    val usageProfile: UserAiProfile? = null
) {
    val isSignedIn: Boolean get() = !uid.isNullOrBlank()
}

sealed interface LauncherEvent {
    data object RequestMountFolder : LauncherEvent
    data object RequestPickDocument : LauncherEvent
    data object RequestPickWallpaper : LauncherEvent
    data object OpenThemeSheet : LauncherEvent
    data object OpenHuggingFacePortal : LauncherEvent
    data object OpenGroveAgentsSheet : LauncherEvent
    data class SwitchPage(val pageIndex: Int) : LauncherEvent // 0=WEB, 1=CLI, 2=CHAT
    data class OpenAppDrawer(val showFilesTab: Boolean = false) : LauncherEvent
    data class ShowToast(val message: String) : LauncherEvent
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val database = TermHomeDatabase.getInstance(application)
    private val preferences = LauncherPreferences(application)
    private val repository = LauncherRepository(database.launcherDao(), preferences)
    private val appPackageService = AppPackageService(application)
    private val fileSystemService = FileSystemService(application)
    private val telemetryService = SystemTelemetryService(application, appPackageService)
    private val aiRepository = AiRepository()
    private val aiVoiceEngine = AiVoiceEngine(application)
    private val userUsageRepository = UserUsageRepository(application)
    private val githubClient = GitHubWorkspaceClient()
    private val webDavClient = WebDavDriveClient()
    private val huggingFaceService = HuggingFaceHubService(application)
    private val aiStackClient = AiStackClient()
    private val watchBridgeClient = WatchBridgeClient(application)

    private val _stackSnapshot = MutableStateFlow(AiStackSnapshot())
    val stackSnapshot: StateFlow<AiStackSnapshot> = _stackSnapshot.asStateFlow()

    private val _stackStatusMessage = MutableStateFlow<String?>(null)
    val stackStatusMessage: StateFlow<String?> = _stackStatusMessage.asStateFlow()

    private val _watchSyncStatus = MutableStateFlow<String?>(null)
    val watchSyncStatus: StateFlow<String?> = _watchSyncStatus.asStateFlow()

    private var stackPollJob: Job? = null
    private val seenGroveApprovalIds = mutableSetOf<String>()

    private val _googleAccount = MutableStateFlow(GoogleAccountState())
    val googleAccount: StateFlow<GoogleAccountState> = _googleAccount.asStateFlow()
    private var usageObserverJob: Job? = null

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        onFirebaseAuthUserChanged(auth.currentUser)
    }

    private val _events = MutableSharedFlow<LauncherEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<LauncherEvent> = _events.asSharedFlow()

    private val _rawApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val _commandInput = MutableStateFlow("")
    val commandInput: StateFlow<String> = _commandInput.asStateFlow()

    private val _drawerSearch = MutableStateFlow("")
    val drawerSearch: StateFlow<String> = _drawerSearch.asStateFlow()

    // null = ALL, -1L = PINNED, -100 - ordinal = AutoCategory, > 0 = Custom Room Folder
    private val _selectedFolderFilter = MutableStateFlow<Long?>(null)
    val selectedFolderFilter: StateFlow<Long?> = _selectedFolderFilter.asStateFlow()

    private val _isAppGridView = MutableStateFlow(true)
    val isAppGridView: StateFlow<Boolean> = _isAppGridView.asStateFlow()

    // Integrated swipe-right Web / Internet pane state
    private val _activeWebUrl = MutableStateFlow<String?>(null)
    val activeWebUrl: StateFlow<String?> = _activeWebUrl.asStateFlow()

    private val _recentWebUrls = MutableStateFlow<List<String>>(emptyList())
    val recentWebUrls: StateFlow<List<String>> = _recentWebUrls.asStateFlow()

    private val _terminalLines = MutableStateFlow<List<TerminalLine>>(emptyList())
    val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

    private val _telemetry = MutableStateFlow(SystemTelemetry())
    val telemetry: StateFlow<SystemTelemetry> = _telemetry.asStateFlow()

    // File system state
    private val _currentFsLocation = MutableStateFlow<FsLocation>(FsLocation.LocalWorkspace())
    val currentFsLocation: StateFlow<FsLocation> = _currentFsLocation.asStateFlow()

    private val _fsEntries = MutableStateFlow<List<FsEntry>>(emptyList())
    val fsEntries: StateFlow<List<FsEntry>> = combine(
        _fsEntries,
        repository.uiLayoutConfig
    ) { entries, cfg ->
        val filtered = if (cfg.showHiddenFiles) entries else entries.filterNot { it.name.startsWith(".") }
        when (cfg.fileSortMode) {
            FileSortMode.NAME -> filtered.sortedWith(compareBy<FsEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
            FileSortMode.SIZE -> filtered.sortedWith(compareBy<FsEntry> { !it.isDirectory }.thenByDescending { it.sizeBytes }.thenBy { it.name.lowercase() })
            FileSortMode.MODIFIED -> filtered.sortedWith(compareBy<FsEntry> { !it.isDirectory }.thenByDescending { it.lastModifiedMs }.thenBy { it.name.lowercase() })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _filePreview = MutableStateFlow<FilePreviewState?>(null)
    val filePreview: StateFlow<FilePreviewState?> = _filePreview.asStateFlow()

    // AI Suite state (Gemini + NotebookLM + Antigravity + Local API)
    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                id = "welcome_ai",
                role = ChatRole.SYSTEM,
                content = "TermHome Full AI Suite ready. Switch between GEMINI (Gems, Vision, Canvas, Nano Banana), NOTEBOOKLM (grounded multi-source studio & 2-host Audio Overview), and ANTIGRAVITY (autonomous ~/workspace agent). Tap the gear icon for full settings.",
                backendTag = "SUITE"
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _localTestStatus = MutableStateFlow<String?>(null)
    val localTestStatus: StateFlow<String?> = _localTestStatus.asStateFlow()

    private val _localDiscoveredModels = MutableStateFlow<List<String>>(emptyList())
    val localDiscoveredModels: StateFlow<List<String>> = _localDiscoveredModels.asStateFlow()

    // Hugging Face GGUF Model Portal state
    private val _hfSearchResults = MutableStateFlow<List<HfModelSummary>>(emptyList())
    val hfSearchResults: StateFlow<List<HfModelSummary>> = _hfSearchResults.asStateFlow()

    private val _hfIsSearching = MutableStateFlow(false)
    val hfIsSearching: StateFlow<Boolean> = _hfIsSearching.asStateFlow()

    private val _hfSearchError = MutableStateFlow<String?>(null)
    val hfSearchError: StateFlow<String?> = _hfSearchError.asStateFlow()

    private val _hfExpandedRepoFiles = MutableStateFlow<Map<String, List<HfGgufFile>>>(emptyMap())
    val hfExpandedRepoFiles: StateFlow<Map<String, List<HfGgufFile>>> = _hfExpandedRepoFiles.asStateFlow()

    private val _hfLoadingRepoFiles = MutableStateFlow<Set<String>>(emptySet())
    val hfLoadingRepoFiles: StateFlow<Set<String>> = _hfLoadingRepoFiles.asStateFlow()

    private val _hfDownloadProgress = MutableStateFlow<HfDownloadProgress?>(null)
    val hfDownloadProgress: StateFlow<HfDownloadProgress?> = _hfDownloadProgress.asStateFlow()

    private val _hfDownloadedModels = MutableStateFlow<List<DownloadedGgufModel>>(
        huggingFaceService.listDownloadedModels()
    )
    val hfDownloadedModels: StateFlow<List<DownloadedGgufModel>> = _hfDownloadedModels.asStateFlow()

    val deviceTotalRamBytes: Long = huggingFaceService.readDeviceTotalRamBytes()

    private var hfDownloadJob: Job? = null

    private val _customWallpaperBitmap = MutableStateFlow<Bitmap?>(null)
    val customWallpaperBitmap: StateFlow<Bitmap?> = _customWallpaperBitmap.asStateFlow()

    private val _devHudSummary = MutableStateFlow("")
    val devHudSummary: StateFlow<String> = _devHudSummary.asStateFlow()

    private val _clearWebCacheToken = MutableStateFlow(0L)
    val clearWebCacheToken: StateFlow<Long> = _clearWebCacheToken.asStateFlow()

    private val _remoteWorkspaceStatus = MutableStateFlow<String?>(null)
    val remoteWorkspaceStatus: StateFlow<String?> = _remoteWorkspaceStatus.asStateFlow()

    private val _githubRepos = MutableStateFlow<List<GitHubRepoSummary>>(emptyList())
    val githubRepos: StateFlow<List<GitHubRepoSummary>> = _githubRepos.asStateFlow()

    private val _ragStatus = MutableStateFlow<String?>(null)
    val ragStatus: StateFlow<String?> = _ragStatus.asStateFlow()

    private val _ragIsIndexing = MutableStateFlow(false)
    val ragIsIndexing: StateFlow<Boolean> = _ragIsIndexing.asStateFlow()

    private val _ragPreviewMatches = MutableStateFlow<List<RetrievedRagChunk>>(emptyList())
    val ragPreviewMatches: StateFlow<List<RetrievedRagChunk>> = _ragPreviewMatches.asStateFlow()

    val voicePlaybackState: StateFlow<VoicePlaybackState> = aiVoiceEngine.playbackState

    private val _notebookSources = MutableStateFlow<List<NotebookSource>>(emptyList())
    val notebookSources: StateFlow<List<NotebookSource>> = _notebookSources.asStateFlow()

    private val _workspaceTextFiles = MutableStateFlow<List<FsEntry>>(emptyList())
    val workspaceTextFiles: StateFlow<List<FsEntry>> = _workspaceTextFiles.asStateFlow()

    private val _pendingAiImage = MutableStateFlow<Pair<String, Bitmap>?>(null)
    val pendingAiImage: StateFlow<Pair<String, Bitmap>?> = _pendingAiImage.asStateFlow()

    private val _pendingAiFile = MutableStateFlow<Pair<String, String>?>(null)
    val pendingAiFile: StateFlow<Pair<String, String>?> = _pendingAiFile.asStateFlow()

    private val _isImageGenMode = MutableStateFlow(false)
    val isImageGenMode: StateFlow<Boolean> = _isImageGenMode.asStateFlow()

    private var historyCursor = -1

    // Observed persistence flows
    val folders: StateFlow<List<AppFolderEntity>> = repository.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aliases: StateFlow<List<CommandAliasEntity>> = repository.aliases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcuts: StateFlow<List<CustomShortcutEntity>> = repository.shortcuts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val commandHistory: StateFlow<List<String>> = repository.commandHistory
        .combine(MutableStateFlow(Unit)) { list, _ -> list.map { it.command } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mountedDirs: StateFlow<List<MountedDirEntity>> = repository.mountedDirs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ragDocuments: StateFlow<List<RagDocumentEntity>> = repository.ragDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sortMode: StateFlow<AppSortMode> = repository.sortMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSortMode.ALPHA_ASC)

    val defaultSearchEngine: StateFlow<String> = repository.defaultSearchEngine
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "ddg")

    val uiLayoutConfig: StateFlow<UiLayoutConfig> = repository.uiLayoutConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiLayoutConfig())

    val themeConfig: StateFlow<TerminalThemeConfig> = repository.themeConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TerminalThemeConfig())

    val aiConfig: StateFlow<AiConfig> = repository.aiConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiConfig())

    val enrichedApps: StateFlow<List<InstalledApp>> = combine(
        _rawApps,
        repository.appUsage,
        repository.folderMappings,
        repository.aliases,
        repository.sortMode
    ) { raw, usages, mappings, aliasList, sort ->
        val usageMap = usages.associateBy { it.packageName }
        val foldersByPkg = mappings.groupBy({ it.packageName }, { it.folderId })
        val aliasesByPkg = aliasList.filter { it.targetType == "APP" }.groupBy({ it.target }, { it.alias })

        val merged = raw.map { app ->
            val u = usageMap[app.packageName]
            app.copy(
                launchCount = u?.launchCount ?: 0,
                lastLaunchedMs = u?.lastLaunchedMs ?: 0L,
                isPinned = u?.isPinned ?: false,
                folderIds = foldersByPkg[app.packageName]?.toSet() ?: emptySet(),
                aliases = aliasesByPkg[app.packageName].orEmpty()
            )
        }

        when (sort) {
            AppSortMode.ALPHA_ASC -> merged.sortedBy { it.label.lowercase() }
            AppSortMode.ALPHA_DESC -> merged.sortedByDescending { it.label.lowercase() }
            AppSortMode.MOST_USED -> merged.sortedWith(
                compareByDescending<InstalledApp> { it.launchCount }.thenBy { it.label.lowercase() }
            )
            AppSortMode.RECENTLY_USED -> merged.sortedWith(
                compareByDescending<InstalledApp> { it.lastLaunchedMs }.thenBy { it.label.lowercase() }
            )
            AppSortMode.RECENTLY_INSTALLED -> merged.sortedWith(
                compareByDescending<InstalledApp> { it.firstInstallTime }.thenBy { it.label.lowercase() }
            )
            AppSortMode.PACKAGE_NAME -> merged.sortedBy { it.packageName.lowercase() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredDrawerApps: StateFlow<List<InstalledApp>> = combine(
        enrichedApps,
        _drawerSearch,
        _selectedFolderFilter
    ) { apps, query, folderFilter ->
        val q = query.trim()
        if (q.isNotEmpty()) {
            // Search globally across all installed apps so users never get stuck inside a folder filter
            apps
                .mapNotNull { app ->
                    val labelMatch = FuzzySearchEngine.match(q, app.label)
                    val aliasMatch = app.aliases.mapNotNull { FuzzySearchEngine.match(q, it) }.maxByOrNull { it.score }
                    val catMatch = FuzzySearchEngine.match(q, app.autoCategory.folderName)
                    val pkgMatch = if (labelMatch == null && aliasMatch == null) FuzzySearchEngine.match(q, app.packageName) else null
                    val bestScore = maxOf(
                        labelMatch?.score ?: -1,
                        (aliasMatch?.score ?: -1) + 80,
                        (catMatch?.score ?: -1) - 40,
                        (pkgMatch?.score ?: -1) - 60
                    )
                    if (bestScore >= 0) app to bestScore else null
                }
                .sortedByDescending { it.second }
                .map { it.first }
        } else {
            when {
                folderFilter == null -> apps
                folderFilter == -1L -> apps.filter { it.isPinned }
                folderFilter <= -100L -> {
                    val catIndex = (-100L - folderFilter).toInt()
                    val cat = AppCategory.entries.getOrNull(catIndex)
                    if (cat != null) apps.filter { it.autoCategory == cat } else apps
                }
                else -> apps.filter { folderFilter in it.folderIds }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fuzzyResults: StateFlow<List<FuzzySearchResult>> = combine(
        _commandInput,
        enrichedApps,
        aliases,
        shortcuts,
        folders,
        _fsEntries,
        defaultSearchEngine
    ) { values ->
        val q = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val apps = values[1] as List<InstalledApp>
        @Suppress("UNCHECKED_CAST")
        val aliasList = values[2] as List<CommandAliasEntity>
        @Suppress("UNCHECKED_CAST")
        val shortcutList = values[3] as List<CustomShortcutEntity>
        @Suppress("UNCHECKED_CAST")
        val folderList = values[4] as List<AppFolderEntity>
        @Suppress("UNCHECKED_CAST")
        val entries = values[5] as List<FsEntry>
        val engine = values[6] as String

        FuzzySearchEngine.searchAll(
            rawQuery = q,
            apps = apps,
            aliases = aliasList,
            shortcuts = shortcutList,
            folders = folderList,
            currentDirEntries = entries,
            commands = CliCommandRegistry.commands,
            defaultSearchEngine = engine
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        runCatching {
            Firebase.auth.addAuthStateListener(authStateListener)
            onFirebaseAuthUserChanged(Firebase.auth.currentUser)
        }.onFailure { e ->
            Log.w(TAG, "Firebase Auth listener skipped: ${e.localizedMessage}")
        }
        viewModelScope.launch {
            fileSystemService.ensureSeededWorkspace()
            _customWallpaperBitmap.value = fileSystemService.loadCustomWallpaperBitmap()
            refreshDirectory()
            refreshInstalledApps(seedIfNeeded = true)
            appendBootBanner()
        }
        startTelemetryTicker()
        startStackWatchPoller()
    }

    private fun onFirebaseAuthUserChanged(user: FirebaseUser?) {
        usageObserverJob?.cancel()
        usageObserverJob = null
        val uid = user?.uid
        if (uid.isNullOrBlank()) {
            _googleAccount.value = GoogleAccountState(isSigningIn = false)
            return
        }
        val name = user.displayName.orEmpty().ifBlank { user.email?.substringBefore("@").orEmpty() }
        val email = user.email.orEmpty()
        _googleAccount.value = GoogleAccountState(
            uid = uid,
            displayName = name,
            email = email,
            isSigningIn = false,
            errorMessage = null,
            usageProfile = _googleAccount.value.usageProfile?.takeIf { it.userId == uid }
        )
        usageObserverJob = viewModelScope.launch {
            userUsageRepository.ensureUserProfile(uid, name, email)
            userUsageRepository.observeUserProfile(uid).collect { profile ->
                _googleAccount.value = _googleAccount.value.copy(usageProfile = profile)
            }
        }
    }

    fun trySilentAutoSignIn(context: Context) {
        if (_googleAccount.value.isSignedIn || _googleAccount.value.isSigningIn) return
        viewModelScope.launch {
            GoogleAuthManager.attemptAutoSignIn(context)
        }
    }

    fun signInWithGoogle(context: Context) {
        if (_googleAccount.value.isSigningIn) return
        _googleAccount.value = _googleAccount.value.copy(isSigningIn = true, errorMessage = null)
        viewModelScope.launch {
            GoogleAuthManager.signInWithGoogleInteractive(context)
                .onSuccess { user ->
                    onFirebaseAuthUserChanged(user)
                    val label = user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: "Google account"
                    _events.tryEmit(LauncherEvent.ShowToast("Signed in as $label"))
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Google Sign-In failed."
                    _googleAccount.value = _googleAccount.value.copy(
                        isSigningIn = false,
                        errorMessage = msg
                    )
                    _events.tryEmit(LauncherEvent.ShowToast(msg))
                }
        }
    }

    fun signOutGoogle(context: Context) {
        usageObserverJob?.cancel()
        usageObserverJob = null
        _googleAccount.value = GoogleAccountState()
        viewModelScope.launch {
            GoogleAuthManager.signOutGoogle(context)
            _events.tryEmit(LauncherEvent.ShowToast("Signed out of Google account"))
        }
    }

    fun updatePersonalDailyQuota(newLimit: Int) {
        val uid = _googleAccount.value.uid ?: return
        val clamped = newLimit.coerceIn(1, 5000)
        viewModelScope.launch {
            userUsageRepository.updateDailyLimit(uid, clamped)
                .onSuccess {
                    _events.tryEmit(LauncherEvent.ShowToast("Daily AI limit set to $clamped requests"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Quota update failed: ${err.localizedMessage}"))
                }
        }
    }

    private fun checkPersonalCloudQuota(): String? {
        val acc = _googleAccount.value
        val profile = acc.usageProfile ?: return null
        val today = userUsageRepository.todayUtcDay()
        val usedToday = if (profile.lastQuotaDay == today) profile.requestsToday else 0
        return if (usedToday >= profile.dailyRequestLimit) {
            "Personal daily limit reached ($usedToday/${profile.dailyRequestLimit}). Raise your limit in AI Settings or switch to Local / Custom API."
        } else null
    }

    private fun recordCloudAiUsageIfSignedIn(charVolume: Int) {
        val acc = _googleAccount.value
        val uid = acc.uid ?: return
        val estimatedTokens = (charVolume / 4).coerceAtLeast(32)
        viewModelScope.launch {
            userUsageRepository.recordAiRequest(
                uid = uid,
                displayName = acc.displayName,
                email = acc.email,
                estimatedTokens = estimatedTokens
            )
        }
    }

    private fun startTelemetryTicker() {
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = telemetryService.readSnapshot()
                _devHudSummary.value = telemetryService.readCompactDevSummary()
                delay(2000L)
            }
        }
    }

    private fun appendBootBanner() {
        val snap = telemetryService.readSnapshot()
        val appCount = _rawApps.value.size
        appendLine("TermHome CLI v1.0 // Android ${android.os.Build.VERSION.RELEASE} (${android.os.Build.MODEL})", TerminalLineKind.ACCENT, "CLI")
        appendLine(
            "indexed $appCount launchable apps | cwd=${_currentFsLocation.value.displayPath()} | mem=${snap.availRamMb}/${snap.totalRamMb}MB",
            TerminalLineKind.INFO
        )
        appendLine("Tap anywhere to type • swipe right: WEB | swipe left: CHAT | swipe up: APPS & FILES", TerminalLineKind.OUTPUT)
    }

    fun refreshInstalledApps(seedIfNeeded: Boolean = false) {
        viewModelScope.launch {
            val loaded = appPackageService.loadLaunchableApps()
            _rawApps.value = loaded
            if (seedIfNeeded) {
                repository.seedInitialDefaultsIfEmpty(loaded)
            }
        }
    }

    fun updateCommandInput(value: String) {
        _commandInput.value = value
        historyCursor = -1
    }

    fun updateDrawerSearch(value: String) {
        _drawerSearch.value = value
    }

    fun setSelectedFolderFilter(folderId: Long?) {
        _selectedFolderFilter.value = folderId
    }

    fun selectAutoCategoryFilter(category: AppCategory) {
        _selectedFolderFilter.value = autoCategoryFilterId(category)
    }

    fun toggleAppGridView() {
        setAppDefaultGridView(!uiLayoutConfig.value.appDefaultGridView)
    }

    fun setDefaultSearchEngine(engine: String) {
        viewModelScope.launch { repository.setDefaultSearchEngine(engine) }
    }

    fun setAppGridColumns(columns: Int) {
        viewModelScope.launch { repository.setAppGridColumns(columns) }
    }

    fun setAppDensity(density: AppDensity) {
        viewModelScope.launch { repository.setAppDensity(density) }
    }

    fun setAppDefaultGridView(grid: Boolean) {
        _isAppGridView.value = grid
        viewModelScope.launch { repository.setAppDefaultGridView(grid) }
    }

    fun setShowAppBadges(show: Boolean) {
        viewModelScope.launch { repository.setShowAppBadges(show) }
    }

    fun setWebOpenExternalByDefault(external: Boolean) {
        viewModelScope.launch { repository.setWebOpenExternalByDefault(external) }
    }

    fun setTerminalFontSize(size: TerminalFontSize) {
        viewModelScope.launch { repository.setTerminalFontSize(size) }
    }

    fun setShowPinnedDock(show: Boolean) {
        viewModelScope.launch { repository.setShowPinnedDock(show) }
    }

    fun setShowAccessoryKeys(show: Boolean) {
        viewModelScope.launch { repository.setShowAccessoryKeys(show) }
    }

    fun setFileSortMode(mode: FileSortMode) {
        viewModelScope.launch { repository.setFileSortMode(mode) }
    }

    fun setShowHiddenFiles(show: Boolean) {
        viewModelScope.launch { repository.setShowHiddenFiles(show) }
    }

    // --- Wallpaper & Dev HUD Controls ---

    fun setWallpaperMode(mode: WallpaperMode) {
        viewModelScope.launch {
            repository.setWallpaperMode(mode)
            if (mode == WallpaperMode.CUSTOM_IMAGE && _customWallpaperBitmap.value == null) {
                _customWallpaperBitmap.value = fileSystemService.loadCustomWallpaperBitmap()
                if (_customWallpaperBitmap.value == null) {
                    _events.tryEmit(LauncherEvent.RequestPickWallpaper)
                }
            }
        }
    }

    fun setWallpaperScrimAlpha(alpha: Float) {
        viewModelScope.launch { repository.setWallpaperScrimAlpha(alpha) }
    }

    fun onCustomWallpaperPicked(uri: Uri) {
        viewModelScope.launch {
            fileSystemService.saveCustomWallpaperFromUri(uri)
                .onSuccess { bmp ->
                    _customWallpaperBitmap.value = bmp
                    repository.bumpWallpaperImageVersion()
                    repository.setWallpaperMode(WallpaperMode.CUSTOM_IMAGE)
                    _events.tryEmit(LauncherEvent.ShowToast("Custom wallpaper applied"))
                    appendLine("wallpaper set -> Custom Photo", TerminalLineKind.SUCCESS, "WP")
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Wallpaper error: ${err.localizedMessage}"))
                }
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            fileSystemService.clearCustomWallpaper()
            _customWallpaperBitmap.value = null
            repository.setWallpaperMode(WallpaperMode.NONE)
            _events.tryEmit(LauncherEvent.ShowToast("Wallpaper reset to solid theme"))
        }
    }

    fun setShowDevHud(show: Boolean) {
        viewModelScope.launch { repository.setShowDevHud(show) }
    }

    fun getDevDiagnosticsLines(): List<String> = telemetryService.buildDevDiagnosticsLines()

    // --- Chromium / WebView Browser Settings ---

    fun setWebAutoHideAddressBar(autoHide: Boolean) {
        viewModelScope.launch { repository.setWebAutoHideAddressBar(autoHide) }
    }

    fun setWebDesktopMode(desktop: Boolean) {
        viewModelScope.launch { repository.setWebDesktopMode(desktop) }
    }

    fun setWebJavaScriptEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setWebJavaScriptEnabled(enabled) }
    }

    fun setWebDomStorageEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setWebDomStorageEnabled(enabled) }
    }

    fun setWebBlockThirdPartyCookies(block: Boolean) {
        viewModelScope.launch { repository.setWebBlockThirdPartyCookies(block) }
    }

    fun setWebForceDark(forceDark: Boolean) {
        viewModelScope.launch { repository.setWebForceDark(forceDark) }
    }

    fun setWebTextZoom(zoomPercent: Int) {
        viewModelScope.launch { repository.setWebTextZoom(zoomPercent) }
    }

    fun setWebSupportZoom(enabled: Boolean) {
        viewModelScope.launch { repository.setWebSupportZoom(enabled) }
    }

    fun clearBrowserData() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
        _recentWebUrls.value = emptyList()
        _clearWebCacheToken.value = System.currentTimeMillis()
        _events.tryEmit(LauncherEvent.ShowToast("Cleared browser cache, cookies & history"))
    }

    fun clearTerminalBuffer() {
        _terminalLines.value = emptyList()
    }

    fun autoOrganizeCustomFolders() {
        viewModelScope.launch {
            val allApps = enrichedApps.value
            val existingByName = folders.value.associateBy { it.name.lowercase() }
            var assignedCount = 0
            allApps.groupBy { it.autoCategory }.forEach { (category, catApps) ->
                if (catApps.isEmpty() || category == AppCategory.OTHER) return@forEach
                val folderId = existingByName[category.folderName]?.id
                    ?: repository.createFolder(category.folderName, "#34D399")
                catApps.forEach { app ->
                    if (folderId !in app.folderIds) {
                        repository.setAppInFolder(folderId, app.packageName, true)
                        assignedCount++
                    }
                }
            }
            _events.tryEmit(LauncherEvent.ShowToast("Auto-sorted $assignedCount apps into smart folders"))
            appendLine("auto-sorted $assignedCount apps into category folders", TerminalLineKind.SUCCESS, "SORT")
        }
    }

    fun navigateWebPane(rawInput: String, searchBaseUrl: String = "https://duckduckgo.com/?q=") {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val resolvedUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            Regex("^[a-zA-Z0-9-]+\\.[a-zA-Z]{2,}(/.*)?$").matches(trimmed) && !trimmed.contains(' ') ->
                "https://$trimmed"
            else -> "$searchBaseUrl${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        _recentWebUrls.value = (listOf(resolvedUrl) + _recentWebUrls.value.filterNot { it == resolvedUrl }).take(10)
        if (uiLayoutConfig.value.webOpenExternalByDefault) {
            openUrl(resolvedUrl)
        } else {
            _activeWebUrl.value = resolvedUrl
        }
    }

    fun closeActiveWebPage() {
        _activeWebUrl.value = null
    }

    companion object {
        fun autoCategoryFilterId(category: AppCategory): Long = -100L - category.ordinal
    }

    fun autocompleteTab() {
        val top = fuzzyResults.value.firstOrNull() ?: return
        val completion = when (val act = top.action) {
            is TerminalRowAction.RunCommand -> act.command
            is TerminalRowAction.LaunchApp -> top.title
            is TerminalRowAction.NavigateDir -> "cd ${act.entry.name}"
            is TerminalRowAction.OpenFile -> "cat ${act.entry.name}"
            is TerminalRowAction.OpenUrl -> top.title
            is TerminalRowAction.OpenFolder -> top.title.trimEnd('/')
        }
        _commandInput.value = completion
    }

    fun cycleHistory(up: Boolean) {
        val hist = commandHistory.value
        if (hist.isEmpty()) return
        historyCursor = if (up) {
            (historyCursor + 1).coerceAtMost(hist.lastIndex)
        } else {
            (historyCursor - 1).coerceAtLeast(-1)
        }
        _commandInput.value = if (historyCursor in hist.indices) hist[historyCursor] else ""
    }

    fun executeAction(action: TerminalRowAction) {
        when (action) {
            is TerminalRowAction.LaunchApp -> launchApp(action.packageName)
            is TerminalRowAction.OpenUrl -> openUrl(action.url)
            is TerminalRowAction.OpenFile -> openFilePreview(action.entry)
            is TerminalRowAction.NavigateDir -> navigateInto(action.entry)
            is TerminalRowAction.RunCommand -> submitCommand(action.command)
            is TerminalRowAction.OpenFolder -> {
                _selectedFolderFilter.value = action.folderId
                _events.tryEmit(LauncherEvent.OpenAppDrawer(showFilesTab = false))
            }
        }
    }

    fun launchApp(packageName: String) {
        val app = enrichedApps.value.firstOrNull { it.packageName == packageName }
        appPackageService.launchApp(packageName).onSuccess {
            viewModelScope.launch { repository.recordAppLaunch(packageName) }
            appendLine("exec ${app?.label ?: packageName} ($packageName)", TerminalLineKind.SUCCESS, "RUN")
        }.onFailure { err ->
            appendLine("launch failed: ${err.localizedMessage}", TerminalLineKind.ERROR, "ERR")
        }
    }

    fun openAppInfo(packageName: String) {
        appPackageService.openAppInfo(packageName)
    }

    fun openUrl(url: String) {
        appPackageService.openUrl(url).onSuccess { opened ->
            appendLine("open $opened", TerminalLineKind.SUCCESS, "WEB")
        }.onFailure { err ->
            appendLine("browser error: ${err.localizedMessage}", TerminalLineKind.ERROR, "ERR")
        }
    }

    fun openSystemSettings(section: String = "") {
        appPackageService.openSystemSettings(section).onSuccess { act ->
            appendLine("settings -> $act", TerminalLineKind.SUCCESS, "SYS")
        }.onFailure { err ->
            appendLine("settings error: ${err.localizedMessage}", TerminalLineKind.ERROR, "ERR")
        }
    }

    fun togglePinApp(packageName: String) {
        val current = enrichedApps.value.firstOrNull { it.packageName == packageName } ?: return
        viewModelScope.launch {
            repository.setAppPinned(packageName, !current.isPinned)
        }
    }

    fun setAppInFolder(folderId: Long, packageName: String, included: Boolean) {
        viewModelScope.launch {
            repository.setAppInFolder(folderId, packageName, included)
        }
    }

    fun createFolder(name: String, colorHex: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createFolder(name.trim(), colorHex)
        }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch {
            if (_selectedFolderFilter.value == folderId) _selectedFolderFilter.value = null
            repository.deleteFolder(folderId)
        }
    }

    fun saveAlias(alias: String, target: String, targetType: String) {
        val clean = alias.trim().lowercase().replace(" ", "_")
        if (clean.isEmpty() || target.isBlank()) return
        viewModelScope.launch {
            repository.upsertAlias(clean, target.trim(), targetType)
            appendLine("alias $clean='$target' [$targetType]", TerminalLineKind.SUCCESS, "ALIAS")
        }
    }

    fun deleteAlias(alias: String) {
        viewModelScope.launch {
            repository.deleteAlias(alias)
            appendLine("unalias $alias", TerminalLineKind.INFO, "ALIAS")
        }
    }

    fun addShortcut(label: String, target: String, shortcutType: String, isPinned: Boolean = true) {
        if (label.isBlank() || target.isBlank()) return
        viewModelScope.launch {
            repository.upsertShortcut(
                CustomShortcutEntity(
                    label = label.trim(),
                    target = target.trim(),
                    shortcutType = shortcutType,
                    isPinned = isPinned
                )
            )
        }
    }

    fun deleteShortcut(id: Long) {
        viewModelScope.launch { repository.deleteShortcut(id) }
    }

    fun setSortMode(mode: AppSortMode) {
        viewModelScope.launch { repository.setSortMode(mode) }
    }

    fun setThemePreset(preset: TerminalThemePreset) {
        viewModelScope.launch { repository.setThemePreset(preset) }
    }

    fun setCustomHexTheme(bg: String, surface: String, text: String, accent: String, secondary: String) {
        viewModelScope.launch {
            repository.setCustomHexColors(
                TerminalThemeEngine.normalizeHex(bg),
                TerminalThemeEngine.normalizeHex(surface),
                TerminalThemeEngine.normalizeHex(text),
                TerminalThemeEngine.normalizeHex(accent),
                TerminalThemeEngine.normalizeHex(secondary)
            )
        }
    }

    // --- File System Navigation ---

    fun refreshDirectory() {
        viewModelScope.launch {
            fileSystemService.listDirectory(_currentFsLocation.value)
                .onSuccess { entries -> _fsEntries.value = entries }
                .onFailure { err ->
                    _fsEntries.value = emptyList()
                    val msg = err.localizedMessage ?: "Access restricted"
                    appendLine("fs error: $msg", TerminalLineKind.ERROR, "FS")
                    _events.tryEmit(LauncherEvent.ShowToast(msg))
                }
            _workspaceTextFiles.value = fileSystemService.listAllWorkspaceTextFiles()
        }
    }

    fun navigateInto(entry: FsEntry) {
        if (!entry.isDirectory) {
            openFilePreview(entry)
            return
        }
        _currentFsLocation.value = fileSystemService.enterDirectory(_currentFsLocation.value, entry)
        refreshDirectory()
    }

    fun navigateUp(): Boolean {
        val parent = fileSystemService.navigateUp(_currentFsLocation.value) ?: return false
        _currentFsLocation.value = parent
        refreshDirectory()
        return true
    }

    fun switchToLocalWorkspace() {
        _currentFsLocation.value = FsLocation.LocalWorkspace()
        refreshDirectory()
    }

    fun switchToSystemRoot() {
        _currentFsLocation.value = FsLocation.SystemRoot("/")
        refreshDirectory()
    }

    fun switchToModelsDirectory() {
        _currentFsLocation.value = FsLocation.SystemRoot(fileSystemService.getModelsDirectoryPath())
        refreshDirectory()
    }

    fun switchToMountedDir(mounted: MountedDirEntity) {
        val uri = Uri.parse(mounted.uriString)
        _currentFsLocation.value = fileSystemService.buildRootLocationForSafTree(uri)
        refreshDirectory()
    }

    fun onSafTreeMounted(treeUri: Uri) {
        val location = fileSystemService.buildRootLocationForSafTree(treeUri)
        viewModelScope.launch {
            repository.addMountedDir(treeUri.toString(), location.treeName)
            _currentFsLocation.value = location
            refreshDirectory()
            appendLine("mounted /mnt/${location.treeName}", TerminalLineKind.SUCCESS, "MNT")
        }
    }

    fun unmountDir(uriString: String) {
        viewModelScope.launch {
            repository.removeMountedDir(uriString)
            val current = _currentFsLocation.value
            if (current is FsLocation.SafTree && current.treeUriString == uriString) {
                switchToLocalWorkspace()
            }
        }
    }

    fun openFilePreview(entry: FsEntry) {
        viewModelScope.launch {
            fileSystemService.readFilePreview(entry)
                .onSuccess { preview -> _filePreview.value = preview }
                .onFailure { err ->
                    appendLine("read error: ${err.localizedMessage}", TerminalLineKind.ERROR, "FS")
                }
        }
    }

    fun dismissFilePreview() {
        _filePreview.value = null
    }

    fun savePreviewEdits(newContent: String) {
        val current = _filePreview.value ?: return
        val localPath = current.entry.localPath ?: return
        viewModelScope.launch {
            fileSystemService.saveEditedLocalFile(localPath, newContent)
                .onSuccess {
                    _filePreview.value = current.copy(content = newContent)
                    refreshDirectory()
                    _events.tryEmit(LauncherEvent.ShowToast("Saved ${current.entry.name}"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Save failed: ${err.localizedMessage}"))
                }
        }
    }

    fun openEntryWithSystemHandler(entry: FsEntry) {
        fileSystemService.openWithSystemHandler(entry).onFailure { err ->
            _events.tryEmit(LauncherEvent.ShowToast("No system handler: ${err.localizedMessage}"))
        }
    }

    fun openArbitraryPickedUri(uri: Uri) {
        fileSystemService.openArbitraryUriWithSystemHandler(uri).onFailure { err ->
            _events.tryEmit(LauncherEvent.ShowToast("Open failed: ${err.localizedMessage}"))
        }
    }

    fun createWorkspaceFile(name: String, initialContent: String = "") {
        val loc = _currentFsLocation.value as? FsLocation.LocalWorkspace ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            fileSystemService.writeLocalFile(loc, name.trim(), initialContent)
                .onSuccess {
                    refreshDirectory()
                    appendLine("created ~/workspace/$it", TerminalLineKind.SUCCESS, "FS")
                }
                .onFailure { err ->
                    appendLine("touch error: ${err.localizedMessage}", TerminalLineKind.ERROR, "FS")
                }
        }
    }

    fun createWorkspaceFolder(name: String) {
        val loc = _currentFsLocation.value as? FsLocation.LocalWorkspace ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            fileSystemService.createLocalDirectory(loc, name.trim())
                .onSuccess {
                    refreshDirectory()
                    appendLine("mkdir ~/workspace/$it", TerminalLineKind.SUCCESS, "FS")
                }
                .onFailure { err ->
                    appendLine("mkdir error: ${err.localizedMessage}", TerminalLineKind.ERROR, "FS")
                }
        }
    }

    fun deleteWorkspaceEntry(entry: FsEntry) {
        val localPath = entry.localPath ?: return
        viewModelScope.launch {
            fileSystemService.deleteLocalEntry(localPath)
                .onSuccess {
                    refreshDirectory()
                    appendLine("rm ~/workspace/$localPath", TerminalLineKind.WARNING, "FS")
                }
                .onFailure { err ->
                    appendLine("rm error: ${err.localizedMessage}", TerminalLineKind.ERROR, "FS")
                }
        }
    }

    // --- Full AI Suite Engine (Gemini + NotebookLM + Antigravity + Local API) ---

    fun setAiBackendMode(mode: AiBackendMode) {
        viewModelScope.launch {
            repository.setAiBackendMode(mode)
            _localTestStatus.value = null
        }
    }

    fun updateAiConfig(config: AiConfig) {
        viewModelScope.launch {
            repository.saveAiConfig(config)
        }
    }

    fun selectAiWorkspace(workspace: AiSuiteWorkspace) {
        if (workspace != AiSuiteWorkspace.GEMINI) {
            _isImageGenMode.value = false
        }
        updateAiConfig(aiConfig.value.copy(activeWorkspace = workspace))
    }

    fun toggleImageGenMode() {
        _isImageGenMode.value = !_isImageGenMode.value
    }

    fun updateLocalApiConfig(baseUrl: String, model: String, protocol: LocalApiProtocol, apiKey: String) {
        viewModelScope.launch {
            repository.updateLocalApiConfig(baseUrl, model, protocol, apiKey)
            _localTestStatus.value = "Saved local API settings."
        }
    }

    fun testLocalApiConnection() {
        viewModelScope.launch {
            _localTestStatus.value = "Probing local server..."
            val cfg = aiConfig.value
            val result = aiRepository.probeLocalServer(cfg)
            result.onSuccess { probe ->
                _localDiscoveredModels.value = probe.models
                _localTestStatus.value = "OK: ${probe.summary}"
                val candidate = probe.loadedModel
                if (!candidate.isNullOrBlank() && (cfg.localModel.isBlank() || cfg.localModel == "local-gguf")) {
                    repository.saveAiConfig(cfg.copy(localModel = candidate))
                }
            }.onFailure { err ->
                _localDiscoveredModels.value = emptyList()
                _localTestStatus.value = "FAIL: ${err.localizedMessage ?: "Unreachable"}"
            }
        }
    }

    fun onGgufModelPicked(uri: Uri) {
        viewModelScope.launch {
            fileSystemService.inspectDocumentMeta(uri)
                .onSuccess { (name, sizeBytes) ->
                    val sizeLabel = if (sizeBytes > 0L) {
                        val gb = sizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                        if (gb >= 1.0) String.format(Locale.US, "%.2f GB", gb)
                        else "${sizeBytes / (1024L * 1024L)} MB"
                    } else "size unknown"
                    val updated = aiConfig.value.copy(
                        localProtocol = LocalApiProtocol.LLAMA_CPP_SERVER,
                        localModel = name.removeSuffix(".gguf"),
                        llamaCppGgufHint = name
                    )
                    repository.saveAiConfig(updated)
                    _localTestStatus.value = "Selected GGUF: $name ($sizeLabel). Start llama-server locally or on LAN, then tap TEST & DISCOVER."
                    _events.tryEmit(LauncherEvent.ShowToast("Selected GGUF: $name ($sizeLabel)"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("GGUF inspect failed: ${err.localizedMessage}"))
                }
        }
    }

    // --- Hugging Face GGUF Model Portal ---

    fun refreshDownloadedGgufModels() {
        _hfDownloadedModels.value = huggingFaceService.listDownloadedModels()
    }

    fun searchHuggingFaceModels(query: String, sort: HfSortOption = HfSortOption.DOWNLOADS) {
        viewModelScope.launch {
            _hfIsSearching.value = true
            _hfSearchError.value = null
            huggingFaceService.searchGgufModels(
                query = query,
                sort = sort,
                hfToken = aiConfig.value.huggingFaceToken
            ).onSuccess { models ->
                _hfSearchResults.value = models
                if (models.isEmpty()) {
                    _hfSearchError.value = "No GGUF models matched \"$query\"."
                }
            }.onFailure { err ->
                _hfSearchError.value = err.localizedMessage ?: "Failed to query Hugging Face Hub"
            }
            _hfIsSearching.value = false
        }
    }

    fun loadHuggingFaceRepoFiles(repoId: String) {
        if (repoId in _hfLoadingRepoFiles.value) return
        viewModelScope.launch {
            _hfLoadingRepoFiles.value = _hfLoadingRepoFiles.value + repoId
            huggingFaceService.fetchGgufFiles(repoId, aiConfig.value.huggingFaceToken)
                .onSuccess { files ->
                    _hfExpandedRepoFiles.value = _hfExpandedRepoFiles.value + (repoId to files)
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Failed to inspect $repoId: ${err.localizedMessage}"))
                }
            _hfLoadingRepoFiles.value = _hfLoadingRepoFiles.value - repoId
        }
    }

    fun downloadHuggingFaceGguf(file: HfGgufFile) {
        if (hfDownloadJob?.isActive == true) {
            _events.tryEmit(LauncherEvent.ShowToast("A model download is already in progress."))
            return
        }
        hfDownloadJob = viewModelScope.launch {
            huggingFaceService.downloadGgufFile(
                file = file,
                hfToken = aiConfig.value.huggingFaceToken,
                onProgress = { progress -> _hfDownloadProgress.value = progress }
            ).onSuccess { downloaded ->
                _hfDownloadProgress.value = null
                refreshDownloadedGgufModels()
                _events.tryEmit(LauncherEvent.ShowToast("Downloaded ${downloaded.fileName}"))
                appendLine(
                    "hf download complete: ${downloaded.fileName} (${HuggingFaceHubService.formatBytes(downloaded.sizeBytes)})",
                    TerminalLineKind.SUCCESS,
                    "HF"
                )
            }.onFailure { err ->
                _hfDownloadProgress.value = null
                if (err !is CancellationException) {
                    _events.tryEmit(LauncherEvent.ShowToast("Download failed: ${err.localizedMessage}"))
                }
            }
        }
    }

    fun cancelHuggingFaceDownload() {
        hfDownloadJob?.cancel()
        hfDownloadJob = null
        _hfDownloadProgress.value = null
        _events.tryEmit(LauncherEvent.ShowToast("Download cancelled"))
    }

    fun useDownloadedGgufModel(model: DownloadedGgufModel) {
        viewModelScope.launch {
            val updated = aiConfig.value.copy(
                mode = AiBackendMode.LOCAL_API,
                localProtocol = LocalApiProtocol.LLAMA_CPP_SERVER,
                localModel = model.fileName.removeSuffix(".gguf"),
                llamaCppGgufHint = model.absolutePath
            )
            repository.saveAiConfig(updated)
            _localTestStatus.value = "Selected ${model.fileName} (${model.quantization}). Copy the generated llama-server command or tap TEST & DISCOVER."
            _events.tryEmit(LauncherEvent.ShowToast("Configured llama.cpp for ${model.fileName}"))
        }
    }

    fun deleteDownloadedGgufModel(model: DownloadedGgufModel) {
        if (huggingFaceService.deleteDownloadedModel(model.absolutePath)) {
            refreshDownloadedGgufModels()
            _events.tryEmit(LauncherEvent.ShowToast("Deleted ${model.fileName}"))
        } else {
            _events.tryEmit(LauncherEvent.ShowToast("Could not delete ${model.fileName}"))
        }
    }

    fun saveHuggingFaceToken(token: String) {
        viewModelScope.launch {
            repository.saveAiConfig(aiConfig.value.copy(huggingFaceToken = token.trim()))
            _events.tryEmit(
                LauncherEvent.ShowToast(
                    if (token.isBlank()) "Cleared Hugging Face token" else "Saved Hugging Face token locally"
                )
            )
        }
    }

    fun onAiImagePicked(uri: Uri) {
        viewModelScope.launch {
            fileSystemService.decodeBitmapFromUri(uri)
                .onSuccess { (name, bmp) ->
                    _pendingAiImage.value = name to bmp
                    _pendingAiFile.value = null
                    _events.tryEmit(LauncherEvent.ShowToast("Attached image: $name"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Image load failed: ${err.localizedMessage}"))
                }
        }
    }

    fun onAiFileAttachmentPicked(uri: Uri) {
        viewModelScope.launch {
            fileSystemService.readUriAsText(uri)
                .onSuccess { (name, text) ->
                    _pendingAiFile.value = name to text
                    _pendingAiImage.value = null
                    _events.tryEmit(LauncherEvent.ShowToast("Attached file: $name"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("File read failed: ${err.localizedMessage}"))
                }
        }
    }

    fun clearAiAttachments() {
        _pendingAiImage.value = null
        _pendingAiFile.value = null
    }

    // --- NotebookLM Sources & Studio ---

    fun addNotebookWorkspaceFile(entry: FsEntry) {
        viewModelScope.launch {
            fileSystemService.readFilePreview(entry)
                .onSuccess { preview ->
                    if (preview.isBinary) {
                        _events.tryEmit(LauncherEvent.ShowToast("Cannot index binary file: ${entry.name}"))
                        return@onSuccess
                    }
                    val src = NotebookSource(
                        id = UUID.randomUUID().toString(),
                        title = entry.name.substringAfterLast('/'),
                        kind = NotebookSourceKind.WORKSPACE_FILE,
                        content = preview.content,
                        origin = "~/workspace/${entry.localPath ?: entry.name}"
                    )
                    _notebookSources.value = _notebookSources.value + src
                    _events.tryEmit(LauncherEvent.ShowToast("Added source: ${src.title}"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Source read failed: ${err.localizedMessage}"))
                }
        }
    }

    fun onNotebookDocPicked(uri: Uri) {
        viewModelScope.launch {
            fileSystemService.readUriAsText(uri)
                .onSuccess { (name, text) ->
                    val src = NotebookSource(
                        id = UUID.randomUUID().toString(),
                        title = name,
                        kind = NotebookSourceKind.ANDROID_DOC,
                        content = text,
                        origin = "Android SAF Document"
                    )
                    _notebookSources.value = _notebookSources.value + src
                    _events.tryEmit(LauncherEvent.ShowToast("Imported source: $name"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Import failed: ${err.localizedMessage}"))
                }
        }
    }

    fun addNotebookUrlSource(rawUrl: String) {
        viewModelScope.launch {
            _events.tryEmit(LauncherEvent.ShowToast("Fetching URL text..."))
            aiRepository.fetchUrlPlainText(rawUrl)
                .onSuccess { (title, text) ->
                    val src = NotebookSource(
                        id = UUID.randomUUID().toString(),
                        title = title.take(40),
                        kind = NotebookSourceKind.WEB_URL,
                        content = text,
                        origin = rawUrl
                    )
                    _notebookSources.value = _notebookSources.value + src
                    _events.tryEmit(LauncherEvent.ShowToast("Indexed URL: ${src.title}"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("URL fetch failed: ${err.localizedMessage}"))
                }
        }
    }

    fun addNotebookNoteSource(title: String, body: String) {
        if (body.isBlank()) return
        val src = NotebookSource(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Pasted Note" },
            kind = NotebookSourceKind.PASTED_NOTE,
            content = body,
            origin = "Manual Note"
        )
        _notebookSources.value = _notebookSources.value + src
        _events.tryEmit(LauncherEvent.ShowToast("Added note: ${src.title}"))
    }

    fun toggleNotebookSource(sourceId: String) {
        _notebookSources.value = _notebookSources.value.map {
            if (it.id == sourceId) it.copy(enabled = !it.enabled) else it
        }
    }

    fun removeNotebookSource(sourceId: String) {
        _notebookSources.value = _notebookSources.value.filterNot { it.id == sourceId }
    }

    fun clearNotebookSources() {
        _notebookSources.value = emptyList()
        _events.tryEmit(LauncherEvent.ShowToast("Cleared NotebookLM sources"))
    }

    fun generateNotebookStudio(artifact: NotebookStudioArtifact) {
        val enabled = _notebookSources.value.filter { it.enabled }
        if (enabled.isEmpty()) {
            _events.tryEmit(LauncherEvent.ShowToast("Add and enable at least one NotebookLM source first."))
            return
        }
        val cfg = aiConfig.value.copy(activeWorkspace = AiSuiteWorkspace.NOTEBOOK_LM)

        if (artifact == NotebookStudioArtifact.AUDIO_OVERVIEW) {
            if (cfg.mode == AiBackendMode.CLOUD_GEMINI) {
                checkPersonalCloudQuota()?.let { quotaError ->
                    _aiStreamState.value = AiStreamState.Error(quotaError)
                    return
                }
            }
            _chatMessages.value = _chatMessages.value + ChatMessage(
                id = UUID.randomUUID().toString(),
                role = ChatRole.USER,
                content = "Generate ${cfg.audioOverviewFormat.label} Audio Overview (${cfg.audioOverviewLength.label}) from ${enabled.size} source(s).",
                backendTag = "STUDIO",
                workspace = AiSuiteWorkspace.NOTEBOOK_LM
            )
            _aiStreamState.value = AiStreamState.Loading("Synthesizing 2-host Audio Overview...")
            viewModelScope.launch {
                try {
                    val (title, lines) = aiRepository.generateNotebookAudioOverview(cfg, enabled)
                    val msgId = UUID.randomUUID().toString()
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        id = msgId,
                        role = ChatRole.ASSISTANT,
                        content = title,
                        backendTag = "NB-LM AUDIO",
                        workspace = AiSuiteWorkspace.NOTEBOOK_LM,
                        podcastScript = lines
                    )
                    _aiStreamState.value = AiStreamState.Idle
                    if (cfg.mode == AiBackendMode.CLOUD_GEMINI) {
                        recordCloudAiUsageIfSignedIn(lines.sumOf { it.text.length } + enabled.sumOf { it.content.length.coerceAtMost(4000) })
                    }
                    if (cfg.autoSpeakReplies && lines.isNotEmpty()) {
                        aiVoiceEngine.speakPodcast(msgId, lines, cfg.ttsSpeechRate)
                    }
                } catch (e: TimeoutCancellationException) {
                    _aiStreamState.value = AiStreamState.Error("Audio Overview timed out. Please try again.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Audio Overview failed", e)
                    _aiStreamState.value = AiStreamState.Error(e.localizedMessage ?: "Audio Overview failed.")
                }
            }
            return
        }

        val studioPrompt = when (artifact) {
            NotebookStudioArtifact.STUDY_GUIDE ->
                "Create a structured Study Guide from the enabled sources: Key Concepts, Technical Glossary, and 5 Short-Answer Review Questions with answers."
            NotebookStudioArtifact.BRIEFING_DOC ->
                "Write a concise Executive Briefing Document synthesizing the enabled sources: Core Thesis, Key Findings, Risks/Open Questions, and Actionable Recommendations."
            NotebookStudioArtifact.FAQ ->
                "Generate a comprehensive FAQ (6-8 high-value questions and source-cited answers) covering the enabled sources."
            NotebookStudioArtifact.TIMELINE ->
                "Build a structured Timeline & Conceptual Mind-Map Outline showing sequence, dependencies, and major milestones across the enabled sources."
            NotebookStudioArtifact.AUDIO_OVERVIEW -> ""
        }
        sendAiPrompt(studioPrompt, mirrorToTerminal = false, forcedArtifactFileName = "notebook/${artifact.fileName}")
    }

    // --- Voice / TTS & Workspace Artifact Saving ---

    fun speakMessage(messageId: String, text: String) {
        aiVoiceEngine.speakText(messageId, text, aiConfig.value.ttsSpeechRate)
    }

    fun playPodcast(messageId: String, lines: List<PodcastLine>) {
        aiVoiceEngine.speakPodcast(messageId, lines, aiConfig.value.ttsSpeechRate)
    }

    fun stopVoicePlayback() {
        aiVoiceEngine.stop()
    }

    fun saveGeneratedImageToWorkspace(bitmap: Bitmap) {
        viewModelScope.launch {
            val fileName = "images/nano_banana_${System.currentTimeMillis() % 100000}.png"
            fileSystemService.saveBitmapToWorkspace(bitmap, fileName)
                .onSuccess { rel ->
                    refreshDirectory()
                    _events.tryEmit(LauncherEvent.ShowToast("Saved ~/workspace/$rel"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Save failed: ${err.localizedMessage}"))
                }
        }
    }

    fun saveArtifactToWorkspace(relativePath: String, content: String) {
        viewModelScope.launch {
            fileSystemService.writeLocalFile(FsLocation.LocalWorkspace(), relativePath, content)
                .onSuccess { rel ->
                    refreshDirectory()
                    _events.tryEmit(LauncherEvent.ShowToast("Saved ~/workspace/$rel"))
                }
                .onFailure { err ->
                    _events.tryEmit(LauncherEvent.ShowToast("Save failed: ${err.localizedMessage}"))
                }
        }
    }

    // --- Shared RAG Knowledge Base (Phone Files / Google Drive / Folders / ~/workspace) ---

    fun indexRagDocumentUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _ragIsIndexing.value = true
        _ragStatus.value = "Indexing ${uris.size} file(s) into Shared RAG..."
        viewModelScope.launch {
            var successCount = 0
            var totalChunks = 0
            var lastError: String? = null
            val appCtx = getApplication<Application>()
            for (uri in uris) {
                SharedRagEngine.extractFromUri(appCtx, uri).fold(
                    onSuccess = { extracted ->
                        val existing = repository.findRagDocumentByUriOrPath(extracted.uriOrPath)
                        val docId = existing?.id ?: UUID.randomUUID().toString()
                        val chunks = SharedRagEngine.chunkDocument(docId, extracted.title, extracted.text)
                        if (chunks.isNotEmpty()) {
                            val doc = RagDocumentEntity(
                                id = docId,
                                title = extracted.title,
                                originType = extracted.originType,
                                uriOrPath = extracted.uriOrPath,
                                mimeType = extracted.mimeType,
                                chunkCount = chunks.size,
                                charCount = extracted.text.length,
                                enabled = existing?.enabled ?: true,
                                indexedAtMs = System.currentTimeMillis()
                            )
                            repository.saveRagDocumentWithChunks(doc, chunks)
                            successCount++
                            totalChunks += chunks.size
                        }
                    },
                    onFailure = { err -> lastError = err.localizedMessage }
                )
            }
            _ragIsIndexing.value = false
            _ragStatus.value = when {
                successCount > 0 && lastError == null ->
                    "Indexed $successCount file(s) ($totalChunks chunks) into Shared RAG."
                successCount > 0 ->
                    "Indexed $successCount file(s) ($totalChunks chunks). Skipped 1+: $lastError"
                else ->
                    "Index failed: ${lastError ?: "No readable text found."}"
            }
        }
    }

    fun indexRagSafFolder(treeUri: Uri, labelOverride: String? = null) {
        _ragIsIndexing.value = true
        _ragStatus.value = "Scanning folder for Shared RAG..."
        viewModelScope.launch {
            val appCtx = getApplication<Application>()
            val rootLoc = fileSystemService.buildRootLocationForSafTree(treeUri)
            val folderName = labelOverride?.ifBlank { rootLoc.treeName } ?: rootLoc.treeName
            val authority = treeUri.authority.orEmpty().lowercase()
            val origin = if ("google.android.apps.docs" in authority || "drive" in authority) "DRIVE" else "FOLDER"

            val discoveredFiles = mutableListOf<Pair<String, FsEntry>>()
            fileSystemService.listDirectory(rootLoc).onSuccess { top ->
                for (entry in top) {
                    if (!entry.isDirectory) {
                        discoveredFiles += entry.name to entry
                    } else if (entry.safDocumentId != null && discoveredFiles.size < 24) {
                        val subLoc = fileSystemService.enterDirectory(rootLoc, entry)
                        fileSystemService.listDirectory(subLoc).onSuccess { children ->
                            children.filter { !it.isDirectory }.take(10).forEach { child ->
                                discoveredFiles += "${entry.name}/${child.name}" to child
                            }
                        }
                    }
                    if (discoveredFiles.size >= 24) break
                }
            }

            var indexed = 0
            var chunksTotal = 0
            for ((relName, entry) in discoveredFiles.take(24)) {
                val docIdStr = entry.safDocumentId ?: continue
                val docUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, docIdStr)
                SharedRagEngine.extractFromUri(appCtx, docUri, forcedOrigin = origin).onSuccess { extracted ->
                    val title = "$folderName/$relName"
                    val existing = repository.findRagDocumentByUriOrPath(extracted.uriOrPath)
                    val id = existing?.id ?: UUID.randomUUID().toString()
                    val chunks = SharedRagEngine.chunkDocument(id, title, extracted.text)
                    if (chunks.isNotEmpty()) {
                        repository.saveRagDocumentWithChunks(
                            RagDocumentEntity(
                                id = id,
                                title = title,
                                originType = origin,
                                uriOrPath = extracted.uriOrPath,
                                mimeType = extracted.mimeType,
                                chunkCount = chunks.size,
                                charCount = extracted.text.length,
                                enabled = existing?.enabled ?: true,
                                indexedAtMs = System.currentTimeMillis()
                            ),
                            chunks
                        )
                        indexed++
                        chunksTotal += chunks.size
                    }
                }
            }
            _ragIsIndexing.value = false
            _ragStatus.value = if (indexed > 0) {
                "Indexed $indexed file(s) ($chunksTotal chunks) from /$folderName."
            } else {
                "No readable text/doc files found in /$folderName."
            }
        }
    }

    fun indexRagLocalWorkspace() {
        _ragIsIndexing.value = true
        _ragStatus.value = "Indexing ~/workspace files..."
        viewModelScope.launch {
            val files = fileSystemService.listAllWorkspaceTextFiles()
            var indexed = 0
            var totalChunks = 0
            for (entry in files.take(30)) {
                val relPath = entry.localPath ?: continue
                fileSystemService.readFilePreview(entry, maxBytes = 128 * 1024).onSuccess { preview ->
                    if (!preview.isBinary && preview.content.isNotBlank()) {
                        val key = "workspace://$relPath"
                        val existing = repository.findRagDocumentByUriOrPath(key)
                        val docId = existing?.id ?: UUID.randomUUID().toString()
                        val chunks = SharedRagEngine.chunkDocument(docId, relPath, preview.content)
                        if (chunks.isNotEmpty()) {
                            repository.saveRagDocumentWithChunks(
                                RagDocumentEntity(
                                    id = docId,
                                    title = relPath,
                                    originType = "WORKSPACE",
                                    uriOrPath = key,
                                    mimeType = entry.mimeType,
                                    chunkCount = chunks.size,
                                    charCount = preview.content.length,
                                    enabled = existing?.enabled ?: true,
                                    indexedAtMs = System.currentTimeMillis()
                                ),
                                chunks
                            )
                            indexed++
                            totalChunks += chunks.size
                        }
                    }
                }
            }
            _ragIsIndexing.value = false
            _ragStatus.value = if (indexed > 0) {
                "Indexed $indexed ~/workspace file(s) ($totalChunks chunks)."
            } else {
                "No text files found in ~/workspace to index."
            }
        }
    }

    fun refreshRagDocument(doc: RagDocumentEntity) {
        _ragIsIndexing.value = true
        _ragStatus.value = "Refreshing ${doc.title}..."
        viewModelScope.launch {
            if (doc.uriOrPath.startsWith("workspace://")) {
                val relPath = doc.uriOrPath.removePrefix("workspace://")
                val entry = fileSystemService.listAllWorkspaceTextFiles().firstOrNull { it.localPath == relPath }
                if (entry != null) {
                    fileSystemService.readFilePreview(entry, maxBytes = 128 * 1024).onSuccess { preview ->
                        val chunks = SharedRagEngine.chunkDocument(doc.id, doc.title, preview.content)
                        repository.saveRagDocumentWithChunks(
                            doc.copy(chunkCount = chunks.size, charCount = preview.content.length, indexedAtMs = System.currentTimeMillis()),
                            chunks
                        )
                        _ragStatus.value = "Refreshed ${doc.title} (${chunks.size} chunks)."
                    }.onFailure { err ->
                        _ragStatus.value = "Refresh failed: ${err.localizedMessage}"
                    }
                } else {
                    _ragStatus.value = "File no longer exists in ~/workspace."
                }
            } else {
                val appCtx = getApplication<Application>()
                val uri = Uri.parse(doc.uriOrPath)
                SharedRagEngine.extractFromUri(appCtx, uri, forcedOrigin = doc.originType).fold(
                    onSuccess = { extracted ->
                        val chunks = SharedRagEngine.chunkDocument(doc.id, extracted.title, extracted.text)
                        repository.saveRagDocumentWithChunks(
                            doc.copy(
                                title = extracted.title,
                                chunkCount = chunks.size,
                                charCount = extracted.text.length,
                                indexedAtMs = System.currentTimeMillis()
                            ),
                            chunks
                        )
                        _ragStatus.value = "Refreshed ${extracted.title} (${chunks.size} chunks)."
                    },
                    onFailure = { err ->
                        _ragStatus.value = "Could not re-read ${doc.title}: ${err.localizedMessage}"
                    }
                )
            }
            _ragIsIndexing.value = false
        }
    }

    fun toggleRagDocument(docId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setRagDocumentEnabled(docId, enabled)
        }
    }

    fun deleteRagDocument(docId: String) {
        viewModelScope.launch {
            repository.deleteRagDocument(docId)
            _ragStatus.value = "Removed document from Shared RAG."
        }
    }

    fun clearAllRagDocuments() {
        viewModelScope.launch {
            repository.clearAllRagDocuments()
            _ragPreviewMatches.value = emptyList()
            _ragStatus.value = "Cleared Shared RAG knowledge base."
        }
    }

    fun runRagPreviewSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            _ragPreviewMatches.value = emptyList()
            return
        }
        viewModelScope.launch {
            val enabledChunks = repository.getAllEnabledRagChunks()
            val result = SharedRagEngine.retrieveTopChunks(q, enabledChunks, topK = aiConfig.value.sharedRagTopK)
            _ragPreviewMatches.value = result.matches
        }
    }

    private suspend fun retrieveSharedRagForPrompt(prompt: String, cfg: AiConfig): RagRetrievalResult {
        if (!cfg.sharedRagEnabled) return RagRetrievalResult(emptyList(), emptyList(), "")
        val enabledChunks = repository.getAllEnabledRagChunks()
        if (enabledChunks.isEmpty()) return RagRetrievalResult(emptyList(), emptyList(), "")
        return SharedRagEngine.retrieveTopChunks(
            query = prompt,
            allEnabledChunks = enabledChunks,
            topK = cfg.sharedRagTopK.coerceIn(2, 10)
        )
    }

    // --- Antigravity Remote Workspaces (GitHub / WebDAV / Mounted SAF) ---

    fun testGitHubConnection(token: String, repo: String, branch: String) {
        _remoteWorkspaceStatus.value = "Testing GitHub connection..."
        viewModelScope.launch {
            githubClient.testConnection(token, repo, branch)
                .onSuccess { msg -> _remoteWorkspaceStatus.value = msg }
                .onFailure { err -> _remoteWorkspaceStatus.value = "GitHub error: ${err.localizedMessage}" }
        }
    }

    fun loadGitHubRepos(token: String) {
        _remoteWorkspaceStatus.value = "Loading recently updated GitHub repos..."
        viewModelScope.launch {
            githubClient.listUserRepos(token)
                .onSuccess { repos ->
                    _githubRepos.value = repos
                    _remoteWorkspaceStatus.value = if (repos.isEmpty()) {
                        "No repositories returned for this token."
                    } else {
                        "Loaded ${repos.size} repo(s). Tap one to select."
                    }
                }
                .onFailure { err ->
                    _remoteWorkspaceStatus.value = "GitHub error: ${err.localizedMessage}"
                }
        }
    }

    fun testWebDavConnection(baseUrl: String, username: String, password: String) {
        _remoteWorkspaceStatus.value = "Testing WebDAV network drive..."
        viewModelScope.launch {
            webDavClient.testConnection(baseUrl, username, password)
                .onSuccess { msg -> _remoteWorkspaceStatus.value = msg }
                .onFailure { err -> _remoteWorkspaceStatus.value = "WebDAV error: ${err.localizedMessage}" }
        }
    }

    fun selectAntigravitySafMount(mounted: MountedDirEntity) {
        val updated = aiConfig.value.copy(
            antigravityTarget = AntigravityTarget.MOUNTED_SAF,
            antigravitySafTreeUri = mounted.uriString,
            antigravitySafDisplayName = mounted.displayName
        )
        updateAiConfig(updated)
        _remoteWorkspaceStatus.value = "Antigravity linked to /mnt/${mounted.displayName}"
    }

    private fun describeAntigravityTarget(cfg: AiConfig): String = when (cfg.antigravityTarget) {
        AntigravityTarget.LOCAL_WORKSPACE -> "~/workspace"
        AntigravityTarget.GITHUB_REPO -> {
            val r = cfg.githubRepo.ifBlank { "unconfigured" }
            val b = cfg.githubBranch.ifBlank { "main" }
            "GitHub $r@$b"
        }
        AntigravityTarget.NETWORK_WEBDAV -> {
            val host = cfg.webDavBaseUrl.removePrefix("https://").removePrefix("http://").substringBefore('/').ifBlank { "unconfigured" }
            "WebDAV ($host)"
        }
        AntigravityTarget.MOUNTED_SAF -> "/mnt/${cfg.antigravitySafDisplayName.ifBlank { "unmounted" }}"
    }

    private suspend fun buildAntigravitySnapshot(cfg: AiConfig): String {
        if (!cfg.antigravityAutoWorkspaceContext) return ""
        return when (cfg.antigravityTarget) {
            AntigravityTarget.LOCAL_WORKSPACE -> fileSystemService.buildWorkspaceContextSnapshot()
            AntigravityTarget.GITHUB_REPO -> {
                githubClient.buildRepoContextSnapshot(
                    token = cfg.githubToken,
                    repo = cfg.githubRepo,
                    branch = cfg.githubBranch
                ).getOrElse { err ->
                    throw IllegalStateException("Could not read GitHub repo: ${err.localizedMessage}")
                }
            }
            AntigravityTarget.NETWORK_WEBDAV -> {
                webDavClient.buildDriveContextSnapshot(
                    baseUrl = cfg.webDavBaseUrl,
                    username = cfg.webDavUsername,
                    password = cfg.webDavPassword
                ).getOrElse { err ->
                    throw IllegalStateException("Could not read WebDAV drive: ${err.localizedMessage}")
                }
            }
            AntigravityTarget.MOUNTED_SAF -> {
                fileSystemService.buildSafContextSnapshot(
                    treeUriString = cfg.antigravitySafTreeUri,
                    displayName = cfg.antigravitySafDisplayName
                ).getOrElse { err ->
                    throw IllegalStateException("Could not read Mounted SAF drive: ${err.localizedMessage}")
                }
            }
        }
    }

    // --- Antigravity Action Execution ---

    fun approveAgentAction(messageId: String, action: AgentProposedAction) {
        viewModelScope.launch {
            val result = executeAgentActionInternal(action)
            updateActionInMessage(messageId, action.id, result.first, result.second)
            refreshDirectory()
        }
    }

    fun rejectAgentAction(messageId: String, action: AgentProposedAction) {
        updateActionInMessage(messageId, action.id, AgentActionStatus.REJECTED, "Skipped by user")
    }

    private suspend fun executeAgentActionInternal(action: AgentProposedAction): Pair<AgentActionStatus, String> {
        val cfg = aiConfig.value
        val targetPathForArtifact = if (action.pathOrCommand.startsWith("artifacts/")) {
            action.pathOrCommand
        } else {
            "artifacts/${action.pathOrCommand.trimStart('/')}"
        }

        return when (action.type) {
            AgentActionType.WRITE_FILE, AgentActionType.SAVE_ARTIFACT -> {
                val relPath = if (action.type == AgentActionType.SAVE_ARTIFACT) targetPathForArtifact else action.pathOrCommand
                when (cfg.antigravityTarget) {
                    AntigravityTarget.LOCAL_WORKSPACE -> {
                        fileSystemService.writeLocalFile(FsLocation.LocalWorkspace(), relPath, action.content)
                            .fold(
                                onSuccess = {
                                    val verb = if (action.type == AgentActionType.SAVE_ARTIFACT) "Saved artifact" else "Wrote"
                                    AgentActionStatus.APPLIED to "$verb ~/workspace/$it"
                                },
                                onFailure = { AgentActionStatus.FAILED to "Error: ${it.localizedMessage}" }
                            )
                    }
                    AntigravityTarget.GITHUB_REPO -> {
                        val prefix = cfg.githubCommitPrefix.ifBlank { "[Antigravity]" }
                        val cleanSummary = action.summary
                            .removePrefix("[GH] ")
                            .ifBlank { "Update $relPath" }
                            .take(72)
                        githubClient.commitFile(
                            token = cfg.githubToken,
                            repo = cfg.githubRepo,
                            branch = cfg.githubBranch,
                            relativePath = relPath,
                            content = action.content,
                            commitMessage = "$prefix $cleanSummary"
                        ).fold(
                            onSuccess = { AgentActionStatus.APPLIED to it },
                            onFailure = { AgentActionStatus.FAILED to "GitHub push failed: ${it.localizedMessage}" }
                        )
                    }
                    AntigravityTarget.NETWORK_WEBDAV -> {
                        webDavClient.writeFile(
                            baseUrl = cfg.webDavBaseUrl,
                            username = cfg.webDavUsername,
                            password = cfg.webDavPassword,
                            relativePath = relPath,
                            content = action.content
                        ).fold(
                            onSuccess = { AgentActionStatus.APPLIED to it },
                            onFailure = { AgentActionStatus.FAILED to "WebDAV upload failed: ${it.localizedMessage}" }
                        )
                    }
                    AntigravityTarget.MOUNTED_SAF -> {
                        fileSystemService.writeSafFile(
                            treeUriString = cfg.antigravitySafTreeUri,
                            relativePath = relPath,
                            content = action.content
                        ).fold(
                            onSuccess = { AgentActionStatus.APPLIED to it },
                            onFailure = { AgentActionStatus.FAILED to "SAF save failed: ${it.localizedMessage}" }
                        )
                    }
                }
            }
            AgentActionType.CREATE_DIR -> {
                when (cfg.antigravityTarget) {
                    AntigravityTarget.LOCAL_WORKSPACE -> {
                        fileSystemService.createLocalDirectory(FsLocation.LocalWorkspace(), action.pathOrCommand)
                            .fold(
                                onSuccess = { AgentActionStatus.APPLIED to "Created ~/workspace/$it/" },
                                onFailure = { AgentActionStatus.FAILED to "Error: ${it.localizedMessage}" }
                            )
                    }
                    AntigravityTarget.GITHUB_REPO -> {
                        val keepPath = "${action.pathOrCommand.trim('/')}/.gitkeep"
                        val prefix = cfg.githubCommitPrefix.ifBlank { "[Antigravity]" }
                        githubClient.commitFile(
                            token = cfg.githubToken,
                            repo = cfg.githubRepo,
                            branch = cfg.githubBranch,
                            relativePath = keepPath,
                            content = "",
                            commitMessage = "$prefix Create directory ${action.pathOrCommand.trim('/')}"
                        ).fold(
                            onSuccess = { AgentActionStatus.APPLIED to it },
                            onFailure = { AgentActionStatus.FAILED to "GitHub mkdir failed: ${it.localizedMessage}" }
                        )
                    }
                    AntigravityTarget.NETWORK_WEBDAV -> {
                        webDavClient.createDirectory(
                            baseUrl = cfg.webDavBaseUrl,
                            username = cfg.webDavUsername,
                            password = cfg.webDavPassword,
                            relativePath = action.pathOrCommand
                        ).fold(
                            onSuccess = { AgentActionStatus.APPLIED to it },
                            onFailure = { AgentActionStatus.FAILED to "WebDAV mkdir failed: ${it.localizedMessage}" }
                        )
                    }
                    AntigravityTarget.MOUNTED_SAF -> {
                        fileSystemService.createSafDirectory(
                            treeUriString = cfg.antigravitySafTreeUri,
                            relativePath = action.pathOrCommand
                        ).fold(
                            onSuccess = { AgentActionStatus.APPLIED to it },
                            onFailure = { AgentActionStatus.FAILED to "SAF mkdir failed: ${it.localizedMessage}" }
                        )
                    }
                }
            }
            AgentActionType.RUN_CLI -> {
                submitCommand(action.pathOrCommand)
                AgentActionStatus.APPLIED to "Dispatched CLI command: ${action.pathOrCommand}"
            }
        }
    }

    private fun updateActionInMessage(
        messageId: String,
        actionId: String,
        newStatus: AgentActionStatus,
        note: String
    ) {
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == messageId) {
                msg.copy(
                    proposedActions = msg.proposedActions.map { act ->
                        if (act.id == actionId) act.copy(status = newStatus, executionNote = note) else act
                    }
                )
            } else msg
        }
    }

    fun clearAiChat() {
        aiVoiceEngine.stop()
        val ws = aiConfig.value.activeWorkspace
        _chatMessages.value = _chatMessages.value.filterNot { it.workspace == ws && it.role != ChatRole.SYSTEM }
        _aiStreamState.value = AiStreamState.Idle
    }

    fun sendAiPrompt(
        prompt: String,
        mirrorToTerminal: Boolean = false,
        forcedArtifactFileName: String? = null,
        forcedWorkspace: AiSuiteWorkspace? = null
    ) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        val cfg = aiConfig.value
        val activeWs = forcedWorkspace ?: if (mirrorToTerminal) AiSuiteWorkspace.GEMINI else cfg.activeWorkspace
        val effectiveCfg = cfg.copy(activeWorkspace = activeWs)

        if (activeWs != AiSuiteWorkspace.STACK && effectiveCfg.mode == AiBackendMode.CLOUD_GEMINI) {
            checkPersonalCloudQuota()?.let { quotaError ->
                _aiStreamState.value = AiStreamState.Error(quotaError)
                if (mirrorToTerminal) appendLine(quotaError, TerminalLineKind.WARNING, "QUOTA")
                return
            }
        }

        val imgAttachment = if (activeWs == AiSuiteWorkspace.GEMINI) _pendingAiImage.value else null
        val fileAttachment = if (activeWs == AiSuiteWorkspace.GEMINI) _pendingAiFile.value else null
        clearAiAttachments()

        val priorHistory = _chatMessages.value
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = ChatRole.USER,
            content = clean,
            backendTag = "YOU",
            workspace = activeWs,
            attachedImage = imgAttachment?.second,
            attachedLabel = imgAttachment?.first ?: fileAttachment?.first
        )
        _chatMessages.value = priorHistory + userMsg

        val backendBadge = when {
            activeWs == AiSuiteWorkspace.STACK -> {
                val sc = effectiveCfg.stackConfig
                if (sc.targetMode == StackTargetMode.STONESAGE_AGENT) {
                    "STONESAGE:${sc.stoneSageAgentId.ifBlank { "computer" }}"
                } else {
                    "LODESTONE:${sc.lodestoneRole.ifBlank { "coordinator" }}"
                }
            }
            effectiveCfg.mode == AiBackendMode.LOCAL_API -> "LOCAL:${effectiveCfg.localModel}"
            activeWs == AiSuiteWorkspace.GEMINI && _isImageGenMode.value -> effectiveCfg.imageGenModel.label.uppercase()
            activeWs == AiSuiteWorkspace.NOTEBOOK_LM -> "NB-LM"
            activeWs == AiSuiteWorkspace.ANTIGRAVITY -> "ANTIGRAVITY:${effectiveCfg.antigravityMode.label.uppercase()}"
            else -> "GEMINI:${effectiveCfg.activeGem.shortLabel}"
        }

        if (mirrorToTerminal) {
            appendLine("querying $backendBadge...", TerminalLineKind.INFO, "AI")
        }

        // Branch 0: Self-Hosted AI Stack (StoneSage Agent / Lodestone Gateway over Tailscale)
        if (activeWs == AiSuiteWorkspace.STACK) {
            val sc = effectiveCfg.stackConfig
            _aiStreamState.value = AiStreamState.Loading("streaming from $backendBadge...")
            viewModelScope.launch {
                try {
                    val ragResult = retrieveSharedRagForPrompt(clean, effectiveCfg)
                    val reply = aiStackClient.streamStackChat(
                        config = sc,
                        history = priorHistory.filter { it.workspace == AiSuiteWorkspace.STACK },
                        userPrompt = clean,
                        sharedRagContext = ragResult.formattedContext,
                        onChunk = { partial -> _aiStreamState.value = AiStreamState.Streaming(partial) }
                    )
                    val isApproval = sc.targetMode == StackTargetMode.STONESAGE_AGENT &&
                        AiStackClient.detectApprovalPrompt(reply)
                    val assistantId = UUID.randomUUID().toString()
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        id = assistantId,
                        role = ChatRole.ASSISTANT,
                        content = reply,
                        backendTag = backendBadge,
                        workspace = AiSuiteWorkspace.STACK,
                        ragCitations = ragResult.citedTitles,
                        needsApproval = isApproval
                    )
                    _aiStreamState.value = AiStreamState.Idle
                    if (isApproval) {
                        watchBridgeClient.ask(
                            config = sc,
                            text = reply.take(120),
                            project = sc.stoneSageAgentId.ifBlank { "computer" }
                        )
                    } else if (sc.watchMirrorNotifications || sc.watchBridgeUrl.isNotBlank()) {
                        watchBridgeClient.notify(
                            config = sc,
                            text = reply.take(110),
                            kind = "done",
                            project = if (sc.targetMode == StackTargetMode.STONESAGE_AGENT) "computer" else "lodestone"
                        )
                    }
                    if (effectiveCfg.autoSpeakReplies) {
                        aiVoiceEngine.speakText(assistantId, reply, effectiveCfg.ttsSpeechRate)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "AI Stack turn failed", e)
                    val msg = e.localizedMessage ?: "AI Stack request failed."
                    _aiStreamState.value = AiStreamState.Error(msg)
                    if (sc.watchMirrorNotifications || sc.watchBridgeUrl.isNotBlank()) {
                        watchBridgeClient.notify(sc, msg.take(100), kind = "err", project = "stack")
                    }
                }
            }
            return
        }

        // Branch 1: Nano Banana Image Generation / Editing
        if (activeWs == AiSuiteWorkspace.GEMINI && _isImageGenMode.value && effectiveCfg.mode == AiBackendMode.CLOUD_GEMINI) {
            _aiStreamState.value = AiStreamState.Loading("Synthesizing with ${effectiveCfg.imageGenModel.label} (30-60s)...")
            viewModelScope.launch {
                try {
                    val bmp = aiRepository.generateOrEditImage(
                        config = effectiveCfg,
                        prompt = clean,
                        inputBitmap = imgAttachment?.second
                    )
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = ChatRole.ASSISTANT,
                        content = if (imgAttachment != null) "Edited image for: $clean" else "Generated image for: $clean",
                        backendTag = backendBadge,
                        workspace = AiSuiteWorkspace.GEMINI,
                        generatedBitmap = bmp
                    )
                    _aiStreamState.value = AiStreamState.Idle
                    recordCloudAiUsageIfSignedIn(clean.length + 1200)
                } catch (e: TimeoutCancellationException) {
                    _aiStreamState.value = AiStreamState.Error("Image generation timed out after 60s.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Image generation failed", e)
                    _aiStreamState.value = AiStreamState.Error(e.localizedMessage ?: "Image generation failed.")
                }
            }
            return
        }

        // Branch 2: Antigravity Autonomous Workspace Agent
        if (activeWs == AiSuiteWorkspace.ANTIGRAVITY) {
            val targetDisplay = describeAntigravityTarget(effectiveCfg)
            _aiStreamState.value = AiStreamState.Loading("Antigravity inspecting $targetDisplay...")
            viewModelScope.launch {
                try {
                    val snapshot = buildAntigravitySnapshot(effectiveCfg)
                    val ragResult = retrieveSharedRagForPrompt(clean, effectiveCfg)
                    val result = aiRepository.runAntigravityTurn(
                        config = effectiveCfg,
                        workspaceSnapshot = snapshot,
                        history = priorHistory,
                        userPrompt = clean,
                        sharedRagContext = ragResult.formattedContext
                    )

                    var planTitle: String? = null
                    if (!result.planMarkdown.isNullOrBlank()) {
                        planTitle = "artifacts/implementation_plan_${System.currentTimeMillis() % 10000}.md"
                        if (effectiveCfg.antigravityGenerateArtifacts && effectiveCfg.antigravityTarget == AntigravityTarget.LOCAL_WORKSPACE) {
                            fileSystemService.writeLocalFile(FsLocation.LocalWorkspace(), planTitle, result.planMarkdown)
                            refreshDirectory()
                        }
                    }

                    val targetPrefix = when (effectiveCfg.antigravityTarget) {
                        AntigravityTarget.LOCAL_WORKSPACE -> ""
                        AntigravityTarget.GITHUB_REPO -> "[GH] "
                        AntigravityTarget.NETWORK_WEBDAV -> "[DAV] "
                        AntigravityTarget.MOUNTED_SAF -> "[SAF] "
                    }
                    val taggedActions = if (targetPrefix.isNotEmpty()) {
                        result.actions.map { act ->
                            if (act.type == AgentActionType.RUN_CLI || act.summary.startsWith(targetPrefix)) act
                            else act.copy(summary = "$targetPrefix${act.summary}")
                        }
                    } else result.actions

                    val shouldAutoApply = effectiveCfg.antigravityAutonomy == AntigravityAutonomyPolicy.AUTO_APPLY &&
                        effectiveCfg.antigravityTarget == AntigravityTarget.LOCAL_WORKSPACE
                    val finalActions = if (shouldAutoApply) {
                        taggedActions.map { act ->
                            val (status, note) = executeAgentActionInternal(act)
                            act.copy(status = status, executionNote = note)
                        }.also { if (it.isNotEmpty()) refreshDirectory() }
                    } else {
                        taggedActions
                    }

                    val targetBadge = when (effectiveCfg.antigravityTarget) {
                        AntigravityTarget.LOCAL_WORKSPACE -> backendBadge
                        AntigravityTarget.GITHUB_REPO -> "ANTIGRAVITY:GH"
                        AntigravityTarget.NETWORK_WEBDAV -> "ANTIGRAVITY:DAV"
                        AntigravityTarget.MOUNTED_SAF -> "ANTIGRAVITY:SAF"
                    }

                    val assistantId = UUID.randomUUID().toString()
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        id = assistantId,
                        role = ChatRole.ASSISTANT,
                        content = result.reply,
                        backendTag = targetBadge,
                        workspace = AiSuiteWorkspace.ANTIGRAVITY,
                        canvasArtifactTitle = planTitle,
                        canvasArtifactBody = result.planMarkdown,
                        proposedActions = finalActions,
                        ragCitations = ragResult.citedTitles
                    )
                    _aiStreamState.value = AiStreamState.Idle
                    if (effectiveCfg.mode == AiBackendMode.CLOUD_GEMINI) {
                        recordCloudAiUsageIfSignedIn(clean.length + snapshot.length.coerceAtMost(4000) + ragResult.formattedContext.length + result.reply.length)
                    }
                    if (effectiveCfg.autoSpeakReplies) {
                        aiVoiceEngine.speakText(assistantId, result.reply, effectiveCfg.ttsSpeechRate)
                    }
                } catch (e: TimeoutCancellationException) {
                    _aiStreamState.value = AiStreamState.Error("Antigravity agent timed out. Try Fast mode or retry.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Antigravity turn failed", e)
                    _aiStreamState.value = AiStreamState.Error(e.localizedMessage ?: "Antigravity agent failed.")
                }
            }
            return
        }

        // Branch 3: Gemini Chat / Multimodal / Canvas & NotebookLM Grounded Q&A
        _aiStreamState.value = AiStreamState.Loading("awaiting tokens from $backendBadge...")
        viewModelScope.launch {
            try {
                val ragResult = retrieveSharedRagForPrompt(clean, effectiveCfg)
                val reply = aiRepository.streamReply(
                    config = effectiveCfg,
                    history = priorHistory,
                    userPrompt = clean,
                    attachedImage = imgAttachment?.second,
                    attachedFileContext = fileAttachment?.let { "${it.first}:\n${it.second}" },
                    notebookSources = _notebookSources.value,
                    sharedRagContext = ragResult.formattedContext,
                    onChunk = { partial ->
                        _aiStreamState.value = AiStreamState.Streaming(partial)
                    }
                )
                if (reply.isNotBlank()) {
                    val artifactBody = when {
                        forcedArtifactFileName != null -> reply
                        activeWs == AiSuiteWorkspace.GEMINI && effectiveCfg.canvasMode -> extractCanvasArtifact(reply)
                        else -> null
                    }
                    val artifactTitle = when {
                        forcedArtifactFileName != null -> forcedArtifactFileName
                        artifactBody != null -> "artifacts/canvas_${System.currentTimeMillis() % 10000}.txt"
                        else -> null
                    }
                    val assistantId = UUID.randomUUID().toString()
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        id = assistantId,
                        role = ChatRole.ASSISTANT,
                        content = reply,
                        backendTag = backendBadge,
                        workspace = activeWs,
                        canvasArtifactTitle = artifactTitle,
                        canvasArtifactBody = artifactBody,
                        ragCitations = ragResult.citedTitles
                    )
                    _aiStreamState.value = AiStreamState.Idle
                    if (effectiveCfg.mode == AiBackendMode.CLOUD_GEMINI) {
                        recordCloudAiUsageIfSignedIn(clean.length + reply.length + ragResult.formattedContext.length + (fileAttachment?.second?.length ?: 0))
                    }
                    if (effectiveCfg.autoSpeakReplies && !mirrorToTerminal) {
                        aiVoiceEngine.speakText(assistantId, reply, effectiveCfg.ttsSpeechRate)
                    }
                    if (mirrorToTerminal) {
                        if (ragResult.citedTitles.isNotEmpty()) {
                            appendLine("RAG context: ${ragResult.citedTitles.joinToString(", ")}", TerminalLineKind.INFO, "RAG")
                        }
                        appendLine(reply, TerminalLineKind.AI_RESPONSE, backendBadge)
                    }
                } else {
                    val errMsg = "Model returned an empty response."
                    _aiStreamState.value = AiStreamState.Error(errMsg)
                    if (mirrorToTerminal) appendLine(errMsg, TerminalLineKind.ERROR, "AI")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                val msg = "AI request timed out. Check connection or retry."
                _aiStreamState.value = AiStreamState.Error(msg)
                if (mirrorToTerminal) appendLine(msg, TerminalLineKind.ERROR, "AI")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                val msg = e.localizedMessage ?: "AI generation failed."
                _aiStreamState.value = AiStreamState.Error(msg)
                if (mirrorToTerminal) appendLine(msg, TerminalLineKind.ERROR, "AI")
            }
        }
    }

    private fun extractCanvasArtifact(reply: String): String {
        val match = Regex("```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```").find(reply)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() } ?: reply
    }

    override fun onCleared() {
        super.onCleared()
        usageObserverJob?.cancel()
        runCatching { Firebase.auth.removeAuthStateListener(authStateListener) }
        aiVoiceEngine.shutdown()
    }

    // --- CLI Command Processor ---

    fun submitCommand(overrideInput: String? = null) {
        val raw = (overrideInput ?: _commandInput.value).trim()
        if (raw.isEmpty()) return
        _commandInput.value = ""
        historyCursor = -1

        appendLine("${_currentFsLocation.value.displayPath()} \$ $raw", TerminalLineKind.COMMAND)
        viewModelScope.launch { repository.addCommandHistory(raw) }

        // Shortcut '?' for AI
        if (raw.startsWith("?")) {
            val q = raw.removePrefix("?").trim()
            if (q.isNotEmpty()) sendAiPrompt(q, mirrorToTerminal = true)
            return
        }

        val parts = raw.split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].lowercase(Locale.US)
        val arg = parts.getOrNull(1)?.trim().orEmpty()

        // 1. Exact alias match first!
        val matchedAlias = aliases.value.firstOrNull { it.alias.equals(cmd, ignoreCase = true) }
        if (matchedAlias != null && cmd !in setOf("alias", "unalias")) {
            when (matchedAlias.targetType) {
                "APP" -> launchApp(matchedAlias.target)
                "URL" -> openUrl(matchedAlias.target)
                else -> submitCommand(
                    if (arg.isNotEmpty()) "${matchedAlias.target} $arg" else matchedAlias.target
                )
            }
            return
        }

        when (cmd) {
            "help", "man" -> handleHelp()
            "clear", "cls" -> _terminalLines.value = emptyList()
            "sysinfo", "neofetch", "status" -> {
                telemetryService.buildSysInfoLines().forEach {
                    appendLine(it, TerminalLineKind.ACCENT)
                }
            }
            "apps", "ps" -> handleAppsList(arg)
            "launch", "run", "exec" -> handleLaunchCommand(arg)
            "alias" -> handleAliasCommand(arg)
            "unalias" -> {
                if (arg.isBlank()) appendLine("usage: unalias <name>", TerminalLineKind.WARNING)
                else deleteAlias(arg)
            }
            "pin" -> handlePinCommand(arg, pin = true)
            "unpin" -> handlePinCommand(arg, pin = false)
            "folder", "folders" -> handleFolderCommand(arg)
            "sort" -> handleSortCommand(arg)
            "pwd" -> appendLine(_currentFsLocation.value.displayPath(), TerminalLineKind.ACCENT, "CWD")
            "ls", "ll", "dir" -> handleLsCommand(detailed = cmd == "ll")
            "cd" -> handleCdCommand(arg)
            "cat", "head" -> handleCatCommand(arg)
            "open" -> handleOpenCommand(arg)
            "touch" -> {
                if (arg.isBlank()) appendLine("usage: touch <filename>", TerminalLineKind.WARNING)
                else createWorkspaceFile(arg)
            }
            "mkdir" -> {
                if (arg.isBlank()) appendLine("usage: mkdir <dirname>", TerminalLineKind.WARNING)
                else createWorkspaceFolder(arg)
            }
            "write" -> handleWriteCommand(arg)
            "rm" -> handleRmCommand(arg)
            "find" -> handleFindCommand(arg)
            "mount" -> _events.tryEmit(LauncherEvent.RequestMountFolder)
            "g", "google" -> openSearch("https://www.google.com/search?q=", arg, "Google")
            "ddg" -> openSearch("https://duckduckgo.com/?q=", arg, "DuckDuckGo")
            "gh", "github" -> openSearch("https://github.com/search?q=", arg, "GitHub")
            "so" -> openSearch("https://stackoverflow.com/search?q=", arg, "StackOverflow")
            "mdn" -> openSearch("https://developer.mozilla.org/en-US/search?q=", arg, "MDN")
            "wiki" -> openSearch("https://en.wikipedia.org/w/index.php?search=", arg, "Wikipedia")
            "yt" -> openSearch("https://www.youtube.com/results?search_query=", arg, "YouTube")
            "web" -> {
                if (arg.isBlank()) appendLine("usage: web <url>", TerminalLineKind.WARNING)
                else openUrl(arg)
            }
            "ai", "ask", "gemini" -> handleAiCommand(arg)
            "computer", "c" -> handleComputerCommand(arg)
            "stack" -> handleStackCommand(arg)
            "home" -> handleHomeCommand(arg)
            "grove" -> handleGroveCommand(arg)
            "watch" -> handleWatchCommand(arg)
            "cockpit" -> openStoneSageCockpit()
            "theme", "colors" -> handleThemeCommand(arg)
            "calc", "expr" -> handleCalcCommand(arg)
            "uuid" -> appendLine(UUID.randomUUID().toString(), TerminalLineKind.SUCCESS, "UUID")
            "epoch", "date", "time" -> handleEpochCommand()
            "b64e" -> {
                if (arg.isBlank()) appendLine("usage: b64e <text>", TerminalLineKind.WARNING)
                else appendLine(Base64.encodeToString(arg.toByteArray(), Base64.NO_WRAP), TerminalLineKind.SUCCESS, "B64")
            }
            "b64d" -> {
                runCatching { String(Base64.decode(arg, Base64.DEFAULT), Charsets.UTF_8) }
                    .onSuccess { appendLine(it, TerminalLineKind.SUCCESS, "B64") }
                    .onFailure { appendLine("invalid base64 input", TerminalLineKind.ERROR) }
            }
            "sha256" -> {
                if (arg.isBlank()) appendLine("usage: sha256 <text>", TerminalLineKind.WARNING)
                else {
                    val digest = MessageDigest.getInstance("SHA-256").digest(arg.toByteArray())
                    val hex = digest.joinToString("") { "%02x".format(it) }
                    appendLine(hex, TerminalLineKind.SUCCESS, "SHA256")
                }
            }
            "devinfo", "diag" -> {
                telemetryService.buildDevDiagnosticsLines().forEach {
                    appendLine(it, TerminalLineKind.ACCENT, "DEV")
                }
            }
            "ip", "ifconfig" -> {
                val ips = telemetryService.readLocalIpv4Addresses()
                if (ips.isEmpty()) {
                    appendLine("no active non-loopback IPv4 interfaces", TerminalLineKind.WARNING, "NET")
                } else {
                    ips.forEach { (iface, ip) ->
                        appendLine("$iface -> $ip", TerminalLineKind.SUCCESS, "IP")
                    }
                }
            }
            "port", "portcheck", "nc" -> handlePortCheckCommand(arg)
            "curl", "http" -> handleHttpProbeCommand(arg)
            "wallpaper", "wp" -> handleWallpaperCommand(arg)
            "hf", "huggingface", "models" -> {
                _events.tryEmit(LauncherEvent.OpenHuggingFacePortal)
                if (arg.isNotBlank()) {
                    searchHuggingFaceModels(arg)
                }
                appendLine("opening Hugging Face GGUF Model Portal...", TerminalLineKind.INFO, "HF")
            }
            "settings", "cfg" -> openSystemSettings(arg)
            else -> handleSmartFallback(raw)
        }
    }

    private fun handlePortCheckCommand(arg: String) {
        val tokens = arg.split(Regex("\\s+")).filter { it.isNotBlank() }
        val host = tokens.getOrNull(0)
        val port = tokens.getOrNull(1)?.toIntOrNull()
        if (host.isNullOrBlank() || port == null || port !in 1..65535) {
            appendLine("usage: port <host> <port>  (e.g. port 127.0.0.1 8080)", TerminalLineKind.WARNING)
            return
        }
        appendLine("probing tcp://$host:$port ...", TerminalLineKind.INFO, "NET")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val startNs = System.nanoTime()
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(host, port), 2500)
                    }
                    (System.nanoTime() - startNs) / 1_000_000L
                }
            }
            result.onSuccess { ms ->
                appendLine("OPEN tcp://$host:$port (${ms}ms)", TerminalLineKind.SUCCESS, "PORT")
            }.onFailure { err ->
                appendLine("CLOSED/UNREACHABLE tcp://$host:$port (${err.localizedMessage ?: "timeout"})", TerminalLineKind.ERROR, "PORT")
            }
        }
    }

    private fun handleHttpProbeCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: curl <url>  (e.g. curl http://127.0.0.1:8080/health)", TerminalLineKind.WARNING)
            return
        }
        appendLine("GET $arg ...", TerminalLineKind.INFO, "HTTP")
        viewModelScope.launch {
            aiRepository.httpGetDiagnostics(arg)
                .onSuccess { report ->
                    report.lines().forEach { line ->
                        appendLine(line, TerminalLineKind.OUTPUT, "HTTP")
                    }
                }
                .onFailure { err ->
                    appendLine("HTTP error: ${err.localizedMessage}", TerminalLineKind.ERROR, "HTTP")
                }
        }
    }

    private fun handleWallpaperCommand(arg: String) {
        when (arg.lowercase(Locale.US).trim()) {
            "solid", "none", "off" -> {
                setWallpaperMode(WallpaperMode.NONE)
                appendLine("wallpaper mode -> Solid Theme", TerminalLineKind.SUCCESS, "WP")
            }
            "system", "live", "android" -> {
                setWallpaperMode(WallpaperMode.SYSTEM)
                appendLine("wallpaper mode -> Android System Wallpaper", TerminalLineKind.SUCCESS, "WP")
            }
            "pick", "photo", "image", "custom" -> {
                _events.tryEmit(LauncherEvent.RequestPickWallpaper)
                appendLine("opening Android Photo Picker for wallpaper...", TerminalLineKind.INFO, "WP")
            }
            else -> {
                appendLine("current wallpaper: ${uiLayoutConfig.value.wallpaperMode.label} (scrim ${(uiLayoutConfig.value.wallpaperScrimAlpha * 100).toInt()}%)", TerminalLineKind.ACCENT, "WP")
                appendLine("usage: wallpaper <solid|system|pick>", TerminalLineKind.INFO)
            }
        }
    }

    private fun handleHelp() {
        appendLine("--- TermHome CLI Reference ---", TerminalLineKind.ACCENT)
        appendLine("Apps & Aliases : apps [q], launch <app>, alias name=target, unalias <name>, pin <app>, folder create <name>, sort <mode>", TerminalLineKind.OUTPUT)
        appendLine("File Navigator : ls, ll, cd <dir|..|~>, pwd, cat <file>, open <file>, touch <f>, mkdir <d>, write <f> <txt>, rm <f>, find <q>, mount", TerminalLineKind.OUTPUT)
        appendLine("Web Search     : g <q>, ddg <q>, gh <q>, so <q>, mdn <q>, wiki <q>, yt <q>, web <url>", TerminalLineKind.OUTPUT)
        appendLine("AI & Themes    : ai <prompt>, ai --cloud, ai --local, theme [monokai|solarized|phosphor|dracula|nord|gruvbox|paper|custom], wallpaper [solid|system|pick]", TerminalLineKind.OUTPUT)
        appendLine("Dev Utilities  : devinfo, ip, port <host> <port>, curl <url>, calc <expr>, uuid, epoch, b64e/b64d <str>, sha256 <str>, sysinfo, settings [dev|wireless|overlay|battery_opt|home|self], clear", TerminalLineKind.OUTPUT)
    }

    private fun handleAppsList(filter: String) {
        val list = if (filter.isBlank()) {
            enrichedApps.value.take(15)
        } else {
            enrichedApps.value
                .mapNotNull { app -> FuzzySearchEngine.match(filter, app.label)?.let { app to it.score } }
                .sortedByDescending { it.second }
                .map { it.first }
                .take(15)
        }
        if (list.isEmpty()) {
            appendLine("no matching apps for '$filter'", TerminalLineKind.WARNING)
            return
        }
        list.forEach { app ->
            val aliasNote = if (app.aliases.isNotEmpty()) " [${app.aliases.joinToString(",")}]" else ""
            appendLine(
                text = "${app.label}$aliasNote  (${app.packageName})",
                kind = TerminalLineKind.OUTPUT,
                badge = "APP",
                action = TerminalRowAction.LaunchApp(app.packageName)
            )
        }
    }

    private fun handleLaunchCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: launch <app-name|package|alias>", TerminalLineKind.WARNING)
            return
        }
        val aliasHit = aliases.value.firstOrNull { it.alias.equals(arg, ignoreCase = true) }
        if (aliasHit != null && aliasHit.targetType == "APP") {
            launchApp(aliasHit.target)
            return
        }
        val bestApp = enrichedApps.value
            .mapNotNull { app ->
                val m = FuzzySearchEngine.match(arg, app.label) ?: FuzzySearchEngine.match(arg, app.packageName)
                m?.let { app to it.score }
            }
            .maxByOrNull { it.second }?.first
        if (bestApp != null) {
            launchApp(bestApp.packageName)
        } else {
            appendLine("no app found matching '$arg'", TerminalLineKind.ERROR)
        }
    }

    private fun handleAliasCommand(arg: String) {
        if (arg.isBlank()) {
            val list = aliases.value
            if (list.isEmpty()) {
                appendLine("no aliases defined. example: alias browser=chrome", TerminalLineKind.INFO)
                return
            }
            list.forEach { a ->
                val resolved = if (a.targetType == "APP") {
                    enrichedApps.value.firstOrNull { it.packageName == a.target }?.label ?: a.target
                } else a.target
                appendLine("${a.alias} -> $resolved [${a.targetType}]", TerminalLineKind.ACCENT, "ALIAS")
            }
            return
        }
        val sepIndex = arg.indexOf('=')
        if (sepIndex <= 0) {
            appendLine("usage: alias <mnemonic>=<app|url|command>  (e.g. alias code=github)", TerminalLineKind.WARNING)
            return
        }
        val key = arg.substring(0, sepIndex).trim().lowercase()
        val rawTarget = arg.substring(sepIndex + 1).trim().trim('"', '\'')
        if (rawTarget.startsWith("http://") || rawTarget.startsWith("https://")) {
            saveAlias(key, rawTarget, "URL")
            return
        }
        val exactPkg = enrichedApps.value.firstOrNull { it.packageName.equals(rawTarget, ignoreCase = true) }
        val fuzzyApp = exactPkg ?: enrichedApps.value
            .mapNotNull { app -> FuzzySearchEngine.match(rawTarget, app.label)?.let { app to it.score } }
            .maxByOrNull { it.second }
            ?.takeIf { it.second >= 120 }?.first
        if (fuzzyApp != null) {
            saveAlias(key, fuzzyApp.packageName, "APP")
        } else {
            saveAlias(key, rawTarget, "COMMAND")
        }
    }

    private fun handlePinCommand(arg: String, pin: Boolean) {
        if (arg.isBlank()) {
            appendLine("usage: ${if (pin) "pin" else "unpin"} <app>", TerminalLineKind.WARNING)
            return
        }
        val app = enrichedApps.value
            .mapNotNull { a -> FuzzySearchEngine.match(arg, a.label)?.let { a to it.score } }
            .maxByOrNull { it.second }?.first
        if (app == null) {
            appendLine("app not found: $arg", TerminalLineKind.ERROR)
            return
        }
        viewModelScope.launch {
            repository.setAppPinned(app.packageName, pin)
            appendLine("${if (pin) "pinned" else "unpinned"} ${app.label}", TerminalLineKind.SUCCESS, "PIN")
        }
    }

    private fun handleFolderCommand(arg: String) {
        if (arg.isBlank()) {
            folders.value.forEach { f ->
                val count = enrichedApps.value.count { f.id in it.folderIds }
                appendLine(
                    text = "${f.name}/  ($count apps)",
                    kind = TerminalLineKind.ACCENT,
                    badge = "DIR",
                    action = TerminalRowAction.OpenFolder(f.id)
                )
            }
            return
        }
        val tokens = arg.split(Regex("\\s+"), limit = 3)
        when (tokens[0].lowercase()) {
            "create", "new", "mk" -> {
                val name = tokens.getOrNull(1).orEmpty()
                if (name.isBlank()) appendLine("usage: folder create <name>", TerminalLineKind.WARNING)
                else {
                    createFolder(name, "#34D399")
                    appendLine("created folder '$name/'", TerminalLineKind.SUCCESS, "DIR")
                }
            }
            "add" -> {
                val folderName = tokens.getOrNull(1).orEmpty()
                val appQuery = tokens.getOrNull(2).orEmpty()
                val folder = folders.value.firstOrNull { it.name.equals(folderName, ignoreCase = true) }
                val app = enrichedApps.value
                    .mapNotNull { a -> FuzzySearchEngine.match(appQuery, a.label)?.let { a to it.score } }
                    .maxByOrNull { it.second }?.first
                if (folder == null || app == null) {
                    appendLine("usage: folder add <folder-name> <app-name>", TerminalLineKind.WARNING)
                } else {
                    setAppInFolder(folder.id, app.packageName, true)
                    appendLine("added ${app.label} -> ${folder.name}/", TerminalLineKind.SUCCESS, "DIR")
                }
            }
            else -> appendLine("usage: folder | folder create <name> | folder add <folder> <app>", TerminalLineKind.INFO)
        }
    }

    private fun handleSortCommand(arg: String) {
        val mode = AppSortMode.entries.firstOrNull {
            it.cliKey.equals(arg, ignoreCase = true) || it.name.equals(arg, ignoreCase = true)
        }
        if (mode == null) {
            appendLine("current sort: ${sortMode.value.label}. options: alpha, z-a, freq, recent, installed, pkg", TerminalLineKind.INFO)
        } else {
            setSortMode(mode)
            appendLine("app drawer sort -> ${mode.label}", TerminalLineKind.SUCCESS, "SORT")
        }
    }

    private fun handleLsCommand(detailed: Boolean) {
        val entries = _fsEntries.value
        if (entries.isEmpty()) {
            appendLine("(empty directory)", TerminalLineKind.INFO)
            return
        }
        val df = SimpleDateFormat("MMM dd HH:mm", Locale.US)
        entries.forEach { entry ->
            val label = if (entry.isDirectory) "${entry.name}/" else entry.name
            val text = if (detailed) {
                val perm = if (entry.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
                val sz = FuzzySearchEngine.formatSize(entry.sizeBytes).padStart(7)
                val dt = if (entry.lastModifiedMs > 0) df.format(Date(entry.lastModifiedMs)) else "------------"
                "$perm  $sz  $dt  $label"
            } else {
                if (entry.isDirectory) label else "$label  (${FuzzySearchEngine.formatSize(entry.sizeBytes)})"
            }
            appendLine(
                text = text,
                kind = if (entry.isDirectory) TerminalLineKind.ACCENT else TerminalLineKind.OUTPUT,
                badge = if (entry.isDirectory) "DIR" else "FILE",
                action = if (entry.isDirectory) TerminalRowAction.NavigateDir(entry) else TerminalRowAction.OpenFile(entry)
            )
        }
    }

    private fun handleCdCommand(arg: String) {
        when {
            arg.isBlank() || arg == "~" -> {
                switchToLocalWorkspace()
                appendLine("cwd -> ~/workspace", TerminalLineKind.INFO)
            }
            arg == ".." -> {
                if (navigateUp()) {
                    appendLine("cwd -> ${_currentFsLocation.value.displayPath()}", TerminalLineKind.INFO)
                } else {
                    appendLine("already at root (${_currentFsLocation.value.displayPath()})", TerminalLineKind.WARNING)
                }
            }
            else -> {
                val match = _fsEntries.value.firstOrNull {
                    it.isDirectory && it.name.equals(arg.trimEnd('/'), ignoreCase = true)
                } ?: _fsEntries.value.firstOrNull {
                    it.isDirectory && it.name.lowercase().startsWith(arg.trimEnd('/').lowercase())
                }
                if (match != null) {
                    navigateInto(match)
                    appendLine("cwd -> ${_currentFsLocation.value.displayPath()}", TerminalLineKind.INFO)
                } else {
                    // Check mounted dirs by name
                    val mounted = mountedDirs.value.firstOrNull {
                        it.displayName.equals(arg.removePrefix("/mnt/").trimEnd('/'), ignoreCase = true)
                    }
                    if (mounted != null) {
                        switchToMountedDir(mounted)
                        appendLine("cwd -> ${_currentFsLocation.value.displayPath()}", TerminalLineKind.INFO)
                    } else {
                        appendLine("cd: no such directory: $arg", TerminalLineKind.ERROR)
                    }
                }
            }
        }
    }

    private fun handleCatCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: cat <filename>", TerminalLineKind.WARNING)
            return
        }
        val entry = _fsEntries.value.firstOrNull { !it.isDirectory && it.name.equals(arg, ignoreCase = true) }
            ?: _fsEntries.value.firstOrNull { !it.isDirectory && it.name.lowercase().contains(arg.lowercase()) }
        if (entry == null) {
            appendLine("cat: file not found: $arg", TerminalLineKind.ERROR)
            return
        }
        viewModelScope.launch {
            fileSystemService.readFilePreview(entry)
                .onSuccess { preview ->
                    appendLine(preview.content.take(2400), TerminalLineKind.OUTPUT, entry.name)
                }
                .onFailure { err ->
                    appendLine("cat error: ${err.localizedMessage}", TerminalLineKind.ERROR)
                }
        }
    }

    private fun handleOpenCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: open <file|url>", TerminalLineKind.WARNING)
            return
        }
        if (arg.startsWith("http://") || arg.startsWith("https://") || ('.' in arg && !arg.contains(' ') && _fsEntries.value.none { it.name.equals(arg, ignoreCase = true) })) {
            openUrl(arg)
            return
        }
        val entry = _fsEntries.value.firstOrNull { it.name.equals(arg, ignoreCase = true) }
            ?: _fsEntries.value.firstOrNull { it.name.lowercase().contains(arg.lowercase()) }
        if (entry == null) {
            appendLine("open: not found: $arg", TerminalLineKind.ERROR)
        } else if (entry.isDirectory) {
            navigateInto(entry)
            _events.tryEmit(LauncherEvent.OpenAppDrawer(showFilesTab = true))
        } else {
            openEntryWithSystemHandler(entry)
        }
    }

    private fun handleWriteCommand(arg: String) {
        val parts = arg.split(Regex("\\s+"), limit = 2)
        if (parts.size < 2) {
            appendLine("usage: write <filename> <content>", TerminalLineKind.WARNING)
            return
        }
        createWorkspaceFile(parts[0], parts[1])
    }

    private fun handleRmCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: rm <filename>", TerminalLineKind.WARNING)
            return
        }
        val entry = _fsEntries.value.firstOrNull { it.name.equals(arg, ignoreCase = true) }
        if (entry == null) {
            appendLine("rm: not found in current dir: $arg", TerminalLineKind.ERROR)
        } else if (entry.localPath == null) {
            appendLine("rm: read-only SAF mount; only ~/workspace files can be deleted from CLI", TerminalLineKind.WARNING)
        } else {
            deleteWorkspaceEntry(entry)
        }
    }

    private fun handleFindCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: find <query>", TerminalLineKind.WARNING)
            return
        }
        viewModelScope.launch {
            val hits = fileSystemService.searchLocalFiles(arg)
            if (hits.isEmpty()) {
                appendLine("find: no matches in ~/workspace for '$arg'", TerminalLineKind.INFO)
            } else {
                hits.forEach { entry ->
                    appendLine(
                        text = "~/workspace/${entry.name}",
                        kind = if (entry.isDirectory) TerminalLineKind.ACCENT else TerminalLineKind.OUTPUT,
                        badge = if (entry.isDirectory) "DIR" else "FILE",
                        action = if (entry.isDirectory) TerminalRowAction.NavigateDir(entry) else TerminalRowAction.OpenFile(entry)
                    )
                }
            }
        }
    }

    private fun openSearch(baseUrl: String, query: String, label: String) {
        if (query.isBlank()) {
            appendLine("usage: search <query>", TerminalLineKind.WARNING)
            return
        }
        val encoded = URLEncoder.encode(query, "UTF-8")
        openUrl("$baseUrl$encoded")
        appendLine("search [$label] -> $query", TerminalLineKind.INFO, "WEB")
    }

    private fun handleAiCommand(arg: String) {
        when {
            arg.isBlank() -> {
                _events.tryEmit(LauncherEvent.SwitchPage(2))
            }
            arg.equals("--cloud", ignoreCase = true) -> {
                setAiBackendMode(AiBackendMode.CLOUD_GEMINI)
                appendLine("AI backend -> Cloud Gemini (Firebase AI Logic)", TerminalLineKind.SUCCESS, "AI")
            }
            arg.equals("--local", ignoreCase = true) -> {
                setAiBackendMode(AiBackendMode.LOCAL_API)
                appendLine("AI backend -> Local API (${aiConfig.value.localBaseUrl} | ${aiConfig.value.localModel})", TerminalLineKind.SUCCESS, "AI")
            }
            else -> sendAiPrompt(arg, mirrorToTerminal = true)
        }
    }

    private fun handleThemeCommand(arg: String) {
        if (arg.isBlank() || arg.equals("ui", ignoreCase = true)) {
            _events.tryEmit(LauncherEvent.OpenThemeSheet)
            return
        }
        val tokens = arg.split(Regex("\\s+"))
        val name = tokens[0].lowercase()
        if (name == "custom") {
            if (tokens.size >= 4 &&
                TerminalThemeEngine.isValidHex(tokens[1]) &&
                TerminalThemeEngine.isValidHex(tokens[2]) &&
                TerminalThemeEngine.isValidHex(tokens[3])
            ) {
                val bg = tokens[1]
                val txt = tokens[2]
                val acc = tokens[3]
                val sec = tokens.getOrNull(4)?.takeIf { TerminalThemeEngine.isValidHex(it) } ?: acc
                setCustomHexTheme(bg, bg, txt, acc, sec)
                appendLine("theme -> Custom Hex (bg=$bg text=$txt accent=$acc)", TerminalLineKind.SUCCESS, "THEME")
            } else {
                appendLine("usage: theme custom <#BG> <#TEXT> <#ACCENT> [#SECONDARY]", TerminalLineKind.WARNING)
            }
            return
        }
        val preset = TerminalThemePreset.entries.firstOrNull {
            it.cliName.equals(name, ignoreCase = true) ||
                it.displayName.replace(" ", "").equals(name.replace("-", "").replace("_", ""), ignoreCase = true)
        }
        if (preset != null) {
            setThemePreset(preset)
            appendLine("theme -> ${preset.displayName}", TerminalLineKind.SUCCESS, "THEME")
        } else {
            appendLine("themes: phosphor, monokai, solarized, dracula, nord, gruvbox, paper, custom", TerminalLineKind.INFO)
        }
    }

    private fun handleCalcCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: calc <expression>  (e.g. calc 0xFF * 2 + sqrt(144))", TerminalLineKind.WARNING)
            return
        }
        MathEvaluator.evaluate(arg)
            .onSuccess { value -> appendLine("= ${MathEvaluator.formatResult(value)}", TerminalLineKind.SUCCESS, "CALC") }
            .onFailure { err -> appendLine("calc error: ${err.localizedMessage}", TerminalLineKind.ERROR) }
    }

    private fun handleEpochCommand() {
        val nowMs = System.currentTimeMillis()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(nowMs))
        appendLine("unix=${nowMs / 1000L}  ms=$nowMs  utc=$iso", TerminalLineKind.ACCENT, "TIME")
    }

    private fun handleSmartFallback(raw: String) {
        // Direct URL detection
        if (raw.startsWith("http://") || raw.startsWith("https://") ||
            Regex("^[a-zA-Z0-9-]+\\.[a-zA-Z]{2,}(/.*)?$").matches(raw)
        ) {
            openUrl(raw)
            return
        }

        // High-confidence fuzzy match against apps/shortcuts
        val topApp = enrichedApps.value
            .mapNotNull { app -> FuzzySearchEngine.match(raw, app.label)?.let { app to it.score } }
            .maxByOrNull { it.second }
        if (topApp != null && topApp.second >= 220) {
            launchApp(topApp.first.packageName)
            return
        }

        val topShortcut = shortcuts.value
            .mapNotNull { sc -> FuzzySearchEngine.match(raw, sc.label)?.let { sc to it.score } }
            .maxByOrNull { it.second }
        if (topShortcut != null && topShortcut.second >= 220) {
            val sc = topShortcut.first
            when (sc.shortcutType) {
                "URL" -> openUrl(sc.target)
                "APP" -> launchApp(sc.target)
                else -> submitCommand(sc.target)
            }
            return
        }

        appendLine("command not found: $raw", TerminalLineKind.ERROR, "ERR")
        appendLine(
            text = "Tap to search web (${defaultSearchEngine.value}): $raw",
            kind = TerminalLineKind.INFO,
            badge = "WEB",
            action = TerminalRowAction.RunCommand("${defaultSearchEngine.value} $raw")
        )
    }

    // --- AI Stack (Lodestone / StoneSage / Hearth / Grove) & Garmin WatchBridge ---

    private fun notifyUnseenGroveApprovals(sc: AiStackConfig, snap: AiStackSnapshot) {
        snap.groveApprovals.forEach { item ->
            if (seenGroveApprovalIds.add(item.id)) {
                watchBridgeClient.mirrorGroveApprovalNotification(sc, item)
            }
        }
    }

    private fun startStackWatchPoller() {
        stackPollJob?.cancel()
        stackPollJob = viewModelScope.launch {
            delay(2500L)
            while (isActive) {
                val sc = aiConfig.value.stackConfig
                if (sc.isConfigured() && sc.watchPollEnabled) {
                    aiStackClient.probeStack(sc).onSuccess { snap ->
                        _stackSnapshot.value = snap
                        _stackStatusMessage.value = snap.summary
                        notifyUnseenGroveApprovals(sc, snap)
                        watchBridgeClient.syncWatchFace(sc, snap).onSuccess { msg ->
                            _watchSyncStatus.value = msg
                        }
                    }
                }
                delay(30_000L)
            }
        }
    }

    fun probeAiStack(syncWatch: Boolean = true) {
        val sc = aiConfig.value.stackConfig
        if (!sc.isConfigured()) {
            _stackStatusMessage.value = "Set your Tailscale IP / host first."
            return
        }
        _stackStatusMessage.value = "Probing ${sc.normalizedHostBase()}..."
        viewModelScope.launch {
            aiStackClient.probeStack(sc)
                .onSuccess { snap ->
                    _stackSnapshot.value = snap
                    _stackStatusMessage.value = "OK: ${snap.summary}"
                    notifyUnseenGroveApprovals(sc, snap)
                    if (syncWatch) {
                        watchBridgeClient.syncWatchFace(sc, snap)
                            .onSuccess { _watchSyncStatus.value = it }
                            .onFailure { _watchSyncStatus.value = it.localizedMessage }
                    }
                }
                .onFailure { err ->
                    _stackStatusMessage.value = "Probe failed: ${err.localizedMessage ?: "unreachable"}"
                }
        }
    }

    fun decideGroveApproval(item: GroveApprovalItem, optionLabel: String) {
        val sc = aiConfig.value.stackConfig
        viewModelScope.launch {
            aiStackClient.decideGroveApproval(sc, item, optionLabel)
                .onSuccess { msg ->
                    if (item.watchId.isNotBlank()) {
                        watchBridgeClient.resolve(sc, item.watchId)
                    }
                    _events.tryEmit(LauncherEvent.ShowToast(msg))
                    appendLine(msg, TerminalLineKind.SUCCESS, "GROVE")
                    probeAiStack(syncWatch = true)
                }
                .onFailure { err ->
                    val errMsg = err.localizedMessage ?: "Decision failed"
                    _events.tryEmit(LauncherEvent.ShowToast(errMsg))
                    appendLine("grove decision error: $errMsg", TerminalLineKind.ERROR, "GROVE")
                }
        }
    }

    fun runGroveResidentAction(residentId: String, residentName: String, actionOp: String) {
        val sc = aiConfig.value.stackConfig
        viewModelScope.launch {
            _events.tryEmit(LauncherEvent.ShowToast("Sending '$actionOp' to $residentName..."))
            aiStackClient.triggerGroveResidentAction(sc, residentId, actionOp)
                .onSuccess { msg ->
                    _events.tryEmit(LauncherEvent.ShowToast(msg))
                    appendLine(msg, TerminalLineKind.SUCCESS, "GROVE")
                    probeAiStack(syncWatch = true)
                }
                .onFailure { err ->
                    val errMsg = err.localizedMessage ?: "Action failed"
                    _events.tryEmit(LauncherEvent.ShowToast(errMsg))
                    appendLine("grove action error: $errMsg", TerminalLineKind.ERROR, "GROVE")
                }
        }
    }

    fun syncWatchFaceNow() {
        val sc = aiConfig.value.stackConfig
        viewModelScope.launch {
            if (sc.isConfigured()) {
                aiStackClient.probeStack(sc).onSuccess { _stackSnapshot.value = it }
            }
            watchBridgeClient.syncWatchFace(sc, _stackSnapshot.value)
                .onSuccess { msg ->
                    _watchSyncStatus.value = msg
                    _events.tryEmit(LauncherEvent.ShowToast(msg))
                }
                .onFailure { err ->
                    _watchSyncStatus.value = err.localizedMessage ?: "Watch sync failed"
                }
        }
    }

    fun sendWatchTestNotification() {
        val sc = aiConfig.value.stackConfig
        val snap = _stackSnapshot.value
        val summary = watchBridgeClient.formatCondensedWristLine(snap)
        viewModelScope.launch {
            watchBridgeClient.notify(sc, "Ping $summary", kind = "info", project = "termhome")
                .onSuccess { msg ->
                    _watchSyncStatus.value = msg
                    _events.tryEmit(LauncherEvent.ShowToast(msg))
                }
                .onFailure { err ->
                    _watchSyncStatus.value = err.localizedMessage ?: "Watch ping failed"
                }
        }
    }

    fun respondToApproval(messageId: String, approved: Boolean) {
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == messageId) msg.copy(needsApproval = false) else msg
        }
        val sc = aiConfig.value.stackConfig
        viewModelScope.launch {
            watchBridgeClient.resolve(sc, messageId)
        }
        updateAiConfig(aiConfig.value.copy(activeWorkspace = AiSuiteWorkspace.STACK))
        sendAiPrompt(if (approved) "yes" else "no", forcedWorkspace = AiSuiteWorkspace.STACK)
    }

    fun openStoneSageCockpit() {
        val sc = aiConfig.value.stackConfig
        val url = sc.stoneSageBaseUrl()
        if (url.isBlank()) {
            appendLine("AI Stack host not configured. Open Settings -> STACK and enter your Tailscale IP.", TerminalLineKind.WARNING, "STACK")
            return
        }
        appendLine("Opening StoneSage Cockpit -> $url", TerminalLineKind.ACCENT, "COCKPIT")
        openUrl(url)
    }

    private fun handleComputerCommand(arg: String) {
        if (arg.isBlank()) {
            appendLine("usage: computer <prompt>  (or: c <prompt>)", TerminalLineKind.WARNING, "HEARTH")
            return
        }
        val sc = aiConfig.value.stackConfig
        if (!sc.isConfigured()) {
            appendLine("AI Stack host not set. Configure your Tailscale IP in Settings -> STACK.", TerminalLineKind.WARNING, "STACK")
            return
        }
        appendLine("asking ${sc.stoneSageAgentId.ifBlank { "computer" }}...", TerminalLineKind.INFO, "HEARTH")
        viewModelScope.launch {
            try {
                val reply = aiStackClient.streamStackChat(
                    config = sc,
                    history = _chatMessages.value.filter { it.workspace == AiSuiteWorkspace.STACK },
                    userPrompt = arg,
                    forceTargetMode = StackTargetMode.STONESAGE_AGENT,
                    onChunk = {}
                )
                val isApproval = AiStackClient.detectApprovalPrompt(reply)
                appendLine(reply, if (isApproval) TerminalLineKind.WARNING else TerminalLineKind.SUCCESS, "COMPUTER")
                if (isApproval) {
                    appendLine("Tap to approve: c yes", TerminalLineKind.ACCENT, "APPROVE", TerminalRowAction.RunCommand("c yes"))
                    watchBridgeClient.ask(sc, reply.take(120), project = "computer")
                } else if (sc.watchMirrorNotifications || sc.watchBridgeUrl.isNotBlank()) {
                    watchBridgeClient.notify(sc, reply.take(110), kind = "done", project = "computer")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appendLine("computer error: ${e.localizedMessage ?: "unreachable"}", TerminalLineKind.ERROR, "HEARTH")
            }
        }
    }

    private fun handleStackCommand(arg: String) {
        val sc = aiConfig.value.stackConfig
        if (!sc.isConfigured()) {
            appendLine("AI Stack host not set. Open Settings -> STACK and enter your Tailscale IP.", TerminalLineKind.WARNING, "STACK")
            return
        }
        val sub = arg.trim().lowercase().ifBlank { "health" }
        viewModelScope.launch {
            when (sub) {
                "health", "status" -> {
                    appendLine("probing ${sc.normalizedHostBase()} (Lodestone :${sc.lodestonePort}, StoneSage :${sc.stoneSagePort})...", TerminalLineKind.INFO, "STACK")
                    aiStackClient.probeStack(sc)
                        .onSuccess { snap ->
                            _stackSnapshot.value = snap
                            _stackStatusMessage.value = snap.summary
                            appendLine(snap.summary, TerminalLineKind.SUCCESS, "STACK")
                            appendLine(watchBridgeClient.formatCondensedWristLine(snap), TerminalLineKind.ACCENT, "WATCH")
                            if (snap.discoveredLodestoneModels.isNotEmpty()) {
                                appendLine("Lodestone models: ${snap.discoveredLodestoneModels.joinToString(", ")}", TerminalLineKind.OUTPUT, "GW")
                            }
                            if (snap.discoveredStoneSageAgents.isNotEmpty()) {
                                appendLine("StoneSage agents: ${snap.discoveredStoneSageAgents.joinToString(", ")}", TerminalLineKind.OUTPUT, "AGENT")
                            }
                        }
                        .onFailure { appendLine("stack probe failed: ${it.localizedMessage}", TerminalLineKind.ERROR, "STACK") }
                }
                "models" -> {
                    aiStackClient.fetchRawEndpoint(sc, useLodestone = true, path = "/v1/models")
                        .onSuccess { appendLine(it.take(900), TerminalLineKind.OUTPUT, "MODELS") }
                        .onFailure { appendLine(it.localizedMessage ?: "models failed", TerminalLineKind.ERROR, "STACK") }
                }
                "boost" -> {
                    aiStackClient.fetchRawEndpoint(sc, useLodestone = false, path = "/api/boost/status")
                        .onSuccess { appendLine(it.take(900), TerminalLineKind.OUTPUT, "BOOST") }
                        .onFailure { appendLine(it.localizedMessage ?: "boost failed", TerminalLineKind.ERROR, "STACK") }
                }
                "lease" -> {
                    aiStackClient.fetchRawEndpoint(sc, useLodestone = false, path = "/api/engines/lease")
                        .onSuccess { appendLine(it.take(900), TerminalLineKind.OUTPUT, "LEASE") }
                        .onFailure { appendLine(it.localizedMessage ?: "lease failed", TerminalLineKind.ERROR, "STACK") }
                }
                "souls" -> {
                    aiStackClient.fetchRawEndpoint(sc, useLodestone = false, path = "/api/souls")
                        .onSuccess { appendLine(it.take(900), TerminalLineKind.OUTPUT, "SOULS") }
                        .onFailure { appendLine(it.localizedMessage ?: "souls failed", TerminalLineKind.ERROR, "STACK") }
                }
                else -> appendLine("usage: stack [health|models|boost|lease|souls]", TerminalLineKind.WARNING, "STACK")
            }
        }
    }

    private fun handleHomeCommand(arg: String) {
        val sc = aiConfig.value.stackConfig
        if (!sc.isConfigured()) {
            appendLine("AI Stack host not set. Configure Tailscale IP in Settings -> STACK.", TerminalLineKind.WARNING, "HOME")
            return
        }
        viewModelScope.launch {
            val ha = aiStackClient.fetchRawEndpoint(sc, useLodestone = false, path = "/api/ha-presence/status")
            val fr = aiStackClient.fetchRawEndpoint(sc, useLodestone = false, path = "/api/frigate/presence")
            ha.onSuccess { appendLine("HA: ${it.take(500)}", TerminalLineKind.ACCENT, "HOME") }
                .onFailure { appendLine("HA: ${it.localizedMessage}", TerminalLineKind.WARNING, "HOME") }
            fr.onSuccess { appendLine("Frigate: ${it.take(500)}", TerminalLineKind.OUTPUT, "CAM") }
                .onFailure { appendLine("Frigate: ${it.localizedMessage}", TerminalLineKind.WARNING, "CAM") }
        }
    }

    private fun handleGroveCommand(arg: String) {
        val sc = aiConfig.value.stackConfig
        if (!sc.isConfigured()) {
            appendLine("AI Stack host not set. Configure Tailscale IP in Settings -> STACK.", TerminalLineKind.WARNING, "GROVE")
            return
        }
        val sub = arg.trim().lowercase()
        if (sub.isEmpty() || sub == "souls" || sub == "agents" || sub == "open") {
            probeAiStack(syncWatch = false)
            _events.tryEmit(LauncherEvent.OpenGroveAgentsSheet)
            appendLine("Opening Grove Souls & Approvals inspector...", TerminalLineKind.ACCENT, "GROVE")
            return
        }
        if (sub == "asks" || sub == "approvals") {
            viewModelScope.launch {
                aiStackClient.probeStack(sc).onSuccess { snap ->
                    _stackSnapshot.value = snap
                    if (snap.groveApprovals.isEmpty()) {
                        appendLine("No pending Grove tool requests or Gen-3 lineage proposals.", TerminalLineKind.SUCCESS, "GROVE")
                    } else {
                        snap.groveApprovals.forEach { item ->
                            appendLine(
                                text = "[${item.kind.badge}] ${item.authorOrParents}: ${item.title} — ${item.summary.take(100)}",
                                kind = TerminalLineKind.WARNING,
                                badge = "ASK",
                                action = TerminalRowAction.RunCommand("grove souls")
                            )
                        }
                    }
                }.onFailure {
                    appendLine("grove asks error: ${it.localizedMessage}", TerminalLineKind.ERROR, "GROVE")
                }
            }
            return
        }
        val path = when (sub) {
            "status" -> "/api/garden/worker/status"
            "world" -> "/api/commons/world"
            else -> "/api/garden/board"
        }
        viewModelScope.launch {
            aiStackClient.fetchRawEndpoint(sc, useLodestone = false, path = path)
                .onSuccess { appendLine(it.take(900), TerminalLineKind.OUTPUT, "GROVE") }
                .onFailure { appendLine("grove error: ${it.localizedMessage}", TerminalLineKind.ERROR, "GROVE") }
        }
    }

    private fun handleWatchCommand(arg: String) {
        val sc = aiConfig.value.stackConfig
        val parts = arg.trim().split(Regex("\\s+"), limit = 2)
        val sub = parts.firstOrNull().orEmpty().lowercase()
        val rest = parts.getOrNull(1).orEmpty()
        viewModelScope.launch {
            when (sub) {
                "", "sync" -> {
                    if (sc.isConfigured()) {
                        aiStackClient.probeStack(sc).onSuccess { _stackSnapshot.value = it }
                    }
                    watchBridgeClient.syncWatchFace(sc, _stackSnapshot.value)
                        .onSuccess { appendLine(it, TerminalLineKind.SUCCESS, "WATCH") }
                        .onFailure { appendLine(it.localizedMessage ?: "sync failed", TerminalLineKind.ERROR, "WATCH") }
                }
                "test", "ping" -> {
                    val line = watchBridgeClient.formatCondensedWristLine(_stackSnapshot.value)
                    watchBridgeClient.notify(sc, "Ping $line", kind = "info", project = "termhome")
                        .onSuccess { appendLine(it, TerminalLineKind.SUCCESS, "WATCH") }
                        .onFailure { appendLine(it.localizedMessage ?: "ping failed", TerminalLineKind.ERROR, "WATCH") }
                }
                "ask" -> {
                    if (rest.isBlank()) {
                        appendLine("usage: watch ask <question>", TerminalLineKind.WARNING, "WATCH")
                    } else {
                        watchBridgeClient.ask(sc, rest, project = "termhome")
                            .onSuccess { appendLine(it, TerminalLineKind.SUCCESS, "WATCH") }
                            .onFailure { appendLine(it.localizedMessage ?: "ask failed", TerminalLineKind.ERROR, "WATCH") }
                    }
                }
                else -> appendLine("usage: watch [sync|test|ask <text>]", TerminalLineKind.WARNING, "WATCH")
            }
        }
    }

    private fun appendLine(
        text: String,
        kind: TerminalLineKind = TerminalLineKind.OUTPUT,
        badge: String? = null,
        action: TerminalRowAction? = null
    ) {
        val newLine = TerminalLine(
            id = UUID.randomUUID().toString(),
            text = text,
            kind = kind,
            badge = badge,
            action = action
        )
        _terminalLines.value = (_terminalLines.value + newLine).takeLast(180)
    }
}
