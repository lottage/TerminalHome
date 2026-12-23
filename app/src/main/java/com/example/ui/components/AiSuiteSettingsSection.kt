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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiBackendMode
import com.example.ai.AiConfig
import com.example.ai.AiSuiteWorkspace
import com.example.ai.AiThinkingDepth
import com.example.ai.AntigravityAutonomyPolicy
import com.example.ai.AntigravityMode
import com.example.ai.AntigravityTarget
import com.example.ai.AudioOverviewFormat
import com.example.ai.AudioOverviewLength
import com.example.ai.GeminiGem
import com.example.ai.GeminiModelTier
import com.example.ai.ImageAspectPreset
import com.example.ai.ImageGenModelTier
import com.example.ai.LocalApiProtocol
import com.example.ai.NotebookCitationStyle
import com.example.ai.AiStackSnapshot
import com.example.ai.StackTargetMode
import com.example.data.db.MountedDirEntity
import com.example.domain.GitHubRepoSummary
import com.example.ui.theme.LocalTerminalPalette
import com.example.viewmodel.GoogleAccountState

@Composable
fun AiSuiteSettingsContent(
    aiConfig: AiConfig,
    googleAccount: GoogleAccountState,
    mountedDirs: List<MountedDirEntity>,
    githubRepos: List<GitHubRepoSummary>,
    remoteWorkspaceStatus: String?,
    notebookSourceCount: Int,
    localTestStatus: String?,
    localDiscoveredModels: List<String>,
    downloadedModelCount: Int,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onUpdateDailyQuota: (Int) -> Unit,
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
    onRequestMountFolder: () -> Unit,
    onClearNotebookSources: () -> Unit,
    onClearAiChat: () -> Unit,
    stackSnapshot: AiStackSnapshot = AiStackSnapshot(),
    stackStatusMessage: String? = null,
    watchSyncStatus: String? = null,
    onProbeStack: () -> Unit = {},
    onSyncWatchNow: () -> Unit = {},
    onSendWatchPing: () -> Unit = {},
    onOpenCockpit: () -> Unit = {}
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    GoogleAccountQuotaCard(
        googleAccount = googleAccount,
        onSignInGoogle = onSignInGoogle,
        onSignOutGoogle = onSignOutGoogle,
        onUpdateDailyQuota = onUpdateDailyQuota
    )

    HorizontalDivider(color = palette.border)

    val initialTab = when {
        aiConfig.activeWorkspace == AiSuiteWorkspace.STACK -> 4
        aiConfig.mode == AiBackendMode.LOCAL_API -> 3
        aiConfig.activeWorkspace == AiSuiteWorkspace.NOTEBOOK_LM -> 1
        aiConfig.activeWorkspace == AiSuiteWorkspace.ANTIGRAVITY -> 2
        else -> 0
    }
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    // Suite Section Selector: GEMINI | NB-LM | AGENT | LOCAL | STACK
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(
            0 to "GEM",
            1 to "NB",
            2 to "AGT",
            3 to "LOC",
            4 to "STK"
        ).forEach { (idx, label) ->
            val selected = selectedTab == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) cs.primary.copy(alpha = 0.18f) else palette.background)
                    .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(6.dp))
                    .clickable { selectedTab = idx }
                    .padding(horizontal = 4.dp, vertical = 8.dp)
                    .testTag("ai_settings_tab_${label.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) cs.primary else palette.textPrimary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }

    // Active Workspace Quick Switcher
    SuiteSectionLabel("ACTIVE AI SUITE WORKSPACE")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AiSuiteWorkspace.entries.forEach { ws ->
            SuiteOptionChip(
                label = ws.badge,
                selected = aiConfig.activeWorkspace == ws,
                testTag = "ctx_suite_ws_${ws.name.lowercase()}",
                onClick = { onUpdateAiConfig(aiConfig.copy(activeWorkspace = ws)) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    HorizontalDivider(color = palette.border)

    when (selectedTab) {
        0 -> GeminiSuiteSettingsTab(
            aiConfig = aiConfig,
            onUpdateAiConfig = onUpdateAiConfig,
            onSelectAiMode = onSelectAiMode
        )

        1 -> NotebookLmSettingsTab(
            aiConfig = aiConfig,
            notebookSourceCount = notebookSourceCount,
            onUpdateAiConfig = onUpdateAiConfig,
            onClearNotebookSources = onClearNotebookSources
        )

        2 -> AntigravitySettingsTab(
            aiConfig = aiConfig,
            mountedDirs = mountedDirs,
            githubRepos = githubRepos,
            remoteWorkspaceStatus = remoteWorkspaceStatus,
            onUpdateAiConfig = onUpdateAiConfig,
            onTestGitHub = onTestGitHub,
            onLoadGitHubRepos = onLoadGitHubRepos,
            onTestWebDav = onTestWebDav,
            onSelectAntigravitySafMount = onSelectAntigravitySafMount,
            onRequestMountFolder = onRequestMountFolder
        )

        3 -> LocalApiSettingsTab(
            aiConfig = aiConfig,
            localTestStatus = localTestStatus,
            localDiscoveredModels = localDiscoveredModels,
            downloadedModelCount = downloadedModelCount,
            onUpdateAiConfig = onUpdateAiConfig,
            onSelectAiMode = onSelectAiMode,
            onUpdateLocalAiConfig = onUpdateLocalAiConfig,
            onTestLocalAi = onTestLocalAi,
            onPickGgufModel = onPickGgufModel,
            onOpenHuggingFacePortal = onOpenHuggingFacePortal
        )

        else -> AiStackSettingsTab(
            aiConfig = aiConfig,
            stackSnapshot = stackSnapshot,
            stackStatusMessage = stackStatusMessage,
            watchSyncStatus = watchSyncStatus,
            onUpdateAiConfig = onUpdateAiConfig,
            onProbeStack = onProbeStack,
            onSyncWatchNow = onSyncWatchNow,
            onSendWatchPing = onSendWatchPing,
            onOpenCockpit = onOpenCockpit
        )
    }

    HorizontalDivider(color = palette.border)
    TextButton(
        onClick = onClearAiChat,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ctx_ai_clear_session")
    ) {
        Text("CLEAR ACTIVE AI SESSION", color = palette.error)
    }
}

@Composable
private fun GoogleAccountQuotaCard(
    googleAccount: GoogleAccountState,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onUpdateDailyQuota: (Int) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(0.85.dp, if (googleAccount.isSignedIn) cs.primary.copy(alpha = 0.5f) else palette.border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SuiteSectionLabel("GOOGLE ACCOUNT & PERSONAL AI QUOTA")

        if (!googleAccount.isSignedIn) {
            Text(
                text = "Sign in with Google to track your individual daily Gemini requests and enforce a personal usage cap. Cloud Gemini runs via Firebase AI Logic project quota; use Local / Custom API to connect personal API keys.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            if (!googleAccount.errorMessage.isNullOrBlank()) {
                Text(
                    text = googleAccount.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.error
                )
            }
            Button(
                onClick = onSignInGoogle,
                enabled = !googleAccount.isSigningIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("google_sign_in_button")
            ) {
                if (googleAccount.isSigningIn) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = cs.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("SIGNING IN...")
                } else {
                    Icon(Icons.Filled.AccountCircle, contentDescription = "Google Sign-In", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("SIGN IN WITH GOOGLE")
                }
            }
        } else {
            val profile = googleAccount.usageProfile
            val usedToday = profile?.requestsToday ?: 0
            val dailyLimit = profile?.dailyRequestLimit ?: 100
            val progress = (usedToday.toFloat() / dailyLimit.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            val initial = (googleAccount.displayName.firstOrNull() ?: googleAccount.email.firstOrNull() ?: 'G').uppercaseChar()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(cs.primary.copy(alpha = 0.18f))
                        .border(1.dp, cs.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = googleAccount.displayName.ifBlank { "Google User" },
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (googleAccount.email.isNotBlank()) {
                        Text(
                            text = googleAccount.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSignOutGoogle,
                    modifier = Modifier.testTag("google_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sign Out", style = MaterialTheme.typography.labelSmall)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Today: $usedToday / $dailyLimit requests",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (progress >= 0.9f) palette.warning else cs.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Total: ${profile?.totalRequests ?: 0} • ~${profile?.totalEstimatedTokens ?: 0} tok",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (progress >= 0.9f) palette.warning else cs.primary,
                    trackColor = palette.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            Text(
                text = "Personal Daily Cap",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(25, 100, 250, 1000).forEach { cap ->
                    SuiteOptionChip(
                        label = "$cap/day",
                        selected = dailyLimit == cap,
                        testTag = "quota_cap_$cap",
                        onClick = { onUpdateDailyQuota(cap) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text(
                text = "Cloud Gemini uses the app's Firebase AI Logic quota; your Google account tracks and enforces your personal daily limit across devices. Use Local / Custom API for personal API keys.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
        }
    }
}

@Composable
private fun GeminiSuiteSettingsTab(
    aiConfig: AiConfig,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onSelectAiMode: (AiBackendMode) -> Unit
) {
    val palette = LocalTerminalPalette.current
    var customGemDraft by remember(aiConfig.customGemInstructions) {
        mutableStateOf(aiConfig.customGemInstructions)
    }

    SuiteSectionLabel("ENGINE BACKEND")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SuiteOptionChip(
            label = "Cloud Gemini",
            selected = aiConfig.mode == AiBackendMode.CLOUD_GEMINI,
            testTag = "ctx_ai_cloud",
            onClick = { onSelectAiMode(AiBackendMode.CLOUD_GEMINI) },
            modifier = Modifier.weight(1f)
        )
        SuiteOptionChip(
            label = "Local / Custom",
            selected = aiConfig.mode == AiBackendMode.LOCAL_API,
            testTag = "ctx_ai_local",
            onClick = { onSelectAiMode(AiBackendMode.LOCAL_API) },
            modifier = Modifier.weight(1f)
        )
    }

    SuiteSectionLabel("GEMINI MODEL TIER")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GeminiModelTier.entries.forEach { tier ->
            val selected = aiConfig.geminiModel == tier
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else palette.background)
                    .border(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        val safeThinking = if (!tier.supportsMinimalThinking && aiConfig.thinkingDepth == AiThinkingDepth.MINIMAL) {
                            AiThinkingDepth.LOW
                        } else aiConfig.thinkingDepth
                        onUpdateAiConfig(aiConfig.copy(geminiModel = tier, thinkingDepth = safeThinking))
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("ctx_gemini_model_${tier.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tier.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.primary else palette.textPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(
                        text = "${tier.modelId} • ${tier.subtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    SuiteSectionLabel("THINKING DEPTH")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AiThinkingDepth.entries.forEach { depth ->
            val supported = depth != AiThinkingDepth.MINIMAL || aiConfig.geminiModel.supportsMinimalThinking
            SuiteOptionChip(
                label = depth.label,
                selected = aiConfig.thinkingDepth == depth,
                enabled = supported,
                testTag = "ctx_thinking_${depth.name.lowercase()}",
                onClick = {
                    if (supported) {
                        onUpdateAiConfig(aiConfig.copy(thinkingDepth = depth))
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    SuiteSectionLabel("TEMPERATURE")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            0.2f to "Precise 0.2",
            0.7f to "Balanced 0.7",
            1.1f to "Creative 1.1"
        ).forEach { (temp, label) ->
            SuiteOptionChip(
                label = label,
                selected = kotlin.math.abs(aiConfig.temperature - temp) < 0.15f,
                testTag = "ctx_temp_${label.substringBefore(" ").lowercase()}",
                onClick = { onUpdateAiConfig(aiConfig.copy(temperature = temp)) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    HorizontalDivider(color = palette.border)
    SuiteSectionLabel("GEMS (CUSTOM PERSONAS)")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GeminiGem.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { gem ->
                    SuiteOptionChip(
                        label = gem.label,
                        selected = aiConfig.activeGem == gem,
                        testTag = "ctx_gem_${gem.name.lowercase()}",
                        onClick = { onUpdateAiConfig(aiConfig.copy(activeGem = gem)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (aiConfig.activeGem == GeminiGem.CUSTOM) {
        OutlinedTextField(
            value = customGemDraft,
            onValueChange = { customGemDraft = it },
            label = { Text("Custom Gem Instructions") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = { onUpdateAiConfig(aiConfig.copy(customGemInstructions = customGemDraft.trim())) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("SAVE CUSTOM GEM")
        }
    }

    SuiteToggleRow(
        title = "Canvas Artifact Mode",
        subtitle = "Emit clean, saveable code & document artifacts ready for ~/workspace",
        checked = aiConfig.canvasMode,
        onCheckedChange = { onUpdateAiConfig(aiConfig.copy(canvasMode = it)) }
    )

    HorizontalDivider(color = palette.border)
    SuiteSectionLabel("NANO BANANA IMAGE GENERATION")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ImageGenModelTier.entries.forEach { tier ->
            SuiteOptionChip(
                label = tier.label.removePrefix("Nano Banana "),
                selected = aiConfig.imageGenModel == tier,
                testTag = "ctx_img_model_${tier.name.lowercase()}",
                onClick = { onUpdateAiConfig(aiConfig.copy(imageGenModel = tier)) },
                modifier = Modifier.weight(1f)
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ImageAspectPreset.entries.forEach { aspect ->
            SuiteOptionChip(
                label = "Aspect ${aspect.label}",
                selected = aiConfig.imageAspectPreset == aspect,
                testTag = "ctx_img_aspect_${aspect.name.lowercase()}",
                onClick = { onUpdateAiConfig(aiConfig.copy(imageAspectPreset = aspect)) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    HorizontalDivider(color = palette.border)
    SuiteSectionLabel("VOICE READOUT (LIVE TTS)")
    SuiteToggleRow(
        title = "Auto-speak Gemini replies",
        subtitle = "Read incoming AI answers aloud via on-device Android TTS",
        checked = aiConfig.autoSpeakReplies,
        onCheckedChange = { onUpdateAiConfig(aiConfig.copy(autoSpeakReplies = it)) }
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(0.85f to "0.85x", 1.05f to "1.05x", 1.25f to "1.25x").forEach { (rate, label) ->
            SuiteOptionChip(
                label = "Speed $label",
                selected = kotlin.math.abs(aiConfig.ttsSpeechRate - rate) < 0.08f,
                testTag = "ctx_tts_rate_${label.replace(".", "_")}",
                onClick = { onUpdateAiConfig(aiConfig.copy(ttsSpeechRate = rate)) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NotebookLmSettingsTab(
    aiConfig: AiConfig,
    notebookSourceCount: Int,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onClearNotebookSources: () -> Unit
) {
    val palette = LocalTerminalPalette.current

    SuiteToggleRow(
        title = "Strict Source Grounding",
        subtitle = "Restrict answers strictly to enabled notebook sources and flag missing evidence",
        checked = aiConfig.notebookStrictGrounding,
        onCheckedChange = { onUpdateAiConfig(aiConfig.copy(notebookStrictGrounding = it)) }
    )

    SuiteSectionLabel("CITATION FORMAT")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NotebookCitationStyle.entries.forEach { style ->
            SuiteOptionChip(
                label = style.label,
                selected = aiConfig.notebookCitationStyle == style,
                testTag = "ctx_nb_cite_${style.name.lowercase()}",
                onClick = { onUpdateAiConfig(aiConfig.copy(notebookCitationStyle = style)) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    HorizontalDivider(color = palette.border)
    SuiteSectionLabel("AUDIO OVERVIEW (2-HOST PODCAST)")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AudioOverviewFormat.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { fmt ->
                    SuiteOptionChip(
                        label = fmt.label,
                        selected = aiConfig.audioOverviewFormat == fmt,
                        testTag = "ctx_nb_fmt_${fmt.name.lowercase()}",
                        onClick = { onUpdateAiConfig(aiConfig.copy(audioOverviewFormat = fmt)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    SuiteSectionLabel("AUDIO OVERVIEW LENGTH")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AudioOverviewLength.entries.forEach { len ->
            SuiteOptionChip(
                label = len.label,
                selected = aiConfig.audioOverviewLength == len,
                testTag = "ctx_nb_len_${len.name.lowercase()}",
                onClick = { onUpdateAiConfig(aiConfig.copy(audioOverviewLength = len)) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    HorizontalDivider(color = palette.border)
    Text(
        text = "Active notebook sources: $notebookSourceCount",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted
    )
    OutlinedButton(
        onClick = onClearNotebookSources,
        enabled = notebookSourceCount > 0,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("CLEAR ALL NOTEBOOK SOURCES")
    }
}

@Composable
private fun AntigravitySettingsTab(
    aiConfig: AiConfig,
    mountedDirs: List<MountedDirEntity>,
    githubRepos: List<GitHubRepoSummary>,
    remoteWorkspaceStatus: String?,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onTestGitHub: (String, String, String) -> Unit,
    onLoadGitHubRepos: (String) -> Unit,
    onTestWebDav: (String, String, String) -> Unit,
    onSelectAntigravitySafMount: (MountedDirEntity) -> Unit,
    onRequestMountFolder: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    var rulesDraft by remember(aiConfig.antigravityCustomRules) {
        mutableStateOf(aiConfig.antigravityCustomRules)
    }

    var ghTokenDraft by remember(aiConfig.githubToken) { mutableStateOf(aiConfig.githubToken) }
    var ghRepoDraft by remember(aiConfig.githubRepo) { mutableStateOf(aiConfig.githubRepo) }
    var ghBranchDraft by remember(aiConfig.githubBranch) { mutableStateOf(aiConfig.githubBranch) }
    var ghPrefixDraft by remember(aiConfig.githubCommitPrefix) { mutableStateOf(aiConfig.githubCommitPrefix) }

    var davUrlDraft by remember(aiConfig.webDavBaseUrl) { mutableStateOf(aiConfig.webDavBaseUrl) }
    var davUserDraft by remember(aiConfig.webDavUsername) { mutableStateOf(aiConfig.webDavUsername) }
    var davPassDraft by remember(aiConfig.webDavPassword) { mutableStateOf(aiConfig.webDavPassword) }

    SuiteSectionLabel("WORKSPACE TARGET (LAPTOP / DESKTOP SYNC)")
    Text(
        text = "Point Antigravity to local sandbox, a GitHub repo branch, a WebDAV network drive, or a mounted SAF folder so edits continue seamlessly on laptop/desktop.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AntigravityTarget.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { target ->
                    SuiteOptionChip(
                        label = target.label,
                        selected = aiConfig.antigravityTarget == target,
                        testTag = "ctx_ag_target_${target.name.lowercase()}",
                        onClick = { onUpdateAiConfig(aiConfig.copy(antigravityTarget = target)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Target-specific configuration card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.background)
            .border(0.85.dp, cs.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (aiConfig.antigravityTarget) {
            AntigravityTarget.LOCAL_WORKSPACE -> {
                Text(
                    text = "Local Sandbox (~/workspace)",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Files are read and written inside TermHome's private ~/workspace directory. Switch to GitHub, WebDAV, or SAF Drive above to sync directly with your laptop/desktop.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }

            AntigravityTarget.GITHUB_REPO -> {
                Text(
                    text = "GitHub Repository Sync",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Reads repo tree & code via GitHub REST API and commits approved changes directly to your branch. Token is stored strictly on-device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
                OutlinedTextField(
                    value = ghTokenDraft,
                    onValueChange = { ghTokenDraft = it },
                    label = { Text("GitHub PAT (fine-grained Contents R/W)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ctx_ag_gh_token")
                )
                OutlinedTextField(
                    value = ghRepoDraft,
                    onValueChange = { ghRepoDraft = it },
                    label = { Text("Repository (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ctx_ag_gh_repo")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = ghBranchDraft,
                        onValueChange = { ghBranchDraft = it },
                        label = { Text("Branch (e.g. mobile-dev)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ctx_ag_gh_branch")
                    )
                    OutlinedTextField(
                        value = ghPrefixDraft,
                        onValueChange = { ghPrefixDraft = it },
                        label = { Text("Commit Prefix") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onLoadGitHubRepos(ghTokenDraft) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ctx_ag_gh_load_repos")
                    ) {
                        Text("LOAD REPOS", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdateAiConfig(
                                aiConfig.copy(
                                    antigravityTarget = AntigravityTarget.GITHUB_REPO,
                                    githubToken = ghTokenDraft.trim(),
                                    githubRepo = ghRepoDraft.trim(),
                                    githubBranch = ghBranchDraft.trim().ifBlank { "main" },
                                    githubCommitPrefix = ghPrefixDraft.trim().ifBlank { "[Antigravity]" }
                                )
                            )
                            onTestGitHub(ghTokenDraft, ghRepoDraft, ghBranchDraft.ifBlank { "main" })
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ctx_ag_gh_test")
                    ) {
                        Text("TEST REPO", maxLines = 1)
                    }
                }

                Button(
                    onClick = {
                        onUpdateAiConfig(
                            aiConfig.copy(
                                antigravityTarget = AntigravityTarget.GITHUB_REPO,
                                githubToken = ghTokenDraft.trim(),
                                githubRepo = ghRepoDraft.trim(),
                                githubBranch = ghBranchDraft.trim().ifBlank { "main" },
                                githubCommitPrefix = ghPrefixDraft.trim().ifBlank { "[Antigravity]" }
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ctx_ag_gh_save")
                ) {
                    Text("SAVE GITHUB WORKSPACE")
                }

                if (githubRepos.isNotEmpty()) {
                    Text(
                        text = "RECENT REPOSITORIES (TAP TO SELECT)",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        githubRepos.take(6).forEach { repo ->
                            val isSelected = ghRepoDraft.equals(repo.fullName, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) cs.primary.copy(alpha = 0.14f) else palette.surface)
                                    .border(0.75.dp, if (isSelected) cs.primary else palette.border, RoundedCornerShape(6.dp))
                                    .clickable {
                                        ghRepoDraft = repo.fullName
                                        ghBranchDraft = repo.defaultBranch
                                        onUpdateAiConfig(
                                            aiConfig.copy(
                                                antigravityTarget = AntigravityTarget.GITHUB_REPO,
                                                githubToken = ghTokenDraft.trim(),
                                                githubRepo = repo.fullName,
                                                githubBranch = repo.defaultBranch,
                                                githubCommitPrefix = ghPrefixDraft.trim().ifBlank { "[Antigravity]" }
                                            )
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = repo.fullName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) cs.primary else palette.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${repo.defaultBranch} • ${if (repo.isPrivate) "Private" else "Public"}${if (repo.description.isNotBlank()) " • ${repo.description}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AntigravityTarget.NETWORK_WEBDAV -> {
                Text(
                    text = "Network WebDAV Drive",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Works with laptop/desktop 'rclone serve webdav', Synology/TrueNAS NAS, Nextcloud, or Caddy over LAN or Tailscale. Credentials stay on-device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
                OutlinedTextField(
                    value = davUrlDraft,
                    onValueChange = { davUrlDraft = it },
                    label = { Text("WebDAV URL (e.g. https://nas/dev or http://100.x.y.z:8080)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ctx_ag_dav_url")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = davUserDraft,
                        onValueChange = { davUserDraft = it },
                        label = { Text("Username (optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = davPassDraft,
                        onValueChange = { davPassDraft = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onUpdateAiConfig(
                                aiConfig.copy(
                                    antigravityTarget = AntigravityTarget.NETWORK_WEBDAV,
                                    webDavBaseUrl = davUrlDraft.trim(),
                                    webDavUsername = davUserDraft.trim(),
                                    webDavPassword = davPassDraft
                                )
                            )
                            onTestWebDav(davUrlDraft, davUserDraft, davPassDraft)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ctx_ag_dav_test")
                    ) {
                        Text("TEST DRIVE")
                    }
                    Button(
                        onClick = {
                            onUpdateAiConfig(
                                aiConfig.copy(
                                    antigravityTarget = AntigravityTarget.NETWORK_WEBDAV,
                                    webDavBaseUrl = davUrlDraft.trim(),
                                    webDavUsername = davUserDraft.trim(),
                                    webDavPassword = davPassDraft
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ctx_ag_dav_save")
                    ) {
                        Text("SAVE DRIVE")
                    }
                }
            }

            AntigravityTarget.MOUNTED_SAF -> {
                Text(
                    text = "Mounted SAF Drive",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Link any Android folder or cloud/SMB provider mounted via Storage Access Framework (Syncthing, Nextcloud, Google Drive, or SMB DocumentsProvider).",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
                if (mountedDirs.isEmpty()) {
                    Text(
                        text = "No folders mounted yet. Tap below to mount a synced project folder.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.warning
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        mountedDirs.forEach { dir ->
                            val active = aiConfig.antigravitySafTreeUri == dir.uriString
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) cs.primary.copy(alpha = 0.14f) else palette.surface)
                                    .border(1.dp, if (active) cs.primary else palette.border, RoundedCornerShape(8.dp))
                                    .clickable { onSelectAntigravitySafMount(dir) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "/mnt/${dir.displayName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) cs.primary else palette.textPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (active) "ACTIVE" else "SELECT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) cs.primary else palette.textMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onRequestMountFolder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ctx_ag_saf_mount")
                ) {
                    Icon(Icons.Filled.DriveFolderUpload, contentDescription = "Mount folder", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("MOUNT NEW FOLDER (SAF)")
                }
            }
        }

        if (!remoteWorkspaceStatus.isNullOrBlank()) {
            val isError = remoteWorkspaceStatus.contains("error", ignoreCase = true) ||
                remoteWorkspaceStatus.contains("failed", ignoreCase = true)
            Text(
                text = remoteWorkspaceStatus,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) palette.error else cs.primary
            )
        }
    }

    HorizontalDivider(color = palette.border)
    SuiteSectionLabel("AGENT EXECUTION MODE")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AntigravityMode.entries.forEach { mode ->
            val selected = aiConfig.antigravityMode == mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else palette.background)
                    .border(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onUpdateAiConfig(aiConfig.copy(antigravityMode = mode)) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("ctx_ag_mode_${mode.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.primary else palette.textPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(
                        text = mode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }
    }

    SuiteSectionLabel("AUTONOMY & WORKSPACE POLICY")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AntigravityAutonomyPolicy.entries.forEach { policy ->
            val selected = aiConfig.antigravityAutonomy == policy
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else palette.background)
                    .border(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onUpdateAiConfig(aiConfig.copy(antigravityAutonomy = policy)) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("ctx_ag_policy_${policy.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = policy.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.primary else palette.textPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(
                        text = policy.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }
        if (aiConfig.antigravityTarget != AntigravityTarget.LOCAL_WORKSPACE) {
            Text(
                text = "Safety guard: Remote GitHub/WebDAV/SAF writes always pause for your tap-to-approve confirmation before pushing.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
        }
    }

    SuiteToggleRow(
        title = "Auto-inject active workspace context",
        subtitle = "Give Antigravity live visibility into files from your active Local, GitHub, WebDAV, or SAF target",
        checked = aiConfig.antigravityAutoWorkspaceContext,
        onCheckedChange = { onUpdateAiConfig(aiConfig.copy(antigravityAutoWorkspaceContext = it)) }
    )

    SuiteToggleRow(
        title = "Save plan artifacts automatically",
        subtitle = "Persist generated implementation plans into local ~/workspace/artifacts/",
        checked = aiConfig.antigravityGenerateArtifacts,
        onCheckedChange = { onUpdateAiConfig(aiConfig.copy(antigravityGenerateArtifacts = it)) }
    )

    HorizontalDivider(color = palette.border)
    SuiteSectionLabel("WORKSPACE RULES (.antigravityrules)")
    OutlinedTextField(
        value = rulesDraft,
        onValueChange = { rulesDraft = it },
        label = { Text("e.g. Prefer Kotlin, keep scripts POSIX-compliant") },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedButton(
        onClick = { onUpdateAiConfig(aiConfig.copy(antigravityCustomRules = rulesDraft.trim())) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("SAVE WORKSPACE RULES")
    }
}

@Composable
private fun LocalApiSettingsTab(
    aiConfig: AiConfig,
    localTestStatus: String?,
    localDiscoveredModels: List<String>,
    downloadedModelCount: Int,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onSelectAiMode: (AiBackendMode) -> Unit,
    onUpdateLocalAiConfig: (String, String, LocalApiProtocol, String) -> Unit,
    onTestLocalAi: () -> Unit,
    onPickGgufModel: () -> Unit,
    onOpenHuggingFacePortal: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    var urlDraft by remember(aiConfig.localBaseUrl) { mutableStateOf(aiConfig.localBaseUrl) }
    var modelDraft by remember(aiConfig.localModel) { mutableStateOf(aiConfig.localModel) }
    var protocolDraft by remember(aiConfig.localProtocol) { mutableStateOf(aiConfig.localProtocol) }
    var tokenDraft by remember(aiConfig.localApiKey) { mutableStateOf(aiConfig.localApiKey) }

    SuiteSectionLabel("LOCAL / LLAMA.CPP & SELF-HOSTED MODELS")
    Text(
        text = "Run local GGUF models via llama.cpp (llama-server on this phone in Termux at 127.0.0.1:8080 or over LAN/Tailscale), Ollama, or LM Studio.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted
    )

    SuiteSectionLabel("QUICK SERVER PRESETS")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SuiteOptionChip(
                label = "llama.cpp Phone",
                selected = protocolDraft == LocalApiProtocol.LLAMA_CPP_SERVER && urlDraft.contains("127.0.0.1"),
                testTag = "preset_llamacpp_phone",
                onClick = {
                    urlDraft = "http://127.0.0.1:8080"
                    protocolDraft = LocalApiProtocol.LLAMA_CPP_SERVER
                    if (modelDraft.isBlank()) modelDraft = "local-gguf"
                    onUpdateLocalAiConfig(urlDraft, modelDraft, protocolDraft, tokenDraft)
                },
                modifier = Modifier.weight(1f)
            )
            SuiteOptionChip(
                label = "llama.cpp LAN",
                selected = protocolDraft == LocalApiProtocol.LLAMA_CPP_SERVER && !urlDraft.contains("127.0.0.1"),
                testTag = "preset_llamacpp_lan",
                onClick = {
                    urlDraft = "http://192.168.1.50:8080"
                    protocolDraft = LocalApiProtocol.LLAMA_CPP_SERVER
                    onUpdateLocalAiConfig(urlDraft, modelDraft, protocolDraft, tokenDraft)
                },
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SuiteOptionChip(
                label = "Ollama :11434",
                selected = protocolDraft == LocalApiProtocol.OLLAMA_CHAT,
                testTag = "preset_ollama",
                onClick = {
                    urlDraft = "http://127.0.0.1:11434"
                    protocolDraft = LocalApiProtocol.OLLAMA_CHAT
                    onUpdateLocalAiConfig(urlDraft, modelDraft, protocolDraft, tokenDraft)
                },
                modifier = Modifier.weight(1f)
            )
            SuiteOptionChip(
                label = "LM Studio :1234",
                selected = protocolDraft == LocalApiProtocol.OPENAI_COMPAT && urlDraft.contains(":1234"),
                testTag = "preset_lmstudio",
                onClick = {
                    urlDraft = "http://192.168.1.50:1234"
                    protocolDraft = LocalApiProtocol.OPENAI_COMPAT
                    onUpdateLocalAiConfig(urlDraft, modelDraft, protocolDraft, tokenDraft)
                },
                modifier = Modifier.weight(1f)
            )
        }
    }

    OutlinedTextField(
        value = urlDraft,
        onValueChange = { urlDraft = it },
        label = { Text("Server Base URL (e.g. http://127.0.0.1:8080)") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_api_url_input")
    )
    OutlinedTextField(
        value = modelDraft,
        onValueChange = { modelDraft = it },
        label = { Text("Model ID / Alias (e.g. qwen2.5-3b-instruct)") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_api_model_input")
    )
    OutlinedTextField(
        value = tokenDraft,
        onValueChange = { tokenDraft = it },
        label = { Text("Bearer Token / --api-key (optional)") },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    LocalApiProtocol.entries.forEach { proto ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable { protocolDraft = proto },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = protocolDraft == proto, onClick = { protocolDraft = proto })
            Text(proto.label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        }
    }

    if (protocolDraft == LocalApiProtocol.LLAMA_CPP_SERVER) {
        LlamaCppControlsSection(
            params = aiConfig.llamaCppParams,
            ggufHint = aiConfig.llamaCppGgufHint,
            downloadedModelCount = downloadedModelCount,
            onUpdateParams = { updated ->
                onUpdateAiConfig(
                    aiConfig.copy(
                        llamaCppParams = updated,
                        llamaCppMaxTokens = updated.maxTokens,
                        llamaCppTopP = updated.topP,
                        llamaCppRepeatPenalty = updated.repeatPenalty
                    )
                )
            },
            onOpenHuggingFacePortal = onOpenHuggingFacePortal,
            onPickGgufModel = onPickGgufModel
        )
    }

    if (localDiscoveredModels.isNotEmpty()) {
        SuiteSectionLabel("DISCOVERED LOCAL MODELS (TAP TO SELECT)")
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            localDiscoveredModels.take(8).forEach { m ->
                val isSelected = modelDraft.equals(m, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) cs.primary.copy(alpha = 0.16f) else palette.background)
                        .border(0.75.dp, if (isSelected) cs.primary else palette.border, RoundedCornerShape(6.dp))
                        .clickable {
                            modelDraft = m
                            onUpdateLocalAiConfig(urlDraft, m, protocolDraft, tokenDraft)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = m,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) cs.primary else palette.textPrimary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (isSelected) "ACTIVE" else "USE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) cs.primary else palette.textMuted,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (!localTestStatus.isNullOrBlank()) {
        Text(
            text = localTestStatus,
            style = MaterialTheme.typography.bodySmall,
            color = if (localTestStatus.startsWith("OK")) cs.primary else palette.warning
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = {
                onUpdateLocalAiConfig(urlDraft, modelDraft, protocolDraft, tokenDraft)
                onTestLocalAi()
            },
            modifier = Modifier
                .weight(1f)
                .testTag("local_test_discover_button")
        ) {
            Text("TEST & DISCOVER", maxLines = 1)
        }
        Button(
            onClick = {
                onUpdateLocalAiConfig(urlDraft, modelDraft, protocolDraft, tokenDraft)
                onSelectAiMode(AiBackendMode.LOCAL_API)
            },
            modifier = Modifier
                .weight(1f)
                .testTag("local_save_use_button")
        ) {
            Text("USE LOCAL", maxLines = 1)
        }
    }
}

@Composable
private fun AiStackSettingsTab(
    aiConfig: AiConfig,
    stackSnapshot: AiStackSnapshot,
    stackStatusMessage: String?,
    watchSyncStatus: String?,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onProbeStack: () -> Unit,
    onSyncWatchNow: () -> Unit,
    onSendWatchPing: () -> Unit,
    onOpenCockpit: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val sc = aiConfig.stackConfig

    var hostDraft by remember(sc.host) { mutableStateOf(sc.host) }
    var lsPortDraft by remember(sc.lodestonePort) { mutableStateOf(sc.lodestonePort.toString()) }
    var lsKeyDraft by remember(sc.lodestoneApiKey) { mutableStateOf(sc.lodestoneApiKey) }
    var lsRoleDraft by remember(sc.lodestoneRole) { mutableStateOf(sc.lodestoneRole) }
    var ssPortDraft by remember(sc.stoneSagePort) { mutableStateOf(sc.stoneSagePort.toString()) }
    var ssKeyDraft by remember(sc.stoneSageApiKey) { mutableStateOf(sc.stoneSageApiKey) }
    var ssAgentDraft by remember(sc.stoneSageAgentId) { mutableStateOf(sc.stoneSageAgentId) }
    var watchUrlDraft by remember(sc.watchBridgeUrl) { mutableStateOf(sc.watchBridgeUrl) }
    var watchTokenDraft by remember(sc.watchBridgeToken) { mutableStateOf(sc.watchBridgeToken) }

    fun saveStackDrafts(targetMode: StackTargetMode = sc.targetMode) {
        onUpdateAiConfig(
            aiConfig.copy(
                stackConfig = sc.copy(
                    host = hostDraft.trim(),
                    lodestonePort = lsPortDraft.toIntOrNull()?.coerceIn(1, 65535) ?: 8000,
                    lodestoneApiKey = lsKeyDraft.trim(),
                    lodestoneRole = lsRoleDraft.trim().ifBlank { "coordinator" },
                    stoneSagePort = ssPortDraft.toIntOrNull()?.coerceIn(1, 65535) ?: 8888,
                    stoneSageApiKey = ssKeyDraft.trim(),
                    stoneSageAgentId = ssAgentDraft.trim().ifBlank { "courage-computer" },
                    targetMode = targetMode,
                    watchBridgeUrl = watchUrlDraft.trim(),
                    watchBridgeToken = watchTokenDraft.trim()
                )
            )
        )
    }

    SuiteSectionLabel("SELF-HOSTED AI STACK (TAILSCALE / LAN)")
    Text(
        text = "Connect directly to Lodestone (:8000), StoneSage + Hearth/Grove (:8888), and your Garmin Instinct 2 WatchBridge over Tailscale.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textMuted
    )

    OutlinedTextField(
        value = hostDraft,
        onValueChange = { hostDraft = it },
        label = { Text("Tailscale IP / MagicDNS Host (e.g. 100.x.y.z)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    SuiteSectionLabel("CHAT TARGET MODE")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StackTargetMode.entries.forEach { mode ->
            SuiteOptionChip(
                label = mode.label,
                selected = sc.targetMode == mode,
                testTag = "stack_mode_${mode.name.lowercase()}",
                onClick = { saveStackDrafts(mode) },
                modifier = Modifier.weight(1f)
            )
        }
    }

    SuiteSectionLabel("LODESTONE GATEWAY (LAYER 0)")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            value = lsPortDraft,
            onValueChange = { lsPortDraft = it.filter { ch -> ch.isDigit() } },
            label = { Text("Port") },
            singleLine = true,
            modifier = Modifier.weight(0.35f)
        )
        OutlinedTextField(
            value = lsRoleDraft,
            onValueChange = { lsRoleDraft = it },
            label = { Text("Role (coordinator/worker/vision)") },
            singleLine = true,
            modifier = Modifier.weight(0.65f)
        )
    }
    OutlinedTextField(
        value = lsKeyDraft,
        onValueChange = { lsKeyDraft = it },
        label = { Text("LODESTONE_API_KEY (Bearer)") },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    SuiteSectionLabel("STONESAGE + HEARTH / GROVE (LAYERS 1–2)")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            value = ssPortDraft,
            onValueChange = { ssPortDraft = it.filter { ch -> ch.isDigit() } },
            label = { Text("Port") },
            singleLine = true,
            modifier = Modifier.weight(0.35f)
        )
        OutlinedTextField(
            value = ssAgentDraft,
            onValueChange = { ssAgentDraft = it },
            label = { Text("Agent ID (courage-computer)") },
            singleLine = true,
            modifier = Modifier.weight(0.65f)
        )
    }
    OutlinedTextField(
        value = ssKeyDraft,
        onValueChange = { ssKeyDraft = it },
        label = { Text("STONESAGE_API_KEY (Bearer)") },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    SuiteToggleRow(
        title = "Inject Shared RAG into StoneSage user prompt",
        subtitle = "StoneSage strips system messages to preserve agent souls; attach phone RAG excerpts to the user turn instead.",
        checked = sc.injectRagIntoUserPrompt,
        onCheckedChange = {
            onUpdateAiConfig(aiConfig.copy(stackConfig = sc.copy(injectRagIntoUserPrompt = it)))
        }
    )

    HorizontalDivider(color = palette.border)
    SuiteSectionLabel("GARMIN WATCH BRIDGE & REAL-TIME ALERTS")
    OutlinedTextField(
        value = watchUrlDraft,
        onValueChange = { watchUrlDraft = it },
        label = { Text("WatchBridge URL (e.g. http://100.x.y.z:8765)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = watchTokenDraft,
        onValueChange = { watchTokenDraft = it },
        label = { Text("WatchBridge Bearer Token") },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    SuiteToggleRow(
        title = "Mirror real-time alerts to Watch",
        subtitle = "Emit condensed high-priority Android notifications (mirrored to Garmin Connect / Wear OS).",
        checked = sc.watchMirrorNotifications,
        onCheckedChange = {
            onUpdateAiConfig(aiConfig.copy(stackConfig = sc.copy(watchMirrorNotifications = it)))
        }
    )
    SuiteToggleRow(
        title = "Background Stack & WatchFace polling",
        subtitle = "Keep live active-agent count, tps, and Telemetry HUD badge synced every 30s.",
        checked = sc.watchPollEnabled,
        onCheckedChange = {
            onUpdateAiConfig(aiConfig.copy(stackConfig = sc.copy(watchPollEnabled = it)))
        }
    )

    WatchFaceHudCard(
        snapshot = stackSnapshot,
        watchSyncStatus = watchSyncStatus,
        onSyncWatchNow = {
            saveStackDrafts()
            onSyncWatchNow()
        },
        onSendTestAlert = {
            saveStackDrafts()
            onSendWatchPing()
        }
    )

    if (!stackStatusMessage.isNullOrBlank()) {
        Text(
            text = stackStatusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = if (stackStatusMessage.startsWith("OK")) cs.primary else palette.warning
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = {
                saveStackDrafts()
                onProbeStack()
            },
            modifier = Modifier
                .weight(1f)
                .testTag("stack_probe_button")
        ) {
            Text("PROBE STACK", maxLines = 1)
        }
        Button(
            onClick = {
                onUpdateAiConfig(
                    aiConfig.copy(
                        activeWorkspace = AiSuiteWorkspace.STACK,
                        stackConfig = sc.copy(
                            host = hostDraft.trim(),
                            lodestonePort = lsPortDraft.toIntOrNull()?.coerceIn(1, 65535) ?: 8000,
                            lodestoneApiKey = lsKeyDraft.trim(),
                            lodestoneRole = lsRoleDraft.trim().ifBlank { "coordinator" },
                            stoneSagePort = ssPortDraft.toIntOrNull()?.coerceIn(1, 65535) ?: 8888,
                            stoneSageApiKey = ssKeyDraft.trim(),
                            stoneSageAgentId = ssAgentDraft.trim().ifBlank { "courage-computer" },
                            watchBridgeUrl = watchUrlDraft.trim(),
                            watchBridgeToken = watchTokenDraft.trim()
                        )
                    )
                )
            },
            modifier = Modifier
                .weight(1f)
                .testTag("stack_save_use_button")
        ) {
            Text("SAVE & USE", maxLines = 1)
        }
    }
    OutlinedButton(
        onClick = {
            saveStackDrafts()
            onOpenCockpit()
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stack_open_cockpit_button")
    ) {
        Text("OPEN STONESAGE COCKPIT IN BROWSER")
    }
}

@Composable
private fun SuiteSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun SuiteOptionChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val textColor = when {
        !enabled -> palette.textMuted.copy(alpha = 0.4f)
        selected -> cs.primary
        else -> palette.textPrimary
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected && enabled) cs.primary.copy(alpha = 0.16f) else palette.background)
            .border(1.dp, if (selected && enabled) cs.primary else palette.border, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = if (selected && enabled) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SuiteToggleRow(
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
