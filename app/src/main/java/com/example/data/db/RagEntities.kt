package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "rag_documents")
data class RagDocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originType: String, // "DRIVE", "PHONE", "FOLDER", "WORKSPACE"
    val uriOrPath: String,
    val mimeType: String,
    val chunkCount: Int,
    val charCount: Int,
    val enabled: Boolean = true,
    val indexedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rag_chunks",
    foreignKeys = [
        ForeignKey(
            entity = RagDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId"])]
)
data class RagChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: String,
    val chunkIndex: Int,
    val documentTitle: String,
    val content: String
)
