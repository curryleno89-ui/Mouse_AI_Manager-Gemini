package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

object MouseLabSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 40.dp
}

private val MouseLabDarkColors = darkColorScheme(
    primary = AccentPrimary,
    onPrimary = OnAccent,
    primaryContainer = AccentContainer,
    onPrimaryContainer = AccentPrimary,
    secondary = EmeraldAccent,
    onSecondary = SlateBg,
    secondaryContainer = SuccessContainer,
    onSecondaryContainer = EmeraldAccent,
    tertiary = AmberAccent,
    onTertiary = SlateBg,
    tertiaryContainer = WarningContainer,
    onTertiaryContainer = AmberAccent,
    background = SlateBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = SlateSurfaceContainer,
    surfaceContainerLow = SlateSurface,
    surfaceContainerHigh = SurfaceElevated,
    outline = BorderSubtle,
    outlineVariant = BorderSubtle,
    error = RoseError,
    onError = TextPrimary,
    errorContainer = DangerContainer,
    onErrorContainer = RoseError
)

private val MouseLabShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MouseLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MouseLabDarkColors,
        typography = MouseLabTypography,
        shapes = MouseLabShapes,
        content = content
    )
}
