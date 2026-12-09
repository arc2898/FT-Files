package com.ftfiles.app.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box

/**
 * Staggered entrance for home sections and category tiles:
 * fade + rise with a spring, index-delayed. Disabled (instant) when the
 * reduced-effects setting is on.
 */
@Composable
fun AnimatedEntrance(
    index: Int = 0,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) { content() }
        return
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 420, delayMillis = index * 70, easing = FastOutSlowInEasing),
        label = "entrance",
    )
    val risePx = with(LocalDensity.current) { 18.dp.toPx() }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * risePx
        },
    ) {
        content()
    }
}

/** Gentle infinite float for category icons (each category offset by phase). */
@Composable
fun Modifier.categoryFloat(enabled: Boolean, phase: Int = 0): Modifier {
    if (!enabled) return this
    val transition = rememberInfiniteTransition(label = "categoryFloat$phase")
    val offsetY by transition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600 + phase * 180, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "floatY",
    )
    val density = LocalDensity.current
    val px = with(density) { offsetY.dp.toPx() }
    return this.graphicsLayer { translationY = px }
}
