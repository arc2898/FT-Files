package com.ftfiles.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.FileEntry
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtGlassSurface
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing

fun entryKey(entry: FileEntry): String = entry.providerId + "|" + entry.locator

@Composable
fun LibrarySelectionBar(
    selectedCount: Int,
    actions: List<Pair<String, ImageVector>>,
    onAction: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    FtGlassSurface(modifier = modifier, shape = RoundedCornerShape(FtRadii.hero)) {
        Row(
            modifier = Modifier.padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FtSpacing.xxs),
        ) {
            Text(
                text = "$selectedCount",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.padding(horizontal = FtSpacing.xs),
            )
            actions.forEach { (label, icon) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = FtSpacing.xxs),
                ) {
                    FtCircleIconButton(
                        icon = icon,
                        contentDescription = label,
                        onClick = { onAction(label) },
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    )
                    Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(FtSpacing.xxs))
            FtCircleIconButton(icon = FtIcons.Close, contentDescription = "Done", onClick = onCancel, containerColor = androidx.compose.ui.graphics.Color.Transparent)
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    scheme
}
