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
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.core.model.FileEntry
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import kotlinx.coroutines.launch

@Composable
fun RecentScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onOpenDirectory: (providerId: String, locator: String, title: String) -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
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
        emptyMessage = "Long-press any file or folder and choose “Add to Favorites”. Your favorites are stored on this device only.",
        onBack = onBack,
        onOpenDirectory = onOpenDirectory,
        onOpenImage = onOpenImage,
        onOpenPdf = onOpenPdf,
        onOpenVideo = onOpenVideo,
        onOpenOffice = onOpenOffice,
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
    trailingFor: (@Composable (FileEntry) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var gridView by remember(title) { mutableStateOf(false) }

    fun openEntry(entry: FileEntry) {
        if (entry.isDirectory) {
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
            )
        }
    }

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
                            trailing = trailingFor?.let { { it(entry) } },
                        )
                    }
                    item { Spacer(Modifier.height(FtSpacing.xl)) }
                }
            }
        }
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Could not open file") },
            text = { Text(errorMessage ?: "") },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("OK") } },
        )
    }
    @Suppress("UNUSED_EXPRESSION")
    MaterialTheme.colorScheme
    Icon(FtIcons.Star, contentDescription = null, modifier = Modifier.size(0.dp))
}

@Composable
private fun LibraryGridCard(
    entry: FileEntry,
    thumbnail: android.graphics.Bitmap?,
    trailing: (@Composable () -> Unit)?,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    com.ftfiles.designsystem.components.FtCard(onClick = onClick, contentPadding = FtSpacing.sm) {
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
