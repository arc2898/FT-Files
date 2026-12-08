package com.ftfiles.app.ui.common

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.engines.archive.ZipArchiveEngine
import com.ftfiles.storage.StorageProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TEXT_EXTENSIONS = setOf("txt", "md", "json", "csv", "log", "xml", "kt", "java", "html", "ini", "yaml", "yml")

/**
 * Quick preview system: renders a real preview of the selected file —
 * image, video still, PDF first page, audio artwork, text excerpt, or
 * archive entry count — before committing to open it. Everything derives
 * from the actual file through its provider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewSheet(
    entry: FileEntry,
    provider: StorageProvider,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val category = FileTypes.categoryFor(entry.name, entry.mimeType)
    val isText = !entry.isDirectory && (entry.extension in TEXT_EXTENSIONS || entry.mimeType?.startsWith("text/") == true)
    val isArchive = !entry.isDirectory && FileTypes.isArchive(entry.name)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FtSpacing.lg, vertical = FtSpacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileBadge(entry = entry, size = 52.dp)
                Spacer(Modifier.width(FtSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(
                        if (entry.isDirectory) "Folder" else category.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(FtSpacing.md))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 300.dp)
                    .clip(RoundedCornerShape(FtRadii.container))
                    .background(scheme.surfaceVariant.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    entry.isDirectory -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(FtIcons.Folder, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(54.dp))
                            Spacer(Modifier.height(FtSpacing.xs))
                            Text("Folder", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                    isText -> {
                        val textState = produceState<String?>(initialValue = null, entry.locator) {
                            value = withContext(Dispatchers.IO) {
                                runCatching {
                                    val input = provider.openRead(entry.locator).valueOrNull() ?: return@runCatching null
                                    input.use { stream ->
                                        val buffer = ByteArray(4096)
                                        val read = stream.read(buffer)
                                        if (read <= 0) "" else String(buffer, 0, read, Charsets.UTF_8)
                                    }
                                }.getOrNull()
                            }
                        }
                        val text = textState.value
                        if (text == null) {
                            Text("Reading preview…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        } else {
                            Text(
                                text = text.ifBlank { "(empty file)" },
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface,
                                modifier = Modifier.fillMaxSize().padding(FtSpacing.md),
                            )
                        }
                    }
                    isArchive -> {
                        val countState = produceState<Int?>(initialValue = null, entry.locator) {
                            value = withContext(Dispatchers.IO) {
                                runCatching {
                                    val input = provider.openRead(entry.locator).valueOrNull() ?: return@runCatching null
                                    input.use { stream -> ZipArchiveEngine.listEntries(stream).size }
                                }.getOrNull()
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(FtIcons.Archive, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(54.dp))
                            Spacer(Modifier.height(FtSpacing.xs))
                            Text(
                                countState.value?.let { "$it entries in this ZIP archive" } ?: "Counting archive entries…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {
                        val bitmap by rememberPreviewBitmap(context, entry)
                        val bmp = bitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = entry.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(entryIcon(entry), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(54.dp))
                                Spacer(Modifier.height(FtSpacing.xs))
                                Text(
                                    if (category == FileCategory.AUDIO) "No embedded artwork in this file" else "No preview available for this file type",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(FtSpacing.md))
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(FtSpacing.sm))
            PreviewDetailRow("Size", if (entry.isDirectory) "—" else SizeFormat.format(entry.sizeBytes))
            PreviewDetailRow("Modified", formatDateTime(entry.lastModifiedMillis))
            PreviewDetailRow("Type", if (entry.isDirectory) "Folder" else category.title)
            if (category == FileCategory.AUDIO && !entry.isDirectory) {
                val durationState = produceState<String?>(initialValue = null, entry.locator) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            val retriever = MediaMetadataRetriever()
                            try {
                                if (entry.locator.startsWith("content://")) {
                                    retriever.setDataSource(context, Uri.parse(entry.locator))
                                } else {
                                    val file = File(entry.locator)
                                    if (!file.exists()) return@runCatching null
                                    retriever.setDataSource(file.absolutePath)
                                }
                                val millis = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                                millis?.let { ms ->
                                    val totalSeconds = ms / 1000
                                    "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
                                }
                            } finally {
                                runCatching { retriever.release() }
                            }
                        }.getOrNull()
                    }
                }
                durationState.value?.let { duration ->
                    PreviewDetailRow("Duration", duration)
                }
            }

            Spacer(Modifier.height(FtSpacing.md))
            Row {
                if (!entry.isDirectory) {
                    Button(onClick = onOpen, modifier = Modifier.weight(1f)) {
                        Icon(FtIcons.OpenExternal, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(FtSpacing.xs))
                        Text("Open")
                    }
                    Spacer(Modifier.width(FtSpacing.sm))
                }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(FtIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(FtSpacing.xs))
                    Text("Share")
                }
            }
            Spacer(Modifier.height(FtSpacing.xl))
        }
    }
}

@Composable
private fun PreviewDetailRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, modifier = Modifier.weight(0.35f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.weight(0.65f))
    }
}
