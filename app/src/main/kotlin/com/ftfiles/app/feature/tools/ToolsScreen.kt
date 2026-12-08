package com.ftfiles.app.feature.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ftfiles.app.data.AppGraph
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtNavRow
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.UsbCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tools hub. Statuses shown here are computed from the real device state. */
@Composable
fun ToolsScreen(
    graph: AppGraph,
    onOpenRoute: (String) -> Unit,
    onOpenVaultTab: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var usbCount by remember { mutableStateOf<Int?>(null) }
    val history by graph.historyRepository.state.collectAsStateWithLifecycle()
    val settingsForTools by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    val advancedVisible = settingsForTools?.advancedToolsVisible ?: false

    LaunchedEffect(Unit) {
        usbCount = withContext(Dispatchers.IO) { UsbCatalog.enumerate(context).size }
    }

    LazyColumn(
        contentPadding = PaddingValues(FtSpacing.md),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Text("Tools", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
            Spacer(Modifier.height(FtSpacing.xxs))
            Text("Storage workstation utilities for this device", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }

        if (advancedVisible) {
        item {
            FtSectionHeader(title = "USB & disks")
            Spacer(Modifier.height(FtSpacing.sm))
            FtCard(contentPadding = FtSpacing.xs) {
                Column {
                    ToolRow(
                        icon = FtIcons.Usb,
                        title = "USB Center",
                        subtitle = usbCount?.let { count ->
                            if (count == 0) "No USB devices detected" else "$count USB device(s) detected"
                        } ?: "Detecting USB devices…",
                        onClick = { onOpenRoute("usbCenter") },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    ToolRow(
                        icon = FtIcons.Disc,
                        title = "Image Writer",
                        subtitle = "Write bootable images — capability-checked first",
                        onClick = { onOpenRoute("imageWriter") },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    ToolRow(
                        icon = FtIcons.Partition,
                        title = "Partition Inspector",
                        subtitle = "GPT / MBR tables from disk images you choose",
                        onClick = { onOpenRoute("partitions") },
                    )
                }
            }
        }
        }

        item {
            FtSectionHeader(title = "Files & diagnostics")
            Spacer(Modifier.height(FtSpacing.sm))
            FtCard(contentPadding = FtSpacing.xs) {
                Column {
                    ToolRow(
                        icon = FtIcons.Archive,
                        title = "Archive Manager",
                        subtitle = "Browse and extract ZIP archives",
                        onClick = { onOpenRoute("archives") },
                    )
                    if (advancedVisible) {
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        ToolRow(
                            icon = FtIcons.Cpu,
                            title = "Storage Inspector",
                            subtitle = "Volumes, permissions and device diagnostics",
                            onClick = { onOpenRoute("inspector") },
                        )
                    }
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    ToolRow(
                        icon = FtIcons.Refresh,
                        title = "Device Care",
                        subtitle = "Clean caches · RAM & processor usage",
                        onClick = { onOpenRoute("systemCare") },
                    )
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                    ToolRow(
                        icon = FtIcons.Shield,
                        title = "Shadow Vault",
                        subtitle = if (graph.vaultManager.vaultExists) "Encrypted storage right here" else "Create encrypted storage",
                        onClick = onOpenVaultTab,
                    )
                }
            }
        }

        if (history.toolEvents.isNotEmpty()) {
            item {
                FtSectionHeader(title = "Recent tool activity")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.md) {
                    Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                        history.toolEvents.take(5).forEach { event ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    if (event.isError) FtIcons.Warning else FtIcons.Check,
                                    contentDescription = null,
                                    tint = if (event.isError) scheme.error else scheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(FtSpacing.sm))
                                Column {
                                    Text(event.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                                    Text(
                                        com.ftfiles.app.ui.common.formatDateTime(event.atMillis),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            FtCard {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(FtIcons.Info, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(FtSpacing.md))
                    Text(
                        "Partition editing, raw image writing and userspace ext/Btrfs reading need raw block access stock Android withholds. FT-Files checks capability first and says plainly when root, hardware or a later milestone is required.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(96.dp))
        }
    }
}

@Composable
private fun ToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.control))
            .clickable(onClick = onClick)
            .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(FtSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Icon(FtIcons.ChevronRight, contentDescription = "Open $title", tint = scheme.onSurfaceVariant.copy(alpha = 0.65f), modifier = Modifier.size(20.dp))
    }
}
