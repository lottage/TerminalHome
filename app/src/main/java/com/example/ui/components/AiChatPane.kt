package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AgentProposedAction
import com.example.ai.AiBackendMode
import com.example.ai.AiConfig
import com.example.ai.AiStreamState
import com.example.ai.AiSuiteWorkspace
import com.example.ai.AntigravityMode
import com.example.ai.AntigravityTarget
import com.example.ai.ChatMessage
import com.example.ai.ChatRole
import com.example.ai.GeminiGem
import com.example.ai.LocalApiProtocol
import com.example.ai.NotebookSource
import com.example.ai.NotebookStudioArtifact
import com.example.ai.PodcastLine
import com.example.ai.VoicePlaybackState
import com.example.domain.FsEntry
import com.example.ai.AiStackSnapshot
import com.example.ai.StackTargetMode
import com.example.ui.theme.LocalTerminalPalette
import com.example.viewmodel.GoogleAccountState

@Composable
fun AiChatPane(
    aiConfig: AiConfig,
    googleAccount: GoogleAccountState,
    messages: List<ChatMessage>,
    streamState: AiStreamState,
    voiceState: VoicePlaybackState,
    notebookSources: List<NotebookSource>,
    workspaceTextFiles: List<FsEntry>,
    pendingImage: Pair<String, Bitmap>?,
    pendingFileAttachment: Pair<String, String>?,
    isImageGenMode: Boolean,
    ragEnabledCount: Int,
    downloadedModelCount: Int,
    onOpenSharedRag: () -> Unit,
    onOpenHuggingFacePortal: () -> Unit,
    onSignInGoogle: () -> Unit,
    onSelectWorkspace: (AiSuiteWorkspace) -> Unit,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onToggleImageGenMode: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onRequestPickImage: () -> Unit,
    onRequestPickFileAttachment: () -> Unit,
    onClearAttachments: () -> Unit,
    onAddNotebookWorkspaceFile: (FsEntry) -> Unit,
    onRequestPickNotebookDoc: () -> Unit,
    onAddNotebookUrl: (String) -> Unit,
    onAddNotebookNote: (String, String) -> Unit,
    onToggleNotebookSource: (String) -> Unit,
    onRemoveNotebookSource: (String) -> Unit,
    onGenerateNotebookStudio: (NotebookStudioArtifact) -> Unit,
    onSendPrompt: (String) -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onPlayPodcast: (String, List<PodcastLine>) -> Unit,
    onStopVoice: () -> Unit,
    onSaveGeneratedImage: (Bitmap) -> Unit,
    onSaveArtifactToWorkspace: (String, String) -> Unit,
    onApproveAgentAction: (String, AgentProposedAction) -> Unit,
    onRejectAgentAction: (String, AgentProposedAction) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier,
    stackSnapshot: AiStackSnapshot = AiStackSnapshot(),
    watchSyncStatus: String? = null,
    onProbeStack: () -> Unit = {},
    onSyncWatchNow: () -> Unit = {},
    onSendWatchPing: () -> Unit = {},
    onOpenCockpit: () -> Unit = {},
    onOpenGroveAgents: () -> Unit = {},
    onRespondApproval: (String, Boolean) -> Unit = { _, _ -> }
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var promptDraft by remember { mutableStateOf("") }
    var showAddSourceDialog by remember { mutableStateOf(false) }
    var showWatchHudInChat by remember { mutableStateOf(true) }

    val workspaceConversation = remember(messages, aiConfig.activeWorkspace) {
        messages.filter { it.role != ChatRole.SYSTEM && it.workspace == aiConfig.activeWorkspace }
    }

    LaunchedEffect(workspaceConversation.size, streamState) {
        val target = (workspaceConversation.size + if (streamState !is AiStreamState.Idle) 1 else 0) - 1
        if (target >= 0) {
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // 1. Modern Segmented AI Suite Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.background)
                    .border(0.75.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                SuiteModeTab(
                    label = "Gemini",
                    icon = Icons.Filled.AutoAwesome,
                    selected = aiConfig.activeWorkspace == AiSuiteWorkspace.GEMINI,
                    testTag = "ai_suite_gemini",
                    onClick = { onSelectWorkspace(AiSuiteWorkspace.GEMINI) },
                    modifier = Modifier.weight(1f)
                )
                SuiteModeTab(
                    label = "NB-LM",
                    icon = Icons.Filled.MenuBook,
                    selected = aiConfig.activeWorkspace == AiSuiteWorkspace.NOTEBOOK_LM,
                    testTag = "ai_suite_notebooklm",
                    onClick = { onSelectWorkspace(AiSuiteWorkspace.NOTEBOOK_LM) },
                    modifier = Modifier.weight(1f)
                )
                SuiteModeTab(
                    label = "Agent",
                    icon = Icons.Filled.RocketLaunch,
                    selected = aiConfig.activeWorkspace == AiSuiteWorkspace.ANTIGRAVITY,
                    testTag = "ai_suite_antigravity",
                    onClick = { onSelectWorkspace(AiSuiteWorkspace.ANTIGRAVITY) },
                    modifier = Modifier.weight(1f)
                )
                SuiteModeTab(
                    label = "Stack",
                    icon = Icons.Filled.AutoAwesome,
                    selected = aiConfig.activeWorkspace == AiSuiteWorkspace.STACK,
                    testTag = "ai_suite_stack",
                    onClick = { onSelectWorkspace(AiSuiteWorkspace.STACK) },
                    modifier = Modifier.weight(1f)
                )
            }
            IconButton(
                onClick = onOpenAiSettings,
                modifier = Modifier.testTag("ai_suite_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Open AI Suite settings",
                    tint = cs.primary
                )
            }
            IconButton(
                onClick = onClearChat,
                modifier = Modifier.testTag("ai_clear_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = "Clear AI session",
                    tint = palette.textMuted
                )
            }
        }

        // 2. Clean Model + Google SSO Quota Telemetry Pill Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated.copy(alpha = 0.75f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val isStackWorkspace = aiConfig.activeWorkspace == AiSuiteWorkspace.STACK
            val sc = aiConfig.stackConfig
            val engineSummary = when {
                isStackWorkspace -> {
                    if (!sc.isConfigured()) {
                        "AI Stack • Set Tailscale host"
                    } else if (sc.targetMode == StackTargetMode.STONESAGE_AGENT) {
                        "StoneSage: ${sc.stoneSageAgentId.ifBlank { "computer" }}"
                    } else {
                        "Lodestone: ${sc.lodestoneRole.ifBlank { "coordinator" }}"
                    }
                }
                aiConfig.mode == AiBackendMode.CLOUD_GEMINI -> {
                    "${aiConfig.geminiModel.label} • ${aiConfig.thinkingDepth.label}"
                }
                else -> {
                    val prefix = when (aiConfig.localProtocol) {
                        LocalApiProtocol.LLAMA_CPP_SERVER -> "llama.cpp"
                        LocalApiProtocol.OLLAMA_CHAT -> "Ollama"
                        LocalApiProtocol.OPENAI_COMPAT -> "Local API"
                    }
                    "$prefix: ${aiConfig.localModel.ifBlank { "local" }}"
                }
            }
            val badgeAccent = when {
                isStackWorkspace -> cs.secondary
                aiConfig.mode == AiBackendMode.CLOUD_GEMINI -> cs.primary
                else -> cs.secondary
            }
            val badgeText = when {
                isStackWorkspace -> "STACK"
                aiConfig.mode == AiBackendMode.CLOUD_GEMINI -> "CLOUD"
                else -> "LOCAL"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeAccent.copy(alpha = 0.15f))
                        .border(
                            0.75.dp,
                            badgeAccent.copy(alpha = 0.6f),
                            RoundedCornerShape(999.dp)
                        )
                        .clickable {
                            if (isStackWorkspace) {
                                val nextTarget = if (sc.targetMode == StackTargetMode.STONESAGE_AGENT) {
                                    StackTargetMode.LODESTONE_GATEWAY
                                } else {
                                    StackTargetMode.STONESAGE_AGENT
                                }
                                onUpdateAiConfig(aiConfig.copy(stackConfig = sc.copy(targetMode = nextTarget)))
                            } else {
                                val next = if (aiConfig.mode == AiBackendMode.CLOUD_GEMINI) {
                                    AiBackendMode.LOCAL_API
                                } else {
                                    AiBackendMode.CLOUD_GEMINI
                                }
                                onUpdateAiConfig(aiConfig.copy(mode = next))
                            }
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                        .testTag("ai_quick_backend_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = engineSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeAccent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenAiSettings)
                )
            }
            // Hugging Face GGUF Portal Pill
            Row(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (downloadedModelCount > 0) cs.primary.copy(alpha = 0.14f) else palette.background)
                    .border(
                        0.75.dp,
                        if (downloadedModelCount > 0) cs.primary.copy(alpha = 0.5f) else palette.border,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable(onClick = onOpenHuggingFacePortal)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("ai_hf_portal_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDownload,
                    contentDescription = "Open Hugging Face GGUF Model Portal",
                    tint = if (downloadedModelCount > 0) cs.primary else palette.textMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (downloadedModelCount > 0) "HF • $downloadedModelCount" else "HF",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (downloadedModelCount > 0) cs.primary else palette.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            // Shared RAG Knowledge Base Pill (Phone / Google Drive / Workspace)
            val ragActive = aiConfig.sharedRagEnabled && ragEnabledCount > 0
            Row(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (ragActive) cs.secondary.copy(alpha = 0.16f) else palette.background)
                    .border(
                        0.75.dp,
                        if (ragActive) cs.secondary.copy(alpha = 0.55f) else palette.border,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable(onClick = onOpenSharedRag)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("ai_shared_rag_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.LibraryBooks,
                    contentDescription = "Open Shared RAG Knowledge Base",
                    tint = if (ragActive) cs.secondary else palette.textMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = when {
                        !aiConfig.sharedRagEnabled -> "RAG Off"
                        ragEnabledCount > 0 -> "RAG • $ragEnabledCount"
                        else -> "+ RAG"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ragActive) cs.secondary else palette.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            // Compact Google SSO / Quota Pill
            if (googleAccount.isSignedIn) {
                val prof = googleAccount.usageProfile
                val quotaText = if (prof != null) "${prof.requestsToday}/${prof.dailyRequestLimit} today" else googleAccount.displayName.take(12)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(cs.primary.copy(alpha = 0.14f))
                        .border(0.75.dp, cs.primary.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenAiSettings)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("ai_quota_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = "Google Account Quota",
                        tint = cs.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = quotaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.background)
                        .border(0.75.dp, palette.border, RoundedCornerShape(999.dp))
                        .clickable(enabled = !googleAccount.isSigningIn, onClick = onSignInGoogle)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("ai_header_google_signin"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = "Sign in with Google",
                        tint = palette.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (googleAccount.isSigningIn) "Signing in..." else "Google Sign-In",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 3. Live Voice / Audio Overview Playback Banner (when active)
        if (voiceState.isPlaying) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cs.primary.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = "Voice playing",
                        tint = cs.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (voiceState.totalLines > 1) {
                            "Audio Overview • ${voiceState.currentSpeaker} (${voiceState.currentLineIndex + 1}/${voiceState.totalLines})"
                        } else {
                            "Speaking reply..."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onStopVoice) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop voice", tint = palette.error, modifier = Modifier.size(18.dp))
                }
            }
        }

        // 4. Workspace-Specific Pill Strip
        when (aiConfig.activeWorkspace) {
            AiSuiteWorkspace.GEMINI -> {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = 0.55f))
                        .padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "toggle_imagine") {
                        CompactSuitePill(
                            label = if (isImageGenMode) "Imagine • ON" else "Imagine",
                            selected = isImageGenMode,
                            accentWarning = true,
                            onClick = onToggleImageGenMode
                        )
                    }
                    item(key = "toggle_canvas") {
                        CompactSuitePill(
                            label = if (aiConfig.canvasMode) "Canvas • ON" else "Canvas",
                            selected = aiConfig.canvasMode,
                            onClick = { onUpdateAiConfig(aiConfig.copy(canvasMode = !aiConfig.canvasMode)) }
                        )
                    }
                    items(GeminiGem.entries, key = { "gem_${it.name}" }) { gem ->
                        CompactSuitePill(
                            label = gem.label,
                            selected = aiConfig.activeGem == gem,
                            onClick = { onUpdateAiConfig(aiConfig.copy(activeGem = gem)) }
                        )
                    }
                }
            }

            AiSuiteWorkspace.NOTEBOOK_LM -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = 0.55f))
                        .padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = "nb_add_source") {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(cs.primary.copy(alpha = 0.16f))
                                    .border(1.dp, cs.primary, RoundedCornerShape(999.dp))
                                    .clickable { showAddSourceDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("nb_add_source_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add source", tint = cs.primary, modifier = Modifier.size(14.dp))
                                Text("Add Source", style = MaterialTheme.typography.labelSmall, color = cs.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                        items(notebookSources, key = { it.id }) { src ->
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (src.enabled) cs.secondary.copy(alpha = 0.15f) else palette.background)
                                    .border(1.dp, if (src.enabled) cs.secondary else palette.border, RoundedCornerShape(999.dp))
                                    .clickable { onToggleNotebookSource(src.id) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${src.kind.badge}: ${src.title.take(18)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (src.enabled) cs.secondary else palette.textMuted,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove ${src.title}",
                                    tint = palette.textMuted,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveNotebookSource(src.id) }
                                )
                            }
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(NotebookStudioArtifact.entries, key = { it.name }) { artifact ->
                            CompactSuitePill(
                                label = artifact.label,
                                selected = artifact == NotebookStudioArtifact.AUDIO_OVERVIEW,
                                accentWarning = artifact == NotebookStudioArtifact.AUDIO_OVERVIEW,
                                onClick = { onGenerateNotebookStudio(artifact) }
                            )
                        }
                    }
                }
            }

            AiSuiteWorkspace.ANTIGRAVITY -> {
                val targetPillLabel = when (aiConfig.antigravityTarget) {
                    AntigravityTarget.LOCAL_WORKSPACE -> "Target: Local"
                    AntigravityTarget.GITHUB_REPO -> {
                        val shortRepo = aiConfig.githubRepo.substringAfter('/').ifBlank { "Connect" }
                        val branch = aiConfig.githubBranch.ifBlank { "main" }
                        "GH: $shortRepo@$branch"
                    }
                    AntigravityTarget.NETWORK_WEBDAV -> "WebDAV Drive"
                    AntigravityTarget.MOUNTED_SAF -> "SAF: /mnt/${aiConfig.antigravitySafDisplayName.ifBlank { "Pick" }}"
                }
                val isRemote = aiConfig.antigravityTarget != AntigravityTarget.LOCAL_WORKSPACE
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = 0.55f))
                        .padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "ag_target_pill") {
                        CompactSuitePill(
                            label = targetPillLabel,
                            selected = isRemote,
                            accentWarning = false,
                            onClick = onOpenAiSettings
                        )
                    }
                    item(key = "ag_mode_toggle") {
                        val isPlan = aiConfig.antigravityMode == AntigravityMode.PLANNING
                        CompactSuitePill(
                            label = if (isPlan) "Planning Mode" else "Fast Mode",
                            selected = true,
                            accentWarning = isPlan,
                            onClick = {
                                val next = if (isPlan) AntigravityMode.FAST else AntigravityMode.PLANNING
                                onUpdateAiConfig(aiConfig.copy(antigravityMode = next))
                            }
                        )
                    }
                    item(key = "ag_audit") {
                        CompactSuitePill(
                            label = if (isRemote) "Inspect Repo/Drive" else "Audit ~/workspace",
                            selected = false,
                            onClick = { onSendPrompt("Inspect my active workspace files, summarize the current project state, and propose next steps.") }
                        )
                    }
                    item(key = "ag_plan") {
                        CompactSuitePill(
                            label = "Write Spec Plan",
                            selected = false,
                            onClick = { onSendPrompt("Draft a clean implementation plan in artifacts/architecture_plan.md based on the active workspace.") }
                        )
                    }
                    item(key = "ag_script") {
                        CompactSuitePill(
                            label = "New Dev Script",
                            selected = false,
                            onClick = { onSendPrompt("Create a useful developer workflow script in scripts/dev_ops.sh for this workspace.") }
                        )
                    }
                }
            }

            AiSuiteWorkspace.STACK -> {
                val sc = aiConfig.stackConfig
                val isStoneSage = sc.targetMode == StackTargetMode.STONESAGE_AGENT
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = 0.55f))
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = "stk_target") {
                            CompactSuitePill(
                                label = if (isStoneSage) "StoneSage: ${sc.stoneSageAgentId.ifBlank { "computer" }}" else "Lodestone: ${sc.lodestoneRole.ifBlank { "coordinator" }}",
                                selected = true,
                                accentWarning = !sc.isConfigured(),
                                onClick = {
                                    val next = if (isStoneSage) StackTargetMode.LODESTONE_GATEWAY else StackTargetMode.STONESAGE_AGENT
                                    onUpdateAiConfig(aiConfig.copy(stackConfig = sc.copy(targetMode = next)))
                                }
                            )
                        }
                        item(key = "stk_grove_souls") {
                            val soulCount = stackSnapshot.groveResidents.size
                            val askCount = stackSnapshot.groveApprovals.size
                            val pillLabel = buildString {
                                append(if (soulCount > 0) "Souls ($soulCount)" else "Grove Souls")
                                if (askCount > 0) append(" !$askCount")
                            }
                            CompactSuitePill(
                                label = pillLabel,
                                selected = soulCount > 0 || askCount > 0,
                                accentWarning = askCount > 0,
                                onClick = onOpenGroveAgents
                            )
                        }
                        item(key = "stk_watch_toggle") {
                            CompactSuitePill(
                                label = if (showWatchHudInChat) "Watch HUD: ON" else "Watch HUD",
                                selected = showWatchHudInChat,
                                onClick = { showWatchHudInChat = !showWatchHudInChat }
                            )
                        }
                        item(key = "stk_probe") {
                            CompactSuitePill(
                                label = if (stackSnapshot.isReachable) "Stack OK (${stackSnapshot.activeAgentCount}A)" else "Probe Stack",
                                selected = stackSnapshot.isReachable,
                                onClick = onProbeStack
                            )
                        }
                        item(key = "stk_cockpit") {
                            CompactSuitePill(
                                label = "Cockpit",
                                selected = false,
                                onClick = onOpenCockpit
                            )
                        }
                        item(key = "stk_cfg") {
                            CompactSuitePill(
                                label = "Tailscale Cfg",
                                selected = false,
                                onClick = onOpenAiSettings
                            )
                        }
                    }
                    if (showWatchHudInChat) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            WatchFaceHudCard(
                                snapshot = stackSnapshot,
                                watchSyncStatus = watchSyncStatus,
                                onSyncWatchNow = onSyncWatchNow,
                                onSendTestAlert = onSendWatchPing,
                                onOpenGroveAgents = onOpenGroveAgents
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = palette.border.copy(alpha = 0.7f), thickness = 0.75.dp)

        // 5. Chat Stream OR Modern Empty Workspace Welcome Hero
        if (workspaceConversation.isEmpty() && streamState is AiStreamState.Idle) {
            AiWorkspaceWelcomeHero(
                workspace = aiConfig.activeWorkspace,
                googleAccount = googleAccount,
                notebookSourceCount = notebookSources.count { it.enabled },
                onSignInGoogle = onSignInGoogle,
                onAddNotebookSource = { showAddSourceDialog = true },
                onPickStarterPrompt = { prompt -> onSendPrompt(prompt) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(workspaceConversation, key = { it.id }) { msg ->
                    AiSuiteMessageCard(
                        message = msg,
                        voiceState = voiceState,
                        onCopy = { text -> clipboard.setText(AnnotatedString(text)) },
                        onSpeakMessage = onSpeakMessage,
                        onPlayPodcast = onPlayPodcast,
                        onStopVoice = onStopVoice,
                        onSaveGeneratedImage = onSaveGeneratedImage,
                        onSaveArtifactToWorkspace = onSaveArtifactToWorkspace,
                        onApproveAgentAction = onApproveAgentAction,
                        onRejectAgentAction = onRejectAgentAction,
                        onRespondApproval = onRespondApproval
                    )
                }

                when (streamState) {
                    is AiStreamState.Loading -> {
                        item(key = "ai_loading") {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(palette.surface)
                                    .border(0.85.dp, cs.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = cs.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = streamState.statusLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted
                                )
                            }
                        }
                    }

                    is AiStreamState.Streaming -> {
                        item(key = "ai_streaming") {
                            AiSuiteMessageCard(
                                message = ChatMessage(
                                    id = "streaming",
                                    role = ChatRole.ASSISTANT,
                                    content = "${streamState.partialText} ▌",
                                    backendTag = aiConfig.activeWorkspace.badge,
                                    workspace = aiConfig.activeWorkspace
                                ),
                                voiceState = voiceState,
                                onCopy = { text -> clipboard.setText(AnnotatedString(text)) },
                                onSpeakMessage = { _, _ -> },
                                onPlayPodcast = { _, _ -> },
                                onStopVoice = onStopVoice,
                                onSaveGeneratedImage = {},
                                onSaveArtifactToWorkspace = { _, _ -> },
                                onApproveAgentAction = { _, _ -> },
                                onRejectAgentAction = { _, _ -> }
                            )
                        }
                    }

                    is AiStreamState.Error -> {
                        item(key = "ai_error") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.error.copy(alpha = 0.14f))
                                    .border(1.dp, palette.error.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = streamState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.error
                                )
                            }
                        }
                    }

                    AiStreamState.Idle -> Unit
                }
            }
        }

        // 6. Pending Multimodal Attachment Preview Strip
        if (pendingImage != null || pendingFileAttachment != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(0.75.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingImage != null) {
                    Image(
                        bitmap = pendingImage.second.asImageBitmap(),
                        contentDescription = pendingImage.first,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Text(
                        text = if (isImageGenMode) "Edit image: ${pendingImage.first}" else "Vision: ${pendingImage.first}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (pendingFileAttachment != null) {
                    Icon(Icons.Filled.Code, contentDescription = "Attached file", tint = cs.secondary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "File: ${pendingFileAttachment.first} (${pendingFileAttachment.second.length} chars)",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.secondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClearAttachments) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear attachment", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        // 7. Modern Floating Pill Composer
        val busy = streamState is AiStreamState.Loading || streamState is AiStreamState.Streaming
        val canSend = !busy && promptDraft.isNotBlank()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.surfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (promptDraft.isNotBlank()) cs.primary.copy(alpha = 0.65f) else palette.border,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (aiConfig.activeWorkspace == AiSuiteWorkspace.GEMINI) {
                    IconButton(
                        onClick = onRequestPickImage,
                        modifier = Modifier.testTag("ai_attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = "Attach photo for Gemini Vision or editing",
                            tint = if (pendingImage != null) cs.primary else palette.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestPickFileAttachment,
                        modifier = Modifier.testTag("ai_attach_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachFile,
                            contentDescription = "Attach document to Gemini prompt",
                            tint = if (pendingFileAttachment != null) cs.secondary else palette.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else if (aiConfig.activeWorkspace == AiSuiteWorkspace.NOTEBOOK_LM) {
                    IconButton(
                        onClick = { showAddSourceDialog = true },
                        modifier = Modifier.testTag("nb_composer_add_source")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add NotebookLM source",
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(10.dp))
                    Icon(
                        imageVector = Icons.Filled.RocketLaunch,
                        contentDescription = "Antigravity Agent prompt",
                        tint = palette.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (promptDraft.isEmpty()) {
                        val hint = when {
                            aiConfig.activeWorkspace == AiSuiteWorkspace.GEMINI && isImageGenMode ->
                                if (pendingImage != null) "Describe image edit..." else "Imagine an image..."
                            aiConfig.activeWorkspace == AiSuiteWorkspace.NOTEBOOK_LM ->
                                "Ask across ${notebookSources.count { it.enabled }} sources..."
                            aiConfig.activeWorkspace == AiSuiteWorkspace.ANTIGRAVITY -> when (aiConfig.antigravityTarget) {
                                AntigravityTarget.LOCAL_WORKSPACE -> "Ask agent to plan or edit ~/workspace..."
                                AntigravityTarget.GITHUB_REPO -> "Plan or commit to ${aiConfig.githubRepo.ifBlank { "GitHub repo" }}..."
                                AntigravityTarget.NETWORK_WEBDAV -> "Inspect or edit WebDAV network drive..."
                                AntigravityTarget.MOUNTED_SAF -> "Inspect or edit /mnt/${aiConfig.antigravitySafDisplayName.ifBlank { "drive" }}..."
                            }
                            else -> "Message ${aiConfig.activeGem.label}..."
                        }
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textMuted.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                        cursorBrush = SolidColor(cs.primary),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (canSend) {
                                    onSendPrompt(promptDraft)
                                    promptDraft = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                            .testTag("ai_input")
                    )
                }

                IconButton(
                    onClick = {
                        if (canSend) {
                            onSendPrompt(promptDraft)
                            promptDraft = ""
                        }
                    },
                    enabled = canSend,
                    modifier = Modifier.testTag("ai_send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (canSend) cs.primary else palette.border.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send AI prompt",
                            tint = if (canSend) cs.onPrimary else palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddSourceDialog) {
        NotebookAddSourceDialog(
            workspaceFiles = workspaceTextFiles,
            onAddWorkspaceFile = onAddNotebookWorkspaceFile,
            onPickAndroidDoc = onRequestPickNotebookDoc,
            onAddUrlSource = onAddNotebookUrl,
            onAddPastedNote = onAddNotebookNote,
            onDismiss = { showAddSourceDialog = false }
        )
    }
}

@Composable
private fun AiWorkspaceWelcomeHero(
    workspace: AiSuiteWorkspace,
    googleAccount: GoogleAccountState,
    notebookSourceCount: Int,
    onSignInGoogle: () -> Unit,
    onAddNotebookSource: () -> Unit,
    onPickStarterPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    val (icon, accent, title, subtitle, starters) = when (workspace) {
        AiSuiteWorkspace.GEMINI -> Quintuple(
            Icons.Filled.AutoAwesome,
            cs.primary,
            "Gemini AI Suite",
            "Multimodal reasoning, Gems personas, Canvas artifacts, and Nano Banana image generation.",
            listOf(
                "Explain coroutine structured concurrency in Kotlin" to "Architecture",
                "Write a clean bash deploy script with dry-run flags" to "DevOps",
                "Compare SQLite WAL mode vs PostgreSQL MVCC" to "Systems",
                "Help me debug a flaky REST API retry loop" to "Debugging"
            )
        )
        AiSuiteWorkspace.NOTEBOOK_LM -> Quintuple(
            Icons.Filled.MenuBook,
            cs.secondary,
            "NotebookLM Studio",
            if (notebookSourceCount > 0) {
                "$notebookSourceCount source(s) grounded and ready for Q&A, study guides, and 2-host Audio Overviews."
            } else {
                "Attach ~/workspace files, Android docs, URLs, or notes for source-grounded research & Audio Overviews."
            },
            listOf(
                "Summarize the key takeaways with source citations" to "Synthesis",
                "Highlight contradictions or gaps across my sources" to "Analysis",
                "Extract actionable engineering tasks from these docs" to "Tasks",
                "Build a concise technical glossary from my sources" to "Glossary"
            )
        )
        AiSuiteWorkspace.ANTIGRAVITY -> Quintuple(
            Icons.Filled.RocketLaunch,
            palette.warning,
            "Antigravity Agent",
            "Autonomous coding agent for local ~/workspace, GitHub repos, WebDAV network drives, and mounted SAF folders — tap Target above to sync with your laptop.",
            listOf(
                "Inspect my active workspace and summarize current files" to "Audit",
                "Draft an implementation checklist artifact for my project" to "Plan",
                "Review my code structure and propose a clean refactor" to "Refactor",
                "Create or update README.md with setup instructions" to "Docs"
            )
        )
        AiSuiteWorkspace.STACK -> Quintuple(
            Icons.Filled.AutoAwesome,
            cs.secondary,
            "AI Stack + Watch HUD",
            "Talk directly to StoneSage Computer (Hearth smart home + approval loop), Lodestone Gateway roles, Grove residents, and sync real-time alerts to your Garmin watch over Tailscale.",
            listOf(
                "Who is home right now and are all doors locked?" to "Hearth",
                "Summarize the latest Grove resident board posts" to "Grove",
                "Check house status and active Home Assistant scenes" to "Status",
                "Give me a quick system brief from the coordinator" to "Lodestone"
            )
        )
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }
        }

        // Google SSO prompt card when signed out
        if (!googleAccount.isSignedIn) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(0.85.dp, cs.primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable(enabled = !googleAccount.isSigningIn, onClick = onSignInGoogle)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("ai_welcome_google_signin"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = "Google Sign-In",
                        tint = cs.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (googleAccount.isSigningIn) "Signing in with Google..." else "Sign in with Google",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Track your personal daily Gemini usage & custom quota cap",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }
            }
        }

        if (workspace == AiSuiteWorkspace.NOTEBOOK_LM && notebookSourceCount == 0) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.secondary.copy(alpha = 0.12f))
                        .border(1.dp, cs.secondary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onAddNotebookSource)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add first source", tint = cs.secondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Add your first NotebookLM source",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.secondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2x2 Modern Starter Prompt Cards
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                starters.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { (promptText, tag) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surface)
                                    .border(0.75.dp, palette.border, RoundedCornerShape(14.dp))
                                    .clickable { onPickStarterPrompt(promptText) }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = tag.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = promptText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

@Composable
private fun SuiteModeTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.18f) else palette.background)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) cs.primary else palette.textMuted,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) cs.primary else palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactSuitePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentWarning: Boolean = false
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val accent = if (accentWarning) palette.warning else cs.primary
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else palette.background)
            .border(0.85.dp, if (selected) accent else palette.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
