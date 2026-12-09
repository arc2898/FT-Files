package com.ftfiles.desktop.feature.explorer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.ui.AppState
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * Finder-inspired file browser over the real Windows filesystem.
 * List view with breadcrumbs, multi-select, context menus, keyboard
 * shortcuts and an optional details panel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExplorerScreen(app: AppState) {
    val state = app.explorer
    val scheme = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    var contextMenuFor by remember { mutableStateOf<FileEntry?>(null) }
    var backgroundMenu by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var imageToWrite by remember { mutableStateOf<FileEntry?>(null) }
    var ctrlDown by remember { mutableStateOf(false) }
    var shiftDown by remember { mutableStateOf(false) }

    LaunchedEffect(state.currentPath) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                ctrlDown = event.isCtrlPressed
                shiftDown = event.isShiftPressed
                handleExplorerKey(event, state)
            },
    ) {
        ExplorerToolbar(
            app = app,
            state = state,
            showDetails = showDetails,
            onToggleDetails = { showDetails = !showDetails },
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                TableHeader(state)
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.error != null -> FtEmptyState(
                            icon = FtIcons.Warning,
                            title = "Cannot open this folder",
                            message = state.error ?: "",
                            actionLabel = "Retry",
                            onAction = { state.refresh() },
                        )
                        state.loading && state.entries.isEmpty() -> FtLoadingState("Reading folder…")
                        state.searchActive -> SearchResults(
                            state = state,
                            onOpen = { hit -> if (hit.entry.isDirectory) state.open(hit.entry.locator) else state.openEntry(hit.entry) },
                            onReveal = { hit -> state.open(hit.parentPath) },
                        )
                        state.visibleEntries.isEmpty() -> FtEmptyState(
                            icon = FtIcons.Folder,
                            title = "This folder is empty",
                            message = if (state.currentPath.isBlank()) "Choose a location from the sidebar."
                            else "No files or subfolders in ${state.currentPath}.",
                        )
                        else -> EntryList(
                            state = state,
                            ctrlDown = { ctrlDown },
                            shiftDown = { shiftDown },
                            contextMenuFor = contextMenuFor,
                            onContextMenu = { entry -> contextMenuFor = entry },
                            onDismissContextMenu = { contextMenuFor = null },
                            backgroundMenu = backgroundMenu,
                            onBackgroundMenu = { backgroundMenu = true },
                            onDismissBackgroundMenu = { backgroundMenu = false },
                            onWriteImage = { imageToWrite = it },
                        )
                    }
                }
            }
            if (showDetails) {
                DetailsPanel(state, onClose = { showDetails = false })
            }
        }

        StatusBar(state)
    }

    DeleteDialog(state)
    RenameDialog(state)
    NewFolderDialog(state)
    imageToWrite?.let { entry ->
        ImageWriteDialog(
            entry = entry,
            rawAccess = app.rawAccess,
            onDismiss = { imageToWrite = null },
        )
    }
}

private fun handleExplorerKey(event: KeyEvent, state: ExplorerState): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val ctrl = event.isCtrlPressed
    val selected = state.visibleEntries.filter { it.locator in state.selection }
    return when {
        event.key == Key.Delete -> { state.requestDeleteSelection(); true }
        event.key == Key.F2 -> { selected.firstOrNull()?.let { state.startRename(it) }; true }
        event.key == Key.Enter -> { selected.firstOrNull()?.let { state.openEntry(it) }; true }
        event.key == Key.Backspace -> { state.goUp(); true }
        event.key == Key.F5 -> { state.refresh(); true }
        ctrl && event.key == Key.C -> { state.copySelection(); true }
        ctrl && event.key == Key.X -> { state.cutSelection(); true }
        ctrl && event.key == Key.V -> { state.paste(); true }
        ctrl && event.key == Key.A -> { state.selectAll(); true }
        else -> false
    }
}

@Composable
private fun ExplorerToolbar(
    app: AppState,
    state: ExplorerState,
    showDetails: Boolean,
    onToggleDetails: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.sm, vertical = FtSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FtSpacing.xxs)) {
            FtCircleIconButton(FtIcons.Back, "Back", { state.back() }, containerColor = Color.Transparent)
            FtCircleIconButton(FtIcons.ChevronRight, "Forward", { state.forward() }, containerColor = Color.Transparent)
            FtCircleIconButton(FtIcons.ArrowUp, "Up one folder", { state.goUp() }, containerColor = Color.Transparent)

            Spacer(Modifier.width(FtSpacing.xs))
            Breadcrumbs(state, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(FtSpacing.xs))

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { state.searchQuery = it },
                modifier = Modifier.width(260.dp),
                singleLine = true,
                placeholder = { Text("Search this folder", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(FtIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (state.searchActive || state.searchQuery.isNotEmpty()) {
                        FtCircleIconButton(FtIcons.Close, "Clear search", { state.closeSearch() }, containerColor = Color.Transparent)
                    }
                },
            )
            FtCircleIconButton(FtIcons.Refresh, "Refresh", { state.refresh() }, containerColor = Color.Transparent)
            FtCircleIconButton(FtIcons.Plus, "New folder", { state.startCreateFolder() }, containerColor = Color.Transparent)
            FtCircleIconButton(FtIcons.Info, "Toggle details", onToggleDetails, containerColor = if (showDetails) scheme.primary.copy(alpha = 0.15f) else Color.Transparent)

            var overflow by remember { mutableStateOf(false) }
            Box {
                FtCircleIconButton(FtIcons.More, "More actions", { overflow = true }, containerColor = Color.Transparent)
                DropdownMenu(expanded = overflow, onDismissRequest = { overflow = false }) {
                    DropdownMenuItem(text = { Text("Open in Windows Explorer") }, onClick = {
                        overflow = false
                        if (state.currentPath.isNotBlank()) com.ftfiles.desktop.storage.ShellIntegration.openInExplorer(File(state.currentPath))
                    })
                    DropdownMenuItem(text = { Text("Open terminal here") }, onClick = { overflow = false; state.openTerminalHere() })
                    DropdownMenuItem(text = { Text("Select all") }, onClick = { overflow = false; state.selectAll() })
                    DropdownMenuItem(text = { Text("Sort: ${state.sortMode.label}") }, onClick = {
                        overflow = false
                        val modes = SortMode.entries
                        state.sortMode = modes[(modes.indexOf(state.sortMode) + 1) % modes.size]
                    })
                    DropdownMenuItem(text = { Text(if (state.sortAscending) "Sort descending" else "Sort ascending") }, onClick = {
                        overflow = false
                        state.sortAscending = !state.sortAscending
                    })
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, start = FtSpacing.xs, end = FtSpacing.xs)) {
            Text(
                text = File(state.currentPath).name.ifBlank { state.currentPath },
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onBackground,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (state.clipboard != null) {
                val clip = state.clipboard!!
                Text(
                    text = "${clip.paths.size} ${if (clip.cut) "cut" else "copied"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(FtSpacing.xxs))
                TextButton(onClick = { state.paste() }) { Text("Paste") }
            }
        }
    }
}

@Composable
private fun Breadcrumbs(state: ExplorerState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val segments = remember(state.currentPath) { pathSegments(state.currentPath) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(FtRadii.small))
            .background(scheme.surfaceVariant.copy(alpha = 0.4f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xs, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (segments.isEmpty()) {
            Text("No location", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
        segments.forEachIndexed { index, (label, path) ->
            if (index > 0) {
                Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(12.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (index == segments.lastIndex) scheme.onSurface else scheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { state.open(path) }
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                maxLines = 1,
            )
        }
    }
}

private fun pathSegments(path: String): List<Pair<String, String>> {
    if (path.isBlank()) return emptyList()
    val root = File(path).toPath().root?.toFile() ?: return listOf(path to path)
    val result = mutableListOf(root.absolutePath.trimEnd('\\').ifEmpty { root.absolutePath } to root.absolutePath)
    val stack = ArrayDeque<File>()
    var current: File? = File(path)
    while (current != null && current.absolutePath != root.absolutePath) {
        stack.addFirst(current)
        current = current.parentFile
    }
    stack.forEach { result += it.name to it.absolutePath }
    return result
}

@Composable
private fun TableHeader(state: ExplorerState) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FtSpacing.sm)
            .height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(26.dp))
        HeaderCell(state, "Name", Modifier.weight(1f), SortMode.NAME)
        HeaderCell(state, "Date modified", Modifier.width(150.dp), SortMode.MODIFIED)
        HeaderCell(state, "Kind", Modifier.width(100.dp), SortMode.TYPE)
        HeaderCell(state, "Size", Modifier.width(90.dp), SortMode.SIZE, alignEnd = true)
    }
    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
}

@Composable
private fun HeaderCell(state: ExplorerState, label: String, modifier: Modifier, mode: SortMode, alignEnd: Boolean = false) {
    val active = state.sortMode == mode
    Text(
        text = label + if (active) (if (state.sortAscending) " ↑" else " ↓") else "",
        style = MaterialTheme.typography.labelSmall,
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        modifier = modifier
            .clickable {
                if (state.sortMode == mode) state.sortAscending = !state.sortAscending else { state.sortMode = mode; state.sortAscending = true }
            }
            .padding(horizontal = FtSpacing.xxs),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryList(
    state: ExplorerState,
    ctrlDown: () -> Boolean,
    shiftDown: () -> Boolean,
    contextMenuFor: FileEntry?,
    onContextMenu: (FileEntry) -> Unit,
    onDismissContextMenu: () -> Unit,
    backgroundMenu: Boolean,
    onBackgroundMenu: () -> Unit,
    onDismissBackgroundMenu: () -> Unit,
    onWriteImage: (FileEntry) -> Unit,
) {
    val entries = state.visibleEntries
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            onBackgroundMenu()
                        }
                    }
                }
            },
    ) {
        itemsIndexed(entries, key = { _, entry -> entry.locator }) { index, entry ->
            EntryRow(
                entry = entry,
                selected = entry.locator in state.selection,
                onClick = { state.onClick(index, ctrlDown(), shiftDown()) },
                onOpen = { state.openEntry(entry) },
                onContextMenu = { onContextMenu(entry) },
                contextMenuVisible = contextMenuFor?.locator == entry.locator,
                onDismissContextMenu = onDismissContextMenu,
                state = state,
                onWriteImage = onWriteImage,
            )
        }
    }
    DropdownMenu(expanded = backgroundMenu, onDismissRequest = onDismissBackgroundMenu) {
        DropdownMenuItem(text = { Text("New folder") }, onClick = { onDismissBackgroundMenu(); state.startCreateFolder() })
        DropdownMenuItem(text = { Text("Paste") }, enabled = state.clipboard != null, onClick = { onDismissBackgroundMenu(); state.paste() })
        DropdownMenuItem(text = { Text("Refresh") }, onClick = { onDismissBackgroundMenu(); state.refresh() })
        DropdownMenuItem(text = { Text("Select all") }, onClick = { onDismissBackgroundMenu(); state.selectAll() })
        DropdownMenuItem(text = { Text("Open in Windows Explorer") }, onClick = {
            onDismissBackgroundMenu()
            if (state.currentPath.isNotBlank()) com.ftfiles.desktop.storage.ShellIntegration.openInExplorer(File(state.currentPath))
        })
        DropdownMenuItem(text = { Text("Open terminal here") }, onClick = { onDismissBackgroundMenu(); state.openTerminalHere() })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(
    entry: FileEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onOpen: () -> Unit,
    onContextMenu: () -> Unit,
    contextMenuVisible: Boolean,
    onDismissContextMenu: () -> Unit,
    state: ExplorerState,
    onWriteImage: (FileEntry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (state.compactRows) 26.dp else 32.dp)
                .background(
                    when {
                        selected -> scheme.primary.copy(alpha = 0.13f)
                        hovered -> scheme.onSurface.copy(alpha = 0.045f)
                        else -> Color.Transparent
                    },
                )
                .hoverable(interaction)
                .combinedClickable(onClick = onClick, onDoubleClick = onOpen)
                .pointerInput(entry.locator) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                onContextMenu()
                            }
                        }
                    }
                }
                .padding(horizontal = FtSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(fileIcon(entry), contentDescription = null, tint = if (entry.isDirectory) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                entry.lastModifiedMillis?.let { DATE_FORMAT.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: "—",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.width(150.dp),
            )
            Text(
                if (entry.isDirectory) "Folder" else FileTypes.categoryFor(entry.name, entry.mimeType).title,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(100.dp),
            )
            Text(
                if (entry.isDirectory) "—" else SizeFormat.format(entry.sizeBytes),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(90.dp),
            )
        }

        DropdownMenu(expanded = contextMenuVisible, onDismissRequest = onDismissContextMenu) {
            DropdownMenuItem(text = { Text("Open") }, onClick = { onDismissContextMenu(); onOpen() })
            DropdownMenuItem(text = { Text("Open with default app") }, onClick = {
                onDismissContextMenu()
                com.ftfiles.desktop.storage.ShellIntegration.open(File(entry.locator))
            })
            DropdownMenuItem(text = { Text("Show in Windows Explorer") }, onClick = {
                onDismissContextMenu()
                com.ftfiles.desktop.storage.ShellIntegration.reveal(File(entry.locator))
            })
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Copy") }, onClick = { onDismissContextMenu(); state.copySelection() })
            DropdownMenuItem(text = { Text("Cut") }, onClick = { onDismissContextMenu(); state.cutSelection() })
            DropdownMenuItem(text = { Text("Rename…") }, onClick = { onDismissContextMenu(); state.startRename(entry) })
            DropdownMenuItem(text = { Text("Delete") }, onClick = { onDismissContextMenu(); state.requestDeleteSelection() })
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Copy path") }, onClick = {
                onDismissContextMenu()
                java.awt.Toolkit.getDefaultToolkit().systemClipboard
                    .setContents(java.awt.datatransfer.StringSelection(entry.locator), null)
                state.setStatus("Path copied")
            })
            DropdownMenuItem(text = { Text("Details") }, onClick = { onDismissContextMenu(); state.selectOnly(entry.locator) })
            if (isWritableImage(entry)) {
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Write to USB…") }, onClick = { onDismissContextMenu(); onWriteImage(entry) })
            }
        }
    }
}

private fun isWritableImage(entry: FileEntry): Boolean =
    !entry.isDirectory && entry.extension in setOf("iso", "img", "raw", "dd", "bin", "vhd")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResults(state: ExplorerState, onOpen: (SearchHit) -> Unit, onReveal: (SearchHit) -> Unit) {
    if (state.searching) {
        FtLoadingState("Searching ${state.currentPath}…")
        return
    }
    if (state.searchResults.isEmpty()) {
        FtEmptyState(
            icon = FtIcons.Search,
            title = "No matches",
            message = "Nothing matching \"${state.searchQuery}\" was found under this folder (search is bounded to 30,000 entries).",
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(state.searchResults, key = { _, hit -> hit.entry.locator }) { _, hit ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = { }, onDoubleClick = { onOpen(hit) })
                    .padding(horizontal = FtSpacing.md, vertical = FtSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(fileIcon(hit.entry), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(FtSpacing.xs))
                Column(Modifier.weight(1f)) {
                    Text(hit.entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hit.parentPath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                TextButton(onClick = { onReveal(hit) }) { Text("Reveal") }
            }
        }
    }
}

@Composable
private fun DetailsPanel(state: ExplorerState, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val selected = state.selection.singleOrNull()?.let { locator -> state.visibleEntries.firstOrNull { it.locator == locator } }
        ?: state.entries.firstOrNull { it.locator in state.selection }
    Box(
        Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(scheme.outlineVariant.copy(alpha = 0.55f)),
    )
    Column(
        Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(scheme.surface)
            .padding(FtSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Details", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            FtCircleIconButton(FtIcons.Close, "Close details", onClose, containerColor = Color.Transparent)
        }
        if (selected == null) {
            Text(
                "Select a single file or folder to inspect it.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = FtSpacing.sm),
            )
        } else {
            Spacer(Modifier.height(FtSpacing.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(fileIcon(selected), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(FtSpacing.xs))
                Text(selected.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(FtSpacing.sm))
            state.detailsFor(selected).forEach { (label, value) ->
                Column(Modifier.padding(vertical = 3.dp)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(
                        value.ifBlank { "—" },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBar(state: ExplorerState) {
    val scheme = MaterialTheme.colorScheme
    val selectionSize = state.entries.filter { it.locator in state.selection }.sumOf { it.sizeBytes ?: 0 }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(scheme.surface)
            .padding(horizontal = FtSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildString {
                append("${state.entries.size} items")
                if (state.selection.isNotEmpty()) {
                    append(" · ${state.selection.size} selected")
                    if (selectionSize > 0) append(" · ${SizeFormat.format(selectionSize)}")
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        state.statusMessage?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.labelSmall,
                color = if (state.statusIsError) scheme.error else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(FtSpacing.xxs))
            FtCircleIconButton(FtIcons.Close, "Dismiss status", { state.dismissStatus() }, containerColor = Color.Transparent)
        }
    }
}

@Composable
private fun DeleteDialog(state: ExplorerState) {
    val targets = state.pendingDelete ?: return
    AlertDialog(
        onDismissRequest = { state.cancelPendingDelete() },
        title = { Text("Delete ${targets.size} item(s)?") },
        text = {
            Column {
                Text("This permanently deletes:")
                targets.take(6).forEach { Text("• ${it.name}", style = MaterialTheme.typography.bodySmall) }
                if (targets.size > 6) Text("…and ${targets.size - 6} more")
            }
        },
        confirmButton = { TextButton(onClick = { state.confirmPendingDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { state.cancelPendingDelete() }) { Text("Cancel") } },
    )
}

@Composable
private fun RenameDialog(state: ExplorerState) {
    val entry = state.renaming ?: return
    AlertDialog(
        onDismissRequest = { state.cancelRename() },
        title = { Text("Rename") },
        text = {
            OutlinedTextField(
                value = state.renameText,
                onValueChange = { state.renameText = it },
                singleLine = true,
                label = { Text("New name") },
            )
        },
        confirmButton = { TextButton(onClick = { state.confirmRename() }) { Text("Rename") } },
        dismissButton = { TextButton(onClick = { state.cancelRename() }) { Text("Cancel") } },
    )
}

@Composable
private fun NewFolderDialog(state: ExplorerState) {
    if (!state.creatingFolder) return
    AlertDialog(
        onDismissRequest = { state.cancelCreateFolder() },
        title = { Text("New folder") },
        text = {
            OutlinedTextField(
                value = state.newFolderText,
                onValueChange = { state.newFolderText = it },
                singleLine = true,
                label = { Text("Folder name") },
            )
        },
        confirmButton = { TextButton(onClick = { state.confirmCreateFolder() }) { Text("Create") } },
        dismissButton = { TextButton(onClick = { state.cancelCreateFolder() }) { Text("Cancel") } },
    )
}

fun fileIcon(entry: FileEntry): ImageVector {
    if (entry.isDirectory) return FtIcons.Folder
    return when (FileTypes.categoryFor(entry.name, entry.mimeType)) {
        com.ftfiles.core.model.FileCategory.IMAGES -> FtIcons.Image
        com.ftfiles.core.model.FileCategory.VIDEOS -> FtIcons.Video
        com.ftfiles.core.model.FileCategory.AUDIO -> FtIcons.Music
        com.ftfiles.core.model.FileCategory.DOCUMENTS -> FtIcons.Document
        com.ftfiles.core.model.FileCategory.ARCHIVES -> FtIcons.Archive
        com.ftfiles.core.model.FileCategory.APK -> FtIcons.App
        else -> FtIcons.Document
    }
}
