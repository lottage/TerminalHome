package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "AiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AntigravityTurnResult(
    val reply: String,
    val planMarkdown: String?,
    val actions: List<AgentProposedAction>
)

data class LocalServerProbeResult(
    val summary: String,
    val models: List<String>,
    val loadedModel: String? = null,
    val contextSize: Int? = null
)

class AiRepository {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private fun resolveSafeThinkingLevel(modelTier: GeminiModelTier, requested: AiThinkingDepth): ThinkingLevel {
        return when (requested) {
            AiThinkingDepth.MINIMAL -> if (modelTier.supportsMinimalThinking) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
            AiThinkingDepth.LOW -> ThinkingLevel.LOW
            AiThinkingDepth.MEDIUM -> ThinkingLevel.MEDIUM
            AiThinkingDepth.HIGH -> ThinkingLevel.HIGH
        }
    }

    private fun buildSystemPrompt(
        config: AiConfig,
        notebookSources: List<NotebookSource> = emptyList(),
        workspaceSnapshot: String = "",
        sharedRagContext: String = ""
    ): String {
        val basePrompt = when (config.activeWorkspace) {
            AiSuiteWorkspace.GEMINI -> buildString {
                val base = if (config.activeGem == GeminiGem.CUSTOM && config.customGemInstructions.isNotBlank()) {
                    config.customGemInstructions.trim()
                } else {
                    config.activeGem.systemPrompt.ifBlank { GeminiGem.ENGINEER.systemPrompt }
                }
                append(base)
                if (config.canvasMode) {
                    append("\n\nCANVAS ARTIFACT MODE IS ENABLED: When producing code, specs, or documents, begin with a concise 1-2 line summary, then output the complete artifact inside a single clean fenced code block so the user can save it directly to ~/workspace.")
                }
            }

            AiSuiteWorkspace.NOTEBOOK_LM -> buildString {
                append("You are NotebookLM inside TermHome, a source-grounded research studio.\n")
                if (config.notebookStrictGrounding) {
                    append("STRICT GROUNDING: Answer ONLY using facts explicitly supported by the enabled sources and Shared Knowledge Base passages below. If the sources do not contain the answer, clearly state what is missing rather than inventing facts.\n")
                } else {
                    append("GROUNDED + SYNTHESIS: Prioritize the enabled sources and Shared Knowledge Base passages below and clearly distinguish source-backed claims from supplementary background knowledge.\n")
                }
                val citationRule = when (config.notebookCitationStyle) {
                    NotebookCitationStyle.INLINE -> "Cite sources inline using [Source 1], [KB: filename], etc."
                    NotebookCitationStyle.FOOTNOTES -> "Use numbered citations [1], [2] and include a short References section at the end."
                    NotebookCitationStyle.MINIMAL -> "Mention source titles naturally without heavy bracketed numbers."
                }
                append(citationRule)
                val enabledSources = notebookSources.filter { it.enabled }
                if (enabledSources.isNotEmpty()) {
                    append("\n\n=== ENABLED NOTEBOOK SOURCES ===\n")
                    enabledSources.forEachIndexed { index, src ->
                        append("[Source ${index + 1}] ${src.title} (${src.kind.badge} - ${src.origin}):\n")
                        append(src.content.take(4500))
                        append("\n---\n")
                    }
                } else if (sharedRagContext.isBlank()) {
                    append("\n(No sources are currently enabled. Invite the user to add workspace files, docs, URLs, notes, or Shared RAG files.)")
                }
            }

            AiSuiteWorkspace.ANTIGRAVITY -> buildString {
                val targetLabel = when (config.antigravityTarget) {
                    AntigravityTarget.LOCAL_WORKSPACE -> "local ~/workspace sandbox"
                    AntigravityTarget.GITHUB_REPO -> "GitHub repository ${config.githubRepo.ifBlank { "(not configured)" }} (branch: ${config.githubBranch.ifBlank { "main" }})"
                    AntigravityTarget.NETWORK_WEBDAV -> "Network WebDAV drive (${config.webDavBaseUrl.ifBlank { "(not configured)" }})"
                    AntigravityTarget.MOUNTED_SAF -> "Mounted SAF drive (/mnt/${config.antigravitySafDisplayName.ifBlank { "drive" }})"
                }
                append("You are Antigravity, an autonomous software engineering agent integrated into TermHome.\n")
                append("Active Target Workspace: $targetLabel.\n")
                append("Active Mode: ${config.antigravityMode.label} (${config.antigravityMode.subtitle}).\n")
                append("Execution Policy: ${config.antigravityAutonomy.label}.\n")
                if (config.antigravityCustomRules.isNotBlank()) {
                    append("Workspace Rules (.antigravityrules):\n${config.antigravityCustomRules.trim()}\n")
                }
                if (config.antigravityAutoWorkspaceContext && workspaceSnapshot.isNotBlank()) {
                    append("\n=== CURRENT WORKSPACE SNAPSHOT ($targetLabel) ===\n")
                    append(workspaceSnapshot)
                    append("\n=== END WORKSPACE SNAPSHOT ===\n")
                }
            }

            AiSuiteWorkspace.STACK -> "You are connected to the user's self-hosted AI Stack (Lodestone / StoneSage / Hearth / Grove) over Tailscale. Keep answers crisp and actionable."
        }
        return if (sharedRagContext.isNotBlank()) {
            buildString {
                append(basePrompt)
                append("\n\n=== SHARED KNOWLEDGE BASE (RETRIEVED USER FILES / GOOGLE DRIVE) ===\n")
                append("The following passages were retrieved from the user's shared local/Drive RAG index for this query. Ground your response in these excerpts whenever relevant and reference the source filename naturally:\n")
                append(sharedRagContext)
                append("\n=== END SHARED KNOWLEDGE BASE ===")
            }
        } else {
            basePrompt
        }
    }

    private fun createGeminiModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String,
        temperature: Float,
        responseSchema: Schema? = null,
        maxOutputTokens: Int? = null
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.temperature = temperature.coerceIn(0f, 1.5f)
                if (responseSchema != null) {
                    responseMimeType = "application/json"
                    this.responseSchema = responseSchema
                }
                if (maxOutputTokens != null) {
                    this.maxOutputTokens = maxOutputTokens
                }
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // --- 1. General Chat / Multimodal / NotebookLM Streaming ---

    suspend fun streamReply(
        config: AiConfig,
        history: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap? = null,
        attachedFileContext: String? = null,
        notebookSources: List<NotebookSource> = emptyList(),
        sharedRagContext: String = "",
        onChunk: (String) -> Unit
    ): String {
        val systemPrompt = buildSystemPrompt(
            config = config,
            notebookSources = notebookSources,
            sharedRagContext = sharedRagContext
        )
        val combinedPrompt = buildString {
            if (!attachedFileContext.isNullOrBlank()) {
                append("Attached File Context:\n")
                append(attachedFileContext.take(6000))
                append("\n\nUser Prompt:\n")
            }
            append(userPrompt)
        }

        return when (config.mode) {
            AiBackendMode.CLOUD_GEMINI -> streamCloudGemini(
                config = config,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = combinedPrompt,
                attachedImage = attachedImage,
                onChunk = onChunk
            )
            AiBackendMode.LOCAL_API -> streamLocalApi(
                config = config,
                systemPrompt = systemPrompt,
                history = history,
                userPrompt = combinedPrompt,
                onChunk = onChunk
            )
        }
    }

    private suspend fun streamCloudGemini(
        config: AiConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        onChunk: (String) -> Unit
    ): String {
        val primaryLevel = resolveSafeThinkingLevel(config.geminiModel, config.thinkingDepth)
        val primary = createGeminiModel(
            modelName = config.geminiModel.modelId,
            level = primaryLevel,
            systemPrompt = systemPrompt,
            temperature = config.temperature
        )
        val fallback = createGeminiModel(
            modelName = GeminiModelTier.FLASH_LITE.modelId,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt,
            temperature = config.temperature
        )

        val geminiHistory: List<Content> = history
            .filter {
                (it.role == ChatRole.USER || it.role == ChatRole.ASSISTANT) &&
                    it.workspace == config.activeWorkspace &&
                    it.content.isNotBlank()
            }
            .takeLast(14)
            .map { msg ->
                content(role = if (msg.role == ChatRole.USER) "user" else "model") {
                    text(msg.content)
                }
            }

        val inputContent = content(role = "user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(userPrompt)
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = geminiHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    // --- 2. Nano Banana Runtime Image Generation & Editing ---

    suspend fun generateOrEditImage(
        config: AiConfig,
        prompt: String,
        inputBitmap: Bitmap? = null
    ): Bitmap {
        val genConfig = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            if (config.imageAspectPreset == ImageAspectPreset.LANDSCAPE_16_9) {
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        }
        val model = Firebase.ai.generativeModel(
            modelName = config.imageGenModel.modelId,
            generationConfig = genConfig
        )

        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (inputBitmap != null) {
                model.generateContent(
                    content {
                        image(inputBitmap)
                        text(prompt)
                    }
                )
            } else {
                model.generateContent(prompt)
            }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException(
                "No image was returned by ${config.imageGenModel.label}. Confirm your Firebase project is on the Blaze plan or try rephrasing the prompt."
            )
        }
    }

    // --- 3. NotebookLM Studio: 2-Host Audio Overview (Structured JSON) & URL Source Fetcher ---

    suspend fun generateNotebookAudioOverview(
        config: AiConfig,
        sources: List<NotebookSource>,
        customFocus: String = ""
    ): Pair<String, List<PodcastLine>> {
        val enabled = sources.filter { it.enabled }
        if (enabled.isEmpty()) {
            throw IllegalStateException("Add and enable at least one NotebookLM source first.")
        }

        val systemPrompt = buildSystemPrompt(
            config = config.copy(activeWorkspace = AiSuiteWorkspace.NOTEBOOK_LM),
            notebookSources = enabled
        )

        val userInstruction = buildString {
            append("Generate a NotebookLM Audio Overview script between two podcast hosts named Alex and Sam.\n")
            append("Format: ${config.audioOverviewFormat.label} — ${config.audioOverviewFormat.instruction}\n")
            append("Target length: ${config.audioOverviewLength.targetTurns}.\n")
            if (customFocus.isNotBlank()) {
                append("Special user focus: $customFocus\n")
            }
            append("Make the dialogue natural, insightful, grounded strictly in the provided sources, and directly speakable aloud.")
        }

        if (config.mode == AiBackendMode.LOCAL_API) {
            val localText = streamLocalApi(
                config = config,
                systemPrompt = "$systemPrompt\nReturn alternating lines starting with 'Alex:' and 'Sam:'.",
                history = emptyList(),
                userPrompt = userInstruction,
                onChunk = {}
            )
            val lines = localText.lines()
                .mapNotNull { raw ->
                    val trimmed = raw.trim()
                    when {
                        trimmed.startsWith("Alex:", ignoreCase = true) ->
                            PodcastLine("Alex", trimmed.substringAfter(":").trim())
                        trimmed.startsWith("Sam:", ignoreCase = true) ->
                            PodcastLine("Sam", trimmed.substringAfter(":").trim())
                        else -> null
                    }
                }
            val title = "Audio Overview (${config.audioOverviewFormat.label})"
            return title to lines.ifEmpty { listOf(PodcastLine("Alex", localText)) }
        }

        val podcastSchema = Schema.obj(
            properties = mapOf(
                "episodeTitle" to Schema.string(description = "Catchy, concise title for the Audio Overview"),
                "dialogue" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "speaker" to Schema.enumeration(listOf("Alex", "Sam"), description = "Host name"),
                            "text" to Schema.string(description = "Natural spoken dialogue line without markdown formatting")
                        )
                    ),
                    description = "Sequential podcast turns alternating between Alex and Sam"
                )
            )
        )

        val primaryLevel = resolveSafeThinkingLevel(config.geminiModel, config.thinkingDepth)
        val primary = createGeminiModel(
            modelName = config.geminiModel.modelId,
            level = primaryLevel,
            systemPrompt = systemPrompt,
            temperature = config.temperature,
            responseSchema = podcastSchema,
            maxOutputTokens = 8192
        )
        val fallback = createGeminiModel(
            modelName = GeminiModelTier.FLASH_LITE.modelId,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt,
            temperature = config.temperature,
            responseSchema = podcastSchema,
            maxOutputTokens = 8192
        )

        val rawJson = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(userInstruction).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        if (rawJson.isBlank()) throw IllegalStateException("Audio Overview returned empty JSON.")
        val root = JSONObject(rawJson)
        val title = root.optString("episodeTitle", "Audio Overview (${config.audioOverviewFormat.label})")
        val arr = root.optJSONArray("dialogue") ?: JSONArray()
        val lines = (0 until arr.length()).mapNotNull { i ->
            val item = arr.optJSONObject(i) ?: return@mapNotNull null
            val speaker = item.optString("speaker", "Alex")
            val text = item.optString("text", "").trim()
            if (text.isNotEmpty()) PodcastLine(speaker, text) else null
        }
        return title to lines
    }

    suspend fun fetchUrlPlainText(rawUrl: String): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                rawUrl.trim()
            } else {
                "https://${rawUrl.trim()}"
            }
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "TermHome/1.0 (Android)")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code} fetching $url")
                }
                val html = response.body?.string().orEmpty().take(120_000)
                val titleMatch = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(html)
                val title = titleMatch?.groupValues?.getOrNull(1)
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    ?.ifBlank { url }
                    ?: url
                val plain = html
                    .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace("&nbsp;", " ")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(12_000)
                if (plain.isBlank()) throw IllegalStateException("No readable text found at $url")
                title to plain
            }
        }
    }

    // --- 4. Antigravity Agentic Workspace Turn (Structured Plans + Workspace Actions) ---

    suspend fun runAntigravityTurn(
        config: AiConfig,
        workspaceSnapshot: String,
        history: List<ChatMessage>,
        userPrompt: String,
        sharedRagContext: String = ""
    ): AntigravityTurnResult {
        val systemPrompt = buildSystemPrompt(
            config = config.copy(activeWorkspace = AiSuiteWorkspace.ANTIGRAVITY),
            workspaceSnapshot = workspaceSnapshot,
            sharedRagContext = sharedRagContext
        )

        val targetDesc = when (config.antigravityTarget) {
            AntigravityTarget.LOCAL_WORKSPACE -> "~/workspace"
            AntigravityTarget.GITHUB_REPO -> "GitHub ${config.githubRepo.ifBlank { "repo" }}@${config.githubBranch.ifBlank { "main" }}"
            AntigravityTarget.NETWORK_WEBDAV -> "Network WebDAV Drive"
            AntigravityTarget.MOUNTED_SAF -> "Mounted SAF Drive (/mnt/${config.antigravitySafDisplayName.ifBlank { "drive" }})"
        }
        val agentInstruction = buildString {
            append("User engineering request:\n$userPrompt\n\n")
            if (config.antigravityMode == AntigravityMode.PLANNING) {
                append("PLANNING MODE: Provide a crisp engineering explanation in 'reply', write a clear markdown implementation plan in 'planMarkdown', and propose concrete workspace actions in 'actions' (strictly relative paths inside $targetDesc, e.g. 'src/Main.kt' or 'docs/plan.md', never starting with '/' or containing '..').\n")
            } else {
                append("FAST MODE: Be direct and immediately emit the minimal required workspace actions in 'actions' (strictly relative paths inside $targetDesc, never starting with '/' or containing '..').\n")
            }
            val writeHint = if (config.antigravityTarget == AntigravityTarget.GITHUB_REPO) {
                "WRITE_FILE (commits and pushes file directly to $targetDesc via GitHub Contents API — emit full file content; omit CREATE_DIR unless a .gitkeep folder is specifically needed)"
            } else {
                "WRITE_FILE (create or overwrite a file in $targetDesc with full file content)"
            }
            append("Allowed action types: $writeHint, CREATE_DIR (create directory path in $targetDesc), RUN_CLI (run a TermHome CLI command like 'ls', 'find ...', 'cat ...', 'calc ...', 'sha256 ...'), SAVE_ARTIFACT (save a markdown plan/walkthrough artifact into artifacts/ inside $targetDesc).")
        }

        if (config.mode == AiBackendMode.LOCAL_API) {
            val localPrompt = "$agentInstruction\nReturn ONLY a valid JSON object matching: {\"reply\": \"...\", \"planMarkdown\": \"...\", \"actions\": [{\"type\": \"WRITE_FILE|CREATE_DIR|RUN_CLI|SAVE_ARTIFACT\", \"pathOrCommand\": \"...\", \"content\": \"...\", \"summary\": \"...\"}]}. If no actions are needed, use an empty array."
            val text = streamLocalApi(
                config = config,
                systemPrompt = systemPrompt,
                history = history.filter { it.workspace == AiSuiteWorkspace.ANTIGRAVITY },
                userPrompt = localPrompt,
                onChunk = {}
            )
            return parseLocalAntigravityJson(text)
        }

        val actionSchema = Schema.obj(
            properties = mapOf(
                "type" to Schema.enumeration(
                    listOf("WRITE_FILE", "CREATE_DIR", "RUN_CLI", "SAVE_ARTIFACT"),
                    description = "Workspace action type"
                ),
                "pathOrCommand" to Schema.string(description = "Relative path inside ~/workspace or TermHome CLI command"),
                "content" to Schema.string(description = "Full file/artifact text content for WRITE_FILE or SAVE_ARTIFACT, empty for CREATE_DIR/RUN_CLI"),
                "summary" to Schema.string(description = "One-line summary of what this action accomplishes")
            ),
            optionalProperties = listOf("content")
        )

        val turnSchema = Schema.obj(
            properties = mapOf(
                "reply" to Schema.string(description = "Concise technical summary and reasoning for the engineer"),
                "planMarkdown" to Schema.string(description = "Optional markdown implementation plan or task checklist when in Planning mode", nullable = true),
                "actions" to Schema.array(
                    items = actionSchema,
                    description = "Zero or more concrete ~/workspace file operations, artifacts, or CLI commands"
                )
            ),
            optionalProperties = listOf("planMarkdown")
        )

        val primaryLevel = resolveSafeThinkingLevel(config.geminiModel, config.thinkingDepth)
        val primary = createGeminiModel(
            modelName = config.geminiModel.modelId,
            level = primaryLevel,
            systemPrompt = systemPrompt,
            temperature = config.temperature.coerceAtMost(0.6f),
            responseSchema = turnSchema,
            maxOutputTokens = 8192
        )
        val fallback = createGeminiModel(
            modelName = GeminiModelTier.FLASH_LITE.modelId,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt,
            temperature = config.temperature.coerceAtMost(0.6f),
            responseSchema = turnSchema,
            maxOutputTokens = 8192
        )

        val historyText = history
            .filter { it.workspace == AiSuiteWorkspace.ANTIGRAVITY && (it.role == ChatRole.USER || it.role == ChatRole.ASSISTANT) }
            .takeLast(6)
            .joinToString("\n") { "${it.role.name}: ${it.content.take(600)}" }

        val finalPrompt = if (historyText.isNotBlank()) {
            "Recent Agent Session:\n$historyText\n\n$agentInstruction"
        } else {
            agentInstruction
        }

        val rawJson = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(finalPrompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        if (rawJson.isBlank()) throw IllegalStateException("Antigravity agent returned an empty response.")
        val root = JSONObject(rawJson)
        val reply = root.optString("reply", "").ifBlank { "Agent analysis complete." }
        val planMd = if (root.isNull("planMarkdown")) null else root.optString("planMarkdown").takeIf { it.isNotBlank() }
        val actionsArr = root.optJSONArray("actions") ?: JSONArray()
        val parsedActions = (0 until actionsArr.length()).mapNotNull { i ->
            val obj = actionsArr.optJSONObject(i) ?: return@mapNotNull null
            val typeStr = obj.optString("type", "WRITE_FILE")
            val type = AgentActionType.entries.firstOrNull { it.name == typeStr } ?: AgentActionType.WRITE_FILE
            val target = obj.optString("pathOrCommand", "").trim()
            if (target.isEmpty()) return@mapNotNull null
            AgentProposedAction(
                id = UUID.randomUUID().toString(),
                type = type,
                pathOrCommand = target,
                content = obj.optString("content", ""),
                summary = obj.optString("summary", target)
            )
        }
        return AntigravityTurnResult(
            reply = reply,
            planMarkdown = planMd,
            actions = parsedActions
        )
    }

    private fun parseLocalAntigravityJson(raw: String): AntigravityTurnResult {
        val trimmed = raw.trim()
        val jsonCandidate = when {
            trimmed.startsWith("{") -> trimmed
            "```json" in trimmed -> trimmed.substringAfter("```json").substringBefore("```").trim()
            "```" in trimmed -> trimmed.substringAfter("```").substringBefore("```").trim()
            else -> {
                val start = trimmed.indexOf('{')
                val end = trimmed.lastIndexOf('}')
                if (start >= 0 && end > start) trimmed.substring(start, end + 1) else ""
            }
        }
        return runCatching {
            if (jsonCandidate.isBlank()) throw IllegalArgumentException("Not JSON")
            val root = JSONObject(jsonCandidate)
            val reply = root.optString("reply", "").ifBlank { trimmed }
            val planMd = if (root.isNull("planMarkdown")) null else root.optString("planMarkdown").takeIf { it.isNotBlank() }
            val actionsArr = root.optJSONArray("actions") ?: JSONArray()
            val parsedActions = (0 until actionsArr.length()).mapNotNull { i ->
                val obj = actionsArr.optJSONObject(i) ?: return@mapNotNull null
                val typeStr = obj.optString("type", "WRITE_FILE")
                val type = AgentActionType.entries.firstOrNull { it.name == typeStr } ?: AgentActionType.WRITE_FILE
                val target = obj.optString("pathOrCommand", "").trim()
                if (target.isEmpty()) return@mapNotNull null
                AgentProposedAction(
                    id = UUID.randomUUID().toString(),
                    type = type,
                    pathOrCommand = target,
                    content = obj.optString("content", ""),
                    summary = obj.optString("summary", target)
                )
            }
            AntigravityTurnResult(reply = reply, planMarkdown = planMd, actions = parsedActions)
        }.getOrElse {
            AntigravityTurnResult(reply = trimmed, planMarkdown = null, actions = emptyList())
        }
    }

    // --- 5. Local / Custom LLM API (OpenAI-Compatible & Ollama) ---

    private suspend fun streamLocalApi(
        config: AiConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        userPrompt: String,
        onChunk: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val trimmedBase = config.localBaseUrl.trim().trimEnd('/')
        if (trimmedBase.isBlank() || (!trimmedBase.startsWith("http://") && !trimmedBase.startsWith("https://"))) {
            throw IllegalArgumentException("Invalid local API URL. Use http:// or https:// (e.g. http://10.0.2.2:11434).")
        }

        val endpoint = when {
            trimmedBase.endsWith("/chat/completions") || trimmedBase.endsWith("/api/chat") -> trimmedBase
            else -> trimmedBase + config.localProtocol.defaultPath
        }

        val messagesArray = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.filter { it.role == ChatRole.USER || it.role == ChatRole.ASSISTANT }
                .takeLast(12)
                .forEach { msg ->
                    put(
                        JSONObject()
                            .put("role", if (msg.role == ChatRole.USER) "user" else "assistant")
                            .put("content", msg.content)
                    )
                }
            put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val payload = JSONObject()
            .put("model", config.localModel.ifBlank { "local-gguf" })
            .put("messages", messagesArray)
            .put("stream", true)

        val sessionId = config.stackConfig.sessionId.trim()
        if (sessionId.isNotEmpty()) {
            payload.put("user", sessionId)
        }

        if (config.localProtocol == LocalApiProtocol.LLAMA_CPP_SERVER) {
            val lp = config.llamaCppParams
            if (lp.useTemperature) payload.put("temperature", lp.temperature.toDouble().coerceIn(0.0, 2.0))
            if (lp.useMaxTokens) payload.put("max_tokens", lp.maxTokens.coerceIn(64, 16384))
            if (lp.useTopP) payload.put("top_p", lp.topP.toDouble().coerceIn(0.05, 1.0))
            if (lp.useTopK) payload.put("top_k", lp.topK.coerceIn(0, 200))
            if (lp.useMinP) payload.put("min_p", lp.minP.toDouble().coerceIn(0.0, 0.5))
            if (lp.useRepeatPenalty) payload.put("repeat_penalty", lp.repeatPenalty.toDouble().coerceIn(1.0, 1.5))
            if (lp.useRepeatLastN) payload.put("repeat_last_n", lp.repeatLastN.coerceIn(0, 512))
            if (lp.usePresencePenalty) payload.put("presence_penalty", lp.presencePenalty.toDouble().coerceIn(-2.0, 2.0))
            if (lp.useFrequencyPenalty) payload.put("frequency_penalty", lp.frequencyPenalty.toDouble().coerceIn(-2.0, 2.0))
            if (lp.useMirostat) {
                payload.put("mirostat", lp.mirostatMode.coerceIn(0, 2))
                payload.put("mirostat_tau", lp.mirostatTau.toDouble().coerceIn(1.0, 10.0))
                payload.put("mirostat_eta", lp.mirostatEta.toDouble().coerceIn(0.01, 1.0))
            }
            if (lp.useSeed) payload.put("seed", lp.seed)
            if (lp.useStopSequences && lp.stopSequences.isNotBlank()) {
                val stops = lp.stopSequences.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (stops.isNotEmpty()) {
                    payload.put("stop", JSONArray(stops))
                }
            }
            if (lp.useGrammar && lp.grammar.isNotBlank()) {
                payload.put("grammar", lp.grammar.trim())
            }
            if (lp.useCachePrompt) {
                payload.put("cache_prompt", lp.cachePrompt)
            }
        } else {
            payload.put("temperature", config.temperature.toDouble())
        }

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "text/event-stream, application/x-ndjson, application/json")

        if (config.localApiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${config.localApiKey.trim()}")
        }
        if (sessionId.isNotEmpty()) {
            requestBuilder.header("X-Session-Id", sessionId)
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(240)
                throw IllegalStateException("Local API HTTP ${response.code}: ${errBody.ifBlank { response.message }}")
            }

            val body = response.body ?: throw IllegalStateException("Local API returned an empty body.")
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val accumulated = StringBuilder()

            if ("application/json" in contentType && "stream" !in contentType && "ndjson" !in contentType) {
                val raw = body.string()
                val text = extractLocalResponseText(raw, config.localProtocol)
                if (text.isNotEmpty()) {
                    accumulated.append(text)
                    onChunk(accumulated.toString())
                }
            } else {
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        currentCoroutineContext().ensureActive()
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            val jsonLine = if (trimmed.startsWith("data:")) {
                                trimmed.removePrefix("data:").trim()
                            } else {
                                trimmed
                            }
                            if (jsonLine != "[DONE]" && jsonLine.startsWith("{")) {
                                val delta = extractLocalDelta(jsonLine, config.localProtocol)
                                if (delta.isNotEmpty()) {
                                    accumulated.append(delta)
                                    onChunk(accumulated.toString())
                                }
                            }
                        }
                        line = reader.readLine()
                    }
                }
            }

            if (accumulated.isBlank()) {
                throw IllegalStateException("Local API completed without returning text.")
            }
            accumulated.toString()
        }
    }

    suspend fun probeLocalServer(config: AiConfig): Result<LocalServerProbeResult> = withContext(Dispatchers.IO) {
        try {
            val base = config.localBaseUrl.trim().trimEnd('/')
            if (!base.startsWith("http://") && !base.startsWith("https://")) {
                return@withContext Result.failure(IllegalArgumentException("URL must start with http:// or https://"))
            }

            fun buildGet(url: String): Request {
                val b = Request.Builder().url(url).get()
                if (config.localApiKey.isNotBlank()) {
                    b.header("Authorization", "Bearer ${config.localApiKey.trim()}")
                }
                return b.build()
            }

            when (config.localProtocol) {
                LocalApiProtocol.LLAMA_CPP_SERVER -> {
                    val models = mutableListOf<String>()
                    var loadedModel: String? = null
                    var ctxSize: Int? = null
                    var healthLabel = ""

                    // 1. Check /health
                    runCatching {
                        httpClient.newCall(buildGet("$base/health")).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (resp.isSuccessful) {
                                healthLabel = runCatching {
                                    JSONObject(raw).optString("status", "ok")
                                }.getOrDefault("ok")
                            } else if (resp.code == 503) {
                                healthLabel = "loading model..."
                            }
                        }
                    }

                    // 2. Check /props (llama-server exposes loaded GGUF path & n_ctx)
                    runCatching {
                        httpClient.newCall(buildGet("$base/props")).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val obj = JSONObject(resp.body?.string().orEmpty())
                                val alias = obj.optString("model_alias").takeIf { it.isNotBlank() }
                                val path = obj.optString("model_path").takeIf { it.isNotBlank() }
                                    ?.substringAfterLast('/')
                                    ?.substringAfterLast('\\')
                                loadedModel = alias ?: path
                                val gen = obj.optJSONObject("default_generation_settings")
                                val nCtx = gen?.optInt("n_ctx", 0) ?: 0
                                if (nCtx > 0) ctxSize = nCtx
                            }
                        }
                    }

                    // 3. Check /v1/models
                    var modelsHttpCode = -1
                    httpClient.newCall(buildGet("$base/v1/models")).execute().use { resp ->
                        modelsHttpCode = resp.code
                        if (resp.isSuccessful) {
                            val obj = JSONObject(resp.body?.string().orEmpty())
                            val data = obj.optJSONArray("data")
                            if (data != null) {
                                for (i in 0 until data.length()) {
                                    val id = data.optJSONObject(i)?.optString("id").orEmpty().trim()
                                    if (id.isNotEmpty() && id !in models) {
                                        models += id
                                    }
                                }
                            }
                        }
                    }

                    if (loadedModel != null && loadedModel !in models) {
                        models.add(0, loadedModel!!)
                    }

                    if (modelsHttpCode in 200..299 || healthLabel.isNotBlank() || loadedModel != null) {
                        val details = buildList {
                            add("llama.cpp ${healthLabel.ifBlank { "online" }}")
                            loadedModel?.let { add("model: $it") }
                            ctxSize?.let { add("ctx: $it") }
                            if (models.isNotEmpty()) add("${models.size} model(s)")
                        }.joinToString(" • ")
                        Result.success(
                            LocalServerProbeResult(
                                summary = details,
                                models = models,
                                loadedModel = loadedModel ?: models.firstOrNull(),
                                contextSize = ctxSize
                            )
                        )
                    } else {
                        Result.failure(IllegalStateException("HTTP $modelsHttpCode from $base/v1/models"))
                    }
                }

                LocalApiProtocol.OLLAMA_CHAT -> {
                    val probeUrl = "$base/api/tags"
                    httpClient.newCall(buildGet(probeUrl)).execute().use { response ->
                        if (!response.isSuccessful) {
                            return@withContext Result.failure(IllegalStateException("HTTP ${response.code} from $probeUrl"))
                        }
                        val raw = response.body?.string().orEmpty()
                        val models = mutableListOf<String>()
                        runCatching {
                            val arr = JSONObject(raw).optJSONArray("models")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val name = arr.optJSONObject(i)?.optString("name").orEmpty().trim()
                                    if (name.isNotEmpty()) models += name
                                }
                            }
                        }
                        Result.success(
                            LocalServerProbeResult(
                                summary = "Ollama connected • ${models.size} model(s) discovered",
                                models = models,
                                loadedModel = models.firstOrNull()
                            )
                        )
                    }
                }

                LocalApiProtocol.OPENAI_COMPAT -> {
                    val probeUrl = "$base/v1/models"
                    httpClient.newCall(buildGet(probeUrl)).execute().use { response ->
                        if (!response.isSuccessful) {
                            return@withContext Result.failure(IllegalStateException("HTTP ${response.code} from $probeUrl"))
                        }
                        val raw = response.body?.string().orEmpty()
                        val models = mutableListOf<String>()
                        runCatching {
                            val data = JSONObject(raw).optJSONArray("data")
                            if (data != null) {
                                for (i in 0 until data.length()) {
                                    val id = data.optJSONObject(i)?.optString("id").orEmpty().trim()
                                    if (id.isNotEmpty()) models += id
                                }
                            }
                        }
                        Result.success(
                            LocalServerProbeResult(
                                summary = "OpenAI-compat connected • ${models.size} model(s)",
                                models = models,
                                loadedModel = models.firstOrNull()
                            )
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testLocalEndpoint(config: AiConfig): Result<String> =
        probeLocalServer(config).map { it.summary }

    suspend fun httpGetDiagnostics(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                rawUrl.trim()
            } else {
                "https://${rawUrl.trim()}"
            }
            val startNs = System.nanoTime()
            val request = Request.Builder()
                .url(normalized)
                .header("User-Agent", "TermHome-CLI/1.0 (Android)")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                val ctype = response.header("Content-Type") ?: "unknown"
                val preview = response.body?.string().orEmpty().replace("\r", "").take(600).trim()
                Result.success(
                    buildString {
                        append("HTTP ${response.code} ${response.message} (${elapsedMs}ms)\n")
                        append("Content-Type: $ctype\n")
                        if (preview.isNotEmpty()) {
                            append("--- body preview ---\n")
                            append(preview)
                        }
                    }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractLocalDelta(jsonLine: String, protocol: LocalApiProtocol): String {
        return try {
            val obj = JSONObject(jsonLine)
            when (protocol) {
                LocalApiProtocol.LLAMA_CPP_SERVER,
                LocalApiProtocol.OPENAI_COMPAT -> {
                    val choices = obj.optJSONArray("choices")
                    val first = choices?.optJSONObject(0)
                    first?.optJSONObject("delta")?.optString("content").orEmpty()
                        .ifEmpty { first?.optJSONObject("message")?.optString("content").orEmpty() }
                        .ifEmpty { obj.optString("content") }
                }
                LocalApiProtocol.OLLAMA_CHAT -> {
                    obj.optJSONObject("message")?.optString("content").orEmpty()
                        .ifEmpty { obj.optString("response") }
                }
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractLocalResponseText(rawJson: String, protocol: LocalApiProtocol): String {
        return try {
            val obj = JSONObject(rawJson)
            when (protocol) {
                LocalApiProtocol.LLAMA_CPP_SERVER,
                LocalApiProtocol.OPENAI_COMPAT -> {
                    obj.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                        .ifEmpty { obj.optString("content") }
                }
                LocalApiProtocol.OLLAMA_CHAT -> {
                    obj.optJSONObject("message")?.optString("content").orEmpty()
                        .ifEmpty { obj.optString("response") }
                }
            }
        } catch (_: Exception) {
            ""
        }
    }
}
