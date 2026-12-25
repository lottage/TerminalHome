package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Token
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MicroFiveFontFamily = FontFamily(Font(R.font.micro5_regular, FontWeight.Normal))

/**
 * Garmin Instinct 2 physical display shape (`SCREEN_SHAPE_SEMI_OCTAGON`, 176x176):
 * 45-degree chamfered corners (~22% corner cut) matching the rugged octagonal bezel.
 */
private val Instinct2SemiOctagonShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val c = w * 0.22f
    moveTo(c, 0f)
    lineTo(w - c, 0f)
    lineTo(w, c)
    lineTo(w, h - c)
    lineTo(w - c, h)
    lineTo(c, h)
    lineTo(0f, h - c)
    lineTo(0f, c)
    close()
}

/**
 * Computes a centered sliding window of up to [maxVisible] agents around [focusIdx],
 * matching `FaceView.mc` on the physical Garmin Instinct 2 so 12+ Grove souls and
 * cluster nodes all cycle cleanly without overflowing the 176px lower chord.
 */
internal fun computeSlidingRosterWindow(
    roster: List<WatchAgentState>,
    focusIdx: Int,
    maxVisible: Int = 6
): List<Pair<Int, WatchAgentState>> {
    if (roster.isEmpty()) return emptyList()
    val indexed = roster.mapIndexed { idx, agent -> idx to agent }
    if (roster.size <= maxVisible) return indexed
    val safeFocus = focusIdx.coerceIn(0, roster.lastIndex)
    val start = (safeFocus - maxVisible / 2)
        .coerceAtLeast(0)
        .coerceAtMost(roster.size - maxVisible)
    return indexed.subList(start, start + maxVisible)
}

/**
 * Hardware-accurate Garmin Instinct 2 (176x176, 1-bit monochrome MIP, non-touchscreen)
 * watch face preview modeled directly on `stonesage-watch-main/source/FaceView.mc`:
 *
 * - Strictly 1-bit monochrome (`Color.Black` / `Color.White` only — no color, gray, or alpha).
 * - Non-touchscreen: zero touch targets on the dial; focused agent auto-cycles every **2 seconds**
 *   (`rotateSec = 2`), matching `FaceView.mc` (`onCycleTimer` + 1Hz `onPartialUpdate`).
 * - Exact Instinct 2 `SCREEN_SHAPE_SEMI_OCTAGON` bezel and upper-right circular subscreen window
 *   (`x=114, y=0, w=62, h=62` on 176x176, with physical raised polymer bezel ring).
 * - Dynamic 6-slot sliding bottom roster: 1-bit pixel-art 3D-world & Grove creature avatars
 *   (inverted white-fill = active, thick 2px ring = waiting/ask, hollow 1px = idle) + `Micro 5` tags.
 */
@Composable
fun WatchFaceHudCard(
    snapshot: AiStackSnapshot,
    watchSyncStatus: String?,
    onSyncWatchNow: () -> Unit,
    onSendTestAlert: () -> Unit,
    onOpenGroveAgents: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    var cycleStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000L)
            cycleStep = (cycleStep + 1) and 0x3FFFFFFF
        }
    }

    val now = remember(cycleStep / 15, snapshot.lastUpdatedMs) { Date() }
    val timeText = remember(now) { SimpleDateFormat("H:mm", Locale.getDefault()).format(now) }
    val dateText = remember(now) { SimpleDateFormat("EEE d MMM", Locale.US).format(now).uppercase() }

    val displayRoster = remember(snapshot.agents) {
        if (snapshot.agents.isNotEmpty()) snapshot.agents else listOf(
            WatchAgentState("coordinator", "run", archetype = "engineer"),
            WatchAgentState("worker", "idle", archetype = "robot"),
            WatchAgentState("Archimedes", "run", archetype = "scholar"),
            WatchAgentState("Hearth", "wait", archetype = "construct"),
            WatchAgentState("Sable", "run", archetype = "mystic"),
            WatchAgentState("Fenn", "idle", archetype = "animal")
        )
    }
    val activeCount = displayRoster.count { it.status == "run" || it.status == "wait" }
    val focusIdx = if (displayRoster.isNotEmpty()) cycleStep % displayRoster.size else 0
    val focusedAgent = displayRoster.getOrNull(focusIdx)
    val visibleWindow = remember(displayRoster, focusIdx) {
        computeSlidingRosterWindow(displayRoster, focusIdx, maxVisible = 6)
    }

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
                text = "INSTINCT 2 (1-BIT MIP • NON-TOUCH)",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "AUTO 2s • $activeCount/${displayRoster.size}",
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
            // Exact 176x176 semi-octagonal Instinct 2 casing (non-touchscreen)
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .clip(Instinct2SemiOctagonShape)
                    .background(Color.Black)
                    .border(2.dp, Color(0xFF454E49), Instinct2SemiOctagonShape)
                    .testTag("watch_hud_instinct_dial")
            ) {
                val ink = Color.White
                val bg = Color.Black

                // Physical raised Instinct 2 upper-right subscreen ring (x=114, y=0, 62x62)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-2).dp, y = 2.dp)
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .border(2.5.dp, Color(0xFF454E49), CircleShape)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .border(1.dp, ink, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = "Pending Approvals",
                            tint = ink,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = snapshot.pendingApprovals.toString(),
                            color = ink,
                            fontFamily = MicroFiveFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 14.sp
                        )
                    }
                }

                // Upper-Left Column strictly inside x < 102 (left of physical raised subscreen wall)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, top = 6.dp)
                        .width(88.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Row 1: Link + Battery (strict 1-bit: diagonal slash if offline/stale)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = "Bridge Link",
                                tint = ink,
                                modifier = Modifier.size(10.dp)
                            )
                            if (!linkFresh) {
                                Canvas(modifier = Modifier.size(10.dp)) {
                                    drawLine(bg, Offset(size.width * 0.45f, 0f), Offset(size.width * 0.55f, size.height), strokeWidth = 2.5f)
                                    drawLine(ink, Offset(1f, size.height - 1f), Offset(size.width - 1f, 1f), strokeWidth = 1.4f)
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(Icons.Filled.BatteryStd, null, tint = ink, modifier = Modifier.size(10.dp))
                            Text("84%", color = ink, fontFamily = MicroFiveFontFamily, fontSize = 12.sp, lineHeight = 11.sp)
                        }
                    }

                    // Row 2: Steps + HR
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(Icons.Filled.DirectionsWalk, null, tint = ink, modifier = Modifier.size(10.dp))
                            Text("6.4k", color = ink, fontFamily = MicroFiveFontFamily, fontSize = 12.sp, lineHeight = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(Icons.Filled.Favorite, null, tint = ink, modifier = Modifier.size(9.dp))
                            Text("68", color = ink, fontFamily = MicroFiveFontFamily, fontSize = 12.sp, lineHeight = 11.sp)
                        }
                    }

                    // Row 3: Plain Date (Micro 5)
                    Text(
                        text = dateText,
                        color = ink,
                        fontFamily = MicroFiveFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 11.sp,
                        maxLines = 1
                    )

                    // Row 4: Prominent System Time
                    Text(
                        text = timeText,
                        color = ink,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        lineHeight = 23.sp,
                        maxLines = 1
                    )
                }

                // Full-width zone below raised subscreen ring: Slots 4/5, Slots 6/7, Divider, 6-Slot Sliding Roster
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 68.dp, bottom = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Row 1: Slot 4 (Models) | Slot 5 (Souls/Agents)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonoMetricSlot(Icons.Filled.Token, "${snapshot.discoveredLodestoneModels.size}m", ink)
                        val soulOrAgentCount = if (snapshot.groveResidents.isNotEmpty()) {
                            "${snapshot.groveResidents.size}s"
                        } else {
                            "${snapshot.discoveredStoneSageAgents.size}a"
                        }
                        MonoMetricSlot(Icons.Filled.Memory, soulOrAgentCount, ink)
                    }

                    // Row 2: Slot 6 (Pending Asks) | Slot 7 (Live TPS)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonoMetricSlot(Icons.Filled.Notifications, snapshot.pendingApprovals.toString(), ink)
                        MonoMetricSlot(
                            Icons.Filled.Speed,
                            snapshot.recentTps?.let { "${it.toInt()}/s" } ?: "--",
                            ink
                        )
                    }

                    Spacer(Modifier.height(3.dp))

                    // Divider with inline 1-bit active count badge
                    Row(
                        modifier = Modifier.fillMaxWidth(0.86f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                            drawLine(ink, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.5f)
                        }
                        Text(
                            text = if (activeCount > 0) "$activeCount/${displayRoster.size} ACT" else "IDLE",
                            color = ink,
                            fontFamily = MicroFiveFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 10.sp
                        )
                        Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                            drawLine(ink, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.5f)
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    // Dynamic 6-Slot Sliding 1-bit Monochrome 3D-World & Grove Avatar Roster
                    val visCount = visibleWindow.size
                    val circleSize = when {
                        visCount <= 3 -> 22.dp
                        visCount <= 4 -> 19.dp
                        else -> 16.dp
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(if (visCount <= 4) 5.dp else 3.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        visibleWindow.forEach { (origIdx, agent) ->
                            val isRun = agent.status == "run"
                            val isWait = agent.status == "wait"
                            val isErr = agent.status == "err"
                            val isFocused = origIdx == focusIdx
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(circleSize)
                                        .clip(CircleShape)
                                        .background(if (isRun) ink else bg)
                                        .border(if (isWait) 2.dp else 1.dp, ink, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.size(circleSize * 0.62f)) {
                                        drawMono3dAvatar(
                                            agent = agent,
                                            color = if (isRun) bg else ink,
                                            isError = isErr
                                        )
                                    }
                                }
                                Text(
                                    text = agent.shortName().take(3),
                                    color = ink,
                                    fontFamily = MicroFiveFontFamily,
                                    fontSize = 10.sp,
                                    lineHeight = 9.sp,
                                    maxLines = 1
                                )
                                if (isFocused) {
                                    Box(
                                        modifier = Modifier
                                            .width(8.dp)
                                            .height(1.dp)
                                            .background(ink)
                                    )
                                } else {
                                    Spacer(Modifier.height(1.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(1.dp))

                    // 2-Second Auto-Cycled Focused Agent Line
                    if (focusedAgent != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            MonoStateIcon(focusedAgent.status, ink)
                            val label = buildString {
                                append(focusedAgent.name.take(10).uppercase())
                                if (displayRoster.size > 1) append(" ${focusIdx + 1}/${displayRoster.size}")
                            }
                            Text(
                                text = label,
                                color = ink,
                                fontFamily = MicroFiveFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    // Bottom Line: Inverted 1-bit "N ASK" badge OR Freshness dot
                    if (snapshot.pendingApprovals > 0) {
                        Box(
                            modifier = Modifier
                                .background(ink)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "${snapshot.pendingApprovals} ASK",
                                color = bg,
                                fontFamily = MicroFiveFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 10.sp
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (linkFresh) ink else bg)
                                    .border(1.dp, ink, CircleShape)
                            )
                            val freshText = when {
                                ageMin == null -> "no data"
                                ageMin >= 20 -> "STALE ${ageMin}m"
                                else -> "${ageMin}m ago"
                            }
                            Text(
                                text = freshText,
                                color = ink,
                                fontFamily = MicroFiveFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 10.sp
                            )
                        }
                    }
                }
            }

            // Right-side Instinct 2 hardware legend + Bridge sync/ping/souls controls
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Instinct 2 1-Bit Rules:\n• Filled circle = active\n• Thick ring = wait/ask\n• Thin ring = idle\n• Auto-cycles every 2s\n• >4 dynamic ask options",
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
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(
                        onClick = onSyncWatchNow,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watch_hud_sync_button")
                    ) {
                        Text("SYNC", fontSize = 10.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSendTestAlert,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("watch_hud_ping_button")
                    ) {
                        Text("PING", fontSize = 10.sp, maxLines = 1)
                    }
                }
                if (onOpenGroveAgents != null) {
                    val soulsCount = snapshot.groveResidents.size
                    val asksCount = snapshot.groveApprovals.size
                    val btnLabel = buildString {
                        append(if (soulsCount > 0) "GROVE SOULS ($soulsCount)" else "GROVE SOULS")
                        if (asksCount > 0) append(" • !$asksCount")
                    }
                    OutlinedButton(
                        onClick = onOpenGroveAgents,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watch_hud_souls_button")
                    ) {
                        Text(btnLabel, fontSize = 10.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MonoMetricSlot(icon: ImageVector, value: String, ink: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(10.dp))
        Text(
            text = value,
            color = ink,
            fontFamily = MicroFiveFontFamily,
            fontSize = 13.sp,
            lineHeight = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun MonoStateIcon(status: String, ink: Color) {
    when (status.lowercase()) {
        "run" -> Icon(Icons.Filled.PlayArrow, null, tint = ink, modifier = Modifier.size(10.dp))
        "wait" -> Icon(Icons.Filled.Pause, null, tint = ink, modifier = Modifier.size(10.dp))
        "err" -> Icon(Icons.Filled.Close, null, tint = ink, modifier = Modifier.size(10.dp))
        "done" -> Icon(Icons.Filled.Check, null, tint = ink, modifier = Modifier.size(10.dp))
        else -> Text("—", color = ink, fontSize = 10.sp, lineHeight = 10.sp)
    }
}

/**
 * Pure 1-bit geometric 3D-world & Grove creature archetype avatars (matching `FaceView.mc`)
 * drawn with crisp black/white primitives suitable for a 176x176 monochrome MIP screen.
 */
private fun DrawScope.drawMono3dAvatar(
    agent: WatchAgentState,
    color: Color,
    isError: Boolean
) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    if (isError) {
        drawLine(color, Offset(w * 0.15f, h * 0.15f), Offset(w * 0.85f, h * 0.85f), strokeWidth = 2f)
        drawLine(color, Offset(w * 0.85f, h * 0.15f), Offset(w * 0.15f, h * 0.85f), strokeWidth = 2f)
        return
    }
    val arch = agent.archetype.lowercase()
    val nameKey = agent.name.lowercase()
    when {
        arch == "scholar" -> {
            // Astrolabe ring + horizontal cross + core
            drawCircle(color, radius = w * 0.38f, center = Offset(cx, cy), style = Stroke(1.5f))
            drawLine(color, Offset(w * 0.12f, cy), Offset(w * 0.88f, cy), strokeWidth = 1.4f)
            drawCircle(color, radius = w * 0.12f, center = Offset(cx, cy))
        }
        arch == "construct" -> {
            // Forged gear / anvil double block
            drawRect(color, topLeft = Offset(w * 0.16f, h * 0.16f), size = Size(w * 0.68f, h * 0.68f), style = Stroke(1.5f))
            drawRect(color, topLeft = Offset(w * 0.34f, h * 0.34f), size = Size(w * 0.32f, h * 0.32f))
        }
        arch == "mystic" -> {
            // Glowing lantern diamond
            val diamond = Path().apply {
                moveTo(cx, h * 0.1f)
                lineTo(w * 0.86f, cy)
                lineTo(cx, h * 0.9f)
                lineTo(w * 0.14f, cy)
                close()
            }
            drawPath(diamond, color = color, style = Stroke(1.5f))
            drawCircle(color, radius = w * 0.12f, center = Offset(cx, cy))
        }
        arch == "animal" -> {
            // Woodland antlers + head
            drawCircle(color, radius = w * 0.18f, center = Offset(cx, h * 0.66f))
            drawLine(color, Offset(cx - w * 0.1f, h * 0.52f), Offset(w * 0.18f, h * 0.16f), strokeWidth = 1.5f)
            drawLine(color, Offset(cx + w * 0.1f, h * 0.52f), Offset(w * 0.82f, h * 0.16f), strokeWidth = 1.5f)
            drawLine(color, Offset(w * 0.16f, h * 0.32f), Offset(w * 0.36f, h * 0.32f), strokeWidth = 1.3f)
            drawLine(color, Offset(w * 0.64f, h * 0.32f), Offset(w * 0.84f, h * 0.32f), strokeWidth = 1.3f)
        }
        arch == "sentinel" -> {
            // Monolith shield + visor slit
            drawRect(color, topLeft = Offset(w * 0.24f, h * 0.12f), size = Size(w * 0.52f, h * 0.76f), style = Stroke(1.6f))
            drawLine(color, Offset(w * 0.32f, h * 0.34f), Offset(w * 0.68f, h * 0.34f), strokeWidth = 1.6f)
        }
        arch == "engineer" || nameKey.startsWith("coord") -> {
            drawCircle(color, radius = w * 0.2f, center = Offset(cx, h * 0.28f))
            drawRect(color, topLeft = Offset(w * 0.12f, h * 0.56f), size = Size(w * 0.76f, h * 0.34f), style = Stroke(1.6f))
        }
        arch == "robot" || nameKey.startsWith("work") -> {
            drawLine(color, Offset(cx, h * 0.06f), Offset(cx, h * 0.25f), strokeWidth = 1.5f)
            drawRect(color, topLeft = Offset(w * 0.16f, h * 0.25f), size = Size(w * 0.68f, h * 0.62f), style = Stroke(1.6f))
            drawCircle(color, radius = w * 0.08f, center = Offset(w * 0.36f, h * 0.5f))
            drawCircle(color, radius = w * 0.08f, center = Offset(w * 0.64f, h * 0.5f))
        }
        nameKey.contains("comp") || nameKey == "hearth" -> {
            val roof = Path().apply {
                moveTo(cx, h * 0.08f)
                lineTo(w * 0.92f, h * 0.48f)
                lineTo(w * 0.08f, h * 0.48f)
                close()
            }
            drawPath(roof, color = color)
            drawRect(color, topLeft = Offset(w * 0.2f, h * 0.48f), size = Size(w * 0.6f, h * 0.42f), style = Stroke(1.5f))
        }
        arch == "hero" || nameKey == "atlas" -> {
            val hat = Path().apply {
                moveTo(cx, h * 0.08f)
                lineTo(w * 0.82f, h * 0.62f)
                lineTo(w * 0.18f, h * 0.62f)
                close()
            }
            drawPath(hat, color = color, style = Stroke(1.6f))
            drawLine(color, Offset(w * 0.08f, h * 0.62f), Offset(w * 0.92f, h * 0.62f), strokeWidth = 1.8f)
            drawCircle(color, radius = w * 0.07f, center = Offset(w * 0.36f, h * 0.82f))
            drawCircle(color, radius = w * 0.07f, center = Offset(w * 0.64f, h * 0.82f))
        }
        nameKey == "grove" || nameKey == "garden" -> {
            drawLine(color, Offset(cx, h * 0.9f), Offset(cx, h * 0.32f), strokeWidth = 1.6f)
            drawCircle(color, radius = w * 0.2f, center = Offset(w * 0.32f, h * 0.32f))
            drawCircle(color, radius = w * 0.2f, center = Offset(w * 0.68f, h * 0.42f), style = Stroke(1.5f))
        }
        arch == "cyber_synth" || nameKey == "boost" -> {
            val bolt = Path().apply {
                moveTo(cx + w * 0.12f, h * 0.06f)
                lineTo(w * 0.18f, cy + h * 0.06f)
                lineTo(cx, cy + h * 0.06f)
                lineTo(cx - w * 0.12f, h * 0.94f)
                lineTo(w * 0.82f, cy - h * 0.06f)
                lineTo(cx, cy - h * 0.06f)
                close()
            }
            drawPath(bolt, color = color)
        }
        else -> {
            drawCircle(color, radius = w * 0.38f, center = Offset(cx, cy), style = Stroke(1.6f))
            drawCircle(color, radius = w * 0.14f, center = Offset(cx, cy))
        }
    }
}
