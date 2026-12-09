package com.claudereset.tracker.ui

import android.app.Activity
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

private val Context.themeDataStore by preferencesDataStore(name = "theme_preferences")
private val DARK_THEME_KEY = booleanPreferencesKey("is_dark_theme")

private val LocalThemeToggle = staticCompositionLocalOf<(Offset) -> Unit> { {} }

/**
 * Wraps the app theme and renders a 60/120 FPS circular reveal expanding
 * directly from the coordinates of [NightThemeToggleButton].
 */
@Composable
fun ThemeRevealContainer(
    content: @Composable (isDarkTheme: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()

    // Synchronous cache prevents a 1-frame flash on cold app launch
    val syncCache = remember {
        context.getSharedPreferences("theme_sync_cache", Context.MODE_PRIVATE)
    }
    val initialDark = remember {
        if (syncCache.contains("is_dark")) syncCache.getBoolean("is_dark", systemDark) else systemDark
    }

    val persistedDark by remember {
        context.themeDataStore.data.map { prefs -> prefs[DARK_THEME_KEY] }
    }.collectAsState(initial = initialDark)

    val activeDark = persistedDark ?: systemDark

    var isRevealing by remember { mutableStateOf(false) }
    var previousDark by remember { mutableStateOf(activeDark) }
    var targetDark by remember { mutableStateOf(activeDark) }
    var revealOrigin by remember { mutableStateOf(Offset.Unspecified) }
    val revealProgress = remember { Animatable(1f) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val toggleTheme: (Offset) -> Unit = { buttonCenter ->
        val nextDark = !(if (isRevealing) targetDark else activeDark)
        previousDark = if (isRevealing) targetDark else activeDark
        targetDark = nextDark
        revealOrigin = buttonCenter
        isRevealing = true

        // Persist immediately to both cache and DataStore
        syncCache.edit().putBoolean("is_dark", nextDark).apply()
        scope.launch(Dispatchers.IO) {
            context.themeDataStore.edit { prefs ->
                prefs[DARK_THEME_KEY] = nextDark
            }
        }

        activeJob?.cancel()
        activeJob = scope.launch {
            revealProgress.snapTo(0f)
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 480,
                    easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                )
            )
            isRevealing = false
        }
    }

    val displayedDark = if (isRevealing) targetDark else activeDark
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !displayedDark
        }
    }

    CompositionLocalProvider(LocalThemeToggle provides toggleTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isRevealing) {
                // Bottom layer: outgoing theme
                content(previousDark)

                // Top layer: incoming theme expanding from the half-moon button
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircularRevealShape(revealProgress.value, revealOrigin))
                ) {
                    content(targetDark)
                }
            } else {
                content(activeDark)
            }
        }
    }
}

/**
 * Circular half-moon toggle button whose surface, border, and icon colors
 * automatically stay consistent with the active Light/Dark theme.
 */
@Composable
fun NightThemeToggleButton(
    modifier: Modifier = Modifier
) {
    val onToggle = LocalThemeToggle.current
    var buttonCenter by remember { mutableStateOf(Offset.Unspecified) }

    // Detect whether current theme is dark from background luminance
    val isCurrentlyDark = MaterialTheme.colorScheme.background.let {
        (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) < 0.5f
    }

    val iconRotation by animateFloatAsState(
        targetValue = if (isCurrentlyDark) 0f else -24f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "moonRotation"
    )

    val containerColor = MaterialTheme.colorScheme.surfaceVariant
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val moonColor = MaterialTheme.colorScheme.primary

    Surface(
        onClick = { onToggle(buttonCenter) },
        modifier = modifier
            .size(40.dp)
            .onGloballyPositioned { coordinates ->
                buttonCenter = coordinates.boundsInRoot().center
            }
            .semantics {
                contentDescription = if (isCurrentlyDark) "Switch to Light Mode" else "Switch to Night Mode"
            },
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(contentAlignment = Alignment.Center) {
            CrescentMoonIcon(
                tint = moonColor,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(iconRotation)
            )
        }
    }
}

@Composable
private fun CrescentMoonIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val fullMoon = Path().apply {
            addOval(
                Rect(
                    offset = Offset(size.width * 0.16f, size.height * 0.16f),
                    size = Size(size.width * 0.68f, size.height * 0.68f)
                )
            )
        }
        val cutout = Path().apply {
            addOval(
                Rect(
                    offset = Offset(size.width * 0.36f, size.height * 0.08f),
                    size = Size(size.width * 0.60f, size.height * 0.60f)
                )
            )
        }
        val crescent = Path.combine(PathOperation.Difference, fullMoon, cutout)
        drawPath(path = crescent, color = tint)
    }
}

private class CircularRevealShape(
    private val progress: Float,
    private val center: Offset
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val origin = if (center.isSpecified) {
            center
        } else {
            Offset(size.width * 0.9f, size.height * 0.06f)
        }
        val maxRadius = hypot(
            max(origin.x, size.width - origin.x),
            max(origin.y, size.height - origin.y)
        )
        val radius = maxRadius * progress.coerceIn(0f, 1f)
        val path = Path().apply {
            addOval(
                Rect(
                    left = origin.x - radius,
                    top = origin.y - radius,
                    right = origin.x + radius,
                    bottom = origin.y + radius
                )
            )
        }
        return Outline.Generic(path)
    }
}
