package com.example.domain

import com.example.ai.AiStackConfig
import com.example.ai.AiStackSnapshot
import com.example.ai.ChatMessage
import com.example.ai.ChatRole
import com.example.ai.StackTargetMode
import com.example.ai.WatchAgentState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Client for the 3-layer self-hosted AI Stack over Tailscale/LAN:
 * - Layer 0: Lodestone Gateway (:8000) — /health, /v1/models, /v1/chat/completions, /v1/embeddings
 * - Layer 1: StoneSage Server (:8888) — /v1/models, /v1/chat/completions, /api/health, /api/apps, /api/boost/status, /api/engines/lease, /api/idle-gate, /api/souls
 * - Layer 2: Hearth (/api/ha-presence/status, /api/frigate/presence) & Grove (/api/garden/status, /api/garden/board)
 */
class AiStackClient {

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val chatClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private fun getRequest(url: String, bearerToken: String): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "TermHome-Stack/1.0")
            .get()
        if (bearerToken.isNotBlank()) {
            builder.header("Authorization", "Bearer ${bearerToken.trim()}")
        }
        return builder.build()
    }

    private fun fetchJsonOrNull(url: String, bearerToken: String): JSONObject? {
        if (url.isBlank()) return null
        return runCatching {
            probeClient.newCall(getRequest(url, bearerToken)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty().trim()
                if (raw.startsWith("{")) JSONObject(raw) else null
            }
        }.getOrNull()
    }

    suspend fun probeStack(config: AiStackConfig): Result<AiStackSnapshot> = withContext(Dispatchers.IO) {
        if (!config.isConfigured()) {
            return@withContext Result.failure(IllegalArgumentException("AI Stack Tailscale/LAN host is not configured."))
        }
        try {
            val lsBase = config.lodestoneBaseUrl()
            val ssBase = config.stoneSageBaseUrl()

            coroutineScope {
                val lsHealthJob = async { fetchJsonOrNull("$lsBase/health", "") }
                val lsModelsJob = async { fetchJsonOrNull("$lsBase/v1/models", config.lodestoneApiKey) }
                val ssHealthJob = async { fetchJsonOrNull("$ssBase/api/health", config.stoneSageApiKey) }
                val ssModelsJob = async { fetchJsonOrNull("$ssBase/v1/models", config.stoneSageApiKey) }
                val ssAppsJob = async { fetchJsonOrNull("$ssBase/api/apps", config.stoneSageApiKey) }
                val idleGateJob = async { fetchJsonOrNull("$ssBase/api/idle-gate", config.stoneSageApiKey) }
                val boostJob = async { fetchJsonOrNull("$ssBase/api/boost/status", config.stoneSageApiKey) }
                val groveJob = async { fetchJsonOrNull("$ssBase/api/garden/worker/status", config.stoneSageApiKey) }
                val traceJob = async { fetchJsonOrNull("$ssBase/api/courage/trace/summary", config.stoneSageApiKey) }

                val lsHealth = lsHealthJob.await()
                val lsModelsJson = lsModelsJob.await()
                val ssHealth = ssHealthJob.await()
                val ssModelsJson = ssModelsJob.await()
                val ssApps = ssAppsJob.await()
                val idleGate = idleGateJob.await()
                val boost = boostJob.await()
                val grove = groveJob.await()
                val trace = traceJob.await()

                val lodestoneHealthy = lsHealth != null || lsModelsJson != null
                val stoneSageHealthy = ssHealth != null || ssModelsJson != null

                val lsModels = parseModelIds(lsModelsJson)
                val ssAgents = parseModelIds(ssModelsJson)

                val apps = mutableListOf<String>()
                val appsArr = ssApps?.optJSONArray("apps")
                if (appsArr != null) {
                    for (i in 0 until appsArr.length()) {
                        val item = appsArr.opt(i)
                        val name = when (item) {
                            is JSONObject -> item.optString("id", item.optString("name", ""))
                            is String -> item
                            else -> ""
                        }.trim()
                        if (name.isNotEmpty() && name !in apps) apps += name
                    }
                }

                // Build dynamic agent roster matching watch_status.py conventions
                val roster = mutableListOf<WatchAgentState>()
                val upstreams = lsHealth?.optJSONObject("upstreams") ?: lsHealth
                fun upstreamStatus(key: String, presentInModels: Boolean): String {
                    val v = upstreams?.opt(key)
                    return when {
                        v is Boolean -> if (v) "idle" else "err"
                        v is String -> when (v.lowercase()) {
                            "ok", "healthy", "up" -> "idle"
                            "busy", "running", "run" -> "run"
                            else -> "err"
                        }
                        presentInModels -> "idle"
                        else -> "err"
                    }
                }

                if (lodestoneHealthy) {
                    roster += WatchAgentState(
                        name = "coordinator",
                        status = upstreamStatus("coordinator", "coordinator" in lsModels),
                        detail = lsModels.firstOrNull { it != "coordinator" && it != "worker" && it != "vision" }.orEmpty(),
                        archetype = "engineer"
                    )
                    if ("worker" in lsModels || upstreams?.has("worker") == true) {
                        roster += WatchAgentState(
                            name = "worker",
                            status = upstreamStatus("worker", "worker" in lsModels),
                            archetype = "robot"
                        )
                    }
                    if ("vision" in lsModels || upstreams?.has("vision") == true) {
                        roster += WatchAgentState(
                            name = "vision",
                            status = upstreamStatus("vision", "vision" in lsModels),
                            archetype = "animal"
                        )
                    }
                }

                if (stoneSageHealthy) {
                    val pendingApprovals = idleGate?.optInt("pending_approvals", 0)
                        ?: ssHealth?.optInt("pending_approvals", 0)
                        ?: 0
                    val computerStatus = if (pendingApprovals > 0) "wait" else "idle"
                    roster += WatchAgentState(
                        name = "computer",
                        status = computerStatus,
                        detail = if (pendingApprovals > 0) "$pendingApprovals ask" else "ready",
                        avatarEmoji = "🏠"
                    )
                    // Include additional StoneSage agents (e.g. atlas, imported souls) dynamically
                    ssAgents
                        .filterNot { it.equals("courage-computer", ignoreCase = true) || it.equals("computer", ignoreCase = true) }
                        .take(3)
                        .forEach { agentId ->
                            val arch = if (agentId.equals("atlas", ignoreCase = true)) "hero" else "scholar"
                            roster += WatchAgentState(
                                name = agentId,
                                status = "idle",
                                archetype = arch
                            )
                        }
                }

                if (boost != null) {
                    val boostActive = boost.optBoolean("active", false) || boost.optBoolean("enabled", false)
                    roster += WatchAgentState(
                        name = "boost",
                        status = if (boostActive) "run" else "idle",
                        archetype = "cyber_synth"
                    )
                }

                if (grove != null || apps.any { it.equals("grove", ignoreCase = true) }) {
                    val running = grove?.optBoolean("running", false) == true ||
                        grove?.optString("state", "").equals("running", ignoreCase = true) ||
                        !grove?.optString("session_id", "").isNullOrBlank()
                    roster += WatchAgentState(
                        name = "grove",
                        status = if (running) "run" else if (grove != null) "idle" else "err",
                        archetype = "mystic"
                    )
                }

                val pendingApprovals = idleGate?.optInt("pending_approvals", 0)
                    ?: ssHealth?.optInt("pending_approvals", 0)
                    ?: 0
                val idleOpen = when {
                    idleGate == null -> null
                    idleGate.has("idle") -> idleGate.optBoolean("idle")
                    idleGate.has("allowed") -> idleGate.optBoolean("allowed")
                    idleGate.has("open") -> idleGate.optBoolean("open")
                    else -> null
                }
                val recentTps = trace?.optDouble("tps", Double.NaN)
                    ?.takeIf { !it.isNaN() && it > 0.0 }
                    ?.toFloat()

                val reachable = lodestoneHealthy || stoneSageHealthy
                val summary = buildList {
                    add(if (lodestoneHealthy) "Lodestone OK (${lsModels.size}m)" else "Lodestone OFF")
                    add(if (stoneSageHealthy) "StoneSage OK (${ssAgents.size}a)" else "StoneSage OFF")
                    if (apps.isNotEmpty()) add("apps:${apps.joinToString(",")}")
                    if (pendingApprovals > 0) add("!$pendingApprovals approval")
                }.joinToString(" • ")

                Result.success(
                    AiStackSnapshot(
                        isReachable = reachable,
                        lodestoneHealthy = lodestoneHealthy,
                        stoneSageHealthy = stoneSageHealthy,
                        installedApps = apps,
                        agents = roster,
                        pendingApprovals = pendingApprovals,
                        recentTps = recentTps,
                        idleGateOpen = idleOpen,
                        discoveredLodestoneModels = lsModels,
                        discoveredStoneSageAgents = ssAgents,
                        lastUpdatedMs = System.currentTimeMillis(),
                        summary = summary
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun streamStackChat(
        config: AiStackConfig,
        history: List<ChatMessage>,
        userPrompt: String,
        sharedRagContext: String = "",
        forceTargetMode: StackTargetMode? = null,
        onChunk: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (!config.isConfigured()) {
            throw IllegalStateException("AI Stack host is not configured. Set your Tailscale IP in Settings -> STACK.")
        }
        val mode = forceTargetMode ?: config.targetMode
        val baseUrl = when (mode) {
            StackTargetMode.STONESAGE_AGENT -> config.stoneSageBaseUrl()
            StackTargetMode.LODESTONE_GATEWAY -> config.lodestoneBaseUrl()
        }
        val apiKey = when (mode) {
            StackTargetMode.STONESAGE_AGENT -> config.stoneSageApiKey
            StackTargetMode.LODESTONE_GATEWAY -> config.lodestoneApiKey
        }
        val modelId = when (mode) {
            StackTargetMode.STONESAGE_AGENT -> config.stoneSageAgentId.ifBlank { "courage-computer" }
            StackTargetMode.LODESTONE_GATEWAY -> config.lodestoneRole.ifBlank { "coordinator" }
        }
        val endpoint = "$baseUrl/v1/chat/completions"

        val messages = JSONArray()
        if (mode == StackTargetMode.LODESTONE_GATEWAY) {
            val sys = buildString {
                append("You are TermHome AI routed through Lodestone Gateway ($modelId). Be concise and accurate.")
                if (sharedRagContext.isNotBlank()) {
                    append("\n\n=== SHARED KNOWLEDGE BASE ===\n")
                    append(sharedRagContext)
                }
            }
            messages.put(JSONObject().put("role", "system").put("content", sys))
        }

        history
            .filter { it.role == ChatRole.USER || it.role == ChatRole.ASSISTANT }
            .takeLast(12)
            .forEach { msg ->
                messages.put(
                    JSONObject()
                        .put("role", if (msg.role == ChatRole.USER) "user" else "assistant")
                        .put("content", msg.content)
                )
            }

        // StoneSage agent_api.py intentionally strips system messages so the agent's soul owns the persona.
        // Inject Shared RAG context into the user message when enabled.
        val finalUserPrompt = if (
            mode == StackTargetMode.STONESAGE_AGENT &&
            config.injectRagIntoUserPrompt &&
            sharedRagContext.isNotBlank()
        ) {
            "[Attached Phone Context]\n${sharedRagContext.take(3000)}\n\n[Request]\n$userPrompt"
        } else {
            userPrompt
        }
        messages.put(JSONObject().put("role", "user").put("content", finalUserPrompt))

        val payload = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("stream", true)

        val sessionId = config.sessionId.trim()
        if (sessionId.isNotEmpty()) {
            payload.put("user", sessionId)
        }

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "text/event-stream, application/json")
            .header("User-Agent", "TermHome-Stack/1.0")

        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        if (sessionId.isNotEmpty()) {
            reqBuilder.header("X-Session-Id", sessionId)
        }

        chatClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty().take(240)
                throw IllegalStateException("AI Stack HTTP ${resp.code} ($endpoint): ${errBody.ifBlank { resp.message }}")
            }
            val body = resp.body ?: throw IllegalStateException("AI Stack returned an empty response body.")
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val accumulated = StringBuilder()

            if ("application/json" in contentType && "stream" !in contentType) {
                val raw = body.string()
                val text = extractChatText(raw)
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
                                val delta = extractStreamDelta(jsonLine)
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
                throw IllegalStateException("AI Stack completed without returning text.")
            }
            accumulated.toString()
        }
    }

    suspend fun fetchRawEndpoint(
        config: AiStackConfig,
        useLodestone: Boolean,
        path: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.isConfigured()) {
                throw IllegalStateException("AI Stack host not configured. Open Settings -> STACK.")
            }
            val base = if (useLodestone) config.lodestoneBaseUrl() else config.stoneSageBaseUrl()
            val token = if (useLodestone) config.lodestoneApiKey else config.stoneSageApiKey
            val cleanPath = if (path.startsWith("/")) path else "/$path"
            probeClient.newCall(getRequest("$base$cleanPath", token)).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} from $cleanPath: ${body.take(180)}")
                }
                body
            }
        }
    }

    private fun parseModelIds(json: JSONObject?): List<String> {
        val data = json?.optJSONArray("data") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until data.length()) {
            val id = data.optJSONObject(i)?.optString("id", "").orEmpty().trim()
            if (id.isNotEmpty() && id !in out) out += id
        }
        return out
    }

    private fun extractStreamDelta(jsonLine: String): String {
        return runCatching {
            val obj = JSONObject(jsonLine)
            val first = obj.optJSONArray("choices")?.optJSONObject(0)
            first?.optJSONObject("delta")?.optString("content").orEmpty()
                .ifEmpty { first?.optJSONObject("message")?.optString("content").orEmpty() }
                .ifEmpty { obj.optString("content") }
        }.getOrDefault("")
    }

    private fun extractChatText(rawJson: String): String {
        return runCatching {
            val obj = JSONObject(rawJson)
            obj.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
                .ifEmpty { obj.optString("content") }
        }.getOrDefault("")
    }

    companion object {
        private val APPROVAL_PATTERNS = listOf(
            Regex("\\bshall i\\b", RegexOption.IGNORE_CASE),
            Regex("\\bshould i\\b", RegexOption.IGNORE_CASE),
            Regex("\\bapprove\\b", RegexOption.IGNORE_CASE),
            Regex("\\bconfirm\\b.*\\?", RegexOption.IGNORE_CASE),
            Regex("\\byes\\s*/\\s*no\\b", RegexOption.IGNORE_CASE),
            Regex("\\breply\\s+[\"']?yes[\"']?", RegexOption.IGNORE_CASE)
        )

        fun detectApprovalPrompt(text: String): Boolean {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return false
            return APPROVAL_PATTERNS.any { it.containsMatchIn(trimmed) }
        }
    }
}
