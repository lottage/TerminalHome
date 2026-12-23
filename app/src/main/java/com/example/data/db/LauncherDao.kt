package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LauncherDao {

    // Folders
    @Query("SELECT * FROM app_folders ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeFolders(): Flow<List<AppFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: AppFolderEntity): Long

    @Update
    suspend fun updateFolder(folder: AppFolderEntity)

    @Query("DELETE FROM app_folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: Long)

    @Query("SELECT COUNT(*) FROM app_folders")
    suspend fun countFolders(): Int

    // Folder <-> App mappings
    @Query("SELECT * FROM folder_app_map")
    fun observeFolderMappings(): Flow<List<FolderAppCrossRef>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAppToFolder(crossRef: FolderAppCrossRef)

    @Query("DELETE FROM folder_app_map WHERE folderId = :folderId AND packageName = :packageName")
    suspend fun removeAppFromFolder(folderId: Long, packageName: String)

    @Query("DELETE FROM folder_app_map WHERE folderId = :folderId")
    suspend fun clearFolderMappings(folderId: Long)

    // App usage & pins
    @Query("SELECT * FROM app_usage")
    fun observeAppUsage(): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage WHERE packageName = :packageName")
    suspend fun getAppUsage(packageName: String): AppUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppUsage(usage: AppUsageEntity)

    // Command aliases
    @Query("SELECT * FROM command_aliases ORDER BY alias COLLATE NOCASE ASC")
    fun observeAliases(): Flow<List<CommandAliasEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlias(alias: CommandAliasEntity)

    @Query("DELETE FROM command_aliases WHERE alias = :alias")
    suspend fun deleteAlias(alias: String)

    @Query("SELECT COUNT(*) FROM command_aliases")
    suspend fun countAliases(): Int

    // Custom shortcuts
    @Query("SELECT * FROM custom_shortcuts ORDER BY isPinned DESC, label COLLATE NOCASE ASC")
    fun observeShortcuts(): Flow<List<CustomShortcutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShortcut(shortcut: CustomShortcutEntity): Long

    @Query("DELETE FROM custom_shortcuts WHERE id = :id")
    suspend fun deleteShortcut(id: Long)

    @Query("SELECT COUNT(*) FROM custom_shortcuts")
    suspend fun countShortcuts(): Int

    // Command history
    @Query("SELECT * FROM command_history ORDER BY timestampMs DESC LIMIT 100")
    fun observeHistory(): Flow<List<CommandHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: CommandHistoryEntity)

    @Query("DELETE FROM command_history")
    suspend fun clearHistory()

    // SAF Mounted directories
    @Query("SELECT * FROM mounted_dirs ORDER BY addedAtMs DESC")
    fun observeMountedDirs(): Flow<List<MountedDirEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMountedDir(dir: MountedDirEntity)

    @Query("DELETE FROM mounted_dirs WHERE uriString = :uriString")
    suspend fun deleteMountedDir(uriString: String)

    // Shared RAG Knowledge Base
    @Query("SELECT * FROM rag_documents ORDER BY indexedAtMs DESC")
    fun observeRagDocuments(): Flow<List<RagDocumentEntity>>

    @Query("SELECT * FROM rag_documents WHERE uriOrPath = :uriOrPath LIMIT 1")
    suspend fun findRagDocumentByUriOrPath(uriOrPath: String): RagDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRagDocument(doc: RagDocumentEntity)

    @Query("UPDATE rag_documents SET enabled = :enabled WHERE id = :docId")
    suspend fun setRagDocumentEnabled(docId: String, enabled: Boolean)

    @Query("DELETE FROM rag_documents WHERE id = :docId")
    suspend fun deleteRagDocument(docId: String)

    @Query("DELETE FROM rag_documents")
    suspend fun clearAllRagDocuments()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRagChunks(chunks: List<RagChunkEntity>)

    @Query("DELETE FROM rag_chunks WHERE documentId = :docId")
    suspend fun deleteRagChunksForDocument(docId: String)

    @Query(
        """
        SELECT c.* FROM rag_chunks c
        INNER JOIN rag_documents d ON c.documentId = d.id
        WHERE d.enabled = 1
        ORDER BY d.indexedAtMs DESC, c.chunkIndex ASC
        """
    )
    suspend fun getAllEnabledRagChunks(): List<RagChunkEntity>
}
