package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.AiBackendMode
import com.example.ai.AiConfig
import com.example.ai.AiStackConfig
import com.example.ai.AiSuiteWorkspace
import com.example.ai.AiThinkingDepth
import com.example.ai.AntigravityAutonomyPolicy
import com.example.ai.AntigravityMode
import com.example.ai.AntigravityTarget
import com.example.ai.AudioOverviewFormat
import com.example.ai.AudioOverviewLength
import com.example.ai.GeminiGem
import com.example.ai.GeminiModelTier
import com.example.ai.ImageAspectPreset
import com.example.ai.ImageGenModelTier
import com.example.ai.LlamaCppParams
import com.example.ai.LocalApiProtocol
import com.example.ai.NotebookCitationStyle
import com.example.ai.StackTargetMode
import com.example.ui.theme.TerminalThemeConfig
import com.example.ui.theme.TerminalThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.termHomeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "termhome_prefs"
)

enum class AppSortMode(val label: String, val cliKey: String) {
    ALPHA_ASC("A -> Z", "alpha"),
    ALPHA_DESC("Z -> A", "z-a"),
    MOST_USED("Most Used", "freq"),
    RECENTLY_USED("Recently Used", "recent"),
    RECENTLY_INSTALLED("Recently Installed", "installed"),
    PACKAGE_NAME("Package ID", "pkg")
}

enum class AppDensity(val label: String) {
    COMPACT("Compact"),
    STANDARD("Standard"),
    COMFORTABLE("Comfortable")
}

enum class FileSortMode(val label: String) {
    NAME("Name (A-Z)"),
    SIZE("Size (Largest)"),
    MODIFIED("Modified (Newest)")
}

enum class TerminalFontSize(val label: String, val sp: Float) {
    COMPACT("Compact", 11.5f),
    STANDARD("Standard", 13f),
    LARGE("Large", 15f)
}

enum class WallpaperMode(val label: String) {
    NONE("Solid Theme"),
    SYSTEM("System Wallpaper"),
    CUSTOM_IMAGE("Custom Photo")
}

data class UiLayoutConfig(
    val appGridColumns: Int = 4,
    val appDensity: AppDensity = AppDensity.STANDARD,
    val appDefaultGridView: Boolean = true,
    val showAppBadges: Boolean = true,
    val webOpenExternalByDefault: Boolean = false,
    val terminalFontSize: TerminalFontSize = TerminalFontSize.STANDARD,
    val showPinnedDock: Boolean = true,
    val showAccessoryKeys: Boolean = true,
    val fileSortMode: FileSortMode = FileSortMode.NAME,
    val showHiddenFiles: Boolean = false,
    val wallpaperMode: WallpaperMode = WallpaperMode.NONE,
    val wallpaperScrimAlpha: Float = 0.72f,
    val wallpaperImageVersion: Long = 0L,
    val showDevHud: Boolean = false,
    val webAutoHideAddressBar: Boolean = true,
    val webDesktopMode: Boolean = false,
    val webJavaScriptEnabled: Boolean = true,
    val webDomStorageEnabled: Boolean = true,
    val webBlockThirdPartyCookies: Boolean = true,
    val webForceDark: Boolean = true,
    val webTextZoom: Int = 100,
    val webSupportZoom: Boolean = true
)

class LauncherPreferences(private val context: Context) {

    private object Keys {
        val SORT_MODE = stringPreferencesKey("sort_mode")
        val SEARCH_ENGINE = stringPreferencesKey("default_search_engine")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val CUSTOM_BG_HEX = stringPreferencesKey("custom_bg_hex")
        val CUSTOM_SURFACE_HEX = stringPreferencesKey("custom_surface_hex")
        val CUSTOM_TEXT_HEX = stringPreferencesKey("custom_text_hex")
        val CUSTOM_ACCENT_HEX = stringPreferencesKey("custom_accent_hex")
        val CUSTOM_SECONDARY_HEX = stringPreferencesKey("custom_secondary_hex")

        // AI Suite Preferences
        val AI_BACKEND_MODE = stringPreferencesKey("ai_backend_mode")
        val AI_SUITE_WORKSPACE = stringPreferencesKey("ai_suite_workspace")
        val AI_GEMINI_MODEL = stringPreferencesKey("ai_gemini_model")
        val AI_THINKING_DEPTH = stringPreferencesKey("ai_thinking_depth")
        val AI_ACTIVE_GEM = stringPreferencesKey("ai_active_gem")
        val AI_CUSTOM_GEM_INSTRUCTIONS = stringPreferencesKey("ai_custom_gem_instructions")
        val AI_TEMPERATURE = floatPreferencesKey("ai_temperature")
        val AI_CANVAS_MODE = booleanPreferencesKey("ai_canvas_mode")
        val AI_IMAGE_MODEL = stringPreferencesKey("ai_image_model")
        val AI_IMAGE_ASPECT = stringPreferencesKey("ai_image_aspect")
        val AI_AUTO_SPEAK = booleanPreferencesKey("ai_auto_speak")
        val AI_TTS_RATE = floatPreferencesKey("ai_tts_rate")

        val AI_NB_STRICT_GROUNDING = booleanPreferencesKey("ai_nb_strict_grounding")
        val AI_NB_CITATION_STYLE = stringPreferencesKey("ai_nb_citation_style")
        val AI_NB_AUDIO_FORMAT = stringPreferencesKey("ai_nb_audio_format")
        val AI_NB_AUDIO_LENGTH = stringPreferencesKey("ai_nb_audio_length")

        val AI_AG_MODE = stringPreferencesKey("ai_ag_mode")
        val AI_AG_AUTONOMY = stringPreferencesKey("ai_ag_autonomy")
        val AI_AG_AUTO_CONTEXT = booleanPreferencesKey("ai_ag_auto_context")
        val AI_AG_ARTIFACTS = booleanPreferencesKey("ai_ag_artifacts")
        val AI_AG_CUSTOM_RULES = stringPreferencesKey("ai_ag_custom_rules")
        val AI_AG_TARGET = stringPreferencesKey("ai_ag_target")

        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val GITHUB_BRANCH = stringPreferencesKey("github_branch")
        val GITHUB_COMMIT_PREFIX = stringPreferencesKey("github_commit_prefix")

        val WEBDAV_BASE_URL = stringPreferencesKey("webdav_base_url")
        val WEBDAV_USERNAME = stringPreferencesKey("webdav_username")
        val WEBDAV_PASSWORD = stringPreferencesKey("webdav_password")

        val AI_AG_SAF_TREE_URI = stringPreferencesKey("ai_ag_saf_tree_uri")
        val AI_AG_SAF_DISPLAY_NAME = stringPreferencesKey("ai_ag_saf_display_name")

        val AI_SHARED_RAG_ENABLED = booleanPreferencesKey("ai_shared_rag_enabled")
        val AI_SHARED_RAG_TOP_K = intPreferencesKey("ai_shared_rag_top_k")

        val LOCAL_API_URL = stringPreferencesKey("local_api_url")
        val LOCAL_API_MODEL = stringPreferencesKey("local_api_model")
        val LOCAL_API_PROTOCOL = stringPreferencesKey("local_api_protocol")
        val LOCAL_API_KEY = stringPreferencesKey("local_api_key")
        val LLAMA_CPP_MAX_TOKENS = intPreferencesKey("llama_cpp_max_tokens")
        val LLAMA_CPP_TOP_P = floatPreferencesKey("llama_cpp_top_p")
        val LLAMA_CPP_REPEAT_PENALTY = floatPreferencesKey("llama_cpp_repeat_penalty")
        val LLAMA_CPP_GGUF_HINT = stringPreferencesKey("llama_cpp_gguf_hint")
        val LLAMA_CPP_FLAGS_JSON = stringPreferencesKey("llama_cpp_flags_json")
        val HUGGINGFACE_TOKEN = stringPreferencesKey("huggingface_token")

        // Self-hosted AI Stack (Lodestone / StoneSage / Hearth / Grove) & Garmin WatchBridge
        val STACK_HOST = stringPreferencesKey("stack_host")
        val STACK_LODESTONE_PORT = intPreferencesKey("stack_lodestone_port")
        val STACK_LODESTONE_KEY = stringPreferencesKey("stack_lodestone_key")
        val STACK_LODESTONE_ROLE = stringPreferencesKey("stack_lodestone_role")
        val STACK_STONESAGE_PORT = intPreferencesKey("stack_stonesage_port")
        val STACK_STONESAGE_KEY = stringPreferencesKey("stack_stonesage_key")
        val STACK_STONESAGE_AGENT = stringPreferencesKey("stack_stonesage_agent")
        val STACK_TARGET_MODE = stringPreferencesKey("stack_target_mode")
        val STACK_SESSION_ID = stringPreferencesKey("stack_session_id")
        val STACK_INJECT_RAG = booleanPreferencesKey("stack_inject_rag")
        val WATCH_BRIDGE_URL = stringPreferencesKey("watch_bridge_url")
        val WATCH_BRIDGE_TOKEN = stringPreferencesKey("watch_bridge_token")
        val WATCH_MIRROR_NOTIFS = booleanPreferencesKey("watch_mirror_notifs")
        val WATCH_POLL_ENABLED = booleanPreferencesKey("watch_poll_enabled")

        // Contextual layout & view preferences
        val APP_GRID_COLUMNS = intPreferencesKey("app_grid_columns")
        val APP_DENSITY = stringPreferencesKey("app_density")
        val APP_DEFAULT_GRID_VIEW = booleanPreferencesKey("app_default_grid_view")
        val SHOW_APP_BADGES = booleanPreferencesKey("show_app_badges")
        val WEB_OPEN_EXTERNAL = booleanPreferencesKey("web_open_external")
        val TERMINAL_FONT_SIZE = stringPreferencesKey("terminal_font_size")
        val SHOW_PINNED_DOCK = booleanPreferencesKey("show_pinned_dock")
        val SHOW_ACCESSORY_KEYS = booleanPreferencesKey("show_accessory_keys")
        val FILE_SORT_MODE = stringPreferencesKey("file_sort_mode")
        val SHOW_HIDDEN_FILES = booleanPreferencesKey("show_hidden_files")
        val WALLPAPER_MODE = stringPreferencesKey("wallpaper_mode")
        val WALLPAPER_SCRIM_ALPHA = floatPreferencesKey("wallpaper_scrim_alpha")
        val WALLPAPER_IMAGE_VERSION = longPreferencesKey("wallpaper_image_version")
        val SHOW_DEV_HUD = booleanPreferencesKey("show_dev_hud")
        val WEB_AUTO_HIDE_BAR = booleanPreferencesKey("web_auto_hide_bar")
        val WEB_DESKTOP_MODE = booleanPreferencesKey("web_desktop_mode")
        val WEB_JS_ENABLED = booleanPreferencesKey("web_js_enabled")
        val WEB_DOM_STORAGE = booleanPreferencesKey("web_dom_storage")
        val WEB_BLOCK_3P_COOKIES = booleanPreferencesKey("web_block_3p_cookies")
        val WEB_FORCE_DARK = booleanPreferencesKey("web_force_dark")
        val WEB_TEXT_ZOOM = intPreferencesKey("web_text_zoom")
        val WEB_SUPPORT_ZOOM = booleanPreferencesKey("web_support_zoom")
    }

    val sortModeFlow: Flow<AppSortMode> = context.termHomeDataStore.data.map { prefs ->
        val raw = prefs[Keys.SORT_MODE]
        AppSortMode.entries.firstOrNull { it.name == raw } ?: AppSortMode.ALPHA_ASC
    }

    val defaultSearchEngineFlow: Flow<String> = context.termHomeDataStore.data.map { prefs ->
        prefs[Keys.SEARCH_ENGINE] ?: "ddg"
    }

    val uiLayoutConfigFlow: Flow<UiLayoutConfig> = context.termHomeDataStore.data.map { prefs ->
        UiLayoutConfig(
            appGridColumns = (prefs[Keys.APP_GRID_COLUMNS] ?: 4).coerceIn(3, 6),
            appDensity = AppDensity.entries.firstOrNull { it.name == prefs[Keys.APP_DENSITY] }
                ?: AppDensity.STANDARD,
            appDefaultGridView = prefs[Keys.APP_DEFAULT_GRID_VIEW] ?: true,
            showAppBadges = prefs[Keys.SHOW_APP_BADGES] ?: true,
            webOpenExternalByDefault = prefs[Keys.WEB_OPEN_EXTERNAL] ?: false,
            terminalFontSize = TerminalFontSize.entries.firstOrNull { it.name == prefs[Keys.TERMINAL_FONT_SIZE] }
                ?: TerminalFontSize.STANDARD,
            showPinnedDock = prefs[Keys.SHOW_PINNED_DOCK] ?: true,
            showAccessoryKeys = prefs[Keys.SHOW_ACCESSORY_KEYS] ?: true,
            fileSortMode = FileSortMode.entries.firstOrNull { it.name == prefs[Keys.FILE_SORT_MODE] }
                ?: FileSortMode.NAME,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN_FILES] ?: false,
            wallpaperMode = WallpaperMode.entries.firstOrNull { it.name == prefs[Keys.WALLPAPER_MODE] }
                ?: WallpaperMode.NONE,
            wallpaperScrimAlpha = (prefs[Keys.WALLPAPER_SCRIM_ALPHA] ?: 0.72f).coerceIn(0.25f, 0.96f),
            wallpaperImageVersion = prefs[Keys.WALLPAPER_IMAGE_VERSION] ?: 0L,
            showDevHud = prefs[Keys.SHOW_DEV_HUD] ?: false,
            webAutoHideAddressBar = prefs[Keys.WEB_AUTO_HIDE_BAR] ?: true,
            webDesktopMode = prefs[Keys.WEB_DESKTOP_MODE] ?: false,
            webJavaScriptEnabled = prefs[Keys.WEB_JS_ENABLED] ?: true,
            webDomStorageEnabled = prefs[Keys.WEB_DOM_STORAGE] ?: true,
            webBlockThirdPartyCookies = prefs[Keys.WEB_BLOCK_3P_COOKIES] ?: true,
            webForceDark = prefs[Keys.WEB_FORCE_DARK] ?: true,
            webTextZoom = (prefs[Keys.WEB_TEXT_ZOOM] ?: 100).coerceIn(70, 160),
            webSupportZoom = prefs[Keys.WEB_SUPPORT_ZOOM] ?: true
        )
    }

    val themeConfigFlow: Flow<TerminalThemeConfig> = context.termHomeDataStore.data.map { prefs ->
        val presetName = prefs[Keys.THEME_PRESET]
        val preset = TerminalThemePreset.entries.firstOrNull { it.name == presetName }
            ?: TerminalThemePreset.PHOSPHOR
        TerminalThemeConfig(
            preset = preset,
            customBackgroundHex = prefs[Keys.CUSTOM_BG_HEX] ?: "#0D1117",
            customSurfaceHex = prefs[Keys.CUSTOM_SURFACE_HEX] ?: "#161B22",
            customTextHex = prefs[Keys.CUSTOM_TEXT_HEX] ?: "#E6EDF3",
            customAccentHex = prefs[Keys.CUSTOM_ACCENT_HEX] ?: "#34D399",
            customSecondaryHex = prefs[Keys.CUSTOM_SECONDARY_HEX] ?: "#38BDF8"
        )
    }

    val aiConfigFlow: Flow<AiConfig> = context.termHomeDataStore.data.map { prefs ->
        AiConfig(
            mode = AiBackendMode.entries.firstOrNull { it.name == prefs[Keys.AI_BACKEND_MODE] }
                ?: AiBackendMode.CLOUD_GEMINI,
            activeWorkspace = AiSuiteWorkspace.entries.firstOrNull { it.name == prefs[Keys.AI_SUITE_WORKSPACE] }
                ?: AiSuiteWorkspace.GEMINI,
            geminiModel = GeminiModelTier.entries.firstOrNull { it.name == prefs[Keys.AI_GEMINI_MODEL] }
                ?: GeminiModelTier.HYDROGEN,
            thinkingDepth = AiThinkingDepth.entries.firstOrNull { it.name == prefs[Keys.AI_THINKING_DEPTH] }
                ?: AiThinkingDepth.LOW,
            activeGem = GeminiGem.entries.firstOrNull { it.name == prefs[Keys.AI_ACTIVE_GEM] }
                ?: GeminiGem.ENGINEER,
            customGemInstructions = prefs[Keys.AI_CUSTOM_GEM_INSTRUCTIONS] ?: "",
            temperature = (prefs[Keys.AI_TEMPERATURE] ?: 0.7f).coerceIn(0f, 1.5f),
            canvasMode = prefs[Keys.AI_CANVAS_MODE] ?: false,
            imageGenModel = ImageGenModelTier.entries.firstOrNull { it.name == prefs[Keys.AI_IMAGE_MODEL] }
                ?: ImageGenModelTier.NANO_BANANA_21,
            imageAspectPreset = ImageAspectPreset.entries.firstOrNull { it.name == prefs[Keys.AI_IMAGE_ASPECT] }
                ?: ImageAspectPreset.SQUARE_1_1,
            autoSpeakReplies = prefs[Keys.AI_AUTO_SPEAK] ?: false,
            ttsSpeechRate = (prefs[Keys.AI_TTS_RATE] ?: 1.05f).coerceIn(0.7f, 1.6f),

            notebookStrictGrounding = prefs[Keys.AI_NB_STRICT_GROUNDING] ?: true,
            notebookCitationStyle = NotebookCitationStyle.entries.firstOrNull { it.name == prefs[Keys.AI_NB_CITATION_STYLE] }
                ?: NotebookCitationStyle.INLINE,
            audioOverviewFormat = AudioOverviewFormat.entries.firstOrNull { it.name == prefs[Keys.AI_NB_AUDIO_FORMAT] }
                ?: AudioOverviewFormat.DEEP_DIVE,
            audioOverviewLength = AudioOverviewLength.entries.firstOrNull { it.name == prefs[Keys.AI_NB_AUDIO_LENGTH] }
                ?: AudioOverviewLength.STANDARD,

            antigravityMode = AntigravityMode.entries.firstOrNull { it.name == prefs[Keys.AI_AG_MODE] }
                ?: AntigravityMode.PLANNING,
            antigravityAutonomy = AntigravityAutonomyPolicy.entries.firstOrNull { it.name == prefs[Keys.AI_AG_AUTONOMY] }
                ?: AntigravityAutonomyPolicy.REVIEW_FIRST,
            antigravityAutoWorkspaceContext = prefs[Keys.AI_AG_AUTO_CONTEXT] ?: true,
            antigravityGenerateArtifacts = prefs[Keys.AI_AG_ARTIFACTS] ?: true,
            antigravityCustomRules = prefs[Keys.AI_AG_CUSTOM_RULES] ?: "",
            antigravityTarget = AntigravityTarget.entries.firstOrNull { it.name == prefs[Keys.AI_AG_TARGET] }
                ?: AntigravityTarget.LOCAL_WORKSPACE,
            githubToken = prefs[Keys.GITHUB_TOKEN] ?: "",
            githubRepo = prefs[Keys.GITHUB_REPO] ?: "",
            githubBranch = prefs[Keys.GITHUB_BRANCH] ?: "main",
            githubCommitPrefix = prefs[Keys.GITHUB_COMMIT_PREFIX] ?: "antigravity:",
            webDavBaseUrl = prefs[Keys.WEBDAV_BASE_URL] ?: "",
            webDavUsername = prefs[Keys.WEBDAV_USERNAME] ?: "",
            webDavPassword = prefs[Keys.WEBDAV_PASSWORD] ?: "",
            antigravitySafTreeUri = prefs[Keys.AI_AG_SAF_TREE_URI] ?: "",
            antigravitySafDisplayName = prefs[Keys.AI_AG_SAF_DISPLAY_NAME] ?: "",

            sharedRagEnabled = prefs[Keys.AI_SHARED_RAG_ENABLED] ?: true,
            sharedRagTopK = (prefs[Keys.AI_SHARED_RAG_TOP_K] ?: 5).coerceIn(2, 10),

            localBaseUrl = prefs[Keys.LOCAL_API_URL] ?: "http://127.0.0.1:8080",
            localModel = prefs[Keys.LOCAL_API_MODEL] ?: "local-gguf",
            localProtocol = LocalApiProtocol.entries.firstOrNull { it.name == prefs[Keys.LOCAL_API_PROTOCOL] }
                ?: LocalApiProtocol.LLAMA_CPP_SERVER,
            localApiKey = prefs[Keys.LOCAL_API_KEY] ?: "",
            llamaCppMaxTokens = (prefs[Keys.LLAMA_CPP_MAX_TOKENS] ?: 1024).coerceIn(64, 16384),
            llamaCppTopP = (prefs[Keys.LLAMA_CPP_TOP_P] ?: 0.9f).coerceIn(0.05f, 1.0f),
            llamaCppRepeatPenalty = (prefs[Keys.LLAMA_CPP_REPEAT_PENALTY] ?: 1.1f).coerceIn(1.0f, 1.5f),
            llamaCppGgufHint = prefs[Keys.LLAMA_CPP_GGUF_HINT] ?: "",
            llamaCppParams = LlamaCppParams.fromJsonString(
                raw = prefs[Keys.LLAMA_CPP_FLAGS_JSON],
                fallbackMaxTokens = (prefs[Keys.LLAMA_CPP_MAX_TOKENS] ?: 1024).coerceIn(64, 16384),
                fallbackTopP = (prefs[Keys.LLAMA_CPP_TOP_P] ?: 0.9f).coerceIn(0.05f, 1.0f),
                fallbackRepeatPenalty = (prefs[Keys.LLAMA_CPP_REPEAT_PENALTY] ?: 1.1f).coerceIn(1.0f, 1.5f)
            ),
            huggingFaceToken = prefs[Keys.HUGGINGFACE_TOKEN] ?: "",
            stackConfig = AiStackConfig(
                host = prefs[Keys.STACK_HOST] ?: "",
                lodestonePort = (prefs[Keys.STACK_LODESTONE_PORT] ?: 8000).coerceIn(1, 65535),
                lodestoneApiKey = prefs[Keys.STACK_LODESTONE_KEY] ?: "",
                lodestoneRole = prefs[Keys.STACK_LODESTONE_ROLE] ?: "coordinator",
                stoneSagePort = (prefs[Keys.STACK_STONESAGE_PORT] ?: 8888).coerceIn(1, 65535),
                stoneSageApiKey = prefs[Keys.STACK_STONESAGE_KEY] ?: "",
                stoneSageAgentId = prefs[Keys.STACK_STONESAGE_AGENT] ?: "courage-computer",
                targetMode = StackTargetMode.entries.firstOrNull { it.name == prefs[Keys.STACK_TARGET_MODE] }
                    ?: StackTargetMode.STONESAGE_AGENT,
                sessionId = prefs[Keys.STACK_SESSION_ID] ?: "",
                injectRagIntoUserPrompt = prefs[Keys.STACK_INJECT_RAG] ?: true,
                watchBridgeUrl = prefs[Keys.WATCH_BRIDGE_URL] ?: "",
                watchBridgeToken = prefs[Keys.WATCH_BRIDGE_TOKEN] ?: "",
                watchMirrorNotifications = prefs[Keys.WATCH_MIRROR_NOTIFS] ?: true,
                watchPollEnabled = prefs[Keys.WATCH_POLL_ENABLED] ?: true
            )
        )
    }

    suspend fun setSortMode(mode: AppSortMode) {
        context.termHomeDataStore.edit { it[Keys.SORT_MODE] = mode.name }
    }

    suspend fun setDefaultSearchEngine(engine: String) {
        context.termHomeDataStore.edit { it[Keys.SEARCH_ENGINE] = engine }
    }

    suspend fun setAppGridColumns(columns: Int) {
        context.termHomeDataStore.edit { it[Keys.APP_GRID_COLUMNS] = columns.coerceIn(3, 6) }
    }

    suspend fun setAppDensity(density: AppDensity) {
        context.termHomeDataStore.edit { it[Keys.APP_DENSITY] = density.name }
    }

    suspend fun setAppDefaultGridView(grid: Boolean) {
        context.termHomeDataStore.edit { it[Keys.APP_DEFAULT_GRID_VIEW] = grid }
    }

    suspend fun setShowAppBadges(show: Boolean) {
        context.termHomeDataStore.edit { it[Keys.SHOW_APP_BADGES] = show }
    }

    suspend fun setWebOpenExternalByDefault(external: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_OPEN_EXTERNAL] = external }
    }

    suspend fun setTerminalFontSize(size: TerminalFontSize) {
        context.termHomeDataStore.edit { it[Keys.TERMINAL_FONT_SIZE] = size.name }
    }

    suspend fun setShowPinnedDock(show: Boolean) {
        context.termHomeDataStore.edit { it[Keys.SHOW_PINNED_DOCK] = show }
    }

    suspend fun setShowAccessoryKeys(show: Boolean) {
        context.termHomeDataStore.edit { it[Keys.SHOW_ACCESSORY_KEYS] = show }
    }

    suspend fun setFileSortMode(mode: FileSortMode) {
        context.termHomeDataStore.edit { it[Keys.FILE_SORT_MODE] = mode.name }
    }

    suspend fun setShowHiddenFiles(show: Boolean) {
        context.termHomeDataStore.edit { it[Keys.SHOW_HIDDEN_FILES] = show }
    }

    suspend fun setWallpaperMode(mode: WallpaperMode) {
        context.termHomeDataStore.edit { it[Keys.WALLPAPER_MODE] = mode.name }
    }

    suspend fun setWallpaperScrimAlpha(alpha: Float) {
        context.termHomeDataStore.edit { it[Keys.WALLPAPER_SCRIM_ALPHA] = alpha.coerceIn(0.25f, 0.96f) }
    }

    suspend fun bumpWallpaperImageVersion() {
        context.termHomeDataStore.edit { it[Keys.WALLPAPER_IMAGE_VERSION] = System.currentTimeMillis() }
    }

    suspend fun setShowDevHud(show: Boolean) {
        context.termHomeDataStore.edit { it[Keys.SHOW_DEV_HUD] = show }
    }

    suspend fun setWebAutoHideAddressBar(autoHide: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_AUTO_HIDE_BAR] = autoHide }
    }

    suspend fun setWebDesktopMode(desktop: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_DESKTOP_MODE] = desktop }
    }

    suspend fun setWebJavaScriptEnabled(enabled: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_JS_ENABLED] = enabled }
    }

    suspend fun setWebDomStorageEnabled(enabled: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_DOM_STORAGE] = enabled }
    }

    suspend fun setWebBlockThirdPartyCookies(block: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_BLOCK_3P_COOKIES] = block }
    }

    suspend fun setWebForceDark(forceDark: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_FORCE_DARK] = forceDark }
    }

    suspend fun setWebTextZoom(zoomPercent: Int) {
        context.termHomeDataStore.edit { it[Keys.WEB_TEXT_ZOOM] = zoomPercent.coerceIn(70, 160) }
    }

    suspend fun setWebSupportZoom(enabled: Boolean) {
        context.termHomeDataStore.edit { it[Keys.WEB_SUPPORT_ZOOM] = enabled }
    }

    suspend fun setThemePreset(preset: TerminalThemePreset) {
        context.termHomeDataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    suspend fun setCustomHexColors(
        backgroundHex: String,
        surfaceHex: String,
        textHex: String,
        accentHex: String,
        secondaryHex: String
    ) {
        context.termHomeDataStore.edit { prefs ->
            prefs[Keys.THEME_PRESET] = TerminalThemePreset.CUSTOM.name
            prefs[Keys.CUSTOM_BG_HEX] = backgroundHex
            prefs[Keys.CUSTOM_SURFACE_HEX] = surfaceHex
            prefs[Keys.CUSTOM_TEXT_HEX] = textHex
            prefs[Keys.CUSTOM_ACCENT_HEX] = accentHex
            prefs[Keys.CUSTOM_SECONDARY_HEX] = secondaryHex
        }
    }

    suspend fun setAiBackendMode(mode: AiBackendMode) {
        context.termHomeDataStore.edit { it[Keys.AI_BACKEND_MODE] = mode.name }
    }

    suspend fun saveAiConfig(config: AiConfig) {
        context.termHomeDataStore.edit { prefs ->
            prefs[Keys.AI_BACKEND_MODE] = config.mode.name
            prefs[Keys.AI_SUITE_WORKSPACE] = config.activeWorkspace.name
            prefs[Keys.AI_GEMINI_MODEL] = config.geminiModel.name
            prefs[Keys.AI_THINKING_DEPTH] = config.thinkingDepth.name
            prefs[Keys.AI_ACTIVE_GEM] = config.activeGem.name
            prefs[Keys.AI_CUSTOM_GEM_INSTRUCTIONS] = config.customGemInstructions
            prefs[Keys.AI_TEMPERATURE] = config.temperature.coerceIn(0f, 1.5f)
            prefs[Keys.AI_CANVAS_MODE] = config.canvasMode
            prefs[Keys.AI_IMAGE_MODEL] = config.imageGenModel.name
            prefs[Keys.AI_IMAGE_ASPECT] = config.imageAspectPreset.name
            prefs[Keys.AI_AUTO_SPEAK] = config.autoSpeakReplies
            prefs[Keys.AI_TTS_RATE] = config.ttsSpeechRate.coerceIn(0.7f, 1.6f)

            prefs[Keys.AI_NB_STRICT_GROUNDING] = config.notebookStrictGrounding
            prefs[Keys.AI_NB_CITATION_STYLE] = config.notebookCitationStyle.name
            prefs[Keys.AI_NB_AUDIO_FORMAT] = config.audioOverviewFormat.name
            prefs[Keys.AI_NB_AUDIO_LENGTH] = config.audioOverviewLength.name

            prefs[Keys.AI_AG_MODE] = config.antigravityMode.name
            prefs[Keys.AI_AG_AUTONOMY] = config.antigravityAutonomy.name
            prefs[Keys.AI_AG_AUTO_CONTEXT] = config.antigravityAutoWorkspaceContext
            prefs[Keys.AI_AG_ARTIFACTS] = config.antigravityGenerateArtifacts
            prefs[Keys.AI_AG_CUSTOM_RULES] = config.antigravityCustomRules
            prefs[Keys.AI_AG_TARGET] = config.antigravityTarget.name
            prefs[Keys.GITHUB_TOKEN] = config.githubToken.trim()
            prefs[Keys.GITHUB_REPO] = config.githubRepo.trim()
            prefs[Keys.GITHUB_BRANCH] = config.githubBranch.trim().ifBlank { "main" }
            prefs[Keys.GITHUB_COMMIT_PREFIX] = config.githubCommitPrefix.trim().ifBlank { "antigravity:" }
            prefs[Keys.WEBDAV_BASE_URL] = config.webDavBaseUrl.trim()
            prefs[Keys.WEBDAV_USERNAME] = config.webDavUsername.trim()
            prefs[Keys.WEBDAV_PASSWORD] = config.webDavPassword
            prefs[Keys.AI_AG_SAF_TREE_URI] = config.antigravitySafTreeUri.trim()
            prefs[Keys.AI_AG_SAF_DISPLAY_NAME] = config.antigravitySafDisplayName.trim()

            prefs[Keys.AI_SHARED_RAG_ENABLED] = config.sharedRagEnabled
            prefs[Keys.AI_SHARED_RAG_TOP_K] = config.sharedRagTopK.coerceIn(2, 10)

            prefs[Keys.LOCAL_API_URL] = config.localBaseUrl.trim()
            prefs[Keys.LOCAL_API_MODEL] = config.localModel.trim()
            prefs[Keys.LOCAL_API_PROTOCOL] = config.localProtocol.name
            prefs[Keys.LOCAL_API_KEY] = config.localApiKey.trim()
            prefs[Keys.LLAMA_CPP_MAX_TOKENS] = config.llamaCppParams.maxTokens.coerceIn(64, 16384)
            prefs[Keys.LLAMA_CPP_TOP_P] = config.llamaCppParams.topP.coerceIn(0.05f, 1.0f)
            prefs[Keys.LLAMA_CPP_REPEAT_PENALTY] = config.llamaCppParams.repeatPenalty.coerceIn(1.0f, 1.5f)
            prefs[Keys.LLAMA_CPP_GGUF_HINT] = config.llamaCppGgufHint.trim()
            prefs[Keys.LLAMA_CPP_FLAGS_JSON] = config.llamaCppParams.toJsonString()
            prefs[Keys.HUGGINGFACE_TOKEN] = config.huggingFaceToken.trim()

            val sc = config.stackConfig
            prefs[Keys.STACK_HOST] = sc.host.trim()
            prefs[Keys.STACK_LODESTONE_PORT] = sc.lodestonePort.coerceIn(1, 65535)
            prefs[Keys.STACK_LODESTONE_KEY] = sc.lodestoneApiKey.trim()
            prefs[Keys.STACK_LODESTONE_ROLE] = sc.lodestoneRole.trim().ifBlank { "coordinator" }
            prefs[Keys.STACK_STONESAGE_PORT] = sc.stoneSagePort.coerceIn(1, 65535)
            prefs[Keys.STACK_STONESAGE_KEY] = sc.stoneSageApiKey.trim()
            prefs[Keys.STACK_STONESAGE_AGENT] = sc.stoneSageAgentId.trim().ifBlank { "courage-computer" }
            prefs[Keys.STACK_TARGET_MODE] = sc.targetMode.name
            if (sc.sessionId.isNotBlank()) {
                prefs[Keys.STACK_SESSION_ID] = sc.sessionId.trim()
            } else if (prefs[Keys.STACK_SESSION_ID].isNullOrBlank()) {
                prefs[Keys.STACK_SESSION_ID] = "termhome-" + java.util.UUID.randomUUID().toString().take(8)
            }
            prefs[Keys.STACK_INJECT_RAG] = sc.injectRagIntoUserPrompt
            prefs[Keys.WATCH_BRIDGE_URL] = sc.watchBridgeUrl.trim()
            prefs[Keys.WATCH_BRIDGE_TOKEN] = sc.watchBridgeToken.trim()
            prefs[Keys.WATCH_MIRROR_NOTIFS] = sc.watchMirrorNotifications
            prefs[Keys.WATCH_POLL_ENABLED] = sc.watchPollEnabled
        }
    }

    suspend fun updateLocalApiConfig(
        baseUrl: String,
        model: String,
        protocol: LocalApiProtocol,
        apiKey: String
    ) {
        context.termHomeDataStore.edit { prefs ->
            prefs[Keys.LOCAL_API_URL] = baseUrl.trim()
            prefs[Keys.LOCAL_API_MODEL] = model.trim()
            prefs[Keys.LOCAL_API_PROTOCOL] = protocol.name
            prefs[Keys.LOCAL_API_KEY] = apiKey.trim()
        }
    }
}
