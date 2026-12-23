package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.ai.AiConfig
import com.example.data.db.MountedDirEntity
import com.example.data.db.RagDocumentEntity
import com.example.domain.FuzzySearchEngine
import com.example.domain.RetrievedRagChunk
import com.example.ui.theme.LocalTerminalPalette
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SharedRagSheet(
    aiConfig: AiConfig,
    ragDocuments: List<RagDocumentEntity>,
    mountedDirs: List<MountedDirEntity>,
    ragStatus: String?,
    ragIsIndexing: Boolean,
    ragPreviewMatches: List<RetrievedRagChunk>,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onPickPhoneOrDriveFiles: () -> Unit,
    onPickPhoneOrDriveFolder: () -> Unit,
    onIndexMountedDir: (Uri, String) -> Unit,
    onIndexWorkspace: () -> Unit,
    onToggleDocument: (String, Boolean) -> Unit,
    onRefreshDocument: (RagDocumentEntity) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onClearAllDocuments: () -> Unit,
    onRunPreviewQuery: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    var testQuery by remember { mutableStateOf("") }

    val enabledDocs = ragDocuments.count { it.enabled }
    val totalChunks = ragDocuments.filter { it.enabled }.sumOf { it.chunkCount }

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shared Knowledge Base (RAG)",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Shared across Gemini, NotebookLM, Antigravity & CLI ai",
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
                        text = "$enabledDocs DOCS • $totalChunks CHUNKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Master Toggle & Retrieval Depth Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.background)
                    .border(0.85.dp, if (aiConfig.sharedRagEnabled) cs.primary.copy(alpha = 0.45f) else palette.border, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onUpdateAiConfig(aiConfig.copy(sharedRagEnabled = !aiConfig.sharedRagEnabled)) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-inject Shared RAG into chats",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Retrieves the most relevant passages on-device for every prompt before calling AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                    Switch(
                        checked = aiConfig.sharedRagEnabled,
                        onCheckedChange = { onUpdateAiConfig(aiConfig.copy(sharedRagEnabled = it)) },
                        modifier = Modifier.testTag("rag_master_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Top-K:",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textMuted
                    )
                    listOf(3, 5, 8).forEach { k ->
                        val sel = aiConfig.sharedRagTopK == k
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) cs.primary.copy(alpha = 0.16f) else palette.surface)
                                .border(1.dp, if (sel) cs.primary else palette.border, RoundedCornerShape(6.dp))
                                .clickable { onUpdateAiConfig(aiConfig.copy(sharedRagTopK = k)) }
                                .padding(vertical = 8.dp)
                                .testTag("rag_topk_$k"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$k chunks",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) cs.primary else palette.textPrimary,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // Index Sources Section
            Text(
                text = "ADD SOURCES FROM PHONE OR GOOGLE DRIVE",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Uses Android's zero-permission document picker — browse Phone storage or switch to Google Drive in the side menu. Supports Google Docs, .docx, .md, .txt, .csv, .json, .html, and code files.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )

            Button(
                onClick = onPickPhoneOrDriveFiles,
                enabled = !ragIsIndexing,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rag_pick_files_button")
            ) {
                Icon(Icons.Filled.CloudQueue, contentDescription = "Pick phone or Google Drive files", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("IMPORT PHONE / GOOGLE DRIVE FILES")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickPhoneOrDriveFolder,
                    enabled = !ragIsIndexing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rag_pick_folder_button")
                ) {
                    Icon(Icons.Filled.DriveFolderUpload, contentDescription = "Index folder", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("INDEX FOLDER", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onIndexWorkspace,
                    enabled = !ragIsIndexing,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rag_index_workspace_button")
                ) {
                    Icon(Icons.Filled.Terminal, contentDescription = "Index workspace", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("~/workspace", maxLines = 1)
                }
            }

            if (mountedDirs.isNotEmpty()) {
                Text(
                    text = "QUICK-INDEX MOUNTED FOLDERS",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    mountedDirs.forEach { dir ->
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.background)
                                .border(0.85.dp, cs.secondary.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                .clickable(enabled = !ragIsIndexing) {
                                    onIndexMountedDir(Uri.parse(dir.uriString), dir.displayName)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = dir.displayName, tint = cs.secondary, modifier = Modifier.size(14.dp))
                            Text(
                                text = "+ /mnt/${dir.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.secondary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Indexing status feedback
            if (ragIsIndexing || !ragStatus.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (ragIsIndexing) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = cs.primary, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = ragStatus ?: "Indexing...",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ragStatus?.contains("failed", ignoreCase = true) == true) palette.error else cs.primary
                    )
                }
            }

            HorizontalDivider(color = palette.border)

            // Live Retrieval Test Box
            if (ragDocuments.isNotEmpty()) {
                Text(
                    text = "TEST RETRIEVAL PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = testQuery,
                        onValueChange = {
                            testQuery = it
                            onRunPreviewQuery(it)
                        },
                        label = { Text("Try a query to preview matched chunks") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search RAG", modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rag_preview_query_input")
                    )
                }
                if (testQuery.isNotBlank() && ragPreviewMatches.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ragPreviewMatches.take(3).forEach { hit ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.background)
                                    .border(0.75.dp, cs.primary.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${hit.chunk.documentTitle} (#${hit.chunk.chunkIndex + 1})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = String.format(Locale.US, "score %.1f", hit.score),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted
                                    )
                                }
                                Text(
                                    text = hit.chunk.content.take(180) + if (hit.chunk.content.length > 180) "..." else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = palette.border)
            }

            // Indexed Documents List
            Text(
                text = "INDEXED DOCUMENTS (${ragDocuments.size})",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )

            if (ragDocuments.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.background)
                        .border(0.75.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Description, contentDescription = "No documents", tint = palette.textMuted, modifier = Modifier.size(28.dp))
                    Text(
                        text = "No files indexed yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Import notes, specs, or docs from Phone storage, Google Drive, or ~/workspace to automatically ground all your AI chats.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ragDocuments.forEach { doc ->
                        RagDocumentRow(
                            doc = doc,
                            onToggle = { onToggleDocument(doc.id, it) },
                            onRefresh = { onRefreshDocument(doc) },
                            onDelete = { onDeleteDocument(doc.id) }
                        )
                    }
                }
                TextButton(
                    onClick = onClearAllDocuments,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rag_clear_all_button")
                ) {
                    Text("CLEAR ALL INDEXED DOCUMENTS", color = palette.error)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun RagDocumentRow(
    doc: RagDocumentEntity,
    onToggle: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val badgeColor = when (doc.originType) {
        "DRIVE" -> cs.primary
        "WORKSPACE" -> palette.warning
        else -> cs.secondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.background)
            .border(0.75.dp, if (doc.enabled) badgeColor.copy(alpha = 0.45f) else palette.border, RoundedCornerShape(10.dp))
            .padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Switch(
            checked = doc.enabled,
            onCheckedChange = onToggle
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeColor.copy(alpha = 0.16f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = doc.originType,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (doc.enabled) palette.textPrimary else palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${doc.chunkCount} chunk(s) • ${FuzzySearchEngine.formatSize(doc.charCount.toLong())}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
        }
        IconButton(onClick = onRefresh) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Re-index ${doc.title}",
                tint = palette.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Remove ${doc.title}",
                tint = palette.error,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
