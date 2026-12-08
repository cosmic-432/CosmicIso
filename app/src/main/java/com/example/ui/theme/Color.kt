package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// CosmicISO Brand Dark Palette (Primary)
val CosmicDarkBg = Color(0xFF050609)
val CosmicDarkBgSecondary = Color(0xFF0B0D12)
val CosmicDarkSurface = Color(0xFF11151D)
val CosmicDarkSurfaceElevated = Color(0xFF161B26)
val CosmicDarkSurfaceInset = Color(0xFF080A0F)
val CosmicDarkTextPrimary = Color(0xFFF5F7FA)
val CosmicDarkTextSecondary = Color(0xFF9299A6)
val CosmicViolet = Color(0xFF8B7CFF)
val CosmicVioletContainer = Color(0xFF201D38)
val CosmicTeal = Color(0xFF55D6BE)
val CosmicTealContainer = Color(0xFF122B28)
val CosmicDangerDark = Color(0xFFFF6B7A)
val CosmicDangerContainerDark = Color(0xFF31141B)
val CosmicWarningDark = Color(0xFFF3B75E)
val CosmicWarningContainerDark = Color(0xFF2D2312)

// CosmicISO Brand Light Palette (Alternative)
val CosmicLightBg = Color(0xFFECEFF6)
val CosmicLightBgSecondary = Color(0xFFE3E7F0)
val CosmicLightSurface = Color(0xFFF4F6FB)
val CosmicLightSurfaceElevated = Color(0xFFFFFFFF)
val CosmicLightSurfaceInset = Color(0xFFE0E5EF)
val CosmicLightTextPrimary = Color(0xFF0E121B)
val CosmicLightTextSecondary = Color(0xFF576071)
val CosmicVioletLight = Color(0xFF6352E8)
val CosmicVioletContainerLight = Color(0xFFE9E6FF)
val CosmicTealLight = Color(0xFF12947E)
val CosmicTealContainerLight = Color(0xFFD9F3EE)
val CosmicDangerLight = Color(0xFFC93346)
val CosmicDangerContainerLight = Color(0xFFFCE4E7)
val CosmicWarningLight = Color(0xFFB56E0C)
val CosmicWarningContainerLight = Color(0xFFFDF1DC)

@Immutable
data class CosmicExtendedColors(
    val isDark: Boolean,
    val canvas: Color,
    val canvasSecondary: Color,
    val surfaceRaised: Color,
    val surfaceInset: Color,
    val lightRim: Color,
    val darkRim: Color,
    val subtleBorder: Color,
    val selectionTint: Color,
    val accentViolet: Color,
    val accentTeal: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
)

val DarkCosmicExtendedColors = CosmicExtendedColors(
    isDark = true,
    canvas = CosmicDarkBg,
    canvasSecondary = CosmicDarkBgSecondary,
    surfaceRaised = CosmicDarkSurface,
    surfaceInset = CosmicDarkSurfaceInset,
    lightRim = Color(0xFF232A39),
    darkRim = Color(0xFF030406),
    subtleBorder = Color(0xFF1E2432),
    selectionTint = Color(0x248B7CFF),
    accentViolet = CosmicViolet,
    accentTeal = CosmicTeal,
    warning = CosmicWarningDark,
    warningContainer = CosmicWarningContainerDark,
    danger = CosmicDangerDark,
    dangerContainer = CosmicDangerContainerDark,
)

val LightCosmicExtendedColors = CosmicExtendedColors(
    isDark = false,
    canvas = CosmicLightBg,
    canvasSecondary = CosmicLightBgSecondary,
    surfaceRaised = CosmicLightSurface,
    surfaceInset = CosmicLightSurfaceInset,
    lightRim = Color(0xFFFFFFFF),
    darkRim = Color(0xFFC6CEDF),
    subtleBorder = Color(0xFFD5DCE9),
    selectionTint = Color(0x1C6352E8),
    accentViolet = CosmicVioletLight,
    accentTeal = CosmicTealLight,
    warning = CosmicWarningLight,
    warningContainer = CosmicWarningContainerLight,
    danger = CosmicDangerLight,
    dangerContainer = CosmicDangerContainerLight,
)

val LocalCosmicColors = staticCompositionLocalOf { DarkCosmicExtendedColors }
