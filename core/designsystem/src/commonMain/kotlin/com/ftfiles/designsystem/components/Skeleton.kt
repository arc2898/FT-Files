package com.ftfiles.designsystem.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ftfiles.designsystem.theme.FtSpacing

/** Non-content loading skeleton. It renders no fake files, names, sizes, or results. */
@Composable
fun FtSkeleton(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    width: Dp? = null,
    shape: Shape = RoundedCornerShape(50),
) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "ftSkeleton")
    val shimmer by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(FtDockMotion.SkeletonShimmerMillis), RepeatMode.Restart),
        label = "ftSkeletonShimmer",
    )
    val base = scheme.surfaceVariant
    val highlight = scheme.onSurface.copy(alpha = 0.08f)
    val sweep = shimmer * 600f - 300f
    val widthModifier = if (width == null) Modifier.fillMaxWidth() else Modifier.width(width)
    Box(
        modifier = modifier
            .then(widthModifier)
            .height(height)
            .clip(shape)
            .background(base)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, highlight, Color.Transparent),
                    startX = sweep,
                    endX = sweep + 220f,
                ),
            ),
    )
}

@Composable
fun FtSkeletonScreen(
    message: String = "Loading…",
    modifier: Modifier = Modifier,
    rows: Int = 7,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(FtSpacing.md)
            .semantics { contentDescription = message },
        verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
    ) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(FtSpacing.xxs))
        FtSkeleton(height = 26.dp, width = 180.dp, shape = RoundedCornerShape(12.dp))
        repeat(rows.coerceAtLeast(1)) { index ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FtSkeleton(width = 36.dp, height = 36.dp, shape = RoundedCornerShape(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FtSpacing.xxs)) {
                    FtSkeleton(height = 14.dp, width = if (index % 3 == 0) 180.dp else null)
                    FtSkeleton(height = 11.dp, width = if (index % 2 == 0) 120.dp else 90.dp)
                }
                FtSkeleton(width = 46.dp, height = 11.dp)
            }
        }
    }
}

@Composable
fun FtDockSkeleton(
    modifier: Modifier = Modifier,
    slots: Int = 4,
) {
    Row(
        modifier = modifier.padding(FtSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(slots.coerceAtLeast(1)) {
            FtSkeleton(width = 46.dp, height = 46.dp, shape = RoundedCornerShape(50))
        }
    }
}
