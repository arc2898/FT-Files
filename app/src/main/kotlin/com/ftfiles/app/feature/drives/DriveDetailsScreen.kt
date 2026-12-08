package com.ftfiles.app.feature.drives

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.feature.home.driveKindLabel
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLetterBadge
import com.ftfiles.designsystem.components.FtNavRow
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import kotlinx.coroutines.launch

/** Full drive overview with live capacity/access data from the drive registry. */
@Composable
fun DriveDetailsScreen(
    graph: AppGraph,
    drives: List<DriveInfo>,
    driveId: String,
    onBack: () -> Unit,
    onBrowse: (providerId: String, locator: String, title: String) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenPartitions: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var letterPickerOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    val drive = drives.firstOrNull { it.id == driveId }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(title = "Drive details", onBack = onBack)
        if (drive == null) {
            Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                FtEmptyState(
                    icon = FtIcons.Drive,
                    title = "This drive is no longer connected",
                    message = "Android no longer reports this volume. FT-Files removes disconnected drives from the list.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
        ) {
            FtCard(cornerRadius = FtRadii.hero, contentPadding = FtSpacing.xl) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(FtRadii.large)).background(scheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(FtIcons.Drive, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.width(FtSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(drive.label, style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${driveKindLabel(drive.kind)} · ${if (drive.isRemovable) "Removable" else "Built-in"}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                        FtLetterBadge(letter = drive.letterLabel)
                    }
                    Spacer(Modifier.height(FtSpacing.md))
                    val total = drive.totalBytes
                    val used = drive.usedBytes
                    val fraction = if (total != null && total > 0 && used != null) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    Box(
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(percent = 50)).background(scheme.surfaceVariant),
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier.fillMaxWidth(fraction).height(10.dp).clip(RoundedCornerShape(percent = 50))
                                    .background(Brush.horizontalGradient(listOf(scheme.primary, scheme.primary.copy(alpha = 0.7f)))),
                            )
                        }
                    }
                    Spacer(Modifier.height(FtSpacing.sm))
                    if (total != null && used != null) {
                        Text("${SizeFormat.format(used)} used of ${SizeFormat.format(total)}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                        Text("${SizeFormat.format(drive.freeBytes)} available", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    } else {
                        Text("Capacity is not reported by Android for this volume.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }

            Column {
                FtSectionHeader(title = "Information")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.xs) {
                    Column {
                        DetailRow("Drive letter", drive.letterLabel, actionLabel = "Change", onAction = { letterPickerOpen = true })
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        DetailRow("Drive name", drive.label, actionLabel = "Rename", onAction = { renameOpen = true; renameText = drive.label })
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        DetailRow("Type", driveKindLabel(drive.kind))
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        DetailRow("Filesystem", drive.filesystem ?: "Not reported by Android")
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        DetailRow("Access", accessText(drive.accessState))
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        DetailRow("Provider", providerText(drive.providerId))
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        Column(modifier = Modifier.padding(FtSpacing.md)) {
                            Text("Location", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            SelectionContainer {
                                Text(
                                    text = if (drive.providerId == Providers.SAF_TREE) "Selected folder (SAF grant)" else drive.rootLocator,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            if (drive.accessState == StorageAccessState.PERMISSION_REQUIRED) {
                FtCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(FtIcons.Lock, contentDescription = null, tint = scheme.error, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(FtSpacing.md))
                        Column {
                            Text("Permission needed to browse", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                            Text(
                                "Android is reporting this volume's capacity, but FT-Files cannot read its files until you grant all-files access or choose this folder with SAF.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(FtSpacing.sm))
                    Button(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth()) { Text("Review storage access") }
                }
            } else if (drive.accessState != StorageAccessState.UNAVAILABLE) {
                Button(
                    onClick = { onBrowse(drive.providerId, drive.rootLocator, drive.label) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(FtIcons.Folder, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(FtSpacing.sm))
                    Text("Browse files")
                }
            }

            Column {
                FtSectionHeader(title = "Tools for this drive")
                Spacer(Modifier.height(FtSpacing.sm))
                FtCard(contentPadding = FtSpacing.xxs) {
                    Column {
                        FtNavRow(
                            icon = FtIcons.Partition,
                            title = "Partition inspector",
                            detail = "Mounted-volume info + GPT/MBR image inspection",
                            onClick = onOpenPartitions,
                        )
                        if (drive.isRemovable) {
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                            Column(modifier = Modifier.padding(FtSpacing.md)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(FtIcons.Info, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(FtSpacing.sm))
                                    Text(
                                        "Safe removal: on stock Android, eject mounted volumes from the system notification (“Eject” / “Disconnect”) before unplugging. FT-Files cannot eject a kernel-mounted volume through public APIs; raw USB removal arrives with the USB workstation milestone.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(FtSpacing.xl))
        }
    }

    if (renameOpen && drive != null) {
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            title = { Text("Rename drive") },
            text = {
                Column {
                    Text(
                        "This changes only the FT-Files display name for ${drive.letterLabel}. The real volume name from Android is kept underneath; clear the field to restore it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(FtSpacing.sm))
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text("Drive name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            graph.settingsRepository.update { it.withDriveLabel(drive.id, renameText) }
                        }
                        renameOpen = false
                    },
                ) { Text("Save name") }
            },
            dismissButton = {
                TextButton(onClick = { renameOpen = false }) { Text("Cancel") }
            },
        )
    }

    if (letterPickerOpen && drive != null) {
        val usedLetters = drives.filter { it.id != drive.id }.map { it.letter }.toSet()
        AlertDialog(
            onDismissRequest = { letterPickerOpen = false },
            title = { Text("Virtual drive letter") },
            text = {
                Text("FT-Files letters are a display convention (Android has no drive letters). Letters already in use are skipped.")
            },
            confirmButton = {
                Column {
                    ('A'..'H').toList().chunked(4).forEach { rowLetters ->
                        Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                            rowLetters.forEach { letter ->
                                val taken = letter in usedLetters
                                val current = letter == drive.letter
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            graph.settingsRepository.update { it.withLetterOverride(drive.id, letter) }
                                        }
                                        letterPickerOpen = false
                                    },
                                    enabled = !taken && !current,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("$letter:", color = if (taken) scheme.onSurfaceVariant else scheme.onSurface)
                                }
                            }
                        }
                        Spacer(Modifier.height(FtSpacing.xs))
                    }
                    TextButton(onClick = { letterPickerOpen = false }, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
                }
            },
            dismissButton = {},
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.weight(0.58f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private fun accessText(state: StorageAccessState): String = when (state) {
    StorageAccessState.READ_WRITE -> "Read/write"
    StorageAccessState.READ_ONLY -> "Read-only"
    StorageAccessState.PERMISSION_REQUIRED -> "Permission required"
    StorageAccessState.UNAVAILABLE -> "Unavailable (not mounted)"
}

private fun providerText(providerId: String): String = when (providerId) {
    Providers.FILE -> "Direct files"
    Providers.SAF_TREE -> "Selected folder (SAF)"
    Providers.MEDIA_STORE -> "Media library"
    Providers.APP_PRIVATE -> "App-private storage"
    else -> providerId
}
