package com.claudereset.tracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = WarmUmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = SandSecondaryContainer,
    onSecondaryContainer = EspressoOnBackground,
    background = CreamBackground,
    onBackground = EspressoOnBackground,
    surface = ParchmentSurface,
    onSurface = EspressoOnBackground,
    surfaceVariant = ParchmentSurfaceHigh,
    onSurfaceVariant = WarmSlateMuted,
    outline = WarmOutline
)

private val DarkColors = darkColorScheme(
    primary = AmberTerracottaPrimary,
    onPrimary = Color(0xFF3A1304),
    primaryContainer = AmberContainer,
    onPrimaryContainer = OnAmberContainer,
    secondary = MutedSandSecondary,
    onSecondary = Color(0xFF2B231D),
    secondaryContainer = DarkSandContainer,
    onSecondaryContainer = SoftCreamOnBackground,
    background = CharcoalBackground,
    onBackground = SoftCreamOnBackground,
    surface = CharcoalSurface,
    onSurface = SoftCreamOnBackground,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = MutedTaupe,
    outline = CharcoalOutline
)

@Composable
fun ClaudeResetTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
