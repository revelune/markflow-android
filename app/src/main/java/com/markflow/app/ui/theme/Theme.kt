package com.markflow.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.markflow.app.domain.model.AppearanceConfig
import com.markflow.app.domain.model.MangaAccent
import com.markflow.app.domain.model.PaperThemeMode
import com.markflow.app.domain.model.UiPersonality

@Immutable
data class MarkFlowThemeTokens(
    val personality: UiPersonality,
    val paperTheme: PaperThemeMode,
    val accent: Color,
    val onAccent: Color,
    val paperBg: Color,
    val paperGrid: Color,
    val speedLineColor: Color,
    val panelSurface: Color,
    val panelAltSurface: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val hairline: Color,
    val inkBorder: Color,
    val inkShadow: Color
) {
    val isManga: Boolean get() = personality == UiPersonality.MANGA
    val isDarkPaper: Boolean get() = paperTheme != PaperThemeMode.DAY
}

val LocalMarkFlowTokens = staticCompositionLocalOf {
    resolveThemeTokens(AppearanceConfig())
}

fun resolveThemeTokens(config: AppearanceConfig): MarkFlowThemeTokens {
    val isDark = config.paperTheme != PaperThemeMode.DAY
    val accentColor = when {
        config.accent.isMono && isDark -> Color(0xFFF4EFE4)
        config.accent.isMono -> Color(0xFF141414)
        else -> Color(config.accent.colorArgb)
    }
    val onAccentColor = when {
        config.accent.isMono && isDark -> Color(0xFF141414)
        config.accent == MangaAccent.AMBER || config.accent == MangaAccent.SKY -> Color(0xFF141414)
        else -> Color.White
    }

    return when (config.paperTheme) {
        PaperThemeMode.DAY -> MarkFlowThemeTokens(
            personality = config.personality,
            paperTheme = config.paperTheme,
            accent = accentColor,
            onAccent = onAccentColor,
            paperBg = Color(0xFFF3EFE4),
            paperGrid = Color(0xFFE5DFD1),
            speedLineColor = Color(0xFFDCD5C5),
            panelSurface = Color(0xFFFAF8F2),
            panelAltSurface = Color(0xFFEFEAE0),
            inkPrimary = Color(0xFF141414),
            inkSecondary = Color(0xFF6F695E),
            hairline = Color(0xFFABA396),
            inkBorder = if (config.personality == UiPersonality.MANGA) Color(0xFF141414) else Color(0xFFD8D4CB),
            inkShadow = Color(0xFF141414)
        )
        PaperThemeMode.NIGHT -> MarkFlowThemeTokens(
            personality = config.personality,
            paperTheme = config.paperTheme,
            accent = accentColor,
            onAccent = onAccentColor,
            paperBg = Color(0xFF14151A),
            paperGrid = Color(0xFF20222B),
            speedLineColor = Color(0xFF272A35),
            panelSurface = Color(0xFF1C1E26),
            panelAltSurface = Color(0xFF252833),
            inkPrimary = Color(0xFFF4EFE4),
            inkSecondary = Color(0xFFA39E93),
            hairline = Color(0xFF424654),
            inkBorder = if (config.personality == UiPersonality.MANGA) Color(0xFFE5DFD1) else Color(0xFF343846),
            inkShadow = Color(0xFF050608)
        )
        PaperThemeMode.NORD -> MarkFlowThemeTokens(
            personality = config.personality,
            paperTheme = config.paperTheme,
            accent = accentColor,
            onAccent = onAccentColor,
            paperBg = Color(0xFF2E3440),
            paperGrid = Color(0xFF394150),
            speedLineColor = Color(0xFF434C5E),
            panelSurface = Color(0xFF3B4252),
            panelAltSurface = Color(0xFF434C5E),
            inkPrimary = Color(0xFFECEFF4),
            inkSecondary = Color(0xFFB3BECE),
            hairline = Color(0xFF606B80),
            inkBorder = if (config.personality == UiPersonality.MANGA) Color(0xFFD8DEE9) else Color(0xFF4C566A),
            inkShadow = Color(0xFF1A1E26)
        )
    }
}

@Composable
fun MarkFlowTheme(
    appearance: AppearanceConfig = AppearanceConfig(),
    content: @Composable () -> Unit
) {
    val tokens = resolveThemeTokens(appearance)
    val colorScheme = if (tokens.isDarkPaper) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            background = tokens.paperBg,
            onBackground = tokens.inkPrimary,
            surface = tokens.panelSurface,
            onSurface = tokens.inkPrimary,
            surfaceVariant = tokens.panelAltSurface,
            onSurfaceVariant = tokens.inkSecondary,
            outline = tokens.inkBorder
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            background = tokens.paperBg,
            onBackground = tokens.inkPrimary,
            surface = tokens.panelSurface,
            onSurface = tokens.inkPrimary,
            surfaceVariant = tokens.panelAltSurface,
            onSurfaceVariant = tokens.inkSecondary,
            outline = tokens.inkBorder
        )
    }

    CompositionLocalProvider(LocalMarkFlowTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MarkFlowTypography,
            content = content
        )
    }
}
