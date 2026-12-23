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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiBackendMode
import com.example.domain.SystemTelemetry
import com.example.ui.theme.LocalTerminalPalette

@Composable
fun TelemetryTopHeader(
    telemetry: SystemTelemetry,
    aiMode: AiBackendMode,
    activePage: Int, // 0 = WEB (swipe right), 1 = CLI (home), 2 = CHAT (swipe left)
    isAppDrawerOpen: Boolean,
    activeSettingsContext: SettingsContext,
    onSelectPage: (Int) -> Unit,
    onToggleAppDrawer: () -> Unit,
    onOpenThemeSheet: () -> Unit,
    onOpenContextSettings: () -> Unit,
    modifier: Modifier = Modifier,
    hasWallpaper: Boolean = false,
    devHudSummary: String? = null,
    stackBadgeText: String? = null,
    stackOnline: Boolean = false,
    onTapStackBadge: () -> Unit = {}
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (hasWallpaper) palette.surface.copy(alpha = 0.86f) else palette.surface)
    ) {
        // Row 1: Real hardware telemetry strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = telemetry.timeText,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = telemetry.dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TelemetryBadge(
                    text = "${telemetry.batteryPercent}%${if (telemetry.isCharging) "+" else ""}",
                    accent = if (telemetry.batteryPercent <= 20) palette.error else palette.accentPrimary
                )
                TelemetryBadge(
                    text = telemetry.networkLabel,
                    accent = if (telemetry.networkLabel == "OFFLINE") palette.warning else palette.accentSecondary
                )
                if (!stackBadgeText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onTapStackBadge)
                            .testTag("telemetry_stack_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        TelemetryBadge(
                            text = stackBadgeText,
                            accent = if (stackOnline) cs.primary else palette.warning
                        )
                    }
                } else if (telemetry.availRamMb > 0) {
                    TelemetryBadge(
                        text = "${telemetry.availRamMb / 1024}.${(telemetry.availRamMb % 1024) / 100}G",
                        accent = palette.textMuted
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenThemeSheet,
                    modifier = Modifier.testTag("theme_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = "Open Theme Engine",
                        tint = cs.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onOpenContextSettings,
                    modifier = Modifier.testTag("context_settings_button")
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Open ${activeSettingsContext.title}",
                            tint = cs.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Row 2: Spatial navigation strip matching gestures: <- WEB | CLI | CHAT ->  +  ^ APPS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SpatialNavButton(
                label = "← WEB",
                selected = !isAppDrawerOpen && activePage == 0,
                testTag = "tab_web",
                onClick = { onSelectPage(0) },
                modifier = Modifier.weight(1f)
            )
            SpatialNavButton(
                label = "CLI",
                selected = !isAppDrawerOpen && activePage == 1,
                testTag = "tab_cli",
                onClick = { onSelectPage(1) },
                modifier = Modifier.weight(1f)
            )
            SpatialNavButton(
                label = if (aiMode == AiBackendMode.CLOUD_GEMINI) "CHAT[G] →" else "CHAT[L] →",
                selected = !isAppDrawerOpen && activePage == 2,
                testTag = "tab_chat",
                onClick = { onSelectPage(2) },
                modifier = Modifier.weight(1.15f)
            )
            SpatialNavButton(
                label = if (isAppDrawerOpen) "▼ CLOSE" else "▲ APPS",
                selected = isAppDrawerOpen,
                accentSecondary = true,
                testTag = "tab_apps",
                onClick = onToggleAppDrawer,
                modifier = Modifier.weight(1f)
            )
        }
        if (!devHudSummary.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .testTag("live_dev_hud"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DEV • $devHudSummary",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        HorizontalDivider(color = palette.border, thickness = 1.dp)
    }
}

@Composable
private fun SpatialNavButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentSecondary: Boolean = false
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val accent = if (accentSecondary) cs.secondary else cs.primary
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else palette.background.copy(alpha = 0.6f))
            .border(
                width = 1.dp,
                color = if (selected) accent else palette.border,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TelemetryBadge(
    text: String,
    accent: androidx.compose.ui.graphics.Color
) {
    val palette = LocalTerminalPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(palette.background)
            .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1
        )
    }
}
