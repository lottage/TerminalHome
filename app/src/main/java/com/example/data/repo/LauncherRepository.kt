package com.example.data.repo

import com.example.ai.AiBackendMode
import com.example.ai.AiConfig
import com.example.ai.LocalApiProtocol
import com.example.data.db.AppFolderEntity
import com.example.data.db.AppUsageEntity
import com.example.data.db.CommandAliasEntity
import com.example.data.db.CommandHistoryEntity
import com.example.data.db.CustomShortcutEntity
import com.example.data.db.FolderAppCrossRef
import com.example.data.db.LauncherDao
import com.example.data.db.MountedDirEntity
import com.example.data.db.RagChunkEntity
import com.example.data.db.RagDocumentEntity
import com.example.data.prefs.AppDensity
import com.example.data.prefs.AppSortMode
import com.example.data.prefs.FileSortMode
import com.example.data.prefs.LauncherPreferences
import com.example.data.prefs.TerminalFontSize
import com.example.data.prefs.UiLayoutConfig
import com.example.data.prefs.WallpaperMode
import com.example.domain.InstalledApp
import com.example.ui.theme.TerminalThemeConfig
import com.example.ui.theme.TerminalThemePreset
import kotlinx.coroutines.flow.Flow

class LauncherRepository(
    private val dao: LauncherDao,
    private val prefs: LauncherPreferences
) {
    val folders: Flow<List<AppFolderEntity>> = dao.observeFolders()
    val folderMappings: Flow<List<FolderAppCrossRef>> = dao.observeFolderMappings()
    val appUsage: Flow<List<AppUsageEntity>> = dao.observeAppUsage()
    val aliases: Flow<List<CommandAliasEntity>> = dao.observeAliases()
    val shortcuts: Flow<List<CustomShortcutEntity>> = dao.observeShortcuts()
    val commandHistory: Flow<List<CommandHistoryEntity>> = dao.observeHistory()
    val mountedDirs: Flow<List<MountedDirEntity>> = dao.observeMountedDirs()
    val ragDocuments: Flow<List<RagDocumentEntity>> = dao.observeRagDocuments()

    val sortMode: Flow<AppSortMode> = prefs.sortModeFlow
    val defaultSearchEngine: Flow<String> = prefs.defaultSearchEngineFlow
    val uiLayoutConfig: Flow<UiLayoutConfig> = prefs.uiLayoutConfigFlow
    val themeConfig: Flow<TerminalThemeConfig> = prefs.themeConfigFlow
    val aiConfig: Flow<AiConfig> = prefs.aiConfigFlow

    suspend fun seedInitialDefaultsIfEmpty(installedApps: List<InstalledApp>) {
        if (dao.countShortcuts() == 0) {
            dao.upsertShortcut(
                CustomShortcutEntity(
                    label = "GitHub",
                    target = "https://github.com",
                    shortcutType = "URL",
                    isPinned = true
                )
            )
            dao.upsertShortcut(
                CustomShortcutEntity(
                    label = "Dev Options",
                    target = "settings dev",
                    shortcutType = "COMMAND",
                    isPinned = true
                )
            )
            dao.upsertShortcut(
                CustomShortcutEntity(
                    label = "Wi-Fi",
                    target = "settings wifi",
                    shortcutType = "COMMAND",
                    isPinned = false
                )
            )
        }
        if (dao.countAliases() == 0) {
            // Auto-map sensible mnemonics to real apps present on this device
            val browserApp = installedApps.firstOrNull { app ->
                val p = app.packageName.lowercase()
                val l = app.label.lowercase()
                "chrome" in p || "firefox" in p || "brave" in p || "browser" in l || "webview" in p
            }
            if (browserApp != null) {
                dao.upsertAlias(CommandAliasEntity("browser", browserApp.packageName, "APP"))
            } else {
                dao.upsertAlias(CommandAliasEntity("browser", "https://duckduckgo.com", "URL"))
            }

            val settingsApp = installedApps.firstOrNull { it.packageName == "com.android.settings" }
            if (settingsApp != null) {
                dao.upsertAlias(CommandAliasEntity("cfg", settingsApp.packageName, "APP"))
            }

            val codeApp = installedApps.firstOrNull { app ->
                val p = app.packageName.lowercase()
                val l = app.label.lowercase()
                "termux" in p || "github" in p || "code" in l || "editor" in l || "terminal" in l
            }
            if (codeApp != null) {
                dao.upsertAlias(CommandAliasEntity("code", codeApp.packageName, "APP"))
            } else {
                dao.upsertAlias(CommandAliasEntity("code", "https://github.com", "URL"))
            }
        }
    }

    suspend fun recordAppLaunch(packageName: String) {
        val current = dao.getAppUsage(packageName) ?: AppUsageEntity(packageName = packageName)
        dao.upsertAppUsage(
            current.copy(
                launchCount = current.launchCount + 1,
                lastLaunchedMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun setAppPinned(packageName: String, pinned: Boolean) {
        val current = dao.getAppUsage(packageName) ?: AppUsageEntity(packageName = packageName)
        dao.upsertAppUsage(current.copy(isPinned = pinned))
    }

    suspend fun createFolder(name: String, colorHex: String = "#34D399"): Long {
        return dao.insertFolder(AppFolderEntity(name = name.trim(), colorHex = colorHex))
    }

    suspend fun updateFolder(folder: AppFolderEntity) {
        dao.updateFolder(folder)
    }

    suspend fun deleteFolder(folderId: Long) {
        dao.clearFolderMappings(folderId)
        dao.deleteFolder(folderId)
    }

    suspend fun setAppInFolder(folderId: Long, packageName: String, included: Boolean) {
        if (included) {
            dao.addAppToFolder(FolderAppCrossRef(folderId, packageName))
        } else {
            dao.removeAppFromFolder(folderId, packageName)
        }
    }

    suspend fun upsertAlias(alias: String, target: String, targetType: String) {
        dao.upsertAlias(
            CommandAliasEntity(
                alias = alias.trim().lowercase(),
                target = target.trim(),
                targetType = targetType
            )
        )
    }

    suspend fun deleteAlias(alias: String) {
        dao.deleteAlias(alias.trim().lowercase())
    }

    suspend fun upsertShortcut(shortcut: CustomShortcutEntity) {
        dao.upsertShortcut(shortcut)
    }

    suspend fun deleteShortcut(id: Long) {
        dao.deleteShortcut(id)
    }

    suspend fun addCommandHistory(command: String) {
        if (command.isNotBlank()) {
            dao.insertHistory(CommandHistoryEntity(command = command.trim()))
        }
    }

    suspend fun clearCommandHistory() {
        dao.clearHistory()
    }

    suspend fun addMountedDir(uriString: String, displayName: String) {
        dao.upsertMountedDir(MountedDirEntity(uriString = uriString, displayName = displayName))
    }

    suspend fun removeMountedDir(uriString: String) {
        dao.deleteMountedDir(uriString)
    }

    // Shared RAG Knowledge Base
    suspend fun findRagDocumentByUriOrPath(uriOrPath: String): RagDocumentEntity? =
        dao.findRagDocumentByUriOrPath(uriOrPath)

    suspend fun saveRagDocumentWithChunks(doc: RagDocumentEntity, chunks: List<RagChunkEntity>) {
        dao.upsertRagDocument(doc)
        dao.deleteRagChunksForDocument(doc.id)
        if (chunks.isNotEmpty()) {
            dao.insertRagChunks(chunks)
        }
    }

    suspend fun setRagDocumentEnabled(docId: String, enabled: Boolean) =
        dao.setRagDocumentEnabled(docId, enabled)

    suspend fun deleteRagDocument(docId: String) =
        dao.deleteRagDocument(docId)

    suspend fun clearAllRagDocuments() =
        dao.clearAllRagDocuments()

    suspend fun getAllEnabledRagChunks(): List<RagChunkEntity> =
        dao.getAllEnabledRagChunks()

    suspend fun setSortMode(mode: AppSortMode) = prefs.setSortMode(mode)
    suspend fun setDefaultSearchEngine(engine: String) = prefs.setDefaultSearchEngine(engine)
    suspend fun setAppGridColumns(columns: Int) = prefs.setAppGridColumns(columns)
    suspend fun setAppDensity(density: AppDensity) = prefs.setAppDensity(density)
    suspend fun setAppDefaultGridView(grid: Boolean) = prefs.setAppDefaultGridView(grid)
    suspend fun setShowAppBadges(show: Boolean) = prefs.setShowAppBadges(show)
    suspend fun setWebOpenExternalByDefault(external: Boolean) = prefs.setWebOpenExternalByDefault(external)
    suspend fun setTerminalFontSize(size: TerminalFontSize) = prefs.setTerminalFontSize(size)
    suspend fun setShowPinnedDock(show: Boolean) = prefs.setShowPinnedDock(show)
    suspend fun setShowAccessoryKeys(show: Boolean) = prefs.setShowAccessoryKeys(show)
    suspend fun setFileSortMode(mode: FileSortMode) = prefs.setFileSortMode(mode)
    suspend fun setShowHiddenFiles(show: Boolean) = prefs.setShowHiddenFiles(show)
    suspend fun setWallpaperMode(mode: WallpaperMode) = prefs.setWallpaperMode(mode)
    suspend fun setWallpaperScrimAlpha(alpha: Float) = prefs.setWallpaperScrimAlpha(alpha)
    suspend fun bumpWallpaperImageVersion() = prefs.bumpWallpaperImageVersion()
    suspend fun setShowDevHud(show: Boolean) = prefs.setShowDevHud(show)
    suspend fun setWebAutoHideAddressBar(autoHide: Boolean) = prefs.setWebAutoHideAddressBar(autoHide)
    suspend fun setWebDesktopMode(desktop: Boolean) = prefs.setWebDesktopMode(desktop)
    suspend fun setWebJavaScriptEnabled(enabled: Boolean) = prefs.setWebJavaScriptEnabled(enabled)
    suspend fun setWebDomStorageEnabled(enabled: Boolean) = prefs.setWebDomStorageEnabled(enabled)
    suspend fun setWebBlockThirdPartyCookies(block: Boolean) = prefs.setWebBlockThirdPartyCookies(block)
    suspend fun setWebForceDark(forceDark: Boolean) = prefs.setWebForceDark(forceDark)
    suspend fun setWebTextZoom(zoomPercent: Int) = prefs.setWebTextZoom(zoomPercent)
    suspend fun setWebSupportZoom(enabled: Boolean) = prefs.setWebSupportZoom(enabled)
    suspend fun setThemePreset(preset: TerminalThemePreset) = prefs.setThemePreset(preset)
    suspend fun setCustomHexColors(
        bg: String,
        surface: String,
        text: String,
        accent: String,
        secondary: String
    ) = prefs.setCustomHexColors(bg, surface, text, accent, secondary)

    suspend fun setAiBackendMode(mode: AiBackendMode) = prefs.setAiBackendMode(mode)
    suspend fun saveAiConfig(config: AiConfig) = prefs.saveAiConfig(config)
    suspend fun updateLocalApiConfig(
        baseUrl: String,
        model: String,
        protocol: LocalApiProtocol,
        apiKey: String
    ) = prefs.updateLocalApiConfig(baseUrl, model, protocol, apiKey)
}
