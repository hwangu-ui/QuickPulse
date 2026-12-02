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
data class PollSignalColors(
    val yesAccent: Color,
    val yesContainer: Color,
    val noAccent: Color,
    val noContainer: Color,
    val maybeAccent: Color,
    val maybeContainer: Color
)

private val LightPollSignalColors = PollSignalColors(
    yesAccent = YesEmeraldLight,
    yesContainer = YesEmeraldContainerLight,
    noAccent = NoCoralLight,
    noContainer = NoCoralContainerLight,
    maybeAccent = MaybeAmberLight,
    maybeContainer = MaybeAmberContainerLight
)

private val DarkPollSignalColors = PollSignalColors(
    yesAccent = YesEmeraldDark,
    yesContainer = YesEmeraldContainerDark,
    noAccent = NoCoralDark,
    noContainer = NoCoralContainerDark,
    maybeAccent = MaybeAmberDark,
    maybeContainer = MaybeAmberContainerDark
)

val LocalPollSignalColors = staticCompositionLocalOf { LightPollSignalColors }

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = Color(0xFF0A192F),
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = DarkOnSurface,
    tertiary = YesEmeraldDark,
    onTertiary = Color(0xFF022C22),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = NoCoralDark,
    errorContainer = NoCoralContainerDark,
    onErrorContainer = Color(0xFFFEE2E2)
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = LightOnSurface,
    tertiary = YesEmeraldLight,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = NoCoralLight,
    errorContainer = NoCoralContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val QuickPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun QuickPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val signalColors = if (darkTheme) DarkPollSignalColors else LightPollSignalColors

    CompositionLocalProvider(LocalPollSignalColors provides signalColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = QuickPulseTypography,
            shapes = QuickPulseShapes,
            content = content
        )
    }
}
