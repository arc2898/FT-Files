package com.ftfiles.desktop.feature.explorer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropTransferable
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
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
import com.ftfiles.designsystem.components.FtFileEntryIcon
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.ui.AppState
import com.ftfiles.desktop.ui.common.IMAGE_EXTENSIONS
import com.ftfiles.desktop.ui.common.chooseDirectory
import com.ftfiles.desktop.ui.common.chooseFiles
import com.ftfiles.desktop.ui.common.chooseSaveFile
import com.ftfiles.desktop.ui.common.glassSurface
import com.ftfiles.desktop.feature.media.ImageViewerOverlay
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * Explorer workspace: tab strip on top, one pane normally, two panes in split view.
 * Each tab/pane is an independent [ExplorerState] (own folder, selection, search).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExplorerScreen(app: AppState) {
    Column(Modifier.fillMaxSize()) {
        ExplorerTabBar(app)
        if (app.splitEnabled && app.explorerTabs.size >= 2) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                ExplorerPane(app, app.leftExplorer, Modifier.weight(1f))
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                )
                ExplorerPane(app, app.rightExplorer, Modifier.weight(1f))
            }
        } else {
            ExplorerPane(app, app.explorer, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ExplorerTabBar(app: AppState) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .glassSurface(alpha = 0.55f)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = FtSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        app.explorerTabs.forEachIndexed { index, tab ->
            val active = index == app.activeTabIndex
            Row(
                modifier = Modifier
                    .width(168.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .background(if (active) scheme.surface else Color.Transparent)
                    .clickable { app.selectExplorerTab(index) }
                    .padding(horizontal = FtSpacing.xs, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    FtIcons.Folder,
                    contentDescription = null,
                    tint = if (active) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    tabTitle(tab),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (app.explorerTabs.size > 1) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        FtIcons.Close,
                        contentDescription = "Close tab",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(14.dp)
                            .clickable { app.closeExplorerTab(index) },
                    )
                }
            }
        }
        FtCircleIconButton(FtIcons.Plus, "New tab", { app.newExplorerTab() }, containerColor = Color.Transparent)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { app.toggleSplitView() }) {
            Text(if (app.splitEnabled) "Single pane" else "Split view")
        }
    }
    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
}

private fun tabTitle(state: ExplorerState): String {
    val path = state.currentPath
    if (path.isBlank()) return "Home"
    return File(path).name.ifBlank { path }
}

/**
 * One explorer pane bound to [state]: breadcrumbs/address executor, search,
 * list/grid/column layouts, multi-select, context menus, drag and drop,
 * keyboard shortcuts and an optional details panel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerPane(app: AppState, state: ExplorerState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    var menuEntry by remember { mutableStateOf<FileEntry?>(null) }
    var menuPosition by remember { mutableStateOf(IntOffset.Zero) }
    var listRoot by remember { mutableStateOf(IntOffset.Zero) }
    var backgroundMenu by remember { mutableStateOf(false) }

    fun showEntryMenu(entry: FileEntry, local: Offset) {
        if (entry.locator !in state.selection) state.selectOnly(entry.locator)
        menuEntry = entry
        menuPosition = IntOffset(
            x = listRoot.x + local.x.roundToInt(),
            y = listRoot.y + local.y.roundToInt(),
        )
    }
    var showDetails by remember { mutableStateOf(false) }
    var imageToWrite by remember { mutableStateOf<FileEntry?>(null) }
    var imageViewerEntry by remember { mutableStateOf<FileEntry?>(null) }
    var ctrlDown by remember { mutableStateOf(false) }
    var shiftDown by remember { mutableStateOf(false) }

    // One open path for every entry kind: folders navigate, images go to the
    // built-in viewer, videos are honest about the pending LibVLC engine,
    // archive entries are materialized to a real temp file first.
    fun openSmart(entry: FileEntry) {
        when {
            entry.isDirectory -> state.openEntry(entry)
            entry.providerId == "archive" -> {
                val materialized = state.materializeArchiveEntry(entry) ?: return
                if (entry.extension in IMAGE_EXTENSIONS) {
                    imageViewerEntry = entry.copy(locator = materialized.absolutePath, providerId = "file")
                } else {
                    com.ftfiles.desktop.storage.ShellIntegration.open(materialized)
                        .onFailure { state.setStatus(it.message ?: "Cannot open ${entry.name}", isError = true) }
                }
            }
            entry.extension in IMAGE_EXTENSIONS -> imageViewerEntry = entry
            entry.extension in com.ftfiles.desktop.ui.common.VIDEO_EXTENSIONS -> {
                state.setStatus("Built-in video player lands with the LibVLC engine milestone - opening in the default player")
                state.openEntry(entry)
            }
            else -> state.openEntry(entry)
        }
    }

    LaunchedEffect(state.currentPath) {
        // Navigating anywhere (sidebar, address bar, archive) leaves the viewer:
        // otherwise the overlay keeps hiding the folder the user just opened.
        imageViewerEntry = null
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                ctrlDown = event.isCtrlPressed
                shiftDown = event.isShiftPressed
                if (state.textFieldFocused) false else handleExplorerKey(event, state)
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
                if (state.viewMode == ExplorerViewMode.LIST) TableHeader(state)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates ->
                            listRoot = coordinates.positionInRoot().let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) }
                        },
                ) {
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
                            onOpen = { hit -> if (hit.entry.isDirectory) state.open(hit.entry.locator) else openSmart(hit.entry) },
                            onReveal = { hit -> state.open(hit.parentPath) },
                        )
                        state.visibleEntries.isEmpty() -> FtEmptyState(
                            icon = FtIcons.Folder,
                            title = "This folder is empty",
                            message = if (state.currentPath.isBlank()) "Choose a location from the sidebar."
                            else "No files or subfolders in ${state.currentPath}.",
                        )
                        else -> when (state.viewMode) {
                            ExplorerViewMode.LIST -> EntryList(
                                state = state,
                                ctrlDown = { ctrlDown },
                                shiftDown = { shiftDown },
                                backgroundMenu = backgroundMenu,
                                onBackgroundMenu = { backgroundMenu = true },
                                onDismissBackgroundMenu = { backgroundMenu = false },
                                onWriteImage = { imageToWrite = it },
                                onOpenEntry = ::openSmart,
                                onEntryContextMenu = ::showEntryMenu,
                            )
                            ExplorerViewMode.GRID -> EntryGrid(
                                state = state,
                                ctrlDown = { ctrlDown },
                                shiftDown = { shiftDown },
                                onWriteImage = { imageToWrite = it },
                                onOpenEntry = ::openSmart,
                                onEntryContextMenu = ::showEntryMenu,
                            )
                            ExplorerViewMode.COLUMNS -> ColumnNavigator(
                                state = state,
                                onOpenEntry = ::openSmart,
                                onEntryContextMenu = ::showEntryMenu,
                            )
                        }
                    }
                }
            }
            if (showDetails) {
                DetailsPanel(state, onClose = { showDetails = false })
            }
        }

        StatusBar(state)
    }

    menuEntry?.let { entry ->
        Popup(
            alignment = Alignment.TopStart,
            offset = menuPosition,
            onDismissRequest = { menuEntry = null },
            properties = PopupProperties(focusable = true),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                shadowElevation = 12.dp,
                color = scheme.surface.copy(alpha = 0.94f),
                modifier = Modifier.width(276.dp),
            ) {
                Column {
                    FileMenuItems(state, entry, onDismiss = { menuEntry = null }, onOpen = { openSmart(entry) }, onWriteImage = { imageToWrite = it })
                }
            }
        }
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
    imageViewerEntry?.let { entry ->
        ImageViewerOverlay(
            entry = entry,
            siblings = state.visibleEntries,
            onNavigate = { imageViewerEntry = it },
            onClose = { imageViewerEntry = null },
        )
    }
    state.commandOutput?.let { output ->
        AlertDialog(
            onDismissRequest = { state.dismissCommandOutput() },
            title = { Text("Command output") },
            text = {
                Text(
                    output,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { state.dismissCommandOutput() }) { Text("Close") } },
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

/** 30dp search field: icon, one-line input, Enter to search, Esc/clear to exit. */
@Composable
private fun CompactSearchField(state: ExplorerState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .width(230.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(scheme.surfaceVariant)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(FtIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (state.searchQuery.isEmpty()) {
                Text("Search this folder", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
            BasicTextField(
                value = state.searchQuery,
                onValueChange = {
                    state.searchQuery = it
                    if (it.isBlank()) state.closeSearch() else state.scheduleSearch(it)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state.textFieldFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Enter -> { state.runSearch(); true }
                            Key.Escape -> { state.closeSearch(); true }
                            else -> false
                        }
                    },
            )
        }
        if (state.searchActive || state.searchQuery.isNotEmpty()) {
            Icon(
                FtIcons.Close,
                contentDescription = "Clear search",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier
                    .size(15.dp)
                    .clickable { state.closeSearch() },
            )
        }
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
            AddressBar(state, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(FtSpacing.xs))

            CompactSearchField(state)
            FtCircleIconButton(FtIcons.Refresh, "Refresh", { state.refresh() }, containerColor = Color.Transparent)
            FtCircleIconButton(FtIcons.Plus, "New folder", { state.startCreateFolder() }, containerColor = Color.Transparent)
            FtCircleIconButton(FtIcons.Info, "Toggle details", onToggleDetails, containerColor = if (showDetails) scheme.primary.copy(alpha = 0.15f) else Color.Transparent)

            var overflow by remember { mutableStateOf(false) }
            Box {
                FtCircleIconButton(FtIcons.More, "More actions", { overflow = true }, containerColor = Color.Transparent)
                DropdownMenu(expanded = overflow, onDismissRequest = { overflow = false }) {
                    DropdownMenuItem(text = { Text("Open archive…") }, onClick = {
                        overflow = false
                        chooseFiles("Open archive", listOf("zip")).firstOrNull()?.let { state.openArchive(it.absolutePath) }
                    })
                    DropdownMenuItem(text = { Text("Extract archive…") }, onClick = {
                        overflow = false
                        val zip = chooseFiles("Choose archive to extract", listOf("zip")).firstOrNull() ?: return@DropdownMenuItem
                        val destination = chooseDirectory("Extract to folder") ?: return@DropdownMenuItem
                        state.extractZip(zip.absolutePath, destination)
                    })
                    DropdownMenuItem(
                        text = { Text("Compress selection…") },
                        enabled = state.selection.isNotEmpty() && !state.isBrowsingArchive,
                        onClick = {
                            overflow = false
                            val sources = state.selection.toList()
                            val base = File(sources.first()).nameWithoutExtension.ifBlank { "Archive" }
                            chooseSaveFile("Save ZIP archive", "$base.zip", listOf("zip"))?.let { out -> state.compress(sources, out) }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Compress current folder…") },
                        enabled = !state.isBrowsingArchive,
                        onClick = {
                            overflow = false
                            val folder = File(state.currentPath)
                            chooseSaveFile("Save ZIP archive", "${folder.name.ifBlank { "Archive" }}.zip", listOf("zip"))
                                ?.let { out -> state.compress(listOf(folder.absolutePath), out) }
                        },
                    )
                    HorizontalDivider()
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
                text = if (state.isBrowsingArchive) {
                    File(state.currentPath).name + if (state.archiveInnerPath.isNotEmpty()) " › ${state.archiveInnerPath}" else " ›"
                } else {
                    File(state.currentPath).name.ifBlank { state.currentPath }
                },
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onBackground,
                maxLines = 1,
            )
            if (state.isBrowsingArchive) {
                Spacer(Modifier.width(FtSpacing.xs))
                Text(
                    "${state.archiveEntryCount} entries",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(FtSpacing.xs))
                TextButton(onClick = {
                    state.extractArchive(File(state.currentPath).parentFile ?: File("."))
                }) { Text("Extract here") }
                TextButton(onClick = {
                    chooseDirectory("Extract archive to folder")?.let { state.extractArchive(it) }
                }) { Text("Extract to…") }
            }
            Spacer(Modifier.weight(1f))
            ExplorerViewMode.entries.forEach { mode ->
                val active = state.viewMode == mode
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) scheme.primary else Color.Transparent)
                        .clickable { app.updateSettings { it.copy(explorerViewMode = mode.name) } }
                        .padding(horizontal = FtSpacing.xs, vertical = 4.dp),
                )
                Spacer(Modifier.width(2.dp))
            }
            if (state.clipboard != null) {
                val clip = state.clipboard!!
                Text(
                    text = "${clip.paths.size} ${if (clip.cut) "cut" else "copied"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(FtSpacing.xxs))
                TextButton(onClick = { state.paste() }, enabled = !state.isBrowsingArchive) { Text("Paste") }
            }
        }
    }
}

@Composable
private fun AddressBar(state: ExplorerState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    val focusRequester = remember { FocusRequester() }
    val segments = remember(state.currentPath) { pathSegments(state.currentPath) }

    LaunchedEffect(editing) {
        if (editing) runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(FtRadii.small))
            .background(scheme.surfaceVariant),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (editing) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .onFocusChanged { state.textFieldFocused = it.isFocused }
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Enter -> {
                                editing = false
                                state.executeAddressInput(text)
                                true
                            }
                            Key.Escape -> {
                                editing = false
                                true
                            }
                            else -> false
                        }
                    },
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (segments.isEmpty()) {
                    Text(
                        "Type a path or >command",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.clickable { editing = true; text = state.currentPath },
                    )
                }
                segments.forEachIndexed { index, (label, path) ->
                    if (index > 0) {
                        // The chevron lists the folders of the level above without navigating.
                        Box {
                            Icon(
                                FtIcons.ChevronRight,
                                contentDescription = "Folders in ${segments[index - 1].first}",
                                tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { menuFor = if (menuFor == index) null else index }
                                    .padding(horizontal = 1.dp),
                            )
                            DropdownMenu(expanded = menuFor == index, onDismissRequest = { menuFor = null }) {
                                val children = remember(menuFor, index) {
                                    if (menuFor == index) listSubdirectories(segments[index - 1].second) else emptyList()
                                }
                                if (children.isEmpty()) {
                                    DropdownMenuItem(text = { Text("No subfolders") }, enabled = false, onClick = {})
                                }
                                children.forEach { child ->
                                    DropdownMenuItem(
                                        text = { Text(child.name) },
                                        onClick = { menuFor = null; state.open(child.absolutePath) },
                                    )
                                }
                            }
                        }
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
            // Click on the free area turns the bar into the single-line executor.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .padding(end = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    FtIcons.Pencil,
                    contentDescription = "Edit path or run a command",
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { editing = true; text = state.currentPath },
                )
            }
        }
    }
}

private fun listSubdirectories(path: String): List<File> = runCatching {
    File(path).listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() } ?: emptyList()
}.getOrDefault(emptyList())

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

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun EntryGrid(
    state: ExplorerState,
    ctrlDown: () -> Boolean,
    shiftDown: () -> Boolean,
    onWriteImage: (FileEntry) -> Unit,
    onOpenEntry: (FileEntry) -> Unit,
    onEntryContextMenu: (FileEntry, Offset) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var dragOver by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = (maxWidth / 136.dp).toInt().coerceIn(2, 10)
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier
            .fillMaxSize()
            .then(if (dragOver) Modifier.border(2.dp, scheme.primary, RoundedCornerShape(FtRadii.container)) else Modifier)
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    event.awtTransferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)
                },
                target = remember(state) {
                    object : DragAndDropTarget {
                        override fun onEntered(event: DragAndDropEvent) { dragOver = true }
                        override fun onExited(event: DragAndDropEvent) { dragOver = false }
                        override fun onEnded(event: DragAndDropEvent) { dragOver = false }
                        override fun onDrop(event: DragAndDropEvent): Boolean {
                            dragOver = false
                            val transferable = event.awtTransferable
                            if (!transferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) return false
                            @Suppress("UNCHECKED_CAST")
                            val files = transferable.getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor) as? List<File> ?: return false
                            state.importFiles(files)
                            return true
                        }
                    }
                },
            ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(state.visibleEntries, key = { _, entry -> entry.locator }) { index, entry ->
            val selected = entry.locator in state.selection
            Box(Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(118.dp)
                        .clip(RoundedCornerShape(FtRadii.container))
                        .background(if (selected) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceVariant.copy(alpha = 0.45f))
                        .then(
                            if (entry.providerId != "archive") {
                                Modifier.dragAndDropSource {
                                    val files = if (selected) state.selection.map(::File) else listOf(File(entry.locator))
                                    val existing = files.filter { it.exists() }
                                    if (existing.isEmpty()) null else DragAndDropTransferData(
                                        transferable = DragAndDropTransferable(FileListTransferable(existing)),
                                        supportedActions = listOf(DragAndDropTransferAction.Copy, DragAndDropTransferAction.Move),
                                    )
                                }
                            } else Modifier,
                        )
                        .then(
                            if (entry.isDirectory && entry.providerId != "archive") {
                                Modifier.dragAndDropTarget(
                                    shouldStartDragAndDrop = { event ->
                                        event.awtTransferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)
                                    },
                                    target = remember(entry.locator, state) {
                                        object : DragAndDropTarget {
                                            override fun onDrop(event: DragAndDropEvent): Boolean {
                                                val transferable = event.awtTransferable
                                                if (!transferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) return false
                                                @Suppress("UNCHECKED_CAST")
                                                val files = transferable.getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor) as? List<File> ?: return false
                                                state.importFiles(files, entry.locator)
                                                return true
                                            }
                                        }
                                    },
                                )
                            } else Modifier,
                        )
                        .combinedClickable(
                            onClick = { state.onClick(index, ctrlDown(), shiftDown()) },
                            onDoubleClick = { onOpenEntry(entry) },
                        )
                        .pointerInput(entry.locator) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                        onEntryContextMenu(entry, event.changes.first().position)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    FtFileEntryIcon(
                        entry,
                        modifier = Modifier.size(34.dp),
                        tint = if (entry.isDirectory) scheme.primary else scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        entry.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        if (entry.isDirectory) "Folder" else SizeFormat.format(entry.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnNavigator(
    state: ExplorerState,
    onOpenEntry: (FileEntry) -> Unit,
    onEntryContextMenu: (FileEntry, Offset) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val segments = remember(state.currentPath) { pathSegments(state.currentPath) }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(rememberScrollState()),
    ) {
        segments.forEachIndexed { index, (label, path) ->
            val isLast = index == segments.lastIndex
            val children = if (isLast) {
                state.visibleEntries
            } else {
                remember(path) {
                    File(path).listFiles()?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                        ?.map { child ->
                            FileEntry(
                                name = child.name,
                                locator = child.absolutePath,
                                isDirectory = child.isDirectory,
                                providerId = "file",
                                sizeBytes = if (child.isFile) child.length() else null,
                                lastModifiedMillis = child.lastModified().takeIf { it > 0 },
                                parentLocator = path,
                            )
                        } ?: emptyList()
                }
            }
            Column(
                modifier = Modifier
                    .width(216.dp)
                    .fillMaxHeight()
                    .border(0.dp, Color.Transparent)
                    .background(scheme.background.copy(alpha = 0.35f)),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isLast) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = FtSpacing.sm, vertical = 8.dp),
                )
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(children, key = { _, entry -> entry.locator }) { _, entry ->
                        val selected = entry.locator in state.selection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .background(if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                                .combinedClickable(
                                    onClick = { state.selectOnly(entry.locator) },
                                    onDoubleClick = { onOpenEntry(entry) },
                                )
                                .pointerInput(entry.locator) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                                onEntryContextMenu(entry, event.changes.first().position)
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = FtSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FtFileEntryIcon(entry, modifier = Modifier.size(16.dp), tint = scheme.primary)
                            Spacer(Modifier.width(7.dp))
                            Text(entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (entry.isDirectory) {
                                Icon(FtIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(scheme.outlineVariant.copy(alpha = 0.55f)))
        }
    }
}

private class FileListTransferable(private val files: List<File>) : java.awt.datatransfer.Transferable {
    override fun getTransferDataFlavors(): Array<java.awt.datatransfer.DataFlavor> =
        arrayOf(java.awt.datatransfer.DataFlavor.javaFileListFlavor)

    override fun isDataFlavorSupported(flavor: java.awt.datatransfer.DataFlavor): Boolean =
        flavor == java.awt.datatransfer.DataFlavor.javaFileListFlavor

    override fun getTransferData(flavor: java.awt.datatransfer.DataFlavor): Any {
        require(flavor == java.awt.datatransfer.DataFlavor.javaFileListFlavor) { "Unsupported flavor: $flavor" }
        return files
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun EntryList(
    state: ExplorerState,
    ctrlDown: () -> Boolean,
    shiftDown: () -> Boolean,
    backgroundMenu: Boolean,
    onBackgroundMenu: () -> Unit,
    onDismissBackgroundMenu: () -> Unit,
    onWriteImage: (FileEntry) -> Unit,
    onOpenEntry: (FileEntry) -> Unit,
    onEntryContextMenu: (FileEntry, Offset) -> Unit,
) {
    val entries = state.visibleEntries
    var backgroundOffset by remember { mutableStateOf(Offset.Zero) }
    var dragOver by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (dragOver) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(FtRadii.container))
                } else {
                    Modifier
                },
            )
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    event.awtTransferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)
                },
                target = remember(state) {
                    object : DragAndDropTarget {
                        override fun onEntered(event: DragAndDropEvent) {
                            dragOver = true
                        }

                        override fun onExited(event: DragAndDropEvent) {
                            dragOver = false
                        }

                        override fun onEnded(event: DragAndDropEvent) {
                            dragOver = false
                        }

                        override fun onDrop(event: DragAndDropEvent): Boolean {
                            dragOver = false
                            val transferable = event.awtTransferable
                            if (!transferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) return false
                            @Suppress("UNCHECKED_CAST")
                            val files = transferable.getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor) as? List<File> ?: return false
                            state.importFiles(files)
                            return true
                        }
                    }
                },
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        // Only the empty area: a row's own menu handler consumes
                        // secondary presses before they reach this parent handler.
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed &&
                            event.changes.none { it.isConsumed }
                        ) {
                            backgroundOffset = event.changes.first().position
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
                onOpen = { onOpenEntry(entry) },
                onContextMenu = { local -> onEntryContextMenu(entry, local) },
                state = state,
                onWriteImage = onWriteImage,
            )
        }
    }
    DropdownMenu(
        expanded = backgroundMenu,
        onDismissRequest = onDismissBackgroundMenu,
        offset = with(LocalDensity.current) { DpOffset(backgroundOffset.x.toDp(), backgroundOffset.y.toDp()) },
    ) {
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun EntryRow(
    entry: FileEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onOpen: () -> Unit,
    onContextMenu: (Offset) -> Unit,
    state: ExplorerState,
    onWriteImage: (FileEntry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    // Finder-style selection: a solid accent bar, not a translucent glass tint.
    val contentColor = if (selected) scheme.onPrimary else scheme.onSurface
    val secondaryColor = if (selected) scheme.onPrimary.copy(alpha = 0.85f) else scheme.onSurfaceVariant
    val iconTint = if (selected) scheme.onPrimary else if (entry.isDirectory) scheme.primary else scheme.onSurfaceVariant
    var menuOffset by remember { mutableStateOf(Offset.Zero) }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (state.compactRows) 26.dp else 32.dp)
                .background(
                    when {
                        selected -> scheme.primary
                        hovered -> scheme.onSurface.copy(alpha = 0.045f)
                        else -> Color.Transparent
                    },
                )
                .hoverable(interaction)
                .combinedClickable(onClick = onClick, onDoubleClick = onOpen)
                .then(
                    if (entry.providerId != "archive") {
                        Modifier.dragAndDropSource {
                            val files = if (selected) state.selection.map(::File) else listOf(File(entry.locator))
                            val existing = files.filter { it.exists() }
                            if (existing.isEmpty()) null else DragAndDropTransferData(
                                transferable = DragAndDropTransferable(FileListTransferable(existing)),
                                supportedActions = listOf(DragAndDropTransferAction.Copy, DragAndDropTransferAction.Move),
                            )
                        }
                    } else Modifier,
                )
                .then(
                    if (entry.isDirectory && entry.providerId != "archive") {
                        Modifier.dragAndDropTarget(
                            shouldStartDragAndDrop = { event ->
                                event.awtTransferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)
                            },
                            target = remember(entry.locator, state) {
                                object : DragAndDropTarget {
                                    override fun onDrop(event: DragAndDropEvent): Boolean {
                                        val transferable = event.awtTransferable
                                        if (!transferable.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) return false
                                        @Suppress("UNCHECKED_CAST")
                                        val files = transferable.getTransferData(java.awt.datatransfer.DataFlavor.javaFileListFlavor) as? List<File> ?: return false
                                        state.importFiles(files, entry.locator)
                                        return true
                                    }
                                }
                            },
                        )
                    } else Modifier,
                )
                .pointerInput(entry.locator) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                onContextMenu(event.changes.first().position)
                                // Consume so the empty-area menu of the parent list
                                // does not also open for this click.
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .padding(horizontal = FtSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FtFileEntryIcon(entry, modifier = Modifier.size(17.dp), tint = if (entry.isDirectory) scheme.primary else scheme.onSurfaceVariant)
            Spacer(Modifier.width(9.dp))
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                entry.lastModifiedMillis?.let { DATE_FORMAT.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: "—",
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                maxLines = 1,
                modifier = Modifier.width(150.dp),
            )
            Text(
                if (entry.isDirectory) "Folder" else FileTypes.categoryFor(entry.name, entry.mimeType).title,
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(100.dp),
            )
            Text(
                if (entry.isDirectory) "—" else SizeFormat.format(entry.sizeBytes),
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(90.dp),
            )
        }

    }
}


@Composable
private fun FtMenuItem(
    label: String,
    shortcut: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                if (!shortcut.isNullOrBlank()) {
                    Text(shortcut, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        enabled = enabled,
        modifier = Modifier.height(34.dp),
        onClick = onClick,
    )
}

/**
 * Windows-style grouped file menu: quick actions first, then open/share group,
 * archive group, and properties group. Every row is short (34dp).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileMenuItems(
    state: ExplorerState,
    entry: FileEntry,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onWriteImage: (FileEntry) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    fun dismissThen(block: () -> Unit) = { onDismiss(); block() }

    if (!state.isBrowsingArchive) {
        Row(
            modifier = Modifier.padding(horizontal = FtSpacing.xs, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            QuickMenuButton(FtIcons.Scissors, "Cut") { onDismiss(); state.cutSelection() }
            QuickMenuButton(FtIcons.Copy, "Copy") { onDismiss(); state.copySelection() }
            QuickMenuButton(FtIcons.Pencil, "Rename") { onDismiss(); state.startRename(entry) }
            QuickMenuButton(FtIcons.Trash, "Delete", tint = scheme.error) { onDismiss(); state.requestDeleteSelection() }
        }
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
    }

    FtMenuItem("Open", "Enter", onClick = dismissThen(onOpen))
    if (!state.isBrowsingArchive) {
        FtMenuItem("Open with…", onClick = {
            onDismiss()
            runCatching { ProcessBuilder("rundll32.exe", "shell32.dll,OpenAs_RunDLL", entry.locator).start() }
                .onFailure { state.setStatus(it.message ?: "Windows Open-with dialog unavailable", isError = true) }
        })
        FtMenuItem("Show in Explorer", onClick = dismissThen {
            com.ftfiles.desktop.storage.ShellIntegration.reveal(File(entry.locator))
        })
    }
    if (!entry.isDirectory && entry.extension == "zip") {
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
        FtMenuItem("Open as folder", onClick = dismissThen { state.openArchive(entry.locator) })
        FtMenuItem("Extract here", onClick = dismissThen {
            state.extractZip(entry.locator, File(entry.locator).parentFile ?: File("."))
        })
        FtMenuItem("Extract to…", onClick = {
            onDismiss()
            chooseDirectory("Extract archive to folder")?.let { state.extractZip(entry.locator, it) }
        })
    } else if (state.isBrowsingArchive && entry.providerId == "archive" && !entry.isDirectory) {
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
        FtMenuItem("Extract entry…", onClick = {
            onDismiss()
            chooseDirectory("Extract entry to folder")?.let { state.extractArchiveEntry(entry, it) }
        })
    } else if (!state.isBrowsingArchive) {
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
        FtMenuItem("Compress to ZIP…", onClick = {
            onDismiss()
            val sources = state.selection.ifEmpty { setOf(entry.locator) }.toList()
            val base = File(sources.first()).nameWithoutExtension.ifBlank { "Archive" }
            chooseSaveFile("Save ZIP archive", "$base.zip", listOf("zip"))?.let { out -> state.compress(sources, out) }
        })
    }

    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
    if (!state.isBrowsingArchive) {
        FtMenuItem(if (state.isPinned(entry.locator)) "Unpin from sidebar" else "Pin to sidebar", onClick = dismissThen {
            state.togglePinned(entry.locator)
        })
    }
    FtMenuItem("Copy path", "Ctrl+Shift+C", onClick = dismissThen {
        java.awt.Toolkit.getDefaultToolkit().systemClipboard
            .setContents(java.awt.datatransfer.StringSelection(entry.locator), null)
        state.setStatus("Path copied")
    })
    FtMenuItem("Properties", "Alt+Enter", onClick = dismissThen { state.selectOnly(entry.locator) })
    if (isWritableImage(entry)) {
        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
        FtMenuItem("Write to USB…", onClick = dismissThen { onWriteImage(entry) })
    }
}

@Composable
private fun QuickMenuButton(icon: ImageVector, label: String, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(52.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(17.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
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
                FtFileEntryIcon(hit.entry, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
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
            .glassSurface()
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
                FtFileEntryIcon(selected, modifier = Modifier.size(26.dp), tint = scheme.primary)
                Spacer(Modifier.width(FtSpacing.xs))
                Text(selected.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            EntryPreview(selected)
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
private fun EntryPreview(entry: FileEntry) {
    val scheme = MaterialTheme.colorScheme
    if (entry.isDirectory) return
    val file = File(entry.locator)
    when {
        entry.extension in IMAGE_EXTENSIONS -> {
            val bitmap = remember(entry.locator) { com.ftfiles.desktop.ui.common.decodeImage(file) }
            if (bitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap,
                    contentDescription = "Preview of ${entry.name}",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier
                        .padding(top = FtSpacing.xs)
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(FtRadii.small)),
                )
            } else {
                PreviewNote("Image preview unavailable (unsupported or corrupt file).")
            }
        }
        entry.extension == "zip" -> {
            val count by androidx.compose.runtime.produceState<Int?>(null, entry.locator) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { java.util.zip.ZipFile(file).use { it.size() } }.getOrNull()
                }
            }
            if (count != null) {
                Text(
                    "$count entries · double-click to browse it like a folder",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = FtSpacing.xs),
                )
            } else {
                PreviewNote("Archive cannot be read.")
            }
        }
        entry.extension in com.ftfiles.desktop.ui.common.VIDEO_EXTENSIONS -> {
            PreviewNote("Video · the built-in player arrives with the LibVLC engine milestone.")
        }
        entry.extension in TEXT_PREVIEW_EXTENSIONS -> {
            val excerpt = remember(entry.locator) {
                runCatching {
                    file.bufferedReader().use { reader ->
                        generateSequence { reader.readLine() }.take(18).joinToString("\n")
                    }
                }.getOrNull()
            }
            if (!excerpt.isNullOrBlank()) {
                Text(
                    excerpt,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 18,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = FtSpacing.xs)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(FtRadii.small))
                        .background(scheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(FtSpacing.xs),
                )
            }
        }
    }
}

private val TEXT_PREVIEW_EXTENSIONS = setOf("txt", "md", "json", "log", "cfg", "ini", "xml", "csv", "yml", "yaml", "kt", "kts", "java", "py", "js", "ts", "html", "css", "sh", "ps1", "bat", "properties", "toml")

@Composable
private fun PreviewNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = FtSpacing.xs),
    )
}

@Composable
private fun StatusBar(state: ExplorerState) {
    val scheme = MaterialTheme.colorScheme
    val selectionSize = state.entries.filter { it.locator in state.selection }.sumOf { it.sizeBytes ?: 0 }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .glassSurface(alpha = 0.65f)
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

