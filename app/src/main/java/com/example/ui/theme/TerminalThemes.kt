package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

enum class TerminalThemePreset(val displayName: String, val cliName: String, val subtitle: String) {
    PHOSPHOR("Phosphor", "phosphor", "Obsidian charcoal + emerald"),
    MONOKAI("Monokai", "monokai", "Classic sublime dark syntax"),
    SOLARIZED_DARK("Solarized Dark", "solarized", "Precision Ethan Schoonover dark"),
    DRACULA("Dracula", "dracula", "High-contrast violet & neon mint"),
    NORD("Nord", "nord", "Arctic bluish frost slate"),
    GRUVBOX("Gruvbox", "gruvbox", "Warm retro groove terminal"),
    SOLARIZED_LIGHT("Solarized Light", "paper", "Daylight high-legibility paper"),
    CUSTOM("Custom Hex", "custom", "User-defined hex colors")
}

data class TerminalThemeConfig(
    val preset: TerminalThemePreset = TerminalThemePreset.PHOSPHOR,
    val customBackgroundHex: String = "#0D1117",
    val customSurfaceHex: String = "#161B22",
    val customTextHex: String = "#E6EDF3",
    val customAccentHex: String = "#34D399",
    val customSecondaryHex: String = "#38BDF8"
)

@Immutable
data class TerminalPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val warning: Color,
    val error: Color,
    val isDark: Boolean
)

object TerminalThemeEngine {

    private val HEX_REGEX = Regex("^#?[0-9A-Fa-f]{6}$")

    fun isValidHex(input: String): Boolean = HEX_REGEX.matches(input.trim())

    fun normalizeHex(input: String): String {
        val clean = input.trim().uppercase()
        return if (clean.startsWith("#")) clean else "#$clean"
    }

    fun parseHexColor(hex: String, fallback: Color): Color {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return fallback
        return try {
            val rgb = clean.toLong(16)
            Color(0xFF000000 or rgb)
        } catch (_: NumberFormatException) {
            fallback
        }
    }

    fun paletteForPreset(preset: TerminalThemePreset): TerminalPalette = when (preset) {
        TerminalThemePreset.PHOSPHOR -> TerminalPalette(
            background = PhosphorBg,
            surface = PhosphorSurface,
            surfaceElevated = PhosphorSurfaceAlt,
            border = PhosphorMuted.copy(alpha = 0.24f),
            textPrimary = PhosphorText,
            textMuted = PhosphorMuted,
            accentPrimary = PhosphorPrimary,
            accentSecondary = PhosphorSecondary,
            warning = PhosphorWarning,
            error = PhosphorError,
            isDark = true
        )
        TerminalThemePreset.MONOKAI -> TerminalPalette(
            background = MonokaiBg,
            surface = MonokaiSurface,
            surfaceElevated = MonokaiSurfaceAlt,
            border = MonokaiMuted.copy(alpha = 0.28f),
            textPrimary = MonokaiText,
            textMuted = MonokaiMuted,
            accentPrimary = MonokaiPrimary,
            accentSecondary = MonokaiSecondary,
            warning = MonokaiWarning,
            error = MonokaiError,
            isDark = true
        )
        TerminalThemePreset.SOLARIZED_DARK -> TerminalPalette(
            background = SolarizedDarkBg,
            surface = SolarizedDarkSurface,
            surfaceElevated = SolarizedDarkSurfaceAlt,
            border = SolarizedDarkMuted.copy(alpha = 0.28f),
            textPrimary = SolarizedDarkText,
            textMuted = SolarizedDarkMuted,
            accentPrimary = SolarizedDarkPrimary,
            accentSecondary = SolarizedDarkSecondary,
            warning = SolarizedDarkWarning,
            error = SolarizedDarkError,
            isDark = true
        )
        TerminalThemePreset.DRACULA -> TerminalPalette(
            background = DraculaBg,
            surface = DraculaSurface,
            surfaceElevated = DraculaSurfaceAlt,
            border = DraculaMuted.copy(alpha = 0.26f),
            textPrimary = DraculaText,
            textMuted = DraculaMuted,
            accentPrimary = DraculaPrimary,
            accentSecondary = DraculaSecondary,
            warning = DraculaWarning,
            error = DraculaError,
            isDark = true
        )
        TerminalThemePreset.NORD -> TerminalPalette(
            background = NordBg,
            surface = NordSurface,
            surfaceElevated = NordSurfaceAlt,
            border = NordMuted.copy(alpha = 0.28f),
            textPrimary = NordText,
            textMuted = NordMuted,
            accentPrimary = NordPrimary,
            accentSecondary = NordSecondary,
            warning = NordWarning,
            error = NordError,
            isDark = true
        )
        TerminalThemePreset.GRUVBOX -> TerminalPalette(
            background = GruvboxBg,
            surface = GruvboxSurface,
            surfaceElevated = GruvboxSurfaceAlt,
            border = GruvboxMuted.copy(alpha = 0.28f),
            textPrimary = GruvboxText,
            textMuted = GruvboxMuted,
            accentPrimary = GruvboxPrimary,
            accentSecondary = GruvboxSecondary,
            warning = GruvboxWarning,
            error = GruvboxError,
            isDark = true
        )
        TerminalThemePreset.SOLARIZED_LIGHT -> TerminalPalette(
            background = PaperBg,
            surface = PaperSurface,
            surfaceElevated = PaperSurfaceAlt,
            border = PaperMuted.copy(alpha = 0.28f),
            textPrimary = PaperText,
            textMuted = PaperMuted,
            accentPrimary = PaperPrimary,
            accentSecondary = PaperSecondary,
            warning = PaperWarning,
            error = PaperError,
            isDark = false
        )
        TerminalThemePreset.CUSTOM -> paletteForPreset(TerminalThemePreset.PHOSPHOR)
    }

    fun resolvePalette(config: TerminalThemeConfig): TerminalPalette {
        if (config.preset != TerminalThemePreset.CUSTOM) {
            return paletteForPreset(config.preset)
        }
        val bg = parseHexColor(config.customBackgroundHex, PhosphorBg)
        val surface = parseHexColor(config.customSurfaceHex, blendSurface(bg))
        val text = parseHexColor(config.customTextHex, PhosphorText)
        val accent = parseHexColor(config.customAccentHex, PhosphorPrimary)
        val secondary = parseHexColor(config.customSecondaryHex, PhosphorSecondary)
        val isDark = bg.luminance() < 0.5f
        val elevated = blendColor(surface, if (isDark) Color.White else Color.Black, 0.08f)
        val muted = text.copy(alpha = 0.64f)
        return TerminalPalette(
            background = bg,
            surface = surface,
            surfaceElevated = elevated,
            border = text.copy(alpha = 0.20f),
            textPrimary = text,
            textMuted = muted,
            accentPrimary = accent,
            accentSecondary = secondary,
            warning = if (isDark) PhosphorWarning else PaperWarning,
            error = if (isDark) PhosphorError else PaperError,
            isDark = isDark
        )
    }

    fun toColorScheme(palette: TerminalPalette): ColorScheme {
        val onPrimary = if (palette.accentPrimary.luminance() > 0.45f) Color(0xFF0A0E12) else Color.White
        val onSecondary = if (palette.accentSecondary.luminance() > 0.45f) Color(0xFF0A0E12) else Color.White
        return if (palette.isDark) {
            darkColorScheme(
                primary = palette.accentPrimary,
                onPrimary = onPrimary,
                primaryContainer = palette.accentPrimary.copy(alpha = 0.18f),
                onPrimaryContainer = palette.accentPrimary,
                secondary = palette.accentSecondary,
                onSecondary = onSecondary,
                secondaryContainer = palette.accentSecondary.copy(alpha = 0.16f),
                onSecondaryContainer = palette.accentSecondary,
                tertiary = palette.warning,
                onTertiary = Color(0xFF141004),
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textMuted,
                outline = palette.border,
                outlineVariant = palette.border.copy(alpha = 0.5f),
                error = palette.error,
                onError = Color(0xFF1A0707)
            )
        } else {
            lightColorScheme(
                primary = palette.accentPrimary,
                onPrimary = onPrimary,
                primaryContainer = palette.accentPrimary.copy(alpha = 0.16f),
                onPrimaryContainer = palette.textPrimary,
                secondary = palette.accentSecondary,
                onSecondary = onSecondary,
                secondaryContainer = palette.accentSecondary.copy(alpha = 0.14f),
                onSecondaryContainer = palette.textPrimary,
                tertiary = palette.warning,
                onTertiary = Color.White,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textMuted,
                outline = palette.border,
                outlineVariant = palette.border.copy(alpha = 0.5f),
                error = palette.error,
                onError = Color.White
            )
        }
    }

    private fun blendSurface(bg: Color): Color {
        val isDark = bg.luminance() < 0.5f
        return blendColor(bg, if (isDark) Color.White else Color.Black, 0.06f)
    }

    private fun blendColor(base: Color, overlay: Color, ratio: Float): Color {
        val inv = 1f - ratio
        return Color(
            red = base.red * inv + overlay.red * ratio,
            green = base.green * inv + overlay.green * ratio,
            blue = base.blue * inv + overlay.blue * ratio,
            alpha = 1f
        )
    }
}
