package com.ftfiles.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.StorageProvider
import kotlinx.coroutines.launch

/**
 * Real metadata sheet. Every value comes from the provider that listed the
 * entry; anything the provider cannot know is shown as "Unknown".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileDetailsSheet(
    entry: FileEntry,
    provider: StorageProvider,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var hash by remember(entry.locator) { mutableStateOf<String?>(null) }
    var computingHash by remember(entry.locator) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FtSpacing.lg, vertical = FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileBadge(entry = entry, size = 56.dp)
                Spacer(Modifier.width(FtSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(
                        text = if (entry.isDirectory) "Folder" else FileTypes.categoryFor(entry.name, entry.mimeType).title,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

            DetailRow("Type", if (entry.isDirectory) "Folder" else (entry.extension.uppercase().ifBlank { "File" } + " · " + FileTypes.categoryFor(entry.name, entry.mimeType).title))
            DetailRow("Size", if (entry.isDirectory) "—" else SizeFormat.format(entry.sizeBytes))
            DetailRow("Modified", formatDateTime(entry.lastModifiedMillis))
            DetailRow("Location", locationText(entry))
            val guessedMime = FileTypes.mimeForExtension(entry.extension)
            DetailRow(
                "MIME type",
                entry.mimeType ?: guessedMime?.plus(" (from extension)") ?: "Unknown",
            )
            DetailRow(
                "Provider",
                when (entry.providerId) {
                    Providers.FILE -> "Direct files"
                    Providers.SAF_TREE -> "Selected folder (SAF)"
                    Providers.MEDIA_STORE -> "Media library"
                    else -> entry.providerId
                },
            )

            if (!entry.isDirectory) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("SHA-256", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (hash == null) {
                        TextButton(
                            onClick = {
                                computingHash = true
                                scope.launch {
                                    hash = sha256Hex(provider, entry.locator) ?: "Could not compute hash"
                                    computingHash = false
                                }
                            },
                            enabled = !computingHash,
                        ) {
                            Text(if (computingHash) "Computing…" else "Compute checksum")
                        }
                    }
                }
                if (hash != null) {
                    SelectionContainer {
                        Text(
                            text = hash ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface,
                        )
                    }
                }
            }

            Spacer(Modifier.height(FtSpacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                Button(onClick = onOpen, modifier = Modifier.weight(1f)) {
                    Icon(FtIcons.OpenExternal, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(FtSpacing.xs))
                    Text("Open")
                }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(FtIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(FtSpacing.xs))
                    Text("Share")
                }
            }
            if (!entry.isDirectory || entry.providerId == Providers.FILE || entry.providerId == Providers.SAF_TREE) {
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    OutlinedButton(onClick = onRename, modifier = Modifier.weight(1f)) {
                        Icon(FtIcons.Pencil, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(FtSpacing.xs))
                        Text("Rename")
                    }
                    OutlinedButton(onClick = onToggleFavorite, modifier = Modifier.weight(1f)) {
                        Icon(
                            FtIcons.Star,
                            contentDescription = null,
                            tint = if (isFavorite) androidx.compose.ui.graphics.Color(0xFFE8B93A) else scheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(FtSpacing.xs))
                        Text(if (isFavorite) "Unfavorite" else "Favorite")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f)) {
                        Icon(FtIcons.Trash, contentDescription = null, tint = scheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(FtSpacing.xs))
                        Text("Delete", color = scheme.error)
                    }
                }
            }
            Spacer(Modifier.height(FtSpacing.lg))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.weight(0.65f),
        )
    }
}

private fun locationText(entry: FileEntry): String {
    val parent = entry.parentLocator
    return when {
        parent != null && !parent.startsWith("content://") -> parent
        parent != null -> "Selected folder"
        entry.providerId == Providers.MEDIA_STORE -> "Media library"
        entry.providerId == Providers.SAF_TREE -> "Selected folder"
        !entry.locator.startsWith("content://") -> entry.locator
        else -> "This device"
    }
}
