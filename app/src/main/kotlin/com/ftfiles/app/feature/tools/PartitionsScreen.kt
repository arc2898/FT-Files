package com.ftfiles.app.feature.tools

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.feature.home.driveKindLabel
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.engines.partitions.PartitionTableInfo
import com.ftfiles.engines.partitions.PartitionTableKind
import com.ftfiles.engines.partitions.PartitionTableParser
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_PREFIX_BYTES = 8 * 1024 * 1024

/**
 * Read-only partition inspector.
 *
 * Mounted volumes are listed from Android's real volume registry. Disk-image
 * files chosen by the user are parsed with the defensive GPT/MBR parser
 * (bounded prefix read). Nothing here modifies any disk: creating/editing
 * partitions needs raw block access (Milestone 4, hardware-verified).
 */
@Composable
fun PartitionsScreen(
    graph: AppGraph,
    drives: List<DriveInfo>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var table by remember { mutableStateOf<PartitionTableInfo?>(null) }
    var sourceName by remember { mutableStateOf<String?>(null) }
    var sourceSize by remember { mutableStateOf<Long?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        loading = true
        error = null
        scope.launch(Dispatchers.IO) {
            try {
                val (name, size) = queryDisplayNameSize(context, uri)
                val bytes = readPrefix(context, uri, MAX_PREFIX_BYTES)
                val parsed = PartitionTableParser.parse(bytes)
                withContext(Dispatchers.Main) {
                    sourceName = name
                    sourceSize = size
                    table = parsed
                    loading = false
                    graph.historyRepository.recordToolEvent(
                        "Inspected partition table of ${name ?: "selected image"} (${parsed.kind})",
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    error = e.message ?: "Could not read that file"
                    loading = false
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(title = "Partition Inspector", subtitle = "Read-only · nothing here modifies a disk", onBack = onBack)
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                FtSectionHeader(title = "Mounted volumes on this device")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        if (drives.isEmpty()) {
                            Text("No volumes reported by Android.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(FtSpacing.md))
                        } else {
                            drives.forEachIndexed { index, drive ->
                                Column(modifier = Modifier.padding(FtSpacing.md)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("${drive.letterLabel} ${drive.label}", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, modifier = Modifier.weight(1f))
                                        Text(driveKindLabel(drive.kind), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                    Text(
                                        listOfNotNull(
                                            drive.filesystem,
                                            drive.totalBytes?.let { "${SizeFormat.format(it)} total" },
                                            drive.accessState.name,
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                if (index < drives.lastIndex) {
                                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.sm))
                Text(
                    "Android does not expose raw block devices or internal partition tables to ordinary apps, so mounted-volume rows show capacity and the filesystem the kernel reports — never an invented layout.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            item {
                FtSectionHeader(title = "Inspect a disk image")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard {
                    Column {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(FtIcons.Partition, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(FtSpacing.md))
                            Text(
                                "Choose a disk image (.img / .iso / raw) and FT-Files reads its GPT or MBR partition table. Only the first 8 MiB are read — enough for the table itself.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(FtSpacing.md))
                        Button(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (loading) "Reading image…" else "Choose disk image")
                        }
                        if (error != null) {
                            Spacer(Modifier.height(FtSpacing.sm))
                            Text(error ?: "", style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                        }
                    }
                }
            }

            table?.let { parsed ->
                item {
                    FtSectionHeader(title = "Image partition table")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtCard {
                        Column {
                            Text(sourceName ?: "Selected image", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            Text(
                                listOfNotNull(
                                    sourceSize?.let { SizeFormat.format(it) },
                                    "Table: ${kindLabel(parsed.kind)}",
                                    "Sector size: ${parsed.sectorSize} B",
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(FtSpacing.md))
                            PartitionBar(entries = parsed.entries.map { it.sizeBytes }, sectorSize = parsed.sectorSize)
                            Spacer(Modifier.height(FtSpacing.sm))
                            if (parsed.entries.isEmpty()) {
                                Text(
                                    "No partitions were listed. The image may use an unsupported layout, be too small, or not be a partitioned disk image.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            } else {
                                parsed.entries.forEachIndexed { index, entry ->
                                    Column(modifier = Modifier.padding(vertical = FtSpacing.xs)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier.size(26.dp).clip(RoundedCornerShape(8.dp))
                                                    .background(barColor(index).copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text("${entry.index}", style = MaterialTheme.typography.labelMedium, color = barColor(index))
                                            }
                                            Spacer(Modifier.width(FtSpacing.sm))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    entry.label ?: entry.typeName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = scheme.onSurface,
                                                )
                                                Text(
                                                    "${entry.typeName} · ${entry.typeCode}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(SizeFormat.format(entry.sizeBytes), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                                        }
                                        Text(
                                            "Starts at LBA ${entry.firstLba} · ${entry.sectorCount} sectors",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 34.dp, top = 2.dp),
                                        )
                                    }
                                    if (index < parsed.entries.lastIndex) {
                                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                                    }
                                }
                            }
                            if (parsed.warnings.isNotEmpty()) {
                                Spacer(Modifier.height(FtSpacing.sm))
                                parsed.warnings.forEach { warning ->
                                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 1.dp)) {
                                        Icon(FtIcons.Warning, contentDescription = null, tint = Color(0xFFB4690E), modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(FtSpacing.xs))
                                        Text(warning, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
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
                        Icon(FtIcons.Lock, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(FtSpacing.md))
                        Text(
                            "Creating, resizing, formatting or writing partitions needs verified raw block access to a physical target — that is gated behind the USB workstation milestone and real hardware tests. This inspector is strictly read-only.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
    }
}

@Composable
private fun PartitionBar(entries: List<Long>, sectorSize: Int) {
    val scheme = MaterialTheme.colorScheme
    if (entries.isEmpty() || entries.sum() <= 0) {
        Box(
            modifier = Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(FtRadii.small))
                .background(scheme.surfaceVariant)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(FtRadii.small)),
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(FtRadii.small)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val total = entries.sum().toFloat()
        entries.forEachIndexed { index, size ->
            val weight = (size.toFloat() / total).coerceAtLeast(0.02f)
            Box(
                modifier = Modifier.weight(weight).height(26.dp).background(barColor(index)),
            )
        }
        @Suppress("UNUSED_EXPRESSION")
        sectorSize
    }
}

private fun barColor(index: Int): Color = listOf(
    Color(0xFF2F6FED), Color(0xFF2E7D52), Color(0xFFE8833A), Color(0xFF7C5CD6), Color(0xFFE5484D), Color(0xFF3E7CD6),
)[index % 6]

private fun kindLabel(kind: PartitionTableKind): String = when (kind) {
    PartitionTableKind.GPT -> "GPT"
    PartitionTableKind.MBR -> "MBR"
    PartitionTableKind.GPT_PROTECTIVE_MBR -> "Protective MBR (GPT expected)"
    PartitionTableKind.UNKNOWN -> "Unknown — no GPT/MBR found"
}

private fun queryDisplayNameSize(context: android.content.Context, uri: android.net.Uri): Pair<String?, Long?> {
    var name: String? = null
    var size: Long? = null
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            name = cursor.getString(0)
            if (!cursor.isNull(1)) size = cursor.getLong(1)
        }
    }
    return name to size
}

private fun readPrefix(context: android.content.Context, uri: android.net.Uri, maxBytes: Int): ByteArray {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IllegalStateException("Android could not open that file")
    input.use { stream ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var remaining = maxBytes
        while (remaining > 0) {
            val toRead = minOf(buffer.size, remaining)
            val read = stream.read(buffer, 0, toRead)
            if (read == -1) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }
}
