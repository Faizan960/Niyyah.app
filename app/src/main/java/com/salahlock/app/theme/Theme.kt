package com.salahlock.app.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

// Figma 2026 botanical porcelain theme.
private val LightThemeColors = lightColorScheme(
    primary = BotanicalLightPrimary,
    onPrimary = Color.White,
    primaryContainer = BotanicalLightPrimaryContainer,
    onPrimaryContainer = BotanicalLightText,

    secondary = BotanicalLightPrimary,
    onSecondary = Color.White,
    secondaryContainer = BotanicalLightPrimaryContainer,
    onSecondaryContainer = BotanicalLightText,

    tertiary = GoldAccent,
    onTertiary = LightSurface,
    tertiaryContainer = GoldLight,
    onTertiaryContainer = GoldDim,

    background = BotanicalLightBackground,
    onBackground = BotanicalLightText,
    surface = BotanicalLightSurface,
    onSurface = BotanicalLightText,
    surfaceVariant = BotanicalLightSurfaceSoft,
    onSurfaceVariant = BotanicalLightMuted,

    error = RustDanger,
    onError = LightSurface,
    errorContainer = RustLight,
    onErrorContainer = RustDanger,

    outline = BotanicalLightOutline,
    outlineVariant = BotanicalLightOutline,
)

// Figma 2026 botanical forest theme.
private val DarkThemeColors = darkColorScheme(
    primary = BotanicalDarkPrimary,
    onPrimary = BotanicalDarkOnPrimary,
    primaryContainer = BotanicalDarkHero,
    onPrimaryContainer = BotanicalDarkText,

    secondary = BotanicalDarkPrimary,
    onSecondary = BotanicalDarkOnPrimary,
    secondaryContainer = BotanicalDarkHero,
    onSecondaryContainer = BotanicalDarkText,

    tertiary = StitchGold,
    onTertiary = DarkBackground,
    tertiaryContainer = GoldDim,
    onTertiaryContainer = GoldLight,

    background = BotanicalDarkBackground,
    onBackground = BotanicalDarkText,
    surface = BotanicalDarkSurface,
    onSurface = BotanicalDarkText,
    surfaceVariant = BotanicalDarkSurfaceSoft,
    onSurfaceVariant = BotanicalDarkMuted,

    error = RustLight,
    onError = DarkBackground,
    errorContainer = RustDanger,
    onErrorContainer = RustLight,

    outline = BotanicalDarkOutline,
    outlineVariant = BotanicalDarkOutline,
)

private val AmoledThemeColors = darkColorScheme(
    primary = BotanicalDarkPrimary,
    onPrimary = BotanicalDarkOnPrimary,
    primaryContainer = AmoledEmeraldContainer,
    onPrimaryContainer = BotanicalDarkText,

    secondary = BotanicalDarkPrimary,
    onSecondary = BotanicalDarkOnPrimary,
    secondaryContainer = AmoledEmeraldContainer,
    onSecondaryContainer = BotanicalDarkText,

    tertiary = StitchGold,
    onTertiary = AmoledBackground,
    tertiaryContainer = GoldDim,
    onTertiaryContainer = GoldLight,
    
    background = AmoledBackground,
    onBackground = BotanicalDarkText,
    surface = AmoledSurface,
    onSurface = BotanicalDarkText,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = BotanicalDarkMuted,
    
    error = RustLight,
    onError = AmoledBackground,
    errorContainer = RustDanger,
    onErrorContainer = RustLight,
    
    outline = BotanicalDarkOutline,
    outlineVariant = BotanicalDarkOutline,
)

enum class ThemeMode {
    LIGHT, DARK, AMOLED
}

@Composable
fun SalahLockTheme(
    themeMode: ThemeMode = if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val targetColorScheme = when (themeMode) {
        ThemeMode.LIGHT -> LightThemeColors
        ThemeMode.DARK -> DarkThemeColors
        ThemeMode.AMOLED -> AmoledThemeColors
    }

    val animatedColorScheme = ColorScheme(
        primary = animateColor(targetColorScheme.primary),
        onPrimary = animateColor(targetColorScheme.onPrimary),
        primaryContainer = animateColor(targetColorScheme.primaryContainer),
        onPrimaryContainer = animateColor(targetColorScheme.onPrimaryContainer),
        inversePrimary = animateColor(targetColorScheme.inversePrimary),
        secondary = animateColor(targetColorScheme.secondary),
        onSecondary = animateColor(targetColorScheme.onSecondary),
        secondaryContainer = animateColor(targetColorScheme.secondaryContainer),
        onSecondaryContainer = animateColor(targetColorScheme.onSecondaryContainer),
        tertiary = animateColor(targetColorScheme.tertiary),
        onTertiary = animateColor(targetColorScheme.onTertiary),
        tertiaryContainer = animateColor(targetColorScheme.tertiaryContainer),
        onTertiaryContainer = animateColor(targetColorScheme.onTertiaryContainer),
        background = animateColor(targetColorScheme.background),
        onBackground = animateColor(targetColorScheme.onBackground),
        surface = animateColor(targetColorScheme.surface),
        onSurface = animateColor(targetColorScheme.onSurface),
        surfaceVariant = animateColor(targetColorScheme.surfaceVariant),
        onSurfaceVariant = animateColor(targetColorScheme.onSurfaceVariant),
        surfaceTint = animateColor(targetColorScheme.surfaceTint),
        inverseSurface = animateColor(targetColorScheme.inverseSurface),
        inverseOnSurface = animateColor(targetColorScheme.inverseOnSurface),
        error = animateColor(targetColorScheme.error),
        onError = animateColor(targetColorScheme.onError),
        errorContainer = animateColor(targetColorScheme.errorContainer),
        onErrorContainer = animateColor(targetColorScheme.onErrorContainer),
        outline = animateColor(targetColorScheme.outline),
        outlineVariant = animateColor(targetColorScheme.outlineVariant),
        scrim = animateColor(targetColorScheme.scrim),
        surfaceBright = animateColor(targetColorScheme.surfaceBright),
        surfaceContainer = animateColor(targetColorScheme.surfaceContainer),
        surfaceContainerHigh = animateColor(targetColorScheme.surfaceContainerHigh),
        surfaceContainerHighest = animateColor(targetColorScheme.surfaceContainerHighest),
        surfaceContainerLow = animateColor(targetColorScheme.surfaceContainerLow),
        surfaceContainerLowest = animateColor(targetColorScheme.surfaceContainerLowest),
        surfaceDim = animateColor(targetColorScheme.surfaceDim),
    )

    MaterialTheme(
        colorScheme = animatedColorScheme,
        typography = SalahLockTypography,
        shapes = NiyyahShapes,
        content = content,
    )
}

@Composable
private fun animateColor(targetValue: Color): Color {
    val animatedColor by animateColorAsState(
        targetValue = targetValue,
        animationSpec = tween(durationMillis = MotionTokens.Slow, easing = MotionTokens.StandardEasing),
        label = "themeColorAnimation"
    )
    return animatedColor
}
