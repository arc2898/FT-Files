package com.ftfiles.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ftfiles.designsystem.theme.FtGlass
import com.ftfiles.designsystem.theme.FtSpacing

/**
 * Restrained Liquid-Glass-inspired surface.
 *
 * Platform note (verified): Compose `Modifier.blur` / RenderEffect blur blurs the
 * element's own rendering, not the backdrop behind it, so true backdrop frosted
 * glass is not available with standard APIs. FT-Files therefore uses a translucent
 * material over scrolling content (the content genuinely shows through), a thin
 * border, a soft top highlight and a restrained shadow. Reduced-effects mode
 * raises opacity and lowers shadow. See docs/decisions/ADR-0002.
 */
@Composable
fun FtGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(percent = 50),
    fullEffects: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    interactive: Boolean = false,
    /** Surface alpha; 0f = fully transparent shell, content (icons) still drawn. Default keeps previous 72%/96%. */
    surfaceAlpha: Float? = null,
    /** Rendering style hook (Glass/Frosted/Glow/Bubble) applied to border + highlights + shadow. */
    style: FtGlassStyle = FtGlassStyle.GLASS,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val alpha = (surfaceAlpha ?: if (fullEffects) FtGlass.SURFACE_ALPHA_FULL else FtGlass.SURFACE_ALPHA_REDUCED).coerceIn(0f, 1f)
    val surfaceColor = scheme.surface.copy(alpha = alpha)
    // Reflection physics: a specular highlight follows the pointer and the
    // surface springs down on press — light-reactive glass, no fake blur.
    var pointerOffset by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (interactive && pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "glassPress",
    )
    val interactiveModifier = if (interactive) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull()
                    pointerOffset = change?.position
                    pressed = change?.pressed == true
                }
            }
        }
    } else {
        Modifier
    }
    val pressedBorder = if (interactive && pressed) 0.30f else FtGlass.BORDER_ALPHA
    val styleBorderBoost = when (style) {
        FtGlassStyle.GLASS -> 0f
        FtGlassStyle.FROSTED -> 0.06f
        FtGlassStyle.GLOW -> 0.10f
        FtGlassStyle.BUBBLE -> 0.08f
    }
    val borderColor = if (interactive && pressed) {
        scheme.onSurface.copy(alpha = 0.22f + styleBorderBoost)
    } else {
        scheme.onSurface.copy(alpha = (FtGlass.BORDER_ALPHA + styleBorderBoost).coerceAtMost(0.35f))
    }
    val shadowBase = if (fullEffects) 14.dp else 3.dp
    val shadowBoost = when (style) {
        FtGlassStyle.GLASS -> 0.dp
        FtGlassStyle.FROSTED -> (-4).dp
        FtGlassStyle.GLOW -> 6.dp
        FtGlassStyle.BUBBLE -> 8.dp
    }
    Box(
        modifier = modifier
            .then(interactiveModifier)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .shadow(
                elevation = shadowBase + shadowBoost,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.10f),
                spotColor = when (style) {
                    FtGlassStyle.GLOW -> scheme.primary.copy(alpha = 0.30f)
                    FtGlassStyle.BUBBLE -> Color.White.copy(alpha = 0.18f)
                    else -> Color.Black.copy(alpha = 0.14f)
                },
            )
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, borderColor, shape),
        contentAlignment = contentAlignment,
    ) {
        // Soft top highlight ridge — pass-through overlay.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (fullEffects) 0.16f else 0.05f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        // Pointer-tracked specular reflection (the "light follows finger" cue).
        if (interactive && pointerOffset != null) {
            val centre = pointerOffset!!
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (pressed) 0.30f else 0.16f),
                                Color.Transparent,
                            ),
                            center = centre,
                            radius = 260f,
                        ),
                    ),
            )
        }
        content()
    }
}

data class FtDockItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun FtGlassDock(
    items: List<FtDockItem>,
    selectedId: String,
    onSelect: (FtDockItem) -> Unit,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    fullEffects: Boolean = true,
    hapticsEnabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    FtGlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        fullEffects = fullEffects,
        interactive = true,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = FtSpacing.xs, vertical = FtSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(FtSpacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = item.id == selectedId
                val tint by animateColorAsState(
                    targetValue = if (selected) scheme.primary else scheme.onSurfaceVariant,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                    label = "dockTint",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                    label = "dockPill",
                )
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "dockScale",
                )
                Column(
                    modifier = Modifier
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(pillColor)
                        .clickable(role = Role.Tab) {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(item)
                        }
                        .semantics {
                            contentDescription = item.label
                            this.selected = selected
                            role = Role.Tab
                        }
                        .padding(horizontal = FtSpacing.md, vertical = FtSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(23.dp),
                    )
                    if (showLabels) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Capsule behaviour, compressed state: a small glass pill with the current
 * page icon and a settings shortcut. Tapping the pill expands the dock;
 * tapping settings jumps straight there.
 */
@Composable
fun FtCompressedPill(
    currentIcon: ImageVector,
    currentLabel: String,
    onExpand: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    fullEffects: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    FtGlassSurface(modifier = modifier, shape = RoundedCornerShape(percent = 50), fullEffects = fullEffects, interactive = true) {
        Row(
            modifier = Modifier.padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(scheme.primary.copy(alpha = 0.16f))
                    .clickable(role = Role.Button, onClick = onExpand)
                    .semantics { contentDescription = "$currentLabel. Expand dock." },
                contentAlignment = Alignment.Center,
            ) {
                Icon(currentIcon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(FtSpacing.xs))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(role = Role.Button, onClick = onOpenSettings)
                    .semantics { contentDescription = "Settings" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    com.ftfiles.designsystem.icons.FtIcons.Sliders,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

/**
 * Minimal behaviour: two floating glass circles anchored to the bottom
 * corners. Left shows the current page (tap opens the page switcher),
 * right opens Settings.
 */
@Composable
fun FtMinimalDock(
    currentIcon: ImageVector,
    currentLabel: String,
    onCurrentClick: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    fullEffects: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FtGlassSurface(shape = RoundedCornerShape(percent = 50), fullEffects = fullEffects, interactive = true) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(role = Role.Button, onClick = onCurrentClick)
                    .semantics { contentDescription = "$currentLabel. Open page switcher." },
                contentAlignment = Alignment.Center,
            ) {
                Icon(currentIcon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(25.dp))
            }
        }
        FtGlassSurface(shape = RoundedCornerShape(percent = 50), fullEffects = fullEffects, interactive = true) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(role = Role.Button, onClick = onOpenSettings)
                    .semantics { contentDescription = "Settings" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(com.ftfiles.designsystem.icons.FtIcons.Sliders, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(25.dp))
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    scheme
}

enum class FtGlassStyle { GLASS, FROSTED, GLOW, BUBBLE }

/** Small lettered drive chip, e.g. "A:" — shared by home, sidebar and explorer. */
@Composable
fun FtLetterBadge(
    letter: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = FtSpacing.xs, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
    }
}
