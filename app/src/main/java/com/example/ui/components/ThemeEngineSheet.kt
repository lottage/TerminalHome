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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.prefs.UiLayoutConfig
import com.example.data.prefs.WallpaperMode
import com.example.ui.theme.LocalTerminalPalette
import com.example.ui.theme.TerminalThemeConfig
import com.example.ui.theme.TerminalThemeEngine
import com.example.ui.theme.TerminalThemePreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeEngineSheet(
    currentConfig: TerminalThemeConfig,
    layoutConfig: UiLayoutConfig,
    onSelectPreset: (TerminalThemePreset) -> Unit,
    onApplyCustomHex: (String, String, String, String, String) -> Unit,
    onSetWallpaperMode: (WallpaperMode) -> Unit,
    onSetWallpaperScrim: (Float) -> Unit,
    onPickWallpaperPhoto: () -> Unit,
    onClearWallpaper: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    var bgHex by remember(currentConfig.customBackgroundHex) { mutableStateOf(currentConfig.customBackgroundHex) }
    var surfaceHex by remember(currentConfig.customSurfaceHex) { mutableStateOf(currentConfig.customSurfaceHex) }
    var textHex by remember(currentConfig.customTextHex) { mutableStateOf(currentConfig.customTextHex) }
    var accentHex by remember(currentConfig.customAccentHex) { mutableStateOf(currentConfig.customAccentHex) }
    var secondaryHex by remember(currentConfig.customSecondaryHex) { mutableStateOf(currentConfig.customSecondaryHex) }

    val allHexValid = TerminalThemeEngine.isValidHex(bgHex) &&
        TerminalThemeEngine.isValidHex(surfaceHex) &&
        TerminalThemeEngine.isValidHex(textHex) &&
        TerminalThemeEngine.isValidHex(accentHex) &&
        TerminalThemeEngine.isValidHex(secondaryHex)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Terminal Theme Engine",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary
            )
            Text(
                text = "Choose a classic developer color scheme or configure custom #RRGGBB hex tokens. Also switchable via CLI (`theme monokai`).",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )

            // Preset List
            TerminalThemePreset.entries
                .filter { it != TerminalThemePreset.CUSTOM }
                .forEach { preset ->
                    val p = TerminalThemeEngine.paletteForPreset(preset)
                    val selected = currentConfig.preset == preset
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(p.background)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) p.accentPrimary else p.border,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("theme_preset_${preset.cliName}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = p.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = p.textMuted
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ColorSwatchDot(p.background, p.border)
                            ColorSwatchDot(p.textPrimary, p.border)
                            ColorSwatchDot(p.accentPrimary, p.border)
                            ColorSwatchDot(p.accentSecondary, p.border)
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected theme",
                                    tint = p.accentPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

            HorizontalDivider(color = palette.border)

            Text(
                text = "WALLPAPER & TRANSPARENCY",
                style = MaterialTheme.typography.titleSmall,
                color = cs.primary
            )
            Text(
                text = "Show your Android system/live wallpaper or pick any photo via zero-permission Android Photo Picker with adjustable readability scrim.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WallpaperMode.entries.forEach { mode ->
                    val selected = layoutConfig.wallpaperMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
                            .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(6.dp))
                            .clickable { onSetWallpaperMode(mode) }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("theme_wp_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label.substringBefore(" "),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) cs.primary else palette.textPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickWallpaperPhoto,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_pick_wallpaper_button")
                ) {
                    Icon(Icons.Filled.Image, contentDescription = "Pick wallpaper photo", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PICK PHOTO")
                }
                if (layoutConfig.wallpaperMode != WallpaperMode.NONE) {
                    OutlinedButton(
                        onClick = onClearWallpaper,
                        modifier = Modifier.testTag("theme_reset_wallpaper_button")
                    ) {
                        Text("SOLID")
                    }
                }
            }
            if (layoutConfig.wallpaperMode != WallpaperMode.NONE) {
                Text(
                    text = "WALLPAPER DIM / SCRIM (${(layoutConfig.wallpaperScrimAlpha * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.45f to "45%", 0.65f to "65%", 0.80f to "80%", 0.92f to "92%").forEach { (alpha, label) ->
                        val selected = kotlin.math.abs(layoutConfig.wallpaperScrimAlpha - alpha) < 0.08f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
                                .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(6.dp))
                                .clickable { onSetWallpaperScrim(alpha) }
                                .padding(vertical = 8.dp)
                                .testTag("theme_scrim_${label.removeSuffix("%")}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) cs.primary else palette.textPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.border)

            Text(
                text = "CUSTOM HEX CONFIGURATION",
                style = MaterialTheme.typography.titleSmall,
                color = cs.primary
            )

            // Live Custom Preview Box
            val previewBg = TerminalThemeEngine.parseHexColor(bgHex, palette.background)
            val previewText = TerminalThemeEngine.parseHexColor(textHex, palette.textPrimary)
            val previewAccent = TerminalThemeEngine.parseHexColor(accentHex, palette.accentPrimary)
            val previewSec = TerminalThemeEngine.parseHexColor(secondaryHex, palette.accentSecondary)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(previewBg)
                    .border(1.dp, previewAccent, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "dev@termhome:~/ $ ls -la",
                    style = MaterialTheme.typography.bodySmall,
                    color = previewAccent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "drwxr-xr-x  projects/   notes/   scripts/",
                    style = MaterialTheme.typography.bodySmall,
                    color = previewSec
                )
                Text(
                    text = "-rw-r--r--  README.md   custom_hex_ok",
                    style = MaterialTheme.typography.bodySmall,
                    color = previewText
                )
            }

            HexColorInputRow("Background Hex", bgHex, { bgHex = it }, "hex_bg_input")
            HexColorInputRow("Surface Hex", surfaceHex, { surfaceHex = it }, "hex_surface_input")
            HexColorInputRow("Text Hex", textHex, { textHex = it }, "hex_text_input")
            HexColorInputRow("Primary Accent Hex", accentHex, { accentHex = it }, "hex_accent_input")
            HexColorInputRow("Secondary Accent Hex", secondaryHex, { secondaryHex = it }, "hex_secondary_input")

            Button(
                onClick = {
                    if (allHexValid) {
                        onApplyCustomHex(bgHex, surfaceHex, textHex, accentHex, secondaryHex)
                    }
                },
                enabled = allHexValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apply_custom_hex_button")
            ) {
                Text("APPLY CUSTOM HEX THEME")
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ColorSwatchDot(color: Color, border: Color) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, border, CircleShape)
    )
}

@Composable
private fun HexColorInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String
) {
    val palette = LocalTerminalPalette.current
    val valid = TerminalThemeEngine.isValidHex(value)
    val parsed = TerminalThemeEngine.parseHexColor(value, palette.background)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(parsed)
                .border(1.dp, palette.border, RoundedCornerShape(6.dp))
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            isError = !valid,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
            modifier = Modifier
                .weight(1f)
                .testTag(testTag)
        )
    }
}
