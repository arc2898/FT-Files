package com.ftfiles.desktop.feature.explorer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileSortMode
import com.ftfiles.core.model.sortFileEntries
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.StorageResult
import com.ftfiles.desktop.data.DesktopPlacesStore
import com.ftfiles.desktop.data.DesktopSettingsState
import com.ftfiles.desktop.storage.ShellIntegration
import com.ftfiles.storage.FileStorageProvider
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SortMode(val label: String) {
    NAME("Name"),
    MODIFIED("Modified"),
    SIZE("Size"),
    TYPE("Type"),
}

data class Clipboard(val paths: List<String>, val cut: Boolean)

data class SearchHit(val entry: FileEntry, val parentPath: String)

/**
 * Desktop explorer state: real directory listings through the shared
 * [FileStorageProvider], real file operations, bounded recursive search,
 * and an honest status line. No Android dependencies.
 */
class ExplorerState(
    private val scope: CoroutineScope,
    private val places: DesktopPlacesStore,
    private val settings: () -> DesktopSettingsState,
) {
    private val provider = FileStorageProvider()

    var currentPath by mutableStateOf("")
        private set
    var entries by mutableStateOf<List<FileEntry>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var sortMode by mutableStateOf(SortMode.NAME)
    var sortAscending by mutableStateOf(true)
    var selection by mutableStateOf<Set<String>>(emptySet())
        private set
    var statusMessage by mutableStateOf<String?>(null)
    var statusIsError by mutableStateOf(false)
    var clipboard by mutableStateOf<Clipboard?>(null)
        private set
    var pendingDelete by mutableStateOf<List<FileEntry>?>(null)
        private set
    var renaming by mutableStateOf<FileEntry?>(null)
        private set
    var renameText by mutableStateOf("")
    var creatingFolder by mutableStateOf(false)
        private set
    var newFolderText by mutableStateOf("")

    var searchQuery by mutableStateOf("")
    var searchActive by mutableStateOf(false)
        private set
    var searching by mutableStateOf(false)
        private set
    var searchResults by mutableStateOf<List<SearchHit>>(emptyList())
        private set

    private var history: List<String> = emptyList()
    private var historyIndex = -1
    private var lastSelectedIndex = -1

    val canGoBack: Boolean get() = historyIndex > 0
    val canGoForward: Boolean get() = historyIndex >= 0 && historyIndex < history.lastIndex
    val canGoUp: Boolean get() = File(currentPath).parentFile != null
    val compactRows: Boolean get() = settings().compactRows

    val visibleEntries: List<FileEntry>
        get() {
            val showHidden = settings().showHiddenFiles
            val filtered = entries.filter { showHidden || !File(it.locator).isHidden }
            val commonSortMode = when (sortMode) {
                SortMode.NAME -> if (sortAscending) FileSortMode.NAME_ASC else FileSortMode.NAME_DESC
                SortMode.MODIFIED -> if (sortAscending) FileSortMode.MODIFIED_ASC else FileSortMode.MODIFIED_DESC
                SortMode.SIZE -> if (sortAscending) FileSortMode.SIZE_ASC else FileSortMode.SIZE_DESC
                SortMode.TYPE -> if (sortAscending) FileSortMode.TYPE_ASC else FileSortMode.TYPE_DESC
            }
            return sortFileEntries(filtered, commonSortMode)
        }

    fun open(path: String, recordHistory: Boolean = true) {
        val normalized = runCatching { File(path).absolutePath }.getOrDefault(path)
        scope.launch {
            loading = true
            error = null
            searchActive = false
            when (val result = provider.listChildren(normalized)) {
                is StorageResult.Success -> {
                    currentPath = normalized
                    entries = result.value
                    selection = emptySet()
                    lastSelectedIndex = -1
                    if (recordHistory) pushHistory(normalized)
                    places.recordVisit(normalized)
                }
                is StorageResult.Failure -> {
                    error = result.error.message
                }
            }
            loading = false
        }
    }

    fun refresh() {
        if (currentPath.isNotBlank()) open(currentPath, recordHistory = false)
    }

    fun goUp() {
        val parent = File(currentPath).parentFile ?: return
        open(parent.absolutePath)
    }

    fun back() {
        if (!canGoBack) return
        historyIndex--
        open(history[historyIndex], recordHistory = false)
    }

    fun forward() {
        if (!canGoForward) return
        historyIndex++
        open(history[historyIndex], recordHistory = false)
    }

    private fun pushHistory(path: String) {
        history = history.take(historyIndex + 1) + path
        historyIndex = history.lastIndex
    }

    fun openEntry(entry: FileEntry) {
        if (entry.isDirectory) {
            open(entry.locator)
        } else {
            ShellIntegration.open(File(entry.locator))
                .onFailure { setStatus(it.message ?: "Could not open ${entry.name}", isError = true) }
        }
    }

    fun openSelectedExternally() {
        val target = selection.firstOrNull()?.let { File(it) } ?: return
        if (target.isDirectory) ShellIntegration.openInExplorer(target) else ShellIntegration.reveal(target)
    }

    fun openTerminalHere() {
        ShellIntegration.openTerminal(File(currentPath))
    }

    fun onClick(index: Int, ctrl: Boolean, shift: Boolean) {
        val list = visibleEntries
        val entry = list.getOrNull(index) ?: return
        selection = when {
            shift && lastSelectedIndex >= 0 -> {
                val range = if (lastSelectedIndex <= index) lastSelectedIndex..index else index..lastSelectedIndex
                range.mapNotNull { list.getOrNull(it)?.locator }.toSet()
            }
            ctrl -> if (entry.locator in selection) selection - entry.locator else selection + entry.locator
            else -> setOf(entry.locator)
        }
        lastSelectedIndex = index
    }

    fun selectAll() {
        selection = visibleEntries.map { it.locator }.toSet()
    }

    fun selectOnly(locator: String) {
        selection = setOf(locator)
    }

    fun clearSelection() {
        selection = emptySet()
    }

    fun copySelection() {
        if (selection.isEmpty()) return
        clipboard = Clipboard(selection.toList(), cut = false)
        setStatus("${selection.size} item(s) copied")
    }

    fun cutSelection() {
        if (selection.isEmpty()) return
        clipboard = Clipboard(selection.toList(), cut = true)
        setStatus("${selection.size} item(s) cut")
    }

    fun paste() {
        val clip = clipboard ?: return
        if (currentPath.isBlank()) return
        val destination = currentPath
        scope.launch {
            setStatus(if (clip.cut) "Moving…" else "Copying…")
            var failures = 0
            for (path in clip.paths) {
                val result = if (clip.cut) {
                    provider.move(path, destination).let { first ->
                        if (first is StorageResult.Failure) {
                            provider.copy(path, destination).also { copy ->
                                if (copy.isSuccess()) provider.delete(path)
                            }
                        } else first
                    }
                } else {
                    copyWithUniqueName(path, destination)
                }
                if (result is StorageResult.Failure) failures++
            }
            if (clip.cut && failures == 0) clipboard = null
            setStatus(
                if (failures == 0) (if (clip.cut) "Move complete" else "Copy complete")
                else "$failures item(s) failed",
                isError = failures > 0,
            )
            refresh()
        }
    }

    private suspend fun copyWithUniqueName(path: String, destination: String): StorageResult<FileEntry> {
        val source = File(path)
        var result = provider.copy(path, destination)
        var counter = 2
        while (result is StorageResult.Failure && result.error is com.ftfiles.core.model.StorageError.AlreadyExists) {
            val base = source.nameWithoutExtension
            val ext = source.extension.takeIf { it.isNotEmpty() }?.let { ".$it" } ?: ""
            result = provider.copy(path, destination, "$base ($counter)$ext")
            counter++
        }
        return result
    }

    fun requestDeleteSelection() {
        val targets = visibleEntries.filter { it.locator in selection }
        if (targets.isEmpty()) return
        if (settings().confirmDelete) {
            pendingDelete = targets
        } else {
            performDelete(targets)
        }
    }

    fun confirmPendingDelete() {
        val targets = pendingDelete ?: return
        pendingDelete = null
        performDelete(targets)
    }

    fun cancelPendingDelete() {
        pendingDelete = null
    }

    private fun performDelete(targets: List<FileEntry>) {
        scope.launch {
            setStatus("Deleting…")
            var failures = 0
            for (entry in targets) {
                if (provider.delete(entry.locator) is StorageResult.Failure) failures++
            }
            setStatus(if (failures == 0) "Deleted ${targets.size} item(s)" else "$failures item(s) could not be deleted", isError = failures > 0)
            selection = emptySet()
            refresh()
        }
    }

    fun startRename(entry: FileEntry) {
        renaming = entry
        renameText = entry.name
    }

    fun cancelRename() {
        renaming = null
    }

    fun confirmRename() {
        val entry = renaming ?: return
        val newName = renameText.trim()
        if (newName.isEmpty() || newName == entry.name) {
            renaming = null
            return
        }
        scope.launch {
            when (val result = provider.rename(entry.locator, newName)) {
                is StorageResult.Success -> setStatus("Renamed to ${result.value.name}")
                is StorageResult.Failure -> setStatus(result.error.message, isError = true)
            }
            renaming = null
            refresh()
        }
    }

    fun startCreateFolder() {
        creatingFolder = true
        newFolderText = ""
    }

    fun cancelCreateFolder() {
        creatingFolder = false
    }

    fun confirmCreateFolder() {
        val name = newFolderText.trim()
        if (name.isEmpty()) {
            creatingFolder = false
            return
        }
        scope.launch {
            when (val result = provider.createDirectory(currentPath, name)) {
                is StorageResult.Success -> setStatus("Folder created: ${result.value.name}")
                is StorageResult.Failure -> setStatus(result.error.message, isError = true)
            }
            creatingFolder = false
            refresh()
        }
    }

    fun newFile(name: String, content: String = "") {
        if (name.isBlank()) return
        scope.launch {
            when (val result = provider.createFile(currentPath, name.trim(), null)) {
                is StorageResult.Success -> {
                    if (content.isNotEmpty()) {
                        provider.openWrite(result.value.locator).let { out ->
                            if (out is StorageResult.Success) {
                                out.value.use { it.write(content.toByteArray()) }
                            }
                        }
                    }
                    setStatus("File created: ${result.value.name}")
                }
                is StorageResult.Failure -> setStatus(result.error.message, isError = true)
            }
            refresh()
        }
    }

    /** Bounded recursive search under the current folder. Never blocks the UI thread. */
    fun runSearch(query: String = searchQuery) {
        val root = currentPath
        val trimmed = query.trim()
        if (root.isBlank() || trimmed.isEmpty()) {
            searchActive = false
            searchResults = emptyList()
            return
        }
        searchActive = true
        scope.launch {
            searching = true
            val hits = withContext(Dispatchers.IO) {
                val results = mutableListOf<SearchHit>()
                val lower = trimmed.lowercase()
                var visited = 0
                val maxVisited = 30_000
                fun walk(directory: File, depth: Int) {
                    if (visited >= maxVisited || depth > 14 || results.size >= 500) return
                    val children = directory.listFiles() ?: return
                    for (child in children) {
                        if (visited >= maxVisited || results.size >= 500) return
                        visited++
                        if (!child.name.lowercase().contains(lower)) continue
                        results += SearchHit(
                            entry = FileEntry(
                                name = child.name,
                                locator = child.absolutePath,
                                isDirectory = child.isDirectory,
                                providerId = "file",
                                sizeBytes = if (child.isFile) child.length() else null,
                                lastModifiedMillis = child.lastModified().takeIf { it > 0 },
                                mimeType = if (child.isDirectory) null else FileTypes.mimeForExtension(FileTypes.extensionOf(child.name)),
                                parentLocator = directory.absolutePath,
                            ),
                            parentPath = directory.absolutePath,
                        )
                    }
                    for (child in children) {
                        if (child.isDirectory && !child.isHidden) walk(child, depth + 1)
                    }
                }
                walk(File(root), 0)
                results
            }
            searchResults = hits
            searching = false
        }
    }

    fun closeSearch() {
        searchActive = false
        searchResults = emptyList()
        searchQuery = ""
    }

    fun detailsFor(entry: FileEntry): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Name" to entry.name
        rows += "Type" to if (entry.isDirectory) "Folder" else (FileTypes.categoryFor(entry.name, entry.mimeType).title)
        rows += "Location" to entry.parentLocator.orEmpty()
        if (!entry.isDirectory) rows += "Size" to com.ftfiles.core.model.SizeFormat.format(entry.sizeBytes)
        entry.lastModifiedMillis?.let { millis ->
            rows += "Modified" to java.time.Instant.ofEpochMilli(millis)
                .atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        }
        runCatching {
            val attrs = Files.readAttributes(File(entry.locator).toPath(), BasicFileAttributes::class.java)
            rows += "Created" to java.time.Instant.ofEpochMilli(attrs.creationTime().toMillis())
                .atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        }
        rows += "Attributes" to buildList {
            val file = File(entry.locator)
            if (file.isHidden) add("Hidden")
            if (!file.canWrite()) add("Read-only")
            if (entry.isDirectory) add("Directory") else add("File")
        }.joinToString(", ")
        rows += "Path" to entry.locator
        return rows
    }

    fun setStatus(message: String, isError: Boolean = false) {
        statusMessage = message
        statusIsError = isError
    }

    fun dismissStatus() {
        statusMessage = null
    }
}
