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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SortMode(val label: String) {
    NAME("Name"),
    MODIFIED("Modified"),
    SIZE("Size"),
    TYPE("Type"),
}

enum class ExplorerViewMode(val label: String) {
    LIST("List"),
    GRID("Grid"),
    COLUMNS("Columns"),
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

    /** True while a text field (search/address) owns the keyboard. Explorer shortcuts must yield. */
    var textFieldFocused by mutableStateOf(false)
    private var searchJob: Job? = null

    /** Debounced live search as the user types (Doherty: feedback stays instant). */
    fun scheduleSearch(query: String = searchQuery) {
        searchJob?.cancel()
        if (isBrowsingArchive) {
            runSearch(query)
            return
        }
        searchJob = scope.launch {
            delay(140)
            runSearch(query)
        }
    }

    private var history: List<String> = emptyList()
    private var historyIndex = -1
    private var lastSelectedIndex = -1

    // ---- Archive browsing (archives open like folders) ----

    /** Non-null while browsing inside an archive. */
    var archivePath by mutableStateOf<String?>(null)
        private set
    var archiveInnerPath by mutableStateOf("")
        private set
    var archiveEntryCount by mutableStateOf(0)
        private set
    private var zipListing: List<ArchiveItem> = emptyList()

    val isBrowsingArchive: Boolean get() = archivePath != null

    private data class ArchiveItem(
        val path: String,
        val isDirectory: Boolean,
        val size: Long,
        val compressedSize: Long,
        val modifiedMillis: Long?,
    )

    /** Opens [path] as a folder-like archive listing, optionally inside [inner]. */
    fun openArchive(path: String, inner: String = "") {
        scope.launch {
            loading = true
            error = null
            searchActive = false
            val listing = withContext(Dispatchers.IO) {
                runCatching {
                    java.util.zip.ZipFile(File(path)).use { zip ->
                        zip.entries().asSequence().map { e ->
                            ArchiveItem(
                                path = e.name.replace('\\', '/').trimStart('/'),
                                isDirectory = e.isDirectory,
                                size = e.size.coerceAtLeast(0),
                                compressedSize = e.compressedSize.coerceAtLeast(0),
                                modifiedMillis = e.time.takeIf { it > 0 },
                            )
                        }.filter { it.path.isNotEmpty() }.toList()
                    }
                }
            }
            listing.onSuccess { items ->
                zipListing = items
                archiveEntryCount = items.count { !it.isDirectory }
                archivePath = File(path).absolutePath
                archiveInnerPath = inner
                currentPath = File(path).absolutePath
                entries = archiveChildren(inner)
                selection = emptySet()
                places.recordVisit(File(path).absolutePath)
            }.onFailure { error = it.message ?: "Cannot read archive" }
            loading = false
        }
    }

    fun navigateArchive(innerPath: String) {
        archiveInnerPath = innerPath
        entries = archiveChildren(innerPath)
        selection = emptySet()
    }

    fun exitArchive() {
        val containing = archivePath?.let { File(it).parentFile?.absolutePath } ?: return
        archivePath = null
        archiveInnerPath = ""
        zipListing = emptyList()
        archiveEntryCount = 0
        open(containing, recordHistory = false)
    }

    private fun archiveChildren(inner: String): List<FileEntry> {
        val prefix = if (inner.isEmpty()) "" else inner.trimEnd('/') + "/"
        val directories = linkedSetOf<String>()
        val files = mutableListOf<FileEntry>()
        for (item in zipListing) {
            if (!item.path.startsWith(prefix) || item.path == prefix) continue
            val rest = item.path.removePrefix(prefix)
            val slash = rest.indexOf('/')
            if (slash >= 0) {
                directories += rest.substring(0, slash)
            } else if (!item.isDirectory) {
                files += FileEntry(
                    name = rest,
                    locator = "archive-inner:$prefix$rest",
                    isDirectory = false,
                    providerId = "archive",
                    sizeBytes = item.size,
                    lastModifiedMillis = item.modifiedMillis,
                    mimeType = FileTypes.mimeForExtension(FileTypes.extensionOf(rest)),
                    parentLocator = "archive-inner:$inner",
                )
            }
        }
        return directories.map { name ->
            FileEntry(
                name = name,
                locator = "archive-inner:${prefix}$name/",
                isDirectory = true,
                providerId = "archive",
                parentLocator = "archive-inner:$inner",
            )
        } + files
    }

    /**
     * Extracts one archive entry to a temp folder and returns the real file,
     * so it can be opened by the built-in viewers or the shell.
     */
    fun materializeArchiveEntry(entry: FileEntry): File? {
        val archive = archivePath ?: return null
        val inner = entry.locator.removePrefix("archive-inner:")
        val target = File(
            File(System.getProperty("java.io.tmpdir"), "ftfiles-archive-preview/${archive.hashCode()}"),
            inner.trimEnd('/').substringAfterLast('/'),
        )
        return runCatching {
            target.parentFile?.mkdirs()
            java.util.zip.ZipFile(File(archive)).use { zip ->
                val zipEntry = zip.getEntry(inner) ?: zip.getEntry(inner.replace('/', '\\'))
                    ?: throw java.io.FileNotFoundException("Entry not found: $inner")
                zip.getInputStream(zipEntry).use { input -> target.outputStream().use { output -> input.copyTo(output) } }
            }
            target
        }.getOrElse {
            setStatus(it.message ?: "Could not read the archive entry", isError = true)
            null
        }
    }

    /** Extracts one archive entry to [destinationDir] as a real file. */
    fun extractArchiveEntry(entry: FileEntry, destinationDir: File) {
        val materialized = materializeArchiveEntry(entry) ?: return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    destinationDir.mkdirs()
                    var target = File(destinationDir, entry.name)
                    var counter = 2
                    while (target.exists()) {
                        val base = entry.name.substringBeforeLast('.', entry.name)
                        val ext = entry.name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
                        target = File(destinationDir, "$base ($counter)$ext")
                        counter++
                    }
                    materialized.copyTo(target, overwrite = false)
                    target
                }
            }
            result.onSuccess { setStatus("Extracted ${entry.name} to ${destinationDir.absolutePath}") }
                .onFailure { setStatus(it.message ?: "Extract failed", isError = true) }
        }
    }

    /** Extracts the whole archive into a new subfolder under [destination]. */
    fun extractArchive(destination: File) {
        archivePath?.let { extractZip(it, destination) }
    }

    /** Extracts a ZIP file on disk into a new subfolder under [destination]. */
    fun extractZip(sourceZip: String, destination: File) {
        scope.launch {
            setStatus("Extracting…")
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val base = File(sourceZip).nameWithoutExtension.ifBlank { "archive" }
                    var target = File(destination, base)
                    var counter = 2
                    while (target.exists()) target = File(destination, "$base ($counter)").also { counter++ }
                    target.mkdirs()
                    java.io.FileInputStream(File(sourceZip)).use { input ->
                        com.ftfiles.engines.archive.ZipArchiveEngine.extractToDirectory(input, target)
                    }
                    target
                }
            }
            result.onSuccess { setStatus("Extracted to ${it.absolutePath}") }
                .onFailure { setStatus(it.message ?: "Extraction failed", isError = true) }
        }
    }

    /** Copies OS-dropped files/folders into the current folder, never overwriting. */
    fun importFiles(files: List<File>) = importFiles(files, currentPath)

    /** Copies dropped files/folders into [destination], never overwriting. */
    fun importFiles(files: List<File>, destination: String) {
        if (files.isEmpty() || isBrowsingArchive || destination.isBlank()) return
        val targetDir = File(destination)
        if (!targetDir.isDirectory) {
            setStatus("Drop target is not a folder: $destination", isError = true)
            return
        }
        scope.launch {
            var failures = 0
            var imported = 0
            var skipped = 0
            val destinationCanonical = targetDir.canonicalPath
            for (file in files) {
                val sourceCanonical = file.canonicalPath
                val alreadyHere = file.parentFile?.canonicalPath == destinationCanonical
                val intoItself = destinationCanonical == sourceCanonical ||
                    destinationCanonical.startsWith(sourceCanonical + File.separator)
                if (alreadyHere || intoItself) {
                    // Dropping a folder/file onto its own folder (or inside itself)
                    // must never manufacture a duplicate copy.
                    skipped++
                    continue
                }
                setStatus("Importing ${files.size} item(s)…")
                if (copyWithUniqueName(file.absolutePath, targetDir.absolutePath) is StorageResult.Failure) failures++ else imported++
            }
            setStatus(
                when {
                    imported > 0 && failures == 0 -> "Imported $imported item(s)" +
                        if (skipped > 0) " · $skipped already here (skipped)" else ""
                    imported == 0 && failures == 0 && skipped > 0 -> "Already in this folder - nothing copied"
                    else -> "$failures item(s) failed" + if (skipped > 0) " · $skipped skipped" else ""
                },
                isError = failures > 0,
            )
            if (targetDir.absolutePath == currentPath && imported > 0) refresh()
        }
    }

    /** Output of the last `>command` executed from the address bar. */
    var commandOutput by mutableStateOf<String?>(null)
        private set

    /**
     * Address-bar executor. Accepts:
     *  - an existing folder or file path (navigates or opens it),
     *  - `>command` to run a shell command in the current folder,
     *  - anything else as a program/command line (cmd, notepad, code . …).
     */
    fun executeAddressInput(raw: String) {
        val input = raw.trim()
        if (input.isEmpty()) return
        if (input.startsWith(">")) {
            runShellCommand(input.removePrefix(">").trim())
            return
        }
        val file = runCatching { File(input) }.getOrNull()
        if (file != null && file.exists()) {
            if (file.isDirectory) open(file.absolutePath) else openEntry(
                FileEntry(
                    name = file.name,
                    locator = file.absolutePath,
                    isDirectory = false,
                    providerId = "file",
                    sizeBytes = file.length(),
                    lastModifiedMillis = file.lastModified().takeIf { it > 0 },
                ),
            )
            return
        }
        val directory = File(currentPath.ifBlank { System.getProperty("user.dir") })
        runCatching {
            ProcessBuilder("cmd.exe", "/c", "start", "", input).directory(directory).start()
        }.onFailure { setStatus(it.message ?: "Cannot run $input", isError = true) }
    }

    private fun runShellCommand(command: String) {
        if (command.isBlank()) return
        val directory = File(currentPath.ifBlank { System.getProperty("user.dir") })
        scope.launch {
            setStatus("Running: $command")
            val output = withContext(Dispatchers.IO) {
                runCatching {
                    val process = ProcessBuilder("cmd.exe", "/c", command)
                        .directory(directory)
                        .redirectErrorStream(true)
                        .start()
                    val text = process.inputStream.bufferedReader().use { it.readText() }
                    val exit = process.waitFor()
                    text.ifBlank { "(no output) · exit $exit" }
                }.getOrElse { "Command failed: ${it.message}" }
            }
            commandOutput = "$ $command\n\n$output"
        }
    }

    fun dismissCommandOutput() {
        commandOutput = null
    }

    /** Compresses [sources] (defaults to the current selection) into [destination]. */
    fun compress(sources: List<String>, destination: File) {
        if (sources.isEmpty()) return
        scope.launch {
            setStatus("Compressing ${sources.size} item(s)…")
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    com.ftfiles.engines.archive.ZipArchiveEngine.compressToZip(sources.map(::File), destination)
                }
            }
            result.onSuccess { setStatus("Created ${destination.name} · ${it.entriesExtracted} entries") }
                .onFailure { setStatus(it.message ?: "Compression failed", isError = true) }
            refresh()
        }
    }

    val canGoBack: Boolean get() = historyIndex > 0
    val canGoForward: Boolean get() = historyIndex >= 0 && historyIndex < history.lastIndex
    val canGoUp: Boolean get() = File(currentPath).parentFile != null
    val compactRows: Boolean get() = settings().compactRows
    val viewMode: ExplorerViewMode
        get() = runCatching { ExplorerViewMode.valueOf(settings().explorerViewMode) }
            .getOrDefault(ExplorerViewMode.LIST)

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
        if (archivePath != null) {
            archivePath = null
            archiveInnerPath = ""
            zipListing = emptyList()
            archiveEntryCount = 0
        }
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
        if (archivePath != null) {
            openArchive(archivePath ?: return, archiveInnerPath)
            return
        }
        if (currentPath.isNotBlank()) open(currentPath, recordHistory = false)
    }

    fun goUp() {
        if (archivePath != null) {
            val inner = archiveInnerPath.trimEnd('/')
            if (inner.isEmpty() || !inner.contains('/')) {
                exitArchive()
            } else {
                navigateArchive(inner.substringBeforeLast('/'))
            }
            return
        }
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
        if (entry.providerId == "archive") {
            if (entry.isDirectory) {
                navigateArchive(entry.locator.removePrefix("archive-inner:").trimEnd('/'))
            } else {
                materializeArchiveEntry(entry)?.let { file ->
                    ShellIntegration.open(file).onFailure { setStatus(it.message ?: "Could not open ${entry.name}", isError = true) }
                }
            }
            return
        }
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

    fun togglePinned(path: String) {
        places.toggleFavorite(path)
        setStatus(if (path in places.favorites.value) "Pinned to sidebar" else "Unpinned from sidebar")
    }

    fun isPinned(path: String): Boolean = path in places.favorites.value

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
        if (currentPath.isBlank() || isBrowsingArchive) return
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
        if (isBrowsingArchive) return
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
        if (isBrowsingArchive) {
            val lower = trimmed.lowercase()
            searchResults = zipListing
                .filter { !it.isDirectory && it.path.substringAfterLast('/').lowercase().contains(lower) }
                .take(500)
                .map { item ->
                    val parentInner = item.path.substringBeforeLast('/', "")
                    SearchHit(
                        entry = FileEntry(
                            name = item.path.substringAfterLast('/'),
                            locator = "archive-inner:${item.path}",
                            isDirectory = false,
                            providerId = "archive",
                            sizeBytes = item.size,
                            lastModifiedMillis = item.modifiedMillis,
                            mimeType = FileTypes.mimeForExtension(FileTypes.extensionOf(item.path)),
                            parentLocator = "archive-inner:$parentInner",
                        ),
                        parentPath = parentInner,
                    )
                }
            searching = false
            return
        }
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
        searchJob?.cancel()
        searchJob = null
        searching = false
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
