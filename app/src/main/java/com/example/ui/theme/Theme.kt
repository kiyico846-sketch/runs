package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class RunsExtendedColors(
    val border: Color,
    val borderStrong: Color,
    val divider: Color,
    val surfaceElevated: Color,
    val glassSurface: Color,
    val skyAccent: Color,
    val heroTop: Color,
    val heroMid: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val coach: Color,
    val coachContainer: Color,
    val textTertiary: Color,
    val mascotRingNeutral: Color,
    val isDark: Boolean
)

val LocalRunsColors = staticCompositionLocalOf {
    RunsExtendedColors(
        border = DarkBorder,
        borderStrong = DarkBorderStrong,
        divider = DarkDivider,
        surfaceElevated = DarkSurfaceElevated,
        glassSurface = DarkGlassSurface,
        skyAccent = AppleSky,
        heroTop = HeroBlueTopDark,
        heroMid = HeroBlueMidDark,
        success = RunsEmerald,
        successContainer = RunsEmeraldContainerDark,
        warning = RunsAmber,
        warningContainer = RunsAmberContainerDark,
        danger = RunsCoral,
        dangerContainer = RunsCoralContainerDark,
        coach = RunsIndigo,
        coachContainer = RunsIndigoContainerDark,
        textTertiary = DarkTextTertiary,
        mascotRingNeutral = MascotRingNeutralDark,
        isDark = true
    )
}

private val RunsDarkColorScheme = darkColorScheme(
    primary = AppleBlueDark,
    onPrimary = Color.White,
    primaryContainer = AppleBlueContainerDark,
    onPrimaryContainer = AppleSkySoft,
    secondary = RunsIndigo,
    onSecondary = Color.White,
    secondaryContainer = RunsIndigoContainerDark,
    onSecondaryContainer = RunsIndigo,
    tertiary = RunsAmber,
    onTertiary = DarkBackground,
    tertiaryContainer = RunsAmberContainerDark,
    onTertiaryContainer = RunsAmber,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = DarkBorderStrong,
    outline = DarkBorderStrong,
    outlineVariant = DarkBorder,
    error = RunsCoral,
    onError = Color.White,
    errorContainer = RunsCoralContainerDark,
    onErrorContainer = RunsCoral
)

private val RunsLightColorScheme = lightColorScheme(
    primary = AppleBlueLight,
    onPrimary = Color.White,
    primaryContainer = AppleBlueContainerLight,
    onPrimaryContainer = AppleBlueLight,
    secondary = RunsIndigoDark,
    onSecondary = Color.White,
    secondaryContainer = RunsIndigoContainerLight,
    onSecondaryContainer = RunsIndigoDark,
    tertiary = RunsAmberDark,
    onTertiary = Color.White,
    tertiaryContainer = RunsAmberContainerLight,
    onTertiaryContainer = RunsAmberDark,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightBorderStrong,
    outline = LightBorderStrong,
    outlineVariant = LightBorder,
    error = RunsCoralDark,
    onError = Color.White,
    errorContainer = RunsCoralContainerLight,
    onErrorContainer = RunsCoralDark
)

val RunsShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

object RunsTheme {
    val colors: RunsExtendedColors
        @Composable
        get() = LocalRunsColors.current
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RunsDarkColorScheme else RunsLightColorScheme
    val extendedColors = if (darkTheme) {
        RunsExtendedColors(
            border = DarkBorder,
            borderStrong = DarkBorderStrong,
            divider = DarkDivider,
            surfaceElevated = DarkSurfaceElevated,
            glassSurface = DarkGlassSurface,
            skyAccent = AppleSky,
            heroTop = HeroBlueTopDark,
            heroMid = HeroBlueMidDark,
            success = RunsEmerald,
            successContainer = RunsEmeraldContainerDark,
            warning = RunsAmber,
            warningContainer = RunsAmberContainerDark,
            danger = RunsCoral,
            dangerContainer = RunsCoralContainerDark,
            coach = RunsIndigo,
            coachContainer = RunsIndigoContainerDark,
            textTertiary = DarkTextTertiary,
            mascotRingNeutral = MascotRingNeutralDark,
            isDark = true
        )
    } else {
        RunsExtendedColors(
            border = LightBorder,
            borderStrong = LightBorderStrong,
            divider = LightDivider,
            surfaceElevated = LightSurfaceElevated,
            glassSurface = LightGlassSurface,
            skyAccent = AppleSky,
            heroTop = HeroBlueTopLight,
            heroMid = HeroBlueMidLight,
            success = RunsEmeraldDark,
            successContainer = RunsEmeraldContainerLight,
            warning = RunsAmberDark,
            warningContainer = RunsAmberContainerLight,
            danger = RunsCoralDark,
            dangerContainer = RunsCoralContainerLight,
            coach = RunsIndigoDark,
            coachContainer = RunsIndigoContainerLight,
            textTertiary = LightTextTertiary,
            mascotRingNeutral = MascotRingNeutralLight,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalRunsColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RunsTypography,
            shapes = RunsShapes,
            content = content
        )
    }
}
