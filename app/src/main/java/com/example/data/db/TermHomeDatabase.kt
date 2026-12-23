package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AppFolderEntity::class,
        FolderAppCrossRef::class,
        AppUsageEntity::class,
        CommandAliasEntity::class,
        CustomShortcutEntity::class,
        CommandHistoryEntity::class,
        MountedDirEntity::class,
        RagDocumentEntity::class,
        RagChunkEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class TermHomeDatabase : RoomDatabase() {
    abstract fun launcherDao(): LauncherDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `rag_documents` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `originType` TEXT NOT NULL,
                        `uriOrPath` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `chunkCount` INTEGER NOT NULL,
                        `charCount` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `indexedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `rag_chunks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `documentId` TEXT NOT NULL,
                        `chunkIndex` INTEGER NOT NULL,
                        `documentTitle` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        FOREIGN KEY(`documentId`) REFERENCES `rag_documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rag_chunks_documentId` ON `rag_chunks` (`documentId`)")
            }
        }

        @Volatile
        private var instance: TermHomeDatabase? = null

        fun getInstance(context: Context): TermHomeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TermHomeDatabase::class.java,
                    "termhome.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
