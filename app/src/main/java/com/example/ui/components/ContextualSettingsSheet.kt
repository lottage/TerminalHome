package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiBackendMode
import com.example.ai.AiConfig
import com.example.ai.LocalApiProtocol
import com.example.data.db.CustomShortcutEntity
import com.example.data.db.MountedDirEntity
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Image
import com.example.data.prefs.AppDensity
import com.example.data.prefs.AppSortMode
import com.example.data.prefs.FileSortMode
import com.example.data.prefs.TerminalFontSize
import com.example.data.prefs.UiLayoutConfig
import com.example.data.prefs.WallpaperMode
import com.example.domain.GitHubRepoSummary
import com.example.ui.theme.LocalTerminalPalette
import com.example.viewmodel.GoogleAccountState

enum class SettingsContext(val title: String, val badge: String) {
    WEB("Chromium & Web Settings", "WEB"),
    TERM("CLI Home & Dev Settings", "CLI"),
    APPS("App Drawer Settings", "APPS"),
    FILES("File Explorer Settings", "FILES"),
    CHAT("Full AI Suite Settings", "AI SUITE")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextualSettingsSheet(
    context: SettingsContext,
    layoutConfig: UiLayoutConfig,
    sortMode: AppSortMode,
    defaultSearchEngine: String,
    shortcuts: List<CustomShortcutEntity>,
    mountedDirs: List<MountedDirEntity>,
    aiConfig: AiConfig,
    googleAccount: GoogleAccountState,
    githubRepos: List<GitHubRepoSummary>,
    remoteWorkspaceStatus: String?,
    notebookSourceCount: Int,
    localTestStatus: String?,
    localDiscoveredModels: List<String>,
    downloadedModelCount: Int,
    devDiagnosticsLines: List<String>,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onUpdateDailyQuota: (Int) -> Unit,
    onSetSearchEngine: (String) -> Unit,
    onSetWebOpenExternal: (Boolean) -> Unit,
    onSetWebAutoHideAddressBar: (Boolean) -> Unit,
    onSetWebDesktopMode: (Boolean) -> Unit,
    onSetWebJavaScriptEnabled: (Boolean) -> Unit,
    onSetWebDomStorageEnabled: (Boolean) -> Unit,
    onSetWebBlockThirdPartyCookies: (Boolean) -> Unit,
    onSetWebForceDark: (Boolean) -> Unit,
    onSetWebTextZoom: (Int) -> Unit,
    onSetWebSupportZoom: (Boolean) -> Unit,
    onClearBrowserData: () -> Unit,
    onAddUrlShortcut: (String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onSetAppGridColumns: (Int) -> Unit,
    onSetAppDensity: (AppDensity) -> Unit,
    onSetAppDefaultGridView: (Boolean) -> Unit,
    onSetShowAppBadges: (Boolean) -> Unit,
    onSetSortMode: (AppSortMode) -> Unit,
    onAutoSortFolders: () -> Unit,
    onSetTerminalFontSize: (TerminalFontSize) -> Unit,
    onSetShowPinnedDock: (Boolean) -> Unit,
    onSetShowAccessoryKeys: (Boolean) -> Unit,
    onSetShowDevHud: (Boolean) -> Unit,
    onSetWallpaperMode: (WallpaperMode) -> Unit,
    onSetWallpaperScrim: (Float) -> Unit,
    onPickWallpaperPhoto: () -> Unit,
    onClearTerminal: () -> Unit,
    onRunCliCommand: (String) -> Unit,
    onOpenThemeSheet: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenSystemSettingsSection: (String) -> Unit,
    onSetFileSortMode: (FileSortMode) -> Unit,
    onSetShowHiddenFiles: (Boolean) -> Unit,
    onRequestMountFolder: () -> Unit,
    onUnmountDir: (String) -> Unit,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onSelectAiMode: (AiBackendMode) -> Unit,
    onUpdateLocalAiConfig: (String, String, LocalApiProtocol, String) -> Unit,
    onTestLocalAi: () -> Unit,
    onPickGgufModel: () -> Unit,
    onOpenHuggingFacePortal: () -> Unit,
    onTestGitHub: (String, String, String) -> Unit,
    onLoadGitHubRepos: (String) -> Unit,
    onTestWebDav: (String, String, String) -> Unit,
    onSelectAntigravitySafMount: (MountedDirEntity) -> Unit,
    onClearNotebookSources: () -> Unit,
    onClearAiChat: () -> Unit,
    onDismiss: () -> Unit,
    stackSnapshot: com.example.ai.AiStackSnapshot = com.example.ai.AiStackSnapshot(),
    stackStatusMessage: String? = null,
    watchSyncStatus: String? = null,
    onProbeStack: () -> Unit = {},
    onSyncWatchNow: () -> Unit = {},
    onSendWatchPing: () -> Unit = {},
    onOpenCockpit: () -> Unit = {}
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Contextual Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = context.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Context-aware controls for active view",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(cs.primary.copy(alpha = 0.16f))
                        .border(1.dp, cs.primary, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = context.badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(color = palette.border)

            when (context) {
                SettingsContext.WEB -> WebSettingsContent(
                    defaultSearchEngine = defaultSearchEngine,
                    layoutConfig = layoutConfig,
                    urlShortcuts = shortcuts.filter { it.shortcutType == "URL" },
                    onSetSearchEngine = onSetSearchEngine,
                    onSetWebOpenExternal = onSetWebOpenExternal,
                    onSetWebAutoHideAddressBar = onSetWebAutoHideAddressBar,
                    onSetWebDesktopMode = onSetWebDesktopMode,
                    onSetWebJavaScriptEnabled = onSetWebJavaScriptEnabled,
                    onSetWebDomStorageEnabled = onSetWebDomStorageEnabled,
                    onSetWebBlockThirdPartyCookies = onSetWebBlockThirdPartyCookies,
                    onSetWebForceDark = onSetWebForceDark,
                    onSetWebTextZoom = onSetWebTextZoom,
                    onSetWebSupportZoom = onSetWebSupportZoom,
                    onClearBrowserData = onClearBrowserData,
                    onAddUrlShortcut = onAddUrlShortcut,
                    onDeleteShortcut = onDeleteShortcut
                )

                SettingsContext.APPS -> AppsSettingsContent(
                    layoutConfig = layoutConfig,
                    sortMode = sortMode,
                    onSetGridColumns = onSetAppGridColumns,
                    onSetDensity = onSetAppDensity,
                    onSetDefaultGridView = onSetAppDefaultGridView,
                    onSetShowBadges = onSetShowAppBadges,
                    onSetSortMode = onSetSortMode,
                    onAutoSortFolders = {
                        onAutoSortFolders()
                        onDismiss()
                    }
                )

                SettingsContext.TERM -> TerminalSettingsContent(
                    layoutConfig = layoutConfig,
                    devDiagnosticsLines = devDiagnosticsLines,
                    onSetFontSize = onSetTerminalFontSize,
                    onSetShowPinnedDock = onSetShowPinnedDock,
                    onSetShowAccessoryKeys = onSetShowAccessoryKeys,
                    onSetShowDevHud = onSetShowDevHud,
                    onSetWallpaperMode = onSetWallpaperMode,
                    onSetWallpaperScrim = onSetWallpaperScrim,
                    onPickWallpaperPhoto = {
                        onDismiss()
                        onPickWallpaperPhoto()
                    },
                    onClearTerminal = {
                        onClearTerminal()
                        onDismiss()
                    },
                    onRunCliCommand = { cmd ->
                        onRunCliCommand(cmd)
                        onDismiss()
                    },
                    onOpenThemeSheet = {
                        onDismiss()
                        onOpenThemeSheet()
                    },
                    onOpenHomeSettings = {
                        onDismiss()
                        onOpenHomeSettings()
                    },
                    onOpenSystemSettingsSection = { sec ->
                        onDismiss()
                        onOpenSystemSettingsSection(sec)
                    }
                )

                SettingsContext.FILES -> FilesSettingsContent(
                    layoutConfig = layoutConfig,
                    mountedDirs = mountedDirs,
                    onSetFileSortMode = onSetFileSortMode,
                    onSetShowHiddenFiles = onSetShowHiddenFiles,
                    onRequestMountFolder = {
                        onDismiss()
                        onRequestMountFolder()
                    },
                    onUnmountDir = onUnmountDir
                )

                SettingsContext.CHAT -> AiSuiteSettingsContent(
                    aiConfig = aiConfig,
                    googleAccount = googleAccount,
                    mountedDirs = mountedDirs,
                    githubRepos = githubRepos,
                    remoteWorkspaceStatus = remoteWorkspaceStatus,
                    notebookSourceCount = notebookSourceCount,
                    localTestStatus = localTestStatus,
                    localDiscoveredModels = localDiscoveredModels,
                    downloadedModelCount = downloadedModelCount,
                    onSignInGoogle = onSignInGoogle,
                    onSignOutGoogle = onSignOutGoogle,
                    onUpdateDailyQuota = onUpdateDailyQuota,
                    onUpdateAiConfig = onUpdateAiConfig,
                    onSelectAiMode = onSelectAiMode,
                    onUpdateLocalAiConfig = onUpdateLocalAiConfig,
                    onTestLocalAi = onTestLocalAi,
                    onPickGgufModel = onPickGgufModel,
                    onOpenHuggingFacePortal = {
                        onDismiss()
                        onOpenHuggingFacePortal()
                    },
                    onTestGitHub = onTestGitHub,
                    onLoadGitHubRepos = onLoadGitHubRepos,
                    onTestWebDav = onTestWebDav,
                    onSelectAntigravitySafMount = onSelectAntigravitySafMount,
                    onRequestMountFolder = {
                        onDismiss()
                        onRequestMountFolder()
                    },
                    onClearNotebookSources = onClearNotebookSources,
                    onClearAiChat = {
                        onClearAiChat()
                        onDismiss()
                    },
                    stackSnapshot = stackSnapshot,
                    stackStatusMessage = stackStatusMessage,
                    watchSyncStatus = watchSyncStatus,
                    onProbeStack = onProbeStack,
                    onSyncWatchNow = onSyncWatchNow,
                    onSendWatchPing = onSendWatchPing,
                    onOpenCockpit = {
                        onDismiss()
                        onOpenCockpit()
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun WebSettingsContent(
    defaultSearchEngine: String,
    layoutConfig: UiLayoutConfig,
    urlShortcuts: List<CustomShortcutEntity>,
    onSetSearchEngine: (String) -> Unit,
    onSetWebOpenExternal: (Boolean) -> Unit,
    onSetWebAutoHideAddressBar: (Boolean) -> Unit,
    onSetWebDesktopMode: (Boolean) -> Unit,
    onSetWebJavaScriptEnabled: (Boolean) -> Unit,
    onSetWebDomStorageEnabled: (Boolean) -> Unit,
    onSetWebBlockThirdPartyCookies: (Boolean) -> Unit,
    onSetWebForceDark: (Boolean) -> Unit,
    onSetWebTextZoom: (Int) -> Unit,
    onSetWebSupportZoom: (Boolean) -> Unit,
    onClearBrowserData: () -> Unit,
    onAddUrlShortcut: (String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    var newLabel by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }

    SectionLabel("CHROMIUM ENGINE & READING CONTROLS")
    ToggleSettingRow(
        title = "Auto-hide address bar on scroll",
        subtitle = "Collapse header and address bar while scrolling down for maximum reading space",
        checked = layoutConfig.webAutoHideAddressBar,
        onCheckedChange = onSetWebAutoHideAddressBar
    )
    ToggleSettingRow(
        title = "Desktop Site Mode",
        subtitle = "Request desktop Chrome User-Agent with wide viewport scaling",
        checked = layoutConfig.webDesktopMode,
        onCheckedChange = onSetWebDesktopMode
    )
    ToggleSettingRow(
        title = "Force Dark Pages",
        subtitle = "Apply Chromium algorithmic darkening to light websites",
        checked = layoutConfig.webForceDark,
        onCheckedChange = onSetWebForceDark
    )
    ToggleSettingRow(
        title = "JavaScript Engine",
        subtitle = "Enable interactive web apps and scripts inside Chromium WebView",
        checked = layoutConfig.webJavaScriptEnabled,
        onCheckedChange = onSetWebJavaScriptEnabled
    )
    ToggleSettingRow(
        title = "DOM & Local Storage",
        subtitle = "Allow modern web apps to cache state and session tokens",
        checked = layoutConfig.webDomStorageEnabled,
        onCheckedChange = onSetWebDomStorageEnabled
    )
    ToggleSettingRow(
        title = "Block Third-Party Cookies",
        subtitle = "Reject cross-site tracking cookies in embedded browser",
        checked = layoutConfig.webBlockThirdPartyCookies,
        onCheckedChange = onSetWebBlockThirdPartyCookies
    )
    ToggleSettingRow(
        title = "Pinch-to-Zoom Support",
        subtitle = "Allow multi-touch zoom gestures on web pages",
        checked = layoutConfig.webSupportZoom,
        onCheckedChange = onSetWebSupportZoom
    )

    SectionLabel("PAGE TEXT SCALE (${layoutConfig.webTextZoom}%)")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(85, 100, 115, 130).forEach { zoom ->
            OptionChip(
                label = "${zoom}%",
                selected = layoutConfig.webTextZoom == zoom,
                testTag = "ctx_web_zoom_$zoom",
                onClick = { onSetWebTextZoom(zoom) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    OutlinedButton(
        onClick = onClearBrowserData,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ctx_web_clear_data")
    ) {
        Icon(Icons.Filled.CleaningServices, contentDescription = "Clear browsing data", modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("CLEAR CACHE, COOKIES & HISTORY")
    }

    HorizontalDivider(color = palette.border)
    SectionLabel("DEFAULT SEARCH PROVIDER")
    val providers = listOf(
        "ddg" to "DuckDuckGo",
        "g" to "Google",
        "gh" to "GitHub",
        "so" to "StackOverflow",
        "mdn" to "MDN Docs",
        "wiki" to "Wikipedia"
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        providers.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { (id, label) ->
                    OptionChip(
                        label = label,
                        selected = defaultSearchEngine == id,
                        testTag = "ctx_web_engine_$id",
                        onClick = { onSetSearchEngine(id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    ToggleSettingRow(
        title = "Open searches in system browser",
        subtitle = "Skip embedded WebView and launch default Android browser directly",
        checked = layoutConfig.webOpenExternalByDefault,
        onCheckedChange = onSetWebOpenExternal
    )

    HorizontalDivider(color = palette.border)
    SectionLabel("CUSTOM WEB SHORTCUTS (${urlShortcuts.size})")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = newLabel,
            onValueChange = { newLabel = it },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.weight(0.9f)
        )
        OutlinedTextField(
            value = newUrl,
            onValueChange = { newUrl = it },
            label = { Text("https://...") },
            singleLine = true,
            modifier = Modifier.weight(1.4f)
        )
    }
    OutlinedButton(
        onClick = {
            if (newLabel.isNotBlank() && newUrl.isNotBlank()) {
                val url = if (newUrl.startsWith("http://") || newUrl.startsWith("https://")) {
                    newUrl.trim()
                } else {
                    "https://${newUrl.trim()}"
                }
                onAddUrlShortcut(newLabel.trim(), url)
                newLabel = ""
                newUrl = ""
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("ctx_add_web_shortcut")
    ) {
        Icon(Icons.Filled.Add, contentDescription = "Add shortcut", modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("ADD SHORTCUT")
    }

    urlShortcuts.forEach { sc ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.background)
                .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sc.label, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                Text(
                    text = sc.target,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { onDeleteShortcut(sc.id) }) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete ${sc.label}",
                    tint = palette.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AppsSettingsContent(
    layoutConfig: UiLayoutConfig,
    sortMode: AppSortMode,
    onSetGridColumns: (Int) -> Unit,
    onSetDensity: (AppDensity) -> Unit,
    onSetDefaultGridView: (Boolean) -> Unit,
    onSetShowBadges: (Boolean) -> Unit,
    onSetSortMode: (AppSortMode) -> Unit,
    onAutoSortFolders: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    SectionLabel("DEFAULT APP VIEW")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OptionChip(
            label = "Icon Grid",
            selected = layoutConfig.appDefaultGridView,
            testTag = "ctx_apps_view_grid",
            onClick = { onSetDefaultGridView(true) },
            modifier = Modifier.weight(1f)
        )
        OptionChip(
            label = "CLI List",
            selected = !layoutConfig.appDefaultGridView,
            testTag = "ctx_apps_view_list",
            onClick = { onSetDefaultGridView(false) },
            modifier = Modifier.weight(1f)
        )
    }

    SectionLabel("GRID COLUMNS (${layoutConfig.appGridColumns} COLS)")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(3, 4, 5, 6).forEach { cols ->
            OptionChip(
                label = "${cols}x",
                selected = layoutConfig.appGridColumns == cols,
                testTag = "ctx_apps_cols_$cols",
                onClick = { onSetGridColumns(cols) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    SectionLabel("ROW & TILE DENSITY")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppDensity.entries.forEach { density ->
            OptionChip(
                label = density.label,
                selected = layoutConfig.appDensity == density,
                testTag = "ctx_apps_density_${density.name.lowercase()}",
                onClick = { onSetDensity(density) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    ToggleSettingRow(
        title = "Show category & alias badges",
        subtitle = "Display folder tags (dev/, comms/) or custom CLI aliases under app labels",
        checked = layoutConfig.showAppBadges,
        onCheckedChange = onSetShowBadges
    )

    HorizontalDivider(color = palette.border)
    SectionLabel("DEFAULT SORT ORDER")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AppSortMode.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { mode ->
                    OptionChip(
                        label = mode.label,
                        selected = sortMode == mode,
                        testTag = "ctx_apps_sort_${mode.cliKey}",
                        onClick = { onSetSortMode(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    Button(
        onClick = onAutoSortFolders,
        modifier = Modifier.fillMaxWidth().testTag("ctx_apps_autosort")
    ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = "Auto-sort folders", modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("AUTO-SORT APPS INTO FOLDERS")
    }
}

@Composable
private fun TerminalSettingsContent(
    layoutConfig: UiLayoutConfig,
    devDiagnosticsLines: List<String>,
    onSetFontSize: (TerminalFontSize) -> Unit,
    onSetShowPinnedDock: (Boolean) -> Unit,
    onSetShowAccessoryKeys: (Boolean) -> Unit,
    onSetShowDevHud: (Boolean) -> Unit,
    onSetWallpaperMode: (WallpaperMode) -> Unit,
    onSetWallpaperScrim: (Float) -> Unit,
    onPickWallpaperPhoto: () -> Unit,
    onClearTerminal: () -> Unit,
    onRunCliCommand: (String) -> Unit,
    onOpenThemeSheet: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onOpenSystemSettingsSection: (String) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    SectionLabel("CLI OUTPUT FONT SIZE")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TerminalFontSize.entries.forEach { size ->
            OptionChip(
                label = size.label,
                selected = layoutConfig.terminalFontSize == size,
                testTag = "ctx_term_font_${size.name.lowercase()}",
                onClick = { onSetFontSize(size) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    ToggleSettingRow(
        title = "Show pinned quick-launch dock",
        subtitle = "Keep pinned apps and shortcuts strip visible above CLI output",
        checked = layoutConfig.showPinnedDock,
        onCheckedChange = onSetShowPinnedDock
    )

    ToggleSettingRow(
        title = "Show CLI accessory key strip",
        subtitle = "Display TAB, history arrows, and quick commands above input prompt",
        checked = layoutConfig.showAccessoryKeys,
        onCheckedChange = onSetShowAccessoryKeys
    )

    HorizontalDivider(color = palette.border)
    SectionLabel("WALLPAPER & SCRIM")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        WallpaperMode.entries.forEach { mode ->
            OptionChip(
                label = mode.label.substringBefore(" "),
                selected = layoutConfig.wallpaperMode == mode,
                testTag = "ctx_wp_${mode.name.lowercase()}",
                onClick = { onSetWallpaperMode(mode) },
                modifier = Modifier.weight(1f)
            )
        }
    }
    OutlinedButton(
        onClick = onPickWallpaperPhoto,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ctx_pick_wallpaper_photo")
    ) {
        Icon(Icons.Filled.Image, contentDescription = "Pick wallpaper photo", modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("PICK WALLPAPER PHOTO")
    }
    if (layoutConfig.wallpaperMode != WallpaperMode.NONE) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0.45f to "45%", 0.65f to "65%", 0.80f to "80%", 0.92f to "92%").forEach { (alpha, label) ->
                OptionChip(
                    label = "Dim $label",
                    selected = kotlin.math.abs(layoutConfig.wallpaperScrimAlpha - alpha) < 0.08f,
                    testTag = "ctx_wp_dim_${label.removeSuffix("%")}",
                    onClick = { onSetWallpaperScrim(alpha) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    HorizontalDivider(color = palette.border)
    SectionLabel("DEVELOPER OPTIONS & DIAGNOSTICS")

    ToggleSettingRow(
        title = "Show Live Dev HUD in header",
        subtitle = "Display real-time Android API, CPU ABI, JVM Heap & local IPv4 bar",
        checked = layoutConfig.showDevHud,
        onCheckedChange = onSetShowDevHud
    )

    // Live Device Diagnostics Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        devDiagnosticsLines.forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = { onRunCliCommand("devinfo") },
            modifier = Modifier.weight(1f).testTag("ctx_dev_run_devinfo")
        ) {
            Text("RUN devinfo", maxLines = 1)
        }
        OutlinedButton(
            onClick = { onRunCliCommand("port 127.0.0.1 8080") },
            modifier = Modifier.weight(1f).testTag("ctx_dev_check_8080")
        ) {
            Text("PROBE :8080", maxLines = 1)
        }
    }

    val devShortcuts = listOf(
        "dev" to "Dev Options",
        "wireless" to "Wi-Fi / Net",
        "overlay" to "Overlay Perm",
        "battery_opt" to "Battery Opt",
        "self" to "App Info",
        "display" to "Display",
        "storage" to "Storage",
        "usage" to "Usage Access"
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        devShortcuts.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { (sec, label) ->
                    OutlinedButton(
                        onClick = { onOpenSystemSettingsSection(sec) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ctx_dev_shortcut_$sec")
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = label, modifier = Modifier.size(14.dp), tint = cs.secondary)
                        Spacer(Modifier.width(5.dp))
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    HorizontalDivider(color = palette.border)
    SectionLabel("LAUNCHER & SYSTEM")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(onClick = onOpenThemeSheet, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Palette, contentDescription = "Themes", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("THEMES")
        }
        OutlinedButton(onClick = onClearTerminal, modifier = Modifier.weight(1f)) {
            Text("CLEAR LOG")
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(onClick = onOpenHomeSettings, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Home, contentDescription = "Default Home", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("DEFAULT HOME")
        }
        OutlinedButton(onClick = { onOpenSystemSettingsSection("") }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Settings, contentDescription = "Android Settings", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("ANDROID")
        }
    }
}

@Composable
private fun FilesSettingsContent(
    layoutConfig: UiLayoutConfig,
    mountedDirs: List<MountedDirEntity>,
    onSetFileSortMode: (FileSortMode) -> Unit,
    onSetShowHiddenFiles: (Boolean) -> Unit,
    onRequestMountFolder: () -> Unit,
    onUnmountDir: (String) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    SectionLabel("FILE SORT ORDER")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FileSortMode.entries.forEach { mode ->
            OptionChip(
                label = mode.label.substringBefore(" "),
                selected = layoutConfig.fileSortMode == mode,
                testTag = "ctx_files_sort_${mode.name.lowercase()}",
                onClick = { onSetFileSortMode(mode) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    ToggleSettingRow(
        title = "Show hidden dotfiles",
        subtitle = "Include files and directories starting with '.'",
        checked = layoutConfig.showHiddenFiles,
        onCheckedChange = onSetShowHiddenFiles
    )

    HorizontalDivider(color = palette.border)
    SectionLabel("MOUNTED SAF DIRECTORIES (${mountedDirs.size})")

    Button(
        onClick = onRequestMountFolder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Filled.DriveFolderUpload, contentDescription = "Mount directory", modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("MOUNT ANDROID DIRECTORY")
    }

    mountedDirs.forEach { dir ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.background)
                .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "/mnt/${dir.displayName}",
                style = MaterialTheme.typography.titleSmall,
                color = cs.secondary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onUnmountDir(dir.uriString) }) {
                Icon(Icons.Filled.Delete, contentDescription = "Unmount ${dir.displayName}", tint = palette.error, modifier = Modifier.size(18.dp))
            }
        }
    }
}


@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
            .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) cs.primary else palette.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalTerminalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
