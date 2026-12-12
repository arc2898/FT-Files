package com.ftfiles.app.feature.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.EntryOpener
import com.ftfiles.app.ui.common.FileListRow
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.compressSelectedEntries
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.app.ui.common.shareSelectedEntries
import com.ftfiles.core.model.FileEntry
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.validateEntryName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RecentScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onOpenDirectory: (providerId: String, locator: String, title: String) -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
    onOpenAudio: (locator: String, providerId: String, name: String) -> Unit,
) {
    val history by graph.historyRepository.state.collectAsStateWithLifecycle()
    val entries = history.recent.map { recent ->
        FileEntry(
            name = recent.name,
            locator = recent.locator,
            isDirectory = recent.isDirectory,
            providerId = recent.providerId,
            sizeBytes = recent.sizeBytes,
            mimeType = recent.mimeType,
            lastModifiedMillis = recent.accessedAtMillis,
        )
    }
    HistoryListScaffold(
        graph = graph,
        title = "Recent",
        subtitle = if (history.loaded) "${entries.size} opened in FT-Files" else "Loading…",
        loaded = history.loaded,
        entries = entries,
        emptyIcon = FtIcons.Clock,
        emptyTitle = "No recent files yet",
        emptyMessage = "When you open a file in FT-Files it will be recorded here with its real location. Nothing is listed until you open it.",
        onBack = onBack,
        onOpenDirectory = onOpenDirectory,
        onOpenImage = onOpenImage,
        onOpenPdf = onOpenPdf,
        onOpenVideo = onOpenVideo,
        onOpenOffice = onOpenOffice,
        onOpenAudio = onOpenAudio,
    )
}

@Composable
fun FavoritesScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onOpenDirectory: (providerId: String, locator: String, title: String) -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
    onOpenAudio: (locator: String, providerId: String, name: String) -> Unit,
) {
    val history by graph.historyRepository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val entries = history.favorites.map { favorite ->
        FileEntry(
            name = favorite.name,
            locator = favorite.locator,
            isDirectory = favorite.isDirectory,
            providerId = favorite.providerId,
            sizeBytes = favorite.sizeBytes,
            mimeType = favorite.mimeType,
            lastModifiedMillis = favorite.addedAtMillis,
        )
    }
    HistoryListScaffold(
        graph = graph,
        title = "Favorites",
        subtitle = if (history.loaded) "${entries.size} saved" else "Loading…",
        loaded = history.loaded,
        entries = entries,
        emptyIcon = FtIcons.Star,
        emptyTitle = "No favorites yet",
        emptyMessage = "Long-press any file or folder and choose Add to Favorites. Your favorites are stored on this device only.",
        onBack = onBack,
        onOpenDirectory = onOpenDirectory,
        onOpenImage = onOpenImage,
        onOpenPdf = onOpenPdf,
        onOpenVideo = onOpenVideo,
        onOpenOffice = onOpenOffice,
        onOpenAudio = onOpenAudio,
        trailingFor = { entry ->
            FtCircleIconButton(
                icon = FtIcons.Star,
                contentDescription = "Remove ${entry.name} from Favorites",
                onClick = { scope.launch { graph.historyRepository.removeFavorite(entry.locator, entry.providerId) } },
                tint = Color(0xFFE8B93A),
            )
        },
    )
}

@Composable
private fun HistoryListScaffold(
    graph: AppGraph,
    title: String,
    subtitle: String,
    loaded: Boolean,
    entries: List<FileEntry>,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyTitle: String,
    emptyMessage: String,
    onBack: () -> Unit,
    onOpenDirectory: (providerId: String, locator: String, title: String) -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
    onOpenAudio: (locator: String, providerId: String, name: String) -> Unit,
    trailingFor: (@Composable (FileEntry) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var gridView by remember(title) { mutableStateOf(false) }
    var selectionMode by remember(title) { mutableStateOf(false) }
    var selectedKeys by remember(title) { mutableStateOf(setOf<String>()) }
    var deleteConfirmOpen by remember(title) { mutableStateOf(false) }
    var infoEntry by remember(title) { mutableStateOf<FileEntry?>(null) }
    var renameTarget by remember(title) { mutableStateOf<FileEntry?>(null) }
    var renameText by remember(title) { mutableStateOf("") }

    val selectedEntries = entries.filter { com.ftfiles.app.ui.common.entryKey(it) in selectedKeys }

    fun toggleSelected(entry: FileEntry) {
        val key = com.ftfiles.app.ui.common.entryKey(entry)
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
        selectionMode = true
    }

    fun clearSelection() {
        selectionMode = false
        selectedKeys = emptySet()
    }

    fun deleteEntries(toDelete: List<FileEntry>) {
        if (toDelete.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val failed = mutableListOf<String>()
            toDelete.forEach { entry ->
                val result = try {
                    graph.providerFor(entry.providerId).delete(entry.locator)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (result == null || result.isSuccess().not()) {
                    val reason = result?.errorOrNull()?.message ?: "provider rejected deletion"
                    failed += "${entry.name}: $reason"
                } else {
                    graph.historyRepository.removeFavorite(entry.locator, entry.providerId)
                }
            }
            withContext(Dispatchers.Main) {
                if (failed.isNotEmpty()) errorMessage = "Could not delete: ${failed.joinToString(", ")}"
            }
        }
    }

    fun requestDelete(snapshot: List<FileEntry>) {
        if (snapshot.isEmpty()) return
        val confirm = graph.settingsRepository.settingsState.value?.confirmDelete ?: true
        if (confirm) {
            selectedKeys = snapshot.map { com.ftfiles.app.ui.common.entryKey(it) }.toSet()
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
        } else if (entry.isDirectory) {
            onOpenDirectory(entry.providerId, entry.locator, entry.name)
        } else {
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
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = title,
            subtitle = subtitle,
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
            !loaded -> FtLoadingState("Loading…")
            entries.isEmpty() -> Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                FtEmptyState(icon = emptyIcon, title = emptyTitle, message = emptyMessage)
            }
            else -> if (gridView) {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(minSize = 116.dp),
                    contentPadding = PaddingValues(FtSpacing.md),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FtSpacing.sm),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FtSpacing.sm),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(entries, key = { it.providerId + "|" + it.locator }) { entry ->
                        val thumbnail by rememberFileThumbnail(context, entry, maxPx = 256)
                        LibraryGridCard(
                            entry = entry,
                            thumbnail = thumbnail,
                            trailing = trailingFor?.let { { it(entry) } },
                            onClick = { openEntry(entry) },
                            onLongClick = { toggleSelected(entry) },
                            selected = com.ftfiles.app.ui.common.entryKey(entry) in selectedKeys,
                        )
                    }
                    item { Spacer(Modifier.height(FtSpacing.xl)) }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(FtSpacing.md),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(entries, key = { it.providerId + "|" + it.locator }) { entry ->
                        val thumbnail by rememberFileThumbnail(context, entry)
                        FileListRow(
                            entry = entry,
                            thumbnail = thumbnail,
                            showChevron = entry.isDirectory,
                            onClick = { openEntry(entry) },
                            onLongClick = { toggleSelected(entry) },
                            selected = com.ftfiles.app.ui.common.entryKey(entry) in selectedKeys,
                            trailing = trailingFor?.let { { it(entry) } },
                        )
                    }
                    item { Spacer(Modifier.height(FtSpacing.xl)) }
                }
            }
        }
    }

    // Selection bar + actions
    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Operation failed") },
            text = { Text(errorMessage ?: "") },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("OK") } },
        )
    }

    if (selectionMode && selectedEntries.isNotEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            com.ftfiles.app.ui.common.LibrarySelectionBar(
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
                                    val message = compressSelectedEntries(graph, snapshot, title)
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
                                    val alreadyFavorite = graph.historyRepository.isFavorite(entry.locator, entry.providerId)
                                    if (!alreadyFavorite) graph.historyRepository.toggleFavorite(entry)
                                }
                            }
                        }
                        "Share" -> {
                            val snapshot = selectedEntries.toList()
                            clearSelection()
                            scope.launch { shareMultiple(context, graph, snapshot, title) { errorMessage = it } }
                        }
                        "Info" -> {
                            infoEntry = selectedEntries.first()
                        }
                    }
                },
                onCancel = { clearSelection() },
            )
        }
    }

    if (deleteConfirmOpen && selectedEntries.isNotEmpty()) {
        val snapshot = selectedEntries.toList()
        val names = snapshot.joinToString("\n") { "•  ${it.name}" }
        AlertDialog(
            onDismissRequest = { deleteConfirmOpen = false },
            icon = { Icon(FtIcons.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(if (snapshot.size == 1) "Delete this item?" else "Delete ${snapshot.size} items?") },
            text = { Text("This permanently deletes:\n$names\n\nThis cannot be undone.") },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    deleteConfirmOpen = false
                    val toDelete = snapshot.toList()
                    clearSelection()
                    scope.launch(Dispatchers.IO) {
                        val failed = mutableListOf<String>()
                        toDelete.forEach { entry ->
                            val result = try {
                                graph.providerFor(entry.providerId).delete(entry.locator)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                            if (result == null || result.isSuccess().not()) {
                                val reason = result?.errorOrNull()?.message ?: "provider rejected deletion"
                                failed += "${entry.name}: $reason"
                            } else {
                                graph.historyRepository.removeFavorite(entry.locator, entry.providerId)
                            }
                        }
                        withContext(Dispatchers.Main) {
                            if (failed.isNotEmpty()) errorMessage = "Could not delete: ${failed.joinToString(", ")}"
                        }
                    }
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
                scope.launch { shareMultiple(context, graph, listOf(entry), title) { errorMessage = it } }
            },
            onRename = {
                renameText = entry.name
                renameTarget = entry
                infoEntry = null
            },
            onDelete = {
                infoEntry = null
                selectedKeys = setOf(com.ftfiles.app.ui.common.entryKey(entry))
                selectionMode = true
                deleteConfirmOpen = true
            },
            onToggleFavorite = { scope.launch { graph.historyRepository.toggleFavorite(entry) } },
        )
    }
    }

    renameTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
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
                                } else if (wasFavorite) {
                                    graph.historyRepository.removeFavorite(entry.locator, entry.providerId)
                                    result.valueOrNull()?.let { renamed -> graph.historyRepository.toggleFavorite(renamed) }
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

private suspend fun shareMultiple(
    context: android.content.Context,
    graph: AppGraph,
    entries: List<FileEntry>,
    title: String,
    onError: (String) -> Unit,
) = shareSelectedEntries(context, graph, entries, title, onError)

@Composable
private fun LibraryGridCard(
    entry: FileEntry,
    thumbnail: android.graphics.Bitmap?,
    trailing: (@Composable () -> Unit)?,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    selected: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    com.ftfiles.designsystem.components.FtCard(
        onClick = onClick,
        onLongClick = onLongClick,
        selected = selected,
        contentPadding = FtSpacing.sm,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(1.15f).clip(
                    androidx.compose.foundation.shape.RoundedCornerShape(com.ftfiles.designsystem.theme.FtRadii.small),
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
                if (trailing != null) {
                    Box(modifier = Modifier.align(Alignment.TopEnd).padding(FtSpacing.xxs)) { trailing() }
                }
            }
            Spacer(Modifier.height(FtSpacing.xs))
            Text(entry.name, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 2)
            Text(
                com.ftfiles.app.ui.common.entrySubtitle(entry),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
