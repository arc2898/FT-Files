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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.feature.home.DriveUsageBar
import com.ftfiles.desktop.storage.PhysicalDisk
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.Page
import com.ftfiles.desktop.ui.ToolPage
import kotlinx.coroutines.launch

/** Real removable volumes and USB physical disks, as Windows reports them. */
@Composable
fun UsbCenterScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var disks by remember { mutableStateOf<List<PhysicalDisk>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            disks = null
            error = null
            val all = RawDisk.listDisks()
            if (all.isEmpty()) error = "Windows did not report physical disks (Get-Disk unavailable or timed out)."
            disks = all
        }
    }
    LaunchedEffect(Unit) { refresh() }

    val removableVolumes = app.drives.filter { it.isRemovable }
    val usbDisks = disks?.filter { it.busType.equals("USB", ignoreCase = true) } ?: emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("USB Center", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
                Text(
                    "Removable volumes and USB-attached disks. Nothing is shown unless Windows reports it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { app.refreshDrives(); refresh() }) { Text("Refresh") }
        }

        FtSectionHeader(title = "Removable volumes")
        if (removableVolumes.isEmpty()) {
            Text("No removable volumes are mounted right now.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        } else {
            removableVolumes.forEach { volume ->
                FtCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(FtIcons.Usb, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(FtSpacing.xs))
                            Text("${volume.letterLabel} ${volume.label}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { app.openLocation(volume.rootLocator) }) { Text("Browse") }
                        }
                        DriveUsageBar(volume)
                    }
                }
            }
        }

        FtSectionHeader(title = "USB physical disks")
        when {
            disks == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(FtSpacing.xs))
                Text("Querying disks…", style = MaterialTheme.typography.bodySmall)
            }
            usbDisks.isEmpty() -> FtEmptyState(
                icon = FtIcons.Usb,
                title = "No USB disks connected",
                message = error ?: "Plug in a USB drive and press Refresh. Get-Disk reports BusType USB when one is attached.",
            )
            else -> usbDisks.forEach { disk -> DiskRow(disk) }
        }

        FtSectionHeader(title = "All physical disks")
        (disks ?: emptyList()).forEach { disk ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(FtIcons.Drive, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(FtSpacing.xs))
                Text("PhysicalDrive${disk.number}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(130.dp))
                Text(disk.friendlyName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(SizeFormat.format(disk.sizeBytes), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                if (disk.isSystem || disk.isBoot) {
                    Spacer(Modifier.width(FtSpacing.xs))
                    Text("SYSTEM", style = MaterialTheme.typography.labelSmall, color = scheme.error)
                }
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
        }

        TextButton(onClick = { app.navigate(Page.Tool(ToolPage.PARTITIONS)) }) { Text("Inspect partitions →") }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}

@Composable
private fun DiskRow(disk: PhysicalDisk) {
    val scheme = MaterialTheme.colorScheme
    FtCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(FtIcons.Usb, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(FtSpacing.xs))
            Column(Modifier.weight(1f)) {
                Text("PhysicalDrive${disk.number} · ${disk.friendlyName}", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Text(
                    listOfNotNull(
                        disk.sizeBytes?.let(SizeFormat::format),
                        disk.busType.takeIf { it.isNotBlank() },
                        disk.partitionStyle.takeIf { it.isNotBlank() },
                        disk.operationalStatus.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (disk.isSystem || disk.isBoot) {
                Text("SYSTEM", style = MaterialTheme.typography.labelSmall, color = scheme.error)
            }
        }
    }
}
