package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiStackSnapshot
import com.example.ai.WatchAgentState
import com.example.ui.theme.LocalTerminalPalette
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Dynamic condensed Garmin Instinct-2 style WatchFace HUD preview & live wrist telemetry card.
 * Automatically adapts its layout density based on the number of active agents:
 * - 0 active: Standby clock + stack liveness + tps
 * - 1-2 active: Horizontal nano-rows with custom vector symbols & progress bars
 * - 3-4 active: Ultra-condensed 2x2 nano-grid with custom symbols & 3-char tags
 * - 5+ active: High-density micro-glyph matrix + active ratio badge
 */
@Composable
fun WatchFaceHudCard(
    snapshot: AiStackSnapshot,
    watchSyncStatus: String?,
    onSyncWatchNow: () -> Unit,
    onSendTestAlert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val locale = LocalLocale.current.platformLocale
    val timeFormatter = remember(locale) { SimpleDateFormat("HH:mm", locale) }
    val timeText = remember(snapshot.lastUpdatedMs, locale) {
        timeFormatter.format(Date(if (snapshot.lastUpdatedMs > 0L) snapshot.lastUpdatedMs else System.currentTimeMillis()))
    }
    val activeAgents = snapshot.agents.filter { it.status == "run" || it.status == "wait" }
    val displayAgents = if (activeAgents.isNotEmpty()) activeAgents else snapshot.agents
    val activeCount = activeAgents.size
    val totalCount = snapshot.agents.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "GARMIN WATCHFACE HUD (DYNAMIC)",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    activeCount == 0 -> "MODE: STBY"
                    activeCount <= 2 -> "MODE: FOCUS ($activeCount)"
                    activeCount <= 4 -> "MODE: 2×2 NANO ($activeCount)"
                    else -> "MODE: MATRIX ($activeCount)"
                },
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace
            )
        }

        // Circular high-contrast 1-bit monochrome Instinct-2 face preview
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .clip(CircleShape)
                    .background(palette.background)
                    .border(2.dp, cs.primary.copy(alpha = 0.7f), CircleShape)
                    .padding(10.dp)
            ) {
                val ink = palette.textPrimary
                val dim = palette.textMuted
                val alert = palette.warning
                val err = palette.error

                // Instinct 2 upper-right subscreen circle (Active count or !N approval alert)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (snapshot.pendingApprovals > 0) alert.copy(alpha = 0.2f) else palette.surfaceElevated)
                        .border(
                            1.25.dp,
                            if (snapshot.pendingApprovals > 0) alert else ink.copy(alpha = 0.65f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (snapshot.pendingApprovals > 0) "!${snapshot.pendingApprovals}" else "${activeCount}A",
                        color = if (snapshot.pendingApprovals > 0) alert else ink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Top-left condensed clock
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 6.dp, top = 4.dp)
                ) {
                    Text(
                        text = timeText,
                        color = ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp
                    )
                    Text(
                        text = snapshot.recentTps?.let { "${it.toInt()}t/s" } ?: "t/s:--",
                        color = dim,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 9.sp
                    )
                }

                // Center dynamic agent layout
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 24.dp, bottom = 14.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        displayAgents.isEmpty() -> {
                            Text(
                                text = if (snapshot.isReachable) "STACK IDLE" else "OFFLINE",
                                color = if (snapshot.isReachable) dim else err,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        displayAgents.size <= 2 -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                displayAgents.forEach { agent ->
                                    NanoAgentRow(agent = agent, ink = ink, alert = alert, err = err, dim = dim)
                                }
                            }
                        }

                        displayAgents.size <= 4 -> {
                            // 2x2 condensed nano-grid
                            Column(
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                displayAgents.chunked(2).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        rowItems.forEach { agent ->
                                            NanoAgentCell(agent = agent, ink = ink, alert = alert, err = err, dim = dim)
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // 5+ agents: ultra-dense micro-symbol matrix
                            Column(
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                displayAgents.take(8).chunked(4).forEach { rowItems ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        rowItems.forEach { agent ->
                                            NanoAgentMicroPip(agent = agent, ink = ink, alert = alert, err = err, dim = dim)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom nano status bar
                Text(
                    text = "A:$activeCount/$totalCount ${if (snapshot.idleGateOpen == true) "GPU:OK" else "GPU:BUSY"}",
                    color = dim,
                    fontSize = 7.5.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp),
                    maxLines = 1
                )
            }

            // Legend + quick actions
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Custom Symbols:\n◈ Coord  ⚙ Work  ◉ Vis\n⚡ Boost  ⌂ Comp  ✿ Grove",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 14.sp
                )
                Text(
                    text = "Status: ▶Run ⏸Wait ✕Err ·Idle",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    fontFamily = FontFamily.Monospace
                )
                if (!watchSyncStatus.isNullOrBlank()) {
                    Text(
                        text = watchSyncStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onSyncWatchNow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watch_hud_sync_button")
                    ) {
                        Text("SYNC", fontSize = 10.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSendTestAlert,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watch_hud_ping_button")
                    ) {
                        Text("PING", fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun NanoAgentRow(
    agent: WatchAgentState,
    ink: Color,
    alert: Color,
    err: Color,
    dim: Color
) {
    val tint = statusTint(agent.status, ink, alert, err, dim)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AgentVectorGlyph(name = agent.name, color = tint, sizeDp = 10f)
        Text(
            text = "${shortTag(agent.name)} ${statusShort(agent.status)}",
            color = tint,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun NanoAgentCell(
    agent: WatchAgentState,
    ink: Color,
    alert: Color,
    err: Color,
    dim: Color
) {
    val tint = statusTint(agent.status, ink, alert, err, dim)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AgentVectorGlyph(name = agent.name, color = tint, sizeDp = 8f)
        Text(
            text = "${shortTag(agent.name)}${statusShort(agent.status)}",
            color = tint,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun NanoAgentMicroPip(
    agent: WatchAgentState,
    ink: Color,
    alert: Color,
    err: Color,
    dim: Color
) {
    val tint = statusTint(agent.status, ink, alert, err, dim)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AgentVectorGlyph(name = agent.name, color = tint, sizeDp = 8f)
        Text(
            text = statusShort(agent.status),
            color = tint,
            fontSize = 7.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 7.sp
        )
    }
}

@Composable
private fun AgentVectorGlyph(name: String, color: Color, sizeDp: Float) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        drawAgentSymbol(name, color)
    }
}

private fun DrawScope.drawAgentSymbol(name: String, color: Color) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    when (name.lowercase()) {
        "coordinator", "coord" -> {
            // Diamond
            val p = Path().apply {
                moveTo(cx, 0f)
                lineTo(w, cy)
                lineTo(cx, h)
                lineTo(0f, cy)
                close()
            }
            drawPath(p, color = color, style = Stroke(width = 1.5f))
            drawCircle(color = color, radius = w * 0.16f, center = Offset(cx, cy))
        }
        "worker", "work" -> {
            // Square + center dot
            drawRect(color = color, topLeft = Offset(w * 0.15f, h * 0.15f), size = Size(w * 0.7f, h * 0.7f), style = Stroke(1.5f))
            drawCircle(color = color, radius = w * 0.14f, center = Offset(cx, cy))
        }
        "boost" -> {
            // Lightning bolt
            val p = Path().apply {
                moveTo(cx + w * 0.15f, 0f)
                lineTo(w * 0.15f, cy + h * 0.08f)
                lineTo(cx, cy + h * 0.08f)
                lineTo(cx - w * 0.15f, h)
                lineTo(w * 0.85f, cy - h * 0.08f)
                lineTo(cx, cy - h * 0.08f)
                close()
            }
            drawPath(p, color = color)
        }
        "computer", "courage-computer", "hearth" -> {
            // House glyph
            val p = Path().apply {
                moveTo(cx, 0f)
                lineTo(w, h * 0.45f)
                lineTo(w * 0.82f, h * 0.45f)
                lineTo(w * 0.82f, h)
                lineTo(w * 0.18f, h)
                lineTo(w * 0.18f, h * 0.45f)
                lineTo(0f, h * 0.45f)
                close()
            }
            drawPath(p, color = color, style = Stroke(1.4f))
        }
        "grove", "garden" -> {
            // 4-petal dot cluster
            val r = w * 0.16f
            drawCircle(color, r, Offset(cx, h * 0.22f))
            drawCircle(color, r, Offset(cx, h * 0.78f))
            drawCircle(color, r, Offset(w * 0.22f, cy))
            drawCircle(color, r, Offset(w * 0.78f, cy))
        }
        else -> {
            // Concentric circle (vision / frontier / generic)
            drawCircle(color = color, radius = w * 0.42f, center = Offset(cx, cy), style = Stroke(1.4f))
            drawCircle(color = color, radius = w * 0.16f, center = Offset(cx, cy))
        }
    }
}

private fun shortTag(name: String): String = when (name.lowercase()) {
    "coordinator" -> "CRD"
    "worker" -> "WRK"
    "vision" -> "VIS"
    "boost" -> "BST"
    "frontier" -> "FRT"
    "computer", "courage-computer" -> "CMP"
    "grove" -> "GRV"
    else -> name.take(3).uppercase()
}

private fun statusShort(status: String): String = when (status.lowercase()) {
    "run" -> "▶"
    "wait" -> "⏸"
    "err" -> "✕"
    else -> "·"
}

private fun statusTint(status: String, ink: Color, alert: Color, err: Color, dim: Color): Color =
    when (status.lowercase()) {
        "run" -> ink
        "wait" -> alert
        "err" -> err
        else -> dim
    }
