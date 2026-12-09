package com.ftfiles.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.theme.FtSpacing

/**
 * Storage occupancy indicator: occupied-vs-free bar with percentages.
 * Data derives purely from StatFs (via DriveInfo); unknown capacity renders
 * an honest "capacity not reported" caption instead of a fake bar.
 */
@Composable
fun DriveUsageBar(
    drive: DriveInfo,
    modifier: Modifier = Modifier,
    barHeight: androidx.compose.ui.unit.Dp = 6.dp,
    showLabels: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val total = drive.totalBytes
    val used = drive.usedBytes
    val free = drive.freeBytes
    val fraction = if (total != null && total > 0 && used != null) {
        (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else null

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(percent = 50))
                .background(scheme.surfaceVariant),
        ) {
            if (fraction != null && fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(barHeight)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(scheme.primary, scheme.primary.copy(alpha = 0.72f)),
                            ),
                        ),
                )
            }
        }
        if (showLabels) {
            Spacer(Modifier.height(FtSpacing.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (total != null && used != null && free != null) {
                    val percentUsed = ((used.toFloat() / total.toFloat()) * 100).toInt()
                    Text(
                        text = "${SizeFormat.format(free)} free",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    Text(
                        text = "· ${SizeFormat.format(used)} used ($percentUsed%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Capacity not reported by Android",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Percent-used label for dense rows (sidebar, chips): "63% used". */
fun driveUsedPercent(drive: DriveInfo): String? {
    val total = drive.totalBytes ?: return null
    val used = drive.usedBytes ?: return null
    if (total <= 0) return null
    return "${((used.toFloat() / total.toFloat()) * 100).toInt()}% used"
}
