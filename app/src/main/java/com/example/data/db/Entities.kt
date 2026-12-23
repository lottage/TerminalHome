package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_folders")
data class AppFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: String = "#34D399",
    val sortOrder: Int = 0
)

@Entity(tableName = "folder_app_map", primaryKeys = ["folderId", "packageName"])
data class FolderAppCrossRef(
    val folderId: Long,
    val packageName: String
)

@Entity(tableName = "app_usage")
data class AppUsageEntity(
    @PrimaryKey val packageName: String,
    val launchCount: Int = 0,
    val lastLaunchedMs: Long = 0L,
    val isPinned: Boolean = false,
    val pinOrder: Int = 0
)

@Entity(tableName = "command_aliases")
data class CommandAliasEntity(
    @PrimaryKey val alias: String,
    val target: String,
    val targetType: String // "APP", "URL", "COMMAND", "SETTINGS"
)

@Entity(tableName = "custom_shortcuts")
data class CustomShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val target: String,
    val shortcutType: String, // "URL", "APP", "SETTINGS", "COMMAND"
    val folderId: Long? = null,
    val isPinned: Boolean = true
)

@Entity(tableName = "command_history")
data class CommandHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val command: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "mounted_dirs")
data class MountedDirEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val addedAtMs: Long = System.currentTimeMillis()
)
