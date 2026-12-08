package com.ftfiles.app.feature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FileIntents
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.app.ui.common.rememberFileThumbnail
import com.ftfiles.core.model.FileEntry
import com.ftfiles.core.model.FileTypes
import com.ftfiles.core.model.Providers
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.MediaStoreCatalog
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Side-scrollable image gallery: swipe left/right through every image in the
 * same folder (or the media library collection). Each page keeps independent
 * zoom/pan/rotation state, reset when the page changes.
 */
@Composable
fun ImageGalleryScreen(
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var shareError by remember(locator) { mutableStateOf<String?>(null) }
    var showGrid by remember(locator) { mutableStateOf(false) }
    val galleryScope = rememberCoroutineScope()

    val siblingsState = produceState<List<FileEntry>>(initialValue = listOf(baseEntry(locator, providerId, name)), locator, providerId) {
        value = withContext(Dispatchers.IO) {
            loadSiblings(context, graph, locator, providerId, name)
        }
    }
    val siblings = siblingsState.value
    val initialIndex = siblings.indexOfFirst { it.locator == locator }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { siblings.size })
    val currentIndex = pagerState.currentPage.coerceIn(0, (siblings.size - 1).coerceAtLeast(0))
    val currentEntry = siblings.getOrNull(currentIndex) ?: baseEntry(locator, providerId, name)

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = currentEntry.name,
            subtitle = buildString {
                if (siblings.size > 1) append("${currentIndex + 1} of ${siblings.size} · ")
                currentEntry.sizeBytes?.let { append(SizeFormat.format(it)) }
            }.ifBlank { null },
            onBack = onBack,
            actions = {
                FtCircleIconButton(
                    icon = if (showGrid) FtIcons.List else FtIcons.Grid,
                    contentDescription = if (showGrid) "Slideshow view" else "Photo grid",
                    onClick = { showGrid = !showGrid },
                )
                Spacer(Modifier.width(FtSpacing.xs))
                FtCircleIconButton(
                    icon = FtIcons.Share,
                    contentDescription = "Share image",
                    onClick = {
                        FileIntents.share(context, currentEntry, null) { shareError = it }
                    },
                )
            },
        )

        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f)),
                beyondViewportPageCount = 1,
            ) { page ->
                val entry = siblings.getOrNull(page) ?: currentEntry
                GalleryImagePage(graph = graph, entry = entry)
            }

            if (showGrid) {
                Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Text(
                        "All photos · tap to jump",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(FtSpacing.md),
                    )
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(minSize = 104.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(FtSpacing.md),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FtSpacing.xs),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(FtSpacing.xs),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(siblings.size) { index ->
                            val entry = siblings[index]
                            val thumb by rememberFileThumbnail(context, entry, maxPx = 220)
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                    .clickable {
                                        galleryScope.launch {
                                            pagerState.animateScrollToPage(index)
                                            showGrid = false
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val bmp = thumb
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = entry.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(FtIcons.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (shareError != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { shareError = null },
            title = { Text("Could not share") },
            text = { Text(shareError ?: "") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { shareError = null }) { Text("OK") }
            },
        )
    }
    @Suppress("UNUSED_EXPRESSION")
    scheme
}

@Composable
private fun GalleryImagePage(graph: AppGraph, entry: FileEntry) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var scale by remember(entry.locator) { mutableFloatStateOf(1f) }
    var offset by remember(entry.locator) { mutableStateOf(Offset.Zero) }
    var rotation by remember(entry.locator) { mutableIntStateOf(0) }

    val bitmap by produceState<Bitmap?>(initialValue = null, entry.locator) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                galleryStream(context, graph, entry)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                var sample = 1
                val largest = maxOf(bounds.outWidth, bounds.outHeight)
                while (largest / (sample * 2) > 4096 && sample < 64) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                galleryStream(context, graph, entry)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        when {
            bmp != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(entry.locator) {
                            // Gesture arbitration: at 1x we consume nothing so the
                            // HorizontalPager owns horizontal swipes (next/prev photo);
                            // pinch (2+ fingers) zooms anywhere, and one-finger pan
                            // only engages once zoomed in.
                            awaitPointerEventScope {
                                var lastCentroid: Offset? = null
                                var lastDistance = 0f
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val changes = event.changes.filter { it.pressed }
                                    if (changes.size >= 2) {
                                        val centroid = changes.fold(Offset.Zero) { acc, c -> acc + c.position } / changes.size.toFloat()
                                        val distance = (changes[0].position - changes[1].position).getDistance()
                                        val previous = lastCentroid
                                        if (previous != null && lastDistance > 0f && distance > 0f) {
                                            scale = (scale * (distance / lastDistance)).coerceIn(0.8f, 6f)
                                            offset += centroid - previous
                                            event.changes.forEach { it.consume() }
                                        }
                                        lastCentroid = centroid
                                        lastDistance = distance
                                    } else if (changes.size == 1 && scale > 1f) {
                                        val change = changes[0]
                                        val previous = lastCentroid
                                        if (previous != null) {
                                            offset += change.position - previous
                                            change.consume()
                                        }
                                        lastCentroid = change.position
                                    } else {
                                        lastCentroid = changes.firstOrNull()?.position
                                        if (changes.isEmpty()) lastDistance = 0f
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = entry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                                rotationZ = rotation.toFloat()
                            },
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(FtSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${bmp.width} × ${bmp.height}px",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FtCircleIconButton(
                        icon = FtIcons.Refresh,
                        contentDescription = "Rotate image",
                        onClick = { rotation = (rotation + 90) % 360 },
                        containerColor = Color.White.copy(alpha = 0.12f),
                        tint = Color.White,
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    FtCircleIconButton(
                        icon = FtIcons.Close,
                        contentDescription = "Fit to screen",
                        onClick = { scale = 1f; offset = Offset.Zero },
                        containerColor = Color.White.copy(alpha = 0.12f),
                        tint = Color.White,
                    )
                    Spacer(Modifier.width(FtSpacing.xs))
                    Text(
                        "${(scale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = scheme.primary)
                Spacer(Modifier.height(FtSpacing.md))
                Text("Decoding image…", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

private fun baseEntry(locator: String, providerId: String, name: String): FileEntry = FileEntry(
    name = name,
    locator = locator,
    isDirectory = false,
    providerId = providerId,
)

private suspend fun galleryStream(context: android.content.Context, graph: AppGraph, entry: FileEntry): InputStream? {
    if (entry.locator.startsWith("content://")) {
        return runCatching { context.contentResolver.openInputStream(Uri.parse(entry.locator)) }.getOrNull()
    }
    val local = File(entry.locator)
    if (local.exists() && local.isFile) return runCatching { local.inputStream() }.getOrNull()
    return graph.providerFor(entry.providerId).openRead(entry.locator).valueOrNull()
}

private suspend fun loadSiblings(
    context: android.content.Context,
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
): List<FileEntry> = withContext(Dispatchers.IO) {
    val self = baseEntry(locator, providerId, name)
    runCatching {
        when {
            providerId == Providers.MEDIA_STORE || locator.startsWith("content://com.android.providers.media") -> {
                val all = MediaStoreCatalog.list(context, com.ftfiles.core.model.FileCategory.IMAGES, limit = 1000)
                val index = all.indexOfFirst { it.locator == locator }
                if (index >= 0) all else listOf(self) + all
            }
            providerId == Providers.SAF_TREE || locator.startsWith("content://com.android.externalstorage") -> {
                val uri = Uri.parse(locator)
                val docId = DocumentsContract.getDocumentId(uri)
                val parentId = if (docId.contains('/')) docId.substringBeforeLast('/') else docId
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(uri, parentId)
                val siblings = graph.providerFor(Providers.SAF_TREE)
                    .listChildren(parentUri.toString())
                    .valueOrNull()
                    ?.filter { !it.isDirectory && FileTypes.isImage(it.name, it.mimeType) }
                    ?.sortedBy { it.name.lowercase() }
                    .orEmpty()
                if (siblings.any { it.locator == locator }) siblings else listOf(self) + siblings
            }
            else -> {
                val parent = File(locator).parentFile ?: return@runCatching listOf(self)
                val siblings = parent.listFiles()
                    ?.filter { it.isFile && FileTypes.isImage(it.name) }
                    ?.sortedBy { it.name.lowercase() }
                    ?.map { file ->
                        FileEntry(
                            name = file.name,
                            locator = file.absolutePath,
                            isDirectory = false,
                            providerId = Providers.FILE,
                            sizeBytes = file.length(),
                            lastModifiedMillis = file.lastModified().takeIf { it > 0 },
                            mimeType = FileTypes.mimeForExtension(FileTypes.extensionOf(file.name)),
                            parentLocator = file.parent,
                        )
                    }.orEmpty()
                if (siblings.any { it.locator == locator }) siblings else listOf(self) + siblings
            }
        }
    }.getOrDefault(listOf(self))
}
