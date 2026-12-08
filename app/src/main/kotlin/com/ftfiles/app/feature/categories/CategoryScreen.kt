package com.ftfiles.app.feature.categories

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.EntryOpener
import com.ftfiles.app.ui.common.FileListRow
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.categoryIcon
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.core.model.FileCategory
import com.ftfiles.core.model.FileEntry
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtLoadingState
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.AccessChecker
import com.ftfiles.storage.MediaStoreCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** MediaStore-backed category listing (real provider rows only). */
@Composable
fun CategoryScreen(
    graph: AppGraph,
    category: FileCategory,
    onBack: () -> Unit,
    onOpenImage: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPdf: (locator: String, providerId: String, name: String) -> Unit,
    onOpenVideo: (locator: String, providerId: String, name: String) -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember(category) { mutableStateOf<List<FileEntry>?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val hasAccess = remember(category) {
        val snap = AccessChecker.snapshot(context, null)
        snap.hasAllFilesAccess || snap.hasMediaAccess || snap.hasLegacyReadAccess
    }

    LaunchedEffect(category) {
        entries = withContext(Dispatchers.IO) {
            MediaStoreCatalog.list(context, category, limit = 1000)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = category.title,
            subtitle = entries?.let { "${it.size} item(s) from the media library" } ?: "Loading from media library…",
            onBack = onBack,
        )
        val list = entries
        when {
            list == null -> FtLoadingState("Reading the media library…")
            list.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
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
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(FtSpacing.md),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(list, key = { it.locator }) { entry ->
                    val thumbnail by rememberFileThumbnail(context, entry)
                    FileListRow(
                        entry = entry,
                        thumbnail = thumbnail,
                        onClick = {
                            EntryOpener.open(
                                context = context,
                                entry = entry,
                                rootLocator = null,
                                onError = { errorMessage = it },
                                onRecord = { scope.launch { graph.historyRepository.recordOpen(it) } },
                                onOpenImage = { onOpenImage(it.locator, it.providerId, it.name) },
                                onOpenPdf = { onOpenPdf(it.locator, it.providerId, it.name) },
                                onOpenVideo = { onOpenVideo(it.locator, it.providerId, it.name) },
                            )
                        },
                    )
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
}
