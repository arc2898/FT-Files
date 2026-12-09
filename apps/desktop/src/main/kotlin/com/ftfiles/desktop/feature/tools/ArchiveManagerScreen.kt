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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.common.chooseDirectory
import com.ftfiles.desktop.ui.common.chooseFiles
import com.ftfiles.desktop.ui.common.chooseSaveFile
import com.ftfiles.engines.archive.ArchiveEntryInfo
import com.ftfiles.engines.archive.ZipArchiveEngine
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ZIP archive manager powered by the shared streaming engine (traversal-safe,
 * size-bounded). 7-Zip multi-format support is the next engine milestone.
 */
@Composable
fun ArchiveManagerScreen(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var archive by remember { mutableStateOf<File?>(null) }
    var entries by remember { mutableStateOf<List<ArchiveEntryInfo>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }

    fun openArchive() {
        val file = chooseFiles("Open ZIP archive", listOf("zip")).firstOrNull() ?: return
        scope.launch {
            busy = true
            error = null
            result = null
            entries = emptyList()
            archive = null
            runCatching { withContext(Dispatchers.IO) { ZipArchiveEngine.listEntries(file) } }
                .onSuccess {
                    entries = it
                    archive = file
                }
                .onFailure { error = it.message ?: "Could not read archive" }
            busy = false
        }
    }

    fun extractAll() {
        val source = archive ?: return
        val destination = chooseDirectory("Extract to folder") ?: return
        scope.launch {
            busy = true
            error = null
            result = null
            progressText = "Starting…"
            runCatching {
                withContext(Dispatchers.IO) {
                    FileInputStream(source).use { input ->
                        ZipArchiveEngine.extractToDirectory(input, destination) { done, name ->
                            progressText = "$done entries · $name"
                        }
                    }
                }
            }.onSuccess { report ->
                result = "Extracted ${report.entriesExtracted} file(s), ${SizeFormat.format(report.totalBytesWritten)} → ${destination.absolutePath}"
            }.onFailure { error = it.message ?: "Extraction failed" }
            busy = false
            progressText = null
        }
    }

    fun createArchive() {
        val source = chooseDirectory("Choose a folder to compress") ?: return
        val output = chooseSaveFile("Save ZIP as", "${source.name}.zip", listOf("zip")) ?: return
        scope.launch {
            busy = true
            error = null
            result = null
            progressText = "Planning…"
            runCatching {
                withContext(Dispatchers.IO) {
                    ZipArchiveEngine.compressToZip(listOf(source), output) { done, total, name ->
                        progressText = "$done / $total · $name"
                    }
                }
            }.onSuccess { report ->
                result = "Created ${output.name} · ${report.entriesExtracted} entries, ${SizeFormat.format(report.totalBytesWritten)}"
            }.onFailure { error = it.message ?: "Compression failed" }
            busy = false
            progressText = null
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.md),
    ) {
        Column {
            Text("Archive Manager", style = MaterialTheme.typography.headlineLarge, color = scheme.onBackground)
            Text(
                "ZIP archives through the shared safe engine. Native 7-Zip (all formats) is the next engine milestone.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = ::openArchive, enabled = !busy) { Text("Open ZIP…") }
            TextButton(onClick = ::createArchive, enabled = !busy) { Text("Compress folder…") }
            if (archive != null) TextButton(onClick = ::extractAll, enabled = !busy) { Text("Extract all…") }
        }

        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(FtSpacing.xs))
                Text(progressText ?: "Working…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.error) }
        result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.primary) }

        archive?.let { file ->
            FtCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(FtIcons.Archive, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(FtSpacing.xs))
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        Text(
                            "${entries.size} entries · ${SizeFormat.format(entries.sumOf { it.uncompressedSize.coerceAtLeast(0) })} uncompressed",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(file.absolutePath, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(280.dp))
                }
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = FtSpacing.xs)) {
                Text("Name", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("Size", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(entries, key = { it.name + it.compressedSize }) { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.xs, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (entry.isDirectory) FtIcons.Folder else FtIcons.Document,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(FtSpacing.xxs))
                        Text(entry.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                            if (entry.isDirectory) "Folder" else SizeFormat.format(entry.uncompressedSize.coerceAtLeast(0)),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (archive == null && !busy) {
            FtEmptyState(
                icon = FtIcons.Archive,
                title = "No archive open",
                message = "Open a ZIP file to inspect it, or compress a folder into a new archive.",
            )
        }
        Spacer(Modifier.height(FtSpacing.sm))
    }
}
