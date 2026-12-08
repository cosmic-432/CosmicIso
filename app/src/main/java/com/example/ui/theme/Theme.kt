package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.cosmiciso.data.AppThemeMode

private val CosmicDarkColorScheme = darkColorScheme(
    primary = CosmicViolet,
    onPrimary = Color(0xFF0A0816),
    primaryContainer = CosmicVioletContainer,
    onPrimaryContainer = Color(0xFFE7E3FF),
    secondary = CosmicTeal,
    onSecondary = Color(0xFF041C18),
    secondaryContainer = CosmicTealContainer,
    onSecondaryContainer = Color(0xFFC8F7EE),
    tertiary = CosmicTeal,
    onTertiary = Color(0xFF041C18),
    background = CosmicDarkBg,
    onBackground = CosmicDarkTextPrimary,
    surface = CosmicDarkSurface,
    onSurface = CosmicDarkTextPrimary,
    surfaceVariant = CosmicDarkBgSecondary,
    onSurfaceVariant = CosmicDarkTextSecondary,
    surfaceContainerLowest = CosmicDarkSurfaceInset,
    surfaceContainerLow = CosmicDarkBgSecondary,
    surfaceContainer = CosmicDarkSurface,
    surfaceContainerHigh = CosmicDarkSurfaceElevated,
    outline = Color(0xFF293142),
    outlineVariant = Color(0xFF1A202D),
    error = CosmicDangerDark,
    onError = Color(0xFF220509),
    errorContainer = CosmicDangerContainerDark,
    onErrorContainer = Color(0xFFFFD6DA),
)

private val CosmicLightColorScheme = lightColorScheme(
    primary = CosmicVioletLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = CosmicVioletContainerLight,
    onPrimaryContainer = Color(0xFF211663),
    secondary = CosmicTealLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = CosmicTealContainerLight,
    onSecondaryContainer = Color(0xFF073B32),
    tertiary = CosmicTealLight,
    onTertiary = Color(0xFFFFFFFF),
    background = CosmicLightBg,
    onBackground = CosmicLightTextPrimary,
    surface = CosmicLightSurface,
    onSurface = CosmicLightTextPrimary,
    surfaceVariant = CosmicLightBgSecondary,
    onSurfaceVariant = CosmicLightTextSecondary,
    surfaceContainerLowest = CosmicLightSurfaceInset,
    surfaceContainerLow = CosmicLightBgSecondary,
    surfaceContainer = CosmicLightSurface,
    surfaceContainerHigh = CosmicLightSurfaceElevated,
    outline = Color(0xFFC4CDDF),
    outlineVariant = Color(0xFFD7DFEC),
    error = CosmicDangerLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = CosmicDangerContainerLight,
    onErrorContainer = Color(0xFF4F0A14),
)

val CosmicShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun CosmicIsoTheme(
    themeMode: AppThemeMode = AppThemeMode.Dark,
    content: @Composable () -> Unit,
) {
    val useDarkTheme = when (themeMode) {
        AppThemeMode.Dark -> true
        AppThemeMode.Light -> false
        AppThemeMode.System -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDarkTheme) CosmicDarkColorScheme else CosmicLightColorScheme
    val extendedColors = if (useDarkTheme) DarkCosmicExtendedColors else LightCosmicExtendedColors

    CompositionLocalProvider(LocalCosmicColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CosmicTypography,
            shapes = CosmicShapes,
            content = content,
        )
    }
}
