package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
data class SplitTrailExtendedColors(
    val positive: Color,
    val negative: Color
)

val LocalSplitTrailColors = staticCompositionLocalOf {
    SplitTrailExtendedColors(
        positive = PositiveBalanceLight,
        negative = NegativeBalanceLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = SlateSecondary,
    onSecondary = SlateOnSecondary,
    secondaryContainer = SlateSecondaryContainer,
    onSecondaryContainer = SlateOnSecondaryContainer,
    tertiary = CoralTertiary,
    onTertiary = CoralOnTertiary,
    tertiaryContainer = CoralTertiaryContainer,
    onTertiaryContainer = CoralOnTertiaryContainer,
    background = WarmAlabasterBackground,
    onBackground = DeepInkOnBackground,
    surface = PureWhiteSurface,
    onSurface = DeepInkOnBackground,
    surfaceVariant = SoftSageSurfaceVariant,
    onSurfaceVariant = MutedSlateOnSurfaceVariant,
    outline = CrispOutline,
    error = NegativeBalanceLight
)

private val DarkColorScheme = darkColorScheme(
    primary = MintPrimaryDark,
    onPrimary = MintOnPrimaryDark,
    primaryContainer = MintPrimaryContainerDark,
    onPrimaryContainer = MintOnPrimaryContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = SlateOnSecondaryDark,
    secondaryContainer = SlateSecondaryContainerDark,
    onSecondaryContainer = SlateOnSecondaryContainerDark,
    tertiary = CoralTertiaryDark,
    onTertiary = CoralOnTertiaryDark,
    tertiaryContainer = CoralTertiaryContainerDark,
    onTertiaryContainer = CoralOnTertiaryContainerDark,
    background = ObsidianBackgroundDark,
    onBackground = LightMistOnBackgroundDark,
    surface = CharcoalSurfaceDark,
    onSurface = LightMistOnBackgroundDark,
    surfaceVariant = DeepSlateSurfaceVariantDark,
    onSurfaceVariant = MutedMistOnSurfaceVariantDark,
    outline = SubtleOutlineDark,
    error = NegativeBalanceDark
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun SplitTrailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        SplitTrailExtendedColors(
            positive = PositiveBalanceDark,
            negative = NegativeBalanceDark
        )
    } else {
        SplitTrailExtendedColors(
            positive = PositiveBalanceLight,
            negative = NegativeBalanceLight
        )
    }

    CompositionLocalProvider(LocalSplitTrailColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
