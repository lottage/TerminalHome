package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AgentActionStatus
import com.example.ai.AgentActionType
import com.example.ai.AgentProposedAction
import com.example.ai.AiSuiteWorkspace
import com.example.ai.ChatMessage
import com.example.ai.ChatRole
import com.example.ai.PodcastLine
import com.example.ai.VoicePlaybackState
import com.example.domain.FsEntry
import com.example.ui.theme.LocalTerminalPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSuiteMessageCard(
    message: ChatMessage,
    voiceState: VoicePlaybackState,
    onCopy: (String) -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onPlayPodcast: (String, List<PodcastLine>) -> Unit,
    onStopVoice: () -> Unit,
    onSaveGeneratedImage: (Bitmap) -> Unit,
    onSaveArtifactToWorkspace: (String, String) -> Unit,
    onApproveAgentAction: (String, AgentProposedAction) -> Unit,
    onRejectAgentAction: (String, AgentProposedAction) -> Unit,
    onRespondApproval: (String, Boolean) -> Unit = { _, _ -> }
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val isSpeakingThis = voiceState.isPlaying && voiceState.activeMessageId == message.id

    when (message.role) {
        ChatRole.SYSTEM -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface.copy(alpha = 0.65f))
                        .border(0.75.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        ChatRole.USER -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = 40.dp)
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                        .background(cs.primary.copy(alpha = 0.16f))
                        .border(
                            width = 0.85.dp,
                            color = cs.primary.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (message.attachedImage != null) {
                        Image(
                            bitmap = message.attachedImage.asImageBitmap(),
                            contentDescription = message.attachedLabel ?: "Attached image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .height(130.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
                        )
                    } else if (!message.attachedLabel.isNullOrBlank()) {
                        Text(
                            text = "Attached: ${message.attachedLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (message.content.isNotBlank()) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = palette.textPrimary
                        )
                    }
                }
            }
        }

        ChatRole.ASSISTANT -> {
            val suiteIcon = when (message.workspace) {
                AiSuiteWorkspace.GEMINI -> Icons.Filled.AutoAwesome
                AiSuiteWorkspace.NOTEBOOK_LM -> Icons.Filled.MenuBook
                AiSuiteWorkspace.ANTIGRAVITY -> Icons.Filled.RocketLaunch
                AiSuiteWorkspace.STACK -> Icons.Filled.AutoAwesome
            }
            val suiteAccent = when (message.workspace) {
                AiSuiteWorkspace.GEMINI -> cs.primary
                AiSuiteWorkspace.NOTEBOOK_LM -> cs.secondary
                AiSuiteWorkspace.ANTIGRAVITY -> palette.warning
                AiSuiteWorkspace.STACK -> cs.secondary
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(0.75.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Assistant identity header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(suiteAccent.copy(alpha = 0.16f))
                            .border(0.75.dp, suiteAccent.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = suiteIcon,
                            contentDescription = message.workspace.label,
                            tint = suiteAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = message.workspace.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (message.backendTag.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(suiteAccent.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = message.backendTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = suiteAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Rich Markdown response body
                if (message.content.isNotBlank()) {
                    MarkdownText(
                        markdown = message.content,
                        onCopyCode = onCopy
                    )
                }

                if (message.needsApproval) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.warning.copy(alpha = 0.12f))
                            .border(0.75.dp, palette.warning.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "APPROVAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = { onRespondApproval(message.id, false) }) {
                            Text("DENY", color = palette.error)
                        }
                        OutlinedButton(onClick = { onRespondApproval(message.id, true) }) {
                            Text("APPROVE", color = cs.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Nano Banana generated image card
                if (message.generatedBitmap != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.background)
                            .border(0.75.dp, cs.primary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            bitmap = message.generatedBitmap.asImageBitmap(),
                            contentDescription = "Generated AI image",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        OutlinedButton(
                            onClick = { onSaveGeneratedImage(message.generatedBitmap) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = "Save image", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save to ~/workspace/images/")
                        }
                    }
                }

                // NotebookLM 2-Host Audio Overview Podcast Card
                if (message.podcastScript.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.background)
                            .border(0.75.dp, cs.secondary.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Audio Overview (2 Hosts)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isSpeakingThis) {
                                        "Speaking: ${voiceState.currentSpeaker} (${voiceState.currentLineIndex + 1}/${voiceState.totalLines})"
                                    } else {
                                        "${message.podcastScript.size} turns • Alex & Sam"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isSpeakingThis) onStopVoice()
                                    else onPlayPodcast(message.id, message.podcastScript)
                                },
                                modifier = Modifier.testTag("play_podcast_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeakingThis) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    contentDescription = if (isSpeakingThis) "Stop podcast" else "Play podcast",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSpeakingThis) "Stop" else "Play")
                            }
                        }
                        HorizontalDivider(color = palette.border)
                        message.podcastScript.forEachIndexed { idx, line ->
                            val activeLine = isSpeakingThis && voiceState.currentLineIndex == idx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (activeLine) cs.primary.copy(alpha = 0.14f) else palette.surface.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${line.speaker}:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (line.speaker.equals("Alex", ignoreCase = true)) cs.primary else cs.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                val md = message.podcastScript.joinToString("\n\n") { "**${it.speaker}:** ${it.text}" }
                                onSaveArtifactToWorkspace("notebook/audio_overview_${System.currentTimeMillis() % 10000}.md", md)
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Save transcript to ~/workspace")
                        }
                    }
                }

                // Canvas / Implementation Plan Artifact Card
                if (!message.canvasArtifactBody.isNullOrBlank()) {
                    val artifactTitle = message.canvasArtifactTitle ?: "artifacts/canvas_output.md"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.background)
                            .border(0.75.dp, cs.secondary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Artifact • $artifactTitle",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.secondary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onCopy(message.canvasArtifactBody) }) {
                                Text("Copy", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { onSaveArtifactToWorkspace(artifactTitle, message.canvasArtifactBody) }) {
                                Text("Save", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                            }
                        }
                        MarkdownText(
                            markdown = message.canvasArtifactBody.take(1600),
                            onCopyCode = onCopy
                        )
                    }
                }

                // Antigravity Proposed Workspace Actions (Approve / Reject / Applied)
                if (message.proposedActions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Workspace Actions (${message.proposedActions.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.warning,
                            fontWeight = FontWeight.SemiBold
                        )
                        message.proposedActions.forEach { action ->
                            AntigravityActionCard(
                                action = action,
                                onApprove = { onApproveAgentAction(message.id, action) },
                                onReject = { onRejectAgentAction(message.id, action) }
                            )
                        }
                    }
                }

                // Shared RAG Context Citations
                if (message.ragCitations.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        message.ragCitations.take(4).forEach { sourceTitle ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(cs.secondary.copy(alpha = 0.12f))
                                    .border(0.65.dp, cs.secondary.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = "RAG source $sourceTitle",
                                    tint = cs.secondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = sourceTitle.substringAfterLast('/'),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Subtle bottom action bar (Speak & Copy)
                if (message.id != "streaming") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (isSpeakingThis) onStopVoice()
                                else if (message.podcastScript.isNotEmpty()) onPlayPodcast(message.id, message.podcastScript)
                                else onSpeakMessage(message.id, message.content)
                            }
                        ) {
                            Icon(
                                imageVector = if (isSpeakingThis) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeakingThis) "Stop voice readout" else "Speak message aloud",
                                tint = if (isSpeakingThis) palette.warning else palette.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onCopy(message.content) }) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy response",
                                tint = palette.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AntigravityActionCard(
    action: AgentProposedAction,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val statusColor = when (action.status) {
        AgentActionStatus.PENDING -> palette.warning
        AgentActionStatus.APPLIED -> cs.primary
        AgentActionStatus.REJECTED -> palette.textMuted
        AgentActionStatus.FAILED -> palette.error
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(0.85.dp, statusColor.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (action.type == AgentActionType.RUN_CLI) Icons.Filled.Terminal else Icons.Filled.Description,
                    contentDescription = action.type.label,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${action.type.label}: ${action.pathOrCommand}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = action.status.name,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                fontWeight = FontWeight.Bold
            )
        }

        if (action.summary.isNotBlank() && action.summary != action.pathOrCommand) {
            Text(
                text = action.summary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        }

        if (action.content.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surface)
                    .padding(8.dp)
            ) {
                Text(
                    text = action.content.take(450) + if (action.content.length > 450) "\n..." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary
                )
            }
        }

        if (!action.executionNote.isNullOrBlank()) {
            Text(
                text = action.executionNote,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor
            )
        }

        if (action.status == AgentActionStatus.PENDING) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Reject action", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reject")
                }
                OutlinedButton(
                    onClick = onApprove,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "Approve action", tint = cs.primary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Approve", color = cs.primary)
                }
            }
        }
    }
}

@Composable
fun NotebookAddSourceDialog(
    workspaceFiles: List<FsEntry>,
    onAddWorkspaceFile: (FsEntry) -> Unit,
    onPickAndroidDoc: () -> Unit,
    onAddUrlSource: (String) -> Unit,
    onAddPastedNote: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    var modeTab by remember { mutableIntStateOf(0) }
    var urlDraft by remember { mutableStateOf("") }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("Add NotebookLM Source", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "FILES", 1 to "URL", 2 to "NOTE").forEach { (idx, label) ->
                        val sel = modeTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) cs.primary.copy(alpha = 0.16f) else palette.background)
                                .border(1.dp, if (sel) cs.primary else palette.border, RoundedCornerShape(8.dp))
                                .clickable { modeTab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) cs.primary else palette.textPrimary,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                when (modeTab) {
                    0 -> {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onPickAndroidDoc()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = "Pick Android document", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Android File (SAF)")
                        }
                        Text(
                            text = "Or pick from ~/workspace:",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                        if (workspaceFiles.isEmpty()) {
                            Text(
                                text = "No text files found in ~/workspace.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted
                            )
                        } else {
                            workspaceFiles.take(12).forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.background)
                                        .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                                        .clickable {
                                            onAddWorkspaceFile(entry)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Description, contentDescription = entry.name, tint = cs.primary, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        OutlinedTextField(
                            value = urlDraft,
                            onValueChange = { urlDraft = it },
                            label = { Text("https://docs.example.com/guide") },
                            leadingIcon = { Icon(Icons.Filled.Language, contentDescription = "URL", modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                if (urlDraft.isNotBlank()) {
                                    onAddUrlSource(urlDraft.trim())
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Fetch & Add URL Source", color = cs.primary)
                        }
                    }

                    else -> {
                        OutlinedTextField(
                            value = noteTitle,
                            onValueChange = { noteTitle = it },
                            label = { Text("Source Title") },
                            leadingIcon = { Icon(Icons.Filled.NoteAdd, contentDescription = "Note title", modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = noteBody,
                            onValueChange = { noteBody = it },
                            label = { Text("Paste docs, specs, or meeting notes") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                if (noteBody.isNotBlank()) {
                                    onAddPastedNote(noteTitle.ifBlank { "Pasted Note" }, noteBody.trim())
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Add Text Source", color = cs.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
