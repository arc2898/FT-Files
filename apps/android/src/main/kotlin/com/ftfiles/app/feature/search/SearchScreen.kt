package com.ftfiles.app.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Row
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.EntryOpener
import com.ftfiles.app.ui.common.FileListRow
import com.ftfiles.app.ui.common.FtSearchField
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.core.model.DriveInfo
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.StorageAccessState
import com.ftfiles.core.model.StorageResult
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.AccessSnapshot
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

data class SearchUiState(
    val query: String = "",
    val results: List<FileEntry> = emptyList(),
    val scanning: Boolean = false,
    val scannedCount: Int = 0,
    val finished: Boolean = false,
    val error: String? = null,
    val recentQueries: List<String> = emptyList(),
)

/**
 * Real filename search: walks the chosen location through its storage provider
 * (bounded, cancellable) — never fabricates results and never scans blindly.
 */
class SearchViewModel(private val graph: AppGraph) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState(recentQueries = loadRecentQueries()))
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var job: Job? = null

    private fun prefs() = graph.context.getSharedPreferences("ftfiles_search", android.content.Context.MODE_PRIVATE)

    private fun loadRecentQueries(): List<String> = try {
        val raw = prefs().getString("recent_queries", null) ?: return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun saveRecentQueries(queries: List<String>) {
        val arr = JSONArray(queries)
        prefs().edit().putString("recent_queries", arr.toString()).apply()
    }

    fun setQuery(query: String) {
        _state.value = _state.value.copy(query = query)
    }

    fun clearRecentQueries() {
        prefs().edit().remove("recent_queries").apply()
        _state.value = _state.value.copy(recentQueries = emptyList())
    }

    fun search(providerId: String, rootLocator: String, query: String) {
        job?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _state.value = _state.value.copy(results = emptyList(), scanning = false, finished = false, scannedCount = 0)
            return
        }
        job = viewModelScope.launch(Dispatchers.IO) {
            _state.value = _state.value.copy(scanning = true, finished = false, results = emptyList(), scannedCount = 0, error = null)
            val provider = graph.providerFor(providerId)
            val showHidden = graph.settingsRepository.settingsState.value?.showHiddenFiles ?: false
            val results = mutableListOf<FileEntry>()
            var scanned = 0
            try {
                if (providerId == Providers.FILE) {
                    val root = File(rootLocator)
                    if (root.exists()) {
                        root.walkTopDown().maxDepth(14).takeWhile {
                            scanned++
                            if (scanned > MAX_SCAN) false else true
                        }.forEach { file ->
                            if (file.absolutePath == root.absolutePath) return@forEach
                            if (!showHidden && file.name.startsWith(".")) return@forEach
                            if (file.name.contains(trimmed, ignoreCase = true)) {
                                results += FileEntry(
                                    name = file.name,
                                    locator = file.absolutePath,
                                    isDirectory = file.isDirectory,
                                    providerId = Providers.FILE,
                                    sizeBytes = if (file.isFile) file.length() else null,
                                    lastModifiedMillis = file.lastModified().takeIf { it > 0 },
                                    parentLocator = file.parent,
                                )
                            }
                            if (scanned % 2000 == 0) {
                                _state.value = _state.value.copy(scannedCount = scanned, results = results.toList())
                            }
                        }
                    }
                } else {
                    suspend fun walk(locator: String, depth: Int) {
                        if (depth > 8 || scanned > MAX_SCAN) return
                        val children = (provider.listChildren(locator) as? StorageResult.Success)?.value ?: return
                        for (child in children) {
                            scanned++
                            if (!showHidden && child.name.startsWith(".")) continue
                            if (child.name.contains(trimmed, ignoreCase = true)) results += child
                            if (child.isDirectory) walk(child.locator, depth + 1)
                            if (scanned % 500 == 0) _state.value = _state.value.copy(scannedCount = scanned, results = results.toList())
                        }
                    }
                    walk(rootLocator, 0)
                }
                _state.value = _state.value.copy(
                    scanning = false,
                    finished = true,
                    scannedCount = scanned,
                    results = results.sortedWith(compareByDescending<FileEntry> { it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }),
                )
                recordQuery(trimmed)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(scanning = false, finished = true, error = e.message ?: "Search failed")
            }
        }
    }

    private fun recordQuery(query: String) {
        val updated = (listOf(query) + _state.value.recentQueries.filterNot { it.equals(query, ignoreCase = true) }).take(12)
        saveRecentQueries(updated)
        _state.value = _state.value.copy(recentQueries = updated)
    }

    override fun onCleared() {
        job?.cancel()
        super.onCleared()
    }

    companion object {
        const val MAX_SCAN = 30_000
    }
}

@Composable
fun SearchScreen(
    graph: AppGraph,
    drives: List<DriveInfo>,
    snapshot: AccessSnapshot?,
    providerIdArg: String,
    locatorArg: String,
    titleArg: String,
    onBack: () -> Unit,
    onOpenDirectory: (providerId: String, locator: String, title: String) -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenOffice: (locator: String, providerId: String, name: String) -> Unit,
    onOpenAudio: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: SearchViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.ftfiles.app.data.GraphViewModelFactory(graph))
    val state by vm.state.collectAsStateWithLifecycle()
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    // Resolve the search scope: explicit args win, otherwise the first browsable drive.
    val scopeDrive = drives.firstOrNull { it.rootLocator == locatorArg }
    val effectiveProvider = when {
        locatorArg.isNotBlank() -> providerIdArg
        drives.any { it.providerId == Providers.FILE && it.accessState != StorageAccessState.PERMISSION_REQUIRED && it.kind != com.ftfiles.core.model.StorageKind.APP_PRIVATE } ->
            Providers.FILE
        drives.any { it.providerId == Providers.SAF_TREE } -> Providers.SAF_TREE
        else -> Providers.FILE
    }
    val effectiveLocator = locatorArg.ifBlank {
        drives.firstOrNull { it.providerId == effectiveProvider && it.accessState != StorageAccessState.PERMISSION_REQUIRED && it.kind != com.ftfiles.core.model.StorageKind.APP_PRIVATE }?.rootLocator
            ?: drives.firstOrNull { it.providerId == Providers.SAF_TREE }?.rootLocator
            ?: drives.firstOrNull { it.kind == com.ftfiles.core.model.StorageKind.APP_PRIVATE }?.rootLocator
            ?: ""
    }
    val effectiveTitle = titleArg.ifBlank { scopeDrive?.label ?: "This device" }
    val canSearch = snapshot?.canBrowseInternalFiles == true || effectiveProvider == Providers.SAF_TREE || effectiveLocator.isNotBlank()

    LaunchedEffect(state.query) {
        if (state.query.trim().length >= 2 && effectiveLocator.isNotBlank()) {
            delay(350)
            vm.search(effectiveProvider, effectiveLocator, state.query)
        } else if (state.query.length < 2) {
            vm.search(effectiveProvider, effectiveLocator, state.query)
        }
    }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    val scheme = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(title = "Search", subtitle = "In $effectiveTitle", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = FtSpacing.md)) {
            FtSearchField(
                value = state.query,
                onValueChange = vm::setQuery,
                placeholder = "Search file names…",
                modifier = Modifier.focusRequester(focusRequester),
            )
            if (state.query.isBlank() && state.recentQueries.isNotEmpty()) {
                Spacer(Modifier.height(FtSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent searches", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                    TextButton(onClick = { vm.clearRecentQueries() }) { Text("Clear") }
                }
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(FtSpacing.xs),
                ) {
                    state.recentQueries.forEach { recent ->
                        AssistChip(onClick = { vm.setQuery(recent) }, label = { Text(recent) })
                    }
                }
            }
        }
        Spacer(Modifier.height(FtSpacing.sm))

        when {
            state.query.trim().length < 2 -> {
                Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                    FtEmptyState(
                        icon = FtIcons.Search,
                        title = "Search by file name",
                        message = "Type at least 2 characters. Search walks $effectiveTitle and lists only files that really exist there.",
                    )
                }
            }
            state.scanning -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(FtSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = scheme.primary)
                    Spacer(Modifier.height(FtSpacing.md))
                    Text("Searching $effectiveTitle…", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                    Text("${state.scannedCount} entries scanned · ${state.results.size} matches so far", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            state.error != null -> {
                Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                    FtEmptyState(
                        icon = FtIcons.Warning,
                        title = "Search couldn't finish",
                        message = state.error ?: "",
                        actionLabel = "Review storage access",
                        onAction = onOpenPermissions,
                    )
                }
            }
            state.finished && state.results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                    FtEmptyState(
                        icon = FtIcons.Search,
                        title = "No matches",
                        message = "No file name containing “${state.query.trim()}” was found in $effectiveTitle (${state.scannedCount} entries scanned).",
                    )
                }
            }
            else -> {
                Text(
                    "${state.results.size} match(es) · ${state.scannedCount} entries scanned in $effectiveTitle",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = FtSpacing.md),
                )
                LazyColumn(
                    contentPadding = PaddingValues(FtSpacing.md),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.results, key = { it.locator }) { entry ->
                        val thumbnail by rememberFileThumbnail(context, entry)
                        FileListRow(
                            entry = entry,
                            thumbnail = thumbnail,
                            showChevron = entry.isDirectory,
                            onClick = {
                                if (entry.isDirectory) {
                                    onOpenDirectory(entry.providerId, entry.locator, entry.name)
                                } else {
                                    EntryOpener.open(
                                        context = context,
                                        entry = entry,
                                        rootLocator = effectiveLocator,
                                        onError = { errorMessage = it },
                                        onRecord = { scope.launch { graph.historyRepository.recordOpen(it) } },
                                        onOpenImage = { onOpenImage(it.locator, it.providerId, it.name) },
                                        onOpenPdf = { onOpenPdf(it.locator, it.providerId, it.name) },
                                        onOpenVideo = { onOpenVideo(it.locator, it.providerId, it.name) },
                                        onOpenOffice = { onOpenOffice(it.locator, it.providerId, it.name) },
                                        onOpenAudio = { onOpenAudio(it.locator, it.providerId, it.name) },
                                    )
                                }
                            },
                        )
                    }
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
    canSearch
}
