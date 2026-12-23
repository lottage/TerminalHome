package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Token
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.AiStackSnapshot
import com.example.ai.WatchAgentState
import com.example.ui.theme.LocalTerminalPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MicroFiveFontFamily = FontFamily(Font(R.font.micro5_regular, FontWeight.Normal))

/**
 * Pixel-faithful Compose port of the existing StoneSage Garmin Instinct 2 watch face
 * (`stonesage-watch/watch-face/source/FaceView.mc` + `Metrics.mc` + `Micro5-Regular.ttf`):
 *
 * - Upper-left bezel-clamped column: Link + Battery, Steps + HR, Date (Micro 5), Big Time
 * - Upper-right Instinct 2 subscreen ring (Slot 2): Notification / Pending badge
 * - Two 2-column metric rows (Slots 4/5: Claude/Local tokens, Slots 6/7: Pending Asks / TPS)
 * - Horizontal divider (`8%`..`92%`)
 * - Lower half: Dynamic circled robot-head roster (Filled = running/active, Outlined = idle),
 *   auto-sizing to fit any number of agents along the circular bezel chord, followed by the
 *   focused agent's state glyph, name (`idx/total`), optional progress bar, and `N ASK` or freshness dot.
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

    val now = remember(snapshot.lastUpdatedMs) { Date() }
    val timeText = remember(now) { SimpleDateFormat("H:mm", Locale.getDefault()).format(now) }
    val dateText = remember(now) { SimpleDateFormat("EEE d MMM", Locale.US).format(now).uppercase() }

    val agents = snapshot.agents
    val activeCount = snapshot.activeAgentCount
    var focusedIndex by remember(agents.size) { mutableIntStateOf(0) }
    val safeFocusIdx = if (agents.isNotEmpty()) focusedIndex % agents.size else 0
    val focusedAgent: WatchAgentState? = agents.getOrNull(safeFocusIdx)

    val ageMin: Int? = if (snapshot.lastUpdatedMs > 0L) {
        ((System.currentTimeMillis() - snapshot.lastUpdatedMs) / 60_000L).toInt().coerceAtLeast(0)
    } else null
    val linkFresh = snapshot.isReachable && (ageMin == null || ageMin < 20)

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
                text = "STONESAGE WATCH FACE (INSTINCT 2)",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "ROSTER: $activeCount/${agents.size}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 176x176-proportioned Instinct 2 Monochrome Face (rendered at 176dp for 1:1 clarity)
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .border(2.dp, Color(0xFF3A443E), CircleShape)
                    .clickable(enabled = agents.size > 1) { focusedIndex = (safeFocusIdx + 1) % agents.size }
            ) {
                val white = Color.White
                val dim = Color(0xFF888888)

                // Instinct 2 Upper-Right Subscreen Ring (Slot 2: Notifications / Pending)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-10).dp, y = 8.dp)
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(1.5.dp, white, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = "Notifications",
                            tint = white,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = snapshot.pendingApprovals.toString(),
                            color = white,
                            fontFamily = MicroFiveFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 14.sp
                        )
                    }
                }

                // Upper-Left Column (clamped left of subscreen): TopRow, HealthRow, Date, Big Time
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, top = 10.dp)
                        .width(96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Row 1: Link + Battery
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = "Bridge Link",
                            tint = if (linkFresh) white else dim,
                            modifier = Modifier.size(10.dp)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                imageVector = Icons.Filled.BatteryStd,
                                contentDescription = "Battery",
                                tint = white,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "84%",
                                color = white,
                                fontFamily = MicroFiveFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 11.sp
                            )
                        }
                    }

                    // Row 2: Steps + HR
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(Icons.Filled.DirectionsWalk, null, tint = white, modifier = Modifier.size(10.dp))
                            Text("6.2k", color = white, fontFamily = MicroFiveFontFamily, fontSize = 12.sp, lineHeight = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(Icons.Filled.Favorite, null, tint = white, modifier = Modifier.size(9.dp))
                            Text("68", color = white, fontFamily = MicroFiveFontFamily, fontSize = 12.sp, lineHeight = 11.sp)
                        }
                    }

                    // Row 3: Plain Date (Micro 5)
                    Text(
                        text = dateText,
                        color = white,
                        fontFamily = MicroFiveFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 12.sp,
                        maxLines = 1
                    )

                    // Row 4: Big Prominent System Time
                    Text(
                        text = timeText,
                        color = white,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        lineHeight = 26.sp,
                        maxLines = 1
                    )
                }

                // Configurable 2x2 Data Rows (Slots 4/5 & Slots 6/7) + Divider + Lower Status Half
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 74.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Row 1: Slot 4 (Claude tokens) | Slot 5 (Local tokens)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FaceMetricSlot(Icons.Filled.Token, "${snapshot.discoveredLodestoneModels.size}m", white)
                        FaceMetricSlot(Icons.Filled.Memory, "${snapshot.discoveredStoneSageAgents.size}a", white)
                    }

                    Spacer(Modifier.height(2.dp))

                    // Row 2: Slot 6 (Pending Asks) | Slot 7 (Live TPS)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FaceMetricSlot(Icons.Filled.Notifications, snapshot.pendingApprovals.toString(), white)
                        FaceMetricSlot(
                            Icons.Filled.Speed,
                            snapshot.recentTps?.let { "${it.toInt()}/s" } ?: "--",
                            white
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // Horizontal Divider (w * 0.08 .. w * 0.92) + inline active count pill
                    Row(
                        modifier = Modifier.fillMaxWidth(0.86f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                            drawLine(white, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.5f)
                        }
                        Text(
                            text = if (activeCount > 0) "$activeCount/${agents.size} ACT" else "IDLE",
                            color = if (activeCount > 0) white else dim,
                            fontFamily = MicroFiveFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 10.sp
                        )
                        Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                            drawLine(white, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.5f)
                        }
                    }

                    Spacer(Modifier.height(3.dp))

                    // Lower Half: Dynamic 3D-World Avatar Roster (distinct emoji per archetype + nano name)
                    val displayRoster = if (agents.isNotEmpty()) agents else listOf(
                        WatchAgentState("coordinator", "run", archetype = "engineer"),
                        WatchAgentState("worker", "idle", archetype = "robot"),
                        WatchAgentState("computer", "wait", avatarEmoji = "🏠"),
                        WatchAgentState("atlas", "idle", archetype = "hero"),
                        WatchAgentState("grove", "run", archetype = "mystic")
                    )
                    val count = displayRoster.size
                    val glyphDiameter = when {
                        count <= 3 -> 24.dp
                        count <= 5 -> 20.dp
                        else -> 16.dp
                    }
                    val emojiSize = when {
                        count <= 3 -> 12.sp
                        count <= 5 -> 10.sp
                        else -> 8.5.sp
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(if (count <= 4) 5.dp else 3.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        displayRoster.take(7).forEachIndexed { idx, agent ->
                            val isActive = agent.status == "run" || agent.status == "wait"
                            val isWait = agent.status == "wait"
                            val isErr = agent.status == "err"
                            val isFocused = idx == safeFocusIdx
                            val ringColor = when {
                                isWait -> Color(0xFFFFB74D)
                                isErr -> Color(0xFFFF6B6B)
                                isActive -> white
                                else -> dim
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { focusedIndex = idx }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(glyphDiameter)
                                        .clip(CircleShape)
                                        .background(if (isActive) ringColor.copy(alpha = 0.22f) else Color.Transparent)
                                        .border(if (isFocused) 1.5.dp else 1.dp, ringColor, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = agent.resolvedAvatarEmoji(),
                                        fontSize = emojiSize,
                                        lineHeight = emojiSize,
                                        color = if (isActive) white else dim
                                    )
                                }
                                Text(
                                    text = agent.shortName(),
                                    color = if (isActive || isFocused) white else dim,
                                    fontFamily = MicroFiveFontFamily,
                                    fontSize = 10.sp,
                                    lineHeight = 9.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    // Focused Agent Line: Avatar + State Glyph + Name (idx/total)
                    val shownFocus = focusedAgent ?: displayRoster.getOrNull(safeFocusIdx)
                    if (shownFocus == null) {
                        Text(
                            text = if (snapshot.isReachable) "IDLE" else "NO LINK",
                            color = white,
                            fontFamily = MicroFiveFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 11.sp
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            AgentStateIcon(shownFocus.status, white)
                            val label = buildString {
                                append(shownFocus.name.take(10).uppercase())
                                if (displayRoster.size > 1) append(" ${safeFocusIdx + 1}/${displayRoster.size}")
                            }
                            Text(
                                text = label,
                                color = white,
                                fontFamily = MicroFiveFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    // Bottom Line: "N ASK" or Freshness dot + age
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (snapshot.pendingApprovals > 0) {
                            Text(
                                text = "${snapshot.pendingApprovals} ASK",
                                color = Color(0xFFFFB74D),
                                fontFamily = MicroFiveFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 10.sp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (linkFresh) white else Color.Transparent)
                                    .border(1.dp, white, CircleShape)
                            )
                            val freshText = when {
                                ageMin == null -> "no data"
                                ageMin >= 20 -> "STALE ${ageMin}m"
                                else -> "${ageMin}m ago"
                            }
                            Text(
                                text = freshText,
                                color = white,
                                fontFamily = MicroFiveFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 10.sp
                            )
                        }
                    }
                }
            }

            // Right-side summary + controls
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "3D World Avatars:\n🧑‍💻 Coord  🤖 Work  🏠 Comp\n🧙 Atlas  🦊 Vis   🌱 Grove\n⚡ Boost  👾 Front\nTap any avatar to focus",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 14.sp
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("SYNC", fontSize = 10.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSendTestAlert,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("PING", fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun FaceMetricSlot(icon: ImageVector, value: String, tint: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(10.dp))
        Text(
            text = value,
            color = tint,
            fontFamily = MicroFiveFontFamily,
            fontSize = 13.sp,
            lineHeight = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun AgentStateIcon(status: String, tint: Color) {
    when (status.lowercase()) {
        "run" -> Icon(Icons.Filled.PlayArrow, null, tint = tint, modifier = Modifier.size(10.dp))
        "wait" -> Icon(Icons.Filled.Pause, null, tint = tint, modifier = Modifier.size(10.dp))
        "err" -> Icon(Icons.Filled.ErrorOutline, null, tint = tint, modifier = Modifier.size(10.dp))
        "done" -> Icon(Icons.Filled.Check, null, tint = tint, modifier = Modifier.size(10.dp))
        else -> Text("—", color = tint, fontSize = 10.sp, lineHeight = 10.sp)
    }
}
