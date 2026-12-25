package com.example.domain

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.ai.AiStackConfig
import com.example.ai.AiStackSnapshot
import com.example.ai.GroveApprovalItem
import com.example.ai.GroveApprovalKind
import com.example.ai.WatchAgentState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Integrates TerminalHome with the Garmin Instinct 2 / stonesage-watch bridge protocol
 * (matching StoneSage/backend/stonesage/courage/watch_client.py) AND provides a local
 * Android wearable-mirrored notification relay for real-time wrist alerts over Tailscale.
 */
class WatchBridgeClient(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "termhome_watch_relay"
        private const val CHANNEL_NAME = "AI Stack & Watch Relay"
        private const val NOTIF_ID_BASE = 7400
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    init {
        ensureNotificationChannel()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Condensed real-time AI Stack agent updates and approval asks mirrored to your watch."
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun postBridgeEvent(baseUrl: String, token: String, path: String, body: JSONObject): JSONObject? {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) return null
        val url = if (cleanBase.startsWith("http://") || cleanBase.startsWith("https://")) {
            "$cleanBase$path"
        } else {
            "http://$cleanBase$path"
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .header("User-Agent", "TermHome-WatchBridge/1.0")
        if (token.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${token.trim()}")
        }
        return runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string().orEmpty().trim()
                if (raw.startsWith("{")) JSONObject(raw) else JSONObject().put("ok", true)
            }
        }.getOrNull()
    }

    /**
     * Push an approval ask to the Garmin watch bridge (`k: "ask"`) and optionally mirror via Android notification.
     */
    suspend fun ask(
        config: AiStackConfig,
        text: String,
        options: List<String> = listOf("Yes", "No"),
        project: String = "termhome",
        ttl: Int = 900,
        destructive: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("k", "ask")
            put("t", text.take(140))
            put("o", JSONArray(options))
            put("x", ttl)
            put("d", destructive)
            put("p", project)
        }
        var askId: String? = null
        if (config.watchBridgeUrl.isNotBlank()) {
            val resp = postBridgeEvent(config.watchBridgeUrl, config.watchBridgeToken, "/events", payload)
            askId = resp?.optString("id")?.takeIf { it.isNotBlank() }
        }
        val mirrored = if (config.watchMirrorNotifications) {
            postCondensedAndroidNotification(
                title = if (destructive) "⚠ ASK [$project]" else "? ASK [$project]",
                body = text.take(120),
                notifId = NOTIF_ID_BASE + 1
            )
        } else {
            false
        }
        if (askId != null) {
            Result.success("Watch ask sent (id: $askId)")
        } else if (mirrored) {
            Result.success("Watch ask mirrored via Android notification")
        } else if (config.watchMirrorNotifications && !hasNotificationPermission()) {
            Result.failure(IllegalStateException("Notification permission required to mirror watch asks on Android 13+."))
        } else {
            Result.failure(IllegalStateException("Watch bridge unreachable and Android watch mirroring is disabled."))
        }
    }

    /**
     * Resolve a pending watch ask when answered from TerminalHome (`POST /events/{id}/resolve`).
     */
    suspend fun resolve(config: AiStackConfig, askId: String) = withContext(Dispatchers.IO) {
        if (config.watchBridgeUrl.isNotBlank() && askId.isNotBlank()) {
            postBridgeEvent(config.watchBridgeUrl, config.watchBridgeToken, "/events/$askId/resolve", JSONObject())
        }
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID_BASE + 1)
        }
    }

    /**
     * Push a real-time notification (`k: "done" | "err" | "info"`) to watch bridge and/or Android watch mirror.
     */
    suspend fun notify(
        config: AiStackConfig,
        text: String,
        kind: String = "done",
        project: String = "termhome"
    ): Result<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("k", kind)
            put("t", text.take(140))
            put("p", project)
        }
        val bridgeResp = if (config.watchBridgeUrl.isNotBlank()) {
            postBridgeEvent(config.watchBridgeUrl, config.watchBridgeToken, "/events", payload)
        } else {
            null
        }
        val mirrored = if (config.watchMirrorNotifications) {
            val glyph = when (kind) {
                "err" -> "✕"
                "info" -> "◈"
                else -> "✓"
            }
            postCondensedAndroidNotification(
                title = "$glyph $project",
                body = text.take(120),
                notifId = NOTIF_ID_BASE + 2
            )
        } else {
            false
        }
        if (bridgeResp != null) {
            Result.success("Watch bridge notified ($kind)")
        } else if (mirrored) {
            Result.success("Notification mirrored to watch ($kind)")
        } else if (config.watchMirrorNotifications && !hasNotificationPermission()) {
            Result.failure(IllegalStateException("Notification permission required to mirror alerts on Android 13+."))
        } else {
            Result.failure(IllegalStateException("Watch bridge not configured or unreachable."))
        }
    }

    /**
     * Mirror a newly arrived Grove Tool Request or Generation-3 Reproduction Proposal
     * as a condensed high-priority Android notification (wearable-mirrored to wrist).
     */
    fun mirrorGroveApprovalNotification(
        config: AiStackConfig,
        item: GroveApprovalItem
    ): Boolean {
        if (!config.watchMirrorNotifications) return false
        val title = when (item.kind) {
            GroveApprovalKind.TOOL_REQUEST -> "? TOOL [${item.authorOrParents.take(16)}]"
            GroveApprovalKind.OFFSPRING -> "🧬 LINEAGE [${item.authorOrParents.take(16)}]"
        }
        val optsHint = if (item.options.isNotEmpty()) " (${item.options.joinToString(" / ")})" else ""
        val body = "${item.title}: ${item.summary}".take(110) + optsHint.take(70)
        val notifOffset = (item.id.hashCode() and 0x7FFF) % 500
        return postCondensedAndroidNotification(
            title = title,
            body = body,
            notifId = NOTIF_ID_BASE + 20 + notifOffset
        )
    }

    /**
     * Push dynamic agent roster status (`k: "st"`, `src: "termhome"`) and condensed metrics (`k: "use"`) to the watchface.
     */
    suspend fun syncWatchFace(
        config: AiStackConfig,
        snapshot: AiStackSnapshot
    ): Result<String> = withContext(Dispatchers.IO) {
        val agentsArr = JSONArray()
        snapshot.agents.take(18).forEach { agent ->
            agentsArr.put(
                JSONObject().apply {
                    put("p", agent.name.take(14))
                    put("s", agent.status)
                    if (agent.archetype.isNotBlank()) put("ar", agent.archetype.take(10))
                    agent.progress?.let { put("pr", it.coerceIn(0, 100)) }
                }
            )
        }
        val stPayload = JSONObject().apply {
            put("k", "st")
            put("src", "termhome")
            put("a", agentsArr)
        }

        val metricsObj = JSONObject().apply {
            snapshot.recentTps?.let { put("tps", it.toDouble()) }
            put("act", snapshot.activeAgentCount)
            put("tot", snapshot.agents.size)
            put("ask", snapshot.pendingApprovals)
        }
        val usePayload = JSONObject().apply {
            put("k", "use")
            put("m", metricsObj)
        }

        var pushed = false
        if (config.watchBridgeUrl.isNotBlank()) {
            val r1 = postBridgeEvent(config.watchBridgeUrl, config.watchBridgeToken, "/events", stPayload)
            postBridgeEvent(config.watchBridgeUrl, config.watchBridgeToken, "/events", usePayload)
            pushed = r1 != null
        }

        val condensedLine = formatCondensedWristLine(snapshot)
        if (pushed) {
            Result.success("WatchFace synced: $condensedLine")
        } else {
            Result.success("Local HUD updated: $condensedLine")
        }
    }

    fun formatCondensedWristLine(snapshot: AiStackSnapshot): String {
        val glyphs = snapshot.agents.joinToString(" ") { agent ->
            "${agentSymbol(agent.name)}${statusGlyph(agent.status)}"
        }.ifBlank { "STBY" }
        val tpsStr = snapshot.recentTps?.let { "${it.toInt()}t" } ?: "--"
        val askStr = if (snapshot.pendingApprovals > 0) " !${snapshot.pendingApprovals}" else ""
        return "A:${snapshot.activeAgentCount}/${snapshot.agents.size} [$glyphs] $tpsStr$askStr"
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postCondensedAndroidNotification(
        title: String,
        body: String,
        notifId: Int = NOTIF_ID_BASE
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun agentSymbol(name: String): String = when (name.lowercase()) {
        "coordinator", "coord" -> "◈"
        "worker", "work" -> "⚙"
        "vision", "vis" -> "◉"
        "boost" -> "⚡"
        "frontier", "front" -> "◎"
        "computer", "courage-computer", "hearth" -> "⌂"
        "grove", "garden" -> "✿"
        else -> "◆"
    }

    fun statusGlyph(status: String): String = when (status.lowercase()) {
        "run" -> "▶"
        "wait" -> "⏸"
        "err" -> "✕"
        else -> "·"
    }
}
