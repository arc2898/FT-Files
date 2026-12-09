package com.ftfiles.desktop.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.Page
import com.ftfiles.desktop.ui.ToolPage

/** Hub for the workstation tools. Cards lead to real screens, never to mock content. */
@Composable
fun ToolsScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.md),
    ) {
        Text("Tools", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
        Text(
            "Desktop-class storage tools. Destructive actions are capability-gated and confirmed.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )

        ToolCard(
            icon = FtIcons.Usb,
            title = ToolPage.USB_CENTER.title,
            subtitle = ToolPage.USB_CENTER.subtitle,
        ) { app.navigate(Page.Tool(ToolPage.USB_CENTER)) }
        ToolCard(
            icon = FtIcons.Partition,
            title = ToolPage.PARTITIONS.title,
            subtitle = ToolPage.PARTITIONS.subtitle,
        ) { app.navigate(Page.Tool(ToolPage.PARTITIONS)) }
        ToolCard(
            icon = FtIcons.Archive,
            title = ToolPage.ARCHIVES.title,
            subtitle = ToolPage.ARCHIVES.subtitle,
        ) { app.navigate(Page.Tool(ToolPage.ARCHIVES)) }

        FtCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(FtIcons.Shield, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(FtSpacing.xs))
                Column(Modifier.weight(1f)) {
                    Text("Raw disk access", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                    Text(
                        when (app.rawAccess) {
                            RawDisk.RawAccess.GRANTED -> "Granted (running elevated). Partition inspection and image writing are available."
                            RawDisk.RawAccess.DENIED -> "Denied. Run FT-Files as administrator to inspect physical disks or write images."
                            RawDisk.RawAccess.UNKNOWN -> "Unknown. Run as administrator to be sure."
                            null -> "Checking…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}

@Composable
private fun ToolCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(FtSpacing.sm))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}
