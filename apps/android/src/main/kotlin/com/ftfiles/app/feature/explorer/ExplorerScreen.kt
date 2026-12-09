package com.ftfiles.app.feature.explorer

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.FtSortMode
import com.ftfiles.app.data.GraphViewModelFactory
import com.ftfiles.app.ui.common.EntryOpener
import com.ftfiles.app.ui.common.FileBadge
import com.ftfiles.app.ui.common.FileDetailsSheet
import com.ftfiles.app.ui.common.FileIntents
import com.ftfiles.app.ui.common.FileListRow
import com.ftfiles.app.ui.common.PreviewSheet
import com.ftfiles.app.ui.common.FtSearchField
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.entrySubtitle
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtGlassSurface
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(
    graph: AppGraph,
    providerId: String,
    locator: String,
    title: String,
    drives: List<DriveInfo>,
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSearchInFolder: (providerId: String, locator: String, title: String) -> Unit,
    onOpenDriveDetails: (String) -> Unit,
    onExtractArchive: (FileEntry) -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
    onOpenAudio: (locator: String, providerId: String, name: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: ExplorerViewModel = viewModel(factory = GraphViewModelFactory(graph))
    val state by vm.state.collectAsStateWithLifecycle()
    val history by graph.historyRepository.state.collectAsStateWithLifecycle()
    val settings by graph.settingsRepository.settingsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var contextEntry by remember { mutableStateOf<FileEntry?>(null) }
    var previewEntry by remember { mutableStateOf<FileEntry?>(null) }
    var detailsEntry by remember { mutableStateOf<FileEntry?>(null) }
    var renameEntry by remember { mutableStateOf<FileEntry?>(null) }
    var deleteTargets by remember { mutableStateOf<List<FileEntry>?>(null) }
    var createFolderOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(providerId, locator, title) {
        vm.openRoot(providerId, locator, title)
    }
    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            vm.clearMessage()
        }
    }

    BackHandler(enabled = state.selectionMode || state.stack.size > 1) {
        if (!vm.goBack()) onBack()
    }

    fun openFile(entry: FileEntry) {
        EntryOpener.open(
            context = context,
            entry = entry,
            rootLocator = state.rootLocator,
            onError = { errorMessage = it },
            onRecord = { scope.launch { graph.historyRepository.recordOpen(it) } },
            onOpenImage = { onOpenImage(it.locator, it.providerId, it.name) },
            onOpenPdf = { onOpenPdf(it.locator, it.providerId, it.name) },
            onOpenVideo = { onOpenVideo(it.locator, it.providerId, it.name) },
            onOpenOffice = { onOpenOffice(it.locator, it.providerId, it.name) },
            onOpenAudio = { onOpenAudio(it.locator, it.providerId, it.name) },
        )
    }

    fun handleTap(entry: FileEntry) {
        if (state.selectionMode) {
            vm.toggleSelected(entry)
        } else if (entry.isDirectory) {
            vm.openDirectory(entry)
        } else {
            openFile(entry)
        }
    }

    fun requestDelete(entries: List<FileEntry>) {
        if (entries.isEmpty()) return
        val confirm = settings?.confirmDelete ?: true
        if (confirm) {
            deleteTargets = entries
        } else {
            vm.deleteEntries(entries)
        }
    }

    val scheme = MaterialTheme.colorScheme
    val currentLabel = state.current?.label ?: title
    val matchedDrive = drives.firstOrNull { it.rootLocator == state.rootLocator }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            FtSubHeader(
                title = currentLabel,
                subtitle = if (state.stack.size > 1) state.rootTitle else null,
                onBack = { if (!vm.goBack()) onBack() },
                actions = {
                    FtCircleIconButton(
                        icon = FtIcons.Search,
                        contentDescription = "Search in this folder",
                        onClick = {
                            state.current?.let { frame ->
                                onOpenSearchInFolder(state.providerId, frame.locator, frame.label)
                            }
                        },
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    FtCircleIconButton(
                        icon = if (state.grid) FtIcons.List else FtIcons.Grid,
                        contentDescription = if (state.grid) "List view" else "Grid view",
                        onClick = { vm.setGrid(!state.grid) },
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    Box {
                        FtCircleIconButton(icon = FtIcons.More, contentDescription = "Folder actions", onClick = { menuOpen = true })
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("New folder") },
                                leadingIcon = { Icon(FtIcons.Folder, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                onClick = { menuOpen = false; createFolderOpen = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Sort by…") },
                                leadingIcon = { Icon(FtIcons.Sort, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                onClick = { menuOpen = false; sortOpen = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Select items") },
                                leadingIcon = { Icon(FtIcons.Check, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                onClick = { menuOpen = false; vm.enterSelection() },
                            )
                            DropdownMenuItem(
                                text = { Text("Search this folder") },
                                leadingIcon = { Icon(FtIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                onClick = {
                                    menuOpen = false
                                    state.current?.let { frame ->
                                        onOpenSearchInFolder(state.providerId, frame.locator, frame.label)
                                    }
                                },
                            )
                            if (matchedDrive != null) {
                                DropdownMenuItem(
                                    text = { Text("Drive details") },
                                    leadingIcon = { Icon(FtIcons.Drive, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                    onClick = { menuOpen = false; onOpenDriveDetails(matchedDrive.id) },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Refresh") },
                                leadingIcon = { Icon(FtIcons.Refresh, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                onClick = { menuOpen = false; vm.reload() },
                            )
                        }
                    }
                },
            )

            // Breadcrumbs
            if (state.stack.size > 1) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = FtSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(FtSpacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    state.stack.forEachIndexed { index, frame ->
                        val isLast = index == state.stack.lastIndex
                        TextButton(
                            onClick = { if (!isLast) vm.jumpToFrame(index) },
                            enabled = !isLast,
                        ) {
                            Text(
                                text = frame.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isLast) scheme.primary else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (!isLast) {
                            Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = FtSpacing.md)) {
                FtSearchField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    placeholder = "Search in this folder",
                )
                Spacer(Modifier.height(FtSpacing.xxs))
                // Current folder address — always visible under search, copyable.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayAddress(state),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    FtCircleIconButton(
                        icon = FtIcons.Copy,
                        contentDescription = "Copy folder address",
                        onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(displayAddress(state)))
                            scope.launch { snackbarHostState.showSnackbar("Folder address copied") }
                        },
                        containerColor = scheme.surfaceVariant.copy(alpha = 0.55f),
                    )
                }
                Spacer(Modifier.height(FtSpacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = when {
                            state.loading -> "Loading…"
                            state.query.isNotBlank() -> "${state.entries.size} result(s) in this folder"
                            else -> "${state.entries.size} item(s)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            vm.setSortMode(
                                if (state.sortMode == FtSortMode.MODIFIED_DESC) FtSortMode.MODIFIED_ASC else FtSortMode.MODIFIED_DESC,
                            )
                        },
                    ) {
                        Icon(FtIcons.Clock, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(FtSpacing.xxs))
                        Text(
                            if (state.sortMode == FtSortMode.MODIFIED_ASC) "Modified ↑" else "Modified ↓",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    TextButton(onClick = { sortOpen = true }) {
                        Icon(FtIcons.Sort, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(FtSpacing.xxs))
                        Text(state.sortMode.label.substringBefore(" ·"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    state.loading -> FtLoadingState("Reading this folder…", modifier = Modifier.align(Alignment.Center))
                    state.error != null -> {
                        Column(modifier = Modifier.align(Alignment.Center).padding(FtSpacing.md)) {
                            FtEmptyState(
                                icon = if (state.permissionRequired) FtIcons.Lock else FtIcons.Warning,
                                title = if (state.permissionRequired) "Permission needed" else "Couldn't open this folder",
                                message = state.error ?: "",
                                actionLabel = if (state.permissionRequired) "Review storage access" else "Try again",
                                onAction = { if (state.permissionRequired) onOpenPermissions() else vm.reload() },
                            )
                        }
                    }
                    state.entries.isEmpty() -> {
                        Column(modifier = Modifier.align(Alignment.Center).padding(FtSpacing.md)) {
                            FtEmptyState(
                                icon = FtIcons.Folder,
                                title = if (state.query.isBlank()) "This folder is empty" else "No matches here",
                                message = if (state.query.isBlank()) {
                                    "Nothing is stored in ${state.current?.label ?: "this folder"} yet."
                                } else {
                                    "Nothing in this folder matches “${state.query}”."
                                },
                                actionLabel = if (state.query.isBlank()) "New folder" else null,
                                onAction = if (state.query.isBlank()) ({ createFolderOpen = true }) else null,
                            )
                        }
                    }
                    state.grid -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 108.dp),
                            contentPadding = PaddingValues(FtSpacing.md),
                            horizontalArrangement = Arrangement.spacedBy(FtSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.entries, key = { it.locator }) { entry ->
                                val thumbnail by rememberFileThumbnail(context, entry, maxPx = 256)
                                val selected = entry.locator in state.selectedLocators
                                val favorite = history.favorites.any { it.locator == entry.locator && it.providerId == entry.providerId }
                                GridFileItem(
                                    entry = entry,
                                    thumbnail = thumbnail,
                                    selected = selected,
                                    isFavorite = favorite,
                                    onClick = { handleTap(entry) },
                                    onLongClick = { vm.enterSelection(entry) },
                                )
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = FtSpacing.md, vertical = FtSpacing.xs),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.entries, key = { it.locator }) { entry ->
                                val thumbnail by rememberFileThumbnail(context, entry)
                                FileListRow(
                                    entry = entry,
                                    selected = entry.locator in state.selectedLocators,
                                    isFavorite = history.favorites.any { it.locator == entry.locator && it.providerId == entry.providerId },
                                    thumbnail = thumbnail,
                                    showChevron = entry.isDirectory,
                                    onClick = { handleTap(entry) },
                                    onLongClick = { vm.enterSelection(entry) },
                                    trailing = {
                                        FtCircleIconButton(
                                            icon = FtIcons.More,
                                            contentDescription = "Actions for ${entry.name}",
                                            onClick = { contextEntry = entry },
                                            containerColor = scheme.surfaceVariant.copy(alpha = 0.55f),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Single-selection preview bar (thumbnail + quick open/details)
        if (state.selectionMode && state.selectedEntries.size == 1) {
            val single = state.selectedEntries.first()
            val previewThumb by com.ftfiles.app.ui.common.rememberFileThumbnail(context, single, maxPx = 160)
            FtGlassSurface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp, start = FtSpacing.md, end = FtSpacing.md),
                shape = RoundedCornerShape(FtRadii.hero),
                fullEffects = settings?.fullEffects ?: true,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FileBadge(entry = single, size = 46.dp, thumbnail = previewThumb)
                    Spacer(Modifier.width(FtSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(single.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(entrySubtitle(single), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FtCircleIconButton(
                        icon = FtIcons.Image,
                        contentDescription = "Preview ${single.name}",
                        onClick = { previewEntry = single },
                        containerColor = scheme.surfaceVariant.copy(alpha = 0.6f),
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    FtCircleIconButton(
                        icon = FtIcons.Info,
                        contentDescription = "Details for ${single.name}",
                        onClick = { detailsEntry = single },
                        containerColor = scheme.surfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }
        }

        // Selection action bar (floating, above the dock)
        if (state.selectionMode && state.selectedLocators.isNotEmpty()) {
            val selected = state.selectedEntries
            FtGlassSurface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = FtSpacing.md),
                shape = RoundedCornerShape(FtRadii.hero),
                fullEffects = settings?.fullEffects ?: true,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FtSpacing.xxs),
                ) {
                    Text(
                        "${selected.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(horizontal = FtSpacing.sm),
                    )
                    SelectionAction(FtIcons.Copy, "Copy") { vm.copyToClipboard(selected, cut = false) }
                    SelectionAction(FtIcons.Scissors, "Cut") { vm.copyToClipboard(selected, cut = true) }
                    SelectionAction(FtIcons.Trash, "Delete", tint = scheme.error) { requestDelete(selected) }
                    SelectionAction(FtIcons.Share, "Share") {
                        shareEntries(context, selected, state.rootLocator) { errorMessage = it }
                    }
                    SelectionAction(FtIcons.Archive, "Compress") {
                        vm.compressEntries(selected)
                        vm.clearSelection()
                    }
                    if (selected.size == 1) {
                        SelectionAction(FtIcons.Star, "Favorite") { vm.toggleFavorite(selected.first()) }
                    }
                    SelectionAction(FtIcons.Close, "Done") { vm.clearSelection() }
                }
            }
        } else if (!state.selectionMode && state.clipboard != null) {
            val clipboard = state.clipboard!!
            FtGlassSurface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = FtSpacing.md),
                shape = RoundedCornerShape(FtRadii.hero),
                fullEffects = settings?.fullEffects ?: true,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = FtSpacing.md, vertical = FtSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (clipboard.cut) FtIcons.Scissors else FtIcons.Copy,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(FtSpacing.sm))
                    Text(
                        "${clipboard.entries.size} item(s) ready",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.width(FtSpacing.md))
                    Button(onClick = { vm.paste() }) { Text(if (clipboard.cut) "Move here" else "Paste here") }
                    TextButton(onClick = { vm.clearClipboard() }) { Text("Cancel") }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = FtSpacing.xxl),
        )
    }

    // ---- dialogs & sheets ----

    if (createFolderOpen) {
        NameInputDialog(
            title = "New folder",
            initial = "",
            confirmLabel = "Create",
            onDismiss = { createFolderOpen = false },
            onConfirm = { name ->
                createFolderOpen = false
                vm.createFolder(name)
            },
        )
    }

    renameEntry?.let { entry ->
        NameInputDialog(
            title = "Rename",
            initial = entry.name,
            confirmLabel = "Rename",
            onDismiss = { renameEntry = null },
            onConfirm = { name ->
                renameEntry = null
                vm.rename(entry, name)
            },
        )
    }

    deleteTargets?.let { targets ->
        val names = targets.joinToString("\n") { "•  ${it.name}" }
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            icon = { Icon(FtIcons.Trash, contentDescription = null, tint = scheme.error) },
            title = { Text(if (targets.size == 1) "Delete this item?" else "Delete ${targets.size} items?") },
            text = {
                Text(
                    "This permanently deletes:\n$names\n\nThis cannot be undone.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTargets = null
                        vm.deleteEntries(targets)
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = null }) { Text("Cancel") }
            },
        )
    }

    if (sortOpen) {
        AlertDialog(
            onDismissRequest = { sortOpen = false },
            title = { Text("Sort by") },
            text = {
                Column {
                    FtSortMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = FtSpacing.xxs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                mode.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (mode == state.sortMode) scheme.primary else scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (mode == state.sortMode) {
                                Icon(FtIcons.Check, contentDescription = "Selected", tint = scheme.primary, modifier = Modifier.size(20.dp))
                            }
                            TextButton(onClick = {
                                vm.setSortMode(mode)
                                sortOpen = false
                            }) { Text(if (mode == state.sortMode) "Current" else "Use") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sortOpen = false }) { Text("Close") }
            },
        )
    }

    contextEntry?.let { entry ->
        val isFavorite = history.favorites.any { it.locator == entry.locator && it.providerId == entry.providerId }
        val vaultUnlocked = graph.vaultManager.isUnlocked
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { contextEntry = null }, sheetState = sheetState) {
            Column(modifier = Modifier.padding(horizontal = FtSpacing.lg, vertical = FtSpacing.sm)) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(entrySubtitle(entry), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(FtSpacing.md))
                ContextActionRow(FtIcons.OpenExternal, if (entry.isDirectory) "Open folder" else "Open") {
                    contextEntry = null
                    handleTap(entry)
                }
                ContextActionRow(FtIcons.Image, "Preview") {
                    previewEntry = entry
                    contextEntry = null
                }
                ContextActionRow(FtIcons.Info, "Details") {
                    detailsEntry = entry
                    contextEntry = null
                }
                ContextActionRow(FtIcons.Pencil, "Rename") {
                    renameEntry = entry
                    contextEntry = null
                }
                ContextActionRow(FtIcons.Copy, "Copy") {
                    contextEntry = null
                    vm.copyToClipboard(listOf(entry), cut = false)
                }
                ContextActionRow(FtIcons.Scissors, "Cut") {
                    contextEntry = null
                    vm.copyToClipboard(listOf(entry), cut = true)
                }
                ContextActionRow(FtIcons.Star, if (isFavorite) "Remove from Favorites" else "Add to Favorites") {
                    contextEntry = null
                    vm.toggleFavorite(entry)
                }
                ContextActionRow(FtIcons.Share, "Share") {
                    contextEntry = null
                    shareEntries(context, listOf(entry), state.rootLocator) { errorMessage = it }
                }
                if (!entry.isDirectory && FileTypes.isArchive(entry.name)) {
                    ContextActionRow(FtIcons.Archive, "Open in Archive Manager") {
                        contextEntry = null
                        onExtractArchive(entry)
                    }
                }
                if (!entry.isDirectory) {
                    ContextActionRow(FtIcons.Archive, "Compress…") {
                        contextEntry = null
                        vm.compressEntries(listOf(entry))
                    }
                }
                if (!entry.isDirectory && vaultUnlocked) {
                    ContextActionRow(FtIcons.Shield, "Add to Shadow Vault") {
                        contextEntry = null
                        vm.importToVault(entry)
                    }
                }
                ContextActionRow(FtIcons.Trash, "Delete", tint = scheme.error) {
                    contextEntry = null
                    requestDelete(listOf(entry))
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
    }

    detailsEntry?.let { entry ->
        val isFavorite = history.favorites.any { it.locator == entry.locator && it.providerId == entry.providerId }
        FileDetailsSheet(
            entry = entry,
            provider = graph.providerFor(entry.providerId),
            isFavorite = isFavorite,
            onDismiss = { detailsEntry = null },
            onOpen = {
                detailsEntry = null
                handleTap(entry)
            },
            onShare = {
                detailsEntry = null
                shareEntries(context, listOf(entry), state.rootLocator) { errorMessage = it }
            },
            onRename = {
                detailsEntry = null
                renameEntry = entry
            },
            onDelete = {
                detailsEntry = null
                requestDelete(listOf(entry))
            },
            onToggleFavorite = { vm.toggleFavorite(entry) },
        )
    }

    previewEntry?.let { entry ->
        PreviewSheet(
            entry = entry,
            provider = graph.providerFor(entry.providerId),
            onDismiss = { previewEntry = null },
            onOpen = {
                previewEntry = null
                handleTap(entry)
            },
            onShare = {
                previewEntry = null
                shareEntries(context, listOf(entry), state.rootLocator) { errorMessage = it }
            },
        )
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Something went wrong") },
            text = { Text(errorMessage ?: "") },
            confirmButton = {
                TextButton(onClick = { errorMessage = null }) { Text("OK") }
            },
        )
    }
}

@Composable
private fun SelectionAction(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = FtSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FtCircleIconButton(icon = icon, contentDescription = label, onClick = onClick, tint = tint, containerColor = androidx.compose.ui.graphics.Color.Transparent)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun ContextActionRow(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FtRadii.control))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = FtSpacing.sm, vertical = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FtCircleIconButton(icon = icon, contentDescription = label, onClick = onClick, tint = tint, containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
        Spacer(Modifier.width(FtSpacing.md))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun GridFileItem(
    entry: FileEntry,
    thumbnail: android.graphics.Bitmap?,
    selected: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FtCard(onClick = onClick, contentPadding = FtSpacing.sm) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .clip(RoundedCornerShape(FtRadii.small))
                    .background(if (selected) scheme.primaryContainer.copy(alpha = 0.6f) else scheme.surfaceVariant.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null) {
                    Image(bitmap = thumbnail.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    FileBadge(entry = entry, size = 52.dp)
                }
                if (isFavorite) {
                    Icon(
                        FtIcons.Star,
                        contentDescription = "Favorite",
                        tint = androidx.compose.ui.graphics.Color(0xFFE8B93A),
                        modifier = Modifier.size(16.dp).align(Alignment.TopEnd).padding(FtSpacing.xxs),
                    )
                }
            }
            Spacer(Modifier.height(FtSpacing.xs))
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entrySubtitle(entry),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NameInputDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(title, initial) { mutableStateOf(initial) }
    val trimmed = value.trim()
    val invalid = trimmed.isEmpty() || trimmed.contains('/') || trimmed.contains('\\') || trimmed == "." || trimmed == ".."
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = invalid && value.isNotEmpty(),
                    supportingText = {
                        if (invalid && value.isNotEmpty()) Text("Names can't be empty or contain / or \\")
                    },
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(trimmed) }, enabled = !invalid) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun shareEntries(
    context: android.content.Context,
    entries: List<FileEntry>,
    rootLocator: String?,
    onError: (String) -> Unit,
) {
    if (entries.size == 1) {
        FileIntents.share(context, entries.first(), rootLocator, onError)
        return
    }
    val uris = entries.mapNotNull { FileIntents.resolveUri(context, it, rootLocator) }
    if (uris.size != entries.size) {
        onError("Some items could not be shared because Android did not provide locations for them.")
        return
    }
    val mime = entries.first().mimeType ?: "application/octet-stream"
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = mime
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        uris.forEach { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Share ${entries.size} items"))
    } catch (_: Exception) {
        onError("No app available to share these items.")
    }
}

/** Human-clear folder address for the line under search. */
private fun displayAddress(state: ExplorerUiState): String {
    val currentLocator = state.current?.locator ?: state.rootLocator
    return when (state.providerId) {
        Providers.SAF_TREE -> {
            val docId = runCatching {
                android.provider.DocumentsContract.getDocumentId(android.net.Uri.parse(currentLocator))
            }.getOrNull()
            val relative = docId?.substringAfter(':', docId)?.replace("%3A", ":") ?: state.rootTitle
            val volume = docId?.substringBefore(':', "") ?: ""
            val prefix = when (volume) {
                "", "primary" -> "/storage/emulated/0"
                else -> "/storage/$volume"
            }
            if (relative.isBlank() || relative == volume) prefix else "$prefix/$relative"
        }
        "google-drive" -> "Google Drive · ${state.current?.label ?: state.rootTitle}"
        "shizuku" -> currentLocator
        else -> currentLocator
    }
}

// Referenced to keep Providers import meaningful for future provider chips.
@Suppress("unused")
private val ExplorerProviderHint = Providers.FILE
