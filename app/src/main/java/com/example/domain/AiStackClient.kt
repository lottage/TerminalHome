package com.example.domain

import com.example.ai.AiStackConfig
import com.example.ai.AiStackSnapshot
import com.example.ai.ChatMessage
import com.example.ai.ChatRole
import com.example.ai.GroveApprovalItem
import com.example.ai.GroveApprovalKind
import com.example.ai.GroveResidentDossier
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
                val commonsWorldJob = async { fetchJsonOrNull("$ssBase/api/commons/world", config.stoneSageApiKey) }
                val bridgeAgentsJob = async {
                    val wb = normalizeBridgeBaseUrl(config.watchBridgeUrl)
                    if (wb.isNotBlank()) fetchJsonOrNull("$wb/watch/agents", config.watchBridgeToken) else null
                }
                val traceJob = async { fetchJsonOrNull("$ssBase/api/courage/trace/summary", config.stoneSageApiKey) }

                val lsHealth = lsHealthJob.await()
                val lsModelsJson = lsModelsJob.await()
                val ssHealth = ssHealthJob.await()
                val ssModelsJson = ssModelsJob.await()
                val ssApps = ssAppsJob.await()
                val idleGate = idleGateJob.await()
                val boost = boostJob.await()
                val grove = groveJob.await()
                val commonsWorld = commonsWorldJob.await()
                val bridgeAgentsJson = bridgeAgentsJob.await()
                val trace = traceJob.await()

                val lodestoneHealthy = lsHealth != null || lsModelsJson != null
                val stoneSageHealthy = ssHealth != null || ssModelsJson != null || commonsWorld != null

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

                val (parsedResidents, parsedApprovals) = when {
                    commonsWorld != null -> parseGroveWorldJson(commonsWorld)
                    bridgeAgentsJson != null -> parseWatchBridgeAgentsJson(bridgeAgentsJson) to emptyList()
                    else -> emptyList<GroveResidentDossier>() to emptyList()
                }

                if (parsedResidents.isNotEmpty()) {
                    val existingLower = roster.map { it.name.lowercase() }.toMutableSet()
                    parsedResidents.forEach { res ->
                        if (res.name.lowercase() !in existingLower) {
                            existingLower += res.name.lowercase()
                            roster += WatchAgentState(
                                name = res.name,
                                status = res.status,
                                detail = "@${res.zone} ${res.statusLine}".trim(),
                                archetype = res.archetype
                            )
                        }
                    }
                } else if (grove != null || apps.any { it.equals("grove", ignoreCase = true) || it.equals("commons", ignoreCase = true) }) {
                    val running = grove?.optBoolean("running", false) == true ||
                        grove?.optString("state", "").equals("running", ignoreCase = true) ||
                        !grove?.optString("session_id", "").isNullOrBlank()
                    roster += WatchAgentState(
                        name = "grove",
                        status = if (running) "run" else if (grove != null) "idle" else "err",
                        archetype = "mystic"
                    )
                }

                val basePendingApprovals = idleGate?.optInt("pending_approvals", 0)
                    ?: ssHealth?.optInt("pending_approvals", 0)
                    ?: 0
                val pendingApprovals = basePendingApprovals + parsedApprovals.size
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

                val reachable = lodestoneHealthy || stoneSageHealthy || parsedResidents.isNotEmpty()
                val summary = buildList {
                    add(if (lodestoneHealthy) "Lodestone OK (${lsModels.size}m)" else "Lodestone OFF")
                    add(if (stoneSageHealthy) "StoneSage OK (${ssAgents.size}a)" else "StoneSage OFF")
                    if (parsedResidents.isNotEmpty()) add("Grove:${parsedResidents.size} souls")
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
                        groveResidents = parsedResidents,
                        groveApprovals = parsedApprovals,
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

    suspend fun decideGroveApproval(
        config: AiStackConfig,
        item: GroveApprovalItem,
        optionLabel: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.isConfigured()) {
                throw IllegalStateException("AI Stack host not configured. Open Settings -> STACK.")
            }
            val ssBase = config.stoneSageBaseUrl()
            val choiceLow = optionLabel.lowercase()
            val (endpoint, payload) = when (item.kind) {
                GroveApprovalKind.TOOL_REQUEST -> {
                    val status = when {
                        "decline" in choiceLow -> "declined"
                        "noted" in choiceLow || "encourage" in choiceLow || "hold" in choiceLow -> "noted"
                        else -> "granted"
                    }
                    val skipTool = "only" in choiceLow
                    val replyNote = when {
                        "encourage" in choiceLow -> "Encouraged by Steward from TerminalHome!"
                        status == "declined" -> "Declined by Steward from TerminalHome."
                        status == "noted" -> "Noted by Steward from TerminalHome."
                        skipTool -> "Granted (without auto-tool) from TerminalHome."
                        else -> "Granted by Steward from TerminalHome!"
                    }
                    "$ssBase/api/commons/requests/decide" to JSONObject().apply {
                        put("request_id", item.id)
                        put("status", status)
                        put("steward_reply", replyNote)
                        put("skip_suggested_tool", skipTool)
                    }
                }
                GroveApprovalKind.OFFSPRING -> {
                    val status = if ("decline" in choiceLow) "declined" else "approved"
                    val edits = JSONObject()
                    when {
                        "garden" in choiceLow -> edits.put("zone", "reading_garden")
                        "agora" in choiceLow -> edits.put("zone", "agora")
                        "atelier" in choiceLow -> edits.put("zone", "makers_atelier")
                    }
                    "$ssBase/api/commons/offspring/decide" to JSONObject().apply {
                        put("proposal_id", item.id)
                        put("status", status)
                        if (edits.length() > 0) put("edits", edits)
                        put("steward_note", "${optionLabel.trim()} via TerminalHome.")
                    }
                }
            }
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", "TermHome-Stack/1.0")
            if (config.stoneSageApiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${config.stoneSageApiKey.trim()}")
            }
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: ${raw.take(180)}")
                }
                "Grove ${item.kind.badge}: ${item.title} -> $optionLabel"
            }
        }
    }

    suspend fun triggerGroveResidentAction(
        config: AiStackConfig,
        residentId: String,
        actionOp: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.isConfigured()) {
                throw IllegalStateException("AI Stack host not configured. Open Settings -> STACK.")
            }
            val ssBase = config.stoneSageBaseUrl()
            val opLow = actionOp.trim().lowercase()
            val (endpoint, payload) = when (opLow) {
                "wake", "run" -> "$ssBase/api/commons/session/run" to JSONObject().apply {
                    put("residents", JSONArray().put(residentId))
                    put("max_agents", 1)
                    put("max_steps", 6)
                    put("cycle_kind", "act")
                }
                "ruminate" -> "$ssBase/api/commons/session/run" to JSONObject().apply {
                    put("residents", JSONArray().put(residentId))
                    put("max_agents", 1)
                    put("max_steps", 3)
                    put("cycle_kind", "ruminate")
                }
                else -> {
                    val handAction = when (opLow) {
                        "nectar", "drop_nectar" -> "drop_nectar"
                        "beckon" -> "beckon"
                        "scold" -> "scold"
                        else -> "praise"
                    }
                    "$ssBase/api/commons/hand" to JSONObject().apply {
                        put("action", handAction)
                        put("resident_id", residentId)
                        put("zone", "agora")
                    }
                }
            }
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", "TermHome-Stack/1.0")
            if (config.stoneSageApiKey.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${config.stoneSageApiKey.trim()}")
            }
            val client = if (opLow in listOf("wake", "run", "ruminate")) chatClient else probeClient
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: ${raw.take(180)}")
                }
                "Action '$actionOp' executed for $residentId"
            }
        }
    }

    private fun normalizeBridgeBaseUrl(rawUrl: String): String {
        val clean = rawUrl.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "http://$clean"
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
        private val SKILL_SHORT_NAMES = mapOf(
            "mining_forging" to "Mine",
            "smithing_mechanics" to "Smith",
            "archival_lore" to "Lore",
            "architecture_carpentry" to "Arch",
            "arcane_gamecraft" to "Arcane",
            "botany_herbalism" to "Botany",
            "barter_stewardship" to "Barter",
            "mentorship" to "Mentor"
        )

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

        fun parseGroveWorldJson(worldJson: JSONObject): Pair<List<GroveResidentDossier>, List<GroveApprovalItem>> {
            val residentsArr = worldJson.optJSONArray("residents") ?: JSONArray()
            val exhibitsArr = worldJson.optJSONArray("exhibits") ?: JSONArray()
            val chatsArr = worldJson.optJSONArray("chat") ?: JSONArray()
            val requestsArr = worldJson.optJSONArray("requests") ?: JSONArray()
            val proposalsArr = worldJson.optJSONArray("offspring_proposals") ?: JSONArray()

            val approvals = mutableListOf<GroveApprovalItem>()
            val waitingIds = mutableSetOf<String>()

            for (i in 0 until requestsArr.length()) {
                val rq = requestsArr.optJSONObject(i) ?: continue
                if (rq.optString("status", "") != "pending") continue
                val reqId = rq.optString("id", "").trim()
                if (reqId.isEmpty()) continue
                val authorId = rq.optString("author_id", "").lowercase()
                if (authorId.isNotEmpty()) waitingIds += authorId
                val authorName = rq.optString("author_name", "Resident").ifBlank { "Resident" }
                val sugTool = rq.optJSONObject("suggested_tool")?.optString("name", "").orEmpty().trim()
                val opts = if (sugTool.isNotEmpty()) {
                    listOf("Grant + Tool", "Grant Only", "Noted", "Encourage", "Decline")
                } else {
                    listOf("Grant", "Noted", "Encourage", "Hold", "Decline")
                }
                approvals += GroveApprovalItem(
                    id = reqId,
                    kind = GroveApprovalKind.TOOL_REQUEST,
                    authorOrParents = authorName,
                    title = rq.optString("title", "Tool / Capability Request").ifBlank { "Tool Request" },
                    summary = rq.optString("rationale", "").trim(),
                    suggestedToolName = sugTool,
                    options = opts,
                    watchId = rq.optString("watch_id", "")
                )
            }

            for (i in 0 until proposalsArr.length()) {
                val pr = proposalsArr.optJSONObject(i) ?: continue
                if (pr.optString("status", "") != "pending") continue
                val propId = pr.optString("id", "").trim()
                if (propId.isEmpty()) continue
                val parentIdsArr = pr.optJSONArray("parent_ids")
                if (parentIdsArr != null) {
                    for (j in 0 until parentIdsArr.length()) {
                        val pid = parentIdsArr.optString(j, "").lowercase()
                        if (pid.isNotEmpty()) waitingIds += pid
                    }
                }
                val parentNamesArr = pr.optJSONArray("parent_names")
                val parentsLabel = buildList {
                    if (parentNamesArr != null) {
                        for (j in 0 until parentNamesArr.length()) {
                            val pn = parentNamesArr.optString(j, "").trim()
                            if (pn.isNotEmpty()) add(pn)
                        }
                    }
                }.joinToString(" & ").ifBlank { "Grove Pair" }
                val childName = pr.optString("child_name", "Child").ifBlank { "Child" }
                val role = pr.optString("role", "Gen-3 Soul")
                val summary = pr.optString("pitch", pr.optString("rationale", "Proposed Generation-3 soul ($role).")).trim()
                approvals += GroveApprovalItem(
                    id = propId,
                    kind = GroveApprovalKind.OFFSPRING,
                    authorOrParents = parentsLabel,
                    title = "Awaken '$childName' ($role)",
                    summary = summary,
                    options = listOf("Bless Child", "Bless @ Garden", "Bless @ Agora", "Bless @ Atelier", "Decline"),
                    watchId = pr.optString("watch_id", "")
                )
            }

            val dossiers = mutableListOf<GroveResidentDossier>()
            for (i in 0 until residentsArr.length()) {
                val r = residentsArr.optJSONObject(i) ?: continue
                val rid = r.optString("id", "").trim().lowercase()
                val name = r.optString("name", rid).ifBlank { rid }
                if (name.isBlank()) continue
                val zone = r.optString("zone", "agora").ifBlank { "agora" }
                val arch = r.optJSONObject("avatar")?.optString("archetype", "grove").orEmpty().lowercase().ifBlank { "grove" }
                val sm = r.optJSONObject("soul_matrix")
                val pkg = sm?.optJSONObject("radiant_package")
                val posture = pkg?.optString("posture", "standing").orEmpty()
                val rawStatus = r.optString("status", "").ifBlank { pkg?.optString("label", "active").orEmpty() }
                val statusState = when {
                    rid in waitingIds -> "wait"
                    r.optBoolean("is_resting", false) ||
                        posture in listOf("sleeping", "seated") ||
                        rawStatus.contains("rest", ignoreCase = true) ||
                        rawStatus.contains("sleep", ignoreCase = true) -> "idle"
                    else -> "run"
                }

                val bc = sm?.optJSONObject("biochem")
                val civ = r.optJSONObject("civilization") ?: sm?.optJSONObject("civilization")
                val atpPct = ((bc?.optDouble("atp_energy", 0.78) ?: 0.78) * 100.0).toInt().coerceIn(0, 100)
                val gluPct = ((civ?.optDouble("glucose", 0.72) ?: 0.72) * 100.0).toInt().coerceIn(0, 100)
                val coins = civ?.optInt("coins", 15) ?: 15
                val vitalsStr = "ATP $atpPct% • Glu $gluPct% • ${coins}c"

                val skillsObj = civ?.optJSONObject("skills")
                val skillPairs = mutableListOf<Triple<String, Int, Double>>()
                if (skillsObj != null) {
                    val keys = skillsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val sv = skillsObj.optJSONObject(k)
                        val lvl = sv?.optInt("level", 1) ?: 1
                        val xp = sv?.optDouble("xp", 0.0) ?: 0.0
                        skillPairs += Triple(k, lvl, xp)
                    }
                }
                val skillsStr = skillPairs
                    .sortedWith(compareByDescending<Triple<String, Int, Double>> { it.second }.thenByDescending { it.third })
                    .take(4)
                    .joinToString(" • ") { (k, lvl, _) ->
                        val short = SKILL_SHORT_NAMES[k] ?: k.take(5).replaceFirstChar { it.uppercase() }
                        "$short:L$lvl"
                    }

                val df = civ?.optJSONObject("day_fortune")
                val fortuneStr = df?.optString("label", "")?.takeIf { it.isNotBlank() }?.let { lbl ->
                    val mult = df.optDouble("xp_mult", 1.0)
                    "$lbl (${String.format(java.util.Locale.US, "%.2fx", mult)} XP)"
                }.orEmpty()

                val goalStr = r.optJSONObject("goal")?.optString("title", "").orEmpty().trim()

                val bmsObj = r.optJSONObject("library_bookmarks") ?: sm?.optJSONObject("library_bookmarks")
                var bestBmTs = -1.0
                var bookmarkStr = ""
                if (bmsObj != null) {
                    val keys = bmsObj.keys()
                    while (keys.hasNext()) {
                        val bm = bmsObj.optJSONObject(keys.next()) ?: continue
                        val ts = bm.optDouble("updated_at", 0.0)
                        val bTitle = bm.optString("title", "").trim()
                        if (bTitle.isNotEmpty() && ts >= bestBmTs) {
                            bestBmTs = ts
                            val chNum = bm.optInt("chapter_number", bm.optInt("chapter_idx", 0) + 1)
                            val totCh = bm.optInt("total_chapters", 5)
                            bookmarkStr = "$bTitle (Ch.$chNum/$totCh)"
                        }
                    }
                }

                val logs = mutableListOf<String>()
                val interEvents = r.optJSONArray("inter_turn_events")
                if (interEvents != null) {
                    for (j in (interEvents.length() - 1) downTo maxOf(0, interEvents.length() - 4)) {
                        val item = interEvents.opt(j)
                        val txt = when (item) {
                            is JSONObject -> item.optString("summary", item.optString("text", ""))
                            is String -> item
                            else -> ""
                        }.trim()
                        if (txt.isNotEmpty()) logs += txt
                    }
                }
                val epMems = sm?.optJSONArray("episodic_memories")
                if (epMems != null) {
                    for (j in (epMems.length() - 1) downTo maxOf(0, epMems.length() - 5)) {
                        val mem = epMems.optJSONObject(j) ?: continue
                        val s = mem.optString("summary", "").trim()
                        if (s.isNotEmpty()) logs += s
                    }
                }
                val myBuilds = mutableListOf<String>()
                for (j in (exhibitsArr.length() - 1) downTo 0) {
                    if (myBuilds.size >= 3) break
                    val ex = exhibitsArr.optJSONObject(j) ?: continue
                    if (ex.optString("author_id", "").equals(rid, ignoreCase = true)) {
                        val kind = ex.optString("kind", "work")
                        val title = ex.optString("title", "Untitled")
                        val exZone = ex.optString("zone", zone)
                        myBuilds += "Crafted ($kind): $title @$exZone"
                    }
                }
                logs += myBuilds
                val rums = r.optJSONArray("ruminations")
                if (rums != null) {
                    for (j in (rums.length() - 1) downTo maxOf(0, rums.length() - 3)) {
                        val thought = rums.optJSONObject(j)?.optString("thought", "").orEmpty().trim()
                        if (thought.isNotEmpty()) logs += "Thought: $thought"
                    }
                }
                if (logs.isEmpty()) {
                    logs += "Active in $zone (${rawStatus.ifBlank { "awake" }})"
                }

                val chatLines = mutableListOf<String>()
                for (j in (chatsArr.length() - 1) downTo 0) {
                    if (chatLines.size >= 5) break
                    val m = chatsArr.optJSONObject(j) ?: continue
                    if (m.optString("author_id", "").equals(rid, ignoreCase = true)) {
                        val txt = m.optString("text", "").trim()
                        val cz = m.optString("zone", zone)
                        if (txt.isNotEmpty()) chatLines += "[$cz] $txt"
                    }
                }
                val rumors = sm?.optJSONArray("known_rumors")
                if (rumors != null) {
                    for (j in (rumors.length() - 1) downTo maxOf(0, rumors.length() - 2)) {
                        val claim = rumors.optJSONObject(j)?.optString("claim", "").orEmpty().trim()
                        if (claim.isNotEmpty()) chatLines += "Rumor: $claim"
                    }
                }

                val roleStr = sm?.optString("epithet", "")?.ifBlank { null }
                    ?: r.optString("role", "Grove Resident").ifBlank { "Grove Resident" }

                dossiers += GroveResidentDossier(
                    id = rid.ifBlank { name.lowercase() },
                    name = name,
                    archetype = arch,
                    role = roleStr,
                    zone = zone,
                    status = statusState,
                    statusLine = rawStatus.ifBlank { posture.ifBlank { "active" } },
                    vitals = vitalsStr,
                    skills = skillsStr,
                    fortune = fortuneStr,
                    goal = goalStr,
                    bookmark = bookmarkStr,
                    logs = logs.distinct(),
                    chats = chatLines
                )
            }

            return dossiers to approvals
        }

        fun parseWatchBridgeAgentsJson(bridgeJson: JSONObject): List<GroveResidentDossier> {
            val arr = bridgeJson.optJSONArray("agents") ?: return emptyList()
            val out = mutableListOf<GroveResidentDossier>()
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                val id = a.optString("id", "").trim()
                val name = a.optString("n", id).trim()
                if (name.isEmpty()) continue
                val lgArr = a.optJSONArray("lg")
                val logs = buildList {
                    if (lgArr != null) {
                        for (j in 0 until lgArr.length()) {
                            val s = lgArr.optString(j, "").trim()
                            if (s.isNotEmpty()) add(s)
                        }
                    }
                }
                val chArr = a.optJSONArray("ch")
                val chats = buildList {
                    if (chArr != null) {
                        for (j in 0 until chArr.length()) {
                            val s = chArr.optString(j, "").trim()
                            if (s.isNotEmpty()) add(s)
                        }
                    }
                }
                out += GroveResidentDossier(
                    id = id.ifBlank { name.lowercase() },
                    name = name,
                    archetype = a.optString("ar", "grove"),
                    role = a.optString("ro", "Grove Resident"),
                    zone = a.optString("z", "agora"),
                    status = a.optString("s", "idle"),
                    statusLine = a.optString("st", "active"),
                    vitals = a.optString("v", ""),
                    skills = a.optString("sk", ""),
                    fortune = a.optString("f", ""),
                    goal = a.optString("g", ""),
                    bookmark = a.optString("bm", ""),
                    logs = logs,
                    chats = chats
                )
            }
            return out
        }
    }
}
