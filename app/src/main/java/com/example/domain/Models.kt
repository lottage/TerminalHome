package com.example.domain

import androidx.compose.ui.graphics.ImageBitmap
import com.example.data.db.AppFolderEntity
import com.example.data.db.CommandAliasEntity
import com.example.data.db.CustomShortcutEntity

data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val icon: ImageBitmap? = null,
    val launchCount: Int = 0,
    val lastLaunchedMs: Long = 0L,
    val isPinned: Boolean = false,
    val folderIds: Set<Long> = emptySet(),
    val aliases: List<String> = emptyList(),
    val autoCategory: AppCategory = AppCategory.OTHER
)

data class WebBookmark(
    val label: String,
    val url: String,
    val tag: String
)

enum class TerminalLineKind {
    COMMAND,
    OUTPUT,
    SUCCESS,
    ACCENT,
    INFO,
    WARNING,
    ERROR,
    AI_RESPONSE
}

sealed interface TerminalRowAction {
    data class LaunchApp(val packageName: String) : TerminalRowAction
    data class OpenUrl(val url: String) : TerminalRowAction
    data class OpenFile(val entry: FsEntry) : TerminalRowAction
    data class NavigateDir(val entry: FsEntry) : TerminalRowAction
    data class RunCommand(val command: String) : TerminalRowAction
    data class OpenFolder(val folderId: Long) : TerminalRowAction
}

data class TerminalLine(
    val id: String,
    val text: String,
    val kind: TerminalLineKind = TerminalLineKind.OUTPUT,
    val badge: String? = null,
    val action: TerminalRowAction? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class FuzzyItemType(val tag: String) {
    ALIAS("ALIAS"),
    APP("APP"),
    SHORTCUT("LINK"),
    FOLDER("DIR"),
    FILE("FILE"),
    COMMAND("CMD"),
    WEB("WEB")
}

data class FuzzySearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: FuzzyItemType,
    val score: Int,
    val matchedIndices: List<Int>,
    val action: TerminalRowAction,
    val icon: ImageBitmap? = null
)

sealed interface FsLocation {
    data class LocalWorkspace(val relativePath: String = "") : FsLocation
    data class SystemRoot(val absolutePath: String = "/") : FsLocation
    data class SafTree(
        val treeUriString: String,
        val treeName: String,
        val documentId: String,
        val breadcrumb: List<Pair<String, String>> // (displayName, documentId)
    ) : FsLocation

    fun displayPath(): String = when (this) {
        is LocalWorkspace -> if (relativePath.isBlank()) "~/workspace" else "~/workspace/$relativePath"
        is SystemRoot -> absolutePath.ifBlank { "/" }
        is SafTree -> {
            val trail = breadcrumb.joinToString("/") { it.first }
            if (trail.isBlank()) "/mnt/$treeName" else "/mnt/$treeName/$trail"
        }
    }
}

data class FsEntry(
    val id: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val mimeType: String,
    val localPath: String? = null,
    val absolutePath: String? = null,
    val safTreeUri: String? = null,
    val safDocumentId: String? = null
)

data class FilePreviewState(
    val entry: FsEntry,
    val content: String,
    val isEditable: Boolean,
    val isBinary: Boolean = false
)

data class SystemTelemetry(
    val timeText: String = "00:00:00",
    val dateText: String = "----",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val availRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val networkLabel: String = "OFFLINE",
    val isDefaultLauncher: Boolean = false,
    val freeStorageGb: Double = 0.0,
    val totalStorageGb: Double = 0.0
)

data class CliCommandSpec(
    val name: String,
    val usage: String,
    val description: String
)

data class FolderWithApps(
    val folder: AppFolderEntity,
    val apps: List<InstalledApp>,
    val shortcuts: List<CustomShortcutEntity>
)

data class AliasDisplayItem(
    val entity: CommandAliasEntity,
    val resolvedLabel: String
)
