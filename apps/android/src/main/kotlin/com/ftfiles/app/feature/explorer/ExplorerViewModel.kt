package com.ftfiles.app.feature.explorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.data.FtDefaultView
import com.ftfiles.app.data.FtSortMode
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.OperationStatus
import com.ftfiles.core.model.OperationType
import com.ftfiles.core.model.StorageResult
import com.ftfiles.engines.archive.ZipArchiveEngine
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NavFrame(val locator: String, val label: String)

data class ClipboardState(
    val entries: List<FileEntry>,
    val cut: Boolean,
)

data class ExplorerUiState(
    val providerId: String = com.ftfiles.core.model.Providers.FILE,
    val rootLocator: String = "",
    val rootTitle: String = "Files",
    val stack: List<NavFrame> = emptyList(),
    val entries: List<FileEntry> = emptyList(),
    val rawCount: Int = 0,
    val loading: Boolean = true,
    val error: String? = null,
    val permissionRequired: Boolean = false,
    val sortMode: FtSortMode = FtSortMode.NAME_ASC,
    val grid: Boolean = false,
    val query: String = "",
    val selectionMode: Boolean = false,
    val selectedLocators: Set<String> = emptySet(),
    val clipboard: ClipboardState? = null,
    val message: String? = null,
) {
    val current: NavFrame? get() = stack.lastOrNull()
    val selectedEntries: List<FileEntry>
        get() = entries.filter { it.locator in selectedLocators }
}

/**
 * Explorer state machine. All storage access goes through the provider
 * abstraction — the UI never touches java.io directly for browsing.
 */
class ExplorerViewModel(private val graph: AppGraph) : ViewModel() {

    private val _state = MutableStateFlow(ExplorerUiState())
    val state: StateFlow<ExplorerUiState> = _state.asStateFlow()

    private fun provider() = graph.providerFor(_state.value.providerId)

    fun openRoot(providerId: String, locator: String, title: String) {
        val settings = graph.settingsRepository.settingsState.value
        _state.value = ExplorerUiState(
            providerId = providerId,
            rootLocator = locator,
            rootTitle = title,
            stack = listOf(NavFrame(locator, title)),
            loading = true,
            sortMode = settings?.defaultSort ?: FtSortMode.NAME_ASC,
            grid = settings?.defaultView == FtDefaultView.GRID,
        )
        loadCurrent()
    }

    fun reload() = loadCurrent()

    private fun loadCurrent() {
        val current = _state.value.current ?: return
        val providerId = _state.value.providerId
        _state.value = _state.value.copy(loading = true, error = null)
        viewModelScope.launch {
            val result = provider().listChildren(current.locator)
            when (result) {
                is StorageResult.Success -> {
                    val showHidden = graph.settingsRepository.settingsState.value?.showHiddenFiles ?: false
                    _state.value = _state.value.copy(
                        loading = false,
                        permissionRequired = false,
                        error = null,
                        rawCount = result.value.size,
                        entries = applyView(result.value, _state.value.sortMode, _state.value.query, showHidden),
                        selectedLocators = _state.value.selectedLocators.intersect(result.value.map { it.locator }.toSet()),
                    )
                    // stash raw list for selection lookups
                    rawEntries = result.value
                }
                is StorageResult.Failure -> {
                    val denied = result.error is com.ftfiles.core.model.StorageError.PermissionDenied
                    _state.value = _state.value.copy(
                        loading = false,
                        error = result.error.message,
                        permissionRequired = denied,
                    )
                }
            }
            @Suppress("UNUSED_EXPRESSION")
            providerId
        }
    }

    private var rawEntries: List<FileEntry> = emptyList()

    private fun applyView(
        source: List<FileEntry>,
        sortMode: FtSortMode,
        query: String,
        showHidden: Boolean,
    ): List<FileEntry> {
        val filtered = source.filter { entry ->
            (showHidden || !entry.name.startsWith(".")) &&
                (query.isBlank() || entry.name.contains(query.trim(), ignoreCase = true))
        }
        val comparator: Comparator<FileEntry> = when (sortMode) {
            FtSortMode.NAME_ASC -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            FtSortMode.NAME_DESC -> compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.name }
            FtSortMode.SIZE_DESC -> compareByDescending<FileEntry> { it.sizeBytes ?: -1L }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            FtSortMode.SIZE_ASC -> compareBy<FileEntry> { it.sizeBytes ?: Long.MAX_VALUE }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            FtSortMode.MODIFIED_DESC -> compareByDescending<FileEntry> { it.lastModifiedMillis ?: 0L }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            FtSortMode.MODIFIED_ASC -> compareBy<FileEntry> { it.lastModifiedMillis ?: Long.MAX_VALUE }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        // Folders first, then the chosen ordering within each group.
        return filtered.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.then(comparator))
    }

    private fun refreshView() {
        val showHidden = graph.settingsRepository.settingsState.value?.showHiddenFiles ?: false
        _state.value = _state.value.copy(
            entries = applyView(rawEntries, _state.value.sortMode, _state.value.query, showHidden),
            rawCount = rawEntries.size,
        )
    }

    fun setQuery(query: String) {
        _state.value = _state.value.copy(query = query)
        refreshView()
    }

    fun setSortMode(mode: FtSortMode) {
        _state.value = _state.value.copy(sortMode = mode)
        refreshView()
        viewModelScope.launch { graph.settingsRepository.update { it.copy(defaultSort = mode) } }
    }

    fun setGrid(grid: Boolean) {
        _state.value = _state.value.copy(grid = grid)
        viewModelScope.launch {
            graph.settingsRepository.update { it.copy(defaultView = if (grid) FtDefaultView.GRID else FtDefaultView.LIST) }
        }
    }

    fun openDirectory(entry: FileEntry) {
        _state.value = _state.value.copy(
            stack = _state.value.stack + NavFrame(entry.locator, entry.name),
            query = "",
            selectionMode = false,
            selectedLocators = emptySet(),
        )
        loadCurrent()
    }

    /** Returns true when it consumed the back press internally. */
    fun goBack(): Boolean {
        val state = _state.value
        if (state.selectionMode) {
            clearSelection()
            return true
        }
        if (state.stack.size <= 1) return false
        _state.value = state.copy(
            stack = state.stack.dropLast(1),
            query = "",
            selectedLocators = emptySet(),
        )
        loadCurrent()
        return true
    }

    fun jumpToFrame(index: Int) {
        val state = _state.value
        if (index < 0 || index >= state.stack.lastIndex) return
        _state.value = state.copy(
            stack = state.stack.take(index + 1),
            query = "",
            selectedLocators = emptySet(),
            selectionMode = false,
        )
        loadCurrent()
    }

    // ---- selection & clipboard ----

    fun enterSelection(entry: FileEntry? = null) {
        _state.value = _state.value.copy(
            selectionMode = true,
            selectedLocators = if (entry != null) setOf(entry.locator) else _state.value.selectedLocators,
        )
    }

    fun toggleSelected(entry: FileEntry) {
        val current = _state.value.selectedLocators
        val next = if (entry.locator in current) current - entry.locator else current + entry.locator
        _state.value = _state.value.copy(
            selectionMode = true,
            selectedLocators = next,
            // keep the bar visible only while something is selected or explicitly entered
        )
    }

    fun clearSelection() {
        _state.value = _state.value.copy(selectionMode = false, selectedLocators = emptySet())
    }

    fun selectAllVisible() {
        _state.value = _state.value.copy(
            selectionMode = true,
            selectedLocators = _state.value.entries.map { it.locator }.toSet(),
        )
    }

    fun copyToClipboard(entries: List<FileEntry>, cut: Boolean) {
        _state.value = _state.value.copy(
            clipboard = ClipboardState(entries = entries, cut = cut),
            selectionMode = false,
            selectedLocators = emptySet(),
        )
        setMessage(if (cut) "${entries.size} item(s) ready to move" else "${entries.size} item(s) copied")
    }

    fun clearClipboard() {
        _state.value = _state.value.copy(clipboard = null)
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    private fun setMessage(text: String) {
        _state.value = _state.value.copy(message = text)
    }

    // ---- tracked operations ----

    private fun runTrackedOp(
        type: OperationType,
        title: String,
        sourceLabel: String?,
        destinationLabel: String?,
        successMessage: String,
        block: suspend (progress: (Float?) -> Unit) -> Unit,
    ) {
        val manager = graph.operationManager
        val id = manager.create(type, title, sourceLabel, destinationLabel)
        val job = viewModelScope.launch(Dispatchers.IO) {
            manager.update(id, status = OperationStatus.RUNNING)
            try {
                block { fraction -> manager.update(id, progress = fraction) }
                manager.update(id, status = OperationStatus.COMPLETED, progress = 1f, finished = true)
                setMessage(successMessage)
                withContext(Dispatchers.Main) { loadCurrent() }
            } catch (e: CancellationException) {
                manager.update(id, status = OperationStatus.CANCELLED, finished = true)
                throw e
            } catch (e: Exception) {
                manager.update(id, status = OperationStatus.FAILED, errorMessage = e.message ?: "Operation failed", finished = true)
                setMessage(e.message ?: "Operation failed")
            }
        }
        manager.trackJob(id, job)
    }

    fun createFolder(name: String) {
        val current = _state.value.current ?: return
        runTrackedOp(
            type = OperationType.CREATE_DIRECTORY,
            title = "New folder",
            sourceLabel = null,
            destinationLabel = current.label,
            successMessage = "Folder “$name” created",
        ) {
            val result = provider().createDirectory(current.locator, name)
            if (result is StorageResult.Failure) throw IllegalStateException(result.error.message)
        }
    }

    fun rename(entry: FileEntry, newName: String) {
        runTrackedOp(
            type = OperationType.RENAME,
            title = "Rename",
            sourceLabel = entry.name,
            destinationLabel = newName,
            successMessage = "Renamed to “$newName”",
        ) {
            val result = provider().rename(entry.locator, newName)
            if (result is StorageResult.Failure) throw IllegalStateException(result.error.message)
        }
    }

    fun deleteEntries(entries: List<FileEntry>) {
        val provider = provider()
        runTrackedOp(
            type = OperationType.DELETE,
            title = if (entries.size == 1) "Delete ${entries.first().name}" else "Delete ${entries.size} items",
            sourceLabel = entries.firstOrNull()?.name,
            destinationLabel = null,
            successMessage = if (entries.size == 1) "Deleted" else "${entries.size} items deleted",
        ) { progress ->
            entries.forEachIndexed { index, entry ->
                val result = provider.delete(entry.locator)
                if (result is StorageResult.Failure) throw IllegalStateException(result.error.message)
                progress(if (entries.size == 1) null else (index + 1).toFloat() / entries.size)
            }
            clearSelection()
        }
    }

    fun paste() {
        val clipboard = _state.value.clipboard ?: return
        val destination = _state.value.current ?: return
        val destProvider = provider()
        val srcProvider = graph.providerFor(clipboard.entries.firstOrNull()?.providerId ?: _state.value.providerId)
        runTrackedOp(
            type = if (clipboard.cut) OperationType.MOVE else OperationType.COPY,
            title = if (clipboard.cut) "Move" else "Copy",
            sourceLabel = clipboard.entries.firstOrNull()?.name,
            destinationLabel = destination.label,
            successMessage = if (clipboard.cut) "Moved here" else "Copied here",
        ) { progress ->
            clipboard.entries.forEachIndexed { index, entry ->
                copyEntryGeneric(srcProvider, entry, destProvider, destination.locator, entry.name)
                if (clipboard.cut) {
                    val deleted = srcProvider.delete(entry.locator)
                    if (deleted is StorageResult.Failure) {
                        throw IllegalStateException("Copied but could not remove source: ${deleted.error.message}")
                    }
                }
                progress((index + 1).toFloat() / clipboard.entries.size)
            }
            clearClipboard()
        }
    }

    private suspend fun copyEntryGeneric(
        sourceProvider: com.ftfiles.storage.StorageProvider,
        entry: FileEntry,
        destProvider: com.ftfiles.storage.StorageProvider,
        destLocator: String,
        name: String,
    ) {
        if (sourceProvider.providerId == destProvider.providerId) {
            val result = sourceProvider.copy(entry.locator, destLocator, name)
            if (result is StorageResult.Failure) throw IllegalStateException(result.error.message)
            return
        }
        if (entry.isDirectory) {
            val created = destProvider.createDirectory(destLocator, name)
            val createdEntry = (created as? StorageResult.Success)?.value
                ?: throw IllegalStateException((created as StorageResult.Failure).error.message)
            val children = sourceProvider.listChildren(entry.locator)
            val childList = (children as? StorageResult.Success)?.value
                ?: throw IllegalStateException((children as StorageResult.Failure).error.message)
            childList.forEach { child -> copyEntryGeneric(sourceProvider, child, destProvider, createdEntry.locator, child.name) }
        } else {
            val created = destProvider.createFile(destLocator, name, entry.mimeType)
            val createdEntry = (created as? StorageResult.Success)?.value
                ?: throw IllegalStateException((created as StorageResult.Failure).error.message)
            val input = sourceProvider.openRead(entry.locator).valueOrNull()
                ?: throw IllegalStateException("Cannot read ${entry.name}")
            val output = destProvider.openWrite(createdEntry.locator, truncate = true).valueOrNull()
                ?: throw IllegalStateException("Cannot write ${name}")
            input.use { inp -> output.use { out -> inp.copyTo(out, bufferSize = 64 * 1024) } }
        }
    }

    fun toggleFavorite(entry: FileEntry) {
        viewModelScope.launch {
            val added = graph.historyRepository.toggleFavorite(entry)
            setMessage(if (added) "Added to Favorites" else "Removed from Favorites")
        }
    }

    fun importToVault(entry: FileEntry) {
        if (entry.isDirectory) {
            setMessage("Folders go into the Vault one file at a time for now — open the folder and select files.")
            return
        }
        val sourceProvider = graph.providerFor(entry.providerId)
        runTrackedOp(
            type = OperationType.IMPORT,
            title = "Add to Shadow Vault",
            sourceLabel = entry.name,
            destinationLabel = "Shadow Vault",
            successMessage = "“${entry.name}” encrypted into the Vault",
        ) {
            val input = sourceProvider.openRead(entry.locator).valueOrNull()
                ?: throw IllegalStateException("Cannot read ${entry.name}")
            input.use { stream ->
                graph.vaultManager.importFile(entry.name, entry.mimeType, stream, entry.sizeBytes ?: 0L)
            }
        }
    }

    fun compressEntries(entries: List<FileEntry>) {
        val destination = _state.value.current ?: return
        val destProvider = provider()
        val baseName = if (entries.size == 1) entries.first().name.substringBeforeLast('.') else "Archive"
        val zipName = "$baseName.zip"
        runTrackedOp(
            type = OperationType.COMPRESS,
            title = "Compress to $zipName",
            sourceLabel = entries.firstOrNull()?.name,
            destinationLabel = destination.label,
            successMessage = "Created $zipName",
        ) { progress ->
            withContext(Dispatchers.IO) {
                val tempRoot = File(graph.context.cacheDir, "compress_tmp")
                tempRoot.mkdirs()
                val sources = entries.map { entry ->
                    materializeToFile(graph.providerFor(entry.providerId), entry, tempRoot)
                }
                val localZip = File(tempRoot, "out_${System.currentTimeMillis()}.zip")
                ZipArchiveEngine.compressToZip(sources, localZip) { done, total, _ ->
                    progress(if (total == 0) null else done.toFloat() / total)
                }
                // Place the zip into the current folder through its provider.
                val created = destProvider.createFile(destination.locator, zipName, "application/zip")
                val createdEntry = (created as? StorageResult.Success)?.value
                    ?: throw IllegalStateException((created as StorageResult.Failure).error.message)
                val output = destProvider.openWrite(createdEntry.locator, truncate = true).valueOrNull()
                    ?: throw IllegalStateException("Destination is not writable")
                localZip.inputStream().use { input -> output.use { out -> input.copyTo(out, bufferSize = 64 * 1024) } }
                sources.forEach { file ->
                    if (file.absolutePath.startsWith(tempRoot.absolutePath)) file.delete()
                }
                localZip.delete()
            }
        }
    }

    /** Copies a provider entry to a real temp file so the ZIP engine can compress it. */
    private suspend fun materializeToFile(
        provider: com.ftfiles.storage.StorageProvider,
        entry: FileEntry,
        tempRoot: File,
    ): File = withContext(Dispatchers.IO) {
        if (provider.providerId == com.ftfiles.core.model.Providers.FILE) {
            val local = File(entry.locator)
            if (local.exists()) return@withContext local
        }
        val safeName = entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "item" }
        if (entry.isDirectory) {
            val dir = File(tempRoot, safeName)
            dir.mkdirs()
            val children = provider.listChildren(entry.locator)
            val childList = (children as? StorageResult.Success)?.value
                ?: throw IllegalStateException((children as StorageResult.Failure).error.message)
            childList.forEach { child ->
                val childFile = materializeToFile(provider, child, dir)
                @Suppress("UNUSED_EXPRESSION")
                childFile
            }
            dir
        } else {
            val target = File(tempRoot, safeName)
            val input = provider.openRead(entry.locator).valueOrNull()
                ?: throw IllegalStateException("Cannot read ${entry.name}")
            input.use { stream -> target.outputStream().use { out -> stream.copyTo(out, bufferSize = 64 * 1024) } }
            target
        }
    }
}
