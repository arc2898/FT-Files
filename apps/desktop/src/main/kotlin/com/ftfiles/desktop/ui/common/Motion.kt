package com.ftfiles.desktop.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * FT-Files motion principles (desktop).
 *
 * - Squash & stretch: pressing deforms (shorter, wider); releasing overshoots.
 * - Staggering: lists enter item by item, never all at once.
 * - Exaggeration: springs overshoot deliberately (damping < 1), but readable text never moves.
 * - Rubber banding: dragging past a limit resists non-linearly instead of hard-stopping.
 * - Doherty threshold: every action shows feedback < 400 ms; anything slower gets a skeleton.
 * - Interruptible motion: springs retarget from their current value (no tweens for gestures).
 * - Fling: gestures keep their velocity and decay, never snap dead.
 */

/** Shared spring vocabulary. */
object FtMotion {
    /** Quick, bouncy press feedback (squash on down, stretch on release). */
    fun press() = spring<Float>(dampingRatio = 0.45f, stiffness = Spring.StiffnessHigh)

    /** Layout/size changes that settle softly. */
    fun settle() = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)

    /** Playful overshoot for entrances. */
    fun entrance() = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)

    /** Per-item stagger step (ms). Small lists feel choreographed, not slow. */
    const val STAGGER_STEP_MS = 24

    /** Doherty threshold: past this, show a skeleton instead of pretending it is instant. */
    const val DOHERTY_MS = 400L
}

/**
 * Rubber-band [value] past [limit]: inside the range it is untouched; beyond it
 * the excess is compressed asymptotically (never a hard wall, never unbounded).
 */
fun rubberBand(value: Float, limit: Float, resistance: Float = 0.55f): Float {
    if (abs(value) <= limit) return value
    val excess = abs(value) - limit
    val compressed = limit + excess * resistance / (1f + excess * resistance / limit.coerceAtLeast(1f))
    return if (value < 0) -compressed else compressed
}

fun rubberBandOffset(offset: Float, bound: Float): Float = rubberBand(offset, bound.coerceAtLeast(1f))

/**
 * Squash-and-stretch press feedback for tappable rows/cards.
 * Anisotropic scale: compresses vertically and widens horizontally on press,
 * then overshoots on release thanks to the under-damped spring.
 */
@Composable
fun Modifier.pressSquash(interactionSource: InteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleX by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 1.03f else 1f,
        animationSpec = FtMotion.press(),
        label = "squashX",
    )
    val scaleY by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = FtMotion.press(),
        label = "squashY",
    )
    return this.graphicsLayer {
        this.scaleX = scaleX
        this.scaleY = scaleY
    }
}

/**
 * Shimmering skeleton placeholder shown after [FtMotion.DOHERTY_MS] of loading.
 * Never shows fake file names - just neutral blocks where content will appear.
 */
@Composable
fun SkeletonRows(rows: Int = 7, modifier: Modifier = Modifier, compact: Boolean = false) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val shimmer by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(900),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "shimmer",
    )
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth()) {
        repeat(rows) { index ->
            androidx.compose.foundation.layout.Row(
                androidx.compose.ui.Modifier
                    .fillMaxWidth()
                    .height(if (compact) 26.dp else 32.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(scheme.surfaceVariant.copy(alpha = shimmer)))
                androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth((0.75f - (index % 3) * 0.15f).coerceAtLeast(0.2f))
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceVariant.copy(alpha = shimmer)),
                )
            }
        }
    }
}
