package com.ftfiles.desktop.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.ftfiles.designsystem.theme.LocalFtGlassEnabled
import com.ftfiles.desktop.data.DesktopSettingsState
import java.io.File

/**
 * Natural clear liquid-glass surface.
 *
 * No dark tint and no animated shine: a near-clear white material over the
 * (blurred) backdrop, a bright hairline rim and a faint static top light -
 * the way real glass reads. Compose Desktop exposes no backdrop-sampling
 * blur for live UI content, so the wallpaper layer itself is blurred
 * (see [decodeBlurredImage]) and this material stays honestly translucent.
 * With glass effects off the surface is fully opaque.
 */
@Composable
fun Modifier.glassSurface(alpha: Float = 0.14f): Modifier {
    val scheme = MaterialTheme.colorScheme
    if (!LocalFtGlassEnabled.current) {
        return this
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f))
    }
    val light = scheme.background.luminance() > 0.5f
    val baseAlpha = if (light) alpha + 0.14f else alpha
    return this
        .drawBehind {
            drawRect(Color.White.copy(alpha = baseAlpha))
            drawRect(
                Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                    endY = size.height * 0.45f,
                ),
            )
        }
        .border(1.dp, Color.White.copy(alpha = if (light) 0.5f else 0.22f))
}

/**
 * Themeable desktop backdrop: the accent gradient by default, or the user's
 * wallpaper - genuinely blurred while glass effects are on, sharp when off.
 */
@Composable
fun AppBackdrop(settings: DesktopSettingsState, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val wallpaper = remember(settings.backgroundImagePath, settings.fullEffects) {
        val path = settings.backgroundImagePath ?: return@remember null
        val file = File(path)
        if (settings.fullEffects) decodeBlurredImage(file) else decodeImage(file)
    }
    Box(modifier = Modifier.fillMaxSize().background(scheme.background)) {
        when {
            wallpaper != null -> Image(
                bitmap = wallpaper,
                contentDescription = "Desktop wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            settings.accentGradient -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            0f to scheme.primary.copy(alpha = 0.30f),
                            0.45f to scheme.background,
                            1f to scheme.primary.copy(alpha = 0.14f),
                        ),
                    ),
            )
        }
        content()
    }
}
