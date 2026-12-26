package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LammaDarkColorScheme = darkColorScheme(
    primary = LammaNeonPurple,
    onPrimary = Color(0xFF140024),
    primaryContainer = LammaDeepPurpleContainer,
    onPrimaryContainer = LammaSoftLavender,
    secondary = LammaMagentaGlow,
    onSecondary = Color(0xFF1E0028),
    secondaryContainer = Color(0xFF3A125E),
    onSecondaryContainer = Color(0xFFF6D8FF),
    tertiary = LammaCyanPulse,
    onTertiary = Color(0xFF001F2E),
    background = LammaVoidBlack,
    onBackground = LammaTextPrimary,
    surface = LammaDeepObsidian,
    onSurface = LammaTextPrimary,
    surfaceVariant = LammaSurfaceDark,
    onSurfaceVariant = LammaTextSecondary,
    surfaceContainerLowest = LammaVoidBlack,
    surfaceContainerLow = LammaDeepObsidian,
    surfaceContainer = LammaSurfaceDark,
    surfaceContainerHigh = LammaSurfaceElevated,
    surfaceContainerHighest = Color(0xFF251547),
    outline = LammaSurfaceBorder,
    outlineVariant = Color(0xFF34185E),
    error = LammaErrorNeon,
    onError = Color(0xFF2C0011),
)

val LammaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun LammaAiTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = LammaDarkColorScheme,
            typography = LammaTypography,
            shapes = LammaShapes,
            content = content,
        )
    }
}
