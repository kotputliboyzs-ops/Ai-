package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val AuraDarkColorScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = Color(0xFF031525),
    primaryContainer = CyanDeep,
    onPrimaryContainer = CyanGlow,
    secondary = IrisViolet,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = IrisDeep,
    onSecondaryContainer = IrisSoft,
    tertiary = AuroraMagenta,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = AuroraDeep,
    onTertiaryContainer = AuroraRose,
    background = ObsidianVoid,
    onBackground = StarlightText,
    surface = ObsidianSurface,
    onSurface = StarlightText,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = MistText,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = Color(0xFF213052),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = CoralError,
    onError = Color(0xFF33020E),
    errorContainer = CoralBg,
    onErrorContainer = Color(0xFFFECDD3)
)

private val AuraLightColorScheme = lightColorScheme(
    primary = CeruleanPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = CeruleanContainer,
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = RoyalViolet,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = RoyalVioletContainer,
    onSecondaryContainer = Color(0xFF3B0764),
    tertiary = BerryTertiary,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = BerryContainer,
    onTertiaryContainer = Color(0xFF831843),
    background = FrostVoid,
    onBackground = InkPrimary,
    surface = FrostSurface,
    onSurface = InkPrimary,
    surfaceVariant = FrostCard,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = FrostVoid,
    surfaceContainer = FrostCard,
    surfaceContainerHigh = FrostCardHigh,
    surfaceContainerHighest = Color(0xFFD6E2F5),
    outline = FrostOutline,
    outlineVariant = FrostOutlineSubtle,
    error = ErrorLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF881337)
)

val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AuraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) AuraDarkColorScheme else AuraLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content
    )
}
