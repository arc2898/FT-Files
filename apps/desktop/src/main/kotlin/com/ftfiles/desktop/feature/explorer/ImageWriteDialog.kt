package com.ftfiles.desktop.feature.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.storage.PhysicalDisk
import com.ftfiles.desktop.storage.RawDisk
import java.io.File
import kotlinx.coroutines.launch

/**
 * "Write to USB…" sheet, opened from the file context menu for ISO/IMG/RAW files.
 *
 * Safety rules: the system/boot disk is never offered, the exact target identity
 * is always shown, and writing starts only after the user types the disk number.
 * Access is probed for real; without elevation the sheet explains instead of failing.
 */
@Composable
fun ImageWriteDialog(
    entry: com.ftfiles.core.model.FileEntry,
    rawAccess: RawDisk.RawAccess?,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val image = remember(entry.locator) { File(entry.locator) }

    var disks by remember { mutableStateOf<List<PhysicalDisk>?>(null) }
    var diskError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<PhysicalDisk?>(null) }
    var confirmText by remember { mutableStateOf("") }
    var writing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var writtenLabel by remember { mutableStateOf("") }
    var success by remember { mutableStateOf<String?>(null) }
    var writeError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val all = RawDisk.listDisks()
        if (all.isEmpty()) {
            diskError = "Windows did not report any physical disks (PowerShell Get-Disk unavailable or timed out)."
        } else {
            disks = all.filter { it.isWriteEligible }
            if (disks?.isEmpty() == true) {
                diskError = if (all.none { !it.isSystem && !it.isBoot }) {
                    "Only the system/boot disk was reported. It is never offered as a write target."
                } else {
                    "Windows did not report both a stable identifier and capacity for a safe non-system disk. Writing is disabled."
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(enabled = !writing, onClick = onDismiss),
        )
        FtCard(
            modifier = Modifier
                .width(560.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(FtRadii.small))
                            .background(scheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(FtIcons.Usb, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(FtSpacing.xs))
                    Column(Modifier.weight(1f)) {
                        Text("Write image to USB", style = MaterialTheme.typography.titleMedium)
                        Text(entry.name, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = onDismiss, enabled = !writing) { Text("Close") }
                }
                Spacer(Modifier.height(FtSpacing.sm))

                Text(
                    "${SizeFormat.format(entry.sizeBytes)} · ${image.absolutePath}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(FtSpacing.md))

                when {
                    rawAccess == RawDisk.RawAccess.DENIED -> GateNote(
                        "Administrator rights required",
                        "Windows denied raw disk access to this process. Close FT-Files and run it as administrator, then try again.",
                    )
                    rawAccess == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(FtSpacing.xs))
                        Text("Checking raw disk access…", style = MaterialTheme.typography.bodySmall)
                    }
                    rawAccess == RawDisk.RawAccess.UNKNOWN -> GateNote(
                        "Raw disk access unknown",
                        "This machine did not clearly grant or deny raw disk access. Run FT-Files as administrator to be sure.",
                    )
                    success != null -> GateNote("Image written", success ?: "", error = false)
                    else -> {
                        if (writing) {
                            Text("Writing… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(FtSpacing.xxs))
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Text(writtenLabel, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        } else {
                            Text("Target disk", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(FtSpacing.xxs))
                            when {
                                diskError != null -> Text(diskError ?: "", style = MaterialTheme.typography.bodySmall, color = scheme.error)
                                disks == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(FtSpacing.xs))
                                    Text("Reading physical disks…", style = MaterialTheme.typography.bodySmall)
                                }
                                else -> disks?.forEach { disk ->
                                    val isSelected = selected?.number == disk.number
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                            .clip(RoundedCornerShape(FtRadii.small))
                                            .background(if (isSelected) scheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable { selected = disk; confirmText = "" }
                                            .padding(horizontal = FtSpacing.xs, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            if (isSelected) FtIcons.Check else FtIcons.Drive,
                                            contentDescription = null,
                                            tint = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(FtSpacing.xs))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "PhysicalDrive${disk.number} · ${disk.friendlyName}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                listOfNotNull(
                                                    disk.sizeBytes?.let(SizeFormat::format),
                                                    disk.busType.takeIf { it.isNotBlank() },
                                                    disk.partitionStyle.takeIf { it.isNotBlank() },
                                                    disk.stableIdentity?.let { "ID ${it.take(32)}" },
                                                ).joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            if (writeError != null) {
                                Spacer(Modifier.height(FtSpacing.xs))
                                Text(writeError ?: "", style = MaterialTheme.typography.bodySmall, color = scheme.error)
                            }

                            selected?.let { disk ->
                                Spacer(Modifier.height(FtSpacing.sm))
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(FtRadii.small))
                                        .background(scheme.error.copy(alpha = 0.10f))
                                        .padding(FtSpacing.sm),
                                ) {
                                    Text(
                                        "ALL DATA on PhysicalDrive${disk.number} will be destroyed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.error,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "This is irreversible. Close every program using this disk. Windows may refuse while its volumes are mounted.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(FtSpacing.sm))
                                OutlinedTextField(
                                    value = confirmText,
                                    onValueChange = { confirmText = it },
                                    singleLine = true,
                                    label = { Text("Type ${disk.number} to confirm") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(FtSpacing.sm))
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    TextButton(onClick = onDismiss) { Text("Cancel") }
                                    TextButton(
                                        enabled = confirmText.trim() == disk.number.toString(),
                                        onClick = {
                                            writing = true
                                            writeError = null
                                            progress = 0f
                                            scope.launch {
                                                val result = RawDisk.writeImage(disk, confirmText.trim(), image) { written, total ->
                                                    val ratio = if (total > 0) written.toFloat() / total else 0f
                                                    if (ratio - progress > 0.002f || ratio >= 1f) {
                                                        progress = ratio
                                                        writtenLabel = "${SizeFormat.format(written)} of ${SizeFormat.format(total)}"
                                                    }
                                                }
                                                writing = false
                                                result.onSuccess { success = "Image written to PhysicalDrive${disk.number}." }
                                                    .onFailure { writeError = it.message ?: "Write failed" }
                                            }
                                        },
                                    ) {
                                        Text("Write", color = if (confirmText.trim() == disk.number.toString()) scheme.error else scheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(FtSpacing.sm))
            }
        }
    }
}

@Composable
private fun GateNote(title: String, message: String, error: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = if (error) scheme.error else scheme.primary)
        Spacer(Modifier.height(FtSpacing.xxs))
        Text(message, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}
