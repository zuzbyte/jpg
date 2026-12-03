package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

@Immutable
data class ExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
)

private val LightExtendedColors = ExtendedColors(
    success = StatusSuccessLight,
    successContainer = StatusSuccessContainerLight,
    warning = StatusWarningLight,
    warningContainer = StatusWarningContainerLight,
    surfaceContainerLow = StudioLightSurfaceContainerLow,
    surfaceContainer = StudioLightSurfaceContainer,
    surfaceContainerHigh = StudioLightSurfaceContainerHigh,
)

private val DarkExtendedColors = ExtendedColors(
    success = StatusSuccessDark,
    successContainer = StatusSuccessContainerDark,
    warning = StatusWarningDark,
    warningContainer = StatusWarningContainerDark,
    surfaceContainerLow = DarkroomSurfaceContainerLow,
    surfaceContainer = DarkroomSurfaceContainer,
    surfaceContainerHigh = DarkroomSurfaceContainerHigh,
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = DarkroomPrimary,
    onPrimary = DarkroomOnPrimary,
    primaryContainer = DarkroomPrimaryContainer,
    onPrimaryContainer = DarkroomOnPrimaryContainer,
    secondary = DarkroomSecondary,
    onSecondary = DarkroomOnSecondary,
    secondaryContainer = DarkroomSecondaryContainer,
    onSecondaryContainer = DarkroomOnSecondaryContainer,
    tertiary = DarkroomTertiary,
    onTertiary = DarkroomOnTertiary,
    tertiaryContainer = DarkroomTertiaryContainer,
    onTertiaryContainer = DarkroomOnTertiaryContainer,
    background = DarkroomBackground,
    onBackground = DarkroomOnSurface,
    surface = DarkroomSurface,
    onSurface = DarkroomOnSurface,
    surfaceVariant = DarkroomSurfaceVariant,
    onSurfaceVariant = DarkroomOnSurfaceVariant,
    outline = DarkroomOutline,
    outlineVariant = DarkroomOutlineVariant,
    error = DarkroomError,
    errorContainer = DarkroomErrorContainer,
    onErrorContainer = DarkroomOnErrorContainer,
)

private val LightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = TerracottaOnPrimary,
    primaryContainer = TerracottaPrimaryContainer,
    onPrimaryContainer = TerracottaOnPrimaryContainer,
    secondary = OpticTealSecondary,
    onSecondary = OpticTealOnSecondary,
    secondaryContainer = OpticTealSecondaryContainer,
    onSecondaryContainer = OpticTealOnSecondaryContainer,
    tertiary = FilmGoldTertiary,
    onTertiary = FilmGoldOnTertiary,
    tertiaryContainer = FilmGoldTertiaryContainer,
    onTertiaryContainer = FilmGoldOnTertiaryContainer,
    background = StudioLightBackground,
    onBackground = StudioLightOnSurface,
    surface = StudioLightSurface,
    onSurface = StudioLightOnSurface,
    surfaceVariant = StudioLightSurfaceVariant,
    onSurfaceVariant = StudioLightOnSurfaceVariant,
    outline = StudioLightOutline,
    outlineVariant = StudioLightOutlineVariant,
    error = StudioLightError,
    errorContainer = StudioLightErrorContainer,
    onErrorContainer = StudioLightOnErrorContainer,
)

val ToJpgShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ToJpgTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    val extended = if (isDark) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ToJpgTypography,
            shapes = ToJpgShapes,
            content = content
        )
    }
}
