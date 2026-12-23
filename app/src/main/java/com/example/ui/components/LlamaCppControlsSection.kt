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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.LlamaCppParams
import com.example.ui.theme.LocalTerminalPalette
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LlamaCppControlsSection(
    params: LlamaCppParams,
    ggufHint: String,
    downloadedModelCount: Int,
    onUpdateParams: (LlamaCppParams) -> Unit,
    onOpenHuggingFacePortal: () -> Unit,
    onPickGgufModel: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    var seedDraft by remember(params.seed) { mutableStateOf(params.seed.toString()) }
    var stopDraft by remember(params.stopSequences) { mutableStateOf(params.stopSequences) }
    var grammarDraft by remember(params.grammar) { mutableStateOf(params.grammar) }
    var hostDraft by remember(params.serverHost) { mutableStateOf(params.serverHost) }
    var portDraft by remember(params.serverPort) { mutableStateOf(params.serverPort.toString()) }
    var extraArgsDraft by remember(params.extraArgs) { mutableStateOf(params.extraArgs) }

    // Prominent Hugging Face GGUF Portal Entry
    Button(
        onClick = onOpenHuggingFacePortal,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_hf_portal_settings_button")
    ) {
        Icon(
            imageVector = Icons.Filled.CloudDownload,
            contentDescription = "Open Hugging Face Model Portal",
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (downloadedModelCount > 0) {
                "HUGGING FACE PORTAL ($downloadedModelCount GGUF SAVED)"
            } else {
                "BROWSE & DOWNLOAD HUGGING FACE MODELS"
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    // --- PART 1: Toggleable Inference / Sampling Request Flags ---
    Text(
        text = "LLAMA.CPP SAMPLING FLAGS (TOGGLE EACH TO INCLUDE IN REQUEST)",
        style = MaterialTheme.typography.labelSmall,
        color = cs.primary,
        fontWeight = FontWeight.Bold
    )

    ToggleableSliderFlag(
        flagLabel = "--temp",
        title = "Temperature",
        valueText = String.format(Locale.US, "%.2f", params.temperature),
        enabled = params.useTemperature,
        value = params.temperature,
        valueRange = 0f..2f,
        onToggle = { onUpdateParams(params.copy(useTemperature = it)) },
        onValueChange = { onUpdateParams(params.copy(temperature = (it * 20f).roundToInt() / 20f)) },
        testTag = "llama_flag_temp"
    )

    ToggleableSliderFlag(
        flagLabel = "--n-predict",
        title = "Max Tokens",
        valueText = "${params.maxTokens}t",
        enabled = params.useMaxTokens,
        value = params.maxTokens.toFloat(),
        valueRange = 64f..8192f,
        onToggle = { onUpdateParams(params.copy(useMaxTokens = it)) },
        onValueChange = {
            val snapped = ((it / 64f).roundToInt() * 64).coerceIn(64, 8192)
            onUpdateParams(params.copy(maxTokens = snapped))
        },
        testTag = "llama_flag_max_tokens"
    )

    ToggleableSliderFlag(
        flagLabel = "--top-p",
        title = "Top-P (Nucleus)",
        valueText = String.format(Locale.US, "%.2f", params.topP),
        enabled = params.useTopP,
        value = params.topP,
        valueRange = 0.05f..1.0f,
        onToggle = { onUpdateParams(params.copy(useTopP = it)) },
        onValueChange = { onUpdateParams(params.copy(topP = (it * 20f).roundToInt() / 20f)) },
        testTag = "llama_flag_top_p"
    )

    ToggleableSliderFlag(
        flagLabel = "--top-k",
        title = "Top-K",
        valueText = if (params.topK == 0) "0 (off)" else "${params.topK}",
        enabled = params.useTopK,
        value = params.topK.toFloat(),
        valueRange = 0f..200f,
        onToggle = { onUpdateParams(params.copy(useTopK = it)) },
        onValueChange = { onUpdateParams(params.copy(topK = it.roundToInt().coerceIn(0, 200))) },
        testTag = "llama_flag_top_k"
    )

    ToggleableSliderFlag(
        flagLabel = "--min-p",
        title = "Min-P",
        valueText = String.format(Locale.US, "%.2f", params.minP),
        enabled = params.useMinP,
        value = params.minP,
        valueRange = 0f..0.5f,
        onToggle = { onUpdateParams(params.copy(useMinP = it)) },
        onValueChange = { onUpdateParams(params.copy(minP = (it * 100f).roundToInt() / 100f)) },
        testTag = "llama_flag_min_p"
    )

    ToggleableSliderFlag(
        flagLabel = "--repeat-penalty",
        title = "Repeat Penalty",
        valueText = String.format(Locale.US, "%.2f", params.repeatPenalty),
        enabled = params.useRepeatPenalty,
        value = params.repeatPenalty,
        valueRange = 1.0f..1.5f,
        onToggle = { onUpdateParams(params.copy(useRepeatPenalty = it)) },
        onValueChange = { onUpdateParams(params.copy(repeatPenalty = (it * 20f).roundToInt() / 20f)) },
        testTag = "llama_flag_repeat_penalty"
    )

    ToggleableSliderFlag(
        flagLabel = "--repeat-last-n",
        title = "Repeat Last N",
        valueText = "${params.repeatLastN}",
        enabled = params.useRepeatLastN,
        value = params.repeatLastN.toFloat(),
        valueRange = 0f..512f,
        onToggle = { onUpdateParams(params.copy(useRepeatLastN = it)) },
        onValueChange = {
            val snapped = ((it / 16f).roundToInt() * 16).coerceIn(0, 512)
            onUpdateParams(params.copy(repeatLastN = snapped))
        },
        testTag = "llama_flag_repeat_last_n"
    )

    ToggleableSliderFlag(
        flagLabel = "--presence-penalty",
        title = "Presence Penalty",
        valueText = String.format(Locale.US, "%.2f", params.presencePenalty),
        enabled = params.usePresencePenalty,
        value = params.presencePenalty,
        valueRange = -2.0f..2.0f,
        onToggle = { onUpdateParams(params.copy(usePresencePenalty = it)) },
        onValueChange = { onUpdateParams(params.copy(presencePenalty = (it * 10f).roundToInt() / 10f)) },
        testTag = "llama_flag_presence_penalty"
    )

    ToggleableSliderFlag(
        flagLabel = "--frequency-penalty",
        title = "Frequency Penalty",
        valueText = String.format(Locale.US, "%.2f", params.frequencyPenalty),
        enabled = params.useFrequencyPenalty,
        value = params.frequencyPenalty,
        valueRange = -2.0f..2.0f,
        onToggle = { onUpdateParams(params.copy(useFrequencyPenalty = it)) },
        onValueChange = { onUpdateParams(params.copy(frequencyPenalty = (it * 10f).roundToInt() / 10f)) },
        testTag = "llama_flag_frequency_penalty"
    )

    // Mirostat toggle + mode selector + tau/eta sliders
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(0.75.dp, if (params.useMirostat) cs.primary.copy(alpha = 0.55f) else palette.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Mirostat Sampling (--mirostat)", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (params.useMirostat) "v${params.mirostatMode} • tau=${String.format(Locale.US, "%.1f", params.mirostatTau)} • eta=${String.format(Locale.US, "%.2f", params.mirostatEta)}" else "Off",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
            Switch(
                checked = params.useMirostat,
                onCheckedChange = { onUpdateParams(params.copy(useMirostat = it)) },
                modifier = Modifier.testTag("llama_flag_mirostat")
            )
        }
        if (params.useMirostat) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Off (0)", 1 to "Mirostat v1", 2 to "Mirostat v2").forEach { (mode, label) ->
                    SmallChoiceChip(
                        label = label,
                        selected = params.mirostatMode == mode,
                        onClick = { onUpdateParams(params.copy(mirostatMode = mode)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text("Tau (target entropy): ${String.format(Locale.US, "%.1f", params.mirostatTau)}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Slider(
                value = params.mirostatTau,
                onValueChange = { onUpdateParams(params.copy(mirostatTau = (it * 10f).roundToInt() / 10f)) },
                valueRange = 1.0f..10.0f
            )
            Text("Eta (learning rate): ${String.format(Locale.US, "%.2f", params.mirostatEta)}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Slider(
                value = params.mirostatEta,
                onValueChange = { onUpdateParams(params.copy(mirostatEta = (it * 100f).roundToInt() / 100f)) },
                valueRange = 0.01f..1.0f
            )
        }
    }

    // Seed (Toggle + Numeric Text Entry)
    ToggleableTextFlag(
        title = "Deterministic Seed (--seed)",
        subtitle = "-1 for random, or enter integer seed",
        enabled = params.useSeed,
        value = seedDraft,
        placeholder = "-1",
        keyboardType = KeyboardType.Number,
        onToggle = { onUpdateParams(params.copy(useSeed = it)) },
        onValueChange = { raw ->
            seedDraft = raw
            raw.trim().toIntOrNull()?.let { parsed ->
                onUpdateParams(params.copy(seed = parsed))
            }
        },
        testTag = "llama_flag_seed"
    )

    // Stop Sequences (Toggle + Text Entry)
    ToggleableTextFlag(
        title = "Stop Sequences (--stop)",
        subtitle = "Comma-separated stop tokens (e.g. <|eot_id|>, </s>)",
        enabled = params.useStopSequences,
        value = stopDraft,
        placeholder = "<|eot_id|>, </s>",
        onToggle = { onUpdateParams(params.copy(useStopSequences = it)) },
        onValueChange = { raw ->
            stopDraft = raw
            onUpdateParams(params.copy(stopSequences = raw))
        },
        testTag = "llama_flag_stop"
    )

    // GBNF Grammar (Toggle + Multiline Text Entry)
    ToggleableTextFlag(
        title = "GBNF Grammar (--grammar)",
        subtitle = "Constrain llama.cpp outputs to strict JSON or custom grammar",
        enabled = params.useGrammar,
        value = grammarDraft,
        placeholder = "root ::= ...",
        singleLine = false,
        onToggle = { onUpdateParams(params.copy(useGrammar = it)) },
        onValueChange = { raw ->
            grammarDraft = raw
            onUpdateParams(params.copy(grammar = raw))
        },
        testTag = "llama_flag_grammar"
    )

    ToggleableBooleanFlag(
        title = "Prompt KV Cache (cache_prompt)",
        subtitle = "Reuse KV cache across multi-turn chats for much faster replies",
        checked = params.useCachePrompt && params.cachePrompt,
        onCheckedChange = { onUpdateParams(params.copy(useCachePrompt = it, cachePrompt = it)) },
        testTag = "llama_flag_cache_prompt"
    )

    HorizontalDivider(color = palette.border)

    // --- PART 2: Toggleable llama-server Launch CLI Flags ---
    Text(
        text = "LLAMA-SERVER LAUNCH CLI FLAGS (BUILDS LIVE COMMAND)",
        style = MaterialTheme.typography.labelSmall,
        color = cs.secondary,
        fontWeight = FontWeight.Bold
    )

    ToggleableSliderFlag(
        flagLabel = "-c / --ctx-size",
        title = "Context Window",
        valueText = "${params.ctxSize}t",
        enabled = params.useCtxSize,
        value = params.ctxSize.toFloat(),
        valueRange = 512f..32768f,
        onToggle = { onUpdateParams(params.copy(useCtxSize = it)) },
        onValueChange = {
            val snapped = ((it / 512f).roundToInt() * 512).coerceIn(512, 32768)
            onUpdateParams(params.copy(ctxSize = snapped))
        },
        testTag = "llama_cli_ctx"
    )

    ToggleableSliderFlag(
        flagLabel = "-t / --threads",
        title = "CPU Threads",
        valueText = "${params.threads}",
        enabled = params.useThreads,
        value = params.threads.toFloat(),
        valueRange = 1f..16f,
        onToggle = { onUpdateParams(params.copy(useThreads = it)) },
        onValueChange = { onUpdateParams(params.copy(threads = it.roundToInt().coerceIn(1, 16))) },
        testTag = "llama_cli_threads"
    )

    ToggleableSliderFlag(
        flagLabel = "-b / --batch-size",
        title = "Batch Size",
        valueText = "${params.batchSize}",
        enabled = params.useBatchSize,
        value = params.batchSize.toFloat(),
        valueRange = 64f..4096f,
        onToggle = { onUpdateParams(params.copy(useBatchSize = it)) },
        onValueChange = {
            val snapped = ((it / 64f).roundToInt() * 64).coerceIn(64, 4096)
            onUpdateParams(params.copy(batchSize = snapped))
        },
        testTag = "llama_cli_batch"
    )

    ToggleableSliderFlag(
        flagLabel = "-ngl / --n-gpu-layers",
        title = "GPU Offload Layers",
        valueText = if (params.gpuLayers >= 99) "99 (all)" else "${params.gpuLayers}",
        enabled = params.useGpuLayers,
        value = params.gpuLayers.toFloat(),
        valueRange = 0f..99f,
        onToggle = { onUpdateParams(params.copy(useGpuLayers = it)) },
        onValueChange = { onUpdateParams(params.copy(gpuLayers = it.roundToInt().coerceIn(0, 99))) },
        testTag = "llama_cli_ngl"
    )

    ToggleableBooleanFlag(
        title = "Flash Attention (--flash-attn)",
        subtitle = "Faster attention kernels & lower KV memory usage",
        checked = params.useFlashAttn && params.flashAttn,
        onCheckedChange = { onUpdateParams(params.copy(useFlashAttn = it, flashAttn = it)) },
        testTag = "llama_cli_flash_attn"
    )

    ToggleableBooleanFlag(
        title = "Jinja Templates (--jinja)",
        subtitle = "Use model's embedded Jinja chat template & tool calling",
        checked = params.useJinja,
        onCheckedChange = { onUpdateParams(params.copy(useJinja = it)) },
        testTag = "llama_cli_jinja"
    )

    ToggleableBooleanFlag(
        title = "Continuous Batching (--cont-batching)",
        subtitle = "Allow parallel requests without blocking slots",
        checked = params.useContBatching,
        onCheckedChange = { onUpdateParams(params.copy(useContBatching = it)) },
        testTag = "llama_cli_cont_batching"
    )

    ToggleableBooleanFlag(
        title = "Lock Weights in RAM (--mlock)",
        subtitle = "Prevent OS from swapping GGUF weights to disk",
        checked = params.useMlock,
        onCheckedChange = { onUpdateParams(params.copy(useMlock = it)) },
        testTag = "llama_cli_mlock"
    )

    ToggleableBooleanFlag(
        title = "Disable mmap (--no-mmap)",
        subtitle = "Read full GGUF directly into RAM instead of memory-mapping",
        checked = params.useNoMmap,
        onCheckedChange = { onUpdateParams(params.copy(useNoMmap = it)) },
        testTag = "llama_cli_no_mmap"
    )

    // KV Cache Quantization (-ctk / -ctv)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(0.75.dp, if (params.useKvCacheType) cs.secondary.copy(alpha = 0.55f) else palette.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("KV Cache Quant (-ctk / -ctv)", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                Text("Shrinks context memory with q8_0 or q4_0 cache", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
            Switch(
                checked = params.useKvCacheType,
                onCheckedChange = { onUpdateParams(params.copy(useKvCacheType = it)) },
                modifier = Modifier.testTag("llama_cli_kv_quant")
            )
        }
        if (params.useKvCacheType) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("f16", "q8_0", "q4_0").forEach { q ->
                    SmallChoiceChip(
                        label = "K/V: $q",
                        selected = params.kvCacheTypeK == q,
                        onClick = { onUpdateParams(params.copy(kvCacheTypeK = q, kvCacheTypeV = q)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Host & Port Text Entry
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(0.75.dp, if (params.useHostPort) cs.secondary.copy(alpha = 0.55f) else palette.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Bind Host & Port (--host / --port)", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = params.useHostPort,
                onCheckedChange = { onUpdateParams(params.copy(useHostPort = it)) },
                modifier = Modifier.testTag("llama_cli_host_port")
            )
        }
        if (params.useHostPort) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = hostDraft,
                    onValueChange = {
                        hostDraft = it
                        onUpdateParams(params.copy(serverHost = it.trim()))
                    },
                    label = { Text("--host") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = portDraft,
                    onValueChange = { raw ->
                        portDraft = raw
                        raw.trim().toIntOrNull()?.let { p ->
                            onUpdateParams(params.copy(serverPort = p.coerceIn(1, 65535)))
                        }
                    },
                    label = { Text("--port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.8f)
                )
            }
        }
    }

    // Custom Extra CLI Flags
    ToggleableTextFlag(
        title = "Custom Extra CLI Flags",
        subtitle = "Append any additional llama-server flags verbatim",
        enabled = params.useExtraArgs,
        value = extraArgsDraft,
        placeholder = "--parallel 2 --reasoning-format deepseek",
        onToggle = { onUpdateParams(params.copy(useExtraArgs = it)) },
        onValueChange = { raw ->
            extraArgsDraft = raw
            onUpdateParams(params.copy(extraArgs = raw))
        },
        testTag = "llama_cli_extra_args"
    )

    // Live Generated llama-server Command Card
    val launchCmd = params.buildServerCommand(ggufHint)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.background)
            .border(0.85.dp, cs.secondary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Memory,
                contentDescription = "Generated llama-server launch command",
                tint = cs.secondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "GENERATED LLAMA-SERVER COMMAND",
                style = MaterialTheme.typography.labelSmall,
                color = cs.secondary,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = launchCmd,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPickGgufModel,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pick_gguf_file_button")
            ) {
                Text("PICK .GGUF", maxLines = 1)
            }
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(launchCmd)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("copy_llama_cmd_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy llama-server command", modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("COPY CMD", maxLines = 1)
            }
        }
    }
}

@Composable
private fun ToggleableSliderFlag(
    flagLabel: String,
    title: String,
    valueText: String,
    enabled: Boolean,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onToggle: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(0.75.dp, if (enabled) cs.primary.copy(alpha = 0.45f) else palette.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$title ($flagLabel)",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) palette.textPrimary else palette.textMuted,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (enabled) valueText else "Disabled (server default)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) cs.primary else palette.textMuted,
                    fontWeight = if (enabled) FontWeight.Bold else FontWeight.Normal
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag(testTag)
            )
        }
        if (enabled) {
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange
            )
        }
    }
}

@Composable
private fun ToggleableTextFlag(
    title: String,
    subtitle: String,
    enabled: Boolean,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    onToggle: (Boolean) -> Unit,
    onValueChange: (String) -> Unit,
    testTag: String
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(0.75.dp, if (enabled) cs.primary.copy(alpha = 0.45f) else palette.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = if (enabled) palette.textPrimary else palette.textMuted, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag(testTag)
            )
        }
        if (enabled) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(placeholder) },
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 4,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ToggleableBooleanFlag(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalTerminalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SmallChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.surface)
            .border(0.75.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) cs.primary else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
