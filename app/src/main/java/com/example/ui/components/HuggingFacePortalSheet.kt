package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.DownloadedGgufModel
import com.example.ai.HfDownloadProgress
import com.example.ai.HfGgufFile
import com.example.ai.HfModelSummary
import com.example.ai.HfSortOption
import com.example.ai.HuggingFaceHubService
import com.example.ai.LlamaCppParams
import com.example.ai.RamFitRating
import com.example.ui.theme.LocalTerminalPalette

private val HF_QUICK_FILTERS = listOf(
    "Trending" to "",
    "Qwen 2.5" to "Qwen2.5",
    "Llama 3" to "Llama-3",
    "Gemma" to "gemma",
    "DeepSeek" to "DeepSeek",
    "Phi-4" to "Phi-4",
    "Mistral" to "Mistral",
    "Tiny <2B" to "1.5B"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HuggingFacePortalSheet(
    searchResults: List<HfModelSummary>,
    isSearching: Boolean,
    searchError: String?,
    expandedRepoFiles: Map<String, List<HfGgufFile>>,
    loadingRepoFiles: Set<String>,
    downloadProgress: HfDownloadProgress?,
    downloadedModels: List<DownloadedGgufModel>,
    deviceTotalRamBytes: Long,
    huggingFaceToken: String,
    llamaCppParams: LlamaCppParams,
    onSearch: (String, HfSortOption) -> Unit,
    onLoadRepoFiles: (String) -> Unit,
    onDownloadFile: (HfGgufFile) -> Unit,
    onCancelDownload: () -> Unit,
    onUseDownloadedModel: (DownloadedGgufModel) -> Unit,
    onDeleteDownloadedModel: (DownloadedGgufModel) -> Unit,
    onSaveHfToken: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Discover, 1 = Downloaded
    var queryDraft by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(HfSortOption.DOWNLOADS) }
    var expandedRepoId by remember { mutableStateOf<String?>(null) }
    var showTokenBox by remember { mutableStateOf(false) }
    var tokenDraft by remember(huggingFaceToken) { mutableStateOf(huggingFaceToken) }

    LaunchedEffect(Unit) {
        if (searchResults.isEmpty() && !isSearching) {
            onSearch("", sortOption)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = "Hugging Face Model Portal",
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Hugging Face GGUF Portal",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val ramText = if (deviceTotalRamBytes > 0L) {
                        "Device RAM: ${HuggingFaceHubService.formatBytes(deviceTotalRamBytes)} • LM Studio-style quant browser"
                    } else {
                        "Search, inspect quants & download GGUF models for llama.cpp"
                    }
                    Text(
                        text = ramText,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showTokenBox = !showTokenBox },
                    modifier = Modifier.testTag("hf_token_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = "Configure Hugging Face access token",
                        tint = if (huggingFaceToken.isNotBlank()) cs.primary else palette.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close Hugging Face portal",
                        tint = palette.textMuted
                    )
                }
            }

            // Optional HF Token Box for Gated Models
            if (showTokenBox) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "HUGGING FACE TOKEN (OPTIONAL — FOR GATED REPOS LIKE LLAMA / GEMMA)",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = tokenDraft,
                            onValueChange = { tokenDraft = it },
                            label = { Text("hf_...") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hf_token_input")
                        )
                        Button(
                            onClick = {
                                onSaveHfToken(tokenDraft.trim())
                                showTokenBox = false
                            },
                            modifier = Modifier.testTag("hf_token_save_button")
                        ) {
                            Text("SAVE")
                        }
                    }
                }
            }

            // Active Download Banner
            if (downloadProgress != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(cs.primary.copy(alpha = 0.12f))
                        .border(1.dp, cs.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Downloading ${downloadProgress.fileName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val pct = (downloadProgress.fraction * 100f).toInt()
                            val speed = "${HuggingFaceHubService.formatBytes(downloadProgress.speedBytesPerSec)}/s"
                            val sizeSummary = "${HuggingFaceHubService.formatBytes(downloadProgress.bytesDownloaded)} / ${HuggingFaceHubService.formatBytes(downloadProgress.totalBytes)}"
                            Text(
                                text = "$pct%  •  $sizeSummary  •  $speed",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.testTag("hf_cancel_download_button")
                        ) {
                            Text("CANCEL")
                        }
                    }
                    LinearProgressIndicator(
                        progress = { downloadProgress.fraction },
                        color = cs.primary,
                        trackColor = palette.background,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Portal Tabs: Discover vs My Downloaded Models
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PortalTabPill(
                    label = "DISCOVER HUB",
                    selected = selectedTab == 0,
                    testTag = "hf_tab_discover",
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                PortalTabPill(
                    label = "MY MODELS (${downloadedModels.size})",
                    selected = selectedTab == 1,
                    testTag = "hf_tab_downloaded",
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedTab == 0) {
                // Search Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = queryDraft,
                        onValueChange = { queryDraft = it },
                        placeholder = {
                            Text(
                                text = "Search GGUF models (e.g. Qwen2.5, Llama, Gemma, bartowski)...",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "Search Hugging Face", tint = cs.primary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (queryDraft.isNotEmpty()) {
                                IconButton(onClick = {
                                    queryDraft = ""
                                    onSearch("", sortOption)
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch(queryDraft, sortOption) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hf_search_input")
                    )
                    Button(
                        onClick = { onSearch(queryDraft, sortOption) },
                        modifier = Modifier.testTag("hf_search_button")
                    ) {
                        Text("GO")
                    }
                }

                // Quick Model Family Chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(HF_QUICK_FILTERS) { (label, query) ->
                        val active = queryDraft.equals(query, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) cs.primary.copy(alpha = 0.16f) else palette.background)
                                .border(0.75.dp, if (active) cs.primary else palette.border, RoundedCornerShape(6.dp))
                                .clickable {
                                    queryDraft = query
                                    onSearch(query, sortOption)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) cs.primary else palette.textPrimary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Sort Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HfSortOption.entries.forEach { opt ->
                        val active = sortOption == opt
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) cs.secondary.copy(alpha = 0.15f) else palette.background)
                                .border(0.75.dp, if (active) cs.secondary else palette.border, RoundedCornerShape(6.dp))
                                .clickable {
                                    sortOption = opt
                                    onSearch(queryDraft, opt)
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) cs.secondary else palette.textMuted,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.border)

                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(color = cs.primary, modifier = Modifier.size(28.dp))
                            Text("Querying Hugging Face Hub...", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                        }
                    }
                } else if (!searchError.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(searchError, style = MaterialTheme.typography.bodySmall, color = palette.warning)
                            OutlinedButton(onClick = { onSearch(queryDraft, sortOption) }) {
                                Text("RETRY")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(searchResults, key = { it.repoId }) { model ->
                            val isExpanded = expandedRepoId == model.repoId
                            val files = expandedRepoFiles[model.repoId]
                            val isLoadingFiles = model.repoId in loadingRepoFiles
                            HfModelCard(
                                model = model,
                                isExpanded = isExpanded,
                                files = files,
                                isLoadingFiles = isLoadingFiles,
                                deviceTotalRamBytes = deviceTotalRamBytes,
                                downloadedFileNames = downloadedModels.map { it.fileName }.toSet(),
                                isDownloadingAnything = downloadProgress != null,
                                onToggleExpand = {
                                    if (isExpanded) {
                                        expandedRepoId = null
                                    } else {
                                        expandedRepoId = model.repoId
                                        if (files == null) {
                                            onLoadRepoFiles(model.repoId)
                                        }
                                    }
                                },
                                onDownloadFile = onDownloadFile
                            )
                        }
                    }
                }
            } else {
                // Downloaded GGUF Models Tab
                HorizontalDivider(color = palette.border)
                if (downloadedModels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Memory, contentDescription = "No downloaded models", tint = palette.textMuted, modifier = Modifier.size(36.dp))
                            Text(
                                text = "No GGUF models downloaded yet.",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "Switch to DISCOVER HUB to search Hugging Face, compare quantization RAM fits, and download directly to your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(downloadedModels, key = { it.absolutePath }) { model ->
                            val launchCmd = llamaCppParams.buildServerCommand(model.absolutePath)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.background)
                                    .border(0.85.dp, palette.border, RoundedCornerShape(10.dp))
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
                                            text = model.fileName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${model.quantization} • ${HuggingFaceHubService.formatBytes(model.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.primary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteDownloadedModel(model) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete ${model.fileName}",
                                            tint = palette.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = model.absolutePath,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onUseDownloadedModel(model) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Use model", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("USE IN LLAMA.CPP", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { clipboard.setText(AnnotatedString(launchCmd)) }
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy llama-server command", modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("CMD")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HfModelCard(
    model: HfModelSummary,
    isExpanded: Boolean,
    files: List<HfGgufFile>?,
    isLoadingFiles: Boolean,
    deviceTotalRamBytes: Long,
    downloadedFileNames: Set<String>,
    isDownloadingAnything: Boolean,
    onToggleExpand: () -> Unit,
    onDownloadFile: (HfGgufFile) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.background)
            .border(
                width = if (isExpanded) 1.dp else 0.75.dp,
                color = if (isExpanded) cs.primary.copy(alpha = 0.7f) else palette.border,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onToggleExpand)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = model.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (model.gated) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Gated model",
                            tint = palette.warning,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    text = model.modelName,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (isExpanded) "Collapse files" else "Inspect GGUF files",
                tint = cs.primary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "↓ ${HuggingFaceHubService.formatCount(model.downloads)}",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "♥ ${model.likes}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
            if (model.lastModified.isNotBlank()) {
                Text(
                    text = model.lastModified,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
        }

        if (isExpanded) {
            HorizontalDivider(color = palette.border)
            if (isLoadingFiles) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = cs.primary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Text("Inspecting .gguf quantizations...", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                }
            } else if (files.isNullOrEmpty()) {
                Text(
                    text = "No standalone .gguf files found in main branch.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            } else {
                Text(
                    text = "AVAILABLE QUANTIZATIONS (${files.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.secondary,
                    fontWeight = FontWeight.Bold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    files.take(18).forEach { file ->
                        val cleanName = file.fileName.substringAfterLast('/')
                        val isAlreadyDownloaded = cleanName in downloadedFileNames
                        val fit = evaluateRamFitUi(file.sizeBytes, deviceTotalRamBytes)
                        val fitColor = when (fit) {
                            RamFitRating.FITS -> cs.primary
                            RamFitRating.TIGHT -> palette.warning
                            RamFitRating.LARGE -> palette.error
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface)
                                .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(cs.primary.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = file.quantization,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = HuggingFaceHubService.formatBytes(file.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = fit.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fitColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = cleanName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isAlreadyDownloaded) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Already downloaded",
                                    tint = cs.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                IconButton(
                                    onClick = { onDownloadFile(file) },
                                    enabled = !isDownloadingAnything
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = "Download $cleanName",
                                        tint = if (!isDownloadingAnything) cs.primary else palette.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun evaluateRamFitUi(sizeBytes: Long, totalRamBytes: Long): RamFitRating {
    if (sizeBytes <= 0L || totalRamBytes <= 0L) return RamFitRating.TIGHT
    val ratio = (sizeBytes * 1.25) / totalRamBytes.toDouble()
    return when {
        ratio <= 0.55 -> RamFitRating.FITS
        ratio <= 0.82 -> RamFitRating.TIGHT
        else -> RamFitRating.LARGE
    }
}

@Composable
private fun PortalTabPill(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
            .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) cs.primary else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
