package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalTerminalPalette = staticCompositionLocalOf {
    TerminalThemeEngine.paletteForPreset(TerminalThemePreset.PHOSPHOR)
}

@Composable
fun TermHomeTheme(
    themeConfig: TerminalThemeConfig = TerminalThemeConfig(),
    content: @Composable () -> Unit
) {
    val palette = TerminalThemeEngine.resolvePalette(themeConfig)
    val colorScheme = TerminalThemeEngine.toColorScheme(palette)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !palette.isDark
                controller.isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }

    CompositionLocalProvider(LocalTerminalPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
