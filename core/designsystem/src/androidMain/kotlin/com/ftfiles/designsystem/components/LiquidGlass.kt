package com.ftfiles.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * Real backdrop-sampled Liquid Glass (Kyant0 Backdrop / `io.github.kyant0:backdrop`).
 * Callers must mark scrolling content with `Modifier.layerBackdrop(backdrop)` behind this surface.
 * Falls back are handled by FtGlassSurface when no backdrop is available.
 */
@Composable
fun FtLiquidGlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(percent = 50),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(shape)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(8.dp.toPx())
                    lens(20.dp.toPx(), 20.dp.toPx(), chromaticAberration = true)
                },
                highlight = { Highlight.Default.copy(alpha = 0.42f) },
                shadow = { Shadow(alpha = 0.16f) },
                onDrawSurface = { drawRect(scheme.surface.copy(alpha = 0.03f)) },
            ),
        contentAlignment = contentAlignment,
    ) { content() }
}
