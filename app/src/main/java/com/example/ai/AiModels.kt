package com.example.ai

import android.graphics.Bitmap

enum class AiBackendMode(val label: String, val cliFlag: String) {
    CLOUD_GEMINI("Cloud Gemini", "cloud"),
    LOCAL_API("Local / Custom API", "local")
}

enum class LocalApiProtocol(val label: String, val defaultPath: String) {
    LLAMA_CPP_SERVER("llama.cpp server (/v1/chat/completions + /props)", "/v1/chat/completions"),
    OPENAI_COMPAT("OpenAI-Compatible (/v1/chat/completions)", "/v1/chat/completions"),
    OLLAMA_CHAT("Ollama Native (/api/chat)", "/api/chat")
}

enum class AiSuiteWorkspace(val label: String, val badge: String, val subtitle: String) {
    GEMINI("Gemini", "GEMINI", "Multimodal assistant, Gems, Canvas & Nano Banana"),
    NOTEBOOK_LM("NotebookLM", "NB-LM", "Grounded multi-source research & Audio Overview"),
    ANTIGRAVITY("Antigravity", "AGENT", "Autonomous workspace coding, plans & artifacts"),
    STACK("AI Stack", "STACK", "Lodestone Gateway, StoneSage Computer, Hearth, Grove & Watch")
}

enum class StackTargetMode(val label: String, val badge: String) {
    STONESAGE_AGENT("StoneSage Agent", "AGENT"),
    LODESTONE_GATEWAY("Lodestone Gateway", "GW")
}

data class WatchAgentState(
    val name: String,
    val status: String, // "run" | "wait" | "err" | "done" | "idle"
    val detail: String = "",
    val progress: Int? = null,
    val archetype: String = "", // Citadel3D/Commons3D: engineer | robot | animal | hero | monster | cyber_synth | mystic | scholar
    val avatarEmoji: String = ""
) {
    fun shortName(): String = when (name.lowercase()) {
        "coordinator", "coordinator-alpha" -> "CRD"
        "worker", "worker-beta" -> "WRK"
        "worker-gamma" -> "GAM"
        "computer", "courage-computer", "hearth" -> "CMP"
        "atlas" -> "ATL"
        "vision" -> "VIS"
        "boost" -> "BST"
        "frontier" -> "FRT"
        "grove", "garden" -> "GRV"
        else -> name.take(4).uppercase()
    }

    fun resolvedAvatarEmoji(): String {
        if (avatarEmoji.isNotBlank()) return avatarEmoji
        return when (archetype.lowercase()) {
            "robot" -> "🤖"
            "construct" -> "⚒️"
            "sentinel" -> "🛡️"
            "animal" -> "🦊"
            "hero" -> "🧙"
            "monster" -> "👾"
            "cyber_synth" -> "⚡"
            "engineer" -> "🧑‍💻"
            "mystic" -> "🌱"
            "scholar" -> "🦉"
            else -> when (name.lowercase()) {
                "coordinator", "coordinator-alpha" -> "🧑‍💻"
                "worker", "worker-beta", "worker-gamma" -> "🤖"
                "computer", "courage-computer", "hearth" -> "🏠"
                "atlas" -> "🧙"
                "vision" -> "🦊"
                "boost" -> "⚡"
                "frontier" -> "👾"
                "grove", "garden" -> "🌱"
                else -> "🦉"
            }
        }
    }
}

data class GroveResidentDossier(
    val id: String,
    val name: String,
    val archetype: String = "grove",
    val role: String = "Grove Resident",
    val zone: String = "agora",
    val status: String = "idle", // "run" | "wait" | "idle"
    val statusLine: String = "",
    val vitals: String = "",
    val skills: String = "",
    val fortune: String = "",
    val goal: String = "",
    val bookmark: String = "",
    val logs: List<String> = emptyList(),
    val chats: List<String> = emptyList()
)

enum class GroveApprovalKind(val badge: String) {
    TOOL_REQUEST("TOOL ASK"),
    OFFSPRING("GEN-3 LINEAGE")
}

data class GroveApprovalItem(
    val id: String,
    val kind: GroveApprovalKind,
    val authorOrParents: String,
    val title: String,
    val summary: String,
    val suggestedToolName: String = "",
    val options: List<String> = emptyList(),
    val watchId: String = ""
)

data class AiStackConfig(
    val host: String = "",
    val lodestonePort: Int = 8000,
    val lodestoneApiKey: String = "",
    val lodestoneRole: String = "coordinator",
    val stoneSagePort: Int = 8888,
    val stoneSageApiKey: String = "",
    val stoneSageAgentId: String = "courage-computer",
    val targetMode: StackTargetMode = StackTargetMode.STONESAGE_AGENT,
    val sessionId: String = "",
    val injectRagIntoUserPrompt: Boolean = true,
    val watchBridgeUrl: String = "",
    val watchBridgeToken: String = "",
    val watchMirrorNotifications: Boolean = true,
    val watchPollEnabled: Boolean = true
) {
    fun normalizedHostBase(): String {
        val raw = host.trim().trimEnd('/')
        if (raw.isBlank()) return ""
        return if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "http://$raw"
    }

    fun lodestoneBaseUrl(): String {
        val base = normalizedHostBase()
        if (base.isBlank()) return ""
        return "${stripPort(base)}:${lodestonePort.coerceIn(1, 65535)}"
    }

    fun stoneSageBaseUrl(): String {
        val base = normalizedHostBase()
        if (base.isBlank()) return ""
        return "${stripPort(base)}:${stoneSagePort.coerceIn(1, 65535)}"
    }

    fun isConfigured(): Boolean = host.trim().isNotBlank()

    private fun stripPort(url: String): String {
        val schemeIdx = url.indexOf("://")
        val afterScheme = if (schemeIdx >= 0) schemeIdx + 3 else 0
        val pathIdx = url.indexOf('/', afterScheme).let { if (it < 0) url.length else it }
        val authority = url.substring(afterScheme, pathIdx)
        val cleanAuthority = if (authority.startsWith("[")) {
            val closeBracket = authority.indexOf(']')
            if (closeBracket >= 0) authority.substring(0, closeBracket + 1) else authority
        } else {
            authority.substringBefore(':')
        }
        return url.substring(0, afterScheme) + cleanAuthority
    }
}

data class AiStackSnapshot(
    val isReachable: Boolean = false,
    val lodestoneHealthy: Boolean = false,
    val stoneSageHealthy: Boolean = false,
    val installedApps: List<String> = emptyList(),
    val agents: List<WatchAgentState> = emptyList(),
    val groveResidents: List<GroveResidentDossier> = emptyList(),
    val groveApprovals: List<GroveApprovalItem> = emptyList(),
    val pendingApprovals: Int = 0,
    val recentTps: Float? = null,
    val idleGateOpen: Boolean? = null,
    val discoveredLodestoneModels: List<String> = emptyList(),
    val discoveredStoneSageAgents: List<String> = emptyList(),
    val lastUpdatedMs: Long = 0L,
    val summary: String = "Not connected"
) {
    val activeAgentCount: Int
        get() = agents.count { it.status == "run" || it.status == "wait" }
}

enum class GeminiModelTier(
    val modelId: String,
    val label: String,
    val subtitle: String,
    val supportsMinimalThinking: Boolean
) {
    HYDROGEN("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Flagship speed & coding intelligence", false),
    FLASH_38("gemini-3.8-flash", "Gemini 3.8 Flash", "Balanced multimodal reasoning", false),
    FLASH_LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Ultra-fast low-latency replies", true)
}

enum class AiThinkingDepth(val label: String) {
    MINIMAL("Minimal"),
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High")
}

enum class GeminiGem(
    val label: String,
    val shortLabel: String,
    val tagline: String,
    val systemPrompt: String
) {
    ENGINEER(
        label = "Engineer",
        shortLabel = "ENG",
        tagline = "Concise utilitarian CLI & systems assistant",
        systemPrompt = "You are TermHome AI, a concise, utilitarian assistant embedded in a software engineer's Android CLI home launcher. Give direct, technically accurate answers, clean code snippets, shell commands, and brief explanations without fluff."
    ),
    CODING_PARTNER(
        label = "Coding Partner",
        shortLabel = "CODE",
        tagline = "Architecture, debugging, tests & refactoring",
        systemPrompt = "You are a Staff Software Engineer coding partner. Analyze bugs systematically, suggest idiomatic production-ready refactors, include edge cases and unit test strategies, and format code cleanly."
    ),
    DEEP_RESEARCH(
        label = "Deep Research",
        shortLabel = "RESEARCH",
        tagline = "Structured multi-angle research synthesis",
        systemPrompt = "You are a Deep Research analyst. Break down complex questions into structured sections: Executive Summary, Technical Deep Dive, Trade-offs & Comparisons, Risks/Edge Cases, and Concrete Next Steps."
    ),
    LEARNING_COACH(
        label = "Learning Coach",
        shortLabel = "COACH",
        tagline = "Mental models, intuition & quick checks",
        systemPrompt = "You are a technical Learning Coach. Build strong intuition using clear mental models, step-by-step derivations, concrete examples, and end with 1-2 short check-your-understanding questions."
    ),
    WRITING_EDITOR(
        label = "Writing Editor",
        shortLabel = "WRITE",
        tagline = "Crisp RFCs, docs, PR descriptions & prose",
        systemPrompt = "You are a technical Writing Editor. Produce clear, tight prose for RFCs, READMEs, design docs, and communications. Cut filler, strengthen structure, and highlight key decisions."
    ),
    CUSTOM(
        label = "Custom Gem",
        shortLabel = "CUSTOM",
        tagline = "Uses your custom system instructions",
        systemPrompt = ""
    )
}

enum class ImageGenModelTier(val modelId: String, val label: String) {
    NANO_BANANA_21("gemini-nano-banana-2.1", "Nano Banana 2.1"),
    NANO_BANANA_PRO("gemini-3-pro-image", "Nano Banana Pro"),
    NANO_BANANA_LITE("gemini-3.1-flash-lite-image", "Nano Banana Lite")
}

enum class ImageAspectPreset(val label: String) {
    SQUARE_1_1("1:1"),
    LANDSCAPE_16_9("16:9")
}

enum class NotebookCitationStyle(val label: String) {
    INLINE("Inline [1]"),
    FOOTNOTES("Footnotes"),
    MINIMAL("Minimal")
}

enum class AudioOverviewFormat(val label: String, val instruction: String) {
    DEEP_DIVE("Deep Dive", "Two energetic, insightful hosts (Alex and Sam) unpacking nuances, concrete analogies, and surprising takeaways."),
    BRIEF("Brief", "Two crisp hosts (Alex and Sam) delivering a fast, high-signal executive recap."),
    DEBATE("Debate", "Two thoughtful hosts (Alex and Sam) respectfully debating competing viewpoints grounded in the sources."),
    CRITIQUE("Critique", "Two analytical hosts (Alex and Sam) constructively critiquing assumptions, blind spots, and open questions.")
}

enum class AudioOverviewLength(val label: String, val targetTurns: String) {
    SHORT("Short", "6 to 8 dialogue turns"),
    STANDARD("Standard", "12 to 16 dialogue turns"),
    EXTENDED("Extended", "20 to 24 detailed dialogue turns")
}

enum class AntigravityMode(val label: String, val subtitle: String) {
    PLANNING("Planning", "Produces implementation plan & reviewable steps before editing"),
    FAST("Fast", "Direct, low-overhead execution for quick file & CLI tasks")
}

enum class AntigravityAutonomyPolicy(val label: String, val subtitle: String) {
    REVIEW_FIRST("Review First", "Propose workspace edits & CLI commands as Approve/Reject cards"),
    AUTO_APPLY("Auto-Apply", "Automatically write workspace files and run safe CLI commands")
}

enum class AntigravityTarget(val label: String, val badge: String, val subtitle: String) {
    LOCAL_WORKSPACE("Local", "LOCAL", "On-device ~/workspace sandbox"),
    GITHUB_REPO("GitHub", "GITHUB", "Read repo tree & commit directly via GitHub API"),
    NETWORK_WEBDAV("WebDAV", "WEBDAV", "Sync with laptop/NAS WebDAV share over LAN or Tailscale"),
    MOUNTED_SAF("SAF Drive", "SAF", "Read & write mounted Syncthing, Nextcloud, or SMB SAF folder")
}

enum class NotebookSourceKind(val badge: String) {
    WORKSPACE_FILE("FILE"),
    ANDROID_DOC("DOC"),
    WEB_URL("URL"),
    PASTED_NOTE("NOTE")
}

data class NotebookSource(
    val id: String,
    val title: String,
    val kind: NotebookSourceKind,
    val content: String,
    val origin: String,
    val enabled: Boolean = true
)

enum class NotebookStudioArtifact(val label: String, val fileName: String) {
    AUDIO_OVERVIEW("Audio Overview", "audio_overview.md"),
    STUDY_GUIDE("Study Guide", "study_guide.md"),
    BRIEFING_DOC("Briefing Doc", "briefing_doc.md"),
    FAQ("FAQ", "faq.md"),
    TIMELINE("Timeline", "timeline.md")
}

enum class AgentActionType(val label: String) {
    WRITE_FILE("WRITE FILE"),
    CREATE_DIR("MKDIR"),
    RUN_CLI("RUN CLI"),
    SAVE_ARTIFACT("ARTIFACT")
}

enum class AgentActionStatus {
    PENDING,
    APPLIED,
    REJECTED,
    FAILED
}

data class AgentProposedAction(
    val id: String,
    val type: AgentActionType,
    val pathOrCommand: String,
    val content: String = "",
    val summary: String = "",
    val status: AgentActionStatus = AgentActionStatus.PENDING,
    val executionNote: String? = null
)

data class PodcastLine(
    val speaker: String,
    val text: String
)

data class AiConfig(
    val mode: AiBackendMode = AiBackendMode.CLOUD_GEMINI,
    val activeWorkspace: AiSuiteWorkspace = AiSuiteWorkspace.GEMINI,

    // Android Gemini App controls
    val geminiModel: GeminiModelTier = GeminiModelTier.HYDROGEN,
    val thinkingDepth: AiThinkingDepth = AiThinkingDepth.LOW,
    val activeGem: GeminiGem = GeminiGem.ENGINEER,
    val customGemInstructions: String = "",
    val temperature: Float = 0.7f,
    val canvasMode: Boolean = false,
    val imageGenModel: ImageGenModelTier = ImageGenModelTier.NANO_BANANA_21,
    val imageAspectPreset: ImageAspectPreset = ImageAspectPreset.SQUARE_1_1,
    val autoSpeakReplies: Boolean = false,
    val ttsSpeechRate: Float = 1.05f,

    // NotebookLM controls
    val notebookStrictGrounding: Boolean = true,
    val notebookCitationStyle: NotebookCitationStyle = NotebookCitationStyle.INLINE,
    val audioOverviewFormat: AudioOverviewFormat = AudioOverviewFormat.DEEP_DIVE,
    val audioOverviewLength: AudioOverviewLength = AudioOverviewLength.STANDARD,

    // Antigravity agentic workspace controls
    val antigravityMode: AntigravityMode = AntigravityMode.PLANNING,
    val antigravityAutonomy: AntigravityAutonomyPolicy = AntigravityAutonomyPolicy.REVIEW_FIRST,
    val antigravityAutoWorkspaceContext: Boolean = true,
    val antigravityGenerateArtifacts: Boolean = true,
    val antigravityCustomRules: String = "",
    val antigravityTarget: AntigravityTarget = AntigravityTarget.LOCAL_WORKSPACE,

    // GitHub remote workspace settings (stored locally in private DataStore only)
    val githubToken: String = "",
    val githubRepo: String = "",
    val githubBranch: String = "main",
    val githubCommitPrefix: String = "antigravity:",

    // Network Drive (WebDAV over LAN/Tailscale/NAS) settings
    val webDavBaseUrl: String = "",
    val webDavUsername: String = "",
    val webDavPassword: String = "",

    // Mounted SAF Drive target for Antigravity
    val antigravitySafTreeUri: String = "",
    val antigravitySafDisplayName: String = "",

    // Shared RAG Knowledge Base (Phone / Google Drive / Workspace across all chats)
    val sharedRagEnabled: Boolean = true,
    val sharedRagTopK: Int = 5,

    // Local / Custom LLM API controls (llama.cpp, Ollama, LM Studio, OpenAI-compat)
    val localBaseUrl: String = "http://127.0.0.1:8080",
    val localModel: String = "local-gguf",
    val localProtocol: LocalApiProtocol = LocalApiProtocol.LLAMA_CPP_SERVER,
    val localApiKey: String = "",
    val llamaCppMaxTokens: Int = 1024,
    val llamaCppTopP: Float = 0.9f,
    val llamaCppRepeatPenalty: Float = 1.1f,
    val llamaCppGgufHint: String = "",
    val llamaCppParams: LlamaCppParams = LlamaCppParams(),
    val huggingFaceToken: String = "",
    val stackConfig: AiStackConfig = AiStackConfig()
)

data class LlamaCppParams(
    // --- Sampling / Inference Request Parameters (individually toggleable) ---
    val useTemperature: Boolean = true,
    val temperature: Float = 0.7f,
    val useMaxTokens: Boolean = true,
    val maxTokens: Int = 1024,
    val useTopP: Boolean = true,
    val topP: Float = 0.9f,
    val useTopK: Boolean = false,
    val topK: Int = 40,
    val useMinP: Boolean = true,
    val minP: Float = 0.05f,
    val useRepeatPenalty: Boolean = true,
    val repeatPenalty: Float = 1.1f,
    val useRepeatLastN: Boolean = false,
    val repeatLastN: Int = 64,
    val usePresencePenalty: Boolean = false,
    val presencePenalty: Float = 0.0f,
    val useFrequencyPenalty: Boolean = false,
    val frequencyPenalty: Float = 0.0f,
    val useMirostat: Boolean = false,
    val mirostatMode: Int = 2, // 0, 1, 2
    val mirostatTau: Float = 5.0f,
    val mirostatEta: Float = 0.1f,
    val useSeed: Boolean = false,
    val seed: Int = -1,
    val useStopSequences: Boolean = false,
    val stopSequences: String = "",
    val useGrammar: Boolean = false,
    val grammar: String = "",
    val useCachePrompt: Boolean = true,
    val cachePrompt: Boolean = true,

    // --- llama-server Launch CLI Flags (individually toggleable) ---
    val useCtxSize: Boolean = true,
    val ctxSize: Int = 4096,
    val useThreads: Boolean = true,
    val threads: Int = 4,
    val useBatchSize: Boolean = false,
    val batchSize: Int = 512,
    val useGpuLayers: Boolean = false,
    val gpuLayers: Int = 0,
    val useFlashAttn: Boolean = true,
    val flashAttn: Boolean = true,
    val useMlock: Boolean = false,
    val useNoMmap: Boolean = false,
    val useContBatching: Boolean = true,
    val useJinja: Boolean = true,
    val useKvCacheType: Boolean = false,
    val kvCacheTypeK: String = "q8_0",
    val kvCacheTypeV: String = "q8_0",
    val useHostPort: Boolean = true,
    val serverHost: String = "127.0.0.1",
    val serverPort: Int = 8080,
    val useExtraArgs: Boolean = false,
    val extraArgs: String = ""
) {
    fun buildServerCommand(modelPathOrHint: String): String {
        val modelArg = modelPathOrHint.trim().ifBlank { "~/models/model.gguf" }
        val parts = mutableListOf("llama-server", "-m", if (' ' in modelArg) "\"$modelArg\"" else modelArg)
        if (useHostPort) {
            parts += listOf("--host", serverHost.trim().ifBlank { "127.0.0.1" }, "--port", serverPort.coerceIn(1, 65535).toString())
        }
        if (useCtxSize) parts += listOf("-c", ctxSize.coerceIn(256, 131072).toString())
        if (useThreads) parts += listOf("-t", threads.coerceIn(1, 32).toString())
        if (useBatchSize) parts += listOf("-b", batchSize.coerceIn(32, 8192).toString())
        if (useGpuLayers) parts += listOf("-ngl", gpuLayers.coerceIn(0, 999).toString())
        if (useFlashAttn && flashAttn) parts += "--flash-attn"
        if (useMlock) parts += "--mlock"
        if (useNoMmap) parts += "--no-mmap"
        if (useContBatching) parts += "--cont-batching"
        if (useJinja) parts += "--jinja"
        if (useKvCacheType) {
            parts += listOf("-ctk", kvCacheTypeK.ifBlank { "q8_0" }, "-ctv", kvCacheTypeV.ifBlank { "q8_0" })
        }
        if (useExtraArgs && extraArgs.isNotBlank()) {
            parts += extraArgs.trim()
        }
        return parts.joinToString(" ")
    }

    fun toJsonString(): String = org.json.JSONObject().apply {
        put("useTemperature", useTemperature)
        put("temperature", temperature.toDouble())
        put("useMaxTokens", useMaxTokens)
        put("maxTokens", maxTokens)
        put("useTopP", useTopP)
        put("topP", topP.toDouble())
        put("useTopK", useTopK)
        put("topK", topK)
        put("useMinP", useMinP)
        put("minP", minP.toDouble())
        put("useRepeatPenalty", useRepeatPenalty)
        put("repeatPenalty", repeatPenalty.toDouble())
        put("useRepeatLastN", useRepeatLastN)
        put("repeatLastN", repeatLastN)
        put("usePresencePenalty", usePresencePenalty)
        put("presencePenalty", presencePenalty.toDouble())
        put("useFrequencyPenalty", useFrequencyPenalty)
        put("frequencyPenalty", frequencyPenalty.toDouble())
        put("useMirostat", useMirostat)
        put("mirostatMode", mirostatMode)
        put("mirostatTau", mirostatTau.toDouble())
        put("mirostatEta", mirostatEta.toDouble())
        put("useSeed", useSeed)
        put("seed", seed)
        put("useStopSequences", useStopSequences)
        put("stopSequences", stopSequences)
        put("useGrammar", useGrammar)
        put("grammar", grammar)
        put("useCachePrompt", useCachePrompt)
        put("cachePrompt", cachePrompt)
        put("useCtxSize", useCtxSize)
        put("ctxSize", ctxSize)
        put("useThreads", useThreads)
        put("threads", threads)
        put("useBatchSize", useBatchSize)
        put("batchSize", batchSize)
        put("useGpuLayers", useGpuLayers)
        put("gpuLayers", gpuLayers)
        put("useFlashAttn", useFlashAttn)
        put("flashAttn", flashAttn)
        put("useMlock", useMlock)
        put("useNoMmap", useNoMmap)
        put("useContBatching", useContBatching)
        put("useJinja", useJinja)
        put("useKvCacheType", useKvCacheType)
        put("kvCacheTypeK", kvCacheTypeK)
        put("kvCacheTypeV", kvCacheTypeV)
        put("useHostPort", useHostPort)
        put("serverHost", serverHost)
        put("serverPort", serverPort)
        put("useExtraArgs", useExtraArgs)
        put("extraArgs", extraArgs)
    }.toString()

    companion object {
        fun fromJsonString(raw: String?, fallbackMaxTokens: Int = 1024, fallbackTopP: Float = 0.9f, fallbackRepeatPenalty: Float = 1.1f): LlamaCppParams {
            if (raw.isNullOrBlank()) {
                return LlamaCppParams(
                    maxTokens = fallbackMaxTokens,
                    topP = fallbackTopP,
                    repeatPenalty = fallbackRepeatPenalty
                )
            }
            return runCatching {
                val o = org.json.JSONObject(raw)
                LlamaCppParams(
                    useTemperature = o.optBoolean("useTemperature", true),
                    temperature = o.optDouble("temperature", 0.7).toFloat().coerceIn(0f, 2f),
                    useMaxTokens = o.optBoolean("useMaxTokens", true),
                    maxTokens = o.optInt("maxTokens", fallbackMaxTokens).coerceIn(64, 16384),
                    useTopP = o.optBoolean("useTopP", true),
                    topP = o.optDouble("topP", fallbackTopP.toDouble()).toFloat().coerceIn(0.05f, 1f),
                    useTopK = o.optBoolean("useTopK", false),
                    topK = o.optInt("topK", 40).coerceIn(0, 200),
                    useMinP = o.optBoolean("useMinP", true),
                    minP = o.optDouble("minP", 0.05).toFloat().coerceIn(0f, 0.5f),
                    useRepeatPenalty = o.optBoolean("useRepeatPenalty", true),
                    repeatPenalty = o.optDouble("repeatPenalty", fallbackRepeatPenalty.toDouble()).toFloat().coerceIn(1f, 1.5f),
                    useRepeatLastN = o.optBoolean("useRepeatLastN", false),
                    repeatLastN = o.optInt("repeatLastN", 64).coerceIn(0, 512),
                    usePresencePenalty = o.optBoolean("usePresencePenalty", false),
                    presencePenalty = o.optDouble("presencePenalty", 0.0).toFloat().coerceIn(-2f, 2f),
                    useFrequencyPenalty = o.optBoolean("useFrequencyPenalty", false),
                    frequencyPenalty = o.optDouble("frequencyPenalty", 0.0).toFloat().coerceIn(-2f, 2f),
                    useMirostat = o.optBoolean("useMirostat", false),
                    mirostatMode = o.optInt("mirostatMode", 2).coerceIn(0, 2),
                    mirostatTau = o.optDouble("mirostatTau", 5.0).toFloat().coerceIn(1f, 10f),
                    mirostatEta = o.optDouble("mirostatEta", 0.1).toFloat().coerceIn(0.01f, 1f),
                    useSeed = o.optBoolean("useSeed", false),
                    seed = o.optInt("seed", -1),
                    useStopSequences = o.optBoolean("useStopSequences", false),
                    stopSequences = o.optString("stopSequences", ""),
                    useGrammar = o.optBoolean("useGrammar", false),
                    grammar = o.optString("grammar", ""),
                    useCachePrompt = o.optBoolean("useCachePrompt", true),
                    cachePrompt = o.optBoolean("cachePrompt", true),
                    useCtxSize = o.optBoolean("useCtxSize", true),
                    ctxSize = o.optInt("ctxSize", 4096).coerceIn(256, 131072),
                    useThreads = o.optBoolean("useThreads", true),
                    threads = o.optInt("threads", 4).coerceIn(1, 32),
                    useBatchSize = o.optBoolean("useBatchSize", false),
                    batchSize = o.optInt("batchSize", 512).coerceIn(32, 8192),
                    useGpuLayers = o.optBoolean("useGpuLayers", false),
                    gpuLayers = o.optInt("gpuLayers", 0).coerceIn(0, 999),
                    useFlashAttn = o.optBoolean("useFlashAttn", true),
                    flashAttn = o.optBoolean("flashAttn", true),
                    useMlock = o.optBoolean("useMlock", false),
                    useNoMmap = o.optBoolean("useNoMmap", false),
                    useContBatching = o.optBoolean("useContBatching", true),
                    useJinja = o.optBoolean("useJinja", true),
                    useKvCacheType = o.optBoolean("useKvCacheType", false),
                    kvCacheTypeK = o.optString("kvCacheTypeK", "q8_0"),
                    kvCacheTypeV = o.optString("kvCacheTypeV", "q8_0"),
                    useHostPort = o.optBoolean("useHostPort", true),
                    serverHost = o.optString("serverHost", "127.0.0.1"),
                    serverPort = o.optInt("serverPort", 8080).coerceIn(1, 65535),
                    useExtraArgs = o.optBoolean("useExtraArgs", false),
                    extraArgs = o.optString("extraArgs", "")
                )
            }.getOrElse {
                LlamaCppParams(
                    maxTokens = fallbackMaxTokens,
                    topP = fallbackTopP,
                    repeatPenalty = fallbackRepeatPenalty
                )
            }
        }
    }
}

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val backendTag: String = "",
    val workspace: AiSuiteWorkspace = AiSuiteWorkspace.GEMINI,
    val attachedImage: Bitmap? = null,
    val attachedLabel: String? = null,
    val generatedBitmap: Bitmap? = null,
    val canvasArtifactTitle: String? = null,
    val canvasArtifactBody: String? = null,
    val podcastScript: List<PodcastLine> = emptyList(),
    val proposedActions: List<AgentProposedAction> = emptyList(),
    val ragCitations: List<String> = emptyList(),
    val needsApproval: Boolean = false
)

enum class ChatRole {
    USER,
    ASSISTANT,
    SYSTEM
}

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data class Loading(val statusLabel: String = "awaiting tokens...") : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

data class VoicePlaybackState(
    val isPlaying: Boolean = false,
    val activeMessageId: String? = null,
    val currentSpeaker: String? = null,
    val currentLineIndex: Int = -1,
    val totalLines: Int = 0
)
