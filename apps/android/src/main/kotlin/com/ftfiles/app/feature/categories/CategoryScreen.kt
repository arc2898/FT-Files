package com.ftfiles.app.feature.categories

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.EntryOpener
import com.ftfiles.app.ui.common.FileListRow
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.LibrarySelectionBar
import com.ftfiles.app.ui.common.categoryIcon
import com.ftfiles.app.ui.common.compressSelectedEntries
import com.ftfiles.app.ui.common.entryKey
import com.ftfiles.app.ui.common.entrySubtitle
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.app.ui.common.shareSelectedEntries
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.AccessChecker
import com.ftfiles.storage.MediaStoreCatalog
import com.ftfiles.storage.validateEntryName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** MediaStore-backed category listing (real provider rows only), list/grid, multi-select. */
@Composable
fun CategoryScreen(
    graph: AppGraph,
    category: FileCategory,
    onBack: () -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
    onOpenAudio: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember(category) { mutableStateOf<List<FileEntry>?>(null) }
    var gridView by remember(category) { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectionMode by remember(category) { mutableStateOf(false) }
    var selectedKeys by remember(category) { mutableStateOf(setOf<String>()) }
    var deleteConfirmOpen by remember(category) { mutableStateOf(false) }
    var infoEntry by remember(category) { mutableStateOf<FileEntry?>(null) }
    var renameTarget by remember(category) { mutableStateOf<FileEntry?>(null) }
    var renameText by remember(category) { mutableStateOf("") }

    val hasAccess = remember(category) {
        val snap = AccessChecker.snapshot(context, null)
        snap.hasAllFilesAccess || snap.hasMediaAccess || snap.hasLegacyReadAccess
    }

    LaunchedEffect(category) {
        entries = withContext(Dispatchers.IO) {
            MediaStoreCatalog.list(context, category, limit = 1000)
        }
    }

    val list = entries.orEmpty()
    val selectedEntries = list.filter { entryKey(it) in selectedKeys }

    fun toggleSelected(entry: FileEntry) {
        val key = entryKey(entry)
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
        selectionMode = true
    }

    fun clearSelection() {
        selectionMode = false
        selectedKeys = emptySet()
    }

    suspend fun reloadEntries() {
        entries = withContext(Dispatchers.IO) {
            MediaStoreCatalog.list(context, category, limit = 1000)
        }
    }

    fun deleteEntries(toDelete: List<FileEntry>) {
        if (toDelete.isEmpty()) return
        scope.launch {
            val failed = mutableListOf<String>()
            toDelete.forEach { entry ->
                val result = try {
                    withContext(Dispatchers.IO) { graph.providerFor(entry.providerId).delete(entry.locator) }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (result == null || !result.isSuccess()) {
                    val reason = result?.errorOrNull()?.message ?: "provider rejected deletion"
                    failed += "${entry.name}: $reason"
                } else {
                    graph.historyRepository.removeFavorite(entry.locator, entry.providerId)
                }
            }
            reloadEntries()
            if (failed.isNotEmpty()) errorMessage = "Could not delete: ${failed.joinToString(", ")}"
        }
    }

    fun requestDelete(snapshot: List<FileEntry>) {
        if (snapshot.isEmpty()) return
        val confirm = graph.settingsRepository.settingsState.value?.confirmDelete ?: true
        if (confirm) {
            selectedKeys = snapshot.map { entryKey(it) }.toSet()
            selectionMode = true
            deleteConfirmOpen = true
        } else {
            clearSelection()
            deleteEntries(snapshot)
        }
    }

    fun openEntry(entry: FileEntry) {
        if (selectionMode) {
            toggleSelected(entry)
            return
        }
        EntryOpener.open(
            context = context,
            entry = entry,
            rootLocator = null,
            onError = { errorMessage = it },
            onRecord = { scope.launch { graph.historyRepository.recordOpen(it) } },
            onOpenImage = { onOpenImage(it.locator, it.providerId, it.name) },
            onOpenPdf = { onOpenPdf(it.locator, it.providerId, it.name) },
            onOpenVideo = { onOpenVideo(it.locator, it.providerId, it.name) },
            onOpenOffice = { onOpenOffice(it.locator, it.providerId, it.name) },
            onOpenAudio = { onOpenAudio(it.locator, it.providerId, it.name) },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            FtSubHeader(
                title = category.title,
                subtitle = if (entries == null) "Loading from media library…" else "${list.size} item(s) from the media library",
                onBack = onBack,
                actions = {
                    FtCircleIconButton(
                        icon = if (gridView) FtIcons.List else FtIcons.Grid,
                        contentDescription = if (gridView) "List view" else "Grid view",
                        onClick = { gridView = !gridView },
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    FtCircleIconButton(
                        icon = FtIcons.Check,
                        contentDescription = "Select multiple",
                        onClick = { if (selectionMode) clearSelection() else selectionMode = true },
                        tint = if (selectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                },
            )
            when {
                entries == null -> FtLoadingState("Reading the media library…")
                list.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize().padding(FtSpacing.md),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasAccess) {
                        FtEmptyState(
                            icon = categoryIcon(category),
                            title = "No ${category.title.lowercase()} found",
                            message = "Android's media library has no ${category.title.lowercase()} indexed on this device yet. Files you add will appear here after Android indexes them.",
                        )
                    } else {
                        FtEmptyState(
                            icon = categoryIcon(category),
                            title = "Permission needed",
                            message = "FT-Files cannot read the media library without permission. Grant access to see your ${category.title.lowercase()}.",
                            actionLabel = "Review storage access",
                            onAction = onOpenPermissions,
                        )
                    }
                }
                else -> if (gridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 116.dp),
                        contentPadding = PaddingValues(FtSpacing.md),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FtSpacing.sm),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FtSpacing.sm),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(list, key = { entryKey(it) }) { entry ->
                            val thumbnail by rememberFileThumbnail(context, entry, maxPx = 256)
                            GridEntryCard(
                                entry = entry,
                                thumbnail = thumbnail,
                                onClick = { openEntry(entry) },
                                onLongClick = { toggleSelected(entry) },
                                selected = entryKey(entry) in selectedKeys,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(FtSpacing.md),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(list, key = { entryKey(it) }) { entry ->
                            val thumbnail by rememberFileThumbnail(context, entry)
                            FileListRow(
                                entry = entry,
                                thumbnail = thumbnail,
                                onClick = { openEntry(entry) },
                                onLongClick = { toggleSelected(entry) },
                                selected = entryKey(entry) in selectedKeys,
                            )
                        }
                    }
                }
            }
        }

        if (selectionMode && selectedEntries.isNotEmpty()) {
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                LibrarySelectionBar(
                    selectedCount = selectedEntries.size,
                    modifier = Modifier.padding(FtSpacing.md),
                    actions = listOf(
                        "Delete" to FtIcons.Trash,
                        "Compress" to FtIcons.Archive,
                        "Favorite" to FtIcons.Star,
                        "Share" to FtIcons.Share,
                        "Info" to FtIcons.Info,
                    ),
                    onAction = { action ->
                        when (action) {
                            "Delete" -> requestDelete(selectedEntries.toList())
                            "Compress" -> {
                                val snapshot = selectedEntries.toList()
                                clearSelection()
                                scope.launch {
                                    try {
                                        val message = compressSelectedEntries(graph, snapshot, category.title)
                                        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "Compression failed"
                                    }
                                }
                            }
                            "Favorite" -> {
                                val snapshot = selectedEntries.toList()
                                clearSelection()
                                scope.launch {
                                    snapshot.forEach { entry ->
                                        if (!graph.historyRepository.isFavorite(entry.locator, entry.providerId)) {
                                            graph.historyRepository.toggleFavorite(entry)
                                        }
                                    }
                                }
                            }
                            "Share" -> {
                                val snapshot = selectedEntries.toList()
                                clearSelection()
                                scope.launch { shareMultiple(context, graph, snapshot, category.title) { errorMessage = it } }
                            }
                            "Info" -> infoEntry = selectedEntries.first()
                        }
                    },
                    onCancel = { clearSelection() },
                )
            }
        }
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Operation failed") },
            text = { Text(errorMessage ?: "") },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("OK") } },
        )
    }

    if (deleteConfirmOpen && selectedEntries.isNotEmpty()) {
        val snapshot = selectedEntries.toList()
        val names = snapshot.joinToString("\n") { "•  ${it.name}" }
        AlertDialog(
            onDismissRequest = { deleteConfirmOpen = false },
            title = { Text(if (snapshot.size == 1) "Delete this item?" else "Delete ${snapshot.size} items?") },
            text = { Text("This permanently deletes:\n$names\n\nThis cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    deleteConfirmOpen = false
                    val toDelete = snapshot.toList()
                    clearSelection()
                    deleteEntries(toDelete)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmOpen = false }) { Text("Cancel") } },
        )
    }

    infoEntry?.let { entry ->
        com.ftfiles.app.ui.common.FileDetailsSheet(
            entry = entry,
            provider = graph.providerFor(entry.providerId),
            isFavorite = graph.historyRepository.isFavorite(entry.locator, entry.providerId),
            onDismiss = { infoEntry = null },
            onOpen = { infoEntry = null; openEntry(entry) },
            onShare = {
                infoEntry = null
                scope.launch { shareMultiple(context, graph, listOf(entry), category.title) { errorMessage = it } }
            },
            onRename = {
                renameText = entry.name
                renameTarget = entry
                infoEntry = null
            },
            onDelete = {
                infoEntry = null
                requestDelete(listOf(entry))
            },
            onToggleFavorite = { scope.launch { graph.historyRepository.toggleFavorite(entry) } },
        )
    }

    renameTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val newName = renameText.trim()
                    val nameError = validateEntryName(newName)
                    if (nameError != null) {
                        errorMessage = nameError.message
                    } else {
                        renameTarget = null
                        if (newName != entry.name) {
                            val wasFavorite = graph.historyRepository.isFavorite(entry.locator, entry.providerId)
                            scope.launch {
                                val result = try {
                                    withContext(Dispatchers.IO) { graph.providerFor(entry.providerId).rename(entry.locator, newName) }
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null
                                }
                                if (result == null || !result.isSuccess()) {
                                    val reason = result?.errorOrNull()?.message ?: "provider rejected the change"
                                    errorMessage = "Rename failed for ${entry.name}: $reason"
                                } else {
                                    if (wasFavorite) {
                                        graph.historyRepository.removeFavorite(entry.locator, entry.providerId)
                                        result.valueOrNull()?.let { renamed -> graph.historyRepository.toggleFavorite(renamed) }
                                    }
                                    reloadEntries()
                                }
                            }
                        }
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GridEntryCard(
    entry: FileEntry,
    thumbnail: android.graphics.Bitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    selected: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    FtCard(
        onClick = onClick,
        onLongClick = onLongClick,
        selected = selected,
        contentPadding = FtSpacing.sm,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(1.15f).clip(
                    RoundedCornerShape(FtRadii.small),
                ).background(scheme.surfaceVariant.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    com.ftfiles.app.ui.common.FileBadge(entry = entry, size = 52.dp)
                }
            }
            Spacer(Modifier.height(FtSpacing.xs))
            Text(entry.name, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 2)
            Text(
                entrySubtitle(entry),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private suspend fun shareMultiple(
    context: android.content.Context,
    graph: AppGraph,
    entries: List<FileEntry>,
    title: String,
    onError: (String) -> Unit,
) = shareSelectedEntries(context, graph, entries, title, onError)
