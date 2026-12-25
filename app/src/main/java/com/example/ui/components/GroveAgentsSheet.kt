package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiStackSnapshot
import com.example.ai.GroveApprovalItem
import com.example.ai.GroveApprovalKind
import com.example.ai.GroveResidentDossier
import com.example.ai.WatchAgentState
import com.example.ui.theme.LocalTerminalPalette

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroveAgentsSheet(
    snapshot: AiStackSnapshot,
    onRefresh: () -> Unit,
    onDecideApproval: (GroveApprovalItem, String) -> Unit,
    onResidentAction: (residentId: String, residentName: String, actionOp: String) -> Unit,
    onOpenGrove3dWeb: () -> Unit,
    onDismiss: () -> Unit,
    initialFocusApprovals: Boolean = false
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedResidentId by remember { mutableStateOf<String?>(null) }
    var detailTab by remember { mutableIntStateOf(if (initialFocusApprovals) 0 else 1) } // 0=Overview, 1=Logs, 2=Chat

    val residents = snapshot.groveResidents
    val approvals = snapshot.groveApprovals
    val selectedIdx = remember(residents, selectedResidentId) {
        if (selectedResidentId == null) -1 else residents.indexOfFirst { it.id == selectedResidentId }
    }
    val selectedResident = residents.getOrNull(selectedIdx)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedResident == null) {
                // === TOP HEADER: SOULS SUMMARY DECK & APPROVALS ===
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "The Grove • Souls & Approvals",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${residents.size} autonomous souls • ${approvals.size} pending asks (synced to Instinct 2)",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenGrove3dWeb,
                            modifier = Modifier.testTag("grove_sheet_open_3d")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenInNew,
                                contentDescription = "Open The Grove 3D in Web Pane",
                                tint = cs.secondary
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("grove_sheet_refresh")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh Grove Souls",
                                tint = cs.primary
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.border, thickness = 0.75.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Pending Tool Requests & Generation-3 Reproduction Proposals (>4 dynamic options)
                    if (approvals.isNotEmpty()) {
                        Text(
                            text = "PENDING STEWARD APPROVALS (${approvals.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        approvals.forEach { item ->
                            GroveApprovalCard(
                                item = item,
                                onSelectOption = { opt -> onDecideApproval(item, opt) }
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }

                    // 2. Scrollable Resident Summary Cards
                    Text(
                        text = "RESIDENT SOULS (${residents.size}) — TAP TO INSPECT LOGS & ACT",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    if (residents.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.background)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .padding(16.dp)
                        ) {
                            Text(
                                text = if (snapshot.isReachable) {
                                    "No Grove residents returned yet. Tap Refresh or ensure StoneSage API key / Watch Bridge token is set in Settings -> STACK."
                                } else {
                                    "AI Stack offline or unconfigured. Enter your StoneSage Tailscale/LAN host in Settings -> STACK, then tap Refresh."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted
                            )
                        }
                    } else {
                        residents.forEachIndexed { idx, res ->
                            GroveResidentSummaryCard(
                                index = idx + 1,
                                total = residents.size,
                                resident = res,
                                onClick = {
                                    selectedResidentId = res.id
                                    detailTab = 1 // Default directly to deep logs view, with 1-tap tabs for Overview & Chat
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            } else {
                // === DEEP RESIDENT DOSSIER, LOGS, CHAT & QUICK ACTIONS ===
                GroveResidentDeepView(
                    resident = selectedResident,
                    index = selectedIdx + 1,
                    total = residents.size,
                    activeTab = detailTab,
                    onSelectTab = { detailTab = it },
                    onBack = { selectedResidentId = null },
                    onStepResident = { delta ->
                        if (residents.isNotEmpty()) {
                            val nextIdx = (selectedIdx + delta + residents.size) % residents.size
                            selectedResidentId = residents[nextIdx].id
                        }
                    },
                    onAction = { op -> onResidentAction(selectedResident.id, selectedResident.name, op) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroveApprovalCard(
    item: GroveApprovalItem,
    onSelectOption: (String) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val isOffspring = item.kind == GroveApprovalKind.OFFSPRING
    val accent = if (isOffspring) cs.secondary else palette.warning

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.1f))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("grove_approval_card_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${item.kind.badge} • ${item.authorOrParents}",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            if (item.suggestedToolName.isNotBlank()) {
                Text(
                    text = "tool:${item.suggestedToolName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold
        )
        if (item.summary.isNotBlank()) {
            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item.options.forEach { opt ->
                val isDecline = opt.contains("decline", ignoreCase = true)
                val btnColor = if (isDecline) palette.error else cs.primary
                OutlinedButton(
                    onClick = { onSelectOption(opt) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = btnColor)
                ) {
                    Text(
                        text = opt,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun GroveResidentSummaryCard(
    index: Int,
    total: Int,
    resident: GroveResidentDossier,
    onClick: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val emoji = remember(resident.name, resident.archetype) {
        WatchAgentState(resident.name, resident.status, archetype = resident.archetype).resolvedAvatarEmoji()
    }
    val statusColor = when (resident.status) {
        "run" -> cs.primary
        "wait" -> palette.warning
        else -> palette.textMuted
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("grove_soul_card_${resident.id}"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(text = emoji, fontSize = 18.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = resident.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "@${resident.zone}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.secondary,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text(
                        text = resident.role,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(statusColor.copy(alpha = 0.16f))
                    .border(0.75.dp, statusColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "$index/$total ${resident.status.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (resident.statusLine.isNotBlank()) {
            Text(
                text = "> ${resident.statusLine}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        val telemetryStrip = buildList {
            if (resident.vitals.isNotBlank()) add(resident.vitals)
            if (resident.skills.isNotBlank()) add(resident.skills)
        }.joinToString("  |  ")
        if (telemetryStrip.isNotBlank()) {
            Text(
                text = telemetryStrip,
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val previewNote = resident.goal.takeIf { it.isNotBlank() }?.let { "Goal: $it" }
            ?: resident.logs.firstOrNull().orEmpty()
        if (previewNote.isNotBlank()) {
            Text(
                text = previewNote,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${resident.logs.size} logs • ${resident.chats.size} chats",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Inspect logs & act →",
                style = MaterialTheme.typography.labelSmall,
                color = cs.secondary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.GroveResidentDeepView(
    resident: GroveResidentDossier,
    index: Int,
    total: Int,
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    onBack: () -> Unit,
    onStepResident: (Int) -> Unit,
    onAction: (String) -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val emoji = remember(resident.name, resident.archetype) {
        WatchAgentState(resident.name, resident.status, archetype = resident.archetype).resolvedAvatarEmoji()
    }

    // Top Navigation Bar: Back to All Souls + Prev / Next Soul Stepper
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.background)
                .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("grove_detail_back"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back to all souls",
                tint = cs.primary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "All Souls",
                style = MaterialTheme.typography.labelMedium,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = { onStepResident(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous soul", tint = palette.textPrimary)
            }
            Text(
                text = "$index / $total",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace
            )
            IconButton(onClick = { onStepResident(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next soul", tint = palette.textPrimary)
            }
        }
    }

    // Soul Identity Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = emoji, fontSize = 22.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${resident.name}  •  @${resident.zone}",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${resident.role} (${resident.archetype})",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }
        }
        if (resident.statusLine.isNotBlank()) {
            Text(
                text = "Now: ${resident.statusLine}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.primary
            )
        }

        // Quick Steward Actions (mirrors Watch App Menu2 actions)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "▶ Run Turn" to "wake",
                "👏 Praise" to "praise",
                "🍓 Nectar" to "nectar",
                "🫴 Beckon" to "beckon",
                "💭 Ruminate" to "ruminate"
            ).forEach { (label, op) ->
                OutlinedButton(
                    onClick = { onAction(op) },
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(label, fontSize = 11.sp)
                }
            }
        }
    }

    // Sub-tabs: OVERVIEW | LOGS | CHAT & RUMORS
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            0 to "VITALS & SKILLS",
            1 to "LOGS (${resident.logs.size})",
            2 to "CHAT (${resident.chats.size})"
        ).forEach { (tabIdx, title) ->
            val selected = activeTab == tabIdx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
                    .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(8.dp))
                    .clickable { onSelectTab(tabIdx) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) cs.primary else palette.textMuted,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }

    // Scrollable Deep Tab Content
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (activeTab) {
            0 -> {
                DossierFieldCard("Metabolic Vitals & Purse", resident.vitals.ifBlank { "Nominal" })
                DossierFieldCard("RuneScape Civilization Skills", resident.skills.ifBlank { "Developing initial crafts" })
                if (resident.goal.isNotBlank()) {
                    DossierFieldCard("Active Ambition / Goal", resident.goal)
                }
                if (resident.fortune.isNotBlank()) {
                    DossierFieldCard("Today's Disposition & XP Multiplier", resident.fortune)
                }
                if (resident.bookmark.isNotBlank()) {
                    DossierFieldCard("Great Library Bookmark", resident.bookmark)
                }
            }
            1 -> {
                if (resident.logs.isEmpty()) {
                    DossierFieldCard("Logs", "No recent episodic or crafting logs recorded yet.")
                } else {
                    resident.logs.forEachIndexed { idx, entry ->
                        DossierFieldCard("Log #${idx + 1}", entry)
                    }
                }
            }
            else -> {
                if (resident.chats.isEmpty()) {
                    DossierFieldCard("Spatial Hall & Rumors", "No recent spoken lines recorded.")
                } else {
                    resident.chats.forEachIndexed { idx, line ->
                        DossierFieldCard("Speech #${idx + 1}", line)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun DossierFieldCard(label: String, value: String) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.background)
            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = cs.secondary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary
        )
    }
}
