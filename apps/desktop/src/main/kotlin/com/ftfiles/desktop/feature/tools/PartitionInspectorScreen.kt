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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.storage.PhysicalDisk
import com.ftfiles.desktop.storage.RawDisk
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.common.chooseFiles
import com.ftfiles.engines.partitions.PartitionTableInfo
import com.ftfiles.engines.partitions.PartitionTableParser
import kotlinx.coroutines.launch

/**
 * Reads the first megabyte of a real disk (or image file) and shows the
 * GPT/MBR table parsed by the shared defensive engine. Requires elevation for
 * physical disks; image files work for everyone.
 */
@Composable
fun PartitionInspectorScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var disks by remember { mutableStateOf<List<PhysicalDisk>?>(null) }
    var sourceLabel by remember { mutableStateOf<String?>(null) }
    var table by remember { mutableStateOf<PartitionTableInfo?>(null) }
    var filesystem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        disks = RawDisk.listDisks()
    }

    fun inspect(bytes: ByteArray, label: String) {
        sourceLabel = label
        table = PartitionTableParser.parse(bytes)
        filesystem = PartitionTableParser.detectFilesystemSignature(bytes)
    }

    fun inspectDisk(disk: PhysicalDisk) {
        scope.launch {
            busy = true
            error = null
            table = null
            RawDisk.readPrefix(disk.number)
                .onSuccess { inspect(it, "PhysicalDrive${disk.number} · ${disk.friendlyName}") }
                .onFailure { error = it.message ?: "Could not read the disk" }
            busy = false
        }
    }

    fun inspectImage() {
        val file = chooseFiles("Open disk image", listOf("img", "iso", "dd", "raw", "bin", "vhd")).firstOrNull() ?: return
        scope.launch {
            busy = true
            error = null
            table = null
            RawDisk.readPrefixFromImage(file)
                .onSuccess { inspect(it, file.absolutePath) }
                .onFailure { error = it.message ?: "Could not read the image" }
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.md),
    ) {
        Text("Partition Inspector", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
        Text(
            "Read-only GPT/MBR parsing of real disks and disk images. Nothing is ever written here.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )

        FtSectionHeader(title = "Source")
        FtCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                when {
                    app.rawAccess == RawDisk.RawAccess.DENIED -> Text(
                        "Windows denied raw disk access. Run FT-Files as administrator to inspect physical disks; image files below still work.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error,
                    )
                    disks == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(FtSpacing.xs))
                        Text("Querying physical disks…", style = MaterialTheme.typography.bodySmall)
                    }
                    disks?.isEmpty() == true -> Text(
                        "Windows did not report physical disks (Get-Disk unavailable).",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    else -> disks?.forEach { disk ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(FtIcons.Drive, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(FtSpacing.xs))
                            Column(Modifier.weight(1f)) {
                                Text("PhysicalDrive${disk.number} · ${disk.friendlyName}", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    listOfNotNull(
                                        disk.sizeBytes?.let(SizeFormat::format),
                                        disk.busType.takeIf { it.isNotBlank() },
                                        disk.partitionStyle.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            if (disk.isSystem || disk.isBoot) {
                                Text("SYSTEM", style = MaterialTheme.typography.labelSmall, color = scheme.error)
                                Spacer(Modifier.width(FtSpacing.xs))
                            }
                            TextButton(onClick = { inspectDisk(disk) }, enabled = !busy) { Text("Inspect") }
                        }
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
                Spacer(Modifier.height(FtSpacing.xs))
                TextButton(onClick = { inspectImage() }, enabled = !busy) { Text("Open disk image…") }
            }
        }

        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(FtSpacing.xs))
                Text("Reading…", style = MaterialTheme.typography.bodySmall)
            }
        }

        error?.let {
            FtCard(modifier = Modifier.fillMaxWidth()) {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.error)
            }
        }

        table?.let { info ->
            FtSectionHeader(title = "Result")
            FtCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xxs)) {
                    InfoLine("Source", sourceLabel ?: "Unknown")
                    InfoLine("Table", info.kind.name.replace('_', ' '))
                    InfoLine("Sector size", "${info.sectorSize} bytes")
                    InfoLine("Filesystem signature", filesystem ?: "Not recognised")
                    InfoLine("Partitions", info.entries.size.toString())
                    if (info.warnings.isNotEmpty()) {
                        Spacer(Modifier.height(FtSpacing.xs))
                        info.warnings.forEach { warning ->
                            Text("⚠ $warning", style = MaterialTheme.typography.bodySmall, color = scheme.error)
                        }
                    }
                }
            }
            if (info.entries.isNotEmpty()) {
                FtCard(modifier = Modifier.fillMaxWidth(), contentPadding = FtSpacing.xs) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(horizontal = FtSpacing.xs, vertical = 4.dp)) {
                            HeaderText("#", Modifier.width(30.dp))
                            HeaderText("Type", Modifier.weight(1f))
                            HeaderText("Start", Modifier.width(90.dp))
                            HeaderText("Size", Modifier.width(90.dp))
                        }
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                        info.entries.forEach { entry ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = FtSpacing.xs, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${entry.index}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(30.dp), color = scheme.onSurfaceVariant)
                                Column(Modifier.weight(1f)) {
                                    Text(entry.label?.takeIf { it.isNotBlank() } ?: entry.typeName, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(
                                        "${entry.typeName} · ${entry.typeCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                Text(SizeFormat.format(entry.startByte), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(90.dp), color = scheme.onSurfaceVariant)
                                Text(SizeFormat.format(entry.sizeBytes), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(90.dp), color = scheme.onSurfaceVariant)
                            }
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.3f))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(FtSpacing.xl))
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(170.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
    }
}
