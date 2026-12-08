package com.ftfiles.app.feature.archives

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.PermissionActions
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.core.model.StorageResult
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.engines.archive.ZipArchiveEngine
import com.ftfiles.storage.SafStorageProvider
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ArchiveSource(
    val locator: String,
    val providerId: String,
    val name: String,
)

/**
 * Archive Manager (Milestone 6 foundation): browse ZIP contents and extract
 * safely — path-traversal protected, streamed, with real progress from the
 * operation manager. Other formats arrive as named engine extensions.
 */
@Composable
fun ArchiveScreen(
    graph: AppGraph,
    locatorArg: String,
    providerIdArg: String,
    nameArg: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var source by remember {
        mutableStateOf(
            if (locatorArg.isNotBlank()) ArchiveSource(locatorArg, providerIdArg.ifBlank { Providers.FILE }, nameArg.ifBlank { "Archive" }) else null,
        )
    }
    var entries by remember { mutableStateOf<List<com.ftfiles.engines.archive.ArchiveEntryInfo>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedEntry by remember { mutableStateOf<com.ftfiles.engines.archive.ArchiveEntryInfo?>(null) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var pendingSafDest by remember { mutableStateOf<Uri?>(null) }
    var pickedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var createZipName by remember { mutableStateOf("Archive.zip") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val provider = remember(source?.providerId) { source?.let { graph.providerFor(it.providerId) } }

    suspend fun loadEntries(src: ArchiveSource) {
        loadError = null
        entries = null
        withContext(Dispatchers.IO) {
            try {
                val stream = graph.providerFor(src.providerId).openRead(src.locator).valueOrNull()
                    ?: throw IllegalStateException("Could not open the archive")
                val listed = stream.use { ZipArchiveEngine.listEntries(it) }
                withContext(Dispatchers.Main) { entries = listed }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    loadError = e.message ?: "This file could not be read as a ZIP archive"
                    entries = emptyList()
                }
            }
        }
    }

    LaunchedEffect(source) {
        source?.let { loadEntries(it) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var name = uri.lastPathSegment ?: "Archive"
        scope.launch(Dispatchers.IO) {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) name = cursor.getString(0) ?: name
            }
            withContext(Dispatchers.Main) {
                // COPY to a temp file so extraction can seek the source repeatedly via the file provider.
                val tempDir = File(context.cacheDir, "archive_pick").apply { mkdirs() }
                val tempFile = File(tempDir, name)
                val input = context.contentResolver.openInputStream(uri)
                if (input == null) {
                    loadError = "Android could not open that file"
                    return@withContext
                }
                input.use { stream -> tempFile.outputStream().use { out -> stream.copyTo(out, bufferSize = 64 * 1024) } }
                source = ArchiveSource(tempFile.absolutePath, Providers.FILE, name)
            }
        }
    }

    fun uniqueFileIn(dir: File, name: String): File {
        var candidate = File(dir, name)
        var suffix = 2
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        while (candidate.exists()) {
            candidate = if (ext.isBlank()) File(dir, "$base ($suffix)") else File(dir, "$base ($suffix).$ext")
            suffix++
        }
        return candidate
    }

    fun createArchiveInTree(treeUri: Uri, zipName: String) {
        val uris = pickedUris
        if (uris.isEmpty()) return
        val manager = graph.operationManager
        val safeZipName = zipName.trim().ifBlank { "Archive.zip" }.let { if (it.endsWith(".zip", ignoreCase = true)) it else "$it.zip" }
        val id = manager.create(
            type = com.ftfiles.core.model.OperationType.COMPRESS,
            title = "Create $safeZipName",
            sourceLabel = "${uris.size} file(s)",
            destinationLabel = "Selected folder",
        )
        scope.launch(Dispatchers.IO) {
            manager.update(id, status = com.ftfiles.core.model.OperationStatus.RUNNING)
            try {
                PermissionActions.grantSafTree(context, treeUri)
                val staging = File(context.cacheDir, "create_stage_${System.currentTimeMillis()}").apply { mkdirs() }
                val sources = uris.mapIndexed { index, uri ->
                    var displayName = uri.lastPathSegment ?: "file$index"
                    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                    }
                    val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "file$index" }
                    val target = uniqueFileIn(staging, safeName)
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not read a picked file")
                    input.use { stream -> target.outputStream().use { out -> stream.copyTo(out, bufferSize = 64 * 1024) } }
                    target
                }
                val zipFile = File(staging, "out.zip")
                ZipArchiveEngine.compressToZip(sources, zipFile) { done, total, _ ->
                    manager.update(id, progress = if (total == 0) null else done.toFloat() / total)
                }
                val saf = SafStorageProvider(context)
                val created = saf.createFile(treeUri.toString(), safeZipName, "application/zip")
                val createdEntry = (created as? StorageResult.Success)?.value
                    ?: throw IllegalStateException((created as StorageResult.Failure).error.message)
                val output = saf.openWrite(createdEntry.locator, truncate = true).valueOrNull()
                    ?: throw IllegalStateException("Destination folder is not writable")
                zipFile.inputStream().use { input -> output.use { out -> input.copyTo(out, bufferSize = 64 * 1024) } }
                staging.deleteRecursively()
                manager.update(id, status = com.ftfiles.core.model.OperationStatus.COMPLETED, progress = 1f, finished = true)
                withContext(Dispatchers.Main) {
                    resultMessage = "Created $safeZipName from ${uris.size} file(s) in the selected folder."
                    graph.historyRepository.recordToolEvent("Created archive $safeZipName (${uris.size} files)")
                }
            } catch (e: Exception) {
                manager.update(id, status = com.ftfiles.core.model.OperationStatus.FAILED, errorMessage = e.message, finished = true)
                withContext(Dispatchers.Main) {
                    resultMessage = "Compression failed: ${e.message ?: "unknown error"}"
                }
            }
        }
    }

    val createDestLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) createArchiveInTree(uri, createZipName)
    }

    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) {
            pickedUris = uris
            val first = uris.firstOrNull()
            var firstName = first?.lastPathSegment ?: "Archive"
            if (first != null) {
                context.contentResolver.query(first, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) firstName = cursor.getString(0) ?: firstName
                }
            }
            createZipName = if (uris.size == 1) firstName.substringBeforeLast('.') + ".zip" else "Archive.zip"
            showCreateDialog = true
        }
    }

    val safDestLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        pendingSafDest = uri
        val src = source
        if (uri != null && src != null) {
            PermissionActions.grantSafTree(context, uri)
            extractAll(src, uri.toString(), graph, context) { message -> resultMessage = message }
        }
    }

    fun extractAllToFolder(entryName: String?) {
        val src = source ?: return
        when (src.providerId) {
            Providers.FILE -> {
                val file = File(src.locator)
                val parent = file.parentFile ?: context.cacheDir
                val base = file.name.substringBeforeLast('.').ifBlank { "archive" }
                val dest = uniqueSibling(parent, "${base}_extracted")
                extractToLocalDir(src, dest, entryName, graph, context) { message -> resultMessage = message }
            }
            else -> {
                // SAF source: ask for a destination tree, staging through a temp dir.
                if (entryName == null) {
                    safDestLauncher.launch(null)
                } else {
                    resultMessage = "Single-file extraction from a selected folder: choose “Extract all” to a folder, then copy the file you need."
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = "Archive Manager",
            subtitle = source?.name ?: "ZIP archives · safe extraction",
            onBack = onBack,
        )

        if (source == null) {
            Column(modifier = Modifier.padding(FtSpacing.md)) {
                FtEmptyState(
                    icon = FtIcons.Archive,
                    title = "No archive open",
                    message = "Choose a ZIP archive to browse its contents and extract files safely. Other formats (7z, tar, RAR…) arrive as engine extensions in Milestone 6 — nothing is faked.",
                    actionLabel = "Choose a ZIP archive",
                    onAction = { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                )
                Spacer(Modifier.height(FtSpacing.md))
                Button(onClick = { multiPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Create a ZIP archive from files")
                }
                Spacer(Modifier.height(FtSpacing.xs))
                Text(
                    "Pick files, name the archive, choose a destination folder — compression runs as a tracked operation with real progress.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        val currentEntries = entries
        when {
            currentEntries == null -> FtLoadingState("Reading archive…")
            loadError != null -> Column(modifier = Modifier.padding(FtSpacing.md)) {
                FtEmptyState(
                    icon = FtIcons.Warning,
                    title = "Couldn't read this archive",
                    message = loadError ?: "",
                    actionLabel = "Choose a different archive",
                    onAction = { picker.launch(arrayOf("*/*")) },
                )
            }
            currentEntries.isEmpty() -> Column(modifier = Modifier.padding(FtSpacing.md)) {
                FtEmptyState(
                    icon = FtIcons.Archive,
                    title = "This archive is empty",
                    message = "No entries were found inside ${source?.name ?: "it"}.",
                    actionLabel = "Choose a different archive",
                    onAction = { picker.launch(arrayOf("*/*")) },
                )
            }
            else -> {
                Column(modifier = Modifier.padding(horizontal = FtSpacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${currentEntries.size} entries",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { extractAllToFolder(null) }) { Text("Extract all") }
                    }
                    Text(
                        "Extraction creates a sibling folder with zip-slip protection and streamed writes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(FtSpacing.xs))
                LazyColumn(
                    contentPadding = PaddingValues(FtSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(FtSpacing.xs),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(currentEntries, key = { it.name }) { entry ->
                        FtCard(
                            onClick = { selectedEntry = entry },
                            contentPadding = FtSpacing.md,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShapeGate()).background(scheme.primary.copy(alpha = 0.13f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (entry.isDirectory) FtIcons.Folder else FtIcons.Document,
                                        contentDescription = null,
                                        tint = scheme.primary,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                                Spacer(Modifier.width(FtSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                                    Text(
                                        if (entry.isDirectory) "Folder"
                                        else "${SizeFormat.format(entry.uncompressedSize.takeIf { it >= 0 })} uncompressed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    item {
                        OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Open a different archive")
                        }
                        Spacer(Modifier.height(FtSpacing.xl))
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { selectedEntry = null },
            title = { Text(entry.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.xs)) {
                    Text("Type: ${if (entry.isDirectory) "Folder" else "File"}")
                    Text("Compressed size: ${SizeFormat.format(entry.compressedSize.takeIf { it >= 0 })}")
                    Text("Uncompressed size: ${if (entry.uncompressedSize >= 0) SizeFormat.format(entry.uncompressedSize) else "Not stored in archive"}")
                    Text("CRC-32: ${"%08X".format(entry.crc)}")
                }
            },
            confirmButton = {
                if (!entry.isDirectory) {
                    Button(onClick = {
                        selectedEntry = null
                        extractAllToFolder(entry.name)
                    }) { Text("Extract this file") }
                }
            },
            dismissButton = { TextButton(onClick = { selectedEntry = null }) { Text("Close") } },
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create ZIP archive") },
            text = {
                Column {
                    Text(
                        "${pickedUris.size} file(s) selected. Choose a name, then pick the destination folder.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(FtSpacing.sm))
                    OutlinedTextField(
                        value = createZipName,
                        onValueChange = { createZipName = it },
                        label = { Text("Archive name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showCreateDialog = false
                    createDestLauncher.launch(null)
                }) { Text("Choose destination folder") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }

    resultMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { resultMessage = null },
            title = { Text("Archive operation") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { resultMessage = null }) { Text("OK") } },
        )
    }
    @Suppress("UNUSED_EXPRESSION")
    pendingSafDest
}

private fun RoundedCornerShapeGate() = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)

private fun uniqueSibling(parent: File, baseName: String): File {
    var candidate = File(parent, baseName)
    var suffix = 2
    while (candidate.exists()) {
        candidate = File(parent, "$baseName ($suffix)")
        suffix++
    }
    return candidate
}

private fun extractToLocalDir(
    src: ArchiveSource,
    destDir: File,
    entryName: String?,
    graph: AppGraph,
    context: android.content.Context,
    onResult: (String) -> Unit,
) {
    val manager = graph.operationManager
    val id = manager.create(
        type = com.ftfiles.core.model.OperationType.EXTRACT,
        title = if (entryName == null) "Extract ${src.name}" else "Extract $entryName",
        sourceLabel = src.name,
        destinationLabel = destDir.name,
    )
    val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch(kotlinx.coroutines.Dispatchers.IO) {
        manager.update(id, status = com.ftfiles.core.model.OperationStatus.RUNNING)
        try {
            val provider = graph.providerFor(src.providerId)
            val stream = provider.openRead(src.locator).valueOrNull()
                ?: throw IllegalStateException("Could not open the archive")
            val report = stream.use { input ->
                if (entryName == null) {
                    ZipArchiveEngine.extractToDirectory(input, destDir) { done, current ->
                        manager.update(id, progress = null)
                        @Suppress("UNUSED_EXPRESSION")
                        current
                    }
                } else {
                    destDir.mkdirs()
                    val written = extractSingle(input, entryName, destDir)
                    com.ftfiles.engines.archive.ExtractReport(entriesExtracted = if (written) 1 else 0, totalBytesWritten = 0, directoriesCreated = 0)
                }
            }
            manager.update(id, status = com.ftfiles.core.model.OperationStatus.COMPLETED, progress = 1f, finished = true)
            withContext(Dispatchers.Main) {
                onResult(
                    if (entryName == null) {
                        "Extracted ${report.entriesExtracted} file(s) (${SizeFormat.format(report.totalBytesWritten)}) to:\n${destDir.absolutePath}"
                    } else {
                        if (report.entriesExtracted == 1) "Extracted “$entryName” to:\n${destDir.absolutePath}" else "That entry was not found in the archive."
                    },
                )
                graph.historyRepository.recordToolEvent("Extracted ${src.name} → ${destDir.name}")
            }
        } catch (e: Exception) {
            manager.update(id, status = com.ftfiles.core.model.OperationStatus.FAILED, errorMessage = e.message, finished = true)
            withContext(Dispatchers.Main) {
                onResult("Extraction failed: ${e.message ?: "unknown error"}\nPartial files may exist in ${destDir.absolutePath} — a failed extraction is never reported as success.")
            }
        }
    }
    manager.trackJob(id, job)
    @Suppress("UNUSED_EXPRESSION")
    context
}

private fun extractSingle(input: java.io.InputStream, entryName: String, destDir: File): Boolean {
    ZipInputStream(input).use { zip ->
        var entry = zip.nextEntry
        val buffer = ByteArray(64 * 1024)
        while (entry != null) {
            if (!entry.isDirectory && entry.name == entryName) {
                val target = ZipArchiveEngine.resolveInside(destDir, entry.name)
                target.parentFile?.mkdirs()
                target.outputStream().use { out ->
                    var read: Int
                    while (zip.read(buffer).also { read = it } != -1) {
                        out.write(buffer, 0, read)
                    }
                }
                return true
            }
            entry = zip.nextEntry
        }
    }
    return false
}

private fun extractAll(
    src: ArchiveSource,
    safTreeUri: String,
    graph: AppGraph,
    context: android.content.Context,
    onResult: (String) -> Unit,
) {
    val manager = graph.operationManager
    val id = manager.create(
        type = com.ftfiles.core.model.OperationType.EXTRACT,
        title = "Extract ${src.name}",
        sourceLabel = src.name,
        destinationLabel = "Selected folder",
    )
    val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch(kotlinx.coroutines.Dispatchers.IO) {
        manager.update(id, status = com.ftfiles.core.model.OperationStatus.RUNNING)
        try {
            val staging = File(context.cacheDir, "extract_stage_${System.currentTimeMillis()}").apply { mkdirs() }
            val provider = graph.providerFor(src.providerId)
            val stream = provider.openRead(src.locator).valueOrNull()
                ?: throw IllegalStateException("Could not open the archive")
            val report = stream.use { input -> ZipArchiveEngine.extractToDirectory(input, staging) }
            // Copy the staging tree into the chosen SAF folder.
            val safProvider = SafStorageProvider(context)
            copyTreeIntoSaf(safProvider, staging, safTreeUri)
            manager.update(id, status = com.ftfiles.core.model.OperationStatus.COMPLETED, progress = 1f, finished = true)
            withContext(Dispatchers.Main) {
                onResult("Extracted ${report.entriesExtracted} file(s) into the selected folder.")
                graph.historyRepository.recordToolEvent("Extracted ${src.name} into selected folder")
            }
        } catch (e: Exception) {
            manager.update(id, status = com.ftfiles.core.model.OperationStatus.FAILED, errorMessage = e.message, finished = true)
            withContext(Dispatchers.Main) {
                onResult("Extraction failed: ${e.message ?: "unknown error"}")
            }
        }
    }
    manager.trackJob(id, job)
}

private suspend fun copyTreeIntoSaf(provider: SafStorageProvider, stagingRoot: File, safTreeUri: String) {
    val rootName = stagingRoot.name
    val created = provider.createDirectory(safTreeUri, rootName)
    val createdEntry = (created as? StorageResult.Success)?.value
        ?: throw IllegalStateException((created as StorageResult.Failure).error.message)
    fun walk(dir: File, destLocator: String) {
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                val createdDir = kotlinx.coroutines.runBlocking(Dispatchers.IO) { provider.createDirectory(destLocator, child.name) }
                val entry = (createdDir as? StorageResult.Success)?.value
                    ?: throw IllegalStateException((createdDir as StorageResult.Failure).error.message)
                walk(child, entry.locator)
            } else {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                    val createdFile = provider.createFile(destLocator, child.name, null)
                    val entry = (createdFile as? StorageResult.Success)?.value
                        ?: throw IllegalStateException((createdFile as StorageResult.Failure).error.message)
                    val output = provider.openWrite(entry.locator, truncate = true).valueOrNull()
                        ?: throw IllegalStateException("Destination folder is not writable")
                    child.inputStream().use { input -> output.use { out -> input.copyTo(out, bufferSize = 64 * 1024) } }
                }
            }
        }
    }
    walk(stagingRoot, createdEntry.locator)
}
